# Decisions

## Architecture

Kotlin and Spring Boot on PostgreSQL, in four layers. Dependencies point inward:
`domain` <- `application` <- `infrastructure` and `presentation`. The domain and application layers have no Spring
imports, and an ArchUnit test fails the build if that changes.

Writes and reads take different paths. A write goes controller, command handler, domain entity, repository port. A
read goes controller, query handler, read model, SQL, DTO, and skips the domain. To book a slot, the handler checks
that the parent owns the child, that the teacher teaches the child and that the booking window is open. Then one
transaction takes a place in the slot and inserts the booking.

I chose Clean Architecture with CQRS because the booking rules can be tested without a database or a web server, and
because the reads (overview, free slots) have a different shape from the writes and can change on their own. It costs
more types than a four-hour service strictly needs. I accept that: I prefer code that is readable and easy to
maintain over fewer files. It is also a setup I have used before and can explain line by line.

The write side uses plain SQL through `JdbcClient`, with no JPA. The booking rules are conditional statements, and an
explicit statement shows what runs. Flyway manages the schema. I picked PostgreSQL because the capacity rule needs
real transactions and constraints; an in-memory store would have hidden the one hard question of this assignment.

## Rules I chose

- An evening belongs to a school and has one time grid. A teacher creates it and the other teachers of the school
  join it, which creates their slots on the same grid. Because the grid is shared, two conversations of a child
  overlap exactly when they start at the same time, and a unique constraint can enforce that.
- A child has one conversation per teacher per evening and never two at the same time.
- A parent books only for their own child and only with a teacher who teaches that child. Every parent of the child
  sees, moves and cancels the booking.
- A booking moves only to another slot of the same teacher. A second cancel is a 404.
- Parents can book, move and cancel until 24 hours before the evening starts (configurable). That gives the teacher a
  stable overview. Teachers can still change their slots after that.
- A slot with bookings can't be removed (409). For a break, the teacher sets the capacity to 0, which closes the
  slot without touching its bookings. The capacity can't drop below the number of bookings.
- The overview also lists the teacher's children who have not booked yet, so the teacher knows whom to chase.
- Times are local. The service compares them in one configured zone (`Europe/Amsterdam`), so all schools share it.
  Identity comes from the headers `X-User-Id` and `X-User-Role`.

## Concurrency

A place is taken with one conditional statement: `update time_slot set booked = booked + 1 where id = ? and
booked < capacity`. If no row changes, the slot is full. The booking is inserted in the same transaction, and
unique constraints on (evening, teacher, child) and (evening, child, start time) reject a double booking. A retried
request therefore gets a 409 and never creates a second booking. A move or cancel only changes the booking while it
is still in the slot the request read, so two changes to the same booking at once can't give a place back twice.
Check constraints on the table are a last safeguard.

An `@Version` column (optimistic locking) might have been the better solution. It would keep the concurrency
protection inside the domain entity instead of leaving it to the database. I did not choose it because it adds
complexity and does not scale under heavy load: a popular slot would produce many conflicts and retries.

The in-memory repository in the unit tests does not protect against concurrency problems, so for that I rely on the
database. The integration tests run against a real PostgreSQL (Testcontainers) and race 20 parents for the last place
in a slot, two parents of one child, one child with two teachers, and moves and cancels of one booking at the same
time. They run in a separate Gradle
task so that `gradlew test` needs no container.

## Left out

- Authentication, and managing schools, teachers, parents and children. They are fixed test data.
- Notifications. A message broker that handles the bookings and tells the other parent and the teacher when
  something changes would make this much friendlier. It would also mean rethinking the concurrency strategy and
  adding idempotency rules, so that messages are not processed twice or in the wrong order.
- An `Idempotency-Key` header. The constraints already make booking safe to retry.
- Editing or deleting an evening, leaving an evening, and a waiting list for full slots.
- Rejecting evenings in the past, paging, and a UI.

## What goes wrong first at a hundred schools

I have not load tested this. My expectations, in order:

1. The identity headers. Anyone can send any ID. This has to go before real parents use it.
2. The moment the invitations go out. Many parents book at once and the default connection pool (10 connections)
   fills up, so requests queue and then time out. The service is stateless, so more instances help, but a queue in
   front of the bookings is the better answer.
3. Missing indexes (`booking.slot_id` has none) and unpaged overview and parent queries.
4. No notifications, so a parent only finds out about a change by looking.

## How I used AI

I worked with Claude Code in the terminal as a pair programming partner, not as a group of agents. I started by
having it read an earlier project of mine so that the stack, architecture and code style carry over. I made the
decisions in this file and asked questions when I wanted something explained: the locking choice, the evening
scope, the cutoff, what happens to a booked slot. It wrote the code, tests and documents from a plan I approved
first. It also started the app against a PostgreSQL container and walked through the API, which found a bug the
tests had missed: joining an evening without a request body returned 415. I reviewed the result and I can explain
all of it.
