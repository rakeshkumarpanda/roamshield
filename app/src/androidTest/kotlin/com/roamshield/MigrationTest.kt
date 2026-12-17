package com.roamshield

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roamshield.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Version 0.1.0 shipped database version 1. Updating the app must keep rules and history. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @Test fun version1To2KeepsData() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        ctx.deleteDatabase(name)
        SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name), null).use { db ->
            V1_SCHEMA.forEach { db.execSQL(it) }
            db.execSQL("INSERT INTO rules (name, type, value, action, activeIn, windowStart, windowEnd, enabled, createdAt) VALUES ('Promo', 'PREFIX', '+91140', 'REJECT', 'ALWAYS', NULL, NULL, 1, 1)")
            db.execSQL("INSERT INTO screened_calls (number, series, time, verdict, source, reason, ruleId, aiScore, aiReasons, roaming) VALUES ('+911401234567', '+9114012', 5, 'REJECT', 'SERIES_RULE', 'Promo', 1, NULL, '', 0)")
            db.version = 1
        }

        val room = AppDatabase.create(ctx, name)
        try {
            assertEquals(1, room.rules().getAll().size)
            val call = room.calls().recent(10).single()
            assertEquals("+911401234567", call.number)
            assertNull(call.callerName)
            assertEquals(0, room.community().getAll().size)
        } finally {
            room.close()
            ctx.deleteDatabase(name)
        }
    }

    companion object {
        /** Exactly what Room created for database version 1 (RoamShield 0.1.0). */
        val V1_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `value` TEXT NOT NULL, `action` TEXT NOT NULL, `activeIn` TEXT NOT NULL, `windowStart` INTEGER, `windowEnd` INTEGER, `enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `screened_calls` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `number` TEXT NOT NULL, `series` TEXT NOT NULL, `time` INTEGER NOT NULL, `verdict` TEXT NOT NULL, `source` TEXT NOT NULL, `reason` TEXT NOT NULL, `ruleId` INTEGER, `aiScore` REAL, `aiReasons` TEXT NOT NULL, `roaming` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_screened_calls_number_time` ON `screened_calls` (`number`, `time`)",
            "CREATE INDEX IF NOT EXISTS `index_screened_calls_series_time` ON `screened_calls` (`series`, `time`)",
            "CREATE INDEX IF NOT EXISTS `index_screened_calls_time` ON `screened_calls` (`time`)",
            "CREATE TABLE IF NOT EXISTS `feedback` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `callId` INTEGER, `number` TEXT NOT NULL, `series` TEXT NOT NULL, `label` TEXT NOT NULL, `time` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_feedback_number` ON `feedback` (`number`)",
            "CREATE INDEX IF NOT EXISTS `index_feedback_series` ON `feedback` (`series`)",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'v1-test')",
        )
    }
}
