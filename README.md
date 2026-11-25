# Parent-teacher conferences

A backend where a teacher sets up a conference evening for a school and parents book, move or cancel a time slot for
their child. The assignment is in [ASSIGNMENT.md](ASSIGNMENT.md), the choices I made are in
[DECISIONS.md](DECISIONS.md).

Kotlin and Spring Boot on PostgreSQL. You need JDK 17 (only to run tests or the app outside a container) and Podman or
Docker.

## Start it

```
podman compose up --build      # or: docker compose up --build
```

- API: http://localhost:8080/api/evenings
- Swagger UI: http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health

The database credentials are in `compose.yaml`. To run the app from IntelliJ instead, start only the database with
`podman compose up db` and run `ConferencesApplication`. The defaults in `application.yaml` point to
`localhost:5432`.

## Who am I

There is no login. Every request says who it comes from with two headers:

```
X-User-Id: <id from the table below>
X-User-Role: TEACHER or PARENT
```

Swagger UI shows both headers on every operation. A missing or unreadable header gives 401, the wrong role or somebody
else's data gives 403.

## Test data

Flyway fills these in at startup (`V2__seed_test_data.sql`).

| Who | ID | Notes |
|---|---|---|
| Ms Jansen (teacher) | `7e000000-0000-0000-0000-000000000001` | Sunrise Primary, teaches Emma and Noah |
| Mr De Vries (teacher) | `7e000000-0000-0000-0000-000000000002` | Sunrise Primary, teaches Emma and Noah |
| Ms Bakker (teacher) | `7e000000-0000-0000-0000-000000000003` | Hillside Primary, teaches Lisa |
| Anna Visser (parent) | `9a000000-0000-0000-0000-000000000001` | parent of Emma |
| Bram Visser (parent) | `9a000000-0000-0000-0000-000000000002` | parent of Emma |
| Carla Smit (parent) | `9a000000-0000-0000-0000-000000000003` | parent of Noah |
| Dennis Mulder (parent) | `9a000000-0000-0000-0000-000000000004` | parent of Lisa |
| Emma Visser (child) | `c1000000-0000-0000-0000-000000000001` | two parents |
| Noah Smit (child) | `c1000000-0000-0000-0000-000000000002` | |
| Lisa Mulder (child) | `c1000000-0000-0000-0000-000000000003` | |

## Try it

The quickest way is [requests.http](requests.http): open it in IntelliJ and run the requests from top to bottom. It
walks through a whole evening, including the cases that fail on purpose (a full slot, someone else's child, booking
two teachers at the same time).

By hand in Swagger UI, the flow is:

1. Ms Jansen creates an evening: `POST /api/evenings`. Her slots are created on the evening's time grid.
2. Mr De Vries joins it: `POST /api/evenings/{id}/participants`.
3. Anna looks at the free slots of Ms Jansen: `GET /api/evenings/{id}/slots?teacherId=...`.
4. Anna books one for Emma: `POST /api/bookings`.
5. Bram sees the booking in `GET /api/bookings` and can move it with `PUT /api/bookings/{id}` or cancel it with
   `DELETE`.
6. Ms Jansen sees who comes when: `GET /api/evenings/{id}/overview`.

| Method and path | Who | What |
|---|---|---|
| `POST /api/evenings` | teacher | create an evening for the school; the creator joins |
| `POST /api/evenings/{id}/participants` | teacher | join an evening of the school; `?capacityPerSlot=` sets the places per slot (default 1) |
| `GET /api/evenings` | both | teacher: evenings of the school; parent: evenings of the teachers of their children |
| `GET /api/evenings/{id}/slots?teacherId=` | parent | free slots of a teacher |
| `PATCH /api/evenings/{id}/slots/{slotId}` | teacher | change the capacity of a slot; 0 closes it |
| `DELETE /api/evenings/{id}/slots/{slotId}` | teacher | remove a slot nobody booked |
| `GET /api/evenings/{id}/overview` | teacher | the appointments per slot and the children without one |
| `POST /api/bookings` | parent | book a slot for a child |
| `GET /api/bookings` | parent | the bookings of all your children, whichever parent made them |
| `PUT /api/bookings/{id}` | parent | move a booking to another slot of the same teacher |
| `DELETE /api/bookings/{id}` | parent | cancel a booking |

Parents can book, move and cancel until 24 hours before the evening starts (`conferences.booking-cutoff` in
`application.yaml`). To see a closed booking window, create an evening for today or tomorrow.

## Tests

```
.\gradlew.bat test               # no database or container needed
.\gradlew.bat integrationTest    # real PostgreSQL in a container, needs Podman or Docker
```

(On macOS or Linux use `./gradlew`.) `integrationTest` runs 12 tests that race parents against each other for the
same place, or for moving and cancelling the same booking, and check the counters afterwards. It is a separate task so that `test` and `build` need no container.
Testcontainers talks to the Docker API:

- Docker Desktop works as is.
- With Podman, turn on its Docker API compatibility. If the cleanup container (Ryuk) fails to start under rootless
  Podman, set `TESTCONTAINERS_RYUK_DISABLED=true`.

`ArchitectureTest` is part of `test`. It fails the build when a layer depends on one further out, or when the domain or
application layer uses Spring.

## Code style

JetBrains Kotlin conventions, checked with Spotless and ktlint:

```
.\gradlew.bat spotlessApply    # format
.\gradlew.bat spotlessCheck    # verify; also part of build
```
