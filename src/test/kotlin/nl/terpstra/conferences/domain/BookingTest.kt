package nl.terpstra.conferences.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalTime
import java.util.UUID
import kotlin.test.assertEquals

class BookingTest {
    private val evening = EveningId.generate()
    private val teacher = TeacherId(UUID.randomUUID())
    private val child = ChildId(UUID.randomUUID())
    private val parent = ParentId(UUID.randomUUID())

    private fun slot(teacher: TeacherId, start: String, evening: EveningId = this.evening) =
        TimeSlot.create(evening, teacher, LocalTime.parse(start), LocalTime.parse(start).plusMinutes(15), 1)

    @Test
    fun `a booking takes over the teacher and start of its slot`() {
        val slot = slot(teacher, "18:00")
        val booking = Booking.create(slot, child, parent)
        assertEquals(slot.id, booking.slotId)
        assertEquals(teacher, booking.teacherId)
        assertEquals(LocalTime.of(18, 0), booking.slotStart)
    }

    @Test
    fun `moving keeps the booking and changes the slot`() {
        val booking = Booking.create(slot(teacher, "18:00"), child, parent)
        val target = slot(teacher, "18:30")
        val moved = booking.movedTo(target)
        assertEquals(booking.id, moved.id)
        assertEquals(target.id, moved.slotId)
        assertEquals(LocalTime.of(18, 30), moved.slotStart)
    }

    @Test
    fun `a booking cannot move to another teacher or evening`() {
        val booking = Booking.create(slot(teacher, "18:00"), child, parent)
        assertThrows<IllegalArgumentException> {
            booking.movedTo(slot(TeacherId(UUID.randomUUID()), "18:30"))
        }
        assertThrows<IllegalArgumentException> {
            booking.movedTo(slot(teacher, "18:30", EveningId.generate()))
        }
    }
}
