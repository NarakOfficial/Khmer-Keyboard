package com.khmereasy.keyboard

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var ivZeroSpaceCheckbox: ImageView
    private lateinit var etTestBox: EditText

    private val prefs by lazy {
        getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        val cardInstall = findViewById<View>(R.id.cardInstallKeyboard)
        val cardActivate = findViewById<View>(R.id.cardActivateKeyboard)
        val cardGuide = findViewById<View>(R.id.cardUserGuide)
        val cardZeroSpace = findViewById<View>(R.id.cardZeroSpace)
        val btnClearTest = findViewById<TextView>(R.id.btnClearTest)

        ivZeroSpaceCheckbox = findViewById(R.id.ivZeroSpaceCheckbox)
        tvStatus = findViewById(R.id.tvStatus)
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

        // ៤. ចន្លោះមិនឃើញ (ENABLE ZERO SPACE) -> បើក/បិទ Zero-Width Space (\u200B)
        cardZeroSpace.setOnClickListener {
            val next = !isZeroSpaceEnabled()
            prefs.edit().putBoolean("enable_zero_space", next).apply()
            updateZeroSpaceCheckbox(next)
            updateStatusText()
            Toast.makeText(
                this,
                if (next) "បានបើក ចន្លោះមិនឃើញ (អូស Space ឡើងលើ)" else "បានបិទ ចន្លោះមិនឃើញ",
                Toast.LENGTH_SHORT
            ).show()
        }

        updateZeroSpaceCheckbox(isZeroSpaceEnabled())
    }

    override fun onResume() {
        super.onResume()
        updateZeroSpaceCheckbox(isZeroSpaceEnabled())
        updateStatusText()
    }

    private fun isZeroSpaceEnabled(): Boolean =
        prefs.getBoolean("enable_zero_space", false)

    private fun updateZeroSpaceCheckbox(enabled: Boolean) {
        ivZeroSpaceCheckbox.setImageResource(
            if (enabled) R.drawable.ic_checkbox_checked else R.drawable.ic_checkbox_unchecked
        )
    }

    private fun updateStatusText() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val currentIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val isActive = currentIme.contains(packageName)

        val imeLine = when {
            isActive -> "ស្ថានភាព៖ កំពុងប្រើប្រាស់ Khmer Easy Keyboard"
            isEnabled -> "ស្ថានភាព៖ បានបញ្ចូលរួចរាល់ — ចុច 'ដាក់ប្រើប្រាស់' ដើម្បីជ្រើសរើស!"
            else -> "ស្ថានភាព៖ សូមចុច 'បញ្ចូលក្តារចុច' ជាមុនសិន"
        }
        val zeroLine = if (isZeroSpaceEnabled()) "ចន្លោះមិនឃើញ (ZWSP)៖ បើក (អូស Space ឡើងលើ)" else "ចន្លោះមិនឃើញ (ZWSP)៖ បិទ"
        tvStatus.text = "$imeLine\n$zeroLine"
    }

    private fun showUserGuideDialog() {
        val guide = """
            • ចុចធម្មតា (Tap) = វាយអក្សរខាងលើ
            • អូសចុះក្រោម (Flick Down) = វាយអក្សរខាងក្រោម
            • ចុច Space ម្ដង = ដកឃ្លាធម្មតា (Space)
            • អូស Space ឡើងលើ = ដាក់ចន្លោះមិនឃើញ (\u200B) ពេលបើក Zero Space
            • អូស Space ទៅឆ្វេង ឬស្ដាំ = ប្ដូរភាសា (ខ្មែរ ↔ ENGLISH)
            • សង្កត់ Space ឱ្យជាប់ រួចអូសឆ្វេង/ស្ដាំ = ផ្លាស់ទី Cursor
            • ចុចលឿនលើ Space ២ដង = រក្សាទុកពាក្យដែលបានវាយ
            • អូសលើផ្ទៃ Keyboard ទៅឆ្វេង = លុបអក្សរ ១ តួ
            • កែអក្សរអង់គ្លេសស្វ័យប្រវត្តិ (Auto-Spell EN) ពេលចុច Space ឬសញ្ញាខណ្ឌ
            • បិទក្ដារចុចពេលនៅ Layer ២ ឬ Emoji = ត្រឡប់ទៅផ្ទះអក្សរវិញស្វ័យប្រវត្តិ
            • ចុច ⚙ កៀនឆ្វេងបន្ទាត់ទស្សទាយ = Settings + ✎ Edit/ប្ដូរទីតាំង + កែកម្ពស់ គែម និងទំហំអក្សរ
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("របៀបប្រើប្រាស់ Khmer Easy Keyboard v1.2")
            .setMessage(guide)
            .setPositiveButton("យល់ព្រម", null)
            .show()
    }
}
