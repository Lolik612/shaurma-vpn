package com.shaurma.vpn

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tabHome: View
    private lateinit var tabServers: View
    private lateinit var tabSettings: View
    private lateinit var loginScreen: View
    private lateinit var statusText: TextView
    private lateinit var timerText: TextView
    private lateinit var upText: TextView
    private lateinit var downText: TextView
    private lateinit var statsRow: View
    private lateinit var curServer: TextView
    private lateinit var shaurma: ImageView
    private lateinit var buttonHolder: View
    private lateinit var ringOn: View
    private lateinit var pulse1: View
    private lateinit var pulse2: View
    private lateinit var btnTelegram: TextView
    private lateinit var loginCode: TextView
    private var loginLink: String? = null
    private lateinit var loginError: TextView
    private lateinit var loginSub: TextView
    private lateinit var homeList: LinearLayout
    private lateinit var serversList: LinearLayout
    private lateinit var settingsList: LinearLayout

    private lateinit var spin: ObjectAnimator
    private lateinit var breath: ObjectAnimator
    private lateinit var pulseAnim1: ObjectAnimator
    private lateinit var pulseAnim2: ObjectAnimator
    private var stopSpinAnim: ObjectAnimator? = null
    private var timerJob: Job? = null
    private var loginJob: Job? = null
    private var fetching = false
    private var tab = 0
    private val pings = HashMap<String, Int>()

    private val vpnState get() = VpnController.state.value

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (loginScreen.visibility == View.VISIBLE) closeLogin() else showTab(0)
        }
    }

    private val vpnPermission =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) startVpn()
            else {
                applyState(vpnState)
                Toast.makeText(this, "Нужно разрешить VPN-подключение", Toast.LENGTH_LONG).show()
            }
        }

    private val scanner = registerForActivityResult(ScanContract()) { r ->
        r.contents?.let { addInput(it) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tabHome = findViewById(R.id.tabHome)
        tabServers = findViewById(R.id.tabServers)
        tabSettings = findViewById(R.id.tabSettings)
        loginScreen = findViewById(R.id.loginScreen)
        statusText = findViewById(R.id.statusText)
        timerText = findViewById(R.id.timerText)
        upText = findViewById(R.id.upText)
        downText = findViewById(R.id.downText)
        statsRow = findViewById(R.id.statsRow)
        curServer = findViewById(R.id.curServer)
        shaurma = findViewById(R.id.shaurma)
        buttonHolder = findViewById(R.id.buttonHolder)
        ringOn = findViewById(R.id.ringOn)
        pulse1 = findViewById(R.id.pulse1)
        pulse2 = findViewById(R.id.pulse2)
        btnTelegram = findViewById(R.id.btnTelegram)
        loginCode = findViewById(R.id.loginCode)
        loginError = findViewById(R.id.loginError)
        loginSub = findViewById(R.id.loginSub)
        homeList = findViewById(R.id.homeList)
        serversList = findViewById(R.id.serversList)
        settingsList = findViewById(R.id.settingsList)
        findViewById<TextView>(R.id.verText).text = "v" + packageManager.getPackageInfo(packageName, 0).versionName

        setupAnimators()
        onBackPressedDispatcher.addCallback(this, backCallback)

        buttonHolder.setOnClickListener { onToggle() }
        findViewById<View>(R.id.btnBot).setOnClickListener { openBot() }
        findViewById<View>(R.id.navHome).setOnClickListener { showTab(0) }
        findViewById<View>(R.id.navServers).setOnClickListener { showTab(1) }
        findViewById<View>(R.id.navSettings).setOnClickListener { showTab(2) }
        findViewById<View>(R.id.loginBack).setOnClickListener { closeLogin() }
        btnTelegram.setOnClickListener {
            val link = loginLink
            if (link != null) {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                    .onFailure { showLoginError("Не удалось открыть Telegram. Отправь код боту вручную") }
            } else doTelegram()
        }
        loginCode.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("code", loginCode.text.toString().replace(" ", "")))
            Toast.makeText(this, "Код скопирован", Toast.LENGTH_SHORT).show()
        }

        showTab(0)
        renderAll()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { VpnController.state.collect { applyState(it) } }
                launch {
                    VpnController.error.collect {
                        Toast.makeText(this@MainActivity, getString(R.string.error, it), Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (loggedIn()) refreshStatus()
    }

    // ───────────────────────── вкладки ─────────────────────────

    private fun showTab(i: Int) {
        tab = i
        loginScreen.visibility = View.GONE
        tabHome.visibility = if (i == 0) View.VISIBLE else View.GONE
        tabServers.visibility = if (i == 1) View.VISIBLE else View.GONE
        tabSettings.visibility = if (i == 2) View.VISIBLE else View.GONE
        val navs = listOf(R.id.navHome, R.id.navServers, R.id.navSettings)
        navs.forEachIndexed { k, id ->
            val v = findViewById<TextView>(id)
            v.setBackgroundResource(if (k == i) R.drawable.nav_sel else 0)
            v.setTextColor(if (k == i) 0xFFB8DB4A.toInt() else 0xFF8FA89A.toInt())
        }
        backCallback.isEnabled = i != 0
        renderAll()
    }

    private fun openLogin() {
        prepareLogin()
        loginScreen.visibility = View.VISIBLE
        backCallback.isEnabled = true
    }

    private fun closeLogin() {
        loginJob?.cancel()
        loginScreen.visibility = View.GONE
        backCallback.isEnabled = tab != 0
    }

    // ───────────────────────── списки ─────────────────────────

    private fun renderAll() {
        val ps = Store.providers(this)
        val sel = Store.selected(this)
        val cur = ps.firstOrNull { p -> sel != null && sel in p.links } ?: ps.firstOrNull()
        curServer.text = (Store.srv(sel ?: cur?.links?.firstOrNull() ?: "")?.name ?: "") .let { if (it.isEmpty()) "" else "🌯 $it" }
        homeList.removeAllViews()
        if (cur != null) homeList.addView(providerCard(cur, sel))
        homeList.addView(actions())
        serversList.removeAllViews()
        ps.forEach { serversList.addView(providerCard(it, sel)) }
        if (ps.isEmpty()) serversList.addView(emptyView())
        serversList.addView(actions())
        findViewById<TextView>(R.id.serversSub).text = "${ps.sumOf { it.links.size }} серверов · ${ps.size} провайдеров"
        if (tab == 2) renderSettings()
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun chip(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 17f; gravity = Gravity.CENTER; setTextColor(0xFFB8DB4A.toInt())
        setBackgroundResource(R.drawable.chip)
        layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(6) }
        setOnClickListener { onClick() }
    }

    private fun emptyView() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(0, dp(40), 0, dp(24))
        addView(text("🌯", 48f, Color.WHITE).apply { gravity = Gravity.CENTER })
        addView(text("Нет серверов", 18f, 0xFF8FA89A.toInt()).apply { gravity = Gravity.CENTER })
        addView(text("Вставьте ключ или ссылку на подписку,\nлибо войдите через Telegram", 14f, 0xFF6E8A7A.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
    }

    private fun providerCard(p: Provider, sel: String?): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card_bg)
            setPadding(dp(14), dp(14), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(text(p.name, 19f, Color.WHITE, true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); setPadding(dp(4), 0, 0, 0) })
        head.addView(chip("↻") { refreshProvider(p) })
        head.addView(chip("⏱") { pingAll(p) })
        head.addView(chip("⋯") { providerMenu(p) })
        card.addView(head)
        val info = when {
            p.kind == "shaurma" -> "Подписка: " + subSummary()
            p.kind == "sub" -> "Подписка по ссылке · обновлено " + SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(p.updated))
            else -> "Добавлено вручную"
        }
        card.addView(text(info, 13f, 0xFF6E8A7A.toInt()).apply { setPadding(dp(4), dp(8), 0, dp(10)) })
        p.links.mapNotNull { Store.srv(it) }.forEach { s ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(12), dp(10))
                if (s.link == sel) setBackgroundResource(R.drawable.row_sel)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) }
                setOnClickListener {
                    Store.select(this@MainActivity, s.link)
                    renderAll()
                    if (vpnState != VpnController.State.OFF) Toast.makeText(this@MainActivity, "Переподключись, чтобы сменить сервер", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(text("🌯", 22f, Color.WHITE).apply { gravity = Gravity.CENTER; setBackgroundResource(R.drawable.row_icon); layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)) })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) } }
            col.addView(text(s.name, 17f, Color.WHITE))
            col.addView(text("VLESS · ${s.net} · ${s.sec}", 13f, 0xFF8FA89A.toInt()))
            row.addView(col)
            pings[s.link]?.let { ms ->
                row.addView(text(if (ms < 0) "×" else "$ms мс", 13f, if (ms < 0) 0xFFFF6A5C.toInt() else 0xFFB8DB4A.toInt()))
            }
            card.addView(row)
        }
        return card
    }

    private fun actions() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(4); bottomMargin = dp(8) }
        fun btn(label: String, bg: Int, w: Float, color: Int, f: () -> Unit) = TextView(this@MainActivity).apply {
            text = label; textSize = 16f; gravity = Gravity.CENTER; setTextColor(color); setBackgroundResource(bg)
            layoutParams = LinearLayout.LayoutParams(0, -1, w).apply { marginEnd = dp(8) }
            setOnClickListener { f() }
        }
        addView(btn("＋  Добавить", R.drawable.btn_add, 1.3f, 0xFFB8DB4A.toInt()) { addDialog() })
        addView(btn("📋  Вставить", R.drawable.btn_secondary, 1.3f, 0xFFB5C9BD.toInt()) { pasteAdd() })
        addView(btn("▦", R.drawable.btn_secondary, 0.5f, 0xFFB5C9BD.toInt()) {
            scanner.launch(ScanOptions().setPrompt("Наведи на QR-код с ключом").setBeepEnabled(false).setOrientationLocked(false))
        })
    }

    // ───────────────────────── добавление / обновление ─────────────────────────

    private fun addDialog() {
        val input = EditText(this).apply {
            hint = "vless://… или ссылка на подписку"
            minLines = 3; gravity = Gravity.TOP
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        AlertDialog.Builder(this).setTitle("Добавить").setView(input)
            .setPositiveButton("Добавить") { _, _ -> addInput(input.text.toString()) }
            .setNegativeButton("Отмена", null).show()
    }

    private fun pasteAdd() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val t = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        if (t.isBlank()) Toast.makeText(this, "Буфер обмена пуст", Toast.LENGTH_SHORT).show() else addInput(t)
    }

    private fun addInput(raw: String) {
        val t = raw.trim()
        lifecycleScope.launch {
            try {
                val custom = Store.providers(this@MainActivity).filter { it.id != Store.SHAURMA }.toMutableList()
                if (t.startsWith("http://") || t.startsWith("https://")) {
                    val links = withContext(Dispatchers.IO) { Store.fetchSub(t) }
                    if (links.isEmpty()) throw IllegalStateException("в подписке нет VLESS-ключей")
                    custom.removeAll { it.url == t }
                    custom += Provider("s" + System.currentTimeMillis(), Uri.parse(t).host ?: "Подписка", "sub", t, links, System.currentTimeMillis())
                } else {
                    val links = Store.extractLinks(t)
                    if (links.isEmpty()) throw IllegalStateException("не нашёл VLESS-ключей")
                    val i = custom.indexOfFirst { it.kind == "keys" }
                    if (i >= 0) custom[i] = custom[i].copy(links = (custom[i].links + links).distinct())
                    else custom += Provider("keys", "Мои ключи", "keys", "", links.distinct(), System.currentTimeMillis())
                }
                Store.saveCustom(this@MainActivity, custom)
                renderAll()
                Toast.makeText(this@MainActivity, "Добавлено", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Не получилось: ${e.message ?: e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun refreshProvider(p: Provider) {
        when (p.kind) {
            "shaurma" -> lifecycleScope.launch {
                try {
                    val r = withContext(Dispatchers.IO) { Api.post("/api/config", creds()) }
                    saveSub(r)
                    if (r.optBoolean("ok")) saveConn(r)
                    else if (r.optString("error") == "no_subscription") showNoSub()
                    renderAll()
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Нет связи с сервером", Toast.LENGTH_SHORT).show()
                }
            }
            "sub" -> lifecycleScope.launch {
                try {
                    val links = withContext(Dispatchers.IO) { Store.fetchSub(p.url) }
                    if (links.isEmpty()) throw IllegalStateException("пусто")
                    val custom = Store.providers(this@MainActivity).filter { it.id != Store.SHAURMA }.map { if (it.id == p.id) it.copy(links = links, updated = System.currentTimeMillis()) else it }
                    Store.saveCustom(this@MainActivity, custom)
                    renderAll()
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Не удалось обновить: ${e.message ?: e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
                }
            }
            else -> Toast.makeText(this, "Эти ключи добавлены вручную", Toast.LENGTH_SHORT).show()
        }
    }

    private fun pingAll(p: Provider) {
        lifecycleScope.launch {
            p.links.mapNotNull { Store.srv(it) }.forEach { s ->
                launch {
                    pings[s.link] = withContext(Dispatchers.IO) { Store.ping(s) }
                    renderAll()
                }
            }
        }
    }

    private fun providerMenu(p: Provider) {
        val items = if (p.kind == "shaurma") arrayOf("Выйти из аккаунта") else arrayOf("Удалить провайдера")
        AlertDialog.Builder(this).setTitle(p.name).setItems(items) { _, _ ->
            if (p.kind == "shaurma") logout()
            else {
                Store.saveCustom(this, Store.providers(this).filter { it.id != Store.SHAURMA && it.id != p.id })
                renderAll()
            }
        }.show()
    }

    // ───────────────────────── настройки ─────────────────────────

    private fun settingsRow(title: String, value: String, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setBackgroundResource(R.drawable.card_bg)
        setPadding(dp(18), dp(18), dp(18), dp(18))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        addView(text(title, 17f, Color.WHITE).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        addView(text(value, 14f, 0xFF8FA89A.toInt()))
        setOnClickListener { onClick() }
    }

    private fun renderSettings() {
        settingsList.removeAllViews()
        settingsList.addView(text("Настройки", 30f, Color.WHITE, true).apply { setPadding(dp(6), 0, 0, dp(14)) })
        if (loggedIn()) {
            settingsList.addView(settingsRow("Аккаунт", prefs().getString("user", "") ?: "") { logout() })
            settingsList.addView(settingsRow("Подписка", subSummary()) { openBot() })
            settingsList.addView(settingsRow("Купить / продлить", "в боте") { openBot() })
        } else {
            settingsList.addView(settingsRow("Аккаунт Шаурмы", "Войти через Telegram") { openLogin() })
        }
        settingsList.addView(settingsRow("Режим", when (prefs().getString("mode", "all")) {
            "tg" -> "только Telegram"; "dns" -> "DNS"; else -> "все приложения" }) {
            val next = when (prefs().getString("mode", "all")) { "all" -> "tg"; "tg" -> "dns"; else -> "all" }
            prefs().edit().putString("mode", next).apply()
            renderSettings()
            if (vpnState != VpnController.State.OFF) Toast.makeText(this, "Переподключи VPN, чтобы режим применился", Toast.LENGTH_LONG).show()
        })
        settingsList.addView(settingsRow("DNS-сервер", dnsName()) { pickDns() })
        settingsList.addView(settingsRow("Логи туннеля", "открыть") { showLogs() })
        settingsList.addView(settingsRow("О приложении", "Шаурма VPN") {
            AlertDialog.Builder(this).setTitle("Шаурма VPN").setMessage("Клиент для подключения по ключам VLESS.\nВерсия ${packageManager.getPackageInfo(packageName, 0).versionName} (${BuildConfig.VERSION_CODE})").setPositiveButton("Ок", null).show()
        })
        settingsList.addView(text("Сбросить настройки", 17f, 0xFFFF6A5C.toInt(), true).apply {
            gravity = Gravity.CENTER; setBackgroundResource(R.drawable.btn_danger)
            layoutParams = LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(8) }
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle("Сбросить всё?").setMessage("Будут удалены серверы, подписки и вход в аккаунт.")
                    .setPositiveButton("Сбросить") { _, _ ->
                        startService(Intent(this@MainActivity, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_DISCONNECT))
                        prefs().edit().clear().apply(); pings.clear(); renderAll()
                    }.setNegativeButton("Отмена", null).show()
            }
        })
    }

    private fun showLogs() {
        val tv = text(VpnController.dump().ifEmpty { "Журнал пуст" }, 12f, 0xFFE6F0E9.toInt()).apply { setPadding(dp(18), dp(12), dp(18), dp(12)); setTextIsSelectable(true) }
        AlertDialog.Builder(this).setTitle("Логи туннеля").setView(android.widget.ScrollView(this).apply { addView(tv) })
            .setPositiveButton("Копировать") { _, _ ->
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("log", VpnController.dump()))
            }.setNegativeButton("Закрыть", null).show()
    }

    private fun setupAnimators() {
        spin = ObjectAnimator.ofFloat(shaurma, View.ROTATION, 0f, 360f).apply {
            duration = 2400
            repeatCount = ObjectAnimator.INFINITE
            interpolator = LinearInterpolator()
        }
        breath = ObjectAnimator.ofPropertyValuesHolder(
            buttonHolder,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.045f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.045f)
        ).apply {
            duration = 1900
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        pulseAnim1 = makePulse(pulse1, 0L)
        pulseAnim2 = makePulse(pulse2, 1300L)
        breath.start()
    }

    private fun makePulse(v: View, delay: Long) = ObjectAnimator.ofPropertyValuesHolder(
        v,
        PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.5f),
        PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.5f),
        PropertyValuesHolder.ofFloat(View.ALPHA, 0.55f, 0f)
    ).apply {
        duration = 2600
        startDelay = delay
        repeatCount = ObjectAnimator.INFINITE
        interpolator = DecelerateInterpolator()
    }

    private fun setActive(active: Boolean) {
        ringOn.animate().alpha(if (active) 1f else 0f).setDuration(450).start()
        if (active) {
            breath.cancel()
            buttonHolder.animate().scaleX(1f).scaleY(1f).setDuration(300).start()
            if (!pulseAnim1.isStarted) pulseAnim1.start()
            if (!pulseAnim2.isStarted) pulseAnim2.start()
        } else {
            pulseAnim1.cancel()
            pulseAnim2.cancel()
            for (p in listOf(pulse1, pulse2)) {
                p.alpha = 0f
                p.scaleX = 1f
                p.scaleY = 1f
            }
            if (!breath.isStarted) breath.start()
        }
    }

    private fun startSpin() {
        stopSpinAnim?.cancel()
        stopSpinAnim = null
        if (!spin.isStarted) spin.start()
    }

    /** Плавно доворачиваем шаурму до исходного положения, а не обрываем резко. */
    private fun stopSpin() {
        if (!spin.isStarted) return
        spin.cancel()
        val cur = ((shaurma.rotation % 360f) + 360f) % 360f
        val left = 360f - cur
        stopSpinAnim = ObjectAnimator.ofFloat(shaurma, View.ROTATION, cur, 360f).apply {
            duration = (250 + left / 360f * 900f).toLong()
            interpolator = DecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    shaurma.rotation = 0f
                }
            })
            start()
        }
    }

    private fun setStatus(textRes: Int, color: Int) {
        val newText = getString(textRes)
        if (statusText.text.toString() == newText) {
            statusText.setTextColor(color)
            return
        }
        statusText.animate().alpha(0f).setDuration(120).withEndAction {
            statusText.text = newText
            statusText.setTextColor(color)
            statusText.animate().alpha(1f).setDuration(200).start()
        }.start()
    }

    private fun applyState(s: VpnController.State) {
        when (s) {
            VpnController.State.OFF -> {
                setStatus(R.string.status_off, 0xFF8FA89A.toInt())
                setActive(false)
                stopSpin()
                stopTimer()
            }
            VpnController.State.CONNECTING -> {
                setStatus(R.string.status_connecting, 0xFFE6F0E9.toInt())
                setActive(true)
                startSpin()
            }
            VpnController.State.ON -> {
                setStatus(R.string.status_on, 0xFFB8DB4A.toInt())
                setActive(true)
                startSpin()
                startTimer()
            }
        }
    }

    private fun speed(b: Long): String = when {
        b >= 1 shl 20 -> String.format("%.1f MB/s", b / 1048576.0)
        b >= 1024 -> String.format("%.0f KB/s", b / 1024.0)
        else -> "$b B/s"
    }

    private fun startTimer() {
        timerJob?.cancel()
        statsRow.visibility = View.VISIBLE
        val since = VpnController.connectedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
        timerJob = lifecycleScope.launch {
            var last = VpnController.bytesFn?.invoke() ?: longArrayOf(0, 0)
            while (isActive) {
                val sec = (System.currentTimeMillis() - since) / 1000
                timerText.text = String.format("%02d:%02d", sec / 60, sec % 60)
                val now = VpnController.bytesFn?.invoke() ?: last
                upText.text = "↑ " + speed((now[0] - last[0]).coerceAtLeast(0))
                downText.text = "↓ " + speed((now[1] - last[1]).coerceAtLeast(0))
                last = now
                delay(1000)
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
        statsRow.visibility = View.INVISIBLE
    }

    // ───────────────────────── подключение ─────────────────────────

    private fun onToggle() {
        if (vpnState != VpnController.State.OFF) {
            startService(Intent(this, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_DISCONNECT))
            return
        }
        if (prefs().getString("mode", "all") == "dns") {
            val intent = VpnService.prepare(this)
            if (intent != null) vpnPermission.launch(intent) else startVpn()
            return
        }
        if (fetching) return
        fetching = true
        setStatus(R.string.status_connecting, 0xFFE6F0E9.toInt())
        lifecycleScope.launch {
            try {
                if (loggedIn()) {
                    val r = withContext(Dispatchers.IO) { runCatching { Api.post("/api/config", creds()) }.getOrNull() }
                    if (r != null) {
                        saveSub(r)
                        when {
                            r.optBoolean("ok") -> saveConn(r)
                            r.optString("error") == "no_subscription" -> {
                                prefs().edit().remove("links").apply()
                                if (Store.providers(this@MainActivity).isEmpty()) { applyState(vpnState); renderAll(); showNoSub(); return@launch }
                            }
                            r.optString("error") == "bad_token" -> { logout(); return@launch }
                        }
                    }
                }
                renderAll()
                if (Store.connectList(this@MainActivity).length() == 0) {
                    applyState(vpnState)
                    Toast.makeText(this@MainActivity, "Сначала добавь сервер: ключ, подписку или войди через Telegram", Toast.LENGTH_LONG).show()
                    showTab(1)
                    return@launch
                }
                val intent = VpnService.prepare(this@MainActivity)
                if (intent != null) vpnPermission.launch(intent) else startVpn()
            } catch (e: Exception) {
                applyState(vpnState)
                Toast.makeText(this@MainActivity, "Не удалось подготовить подключение", Toast.LENGTH_LONG).show()
            } finally {
                fetching = false
            }
        }
    }

    /** Сервер отдаёт настройки подключения замаскированным блоком (расшифровывается токеном аккаунта). */
    private fun saveConn(r: JSONObject) {
        val cfg = r.optString("cfg")
        if (cfg.isEmpty()) return
        val k = java.security.MessageDigest.getInstance("SHA-256").digest(prefs().getString("token", "")!!.toByteArray())
        val raw = android.util.Base64.decode(cfg, android.util.Base64.DEFAULT)
        val j = JSONObject(String(ByteArray(raw.size) { (raw[it].toInt() xor k[it % 32].toInt()).toByte() }))
        val links = j.optJSONArray("links")?.toString() ?: "[]"
        val e = prefs().edit()
        if (links != "[]") e.putString("links", links).putLong("links_ts", System.currentTimeMillis()) else e.remove("links")
        e.apply()
    }

    private fun startVpn() {
        startService(Intent(this, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_CONNECT))
    }

    private fun showNoSub() {
        AlertDialog.Builder(this)
            .setTitle("Подписка не активна")
            .setMessage("Возьми бесплатные 30 минут или купи подписку в нашем Telegram-боте. Не забудь указать свой юзер: ${prefs().getString("user", "")}")
            .setPositiveButton("Открыть бота") { _, _ -> openBot() }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun openBot() {
        val bot = prefs().getString("bot", "") ?: ""
        if (bot.isEmpty()) {
            Toast.makeText(this, "Бот доступен после входа через Telegram", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$bot"))) }
    }

    // ───────────────────────── аккаунт ─────────────────────────

    private fun prefs() = getSharedPreferences("vpn", MODE_PRIVATE)

    private fun loggedIn() = !prefs().getString("token", null).isNullOrEmpty() && !prefs().getString("user", null).isNullOrEmpty()

    private fun creds() = JSONObject()
        .put("username", prefs().getString("user", ""))
        .put("token", prefs().getString("token", ""))

    private fun saveSub(r: JSONObject) {
        val e = prefs().edit()
        r.optString("bot").takeIf { it.isNotEmpty() }?.let { e.putString("bot", it) }
        if (r.has("active")) {
            e.putBoolean("active", r.optBoolean("active"))
                .putBoolean("forever", r.optBoolean("forever"))
                .putLong("expires", r.optLong("expires"))
        }
        e.apply()
    }

    private fun subSummary(): String {
        val p = prefs()
        return when {
            p.getBoolean("forever", false) -> "бессрочная ♾"
            p.getBoolean("active", false) ->
                "до " + SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(p.getLong("expires", 0) * 1000))
            p.contains("active") -> "не активна"
            else -> "проверяем…"
        }
    }

    private fun refreshStatus() {
        lifecycleScope.launch {
            try {
                val r = withContext(Dispatchers.IO) { Api.post("/api/status", creds()) }
                if (r.optString("error") == "bad_token") logout() else { saveSub(r); renderAll() }
            } catch (_: Exception) {
            }
        }
    }

    private fun logout() {
        startService(Intent(this, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_DISCONNECT))
        prefs().edit().remove("user").remove("token").remove("links").remove("active").remove("forever").remove("expires").apply()
        loginJob?.cancel()
        renderAll()
    }

    private fun prepareLogin() {
        loginError.visibility = View.GONE
        btnTelegram.isEnabled = true
        btnTelegram.text = "Войти через Telegram"
        loginLink = null
        loginCode.visibility = View.GONE
        loginSub.text = "Получи код и отправь его нашему боту — аккаунт привяжется, серверы по подписке появятся в списке"
        if (Sx.api.isBlank()) showLoginError("Сервер не настроен в этой сборке")
    }

    private fun showLoginError(msg: String) {
        loginError.text = msg
        loginError.visibility = View.VISIBLE
    }

    private fun doTelegram() {
        loginError.visibility = View.GONE
        loginJob?.cancel()
        btnTelegram.isEnabled = false
        btnTelegram.text = "Подключаюсь…"
        loginJob = lifecycleScope.launch {
            try {
                val st = withContext(Dispatchers.IO) { Api.post("/api/tg_start", JSONObject()) }
                if (!st.optBoolean("ok")) {
                    showLoginError(loginMessage(st.optString("error")) )
                    prepareLogin()
                    return@launch
                }
                val code = st.getString("code")
                loginLink = st.optString("link").ifEmpty { null }
                loginCode.text = code.chunked(4).joinToString(" ")
                loginCode.visibility = View.VISIBLE
                btnTelegram.isEnabled = true
                btnTelegram.text = "Открыть бота"
                loginSub.text = "Отправь этот код боту @${st.optString("bot")} (кнопка «Войти в приложение») или просто нажми «Открыть бота». Приложение войдёт само"
                repeat(200) {
                    delay(1500)
                    val r = withContext(Dispatchers.IO) {
                        runCatching { Api.post("/api/tg_poll", JSONObject().put("code", code)) }.getOrNull()
                    } ?: return@repeat
                    when {
                        r.optBoolean("ok") && !r.optBoolean("pending") -> {
                            finishLogin(r)
                            return@launch
                        }
                        !r.optBoolean("ok") -> {
                            showLoginError("Ссылка устарела, нажми кнопку ещё раз")
                            prepareLogin()
                            return@launch
                        }
                    }
                }
                showLoginError("Не дождались подтверждения, попробуй ещё раз")
                prepareLogin()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                showLoginError("Нет связи с сервером: ${e.javaClass.simpleName} ${e.message ?: ""}".trim() )
                prepareLogin()
            }
        }
    }

    private fun loginMessage(code: String) = when (code) {
        "no_server" -> "Сервер не настроен в этой сборке"
        "rate_limit" -> "Слишком много попыток, подожди минуту"
        else -> "Ошибка сервера: $code"
    }

    private fun finishLogin(r: JSONObject) {
        prefs().edit()
            .putString("user", r.getString("username"))
            .putString("token", r.getString("token"))
            .putString("bot", r.optString("bot"))
            .apply()
        lifecycleScope.launch {
            val c = withContext(Dispatchers.IO) { runCatching { Api.post("/api/config", creds()) }.getOrNull() }
            if (c != null) { saveSub(c); if (c.optBoolean("ok")) runCatching { saveConn(c) } else if (c.optString("error") == "no_subscription") showNoSub() }
            closeLogin()
            showTab(1)
        }
    }

    // ───────────────────────── DNS ─────────────────────────

    private fun dnsName() = when (prefs().getString("dns", "comss")) {
        "comss" -> "Comss.one"
        "cf" -> "Cloudflare"
        "google" -> "Google"
        else -> "свой"
    }

    private fun pickDns() {
        val ids = listOf("comss", "cf", "google", "custom")
        val names = arrayOf("Comss.one", "Cloudflare", "Google", "Свой адрес…")
        AlertDialog.Builder(this)
            .setTitle("DNS-сервер")
            .setItems(names) { _, i ->
                if (ids[i] != "custom") {
                    prefs().edit().putString("dns", ids[i]).apply()
                    renderSettings()
                    return@setItems
                }
                val input = android.widget.EditText(this).apply {
                    hint = "IP-адрес или https://…/dns-query"
                    setSingleLine()
                    setText(prefs().getString("dns_custom", ""))
                    setPadding(48, 32, 48, 32)
                }
                AlertDialog.Builder(this)
                    .setTitle("Свой DNS")
                    .setView(input)
                    .setPositiveButton("Сохранить") { _, _ ->
                        val v = input.text.toString().trim()
                        if (v.isNotEmpty()) {
                            prefs().edit().putString("dns", "custom").putString("dns_custom", v).apply()
                            renderSettings()
                        }
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
            }
            .show()
    }

}
