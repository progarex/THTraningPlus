package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.RmCalculator
import dev.trainingplus.core.domain.RmConfirmedLiftSet
import dev.trainingplus.core.domain.RmEstimate
import dev.trainingplus.core.domain.RmExercise
import dev.trainingplus.core.domain.RmExerciseVariant
import dev.trainingplus.core.domain.RmKnownMax
import dev.trainingplus.core.domain.RmMethod
import dev.trainingplus.core.domain.RmUnit
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.DateTimeException
import java.time.LocalDate
import java.util.UUID

internal data class RmSavedEstimate(
    val id: String,
    val savedAtMillis: Long,
    val estimate: RmEstimate,
    val unit: RmUnit,
)

/**
 * The caller supplies Context.noBackupFilesDir, never filesDir or a shared database.
 * The bounded, versioned file has no exporter, URI, network, logging or training-log dependency.
 */
internal class RmHistoryRepository(noBackupFilesDir: File) {
    private val directory = File(noBackupFilesDir, "rm_calculator")
    private val history = File(directory, "estimates.v1")
    private val pending = File(directory, "estimates.pending")
    private val key = directory.absolutePath
    private var generation = synchronized(lock) { generations[key] ?: 0L }

    fun load(): List<RmSavedEstimate> =
        synchronized(lock) {
            read().also { generation = generations[key] ?: 0L }
        }

    fun save(
        estimate: RmEstimate,
        unit: RmUnit,
    ): List<RmSavedEstimate> =
        synchronized(lock) {
            if (generation != (generations[key] ?: 0L)) throw IOException("RM history was cleared")
            require(estimate == RmCalculator.estimate(estimate.source, estimate.method))
            val entry = RmSavedEstimate(UUID.randomUUID().toString(), System.currentTimeMillis(), estimate, unit)
            (listOf(entry) + read()).take(MAX_ENTRIES).also(::write)
        }

    fun delete(id: String): List<RmSavedEstimate> = synchronized(lock) { read().filterNot { it.id == id }.also(::write) }

    /** Clear is also available when a corrupt or newer file cannot be read. */
    fun clear() {
        synchronized(lock) {
            generation = (generations[key] ?: 0L) + 1L
            generations[key] = generation
            Files.deleteIfExists(pending.toPath())
            Files.deleteIfExists(history.toPath())
        }
    }

    private fun read(): List<RmSavedEstimate> {
        if (!history.exists()) return emptyList()
        if (history.length() > MAX_BYTES) throw IOException("RM history size")
        try {
            DataInputStream(ByteArrayInputStream(history.readBytes())).use { input ->
                if (input.readInt() != MAGIC || input.readInt() != FORMAT_VERSION) throw IOException("RM history format")
                val count = input.readInt()
                if (count !in 0..MAX_ENTRIES) throw IOException("RM history count")
                val entries =
                    List(count) {
                        val id = input.readUTF()
                        require(UUID.fromString(id).toString() == id)
                        val savedAt = input.readLong().also { require(it >= 0) }
                        val formulaVersion = input.readInt()
                        if (formulaVersion != RmCalculator.FORMULA_VERSION) throw IOException("RM formula version")
                        val method = RmMethod.valueOf(input.readUTF())
                        val unit = RmUnit.valueOf(input.readUTF())
                        val exercise = RmExercise.valueOf(input.readUTF())
                        val variant = RmExerciseVariant(exercise, input.readUTF(), input.readBoolean())
                        val date = LocalDate.parse(input.readUTF())
                        val load = input.readDouble()
                        val known = input.readBoolean()
                        val reps = input.readInt()
                        val nearLimit = input.readBoolean()
                        val maximum = input.readDouble()
                        val source =
                            if (known) {
                                require(reps == 1 && !nearLimit)
                                RmKnownMax(load, variant, date)
                            } else {
                                RmConfirmedLiftSet(load, reps, nearLimit, variant, date)
                            }
                        val calculated = RmCalculator.estimate(source, method)
                        require(maximum.isFinite() && calculated.maximumKg == maximum)
                        RmSavedEstimate(id, savedAt, calculated, unit)
                    }
                if (input.available() != 0 || entries.map { it.id }.distinct().size != count) throw IOException("RM history trailing data")
                return entries
            }
        } catch (invalid: IllegalArgumentException) {
            throw IOException("Invalid RM history", invalid)
        } catch (invalid: DateTimeException) {
            throw IOException("Invalid RM history date", invalid)
        }
    }

    private fun write(entries: List<RmSavedEstimate>) {
        if (entries.isEmpty()) {
            clear()
            return
        }
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeInt(MAGIC)
            output.writeInt(FORMAT_VERSION)
            output.writeInt(entries.size)
            entries.forEach { entry ->
                val estimate = entry.estimate
                val source = estimate.source
                output.writeUTF(entry.id)
                output.writeLong(entry.savedAtMillis)
                output.writeInt(estimate.formulaVersion)
                output.writeUTF(estimate.method.name)
                output.writeUTF(entry.unit.name)
                output.writeUTF(source.exercise.exercise.name)
                output.writeUTF(source.exercise.customName)
                output.writeBoolean(source.exercise.customOlympic)
                output.writeUTF(source.performedOn.toString())
                output.writeDouble(source.loadKg)
                output.writeBoolean(source is RmKnownMax)
                output.writeInt((source as? RmConfirmedLiftSet)?.repetitions ?: 1)
                output.writeBoolean((source as? RmConfirmedLiftSet)?.nearLimit ?: false)
                output.writeDouble(estimate.maximumKg)
            }
        }
        check(bytes.size() <= MAX_BYTES)
        Files.createDirectories(directory.toPath())
        try {
            FileOutputStream(pending).use {
                it.write(bytes.toByteArray())
                it.fd.sync()
            }
            // Both paths are on the same private filesystem; a failed atomic move keeps the old file.
            Files.move(pending.toPath(), history.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(pending.toPath())
        }
    }

    companion object {
        const val MAX_ENTRIES = 20
        private const val MAX_BYTES = 65_536
        private const val MAGIC = 0x524D4831
        private const val FORMAT_VERSION = 1
        private val lock = Any()
        private val generations = mutableMapOf<String, Long>()
    }
}
