package nl.terpstra.conferences.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConferenceEveningTest {
    private val school = SchoolId(UUID.randomUUID())
    private val teacher = TeacherId(UUID.randomUUID())
    private val date = LocalDate.of(2026, 12, 10)

    private fun plan(start: String = "18:00", end: String = "20:00", slotMinutes: Int = 15) =
        ConferenceEvening.plan(school, date, LocalTime.parse(start), LocalTime.parse(end), slotMinutes, teacher)

    @Test
    fun `the grid is cut into conversations`() {
        val grid = plan("18:00", "19:00", 20).grid()
        assertEquals(listOf("18:00", "18:20", "18:40").map(LocalTime::parse), grid)
    }

    @Test
    fun `a partial conversation at the end is dropped`() {
        assertEquals(7, plan("18:00", "19:50", 15).grid().size)
    }

    @Test
    fun `slots of a teacher follow the grid`() {
        val slots = plan("18:00", "18:30", 15).slotsFor(teacher, 2)
        assertEquals(listOf(LocalTime.of(18, 0), LocalTime.of(18, 15)), slots.map { it.start })
        assertEquals(listOf(LocalTime.of(18, 15), LocalTime.of(18, 30)), slots.map { it.end })
        assertTrue(slots.all { it.capacity == 2 && it.teacherId == teacher })
    }

    @Test
    fun `capacity must be at least one`() {
        assertThrows<IllegalArgumentException> { plan().slotsFor(teacher, 0) }
    }

    @Test
    fun `the evening must end after it starts`() {
        assertThrows<IllegalArgumentException> { plan("19:00", "18:00") }
        assertThrows<IllegalArgumentException> { plan("19:00", "19:00") }
    }

    @Test
    fun `a conversation takes between 5 and 60 minutes`() {
        assertThrows<IllegalArgumentException> { plan(slotMinutes = 4) }
        assertThrows<IllegalArgumentException> { plan(slotMinutes = 61) }
    }

    @Test
    fun `one conversation must fit in the evening`() {
        assertThrows<IllegalArgumentException> { plan("18:00", "18:10", 15) }
    }

    @Test
    fun `booking is open until the cutoff before the start`() {
        val evening = plan("18:00", "20:00")
        val cutoff = Duration.ofHours(24)
        assertTrue(evening.isBookingOpen(LocalDateTime.of(2026, 12, 9, 17, 59), cutoff))
        assertFalse(evening.isBookingOpen(LocalDateTime.of(2026, 12, 9, 18, 0), cutoff))
        assertFalse(evening.isBookingOpen(LocalDateTime.of(2026, 12, 10, 18, 30), cutoff))
    }
}
