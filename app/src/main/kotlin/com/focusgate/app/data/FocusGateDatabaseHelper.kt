package com.focusgate.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.focusgate.app.domain.AppGateState
import com.focusgate.app.domain.BlockedAttemptRecord
import com.focusgate.app.domain.ManagedApp
import com.focusgate.app.domain.SavedImpulseRecord
import com.focusgate.app.domain.SessionEndReason
import com.focusgate.app.domain.UsageSessionRecord

class FocusGateDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE managed_apps (
                package_name TEXT PRIMARY KEY,
                app_name TEXT NOT NULL,
                is_enabled INTEGER NOT NULL DEFAULT 1,
                max_session_minutes INTEGER NOT NULL DEFAULT 15,
                cooldown_minutes INTEGER NOT NULL DEFAULT 60,
                group_id TEXT,
                state TEXT NOT NULL DEFAULT 'IDLE',
                active_purpose TEXT,
                active_duration_minutes INTEGER NOT NULL DEFAULT 0,
                session_start_wall_ms INTEGER NOT NULL DEFAULT 0,
                session_end_wall_ms INTEGER NOT NULL DEFAULT 0,
                session_end_elapsed_ms INTEGER NOT NULL DEFAULT 0,
                cooldown_start_wall_ms INTEGER NOT NULL DEFAULT 0,
                cooldown_end_wall_ms INTEGER NOT NULL DEFAULT 0,
                cooldown_end_elapsed_ms INTEGER NOT NULL DEFAULT 0,
                anchor_boot_count INTEGER NOT NULL DEFAULT 0,
                warning_shown_session_start_ms INTEGER NOT NULL DEFAULT 0,
                created_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE usage_sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                purpose TEXT NOT NULL,
                requested_minutes INTEGER NOT NULL,
                actual_duration_seconds INTEGER NOT NULL,
                start_wall_ms INTEGER NOT NULL,
                end_wall_ms INTEGER NOT NULL,
                end_reason TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_sessions_start ON usage_sessions(start_wall_ms DESC)")
        db.execSQL("CREATE INDEX idx_sessions_pkg ON usage_sessions(package_name)")

        db.execSQL(
            """
            CREATE TABLE blocked_attempts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                timestamp_wall_ms INTEGER NOT NULL,
                remaining_cooldown_ms INTEGER NOT NULL,
                last_purpose TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_blocked_ts ON blocked_attempts(timestamp_wall_ms DESC)")
        db.execSQL("CREATE INDEX idx_blocked_pkg ON blocked_attempts(package_name)")

        createSavedImpulsesTable(db)

        db.execSQL(
            """
            CREATE TABLE app_meta (
                meta_key TEXT PRIMARY KEY,
                meta_value TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createSavedImpulsesTable(db)
        }
    }

    private fun createSavedImpulsesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS saved_impulses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                timestamp_wall_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_saved_ts ON saved_impulses(timestamp_wall_ms DESC)")
    }

    fun getAllManagedApps(): List<ManagedApp> {
        val list = mutableListOf<ManagedApp>()
        readableDatabase.query(
            "managed_apps",
            null,
            null,
            null,
            null,
            null,
            "created_at_ms DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.toManagedApp())
            }
        }
        return list
    }

    fun getManagedApp(packageName: String): ManagedApp? {
        readableDatabase.query(
            "managed_apps",
            null,
            "package_name = ?",
            arrayOf(packageName),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toManagedApp() else null
        }
    }

    fun upsertManagedApp(app: ManagedApp) {
        writableDatabase.insertWithOnConflict(
            "managed_apps",
            null,
            app.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteManagedApp(packageName: String) {
        writableDatabase.delete("managed_apps", "package_name = ?", arrayOf(packageName))
    }

    fun insertUsageSession(record: UsageSessionRecord): Long {
        val cv = ContentValues().apply {
            put("package_name", record.packageName)
            put("app_name", record.appName)
            put("purpose", record.purpose)
            put("requested_minutes", record.requestedMinutes)
            put("actual_duration_seconds", record.actualDurationSeconds)
            put("start_wall_ms", record.startWallMs)
            put("end_wall_ms", record.endWallMs)
            put("end_reason", record.endReason.name)
        }
        return writableDatabase.insert("usage_sessions", null, cv)
    }

    fun insertBlockedAttempt(record: BlockedAttemptRecord): Long {
        val cv = ContentValues().apply {
            put("package_name", record.packageName)
            put("app_name", record.appName)
            put("timestamp_wall_ms", record.timestampWallMs)
            put("remaining_cooldown_ms", record.remainingCooldownMs)
            put("last_purpose", record.lastPurpose)
        }
        return writableDatabase.insert("blocked_attempts", null, cv)
    }

    fun insertSavedImpulse(record: SavedImpulseRecord): Long {
        val cv = ContentValues().apply {
            put("package_name", record.packageName)
            put("app_name", record.appName)
            put("timestamp_wall_ms", record.timestampWallMs)
        }
        return writableDatabase.insert("saved_impulses", null, cv)
    }

    fun querySessionsSince(sinceWallMs: Long?): List<UsageSessionRecord> {
        val list = mutableListOf<UsageSessionRecord>()
        val selection = if (sinceWallMs != null) "start_wall_ms >= ?" else null
        val args = if (sinceWallMs != null) arrayOf(sinceWallMs.toString()) else null
        readableDatabase.query(
            "usage_sessions",
            null,
            selection,
            args,
            null,
            null,
            "start_wall_ms DESC"
        ).use { c ->
            while (c.moveToNext()) {
                val reason = runCatching {
                    SessionEndReason.valueOf(c.getString(c.getColumnIndexOrThrow("end_reason")))
                }.getOrDefault(SessionEndReason.TIME_UP)
                list.add(
                    UsageSessionRecord(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        packageName = c.getString(c.getColumnIndexOrThrow("package_name")),
                        appName = c.getString(c.getColumnIndexOrThrow("app_name")),
                        purpose = c.getString(c.getColumnIndexOrThrow("purpose")),
                        requestedMinutes = c.getInt(c.getColumnIndexOrThrow("requested_minutes")),
                        actualDurationSeconds = c.getLong(c.getColumnIndexOrThrow("actual_duration_seconds")),
                        startWallMs = c.getLong(c.getColumnIndexOrThrow("start_wall_ms")),
                        endWallMs = c.getLong(c.getColumnIndexOrThrow("end_wall_ms")),
                        endReason = reason
                    )
                )
            }
        }
        return list
    }

    fun queryBlockedAttemptsSince(sinceWallMs: Long?): List<BlockedAttemptRecord> {
        val list = mutableListOf<BlockedAttemptRecord>()
        val selection = if (sinceWallMs != null) "timestamp_wall_ms >= ?" else null
        val args = if (sinceWallMs != null) arrayOf(sinceWallMs.toString()) else null
        readableDatabase.query(
            "blocked_attempts",
            null,
            selection,
            args,
            null,
            null,
            "timestamp_wall_ms DESC"
        ).use { c ->
            while (c.moveToNext()) {
                val lpIdx = c.getColumnIndexOrThrow("last_purpose")
                list.add(
                    BlockedAttemptRecord(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        packageName = c.getString(c.getColumnIndexOrThrow("package_name")),
                        appName = c.getString(c.getColumnIndexOrThrow("app_name")),
                        timestampWallMs = c.getLong(c.getColumnIndexOrThrow("timestamp_wall_ms")),
                        remainingCooldownMs = c.getLong(c.getColumnIndexOrThrow("remaining_cooldown_ms")),
                        lastPurpose = if (c.isNull(lpIdx)) null else c.getString(lpIdx)
                    )
                )
            }
        }
        return list
    }

    fun querySavedImpulsesSince(sinceWallMs: Long?): List<SavedImpulseRecord> {
        val list = mutableListOf<SavedImpulseRecord>()
        val selection = if (sinceWallMs != null) "timestamp_wall_ms >= ?" else null
        val args = if (sinceWallMs != null) arrayOf(sinceWallMs.toString()) else null
        readableDatabase.query(
            "saved_impulses",
            null,
            selection,
            args,
            null,
            null,
            "timestamp_wall_ms DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    SavedImpulseRecord(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        packageName = c.getString(c.getColumnIndexOrThrow("package_name")),
                        appName = c.getString(c.getColumnIndexOrThrow("app_name")),
                        timestampWallMs = c.getLong(c.getColumnIndexOrThrow("timestamp_wall_ms"))
                    )
                )
            }
        }
        return list
    }

    fun getMeta(key: String): String? {
        readableDatabase.query(
            "app_meta",
            arrayOf("meta_value"),
            "meta_key = ?",
            arrayOf(key),
            null,
            null,
            null
        ).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    fun setMeta(key: String, value: String) {
        val cv = ContentValues().apply {
            put("meta_key", key)
            put("meta_value", value)
        }
        writableDatabase.insertWithOnConflict("app_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun ManagedApp.toContentValues() = ContentValues().apply {
        put("package_name", packageName)
        put("app_name", appName)
        put("is_enabled", if (isEnabled) 1 else 0)
        put("max_session_minutes", maxSessionMinutes)
        put("cooldown_minutes", cooldownMinutes)
        put("group_id", groupId)
        put("state", state.name)
        put("active_purpose", activePurpose)
        put("active_duration_minutes", activeDurationMinutes)
        put("session_start_wall_ms", sessionStartWallMs)
        put("session_end_wall_ms", sessionEndWallMs)
        put("session_end_elapsed_ms", sessionEndElapsedMs)
        put("cooldown_start_wall_ms", cooldownStartWallMs)
        put("cooldown_end_wall_ms", cooldownEndWallMs)
        put("cooldown_end_elapsed_ms", cooldownEndElapsedMs)
        put("anchor_boot_count", anchorBootCount)
        put("warning_shown_session_start_ms", warningShownForSessionStartMs)
        put("created_at_ms", createdAtMs)
    }

    private fun Cursor.toManagedApp(): ManagedApp {
        val stateStr = getString(getColumnIndexOrThrow("state"))
        val state = runCatching { AppGateState.valueOf(stateStr) }.getOrDefault(AppGateState.IDLE)
        val groupIdx = getColumnIndexOrThrow("group_id")
        val purposeIdx = getColumnIndexOrThrow("active_purpose")
        return ManagedApp(
            packageName = getString(getColumnIndexOrThrow("package_name")),
            appName = getString(getColumnIndexOrThrow("app_name")),
            isEnabled = getInt(getColumnIndexOrThrow("is_enabled")) == 1,
            maxSessionMinutes = getInt(getColumnIndexOrThrow("max_session_minutes")),
            cooldownMinutes = getInt(getColumnIndexOrThrow("cooldown_minutes")),
            groupId = if (isNull(groupIdx)) null else getString(groupIdx),
            state = state,
            activePurpose = if (isNull(purposeIdx)) null else getString(purposeIdx),
            activeDurationMinutes = getInt(getColumnIndexOrThrow("active_duration_minutes")),
            sessionStartWallMs = getLong(getColumnIndexOrThrow("session_start_wall_ms")),
            sessionEndWallMs = getLong(getColumnIndexOrThrow("session_end_wall_ms")),
            sessionEndElapsedMs = getLong(getColumnIndexOrThrow("session_end_elapsed_ms")),
            cooldownStartWallMs = getLong(getColumnIndexOrThrow("cooldown_start_wall_ms")),
            cooldownEndWallMs = getLong(getColumnIndexOrThrow("cooldown_end_wall_ms")),
            cooldownEndElapsedMs = getLong(getColumnIndexOrThrow("cooldown_end_elapsed_ms")),
            anchorBootCount = getInt(getColumnIndexOrThrow("anchor_boot_count")),
            warningShownForSessionStartMs = getLong(getColumnIndexOrThrow("warning_shown_session_start_ms")),
            createdAtMs = getLong(getColumnIndexOrThrow("created_at_ms"))
        )
    }

    companion object {
        private const val DB_NAME = "focus_gate.db"
        private const val DB_VERSION = 2
    }
}
