# AI Service Requirements

## Purpose

An expert opens every evidence file and searches by hand for the criterion it belongs to and the year of the achievement. The service reads the file in advance and suggests the criterion, year, page, and source passage. The expert confirms, changes, or rejects the suggestion. An application can be evaluated without any answer from the service.

## Functional Requirements

| ID | Requirement | How it is checked |
| --- | --- | --- |
| FR-AI-01 | Takes `AnalysisRequested` messages (contract v1) from the queue and checks them | An invalid message goes to the DLQ and the next valid job is processed |
| FR-AI-02 | Reads the text of PDF and DOCX files and keeps the page number | Text and pages match the test files; OCR is not started for pages with a text layer |
| FR-AI-03 | Reads scans and images (PDF, PNG, JPG) in Kazakh, Russian, and English | Median character error rate is at most 5% on 300 dpi scans |
| FR-AI-04 | Suggests the criterion code, year, page, and source passage for each achievement | Targets at the end of this document |
| FR-AI-05 | Returns an empty list if a document has no achievement and does not guess | Empty list for every such document |
| FR-AI-06 | Marks pages that OCR could not read well | At least 90% of unreadable pages and at most 10% of good pages are marked |
| FR-AI-07 | An LLM works behind the same interface and is chosen by configuration | Only `EXTRACTOR` changes; no backend or frontend files change |
| FR-AI-08 | Publishes one outcome for each job: `AnalysisCompleted`, or `AnalysisFailed` with a code | The outcome passes schema v1; repeated messages carry the same `job_id` |
| FR-AI-09 | Retries temporary errors after 1, 5, and 15 minutes; after the third retry the job is failed | `RETRIES_EXHAUSTED` after four attempts, a copy in the DLQ |
| FR-AI-10 | Fails at once with a clear code for unsupported, damaged, or changed files | `UNSUPPORTED_FORMAT`, `UNREADABLE_FILE`, or `CHECKSUM_MISMATCH` after one attempt |
| FR-AI-11 | Keeps the achievement year apart from the issue date of the paper | The achievement year is returned for a certificate with both dates |
| FR-AI-12 | A script compares extraction methods on labelled files | One command creates a JSON report |

## Business Rules

| ID | Rule |
| --- | --- |
| BR-01 | AI never gives points and never chooses winners. The contract rejects a message with a score field |
| BR-02 | An AI suggestion is only a hint. The expert decides |
| BR-03 | Only nine criteria are suggested: I.1, I.2, I.5, I.6, I.7, II.1, II.2, III.1, III.2. University offices confirm I.3, I.4, II.3, and II.4, not the files of the nominee |
| BR-04 | The service returns the year. The backend decides whether it falls within the competition period and the employment period at AITU |

## Quality, Security, and Privacy

| ID | Requirement |
| --- | --- |
| NFR-01 | The result for a file up to 20 MiB is ready in at most 10 minutes (p95); OCR of one page stops after 60 seconds |
| NFR-02 | No job is lost when the process is stopped during work |
| NFR-03 | The backend learns about a failure within 30 minutes |
| NFR-04 | The service needs at most 1 GiB of memory and no GPU |
| NFR-05 | A new extraction method changes only the AI service |
| NFR-06 | The demo and the tests can be started using only the README |
| SEC-01 | Files are read-only and the service cannot leave its storage folder |
| SEC-02 | Real documents are not stored in Git and are not sent to an external LLM without university approval |
| SEC-03 | Logs contain job IDs, times, and error types, but no names or document text |
| SEC-04 | A file is analysed only if its SHA-256 matches the request |
| SEC-05 | The broker is not open to the internet and passwords come from environment variables |

## Files

PDF, DOCX, PNG, and JPG files up to 20 MiB are supported. The client specification also allows DOC, XLS, and XLSX uploads. The service answers `UNSUPPORTED_FORMAT` for them and the expert opens the file by hand.

## What the Service Does Not Do

- It does not access the database or change platform data. The backend saves the result.
- It does not keep documents. A file is read only for processing.
- It does not check authenticity, signatures, or stamps.
- It does not talk to users: it has no interface of its own on the platform.

## Targets

| Measure | Target |
| --- | --- |
| Criterion, F1 | at least 0.80 and higher than the rule-based extractor |
| Year | correct in at least 90% of cases |
| Page | correct in at least 85% of cases |
| Expert time per application | median at most 10 minutes |
| Processing time per file | p95 at most 10 minutes |
| Lost jobs | 0 |
| Answers that match the contract | 100% |

These are targets, not achieved results. The measured values of the first check are in [poc/RESULTS.md](../../../ai-service/poc/RESULTS.md).
