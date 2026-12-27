# Backend

Java + Spring Boot. Implements authentication, user and role management, and
persistence for competition configuration.

- `src/main/java/` contains application source code.
- `src/main/resources/` contains resources and configuration without secrets.
- `src/main/resources/db/migration/` contains PostgreSQL migrations.
- `src/test/` contains tests.

## Local setup

Use Java 25, Maven, and PostgreSQL 13 or later. Set `DB_URL`, `DB_USERNAME`,
`DB_PASSWORD`, `MICROSOFT_CLIENT_ID`, `MICROSOFT_CLIENT_SECRET`, and
`MICROSOFT_TENANT_ID`, then run `mvn spring-boot:run` from `backend/`.
Flyway applies migrations on startup and Hibernate validates the resulting schema.
The default API base URL is `http://localhost:8080/api`.

| Migration | Tables |
| --- | --- |
| `V1__create_users.sql` | `users` |
| `V2__create_dictionaries.sql` | `dictionaries` |
| `V3__create_competition_config.sql` | Competitions, stages, nominations, eligibility rules, rule sets, criterion blocks, criteria, and criterion applicability |
| `V4__create_user_roles_and_audit.sql` | `user_roles`, `user_audit_logs` |

If a local database already applied the earlier V1, point `DB_URL` at a fresh
database or recreate the disposable local database before startup. The old V1
checksum and schema differ from the current migration. Back up any data you
intend to keep.

## Competition configuration

A competition represents a separate academic period and holds its own stages,
nominations, and rule-set versions. The universal dictionary stores stable
codes for nominations and positions. Each nomination keeps its own copy of the
display title, a passing score, an application flag, and eligibility rules with
JSONB parameters. Translated titles and descriptions use a `LocalizedText` record
with `kk`, `ru`, and `en` fields persisted as JSONB.

Each rule-set version has its own achievement-year range, blocks, and
hierarchical criteria. Criteria reference their parent within the same block.
Explicit rows link a criterion or subcriterion to individual nominations. The
service that writes these links must check that both sides belong to the same
competition. Future publication logic must freeze the published structure and
create independent rows for a new version. Competition administration,
publication, eligibility evaluation, and scoring are planned features.

## User API

Microsoft sign-in creates a global `PARTICIPANT` assignment on account creation.
When signing into an existing account, including an account created in advance
by an administrator, the service uses its current assignments. Accounts without
assignments cannot sign in or access protected endpoints. The service reads
account status and assignments from the database on every protected request,
including requests from existing sessions.

| Endpoint | Access | Success | Description |
| --- | --- | --- | --- |
| `GET /api/me` | Active user with a role | 200 | Current profile and role assignments |
| `GET /api/users` | Global `ADMIN` | 200 | Active users with search, role filter, pagination, and sorting |
| `GET /api/users/{id}` | Global `ADMIN` | 200 | User profile, including blocked users |
| `POST /api/users` | Global `ADMIN` | 201 | Create an account with explicit initial roles |
| `PUT /api/users/{id}` | Global `ADMIN` | 200 | Update name and enabled status |
| `DELETE /api/users/{id}` | Global `ADMIN` | 200 | Block a user and retain their roles and audit history |
| `GET /api/users/{id}/roles` | Global `ADMIN` | 200 | List assignments with their IDs, including for blocked users |
| `POST /api/users/{id}/roles` | Global `ADMIN` | 201 | Grant one assignment and return it |
| `DELETE /api/users/{id}/roles/{roleId}` | Global `ADMIN` | 204 | Revoke the specified assignment and retain its audit history |

A role is one of `ADMIN`, `EXPERT`, or `PARTICIPANT`. A null `competitionId`
represents a global assignment. Both creation endpoints accept a competition
UUID for a scoped assignment and return 404 for a missing or soft-deleted
competition. Global administrative privileges come from global assignments.
User creation requires a nonempty array of distinct assignments and commits
the user, roles, and audit together. The API returns 409 for an assignment
already present in the same scope and for attempts to block or revoke the
global ADMIN role from the last active global administrator. Blocking and
revocation use the same PostgreSQL transaction lock. Audit entries retain the
actor, target, scope, and timestamp after an assignment is revoked.

Use the session cookie obtained through Microsoft sign-in for API calls.

```bash
curl -b cookies.txt 'http://localhost:8080/api/me'
curl -b cookies.txt 'http://localhost:8080/api/users?role=EXPERT&page=0&size=20&sortBy=name&direction=asc'
curl -b cookies.txt -H 'Content-Type: application/json' \
  -d '{"email":"expert@aitu.kz","name":"Expert Name","roles":[{"role":"EXPERT","competitionId":null}]}' \
  'http://localhost:8080/api/users'
curl -b cookies.txt -H 'Content-Type: application/json' \
  -d '{"role":"PARTICIPANT","competitionId":null}' \
  "http://localhost:8080/api/users/$user_id/roles"
```

Profile responses use `roles: [{"role":"EXPERT","competitionId":null}]`.
Role management endpoints include the assignment UUID as `id`. Use it as
`roleId` when revoking the assignment. The role list is empty for an existing
user without roles. A missing or deleted user, or an assignment outside the
specified user's account, returns 404.

The users list includes active accounts without roles when the `role` filter
is absent. When present, the filter matches any assignment of the requested
role, including competition assignments. The response wraps `data` and
`pagination` with `page`, `size`, `totalElements`, and `totalPages`.
Page numbers start at zero. Defaults are page 0, size 20, and descending
`createdAt` sorting.

Controller errors share the following shape. Structural validation fills
`fieldErrors`. Other controller errors use an empty map. Authentication and
authorization errors use Spring Security defaults. A request without a session
redirects to Microsoft sign-in.

```json
{
  "timestamp": "2026-11-29T10:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/users",
  "fieldErrors": {"roles": "At least one role is required"}
}
```

## Tests

From the repository root, run `mvn -f backend/pom.xml test` for the unit and
MockMvc suite. For the PostgreSQL integration suite, start a dedicated test
database, set `AITU_AWARDS_TEST_DB_URL`, `AITU_AWARDS_TEST_DB_USER`, and
`AITU_AWARDS_TEST_DB_PASSWORD`, then run
`mvn -f backend/pom.xml "-Dtest=*IT" test`.
Each integration class creates and removes its own randomly named schema. The
test account needs permission to create schemas in the test database. Use a
separate test database for this suite.
