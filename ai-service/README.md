# AI Service

Python worker that reads evidence files and suggests the criterion, year, page and source passage.
It takes jobs from RabbitMQ and sends the results back through RabbitMQ.
AI does not assign official scores or select winners: the message contract has no score fields.

## Current state

| Part | State |
| --- | --- |
| Text from PDF and DOCX, OCR for scans and images (Kazakh, Russian, English) | Works |
| Reference extractor with keyword and date rules | Works, see the [PoC results](poc/RESULTS.md) |
| Queue with retries, dead-letter queue and crash protection | Works |
| Health endpoint and reconnection to the broker | Works |
| Stand-in for the backend | Works |
| Warning for badly read pages, LLM extractor, S3 storage | Planned |

## Run the demo with Docker

Run from the repository root. Docker with Compose is needed. Put PDF, DOCX, PNG or JPG files in
`ai-service/storage/` (this folder is ignored by Git). Do not use real applicants' documents.

```sh
docker compose up -d --build
docker compose run --rm demo
docker compose down
```

`demo` plays the role of the backend: it sends every file of the folder to the service and prints the results.

<http://localhost:8081/health> answers 200 while the service is connected to RabbitMQ and 503 if the broker is not available.

## Run the tests

Needed: Python 3.12 or later, Tesseract with the `kaz`, `rus` and `eng` models, and RabbitMQ.

On Ubuntu 24.04:

```sh
sudo apt install python3-venv tesseract-ocr tesseract-ocr-kaz tesseract-ocr-rus fonts-liberation fonts-dejavu
cd ai-service
python3 -m venv .venv
. .venv/bin/activate
pip install -e ".[dev]"
```

On Windows, in PowerShell:

```powershell
winget install --id UB-Mannheim.TesseractOCR -e
cd ai-service
python -m venv .venv
.venv\Scripts\Activate.ps1
pip install -e ".[dev]"
python -m scripts.download_tessdata
Copy-Item .env.example .env
```

Then set in `ai-service/.env`:

```text
TESSERACT_CMD=C:\Program Files\Tesseract-OCR\tesseract.exe
TESSDATA_DIR=tessdata
```

Start RabbitMQ from the repository root with `docker compose up -d rabbitmq` and set its address in `ai-service/.env`:

```text
AMQP_URL=amqp://aitu:local-only@localhost:5672/%2F
```

Run the checks in `ai-service/`:

```sh
pytest
ruff check .
```

Tests that need RabbitMQ or Tesseract are skipped if the program is not available.
The queue tests use their own queues and delete them afterwards.

## Repeat the PoC

```sh
python -m poc.generate ../data/poc
python -m poc.evaluate ../data/poc dev
python -m poc.evaluate ../data/poc heldout
```

The question, data and limits are in [poc/PROTOCOL.md](poc/PROTOCOL.md). Times depend on the computer.
The published results were measured on Ubuntu 24.04. Other fonts or another version of Tesseract change the OCR numbers.

## Settings

Environment variables or `ai-service/.env`.

| Variable | Default | Meaning |
| --- | --- | --- |
| `AMQP_URL` | `amqp://guest:guest@localhost:5672/%2F` | Broker address |
| `AMQP_HEARTBEAT_S` | `60` | Connection heartbeat |
| `LOG_LEVEL` | `INFO` | `DEBUG`, `INFO`, `WARNING` or `ERROR` |
| `HEALTH_HOST`, `HEALTH_PORT` | `127.0.0.1`, `8081` | Address of `/health` |
| `STORAGE_ROOT` | `storage` | Folder with files, read-only |
| `EXTRACTOR` | `reference` | Extraction method |
| `RETRY_DELAYS_S` | `60,300,900` | Delays before retries 1, 2 and 3. The queues must be deleted before this is changed |
| `CRASH_LIMIT` | `3` | Repeated deliveries after a crash before the job goes to the DLQ. The queues must be deleted before this is changed |
| `TESSERACT_CMD` | `tesseract` | Path to Tesseract if it is not in `PATH` |
| `TESSDATA_DIR` | empty | Folder with language files if it is not the standard one |

## Files

```text
app/
  main.py                      start of the worker and of /health
  container.py                 creates the parts and connects them
  core/                        settings and errors
  health/controller/http.py    GET /health
  analysis/
    controller/worker.py       takes jobs, retries, acknowledges
    controller/broker.py       queues and publishing
    usecase/pipeline.py        file in, result out
    usecase/extractors/        extractor interface and extraction methods
    domain/contract.py         messages between the backend and the service
  document/
    usecase/text.py            text layer first, OCR if there is none
    client/                    PDF, DOCX and image files, Tesseract
    repository/storage.py      read-only storage and SHA-256 check
    domain/                    page and interfaces
stub/demo.py                   stand-in for the backend
poc/                           test documents, measurements and results
tests/                         automated tests
```

Calls go from `controller` to `usecase` and from `usecase` to `repository` and `client` through the interfaces in `domain`.
