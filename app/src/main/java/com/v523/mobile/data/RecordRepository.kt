package com.v523.mobile.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor

 data class TxRecord(
    val id: Long, val name: String, val passport: String, val agent: String,
    val receivedDate: String, val officeDate: String, val embassyDate: String,
    val agreed: Double, val paid: Double, val remaining: Double
)
 data class PassportRecord(
    val id: Long, val citizen: String, val agent: String, val tripDate: String,
    val destination: String, val card: String, val passport: String, val location: String,
    val office: String, val delivered: String, val status: String, val notes: String,
    val agreed: Double, val received: Double, val remaining: Double
)

data class DashboardSummary(
    val transactionCount: Int, val transactionAgreed: Double, val transactionPaid: Double, val transactionRemaining: Double,
    val passportCount: Int, val passportAgreed: Double, val passportReceived: Double, val passportRemaining: Double
)

class RecordRepository(context: Context) {
    private val helper = LocalDb(context)
    fun addTransaction(name: String, passport: String, agent: String, receivedDate: String, officeDate: String, embassyDate: String, agreed: Double, paid: Double): Long {
        val remaining = agreed - paid
        require(name.isNotBlank() && agreed >= 0 && paid >= 0 && paid <= agreed)
        val v = ContentValues().apply { put("client_name", name.trim()); put("passport_no", passport.trim()); put("agent", agent.trim()); put("received_date", receivedDate.trim()); put("office_date", officeDate.trim()); put("embassy_date", embassyDate.trim()); put("agreed", agreed); put("paid", paid); put("remaining", remaining) }
        return helper.writableDatabase.insertOrThrow("transactions", null, v)
    }
    fun addPassport(citizen: String, agent: String, tripDate: String, destination: String, card: String, passport: String, location: String, office: String, delivered: String, status: String, notes: String, agreed: Double, received: Double): Long {
        val remaining = agreed - received
        require(citizen.isNotBlank() && agreed >= 0 && received >= 0 && received <= agreed)
        val v = ContentValues().apply { put("citizen", citizen.trim()); put("agent", agent.trim()); put("trip_date", tripDate.trim()); put("destination", destination.trim()); put("card", card.trim()); put("passport", passport.trim()); put("location", location.trim()); put("office", office.trim()); put("delivered", delivered.trim()); put("status", status.trim()); put("notes", notes.trim()); put("agreed", agreed); put("received", received); put("remaining", remaining) }
        return helper.writableDatabase.insertOrThrow("passport_transactions", null, v)
    }
    fun addTransactionPayment(id: Long, amount: Double) {
        require(amount > 0)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.rawQuery("SELECT paid, agreed FROM transactions WHERE id=?", arrayOf(id.toString())).use { c ->
                check(c.moveToFirst())
                val paid = c.getDouble(0) + amount; val agreed = c.getDouble(1)
                check(paid <= agreed) { "الدفعة تتجاوز المبلغ المتفق عليه" }
                db.update("transactions", ContentValues().apply { put("paid", paid); put("remaining", agreed-paid) }, "id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun addPassportPayment(id: Long, amount: Double) {
        require(amount > 0)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.rawQuery("SELECT received, agreed FROM passport_transactions WHERE id=?", arrayOf(id.toString())).use { c ->
                check(c.moveToFirst())
                val received = c.getDouble(0) + amount; val agreed = c.getDouble(1)
                check(received <= agreed) { "المبلغ يتجاوز المتفق عليه" }
                db.update("passport_transactions", ContentValues().apply { put("received", received); put("remaining", agreed-received) }, "id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun dashboardSummary(): DashboardSummary {
        fun totals(table: String, paidColumn: String): Triple<Int, Double, Double> {
            return helper.readableDatabase.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(agreed),0), COALESCE(SUM($paidColumn),0) FROM $table", null
            ).use { c ->
                c.moveToFirst()
                Triple(c.getInt(0), c.getDouble(1), c.getDouble(2))
            }
        }
        val tx = totals("transactions", "paid")
        val pp = totals("passport_transactions", "received")
        return DashboardSummary(tx.first, tx.second, tx.third, tx.second - tx.third, pp.first, pp.second, pp.third, pp.second - pp.third)
    }

    fun agentNames(): List<String> = helper.readableDatabase.rawQuery(
        "SELECT agent FROM transactions WHERE agent IS NOT NULL AND TRIM(agent)<>'' UNION SELECT agent FROM passport_transactions WHERE agent IS NOT NULL AND TRIM(agent)<>'' ORDER BY agent", null
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    fun transactions(query: String): List<TxRecord> = helper.readableDatabase.rawQuery(
        "SELECT id,client_name,COALESCE(passport_no,''),COALESCE(agent,''),COALESCE(received_date,''),COALESCE(office_date,''),COALESCE(embassy_date,''),agreed,paid,remaining FROM transactions WHERE client_name LIKE ? OR passport_no LIKE ? OR agent LIKE ? ORDER BY id DESC",
        arrayOf("%$query%", "%$query%", "%$query%")
    ).use { c -> buildList { while(c.moveToNext()) add(TxRecord(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getDouble(7),c.getDouble(8),c.getDouble(9))) } }
    /** Search agent records by agent name or office-entry date. */
    fun agentTransactions(query: String): List<TxRecord> = helper.readableDatabase.rawQuery(
        "SELECT id,client_name,COALESCE(passport_no,''),COALESCE(agent,''),COALESCE(received_date,''),COALESCE(office_date,''),COALESCE(embassy_date,''),agreed,paid,remaining FROM transactions WHERE agent LIKE ? OR office_date LIKE ? ORDER BY office_date DESC, id DESC",
        arrayOf("%$query%", "%$query%")
    ).use { c -> buildList { while (c.moveToNext()) add(TxRecord(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5), c.getString(6), c.getDouble(7), c.getDouble(8), c.getDouble(9))) } }

    fun agentTransactionSummary(query: String): Triple<Int, Double, Double> = helper.readableDatabase.rawQuery(
        "SELECT COUNT(*), COALESCE(SUM(agreed),0), COALESCE(SUM(paid),0) FROM transactions WHERE agent LIKE ? OR office_date LIKE ?",
        arrayOf("%$query%", "%$query%")
    ).use { c -> c.moveToFirst(); Triple(c.getInt(0), c.getDouble(1), c.getDouble(2)) }

    fun passports(query: String): List<PassportRecord> = helper.readableDatabase.rawQuery(
        "SELECT id,citizen,COALESCE(agent,''),COALESCE(trip_date,''),COALESCE(destination,''),COALESCE(card,''),COALESCE(passport,''),COALESCE(location,''),COALESCE(office,''),COALESCE(delivered,''),COALESCE(status,''),COALESCE(notes,''),agreed,received,remaining FROM passport_transactions WHERE citizen LIKE ? OR agent LIKE ? OR destination LIKE ? OR passport LIKE ? OR card LIKE ? OR location LIKE ? OR status LIKE ? ORDER BY id DESC",
        Array(7) { "%$query%" }
    ).use { c -> buildList { while(c.moveToNext()) add(PassportRecord(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),c.getString(8),c.getString(9),c.getString(10),c.getString(11),c.getDouble(12),c.getDouble(13),c.getDouble(14))) } }
}
