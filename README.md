# Moterom Booking API

A REST API for booking meeting rooms — built to make double-booking *structurally
impossible*, not just checked for.

## Why this project exists

Most CRUD demo APIs check business rules only in application code, which means a
race between two concurrent requests can still corrupt data. This project handles
that properly: booking conflicts are checked at the application layer for a clean
error message, **and** enforced by a PostgreSQL exclusion constraint at the
database layer, so two overlapping bookings for the same room can never exist even
under concurrent load.

## Features

- JWT-based authentication (register/login), roles (`USER`, `ADMIN`)
- Meeting rooms: list, view, create (admin-only)
- Bookings: create, list your own, cancel (owner or admin)
- **Double-booking is impossible by construction**: a Postgres `EXCLUDE` constraint
  over a `tstzrange` guarantees no two `CONFIRMED` bookings for the same room can
  overlap, even under concurrent requests — see [`V4__prevent_overlapping_bookings.sql`](src/main/resources/db/migration/V4__prevent_overlapping_bookings.sql)
- Schema-first database via Flyway migrations (Hibernate DDL auto-generation is
  disabled; migrations are the source of truth)
- Global exception handling with consistent JSON error responses
- OpenAPI/Swagger UI for interactive API docs
- Layered architecture: controller → service → repository, with DTOs isolating
  the HTTP contract from the domain model
- Unit tests for the booking conflict logic (Mockito) and full end-to-end
  integration tests against a real Postgres via Testcontainers
- Dockerized, with CI running the full test suite on every push

## Tech stack

Java 21 · Spring Boot · Spring Data JPA · Spring Security (JWT) · PostgreSQL ·
Flyway · springdoc-openapi · JUnit 5 · Mockito · Testcontainers · Docker · GitHub
Actions

## Architecture

```
web/          REST controllers (HTTP <-> DTO)
dto/          Request/response records, validated with Bean Validation
service/      Business logic — booking conflict rules, authorization checks
repository/   Spring Data JPA interfaces
domain/       JPA entities
security/     JWT issuing/validation, Spring Security wiring
config/       Security and OpenAPI configuration
exception/    Domain exceptions + a single @RestControllerAdvice
```

## Running it

### With Docker (recommended)

```bash
docker compose up --build
```

This starts Postgres and the API together. The API is available at
`http://localhost:8080`, and Swagger UI at `http://localhost:8080/swagger-ui.html`.

### Locally

Requires a running Postgres instance (see `docker-compose.yml` for the expected
credentials/database name, or override via env vars):

```bash
./mvnw spring-boot:run
```

Environment variables (all have local-dev defaults, override for real deployments):

| Variable                | Default                                  |
|--------------------------|-------------------------------------------|
| `DB_HOST`                | `localhost`                               |
| `DB_PORT`                | `5432`                                    |
| `DB_NAME`                | `moterom_booking`                         |
| `DB_USER`                | `postgres`                                |
| `DB_PASSWORD`            | `postgres`                                |
| `JWT_SECRET`             | dev-only placeholder — **override in prod** |
| `JWT_EXPIRATION_MINUTES` | `60`                                       |

### Running tests

```bash
./mvnw test          # unit tests only
./mvnw verify         # unit + Testcontainers integration tests (requires Docker)
```

## API walkthrough

```bash
# Register a user
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Ola Nordmann","email":"ola@example.com","password":"password123"}'
# -> { "token": "...", "userId": "...", "role": "USER", ... }

# Create a room (requires an ADMIN token)
curl -X POST http://localhost:8080/api/rooms \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"name":"Kongen","capacity":8,"location":"3. etasje"}'

# Book it
curl -X POST http://localhost:8080/api/bookings \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"roomId":"<room-id>","title":"Sprint planning","startTime":"2026-08-01T09:00:00+02:00","endTime":"2026-08-01T10:00:00+02:00"}'

# A second, overlapping booking for the same room -> 409 Conflict
```

Full interactive docs (with a "try it out" button and JWT auth support) are at
`/swagger-ui.html` once the app is running.

## Design notes

- **401 vs 403**: a missing/invalid JWT returns `401 Unauthorized`; an
  authenticated user without the right role (e.g. a non-admin creating a room)
  returns `403 Forbidden`. Many APIs conflate these — this one doesn't.
- **`spring.jpa.open-in-view=false`**: the Open Session In View anti-pattern is
  explicitly disabled, so lazy-loading issues surface at the service boundary
  where they belong, not silently in the view layer.
- **UUIDs as primary keys**: avoids leaking sequential IDs (and row counts) to
  API clients.
- **`getReferenceById` for the authenticated user**: booking creation attaches
  the current user to a new `Booking` via a JPA proxy reference instead of an
  extra `SELECT`, since the row is already known to exist (they're authenticated).
