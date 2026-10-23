package dev.trainingplus.core.database

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf

object SessionBackfill {
    /** App explicitly schedules this after opening/migrating the default journal. */
    fun enqueue(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "session-facts-v7",
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SessionBackfillWorker>().build(),
        )
    }
}

class SessionBackfillWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val database = JournalDatabase.open(applicationContext)
        return try {
            SessionIndex.rebuild(database)
            Result.success()
        } catch (failure: IllegalArgumentException) {
            Log.e("SessionBackfill", "Invalid session; transaction rolled back and original data retained", failure)
            Result.failure(workDataOf("error" to "Invalid session metadata; original data retained"))
        } catch (failure: android.database.sqlite.SQLiteException) {
            Log.e("SessionBackfill", "Database backfill failed; original data retained", failure)
            if (runAttemptCount < 3) Result.retry() else Result.failure(workDataOf("error" to "Database backfill failed"))
        } catch (failure: Exception) {
            Log.e("SessionBackfill", "Backfill failed; original data retained", failure)
            Result.failure(workDataOf("error" to "Session backfill failed; original data retained"))
        } finally {
            database.close()
        }
    }
}
