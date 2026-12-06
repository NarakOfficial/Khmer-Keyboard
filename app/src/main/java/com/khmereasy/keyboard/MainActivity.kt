package com.khmereasy.keyboard

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

    private lateinit var etTestBox: EditText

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

        val cardTelegram = findViewById<View>(R.id.cardTelegram)
        val cardInstall = findViewById<View>(R.id.cardInstallKeyboard)
        val cardActivate = findViewById<View>(R.id.cardActivateKeyboard)
        val cardGuide = findViewById<View>(R.id.cardUserGuide)
        val btnClearTest = findViewById<TextView>(R.id.btnClearTest)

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
            • កែអក្សរអង់គ្លេសស្វ័យប្រវត្តិ (Auto-Spell EN) ពេលចុច Space ឬសញ្ញាខណ្ឌ
            • បិទក្ដារចុចពេលនៅ Layer ២ ឬ Emoji = ត្រឡប់ទៅផ្ទះអក្សរវិញស្វ័យប្រវត្តិ
            • ចុច ⚙ កៀនឆ្វេងបន្ទាត់ទស្សទាយ = Settings + Clipboard + Sound + Vibration + Size
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("របៀបប្រើប្រាស់ Khmer Easy Keyboard v1.2.7")
            .setMessage(guide)
            .setPositiveButton("យល់ព្រម", null)
            .show()
    }
}
