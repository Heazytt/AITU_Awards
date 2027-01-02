# AI Service Message Contract

The backend and the AI service exchange JSON messages through RabbitMQ. The contract version is 1. Definition in code: [contract.py](../../../ai-service/app/analysis/domain/contract.py). Spring Boot examples: [backend-integration.md](backend-integration.md).

## Queues

| Queue | Direction | Content |
| --- | --- | --- |
| `analysis.requests` | backend → service | `AnalysisRequested` |
| `analysis.results` | service → backend | `AnalysisCompleted` or `AnalysisFailed` |
| `analysis.retry.1`, `.2`, `.3` | internal | The same job waiting 1, 5, or 15 minutes |
| `analysis.dlq` | for a person | Invalid messages, jobs after three retries, and jobs that crashed the process several times |

Messages go to the default exchange (`""`) and the routing key is the queue name. The backend works only with the first two queues.

Queue parameters, if the backend declares them:

| Queue | Parameters |
| --- | --- |
| `analysis.requests` | durable, `x-queue-type=quorum`, `x-delivery-limit=3`, `x-dead-letter-exchange=""`, `x-dead-letter-routing-key=analysis.dlq` |
| `analysis.results` | durable, no arguments |

RabbitMQ answers `PRECONDITION_FAILED` if the parameters differ.

## Request

```json
{
  "type": "AnalysisRequested",
  "schema_version": 1,
  "job_id": "5b0c5c0e-6c0f-4f0e-9a51-0f6f1c1f7a10",
  "evidence_version_id": "0d3d9f0a-51a5-4e0c-8f0b-1a4f0a2a9b11",
  "storage_key": "evidence/0d3d9f0a.pdf",
  "sha256": "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
  "mime_type": "application/pdf",
  "requested_at": "2026-12-28T10:00:00Z"
}
```

| Field | Meaning |
| --- | --- |
| `job_id` | UUID of the job. The backend uses it to recognise a repeated result |
| `evidence_version_id` | UUID of the evidence version, returned unchanged |
| `storage_key` | Path of the file inside the storage, without an address and without `..` |
| `sha256` | File checksum, 64 lowercase characters |
| `mime_type` | `application/pdf`, `application/vnd.openxmlformats-officedocument.wordprocessingml.document`, `image/png`, or `image/jpeg` |
| `requested_at` | Time of sending, optional |

Other fields are not accepted: a message with an extra field goes to the DLQ.

## Successful Result

```json
{
  "type": "AnalysisCompleted",
  "schema_version": 1,
  "job_id": "5b0c5c0e-6c0f-4f0e-9a51-0f6f1c1f7a10",
  "evidence_version_id": "0d3d9f0a-51a5-4e0c-8f0b-1a4f0a2a9b11",
  "achievements": [
    {
      "criterion_code": "II.2",
      "year": 2023,
      "page": 2,
      "passage": "оқу құралы. Астана, 2023. 156 б. ISBN 978-601-00-0000-2"
    }
  ],
  "ocr_pages": [1, 2],
  "model_version": "reference-1",
  "duration_ms": 1546,
  "completed_at": "2026-12-28T10:00:02Z"
}
```

| Field | Meaning |
| --- | --- |
| `achievements` | List of suggestions. An empty list means that no achievement was found |
| `criterion_code` | Block and criterion number: I.1, I.2, I.5, I.6, I.7, II.1, II.2, III.1, III.2 |
| `year` | Achievement year, or `null` if it was not found |
| `page` | Page number starting from 1. Always 1 for DOCX files and images |
| `passage` | Part of the document, up to 600 characters |
| `ocr_pages` | Pages read with OCR |
| `model_version` | Extraction method and version. It is saved with the result |
| `duration_ms`, `completed_at` | Processing time and time of completion |

The result has no fields for points, a decision, or eligibility of the year.

## Failure

```json
{
  "type": "AnalysisFailed",
  "schema_version": 1,
  "job_id": "5b0c5c0e-6c0f-4f0e-9a51-0f6f1c1f7a10",
  "evidence_version_id": "0d3d9f0a-51a5-4e0c-8f0b-1a4f0a2a9b11",
  "error_code": "UNSUPPORTED_FORMAT",
  "detail": "application/zip is not supported",
  "attempts": 1,
  "failed_at": "2026-12-28T10:00:02Z"
}
```

| `error_code` | Reason | What the backend does |
| --- | --- | --- |
| `UNSUPPORTED_FORMAT` | The format is not supported | Shows that the file is checked by hand |
| `UNREADABLE_FILE` | The file is damaged or password-protected, or the key points outside the storage | The same; asks for a new file if needed |
| `CHECKSUM_MISMATCH` | The file does not match `sha256` | Checks the upload and sends a new job |
| `RETRIES_EXHAUSTED` | Four failed attempts: the storage is not available or OCR did not finish in time | Shows that the analysis is not available. The job is kept in `analysis.dlq` |

`detail` is written for a developer and should not be shown to users.

## Guarantees

- Every accepted job gets an outcome. The exception is a file that crashes the process several times. Such a job goes to the DLQ without an answer, so the backend treats a job as failed if there is no outcome for 30 minutes.
- The same outcome can arrive twice. The backend saves it once per `job_id`.
- The order of results is not guaranteed.

## Changing the Contract

Extra fields are rejected on purpose, so a score cannot get into a result. A new field is therefore added on both sides at the same time or together with a new schema version.
