package com.jehutyx.apps.xpidermetal.data.tasks

/**
 * Joins what the managers tell, one snapshot after another, in a single list. They forget what they did as soon as they
 * are asked for something else; here it stays until the user clears it.
 */
internal class TaskHistory {
    class Update(val tasks: List<BackgroundTask>, val started: List<BackgroundTask>, val ended: List<BackgroundTask>)

    private var known = emptySet<String>()
    private var ended = emptyList<BackgroundTask>()
    private val cleared = HashSet<String>()

    @Synchronized
    fun next(snapshot: List<BackgroundTask>): Update {
        val ids = snapshot.mapTo(HashSet()) { it.id }
        val started = snapshot.filter { it.isActive && it.id !in known }
        // Also one that was so quick that it was never seen while it worked
        val before = ended.mapTo(HashSet()) { it.id }
        val justEnded = snapshot.filter { !it.isActive && it.id !in before && it.id !in cleared }
        cleared.retainAll(ids)
        known = ids
        val repeated = justEnded.filter { it.isAutomatic }.mapTo(HashSet()) { it.kind }
        val kept = (justEnded.asReversed() + ended.filterNot { it.isAutomatic && it.kind in repeated }).take(MAX_ENDED)
        // Their manager may go on telling about those that are left out
        cleared += (ended + justEnded).map { it.id } - kept.mapTo(HashSet()) { it.id }
        val latest = snapshot.associateBy { it.id }
        // Without a manager that remembers it, there is nothing else to show about it
        ended = kept.map { latest[it.id] ?: it.copy(open = null) }
        return Update(all(snapshot), started, justEnded)
    }

    /** The last to end goes first, after those that have not ended. */
    private fun all(snapshot: List<BackgroundTask>) =
        snapshot.filter { it.isActive }.sortedByDescending { it.status == TaskStatus.RUNNING } + ended

    @Synchronized
    fun clear() {
        cleared += ended.map { it.id }
        ended = emptyList()
    }

    @Synchronized
    fun forget(id: String) {
        cleared += id
        ended = ended.filterNot { it.id == id }
    }

    private companion object {
        const val MAX_ENDED = 50
    }
}
