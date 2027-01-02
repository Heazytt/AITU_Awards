# PoC results

Run on 22 December 2026: Tesseract 5.3.4, Python 3.12.3, 4 CPU cores at 2.1 GHz, no GPU.
Full data: [heldout.json](results/heldout.json) and [dev.json](results/dev.json).

| ID | Measure | Threshold | Held-out result | Outcome |
| --- | --- | --- | --- | --- |
| P1 | Median CER, `scan` | 5% | 0.0% | Passed |
| P1 | Median CER, `poor` | 15% | 29.3% | **Failed** |
| P2 | Correct criterion, `scan` + `poor` | 70% | 23/32 (71.9%) | Passed |
| P3 | Correct year, `scan` + `poor` | 80% | 16/28 (57.1%) | **Failed** |
| P4 | Correct page, `scan` + `poor` | 85% | 19/28 (67.9%) | **Failed** |
| P5 | Time per file, p95 | 60 s | 2.1 s | Passed |
| P6 | Lost jobs after killing the worker | 0 of 20 | 0 of 20 | Passed |

P6 is the test `test_no_job_is_lost_when_the_worker_is_killed` in `tests/test_queue.py`. Its jobs are artificial and take 0.2 s.

## Development history

- The first `poor` variant (150 dpi, light noise) was read almost without errors, so it was too easy.
  It was made harder before the held-out run: 110 dpi, a shadow and a stamp.
- On this harder variant Tesseract read almost nothing (CER about 100% on the 8 development documents).
- Removing noise and shadow and using page mode 6 lowered the median CER on development photos to 19.1%.
  Straightening the page did not help and was not kept.
- The held-out files were run once after that. Nothing was changed afterwards.

## Findings

- Good scans give the same answers as PDF files with text, so the remaining mistakes there come from the rules.
- `h14` and `h15` use words that the rules do not know. In `h12` the rules take 2025 from "2024-2025" instead of 2024.
- All 9 wrong criterion answers on `scan` and `poor` were empty answers. No wrong criterion was suggested.

## Limitations

The documents are made up, short and typed, and the rules have the same author. There are no tables, handwriting or
real stamps. 16 held-out documents are enough only for a first signal. These documents are now known and must not be
used as held-out data again.
