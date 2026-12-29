from dataclasses import dataclass


@dataclass(frozen=True)
class Page:
    number: int
    text: str
    used_ocr: bool
