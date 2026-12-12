package com.v523.mobile.sync

import android.content.ContentValues
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class LanSyncRepository(private val context: Context) {
    data class Result(val transactions: Int, val passports: Int, val accepted: Int, val conflicts: Int, val message: String)

    private fun db() = com.v523.mobile.data.LocalDb(context).writableDatabase
    private fun base(address: String) = address.trim().trimEnd('/').let {
        if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
    }

    private fun request(address: String, token: String, path: String, body: JSONObject? = null): JSONObject {
        val connection = (URL(base(address) + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body == null) "GET" else "POST"
            connectTimeout = 12_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = if (text.isBlank()) JSONObject() else JSONObject(text)
            if (code !in 200..299) throw IllegalStateException(json.optString("error", "خطأ HTTP $code"))
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun ensureUid(database: String, table: String) {
        val db = db()
        db.rawQuery("SELECT id FROM $table WHERE sync_uid IS NULL OR sync_uid='' ", null).use { cursor ->
            val ids = buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) }
            ids.forEach { id ->
                db.update(table, ContentValues().apply {
                    put("sync_uid", UUID.randomUUID().toString().replace("-", ""))
                }, "id=?", arrayOf(id.toString()))
            }
        }
    }

    private fun cursor(database: String): Long {
        val db = db()
        db.rawQuery("SELECT seq FROM sync_cursors WHERE database_name=?", arrayOf(database)).use {
            return if (it.moveToFirst()) it.getLong(0) else 0L
        }
    }

    private fun saveCursor(database: String, value: Long) {
        val db = db()
        val values = ContentValues().apply {
            put("database_name", database)
            put("seq", value)
        }
        db.insertWithOnConflict("sync_cursors", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun initialized(database: String): Boolean {
        val db = db()
        db.rawQuery("SELECT initialized FROM sync_meta WHERE database_name=?", arrayOf(database)).use {
            return it.moveToFirst() && it.getInt(0) == 1
        }
    }

    private fun markInitialized(database: String) {
        val db = db()
        val values = ContentValues().apply {
            put("database_name", database)
            put("initialized", 1)
        }
        db.insertWithOnConflict("sync_meta", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun synchronize(address: String, token: String, deviceId: String): Result {
        require(address.isNotBlank()) { "أدخل عنوان خدمة الكمبيوتر" }
        require(token.isNotBlank()) { "أدخل رمز الربط الذي يعرضه الكمبيوتر" }

        ensureUid("transactions", "transactions")
        ensureUid("passport", "passport_transactions")

        for (database in listOf("transactions", "passport")) {
            if (!initialized(database)) {
                val response = request(address, token, "/bootstrap")
                val rows = response.optJSONObject("databases")?.optJSONArray(database) ?: JSONArray()
                applySnapshot(database, rows)
                val cursors = response.optJSONObject("cursors")
                if (cursors != null) saveCursor(database, cursors.optLong(database, 0L))
                markInitialized(database)
            }
        }

        val txCursor = cursor("transactions")
        val ppCursor = cursor("passport")
        val pull = request(address, token,
            "/sync/pull?after_transactions=$txCursor&after_passport=$ppCursor&device_id=${java.net.URLEncoder.encode(deviceId, "UTF-8")}")
        val changes = pull.optJSONObject("changes")
        if (changes != null) {
            applyChanges("transactions", changes.optJSONArray("transactions") ?: JSONArray())
            applyChanges("passport", changes.optJSONArray("passport") ?: JSONArray())
        }
        val cursors = pull.optJSONObject("cursors")
        if (cursors != null) {
            saveCursor("transactions", cursors.optLong("transactions", txCursor))
            saveCursor("passport", cursors.optLong("passport", ppCursor))
        }

        val pushChanges = buildPushChanges()
        val push = request(address, token, "/sync/push", JSONObject()
            .put("device_id", deviceId)
            .put("changes", JSONArray(pushChanges)))
        val accepted = push.optInt("accepted", 0)
        val conflicts = push.optInt("conflicts", 0)
        val db = db()
        val txCount = db.rawQuery("SELECT COUNT(*) FROM transactions", null).use { it.moveToFirst(); it.getInt(0) }
        val ppCount = db.rawQuery("SELECT COUNT(*) FROM passport_transactions", null).use { it.moveToFirst(); it.getInt(0) }
        val message = "تمت مزامنة المزامنة المحلية. قُبل $accepted تغيّرًا، وتعطل $conflicts بسبب تعارض."
        return Result(txCount, ppCount, accepted, conflicts, message)
    }

    private fun applySnapshot(database: String, rows: JSONArray) {
        val db = db()
        db.beginTransaction()
        try {
            val table = if (database == "transactions") "transactions" else "passport_transactions"
            db.delete(table, null, null)
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                insertRow(db, table, row)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun applyChanges(database: String, changes: JSONArray) {
        val db = db()
        db.beginTransaction()
        try {
            for (i in 0 until changes.length()) {
                val change = changes.getJSONObject(i)
                val uid = change.optString("sync_uid")
                if (uid.isBlank()) continue
                val table = if (database == "transactions") "transactions" else "passport_transactions"
                if (change.optString("op") == "delete") {
                    db.delete(table, "sync_uid=?", arrayOf(uid))
                } else {
                    val payload = change.optJSONObject("payload")
                        ?: runCatching { JSONObject(change.optString("payload")) }.getOrNull()
                        ?: continue
                    insertRow(db, table, payload.put("sync_uid", uid).put("sync_version", payload.optInt("sync_version", 1)))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun insertRow(db: android.database.sqlite.SQLiteDatabase, table: String, row: JSONObject) {
        val uid = row.optString("sync_uid")
        if (uid.isBlank()) return
        val values = ContentValues()
        val columns = if (table == "transactions")
            listOf("source_number","client_name","passport_no","request_type","received_date","office_date","embassy_date","entry_date","agreed","paid","remaining","remitted","note","status","followup","agent","created_by_name","created_at","updated_at")
        else
            listOf("source_number","citizen","agent","trip_date","destination","card","passport","location","agreed","received","paid","remaining","office","delivered","status","notes","created_by_name","created_at","updated_at")
        columns.forEach { name ->
            if (row.has(name) && !row.isNull(name)) {
                val value = row.get(name)
                when (value) {
                    is Number -> values.put(name, value.toDouble())
                    else -> values.put(name, value.toString())
                }
            }
        }
        values.put("sync_uid", uid)
        values.put("sync_version", row.optInt("sync_version", 1))
        db.insertWithOnConflict(table, null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun buildPushChanges(): List<JSONObject> {
        val db = db()
        val output = ArrayList<JSONObject>()
        db.rawQuery("SELECT * FROM transactions", null).use { cursor ->
            val names = (0 until cursor.columnCount).associate { cursor.getColumnName(it) to it }
            while (cursor.moveToNext()) {
                val payload = rowToJson(cursor, names)
                val uid = payload.optString("sync_uid")
                if (uid.isBlank()) continue
                val event = JSONObject().put("event_id", UUID.randomUUID().toString())
                    .put("database", "transactions").put("table", "transactions")
                    .put("op", "upsert").put("sync_uid", uid)
                    .put("payload", payload)
                val version = payload.optInt("sync_version", 1)
                if (version > 0) event.put("base_version", version)
                output.add(event)
            }
        }
        db.rawQuery("SELECT * FROM passport_transactions", null).use { cursor ->
            val names = (0 until cursor.columnCount).associate { cursor.getColumnName(it) to it }
            while (cursor.moveToNext()) {
                val payload = rowToJson(cursor, names)
                val uid = payload.optString("sync_uid")
                if (uid.isBlank()) continue
                val event = JSONObject().put("event_id", UUID.randomUUID().toString())
                    .put("database", "passport").put("table", "transactions")
                    .put("op", "upsert").put("sync_uid", uid)
                    .put("payload", payload)
                val version = payload.optInt("sync_version", 1)
                if (version > 0) event.put("base_version", version)
                output.add(event)
            }
        }
        return output
    }

    private fun rowToJson(cursor: android.database.Cursor, names: Map<String, Int>): JSONObject {
        val json = JSONObject()
        names.forEach { (name, index) ->
            if (cursor.isNull(index)) json.put(name, JSONObject.NULL)
            else when (cursor.getType(index)) {
                android.database.Cursor.FIELD_TYPE_INTEGER -> json.put(name, cursor.getLong(index))
                android.database.Cursor.FIELD_TYPE_FLOAT -> json.put(name, cursor.getDouble(index))
                else -> json.put(name, cursor.getString(index))
            }
        }
        return json
    }
}
