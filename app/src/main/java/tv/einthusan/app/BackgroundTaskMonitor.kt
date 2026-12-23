package tv.einthusan.app

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Low-overhead inventory of long-running app-owned background operations.
 * Records operation labels only; never URLs, credentials, request bodies, or titles.
 */
internal object BackgroundTaskMonitor {
    private data class ActiveTask(
        val id: Long,
        val category: String,
        val operation: String,
        val startedAtMs: Long,
        val threadName: String
    )

    private val nextId = AtomicLong(0L)
    private val active = ConcurrentHashMap<Long, ActiveTask>()

    fun begin(context: Context, category: String, operation: String): Long {
        val id = nextId.incrementAndGet()
        val task = ActiveTask(
            id = id,
            category = safeLabel(category),
            operation = safeLabel(operation),
            startedAtMs = SystemClock.elapsedRealtime(),
            threadName = safeLabel(Thread.currentThread().name)
        )
        active[id] = task
        TrailerDiagnostics.record(
            context,
            "BACKGROUND_TASK event=start id=$id category=${task.category} operation=${task.operation} activeCount=${active.size} thread=${task.threadName}"
        )
        return id
    }

    fun end(context: Context, id: Long, outcome: String = "ok") {
        val task = active.remove(id) ?: return
        val durationMs = (SystemClock.elapsedRealtime() - task.startedAtMs).coerceAtLeast(0L)
        TrailerDiagnostics.record(
            context,
            "BACKGROUND_TASK event=finish id=$id category=${task.category} operation=${task.operation} durationMs=$durationMs outcome=${safeLabel(outcome)} activeCount=${active.size}"
        )
    }

    fun snapshot(context: Context) {
        val now = SystemClock.elapsedRealtime()
        val tasks = active.values.sortedBy { it.startedAtMs }
        val summary = tasks.take(12).joinToString(";") { task ->
            "${task.category}/${task.operation}:ageMs=${(now - task.startedAtMs).coerceAtLeast(0L)}:thread=${task.threadName}"
        }.ifBlank { "none" }
        TrailerDiagnostics.record(
            context,
            "BACKGROUND_TASK_SNAPSHOT activeCount=${tasks.size} tasks={${summary.take(1200)}}"
        )
    }

    suspend fun <T> track(
        context: Context,
        category: String,
        operation: String,
        block: suspend () -> T
    ): T {
        val id = begin(context, category, operation)
        return try {
            block().also { end(context, id, "ok") }
        } catch (cancelled: CancellationException) {
            end(context, id, "cancelled")
            throw cancelled
        } catch (error: Throwable) {
            end(context, id, "failed_${error.javaClass.simpleName}")
            throw error
        }
    }

    private fun safeLabel(value: String): String =
        value.replace(Regex("[^A-Za-z0-9_.:-]"), "_").take(64).ifBlank { "unknown" }
}
