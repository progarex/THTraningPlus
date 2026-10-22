package dev.trainingplus.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabaseCorruptException
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.json.JSONObject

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
    ],
    version = 6,
    exportSchema = true,
)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    abstract fun settings(): AppSettingsDao

    abstract fun training(): TrainingDao

    abstract fun tracking(): TrackingDao

    companion object {
        // SQLiteOpenHelper v1 allowed a nullable INTEGER PRIMARY KEY. Room requires NOT NULL.
        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE journal_snapshot_room " +
                            "(id INTEGER NOT NULL PRIMARY KEY CHECK(id = 1), payload TEXT NOT NULL)",
                    )
                    db.execSQL(
                        "INSERT INTO journal_snapshot_room (id, payload) SELECT id, payload FROM journal_snapshot",
                    )
                    db.execSQL("DROP TABLE journal_snapshot")
                    db.execSQL("ALTER TABLE journal_snapshot_room RENAME TO journal_snapshot")
                }
            }

        val MIGRATION_2_3: Migration =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS library_movements " +
                            "(id TEXT NOT NULL PRIMARY KEY, payload TEXT NOT NULL)",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS library_workouts " +
                            "(id TEXT NOT NULL PRIMARY KEY, payload TEXT NOT NULL, " +
                            "searchText TEXT NOT NULL, hidden INTEGER NOT NULL)",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS library_metadata (id TEXT NOT NULL PRIMARY KEY, version INTEGER NOT NULL)",
                    )
                }
            }

        // Explicitly approved fresh-start policy: retain settings, not old training data.
        val MIGRATION_3_4: Migration =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE app_settings (id INTEGER NOT NULL PRIMARY KEY, payload TEXT NOT NULL)",
                    )
                    db.query("SELECT payload FROM journal_snapshot WHERE id = 1").use { cursor ->
                        if (cursor.moveToFirst()) {
                            val document = JSONObject(cursor.getString(0))
                            val preferences =
                                if (document.has("preferences")) document.getJSONObject("preferences") else JSONObject()
                            db.execSQL(
                                "INSERT INTO app_settings (id, payload) VALUES (1, ?)",
                                arrayOf(preferences.toString()),
                            )
                        }
                    }
                    db.execSQL("DROP TABLE journal_snapshot")
                }
            }

        val MIGRATION_4_5: Migration =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE local_profile (id INTEGER NOT NULL PRIMARY KEY, payload TEXT NOT NULL)")
                    db.execSQL(
                        "CREATE TABLE training_results (id TEXT NOT NULL PRIMARY KEY, savedAt INTEGER NOT NULL, payload TEXT NOT NULL)",
                    )
                    db.execSQL("CREATE TABLE log_drafts (id TEXT NOT NULL PRIMARY KEY, payload TEXT NOT NULL)")
                }
            }

        val MIGRATION_5_6: Migration =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE custom_workouts (id TEXT NOT NULL PRIMARY KEY, payload TEXT NOT NULL)")
                    db.execSQL(
                        "CREATE TABLE live_tracks (id TEXT NOT NULL PRIMARY KEY, workoutPayload TEXT NOT NULL, " +
                            "startedAt INTEGER NOT NULL, elapsedMs INTEGER NOT NULL, distanceM REAL NOT NULL, " +
                            "status TEXT NOT NULL, error TEXT, resultId TEXT)",
                    )
                    db.execSQL(
                        "CREATE TABLE track_points (trackId TEXT NOT NULL, sequence INTEGER NOT NULL, " +
                            "latitude REAL NOT NULL, longitude REAL NOT NULL, accuracyM REAL NOT NULL, " +
                            "elapsedNanos INTEGER NOT NULL, PRIMARY KEY(trackId, sequence))",
                    )
                }
            }

        fun open(
            context: Context,
            name: String = "journal.db",
        ): JournalDatabase =
            Room
                .databaseBuilder(context.applicationContext, JournalDatabase::class.java, name)
                .enableMultiInstanceInvalidation()
                .openHelperFactory(PreservingOpenHelperFactory)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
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
