# Frontline Tickets API tests

[![API tests](https://github.com/Halifax-Shambuck/frontline-tickets-api-tests/actions/workflows/api-tests.yml/badge.svg?branch=main)](https://github.com/Halifax-Shambuck/frontline-tickets-api-tests/actions/workflows/api-tests.yml)

An automated test suite that proves the Frontline Tickets claiming API keeps the promises in its
OpenAPI contract, on every push, before a change can reach the website. It tests the API from the
outside, over HTTP, and **never changes the API's code**.

| What | Where |
|---|---|
| Test plan: every case, its type, its expected and actual result | [TESTPLAN.md](TESTPLAN.md) |
| REST Assured suite (JUnit 5, Maven) | [`src/test/java`](src/test/java/com/frontline/tickets/apitests) |
| JSON schemas from the contract | [`src/test/resources/schemas`](src/test/resources/schemas) |
| Boundary test data (CSV) | [`src/test/resources/data`](src/test/resources/data) |
| Postman collection and environment | [`postman/`](postman) |
| Dockerfile and CI workflow | [`Dockerfile`](Dockerfile), [`.github/workflows/api-tests.yml`](.github/workflows/api-tests.yml) |
| Sample Allure report from a pipeline run | [`docs/sample-allure-report/index.html`](docs/sample-allure-report/index.html) (download and open) |

**API under test:** [frontline-tickets-claims-api](https://github.com/Halifax-Shambuck/frontline-tickets-claims-api)
at the tag `se06-final` (commit `3164b42`).

## The two guarantees, and the proof that the tests can catch them breaking

| Guarantee | Test | What it checks |
|---|---|---|
| A retried claim never issues a second ticket | **TC-CLM-003** `ClaimRetrySafetyTest.retriedClaimNeverIssuesASecondTicket` | The same claim sent twice: both 201 with the same id, `Location` and body; the second has `Idempotent-Replayed: true`; **the stored list holds exactly 1 claim** |
| A sold-out ticket type is refused | **TC-CLM-006** `ClaimSoldOutTest.soldOutTicketTypeRefusesTheNextBuyer` | Capacity 1, already claimed: the next buyer gets **409 `SOLD_OUT`** in the `ApiError` shape, and **the stored list still holds 1 claim** |

Both tests decide on **what was stored**, not only on what was answered: an API could answer 201
twice and still store two tickets.

To show the tests really catch these bugs, the API was cloned at `se06-final` into a scratch folder
(never the real repository), broken on purpose, and tested:

| Bug put into a scratch copy of the API | TC-CLM-003 | TC-CLM-006 | TC-CLM-016 |
|---|---|---|---|
| Capacity check `>=` changed to `>` (oversells by one) | pass | **FAIL** ("expected 409 but was 201") | pass |
| The idempotency store never recognises a retry | **FAIL** | pass | pass |
| The "already cancelled" guard removed | pass | pass | **FAIL** |
| No bug (control) | pass | pass | pass |

Each bug is caught by exactly the test written for it.

## What is covered

59 tests over every endpoint, with the full row list in [TESTPLAN.md](TESTPLAN.md):

| Area | Methods | Test class | Cases |
|---|---|---|---|
| Smoke | GET | `SmokeTest` | 1 |
| Events | GET, POST, PUT, DELETE | `EventsTest` | 11 |
| Ticket types | GET, POST, PUT, DELETE | `TicketTypesTest` | 14 (2 + 3 from CSV) |
| Claims: issue and read | POST, GET | `ClaimsTest` | 5 |
| Claims: retry safety | POST | `ClaimRetrySafetyTest` | 4 |
| Claims: sold out | POST, PUT | `ClaimSoldOutTest` | 3 |
| Claims: refused requests | POST, GET | `ClaimValidationTest` | 13 (9 from CSV) |
| Claims: cancellation and history, delete effects | PUT, DELETE | `ClaimCancellationTest` | 4 |
| Known contract defects (disabled) | GET, POST | `KnownDefectsTest` | 4 |

Every check asserts:
- the **exact status code** (never "any 2xx")
- the headers: **`Location`** on every 201 (and one test follows it), `Content-Type`, and
  `Idempotent-Replayed`
- the **body against a JSON schema** written from the contract, for successes **and** for every
  400, 404, 409 and 422 (`ApiError`: `timestamp`, `status`, `error`, `message`, `fields` and
  `code`)
- the important **values**, and the **state afterwards** through a follow-up GET

The schemas allow extra fields, so when tiers add new fields to a response, no test breaks unless a
promised field changes.

## How the suite is built

```
src/test/java/com/frontline/tickets/apitests/
├── *Test.java              one class per area, @DisplayName starting with the TESTPLAN id
├── model/                  request bodies as records (EventRequest, TicketTypeRequest, ClaimRequest)
└── support/
    ├── ApiSpecs            the one RequestSpecification: base URI, JSON, Allure capture,
    │                       logging only on failure, timeouts, BigDecimal numbers
    ├── ApiErrors           a reusable ResponseSpecification for the ApiError contract
    ├── Schemas             schema matchers, loaded by URI so list schemas can $ref item schemas
    ├── Fixtures            JUnit extension: creates each test's own data, deletes it afterwards
    ├── ClaimCalls          claim, list, cancel requests (no assertions inside)
    ├── ClaimAttempt        key + buyer: sending the same attempt twice is a retry
    ├── TicketTypeRef       the two ids that locate a ticket type and its claims
    ├── Parallel            sends requests at the same moment on virtual threads
    ├── TestData, Endpoints unique values and path templates
```

A test reads as given, when, then:

```java
TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(ONE_SEAT);   // given
long onlyTicket = ClaimCalls.issued(ticketType);

ClaimCalls.claim(ticketType, ClaimAttempt.fresh())                         // when
    .then().spec(ApiErrors.apiError(409, ApiErrors.SOLD_OUT));              // then

ClaimCalls.list(ticketType).then().body("$", hasSize(1));                  // and nothing was stored
```

## How to run it

You need Java 21+, Maven 3.9+, and the API running. Start the API from its repository:

```bash
mvn package -DskipTests
java -jar target/events-api-1.0.0.jar        # listens on http://localhost:8080
```

### With Maven

```bash
mvn verify                                          # whole suite against http://localhost:8080
mvn verify -Dapi.baseUri=http://staging:8080        # any other target
mvn verify -Dgroups=retry-safety                    # one tag: events, ticket-types, claims,
                                                    # retry-safety, sold-out, positive, negative, edge
mvn allure:report                                   # target/allure-report/index.html (one file)
```

If the API isn't reachable, the run fails within seconds with `Connection refused` rather than
hanging.

### With Docker (the same way CI runs it)

```bash
docker build -t frontline-api-tests .
docker run --rm \
  --add-host=host.docker.internal:host-gateway \
  -v "$PWD/target:/suite/target" \
  frontline-api-tests "-Dapi.baseUri=http://host.docker.internal:8080"
```

- `--add-host` lets the container reach the API on the host. It is built into Docker Desktop and
  needed on Linux.
- The `-v` mount keeps the Allure results on the host.
- The container exits with 1 if any test fails.

### With Postman (exploration, not the gate)

1. Import `postman/frontline-tickets.postman_collection.json` and
   `postman/frontline-tickets.postman_environment.json`.
2. Select the **Frontline Tickets - local** environment.
3. Run the folders top to bottom. It walks through the claim story: claim, retry, sold out, cancel,
   clean up. That is 21 requests and 45 assertions.

From the command line, use the **Postman CLI**:
`postman collection run postman/frontline-tickets.postman_collection.json -e postman/frontline-tickets.postman_environment.json`.
**Newman** is unmaintained and does not support Postman 12's collection format, so it is not used
here. (The collection was sanity-run once locally with Newman 6, which still reads the v2.1 format
it is written in.)

## The CI pipeline

[`.github/workflows/api-tests.yml`](.github/workflows/api-tests.yml) runs on every push, every pull
request, and on demand:

1. It checks out this suite and the API at `se06-final`, builds the API, starts it, and waits up to
   60 seconds for it to answer.
2. It builds the suite's image and runs it against the API.
3. **Any failed test fails the build.** There is no `continue-on-error`, `|| true` or
   `testFailureIgnore`.
4. **Even when tests failed**, it then:
   - records the run (API version, suite commit, link) in the report
   - generates the Allure report
   - writes a pass/fail table on the run's summary page
   - uploads the **`allure-report`** (one HTML file) and **`allure-results`** artifacts

Every version is pinned:
- Maven dependencies and plugins, enforced by `maven-enforcer-plugin`
- the Docker base image, by tag and digest
- the GitHub Actions, by commit SHA

The Allure report groups failures by cause:
- **API unreachable**
- **Contract violation**
- **Known contract defects**
- **Test code error**

Each test shows its request and response.

## API defects found

These were found by probing the running API before any test was written. Each has a test that
asserts what the **contract** promises, `@Disabled` with the defect id. These tests show in the
report as skipped known defects, and each was run once enabled to confirm it fails today.

| Id | The contract says | The API does |
|---|---|---|
| DEF-1 | `startsAt` is an RFC 3339 `date-time` | Returns it with no offset (`2027-06-01T19:00:00`) and drops an offset that is sent in |
| DEF-2 | A malformed body gets a 400 `ApiError` | Returns Spring's default 400 body (no `message`, `fields` or `code`) |
| DEF-3 | `capacity` is optional when creating a ticket type | Rejects a request without it with a 400, again with Spring's default body |
| DEF-4 | A bad id gets a 400 `ApiError` | `GET /api/events/abc` returns Spring's default 400 body |

When the API is fixed, remove `@Disabled` and the test guards the fix from then on.

## Test note: what is not covered, honestly

- **The in-flight 409 (`IDEMPOTENCY_KEY_IN_FLIGHT`) is not produced on purpose.** It only happens
  when a retry arrives during the microseconds the first request is being processed, which can't be
  arranged from outside the API. A test that sometimes passes would be worse than none.
  - TC-CLM-005 sends 10 identical requests at once and accepts that 409 as an answer, but never a
    second ticket.
  - The API's own unit tests cover the in-flight state directly.
- **Race tests check rules, not timings.** The concurrency tests (TC-CLM-005 and TC-CLM-007) check
  what must hold whatever the timing: one ticket per purchase, never more tickets than seats. They
  can't force a particular interleaving. 4 CI runs and many local runs showed no flakiness, but a
  rare race could still pass unnoticed.
- **The API keeps everything in memory.** A restart loses every event and claim, so durability ("the
  history is never lost") can't be tested until the API has a database. The suite copes by creating
  and deleting its own data and never touching the seeded events.
- **One API instance only.** CI runs a single instance, so behaviour behind a load balancer, with
  several instances sharing state, is untested.
- **No authentication or authorisation tests.** The API has none yet; SE09 will add it, and these
  tests will need a token in `ApiSpecs`.
- **No performance or load testing.** Parallel requests check correctness, not speed.
- **Postman isn't in CI.** It is the exploration companion; REST Assured is the gate.
- **The disabled defect tests don't notice a fix by themselves.** Someone has to remove
  `@Disabled`; until then the report lists them as skipped.
- **The API is pinned by a tag, which can be moved.** A commit hash would be stricter. The
  organisation's secret scanner flags a 40-character hash next to "API" as a key, so the tag was
  used, and the workflow comment records the commit it points to.
- **The suite image doesn't contain everything.** Surefire's JUnit provider is downloaded on the
  first run, so the container needs network access (CI has it).

## Why it is built this way

- **REST Assured with JUnit 5 in Maven:** the API team already works in Java and Maven, so the suite
  is something they can maintain. Postman stays the place to explore by hand.
- **Each test makes its own data, and the order is random:** a test that depends on another, or on
  the seed data, fails quickly instead of passing by luck.
- **The contract is the judge:** schemas come from `docs/openapi.yaml`, not from what the API
  happens to return. That is how DEF-1 to DEF-4 surfaced, and it matters more because the author of
  this suite also wrote the API.
- **Schemas without `additionalProperties: false`:** tiers will add fields to responses. Checking
  the promised fields, rather than the whole payload, keeps unrelated changes from breaking tests.
- **Proof against the stored state:** retry and sold-out are decided by the stored list, the thing
  the founder had to refund by hand, not by a status code.
- **Docker plus a real API in CI:** the same container runs on a laptop and in CI, against the API
  as shipped, at a pinned version, so a red build points at a known change.
- **A report anyone can read:** one HTML file, failures grouped by cause, a summary table on the run
  page, and the request and response attached to every test.
