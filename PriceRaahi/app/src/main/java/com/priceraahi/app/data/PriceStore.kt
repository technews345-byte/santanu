package com.priceraahi.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Local-first history. Prices are saved only when supplied by a verified provider or entered by the user. */
class PriceStore(context: Context) {
    private val prefs = context.getSharedPreferences("price_raahi_history", Context.MODE_PRIVATE)
    fun add(url: String, price: Double, source: String = "manual") {
        val key = url.hashCode().toString()
        val old = JSONArray(prefs.getString(key, "[]"))
        val next = JSONArray()
        for (i in 0 until old.length()) next.put(old.getJSONObject(i))
        next.put(JSONObject().put("time", System.currentTimeMillis()).put("price", price).put("source", source))
        prefs.edit().putString(key, next.toString()).apply()
    }
    fun history(url: String): List<PricePoint> {
        val arr = JSONArray(prefs.getString(url.hashCode().toString(), "[]"))
        return (0 until arr.length()).map { i -> arr.getJSONObject(i).let { PricePoint(it.getLong("time"), it.getDouble("price"), it.optString("source")) } }
    }
}
