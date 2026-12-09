package com.shaurma.vpn

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Запросы к серверу Шаурма VPN (аккаунты, подписка, конфиг подключения). */
object Api {
    fun post(path: String, body: JSONObject): JSONObject {
        val base = Sx.api.trim().trimEnd('/')
        if (base.isEmpty()) return JSONObject().put("ok", false).put("error", "no_server")
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 8000
            c.readTimeout = 15000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val stream = if (c.responseCode < 400) c.inputStream else c.errorStream
            return JSONObject(stream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    /** Номер последнего релиза на GitHub (тег вида "v123" — ровно versionCode CI-сборки). null при любой ошибке/сети. */
    fun latestVersion(): Int? {
        val c = URL("https://api.github.com/repos/Lolik612/shaurma-vpn/releases/latest").openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 6000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "shaurma-vpn-app")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode != 200) return null
            val tag = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optString("tag_name", "")
            Regex("\\d+").find(tag)?.value?.toIntOrNull()
        } catch (_: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }
}
