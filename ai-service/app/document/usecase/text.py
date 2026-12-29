from app.core.errors import PermanentError, TransientError
from app.document.domain.interfaces import FileOpener, Ocr, Pdf
from app.document.domain.page import Page

PDF = "application/pdf"
DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
IMAGES = {"image/png", "image/jpeg"}
MIN_TEXT_LAYER_CHARS = 30


class TextReader:
    def __init__(self, files: FileOpener, ocr: Ocr) -> None:
        self.files = files
        self.ocr = ocr

    def read(self, data: bytes, mime_type: str) -> list[Page]:
        if mime_type not in {PDF, DOCX, *IMAGES}:
            raise PermanentError("UNSUPPORTED_FORMAT", f"{mime_type} is not supported")
        try:
            if mime_type == PDF:
                pdf = self.files.pdf(data)
                return [self._pdf_page(pdf, number) for number in range(1, len(pdf) + 1)]
            if mime_type == DOCX:
                return [Page(1, self.files.docx_text(data), used_ocr=False)]
            return [Page(1, self.ocr.read(self.files.image(data)), used_ocr=True)]
        except (PermanentError, TransientError):
            raise
        except Exception as error:
            raise PermanentError(
                "UNREADABLE_FILE", f"cannot open file: {type(error).__name__}"
            ) from error

    def _pdf_page(self, pdf: Pdf, number: int) -> Page:
        text = pdf.text(number)
        if len("".join(text.split())) >= MIN_TEXT_LAYER_CHARS:
            return Page(number, text, used_ocr=False)
        return Page(number, self.ocr.read(pdf.image(number)), used_ocr=True)
