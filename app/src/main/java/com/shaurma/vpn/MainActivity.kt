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
    private lateinit var upTotal: TextView
    private lateinit var downTotal: TextView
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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(when (getSharedPreferences("vpn", MODE_PRIVATE).getInt("night", 0)) {
            1 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            2 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        })
        super.onCreate(savedInstanceState)
        Theme.refresh(this)
        Md.refresh(this)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)
        val rootView = findViewById<View>(R.id.root)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, ins ->
            val b = ins.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, b.top, 0, b.bottom)
            ins
        }

        tabHome = findViewById(R.id.tabHome)
        tabServers = findViewById(R.id.tabServers)
        tabSettings = findViewById(R.id.tabSettings)
        loginScreen = findViewById(R.id.loginScreen)
        statusText = findViewById(R.id.statusText)
        timerText = findViewById(R.id.timerText)
        upText = findViewById(R.id.upText)
        downText = findViewById(R.id.downText)
        statsRow = findViewById(R.id.statsRow)
        upTotal = findViewById(R.id.upTotal)
        downTotal = findViewById(R.id.downTotal)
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
        askNotifications()

        setupAnimators()
        applyTheme()
        findViewById<View>(R.id.titleText).setOnClickListener { titleTap() }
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
            v.background = if (k == i) Ui.sel(this, 20f) else null
            val col = if (k == i) Ui.onTonal() else Ui.variant()
            v.setTextColor(col)
            val ic = androidx.core.content.ContextCompat.getDrawable(this, listOf(R.drawable.ic_home, R.drawable.ic_servers, R.drawable.ic_settings)[k])!!.mutate()
            ic.setTint(col)
            v.setCompoundDrawablesWithIntrinsicBounds(null, ic, null, null)
            v.compoundDrawablePadding = dp(2)
            v.setPadding(0, dp(8), 0, dp(6))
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
        curServer.text = (Store.srv(sel ?: cur?.links?.firstOrNull() ?: "")?.name ?: "") .let { if (it.isEmpty()) "" else it }
        curServer.setTextColor(Ui.accent())
        homeList.removeAllViews()
        if (cur != null) homeList.addView(providerCard(cur, sel)) else homeList.addView(loginCard())
        serversList.removeAllViews()
        ps.forEach { serversList.addView(providerCard(it, sel)) }
        if (ps.isEmpty()) serversList.addView(loginCard())
        findViewById<TextView>(R.id.serversSub).text = "${ps.sumOf { it.links.size }} серверов"
        if (tab == 2) renderSettings()
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun chip(icon: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon); setColorFilter(0xCCFFFFFF.toInt()); setPadding(dp(11), dp(11), dp(11), dp(11))
        background = Ui.card(context, 21f)
        layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun loginCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        background = Ui.card(context)
        setPadding(dp(18), dp(24), dp(18), dp(20))
        addView(text("Серверы появятся после входа", 17f, Ui.on(), true).apply { gravity = Gravity.CENTER })
        addView(text("Войди через Telegram и получи подписку в нашем боте", 14f, Ui.variant()).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(16)) })
        addView(text("Войти через Telegram", 17f, Ui.onAccent(), true).apply {
            gravity = Gravity.CENTER; background = Ui.pill(context, 27f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(54))
            setOnClickListener { openLogin() }
        })
    }

    private fun providerCard(p: Provider, sel: String?): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.card(context)
            setPadding(dp(14), dp(14), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(text(p.name, 19f, Ui.on(), false).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); setPadding(dp(4), 0, 0, 0) })
        head.addView(chip(R.drawable.ic_refresh) { refreshProvider(p) })
        head.addView(chip(R.drawable.ic_speed) { pingAll(p) })
        head.addView(chip(R.drawable.ic_more) { providerMenu(p) })
        card.addView(head)
        val info = when {
            p.kind == "shaurma" -> "Подписка: " + subSummary()
            p.kind == "sub" -> "Подписка по ссылке · обновлено " + SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(p.updated))
            else -> "Добавлено вручную"
        }
        card.addView(text(info, 13f, Ui.variant()).apply { setPadding(dp(4), dp(8), 0, dp(10)) })
        p.links.mapNotNull { Store.srv(it) }.forEach { s ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(12), dp(10))
                if (s.link == sel) background = Ui.sel(context, 20f)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) }
                setOnClickListener {
                    Store.select(this@MainActivity, s.link)
                    renderAll()
                    if (vpnState != VpnController.State.OFF) Toast.makeText(this@MainActivity, "Переподключись, чтобы сменить сервер", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(ImageView(this).apply { setImageResource(R.drawable.shaurma); setPadding(dp(8), dp(6), dp(8), dp(6)); background = Ui.card(this@MainActivity, 14f); layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)) })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) } }
            col.addView(text(s.name, 17f, Ui.on()))
            col.addView(text("VLESS · ${s.net} · ${s.sec}", 13f, Ui.variant()))
            row.addView(col)
            pings[s.link]?.let { ms ->
                row.addView(text(if (ms < 0) "×" else "$ms мс", 13f, if (ms < 0) Ui.onDanger() else Ui.accent()))
            }
            card.addView(row)
        }
        return card
    }

    private fun refreshProvider(p: Provider) {
        when (p.kind) {
            "shaurma" -> lifecycleScope.launch {
                try {
                    val r = withContext(Dispatchers.IO) { Api.post("/api/config", creds()) }
                    saveSub(r)
                    if (r.optBoolean("ok")) saveConn(r)
                    else if (r.optString("error") == "no_subscription") { prefs().edit().remove("links").apply(); showNoSub() }
                    renderAll()
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Нет связи с сервером", Toast.LENGTH_SHORT).show()
                }
            }
            else -> {}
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
        AlertDialog.Builder(this).setTitle(p.name).setItems(arrayOf("Выйти из аккаунта")) { _, _ -> logout() }.show()
    }

    // ───────────────────────── настройки ─────────────────────────

    private fun settingsRow(title: String, value: String, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = Ui.card(context)
        setPadding(dp(18), dp(18), dp(18), dp(18))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        addView(text(title, 17f, Ui.on()).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        addView(text(value, 14f, Ui.variant()))
        setOnClickListener { onClick() }
    }

    private var tapCount = 0
    private var tapAt = 0L

    private fun titleTap() {
        val now = System.currentTimeMillis()
        tapCount = if (now - tapAt < 1500) tapCount + 1 else 1
        tapAt = now
        if (tapCount >= 7) {
            tapCount = 0
            val on = !prefs().getBoolean("egg_unlocked", false)
            prefs().edit().putBoolean("egg_unlocked", on).apply()
            Toast.makeText(this, if (on) "Открыта пасхалка: «Недрочабрь мод» — в настройках" else "Пасхалка спрятана", Toast.LENGTH_LONG).show()
            if (tab == 2) renderSettings()
        }
    }

    private fun askNotifications() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) return
        if (prefs().getBoolean("notif_asked", false)) return
        prefs().edit().putBoolean("notif_asked", true).apply()
        notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Применяет тему к постоянным элементам и фону. */
    private fun applyTheme() {
        Theme.refresh(this)
        Md.refresh(this)
        val egg = Theme.egg
        findViewById<View>(R.id.rootFrame).setBackgroundColor(Ui.bg())
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(if (egg) 0xFF05080F.toInt() else Md.surface))
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).let {
            it.isAppearanceLightStatusBars = !egg && !Md.dark
            it.isAppearanceLightNavigationBars = !egg && !Md.dark
        }
        findViewById<View>(R.id.aurora).visibility = if (egg) View.VISIBLE else View.GONE
        findViewById<View>(R.id.nav).background = Ui.nav(this)
        findViewById<View>(R.id.buttonHolder).background =
            if (egg) Glass.card(this, 200f) else android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Md.surfaceHigh) }
        ringOn.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(if (egg) 0x227CF0C8 else Md.primaryContainer)
            setStroke(dp(5), if (egg) 0xCC7CF0C8.toInt() else Md.primary)
        }
        for (v in listOf(pulse1, pulse2)) v.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(Color.TRANSPARENT); setStroke(dp(3), if (egg) 0xFF7CF0C8.toInt() else Md.primary)
        }
        findViewById<View>(R.id.btnBot).background = Ui.tonal(this, 23f)
        (findViewById<View>(R.id.btnBot) as ImageView).setColorFilter(Ui.onTonal())
        findViewById<View>(R.id.loginCode).background = Ui.card(this, 20f)
        findViewById<TextView>(R.id.loginCode).setTextColor(Ui.on())
        btnTelegram.background = Ui.pill(this, 28f)
        btnTelegram.setTextColor(Ui.onAccent())
        findViewById<View>(R.id.upCard).background = Ui.card(this, 20f)
        findViewById<View>(R.id.downCard).background = Ui.card(this, 20f)
        for (id in listOf(R.id.titleText, R.id.upText, R.id.downText, R.id.serversTitle, R.id.loginTitle)) findViewById<TextView>(id).setTextColor(Ui.on())
        for (id in listOf(R.id.timerText, R.id.upTotal, R.id.downTotal, R.id.lblProvider, R.id.serversSub, R.id.loginSub, R.id.loginBack)) findViewById<TextView>(id).setTextColor(Ui.variant())
        findViewById<View>(R.id.loginScreen).setBackgroundColor(Ui.bg().let { if (egg) 0xE6070A12.toInt() else it })
        val vb = findViewById<VideoBg>(R.id.videoBg)
        val scrim = findViewById<View>(R.id.scrim)
        if (egg) {
            vb.visibility = View.VISIBLE; scrim.visibility = View.VISIBLE
            vb.play("ng${Theme.girl}")
        } else {
            vb.stop(); vb.visibility = View.GONE; scrim.visibility = View.GONE
        }
        if (::tabHome.isInitialized) { applyState(vpnState); showTab(tab) }
    }

    private fun sectionTitle(t: String) = text(t, 14f, Ui.accent()).apply {
        setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(dp(8), dp(18), 0, dp(8))
    }

    private fun seedChips() = android.widget.HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(10)) }
        val cur = prefs().getInt("hue", 22)
        Md.seeds.forEach { (name, hue) ->
            val h = hue
            row.addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(dp(14), dp(12), dp(14), dp(10))
                background = if (cur == h) Ui.sel(context, 20f) else Ui.card(context, 20f)
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }
                addView(View(context).apply {
                    background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Color.HSVToColor(floatArrayOf(h.toFloat(), 0.65f, 0.95f))) }
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                })
                addView(text(name, 12f, if (cur == h) Ui.onTonal() else Ui.on()).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
                setOnClickListener {
                    prefs().edit().putInt("hue", h).putBoolean("dynamic", false).putBoolean("egg", false).apply()
                    applyTheme(); renderAll()
                }
            })
        }
        addView(row)
    }

    private fun renderSettings() {
        settingsList.removeAllViews()
        settingsList.addView(text("Настройки", 30f, Ui.on(), true).apply { setPadding(dp(6), 0, 0, dp(14)) })
        if (loggedIn()) {
            settingsList.addView(settingsRow("Аккаунт", prefs().getString("user", "") ?: "") { logout() })
            settingsList.addView(settingsRow("Подписка", subSummary()) { openBot() })
            settingsList.addView(settingsRow("Купить / продлить", "в боте") { openBot() })
        } else {
            settingsList.addView(settingsRow("Аккаунт Шаурмы", "Войти через Telegram") { openLogin() })
        }
        settingsList.addView(sectionTitle("Оформление"))
        settingsList.addView(settingsRow("Тема", listOf("как в системе", "светлая", "тёмная")[prefs().getInt("night", 0)]) {
            prefs().edit().putInt("night", (prefs().getInt("night", 0) + 1) % 3).putBoolean("egg", false).apply()
            recreate()
        })
        if (Md.dynamicAvailable()) settingsList.addView(settingsRow("Цвета системы (Material You)", if (prefs().getBoolean("dynamic", true) && !Theme.egg) "вкл" else "выкл") {
            prefs().edit().putBoolean("dynamic", !prefs().getBoolean("dynamic", true)).putBoolean("egg", false).apply()
            applyTheme(); renderAll()
        })
        if (!Md.dynamicAvailable() || !prefs().getBoolean("dynamic", true)) {
            settingsList.addView(text("Цвет акцента", 14f, Ui.variant()).apply { setPadding(dp(8), dp(4), 0, dp(6)) })
            settingsList.addView(seedChips())
        }
        if (prefs().getBoolean("egg_unlocked", false)) {
            settingsList.addView(settingsRow("Недрочабрь мод", if (Theme.egg) "вкл" else "выкл") {
                prefs().edit().putBoolean("egg", !Theme.egg).apply(); applyTheme(); renderAll()
            })
            if (Theme.egg) settingsList.addView(settingsRow("Героиня", listOf("случайная", "1", "2", "3")[prefs().getInt("girl", 0)]) {
                prefs().edit().putInt("girl", (prefs().getInt("girl", 0) + 1) % 4).apply(); applyTheme(); renderAll()
            })
        }
        settingsList.addView(sectionTitle("Подключение"))
        settingsList.addView(settingsRow("Режим", when (prefs().getString("mode", "all")) {
            "tg" -> "только Telegram"; else -> "все приложения" }) {
            val next = if (prefs().getString("mode", "all") == "all") "tg" else "all"
            prefs().edit().putString("mode", next).apply()
            renderSettings()
            if (vpnState != VpnController.State.OFF) Toast.makeText(this, "Переподключи VPN, чтобы режим применился", Toast.LENGTH_LONG).show()
        })
        settingsList.addView(settingsRow("Логи туннеля", "открыть") { showLogs() })
        settingsList.addView(settingsRow("О приложении", "Шаурма VPN") {
            AlertDialog.Builder(this).setTitle("Шаурма VPN").setMessage("Клиент Шаурма VPN").setPositiveButton("Ок", null).show()
        })
        settingsList.addView(text("Сбросить настройки", 17f, Ui.onDanger(), true).apply {
            gravity = Gravity.CENTER; background = Ui.danger(context, 28f)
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
        val tv = text(VpnController.dump().ifEmpty { "Журнал пуст" }, 12f, Ui.on()).apply { setPadding(dp(18), dp(12), dp(18), dp(12)); setTextIsSelectable(true) }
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
                setStatus(R.string.status_off, Ui.variant())
                setActive(false)
                stopSpin()
                stopTimer()
            }
            VpnController.State.CONNECTING -> {
                setStatus(R.string.status_connecting, Ui.on())
                setActive(true)
                startSpin()
            }
            VpnController.State.ON -> {
                setStatus(R.string.status_on, Ui.accent())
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

    private fun size(b: Long): String = when {
        b >= 1L shl 30 -> String.format("%.2f GB", b / 1073741824.0)
        b >= 1L shl 20 -> String.format("%.1f MB", b / 1048576.0)
        b >= 1024 -> String.format("%.0f KB", b / 1024.0)
        else -> "$b B"
    }

    private fun startTimer() {
        timerJob?.cancel()
        statsRow.visibility = View.VISIBLE
        timerText.visibility = View.VISIBLE
        val since = VpnController.connectedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
        timerJob = lifecycleScope.launch {
            var last = VpnController.bytesFn?.invoke() ?: longArrayOf(0, 0)
            while (isActive) {
                val sec = (System.currentTimeMillis() - since) / 1000
                timerText.text = if (sec >= 3600) String.format("%d:%02d:%02d", sec / 3600, sec % 3600 / 60, sec % 60) else String.format("%02d:%02d", sec / 60, sec % 60)
                val now = VpnController.bytesFn?.invoke() ?: last
                upText.text = "↑ " + speed((now[0] - last[0]).coerceAtLeast(0))
                downText.text = "↓ " + speed((now[1] - last[1]).coerceAtLeast(0))
                upTotal.text = size(now[0]); downTotal.text = size(now[1])
                last = now
                delay(1000)
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
        statsRow.visibility = View.GONE
        timerText.visibility = View.INVISIBLE
    }

    // ───────────────────────── подключение ─────────────────────────

    private fun onToggle() {
        if (vpnState != VpnController.State.OFF) {
            startService(Intent(this, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_DISCONNECT))
            return
        }
        if (fetching) return
        fetching = true
        setStatus(R.string.status_connecting, Ui.on())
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
                    Toast.makeText(this@MainActivity, "Сначала войди через Telegram", Toast.LENGTH_LONG).show()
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
}
