package com.nordix.chekly.addreceipt

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nordix.chekly.main.Receipt
import org.json.JSONArray
import org.json.JSONObject

internal class ReceiptStore(context: Context) {
    private val preferences = context.getSharedPreferences("receipts", Context.MODE_PRIVATE)
    private val contentResolver = context.contentResolver

    fun load(): List<Receipt> {
        val records = readRecords()
        return List(records.length()) { index ->
            val record = records.getJSONObject(index)
            Receipt(
                id = record.getString("id"),
                shopName = record.getString("shopName"),
                category = record.getString("category"),
                amountRub = record.getLong("amountRub"),
                dateText = record.getString("dateText"),
                monthIndex = record.getInt("monthIndex"),
                year = record.getInt("year"),
                photoUri = record.optString("photoUri").takeIf { it.isNotEmpty() }
            )
        }.asReversed()
    }

    fun add(receipt: Receipt): Boolean {
        receipt.photoUri?.let { photoUri ->
            try {
                contentResolver.takePersistableUriPermission(
                    Uri.parse(photoUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                return false
            }
        }

        val record = JSONObject()
            .put("id", receipt.id)
            .put("shopName", receipt.shopName)
            .put("category", receipt.category)
            .put("amountRub", receipt.amountRub)
            .put("dateText", receipt.dateText)
            .put("monthIndex", receipt.monthIndex)
            .put("year", receipt.year)
            .put("photoUri", receipt.photoUri)
        preferences.edit().putString("entries", readRecords().put(record).toString()).apply()
        return true
    }

    private fun readRecords(): JSONArray =
        JSONArray(preferences.getString("entries", "[]") ?: "[]")
}
