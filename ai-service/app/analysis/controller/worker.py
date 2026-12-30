import logging
import threading
from collections.abc import Callable
from concurrent.futures import Future, ThreadPoolExecutor

from pika.adapters.blocking_connection import BlockingConnection
from pika.exceptions import AMQPError
from pydantic import ValidationError

from app.analysis.controller import broker
from app.analysis.domain.contract import AnalysisCompleted, AnalysisFailed, AnalysisRequested
from app.core.config import Settings
from app.core.errors import PermanentError

log = logging.getLogger("ai-service")
Analyse = Callable[[AnalysisRequested], AnalysisCompleted]
RECONNECT_DELAY_S = 3


class Worker:
    def __init__(self, settings: Settings, analyse: Analyse) -> None:
        self.settings = settings
        self.analyse = analyse
        self.connection: BlockingConnection | None = None
        self.pool = ThreadPoolExecutor(max_workers=1)
        self.stopping = threading.Event()

    @property
    def connected(self) -> bool:
        return self.connection is not None and self.connection.is_open

    def stop(self) -> None:
        self.stopping.set()

    def run(self) -> None:
        while not self.stopping.is_set():
            try:
                self._consume()
            except (AMQPError, OSError) as error:
                log.error("no connection to the broker: %r", error)
                self.stopping.wait(RECONNECT_DELAY_S)

    def _consume(self) -> None:
        with broker.connect(self.settings) as connection:
            self.channel, self.queues = broker.open_channel(connection, self.settings)
            self.channel.basic_qos(prefetch_count=1)
            self.connection = connection
            log.info("connected to the broker, waiting for jobs")
            for method, properties, body in self.channel.consume(
                self.queues.requests, inactivity_timeout=0.5
            ):
                if self.stopping.is_set():
                    break
                if method is None:
                    continue
                attempt = int((properties.headers or {}).get(broker.ATTEMPT_HEADER, 1))
                self._handle(body, attempt)
                self.channel.basic_ack(method.delivery_tag)
            self.channel.cancel()

    def _handle(self, body: bytes, attempt: int) -> None:
        try:
            request = AnalysisRequested.model_validate_json(body)
        except ValidationError as error:
            log.error("invalid request moved to DLQ: %d problems", error.error_count())
            broker.publish(self.channel, self.queues.dlq, body, attempt)
            return
        try:
            result = self._wait(self.pool.submit(self.analyse, request))
        except PermanentError as error:
            self._fail(request, error.code, error.detail, attempt)
        except AMQPError:
            raise
        except Exception as error:
            self._retry(request, body, attempt, error)
        else:
            self._publish_result(result)
            log.info("job %s completed in %d ms", request.job_id, result.duration_ms)

    def _wait(self, future: Future[AnalysisCompleted]) -> AnalysisCompleted:
        while not future.done():
            self.connection.process_data_events(time_limit=0.05)
        return future.result()

    def _retry(
        self, request: AnalysisRequested, body: bytes, attempt: int, error: Exception
    ) -> None:
        log.warning("job %s attempt %d: %s", request.job_id, attempt, type(error).__name__)
        if attempt <= len(self.queues.retries):
            broker.publish(self.channel, self.queues.retries[attempt - 1], body, attempt + 1)
            return
        broker.publish(self.channel, self.queues.dlq, body, attempt)
        self._fail(request, "RETRIES_EXHAUSTED", type(error).__name__, attempt)

    def _fail(self, request: AnalysisRequested, code: str, detail: str, attempts: int) -> None:
        log.warning("job %s failed: %s", request.job_id, code)
        self._publish_result(
            AnalysisFailed(
                job_id=request.job_id,
                evidence_version_id=request.evidence_version_id,
                error_code=code,
                detail=detail[:300],
                attempts=attempts,
            )
        )

    def _publish_result(self, result: AnalysisCompleted | AnalysisFailed) -> None:
        broker.publish(self.channel, self.queues.results, result.model_dump_json().encode())
