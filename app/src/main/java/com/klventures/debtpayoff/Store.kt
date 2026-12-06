package com.klventures.debtpayoff

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

object DebtJson {
    fun encode(debts: List<Debt>): String {
        val arr = JSONArray()
        for (d in debts) {
            val events = JSONArray()
            for (e in d.events) {
                events.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("type", e.type.name)
                        .put("date", e.date.toString())
                        .put("amount", e.amount)
                        .put("note", e.note)
                        .put("extra", e.extra)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("name", d.name)
                    .put("startBalance", d.startBalance)
                    .put("startDate", d.startDate.toString())
                    .put("apr", d.apr)
                    .put("usualPayment", d.usualPayment)
                    .put("events", events)
            )
        }
        return arr.toString()
    }

    fun decode(s: String): List<Debt> {
        val arr = JSONArray(s)
        val out = ArrayList<Debt>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ea = o.optJSONArray("events") ?: JSONArray()
            val events = ArrayList<DebtEvent>()
            for (j in 0 until ea.length()) {
                val e = ea.getJSONObject(j)
                events.add(
                    DebtEvent(
                        id = e.getString("id"),
                        type = EventType.valueOf(e.getString("type")),
                        date = LocalDate.parse(e.getString("date")),
                        amount = e.getDouble("amount"),
                        note = e.optString("note", ""),
                        extra = e.optBoolean("extra", false),
                    )
                )
            }
            out.add(
                Debt(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    startBalance = o.getDouble("startBalance"),
                    startDate = LocalDate.parse(o.getString("startDate")),
                    apr = o.getDouble("apr"),
                    usualPayment = o.getDouble("usualPayment"),
                    events = events,
                )
            )
        }
        return out
    }
}

fun newId(): String = UUID.randomUUID().toString()

/**
 * App data. Debts that are deleted go to [trash] (recoverable) instead of vanishing.
 */
class AppState(private val prefs: SharedPreferences) {
    var debts by mutableStateOf(load("debts"))
        private set
    var trash by mutableStateOf(load("trash"))
        private set

    private fun load(key: String): List<Debt> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            DebtJson.decode(raw)
        } catch (e: Exception) {
            // Never throw away data we couldn't read: keep a copy and start clean.
            prefs.edit().putString("${key}_unreadable_backup", raw).apply()
            emptyList()
        }
    }

    private fun persist() {
        prefs.edit()
            .putString("debts", DebtJson.encode(debts))
            .putString("trash", DebtJson.encode(trash))
            .apply()
    }

    fun upsert(d: Debt) {
        debts = if (debts.any { it.id == d.id }) debts.map { if (it.id == d.id) d else it } else debts + d
        persist()
    }

    fun moveToTrash(id: String) {
        val d = debts.firstOrNull { it.id == id } ?: return
        debts = debts.filter { it.id != id }
        trash = trash + d
        persist()
    }

    fun restore(id: String) {
        val d = trash.firstOrNull { it.id == id } ?: return
        trash = trash.filter { it.id != id }
        debts = debts + d
        persist()
    }

    fun deleteForever(id: String) {
        trash = trash.filter { it.id != id }
        persist()
    }

    fun addEvent(debtId: String, e: DebtEvent) {
        val d = debts.firstOrNull { it.id == debtId } ?: return
        upsert(d.copy(events = d.events + e))
    }

    fun removeEvent(debtId: String, eventId: String) {
        val d = debts.firstOrNull { it.id == debtId } ?: return
        upsert(d.copy(events = d.events.filter { it.id != eventId }))
    }
}
