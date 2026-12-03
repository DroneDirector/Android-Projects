package com.dronedirector.ledgerly.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Merges two versions of a shared company that were both changed (e.g. two people working
 * offline): everything from both is kept; where the same item was changed in both, [local] wins.
 */
object BookMerge {
    private val lists = listOf("customers", "docs", "expenses", "products", "recurring", "projects", "trips", "times", "links", "activity")

    fun merge(remote: String, local: String): String {
        val r = runCatching { JSONObject(remote) }.getOrDefault(JSONObject())
        val l = runCatching { JSONObject(local) }.getOrDefault(JSONObject())
        val out = JSONObject(l.toString())
        lists.forEach { key ->
            val ids = LinkedHashMap<String, JSONObject>()
            r.optJSONArray(key)?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { ids[it.optString("id")] = it } }
            l.optJSONArray(key)?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { ids[it.optString("id")] = it } }
            out.put(key, JSONArray(ids.values.toList()))
        }
        // Keep the highest document numbers so nobody reuses a number.
        val rc = r.optJSONObject("company"); val lc = out.optJSONObject("company")
        if (rc != null && lc != null) {
            listOf("nextInvoiceNo", "nextQuoteNo", "nextProposalNo", "nextCreditNo", "nextPoNo", "nextSrNo").forEach { k ->
                if (rc.optInt(k) > lc.optInt(k)) lc.put(k, rc.optInt(k))
            }
        }
        return out.toString()
    }

    /** Attachment file names a company's data refers to. */
    fun files(json: String): Set<String> = Regex("(rcpt_[A-Za-z0-9-]+\\.[a-z]+|logo_[0-9]+\\.img)").findAll(json).map { it.value }.toSet()

    fun companyName(json: String): String = runCatching { JSONObject(json).optJSONObject("company")?.optString("name") ?: "" }.getOrDefault("")
}
