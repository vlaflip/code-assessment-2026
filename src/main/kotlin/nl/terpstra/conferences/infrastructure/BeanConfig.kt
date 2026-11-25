package nl.terpstra.conferences.infrastructure

import nl.terpstra.conferences.application.conference.BookingRepository
import nl.terpstra.conferences.application.conference.BookingWindow
import nl.terpstra.conferences.application.conference.ConferenceReadModel
import nl.terpstra.conferences.application.conference.Directory
import nl.terpstra.conferences.application.conference.EveningRepository
import nl.terpstra.conferences.application.conference.SlotRepository
import nl.terpstra.conferences.application.conference.TransactionRunner
import nl.terpstra.conferences.application.conference.command.BookConversationHandler
import nl.terpstra.conferences.application.conference.command.CancelBookingHandler
import nl.terpstra.conferences.application.conference.command.ChangeSlotCapacityHandler
import nl.terpstra.conferences.application.conference.command.CreateEveningHandler
import nl.terpstra.conferences.application.conference.command.JoinEveningHandler
import nl.terpstra.conferences.application.conference.command.MoveBookingHandler
import nl.terpstra.conferences.application.conference.command.RemoveSlotHandler
import nl.terpstra.conferences.application.conference.query.GetOverviewHandler
import nl.terpstra.conferences.application.conference.query.ListEveningsHandler
import nl.terpstra.conferences.application.conference.query.ListFreeSlotsHandler
import nl.terpstra.conferences.application.conference.query.ListMyBookingsHandler
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.Duration
import java.time.ZoneId

/**
 * Registers the use-case handlers as Spring beans.
 *
 * The handlers live in the `application` package, which must not depend on Spring, so they carry no
 * annotations and are wired here instead.
 */
@Configuration
class BeanConfig {
    /**
     * Evening times are local school times, so "now" has to be in the school's zone as well. The server's own zone
     * is not reliable for that: a container usually runs in UTC.
     */
    @Bean fun clock(@Value("\${conferences.zone}") zone: String): Clock = Clock.system(ZoneId.of(zone))

    @Bean fun bookingWindow(clock: Clock, @Value("\${conferences.booking-cutoff}") cutoff: Duration) =
        BookingWindow(clock, cutoff)

    @Bean fun createEveningHandler(
        evenings: EveningRepository,
        slots: SlotRepository,
        directory: Directory,
        transaction: TransactionRunner,
    ) = CreateEveningHandler(evenings, slots, directory, transaction)

    @Bean fun joinEveningHandler(
        evenings: EveningRepository,
        slots: SlotRepository,
        directory: Directory,
        transaction: TransactionRunner,
    ) = JoinEveningHandler(evenings, slots, directory, transaction)

    @Bean fun changeSlotCapacityHandler(slots: SlotRepository) = ChangeSlotCapacityHandler(slots)

    @Bean fun removeSlotHandler(slots: SlotRepository) = RemoveSlotHandler(slots)

    @Bean fun bookConversationHandler(
        evenings: EveningRepository,
        slots: SlotRepository,
        bookings: BookingRepository,
        directory: Directory,
        window: BookingWindow,
        transaction: TransactionRunner,
    ) = BookConversationHandler(evenings, slots, bookings, directory, window, transaction)

    @Bean fun moveBookingHandler(
        evenings: EveningRepository,
        slots: SlotRepository,
        bookings: BookingRepository,
        directory: Directory,
        window: BookingWindow,
        transaction: TransactionRunner,
    ) = MoveBookingHandler(evenings, slots, bookings, directory, window, transaction)

    @Bean fun cancelBookingHandler(
        evenings: EveningRepository,
        slots: SlotRepository,
        bookings: BookingRepository,
        directory: Directory,
        window: BookingWindow,
        transaction: TransactionRunner,
    ) = CancelBookingHandler(evenings, slots, bookings, directory, window, transaction)

    @Bean fun listEveningsHandler(readModel: ConferenceReadModel) = ListEveningsHandler(readModel)

    @Bean fun listFreeSlotsHandler(readModel: ConferenceReadModel, directory: Directory) =
        ListFreeSlotsHandler(readModel, directory)

    @Bean fun listMyBookingsHandler(readModel: ConferenceReadModel) = ListMyBookingsHandler(readModel)

    @Bean fun getOverviewHandler(readModel: ConferenceReadModel) = GetOverviewHandler(readModel)
}
