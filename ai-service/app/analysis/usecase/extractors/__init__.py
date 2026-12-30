from app.analysis.usecase.extractors.base import Extractor
from app.analysis.usecase.extractors.reference import ReferenceExtractor


def create_extractor(name: str) -> Extractor:
    if name == "reference":
        return ReferenceExtractor()
    raise ValueError(f"unknown extractor: {name}")
