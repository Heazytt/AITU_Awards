import ipaddress
from pathlib import Path
from typing import Literal
from urllib.parse import urlsplit

from pydantic import Field, SecretStr, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

SERVICE_ROOT = Path(__file__).resolve().parents[2]


def is_local_host(host: str) -> bool:
    if not host:
        return False
    try:
        address = ipaddress.ip_address(host)
    except ValueError:
        return "." not in host or host == "host.docker.internal"
    return address.is_loopback or address.is_private


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_prefix="AI_", env_file=SERVICE_ROOT / ".env", extra="ignore"
    )

    log_level: Literal["DEBUG", "INFO", "WARNING", "ERROR"] = "INFO"
    ui_enabled: bool = True

    rabbitmq_enabled: bool = False
    rabbitmq_url: SecretStr = SecretStr("amqp://guest:guest@localhost:5672/")
    rabbitmq_prefetch: int = Field(2, ge=1, le=50)
    rabbitmq_retry_seconds: float = Field(5.0, gt=0)

    max_file_size_mb: int = Field(10, ge=1, le=100)
    max_pages: int = Field(50, ge=1)
    document_url_allowed_hosts: str = ""
    download_timeout_seconds: float = Field(30.0, gt=0)

    ocr_languages: str = "rus+kaz+eng"
    tessdata_dir: Path = Path("tessdata")

    default_analyzer: Literal["llm", "rules"] = "llm"
    llm_provider: Literal["mock", "openai_compatible"] = "mock"
    llm_base_url: str = "http://localhost:11434/v1"
    llm_model: str = ""
    llm_api_key: SecretStr = SecretStr("")
    llm_timeout_seconds: float = Field(120.0, gt=0)
    llm_max_chars: int = Field(60_000, ge=1000)
    llm_allow_external: bool = False
    llm_mask_personal_data: bool = True

    @model_validator(mode="after")
    def _check_llm(self) -> "Settings":
        if self.llm_provider == "openai_compatible":
            if not self.llm_model:
                raise ValueError("AI_LLM_MODEL is required for AI_LLM_PROVIDER=openai_compatible")
            if self.llm_is_external and not self.llm_allow_external:
                raise ValueError(
                    "AI_LLM_BASE_URL points outside the local network. "
                    "Set AI_LLM_ALLOW_EXTERNAL=true only after this is approved."
                )
        return self

    @property
    def llm_is_external(self) -> bool:
        return not is_local_host(urlsplit(self.llm_base_url).hostname or "")

    @property
    def mask_for_llm(self) -> bool:
        if self.llm_provider == "mock":
            return False
        return self.llm_is_external or self.llm_mask_personal_data

    @property
    def max_file_size(self) -> int:
        return self.max_file_size_mb * 1024 * 1024

    @property
    def allowed_document_hosts(self) -> set[str]:
        return {h.strip().lower() for h in self.document_url_allowed_hosts.split(",") if h.strip()}

    @property
    def tessdata_path(self) -> Path:
        path = self.tessdata_dir
        return path if path.is_absolute() else SERVICE_ROOT / path
