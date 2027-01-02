import argparse
import io
import json
import random
from pathlib import Path

import pypdfium2 as pdfium
from PIL import Image, ImageChops, ImageDraw, ImageFilter
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen.canvas import Canvas

from poc.documents import DOCS, Doc

FONT_FILES = {
    "LiberationSerif-Regular": (
        "/usr/share/fonts/truetype/liberation/LiberationSerif-Regular.ttf",
        "C:/Windows/Fonts/times.ttf",
    ),
    "LiberationSans-Regular": (
        "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
        "C:/Windows/Fonts/arial.ttf",
    ),
    "DejaVuSerif": (
        "/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf",
        "C:/Windows/Fonts/pala.ttf",
    ),
}
FONTS = tuple(FONT_FILES)
VARIANTS = ("text", "scan", "poor")


def register_fonts() -> None:
    for name, candidates in FONT_FILES.items():
        path = next((path for path in candidates if Path(path).exists()), None)
        if path is None:
            raise SystemExit(f"font {name} is not installed")
        pdfmetrics.registerFont(TTFont(name, path))


def text_pdf(doc: Doc, font: str) -> bytes:
    buffer = io.BytesIO()
    canvas = Canvas(buffer, pagesize=A4, invariant=1)
    width, height = A4
    for page in doc.pages:
        y = height - 150
        for index, line in enumerate(page.strip().splitlines()):
            canvas.setFont(font, 18 if index == 0 else 13)
            canvas.drawCentredString(width / 2, y, line)
            y -= 34 if index == 0 else 24
        canvas.showPage()
    canvas.save()
    return buffer.getvalue()


def add_stamp_and_shadow(page: Image.Image, rng: random.Random) -> Image.Image:
    width, height = page.size
    x, y = width * rng.uniform(0.35, 0.65), height * rng.uniform(0.27, 0.36)
    radius = width * 0.11
    draw = ImageDraw.Draw(page)
    for ring in (radius, radius * 0.72):
        box = (x - ring, y - ring, x + ring, y + ring)
        draw.ellipse(box, outline=90, width=max(2, width // 300))
    page = page.filter(ImageFilter.GaussianBlur(0.9))
    shadow = Image.linear_gradient("L").rotate(90).resize(page.size)
    return ImageChops.multiply(page, shadow.point(lambda level: 130 + level * 125 // 255))


def add_noise(page: Image.Image, sigma: float, rng: random.Random) -> Image.Image:
    levels = (min(255, max(0, int(rng.gauss(128, sigma)))) for _ in range(256 * 256))
    tile = Image.frombytes("L", (256, 256), bytes(levels))
    noise = Image.new("L", page.size)
    for x in range(0, page.width, 256):
        for y in range(0, page.height, 256):
            noise.paste(tile, (x, y))
    return ImageChops.add(page, noise, scale=1, offset=-128)


def degrade(page: Image.Image, variant: str, rng: random.Random) -> Image.Image:
    tilt, sigma = (0.5, 12) if variant == "scan" else (2.5, 14)
    page = page.convert("L")
    if variant == "poor":
        page = add_stamp_and_shadow(page, rng)
    page = page.rotate(rng.uniform(-tilt, tilt), Image.Resampling.BICUBIC, fillcolor=255)
    return add_noise(page, sigma, rng)


def scanned_pdf(source: bytes, variant: str, rng: random.Random) -> bytes:
    dpi, quality = (300, 85) if variant == "scan" else (110, 45)
    pages = [
        degrade(page.render(scale=dpi / 72).to_pil(), variant, rng)
        for page in pdfium.PdfDocument(source)
    ]
    buffer = io.BytesIO()
    pages[0].save(
        buffer,
        "PDF",
        resolution=dpi,
        quality=quality,
        save_all=True,
        append_images=pages[1:],
    )
    return buffer.getvalue()


def build(doc: Doc, variant: str) -> bytes:
    source = text_pdf(doc, FONTS[DOCS.index(doc) % len(FONTS)])
    if variant == "text":
        return source
    return scanned_pdf(source, variant, random.Random(f"{doc.id}-{variant}"))


def main() -> None:
    parser = argparse.ArgumentParser(description="Builds the PoC files from documents.py.")
    parser.add_argument("out", type=Path)
    out = parser.parse_args().out
    register_fonts()
    labels = []
    for doc in DOCS:
        folder = out / doc.split
        folder.mkdir(parents=True, exist_ok=True)
        for variant in VARIANTS:
            name = f"{doc.id}-{variant}.pdf"
            (folder / name).write_bytes(build(doc, variant))
            labels.append(
                {
                    "file": f"{doc.split}/{name}",
                    "doc": doc.id,
                    "split": doc.split,
                    "variant": variant,
                    "lang": doc.lang,
                    "code": doc.code,
                    "year": doc.year,
                    "page": doc.page,
                }
            )
    text = json.dumps(labels, ensure_ascii=False, indent=1)
    (out / "labels.json").write_text(text, encoding="utf-8")
    print(f"{len(labels)} files in {out}")


if __name__ == "__main__":
    main()
