package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.TrainingTools
import dev.trainingplus.core.domain.TrainingToolsData
import dev.trainingplus.core.model.LibraryJson
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal class TrainingToolsRepository(noBackupFilesDir: File) {
    private val file = File(noBackupFilesDir, "training-tools.json")
    private val pending = File(noBackupFilesDir, "training-tools.pending")
    private val key = file.absolutePath
    private var generation = synchronized(lock) { generations[key] ?: 0L }

    fun read(): TrainingToolsData =
        synchronized(lock) {
            generation = generations[key] ?: 0L
            if (!file.exists()) return@synchronized TrainingToolsData()
            check(file.length() <= MAX_BYTES) { "Tools data exceeds the supported size; original file preserved." }
            LibraryJson.decodeFromString<TrainingToolsData>(file.readText()).also { TrainingTools.validate(it) }
        }

    fun update(transform: (TrainingToolsData) -> TrainingToolsData): TrainingToolsData =
        synchronized(lock) {
            check(generation == (generations[key] ?: 0L)) { "Tools data was deleted. Reload before saving." }
            val value = transform(read()).let { if (it.version < 2) it.copy(version = 2) else it }
            TrainingTools.validate(value)
            val bytes = LibraryJson.encodeToString(value).toByteArray(Charsets.UTF_8)
            check(bytes.size <= MAX_BYTES) { "Tools storage limit reached." }
            Files.createDirectories(file.parentFile!!.toPath())
            try {
                FileOutputStream(pending).use {
                    it.write(bytes)
                    it.fd.sync()
                }
                Files.move(pending.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(pending.toPath())
            }
            value
        }

    fun clear() =
        synchronized(lock) {
            generation = (generations[key] ?: 0L) + 1
            generations[key] = generation
            Files.deleteIfExists(pending.toPath())
            Files.deleteIfExists(file.toPath())
            Unit
        }

    companion object {
        private const val MAX_BYTES = 2_000_000
        private val lock = Any()
        private val generations = mutableMapOf<String, Long>()
    }
}
