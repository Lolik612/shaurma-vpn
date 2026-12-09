package com.shaurma.vpn

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/** Один сервер (VLESS-ключ). */
data class Srv(val link: String, val name: String, val host: String, val port: Int, val net: String, val sec: String)

/** Провайдер: набор серверов — аккаунт Шаурмы, подписка по ссылке или вручную добавленные ключи. */
data class Provider(val id: String, val name: String, val kind: String, val url: String, val links: List<String>, val updated: Long)

object Store {
    const val SHAURMA = "shaurma"

    private fun sp(c: Context) = c.getSharedPreferences("vpn", Context.MODE_PRIVATE)

    fun srv(link: String): Srv? = try {
        val x = XrayConfig.parse(link)
        val name = link.substringAfter('#', "").let { if (it.isEmpty()) x.host else URLDecoder.decode(it, "UTF-8") }
        Srv(link, name, x.host, x.port, (x.params["type"] ?: "tcp").uppercase(), (x.params["security"] ?: "none").uppercase())
    } catch (e: Exception) {
        null
    }

    fun providers(c: Context): List<Provider> {
        val out = ArrayList<Provider>()
        val p = sp(c)
        val sl = p.getString("links", null)
        if (!sl.isNullOrEmpty() && !p.getString("token", null).isNullOrEmpty()) {
            out += Provider(SHAURMA, "Шаурма VPN", "shaurma", "", filterByServers(c, arr(sl)), p.getLong("links_ts", 0))
        }
        return out
    }

    /**
     * Бот отдаёт все ссылки из общей подписки, но показывать нужно только те сервера, которые куплены
     * (поле "servers" в /api/config — список {id, name, match:[ключевые слова]}). Если бот не прислал
     * это поле (старая версия бота) или купленных серверов нет совсем — ничего не фильтруем.
     */
    private fun filterByServers(c: Context, links: List<String>): List<String> {
        val raw = sp(c).getString("servers", null) ?: return links
        val keywords = try {
            val j = JSONArray(raw)
            (0 until j.length()).flatMap { i ->
                val o = j.getJSONObject(i)
                val m = o.optJSONArray("match")
                if (m != null) (0 until m.length()).map { m.getString(it).lowercase() } else listOf(o.optString("name").lowercase())
            }
        } catch (_: Exception) {
            return links
        }
        if (keywords.isEmpty()) return links
        val filtered = links.filter { link -> val nm = (srv(link)?.name ?: "").lowercase(); keywords.any { nm.contains(it) } }
        return filtered.ifEmpty { links }  // не нашли совпадений по именам — лучше показать всё, чем ничего
    }

    private fun arr(s: String): List<String> {
        val j = JSONArray(s)
        return (0 until j.length()).map { j.getString(it) }
    }

    fun saveCustom(c: Context, list: List<Provider>) {
        val j = JSONArray()
        list.filter { it.id != SHAURMA }.forEach {
            j.put(JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind).put("url", it.url)
                .put("links", JSONArray(it.links).toString()).put("ts", it.updated))
        }
        sp(c).edit().putString("providers", j.toString()).apply()
    }

    fun selected(c: Context): String? = sp(c).getString("sel", null)
    fun select(c: Context, link: String) = sp(c).edit().putString("sel", link).apply()

    /** Список для сервиса: выбранный сервер первым, остальные — запасные. */
    fun connectList(c: Context): JSONArray {
        val all = providers(c).flatMap { it.links }.distinct()
        val sel = selected(c)
        val ordered = if (sel != null && sel in all) listOf(sel) + all.filter { it != sel } else all
        return JSONArray(ordered.take(6))
    }

    /** Достаёт vless://-ключи из произвольного текста (ключи списком или подписка в base64). */
    fun extractLinks(text: String): List<String> {
        var t = text.trim()
        if (!t.contains("://")) {
            try {
                val n = t.filter { !it.isWhitespace() }.replace('-', '+').replace('_', '/')
                t = String(Base64.decode(n + "=".repeat((4 - n.length % 4) % 4), Base64.DEFAULT), Charsets.UTF_8)
            } catch (_: Exception) {
            }
        }
        return Regex("vless://\\S+").findAll(t).map { it.value }.filter { srv(it) != null }.toList()
    }

    fun fetchSub(url: String): List<String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.setRequestProperty("User-Agent", "v2rayN/7.0")
            val raw = c.inputStream.use { it.readBytes() }
            return extractLinks(String(raw, Charsets.UTF_8))
        } finally {
            c.disconnect()
        }
    }

    fun ping(s: Srv): Int = try {
        val t = System.currentTimeMillis()
        java.net.Socket().use { it.connect(java.net.InetSocketAddress(s.host, s.port), 3000) }
        (System.currentTimeMillis() - t).toInt()
    } catch (_: Exception) {
        -1
    }
}
