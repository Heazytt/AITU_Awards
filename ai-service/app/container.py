from app.core.config import Settings
from app.document.client.files import LocalFileOpener
from app.document.client.tesseract import TesseractOcr
from app.document.usecase.text import TextReader


def build_reader(settings: Settings) -> TextReader:
    ocr = TesseractOcr(settings.tesseract_cmd, settings.tessdata_dir)
    return TextReader(LocalFileOpener(), ocr)
