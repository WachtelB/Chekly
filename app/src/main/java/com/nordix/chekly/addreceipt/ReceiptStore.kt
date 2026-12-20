package com.nordix.chekly.addreceipt

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nordix.chekly.R
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptItem
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

internal class ReceiptStore(context: Context) {
    private val preferences = context.getSharedPreferences("receipts", Context.MODE_PRIVATE)
    private val contentResolver = context.contentResolver
    private val manualTotalLabel = context.getString(R.string.receipt_manual_total)

    fun load(): List<Receipt> {
        val records = readRecords()
        return List(records.length()) { index -> readReceipt(records.getJSONObject(index)) }.asReversed()
    }

    fun save(receipt: Receipt, previousPhotoUri: String? = null): Boolean {
        val photoUri = receipt.photoUri
        if (photoUri != null && photoUri != previousPhotoUri) {
            try {
                contentResolver.takePersistableUriPermission(
                    Uri.parse(photoUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                return false
            }
        }

        val records = readRecords()
        val index = (0 until records.length()).firstOrNull {
            records.getJSONObject(it).getString("id") == receipt.id
        } ?: records.length()
        saveRecords(records.put(index, JSONObject(Json.encodeToString(receipt))))
        return true
    }

    private fun readReceipt(record: JSONObject): Receipt {
        if (!record.has("amountRub")) return Json.decodeFromString(record.toString())

        val id = record.getString("id")
        return Receipt(
            id = id,
            shopName = record.getString("shopName"),
            shopAddress = "",
            category = record.getString("category"),
            dateText = record.getString("dateText"),
            monthIndex = record.getInt("monthIndex"),
            year = record.getInt("year"),
            items = listOf(ReceiptItem(id, manualTotalLabel, 1, record.getLong("amountRub"))),
            photoUri = record.optString("photoUri").takeIf { it.isNotEmpty() }
        )
    }

    private fun saveRecords(records: JSONArray) {
        preferences.edit().putString("entries", records.toString()).apply()
    }

    private fun readRecords(): JSONArray =
        JSONArray(preferences.getString("entries", "[]") ?: "[]")
}
