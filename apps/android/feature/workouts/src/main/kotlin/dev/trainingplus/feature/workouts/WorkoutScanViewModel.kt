package dev.trainingplus.feature.workouts

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.AtomicFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.domain.FreeformType
import dev.trainingplus.core.domain.FreeformWorkouts
import dev.trainingplus.core.domain.WorkoutTextParser
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.WorkoutScanDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.UUID

data class WorkoutScanState(
    val draft: WorkoutScanDraft = WorkoutScanDraft(),
    val image: Bitmap? = null,
    val busy: Boolean = true,
    val error: String? = null,
    val notice: String? = null,
    val review: Boolean = false,
)

class WorkoutScanViewModel(application: Application) : AndroidViewModel(application) {
    private val directory = File(application.filesDir, "workout-scan").apply { mkdirs() }
    private val journal = AtomicFile(File(directory, "draft.json"))
    val captureFile = File(directory, "capture.jpg")
    private val imageFile = File(directory, "source.jpg")
    private val idFile = File(directory, "id.txt")
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(WorkoutScanState())
    val state = mutableState.asStateFlow()
    private var id = "custom-${UUID.randomUUID()}"

    init {
        operation {
            val restored =
                withContext(Dispatchers.IO) {
                    if (idFile.exists()) id = idFile.readText().also { require(it.matches(Regex("custom-[a-f0-9-]{36}"))) }
                    val draft =
                        if (journal.baseFile.exists()) {
                            journal.openRead().bufferedReader().use { LibraryJson.decodeFromString<WorkoutScanDraft>(it.readText()) }
                        } else {
                            WorkoutScanDraft()
                        }
                    draft to if (imageFile.exists()) decode(imageFile) else null
                }
            mutableState.value =
                WorkoutScanState(
                    draft = restored.first,
                    image = restored.second,
                    busy = false,
                    review = restored.first.blocks.any { it.items.isNotEmpty() } || restored.first.sourceText.isNotBlank(),
                )
        }
    }

    private fun operation(action: suspend () -> Unit) {
        viewModelScope.launch {
            mutex.withLock {
                mutableState.value = mutableState.value.copy(busy = true, error = null)
                try {
                    action()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(error = error.message ?: error.javaClass.simpleName)
                } finally {
                    mutableState.value = mutableState.value.copy(busy = false)
                }
            }
        }
    }

    fun reportError(message: String) {
        mutableState.value = mutableState.value.copy(error = message)
    }

    fun importImage(uri: Uri) =
        operation {
            withContext(Dispatchers.IO) {
                requireNotNull(getApplication<Application>().contentResolver.openInputStream(uri)) { "Cannot open this image." }.use {
                        input ->
                    captureFile.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= 40 * 1024 * 1024) { "Choose an image smaller than 40 MB." }
                            output.write(buffer, 0, count)
                        }
                    }
                }
            }
            acceptCapture()
        }

    fun captured() = operation { acceptCapture() }

    private suspend fun acceptCapture() {
        val bitmap = withContext(Dispatchers.IO) { decode(captureFile) }
        storeImage(bitmap)
        if (captureFile.exists()) check(captureFile.delete()) { "Could not remove temporary capture." }
        mutableState.value = mutableState.value.copy(image = bitmap, review = false, notice = null)
    }

    private suspend fun storeImage(bitmap: Bitmap) =
        withContext(Dispatchers.IO) {
            val file = AtomicFile(imageFile)
            val stream = file.startWrite()
            try {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) { "Image preparation failed." }
                file.finishWrite(stream)
            } catch (error: Exception) {
                file.failWrite(stream)
                throw error
            }
        }

    fun prepareImage(
        rotate: Boolean,
        corners: List<Pair<Float, Float>>? = null,
    ) = operation {
        val source = requireNotNull(mutableState.value.image) { "Choose an image first." }
        val bitmap =
            withContext(Dispatchers.Default) {
                if (rotate) {
                    Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { postRotate(90f) }, true)
                } else {
                    val points = requireNotNull(corners)
                    require(points.size == 4)
                    val src = points.flatMap { listOf(it.first * source.width, it.second * source.height) }.toFloatArray()
                    val width = source.width
                    val height = source.height
                    val destination = floatArrayOf(0f, 0f, width.toFloat(), 0f, width.toFloat(), height.toFloat(), 0f, height.toFloat())
                    val transform = Matrix()
                    check(transform.setPolyToPoly(src, 0, destination, 0, 4)) { "Invalid crop corners." }
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                        android.graphics.Canvas(it).apply {
                            drawColor(android.graphics.Color.WHITE)
                            drawBitmap(source, transform, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                        }
                    }
                }
            }
        storeImage(bitmap)
        mutableState.value = mutableState.value.copy(image = bitmap, review = false)
    }

    fun recognise(catalogue: Collection<CatalogMovement>) =
        operation {
            val bitmap = requireNotNull(mutableState.value.image) { "Choose an image first." }
            val result = withContext(Dispatchers.Default) { OfflineWorkoutOcr.recognise(getApplication(), bitmap) }
            val text = result.text
            require(text.isNotBlank()) { "No text found. Crop the workout, reduce glare, retake or type the text." }
            val draft = withContext(Dispatchers.Default) { WorkoutTextParser(catalogue).parse(text) }
            val columns = result.columns
            val reviewedDraft =
                if (columns) {
                    draft.copy(
                        blocks =
                            draft.blocks.mapIndexed { index, block ->
                                if (index == 0) {
                                    block.copy(
                                        unresolved =
                                            block.unresolved +
                                                "Multiple columns detected: verify alternatives and reading order.",
                                    )
                                } else {
                                    block
                                }
                            },
                    )
                } else {
                    draft
                }
            persist(withQuickDefaults(reviewedDraft))
            mutableState.value = mutableState.value.copy(draft = withQuickDefaults(reviewedDraft), review = true, notice = null)
        }

    private fun withQuickDefaults(draft: WorkoutScanDraft): WorkoutScanDraft {
        val type = FreeformWorkouts.suggestedType(draft)
        return draft.copy(
            name = draft.name.ifBlank { "Scanned workout" },
            quickType = type?.name.orEmpty(),
            quickDurationSec = FreeformWorkouts.suggestedDuration(draft, type),
        )
    }

    fun parseText(
        text: String,
        catalogue: Collection<CatalogMovement>,
    ) = operation {
        val draft = withQuickDefaults(withContext(Dispatchers.Default) { WorkoutTextParser(catalogue).parse(text) })
        persist(draft)
        mutableState.value = mutableState.value.copy(draft = draft, review = true)
    }

    fun edit(draft: WorkoutScanDraft) {
        mutableState.value = mutableState.value.copy(draft = draft, error = null)
        viewModelScope.launch {
            mutex.withLock {
                try {
                    persist(mutableState.value.draft)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    reportError(error.message ?: "Cannot persist the scan draft.")
                }
            }
        }
    }

    fun save(
        catalogue: Collection<CatalogMovement>,
        save: (LibraryWorkout) -> Unit,
    ) = operation {
        val workout = WorkoutTextParser(catalogue).workout(mutableState.value.draft, id)
        save(workout)
    }

    /** Quick log: the reviewed text becomes the description; results track the overall score only and never count as PRs. */
    fun saveQuick(save: (LibraryWorkout) -> Unit) =
        operation {
            val draft = mutableState.value.draft
            val type = requireNotNull(FreeformType.entries.find { it.name == draft.quickType }) { "Choose the workout type." }
            val duration =
                draft.quickDurationSec.takeIf { it.isNotBlank() }?.let {
                    requireNotNull(it.toIntOrNull()) { "Enter a valid duration." }
                }
            save(FreeformWorkouts.build(id, draft.name, draft.sourceText, type, duration))
        }

    fun discard(done: () -> Unit) =
        operation {
            withContext(Dispatchers.IO) { deleteTemporaryData(getApplication()) }
            id = "custom-${UUID.randomUUID()}"
            mutableState.value = WorkoutScanState(busy = false)
            done()
        }

    private suspend fun persist(draft: WorkoutScanDraft) =
        withContext(Dispatchers.IO) {
            idFile.writeText(id)
            val stream = journal.startWrite()
            try {
                stream.write(LibraryJson.encodeToString(draft).toByteArray(Charsets.UTF_8))
                journal.finishWrite(stream)
            } catch (error: Exception) {
                journal.failWrite(stream)
                throw error
            }
        }

    private fun decode(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "This image cannot be decoded." }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }))
        val orientation = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val matrix =
            Matrix().apply {
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                    ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> {
                        postScale(-1f, 1f)
                        postRotate(270f)
                    }
                    ExifInterface.ORIENTATION_TRANSVERSE -> {
                        postScale(-1f, 1f)
                        postRotate(90f)
                    }
                }
            }
        return if (matrix.isIdentity) bitmap else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    companion object {
        fun deleteTemporaryData(application: Application) {
            val folder = File(application.filesDir, "workout-scan")
            listOf("capture.jpg", "source.jpg", "id.txt", "draft.json", "draft.json.bak", "draft.json.new").forEach { name ->
                val file = File(folder, name)
                if (file.exists()) check(file.delete()) { "Cannot delete temporary scan data: $name" }
            }
        }
    }
}
