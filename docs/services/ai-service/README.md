# AI Service

A Python service that reads evidence files and suggests the criterion, achievement year, page, and source passage to an expert. It does not give points and does not choose winners.

| Document | Content |
| --- | --- |
| [Requirements](requirements.md) | What the service does and does not do, rules, personal data |
| [Architecture](architecture.md) | Code layers, document path, queues, failures |
| [Message Contract](contracts.md) | RabbitMQ queues, request and result fields, error codes |
| [Connecting the Backend](backend-integration.md) | Step-by-step guide for Spring Boot |
| [Testing](testing.md) | Automated tests, manual check, quality evaluation |

Commands: [ai-service/README.md](../../../ai-service/README.md). Decisions and reasons: [ADRs](../../architecture/adr/). Diagrams: [docs/diagrams/a2/](../../diagrams/a2/).

Russian version: [docs-for-us/services/ai-service/](../../../docs-for-us/services/ai-service/). Update both when something changes.
