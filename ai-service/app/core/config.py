from pathlib import Path
from typing import Annotated, Literal

from pydantic import Field, SecretStr, field_validator
from pydantic_settings import BaseSettings, NoDecode, SettingsConfigDict

SERVICE_ROOT = Path(__file__).resolve().parents[2]


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=SERVICE_ROOT / ".env", env_ignore_empty=True, extra="ignore", frozen=True
    )

    log_level: Literal["DEBUG", "INFO", "WARNING", "ERROR"] = "INFO"

    amqp_url: SecretStr = SecretStr("amqp://guest:guest@localhost:5672/%2F")
    amqp_heartbeat_s: int = Field(60, ge=1)
    queue_prefix: str = ""
    retry_delays_s: Annotated[tuple[float, ...], NoDecode] = (60, 300, 900)
    crash_limit: int = Field(3, ge=1)
    health_host: str = "127.0.0.1"
    health_port: int = Field(8081, ge=0, le=65535)

    storage_root: Path = Path("storage")
    extractor: str = "reference"

    tesseract_cmd: str = "tesseract"
    tessdata_dir: Path | None = None

    @field_validator("retry_delays_s", mode="before")
    @classmethod
    def split_delays(cls, value: object) -> object:
        return value.split(",") if isinstance(value, str) else value
