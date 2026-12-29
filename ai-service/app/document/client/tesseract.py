from pathlib import Path

import pytesseract
from PIL import Image, ImageChops, ImageFilter

from app.core.errors import TransientError

LANGUAGES = "kaz+rus+eng"
DPI = 300
TIMEOUT_S = 60
WHITE_LEVEL = 68
CONTRAST_RANGE = 52


def clean(image: Image.Image) -> Image.Image:
    smooth = image.convert("L").filter(ImageFilter.GaussianBlur(1.5))
    small = smooth.resize((max(1, smooth.width // 8), max(1, smooth.height // 8)))
    background = small.filter(ImageFilter.GaussianBlur(6)).resize(smooth.size)
    difference = ImageChops.subtract(smooth, background, scale=1, offset=128)
    return difference.point(
        lambda level: max(0, min(255, 255 * (level - WHITE_LEVEL) // CONTRAST_RANGE))
    )


class TesseractOcr:
    def __init__(self, command: str = "tesseract", tessdata_dir: Path | None = None) -> None:
        pytesseract.pytesseract.tesseract_cmd = command
        self.config = f"--psm 6 --dpi {DPI}"
        if tessdata_dir:
            self.config += f' --tessdata-dir "{tessdata_dir.resolve().as_posix()}"'

    def read(self, image: Image.Image) -> str:
        try:
            return pytesseract.image_to_string(
                clean(image), lang=LANGUAGES, config=self.config, timeout=TIMEOUT_S
            )
        except pytesseract.TesseractNotFoundError as error:
            raise TransientError("Tesseract is not installed") from error
        except pytesseract.TesseractError as error:
            raise TransientError(f"Tesseract stopped with status {error.status}") from error
        except RuntimeError as error:
            raise TransientError(f"OCR did not finish in {TIMEOUT_S} s") from error
