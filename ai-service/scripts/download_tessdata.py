import argparse
import urllib.request
from pathlib import Path

BASE_URL = "https://github.com/tesseract-ocr/tessdata_fast/raw/4.1.0"
DEFAULT_TARGET = Path(__file__).resolve().parent.parent / "tessdata"


def main() -> None:
    parser = argparse.ArgumentParser(description="Downloads the Tesseract language files.")
    parser.add_argument("--languages", nargs="+", default=["kaz", "rus", "eng"])
    parser.add_argument("--target", type=Path, default=DEFAULT_TARGET)
    args = parser.parse_args()

    args.target.mkdir(parents=True, exist_ok=True)
    for language in args.languages:
        path = args.target / f"{language}.traineddata"
        if path.exists():
            print(f"{path.name}: already present")
            continue
        temporary = path.with_suffix(".part")
        urllib.request.urlretrieve(f"{BASE_URL}/{path.name}", temporary)
        temporary.replace(path)
        print(f"{path.name}: {path.stat().st_size / 1_000_000:.1f} MB")


if __name__ == "__main__":
    main()
