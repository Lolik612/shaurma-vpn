package com.shaurma.vpn

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

/** Разбор vless://-ссылки панели и сборка конфига ядра Xray. */
object XrayConfig {

    class Link(val host: String, val port: Int, val params: Map<String, String>, val id: String)

    fun parse(raw: String): Link {
        val s = raw.trim()
        require(s.startsWith("vless://", ignoreCase = true)) { "bad link" }
        val u = URI(s.substringBefore('#'))
        val id = u.userInfo ?: throw IllegalArgumentException("bad link")
        val host = u.host ?: throw IllegalArgumentException("bad link")
        val port = if (u.port > 0) u.port else 443
        val q = HashMap<String, String>()
        (u.rawQuery ?: "").split('&').filter { it.contains('=') }.forEach {
            q[it.substringBefore('=')] = URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
        return Link(host.trim('[', ']'), port, q, id)
    }

    fun build(l: Link, socksPort: Int): String {
        val p = l.params
        val net = when (val t = p["type"] ?: "tcp") { "splithttp" -> "xhttp"; "http" -> "h2"; else -> t }
        val sec = p["security"] ?: "none"
        val ss = JSONObject().put("network", net).put("security", sec)
        val sni = p["sni"] ?: p["host"] ?: l.host
        if (sec == "tls") {
            ss.put("tlsSettings", JSONObject().put("serverName", sni)
                .put("fingerprint", p["fp"] ?: "chrome")
                .put("allowInsecure", p["allowInsecure"] == "1")
                .apply { p["alpn"]?.takeIf { it.isNotEmpty() }?.let { put("alpn", JSONArray(it.split(','))) } })
        } else if (sec == "reality") {
            ss.put("realitySettings", JSONObject().put("serverName", sni)
                .put("fingerprint", p["fp"] ?: "chrome")
                .put("publicKey", p["pbk"] ?: "")
                .put("shortId", p["sid"] ?: "")
                .put("spiderX", p["spx"] ?: ""))
        }
        when (net) {
            "ws" -> ss.put("wsSettings", JSONObject().put("path", p["path"] ?: "/")
                .apply { (p["host"] ?: sni).let { put("headers", JSONObject().put("Host", it)) } })
            "grpc" -> ss.put("grpcSettings", JSONObject().put("serviceName", p["serviceName"] ?: "")
                .put("multiMode", p["mode"] == "multi"))
            "httpupgrade" -> ss.put("httpupgradeSettings", JSONObject().put("path", p["path"] ?: "/").put("host", p["host"] ?: sni))
            "xhttp" -> ss.put("xhttpSettings", JSONObject().put("path", p["path"] ?: "/").put("host", p["host"] ?: sni)
                .apply { p["mode"]?.let { put("mode", it) } })
            "h2" -> ss.put("httpSettings", JSONObject().put("path", p["path"] ?: "/").put("host", JSONArray(listOf(p["host"] ?: sni))))
            "tcp" -> if (p["headerType"] == "http") ss.put("tcpSettings", JSONObject().put("header", JSONObject().put("type", "http")
                .put("request", JSONObject().put("path", JSONArray(listOf(p["path"] ?: "/")))
                    .put("headers", JSONObject().put("Host", JSONArray(listOf(p["host"] ?: sni)))))))
        }
        val user = JSONObject().put("id", l.id).put("encryption", p["encryption"] ?: "none")
        p["flow"]?.takeIf { it.isNotEmpty() }?.let { user.put("flow", it) }
        val out = JSONObject().put("protocol", "vless").put("tag", "proxy")
            .put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject()
                .put("address", l.host).put("port", l.port).put("users", JSONArray().put(user)))))
            .put("streamSettings", ss)
        val inb = JSONObject().put("listen", "127.0.0.1").put("port", socksPort).put("protocol", "socks")
            .put("settings", JSONObject().put("udp", true).put("auth", "noauth"))
        return JSONObject().put("log", JSONObject().put("loglevel", "warning"))
            .put("dns", JSONObject().put("servers", JSONArray(listOf("1.1.1.1", "8.8.8.8", "localhost"))))
            .put("inbounds", JSONArray().put(inb))
            .put("outbounds", JSONArray().put(out)).toString()
    }
}
