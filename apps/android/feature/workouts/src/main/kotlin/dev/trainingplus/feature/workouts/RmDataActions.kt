package dev.trainingplus.feature.workouts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Also invalidates pending writes owned by screens opened before deletion. */
suspend fun clearRmData(context: Context) {
    withContext(Dispatchers.IO) {
        RmHistoryRepository(context.applicationContext.noBackupFilesDir).clear()
        RmDataReset.version.update { it + 1L }
    }
}

internal object RmDataReset {
    val version = MutableStateFlow(0L)
}
