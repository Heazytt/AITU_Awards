import json
import os
import socket
import subprocess
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.request import urlopen

import pytest
from fastapi.testclient import TestClient

from app.core.config import SERVICE_ROOT
from app.health.controller.http import create_app


@pytest.mark.parametrize(
    ("available", "status", "body"),
    [
        (True, 200, {"status": "ok", "broker": "up"}),
        (False, 503, {"status": "error", "broker": "down"}),
    ],
)
def test_health(available, status, body):
    response = TestClient(create_app(lambda: available)).get("/health")
    assert (response.status_code, response.json()) == (status, body)


def free_port() -> int:
    with socket.create_server(("127.0.0.1", 0)) as server:
        return server.getsockname()[1]


@pytest.fixture
def service_without_broker():
    port = free_port()
    env = os.environ | {
        "AMQP_URL": f"amqp://guest:guest@127.0.0.1:{free_port()}/%2F",
        "HEALTH_PORT": str(port),
    }
    process = subprocess.Popen([sys.executable, "-m", "app.main"], cwd=SERVICE_ROOT, env=env)
    yield process, f"http://127.0.0.1:{port}/health"
    process.kill()
    process.wait()


def wait_for_error(url: str) -> dict:
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        try:
            urlopen(url, timeout=5).close()
        except HTTPError as error:
            with error:
                return {"code": error.code} | json.load(error)
        except URLError:
            time.sleep(0.1)
    raise TimeoutError


def test_service_without_broker_answers_with_an_error_and_stops_when_asked(service_without_broker):
    process, url = service_without_broker
    assert wait_for_error(url) == {"code": 503, "status": "error", "broker": "down"}
    process.terminate()
    code = process.wait(10)
    if os.name == "posix":
        assert code == 0
