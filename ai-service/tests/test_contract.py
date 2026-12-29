import uuid

import pytest
from pydantic import ValidationError

from app.analysis.domain.contract import Achievement, AnalysisCompleted, result_adapter


def completed() -> dict:
    return {
        "type": "AnalysisCompleted",
        "schema_version": 1,
        "job_id": str(uuid.uuid4()),
        "evidence_version_id": str(uuid.uuid4()),
        "achievements": [{"criterion_code": "I.7", "year": 2025, "page": 1, "passage": "72 hours"}],
        "ocr_pages": [],
        "model_version": "reference-1",
        "duration_ms": 5,
    }


def test_valid_result_is_accepted():
    assert isinstance(result_adapter.validate_python(completed()), AnalysisCompleted)


@pytest.mark.parametrize("field", ["score", "points", "winner"])
def test_score_fields_are_rejected(field):
    in_result = completed() | {field: 5}
    in_achievement = completed()
    in_achievement["achievements"][0][field] = 5
    for message in (in_result, in_achievement):
        with pytest.raises(ValidationError):
            result_adapter.validate_python(message)


@pytest.mark.parametrize("code", ["I.3", "II.3", "IV.1"])
def test_criteria_without_uploaded_evidence_are_rejected(code):
    with pytest.raises(ValidationError):
        Achievement(criterion_code=code, year=2025, page=1, passage="x")


def test_other_schema_version_is_rejected():
    with pytest.raises(ValidationError):
        result_adapter.validate_python(completed() | {"schema_version": 2})
