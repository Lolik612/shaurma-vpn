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
    private lateinit var tabStats: View
    private lateinit var statsList: LinearLayout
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
    private var bottomInset = 0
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
    private var autoTried = false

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

    /** Это не наша сборка (ключ подписи другой) — работать не даём, отправляем за официальной версией. */
    private fun showUnofficial() {
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.BLACK))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
            layoutParams = LinearLayout.LayoutParams(-1, -1)
        }
        box.addView(ImageView(this).apply {
            setImageResource(R.drawable.shaurma)
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(90))
        })
        box.addView(TextView(this).apply {
            text = "Это неофициальная версия"
            textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(20), 0, dp(8))
        })
        box.addView(TextView(this).apply {
            text = "Приложение подписано не тем ключом, которым подписывает Шаурма VPN. " +
                "Удали его и установи заново из официального бота."
            textSize = 15f; setTextColor(0xFFB4BACB.toInt()); gravity = Gravity.CENTER
        })
        box.addView(TextView(this).apply {
            text = "Открыть бота"
            textSize = 16f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(28).toFloat(); setColor(0xFFFFB26B.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(-2, dp(52)).apply { topMargin = dp(28) }
            setPadding(dp(28), 0, dp(28), 0)
            setOnClickListener {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Sx.d(BuildConfig.BOT_ENC)))) }
            }
        })
        setContentView(box)
    }

    /** Версия устарела (новая лежит на GitHub) — просим обновиться через бота, дальше не пускаем. */
    private fun showOutdated() {
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.BLACK))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
            layoutParams = LinearLayout.LayoutParams(-1, -1)
        }
        box.addView(ImageView(this).apply {
            setImageResource(R.drawable.shaurma)
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(90))
        })
        box.addView(TextView(this).apply {
            text = "Вышло обновление"
            textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(20), 0, dp(8))
        })
        box.addView(TextView(this).apply {
            text = "Эта версия Шаурма VPN устарела. Обнови приложение через бота, чтобы продолжить пользоваться."
            textSize = 15f; setTextColor(0xFFB4BACB.toInt()); gravity = Gravity.CENTER
        })
        box.addView(TextView(this).apply {
            text = "Открыть бота"
            textSize = 16f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(28).toFloat(); setColor(0xFFFFB26B.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(-2, dp(52)).apply { topMargin = dp(28) }
            setPadding(dp(28), 0, dp(28), 0)
            setOnClickListener {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Sx.d(BuildConfig.BOT_ENC)))) }
            }
        })
        setContentView(box)
    }

    /** Фоном сверяем версию с последним релизом на GitHub; если устарели — блокируем экраном выше. Сеть недоступна/сбой — молчим. */
    private fun checkUpdate() {
        lifecycleScope.launch {
            val latest = withContext(Dispatchers.IO) { runCatching { Api.latestVersion() }.getOrNull() }
            if (latest != null && latest > BuildConfig.VERSION_CODE) showOutdated()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Guard.check(this)) { showUnofficial(); return }
        checkUpdate()
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
            if (Md.currentId(this) == "system") androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            else if (Md.isDarkScheme(this)) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO)
        Theme.refresh(this)
        Md.refresh(this)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)
        val rootView = findViewById<View>(R.id.root)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, ins ->
            val b = ins.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, b.top, 0, 0)
            bottomInset = b.bottom
            if (::tabHome.isInitialized) buildNav()
            ins
        }

        tabHome = findViewById(R.id.tabHome)
        tabServers = findViewById(R.id.tabServers)
        tabSettings = findViewById(R.id.tabSettings)
        tabStats = findViewById(R.id.tabStats)
        statsList = findViewById(R.id.statsList)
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
        serversList = findViewById(R.id.serversList)
        settingsList = findViewById(R.id.settingsList)
        askNotifications()
        scaleXml(findViewById(R.id.rootFrame))

        setupAnimators()
        applyTheme()
        findViewById<View>(R.id.titleText).setOnClickListener { titleTap() }
        onBackPressedDispatcher.addCallback(this, backCallback)

        buttonHolder.setOnClickListener { onToggle() }
        findViewById<View>(R.id.btnBot).setOnClickListener { openBot() }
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
        if (tab == 3) loadStats()
        if (!autoTried && loggedIn() && prefs().getBoolean("autoconnect", false) && vpnState == VpnController.State.OFF) {
            autoTried = true
            if (VpnService.prepare(this) == null) runCatching { startVpn() }
        }
    }

    // ───────────────────────── вкладки ─────────────────────────

    private fun showTab(i: Int) {
        tab = i
        loginScreen.visibility = View.GONE
        tabHome.visibility = if (i == 0) View.VISIBLE else View.GONE
        tabServers.visibility = if (i == 1) View.VISIBLE else View.GONE
        tabSettings.visibility = if (i == 2) View.VISIBLE else View.GONE
        tabStats.visibility = if (i == 3) View.VISIBLE else View.GONE
        buildNav()
        backCallback.isEnabled = i != 0
        renderAll()
        if (i == 3) loadStats()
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
        serversList.removeAllViews()
        val sel = Store.selected(this)
        ps.forEach { serversList.addView(providerCard(it, sel)) }
        if (ps.isEmpty()) serversList.addView(if (loggedIn()) noSubCard() else loginCard())
        findViewById<TextView>(R.id.serversSub).text = "${ps.sumOf { it.links.size }} серверов"
        curServer.visibility = View.GONE
        renderHome(ps, sel)
        if (tab == 2) renderSettings()
        if (tab == 3) renderStats()
    }

    private fun gbFmt(v: Double) = String.format(Locale.getDefault(), if (v >= 100) "%.0f" else "%.1f", v)

    /** Короткая главная: выбранная локация и остаток трафика. */
    private fun renderHome(ps: List<Provider>, sel: String?) {
        // sel — последний выбранный ключ, мог устареть (сервер забрали/список сменился) — берём, только если он всё ещё доступен
        val allLinks = ps.flatMap { it.links }
        val s = Store.srv(sel?.takeIf { it in allLinks } ?: ps.firstOrNull()?.links?.firstOrNull() ?: "")
        val in_ = loggedIn()
        val loc = findViewById<View>(R.id.locCard)
        loc.background = Ui.cardClick(this, 24f)
        loc.setOnClickListener { if (s != null) showTab(1) else if (in_) openBot() else openLogin() }
        findViewById<ImageView>(R.id.locIcon).apply { background = Ui.tonal(this@MainActivity); setColorFilter(Ui.onTonal()) }
        findViewById<ImageView>(R.id.locArrow).setColorFilter(Ui.variant())
        findViewById<TextView>(R.id.locName).apply { text = s?.name ?: (if (in_) "Нет подписки" else "Войти через Telegram"); setTextColor(Ui.on()) }
        findViewById<TextView>(R.id.locSub).apply {
            val ms = s?.let { pings[it.link] }
            text = when { s != null -> "VLESS · ${s.net}" + (if (ms != null && ms >= 0) " · $ms мс" else "") + " · сменить"
                in_ -> "Нажми, чтобы открыть бота и получить доступ"
                else -> "Серверы появятся после входа" }
            setTextColor(Ui.variant())
        }
        val traf = findViewById<View>(R.id.trafCard)
        if (!loggedIn()) { traf.visibility = View.GONE; return }
        traf.visibility = View.VISIBLE
        traf.background = Ui.card(this, 24f)
        val gb = prefs().getFloat("gb", 0f).toDouble()
        val used = prefs().getFloat("used", 0f).toDouble()
        val left = findViewById<TextView>(R.id.trafLeft).apply { setTextColor(Ui.on()) }
        val right = findViewById<TextView>(R.id.trafRight).apply { setTextColor(Ui.variant()) }
        val frac: Float
        if (gb > 0) {
            val rest = (gb - used).coerceAtLeast(0.0)
            left.text = "Осталось ${gbFmt(rest)} ГБ"; right.text = "из ${gbFmt(gb)} ГБ"
            frac = (rest / gb).toFloat().coerceIn(0f, 1f)
        } else {
            left.text = if (prefs().getBoolean("active", false)) "Трафик без ограничений" else "Подписка не активна"
            right.text = if (prefs().getBoolean("active", false)) "∞" else ""
            frac = if (prefs().getBoolean("active", false)) 1f else 0f
        }
        val fill = findViewById<View>(R.id.trafFill); val rest = findViewById<View>(R.id.trafRest)
        fill.background = Ui.shape(this, 8f, Ui.accent())
        rest.background = null
        findViewById<View>(R.id.trafBar).background = Ui.shape(this, 8f, if (Theme.glassUi) 0x26FFFFFF else Md.surfaceHigh)
        (fill.layoutParams as LinearLayout.LayoutParams).weight = frac
        (rest.layoutParams as LinearLayout.LayoutParams).weight = 1f - frac
        fill.requestLayout()
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size * Md.fs; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun chip(icon: Int, onClick: () -> Unit) = Ui.iconBtn(this, icon, 40, onClick).apply {
        (layoutParams as LinearLayout.LayoutParams).marginStart = dp(8)
    }

    private fun scaleXml(v: View) {
        if (v is TextView && Md.fs != 1f) v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, v.textSize * Md.fs)
        if (v is ViewGroup) for (i in 0 until v.childCount) scaleXml(v.getChildAt(i))
    }

    private val navIcons = listOf(R.drawable.ic_home, R.drawable.ic_servers, R.drawable.ic_speed, R.drawable.ic_settings)
    private val navNames = listOf("Главная", "Серверы", "Статистика", "Настройки")
    private val navTabs = listOf(0, 1, 3, 2)

    /** Навигация Material 3: плашка-индикатор под иконкой выбранного пункта. */
    private fun buildNav() {
        val nav = findViewById<LinearLayout>(R.id.nav)
        nav.removeAllViews()
        nav.background = Ui.nav(this)
        (nav.layoutParams as ViewGroup.MarginLayoutParams).apply {
            if (Theme.glassUi) { setMargins(dp(16), 0, dp(16), dp(10) + bottomInset); nav.setPadding(0, 0, 0, 0) }
            else { setMargins(0, 0, 0, 0); nav.setPadding(0, 0, 0, bottomInset) }
            nav.layoutParams = this
        }
        val labels = prefs().getBoolean("navlabels", true)
        navNames.forEachIndexed { k, n ->
            val on = navTabs[k] == tab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, -1, 1f)
                setPadding(0, dp(12), 0, dp(if (labels) 12 else 16))
                setOnClickListener { showTab(navTabs[k]) }
            }
            val ind = android.widget.FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(64), dp(32))
                background = if (on) Ui.indicator(this@MainActivity) else null
            }
            ind.addView(ImageView(this).apply {
                setImageResource(navIcons[k]); setColorFilter(if (on) Ui.onTonal() else Ui.variant())
                layoutParams = android.widget.FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
            })
            item.addView(ind)
            if (labels) item.addView(text(n, 12f, if (on) Ui.on() else Ui.variant(), on).apply { gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER; setPadding(0, dp(4), 0, 0) })
            nav.addView(item)
        }
    }

    private fun loginCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        background = Ui.card(context, 28f)
        setPadding(Ui.pad(context, 20), Ui.pad(context, 28), Ui.pad(context, 20), Ui.pad(context, 24))
        addView(text("Серверы появятся после входа", 18f, Ui.on(), true).apply { gravity = Gravity.CENTER })
        addView(text("Войди через Telegram и получи подписку в нашем боте", 14f, Ui.variant()).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(20)) })
        addView(text("Войти через Telegram", 16f, Ui.onAccent(), true).apply {
            gravity = Gravity.CENTER; background = Ui.pill(context)
            layoutParams = LinearLayout.LayoutParams(-1, dp(56))
            setOnClickListener { openLogin() }
        })
    }

    /** Показывается, когда вход уже выполнен, но подписки/триала ещё нет — не путать с экраном входа. */
    private fun noSubCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        background = Ui.card(context, 28f)
        setPadding(Ui.pad(context, 20), Ui.pad(context, 28), Ui.pad(context, 20), Ui.pad(context, 24))
        addView(text("Подписка пока не активна", 18f, Ui.on(), true).apply { gravity = Gravity.CENTER })
        addView(text("Возьми бесплатные 3 дня или купи подписку в нашем боте", 14f, Ui.variant()).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(20)) })
        addView(text("Открыть бота", 16f, Ui.onAccent(), true).apply {
            gravity = Gravity.CENTER; background = Ui.pill(context)
            layoutParams = LinearLayout.LayoutParams(-1, dp(56))
            setOnClickListener { openBot() }
        })
    }

    private fun providerCard(p: Provider, sel: String?): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.card(context, 28f)
            setPadding(Ui.pad(context, 16), Ui.pad(context, 16), Ui.pad(context, 16), Ui.pad(context, 10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(text(p.name, 20f, Ui.on(), false).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); setPadding(dp(4), 0, 0, 0) })
        head.addView(chip(R.drawable.ic_refresh) { refreshProvider(p) })
        head.addView(chip(R.drawable.ic_speed) { pingAll(p) })
        head.addView(chip(R.drawable.ic_more) { providerMenu(p) })
        card.addView(head)
        val info = when {
            p.kind == "shaurma" -> "Подписка: " + subSummary()
            p.kind == "sub" -> "Подписка по ссылке · обновлено " + SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(p.updated))
            else -> "Добавлено вручную"
        }
        card.addView(text(info, 13f, Ui.variant()).apply { setPadding(dp(4), dp(8), 0, dp(12)) })
        p.links.mapNotNull { Store.srv(it) }.forEach { s ->
            val on = s.link == sel
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(Ui.pad(context, 10), Ui.pad(context, 10), Ui.pad(context, 14), Ui.pad(context, 10))
                background = if (on) Ui.sel(context, 20f) else Ui.ripple(context, android.graphics.drawable.ColorDrawable(0), 20f)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) }
                setOnClickListener {
                    Store.select(this@MainActivity, s.link)
                    renderAll()
                    if (vpnState != VpnController.State.OFF) Toast.makeText(this@MainActivity, "Переподключись, чтобы сменить сервер", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(ImageView(this).apply {
                setImageResource(R.drawable.shaurma); setPadding(dp(8), dp(6), dp(8), dp(6))
                background = if (on) Ui.card(this@MainActivity, 14f) else Ui.tonalRound(this@MainActivity, 14f)
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) } }
            col.addView(text(s.name, 16f, if (on) Ui.onTonal() else Ui.on()))
            col.addView(text("VLESS · ${s.net} · ${s.sec}", 13f, Ui.variant()))
            row.addView(col)
            pings[s.link]?.let { ms ->
                row.addView(text(if (ms < 0) "×" else "$ms мс", 13f, if (ms < 0) Ui.onDanger() else Ui.accent()).apply { setPadding(dp(8), 0, 0, 0) })
            }
            if (on) row.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_check); setColorFilter(Ui.onTonal())
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginStart = dp(8) }
            })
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
                    else if (r.optString("error") == "no_subscription") { prefs().edit().remove("links").remove("servers").apply(); showNoSub() }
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
        Dlg.show(this, p.name, "Что сделать с аккаунтом?", pos = "Выйти", onPos = { logout() }, neg = "Отмена", danger = true)
    }

    // ───────────────────────── настройки ─────────────────────────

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
        val gl = Theme.glassUi
        findViewById<View>(R.id.rootFrame).setBackgroundColor(Ui.bg())
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(if (egg) 0xFF05080F.toInt() else Md.surface))
        if (gl) window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Theme.base))
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).let {
            it.isAppearanceLightStatusBars = !gl && !Md.dark
            it.isAppearanceLightNavigationBars = !gl && !Md.dark
        }
        findViewById<View>(R.id.aurora).visibility = if (gl) View.VISIBLE else View.GONE
        findViewById<View>(R.id.aurora).invalidate()
        val sq = Md.squareBtn
        fun blob(color: Int, stroke: Int, w: Int) = android.graphics.drawable.GradientDrawable().apply {
            if (sq) cornerRadius = dp(72).toFloat() else shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(color); if (w > 0) setStroke(w, stroke)
        }
        buttonHolder.background = if (gl) Glass.card(this, if (sq) 72f else 200f) else blob(Md.surfaceHigh, Md.outlineVariant, dp(2))
        ringOn.background = blob(if (egg) 0x227CF0C8 else if (gl) (Md.primary and 0xFFFFFF) or 0x22000000 else Md.primaryContainer, if (egg) 0xCC7CF0C8.toInt() else Md.primary, dp(5))
        for (v in listOf(pulse1, pulse2)) v.background = blob(Color.TRANSPARENT, if (egg) 0xFF7CF0C8.toInt() else Md.primary, dp(3))
        findViewById<ImageView>(R.id.btnBot).apply { background = Ui.tonal(this@MainActivity); setColorFilter(Ui.onTonal()) }
        findViewById<View>(R.id.loginCode).background = Ui.card(this, 20f)
        findViewById<TextView>(R.id.loginCode).setTextColor(Ui.on())
        btnTelegram.background = Ui.pill(this)
        btnTelegram.setTextColor(Ui.onAccent())
        for ((card, icon) in listOf(R.id.upCard to R.id.upIcon, R.id.downCard to R.id.downIcon)) {
            findViewById<View>(card).background = Ui.card(this, 20f)
            findViewById<ImageView>(icon).apply { background = Ui.tonal(this@MainActivity); setColorFilter(Ui.onTonal()) }
        }
        for (id in listOf(R.id.titleText, R.id.upText, R.id.downText, R.id.serversTitle, R.id.loginTitle)) findViewById<TextView>(id).setTextColor(Ui.on())
        for (id in listOf(R.id.titleText, R.id.serversTitle)) findViewById<TextView>(id).typeface = Fonts.anime(this)
        for (id in listOf(R.id.timerText, R.id.upTotal, R.id.downTotal, R.id.serversSub, R.id.loginSub)) findViewById<TextView>(id).setTextColor(Ui.variant())
        findViewById<TextView>(R.id.loginBack).apply {
            setTextColor(Ui.accent()); background = Ui.text(this@MainActivity)
            setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(dp(20), dp(10), dp(20), dp(10))
        }
        findViewById<View>(R.id.loginScreen).setBackgroundColor(Ui.bg().let { if (gl) (Theme.base and 0xFFFFFF) or 0xE6000000.toInt() else it })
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

    private fun sectionTitle(t: String) = text(t, 14f, Ui.accent(), true).apply { setPadding(dp(12), dp(20), 0, dp(8)) }

    private fun group(vararg rows: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.card(context, 28f)
        setPadding(0, dp(6), 0, dp(6))
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        rows.forEach { addView(it) }
    }

    private fun chevron() = ImageView(this).apply {
        setImageResource(R.drawable.ic_chevron); setColorFilter(Ui.variant())
        layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
    }

    private fun row(icon: Int, title: String, sub: String?, trailing: View?, onClick: (() -> Unit)?) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(Ui.pad(context, 16), Ui.pad(context, 12), Ui.pad(context, 16), Ui.pad(context, 12))
        if (onClick != null) {
            background = Ui.ripple(context, android.graphics.drawable.ColorDrawable(0), 20f)
            setOnClickListener { onClick() }
        }
        addView(ImageView(context).apply {
            setImageResource(icon); setColorFilter(Ui.onTonal()); setPadding(dp(10), dp(10), dp(10), dp(10))
            background = Ui.circle(if (Theme.egg) 0x22FFFFFF else Md.secondaryContainer)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        })
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(16) } }
        col.addView(text(title, 16f, Ui.on()))
        if (sub != null) col.addView(text(sub, 13f, Ui.variant()))
        addView(col)
        if (trailing != null) addView(trailing)
    }

    private fun switchRow(icon: Int, title: String, sub: String?, key: String, def: Boolean, after: () -> Unit): View {
        val sw = androidx.appcompat.widget.SwitchCompat(this).apply {
            isChecked = prefs().getBoolean(key, def); isClickable = false
            val st = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = android.content.res.ColorStateList(st, intArrayOf(Ui.onAccent(), Ui.variant()))
            trackTintList = android.content.res.ColorStateList(st, intArrayOf(Ui.accent(), if (Theme.egg) 0x33FFFFFF else Md.secondaryContainer))
        }
        return row(icon, title, sub, sw) {
            sw.toggle()
            prefs().edit().putBoolean(key, sw.isChecked).apply()
            after()
        }
    }

    /** Сегментированный выбор. */
    private fun segRow(icon: Int, title: String, names: List<String>, values: List<Int>, key: String, def: Int, after: () -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(row(icon, title, null, null, null))
        val cur = prefs().getInt(key, def)
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), 0, dp(16), dp(8))
        }
        names.forEachIndexed { i, n ->
            val on = values[i] == cur
            seg.addView(text(n, 13f, if (on) Ui.onTonal() else Ui.on(), on).apply {
                gravity = Gravity.CENTER; maxLines = 1
                background = if (on) Ui.indicator(context) else Ui.outlinedBtn(context)
                layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { if (i > 0) marginStart = dp(6) }
                setOnClickListener { prefs().edit().putInt(key, values[i]).apply(); after() }
            })
        }
        box.addView(seg)
        return box
    }

    private fun swatch(s: Md.Scheme?): IntArray {
        val sys = s == null
        if (sys && android.os.Build.VERSION.SDK_INT >= 31) return intArrayOf(
            androidx.core.content.ContextCompat.getColor(this, android.R.color.system_neutral1_900),
            androidx.core.content.ContextCompat.getColor(this, android.R.color.system_accent1_200))
        val sc = s ?: Md.schemes[0]
        val h = if (sc.id == "custom") prefs().getInt("hue", 28) else sc.hue
        val prim = Color.HSVToColor(floatArrayOf(h.toFloat(), if (sc.dark) 0.55f else 0.85f, if (sc.dark) 1f else 0.75f))
        val surf = when {
            !sc.dark -> 0xFFF4F1EE.toInt()
            sc.black -> Color.BLACK
            sc.id == "graphite" -> 0xFF181A1F.toInt()
            else -> Color.HSVToColor(floatArrayOf(h.toFloat(), 0.55f, 0.20f))
        }
        return intArrayOf(surf, prim)
    }

    private fun schemePicker(): View {
        val hs = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val rowL = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), dp(10), dp(12), dp(10)) }
        val cur = Md.currentId(this)
        val items = ArrayList<Md.Scheme?>(Md.schemes)
        if (Md.dynamicAvailable()) items.add(null)
        items.forEach { s ->
            val id = s?.id ?: "system"
            val on = id == cur
            val (surf, prim) = swatch(s).let { it[0] to it[1] }
            val ring = if (on) Ui.accent() else if (Theme.egg) 0x55FFFFFF else Md.outlineVariant
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(dp(6), dp(6), dp(6), dp(6))
                background = Ui.ripple(context, android.graphics.drawable.ColorDrawable(0), 16f)
                layoutParams = LinearLayout.LayoutParams(dp(78), -2)
                setOnClickListener {
                    prefs().edit().putString("scheme", id).putBoolean("egg", false).apply()
                    androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                        if (id == "system") androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                        else if (Md.schemes.first { it.id == id }.dark) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                        else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO)
                    applyTheme()
                }
            }
            val fr = android.widget.FrameLayout(this).apply {
                background = Ui.circle(surf).apply { setStroke(dp(if (on) 3 else 1), ring) }
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
            }
            fr.addView(View(this).apply {
                background = Ui.circle(prim)
                layoutParams = android.widget.FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER)
            })
            if (on) fr.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_check); setColorFilter(if (Color.luminance(prim) > 0.5f) Color.BLACK else Color.WHITE)
                setPadding(dp(3), dp(3), dp(3), dp(3))
                layoutParams = android.widget.FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER)
            })
            col.addView(fr)
            col.addView(text(s?.name ?: "Системная", 12f, if (on) Ui.on() else Ui.variant(), on).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0); maxLines = 1 })
            rowL.addView(col)
        }
        hs.addView(rowL)
        return hs
    }

    private fun hueRow(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(row(R.drawable.ic_palette, "Оттенок", "потяни и отпусти", null, null))
        val sb = android.widget.SeekBar(this).apply {
            max = 359; progress = prefs().getInt("hue", 28)
            progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent())
            thumbTintList = android.content.res.ColorStateList.valueOf(Ui.accent())
            setPadding(dp(32), dp(4), dp(32), dp(12))
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, u: Boolean) {}
                override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(s: android.widget.SeekBar?) {
                    val v = s?.progress ?: return
                    window.decorView.post {
                        runCatching { prefs().edit().putInt("hue", v).apply(); applyTheme() }
                    }
                }
            })
        }
        box.addView(sb)
        return box
    }

    private fun resetLook() {
        val e = prefs().edit()
        for (k in listOf("scheme", "hue", "round", "cardstyle", "btnshape", "dense", "fscale", "navlabels", "stats", "anim", "haptic", "egg", "girl")) e.remove(k)
        e.apply()
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES)
        recreate()
    }

    private fun renderSettings() {
        settingsList.removeAllViews()
        settingsList.addView(text("Настройки", 32f, Ui.on(), true).apply { setPadding(dp(8), 0, 0, dp(6)); typeface = Fonts.anime(this@MainActivity) })
        settingsList.addView(sectionTitle("Аккаунт"))
        if (loggedIn()) {
            settingsList.addView(group(
                row(R.drawable.ic_person, "Аккаунт", prefs().getString("user", "") ?: "", chevron()) {
                    Dlg.show(this, "Выйти из аккаунта?", "Серверы пропадут из списка, подписка останется в боте.", pos = "Выйти", onPos = { logout() }, neg = "Отмена", danger = true)
                },
                row(R.drawable.ic_bolt, "Подписка", subSummary(), chevron()) { openBot() },
                row(R.drawable.ic_cart, "Купить / продлить", "в боте", chevron()) { openBot() }
            ))
        } else {
            settingsList.addView(group(row(R.drawable.ic_person, "Аккаунт Шаурмы", "Войти через Telegram", chevron()) { openLogin() }))
        }

        settingsList.addView(sectionTitle("Подключение"))
        val bypassN = (prefs().getStringSet("bypass", emptySet()) ?: emptySet()).size
        settingsList.addView(group(
            switchRow(R.drawable.ic_speed, "Быстрый сервер", "при подключении выбирать с лучшим пингом", "autofast", false) { },
            switchRow(R.drawable.ic_power, "Автоподключение", "включать VPN при запуске приложения", "autoconnect", false) { },
            row(R.drawable.ic_tune, "Приложения мимо VPN", if (bypassN == 0) "все приложения через VPN" else "исключено: $bypassN", chevron()) { pickBypass() },
            row(R.drawable.ic_eye, "Блокировать без VPN", "системная защита от утечки трафика", chevron()) {
                Dlg.show(this, "Блокировка без VPN", "В системных настройках VPN выбери «Шаурма VPN», включи «Постоянная VPN» и «Блокировать подключения без VPN». Тогда трафик не пойдёт мимо туннеля, даже если он оборвётся.",
                    pos = "Открыть настройки", onPos = { runCatching { startActivity(Intent(android.provider.Settings.ACTION_VPN_SETTINGS)) } }, neg = "Отмена")
            }
        ))

        settingsList.addView(sectionTitle("Цветовая схема"))
        val schemeViews = ArrayList<View>()
        schemeViews.add(schemePicker())
        if (Md.currentId(this) == "custom" && !Theme.egg) schemeViews.add(hueRow())
        settingsList.addView(group(*schemeViews.toTypedArray()))

        settingsList.addView(sectionTitle("Форма и размер"))
        settingsList.addView(group(
            segRow(R.drawable.ic_shape, "Скругление углов", listOf("Острые", "Обычные", "Круглые"), listOf(0, 1, 2), "round", 1) { applyTheme() },
            segRow(R.drawable.ic_shape, "Стиль карточек", listOf("Заливка", "Контур"), listOf(0, 1), "cardstyle", 0) { applyTheme() },
            segRow(R.drawable.ic_power, "Кнопка подключения", listOf("Круг", "Квадрат"), listOf(0, 1), "btnshape", 0) { applyTheme() },
            segRow(R.drawable.ic_tune, "Плотность", listOf("Компактно", "Обычно"), listOf(0, 1), "dense", 1) { applyTheme() },
            segRow(R.drawable.ic_text, "Размер текста", listOf("Мелкий", "Обычный", "Крупный", "Огромный"), listOf(90, 100, 115, 130), "fscale", 100) { recreate() }
        ))

        settingsList.addView(sectionTitle("Интерфейс"))
        settingsList.addView(group(
            switchRow(R.drawable.ic_home, "Подписи в меню", null, "navlabels", true) { applyTheme() },
            switchRow(R.drawable.ic_speed, "Статистика на главной", "скорость и трафик", "stats", true) { applyTheme() },
            switchRow(R.drawable.ic_eye, "Жидкое стекло", "полупрозрачные панели", "glass", true) { applyTheme() },
            switchRow(R.drawable.ic_play, "Анимации", "вращение и волны", "anim", true) { applyTheme() },
            switchRow(R.drawable.ic_bolt, "Вибрация", "при нажатии на кнопку", "haptic", true) { }
        ))

        if (prefs().getBoolean("egg_unlocked", false)) {
            settingsList.addView(sectionTitle("Секретное"))
            val eggRows = ArrayList<View>()
            eggRows.add(row(R.drawable.ic_star, "Недрочабрь мод", if (Theme.egg) "вкл" else "выкл", null) {
                prefs().edit().putBoolean("egg", !Theme.egg).apply(); applyTheme()
            })
            if (Theme.egg) eggRows.add(row(R.drawable.ic_eye, "Героиня", listOf("случайная", "1", "2", "3")[prefs().getInt("girl", 0)], null) {
                prefs().edit().putInt("girl", (prefs().getInt("girl", 0) + 1) % 4).apply(); applyTheme()
            })
            settingsList.addView(group(*eggRows.toTypedArray()))
        }

        settingsList.addView(sectionTitle("Прочее"))
        settingsList.addView(group(
            row(R.drawable.ic_log, "Логи туннеля", "открыть и скопировать", chevron()) { showLogs() },
            row(R.drawable.ic_info, "О приложении", "Шаурма VPN", chevron()) {
                Dlg.show(this, "Шаурма VPN", "Клиент Шаурма VPN. Оформление — Material Design 3.", neg = "Ок")
            }
        ))
        settingsList.addView(text("Сбросить оформление", 15f, Ui.onTonal(), true).apply {
            gravity = Gravity.CENTER; background = Ui.tonal(context)
            layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(16) }
            setOnClickListener { resetLook() }
        })
        settingsList.addView(text("Сбросить всё", 15f, Ui.onDanger(), true).apply {
            gravity = Gravity.CENTER; background = Ui.danger(context)
            layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(8); bottomMargin = dp(8) }
            setOnClickListener {
                Dlg.show(this@MainActivity, "Сбросить всё?", "Будут удалены серверы, подписки, вход в аккаунт и настройки.", pos = "Сбросить", onPos = {
                    startService(Intent(this@MainActivity, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_DISCONNECT))
                    prefs().edit().clear().apply(); pings.clear()
                    androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES)
                    recreate()
                }, neg = "Отмена", danger = true)
            }
        })
    }

    /** Выбор приложений, которые ходят мимо VPN (применяется при следующем подключении). */
    private fun pickBypass() {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != packageName }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        val chosen = (prefs().getStringSet("bypass", emptySet()) ?: emptySet()).toMutableSet()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        apps.forEach { (pkg, label) ->
            box.addView(android.widget.CheckBox(this).apply {
                text = label; textSize = 15f; setTextColor(Ui.on()); isChecked = pkg in chosen
                buttonTintList = android.content.res.ColorStateList.valueOf(Ui.accent())
                setOnCheckedChangeListener { _, on -> if (on) chosen.add(pkg) else chosen.remove(pkg) }
            })
        }
        val sv = android.widget.ScrollView(this).apply { addView(box); layoutParams = LinearLayout.LayoutParams(-1, dp(380)) }
        Dlg.show(this, "Приложения мимо VPN", "Отмеченные приложения будут ходить напрямую. Применится при следующем подключении.", view = sv,
            pos = "Сохранить", onPos = {
                prefs().edit().putStringSet("bypass", chosen).apply()
                if (vpnState != VpnController.State.OFF) Toast.makeText(this, "Переподключись, чтобы применить", Toast.LENGTH_SHORT).show()
                renderSettings()
            }, neg = "Отмена")
    }

    private fun showLogs() {
        val tv = text(VpnController.dump().ifEmpty { "Журнал пуст" }, 12f, Ui.on()).apply { setTextIsSelectable(true) }
        val sv = android.widget.ScrollView(this).apply {
            addView(tv); layoutParams = LinearLayout.LayoutParams(-1, dp(320))
            background = Ui.card(context, 16f); setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        Dlg.show(this, "Логи туннеля", view = sv, pos = "Копировать", onPos = {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("log", VpnController.dump()))
            Toast.makeText(this, "Скопировано", Toast.LENGTH_SHORT).show()
        }, neg = "Закрыть")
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
        if (Md.anim) breath.start()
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
        if (active && Md.anim) {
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
            if (!active && Md.anim) {
                if (!breath.isStarted) breath.start()
            } else {
                breath.cancel()
                buttonHolder.scaleX = 1f
                buttonHolder.scaleY = 1f
            }
        }
    }

    private fun startSpin() {
        if (!Md.anim) { if (spin.isStarted) stopSpin(); return }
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
        statsRow.visibility = if (prefs().getBoolean("stats", true)) View.VISIBLE else View.GONE
        timerText.visibility = View.VISIBLE
        val since = VpnController.connectedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
        timerJob = lifecycleScope.launch {
            var last = VpnController.bytesFn?.invoke() ?: longArrayOf(0, 0)
            while (isActive) {
                val sec = (System.currentTimeMillis() - since) / 1000
                timerText.text = if (sec >= 3600) String.format("%d:%02d:%02d", sec / 3600, sec % 3600 / 60, sec % 60) else String.format("%02d:%02d", sec / 60, sec % 60)
                val now = VpnController.bytesFn?.invoke() ?: last
                upText.text = speed((now[0] - last[0]).coerceAtLeast(0))
                downText.text = speed((now[1] - last[1]).coerceAtLeast(0))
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

    // ───────────────────────── статистика ─────────────────────────

    private fun loadStats() {
        renderStats()
        if (!loggedIn()) return
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Api.post("/api/stats", creds()) }.getOrNull() } ?: return@launch
            when {
                r.optBoolean("ok") -> { prefs().edit().putString("stats_json", r.toString()).apply(); saveSub(r); renderAll() }
                r.optString("error") == "bad_token" -> logout()
                r.optString("error") == "banned" -> { logout(); showBanned() }
            }
        }
    }

    private fun durText(sec: Long): String {
        val d = sec / 86400; val h = sec % 86400 / 3600; val m = sec % 3600 / 60
        return when { d > 0 -> "$d д $h ч"; h > 0 -> "$h ч $m мин"; else -> "$m мин" }
    }

    private fun bar(frac: Float): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        background = Ui.shape(context, 8f, if (Theme.glassUi) 0x26FFFFFF else Md.surfaceHigh)
        layoutParams = LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(10) }
        addView(View(context).apply { background = Ui.shape(context, 8f, Ui.accent()); layoutParams = LinearLayout.LayoutParams(0, -1, frac.coerceIn(0f, 1f)) })
        addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(0, -1, 1f - frac.coerceIn(0f, 1f)) })
    }

    private fun tile(icon: Int, value: String, label: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        setPadding(0, dp(6), dp(6), dp(6))
        addView(ImageView(context).apply {
            setImageResource(icon); setColorFilter(Ui.onTonal()); setPadding(dp(9), dp(9), dp(9), dp(9))
            background = Ui.circle(if (Theme.glassUi) 0x22FFFFFF else Md.secondaryContainer)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(10) }
            addView(text(value, 16f, Ui.on(), true).apply { maxLines = 1 })
            addView(text(label, 12f, Ui.variant()))
        })
    }

    private fun periodCard(title: String, sub: String, o: JSONObject?): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = Ui.card(context, 24f)
            setPadding(Ui.pad(context, 16), Ui.pad(context, 14), Ui.pad(context, 16), Ui.pad(context, 10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        }
        card.addView(text(title, 17f, Ui.on(), true))
        card.addView(text(sub, 13f, Ui.variant()).apply { setPadding(0, 0, 0, dp(6)) })
        val sec = o?.optLong("seconds") ?: 0L
        val ses = o?.optLong("sessions") ?: 0L
        val up = o?.optLong("up") ?: 0L
        val dn = o?.optLong("down") ?: 0L
        card.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL
            addView(tile(R.drawable.ic_clock, durText(sec), "время в VPN")); addView(tile(R.drawable.ic_bolt, "$ses", "подключений")) })
        card.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL
            addView(tile(R.drawable.ic_arrow_up, size(up), "отправлено")); addView(tile(R.drawable.ic_arrow_down, size(dn), "получено")) })
        return card
    }

    private fun renderStats() {
        statsList.removeAllViews()
        statsList.addView(text("Статистика", 32f, Ui.on(), true).apply { setPadding(dp(8), 0, 0, 0); typeface = Fonts.anime(this@MainActivity) })
        statsList.addView(text("Месяц обновляется автоматически", 15f, Ui.variant()).apply { setPadding(dp(8), 0, 0, dp(14)) })
        if (!loggedIn()) { statsList.addView(loginCard()); return }
        val j = runCatching { JSONObject(prefs().getString("stats_json", "") ?: "") }.getOrNull()
        if (j == null) { statsList.addView(text("Загружаем…", 15f, Ui.variant()).apply { setPadding(dp(8), 0, 0, 0) }); return }
        // подписка и трафик
        val plan = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = Ui.card(context, 24f)
            setPadding(Ui.pad(context, 16), Ui.pad(context, 14), Ui.pad(context, 16), Ui.pad(context, 16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        }
        val tier = j.optString("tier")
        plan.addView(text(if (tier.isNotEmpty()) tier else "Подписка", 17f, Ui.on(), true))
        plan.addView(text(subSummary(), 13f, Ui.variant()))
        val gb = j.optDouble("gb", 0.0); val used = j.optDouble("used", 0.0)
        if (gb > 0) {
            val rest = (gb - used).coerceAtLeast(0.0)
            plan.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0)
                addView(text("Осталось ${gbFmt(rest)} ГБ", 15f, Ui.on(), true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
                addView(text("из ${gbFmt(gb)} ГБ", 14f, Ui.variant()))
            })
            plan.addView(bar((rest / gb).toFloat()))
        } else {
            plan.addView(text("Израсходовано ${gbFmt(used)} ГБ · без лимита", 14f, Ui.on()).apply { setPadding(0, dp(10), 0, 0) })
        }
        statsList.addView(plan)
        statsList.addView(periodCard(j.optJSONObject("month")?.optString("name") ?: "Этот месяц", "этот месяц", j.optJSONObject("month")))
        statsList.addView(periodCard(j.optJSONObject("prev")?.optString("name") ?: "Прошлый месяц", "прошлый месяц", j.optJSONObject("prev")))
        val tot = j.optJSONObject("total")
        val last = tot?.optLong("last") ?: 0L
        statsList.addView(periodCard("За всё время",
            if (last > 0) "последнее подключение: " + SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(last * 1000)) else "пока без подключений", tot))
    }

    // ───────────────────────── подключение ─────────────────────────

    private fun onToggle() {
        if (prefs().getBoolean("haptic", true)) buttonHolder.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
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
                                prefs().edit().remove("links").remove("servers").apply()
                                if (Store.providers(this@MainActivity).isEmpty()) { applyState(vpnState); renderAll(); showNoSub(); return@launch }
                            }
                            r.optString("error") == "bad_token" -> { logout(); return@launch }
                            r.optString("error") == "banned" -> { logout(); showBanned(); applyState(vpnState); return@launch }
                        }
                    }
                }
                renderAll()
                if (Store.connectList(this@MainActivity).length() == 0) {
                    applyState(vpnState)
                    Toast.makeText(this@MainActivity,
                        if (loggedIn()) "Нет доступных серверов — проверь подписку в боте" else "Сначала войди через Telegram",
                        Toast.LENGTH_LONG).show()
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
        // список купленных серверов приходит открытым полем (не в замаскированном блоке) — используем для фильтрации
        val servers = r.optJSONArray("servers")
        if (servers != null) e.putString("servers", servers.toString()) else e.remove("servers")
        e.apply()
    }

    private fun startVpn() {
        startService(Intent(this, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_CONNECT))
    }

    private fun showNoSub() {
        Dlg.show(this, "Подписка не активна",
            "Возьми бесплатные 3 дня или купи подписку в нашем Telegram-боте. Не забудь указать свой юзер: ${prefs().getString("user", "")}",
            pos = "Открыть бота", onPos = { openBot() }, neg = "Закрыть")
    }

    private fun showBanned() {
        Dlg.show(this, "Аккаунт заблокирован", "Доступ к Шаурма VPN закрыт администратором.", neg = "Ок")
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
        if (r.has("gb")) e.putFloat("gb", r.optDouble("gb", 0.0).toFloat()).putFloat("used", r.optDouble("used", 0.0).toFloat())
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

    /** Вызывается при каждом возврате в приложение: подтягивает и статус подписки, и список серверов —
     * иначе после покупки/триала в боте приложение так и показывает "нет подписки", пока его не перезапустят. */
    private fun refreshStatus() {
        lifecycleScope.launch {
            try {
                val r = withContext(Dispatchers.IO) { Api.post("/api/config", creds()) }
                when {
                    r.optString("error") == "bad_token" -> logout()
                    r.optString("error") == "banned" -> { logout(); showBanned() }
                    else -> {
                        saveSub(r)
                        if (r.optBoolean("ok")) runCatching { saveConn(r) }
                        else if (r.optString("error") == "no_subscription") prefs().edit().remove("links").remove("servers").apply()
                        renderAll()
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun logout() {
        startService(Intent(this, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_DISCONNECT))
        prefs().edit().remove("user").remove("token").remove("links").remove("servers").remove("active").remove("forever").remove("expires").apply()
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
