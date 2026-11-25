package nl.terpstra.conferences.application.conference

import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

data class EveningDto(
    val id: UUID,
    val schoolId: UUID,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val slotMinutes: Int,
)

data class SlotDto(
    val id: UUID,
    val teacherId: UUID,
    val start: LocalTime,
    val end: LocalTime,
    val capacity: Int,
    val booked: Int,
)

/** A booking as a parent sees it: for any of their children, whichever parent made it. */
data class BookingDto(
    val id: UUID,
    val eveningId: UUID,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val teacherId: UUID,
    val teacherName: String,
    val childId: UUID,
    val childName: String,
    val bookedById: UUID,
    val bookedByName: String,
)

data class ChildDto(val id: UUID, val name: String)

/** One conversation in the overview of a teacher: which child comes, and with which parent. */
data class AppointmentDto(
    val bookingId: UUID,
    val childId: UUID,
    val childName: String,
    val parentId: UUID,
    val parentName: String,
)

data class OverviewSlotDto(
    val slotId: UUID,
    val start: LocalTime,
    val end: LocalTime,
    val capacity: Int,
    val appointments: List<AppointmentDto>,
)

/** The evening of one teacher: every slot with its appointments, and the children without a booking yet. */
data class OverviewDto(
    val eveningId: UUID,
    val date: LocalDate,
    val teacherId: UUID,
    val slots: List<OverviewSlotDto>,
    val childrenWithoutBooking: List<ChildDto>,
)
