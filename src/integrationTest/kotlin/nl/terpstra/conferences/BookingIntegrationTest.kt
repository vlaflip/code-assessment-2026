package nl.terpstra.conferences

import nl.terpstra.conferences.application.conference.Actor
import nl.terpstra.conferences.application.conference.ConferenceReadModel
import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.application.conference.NotFoundException
import nl.terpstra.conferences.application.conference.Role
import nl.terpstra.conferences.application.conference.command.BookConversationCommand
import nl.terpstra.conferences.application.conference.command.BookConversationHandler
import nl.terpstra.conferences.application.conference.command.CancelBookingCommand
import nl.terpstra.conferences.application.conference.command.CancelBookingHandler
import nl.terpstra.conferences.application.conference.command.ChangeSlotCapacityCommand
import nl.terpstra.conferences.application.conference.command.ChangeSlotCapacityHandler
import nl.terpstra.conferences.application.conference.command.CreateEveningCommand
import nl.terpstra.conferences.application.conference.command.CreateEveningHandler
import nl.terpstra.conferences.application.conference.command.JoinEveningCommand
import nl.terpstra.conferences.application.conference.command.JoinEveningHandler
import nl.terpstra.conferences.application.conference.command.MoveBookingCommand
import nl.terpstra.conferences.application.conference.command.MoveBookingHandler
import nl.terpstra.conferences.application.conference.command.RemoveSlotCommand
import nl.terpstra.conferences.application.conference.command.RemoveSlotHandler
import nl.terpstra.conferences.application.conference.query.ListEveningsHandler
import nl.terpstra.conferences.application.conference.query.ListEveningsQuery
import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TeacherId
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Runs the handlers against a real PostgreSQL. The in-memory tests can't show that the atomic update and the
 * unique constraints hold when requests really run at the same time, so these tests do.
 *
 * Every test makes its own teachers, parents and children, so the tests don't influence each other.
 */
@SpringBootTest
@Testcontainers
class BookingIntegrationTest {
    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer(
            // Fully qualified, like compose.yaml, so Podman doesn't have to guess the registry.
            DockerImageName.parse("docker.io/library/postgres:17").asCompatibleSubstituteFor("postgres"),
        )

        private val SCHOOL = UUID.fromString("5c000000-0000-0000-0000-000000000001")
    }

    @Autowired lateinit var jdbc: JdbcClient

    @Autowired lateinit var createEvening: CreateEveningHandler

    @Autowired lateinit var joinEvening: JoinEveningHandler

    @Autowired lateinit var changeCapacity: ChangeSlotCapacityHandler

    @Autowired lateinit var removeSlot: RemoveSlotHandler

    @Autowired lateinit var book: BookConversationHandler

    @Autowired lateinit var move: MoveBookingHandler

    @Autowired lateinit var cancel: CancelBookingHandler

    @Autowired lateinit var listEvenings: ListEveningsHandler

    @Autowired lateinit var readModel: ConferenceReadModel

    // Test data. The people are inserted straight into the tables, like the seed migration does.

    private fun newTeacher(): TeacherId {
        val id = UUID.randomUUID()
        jdbc.sql("insert into teacher (id, school_id, name) values (:id, :school, 'Teacher')")
            .param("id", id).param("school", SCHOOL).update()
        return TeacherId(id)
    }

    private fun newParent(): ParentId {
        val id = UUID.randomUUID()
        jdbc.sql("insert into parent (id, name) values (:id, 'Parent')").param("id", id).update()
        return ParentId(id)
    }

    private fun newChild(parents: List<ParentId>, teachers: List<TeacherId>): ChildId {
        val id = UUID.randomUUID()
        jdbc.sql("insert into child (id, name) values (:id, :name)")
            .param("id", id).param("name", "Child ${id.toString().take(4)}").update()
        parents.forEach {
            jdbc.sql("insert into child_parent (child_id, parent_id) values (:child, :parent)")
                .param("child", id).param("parent", it.value).update()
        }
        teachers.forEach {
            jdbc.sql("insert into teacher_child (teacher_id, child_id) values (:teacher, :child)")
                .param("teacher", it.value).param("child", id).update()
        }
        return ChildId(id)
    }

    private fun newEvening(teacher: TeacherId, capacity: Int = 1) = createEvening.handle(
        CreateEveningCommand(
            teacher,
            LocalDate.now().plusDays(30),
            LocalTime.of(18, 0),
            LocalTime.of(19, 0),
            15,
            capacity,
        ),
    )

    private fun slotAt(evening: EveningId, teacher: TeacherId, time: String) = SlotId(
        jdbc.sql("select id from time_slot where evening_id = :e and teacher_id = :t and start_time = :s")
            .param("e", evening.value).param("t", teacher.value).param("s", LocalTime.parse(time))
            .query(UUID::class.java).single(),
    )

    private fun bookedOf(slot: SlotId) = jdbc.sql("select booked from time_slot where id = :id")
        .param("id", slot.value).query(Int::class.java).single()

    private fun bookingCount(evening: EveningId) = jdbc.sql("select count(*) from booking where evening_id = :e")
        .param("e", evening.value).query(Int::class.java).single()

    private fun sumOfBooked(evening: EveningId) =
        jdbc.sql("select coalesce(sum(booked), 0) from time_slot where evening_id = :e")
            .param("e", evening.value).query(Int::class.java).single()

    private fun attempt(parent: ParentId, slot: SlotId, child: ChildId): () -> Unit = {
        book.handle(BookConversationCommand(parent, slot, child))
    }

    /** Runs all [tasks] at the same moment and returns what each of them threw, or `null` if it succeeded. */
    private fun raceAll(tasks: List<() -> Unit>): List<Throwable?> {
        val pool = Executors.newFixedThreadPool(tasks.size)
        val ready = CountDownLatch(tasks.size)
        val go = CountDownLatch(1)
        try {
            val futures: List<Future<Throwable?>> = tasks.map { task ->
                pool.submit<Throwable?> {
                    ready.countDown()
                    go.await()
                    runCatching(task).exceptionOrNull()
                }
            }
            ready.await()
            go.countDown()
            return futures.map { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    /** The invariant everything else relies on: every slot counts exactly the bookings it holds. */
    private fun assertCountersMatchBookings(evening: EveningId) {
        val wrong = jdbc
            .sql(
                """
                select s.start_time, s.booked, (select count(*) from booking b where b.slot_id = s.id) as actual
                from time_slot s where s.evening_id = :e
                """.trimIndent(),
            )
            .param("e", evening.value)
            .query { rs, _ -> Triple(rs.getString(1), rs.getInt(2), rs.getInt(3)) }
            .list()
            .filter { it.second != it.third }
        assertTrue(wrong.isEmpty(), "Slots whose counter does not match their bookings (start, booked, actual): $wrong")
    }

    private fun assertOneSucceeded(outcomes: List<Throwable?>) {
        assertEquals(1, outcomes.count { it == null }, "Exactly one request should succeed: $outcomes")
        assertTrue(
            outcomes.filterNotNull().all { it is ConflictException },
            "All others should be conflicts: $outcomes",
        )
    }

    @Test
    fun `of many parents racing for the last place exactly one succeeds`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher)
        val slot = slotAt(evening, teacher, "18:00")
        val contenders = (1..20).map {
            val parent = newParent()
            parent to newChild(listOf(parent), listOf(teacher))
        }

        val outcomes = raceAll(contenders.map { (parent, child) -> attempt(parent, slot, child) })

        assertOneSucceeded(outcomes)
        assertEquals(1, bookedOf(slot))
        assertEquals(1, bookingCount(evening))
    }

    @Test
    fun `a slot with capacity three takes exactly three of ten racing parents`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher, capacity = 3)
        val slot = slotAt(evening, teacher, "18:00")
        val contenders = (1..10).map {
            val parent = newParent()
            parent to newChild(listOf(parent), listOf(teacher))
        }

        val outcomes = raceAll(contenders.map { (parent, child) -> attempt(parent, slot, child) })

        assertEquals(3, outcomes.count { it == null })
        assertEquals(3, bookedOf(slot))
        assertEquals(3, bookingCount(evening))
    }

    @Test
    fun `two parents of one child cannot book the same child twice and no place stays reserved`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher)
        val mother = newParent()
        val father = newParent()
        val child = newChild(listOf(mother, father), listOf(teacher))
        val times = listOf("18:00", "18:15", "18:30", "18:45").map { slotAt(evening, teacher, it) }

        val outcomes = raceAll(
            times.flatMap { slot -> listOf(mother, father).map { parent -> attempt(parent, slot, child) } },
        )

        assertOneSucceeded(outcomes)
        assertEquals(1, bookingCount(evening))
        assertEquals(1, sumOfBooked(evening), "The places of the failed bookings must be given back")
    }

    @Test
    fun `a child cannot be in two conversations at the same time`() {
        val first = newTeacher()
        val second = newTeacher()
        val evening = newEvening(first)
        joinEvening.handle(JoinEveningCommand(second, evening, 1))
        val parent = newParent()
        val child = newChild(listOf(parent), listOf(first, second))

        val outcomes = raceAll(
            listOf(first, second).map { teacher -> attempt(parent, slotAt(evening, teacher, "18:00"), child) },
        )

        assertOneSucceeded(outcomes)
        assertEquals(1, sumOfBooked(evening))
    }

    @Test
    fun `racing moves of one booking keep the counters right`() {
        repeat(5) {
            val teacher = newTeacher()
            val evening = newEvening(teacher, capacity = 10)
            val mother = newParent()
            val father = newParent()
            val child = newChild(listOf(mother, father), listOf(teacher))
            val booking = book.handle(BookConversationCommand(mother, slotAt(evening, teacher, "18:00"), child))
            val targets = listOf("18:15", "18:30", "18:45").map { slotAt(evening, teacher, it) }

            val outcomes = raceAll(
                (0 until 9).map { i ->
                    val parent = if (i % 2 == 0) mother else father
                    val task: () -> Unit = { move.handle(MoveBookingCommand(parent, booking, targets[i % 3])) }
                    task
                },
            )

            assertTrue(outcomes.any { it == null }, "At least one move should succeed: $outcomes")
            assertTrue(
                outcomes.filterNotNull().all {
                    it is ConflictException
                },
                "Others should be conflicts: $outcomes",
            )
            assertEquals(1, bookingCount(evening))
            assertEquals(1, sumOfBooked(evening))
            assertCountersMatchBookings(evening)
        }
    }

    @Test
    fun `a move and a cancel of the same booking at once keep the counters right`() {
        repeat(5) {
            val teacher = newTeacher()
            val evening = newEvening(teacher)
            val mother = newParent()
            val father = newParent()
            val child = newChild(listOf(mother, father), listOf(teacher))
            val booking = book.handle(BookConversationCommand(mother, slotAt(evening, teacher, "18:00"), child))
            val target = slotAt(evening, teacher, "18:30")

            val outcomes = raceAll(
                listOf(
                    { move.handle(MoveBookingCommand(mother, booking, target)) },
                    { cancel.handle(CancelBookingCommand(father, booking)) },
                ),
            )

            assertTrue(outcomes.any { it == null }, "One of the two should succeed: $outcomes")
            assertTrue(outcomes.filterNotNull().all { it is ConflictException }, "The other is a conflict: $outcomes")
            assertCountersMatchBookings(evening)
        }
    }

    @Test
    fun `two cancels of the same booking at once give the place back once`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher)
        val mother = newParent()
        val father = newParent()
        val child = newChild(listOf(mother, father), listOf(teacher))
        val slot = slotAt(evening, teacher, "18:00")
        val booking = book.handle(BookConversationCommand(mother, slot, child))

        val outcomes = raceAll(
            listOf(mother, father).map { parent -> { cancel.handle(CancelBookingCommand(parent, booking)) } },
        )

        assertEquals(1, outcomes.count { it == null }, "Exactly one cancel should succeed: $outcomes")
        assertTrue(outcomes.filterNotNull().single() is NotFoundException)
        assertEquals(0, bookedOf(slot))
        assertCountersMatchBookings(evening)
    }

    @Test
    fun `moving and cancelling keep the counters right`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher)
        val parent = newParent()
        val child = newChild(listOf(parent), listOf(teacher))
        val first = slotAt(evening, teacher, "18:00")
        val second = slotAt(evening, teacher, "18:15")
        val booking = book.handle(BookConversationCommand(parent, first, child))

        move.handle(MoveBookingCommand(parent, booking, second))
        assertEquals(0, bookedOf(first))
        assertEquals(1, bookedOf(second))

        cancel.handle(CancelBookingCommand(parent, booking))
        assertEquals(0, sumOfBooked(evening))
        assertEquals(0, bookingCount(evening))
    }

    @Test
    fun `moving to a full slot fails and leaves the booking in place`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher)
        val parent = newParent()
        val other = newParent()
        val child = newChild(listOf(parent), listOf(teacher))
        val otherChild = newChild(listOf(other), listOf(teacher))
        val first = slotAt(evening, teacher, "18:00")
        val taken = slotAt(evening, teacher, "18:15")
        val booking = book.handle(BookConversationCommand(parent, first, child))
        book.handle(BookConversationCommand(other, taken, otherChild))

        assertThrows<ConflictException> { move.handle(MoveBookingCommand(parent, booking, taken)) }

        assertEquals(1, bookedOf(first))
        assertEquals(1, bookedOf(taken))
    }

    @Test
    fun `a booked slot cannot be removed or closed below its bookings`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher)
        val parent = newParent()
        val child = newChild(listOf(parent), listOf(teacher))
        val slot = slotAt(evening, teacher, "18:00")
        book.handle(BookConversationCommand(parent, slot, child))

        assertThrows<ConflictException> { removeSlot.handle(RemoveSlotCommand(teacher, evening, slot)) }
        assertThrows<ConflictException> {
            changeCapacity.handle(ChangeSlotCapacityCommand(teacher, evening, slot, 0))
        }

        val empty = slotAt(evening, teacher, "18:15")
        changeCapacity.handle(ChangeSlotCapacityCommand(teacher, evening, empty, 0))
        val other = newParent()
        val otherChild = newChild(listOf(other), listOf(teacher))
        assertThrows<ConflictException> { book.handle(BookConversationCommand(other, empty, otherChild)) }
        removeSlot.handle(RemoveSlotCommand(teacher, evening, empty))
        assertEquals(3, readModel.overview(evening, teacher)?.slots?.size)
    }

    @Test
    fun `the overview shows who comes when and who has no booking yet`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher)
        val mother = newParent()
        val father = newParent()
        val emma = newChild(listOf(mother, father), listOf(teacher))
        newChild(listOf(newParent()), listOf(teacher))
        book.handle(BookConversationCommand(father, slotAt(evening, teacher, "18:30"), emma))

        val overview = readModel.overview(evening, teacher)!!

        val appointment = overview.slots.single { it.start == LocalTime.of(18, 30) }.appointments.single()
        assertEquals(emma.value, appointment.childId)
        assertEquals(father.value, appointment.parentId)
        assertEquals(1, overview.childrenWithoutBooking.size)
        assertTrue(overview.childrenWithoutBooking.none { it.id == emma.value })
    }

    @Test
    fun `evenings are listed for the teacher's school and for parents of the teacher's children`() {
        val teacher = newTeacher()
        val evening = newEvening(teacher)
        val parent = newParent()
        newChild(listOf(parent), listOf(teacher))
        val stranger = newParent()

        assertTrue(
            listEvenings.handle(ListEveningsQuery(Actor(teacher.value, Role.TEACHER))).any {
                it.id ==
                    evening.value
            },
        )
        assertTrue(
            listEvenings.handle(ListEveningsQuery(Actor(parent.value, Role.PARENT))).any {
                it.id == evening.value
            },
        )
        assertTrue(listEvenings.handle(ListEveningsQuery(Actor(stranger.value, Role.PARENT))).isEmpty())
    }
}
