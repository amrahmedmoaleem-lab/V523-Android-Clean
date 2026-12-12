package com.v523.mobile.sync

import com.v523.mobile.data.RecordRepository
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Safe file-exchange envelope for the MTP workflow.
 * It deliberately excludes users, password hashes, app settings and device-private files.
 * Import validates and exposes the envelope for explicit database application.
 */
object MtpSyncBundle {
    private const val FORMAT = "V523_MTP_SYNC"
    private const val VERSION = 1

    data class Preview(val transactionCount: Int, val passportCount: Int, val createdAt: String)

    fun exportJson(records: RecordRepository): String {
        val data = JSONObject()
        val tx = JSONArray()
        records.transactions("").forEach { r ->
            tx.put(JSONObject().apply {
                put("id", r.id); put("client_name", r.name); put("passport_no", r.passport)
                put("agent", r.agent); put("received_date", r.receivedDate); put("office_date", r.officeDate)
                put("embassy_date", r.embassyDate); put("agreed", r.agreed); put("paid", r.paid)
                put("remaining", r.remaining)
                put("sync_uid", r.syncUid)
                put("sync_version", r.syncVersion)
            })
        }
        val pp = JSONArray()
        records.passports("").forEach { r ->
            pp.put(JSONObject().apply {
                put("id", r.id); put("citizen", r.citizen); put("agent", r.agent); put("trip_date", r.tripDate)
                put("destination", r.destination); put("card", r.card); put("passport", r.passport)
                put("location", r.location); put("office", r.office); put("delivered", r.delivered)
                put("status", r.status); put("notes", r.notes); put("agreed", r.agreed)
                put("received", r.received); put("remaining", r.remaining)
                put("sync_uid", r.syncUid)
                put("sync_version", r.syncVersion)
            })
        }
        data.put("transactions", tx)
        data.put("passport_transactions", pp)
        val dataText = data.toString()
        val createdAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
        return JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("created_at", createdAt)
            put("data", dataText)
            put("sha256", sha256(dataText))
        }.toString(2)
    }

    fun validate(json: String): Preview {
        require(json.toByteArray(Charsets.UTF_8).size <= 20 * 1024 * 1024) { "حجم الحزمة أكبر من الحد المسموح" }
        val envelope = JSONObject(json)
        require(envelope.optString("format") == FORMAT) { "نوع الملف ليس حزمة مزامنة V5.2.3" }
        require(envelope.optInt("version", -1) == VERSION) { "إصدار الحزمة غير مدعوم" }
        val dataText = envelope.getString("data")
        require(envelope.getString("sha256").equals(sha256(dataText), ignoreCase = true)) { "فشل التحقق من سلامة الحزمة؛ لم يتم قبولها" }
        val data = JSONObject(dataText)
        val tx = data.getJSONArray("transactions")
        val pp = data.getJSONArray("passport_transactions")
        require(tx.length() <= 100_000 && pp.length() <= 100_000) { "عدد السجلات يتجاوز الحد المسموح" }
        // Validate required fields without importing or executing any payload content.
        for (i in 0 until tx.length()) {
            val row = tx.getJSONObject(i)
            require(row.has("sync_uid") && row.has("client_name") && row.has("agreed") && row.has("paid"))
        }
        for (i in 0 until pp.length()) {
            val row = pp.getJSONObject(i)
            require(row.has("sync_uid") && row.has("citizen") && row.has("agreed") && row.has("received"))
        }
        return Preview(tx.length(), pp.length(), envelope.optString("created_at"))
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
