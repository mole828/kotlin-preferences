package preferences.modeling

/**
 * Executes an operation atomically, participating in an existing transaction when present.
 *
 * Use cases declare their own transaction boundaries here; cross-repository consistency is expressed through
 * [atomic] rather than cross-table SQL. Ad-hoc multi-step route composition may share the same instance (keeping
 * HTTP responses outside [atomic]) until the rule stabilizes and moves into a service.
 */
interface Atomicity {
    suspend fun <T> atomic(block: suspend () -> T): T
}
