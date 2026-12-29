import io
import shutil

import pytest
from docx import Document

from app.container import build_reader
from app.core.config import Settings
from app.core.errors import PermanentError
from app.document.usecase.text import DOCX, PDF

SETTINGS = Settings()

needs_tesseract = pytest.mark.skipif(
    shutil.which(SETTINGS.tesseract_cmd) is None, reason="Tesseract is not installed"
)


@pytest.fixture
def reader():
    return build_reader(SETTINGS)


def test_pdf_with_text_layer_is_read_without_ocr(reader, make_pdf):
    data = make_pdf(
        "Первая страница документа с текстом", "Екінші бет: мұнда қазақша мәтін қабаты бар"
    )
    pages = reader.read(data, PDF)
    assert [(page.number, page.used_ocr) for page in pages] == [(1, False), (2, False)]
    assert "қазақша мәтін" in pages[1].text


@needs_tesseract
def test_image_is_read_with_ocr_in_three_languages(reader, make_image):
    image = make_image("Біліктілікті арттыру курсы\nПовышение квалификации\nTraining workshop 2024")
    page = reader.read(image, "image/png")[0]
    assert page.used_ocr
    for phrase in ("Біліктілікті", "Повышение квалификации", "workshop 2024"):
        assert phrase in page.text


def test_docx_text_and_tables_are_read(reader):
    document = Document()
    document.add_paragraph("Методический семинар")
    document.add_table(rows=1, cols=1).cell(0, 0).text = "2024 год"
    buffer = io.BytesIO()
    document.save(buffer)
    text = reader.read(buffer.getvalue(), DOCX)[0].text
    assert "Методический семинар" in text and "2024 год" in text


@pytest.mark.parametrize(
    ("data", "mime", "code"),
    [
        (b"x", "application/zip", "UNSUPPORTED_FORMAT"),
        (b"not a pdf", PDF, "UNREADABLE_FILE"),
        (b"not an image", "image/png", "UNREADABLE_FILE"),
    ],
)
def test_bad_files_fail_permanently(reader, data, mime, code):
    with pytest.raises(PermanentError) as error:
        reader.read(data, mime)
    assert error.value.code == code
