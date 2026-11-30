# Backend

Java + Spring Boot. Handles authentication and access control, applications, expert assignments, evaluations, deterministic eligibility checks, and reports.

- src/main/java/ - application source code.
- src/main/resources/ - resources and configuration without secrets.
- src/main/resources/db/migration/ - PostgreSQL migrations.
- src/test/ - tests.

## Local setup

Use Java 25, Maven, and PostgreSQL. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`,
`MICROSOFT_CLIENT_ID`, `MICROSOFT_CLIENT_SECRET`, and `MICROSOFT_TENANT_ID`, then run
`mvn spring-boot:run` from `backend/`. Flyway applies the user migrations on startup.
The default API base URL is `http://localhost:8080/api`.

## User API

Microsoft login creates a user with the `PARTICIPANT` role on first sign-in. An
administrator can create a user in advance using an email, name, and role; the
Microsoft identity is linked to that record when the same email signs in. The
application role comes from the database, not from Microsoft claims.

| Endpoint | Access | Description |
| --- | --- | --- |
| `GET /api/me` | Signed-in user | Current profile |
| `GET /api/users` | `ADMIN` | Active users with search, role filter, pagination, and sorting |
| `GET /api/users/{id}` | `ADMIN` | User by ID, including deactivated users |
| `POST /api/users` | `ADMIN` | Create a user before Microsoft sign-in |
| `PUT /api/users/{id}` | `ADMIN` | Update name, role, and enabled status |
| `DELETE /api/users/{id}` | `ADMIN` | Deactivate a user while preserving history |

Use the session cookie obtained through Microsoft login for API calls. Examples:

```bash
curl -b cookies.txt 'http://localhost:8080/api/me'
curl -b cookies.txt 'http://localhost:8080/api/users?search=aitu&role=EXPERT&page=0&size=20&sortBy=name&direction=asc'
curl -b cookies.txt -H 'Content-Type: application/json' \
  -d '{"email":"expert@aitu.kz","name":"Expert Name","role":"EXPERT"}' \
  'http://localhost:8080/api/users'
```

The list response contains `data` and `pagination` with `page`, `size`,
`totalElements`, and `totalPages`. Page numbers start at zero. By default the
API uses page `0`, size `20`, and descending `createdAt` sorting. Role and status
changes are stored in `user_audit_logs`. The last active administrator cannot
be demoted or deactivated. Email format is validated, but the domain is not
restricted at this stage.
Access checks read the current role and status from the database on every
protected request, so role changes and deactivation take effect for existing
sessions on the next request.

Controller errors use the same response shape, including unexpected failures
returned as `500`. Validation errors include the affected fields in
`fieldErrors`; for other errors it is empty. Authentication and authorization
errors use Spring Security defaults.

```json
{
  "timestamp": "2026-11-29T10:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/users",
  "fieldErrors": {"email": "Email must be valid"}
}
```
