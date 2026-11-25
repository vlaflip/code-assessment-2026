package nl.terpstra.conferences.application

import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.application.conference.ForbiddenException
import nl.terpstra.conferences.application.conference.NotFoundException
import nl.terpstra.conferences.application.conference.command.BookConversationCommand
import nl.terpstra.conferences.application.conference.command.CancelBookingCommand
import nl.terpstra.conferences.application.conference.command.ChangeSlotCapacityCommand
import nl.terpstra.conferences.application.conference.command.JoinEveningCommand
import nl.terpstra.conferences.application.conference.command.MoveBookingCommand
import nl.terpstra.conferences.application.conference.command.RemoveSlotCommand
import nl.terpstra.conferences.application.conference.query.ListFreeSlotsQuery
import nl.terpstra.conferences.application.conference.query.ListMyBookingsQuery
import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TeacherId
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConferenceHandlersTest {
    private val f = Fixture()

    private fun freeSlots(parent: ParentId, evening: EveningId, teacher: TeacherId) =
        f.listFreeSlots.handle(ListFreeSlotsQuery(parent, evening, teacher))

    private fun slotAt(evening: EveningId, teacher: TeacherId, time: String): SlotId {
        val start = LocalTime.parse(time)
        return SlotId(freeSlots(f.anna, evening, teacher).first { it.start == start }.id)
    }

    private fun book(parent: ParentId, slot: SlotId, child: ChildId) =
        f.book.handle(BookConversationCommand(parent, slot, child))

    @Test
    fun `creating an evening creates the slots of the creator on the grid`() {
        val evening = f.openEvening()
        val starts = freeSlots(f.anna, evening, f.ms).map { it.start }
        assertEquals(listOf("18:00", "18:15", "18:30", "18:45").map(LocalTime::parse), starts)
    }

    @Test
    fun `a teacher of the school can join and gets own slots`() {
        val evening = f.openEvening()
        f.joinEvening.handle(JoinEveningCommand(f.mr, evening, 2))
        val slots = freeSlots(f.anna, evening, f.mr)
        assertEquals(4, slots.size)
        assertTrue(slots.all { it.capacity == 2 })
    }

    @Test
    fun `joining twice does not create extra slots`() {
        val evening = f.openEvening()
        f.joinEvening.handle(JoinEveningCommand(f.mr, evening, 1))
        f.joinEvening.handle(JoinEveningCommand(f.mr, evening, 1))
        assertEquals(4, freeSlots(f.anna, evening, f.mr).size)
    }

    @Test
    fun `a teacher of another school cannot join`() {
        val evening = f.openEvening()
        assertThrows<ForbiddenException> { f.joinEvening.handle(JoinEveningCommand(f.otherTeacher, evening, 1)) }
    }

    @Test
    fun `a booking is visible to every parent of the child`() {
        val evening = f.openEvening()
        book(f.anna, slotAt(evening, f.ms, "18:15"), f.emma)

        val seenByBram = f.listMyBookings.handle(ListMyBookingsQuery(f.bram))
        assertEquals(1, seenByBram.size)
        assertEquals(f.anna.value, seenByBram.single().bookedById)
        assertTrue(f.listMyBookings.handle(ListMyBookingsQuery(f.carla)).isEmpty())
    }

    @Test
    fun `a full slot cannot be booked`() {
        val evening = f.openEvening()
        val slot = slotAt(evening, f.ms, "18:00")
        book(f.anna, slot, f.emma)
        assertThrows<ConflictException> { book(f.carla, slot, f.noah) }
    }

    @Test
    fun `a slot with capacity two takes two children`() {
        val evening = f.openEvening(capacity = 2)
        val slot = slotAt(evening, f.ms, "18:00")
        book(f.anna, slot, f.emma)
        book(f.carla, slot, f.noah)
        assertTrue(freeSlots(f.anna, evening, f.ms).none { it.id == slot.value })
    }

    @Test
    fun `a parent can only book for their own child`() {
        val evening = f.openEvening()
        assertThrows<ForbiddenException> { book(f.carla, slotAt(evening, f.ms, "18:00"), f.emma) }
    }

    @Test
    fun `a child can only book a teacher who teaches them`() {
        val evening = f.openEvening()
        f.joinEvening.handle(JoinEveningCommand(f.mr, evening, 1))
        assertThrows<ForbiddenException> { book(f.carla, slotAt(evening, f.mr, "18:00"), f.noah) }
    }

    @Test
    fun `booking is closed within 24 hours of the evening`() {
        val evening = f.closedEvening()
        assertThrows<ConflictException> { book(f.anna, slotAt(evening, f.ms, "19:00"), f.emma) }
    }

    @Test
    fun `a child has one conversation per teacher`() {
        val evening = f.openEvening()
        book(f.anna, slotAt(evening, f.ms, "18:00"), f.emma)
        assertThrows<ConflictException> { book(f.bram, slotAt(evening, f.ms, "18:15"), f.emma) }
    }

    @Test
    fun `a child cannot have two conversations at the same time and the failed booking keeps its place free`() {
        val evening = f.openEvening()
        f.joinEvening.handle(JoinEveningCommand(f.mr, evening, 1))
        book(f.anna, slotAt(evening, f.ms, "18:00"), f.emma)

        val clash = slotAt(evening, f.mr, "18:00")
        assertThrows<ConflictException> { book(f.bram, clash, f.emma) }
        assertTrue(freeSlots(f.anna, evening, f.mr).any { it.id == clash.value })
    }

    @Test
    fun `moving frees the old slot and takes the new one`() {
        val evening = f.openEvening()
        val first = slotAt(evening, f.ms, "18:00")
        val second = slotAt(evening, f.ms, "18:30")
        val booking = book(f.anna, first, f.emma)

        f.move.handle(MoveBookingCommand(f.bram, booking, second))

        val free = freeSlots(f.anna, evening, f.ms).map { it.id }
        assertTrue(first.value in free)
        assertTrue(second.value !in free)
        assertEquals(LocalTime.of(18, 30), f.listMyBookings.handle(ListMyBookingsQuery(f.anna)).single().start)
    }

    @Test
    fun `moving to the same slot does nothing`() {
        val evening = f.openEvening()
        val slot = slotAt(evening, f.ms, "18:00")
        val booking = book(f.anna, slot, f.emma)
        f.move.handle(MoveBookingCommand(f.anna, booking, slot))
        assertTrue(freeSlots(f.anna, evening, f.ms).none { it.id == slot.value })
    }

    @Test
    fun `moving to a full slot fails and keeps the booking where it was`() {
        val evening = f.openEvening()
        val taken = slotAt(evening, f.ms, "18:30")
        book(f.carla, taken, f.noah)
        val first = slotAt(evening, f.ms, "18:00")
        val booking = book(f.anna, first, f.emma)

        assertThrows<ConflictException> { f.move.handle(MoveBookingCommand(f.anna, booking, taken)) }
        assertEquals(LocalTime.of(18, 0), f.listMyBookings.handle(ListMyBookingsQuery(f.anna)).single().start)
    }

    @Test
    fun `a booking cannot move to another teacher`() {
        val evening = f.openEvening()
        f.joinEvening.handle(JoinEveningCommand(f.mr, evening, 1))
        val booking = book(f.anna, slotAt(evening, f.ms, "18:00"), f.emma)
        assertThrows<IllegalArgumentException> {
            f.move.handle(MoveBookingCommand(f.anna, booking, slotAt(evening, f.mr, "18:15")))
        }
    }

    @Test
    fun `only a parent of the child can move or cancel a booking`() {
        val evening = f.openEvening()
        val booking = book(f.anna, slotAt(evening, f.ms, "18:00"), f.emma)
        assertThrows<ForbiddenException> { f.cancel.handle(CancelBookingCommand(f.carla, booking)) }
    }

    @Test
    fun `cancelling frees the slot and a second cancel is not found`() {
        val evening = f.openEvening()
        val slot = slotAt(evening, f.ms, "18:00")
        val booking = book(f.anna, slot, f.emma)

        f.cancel.handle(CancelBookingCommand(f.bram, booking))

        assertTrue(freeSlots(f.anna, evening, f.ms).any { it.id == slot.value })
        assertThrows<NotFoundException> { f.cancel.handle(CancelBookingCommand(f.bram, booking)) }
    }

    @Test
    fun `a slot with capacity zero cannot be booked`() {
        val evening = f.openEvening()
        val slot = slotAt(evening, f.ms, "18:00")
        f.changeCapacity.handle(ChangeSlotCapacityCommand(f.ms, evening, slot, 0))
        assertThrows<ConflictException> { book(f.anna, slot, f.emma) }
    }

    @Test
    fun `capacity cannot drop below the number of bookings`() {
        val evening = f.openEvening(capacity = 2)
        val slot = slotAt(evening, f.ms, "18:00")
        book(f.anna, slot, f.emma)
        book(f.carla, slot, f.noah)
        assertThrows<ConflictException> { f.changeCapacity.handle(ChangeSlotCapacityCommand(f.ms, evening, slot, 1)) }
    }

    @Test
    fun `an empty slot can be removed and a booked one cannot`() {
        val evening = f.openEvening()
        val empty = slotAt(evening, f.ms, "18:00")
        val booked = slotAt(evening, f.ms, "18:15")
        book(f.anna, booked, f.emma)

        f.removeSlot.handle(RemoveSlotCommand(f.ms, evening, empty))

        assertTrue(freeSlots(f.anna, evening, f.ms).none { it.id == empty.value })
        assertThrows<ConflictException> { f.removeSlot.handle(RemoveSlotCommand(f.ms, evening, booked)) }
    }

    @Test
    fun `a teacher can only change their own slots`() {
        val evening = f.openEvening()
        f.joinEvening.handle(JoinEveningCommand(f.mr, evening, 1))
        val slotOfMs = slotAt(evening, f.ms, "18:00")
        assertThrows<ForbiddenException> { f.removeSlot.handle(RemoveSlotCommand(f.mr, evening, slotOfMs)) }
        assertThrows<ForbiddenException> {
            f.changeCapacity.handle(ChangeSlotCapacityCommand(f.mr, evening, slotOfMs, 0))
        }
    }

    @Test
    fun `free slots are only shown for a teacher of the parent's children`() {
        val evening = f.openEvening()
        f.joinEvening.handle(JoinEveningCommand(f.mr, evening, 1))
        assertThrows<ForbiddenException> { freeSlots(f.carla, evening, f.mr) }
    }
}
