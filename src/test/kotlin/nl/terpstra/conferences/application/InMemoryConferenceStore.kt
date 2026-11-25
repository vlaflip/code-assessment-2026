package nl.terpstra.conferences.application

import nl.terpstra.conferences.application.conference.BookingDto
import nl.terpstra.conferences.application.conference.BookingRepository
import nl.terpstra.conferences.application.conference.ConferenceReadModel
import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.application.conference.Directory
import nl.terpstra.conferences.application.conference.EveningDto
import nl.terpstra.conferences.application.conference.EveningRepository
import nl.terpstra.conferences.application.conference.OverviewDto
import nl.terpstra.conferences.application.conference.SlotDto
import nl.terpstra.conferences.application.conference.SlotRepository
import nl.terpstra.conferences.application.conference.TransactionRunner
import nl.terpstra.conferences.domain.Booking
import nl.terpstra.conferences.domain.BookingId
import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.ConferenceEvening
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.SchoolId
import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TeacherId
import nl.terpstra.conferences.domain.TimeSlot

/**
 * All ports in memory, for tests that need no database.
 *
 * It copies the rules the database enforces (capacity, the two unique constraints, rollback), but it is not a
 * proof that those rules hold under concurrency: that is what the integration tests are for.
 * Names in the DTOs are the IDs, and [overview] is not implemented.
 */
class InMemoryConferenceStore :
    EveningRepository,
    SlotRepository,
    BookingRepository,
    Directory,
    ConferenceReadModel,
    TransactionRunner {
    private class SlotState(val slot: TimeSlot, var capacity: Int, var booked: Int)

    private val evenings = linkedMapOf<EveningId, ConferenceEvening>()
    private var slots = linkedMapOf<SlotId, SlotState>()
    private var bookings = linkedMapOf<BookingId, Booking>()

    private val schoolOfTeacher = mutableMapOf<TeacherId, SchoolId>()
    private val parentsOfChild = mutableMapOf<ChildId, Set<ParentId>>()
    private val teachersOfChild = mutableMapOf<ChildId, Set<TeacherId>>()

    fun addTeacher(teacher: TeacherId, school: SchoolId) {
        schoolOfTeacher[teacher] = school
    }

    fun addChild(child: ChildId, parents: Set<ParentId>, teachers: Set<TeacherId>) {
        parentsOfChild[child] = parents
        teachersOfChild[child] = teachers
    }

    // EveningRepository

    override fun add(evening: ConferenceEvening) {
        evenings[evening.id] = evening
    }

    override fun findById(id: EveningId): ConferenceEvening? = evenings[id]

    // SlotRepository

    override fun addAll(slots: List<TimeSlot>) {
        slots.forEach { slot ->
            val exists = this.slots.values.any {
                it.slot.eveningId == slot.eveningId && it.slot.teacherId == slot.teacherId &&
                    it.slot.start == slot.start
            }
            if (!exists) this.slots[slot.id] = SlotState(slot, slot.capacity, 0)
        }
    }

    override fun findById(id: SlotId): TimeSlot? = slots[id]?.let {
        TimeSlot.restore(it.slot.id, it.slot.eveningId, it.slot.teacherId, it.slot.start, it.slot.end, it.capacity)
    }

    override fun tryReserve(id: SlotId): Boolean {
        val state = slots[id] ?: return false
        if (state.booked >= state.capacity) return false
        state.booked++
        return true
    }

    override fun release(id: SlotId) {
        slots[id]?.let { if (it.booked > 0) it.booked-- }
    }

    override fun changeCapacity(id: SlotId, capacity: Int): Boolean {
        val state = slots[id] ?: return false
        if (state.booked > capacity) return false
        state.capacity = capacity
        return true
    }

    override fun deleteIfEmpty(id: SlotId): Boolean {
        val state = slots[id] ?: return false
        if (state.booked > 0) return false
        slots.remove(id)
        return true
    }

    // BookingRepository

    override fun add(booking: Booking) {
        checkUnique(booking)
        bookings[booking.id] = booking
    }

    override fun findById(id: BookingId): Booking? = bookings[id]

    override fun move(booking: Booking, from: SlotId): Boolean {
        if (bookings[booking.id]?.slotId != from) return false
        checkUnique(booking)
        bookings[booking.id] = booking
        return true
    }

    override fun delete(id: BookingId, slot: SlotId): Boolean {
        if (bookings[id]?.slotId != slot) return false
        bookings.remove(id)
        return true
    }

    private fun checkUnique(booking: Booking) {
        val others = bookings.values.filter { it.id != booking.id && it.eveningId == booking.eveningId }
        if (others.any { it.childId == booking.childId && it.teacherId == booking.teacherId }) {
            throw ConflictException("This child already has a conversation with this teacher")
        }
        if (others.any { it.childId == booking.childId && it.slotStart == booking.slotStart }) {
            throw ConflictException("This child already has a conversation at that time")
        }
    }

    // Directory

    override fun schoolOf(teacher: TeacherId): SchoolId? = schoolOfTeacher[teacher]

    override fun isParentOf(parent: ParentId, child: ChildId) = parent in parentsOfChild[child].orEmpty()

    override fun teaches(teacher: TeacherId, child: ChildId) = teacher in teachersOfChild[child].orEmpty()

    override fun teachesChildOf(teacher: TeacherId, parent: ParentId) =
        parentsOfChild.any { (child, parents) -> parent in parents && teacher in teachersOfChild[child].orEmpty() }

    // TransactionRunner: restores the state from before the block when it throws, like a database rollback.

    override fun <T> run(block: () -> T): T {
        val slotsBefore = slots.mapValues { SlotState(it.value.slot, it.value.capacity, it.value.booked) }
        val bookingsBefore = LinkedHashMap(bookings)
        try {
            return block()
        } catch (e: RuntimeException) {
            slots = LinkedHashMap(slotsBefore)
            bookings = bookingsBefore
            throw e
        }
    }

    // ConferenceReadModel

    override fun eveningsOfSchoolOf(teacher: TeacherId): List<EveningDto> = evenings.values
        .filter { it.schoolId == schoolOfTeacher[teacher] }
        .map { it.toDto() }

    override fun eveningsForParent(parent: ParentId): List<EveningDto> = evenings.values
        .filter { evening ->
            slots.values.any { it.slot.eveningId == evening.id && teachesChildOf(it.slot.teacherId, parent) }
        }
        .map { it.toDto() }

    override fun freeSlots(evening: EveningId, teacher: TeacherId): List<SlotDto> = slots.values
        .filter { it.slot.eveningId == evening && it.slot.teacherId == teacher && it.booked < it.capacity }
        .sortedBy { it.slot.start }
        .map { it.toDto() }

    override fun bookingsOf(parent: ParentId): List<BookingDto> = bookings.values
        .filter { isParentOf(parent, it.childId) }
        .map { booking ->
            val evening = evenings.getValue(booking.eveningId)
            val slot = slots.getValue(booking.slotId).slot
            BookingDto(
                booking.id.value,
                booking.eveningId.value,
                evening.date,
                slot.start,
                slot.end,
                booking.teacherId.value,
                booking.teacherId.value.toString(),
                booking.childId.value,
                booking.childId.value.toString(),
                booking.bookedBy.value,
                booking.bookedBy.value.toString(),
            )
        }

    override fun overview(evening: EveningId, teacher: TeacherId): OverviewDto? =
        throw UnsupportedOperationException("Covered by the integration tests")

    private fun ConferenceEvening.toDto() = EveningDto(id.value, schoolId.value, date, start, end, slotMinutes)

    private fun SlotState.toDto() = SlotDto(slot.id.value, slot.teacherId.value, slot.start, slot.end, capacity, booked)
}
