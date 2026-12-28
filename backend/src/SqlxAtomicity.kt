package preferences.backend

import io.github.smyrgeorge.sqlx4k.Driver
import io.github.smyrgeorge.sqlx4k.impl.coroutines.TransactionContext
import preferences.modeling.Atomicity

/**
 * Single-database [Atomicity] backed by sqlx4k's coroutine [TransactionContext].
 * Each SQL repository accesses only its own tables; swapping the storage stack means reimplementing the
 * modeling repository interfaces, [Atomicity], and RoomSignals and passing ChatRulesTest.
 */
class SqlxAtomicity(private val database: Driver) : Atomicity {
    override suspend fun <T> atomic(block: suspend () -> T): T =
        TransactionContext.withCurrent(database) { block() }
}
