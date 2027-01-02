# ADR-002. Reading scanned documents

- Status: accepted
- Date: 22 December 2026
- Requirements: FR-AI-02, FR-AI-03, FR-AI-06, NFR-01, NFR-04, SEC-02; risk RK-01

## Problem

Many evidence files are scans or photos. Both extractors depend on the text, so bad text cannot be fixed later. There is no GPU and no budget, and files contain personal data.

## Criteria

- Quality in Kazakh, Russian and English
- Personal data stays on our server
- Time per page on a CPU
- Cost

## Options

| Option | Result against the criteria | Choice |
| --- | --- | --- |
| A. Use the text layer if there is one; otherwise clean the image and run Tesseract | Free and local. Error 0.0% on good scans and 29.3% on poor photos in the PoC. | Selected |
| B. Run Tesseract on every page without cleaning | Less code, but it is slower, and on poor development photos it read almost nothing (error about 100%). | Rejected |
| C. Paid cloud OCR | Probably better on photos, but it costs money and sends personal data outside. Not tested. | Rejected now |

## Decision

Option A. A page with fewer than 30 characters of text is drawn at 300 dpi, the noise and shadow are removed, and Tesseract reads it with the kaz, rus and eng models.

## Consequences

- Good scans are read as well as normal PDF files.
- Poor photos are still a problem, so a warning for bad pages was added (FR-AI-06).
- A page with a small text layer and a large picture is not read by OCR. This case has to be tested in Week 7.
- Option C can be opened again if the university approves an external service.
