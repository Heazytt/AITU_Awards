# AI Service Testing

## Automated Tests

Tools: pytest and ruff. The commands are in the [service README](../../../ai-service/README.md#run-the-tests). Queue tests use a real RabbitMQ and the OCR test uses a real Tesseract. If the program is not available, the test is skipped.

| Test | Scenario | Expected result | Place |
| --- | --- | --- | --- |
| AT-01 | A broken message `{}` before a valid job | The broken one is in the DLQ, the valid one is processed | `test_queue.py` |
| AT-02 | Two-page PDF with a text layer, DOCX with a table | Correct text and pages, OCR not used | `test_text.py` |
| AT-03 | 16 held-out documents as 300 dpi scans | Median character error rate at most 5% | `poc/evaluate.py` |
| AT-05 | Documents without an achievement | Empty list | `test_reference.py`, `poc/evaluate.py` |
| AT-08 | Fields `score`, `points`, `winner`, criterion I.3 | The contract rejects the message | `test_contract.py` |
| AT-09 | A job that fails twice; a job that always fails | Completed on attempt 3; `RETRIES_EXHAUSTED` after four attempts and a copy in the DLQ | `test_queue.py` |
| AT-10 | ZIP, damaged PDF, damaged image, another SHA-256 | The correct error code, no retry | `test_text.py`, `test_pipeline.py`, `test_queue.py` |
| AT-11 | Certificate with a training date and an issue date | The training year | `test_reference.py` |
| AT-13 | The process is killed during work with 20 jobs in the queue | All 20 jobs have a result | `test_queue.py` |
| NFR-02 | RabbitMQ disappears during work and comes back | `/health` answers 503, then 200, and the job has a result | `test_queue.py`, `test_health.py` |
| AT-14 | File key `../secret.txt` | Access is refused | `test_pipeline.py` |

## Manual Check

1. Put made-up files in `ai-service/storage/`.
2. Run `docker compose up -d --build` and `docker compose run --rm demo`.
3. Compare the criterion, year, page, and passage with the content of the files.

## First Quality Check

The question, data, and limits were written in advance in [PROTOCOL.md](../../../ai-service/poc/PROTOCOL.md); the results are in [RESULTS.md](../../../ai-service/poc/RESULTS.md). The check used 24 made-up documents: 8 for development and 16 held out, each as a normal PDF, a good scan, and a poor photo.

Good scans are read as well as normal PDF files. Poor photos are the weak point: the median character error is 29.3% against a limit of 15%. The set is small, so the percentages are only a first signal.

## Final Evaluation

| Rule | Value |
| --- | --- |
| Set | 60 made-up or anonymised files, half of them scans and photos, three languages |
| Split | 24 for development, 36 held out. Variants of one document and similar templates stay in the same part |
| Labels | One person marks the criterion, year, and page; a second person checks them without seeing the answers of the service |
| Run | The held-out part is run once for each extraction method after the settings are frozen |
| Real documents | Not used |

The documents of the first check are already known, so they are not part of the held-out set.
