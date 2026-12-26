# MintWise

A personal-finance copilot for young salaried people in India: track spending from bank
statements, plan savings goals, compare the old and new income-tax regimes, and ask questions that
are answered from official sources, with citations.

MintWise is an education and planning tool, not an investment adviser. It talks about product
categories (fixed deposits, index funds, PPF), never named funds, schemes or stocks, and it never
promises returns.

This repository is a Maven multi-module project. **money-service is the first of three planned
services**; assistant-service is in progress and ingestion-service is not built yet.

| Module | What it is | Status |
| --- | --- | --- |
| `mintwise-common` | Shared library: problem-details errors, correlation IDs, security error handlers | Built |
| `money-service` | Users, transactions, spending summaries, savings goals (port 8081) | Built (tax engine next) |
| `ingestion-service` | Reads bank statements, categorises transactions, sends them to money-service (port 8082) | Planned |
| `assistant-service` | Cited Q&A over official sources (RAG), using money-service's numbers as tools (port 8083) | In progress (security, `knowledge` database and `LlmClient` with Ollama done) |

## Features (money-service)

- **Your account:** the first request creates your user; you can update your profile.
- **Transactions:** list them newest first with filters and cursor pagination; change a category and
  optionally remember the change for that merchant.
- **Idempotent imports:** an internal endpoint takes batches of up to 500 transactions; sending the
  same batch again changes nothing.
- **Monthly spending summary:** totals by category, savings rate, and a comparison with your
  3-month average.
- **Savings goals:** create, list, update and archive goals, and get a monthly plan: the amount to
  save each month, the inflation-adjusted target, the product categories commonly used for that
  time horizon, and every assumption behind the numbers.
- **OpenAPI docs:** Swagger UI in the dev profile.

Every number shown to a user (totals, plans, and later tax) comes from deterministic Java code,
never from a language model.

## Architecture

```mermaid
flowchart LR
    client["Client<br/>(Swagger UI, scripts, later a web app)"]

    subgraph built["Built"]
        money["money-service<br/>Spring Boot · :8081"]
        db[("PostgreSQL 17 + pgvector<br/>database: money")]
    end

    subgraph progress["In progress"]
        assistant["assistant-service<br/>:8083"]
        llm["LLM<br/>Ollama locally"]
    end

    subgraph planned["Planned"]
        ingestion["ingestion-service<br/>:8082"]
    end

    client -- "REST + JWT" --> money
    money -- "JPA / JDBC, Flyway" --> db
    ingestion -. "internal import API" .-> money
    client -. "questions" .-> assistant
    assistant -. "read tools, user's JWT" .-> money
    assistant -.-> llm
```

Each service owns its database; no service reads another service's tables. Inside money-service the
code is organised by feature (`identity`, `transactions`, `imports`, `spending`, `goals`), and each
feature has `api` (controllers, request and response records), `domain` (entities, services, pure
calculators) and `infra` (repositories). `ArchitectureTest` enforces these layers on every build.

## Tech stack

- Java 25, Spring Boot 4.2 (Web MVC, Data JPA, Security as an OAuth2 resource server, Validation, Actuator)
- PostgreSQL 17 with pgvector, run by Docker Compose; Flyway migrations
- springdoc-openapi (OpenAPI 3.1 and Swagger UI)
- Tests: JUnit 5, AssertJ, Mockito, Testcontainers (a real PostgreSQL, no in-memory database), ArchUnit
- Maven (wrapper included)
- Everything runs locally for free. Language models will run locally with Ollama.

## Run it locally (Windows)

You need **JDK 25** and **Docker Desktop** (running). All commands are PowerShell, from the
repository root.

**1. Create `.env` with a random signing secret for dev tokens.** `.env` is gitignored; never
commit it.

```powershell
$bytes = New-Object byte[] 48
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
"MINTWISE_DEV_JWT_SECRET=$([Convert]::ToBase64String($bytes))" | Set-Content .env -Encoding ascii
```

`.env.example` shows the expected format.

**2. Start money-service.** This builds `mintwise-common` too, and starts PostgreSQL from
`compose.yaml` automatically. The `dev` profile is switched on.

```powershell
.\mvnw.cmd -pl money-service -am spring-boot:run
```

Health check: <http://localhost:8081/actuator/health>

**3. Get a dev token.** In the dev profile, `POST /dev/token` signs a token for any subject you
choose. It does not exist in any other profile.

```powershell
$token = (Invoke-RestMethod -Method Post -Uri http://localhost:8081/dev/token `
  -ContentType 'application/json' -Body (@{ subject = 'demo-user' } | ConvertTo-Json)).accessToken
$h = @{ Authorization = "Bearer $token" }

Invoke-RestMethod -Uri http://localhost:8081/api/v1/me -Headers $h
Invoke-RestMethod -Method Post -Uri http://localhost:8081/dev/seed-transactions -Headers $h   # synthetic data
Invoke-RestMethod -Uri 'http://localhost:8081/api/v1/spending/summary?month=2026-11' -Headers $h
```

Use `Invoke-RestMethod` rather than `curl.exe` for JSON bodies: Windows PowerShell breaks the quotes
in JSON passed to native programs.

**4. Explore the API in Swagger UI:** <http://localhost:8081/swagger-ui.html>. Click **Authorize**,
paste the token (without `Bearer `), and try any endpoint. The raw spec is at
<http://localhost:8081/v3/api-docs>. Both exist only in the dev profile.

## Run the tests

Docker Desktop must be running: integration tests start a real PostgreSQL in a container.

```powershell
.\mvnw.cmd test                              # all modules
.\mvnw.cmd -pl money-service -am test        # money-service only
.\mvnw.cmd clean verify                      # full build
```

The tests include table-driven calculator tests with worked examples, one integration test class per
endpoint group (ownership checks, validation, optimistic locking), a concurrency test for imports,
and architecture rules.

## Engineering decisions

- **Idempotent imports.** A batch can arrive twice (a retry after a timeout, or a queue delivering a
  message twice). Each import carries an `Idempotency-Key`; the first response is stored and
  returned again for the same key, a different body with the same key gives 422, and a request
  that arrives while the first is still running gives 409. A PostgreSQL advisory lock stops two
  copies from running at once. Underneath, every transaction has a hash of its contents with a
  unique constraint, so a duplicate row is skipped by `INSERT ... ON CONFLICT DO NOTHING` even
  without the key.
- **Keyset pagination.** The transaction list's cursor encodes the last row's `(date, id)`, and the
  next page asks for rows before it. That stays fast on page 500, where `OFFSET` would read and
  throw away every earlier row, and new rows don't shift the pages.
- **Optimistic locking.** Profiles, transactions and goals have a `version` column. A client sends
  back the version it read; if someone saved in between, the update is refused with 409 instead of
  silently overwriting their change.
- **Money as integer paise.** Amounts are `long` paise (100 paise = ₹1) and rates are integer basis
  points, in Java and in the database. Never `double`, which can't store most decimal amounts
  exactly. Where division is needed (plans, percentages), `BigDecimal` with an explicit rounding
  rule; the goal plan rounds *up* to the next rupee so following it never falls short.
- **India time zone.** Servers run in UTC, but "this month" and "today" mean the user's. At 02:00
  IST on 1 December it is still November in UTC. All code asks one `Clock` bean set to
  `Asia/Kolkata`, which tests replace with a fixed clock.
- **Problem-details errors.** Every error is an RFC 9457 problem-details body with a stable `code`
  (`VALIDATION_FAILED`, `NOT_FOUND`, `VERSION_CONFLICT`, ...) and the request's correlation ID.
  Another user's data gives 404, never 403, so IDs can't be probed. Unexpected errors return only
  the correlation ID; details go to the logs.

## Status and roadmap

Honest state of the project:

- **Built:** `mintwise-common`; money-service with users and profiles, transactions,
  idempotent imports, spending summaries, savings goals with plans, OpenAPI docs and architecture
  tests.
- **Placeholders to replace:** the goal planner's default assumed returns per horizon and its
  inflation rate are **placeholder values (0%)**, clearly marked in
  `money-service/src/main/resources/application.properties`. They must be replaced with figures from a
  cited official source before the plans mean anything. Until then, plans that use the defaults
  say so in their list of assumptions. A user's own assumed return works today.
- **In progress:** assistant-service (cited Q&A over official sources). Done so far: security, the
  `knowledge` database, and `LlmClient` with an Ollama implementation. It can't answer questions yet.
- **Next:** the tax engine for tax year 2026-27, comparing the old and new regimes step by step.
- **Not built yet:** consent records, data export and account deletion; ingestion-service (statement
  parsing and categorisation); a web front end;
  an AWS deployment (Cognito for login, Bedrock as a second LLM option).
- The only way to run the app today is the `dev` profile, which issues its own tokens and is for
  local use only.
