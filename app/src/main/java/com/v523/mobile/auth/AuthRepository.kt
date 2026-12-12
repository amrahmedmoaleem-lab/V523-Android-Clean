package com.v523.mobile.auth

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import com.v523.mobile.data.LocalDb
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class AppUser(
    val id: Long,
    val username: String,
    val displayName: String,
    val role: String,
    val allowTransactions: Boolean,
    val allowPassports: Boolean
)

/** Local authentication. Passwords are stored as PBKDF2-HMAC-SHA256 hashes, never plaintext. */
class AuthRepository(context: Context) {
    private val helper = LocalDb(context)
    private val random = SecureRandom()
    private val iterations = 150_000

    fun hasUsers(): Boolean = helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM users", null).use {
        it.moveToFirst(); it.getInt(0) > 0
    }

    fun createFirstAdmin(username: String, displayName: String, password: CharArray): Boolean {
        val db = helper.writableDatabase
        db.beginTransaction()
        return try {
            val count = db.rawQuery("SELECT COUNT(*) FROM users", null).use { it.moveToFirst(); it.getInt(0) }
            if (count != 0 || username.isBlank() || displayName.isBlank() || password.size < 8) return false
            insertUser(db, username.trim(), displayName.trim(), password, "admin", true, true)
            db.setTransactionSuccessful(); true
        } finally { db.endTransaction(); password.fill('\u0000') }
    }

    fun login(username: String, password: CharArray): AppUser? {
        try {
            val db = helper.readableDatabase
            db.rawQuery("SELECT id, username, display_name, password_hash, role, active, allow_transactions, allow_passports FROM users WHERE username=? COLLATE NOCASE LIMIT 1", arrayOf(username.trim())).use { c ->
                if (!c.moveToFirst() || c.getInt(5) != 1) return null
                val parts = c.getString(3).split(":")
                if (parts.size != 3) return null
                val salt = Base64.decode(parts[1], Base64.NO_WRAP)
                val expected = Base64.decode(parts[2], Base64.NO_WRAP)
                val actual = derive(password, salt, parts[0].toInt())
                if (!constantTimeEquals(expected, actual)) return null
                return AppUser(c.getLong(0), c.getString(1), c.getString(2), c.getString(4), c.getInt(6) == 1, c.getInt(7) == 1)
            }
        } finally { password.fill('\u0000') }
    }

    fun createEmployee(username: String, displayName: String, password: CharArray, transactions: Boolean, passports: Boolean): Boolean {
        val db = helper.writableDatabase
        return try {
            if (username.isBlank() || displayName.isBlank() || password.size < 8) return false
            insertUser(db, username.trim(), displayName.trim(), password, "employee", transactions, passports)
        } catch (_: Exception) { false } finally { password.fill('\u0000') }
    }

    fun listUsers(): List<AppUser> {
        val out = mutableListOf<AppUser>()
        helper.readableDatabase.rawQuery("SELECT id,username,display_name,role,allow_transactions,allow_passports FROM users ORDER BY id", null).use { c ->
            while (c.moveToNext()) out += AppUser(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4)==1, c.getInt(5)==1)
        }
        return out
    }

    private fun insertUser(db: SQLiteDatabase, username: String, displayName: String, password: CharArray, role: String, transactions: Boolean, passports: Boolean): Boolean {
        val salt = ByteArray(16).also(random::nextBytes)
        val hash = derive(password, salt, iterations)
        val encoded = "$iterations:${Base64.encodeToString(salt, Base64.NO_WRAP)}:${Base64.encodeToString(hash, Base64.NO_WRAP)}"
        val values = ContentValues().apply {
            put("username", username); put("display_name", displayName); put("password_hash", encoded)
            put("role", role); put("active", 1); put("allow_transactions", if (transactions) 1 else 0); put("allow_passports", if (passports) 1 else 0)
        }
        return db.insertOrThrow("users", null, values) > 0
    }

    private fun derive(password: CharArray, salt: ByteArray, rounds: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, rounds, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
        return diff == 0
    }
}
