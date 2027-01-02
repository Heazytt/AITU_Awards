# PoC protocol

Written before the held-out run.

**Question.** Can Tesseract (kaz, rus, eng) with simple rules, on a CPU only, read scanned evidence well enough
to suggest the criterion, year and page, and does the queue keep every job when the worker is killed?

**Data.** 24 made-up documents (8 Kazakh, 8 Russian, 8 English) in `documents.py`; no real people or files.
8 documents are for development and 16 are held out. Each document is produced in three variants:
`text` (PDF with a text layer), `scan` (300 dpi, slight tilt and noise) and `poor` (like a phone
photo: 110 dpi, up to 2.5 degrees of tilt, noise, blur, a shadow and a round stamp over the text). Variants of one document always stay in the same split.

**Rules.** OCR settings and keyword rules may be changed only on the development split. The held-out split is
run once after that, and its first result is reported whatever it is.

| ID | Measure | Threshold |
| --- | --- | --- |
| P1 | Median character error rate (CER) of OCR | at most 5% on `scan`, at most 15% on `poor` |
| P2 | Correct criterion on `scan` + `poor` (a document with no achievement must return nothing) | at least 70% |
| P3 | Correct year on `scan` + `poor` | at least 80% |
| P4 | Correct page on `scan` + `poor` | at least 85% |
| P5 | Processing time per file, p95 | at most 60 s |
| P6 | Jobs lost out of 20 when the worker is killed during a job | 0 |

P3 and P4 are counted over documents that contain an achievement. A missing answer counts as wrong.
CER is the edit distance divided by the length of the true text, after joining whitespace.
