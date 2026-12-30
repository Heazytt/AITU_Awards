from typing import Protocol

from app.analysis.domain.contract import Achievement
from app.document.domain.page import Page


class Extractor(Protocol):
    version: str

    def extract(self, pages: list[Page]) -> list[Achievement]: ...
