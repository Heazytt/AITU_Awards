from typing import Protocol

from PIL import Image

from app.document.domain.page import Page


class Storage(Protocol):
    def load(self, key: str, sha256: str) -> bytes: ...


class PageReader(Protocol):
    def read(self, data: bytes, mime_type: str) -> list[Page]: ...


class Ocr(Protocol):
    def read(self, image: Image.Image) -> str: ...


class Pdf(Protocol):
    def __len__(self) -> int: ...

    def text(self, number: int) -> str: ...

    def image(self, number: int) -> Image.Image: ...


class FileOpener(Protocol):
    def pdf(self, data: bytes) -> Pdf: ...

    def docx_text(self, data: bytes) -> str: ...

    def image(self, data: bytes) -> Image.Image: ...
