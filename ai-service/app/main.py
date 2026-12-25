import logging

from fastapi import FastAPI

from app.core.config import Settings
from app.health.controller.http import router as health_router


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or Settings()
    logging.basicConfig(level=settings.log_level)
    app = FastAPI(
        title="AITU Awards AI Service",
        description="Hints for experts. The service does not assign scores or select winners.",
        version="0.1.0",
    )
    app.include_router(health_router)
    return app
