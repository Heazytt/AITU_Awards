import logging
import signal

from app.analysis.controller.worker import Worker
from app.container import build_pipeline
from app.core.config import Settings
from app.health.controller.http import create_app, start_server

log = logging.getLogger("ai-service")


def main() -> None:
    settings = Settings()
    logging.basicConfig(format="%(asctime)s %(levelname)s %(message)s")
    logging.getLogger("pika").setLevel(logging.CRITICAL)
    log.setLevel(settings.log_level)
    pipeline = build_pipeline(settings)
    worker = Worker(settings, pipeline.analyse)
    for stop_signal in (signal.SIGINT, signal.SIGTERM):
        signal.signal(stop_signal, lambda *_: worker.stop())
    start_server(create_app(lambda: worker.connected), settings.health_host, settings.health_port)
    log.info("worker started, extractor %s", pipeline.extractor.version)
    worker.run()
    log.info("worker stopped")


if __name__ == "__main__":
    main()
