import io

import pypdfium2 as pdfium
from docx import Document
from PIL import Image
from pypdf import PdfReader

RENDER_DPI = 300


class PdfFile:
    def __init__(self, data: bytes) -> None:
        self.data = data
        self.pages = PdfReader(io.BytesIO(data)).pages
        self.document: pdfium.PdfDocument | None = None

    def __len__(self) -> int:
        return len(self.pages)

    def text(self, number: int) -> str:
        return self.pages[number - 1].extract_text() or ""

    def image(self, number: int) -> Image.Image:
        self.document = self.document or pdfium.PdfDocument(self.data)
        return self.document[number - 1].render(scale=RENDER_DPI / 72).to_pil()


class LocalFileOpener:
    def pdf(self, data: bytes) -> PdfFile:
        return PdfFile(data)

    def docx_text(self, data: bytes) -> str:
        document = Document(io.BytesIO(data))
        lines = [paragraph.text for paragraph in document.paragraphs]
        for table in document.tables:
            lines += [" ".join(cell.text for cell in row.cells) for row in table.rows]
        return "\n".join(lines)

    def image(self, data: bytes) -> Image.Image:
        return Image.open(io.BytesIO(data))
