package com.walkapp.steps

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

interface StepsSink {
    suspend fun write(segments: List<StepSegment>)
}

class StepsWriter(
    private val sink: StepsSink,
    private val store: DailyStepsStore,
    private val zone: ZoneId,
    private val onWarning: (String?) -> Unit,
    private val maxQueue: Int = 30,
) {
    private val mutex = Mutex()
    private val queue = ArrayDeque<StepSegment>()

    init {
        require(maxQueue > 0) { "maxQueue must be positive" }
    }

    suspend fun submit(segment: StepSegment) {
        mutex.withLock {
            queue.addLast(segment)
            while (queue.size > maxQueue) {
                queue.removeFirst()
            }

            val batch = queue.toList()
            try {
                sink.write(batch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                Log.w("StepsWriter", "write failed", e)
                onWarning(WARNING_UNAUTHORIZED)
                return
            } catch (e: Exception) {
                Log.w("StepsWriter", "write failed", e)
                onWarning(WARNING_UNAVAILABLE)
                return
            }

            queue.clear()
            batch.forEach { seg ->
                val date = Instant.ofEpochMilli(seg.startMillis).atZone(zone).toLocalDate()
                store.add(seg.steps, date)
            }
            onWarning(null)
        }
    }

    private companion object {
        const val WARNING_UNAUTHORIZED = "步數未寫入：未授權 Health Connect"
        const val WARNING_UNAVAILABLE = "步數未寫入：Health Connect 無法使用"
    }
}
