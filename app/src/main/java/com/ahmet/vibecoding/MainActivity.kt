package com.ahmet.vibecoding

import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*
import org.json.JSONArray

class MainActivity : AppCompatActivity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var rootContainer: FrameLayout
    private lateinit var chatScrollView: ScrollView
    private lateinit var chatListLayout: LinearLayout
    private lateinit var phoneContainer: LinearLayout
    private lateinit var previewWebView: WebView
    private lateinit var codeScrollView: ScrollView
    private lateinit var codeTextView: TextView
    private lateinit var commandInput: EditText
    private lateinit var statusText: TextView
    private lateinit var creditBadge: TextView
    private lateinit var tabChatBtn: Button
    private lateinit var tabPhoneBtn: Button
    private lateinit var tabCodeBtn: Button

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val localPreviewBase = "https:" + "//ahmet-build.local/"
    private var currentHtmlApp = ""
    private val chatHistory = mutableListOf<String>()
    private val runtimeJsErrors = mutableListOf<String>()
    private var isAgentBusy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = AppHelpers.createSecurePrefs(this)
        AppHelpers.ensureDailyCreditReset(prefs)
        currentHtmlApp = prefs.getString("last_generated_html", "") ?: ""
        loadChatHistory()

        rootContainer = FrameLayout(this)
        setContentView(rootContainer)
        if (AppHelpers.getApiKeys(prefs).isEmpty()) showSetup() else showMainScreen()
    }

    private fun showSetup() {
        rootContainer.removeAllViews()
        rootContainer.addView(AppHelpers.buildSetupView(this, prefs) { showMainScreen() })
    }

    private fun updateCreditBadge() {
        if (::creditBadge.isInitialized) {
            creditBadge.text = "${AppHelpers.formatNum(AppHelpers.getRemainingCredits(prefs))} / 500.000 Kredi"
        }
    }

    private fun loadChatHistory() {
        try {
            val arr = JSONArray(prefs.getString("chat_history_json", "[]") ?: "[]")
            chatHistory.clear()
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { chatHistory.add(it) }
            }
        } catch (_: Exception) {}
    }

    private fun saveChatHistory() {
        val arr = JSONArray()
        chatHistory.takeLast(50).forEach { arr.put(it) }
        prefs.edit().putString("chat_history_json", arr.toString()).apply()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showMainScreen() {
        rootContainer.removeAllViews()
        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1120"))
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(18, 16, 18, 10)
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#1E293B"))
        }
        val titleView = TextView(this).apply {
            text = "Vibe Coding Ahmet"
            textSize = 15f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        creditBadge = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#34D399"))
            setPadding(8, 6, 8, 6)
        }
        updateCreditBadge()
        val publishBtn = Button(this).apply {
            text = "Yayınla"
            textSize = 11f
            setOnClickListener { AppHelpers.publishHtmlApp(this@MainActivity, currentHtmlApp) }
        }
        val keysBtn = Button(this).apply {
            text = "${AppHelpers.getApiKeys(prefs).size}/20"
            textSize = 11f
            setOnClickListener { AppHelpers.showManageKeysDialog(this@MainActivity, prefs) { showMainScreen() } }
        }
        topBar.addView(titleView)
        topBar.addView(creditBadge)
        topBar.addView(publishBtn)
        topBar.addView(keysBtn)

        val modeBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(18, 6, 18, 8)
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#172033"))
        }
        val modeBadge = TextView(this).apply {
            text = "Ücretsiz Paket · Auto Mode (Ahmet 4.1 Turbo / 4.2 Pro / 4.5 Ultra)"
            textSize = 11f
            setTextColor(Color.parseColor("#93C5FD"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { AppHelpers.showModelInfoDialog(this@MainActivity) }
        }
        val modelLockBtn = TextView(this).apply {
            text = "Model: Auto 🔒"
            textSize = 11f
            setTextColor(Color.parseColor("#FBBF24"))
            setOnClickListener { AppHelpers.showModelInfoDialog(this@MainActivity) }
        }
        modeBar.addView(modeBadge)
        modeBar.addView(modelLockBtn)

        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(16, 4, 16, 10)
        }
        tabChatBtn = Button(this).apply {
            text = "💬 Sohbet & Ajan"
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { switchTab(0) }
        }
        tabPhoneBtn = Button(this).apply {
            text = "📱 Dijital Telefon"
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { switchTab(1) }
        }
        tabCodeBtn = Button(this).apply {
            text = "</> Kod"
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { switchTab(2) }
        }
        tabBar.addView(tabChatBtn)
        tabBar.addView(tabPhoneBtn)
        tabBar.addView(tabCodeBtn)

        val cmdBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 10, 16, 10)
            setBackgroundColor(Color.parseColor("#1E293B"))
        }
        commandInput = EditText(this).apply {
            hint = "Sohbet et veya yaptırmak istediğin uygulamayı yaz..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setBackgroundColor(Color.parseColor("#334155"))
            setPadding(24, 18, 24, 18)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val goBtn = Button(this).apply {
            text = "Gönder"
            setOnClickListener { handleCommand() }
        }
        cmdBar.addView(commandInput)
        cmdBar.addView(goBtn)

        val contentArea = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        chatScrollView = ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }
        chatListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        chatScrollView.addView(chatListLayout)

        phoneContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 18, 28, 18)
            setBackgroundColor(Color.parseColor("#0B1120"))
            visibility = View.GONE
        }
        val phoneBezel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#020617"))
                setStroke(10, Color.parseColor("#334155"))
                cornerRadius = 42f
            }
            setPadding(14, 24, 14, 24)
        }
        phoneBezel.addView(TextView(this).apply {
            text = "●  ━━━━━  Dijital Test Telefonu"
            textSize = 11f
            setTextColor(Color.parseColor("#64748B"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        })
        previewWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                    if (cm != null && cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        runtimeJsErrors.add("${cm.message()} (satır ${cm.lineNumber()})")
                    }
                    return super.onConsoleMessage(cm)
                }
            }
        }
        val retestBtn = Button(this).apply {
            text = "Uygulamayı Test Et & Hata Varsa Onar"
            setBackgroundColor(Color.parseColor("#2563EB"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 10 }
            setOnClickListener { runSelfTestAndRepair() }
        }
        phoneBezel.addView(previewWebView)
        phoneContainer.addView(phoneBezel)
        phoneContainer.addView(retestBtn)

        codeScrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F172A"))
            visibility = View.GONE
        }
        codeTextView = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(24, 24, 24, 24)
            text = currentHtmlApp.ifBlank { "// Henüz üretilmiş bir uygulama yok." }
        }
        codeScrollView.addView(codeTextView)

        contentArea.addView(chatScrollView)
        contentArea.addView(phoneContainer)
        contentArea.addView(codeScrollView)

        statusText = TextView(this).apply {
            text = "Hazır · Auto Mode aktif (Günlük 500.000 kredi)"
            textSize = 12f
            setTextColor(Color.parseColor("#E2E8F0"))
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(24, 12, 24, 12)
        }

        mainLayout.addView(topBar)
        mainLayout.addView(modeBar)
        mainLayout.addView(tabBar)
        mainLayout.addView(cmdBar)
        mainLayout.addView(contentArea)
        mainLayout.addView(statusText)
        rootContainer.addView(mainLayout)

        switchTab(0)
        if (currentHtmlApp.isNotBlank()) {
            previewWebView.loadDataWithBaseURL(localPreviewBase, currentHtmlApp, "text/html", "UTF-8", null)
        }
        if (chatHistory.isEmpty()) {
            appendChatBubble("Vibe Coding Ahmet", "Selam! İstersen sohbet edelim, istersen bana bir uygulama tarif et; planlayayım, kodlayayım, Dijital Telefon'da test edip hataları onarayım.", false)
        } else {
            chatHistory.takeLast(24).forEach { entry ->
                val isUser = entry.startsWith("Sen:")
                appendChatBubble(if (isUser) "Sen" else "Vibe Coding Ahmet", entry.removePrefix("Sen: ").removePrefix("Ahmet: "), isUser)
            }
        }
    }

    private fun switchTab(idx: Int) {
        chatScrollView.visibility = if (idx == 0) View.VISIBLE else View.GONE
        phoneContainer.visibility = if (idx == 1) View.VISIBLE else View.GONE
        codeScrollView.visibility = if (idx == 2) View.VISIBLE else View.GONE
        tabChatBtn.setBackgroundColor(Color.parseColor(if (idx == 0) "#2563EB" else "#334155"))
        tabPhoneBtn.setBackgroundColor(Color.parseColor(if (idx == 1) "#2563EB" else "#334155"))
        tabCodeBtn.setBackgroundColor(Color.parseColor(if (idx == 2) "#2563EB" else "#334155"))
        tabChatBtn.setTextColor(Color.WHITE)
        tabPhoneBtn.setTextColor(Color.WHITE)
        tabCodeBtn.setTextColor(Color.WHITE)
    }

    private fun appendChatBubble(sender: String, msg: String, isUser: Boolean) {
        val bubble = TextView(this).apply {
            text = "$sender:\n$msg"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(28, 20, 28, 20)
            setBackgroundColor(Color.parseColor(if (isUser) "#2563EB" else "#1E293B"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
        }
        chatListLayout.addView(bubble)
        chatScrollView.post { chatScrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun handleCommand() {
        if (isAgentBusy) {
            Toast.makeText(this, "Ajan şu an çalışıyor, lütfen bekleyin.", Toast.LENGTH_SHORT).show()
            return
        }
        val input = commandInput.text.toString().trim()
        if (input.isBlank()) return
        if (AppHelpers.getRemainingCredits(prefs) <= 0) {
            Toast.makeText(this, "Günlük 500.000 ücretsiz krediniz doldu. Yarın yenilenir.", Toast.LENGTH_LONG).show()
            return
        }
        commandInput.setText("")
        appendChatBubble("Sen", input, true)
        chatHistory.add("Sen: $input")
        saveChatHistory()

        val keys = AppHelpers.getApiKeys(prefs)
        isAgentBusy = true
        statusText.text = "Auto Mode (Ahmet 4.1 Turbo) niyeti analiz ediyor..."
        scope.launch {
            val routerSys = """
                Sen 'Vibe Coding Agent Ahmet' yönlendiricisisin.
                Kullanıcının mesajı normal sohbet/soru ise intent='chat' ve reply alanını doldur.
                Kullanıcı yeni bir uygulama/oyun/araç/site yaptırmak veya mevcut uygulamayı değiştirmek istiyorsa intent='build', plan alanında 3 kısa geliştirme adımı ve reply alanında kısa başlangıç mesajı ver.
                JSON: {"intent": "chat"|"build", "reply": "...", "plan": "..."}
            """.trimIndent()
            val routeRes = withContext(Dispatchers.IO) {
                GeminiRouter.callAuto(
                    keys,
                    listOf(GeminiRouter.TIER_TURBO, GeminiRouter.TIER_PRO, GeminiRouter.TIER_ULTRA),
                    routerSys,
                    "Geçmiş:\n${chatHistory.takeLast(12).joinToString("\n")}\n\nSon Mesaj: $input",
                    temperature = 0.4
                )
            }
            routeRes.onSuccess { r ->
                AppHelpers.deductCredits(prefs, r.creditsUsed)
                updateCreditBadge()
                val intent = r.json.optString("intent", "chat")
                val reply = r.json.optString("reply", "Hazırım.")
                val plan = r.json.optString("plan", "")
                if (intent == "chat") {
                    chatHistory.add("Ahmet: $reply")
                    saveChatHistory()
                    appendChatBubble("Ahmet (${r.tier.uiName})", reply, false)
                    statusText.text = "Yanıtlandı · ${r.tier.uiName} (-${AppHelpers.formatNum(r.creditsUsed)} kredi)"
                    isAgentBusy = false
                } else {
                    appendChatBubble("Ahmet (${r.tier.uiName})", "Plan hazırlandı:\n$plan\n\nÇekirdek dosyalar yazılıyor...", false)
                    buildAppPipeline(keys, input, plan)
                }
            }.onFailure { err ->
                appendChatBubble("Hata", err.message ?: "Bilinmeyen hata", false)
                statusText.text = "API hatası."
                isAgentBusy = false
            }
        }
    }

    private suspend fun buildAppPipeline(keys: List<String>, userReq: String, plan: String) {
        statusText.text = "Adım 2/3: Uygulama çekirdeği yazılıyor (Ahmet 4.2 Pro / 4.5 Ultra)..."
        val buildSys = """
            Sen 'Vibe Coding Agent Ahmet' tam kapsamlı web uygulama geliştiricisisin.
            Kullanıcının isteğine göre eksiksiz, modern, mobil uyumlu, tek dosya halinde çalışan tam bir HTML5 + CSS3 + JavaScript web uygulaması üret.
            - Harici kırık link kullanma; tüm mantık ve şık koyu/modern arayüz HTML içinde çalışsın.
            - Konsol hatası bırakma.
            JSON döndür: {"html": "<!DOCTYPE html>...", "summary": "Kısa özet"}
        """.trimIndent()
        val existingNote = if (currentHtmlApp.isNotBlank()) "\nMevcut kod (güncelleniyorsa koru/geliştir):\n${currentHtmlApp.take(4000)}" else ""
        val buildRes = withContext(Dispatchers.IO) {
            GeminiRouter.callAuto(
                keys,
                listOf(GeminiRouter.TIER_PRO, GeminiRouter.TIER_ULTRA, GeminiRouter.TIER_TURBO),
                buildSys,
                "İstek: $userReq\nPlan: $plan$existingNote",
                temperature = 0.35
            )
        }
        buildRes.onSuccess { br ->
            AppHelpers.deductCredits(prefs, br.creditsUsed)
            updateCreditBadge()
            val html = br.json.optString("html", "")
            val summary = br.json.optString("summary", "Uygulama oluşturuldu.")
            if (html.isBlank()) {
                appendChatBubble("Ahmet", "HTML üretilemedi, lütfen tekrar dene.", false)
                isAgentBusy = false
                return@onSuccess
            }
            currentHtmlApp = html
            prefs.edit().putString("last_generated_html", html).apply()
            codeTextView.text = html
            appendChatBubble("Ahmet (${br.tier.uiName})", "$summary\n\nDijital Telefon'da açılıyor ve otomatik test ediliyor...", false)
            switchTab(1)
            loadAndTestInPhone(keys, userReq)
        }.onFailure { err ->
            appendChatBubble("Hata", err.message ?: "Kod üretilemedi", false)
            statusText.text = "Üretim başarısız."
            isAgentBusy = false
        }
    }

    private suspend fun loadAndTestInPhone(keys: List<String>, userReq: String) {
        runtimeJsErrors.clear()
        statusText.text = "Adım 3/3: Dijital Telefon'da çalıştırılıp test ediliyor..."
        previewWebView.loadDataWithBaseURL(localPreviewBase, currentHtmlApp, "text/html", "UTF-8", null)
        delay(1800)

        val checkDeferred = CompletableDeferred<String>()
        previewWebView.evaluateJavascript(
            "(function(){var t=(document.body?document.body.innerText:'').trim().length;var btns=document.querySelectorAll('button,input,canvas,a').length;return JSON.stringify({textLen:t,interactive:btns});})();"
        ) { raw -> checkDeferred.complete(raw ?: "{}") }
        val checkRaw = checkDeferred.await()
        if (runtimeJsErrors.isNotEmpty() || checkRaw.contains("\"textLen\":0")) {
            val errReport = if (runtimeJsErrors.isNotEmpty()) runtimeJsErrors.joinToString("; ") else "Sayfa boş render oldu ($checkRaw)"
            statusText.text = "Test hatası bulundu, Ahmet 4.5 Ultra onarıyor..."
            appendChatBubble("Test Ajanı", "Hata yakalandı: $errReport\nOtomatik onarılıyor...", false)
            val fixRes = withContext(Dispatchers.IO) {
                GeminiRouter.callAuto(
                    keys,
                    listOf(GeminiRouter.TIER_ULTRA, GeminiRouter.TIER_PRO, GeminiRouter.TIER_TURBO),
                    "Aşağıdaki HTML uygulamasındaki çalışma zamanı hatasını düzelt ve çalışan tam HTML döndür. JSON: {\"html\":\"<!DOCTYPE html>...\",\"fixNote\":\"...\"}",
                    "İstek: $userReq\nHata: $errReport\nKod:\n${currentHtmlApp.take(7000)}",
                    temperature = 0.2
                )
            }
            fixRes.onSuccess { fr ->
                AppHelpers.deductCredits(prefs, fr.creditsUsed)
                updateCreditBadge()
                val fixedHtml = fr.json.optString("html", "")
                if (fixedHtml.isNotBlank()) {
                    currentHtmlApp = fixedHtml
                    prefs.edit().putString("last_generated_html", fixedHtml).apply()
                    codeTextView.text = fixedHtml
                    previewWebView.loadDataWithBaseURL(localPreviewBase, fixedHtml, "text/html", "UTF-8", null)
                    appendChatBubble("Ahmet (${fr.tier.uiName})", "Onarıldı: ${fr.json.optString("fixNote", "Hata giderildi.")}", false)
                }
            }
        } else {
            appendChatBubble("Test Ajanı", "Dijital Telefon testi başarılı! Çalışma zamanı hatası yok.", false)
        }
        statusText.text = "Hazır · Test tamamlandı (Yayınla ile paylaşabilirsin)"
        isAgentBusy = false
    }

    private fun runSelfTestAndRepair() {
        if (currentHtmlApp.isBlank() || isAgentBusy) return
        isAgentBusy = true
        scope.launch {
            loadAndTestInPhone(AppHelpers.getApiKeys(prefs), "Mevcut uygulamayı test et ve hata varsa düzelt")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
