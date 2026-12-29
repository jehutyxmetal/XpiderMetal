package com.jehutyx.apps.xpidermetal.data.tasks

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.EnumMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the user why it could not be done. With [canRetry], it is tried again while there are attempts left.
 *
 * @property isQuiet nothing went wrong, there was only nothing to find: it is seen in the list of the app, without a notification
 */
class TaskFailure(override val message: String, val canRetry: Boolean = true, val isQuiet: Boolean = false) : Exception(message)

/** What a task can say about itself while it works. */
class TaskRun internal constructor(
    val id: String,
    val attempt: Int,
    val maxAttempts: Int,
    private val onShow: (String, Float?) -> Unit
) {
    val isLastAttempt: Boolean get() = attempt >= maxAttempts

    fun show(detail: String, progress: Float? = null) = onShow(detail, progress)
}

/**
 * Does what doesn't have a manager of its own. Those of the same kind go one after another, and the different kinds at
 * the same time. Outlives the screen: [TaskQueueService] keeps the app alive meanwhile.
 */
@Singleton
class TaskQueue internal constructor(
    private val scope: CoroutineScope,
    private val keepAlive: () -> Unit,
    private val describeRetry: (attempt: Int, maxAttempts: Int) -> String,
    private val unknownFailure: () -> String
) {
    @Inject
    constructor(@ApplicationContext context: Context, strings: AppStrings) : this(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        keepAlive = {
            try {
                ContextCompat.startForegroundService(context, Intent(context, TaskQueueService::class.java))
            } catch (_: IllegalStateException) {
                // Android doesn't allow it from the background: it goes on for as long as the app is alive
            }
        },
        describeRetry = { attempt, max -> strings.get(R.string.task_retrying, attempt, max) },
        unknownFailure = { strings.get(R.string.task_unknown_error) }
    )

    private val lanes = EnumMap<TaskKind, Mutex>(TaskKind::class.java).apply { TaskKind.entries.forEach { put(it, Mutex()) } }
    private val jobs = HashMap<String, Job>()
    private val _tasks = MutableStateFlow<List<BackgroundTask>>(emptyList())

    /** The oldest first. Those that ended stay until [forget]. */
    val tasks: StateFlow<List<BackgroundTask>> = _tasks.asStateFlow()

    /**
     * [work] returns how it ended, for the user. With the same [key] as one that has not ended, that one is enough.
     * Returns the id of the task.
     */
    @Synchronized
    fun start(
        kind: TaskKind,
        title: String,
        key: String = "",
        maxAttempts: Int = 1,
        isAutomatic: Boolean = false,
        canCancel: Boolean = true,
        open: (() -> Unit)? = null,
        work: suspend TaskRun.() -> String
    ): String {
        val prefix = "$kind/$key/"
        if (key.isNotEmpty()) _tasks.value.find { it.isActive && it.id.startsWith(prefix) }?.let { return it.id }
        val id = prefix + TaskIds.next()
        _tasks.update {
            it + BackgroundTask(
                id = id,
                kind = kind,
                title = title,
                status = TaskStatus.WAITING,
                isAutomatic = isAutomatic,
                cancel = if (canCancel) ({ cancel(id) }) else null,
                open = open
            )
        }
        val job = scope.launch {
            var isQuiet = false
            val end = try {
                TaskStatus.DONE to run(id, kind, maxAttempts, work)
            } catch (e: TaskFailure) {
                isQuiet = e.isQuiet
                TaskStatus.FAILED to e.message
            }
            // Unless it was stopped in the last moment
            currentCoroutineContext().ensureActive()
            change(id) { task ->
                task.copy(
                    status = end.first,
                    detail = end.second,
                    isQuiet = isQuiet,
                    progress = null,
                    cancel = null,
                    retry = {
                        forget(id)
                        start(kind, title, key, maxAttempts, isAutomatic = false, canCancel, open, work)
                        Unit
                    }.takeIf { end.first == TaskStatus.FAILED }
                )
            }
        }
        jobs[id] = job
        job.invokeOnCompletion { synchronized(this) { jobs.remove(id) } }
        keepAlive()
        return id
    }

    private suspend fun run(id: String, kind: TaskKind, maxAttempts: Int, work: suspend TaskRun.() -> String): String {
        var attempt = 1
        while (true) {
            val failure = try {
                return lanes.getValue(kind).withLock {
                    change(id) { it.copy(status = TaskStatus.RUNNING, detail = "", progress = null) }
                    TaskRun(id, attempt, maxAttempts) { detail, progress ->
                        change(id) { it.copy(detail = detail, progress = progress) }
                    }.work()
                }
            } catch (e: TaskFailure) {
                e
            } catch (e: Exception) {
                // Also when it was stopped. What ran out of time is one more failure
                currentCoroutineContext().ensureActive()
                TaskFailure(e.localizedMessage?.takeIf { it.isNotBlank() } ?: unknownFailure())
            }
            if (!failure.canRetry || attempt >= maxAttempts) throw failure
            // The others of its kind don't have to wait for this
            change(id) { it.copy(detail = describeRetry(attempt + 1, maxAttempts), progress = null) }
            delay(RETRY_DELAY_MS * attempt)
            attempt++
        }
    }

    /** Null if it was stopped. */
    suspend fun await(id: String): BackgroundTask? =
        tasks.first { all -> all.none { it.id == id && it.isActive } }.find { it.id == id }

    /** One that is stopped leaves the list. */
    @Synchronized
    fun cancel(id: String) {
        val job = jobs[id] ?: return
        _tasks.update { all -> all.filterNot { it.id == id && it.isActive } }
        job.cancel()
    }

    /** Except those that would leave something half done. */
    fun cancelAll() = _tasks.value.forEach { it.cancel?.invoke() }

    fun forget(id: String) = _tasks.update { all -> all.filterNot { it.id == id && !it.isActive } }

    private fun change(id: String, how: (BackgroundTask) -> BackgroundTask) =
        _tasks.update { all -> all.map { if (it.id == id && it.isActive) how(it) else it } }

    internal companion object {
        /** Longer after each attempt. */
        const val RETRY_DELAY_MS = 10_000L
    }
}
