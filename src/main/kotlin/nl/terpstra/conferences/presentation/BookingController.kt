package nl.terpstra.conferences.presentation

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import nl.terpstra.conferences.application.conference.Actor
import nl.terpstra.conferences.application.conference.BookingDto
import nl.terpstra.conferences.application.conference.command.BookConversationCommand
import nl.terpstra.conferences.application.conference.command.BookConversationHandler
import nl.terpstra.conferences.application.conference.command.CancelBookingCommand
import nl.terpstra.conferences.application.conference.command.CancelBookingHandler
import nl.terpstra.conferences.application.conference.command.MoveBookingCommand
import nl.terpstra.conferences.application.conference.command.MoveBookingHandler
import nl.terpstra.conferences.application.conference.query.ListMyBookingsHandler
import nl.terpstra.conferences.application.conference.query.ListMyBookingsQuery
import nl.terpstra.conferences.domain.BookingId
import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.SlotId
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class BookRequest(val slotId: UUID, val childId: UUID)

data class MoveRequest(val slotId: UUID)

@RestController
@RequestMapping("/api/bookings")
@Tag(name = "Bookings")
class BookingController(
    private val bookConversation: BookConversationHandler,
    private val moveBooking: MoveBookingHandler,
    private val cancelBooking: CancelBookingHandler,
    private val listMyBookings: ListMyBookingsHandler,
) {
    @PostMapping
    @Operation(summary = "Book a slot for your child (parent)")
    fun book(
        @Parameter(hidden = true) actor: Actor,
        @RequestBody request: BookRequest,
    ): ResponseEntity<CreatedResponse> {
        val id = bookConversation.handle(
            BookConversationCommand(actor.parent(), SlotId(request.slotId), ChildId(request.childId)),
        )
        // No Location header: a booking has no URL of its own, it is listed under GET /api/bookings.
        return ResponseEntity.status(HttpStatus.CREATED).body(CreatedResponse(id.value))
    }

    @GetMapping
    @Operation(summary = "List the bookings of all your children, whichever parent made them (parent)")
    fun list(@Parameter(hidden = true) actor: Actor): List<BookingDto> =
        listMyBookings.handle(ListMyBookingsQuery(actor.parent()))

    @PutMapping("/{bookingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Move a booking to another slot of the same teacher (parent)")
    fun move(
        @Parameter(hidden = true) actor: Actor,
        @PathVariable bookingId: UUID,
        @RequestBody request: MoveRequest,
    ) {
        moveBooking.handle(MoveBookingCommand(actor.parent(), BookingId(bookingId), SlotId(request.slotId)))
    }

    @DeleteMapping("/{bookingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel a booking (parent)")
    fun cancel(@Parameter(hidden = true) actor: Actor, @PathVariable bookingId: UUID) {
        cancelBooking.handle(CancelBookingCommand(actor.parent(), BookingId(bookingId)))
    }
}
