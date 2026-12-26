package com.example.data.local

import android.content.Context
import com.example.domain.payment.PaymentCheckRecord
import com.example.domain.payment.PaymentProvider
import com.example.domain.payment.PaymentVerdict
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val STORE_FILE_NAME = "payment_checks.json"
private const val MAX_HISTORY_ENTRIES = 200

/**
 * Lightweight JSON-file store for payment receipt check history (no Room migration needed).
 * Stores only provider, transaction number, verdict, amount, and timestamp — never images or names.
 */
class PaymentCheckStore(private val storageFile: File) {

    constructor(context: Context) : this(File(context.filesDir, STORE_FILE_NAME))

    private val lock = Any()

    /**
     * Loads saved receipt check records from newest to oldest.
     */
    fun load(): List<PaymentCheckRecord> = synchronized(lock) {
        if (!storageFile.exists()) return emptyList()
        return try {
            val raw = storageFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    parseRecord(obj)?.let(::add)
                }
            }.sortedByDescending { it.timestampMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Appends a new record and keeps only the newest 200 entries on disk.
     */
    fun add(record: PaymentCheckRecord) = synchronized(lock) {
        val updated = (listOf(record) + load())
            .sortedByDescending { it.timestampMillis }
            .take(MAX_HISTORY_ENTRIES)
        saveInternal(updated)
    }

    /**
     * Finds the most recent prior check for the same provider and transaction number.
     */
    fun findPrevious(provider: PaymentProvider, number: String): PaymentCheckRecord? {
        val normalized = number.trim().uppercase()
        if (normalized.isEmpty()) return null
        return load().firstOrNull {
            it.provider == provider && it.transactionNumber.trim().uppercase() == normalized
        }
    }

    /**
     * Deletes all saved payment receipt check history entries.
     */
    fun clear() = synchronized(lock) {
        try {
            if (storageFile.exists()) {
                storageFile.delete()
            }
        } catch (_: Exception) {
            // Ignore file deletion failures silently.
        }
    }

    /**
     * Serializes and writes the given records into the JSON storage file.
     */
    private fun saveInternal(records: List<PaymentCheckRecord>) {
        try {
            val array = JSONArray()
            records.forEach { record ->
                array.put(
                    JSONObject().apply {
                        put("provider", record.provider.name)
                        put("transactionNumber", record.transactionNumber)
                        put("verdict", record.verdict.name)
                        if (record.amount != null) {
                            put("amount", record.amount)
                        } else {
                            put("amount", JSONObject.NULL)
                        }
                        put("timestampMillis", record.timestampMillis)
                    }
                )
            }
            storageFile.writeText(array.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
            // Avoid crashing the app if storage is temporarily unavailable.
        }
    }

    /**
     * Safely deserializes one JSON object into a PaymentCheckRecord.
     */
    private fun parseRecord(obj: JSONObject): PaymentCheckRecord? {
        return try {
            val provider = PaymentProvider.valueOf(obj.getString("provider"))
            val number = obj.getString("transactionNumber").trim()
            if (number.isEmpty()) return null
            val verdict = PaymentVerdict.valueOf(obj.getString("verdict"))
            val amount = if (obj.isNull("amount")) null else obj.optString("amount").takeIf { it.isNotBlank() }
            val timestamp = obj.optLong("timestampMillis", 0L)
            PaymentCheckRecord(
                provider = provider,
                transactionNumber = number,
                verdict = verdict,
                amount = amount,
                timestampMillis = timestamp
            )
        } catch (_: Exception) {
            null
        }
    }
}
