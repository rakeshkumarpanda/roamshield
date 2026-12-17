package com.roamshield.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [RuleEntity::class, ScreenedCallEntity::class, FeedbackEntity::class, CommunityEntryEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun rules(): RuleDao
    abstract fun calls(): CallDao
    abstract fun feedback(): FeedbackDao
    abstract fun community(): CommunityDao

    companion object {
        /** Version 2 adds the caller name from the network and the downloaded spam list. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE screened_calls ADD COLUMN callerName TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `community_entries` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `value` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, `label` TEXT NOT NULL)",
                )
            }
        }

        fun create(context: Context, name: String = "roamshield.db"): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2)
                .build()

        fun inMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }
}
