package com.khmereasy.keyboard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var etTestBox: EditText
    private lateinit var tvActiveThemeBadge: TextView
    private lateinit var btnThemeWhite: TextView
    private lateinit var btnThemeDark: TextView
    private lateinit var btnThemeDeepDark: TextView
    private lateinit var btnThemeCustom: TextView
    private lateinit var layoutCustomThemeControls: View
    private lateinit var ivCustomBgPreview: ImageView
    private lateinit var btnPickCustomBg: TextView
    private lateinit var btnClearCustomBg: TextView
    private lateinit var tvCustomOpacityValue: TextView
    private lateinit var seekCustomKeyOpacity: SeekBar

    private val pickCustomBgLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            saveCustomBackgroundFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(applicationContext)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        val rootScrollView = findViewById<View>(R.id.rootScrollView)
        ViewCompat.setOnApplyWindowInsetsListener(rootScrollView) { view, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(
                bars.left,
                bars.top,
                bars.right,
                maxOf(bars.bottom, ime.bottom)
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(rootScrollView)

        val tvVersionBadge = findViewById<TextView>(R.id.tvVersionBadge)
        tvVersionBadge.background = GradientDrawable().apply {
            setColor(Color.parseColor("#E8F0FE"))
            cornerRadius = 999f
        }

        val cardTelegram = findViewById<View>(R.id.cardTelegram)
        val cardInstall = findViewById<View>(R.id.cardInstallKeyboard)
        val cardActivate = findViewById<View>(R.id.cardActivateKeyboard)
        val cardGuide = findViewById<View>(R.id.cardUserGuide)
        val btnClearTest = findViewById<TextView>(R.id.btnClearTest)

        tvActiveThemeBadge = findViewById(R.id.tvActiveThemeBadge)
        btnThemeWhite = findViewById(R.id.btnThemeWhite)
        btnThemeDark = findViewById(R.id.btnThemeDark)
        btnThemeDeepDark = findViewById(R.id.btnThemeDeepDark)
        btnThemeCustom = findViewById(R.id.btnThemeCustom)
        layoutCustomThemeControls = findViewById(R.id.layoutCustomThemeControls)
        ivCustomBgPreview = findViewById(R.id.ivCustomBgPreview)
        btnPickCustomBg = findViewById(R.id.btnPickCustomBg)
        btnClearCustomBg = findViewById(R.id.btnClearCustomBg)
        tvCustomOpacityValue = findViewById(R.id.tvCustomOpacityValue)
        seekCustomKeyOpacity = findViewById(R.id.seekCustomKeyOpacity)

        etTestBox = findViewById(R.id.etTestBox)
        etTestBox.background = GradientDrawable().apply {
            setColor(Color.parseColor("#F8FAFC"))
            cornerRadius = 12f * resources.displayMetrics.density
            setStroke((1 * resources.displayMetrics.density).toInt(), Color.parseColor("#E2E8F0"))
        }

        btnClearTest.background = GradientDrawable().apply {
            setColor(Color.parseColor("#EFF6FF"))
            cornerRadius = 8f * resources.displayMetrics.density
        }
        btnClearTest.setOnClickListener {
            etTestBox.setText("")
        }

        val density = resources.displayMetrics.density
        btnPickCustomBg.background = GradientDrawable().apply {
            setColor(Color.parseColor("#4F46E5"))
            cornerRadius = 10f * density
        }
        btnClearCustomBg.background = GradientDrawable().apply {
            setColor(Color.parseColor("#FEE2E2"))
            cornerRadius = 10f * density
        }
        ivCustomBgPreview.clipToOutline = true

        btnThemeWhite.setOnClickListener { selectTheme(KeyboardTheme.ONEUI_WHITE) }
        btnThemeDark.setOnClickListener { selectTheme(KeyboardTheme.ONEUI_DARK) }
        btnThemeDeepDark.setOnClickListener { selectTheme(KeyboardTheme.DEEP_DARK) }
        btnThemeCustom.setOnClickListener {
            val bgFile = File(filesDir, "custom_kb_bg.jpg")
            selectTheme(KeyboardTheme.CUSTOM)
            if (!bgFile.exists()) {
                pickCustomBgLauncher.launch("image/*")
            }
        }
        btnPickCustomBg.setOnClickListener {
            pickCustomBgLauncher.launch("image/*")
        }
        btnClearCustomBg.setOnClickListener {
            try {
                File(filesDir, "custom_kb_bg.jpg").delete()
            } catch (_: Throwable) {
            }
            getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                .edit()
                .putLong("custom_bg_updated_at", System.currentTimeMillis())
                .apply()
            refreshThemeSelectionUi()
            Toast.makeText(this, "បានលុបរូបភាព Background រួចរាល់", Toast.LENGTH_SHORT).show()
        }

        seekCustomKeyOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                if (!fromUser) return
                val nextAlpha = (0.08f + p / 100f).coerceIn(0.08f, 0.68f)
                tvCustomOpacityValue.text = "${(nextAlpha * 100).toInt()}%"
                getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("keyboard_theme", KeyboardTheme.CUSTOM.id)
                    .putFloat("custom_bg_key_alpha", nextAlpha)
                    .apply()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                refreshThemeSelectionUi()
            }
        })

        refreshThemeSelectionUi()

        cardTelegram.setOnClickListener {
            val url = getString(R.string.telegram_url)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, url, Toast.LENGTH_SHORT).show()
            }
        }

        // ១. បញ្ចូលក្តារចុច (INSTALL KEYBOARD) -> បើក Keyboard Settings
        cardInstall.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        // ២. ដាក់ប្រើប្រាស់ (ACTIVATE KEYBOARD) -> បង្ហាញ Input Method Picker
        cardActivate.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
            if (isEnabled) {
                imm.showInputMethodPicker()
                etTestBox.requestFocus()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("សូមបញ្ចូលក្តារចុចជាមុនសិន")
                    .setMessage("សូមចុច 'បញ្ចូលក្តារចុច' ដើម្បីបើកដំណើរការ Khmer Easy Keyboard ក្នុង Settings ជាមុនសិន។")
                    .setPositiveButton("ទៅកាន់ Settings") { _, _ ->
                        startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    }
                    .setNegativeButton("បិទ", null)
                    .show()
            }
        }

        // ៣. របៀបប្រើប្រាស់ (USER GUIDE) -> បង្ហាញសេចក្តីណែនាំកាយវិការ
        cardGuide.setOnClickListener {
            showUserGuideDialog()
        }

        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshThemeSelectionUi()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(inIntent: Intent?) {
        if (inIntent?.getBooleanExtra("pick_custom_bg", false) == true) {
            inIntent.removeExtra("pick_custom_bg")
            pickCustomBgLauncher.launch("image/*")
        }
    }

    private fun selectTheme(theme: KeyboardTheme) {
        getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("keyboard_theme", theme.id)
            .apply()
        refreshThemeSelectionUi()
    }

    private fun saveCustomBackgroundFromUri(uri: Uri) {
        try {
            val source = ImageDecoder.createSource(contentResolver, uri)
            val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val maxDim = maxOf(w, h)
                if (maxDim > 1280 && maxDim > 0) {
                    val ratio = 1280f / maxDim.toFloat()
                    decoder.setTargetSize(
                        (w * ratio).toInt().coerceAtLeast(1),
                        (h * ratio).toInt().coerceAtLeast(1)
                    )
                }
            }
            val outFile = File(filesDir, "custom_kb_bg.jpg")
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("keyboard_theme", KeyboardTheme.CUSTOM.id)
                .putLong("custom_bg_updated_at", System.currentTimeMillis())
                .apply()
            refreshThemeSelectionUi()
            Toast.makeText(this, "បានដាក់រូបភាព Background ក្តារចុចរួចរាល់!", Toast.LENGTH_SHORT).show()
            etTestBox.requestFocus()
        } catch (_: Throwable) {
            Toast.makeText(this, "មិនអាចបើករូបភាពនេះបានទេ", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshThemeSelectionUi() {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val activeTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val opacity = prefs.getFloat("custom_bg_key_alpha", 0.28f).coerceIn(0.08f, 0.68f)
        val density = resources.displayMetrics.density

        tvActiveThemeBadge.text = activeTheme.labelKm

        val buttons = listOf(
            btnThemeWhite to KeyboardTheme.ONEUI_WHITE,
            btnThemeDark to KeyboardTheme.ONEUI_DARK,
            btnThemeDeepDark to KeyboardTheme.DEEP_DARK,
            btnThemeCustom to KeyboardTheme.CUSTOM
        )
        buttons.forEach { (btn, theme) ->
            val selected = theme == activeTheme
            val bgHex = when {
                selected && theme == KeyboardTheme.CUSTOM -> "#4F46E5"
                selected -> "#1A73E8"
                else -> "#F1F5F9"
            }
            val strokeHex = if (selected) bgHex else "#CBD5E1"
            btn.background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 10f * density
                setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
            }
            btn.setTextColor(if (selected) Color.WHITE else Color.parseColor("#0F172A"))
        }

        val bgFile = File(filesDir, "custom_kb_bg.jpg")
        val hasBg = bgFile.exists()
        layoutCustomThemeControls.visibility = if (activeTheme == KeyboardTheme.CUSTOM) View.VISIBLE else View.GONE
        btnClearCustomBg.visibility = if (hasBg) View.VISIBLE else View.GONE
        btnPickCustomBg.text = if (hasBg) "ប្តូររូបភាព Background" else "ជ្រើសរូបភាព Background"
        tvCustomOpacityValue.text = "${(opacity * 100).toInt()}%"
        seekCustomKeyOpacity.progress = ((opacity - 0.08f) * 100f).toInt().coerceIn(0, 60)

        if (hasBg) {
            try {
                val thumb = BitmapFactory.decodeFile(bgFile.absolutePath)
                ivCustomBgPreview.setImageBitmap(thumb)
                ivCustomBgPreview.visibility = View.VISIBLE
            } catch (_: Throwable) {
                ivCustomBgPreview.visibility = View.GONE
            }
        } else {
            ivCustomBgPreview.setImageDrawable(null)
            ivCustomBgPreview.visibility = View.GONE
        }
    }

    private fun showUserGuideDialog() {
        val guide = """
            • ចុចធម្មតា (Tap) = វាយអក្សរខាងលើ
            • អូសចុះក្រោម (Flick Down) = វាយអក្សរខាងក្រោម
            • ចុច Space ម្ដង = ដកឃ្លាធម្មតា (Space)
            • អូស Space ទៅឆ្វេង ឬស្ដាំ = ប្ដូរភាសា (ខ្មែរ ↔ ENGLISH)
            • សង្កត់ Space ឱ្យជាប់ រួចអូសឆ្វេង/ស្ដាំ = ផ្លាស់ទី Cursor
            • ចុចលឿនលើ Space ២ដង = រក្សាទុកពាក្យដែលបានវាយ
            • អូសលើផ្ទៃ Keyboard ទៅឆ្វេង = លុបអក្សរ ១ តួ
            • សង្កត់ ··· ឬបើកកម្មវិធី = ប្តូរ Theme & ដាក់រូបភាព Background
            • កែអក្សរអង់គ្លេសស្វ័យប្រវត្តិ (Auto-Spell EN) ដោយវចនានុក្រមពេញ 125,000+ ពាក្យ
            • ចុច ⚙ កៀនឆ្វេងបន្ទាត់ទស្សទាយ = Settings + Clipboard + Sound + Vibration + Size
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("របៀបប្រើប្រាស់ Khmer Easy Keyboard v1.3.0")
            .setMessage(guide)
            .setPositiveButton("យល់ព្រម", null)
            .show()
    }
}
