package nl.terpstra.conferences.infrastructure

import nl.terpstra.conferences.application.conference.SlotRepository
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TeacherId
import nl.terpstra.conferences.domain.TimeSlot
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalTime
import java.util.UUID

/**
 * [SlotRepository] on plain SQL.
 *
 * The write side uses `JdbcClient` instead of Spring Data JDBC because the booking rules are conditional
 * statements. `tryReserve` is one `update ... where booked < capacity`: Postgres makes a competing request wait
 * for the row lock and then check the condition again, so the last place can only be taken once. The check
 * constraints in the schema back this up.
 */
@Repository
class JdbcSlotRepository(private val jdbc: JdbcClient) : SlotRepository {
    override fun addAll(slots: List<TimeSlot>) {
        slots.forEach { slot ->
            jdbc.sql(
                """
                insert into time_slot (id, evening_id, teacher_id, start_time, end_time, capacity)
                values (:id, :evening, :teacher, :start, :end, :capacity)
                on conflict (evening_id, teacher_id, start_time) do nothing
                """.trimIndent(),
            )
                .param("id", slot.id.value)
                .param("evening", slot.eveningId.value)
                .param("teacher", slot.teacherId.value)
                .param("start", slot.start)
                .param("end", slot.end)
                .param("capacity", slot.capacity)
                .update()
        }
    }

    override fun findById(id: SlotId): TimeSlot? = jdbc
        .sql("select id, evening_id, teacher_id, start_time, end_time, capacity from time_slot where id = :id")
        .param("id", id.value)
        .query { rs, _ ->
            TimeSlot.restore(
                SlotId(rs.getObject("id", UUID::class.java)),
                EveningId(rs.getObject("evening_id", UUID::class.java)),
                TeacherId(rs.getObject("teacher_id", UUID::class.java)),
                rs.getObject("start_time", LocalTime::class.java),
                rs.getObject("end_time", LocalTime::class.java),
                rs.getInt("capacity"),
            )
        }
        .optional()
        .orElse(null)

    override fun tryReserve(id: SlotId): Boolean = jdbc
        .sql("update time_slot set booked = booked + 1 where id = :id and booked < capacity")
        .param("id", id.value)
        .update() == 1

    override fun release(id: SlotId) {
        jdbc.sql("update time_slot set booked = booked - 1 where id = :id and booked > 0")
            .param("id", id.value)
            .update()
    }

    override fun changeCapacity(id: SlotId, capacity: Int): Boolean = jdbc
        .sql("update time_slot set capacity = :capacity where id = :id and booked <= :capacity")
        .param("id", id.value)
        .param("capacity", capacity)
        .update() == 1

    override fun deleteIfEmpty(id: SlotId): Boolean = jdbc
        .sql("delete from time_slot where id = :id and booked = 0")
        .param("id", id.value)
        .update() == 1
}
