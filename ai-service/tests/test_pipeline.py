import pytest

from app.analysis.usecase.extractors import create_extractor
from app.container import build_pipeline
from app.core.config import Settings
from app.core.errors import PermanentError, TransientError
from app.document.repository.storage import LocalStorage


@pytest.fixture
def pipeline(tmp_path):
    return build_pipeline(Settings(storage_root=tmp_path, extractor="reference"))


def test_file_to_result(tmp_path, pipeline, make_pdf, make_request):
    data = make_pdf(
        "Титульный лист документа\nРеспублика Казахстан, город Астана",
        "Курс повышения квалификации, 72 часа\nмарт 2025 года, город Астана",
    )
    (tmp_path / "file.pdf").write_bytes(data)
    request = make_request(data)
    result = pipeline.analyse(request)
    found = result.achievements[0]
    assert result.job_id == request.job_id
    assert (found.criterion_code, found.year, found.page) == ("I.7", 2025, 2)


def test_changed_file_is_rejected(tmp_path, pipeline, make_request):
    (tmp_path / "file.pdf").write_bytes(b"changed")
    with pytest.raises(PermanentError) as error:
        pipeline.analyse(make_request(b"original"))
    assert error.value.code == "CHECKSUM_MISMATCH"


def test_storage_does_not_leave_its_folder(tmp_path):
    with pytest.raises(PermanentError):
        LocalStorage(tmp_path / "evidence").read("../secret.txt")


def test_missing_file_can_be_retried(tmp_path):
    with pytest.raises(TransientError):
        LocalStorage(tmp_path).read("not-there-yet.pdf")


def test_unknown_extractor_is_refused():
    with pytest.raises(ValueError, match="unknown extractor"):
        create_extractor("magic")
