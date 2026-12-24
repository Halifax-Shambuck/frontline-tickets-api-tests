# TESTPLAN.md — Frontline Tickets API

This plan is written so another QA engineer can run it without asking questions. Every row below
is automated as a REST Assured test, and the test's `@DisplayName` starts with the row ID.

## 1. What is under test

- **System:** the Frontline Tickets claiming API (Spring Boot, in-memory storage).
- **Source:** [frontline-tickets-claims-api](https://github.com/Halifax-Shambuck/frontline-tickets-claims-api),
  pinned at the tag `se06-final` (commit `3164b42`). The API's code is **never changed** by this suite.
- **Contract:** that repo's `docs/openapi.yaml`. When the API and the contract disagree, the
  contract is the judge and the difference is recorded as a defect (section 7).

### Endpoints in scope

| Resource | Method and path |
|---|---|
| Events | `GET /api/events`, `POST /api/events`, `GET /api/events/{id}`, `PUT /api/events/{id}`, `DELETE /api/events/{id}` |
| Ticket types | `GET /api/events/{eventId}/ticket-types`, `POST /api/events/{eventId}/ticket-types`, `GET .../ticket-types/{id}`, `PUT .../ticket-types/{id}`, `DELETE .../ticket-types/{id}` |
| Claims | `POST .../ticket-types/{ticketTypeId}/claims`, `GET .../claims`, `GET .../claims/{claimId}`, `PUT .../claims/{claimId}/cancellation` |

Claims have no DELETE on purpose: claim history is append-only, and cancellation is a `PUT` that
keeps the history. DELETE is exercised on events and ticket types, including what deleting a ticket
type does to its claims (TC-CLM-020).

### Out of scope
- Authentication and authorisation: the API has none yet (SE09 adds it).
- Performance and load testing. The concurrency rows check correctness under parallel requests,
  not speed.
- The 409 `IDEMPOTENCY_KEY_IN_FLIGHT` case (section 6).

## 2. Tools

| Tool | Version | Used for |
|---|---|---|
| Java | 21 (`maven.compiler.release`) | Language level of the suite |
| Maven | 3.9+ | Build and run (`mvn verify`) |
| JUnit Jupiter | 5.13.4 | Test runner, `@ParameterizedTest`, `@Tag`, random method order |
| REST Assured | 6.0.1 | HTTP requests and assertions |
| REST Assured json-schema-validator | 6.0.1 | Response bodies checked against JSON schemas from the contract |
| Allure (`allure-jupiter`, `allure-rest-assured`) | 2.35.6 via `allure-bom`; report 2.46.2 | Report for every run, with request and response attached |
| Postman | current desktop app | Exploring and sanity-checking by hand. Not the CI gate |
| Docker | `maven:3.10.0-eclipse-temurin-21`, pinned by digest | Runs the suite the same way on any machine |
| GitHub Actions | — | Runs everything on every push and fails the build on any failed test |

## 3. Environment and how to run

1. Start the API (from the API repo): `mvn package -DskipTests`, then
   `java -jar target/events-api-1.0.0.jar`. It listens on `http://localhost:8080`.
2. Run the suite (from this repo): `mvn -B verify`. Point it at another host with
   `mvn -B verify -Dapi.baseUri=http://host:port`. If the API is not reachable, every test fails
   at once rather than hanging.
3. See the report: `mvn allure:serve`, or open the `allure-report` artifact from the pipeline run.

Default request settings for every row, unless the row says otherwise:
- **`Content-Type: application/json`** and **`Accept: application/json`**.
- **No authentication.** The API has none.
- **`Idempotency-Key`** on every claim `POST` is a fresh random UUID.

## 4. Test data and independence

- **Every test creates its own data** through the API: its own event, its own ticket types (with a
  capacity it chooses, such as 1 for sold out), a unique buyer email and a fresh UUID key.
- **It deletes its event afterwards.** No test reads or changes the seeded events 1 and 2.
- **Tests run in random order** (`MethodOrderer$Random`), so any hidden dependency between tests
  shows up as a failure.
- **Ids that do not exist** use `999999999`, a value the in-memory sequence will not reach in a run.
- **Boundary values come from CSV files** in `src/test/resources/data/`, read by
  `@ParameterizedTest`.

## 5. What every check asserts

A status code alone is never enough. Where it applies, each test also checks:

- **Status code:** the exact one. A test never accepts "any 2xx".
- **Headers:**
  - `Location` on every `201`, pointing at the new resource.
  - `Content-Type` is `application/json` (the charset is not pinned).
  - `Idempotent-Replayed: true` on a replayed claim only.
- **Body against the contract:** matched against a JSON schema in `src/test/resources/schemas/`
  (`event.json`, `ticket-type.json`, `claim.json`, `api-error.json`).
  - The schemas list the **required** fields and their types, and **allow extra fields**. So when
    tiers add new fields, nothing breaks unless a promised field changes.
- **Body values:** the important fields have the right values, for example the email that was sent,
  `status` = `ISSUED`, or an error's `code` and `fields` entry.
- **State after the call:** for every write, a follow-up `GET` checks what was stored, not just what
  was answered.

## 6. The two tests that matter most

### Retry safety: TC-CLM-003, `ClaimRetrySafetyTest.retriedClaimNeverIssuesASecondTicket`
- **Given** a fresh ticket type with capacity 5.
- **When** the same claim (same `Idempotency-Key` and body) is sent twice.
- **Then**:
  - both answers are `201` with the same claim `id` and the same `Location`
  - the second answer carries `Idempotent-Replayed: true`
  - **`GET .../claims` returns exactly 1 claim**
- **The bug it catches:** the replay lookup or the key reservation is broken or removed, so the
  retry issues a second ticket (the founder's refund incident).
- **Why the last check matters:** the decisive assertion is on the stored state, the count of 1. A
  status check alone would pass even if a duplicate were stored.

### Sold-out refusal: TC-CLM-006, `ClaimSoldOutTest.soldOutTicketTypeRefusesTheNextBuyer`
- **Given** a fresh ticket type with **capacity 1**, already claimed once.
- **When** a different buyer claims with a new key.
- **Then**:
  - the answer is `409` with `code` = `SOLD_OUT`, matching the `api-error` schema, with a message
    naming the ticket type
  - **`GET .../claims` still returns exactly 1 claim**
- **The bug it catches:** the capacity check is off by one (`>=` changed to `>`) or missing, so the
  event is oversold.

### Deliberately not automated: the in-flight 409
`409 IDEMPOTENCY_KEY_IN_FLIGHT` only happens when a retry arrives while the first request is still
being processed, a window of microseconds. From outside the API it cannot be produced reliably, and
a test that sometimes passes would be worse than none. The API's own `ClaimApiTest` covers it by
setting the state up directly. TC-CLM-005 covers the observable outcome: concurrent identical
requests still produce exactly one claim.

## 7. Test cases

Columns follow the team's test plan template. **Actual result** and **Pass/Fail** were recorded
from **GitHub Actions run #4** on `main` (commit `5e2511d`, API at `se06-final`):
https://github.com/Halifax-Shambuck/frontline-tickets-api-tests/actions/runs/51578613712.
Its Allure report is committed at `docs/sample-allure-report/index.html`.

**Result: 59 tests ran: 55 passed, 0 failed, 4 skipped** (the known defects in section 8, which are
`@Disabled` on purpose). Rows driven by CSV ran once per row, and every row passed. Type: **Positive** means the happy path,
**Negative** means it must be refused, and **Edge** means a boundary or repeated request.

### Events

| ID | Endpoint | Test scenario | Type | Precondition | Request data | Expected result | Actual result | Pass/Fail |
|---|---|---|---|---|---|---|---|---|
| TC-EVT-001 | POST /api/events | Create an event | Positive | None | name, venue, startsAt | **201**; `Location` = `/api/events/{id}`; body matches `event` schema with the sent values | 201; `Location` = `/api/events/{id}`; schema and values matched | **Pass** |
| TC-EVT-002 | POST /api/events | Create with no fields | Negative | None | `{}` | **400** `VALIDATION_FAILED`; `fields` names `name`, `venue`, `startsAt` | 400 `VALIDATION_FAILED`; `fields` named name, venue, startsAt | **Pass** |
| TC-EVT-003 | POST /api/events | Create with a blank name | Edge | None | name `" "` (one space) | **400** `VALIDATION_FAILED`; `fields.name` only | 400; only `fields.name` | **Pass** |
| TC-EVT-004 | GET /api/events | List events | Positive | Own event created | — | **200**; array whose items match `event` schema; contains own event | 200; every item matched the schema; own event listed | **Pass** |
| TC-EVT-005 | GET /api/events/{id} | Read own event | Positive | Own event created | id | **200**; same id, name, venue, startsAt | 200; values equal to those created | **Pass** |
| TC-EVT-006 | GET /api/events/{id} | Read an unknown event | Negative | None | id 999999999 | **404** `NOT_FOUND`; message `Event 999999999 not found` | 404 `NOT_FOUND`; `Event 999999999 not found` | **Pass** |
| TC-EVT-007 | PUT /api/events/{id} | Update own event | Positive | Own event created | new name, venue, startsAt | **200** with new values; a later GET returns them | 200 with new values; GET returned them | **Pass** |
| TC-EVT-008 | PUT /api/events/{id} | Update with an empty name | Negative | Own event created | name `""` | **400** `fields.name`; a later GET shows the event **unchanged** | 400 `fields.name`; GET showed the event unchanged | **Pass** |
| TC-EVT-009 | PUT /api/events/{id} | Update an unknown event | Negative | None | id 999999999 | **404** `NOT_FOUND` | 404 `NOT_FOUND` | **Pass** |
| TC-EVT-010 | DELETE /api/events/{id} | Delete own event | Positive | Own event created | id | **204** with empty body; a later GET is **404** | 204, empty body; GET then 404 | **Pass** |
| TC-EVT-011 | DELETE /api/events/{id} | Delete an event twice | Edge | Own event already deleted | same id | **404** `NOT_FOUND` the second time | 404 `NOT_FOUND` on the second delete | **Pass** |
### Ticket types

| ID | Endpoint | Test scenario | Type | Precondition | Request data | Expected result | Actual result | Pass/Fail |
|---|---|---|---|---|---|---|---|---|
| TC-TT-001 | POST .../ticket-types | Create a ticket type | Positive | Own event | name, price 25.00, capacity 10 | **201**; `Location` = `.../ticket-types/{id}`; body matches `ticket-type` schema, `eventId` = own event | 201; `Location` matched; schema matched; `eventId` = own event | **Pass** |
| TC-TT-002 | POST .../ticket-types | Lowest allowed values (CSV) | Edge | Own event | capacity 1 with price 0.00; capacity 1 with price 0.01 | **201**; price and capacity stored as sent | 201 for both CSV rows; price and capacity stored as sent | **Pass** |
| TC-TT-003 | POST .../ticket-types | Values just outside the limits (CSV) | Negative | Own event | capacity 0; price -0.01; name `""` | **400** `VALIDATION_FAILED`; `fields` names the bad field | 400 `VALIDATION_FAILED` for all 3 CSV rows, each naming its field | **Pass** |
| TC-TT-004 | POST .../ticket-types | Create under an unknown event | Negative | None | event 999999999 | **404** `NOT_FOUND` | 404 `NOT_FOUND` | **Pass** |
| TC-TT-005 | GET .../ticket-types | List an event's ticket types | Positive | Own event with 2 types | — | **200**; exactly the 2 own types, each matching the schema | 200; exactly the 2 own types, schema matched | **Pass** |
| TC-TT-006 | GET .../ticket-types/{id} | Read own ticket type | Positive | Own type | id | **200**; same values as created | 200; values equal to those created | **Pass** |
| TC-TT-007 | GET .../ticket-types/{id} | Read a type under the wrong event | Negative | Own type under event A, a second own event B | B's id with A's type id | **404**; message `Ticket type {id} not found for event {B}` | 404; `Ticket type {id} not found for event {B}` | **Pass** |
| TC-TT-008 | PUT .../ticket-types/{id} | Update own ticket type | Positive | Own type | new name, price, capacity | **200** with new values; a later GET returns them | 200 with new values; GET returned them | **Pass** |
| TC-TT-009 | PUT .../ticket-types/{id} | Update with capacity 0 | Negative | Own type | capacity 0 | **400** `fields.capacity`; stored type unchanged | 400 `fields.capacity`; GET showed the type unchanged | **Pass** |
| TC-TT-010 | DELETE .../ticket-types/{id} | Delete own ticket type | Positive | Own type | id | **204**; a later GET is **404** | 204; GET then 404 | **Pass** |
| TC-TT-011 | DELETE .../ticket-types/{id} | Delete an unknown ticket type | Negative | Own event | id 999999999 | **404** `NOT_FOUND` | 404 `NOT_FOUND` | **Pass** |
### Claims

| ID | Endpoint | Test scenario | Type | Precondition | Request data | Expected result | Actual result | Pass/Fail |
|---|---|---|---|---|---|---|---|---|
| TC-CLM-001 | POST .../claims | Claim a ticket | Positive | Own type, capacity 5 | new key; buyerEmail | **201**; `Location` = `.../claims/{id}`; **no** `Idempotent-Replayed`; body matches `claim` schema, `status` ISSUED, `history` has 1 entry | 201; `Location` matched; no replay header; schema matched; ISSUED, 1 history entry | **Pass** |
| TC-CLM-001b | GET the claim's `Location` | Follow the `Location` header | Positive | One own claim | the URL from `Location` | **200**; the same claim as the 201 body | 200; same claim as the 201 body | **Pass** |
| TC-CLM-002 | POST .../claims | Email in mixed case | Edge | Own type | `Ama@Example.COM` | **201**; `buyerEmail` = `ama@example.com` | 201; `buyerEmail` = `ama@example.com` | **Pass** |
| **TC-CLM-003** | POST .../claims | **Retry the same claim (retry safety)** | Edge | Own type, capacity 5 | same key and body sent twice | **201** both times, same `id` and `Location`; 2nd has `Idempotent-Replayed: true`; **list has 1 claim** | 201 twice, same `id`, `Location` and body; 2nd `Idempotent-Replayed: true`; **list had 1 claim** | **Pass** |
| TC-CLM-004 | POST .../claims | Reuse a key with a different email | Negative | A claim made with key K | key K, a different email | **422** `IDEMPOTENCY_KEY_REUSED`; list still has 1 claim | 422 `IDEMPOTENCY_KEY_REUSED`; list had 1 claim | **Pass** |
| TC-CLM-005 | POST .../claims | 10 identical requests at the same moment | Edge | Own type, capacity 5 | same key and body, 10 in parallel | every answer that succeeds has the same `id`; **list has 1 claim** | all 201s named one `id`; **list had 1 claim** | **Pass** |
| **TC-CLM-006** | POST .../claims | **Claim a sold-out type** | Negative | Own type, **capacity 1**, already claimed | a new buyer and new key | **409** `SOLD_OUT`, `api-error` schema; **list still has 1 claim** | 409 `SOLD_OUT`, schema and message matched; **list had 1 claim** | **Pass** |
| TC-CLM-007 | POST .../claims | 10 buyers race for 3 seats | Edge | Own type, capacity 3 | 10 different buyers in parallel | exactly **3 × 201** and **7 × 409 `SOLD_OUT`**; list has 3 claims | 3 × 201 and 7 × 409 `SOLD_OUT`; list had 3 claims | **Pass** |
| TC-CLM-008 | POST .../claims | Missing `Idempotency-Key` | Negative | Own type | no header | **400**; `fields["Idempotency-Key"]` = `is required`; list empty | 400; `fields["Idempotency-Key"]` = `is required`; list empty | **Pass** |
| TC-CLM-009 | POST .../claims | Key length and characters (CSV) | Edge | Own type | keys of 15, 16, 128 and 129 chars; a key with `_` | 16 and 128 chars give **201**; the rest give **400** with `fields["Idempotency-Key"]` | 16 and 128 chars: 201 (TC-CLM-009a); 15, 129 and `_`: 400 naming the header, list empty (TC-CLM-009b) | **Pass** |
| TC-CLM-010 | POST .../claims | Invalid email (CSV) | Negative | Own type | `""`; `nope`; `a@`; missing | **400** `VALIDATION_FAILED`; `fields.buyerEmail` present | 400 `VALIDATION_FAILED` with `fields.buyerEmail` for all 4 CSV rows; list empty | **Pass** |
| TC-CLM-011 | POST .../claims | Unknown event or ticket type | Negative | Own event | event 999999999; type 999999999 | **404** `NOT_FOUND` | 404 `NOT_FOUND` with the exact message for both (TC-CLM-011a event, TC-CLM-011b type) | **Pass** |
| TC-CLM-012 | GET .../claims/{claimId} | Read own claim | Positive | One own claim | claim id | **200**; same body as the 201 | 200; body equal to the 201 | **Pass** |
| TC-CLM-013 | GET .../claims | List claims, oldest first | Positive | Own type with 2 claims | — | **200**; 2 items in id order, each matching the schema | 200; 2 items in id order, schema matched | **Pass** |
| TC-CLM-014 | GET .../claims/{claimId} | Read an unknown claim | Negative | Own type | id 999999999 | **404**; message `Claim 999999999 not found for ticket type {id}` | 404; `Claim 999999999 not found for ticket type {id}` | **Pass** |
| TC-CLM-015 | PUT .../claims/{id}/cancellation | Cancel a claim | Positive | One own issued claim | — | **200**; `status` CANCELLED; `history` = [ISSUED, CANCELLED] | 200; CANCELLED; history [ISSUED, CANCELLED]; schema matched | **Pass** |
| TC-CLM-016 | PUT .../claims/{id}/cancellation | Cancel the same claim twice | Edge | Claim already cancelled | — | **200** with a body equal to the first cancel; `history` still has **2** entries | 200, body equal to the first cancel; history still 2 entries | **Pass** |
| TC-CLM-017 | PUT .../claims/{id}/cancellation | Cancel an unknown claim | Negative | Own type | id 999999999 | **404** `NOT_FOUND` | 404 `NOT_FOUND` | **Pass** |
| TC-CLM-018 | PUT .../cancellation, then POST .../claims | Cancelling frees the seat | Edge | Own type, capacity 1, sold out | cancel, then a new buyer | **201** for the new buyer | 201 for the new buyer; list [CANCELLED, ISSUED] | **Pass** |
| TC-CLM-019 | POST .../claims | The same key on two ticket types | Edge | 2 own types | one key, same email, on both | **201** twice with **different** claim ids (keys are scoped per ticket type) | 201 twice with different claim ids | **Pass** |
| TC-CLM-020 | DELETE .../ticket-types/{id}, then GET .../claims | Claims after their ticket type is deleted | Edge | Own type with 1 claim | delete the type | **204**; then `GET .../claims` is **404** `NOT_FOUND` | 204; then `GET .../claims` 404 `NOT_FOUND` with the exact message | **Pass** |
## 8. Contract defects found while exploring

These were found while probing the running API by hand on 24 Dec 2026, before any test was
written. The API is not changed to fix them: the suite reports them.

| ID | Where | Contract says | API does | Test (`KnownDefectsTest`) | Run #4 |
|---|---|---|---|---|---|
| DEF-1 | `startsAt` on every event response | `format: date-time` (RFC 3339, which includes an offset) | Returns a time with **no offset**, such as `2027-03-01T19:00:00`. An offset sent in is silently dropped. | startsAt ends with an offset | Skipped (`@Disabled("DEF-1")`) |
| DEF-2 | Malformed JSON, or an unreadable `startsAt` such as `not-a-date` | 400 with the `ApiError` body | 400 with Spring's default body: no `message`, `fields` or `code` | malformed body gives an ApiError 400 | Skipped (`@Disabled("DEF-2")`) |
| DEF-3 | `POST .../ticket-types` without `capacity` | `capacity` is optional | **400** with Spring's default body. The field is in fact required. | ticket type without capacity gives 201 | Skipped (`@Disabled("DEF-3")`) |
| DEF-4 | A non-numeric id, such as `GET /api/events/abc` | 400 with the `ApiError` body | 400 with Spring's default body | non-numeric id gives an ApiError 400 | Skipped (`@Disabled("DEF-4")`) |
Each defect gets a test that asserts what the **contract** promises. Those tests stay disabled, with
the defect ID as the reason, so they show in the Allure report as skipped known defects rather than
turning every build red. When a defect is fixed, the test is switched on.

**Checked that each one really fails today:** the 4 tests were run once with `@Disabled` switched
off (`-Djunit.jupiter.conditions.deactivate=org.junit.*DisabledCondition`). All 4 failed against
the API, for example DEF-3: `Expected status code <201> but was <400>`. Each guards its fix as soon
as it is enabled.

## 9. Entry and exit criteria

- **Entry:** the API answers `GET /api/events` with 200 at the configured base URI.
- **Exit:** every enabled test passes in the GitHub Actions run on `main`, and the Allure report for
  that run is published. Any failure fails the build: the gate is never relaxed.
