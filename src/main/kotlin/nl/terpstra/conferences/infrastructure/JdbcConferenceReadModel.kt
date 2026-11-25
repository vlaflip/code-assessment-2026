package nl.terpstra.conferences.infrastructure

import nl.terpstra.conferences.application.conference.AppointmentDto
import nl.terpstra.conferences.application.conference.BookingDto
import nl.terpstra.conferences.application.conference.ChildDto
import nl.terpstra.conferences.application.conference.ConferenceReadModel
import nl.terpstra.conferences.application.conference.EveningDto
import nl.terpstra.conferences.application.conference.OverviewDto
import nl.terpstra.conferences.application.conference.OverviewSlotDto
import nl.terpstra.conferences.application.conference.SlotDto
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.TeacherId
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** [ConferenceReadModel] that maps SQL rows straight to DTOs, without loading the domain model. */
@Repository
class JdbcConferenceReadModel(private val jdbc: JdbcClient) : ConferenceReadModel {
    private val toEvening = RowMapper<EveningDto> { rs, _ ->
        EveningDto(
            rs.getObject("id", UUID::class.java),
            rs.getObject("school_id", UUID::class.java),
            rs.getObject("evening_date", LocalDate::class.java),
            rs.getObject("start_time", LocalTime::class.java),
            rs.getObject("end_time", LocalTime::class.java),
            rs.getInt("slot_minutes"),
        )
    }

    private val toSlot = RowMapper<SlotDto> { rs, _ ->
        SlotDto(
            rs.getObject("id", UUID::class.java),
            rs.getObject("teacher_id", UUID::class.java),
            rs.getObject("start_time", LocalTime::class.java),
            rs.getObject("end_time", LocalTime::class.java),
            rs.getInt("capacity"),
            rs.getInt("booked"),
        )
    }

    private val toBooking = RowMapper<BookingDto> { rs, _ ->
        BookingDto(
            rs.getObject("id", UUID::class.java),
            rs.getObject("evening_id", UUID::class.java),
            rs.getObject("evening_date", LocalDate::class.java),
            rs.getObject("start_time", LocalTime::class.java),
            rs.getObject("end_time", LocalTime::class.java),
            rs.getObject("teacher_id", UUID::class.java),
            rs.getString("teacher_name"),
            rs.getObject("child_id", UUID::class.java),
            rs.getString("child_name"),
            rs.getObject("booked_by", UUID::class.java),
            rs.getString("booked_by_name"),
        )
    }

    private val toChild = RowMapper<ChildDto> { rs, _ ->
        ChildDto(rs.getObject("id", UUID::class.java), rs.getString("name"))
    }

    override fun eveningsOfSchoolOf(teacher: TeacherId): List<EveningDto> = jdbc
        .sql(
            """
            select e.id, e.school_id, e.evening_date, e.start_time, e.end_time, e.slot_minutes
            from conference_evening e join teacher t on t.school_id = e.school_id
            where t.id = :teacher
            order by e.evening_date, e.start_time
            """.trimIndent(),
        )
        .param("teacher", teacher.value)
        .query(toEvening)
        .list()

    override fun eveningsForParent(parent: ParentId): List<EveningDto> = jdbc
        .sql(
            """
            select distinct e.id, e.school_id, e.evening_date, e.start_time, e.end_time, e.slot_minutes
            from conference_evening e
                join time_slot s on s.evening_id = e.id
                join teacher_child tc on tc.teacher_id = s.teacher_id
                join child_parent cp on cp.child_id = tc.child_id
            where cp.parent_id = :parent
            order by e.evening_date, e.start_time
            """.trimIndent(),
        )
        .param("parent", parent.value)
        .query(toEvening)
        .list()

    override fun freeSlots(evening: EveningId, teacher: TeacherId): List<SlotDto> = jdbc
        .sql(
            """
            select id, teacher_id, start_time, end_time, capacity, booked from time_slot
            where evening_id = :evening and teacher_id = :teacher and booked < capacity
            order by start_time
            """.trimIndent(),
        )
        .param("evening", evening.value)
        .param("teacher", teacher.value)
        .query(toSlot)
        .list()

    override fun bookingsOf(parent: ParentId): List<BookingDto> = jdbc
        .sql(
            """
            select b.id, b.evening_id, e.evening_date, s.start_time, s.end_time,
                   b.teacher_id, t.name as teacher_name, b.child_id, c.name as child_name,
                   b.booked_by, p.name as booked_by_name
            from booking b
                join conference_evening e on e.id = b.evening_id
                join time_slot s on s.id = b.slot_id
                join teacher t on t.id = b.teacher_id
                join child c on c.id = b.child_id
                join parent p on p.id = b.booked_by
            where b.child_id in (select child_id from child_parent where parent_id = :parent)
            order by e.evening_date, s.start_time, c.name
            """.trimIndent(),
        )
        .param("parent", parent.value)
        .query(toBooking)
        .list()

    override fun overview(evening: EveningId, teacher: TeacherId): OverviewDto? {
        val date = jdbc
            .sql(
                """
                select e.evening_date from conference_evening e join teacher t on t.school_id = e.school_id
                where e.id = :evening and t.id = :teacher
                """.trimIndent(),
            )
            .param("evening", evening.value)
            .param("teacher", teacher.value)
            .query { rs, _ -> rs.getObject("evening_date", LocalDate::class.java) }
            .optional()
            .orElse(null) ?: return null

        val appointments = jdbc
            .sql(
                """
                select b.id as booking_id, b.slot_id, c.id as child_id, c.name as child_name,
                       p.id as parent_id, p.name as parent_name
                from booking b join child c on c.id = b.child_id join parent p on p.id = b.booked_by
                where b.evening_id = :evening and b.teacher_id = :teacher
                order by c.name
                """.trimIndent(),
            )
            .param("evening", evening.value)
            .param("teacher", teacher.value)
            .query { rs, _ ->
                rs.getObject("slot_id", UUID::class.java) to AppointmentDto(
                    rs.getObject("booking_id", UUID::class.java),
                    rs.getObject("child_id", UUID::class.java),
                    rs.getString("child_name"),
                    rs.getObject("parent_id", UUID::class.java),
                    rs.getString("parent_name"),
                )
            }
            .list()
            .groupBy({ it.first }, { it.second })

        val slots = jdbc
            .sql(
                """
                select id, start_time, end_time, capacity from time_slot
                where evening_id = :evening and teacher_id = :teacher
                order by start_time
                """.trimIndent(),
            )
            .param("evening", evening.value)
            .param("teacher", teacher.value)
            .query { rs, _ ->
                val id = rs.getObject("id", UUID::class.java)
                OverviewSlotDto(
                    id,
                    rs.getObject("start_time", LocalTime::class.java),
                    rs.getObject("end_time", LocalTime::class.java),
                    rs.getInt("capacity"),
                    appointments[id].orEmpty(),
                )
            }
            .list()

        val withoutBooking = jdbc
            .sql(
                """
                select c.id, c.name from teacher_child tc join child c on c.id = tc.child_id
                where tc.teacher_id = :teacher
                  and not exists (
                      select 1 from booking b
                      where b.evening_id = :evening and b.teacher_id = tc.teacher_id and b.child_id = c.id
                  )
                order by c.name
                """.trimIndent(),
            )
            .param("evening", evening.value)
            .param("teacher", teacher.value)
            .query(toChild)
            .list()

        return OverviewDto(evening.value, date, teacher.value, slots, withoutBooking)
    }
}
