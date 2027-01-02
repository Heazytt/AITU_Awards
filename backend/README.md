# Backend

Java + Spring Boot. Implements authentication, user and role management, and
read access to published competition configuration.

- `src/main/java/` contains application source code.
- `src/main/resources/` contains resources and configuration without secrets.
- `src/main/resources/db/migration/` contains PostgreSQL migrations.
- `src/main/resources/db/testdata/` contains repeatable development seeds.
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
| `V4__create_user_roles.sql` | `user_roles` |
| `V5__create_user_credentials.sql` | `user_credentials` |
| `V6__create_audit_logs.sql` | `audit_logs` |
| `V7__seed_dictionaries.sql` | Four nomination codes and five position codes in `dictionaries` |
| `V8__create_applications.sql` | Applicant profiles, applications, and application profile snapshots |

The audit changes revise V4 and V5, including their Flyway checksums. If your
local database already applied the old migrations, point `DB_URL` at a fresh
database or recreate the disposable local database before startup. Back up any
data you intend to keep.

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
criteria API uses the highest version number in the nomination's competition
with a publication timestamp at or before the current time and a non-deleted
rule set. Each published version is immutable. New versions have their own
blocks, criteria, and nomination links.

### Development data

`db/migration/V7__seed_dictionaries.sql` seeds the shared nomination and
position dictionaries in every environment. `db/testdata/R__seed_test_competition.sql`
creates the published 2026–2027 test competition, six stages, four nominations,
and rule-set version 1 for achievements from 2022 through 2026. On the first
run, submissions open one day before the seed timestamp and close 90 days
after it. The five consecutive stages that follow last 7, 21, 7, 7 and 1 day
respectively. Reapplying the seed preserves the existing competition and dates.

Version 1 contains the 13 top-level criteria from the frontend prototype,
with block maxima of 40, 50, and 10, and the eligibility rules that can be
represented with the prototype's available thresholds and positions. The
nomination links follow the prototype's common criteria set for application
nominations, with the Young Faculty exclusions from the task. Evidence flags
follow the prototype's file requirements for nominee-confirmed achievements.
Student Choice has a passing score of 0, uses survey results, and requires no
application. The full eligibility rules, scoring formulas, numbered
subcriteria, and exact applicability and evidence rules require the original
specification. Criteria without a documented formula use the prototype's
manual score entry. Adding the complete rules to an already seeded database
requires a new published version.

### Published competition API

All three routes require an active authenticated user with a current role
assignment. An anonymous request returns 401 and a denied session returns 403.
An invalid UUID returns 400. An unavailable published resource returns 404.

| Endpoint | Response |
| --- | --- |
| `GET /api/competitions/current` | Published competition with its ID, title, academic years, and stages ordered by start time and type |
| `GET /api/competitions/{id}/nominations` | Array of active nominations with dictionary code, localized title and description, passing score, application flag, and eligibility rules ordered by `sortOrder` and ID |
| `GET /api/nominations/{id}/criteria` | Published rule-set version, eligible year range, and criteria tree for the nomination |

The current competition is selected from non-deleted published competitions.
A competition with a `SUBMISSION` stage satisfying `startsAt <= now < endsAt`
has priority. Within either group, the API orders competitions by descending
start year, end year, creation timestamp, and ID.

Blocks and criteria within each level are sorted by `sortOrder` and code.
`fullCode` combines the block code with the criterion's local code, for
example `I.6.1.2`. `applicable: true` marks a direct link to the nomination.
Ancestors retained for their descendants have `applicable: false` unless
they also have a direct link. Block maxima keep their configured values.
A nomination with no applicable criteria receives `"blocks": []`.

An excerpt from a Young Faculty criteria response with illustrative IDs:

```json
{
  "nominationId": "d5da16df-9b22-45ce-94cd-3147227b60f2",
  "ruleSetId": "6cb2fe03-6ecb-4a9e-9a8d-adcb436ba782",
  "versionNumber": 1,
  "eligibleStartYear": 2022,
  "eligibleEndYear": 2026,
  "blocks": [{
    "id": "f7db1782-aed7-4981-a8c0-644377d01c43",
    "code": "I",
    "title": {"kk": "Академиялық қызмет", "ru": "Академическая деятельность", "en": "Academic activity"},
    "maxScore": 40,
    "sortOrder": 1,
    "criteria": [{
      "id": "d14efefb-bae8-46b1-8ec0-2cb9ca3ed99b",
      "code": "7",
      "fullCode": "I.7",
      "title": {
        "kk": "Біліктілікті арттыру, соңғы 3 жылда кемінде 72 сағат",
        "ru": "Повышение квалификации, не менее 72 часов за 3 года",
        "en": "Professional development, 72+ hours in the last 3 years"
      },
      "scoringType": "FIXED",
      "score": 5,
      "maxScore": 5,
      "maxCount": null,
      "sortOrder": 7,
      "evidenceRequired": true,
      "confirmationSource": "NOMINEE",
      "applicable": true,
      "children": []
    }]
  }]
}
```

## Applicant profiles and applications

`applicant_profiles` stores one editable profile per user. A profile can
start with just the user link. The profile's corporate email is a contact
address separate from the login email. A position references the shared
dictionaries. Education and awards use JSONB arrays of objects. Taught
disciplines use a JSONB array of strings. Unset JSONB fields are SQL `NULL`,
and an explicitly empty array is stored as `[]`.

`applications` stores the applicant, competition, nomination, and required
rule set. A new application starts in `DRAFT` and Hibernate manages its
optimistic locking version. Composite foreign keys require the nomination
and rule set to belong to the application's competition. A partial unique
index permits one non-deleted application per applicant and competition across
all statuses and nominations.

When draft creation is implemented, it will select a published rule set for
the competition and keep that version on the application. Criteria for an
existing application will use its stored rule set ID, including after a newer
version is published. Only a never-submitted draft will be eligible for soft
deletion. Submitted applications, including returned and finalized ones,
will be retained. The service will enforce those lifecycle rules.

`application_profile_snapshots` stores up to one current JSONB snapshot per
application with a separate `captured_at` timestamp. A draft starts without
a snapshot. When submission is implemented, the transaction will save the
application and create the snapshot on first submission or update it and
`captured_at` on resubmission. Edits to the live profile leave the snapshot
unchanged. Capture will include the position ID, code, and localized title
along with the candidate details needed for the competition. Authentication
data and credentials must be excluded. All new foreign keys use
`ON DELETE RESTRICT`.

### Applicant profile and dictionary API

| Endpoint | Access | Successful response |
| --- | --- | --- |
| `GET /api/me/profile` | Active user with any role | 200 with their current or initial profile |
| `PUT /api/me/profile` | Active user with any role and a valid CSRF token | 200 with their saved or unchanged profile |
| `GET /api/users/{id}/profile` | Active global `ADMIN` | 200 with the selected user's profile, including for blocked users |
| `GET /api/dictionaries?type=POSITION` | Active user with any role | 200 with active entries of the requested type |

These routes use the current session and role checks. Password sessions require
current credentials and a completed temporary-password change. Administrative
profile reads return 404 for missing or deleted users.

If a user has no saved profile, a read returns `fullName` from the account
display name and `corporateEmail` from the account email. The other scalar
fields and `updatedAt` are null, and collections are empty arrays. Reads
leave storage and audit unchanged. Once a profile exists, its stored values
are used. The response's `updatedAt` is the last save time, using the creation
time for the first save.

A saved profile response can look like this.

```json
{
  "fullName": "Ilya Ivanov",
  "birthDate": "1990-03-24",
  "phone": "+77010000000",
  "corporateEmail": "ivanov@astanait.edu.kz",
  "department": "School of Cybersecurity",
  "positionCode": "SENIOR_LECTURER",
  "positionAppointedAt": "2023-09-01",
  "employmentType": "FULL_TIME",
  "aituTenureStartedAt": "2019-09-01",
  "education": [{"institution": "AITU", "specialty": "Computer Science", "year": 2018}],
  "academicDegree": null,
  "academicTitle": null,
  "taughtDisciplines": ["Databases"],
  "awards": [{"title": "Teaching Award", "year": 2022}],
  "updatedAt": "2027-01-02T08:00:00Z"
}
```

Send only fields to change in a PUT. For example, a request body of
`{"department":"School of Cybersecurity"}` changes just the department.
Omitted fields keep their values. Explicit `null` clears an optional field.
An empty array also clears a collection. The first save starts with the account name
and email, then applies the supplied fields. An empty object `{}` returns
the current representation without a write. Repeating the same values on a
saved profile preserves its timestamp and produces no audit event.

`fullName`, `department`, `academicDegree`, and `academicTitle` allow up to
255 characters. A supplied phone must use E.164 and the corporate email
must be valid and at most 320 characters. Dates use `YYYY-MM-DD`. Birth date
must be earlier than today, and the appointment and tenure dates must be
today or earlier. `employmentType` is `FULL_TIME` or `PART_TIME`.
Education and awards accept arrays of objects with optional properties.
Taught disciplines accept an array of strings. A supplied position code
must reference an active `POSITION` entry. Invalid profile fields return
400 with details in `fieldErrors`.

The dictionary endpoint requires `type=POSITION` or `type=NOMINATION`.
It returns `id`, `type`, `code`, localized `title` (`kk`, `ru`, `en`), and
`sortOrder` for each active entry. Results are sorted by `sortOrder`, then
`code`, then `id`. An empty dictionary returns `[]`. A missing or unknown
type returns 400.

Profile saves and their audit events commit together. Creation records
`APPLICANT_PROFILE_CREATED` with a null `oldValue`. Updates record
`APPLICANT_PROFILE_UPDATED` with only changed fields. Both events use the
profile ID, the acting user's ID, and a null competition ID. Changes to
`fullName`, `birthDate`, `phone`, and `corporateEmail` appear by name in
`changedFields`. Changed professional fields can also include their old
and new values.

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
database free of the development accounts and test competition. Both remain
in databases that have already applied the seeds.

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

## Audit log

`audit_logs` stores immutable events with a UUID v7, timestamp, action, entity
type and entity UUID. A record can also include a competition, the actor UUID
and their display name at the time of the event, JSONB snapshots, a reason,
the request IP and a correlation UUID. System events have no actor. The
entity UUID is generic. Actor and competition references use
`ON DELETE RESTRICT`. PostgreSQL allows inserts and reads and rejects
`UPDATE`, `DELETE`, and `TRUNCATE` with a statement trigger.

| Area | Actions |
| --- | --- |
| Users | `USER_CREATED`, `USER_UPDATED`, `USER_BLOCKED`, `USER_UNBLOCKED` |
| Role assignments | `USER_ROLE_GRANTED`, `USER_ROLE_REVOKED` |
| Credentials and identity | `USER_CREDENTIALS_CREATED`, `USER_PASSWORD_RESET`, `USER_PASSWORD_CHANGED`, `USER_MICROSOFT_LINKED` |
| Sessions | `LOGIN_SUCCESS` for `PASSWORD` or `MICROSOFT`, and `LOGOUT` for explicit sign-out |
| Applicant profiles | `APPLICANT_PROFILE_CREATED`, `APPLICANT_PROFILE_UPDATED` |

Other modules can call `AuditLogService.record(AuditEvent)` inside the
business transaction. The `MANDATORY` propagation makes an audit failure
roll back the business change. Supply explicit maps or records with safe
changed fields. Keep passwords, hashes, tokens, session IDs, and JPA entities
out of snapshots. The overload with an actor UUID is for trusted server
callers. Passing a null actor there records a system event. New action and
entity type enum values use the existing VARCHAR columns.

The login and logout audit methods use `REQUIRES_NEW`. A successful login is
recorded after authentication checks and session creation. An audit failure
during sign-in clears the security context, invalidates the session and
returns HTTP 500. For explicit logout, an audit failure is logged without
session or credential data and logout still returns HTTP 204. Failed
authentication and session expiry generate no audit events.

The server assigns one correlation UUID per HTTP request, which groups events
such as account creation, role grants and credential creation. The service
reads the remote IP from the servlet request. Calls without an HTTP request
store null for both request fields. Forwarded IPs depend on the deployment's
trusted proxy configuration.

`GET /api/audit-log` requires an active global `ADMIN`. Optional parameters are
`entityType`, `entityId`, `actorId`, `action`, `competitionId`, `from`, `to`,
`page`, and `size`. Timestamps are ISO-8601. The interval includes `from` and
excludes `to`. Invalid values or a reversed interval return 400. The response
uses the standard `data` and `pagination` fields, with defaults of page 0 and
size 50, a size limit of 100, and sort order `occurredAt DESC, id DESC`.
Anonymous requests return 401. Users without global admin access return 403.

For an optional audit reason, include `reason` in the JSON body for role
grants, user updates or password resets. The password reset body can be
omitted. For role revocation and user deactivation, use the `reason` query
parameter. Blank reasons are stored as null.

## Tests

From the repository root, run `mvn -f backend/pom.xml test` for the unit and
MockMvc suite. For the PostgreSQL integration suite, start a dedicated test
database, set `AITU_AWARDS_TEST_DB_URL`, `AITU_AWARDS_TEST_DB_USER`, and
`AITU_AWARDS_TEST_DB_PASSWORD`, then run
`mvn -f backend/pom.xml "-Dtest=*IT" test`.
Each integration class creates and removes its own randomly named schema. The
test account needs permission to create schemas in the test database. Use a
separate test database for this suite.

The application and competition schema tests and the role tests use only the
versioned migrations.
The applicant profile API, published competition, password, and Microsoft integration suites also
exercise the development seeds. Microsoft tests use a controlled OIDC token
client and decoder.
