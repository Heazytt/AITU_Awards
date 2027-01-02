# Diagrams

All diagram labels in this directory are in English. Matching Russian versions are in [docs-for-us/diagrams/](../../docs-for-us/diagrams/).

## Available diagrams

- [Role-based application flow](bpmn/application-process.mmd) - Microsoft sign-in, faculty, expert, administrator, and automatic processing layers.
- [Database ERD](erd/erd.mmd) and [SVG export](exports/ERD.svg) cover the current tables for users, roles, audit, and competition configuration. Shaded entities represent planned modules.

## Directory conventions

- bpmn/ - process diagrams. The current Mermaid flowchart is a role-based user flow, not a formal BPMN 2.0 model. Store formal editor-generated BPMN models as .bpmn files.
- erd/ - entity relationship diagrams.
- uml/ - use case, component, and sequence diagrams to be added later.
- context/ - system context diagrams to be added later.
- exports/ - SVG and PNG files for presentations.

Save Mermaid code in .mmd files without Markdown code fences. Use matching base names for source and exported files, for example erd/database.mmd and exports/database.svg.

Flyway migrations define the current PostgreSQL schema. When implementing the planned modules, enforce one application per applicant and competition, consistent competition and rule-set references, and one current evaluation revision per expert assignment. The Microsoft Entra tenant and object UUIDs identify a linked user account.
