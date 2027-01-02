import argparse
import json
import math
import os
import platform
import statistics
import time
from collections import Counter
from datetime import UTC, datetime
from pathlib import Path

import pytesseract

from app.analysis.usecase.extractors.reference import ReferenceExtractor
from app.container import build_reader
from app.core.config import Settings
from app.document.usecase.text import PDF
from poc.documents import DOCS

KAZAKH = set("әғқңөұүһі")


def squash(text: str) -> str:
    return " ".join(text.split())


def edit_distance(a: str, b: str) -> int:
    row = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        previous, row[0] = row[0], i
        for j, cb in enumerate(b, 1):
            previous, row[j] = row[j], min(row[j] + 1, row[j - 1] + 1, previous + (ca != cb))
    return row[-1]


def letters_found(truth: str, read: str) -> tuple[int, int]:
    want = Counter(letter for letter in truth.lower() if letter in KAZAKH)
    got = Counter(letter for letter in read.lower() if letter in KAZAKH)
    return sum(min(count, got[letter]) for letter, count in want.items()), sum(want.values())


def p95(values: list[float]) -> float:
    return sorted(values)[math.ceil(0.95 * len(values)) - 1]


def summary(rows: list[dict]) -> dict:
    positive = [row for row in rows if row["code"]]
    cers = [row["cer"] for row in rows]
    code_correct = sum(row["got_code"] == row["code"] for row in rows)
    year_correct = sum(row["got_year"] == row["year"] for row in positive)
    page_correct = sum(row["got_page"] == row["page"] for row in positive)
    return {
        "files": len(rows),
        "median_cer": round(statistics.median(cers), 4),
        "max_cer": round(max(cers), 4),
        "code_correct": f"{code_correct}/{len(rows)}",
        "year_correct": f"{year_correct}/{len(positive)}",
        "page_correct": f"{page_correct}/{len(positive)}",
        "p95_seconds": round(p95([row["seconds"] for row in rows]), 2),
    }


def measure(folder: Path, split: str) -> dict:
    truth = {doc.id: squash(" ".join(doc.pages)) for doc in DOCS}
    reader = build_reader(Settings())
    extractor = ReferenceExtractor()
    rows = []
    for label in json.loads((folder / "labels.json").read_text(encoding="utf-8")):
        if label["split"] != split:
            continue
        data = (folder / label["file"]).read_bytes()
        expected = truth[label["doc"]]
        started = time.perf_counter()
        pages = reader.read(data, PDF)
        found = extractor.extract(pages)
        seconds = time.perf_counter() - started
        read = squash(" ".join(page.text for page in pages))
        first = found[0] if found else None
        rows.append(
            label
            | {
                "got_code": first and first.criterion_code,
                "got_year": first and first.year,
                "got_page": first and first.page,
                "passage": first and first.passage,
                "cer": round(edit_distance(expected, read) / len(expected), 4),
                "kazakh_letters": list(letters_found(expected, read)),
                "seconds": round(seconds, 2),
            }
        )

    scanned = [row for row in rows if row["variant"] != "text"]
    groups = {
        variant: summary([row for row in rows if row["variant"] == variant])
        for variant in ("text", "scan", "poor")
    }
    groups["scan+poor"] = summary(scanned)
    for lang in ("kk", "ru", "en"):
        groups[f"scan+poor {lang}"] = summary([row for row in scanned if row["lang"] == lang])
    return {
        "split": split,
        "run_at": datetime.now(UTC).isoformat(timespec="seconds"),
        "tesseract": str(pytesseract.get_tesseract_version()),
        "python": platform.python_version(),
        "cpus": os.cpu_count(),
        "extractor": extractor.version,
        "groups": groups,
        "files": rows,
    }


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Runs text extraction and the reference extractor over one split."
    )
    parser.add_argument("data", type=Path)
    parser.add_argument("split", choices=["dev", "heldout"])
    parser.add_argument("--out", type=Path)
    args = parser.parse_args()

    report = measure(args.data, args.split)
    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    for name, group in report["groups"].items():
        print(name, group)
    for row in report["files"]:
        want = (row["code"], row["year"], row["page"])
        got = (row["got_code"], row["got_year"], row["got_page"])
        if got != want:
            print("MISS", row["file"], "want", *want, "got", *got, "cer", row["cer"])


if __name__ == "__main__":
    main()
