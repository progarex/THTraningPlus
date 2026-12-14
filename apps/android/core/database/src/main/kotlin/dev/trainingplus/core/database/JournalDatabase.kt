package dev.trainingplus.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabaseCorruptException
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

@Database(
    entities = [
        LibraryMovementRow::class,
        LibraryWorkoutRow::class,
        LibraryMetadataRow::class,
        AppSettingsRow::class,
        LocalProfileRow::class,
        TrainingResultRow::class,
        LogDraftRow::class,
        CustomWorkoutRow::class,
        LiveTrackRow::class,
        TrackPointRow::class,
        SessionSportRow::class,
        ProgramRow::class,
        ProgramSessionRow::class,
        EnrollmentRow::class,
        SessionCompletionRow::class,
        ImportBatchRow::class,
        InboxProposalRow::class,
        HealthActivityRow::class,
        HealthSuppressionRow::class,
        HealthSyncRow::class,
        JournalDayRow::class,
    ],
    version = 16,
    exportSchema = true,
)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    abstract fun settings(): AppSettingsDao

    abstract fun training(): TrainingDao

    abstract fun tracking(): TrackingDao

    abstract fun dashboard(): DashboardDao

    abstract fun programs(): ProgramDao

    abstract fun health(): HealthDao

    abstract fun journal(): JournalDao

    companion object {
        fun open(
            context: Context,
            name: String = "journal.db",
        ): JournalDatabase =
            Room
                .databaseBuilder(context.applicationContext, JournalDatabase::class.java, name)
                .enableMultiInstanceInvalidation()
                .openHelperFactory(PreservingOpenHelperFactory)
                .addMigrations(
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16,
                )
                .addCallback(
                    object : Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            db.query("PRAGMA quick_check").use { cursor ->
                                if (!cursor.moveToFirst() || cursor.getString(0) != "ok") {
                                    throw SQLiteDatabaseCorruptException(
                                        "Journal integrity check failed. Original data was preserved.",
                                    )
                                }
                            }
                        }
                    },
                ).build()
    }
}

// Android's default corruption handler deletes database files; never use it for user journals.
private object PreservingOpenHelperFactory : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val delegate = configuration.callback
        val callback =
            object : SupportSQLiteOpenHelper.Callback(delegate.version) {
                override fun onConfigure(db: SupportSQLiteDatabase) = delegate.onConfigure(db)

                override fun onCreate(db: SupportSQLiteDatabase) = delegate.onCreate(db)

                override fun onUpgrade(
                    db: SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) = delegate.onUpgrade(db, oldVersion, newVersion)

                override fun onDowngrade(
                    db: SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) = delegate.onDowngrade(db, oldVersion, newVersion)

                override fun onOpen(db: SupportSQLiteDatabase) = delegate.onOpen(db)

                override fun onCorruption(db: SupportSQLiteDatabase) {
                    throw SQLiteDatabaseCorruptException(
                        "Journal database is damaged; original files were preserved.",
                    )
                }
            }
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(configuration.context)
                .name(configuration.name)
                .callback(callback)
                .noBackupDirectory(configuration.useNoBackupDirectory)
                .build(),
        )
    }
}
