from app.analysis.usecase.extractors import create_extractor
from app.analysis.usecase.pipeline import Pipeline
from app.core.config import Settings
from app.document.client.files import LocalFileOpener
from app.document.client.tesseract import TesseractOcr
from app.document.repository.storage import LocalStorage
from app.document.usecase.text import TextReader


def build_reader(settings: Settings) -> TextReader:
    ocr = TesseractOcr(settings.tesseract_cmd, settings.tessdata_dir)
    return TextReader(LocalFileOpener(), ocr)


def build_pipeline(settings: Settings) -> Pipeline:
    return Pipeline(
        storage=LocalStorage(settings.storage_root),
        reader=build_reader(settings),
        extractor=create_extractor(settings.extractor),
    )
