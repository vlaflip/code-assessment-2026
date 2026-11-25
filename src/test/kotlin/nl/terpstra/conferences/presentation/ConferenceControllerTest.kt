package nl.terpstra.conferences.presentation

import nl.terpstra.conferences.application.Fixture
import nl.terpstra.conferences.application.conference.query.GetOverviewHandler
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import java.util.UUID

class ConferenceControllerTest {
    private val f = Fixture()
    private val mvc: MockMvc = MockMvcBuilders
        .standaloneSetup(
            EveningController(
                f.createEvening,
                f.joinEvening,
                f.changeCapacity,
                f.removeSlot,
                f.listEvenings,
                f.listFreeSlots,
                GetOverviewHandler(f.store),
            ),
            BookingController(f.book, f.move, f.cancel, f.listMyBookings),
        )
        .setCustomArgumentResolvers(ActorArgumentResolver())
        .setControllerAdvice(ApiExceptionHandler())
        .build()

    private fun MockHttpServletRequestBuilder.asTeacher(id: UUID) =
        header(USER_ID_HEADER, id).header(USER_ROLE_HEADER, "TEACHER")

    private fun MockHttpServletRequestBuilder.asParent(id: UUID) =
        header(USER_ID_HEADER, id).header(USER_ROLE_HEADER, "PARENT")

    private fun MockHttpServletRequestBuilder.json(body: String) = contentType(MediaType.APPLICATION_JSON).content(body)

    private val eveningJson = """{"date":"2026-12-10","start":"18:00","end":"19:00","slotMinutes":15}"""

    private fun createEvening(): String {
        val result: MvcResult = mvc.perform(post("/api/evenings").asTeacher(f.ms.value).json(eveningJson))
            .andExpect(status().isCreated)
            .andReturn()
        return result.response.contentAsString.substringAfter("\"id\":\"").substringBefore("\"")
    }

    private fun firstFreeSlot(evening: String): String {
        val body = mvc.perform(get("/api/evenings/$evening/slots?teacherId=${f.ms.value}").asParent(f.anna.value))
            .andExpect(status().isOk)
            .andReturn().response.contentAsString
        return body.substringAfter("\"id\":\"").substringBefore("\"")
    }

    @Test
    fun `a request without identity is unauthorized`() {
        mvc.perform(get("/api/evenings")).andExpect(status().isUnauthorized)
        mvc.perform(get("/api/evenings").header(USER_ID_HEADER, "not-a-uuid").header(USER_ROLE_HEADER, "TEACHER"))
            .andExpect(status().isUnauthorized)
        mvc.perform(
            get("/api/evenings").header(USER_ID_HEADER, UUID.randomUUID()).header(USER_ROLE_HEADER, "PRINCIPAL"),
        )
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `a teacher creates an evening`() {
        mvc.perform(post("/api/evenings").asTeacher(f.ms.value).json(eveningJson))
            .andExpect(status().isCreated)
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.id").exists())
    }

    @Test
    fun `a teacher joins an evening without a request body`() {
        val evening = createEvening()
        mvc.perform(post("/api/evenings/$evening/participants").asTeacher(f.mr.value))
            .andExpect(status().isNoContent)
        mvc.perform(get("/api/evenings/$evening/slots?teacherId=${f.mr.value}").asParent(f.anna.value))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(4))
    }

    @Test
    fun `a parent cannot create an evening`() {
        mvc.perform(post("/api/evenings").asParent(f.anna.value).json(eveningJson)).andExpect(status().isForbidden)
    }

    @Test
    fun `an invalid evening is a bad request`() {
        val tooShortConversation = """{"date":"2026-12-10","start":"18:00","end":"19:00","slotMinutes":3}"""
        mvc.perform(post("/api/evenings").asTeacher(f.ms.value).json(tooShortConversation))
            .andExpect(status().isBadRequest)
        val endBeforeStart = """{"date":"2026-12-10","start":"19:00","end":"18:00","slotMinutes":15}"""
        mvc.perform(post("/api/evenings").asTeacher(f.ms.value).json(endBeforeStart))
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `a parent books a slot, and the other parent of the child sees it`() {
        val evening = createEvening()
        val slot = firstFreeSlot(evening)

        mvc.perform(
            post("/api/bookings").asParent(f.anna.value).json("""{"slotId":"$slot","childId":"${f.emma.value}"}"""),
        )
            .andExpect(status().isCreated)

        mvc.perform(get("/api/bookings").asParent(f.bram.value))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].childId").value(f.emma.value.toString()))
            .andExpect(jsonPath("$[0].bookedById").value(f.anna.value.toString()))
    }

    @Test
    fun `booking a full slot is a conflict`() {
        val slot = firstFreeSlot(createEvening())
        mvc.perform(
            post("/api/bookings").asParent(f.anna.value).json("""{"slotId":"$slot","childId":"${f.emma.value}"}"""),
        )
            .andExpect(status().isCreated)
        mvc.perform(
            post("/api/bookings").asParent(f.carla.value).json("""{"slotId":"$slot","childId":"${f.noah.value}"}"""),
        )
            .andExpect(status().isConflict)
    }

    @Test
    fun `booking for a child that is not yours is forbidden`() {
        val slot = firstFreeSlot(createEvening())
        mvc.perform(
            post("/api/bookings").asParent(f.carla.value).json("""{"slotId":"$slot","childId":"${f.emma.value}"}"""),
        )
            .andExpect(status().isForbidden)
    }

    @Test
    fun `a teacher cannot book`() {
        val slot = firstFreeSlot(createEvening())
        mvc.perform(
            post("/api/bookings").asTeacher(f.ms.value).json("""{"slotId":"$slot","childId":"${f.emma.value}"}"""),
        )
            .andExpect(status().isForbidden)
    }

    @Test
    fun `cancelling a booking twice is not found the second time`() {
        val slot = firstFreeSlot(createEvening())
        val created = mvc.perform(
            post("/api/bookings").asParent(f.anna.value).json("""{"slotId":"$slot","childId":"${f.emma.value}"}"""),
        ).andReturn().response.contentAsString
        val booking = created.substringAfter("\"id\":\"").substringBefore("\"")

        mvc.perform(delete("/api/bookings/$booking").asParent(f.bram.value)).andExpect(status().isNoContent)
        mvc.perform(delete("/api/bookings/$booking").asParent(f.bram.value)).andExpect(status().isNotFound)
    }

    @Test
    fun `moving an unknown booking is not found`() {
        val slot = firstFreeSlot(createEvening())
        mvc.perform(put("/api/bookings/${UUID.randomUUID()}").asParent(f.anna.value).json("""{"slotId":"$slot"}"""))
            .andExpect(status().isNotFound)
    }

    @Test
    fun `a teacher closes a slot with capacity zero and removes another`() {
        val evening = createEvening()
        val slot = firstFreeSlot(evening)
        mvc.perform(patch("/api/evenings/$evening/slots/$slot").asTeacher(f.ms.value).json("""{"capacity":0}"""))
            .andExpect(status().isNoContent)
        mvc.perform(
            post("/api/bookings").asParent(f.anna.value).json("""{"slotId":"$slot","childId":"${f.emma.value}"}"""),
        )
            .andExpect(status().isConflict)

        val next = firstFreeSlot(evening)
        mvc.perform(delete("/api/evenings/$evening/slots/$next").asTeacher(f.ms.value)).andExpect(status().isNoContent)
    }
}
