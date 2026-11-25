package nl.terpstra.conferences.infrastructure

import nl.terpstra.conferences.application.conference.EveningRepository
import nl.terpstra.conferences.domain.ConferenceEvening
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.SchoolId
import nl.terpstra.conferences.domain.TeacherId
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** [EveningRepository] on plain SQL, like the other write-side repositories. See [JdbcSlotRepository]. */
@Repository
class JdbcEveningRepository(private val jdbc: JdbcClient) : EveningRepository {
    override fun add(evening: ConferenceEvening) {
        jdbc.sql(
            """
            insert into conference_evening (id, school_id, evening_date, start_time, end_time, slot_minutes, created_by)
            values (:id, :school, :date, :start, :end, :slotMinutes, :createdBy)
            """.trimIndent(),
        )
            .param("id", evening.id.value)
            .param("school", evening.schoolId.value)
            .param("date", evening.date)
            .param("start", evening.start)
            .param("end", evening.end)
            .param("slotMinutes", evening.slotMinutes)
            .param("createdBy", evening.createdBy.value)
            .update()
    }

    override fun findById(id: EveningId): ConferenceEvening? = jdbc
        .sql(
            """
            select id, school_id, evening_date, start_time, end_time, slot_minutes, created_by
            from conference_evening where id = :id
            """.trimIndent(),
        )
        .param("id", id.value)
        .query { rs, _ ->
            ConferenceEvening.restore(
                EveningId(rs.getObject("id", UUID::class.java)),
                SchoolId(rs.getObject("school_id", UUID::class.java)),
                rs.getObject("evening_date", LocalDate::class.java),
                rs.getObject("start_time", LocalTime::class.java),
                rs.getObject("end_time", LocalTime::class.java),
                rs.getInt("slot_minutes"),
                TeacherId(rs.getObject("created_by", UUID::class.java)),
            )
        }
        .optional()
        .orElse(null)
}
