import pytest
from pydantic import ValidationError

from app.core.config import Settings, is_local_host


def make(**values) -> Settings:
    return Settings(_env_file=None, **values)


def test_defaults_are_safe():
    settings = make()
    assert settings.llm_provider == "mock"
    assert settings.rabbitmq_enabled is False
    assert settings.llm_allow_external is False


def test_environment_variables_are_used(monkeypatch):
    monkeypatch.setenv("AI_MAX_FILE_SIZE_MB", "3")
    monkeypatch.setenv("AI_DOCUMENT_URL_ALLOWED_HOSTS", "minio:9000, Files.local")
    settings = make()
    assert settings.max_file_size == 3 * 1024 * 1024
    assert settings.allowed_document_hosts == {"minio:9000", "files.local"}


@pytest.mark.parametrize(
    ("host", "expected"),
    [
        ("localhost", True),
        ("127.0.0.1", True),
        ("192.168.1.5", True),
        ("ollama", True),
        ("api.example.com", False),
        ("8.8.8.8", False),
        ("", False),
    ],
)
def test_is_local_host(host, expected):
    assert is_local_host(host) is expected


def test_external_llm_needs_explicit_permission():
    external = {
        "llm_provider": "openai_compatible",
        "llm_model": "m",
        "llm_base_url": "https://api.example.com/v1",
    }
    with pytest.raises(ValidationError, match="AI_LLM_ALLOW_EXTERNAL"):
        make(**external)
    allowed = make(**external, llm_allow_external=True, llm_mask_personal_data=False)
    assert allowed.mask_for_llm is True


def test_real_provider_needs_a_model():
    with pytest.raises(ValidationError, match="AI_LLM_MODEL"):
        make(llm_provider="openai_compatible")
