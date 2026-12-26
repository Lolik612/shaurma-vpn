package com.shaurma.vpn

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import hev.htproxy.TProxyService
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Цепочка: приложения → TUN → hev-socks5-tunnel → локальное ядро Xray (127.0.0.1) → сервер (VLESS).
 * Само приложение исключено из VPN, поэтому Xray ходит к серверу напрямую, без петли.
 */
class ShaurmaVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.shaurma.vpn.CONNECT"
        const val ACTION_DISCONNECT = "com.shaurma.vpn.DISCONNECT"
        private const val TAG = "ShaurmaVPN"
    }

    private val lock = Any()
    private var tun: ParcelFileDescriptor? = null
    private var sslocal: Process? = null
    private var tunnelStarted = false

    @Volatile
    private var socksPort = 10808

    @Volatile
    private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Guard.check(this)) { stopSelf(); return START_NOT_STICKY } // не наша сборка — туннель не поднимаем
        when (intent?.action) {
            ACTION_CONNECT -> startConnect()
            ACTION_DISCONNECT -> {
                teardown()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        teardown()
        stopSelf()
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun showNotification() {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(android.app.NotificationChannel("vpn", "Состояние VPN", android.app.NotificationManager.IMPORTANCE_LOW))
            }
            val stop = android.app.PendingIntent.getService(this, 1,
                Intent(this, ShaurmaVpnService::class.java).setAction(ACTION_DISCONNECT),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            val open = android.app.PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            val n = androidx.core.app.NotificationCompat.Builder(this, "vpn")
                .setSmallIcon(R.drawable.ic_servers)
                .setContentTitle("Службы запущены")
                .setContentText("Шаурма VPN")
                .setOngoing(true)
                .setContentIntent(open)
                .addAction(0, "Прекратить", stop)
                .build()
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else startForeground(1, n)
        } catch (e: Throwable) {
            Log.w(TAG, "notification: $e")
        }
    }

    private fun startConnect() {
        if (VpnController.state.value != VpnController.State.OFF) return
        stopping = false
        showNotification()
        VpnController.state.value = VpnController.State.CONNECTING
        runCatching { VpnWidget.refresh(this) }
        VpnController.log("нажато подключение")
        Thread({
            try {
                doConnect()
            } catch (e: Throwable) { // в т.ч. UnsatisfiedLinkError: иначе кнопка зависла бы на «Подключаюсь»
                Log.e(TAG, "connect failed", e)
                VpnController.log("ошибка: ${e.javaClass.simpleName}: ${e.message}")
                if (!stopping) VpnController.error.tryEmit(e.message ?: e.javaClass.simpleName)
                teardown()
            }
        }, "shaurma-connect").start()
        // Страховка: если подключение зависло, не висим вечно
        Thread({
            Thread.sleep(45000)
            if (!stopping && VpnController.state.value == VpnController.State.CONNECTING) {
                VpnController.log("таймаут подключения 45 с")
                VpnController.error.tryEmit("не удалось подключиться за 45 секунд.")
                teardown()
            }
        }, "shaurma-timeout").apply { isDaemon = true }.start()
    }

    private fun doConnect() {
        val prefs0 = getSharedPreferences("vpn", MODE_PRIVATE)
        var linksJson = Store.connectList(this).toString()
        if (prefs0.getBoolean("autofast", false)) runCatching {
            // быстрый сервер: пингуем все параллельно, самый отзывчивый ставим первым
            val arr = org.json.JSONArray(linksJson)
            val ms = arrayOfNulls<Int>(arr.length())
            val th = (0 until arr.length()).map { i ->
                Thread { ms[i] = Store.srv(arr.getString(i))?.let { Store.ping(it) } ?: -1 }.also { it.start() }
            }
            th.forEach { it.join(3500) }
            val order = (0 until arr.length()).sortedBy { i -> ms[i]?.takeIf { it >= 0 } ?: Int.MAX_VALUE }
            if (order.isNotEmpty() && (ms[order[0]] ?: -1) >= 0) {
                linksJson = org.json.JSONArray(order.map { arr.getString(it) }).toString()
                VpnController.log("быстрый сервер: ${ms[order[0]]} мс")
            }
        }
        if (linksJson.isNullOrEmpty() || linksJson == "[]") throw IOException("нет серверов: добавь ключ или войди через Telegram")
        val proc: Process = startXray(org.json.JSONArray(linksJson))
        if (stopping) return

        // 3. TUN-интерфейс (наше приложение в него не попадает)
        val builder = Builder()
            .setSession("Шаурма VPN")
            .setMtu(1500)
            .addAddress("198.18.0.1", 32)
            .addRoute("0.0.0.0", 0)
            // IPv6 заворачиваем в туннель, где он отбрасывается: иначе приложения (Telegram в первую очередь)
            // ходят по IPv6 мимо VPN, а так быстро переключаются на IPv4 через прокси
            .addAddress("fd00:198:18::1", 128)
            .addRoute("::", 0)
            .addDnsServer("198.18.0.2") // только DNS через прокси (mapdns в hev): запасной DNS UDP не пропустит
        runCatching { builder.addDisallowedApplication(packageName) }
        // приложения, которые пользователь исключил из VPN
        (getSharedPreferences("vpn", MODE_PRIVATE).getStringSet("bypass", emptySet()) ?: emptySet()).forEach { pkg ->
            runCatching { builder.addDisallowedApplication(pkg) }
        }
        val pfd = builder.establish() ?: throw IOException("не удалось создать VPN-интерфейс")
        synchronized(lock) { tun = pfd }
        if (stopping) {
            runCatching { pfd.close() }
            return
        }

        // 4. Туннель TUN → SOCKS5
        val hevCfg = File(filesDir, "hev.yml")
        hevCfg.writeText(
            """
            tunnel:
              mtu: 1500
              ipv4: 198.18.0.1
            socks5:
              port: $socksPort
              address: 127.0.0.1
              udp: 'udp'
            mapdns:
              address: 198.18.0.2
              port: 53
              network: 100.64.0.0
              netmask: 255.192.0.0
              cache-size: 10000
            misc:
              task-stack-size: 81920
              log-file: ${File(filesDir, "hev.log").absolutePath}
              log-level: info
            """.trimIndent()
        )
        if (!TProxyService.TProxyStartService(hevCfg.absolutePath, pfd.fd)) {
            throw IOException("не запустился туннель")
        }
        synchronized(lock) { tunnelStarted = true }
        Thread.sleep(1200)
        if (!TProxyService.TProxyIsRunning()) throw IOException("туннель остановился сразу после запуска")
        VpnController.statsFn = { stats() }
        VpnController.bytesFn = { bytes() }
        VpnController.log("туннель запущен")

        // Если ядро упадёт — честно отключаемся
        Thread({
            try {
                proc.waitFor()
            } catch (_: InterruptedException) {
            }
            if (!stopping) {
                VpnController.error.tryEmit("соединение с прокси оборвалось")
                teardown()
            }
        }, "shaurma-watch").apply { isDaemon = true }.start()

        VpnController.connectedAt = System.currentTimeMillis()
        VpnController.state.value = VpnController.State.ON
        runCatching { VpnWidget.refresh(this) }
    }

    /** Пробуем ссылки панели по очереди: берём первую, через которую реально идёт трафик. */
    private fun startXray(links: org.json.JSONArray): Process {
        val bin = File(applicationInfo.nativeLibraryDir, "libxray.so")
        if (!bin.exists()) throw IOException("в сборке нет ядра")
        var last = "нет подходящих ссылок"
        for (i in 0 until minOf(links.length(), 6)) {
            if (stopping) break
            val l = try { XrayConfig.parse(links.getString(i)) } catch (e: Exception) { continue }
            socksPort = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { it.localPort }
            val cfg = File(filesDir, "core.json")
            cfg.writeText(XrayConfig.build(l, socksPort))
            VpnController.log("канал ${i + 1}: ${l.params["type"] ?: "tcp"}/${l.params["security"] ?: "none"}")
            val pb = ProcessBuilder(bin.absolutePath, "run", "-c", cfg.absolutePath).redirectErrorStream(true)
            pb.environment()["XRAY_LOCATION_ASSET"] = filesDir.absolutePath
            val proc = pb.start()
            synchronized(lock) { sslocal = proc }
            Thread {
                try {
                    proc.inputStream.bufferedReader().forEachLine { Log.d(TAG, "core: $it"); VpnController.log("ядро: ${it.take(700)}") }
                } catch (_: IOException) {
                }
            }.apply { isDaemon = true }.start()
            val deadline = System.currentTimeMillis() + 5000
            var ready = false
            while (!ready && !stopping && System.currentTimeMillis() < deadline && isAlive(proc)) {
                try {
                    Socket().use { it.connect(InetSocketAddress("127.0.0.1", socksPort), 200) }
                    ready = true
                } catch (_: IOException) {
                    Thread.sleep(100)
                }
            }
            if (ready) {
                try {
                    selfTest()
                    return proc
                } catch (e: IOException) {
                    last = "канал ${i + 1} не пропускает трафик"
                }
            } else last = "ядро не запустилось"
            runCatching { proc.destroy(); proc.waitFor() }
            synchronized(lock) { sslocal = null }
        }
        throw IOException(last)
    }

    private fun bytes(): LongArray = try {
        val a = TProxyService.TProxyGetStats(); longArrayOf(a[1], a[3])
    } catch (e: Throwable) { longArrayOf(0, 0) }

    private fun stats(): String = try {
        val a = TProxyService.TProxyGetStats()
        "пакеты туда ${a[0]} (${a[1]} Б), обратно ${a[2]} (${a[3]} Б)"
    } catch (e: Throwable) {
        "статистика недоступна"
    }

    /** Проверяем путь «клиент → сервер → интернет» до запуска туннеля. */
    private fun selfTest() {
        VpnController.log("самотест: запрос через прокси…")
        var last = "?"
        for (host in listOf("example.com", "cloudflare.com")) {
            try {
                Socket().use { s ->
                    s.soTimeout = 10000
                    s.connect(InetSocketAddress("127.0.0.1", socksPort), 2000)
                    val o = s.getOutputStream()
                    val i = s.getInputStream()
                    o.write(byteArrayOf(5, 1, 0)); o.flush()
                    val h = ByteArray(2); readFully(i, h)
                    if (h[0].toInt() != 5 || h[1].toInt() != 0) throw IOException("SOCKS: ответ ${h[0]},${h[1]}")
                    val hb = host.toByteArray()
                    o.write(byteArrayOf(5, 1, 0, 3, hb.size.toByte()) + hb + byteArrayOf(0, 80)); o.flush()
                    val r = ByteArray(4); readFully(i, r)
                    if (r[1].toInt() != 0) throw IOException("прокси отказал, код ${r[1]}")
                    val rest = when (r[3].toInt()) { 1 -> 6; 4 -> 18; else -> i.read() + 2 }
                    readFully(i, ByteArray(rest))
                    o.write("HEAD / HTTP/1.0\r\nHost: $host\r\n\r\n".toByteArray()); o.flush()
                    val resp = ByteArray(5); readFully(i, resp)
                    if (String(resp) != "HTTP/") throw IOException("странный ответ")
                }
                VpnController.log("самотест: ок ($host)")
                return
            } catch (e: IOException) {
                last = e.message ?: e.javaClass.simpleName
                VpnController.log("самотест $host: $last")
            }
        }
        throw IOException("сервер не пропускает трафик ($last). Проверь дату и время на телефоне — они должны быть автоматическими")
    }

    private fun readFully(i: InputStream, b: ByteArray) {
        var n = 0
        while (n < b.size) {
            val r = i.read(b, n, b.size - n)
            if (r < 0) throw IOException("соединение закрыто")
            n += r
        }
    }

    private fun isAlive(p: Process): Boolean = try {
        p.exitValue()
        false
    } catch (_: IllegalThreadStateException) {
        true
    }

    /** Отправляем боту итоги сессии (время и трафик) для профиля в Telegram. */
    private fun reportUsage(sec: Long, up: Long, down: Long) {
        val p = getSharedPreferences("vpn", MODE_PRIVATE)
        val u = p.getString("user", null) ?: return
        val t = p.getString("token", null) ?: return
        Thread {
            runCatching {
                Api.post("/api/usage", org.json.JSONObject().put("username", u).put("token", t)
                    .put("seconds", sec).put("up", up).put("down", down))
            }
        }.start()
    }

    private fun teardown() {
        val at = VpnController.connectedAt
        VpnController.connectedAt = 0L
        if (at > 0) {
            val b = runCatching { VpnController.bytesFn?.invoke() }.getOrNull()
            reportUsage((System.currentTimeMillis() - at) / 1000, b?.getOrNull(0) ?: 0L, b?.getOrNull(1) ?: 0L)
        }
        synchronized(lock) {
            stopping = true
            VpnController.statsFn = null
            VpnController.bytesFn = null
            if (tunnelStarted) {
                runCatching { TProxyService.TProxyStopService() }
                tunnelStarted = false
            }
            sslocal?.let { runCatching { it.destroy() } }
            sslocal = null
            tun?.let { runCatching { it.close() } }
            tun = null
        }
        runCatching { stopForeground(true) }
        VpnController.state.value = VpnController.State.OFF
        runCatching { VpnWidget.refresh(this) }
    }
}
