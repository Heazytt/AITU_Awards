from fastapi.testclient import TestClient

from app.core.config import Settings
from app.main import create_app


def test_health():
    with TestClient(create_app(Settings(_env_file=None))) as client:
        assert client.get("/health").json() == {"status": "ok"}
