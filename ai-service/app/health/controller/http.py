import threading
from collections.abc import Callable

import uvicorn
from fastapi import FastAPI, Response


def create_app(broker_available: Callable[[], bool]) -> FastAPI:
    app = FastAPI(
        title="AITU Awards AI Service",
        description="Hints for experts. The service does not assign scores or select winners.",
        version="0.1.0",
    )

    @app.get("/health", summary="The service is running and connected to the broker")
    def health(response: Response) -> dict[str, str]:
        if broker_available():
            return {"status": "ok", "broker": "up"}
        response.status_code = 503
        return {"status": "error", "broker": "down"}

    return app


def start_server(app: FastAPI, host: str, port: int) -> None:
    server = uvicorn.Server(uvicorn.Config(app, host=host, port=port, log_level="warning"))
    threading.Thread(target=server.run, daemon=True).start()
