package com.jehutyx.apps.xpidermetal

import org.junit.Assert.assertFalse
import com.jehutyx.apps.xpidermetal.data.tasks.BackgroundTask
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskHistory
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import com.jehutyx.apps.xpidermetal.data.tasks.TaskStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundTasksTest {
    private fun TestScope.queue() =
        TaskQueue(backgroundScope, keepAlive = {}, describeRetry = { attempt, max -> "$attempt/$max" }, unknownFailure = { "?" })

    @Test
    fun `lyrics that fail are tried three times and no more`() = runTest {
        val queue = queue()
        var attempts = 0
        val id = queue.start(TaskKind.LYRICS, "Song", maxAttempts = 3) {
            attempts++
            throw TaskFailure("Not found")
        }
        assertEquals(TaskStatus.FAILED, queue.await(id)?.status)
        assertEquals(3, attempts)
        assertEquals("Not found", queue.tasks.value.single().detail)
        assertTrue(queue.tasks.value.single().retry != null)
    }

    @Test
    fun `it stops trying as soon as it works`() = runTest {
        val queue = queue()
        var attempts = 0
        val id = queue.start(TaskKind.LYRICS, "Song", maxAttempts = 3) {
            if (++attempts < 2) throw java.io.IOException("No network")
            "Saved"
        }
        val end = queue.await(id)
        assertEquals(TaskStatus.DONE to "Saved", end?.status to end?.detail)
        assertEquals(2, attempts)
    }

    @Test
    fun `what can't be solved by trying again is not tried again`() = runTest {
        val queue = queue()
        var attempts = 0
        queue.await(queue.start(TaskKind.LYRICS, "Song", maxAttempts = 3) {
            attempts++
            throw TaskFailure("No permission", canRetry = false)
        })
        assertEquals(1, attempts)
    }

    @Test
    fun `one of each kind works at a time`() = runTest {
        val queue = queue()
        val gate = CompletableDeferred<Unit>()
        repeat(2) { queue.start(TaskKind.LYRICS, "Song $it") { gate.await(); "" } }
        queue.start(TaskKind.JELLYFIN_SYNC, "Jellyfin") { gate.await(); "" }
        runCurrent()
        assertEquals(listOf(TaskStatus.RUNNING, TaskStatus.WAITING, TaskStatus.RUNNING), queue.tasks.value.map { it.status })
        gate.complete(Unit)
        advanceUntilIdle()
        runCurrent()
        assertTrue(queue.tasks.value.all { it.status == TaskStatus.DONE })
    }

    @Test
    fun `the same thing is not done twice`() = runTest {
        val queue = queue()
        val first = queue.start(TaskKind.JELLYFIN_SYNC, "Jellyfin", key = "catalog") { "" }
        assertEquals(first, queue.start(TaskKind.JELLYFIN_SYNC, "Jellyfin", key = "catalog") { "" })
        queue.await(first)
        assertNotEquals(first, queue.start(TaskKind.JELLYFIN_SYNC, "Jellyfin", key = "catalog") { "" })
    }

    @Test
    fun `one that is stopped leaves the list and lets the next one in`() = runTest {
        val queue = queue()
        val stuck = queue.start(TaskKind.LYRICS, "Stuck") { awaitCancellation() }
        val next = queue.start(TaskKind.LYRICS, "Next") { "ok" }
        runCurrent()
        queue.cancel(stuck)
        assertNull(queue.await(stuck))
        assertEquals("ok", queue.await(next)?.detail)
    }

    @Test
    fun `running out of time is a failure and doesn't leave it working for ever`() = runTest {
        val queue = queue()
        val id = queue.start(TaskKind.SCAN, "Scan") { withTimeout(10) { delay(1_000) }; "" }
        assertEquals(TaskStatus.FAILED, queue.await(id)?.status)
    }

    @Test
    fun `a second try from the list is another task`() = runTest {
        val queue = queue()
        var works = false
        val id = queue.start(TaskKind.AI_MODEL, "Model") { if (works) "Ready" else throw TaskFailure("No") }
        queue.await(id)
        works = true
        queue.tasks.value.single().retry!!()
        val again = queue.tasks.value.single()
        assertNotEquals(id, again.id)
        assertEquals("Ready", queue.await(again.id)?.detail)
    }

    private fun task(id: String, status: TaskStatus, isAutomatic: Boolean = false) =
        BackgroundTask(id, TaskKind.JELLYFIN_SYNC, id, status, isAutomatic = isAutomatic)

    @Test
    fun `each end is told once, also if it was too quick to be seen`() {
        val history = TaskHistory()
        assertEquals(listOf("a"), history.next(listOf(task("a", TaskStatus.RUNNING))).started.map { it.id })
        val update = history.next(listOf(task("a", TaskStatus.DONE), task("b", TaskStatus.FAILED)))
        assertEquals(listOf("a", "b"), update.ended.map { it.id })
        assertTrue(history.next(listOf(task("a", TaskStatus.DONE), task("b", TaskStatus.FAILED))).ended.isEmpty())
    }

    @Test
    fun `what ended stays when its manager forgets it, and what was stopped doesn't`() {
        val history = TaskHistory()
        history.next(listOf(task("a", TaskStatus.RUNNING), task("b", TaskStatus.RUNNING)))
        history.next(listOf(task("a", TaskStatus.DONE)))
        assertEquals(listOf("a"), history.next(emptyList()).tasks.map { it.id })
    }

    @Test
    fun `what was cleared doesn't come back`() {
        val history = TaskHistory()
        val ended = listOf(task("a", TaskStatus.DONE))
        history.next(ended)
        history.clear()
        val update = history.next(ended)
        assertTrue(update.tasks.isEmpty() && update.ended.isEmpty())
    }

    @Test
    fun `of what repeats by itself only the last one stays, and it is not told again`() {
        val history = TaskHistory()
        val first = task("a", TaskStatus.DONE, isAutomatic = true)
        val second = task("b", TaskStatus.DONE, isAutomatic = true)
        history.next(listOf(first))
        assertEquals(listOf("b"), history.next(listOf(first, second)).tasks.map { it.id })
        val later = history.next(listOf(first, second))
        assertEquals(listOf("b"), later.tasks.map { it.id })
        assertTrue(later.ended.isEmpty())
    }

    @Test
    fun ofTheLyricsOnlyTheAutomaticSyncIsRetriedFromItsNotification() {
        fun offers(kind: TaskKind, retry: (() -> Unit)? = {}) =
            BackgroundTask(id = "1", kind = kind, title = "", status = TaskStatus.FAILED, retry = retry).isRetriedFromNotification
        assertTrue(offers(TaskKind.AI_SYNC))
        assertFalse(offers(TaskKind.AI_SYNC, retry = null))
        assertFalse(offers(TaskKind.LYRICS))
        assertFalse(offers(TaskKind.LYRICS_UPLOAD))
    }

    @Test
    fun `lyrics that do not exist are not told`() {
        val failed = BackgroundTask(id = "1", kind = TaskKind.LYRICS, title = "", status = TaskStatus.FAILED)
        assertTrue(failed.isTold)
        assertFalse(failed.copy(isQuiet = true).isTold)
        assertFalse(failed.copy(isAutomatic = true).isTold)
        assertFalse(failed.copy(kind = TaskKind.MOOD).isTold)
        assertFalse(failed.copy(status = TaskStatus.DONE).isTold)
    }

    @Test
    fun `a quiet failure stays in the list and can be tried again`() = runTest {
        val queue = queue()
        val quiet = queue.await(queue.start(TaskKind.LYRICS, "Song") { throw TaskFailure("Not found", isQuiet = true) })!!
        assertEquals(TaskStatus.FAILED, quiet.status)
        assertTrue(quiet.isQuiet && quiet.retry != null)
        val loud = queue.await(queue.start(TaskKind.LYRICS, "Song") { throw TaskFailure("No permission") })!!
        assertTrue(loud.isTold)
    }
}
