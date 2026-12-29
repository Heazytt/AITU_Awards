import hashlib
import io
import uuid
from pathlib import Path

import pytest
from PIL import Image, ImageDraw, ImageFont
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen.canvas import Canvas

from app.analysis.domain.contract import AnalysisRequested

FONTS = (
    "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
    "/Library/Fonts/Arial Unicode.ttf",
    "C:/Windows/Fonts/arial.ttf",
)
FONT = next((path for path in FONTS if Path(path).exists()), FONTS[0])


@pytest.fixture
def make_pdf():
    pdfmetrics.registerFont(TTFont("Test", FONT))

    def build(*pages: str) -> bytes:
        buffer = io.BytesIO()
        canvas = Canvas(buffer, pagesize=A4)
        for page in pages:
            canvas.setFont("Test", 14)
            for index, line in enumerate(page.splitlines()):
                canvas.drawString(70, 750 - 26 * index, line)
            canvas.showPage()
        canvas.save()
        return buffer.getvalue()

    return build


@pytest.fixture
def make_image():
    def build(text: str) -> bytes:
        image = Image.new("L", (1700, 900), 255)
        font = ImageFont.truetype(FONT, 48)
        ImageDraw.Draw(image).multiline_text((120, 120), text, fill=0, font=font, spacing=30)
        buffer = io.BytesIO()
        image.save(buffer, "PNG")
        return buffer.getvalue()

    return build


@pytest.fixture
def make_request():
    def build(
        data: bytes = b"x", key: str = "file.pdf", mime: str = "application/pdf"
    ) -> AnalysisRequested:
        return AnalysisRequested(
            job_id=uuid.uuid4(),
            evidence_version_id=uuid.uuid4(),
            storage_key=key,
            sha256=hashlib.sha256(data).hexdigest(),
            mime_type=mime,
        )

    return build
