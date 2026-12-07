package dev.trainingplus.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_14_15 =
    object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Preserve measurements on direct upgrades from 1.4.0; restart the permission-scoped change stream.
            db.execSQL("UPDATE health_sync SET token = NULL, permissions = ''")
        }
    }

val MIGRATION_12_13 =
    object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE health_activities ADD COLUMN runningEffortsPayload TEXT DEFAULT NULL")
        }
    }

val MIGRATION_11_12 =
    object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `health_activities` (`id` TEXT NOT NULL, `origin` TEXT NOT NULL, " +
                    "`device` TEXT, `title` TEXT, `exerciseType` INTEGER NOT NULL, `startMillis` INTEGER NOT NULL, " +
                    "`endMillis` INTEGER NOT NULL, `distanceMeters` REAL, `averageHeartRate` INTEGER, " +
                    "`maximumHeartRate` INTEGER, `activeKilocalories` REAL, `steps` INTEGER, " +
                    "`manualResultId` TEXT, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_health_activities_manualResultId` ON `health_activities` (`manualResultId`)",
            )
            db.execSQL("CREATE TABLE IF NOT EXISTS `health_suppressions` (`id` TEXT NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `health_sync` (`id` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, " +
                    "`token` TEXT, `permissions` TEXT NOT NULL, `lastRefreshMillis` INTEGER, `readFromMillis` INTEGER, PRIMARY KEY(`id`))",
            )
        }
    }
