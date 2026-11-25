package nl.terpstra.conferences.application

import nl.terpstra.conferences.application.conference.BookingWindow
import nl.terpstra.conferences.application.conference.command.BookConversationHandler
import nl.terpstra.conferences.application.conference.command.CancelBookingHandler
import nl.terpstra.conferences.application.conference.command.ChangeSlotCapacityHandler
import nl.terpstra.conferences.application.conference.command.CreateEveningCommand
import nl.terpstra.conferences.application.conference.command.CreateEveningHandler
import nl.terpstra.conferences.application.conference.command.JoinEveningHandler
import nl.terpstra.conferences.application.conference.command.MoveBookingHandler
import nl.terpstra.conferences.application.conference.command.RemoveSlotHandler
import nl.terpstra.conferences.application.conference.query.ListEveningsHandler
import nl.terpstra.conferences.application.conference.query.ListFreeSlotsHandler
import nl.terpstra.conferences.application.conference.query.ListMyBookingsHandler
import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.SchoolId
import nl.terpstra.conferences.domain.TeacherId
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

/**
 * The handlers on an [InMemoryConferenceStore] with a few people, shared by the handler and controller tests.
 *
 * Now is 25 November 2026, 12:00, and parents can book until 24 hours before an evening starts.
 *
 * - School [school] has teachers [ms] and [mr]; school [otherSchool] has [otherTeacher].
 * - [emma] has the parents [anna] and [bram] and both teachers; [noah] has parent [carla] and teacher [ms] only.
 */
class Fixture {
    val store = InMemoryConferenceStore()

    val school = SchoolId(UUID.randomUUID())
    val otherSchool = SchoolId(UUID.randomUUID())
    val ms = TeacherId(UUID.randomUUID())
    val mr = TeacherId(UUID.randomUUID())
    val otherTeacher = TeacherId(UUID.randomUUID())
    val anna = ParentId(UUID.randomUUID())
    val bram = ParentId(UUID.randomUUID())
    val carla = ParentId(UUID.randomUUID())
    val emma = ChildId(UUID.randomUUID())
    val noah = ChildId(UUID.randomUUID())

    val clock: Clock = Clock.fixed(Instant.parse("2026-11-25T12:00:00Z"), ZoneOffset.UTC)
    private val window = BookingWindow(clock, Duration.ofHours(24))

    val createEvening = CreateEveningHandler(store, store, store, store)
    val joinEvening = JoinEveningHandler(store, store, store, store)
    val changeCapacity = ChangeSlotCapacityHandler(store)
    val removeSlot = RemoveSlotHandler(store)
    val book = BookConversationHandler(store, store, store, store, window, store)
    val move = MoveBookingHandler(store, store, store, store, window, store)
    val cancel = CancelBookingHandler(store, store, store, store, window, store)
    val listEvenings = ListEveningsHandler(store)
    val listFreeSlots = ListFreeSlotsHandler(store, store)
    val listMyBookings = ListMyBookingsHandler(store)

    init {
        store.addTeacher(ms, school)
        store.addTeacher(mr, school)
        store.addTeacher(otherTeacher, otherSchool)
        store.addChild(emma, setOf(anna, bram), setOf(ms, mr))
        store.addChild(noah, setOf(carla), setOf(ms))
    }

    /** An open evening of [school] from 18:00 to 19:00 in conversations of 15 minutes, created by [teacher]. */
    fun openEvening(teacher: TeacherId = ms, capacity: Int = 1) = createEvening.handle(
        CreateEveningCommand(
            teacher,
            LocalDate.of(2026, 12, 10),
            LocalTime.of(18, 0),
            LocalTime.of(19, 0),
            15,
            capacity,
        ),
    )

    /** An evening that starts less than 24 hours from now, so booking is closed. */
    fun closedEvening(teacher: TeacherId = ms) = createEvening.handle(
        CreateEveningCommand(teacher, LocalDate.of(2026, 11, 25), LocalTime.of(19, 0), LocalTime.of(20, 0), 15, 1),
    )
}
