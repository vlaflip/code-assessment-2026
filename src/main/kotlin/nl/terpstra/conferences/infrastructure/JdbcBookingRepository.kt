package nl.terpstra.conferences.infrastructure

import nl.terpstra.conferences.application.conference.BookingRepository
import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.domain.Booking
import nl.terpstra.conferences.domain.BookingId
import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TeacherId
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalTime
import java.util.UUID

/**
 * [BookingRepository] on plain SQL.
 *
 * Unique constraints in the schema decide whether a child may have a booking, so two requests that race for the
 * same child can't both succeed. A violation is translated into a [ConflictException] with a message that says
 * which rule was broken.
 */
@Repository
class JdbcBookingRepository(private val jdbc: JdbcClient) : BookingRepository {
    override fun add(booking: Booking) {
        translateConflicts {
            jdbc.sql(
                """
                insert into booking (id, evening_id, slot_id, teacher_id, child_id, slot_start, booked_by)
                values (:id, :evening, :slot, :teacher, :child, :slotStart, :bookedBy)
                """.trimIndent(),
            )
                .param("id", booking.id.value)
                .param("evening", booking.eveningId.value)
                .param("slot", booking.slotId.value)
                .param("teacher", booking.teacherId.value)
                .param("child", booking.childId.value)
                .param("slotStart", booking.slotStart)
                .param("bookedBy", booking.bookedBy.value)
                .update()
        }
    }

    override fun findById(id: BookingId): Booking? = jdbc
        .sql(
            """
            select id, evening_id, slot_id, teacher_id, child_id, slot_start, booked_by
            from booking where id = :id
            """.trimIndent(),
        )
        .param("id", id.value)
        .query { rs, _ ->
            Booking.restore(
                BookingId(rs.getObject("id", UUID::class.java)),
                EveningId(rs.getObject("evening_id", UUID::class.java)),
                SlotId(rs.getObject("slot_id", UUID::class.java)),
                TeacherId(rs.getObject("teacher_id", UUID::class.java)),
                ChildId(rs.getObject("child_id", UUID::class.java)),
                rs.getObject("slot_start", LocalTime::class.java),
                ParentId(rs.getObject("booked_by", UUID::class.java)),
            )
        }
        .optional()
        .orElse(null)

    // `and slot_id = :from` makes a second, concurrent change of the same booking wait for the row lock, re-check
    // the slot and change nothing. The caller then rolls back instead of releasing the old slot a second time.
    override fun move(booking: Booking, from: SlotId): Boolean = translateConflicts {
        jdbc.sql("update booking set slot_id = :slot, slot_start = :slotStart where id = :id and slot_id = :from")
            .param("id", booking.id.value)
            .param("slot", booking.slotId.value)
            .param("slotStart", booking.slotStart)
            .param("from", from.value)
            .update() == 1
    }

    override fun delete(id: BookingId, slot: SlotId): Boolean = jdbc
        .sql("delete from booking where id = :id and slot_id = :slot")
        .param("id", id.value)
        .param("slot", slot.value)
        .update() == 1

    private fun <T> translateConflicts(block: () -> T): T {
        try {
            return block()
        } catch (e: DuplicateKeyException) {
            val message = e.message.orEmpty()
            throw when {
                "uq_booking_teacher_child" in message ->
                    ConflictException("This child already has a conversation with this teacher")

                "uq_booking_child_start" in message ->
                    ConflictException("This child already has a conversation at that time")

                else -> e
            }
        }
    }
}
