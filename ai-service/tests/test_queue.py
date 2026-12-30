import os
import subprocess
import sys
import threading
import time
import uuid

import pika
import pytest
from fastapi.testclient import TestClient
from pydantic import SecretStr

from app.analysis.controller import broker
from app.analysis.controller.worker import Worker
from app.analysis.domain.contract import AnalysisCompleted, result_adapter
from app.core.config import Settings
from app.core.errors import PermanentError
from app.health.controller.http import create_app
from tests.proxy import Proxy

URL = Settings().amqp_url.get_secret_value()
DELAYS = (0.1, 0.2, 0.3)


def reachable() -> bool:
    try:
        pika.BlockingConnection(pika.URLParameters(URL)).close()
    except pika.exceptions.AMQPError:
        return False
    return True


pytestmark = pytest.mark.skipif(not reachable(), reason="RabbitMQ is not running")


def ok(request):
    return AnalysisCompleted(
        job_id=request.job_id,
        evidence_version_id=request.evidence_version_id,
        achievements=[],
        ocr_pages=[],
        model_version="fake",
        duration_ms=0,
    )


@pytest.fixture
def bench():
    settings = Settings(
        amqp_url=URL, queue_prefix=f"test-{uuid.uuid4().hex[:8]}.", retry_delays_s=DELAYS
    )
    connection = broker.connect(settings)
    channel, queues = broker.open_channel(connection, settings)
    yield settings, channel, queues
    for name in (queues.requests, queues.results, queues.dlq, *queues.retries):
        channel.queue_delete(name)
    connection.close()


def send(channel, queues, request):
    broker.publish(channel, queues.requests, request.model_dump_json().encode())


def receive(channel, queue, count, timeout=20.0):
    messages, deadline = [], time.monotonic() + timeout
    while len(messages) < count and time.monotonic() < deadline:
        method, _, body = channel.basic_get(queue, auto_ack=True)
        if method:
            messages.append(body)
        else:
            time.sleep(0.05)
    return messages


def results(channel, queues, count, timeout=20.0):
    messages = receive(channel, queues.results, count, timeout)
    return [result_adapter.validate_json(message) for message in messages]


def run_worker(settings, analyse):
    worker = Worker(settings, analyse)
    thread = threading.Thread(target=worker.run, daemon=True)
    thread.start()

    def stop():
        worker.stop()
        thread.join(10)

    return stop


def test_temporary_error_is_retried(bench, make_request):
    settings, channel, queues = bench
    calls = []

    def flaky(request):
        calls.append(request.job_id)
        if len(calls) < 3:
            raise ConnectionError("storage is down")
        return ok(request)

    stop = run_worker(settings, flaky)
    send(channel, queues, make_request())
    found = results(channel, queues, 1)
    stop()
    assert [result.type for result in found] == ["AnalysisCompleted"]
    assert len(calls) == 3


def test_job_fails_after_three_retries_and_is_kept_in_dlq(bench, make_request):
    settings, channel, queues = bench

    def broken(request):
        raise TimeoutError

    stop = run_worker(settings, broken)
    send(channel, queues, make_request())
    result = results(channel, queues, 1)[0]
    stop()
    assert (result.type, result.error_code) == ("AnalysisFailed", "RETRIES_EXHAUSTED")
    assert result.attempts == 4
    assert len(receive(channel, queues.dlq, 1)) == 1


def test_wrong_file_fails_at_once(bench, make_request):
    settings, channel, queues = bench

    def wrong(request):
        raise PermanentError("UNSUPPORTED_FORMAT", "zip")

    stop = run_worker(settings, wrong)
    send(channel, queues, make_request())
    result = results(channel, queues, 1)[0]
    stop()
    assert (result.error_code, result.attempts) == ("UNSUPPORTED_FORMAT", 1)


def test_invalid_message_goes_to_dlq_and_does_not_stop_the_worker(bench, make_request):
    settings, channel, queues = bench
    stop = run_worker(settings, ok)
    broker.publish(channel, queues.requests, b"{}")
    send(channel, queues, make_request())
    assert len(results(channel, queues, 1)) == 1
    stop()
    assert receive(channel, queues.dlq, 1) == [b"{}"]


def test_job_longer_than_heartbeat_keeps_the_connection(bench, make_request):
    settings, channel, queues = bench
    settings = settings.model_copy(update={"amqp_heartbeat_s": 1})
    calls = []

    def slow(request):
        calls.append(1)
        time.sleep(5)
        return ok(request)

    stop = run_worker(settings, slow)
    send(channel, queues, make_request())
    assert len(results(channel, queues, 1)) == 1
    stop()
    assert len(calls) == 1


def test_worker_reconnects_after_the_broker_was_not_available(bench, make_request):
    settings, channel, queues = bench
    broker_address = pika.URLParameters(URL)
    proxy = Proxy(broker_address.host, broker_address.port)
    url = URL.replace(f"@{broker_address.host}:{broker_address.port}", f"@127.0.0.1:{proxy.port}")
    started = threading.Event()

    def slow(request):
        started.set()
        time.sleep(1)
        return ok(request)

    worker = Worker(settings.model_copy(update={"amqp_url": SecretStr(url)}), slow)
    health = TestClient(create_app(lambda: worker.connected))

    def health_becomes(status):
        deadline = time.monotonic() + 15
        while health.get("/health").status_code != status and time.monotonic() < deadline:
            time.sleep(0.05)
        return health.get("/health").json()

    assert health_becomes(503) == {"status": "error", "broker": "down"}
    threading.Thread(target=worker.run, daemon=True).start()
    assert health_becomes(200) == {"status": "ok", "broker": "up"}
    send(channel, queues, make_request())
    assert started.wait(10)
    proxy.close()
    assert health_becomes(503)["broker"] == "down"
    proxy.open()
    assert health_becomes(200)["broker"] == "up"
    found = results(channel, queues, 1)
    worker.stop()
    proxy.close()
    assert [result.type for result in found] == ["AnalysisCompleted"]


def test_job_that_always_crashes_the_worker_is_set_aside(bench, make_request):
    settings, channel, queues = bench
    send(channel, queues, make_request())
    for _ in range(settings.crash_limit + 1):
        connection = broker.connect(settings)
        crashing = connection.channel()
        assert next(crashing.consume(queues.requests, inactivity_timeout=5))[0] is not None
        connection.close()
    assert len(receive(channel, queues.dlq, 1)) == 1


WORKER = """
import time
from app.analysis.controller.worker import Worker
from app.analysis.domain.contract import AnalysisCompleted
from app.core.config import Settings
def job(request):
    time.sleep(0.2)
    return AnalysisCompleted(
        job_id=request.job_id, evidence_version_id=request.evidence_version_id,
        achievements=[], ocr_pages=[], model_version="fake", duration_ms=0)
Worker(Settings(), job).run()
"""


def test_no_job_is_lost_when_the_worker_is_killed(bench, make_request):
    settings, channel, queues = bench
    env = os.environ | {
        "AMQP_URL": URL,
        "QUEUE_PREFIX": settings.queue_prefix,
        "RETRY_DELAYS_S": ",".join(map(str, DELAYS)),
    }
    sent = [make_request() for _ in range(20)]
    for request in sent:
        send(channel, queues, request)

    first = subprocess.Popen([sys.executable, "-c", WORKER], env=env)
    done = {result.job_id for result in results(channel, queues, 5)}
    first.kill()
    first.wait()
    assert len(done) < 20
    second = subprocess.Popen([sys.executable, "-c", WORKER], env=env)
    try:
        deadline = time.monotonic() + 30
        while len(done) < 20 and time.monotonic() < deadline:
            done |= {result.job_id for result in results(channel, queues, 1, timeout=1)}
    finally:
        second.kill()
        second.wait()
    assert done == {request.job_id for request in sent}
