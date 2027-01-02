# AI Service Architecture

Requirements: [requirements.md](requirements.md). Message formats: [contracts.md](contracts.md).

## Place in the System

![Context and containers](../../diagrams/a2/a2_container.png)

The service never talks to users or to the database. Jobs arrive through RabbitMQ and files are read-only. If the service stops, uploading and reviewing applications still work, and the jobs wait in the queue.

## Layers

The code is divided into three domains: `analysis` (job and suggestions), `document` (file and its text), and `health` (state of the service). Inside a domain, calls go in one direction: controller → usecase → repository and client. A use case knows only interfaces; `container.py` supplies the implementations.

| Layer | Content |
| --- | --- |
| `controller` | Taking jobs from RabbitMQ, retries, publishing the result, `/health` |
| `usecase` | Scenarios: file analysis, text reading, extraction methods |
| `domain` | Message contract, document page, interfaces |
| `repository` | Reading a file from the storage and checking its SHA-256 |
| `client` | External programs and libraries: PDF, DOCX, images, Tesseract |

```text
ai-service/app/
  main.py                      start
  container.py                 connects the parts
  core/                        settings and errors
  health/controller/http.py    GET /health
  analysis/
    controller/worker.py       queue worker
    controller/broker.py       queues and publishing
    usecase/pipeline.py        file in, result out
    usecase/extractors/        extractor interface and its implementations
    domain/contract.py         contract v1
  document/
    usecase/text.py            text reading
    client/files.py            PDF, DOCX, images
    client/tesseract.py        image cleaning and OCR
    repository/storage.py      file storage
    domain/                    page and interfaces
```

![Components of the service](../../diagrams/a2/a2_components.png)

## Document Path

```mermaid
flowchart TD
    A["Job from the queue"] --> B["Read the file, check SHA-256"]
    B --> C{"File type"}
    C -->|"DOCX"| D["Text and tables"]
    C -->|"PDF"| E{"At least 30 characters on the page?"}
    C -->|"PNG, JPG"| F["Cleaning and OCR"]
    C -->|"other"| X["AnalysisFailed"]
    E -->|"yes"| G["Text layer"]
    E -->|"no"| F
    D & G & F --> H["Extraction: criterion, year, page, passage"]
    H --> I["AnalysisCompleted"]
```

**Text.** The method is chosen for each PDF page separately, so a document can contain both text and scans. A page without a text layer is drawn at 300 dpi. Noise and shadow are removed before OCR: without this step Tesseract read almost nothing on poor photos. Languages: Kazakh, Russian, English. DOCX has no fixed pages, so the whole document counts as page 1.

**Rule-based extraction.** Each criterion has a set of weighted words in three languages. The criterion with the highest sum is chosen if the sum is at least 3. The year comes from the line nearest to the matched phrase. Lines with an issue date, an order number, or a protocol number are used only if there is no other year. If no words match, the list of achievements is empty.

`EXTRACTOR` selects the extraction method. A new method implements the interface in `extractors/base.py`; the other parts do not change.

## Queues and Failures

![Normal work and failures](../../diagrams/a2/a2_sequence.png)

The service publishes the outcome, waits for the broker to confirm it, and only then acknowledges the job. If the process stops in the middle, RabbitMQ delivers the job again.

| Situation | Behaviour |
| --- | --- |
| Invalid message | A copy in the DLQ; the service takes the next job |
| The file is damaged, changed, or not supported | `AnalysisFailed` after the first attempt |
| Temporary error: storage, OCR longer than 60 seconds, unexpected error | Retries after 1, 5, and 15 minutes, then a copy in the DLQ and `RETRIES_EXHAUSTED` |
| The process is stopped during work | The job is delivered again |
| RabbitMQ is not available | `/health` answers 503, the service reconnects every 3 seconds, and the interrupted job is delivered again |
| A file crashes the process every time | After three repeated deliveries the job goes to the DLQ without an answer |
| OCR takes longer than the heartbeat | The connection is served during the work and stays open |

The reasons are recorded in [ADR-001](../../architecture/adr/ADR-001-retries-and-lost-jobs.md) for retries, [ADR-002](../../architecture/adr/ADR-002-reading-scanned-documents.md) for scans, and [ADR-003](../../architecture/adr/ADR-003-result-delivery.md) for result delivery.

## Deployment

![Deployment](../../diagrams/a2/a2_deployment.png)

The container runs without root rights, mounts the files as read-only, and is limited to 1 GiB of memory. The ports of RabbitMQ and `/health` are open only on the local address. Docker checks `/health` every 10 seconds: 200 means a connection to RabbitMQ, 503 means there is none. The settings are listed in the [service README](../../../ai-service/README.md#settings).
