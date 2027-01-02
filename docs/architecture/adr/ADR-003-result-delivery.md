# ADR-003. How suggestions reach the platform

- Status: accepted
- Date: 22 December 2026
- Requirements: FR-AI-01, FR-AI-08, BR-01, BR-02, NFR-05

## Problem

The backend needs the suggestions, but the AI service must not change scores or other business data. Because of ADR-001 the same result can arrive twice.

## Criteria

- AI cannot change scores
- The two parts can be developed separately
- Repeated results do no harm
- Easy to test without the backend

## Options

| Option | Result against the criteria | Choice |
| --- | --- | --- |
| A. Result message with a strict contract; the backend saves it once per job_id | The AI service has no access to the database. It can be tested with a stand-in backend. The backend has to check duplicates. | Selected |
| B. The AI service writes to the platform database | No result queue, but the service gets access to business tables, and every database change can break it. | Rejected |
| C. The AI service calls a REST endpoint of the backend | Clear answer for each call, but the service must handle the backend being down, and a new internal login is needed. | Rejected |

## Decision

Option A. Contract v1 does not accept unknown fields, so a score cannot be added by mistake. The backend stores job_id as a unique value and ignores the second copy.

## Consequences

- The rule “AI gives no points” is checked by code and not only written in a document.
- A new field needs a new contract version or an update on both sides at the same time.
- The database needs small changes (see `docs/diagrams/a2/a2_data.png`). They must be agreed with Vyacheslav Yakupov.
