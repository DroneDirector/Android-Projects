package com.dronedirector.ledgerly.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Today's exchange rates (European Central Bank, via frankfurter.app — free, no key). */
object Rates {
    /** How many [to] one [from] is worth, or null when offline/unknown. Blocking. */
    fun fetch(from: String, to: String): Double? = runCatching {
        if (from.equals(to, true)) return 1.0
        val c = URL("https://api.frankfurter.app/latest?from=${from.uppercase()}&to=${to.uppercase()}").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        try {
            if (c.responseCode != 200) return null
            JSONObject(c.inputStream.bufferedReader().readText()).getJSONObject("rates").getDouble(to.uppercase())
        } finally { c.disconnect() }
    }.getOrNull()
}
