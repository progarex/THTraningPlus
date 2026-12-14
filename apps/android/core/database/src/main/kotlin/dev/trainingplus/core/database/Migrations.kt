package dev.trainingplus.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v11 adds Programs, import undo batches and the agent inbox; existing journal tables are untouched. */
val MIGRATION_10_11 =
    object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            MIGRATION_10_11_SQL.forEach(db::execSQL)
        }
    }

internal val MIGRATION_10_11_SQL =
    listOf(
        "CREATE TABLE IF NOT EXISTS `programs` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, " +
            "`discipline` TEXT NOT NULL, `level` TEXT NOT NULL, `weeks` INTEGER NOT NULL, `sessionsPerWeek` INTEGER NOT NULL, " +
            "`source` TEXT NOT NULL, `reviewed` INTEGER NOT NULL, `draft` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
            "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `program_sessions` (`id` TEXT NOT NULL, `programId` TEXT NOT NULL, `week` INTEGER NOT NULL, " +
            "`slot` INTEGER NOT NULL, `workoutId` TEXT, `title` TEXT, `notes` TEXT, `suggestedDay` INTEGER, PRIMARY KEY(`id`))",
        "CREATE INDEX IF NOT EXISTS `index_program_sessions_programId` ON `program_sessions` (`programId`)",
        "CREATE INDEX IF NOT EXISTS `index_program_sessions_workoutId` ON `program_sessions` (`workoutId`)",
        "CREATE TABLE IF NOT EXISTS `enrollments` (`id` TEXT NOT NULL, `programId` TEXT NOT NULL, `startDate` TEXT NOT NULL, " +
            "`status` TEXT NOT NULL, `isPrimary` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE INDEX IF NOT EXISTS `index_enrollments_programId` ON `enrollments` (`programId`)",
        "CREATE TABLE IF NOT EXISTS `session_completions` (`id` TEXT NOT NULL, `enrollmentId` TEXT NOT NULL, " +
            "`programSessionId` TEXT NOT NULL, `resultId` TEXT, `completedAt` INTEGER NOT NULL, `skipped` INTEGER NOT NULL, " +
            "PRIMARY KEY(`id`))",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_session_completions_enrollmentId_programSessionId` " +
            "ON `session_completions` (`enrollmentId`, `programSessionId`)",
        "CREATE INDEX IF NOT EXISTS `index_session_completions_resultId` ON `session_completions` (`resultId`)",
        "CREATE TABLE IF NOT EXISTS `import_batches` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
            "`undoUntil` INTEGER NOT NULL, `summary` TEXT NOT NULL, `payload` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `inbox_proposals` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
            "`title` TEXT NOT NULL, `source` TEXT NOT NULL, `payload` TEXT NOT NULL, PRIMARY KEY(`id`))",
    )

/** v14 adds program-wide and session targets plus reversible enrollment-local scheduling. */
val MIGRATION_13_14 =
    object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            MIGRATION_13_14_SQL.forEach(db::execSQL)
        }
    }

internal val MIGRATION_13_14_SQL =
    listOf(
        "ALTER TABLE `programs` ADD COLUMN `scheduleMode` TEXT NOT NULL DEFAULT 'CALENDAR'",
        "ALTER TABLE `programs` ADD COLUMN `restDaysBetweenSessions` INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE `programs` ADD COLUMN `targetsJson` TEXT NOT NULL DEFAULT '[]'",
        "ALTER TABLE `program_sessions` ADD COLUMN `targetsJson` TEXT NOT NULL DEFAULT '[]'",
        "ALTER TABLE `enrollments` ADD COLUMN `pausedAt` INTEGER",
        "ALTER TABLE `enrollments` ADD COLUMN `scheduleShiftDays` INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE `enrollments` ADD COLUMN `adjustmentsJson` TEXT NOT NULL DEFAULT '[]'",
        "ALTER TABLE `enrollments` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE `session_completions` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'COMPLETED'",
        "UPDATE `session_completions` SET `status` = 'SKIPPED' WHERE `skipped` = 1",
        "ALTER TABLE `session_completions` ADD COLUMN `performedWorkoutId` TEXT",
        "ALTER TABLE `session_completions` ADD COLUMN `notes` TEXT",
    )

/** v16 adds the Quick Journal day canvases; results, library and settings are untouched. */
val MIGRATION_15_16 =
    object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            MIGRATION_15_16_SQL.forEach(db::execSQL)
        }
    }

internal val MIGRATION_15_16_SQL =
    listOf(
        "CREATE TABLE IF NOT EXISTS `journal_days` (`date` TEXT NOT NULL, `payload` TEXT NOT NULL, " +
            "`updatedAt` INTEGER NOT NULL, `resultId` TEXT, PRIMARY KEY(`date`))",
        "CREATE INDEX IF NOT EXISTS `index_journal_days_resultId` ON `journal_days` (`resultId`)",
    )
