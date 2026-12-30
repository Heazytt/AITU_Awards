import time

from app.analysis.domain.contract import AnalysisCompleted, AnalysisRequested
from app.analysis.usecase.extractors.base import Extractor
from app.document.domain.interfaces import PageReader, Storage


class Pipeline:
    def __init__(self, storage: Storage, reader: PageReader, extractor: Extractor) -> None:
        self.storage = storage
        self.reader = reader
        self.extractor = extractor

    def analyse(self, request: AnalysisRequested) -> AnalysisCompleted:
        started = time.monotonic()
        data = self.storage.load(request.storage_key, request.sha256)
        pages = self.reader.read(data, request.mime_type)
        return AnalysisCompleted(
            job_id=request.job_id,
            evidence_version_id=request.evidence_version_id,
            achievements=self.extractor.extract(pages),
            ocr_pages=[page.number for page in pages if page.used_ocr],
            model_version=self.extractor.version,
            duration_ms=int((time.monotonic() - started) * 1000),
        )
