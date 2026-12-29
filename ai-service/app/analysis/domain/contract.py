from datetime import UTC, datetime
from typing import Annotated, Literal
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, TypeAdapter

CriterionCode = Literal["I.1", "I.2", "I.5", "I.6", "I.7", "II.1", "II.2", "III.1", "III.2"]

ErrorCode = Literal[
    "UNSUPPORTED_FORMAT",
    "CHECKSUM_MISMATCH",
    "UNREADABLE_FILE",
    "RETRIES_EXHAUSTED",
]


def now() -> datetime:
    return datetime.now(UTC)


class Strict(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)


class AnalysisRequested(Strict):
    type: Literal["AnalysisRequested"] = "AnalysisRequested"
    schema_version: Literal[1] = 1
    job_id: UUID
    evidence_version_id: UUID
    storage_key: str = Field(min_length=1)
    sha256: str = Field(pattern=r"^[0-9a-f]{64}$")
    mime_type: str
    requested_at: datetime = Field(default_factory=now)


class Achievement(Strict):
    criterion_code: CriterionCode
    year: int | None = Field(default=None, ge=1950, le=2100)
    page: int = Field(ge=1)
    passage: str = Field(min_length=1, max_length=600)


class AnalysisCompleted(Strict):
    type: Literal["AnalysisCompleted"] = "AnalysisCompleted"
    schema_version: Literal[1] = 1
    job_id: UUID
    evidence_version_id: UUID
    achievements: list[Achievement]
    ocr_pages: list[int]
    model_version: str
    duration_ms: int = Field(ge=0)
    completed_at: datetime = Field(default_factory=now)


class AnalysisFailed(Strict):
    type: Literal["AnalysisFailed"] = "AnalysisFailed"
    schema_version: Literal[1] = 1
    job_id: UUID
    evidence_version_id: UUID
    error_code: ErrorCode
    detail: str = Field(max_length=300)
    attempts: int = Field(ge=1)
    failed_at: datetime = Field(default_factory=now)


Result = Annotated[AnalysisCompleted | AnalysisFailed, Field(discriminator="type")]
result_adapter: TypeAdapter[AnalysisCompleted | AnalysisFailed] = TypeAdapter(Result)
