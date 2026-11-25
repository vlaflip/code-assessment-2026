package nl.terpstra.conferences.application.conference

/**
 * Port to run several repository calls as one unit: either all of them are stored or none are.
 *
 * The application layer can't use Spring's `@Transactional`, so handlers that change more than one row ask for a
 * transaction through this port.
 */
interface TransactionRunner {
    fun <T> run(block: () -> T): T
}
