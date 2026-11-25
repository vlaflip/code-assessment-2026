# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Kotlin + Spring Boot REST service on PostgreSQL for parent-teacher conferences (Clean Architecture + CQRS), JDK 17,
Gradle with Kotlin DSL. `ASSIGNMENT.md` is the original assignment, `README.md` explains how to run and try it, and
`DECISIONS.md` has the choices and their reasons. Keep `DECISIONS.md` within two pages and up to date when you change
a rule or a design choice.

Versions: Spring Boot 4.2, Kotlin 2.4, Jackson 3 (`tools.jackson` packages), springdoc 3.x, Testcontainers 2.x, and
renamed starters (for example `spring-boot-starter-webmvc`). Check APIs against the actual dependency versions
instead of assuming Spring Boot 3 package names or test annotations.

## Commands

Windows; use the wrapper `.\gradlew.bat`.

- Unit tests (no database or container): `.\gradlew.bat test`
- Integration tests (PostgreSQL in a container through Testcontainers): `.\gradlew.bat integrationTest`. Not part of
  `build`. Podman works here; the image name is fully qualified and declared compatible with `postgres`.
- One test class: `.\gradlew.bat test --tests "nl.terpstra.conferences.domain.ConferenceEveningTest"`.
- Format: `.\gradlew.bat spotlessApply`. Verify: `.\gradlew.bat spotlessCheck` (also part of `build`). Run
  `spotlessApply` after writing files: a file written with tabs or the wrong line endings fails `spotlessCheck`.
- Database only: `podman compose up db`. Whole stack: `podman compose up --build`. Then run the app with
  `.\gradlew.bat bootRun` or from IntelliJ.
- Try the API: `requests.http` (IntelliJ HTTP client) or Swagger UI at `/swagger-ui.html`.

## Architecture

Layers, dependencies pointing inwards: `domain` <- `application` <- `infrastructure` / `presentation`.
`ArchitectureTest` (ArchUnit) fails the build if a layer depends outwards, if the layers form a cycle, or if `domain`
or `application` use Spring, jakarta or javax. No framework annotations in those two layers.

- Domain: `ConferenceEvening` (school-wide, one time grid, `plan`/`restore`), `TimeSlot`, `Booking`, and the ID value
  classes. Entities have private constructors. `TimeSlot` has no booking count on purpose: the counter lives in the
  database and only changes through `SlotRepository.tryReserve`/`release`.
- Application, package `application.conference`: the ports (`EveningRepository`, `SlotRepository`,
  `BookingRepository`, `Directory`, `ConferenceReadModel`, `TransactionRunner`), `BookingWindow`, `Actor`, the DTOs
  and the exceptions. Use cases are in `command` and `query`, one command or query per file with its handler.
- Infrastructure: `Jdbc...` adapters on `JdbcClient`, `SpringTransactionRunner`, and `BeanConfig`, which creates the
  handlers because they carry no annotations.
- Presentation: `EveningController`, `BookingController`, `ActorArgumentResolver` (reads `X-User-Id` and
  `X-User-Role`), `ApiExceptionHandler`, and `WebConfig` (resolver registration and the Swagger header parameters).
  Controller parameters of type `Actor` need `@Parameter(hidden = true)`.
- Errors: `UnauthorizedException` 401, `ForbiddenException` 403, `NotFoundException` 404, `ConflictException` 409,
  `IllegalArgumentException` (invalid input, thrown by the domain) 400.

## Concurrency rules (do not weaken)

- Taking a place is one statement: `update time_slot set booked = booked + 1 where id = :id and booked < capacity`.
  Never read the count, check it in Kotlin and write it back.
- A booking and its counter change in one transaction through `TransactionRunner`, so a failed insert gives the
  place back.
- `BookingRepository.move` and `delete` match on the booking ID and the slot the handler read
  (`... where id = :id and slot_id = :from`). Without that, two concurrent changes of one booking release the old
  slot twice. A `false` result must throw, so the transaction rolls back.
- "Now" comes from the `Clock` bean in the zone `conferences.zone`, never from the server's zone: evening times are
  local, and a container runs in UTC.
- Double bookings are stopped by the unique constraints `uq_booking_teacher_child` and `uq_booking_child_start`.
  `JdbcBookingRepository` maps a violation to a `ConflictException` by constraint name, so keep the names in step
  with the migration.
- `InMemoryConferenceStore` (tests) copies these rules but proves nothing about concurrency. Concurrency behaviour is
  tested in `src/integrationTest`.

## Database

Flyway migrations in `src/main/resources/db/migration`: every schema change is a new `V<next number>__description.sql`
(the next one is `V3__...`). Never edit an applied migration; Flyway validates checksums. There is no auto-DDL.
`V2__seed_test_data.sql` holds the fixed people; the README lists their IDs.

## Conventions

- Code style is the JetBrains Kotlin convention, set in `.editorconfig` (4 spaces, 120 columns, ktlint
  `intellij_idea` style) and enforced by Spotless.
- One type per file, except types that belong together: an entity with its ID, a command or query with its handler,
  request DTOs with their controller. No deeper packages until a package grows large.
- KDoc only for contracts and decisions, not to repeat a name.
- Docs are in English and written plainly. Credentials stay in `compose.yaml`; the README points there.
- Tests: handler and controller tests use `InMemoryConferenceStore` and `Fixture` (fixed clock, a few people) with
  MockMvc in standalone mode, so they start no Spring context or database.
