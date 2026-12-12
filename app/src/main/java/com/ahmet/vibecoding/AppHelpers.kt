package com.ahmet.vibecoding

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppHelpers {
    const val MAX_KEYS = 20
    const val DAILY_CREDIT_LIMIT = 500_000
    private val AI_STUDIO_URL = "https:" + "//aistudio.google.com/apikey"
    private val AHMET_BUILD_BASE = "https:" + "//kilalanahmet-a11y.github.io/ahmet-build/#site="

    fun createSecurePrefs(ctx: Context): SharedPreferences = try {
        val mk = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            ctx,
            "vibe_coding_ahmet_prefs",
            mk,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        ctx.getSharedPreferences("vibe_coding_ahmet_fallback", AppCompatActivity.MODE_PRIVATE)
    }

    fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun ensureDailyCreditReset(prefs: SharedPreferences) {
        val savedDay = prefs.getString("credit_date", "")
        val today = todayStr()
        if (savedDay != today) {
            prefs.edit().putString("credit_date", today).putInt("credits_remaining", DAILY_CREDIT_LIMIT).apply()
        }
    }

    fun getRemainingCredits(prefs: SharedPreferences): Int {
        ensureDailyCreditReset(prefs)
        return prefs.getInt("credits_remaining", DAILY_CREDIT_LIMIT).coerceAtLeast(0)
    }

    fun deductCredits(prefs: SharedPreferences, amount: Int): Int {
        val left = (getRemainingCredits(prefs) - amount).coerceAtLeast(0)
        prefs.edit().putInt("credits_remaining", left).apply()
        return left
    }

    fun formatNum(n: Int): String = NumberFormat.getInstance(Locale("tr", "TR")).format(n)

    fun getApiKeys(prefs: SharedPreferences): List<String> = try {
        val arr = JSONArray(prefs.getString("gemini_api_keys_json", "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotBlank() } }
    } catch (_: Exception) {
        emptyList()
    }

    fun saveApiKeys(prefs: SharedPreferences, keys: List<String>) {
        val arr = JSONArray()
        keys.map { it.trim() }.filter { it.isNotBlank() }.forEach { arr.put(it) }
        prefs.edit().putString("gemini_api_keys_json", arr.toString()).apply()
    }

    fun validateKeys(rawList: List<String>): Pair<List<String>?, String?> {
        val nonEmpty = rawList.map { it.trim() }.filter { it.isNotBlank() }
        if (nonEmpty.isEmpty()) return Pair(null, "En az 1 ana Gemini API anahtarı girmelisiniz.")
        if (nonEmpty.size != nonEmpty.distinct().size) {
            return Pair(null, "Aynı API anahtarını birden fazla kutuya girdiniz, lütfen farklı yedek anahtar girin.")
        }
        return Pair(nonEmpty, null)
    }

    fun openAiStudioKeyPage(ctx: Context) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AI_STUDIO_URL)))
        } catch (_: Exception) {}
    }

    fun publishHtmlApp(ctx: Context, html: String) {
        if (html.isBlank()) {
            Toast.makeText(ctx, "Önce bir uygulama oluşturmalısın.", Toast.LENGTH_SHORT).show()
            return
        }
        val b64 = Base64.encodeToString(
            html.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val publishUrl = "$AHMET_BUILD_BASE$b64"
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("ahmet_build_url", publishUrl))
        AlertDialog.Builder(ctx)
            .setTitle("Yayın Bağlantın Hazır!")
            .setMessage("Bağlantı panoya kopyalandı:\n\n${publishUrl.take(140)}...")
            .setPositiveButton("Tarayıcıda Aç") { _, _ ->
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(publishUrl)))
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    fun showModelInfoDialog(ctx: Context) {
        AlertDialog.Builder(ctx)
            .setTitle("Model Seçimi & Ücretsiz Paket")
            .setMessage(
                "Ücretsiz pakette günlük 500.000 kredi verilir ve yalnızca Auto Mode aktiftir.\n\n" +
                "Auto Mode görev türüne göre otomatik geçiş yapar:\n" +
                "• Ahmet 4.1 Turbo (Hızlı planlama & sohbet)\n" +
                "• Ahmet 4.2 Pro (Çekirdek uygulama mimarisi)\n" +
                "• Ahmet 4.5 Ultra (Derin kodlama & hata onarımı)\n\n" +
                "Tekil model sabitleme yalnızca ücretli paketlerde açılır."
            )
            .setPositiveButton("Tamam", null)
            .show()
    }

    fun showManageKeysDialog(ctx: Context, prefs: SharedPreferences, onSaved: () -> Unit) {
        val cur = getApiKeys(prefs)
        val scroll = ScrollView(ctx)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 20, 36, 20)
        }
        val inputs = mutableListOf<EditText>()
        for (i in 0 until MAX_KEYS) {
            val et = EditText(ctx).apply {
                setText(cur.getOrNull(i) ?: "")
                hint = if (i == 0) "1. Ana Gemini API Anahtarı (Zorunlu)" else "${i + 1}. Yedek Gemini API Anahtarı"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            inputs.add(et)
            box.addView(et)
        }
        val link = TextView(ctx).apply {
            text = "Anahtarınız yok mu? Google AI Studio'dan bir tane daha alın"
            setTextColor(Color.parseColor("#2563EB"))
            setPadding(0, 16, 0, 8)
            setOnClickListener { openAiStudioKeyPage(ctx) }
        }
        box.addView(link)
        scroll.addView(box)
        AlertDialog.Builder(ctx)
            .setTitle("20 Gemini API Anahtarı Yuvası")
            .setView(scroll)
            .setPositiveButton("Hepsini Kaydet") { _, _ ->
                val (valid, err) = validateKeys(inputs.map { it.text.toString() })
                if (err != null) Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                else {
                    saveApiKeys(prefs, valid!!)
                    onSaved()
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    fun buildSetupView(ctx: Context, prefs: SharedPreferences, onSaved: () -> Unit): View {
        val scroll = ScrollView(ctx).apply { setBackgroundColor(Color.parseColor("#0B1120")) }
        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 60, 48, 60)
        }
        layout.addView(TextView(ctx).apply {
            text = "Vibe Coding Agent Ahmet"
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        layout.addView(TextView(ctx).apply {
            text = "Ücretsiz Paket: Günlük 500.000 kredi ve Auto Mode (Ahmet 4.1 Turbo · 4.2 Pro · 4.5 Ultra). En az 1 anahtar girin, kotanız biterse devam etmesi için 20 adede kadar yedek API anahtarı ekleyebilirsiniz."
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 14, 0, 24)
        })
        val inputs = mutableListOf<EditText>()
        for (i in 1..MAX_KEYS) {
            val et = EditText(ctx).apply {
                hint = if (i == 1) "1. Ana Gemini API Anahtarı (Zorunlu)" else "$i. Yedek Gemini API Anahtarı (İsteğe Bağlı)"
                setTextColor(Color.WHITE)
                setHintTextColor(Color.parseColor("#64748B"))
                setBackgroundColor(Color.parseColor("#1E293B"))
                setPadding(24, 20, 24, 20)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 10 }
            }
            inputs.add(et)
            layout.addView(et)
        }
        val errText = TextView(ctx).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#F87171"))
            visibility = View.GONE
            setPadding(0, 8, 0, 8)
        }
        val saveBtn = Button(ctx).apply {
            text = "Kaydet ve Başla"
            setBackgroundColor(Color.parseColor("#10B981"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12 }
            setOnClickListener {
                val (valid, err) = validateKeys(inputs.map { it.text.toString() })
                if (err != null) {
                    errText.text = err
                    errText.visibility = View.VISIBLE
                } else {
                    saveApiKeys(prefs, valid!!)
                    onSaved()
                }
            }
        }
        val linkText = TextView(ctx).apply {
            text = "Anahtarınız yok mu? Google AI Studio'dan bir tane daha alın"
            textSize = 14f
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 12)
            setOnClickListener { openAiStudioKeyPage(ctx) }
        }
        layout.addView(errText)
        layout.addView(saveBtn)
        layout.addView(linkText)
        scroll.addView(layout)
        return scroll
    }
}
