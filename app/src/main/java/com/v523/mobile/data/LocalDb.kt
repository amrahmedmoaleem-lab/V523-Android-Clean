package com.v523.mobile.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Local-only schema foundation. No customer data is bundled or imported. */
class LocalDb(context: Context) : SQLiteOpenHelper(context, "v523_mobile.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE users (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            username TEXT NOT NULL UNIQUE,
            display_name TEXT NOT NULL,
            password_hash TEXT NOT NULL,
            role TEXT NOT NULL CHECK(role IN ('admin','employee')),
            active INTEGER NOT NULL DEFAULT 1,
            allow_transactions INTEGER NOT NULL DEFAULT 1,
            allow_passports INTEGER NOT NULL DEFAULT 1
        )""".trimIndent())
        db.execSQL("""CREATE TABLE transactions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            source_number INTEGER,
            client_name TEXT NOT NULL,
            passport_no TEXT,
            request_type TEXT,
            received_date TEXT,
            office_date TEXT,
            embassy_date TEXT,
            agreed REAL NOT NULL DEFAULT 0,
            paid REAL NOT NULL DEFAULT 0,
            remaining REAL NOT NULL DEFAULT 0,
            remitted REAL NOT NULL DEFAULT 0,
            note TEXT,
            status TEXT,
            followup TEXT,
            agent TEXT,
            created_by_name TEXT,
            created_at TEXT DEFAULT CURRENT_TIMESTAMP,
            updated_at TEXT DEFAULT CURRENT_TIMESTAMP,
            sync_uid TEXT,
            sync_version INTEGER NOT NULL DEFAULT 1
        )""".trimIndent())
        db.execSQL("""CREATE TABLE passport_transactions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            source_number INTEGER,
            citizen TEXT NOT NULL,
            agent TEXT,
            trip_date TEXT,
            destination TEXT,
            card TEXT,
            passport TEXT,
            location TEXT,
            agreed REAL NOT NULL DEFAULT 0,
            received REAL NOT NULL DEFAULT 0,
            paid REAL NOT NULL DEFAULT 0,
            remaining REAL NOT NULL DEFAULT 0,
            office TEXT,
            delivered TEXT,
            status TEXT,
            notes TEXT,
            created_by_name TEXT,
            created_at TEXT DEFAULT CURRENT_TIMESTAMP,
            updated_at TEXT DEFAULT CURRENT_TIMESTAMP,
            sync_uid TEXT,
            sync_version INTEGER NOT NULL DEFAULT 1
        )""".trimIndent())
        db.execSQL("CREATE TABLE sync_outbox (id INTEGER PRIMARY KEY AUTOINCREMENT, system TEXT NOT NULL, record_id INTEGER NOT NULL, operation TEXT NOT NULL, payload TEXT NOT NULL, created_at TEXT DEFAULT CURRENT_TIMESTAMP, synced INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE app_settings (key TEXT PRIMARY KEY, value TEXT)")
        db.execSQL("CREATE TABLE sync_cursors(database_name TEXT PRIMARY KEY, seq INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE sync_meta(database_name TEXT PRIMARY KEY, initialized INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX idx_transactions_client ON transactions(client_name)")
        db.execSQL("CREATE INDEX idx_transactions_passport ON transactions(passport_no)")
        db.execSQL("CREATE INDEX idx_passport_citizen ON passport_transactions(citizen)")
        db.execSQL("CREATE UNIQUE INDEX idx_transactions_sync_uid ON transactions(sync_uid)")
        db.execSQL("CREATE UNIQUE INDEX idx_passport_sync_uid ON passport_transactions(sync_uid)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            listOf("transactions", "passport_transactions").forEach { table ->
                val columns = db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
                    buildList { while (cursor.moveToNext()) add(cursor.getString(1)) }
                }
                if ("sync_uid" !in columns) db.execSQL("ALTER TABLE $table ADD COLUMN sync_uid TEXT")
                if ("sync_version" !in columns) db.execSQL("ALTER TABLE $table ADD COLUMN sync_version INTEGER NOT NULL DEFAULT 1")
                db.execSQL("UPDATE $table SET sync_uid=lower(hex(randomblob(16))) WHERE sync_uid IS NULL OR sync_uid=''")
            }
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_transactions_sync_uid ON transactions(sync_uid)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_passport_sync_uid ON passport_transactions(sync_uid)")
            db.execSQL("CREATE TABLE IF NOT EXISTS sync_cursors(database_name TEXT PRIMARY KEY, seq INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE IF NOT EXISTS sync_meta(database_name TEXT PRIMARY KEY, initialized INTEGER NOT NULL DEFAULT 0)")
        }
    }
}
