package nl.terpstra.conferences.presentation

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import nl.terpstra.conferences.application.conference.Actor
import nl.terpstra.conferences.application.conference.EveningDto
import nl.terpstra.conferences.application.conference.OverviewDto
import nl.terpstra.conferences.application.conference.SlotDto
import nl.terpstra.conferences.application.conference.command.ChangeSlotCapacityCommand
import nl.terpstra.conferences.application.conference.command.ChangeSlotCapacityHandler
import nl.terpstra.conferences.application.conference.command.CreateEveningCommand
import nl.terpstra.conferences.application.conference.command.CreateEveningHandler
import nl.terpstra.conferences.application.conference.command.JoinEveningCommand
import nl.terpstra.conferences.application.conference.command.JoinEveningHandler
import nl.terpstra.conferences.application.conference.command.RemoveSlotCommand
import nl.terpstra.conferences.application.conference.command.RemoveSlotHandler
import nl.terpstra.conferences.application.conference.query.GetOverviewHandler
import nl.terpstra.conferences.application.conference.query.GetOverviewQuery
import nl.terpstra.conferences.application.conference.query.ListEveningsHandler
import nl.terpstra.conferences.application.conference.query.ListEveningsQuery
import nl.terpstra.conferences.application.conference.query.ListFreeSlotsHandler
import nl.terpstra.conferences.application.conference.query.ListFreeSlotsQuery
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TeacherId
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.net.URI
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

data class CreateEveningRequest(
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    @field:Min(5) val slotMinutes: Int,
    @field:Min(1) val capacityPerSlot: Int = 1,
)

data class ChangeCapacityRequest(@field:Min(0) val capacity: Int)

data class CreatedResponse(val id: UUID)

@RestController
@RequestMapping("/api/evenings")
@Tag(name = "Evenings")
class EveningController(
    private val createEvening: CreateEveningHandler,
    private val joinEvening: JoinEveningHandler,
    private val changeSlotCapacity: ChangeSlotCapacityHandler,
    private val removeSlot: RemoveSlotHandler,
    private val listEvenings: ListEveningsHandler,
    private val listFreeSlots: ListFreeSlotsHandler,
    private val getOverview: GetOverviewHandler,
) {
    @PostMapping
    @Operation(summary = "Create an evening for the school (teacher). The creator joins automatically.")
    fun create(
        @Parameter(hidden = true) actor: Actor,
        @Valid @RequestBody request: CreateEveningRequest,
    ): ResponseEntity<CreatedResponse> {
        val id = createEvening.handle(
            CreateEveningCommand(
                actor.teacher(),
                request.date,
                request.start,
                request.end,
                request.slotMinutes,
                request.capacityPerSlot,
            ),
        )
        return ResponseEntity.created(URI.create("/api/evenings/${id.value}/overview")).body(CreatedResponse(id.value))
    }

    @PostMapping("/{eveningId}/participants")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Join an evening of your school (teacher). Creates your slots.")
    fun join(
        @Parameter(hidden = true) actor: Actor,
        @PathVariable eveningId: UUID,
        @RequestParam(defaultValue = "1") capacityPerSlot: Int,
    ) {
        joinEvening.handle(JoinEveningCommand(actor.teacher(), EveningId(eveningId), capacityPerSlot))
    }

    @GetMapping
    @Operation(summary = "List evenings: of your school (teacher), or with teachers of your children (parent)")
    fun list(@Parameter(hidden = true) actor: Actor): List<EveningDto> = listEvenings.handle(ListEveningsQuery(actor))

    @GetMapping("/{eveningId}/slots")
    @Operation(summary = "List the free slots of a teacher (parent)")
    fun freeSlots(
        @Parameter(hidden = true) actor: Actor,
        @PathVariable eveningId: UUID,
        @RequestParam teacherId: UUID,
    ): List<SlotDto> =
        listFreeSlots.handle(ListFreeSlotsQuery(actor.parent(), EveningId(eveningId), TeacherId(teacherId)))

    @PatchMapping("/{eveningId}/slots/{slotId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Change the capacity of your slot (teacher). Capacity 0 closes it, for example for a break.")
    fun changeCapacity(
        @Parameter(hidden = true) actor: Actor,
        @PathVariable eveningId: UUID,
        @PathVariable slotId: UUID,
        @Valid @RequestBody request: ChangeCapacityRequest,
    ) {
        changeSlotCapacity.handle(
            ChangeSlotCapacityCommand(actor.teacher(), EveningId(eveningId), SlotId(slotId), request.capacity),
        )
    }

    @DeleteMapping("/{eveningId}/slots/{slotId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove your slot (teacher). Only possible while nobody has booked it.")
    fun remove(@Parameter(hidden = true) actor: Actor, @PathVariable eveningId: UUID, @PathVariable slotId: UUID) {
        removeSlot.handle(RemoveSlotCommand(actor.teacher(), EveningId(eveningId), SlotId(slotId)))
    }

    @GetMapping("/{eveningId}/overview")
    @Operation(summary = "Overview of your evening (teacher): which child comes when, and with which parent")
    fun overview(@Parameter(hidden = true) actor: Actor, @PathVariable eveningId: UUID): OverviewDto =
        getOverview.handle(GetOverviewQuery(actor.teacher(), EveningId(eveningId)))
}
