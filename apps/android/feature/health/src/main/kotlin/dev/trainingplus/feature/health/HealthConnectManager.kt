package dev.trainingplus.feature.health

import android.app.Application
import dev.trainingplus.core.database.HealthJournal
import dev.trainingplus.core.database.JournalDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** App-wide reset barrier, including when the health screen is not composed. */
object HealthConnectManager {
    internal val gate = Mutex()
    internal val imports: MutableSet<Job> = ConcurrentHashMap.newKeySet()
    internal val generation = AtomicLong()

    @Volatile internal var stopped = false

    suspend fun resetLocalData(application: Application) {
        stopped = true
        generation.incrementAndGet()
        imports.toList().forEach { it.cancelAndJoin() }
        withContext(Dispatchers.IO) {
            gate.withLock {
                val database = JournalDatabase.open(application)
                try {
                    database.runInTransaction {
                        HealthJournal.clear(database)
                        database.health().disconnect(deleteData = true)
                    }
                } finally {
                    database.close()
                }
            }
        }
    }
}
