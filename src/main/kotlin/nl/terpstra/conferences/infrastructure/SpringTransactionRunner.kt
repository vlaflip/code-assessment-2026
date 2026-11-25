package nl.terpstra.conferences.infrastructure

import nl.terpstra.conferences.application.conference.TransactionRunner
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/** [TransactionRunner] on Spring's [TransactionTemplate]: an exception from the block rolls everything back. */
@Component
class SpringTransactionRunner(private val template: TransactionTemplate) : TransactionRunner {
    override fun <T> run(block: () -> T): T = template.execute { block() }
}
