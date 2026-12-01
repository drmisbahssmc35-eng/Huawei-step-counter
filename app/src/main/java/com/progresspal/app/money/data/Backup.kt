package com.progresspal.app.money.data

import org.json.JSONArray
import org.json.JSONObject

object Backup {
    data class Data(
        val wallets: List<Wallet>,
        val categories: List<Category>,
        val txns: List<Txn>,
        val budgets: List<Budget>,
    )

    fun toJson(d: Data): String {
        val o = JSONObject()
        o.put("format", "money-management-backup")
        o.put("version", 1)
        o.put("wallets", JSONArray().apply {
            d.wallets.forEach {
                put(JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("currency", it.currency)
                    .put("rateToBase", it.rateToBase).put("initialBalance", it.initialBalance)
                    .put("excludeFromTotal", it.excludeFromTotal).put("archived", it.archived))
            }
        })
        o.put("categories", JSONArray().apply {
            d.categories.forEach {
                put(JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("type", it.type)
                    .put("groupKind", it.groupKind).put("parentId", it.parentId).put("excludeFromReport", it.excludeFromReport))
            }
        })
        o.put("transactions", JSONArray().apply {
            d.txns.forEach {
                put(JSONObject().put("id", it.id).put("amount", it.amount).put("type", it.type)
                    .put("categoryId", it.categoryId).put("walletId", it.walletId).put("date", it.date)
                    .put("note", it.note).put("excludeFromReport", it.excludeFromReport)
                    .put("transferGroup", it.transferGroup ?: ""))
            }
        })
        o.put("budgets", JSONArray().apply {
            d.budgets.forEach {
                put(JSONObject().put("id", it.id).put("categoryId", it.categoryId).put("walletId", it.walletId).put("amount", it.amount))
            }
        })
        return o.toString()
    }

    private inline fun <T> JSONArray.mapObj(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

    fun fromJson(s: String): Data {
        val o = JSONObject(s)
        require(o.optString("format") == "money-management-backup") { "Not a Money Management backup file" }
        return Data(
            wallets = o.getJSONArray("wallets").mapObj {
                Wallet(it.getLong("id"), it.getString("name"), it.optString("icon", "👛"), it.optString("currency", "BDT"),
                    it.optDouble("rateToBase", 1.0), it.optDouble("initialBalance", 0.0),
                    it.optBoolean("excludeFromTotal"), it.optBoolean("archived"))
            },
            categories = o.getJSONArray("categories").mapObj {
                Category(it.getLong("id"), it.getString("name"), it.optString("icon", "💸"), it.getInt("type"),
                    it.optInt("groupKind", 0), it.optLong("parentId", 0), it.optBoolean("excludeFromReport"))
            },
            txns = o.getJSONArray("transactions").mapObj {
                Txn(it.getLong("id"), it.getDouble("amount"), it.getInt("type"), it.getLong("categoryId"),
                    it.getLong("walletId"), it.getLong("date"), it.optString("note", ""),
                    it.optBoolean("excludeFromReport"), it.optString("transferGroup", "").ifBlank { null })
            },
            budgets = o.getJSONArray("budgets").mapObj {
                Budget(it.getLong("id"), it.optLong("categoryId"), it.optLong("walletId"), it.getDouble("amount"))
            },
        )
    }
}
