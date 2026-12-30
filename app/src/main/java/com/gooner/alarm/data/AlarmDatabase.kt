package com.gooner.alarm.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Alarm::class, SleepSession::class, WakeEvent::class], version = 4, exportSchema = false)
abstract class AlarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun sleepSessionDao(): SleepSessionDao
    abstract fun wakeEventDao(): WakeEventDao

    companion object {
        @Volatile
        private var instance: AlarmDatabase? = null

        /** v1 -> v2: alarm audio feature columns plus the sleep_sessions table. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN useDefaults INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN gentleWake INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN gentleRampSeconds INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE alarms ADD COLUMN speakTime INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN speakWeather INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN speakLabel INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN loudBurst INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE sleep_sessions (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "startedAt INTEGER NOT NULL, " +
                        "endedAt INTEGER, " +
                        "quality INTEGER NOT NULL DEFAULT 0, " +
                        "noiseEvents INTEGER NOT NULL DEFAULT 0, " +
                        "ambience TEXT)"
                )
            }
        }

        /** v2 -> v3: per-bucket quietness averages for the stage breakdown. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sleep_sessions ADD COLUMN stages TEXT")
            }
        }

        /** v3 -> v4: vibration pattern + shake-to-dismiss on alarms, wake events table. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN vibratePattern INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN shakeDismiss INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE wake_events (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "alarmId INTEGER, " +
                        "answeredAt INTEGER NOT NULL, " +
                        "snoozed INTEGER NOT NULL DEFAULT 0)"
                )
            }
        }

        fun get(context: Context): AlarmDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AlarmDatabase::class.java,
                    "alarm.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
            }
    }
}
