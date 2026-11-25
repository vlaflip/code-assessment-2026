package nl.terpstra.conferences.infrastructure

import nl.terpstra.conferences.application.conference.Directory
import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.SchoolId
import nl.terpstra.conferences.domain.TeacherId
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcDirectory(private val jdbc: JdbcClient) : Directory {
    override fun schoolOf(teacher: TeacherId): SchoolId? = jdbc
        .sql("select school_id from teacher where id = :id")
        .param("id", teacher.value)
        .query { rs, _ -> SchoolId(rs.getObject("school_id", UUID::class.java)) }
        .optional()
        .orElse(null)

    override fun isParentOf(parent: ParentId, child: ChildId): Boolean = exists(
        "select 1 from child_parent where parent_id = :parent and child_id = :child",
        mapOf("parent" to parent.value, "child" to child.value),
    )

    override fun teaches(teacher: TeacherId, child: ChildId): Boolean = exists(
        "select 1 from teacher_child where teacher_id = :teacher and child_id = :child",
        mapOf("teacher" to teacher.value, "child" to child.value),
    )

    override fun teachesChildOf(teacher: TeacherId, parent: ParentId): Boolean = exists(
        """
        select 1 from teacher_child tc join child_parent cp on cp.child_id = tc.child_id
        where tc.teacher_id = :teacher and cp.parent_id = :parent
        """.trimIndent(),
        mapOf("teacher" to teacher.value, "parent" to parent.value),
    )

    private fun exists(sql: String, params: Map<String, UUID>): Boolean =
        jdbc.sql(sql).params(params).query { _, _ -> true }.list().isNotEmpty()
}
