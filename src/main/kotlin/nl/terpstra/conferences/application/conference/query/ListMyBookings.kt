package nl.terpstra.conferences.application.conference.query

import nl.terpstra.conferences.application.conference.BookingDto
import nl.terpstra.conferences.application.conference.ConferenceReadModel
import nl.terpstra.conferences.domain.ParentId

data class ListMyBookingsQuery(val parent: ParentId)

/** Query: the bookings for all children of a parent, including the ones the other parent made. */
class ListMyBookingsHandler(private val readModel: ConferenceReadModel) {
    fun handle(query: ListMyBookingsQuery): List<BookingDto> = readModel.bookingsOf(query.parent)
}
