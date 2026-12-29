from app.core.config import Settings


def test_variables_are_read_from_the_environment(monkeypatch):
    monkeypatch.setenv("RETRY_DELAYS_S", "1,2.5,3")
    monkeypatch.setenv("QUEUE_PREFIX", "test.")
    settings = Settings(_env_file=None)
    assert settings.retry_delays_s == (1, 2.5, 3)
    assert settings.queue_prefix == "test."


def test_empty_variable_means_the_default(monkeypatch):
    monkeypatch.setenv("CRASH_LIMIT", "")
    assert Settings(_env_file=None).crash_limit == 3


def test_password_is_not_printed(monkeypatch):
    monkeypatch.setenv("AMQP_URL", "amqp://user:password@localhost/")
    assert "password" not in repr(Settings(_env_file=None))
