package com.v523.mobile.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Local-only schema foundation. No customer data is bundled or imported. */
class LocalDb(context: Context) : SQLiteOpenHelper(context, "v523_mobile.db", null, 1) {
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
            updated_at TEXT DEFAULT CURRENT_TIMESTAMP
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
            updated_at TEXT DEFAULT CURRENT_TIMESTAMP
        )""".trimIndent())
        db.execSQL("CREATE TABLE sync_outbox (id INTEGER PRIMARY KEY AUTOINCREMENT, system TEXT NOT NULL, record_id INTEGER NOT NULL, operation TEXT NOT NULL, payload TEXT NOT NULL, created_at TEXT DEFAULT CURRENT_TIMESTAMP, synced INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE app_settings (key TEXT PRIMARY KEY, value TEXT)")
        db.execSQL("CREATE INDEX idx_transactions_client ON transactions(client_name)")
        db.execSQL("CREATE INDEX idx_transactions_passport ON transactions(passport_no)")
        db.execSQL("CREATE INDEX idx_passport_citizen ON passport_transactions(citizen)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { }
}
