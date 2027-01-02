# Backend

Java + Spring Boot. Implements authentication, user and role management, and
persistence for competition configuration.

- `src/main/java/` contains application source code.
- `src/main/resources/` contains resources and configuration without secrets.
- `src/main/resources/db/migration/` contains PostgreSQL migrations.
- `src/test/` contains tests.

## Local setup

Use Java 25, Maven, and PostgreSQL 13 or later. For a local Maven run, set
`DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`, then run
`mvn -f backend/pom.xml spring-boot:run` from the repository root.

For Docker Compose, copy `.env.example` to `.env`, set the database password
and run `docker compose up --build`. Compose uses PostgreSQL 17 and
`jdbc:postgresql://postgres:5432/aitu-awards`. Leave all three Microsoft values
empty for password-only mode. Flyway migrates the database on startup and
Hibernate validates the schema. The default API base URL is
`http://localhost:8080/api` and Swagger UI is at `/api/swagger-ui/index.html`.

| Migration | Tables |
| --- | --- |
| `V1__create_users.sql` | `users` |
| `V2__create_dictionaries.sql` | `dictionaries` |
| `V3__create_competition_config.sql` | Competitions, stages, nominations, eligibility rules, rule sets, criterion blocks, criteria, and criterion applicability |
| `V4__create_user_roles_and_audit.sql` | `user_roles`, `user_audit_logs` |
| `V5__create_user_credentials.sql` | `user_credentials`, additional authentication audit actions |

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

## Authentication

Password sign-in and Microsoft OpenID Connect use the same account ID, roles
and `JSESSIONID` session. Sessions expire after 30 minutes of inactivity. On
protected requests, the backend reads the current account status and roles from
PostgreSQL. A password session also checks the current credential version and
temporary-password expiry. Global admin permissions require a global `ADMIN`
assignment.

| Endpoint | Access | Success | Description |
| --- | --- | --- | --- |
| `GET /api/auth/csrf` | Public | 200 | Get the session token as `{headerName, token}` |
| `POST /api/auth/login` | Public with CSRF | 200 | Sign in with `{email, password}` and read `passwordChangeRequired` |
| `POST /api/auth/password/change` | Active account with local credentials | 204 | Confirm `currentPassword` and submit `newPassword` |
| `POST /api/auth/microsoft/link` | Active permanent-password session | 200 | Confirm `currentPassword` and get an `authorizationUrl` |
| `GET /api/oauth2/authorization/microsoft` | Browser with Microsoft configured | 302 | Start Microsoft sign-in |
| `GET /api/login/oauth2/code/microsoft` | Browser with a valid OAuth2 request | 302 | Complete sign-in or linking and redirect to `/api/me` |
| `POST /api/logout` | Current session with CSRF | 204 | End the app session |

The backend normalizes email for password sign-in and preserves all password
characters, including spaces. Invalid sign-in attempts return the same 401
error. The single server limits password attempts over five minutes by account
and by the servlet's client address. Requests over the limit return 429.
Counters are held in memory and expire automatically. Passwords are stored
with Argon2id using 19 MiB of memory, two iterations and parallelism of one.
[OWASP password storage guidance](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)

An administrator can create a user with `createPassword: true`, issue a
password to an existing account, or reset an existing password. The default
for `createPassword` is `false`. Temporary passwords are server-generated and
returned once with `Cache-Control: no-store`. They expire after
`TEMPORARY_PASSWORD_TTL` (default `24h`). A session authenticated with a temporary
password may read its own profile, fetch CSRF, change its password and log out.
`GET /api/me` includes `passwordChangeRequired`.

Choose a new password between 15 and 128 characters and confirm the current
one. After change or reset, old password sessions lose access on their next
protected request. A successful change from a password session also ends that
session immediately. Sign in again with the new password. Microsoft sessions
remain valid while the user is active and has a role. Credential creation,
changes, resets and Microsoft links are audited with the actor, target and time.

### Browser sessions and CSRF

Use `credentials: "include"` on frontend requests to send the session cookie.
The backend allows `http://localhost:3000` by default. Set
`AUTH_ALLOWED_ORIGINS` to a comma-separated list of exact frontend origins.

1. Fetch `GET /api/auth/csrf` and retain the `JSESSIONID` cookie.
2. Send the returned `token` in its `headerName` (currently `X-CSRF-TOKEN`)
   on each POST, PUT, PATCH or DELETE, including login and logout.
3. Fetch a fresh token after signing in or out and after a password change
   that ends the current session.

The cookie is HttpOnly and uses `SameSite=Lax` by default. Set
`SESSION_COOKIE_SECURE=true` for HTTPS production. If the frontend and API use
different sites, configure `SESSION_COOKIE_SAME_SITE=none` with Secure cookies.
For a trusted HTTPS ingress that replaces incoming forwarded headers, set
`FORWARD_HEADERS_STRATEGY=framework` so Spring uses the public scheme, host and
client address. Limit direct access to the backend behind that ingress.

Example password login with curl and jq:

```sh
base=http://localhost:8080/api
csrf=$(curl -sS -b cookies.txt -c cookies.txt "$base/auth/csrf" | jq -r .token)
curl -sS -b cookies.txt -c cookies.txt -H "X-CSRF-TOKEN: $csrf" \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@dev.local","password":"Dev-Admin-6mQ9sT2x!"}' "$base/auth/login"
curl -sS -b cookies.txt "$base/me"
# Fetch a new CSRF token before the next write.
```

### Microsoft Entra ID

Set `MICROSOFT_TENANT_ID`, `MICROSOFT_CLIENT_ID` and `MICROSOFT_CLIENT_SECRET`
together. Register the public callback `/api/login/oauth2/code/microsoft` as a
Web redirect URI in Entra ID. Start sign-in by navigating the browser to
`/api/oauth2/authorization/microsoft`. The backend uses authorization code flow
and validates the ID token against the configured tenant. New Microsoft users
get a global `PARTICIPANT` role. An existing Microsoft identity is found by its
tenant and object IDs. A change to the Microsoft email leaves the app email
unchanged.

For precreated accounts, administrators can send the verified pair
`microsoftTenantId` and `microsoftObjectId` in `POST /api/users`. Use exact
identity assignment for administrative accounts. A precreated account without
local credentials or a Microsoft identity can also link on first sign-in
through a matching email in the trusted tenant. Microsoft email is mutable
and is unsuitable as a stable identity or authorization attribute.
[Microsoft ID token claims reference](https://learn.microsoft.com/en-us/entra/identity-platform/id-token-claims-reference)

For an account that already has a password, sign in with the permanent
password first and call `POST /api/auth/microsoft/link`. Navigate the same
browser to the returned API-relative `authorizationUrl` within five minutes.
The server binds the one-time request to OAuth2 state, the original session
and account. Microsoft must provide a matching email and an unused identity.
On success the browser continues with a Microsoft session for the same account,
and the local password remains available. App logout ends only the app session.

### Development accounts

These credentials are for development only.

| Email | Global role | Password |
| --- | --- | --- |
| `admin@dev.local` | `ADMIN` | `Dev-Admin-6mQ9sT2x!` |
| `expert@dev.local` | `EXPERT` | `Dev-Expert-3hV8nK5w!` |
| `participant@dev.local` | `PARTICIPANT` | `Dev-Participant-7rC4bP1y!` |

`R__seed_test_users.sql` creates local-password accounts when each email is
absent. It leaves existing users, roles and passwords intact on reapplication.

**Before production, remove `classpath:db/testdata` from Flyway locations in
`application.yaml` and provision the first administrator securely.** Use a
database without the development accounts. Removing the Flyway location alone
does not remove accounts from a previously seeded database.

## User API

| Endpoint | Access | Success | Description |
| --- | --- | --- | --- |
| `GET /api/me` | Active user with a role | 200 | Current profile and role assignments |
| `GET /api/users` | Global `ADMIN` | 200 | Active users with search, role filter, pagination, and sorting |
| `GET /api/users/{id}` | Global `ADMIN` | 200 | User profile, including blocked users |
| `POST /api/users` | Global `ADMIN` | 201 | Create an account with initial roles and optional temporary password or exact Microsoft identity |
| `POST /api/users/{id}/credentials` | Global `ADMIN` | 201 | Issue an initial temporary password for an existing account |
| `POST /api/users/{id}/password/reset` | Global `ADMIN` | 200 | Replace existing credentials with a new temporary password |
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

An example create request with a local password:

```json
{
  "email": "expert@example.com",
  "name": "Expert Name",
  "roles": [{"role": "EXPERT", "competitionId": null}],
  "createPassword": true
}
```

The create response keeps the standard user fields and includes
`temporaryPassword` when issued. The credentials and reset responses include
`temporaryPassword` and `temporaryPasswordExpiresAt`. Reissuing initial
credentials to a user with an existing password returns 409. Use the reset
endpoint in that case.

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
`fieldErrors`. Other API errors use an empty map. Protected REST requests
without authentication return 401. Access denials, including invalid CSRF
tokens, return 403. Microsoft browser sign-in starts with an explicit redirect
to the provider.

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

The existing competition and role tests use only the versioned migrations.
The password and Microsoft integration suites also exercise the development
seed. Microsoft tests use a controlled OIDC token client and decoder.
