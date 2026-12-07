package dev.trainingplus.feature.health

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class Vo2AssessmentStorageException(cause: Throwable) : IOException("Local VO2 assessment storage is unavailable", cause)

/** Private no-backup storage, intentionally unrelated to the journal, exporters or AI. */
internal class Vo2AssessmentRepository(noBackupFilesDir: File) {
    private val directory = File(noBackupFilesDir, "vo2-assessments")
    private val file = File(directory, "history.v1")
    private val pending = File(directory, "history.pending")
    private val key = file.absolutePath
    private var generation = synchronized(lock) { generations[key] ?: 0L }

    fun read(): List<Vo2AssessmentResult> =
        synchronized(lock) {
            storage { readLocked().also { generation = generations[key] ?: 0L } }
        }

    fun save(result: Vo2AssessmentResult): Vo2AssessmentResult =
        synchronized(lock) {
            storage {
                require(generation == (generations[key] ?: 0L)) { "History was cleared; reload before saving" }
                val previous = readLocked()
                require(previous.none { it.sourceId == result.sourceId }) { "This assessment has already been saved" }
                require(previous.size < MAX_ENTRIES) { "Delete an older assessment before saving another" }
                validate(result)
                write(previous + result)
                result
            }
        }

    fun delete(sourceId: String): Boolean =
        synchronized(lock) {
            storage {
                val previous = readLocked()
                val next = previous.filterNot { it.sourceId == sourceId }
                if (previous.size == next.size) return@storage false
                if (next.isEmpty()) clearLocked() else write(next)
                true
            }
        }

    /** Works even if the existing file is corrupt or from an unsupported version. */
    fun clear() {
        synchronized(lock) { storage { clearLocked() } }
    }

    private fun clearLocked() {
        generation = (generations[key] ?: 0L) + 1
        generations[key] = generation
        Files.deleteIfExists(pending.toPath())
        Files.deleteIfExists(file.toPath())
    }

    private fun readLocked(): List<Vo2AssessmentResult> {
        if (!file.exists()) return emptyList()
        if (file.length() > MAX_BYTES) throw IOException("VO2 assessment history size")
        DataInputStream(ByteArrayInputStream(file.readBytes())).use { input ->
            require(input.readInt() == MAGIC && input.readInt() == 1)
            val count = input.readInt()
            require(count in 0..MAX_ENTRIES)
            val rows =
                List(count) {
                    Vo2AssessmentResult(
                        sourceId = input.readUTF(),
                        sourceOrigin = input.readUTF(),
                        startMillis = input.readLong(),
                        endMillis = input.readLong(),
                        distanceMeters = input.readDouble(),
                        savedAtMillis = input.readLong(),
                        method = Vo2AssessmentMethod.valueOf(input.readUTF()),
                    ).also(::validate)
                }
            require(input.available() == 0 && rows.distinctBy { it.sourceId }.size == count)
            return rows
        }
    }

    private fun validate(result: Vo2AssessmentResult) {
        require(result.savedAtMillis >= result.endMillis)
        val source =
            Vo2AssessmentSource(
                result.sourceId,
                result.sourceOrigin,
                result.startMillis,
                result.endMillis,
                result.distanceMeters,
                outdoorRunning = true,
            )
        require(CooperVo2Assessment.eligible(source, Vo2AssessmentAccess(true, true, true, true), result.savedAtMillis))
        require(result.method == Vo2AssessmentMethod.COOPER_12_MIN_V1)
    }

    private fun write(rows: List<Vo2AssessmentResult>) {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeInt(MAGIC)
            output.writeInt(1)
            output.writeInt(rows.size)
            rows.forEach { row ->
                output.writeUTF(row.sourceId)
                output.writeUTF(row.sourceOrigin)
                output.writeLong(row.startMillis)
                output.writeLong(row.endMillis)
                output.writeDouble(row.distanceMeters)
                output.writeLong(row.savedAtMillis)
                output.writeUTF(row.method.name)
            }
        }
        require(bytes.size() <= MAX_BYTES)
        Files.createDirectories(directory.toPath())
        try {
            FileOutputStream(pending).use {
                it.write(bytes.toByteArray())
                it.fd.sync()
            }
            Files.move(pending.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(pending.toPath())
        }
    }

    private inline fun <T> storage(block: () -> T): T =
        try {
            block()
        } catch (failure: IOException) {
            throw Vo2AssessmentStorageException(failure)
        } catch (failure: IllegalArgumentException) {
            throw Vo2AssessmentStorageException(failure)
        } catch (failure: SecurityException) {
            throw Vo2AssessmentStorageException(failure)
        }

    companion object {
        private const val MAGIC = 0x564F3231
        private const val MAX_ENTRIES = 500
        private const val MAX_BYTES = 1_000_000L
        private val lock = Any()
        private val generations = mutableMapOf<String, Long>()
    }
}
