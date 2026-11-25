package nl.terpstra.conferences.domain

import java.util.UUID

/*
 * Schools, teachers, parents and children are fixed test data and have no behaviour in this service,
 * so only their IDs exist in the domain. Wrapping the UUIDs keeps a teacher ID from being passed as a child ID.
 */

@JvmInline
value class SchoolId(val value: UUID)

@JvmInline
value class TeacherId(val value: UUID)

@JvmInline
value class ParentId(val value: UUID)

@JvmInline
value class ChildId(val value: UUID)
