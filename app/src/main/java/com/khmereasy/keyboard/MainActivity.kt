package com.khmereasy.keyboard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var tvSetupSubtitle: TextView
    private lateinit var tvLanguageLabel: TextView
    private lateinit var layoutLanguageToggle: View
    private lateinit var btnLangKm: TextView
    private lateinit var btnLangEn: TextView
    private lateinit var tvTestSectionTitle: TextView
    private lateinit var btnClearTest: TextView
    private lateinit var etTestBox: EditText
    private lateinit var tvTelegramLink: TextView
    private lateinit var tvThemeSectionTitle: TextView
    private lateinit var tvActiveThemeBadge: TextView
    private lateinit var btnThemeWhite: TextView
    private lateinit var btnThemeDark: TextView
    private lateinit var btnThemeDeepDark: TextView
    private lateinit var btnThemeCustom: TextView
    private lateinit var layoutCustomThemeControls: View
    private lateinit var ivCustomBgPreview: ImageView
    private lateinit var btnPickCustomBg: TextView
    private lateinit var btnCropCustomBg: TextView
    private lateinit var btnClearCustomBg: TextView
    private lateinit var tvCustomOpacityLabel: TextView
    private lateinit var tvCustomOpacityValue: TextView
    private lateinit var seekCustomKeyOpacity: SeekBar
    private lateinit var btnOpenTextColorPicker: View
    private lateinit var tvTextColorPickerLabel: TextView
    private lateinit var viewTopTextColorDot: View
    private lateinit var viewBottomTextColorDot: View
    private lateinit var tvCardInstall: TextView
    private lateinit var tvCardActivate: TextView
    private lateinit var tvCardGuide: TextView
    private lateinit var tvCreatorCredit: TextView

    private val pickCustomBgLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            saveCustomBackgroundFromUri(uri)
        }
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

        val cardTelegram = findViewById<View>(R.id.cardTelegram)
        val cardInstall = findViewById<View>(R.id.cardInstallKeyboard)
        val cardActivate = findViewById<View>(R.id.cardActivateKeyboard)
        val cardGuide = findViewById<View>(R.id.cardUserGuide)

        tvSetupSubtitle = findViewById(R.id.tvSetupSubtitle)
        tvLanguageLabel = findViewById(R.id.tvLanguageLabel)
        layoutLanguageToggle = findViewById(R.id.layoutLanguageToggle)
        btnLangKm = findViewById(R.id.btnLangKm)
        btnLangEn = findViewById(R.id.btnLangEn)
        tvTestSectionTitle = findViewById(R.id.tvTestSectionTitle)
        btnClearTest = findViewById(R.id.btnClearTest)
        tvTelegramLink = findViewById(R.id.tvTelegramLink)
        tvThemeSectionTitle = findViewById(R.id.tvThemeSectionTitle)
        tvActiveThemeBadge = findViewById(R.id.tvActiveThemeBadge)
        btnThemeWhite = findViewById(R.id.btnThemeWhite)
        btnThemeDark = findViewById(R.id.btnThemeDark)
        btnThemeDeepDark = findViewById(R.id.btnThemeDeepDark)
        btnThemeCustom = findViewById(R.id.btnThemeCustom)
        layoutCustomThemeControls = findViewById(R.id.layoutCustomThemeControls)
        ivCustomBgPreview = findViewById(R.id.ivCustomBgPreview)
        btnPickCustomBg = findViewById(R.id.btnPickCustomBg)
        btnCropCustomBg = findViewById(R.id.btnCropCustomBg)
        btnClearCustomBg = findViewById(R.id.btnClearCustomBg)
        tvCustomOpacityLabel = findViewById(R.id.tvCustomOpacityLabel)
        tvCustomOpacityValue = findViewById(R.id.tvCustomOpacityValue)
        seekCustomKeyOpacity = findViewById(R.id.seekCustomKeyOpacity)
        btnOpenTextColorPicker = findViewById(R.id.btnOpenTextColorPicker)
        tvTextColorPickerLabel = findViewById(R.id.tvTextColorPickerLabel)
        viewTopTextColorDot = findViewById(R.id.viewTopTextColorDot)
        viewBottomTextColorDot = findViewById(R.id.viewBottomTextColorDot)
        tvCardInstall = findViewById(R.id.tvCardInstall)
        tvCardActivate = findViewById(R.id.tvCardActivate)
        tvCardGuide = findViewById(R.id.tvCardGuide)
        tvCreatorCredit = findViewById(R.id.tvCreatorCredit)

        btnLangKm.setOnClickListener { selectAppLanguage("km") }
        btnLangEn.setOnClickListener { selectAppLanguage("en") }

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
        btnOpenTextColorPicker.background = GradientDrawable().apply {
            setColor(Color.parseColor("#F8FAFC"))
            cornerRadius = 12f * density
            setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor("#E2E8F0"))
        }
        btnOpenTextColorPicker.setOnClickListener {
            showCustomTextColorDialog()
        }
        btnPickCustomBg.background = GradientDrawable().apply {
            setColor(Color.parseColor("#4F46E5"))
            cornerRadius = 10f * density
        }
        btnCropCustomBg.background = GradientDrawable().apply {
            setColor(Color.parseColor("#E2E8F0"))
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
            selectTheme(KeyboardTheme.CUSTOM)
            if (!hasCustomBackgroundFile()) {
                pickCustomBgLauncher.launch("image/*")
            }
        }
        btnPickCustomBg.setOnClickListener {
            pickCustomBgLauncher.launch("image/*")
        }
        btnCropCustomBg.setOnClickListener {
            if (hasCustomBackgroundFile()) {
                showCropCustomBgDialog()
            } else {
                pickCustomBgLauncher.launch("image/*")
            }
        }
        btnClearCustomBg.setOnClickListener {
            try {
                File(filesDir, "custom_kb_bg.jpg").delete()
                File(filesDir, "custom_kb_bg.gif").delete()
            } catch (_: Throwable) {
            }
            getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("custom_bg_is_gif", false)
                .putFloat("custom_bg_zoom", 1f)
                .putFloat("custom_bg_pan_x", 0f)
                .putFloat("custom_bg_pan_y", 0f)
                .putLong("custom_bg_updated_at", System.currentTimeMillis())
                .apply()
            refreshThemeSelectionUi()
            val msg = if (isEnglishAppLang()) "Background image removed" else "បានលុបរូបភាពផ្ទៃខាងក្រោយរួចរាល់"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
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

        refreshLocalizationUi()
        refreshThemeSelectionUi()

        cardTelegram.setOnClickListener {
            val url = getString(R.string.telegram_url)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, url, Toast.LENGTH_SHORT).show()
            }
        }

        cardInstall.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        cardActivate.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
            if (isEnabled) {
                imm.showInputMethodPicker()
                etTestBox.requestFocus()
            } else {
                val isEn = isEnglishAppLang()
                AlertDialog.Builder(this)
                    .setTitle(if (isEn) "Enable Keyboard First" else "សូមបញ្ចូលក្តារចុចជាមុនសិន")
                    .setMessage(
                        if (isEn) {
                            "Please tap '1. Enable Keyboard' to turn on Khmer Easy Keyboard in System Settings first."
                        } else {
                            "សូមចុច '១. បញ្ចូលក្តារចុច' ដើម្បីបើកដំណើរការ Khmer Easy Keyboard នៅក្នុងការកំណត់ជាមុនសិន។"
                        }
                    )
                    .setPositiveButton(if (isEn) "Open Settings" else "ទៅកាន់ការកំណត់") { _, _ ->
                        startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    }
                    .setNegativeButton(if (isEn) "Close" else "បិទ", null)
                    .show()
            }
        }

        cardGuide.setOnClickListener {
            showUserGuideDialog()
        }

        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshLocalizationUi()
        refreshThemeSelectionUi()
    }

    override fun onStop() {
        (ivCustomBgPreview.drawable as? AnimatedImageDrawable)?.stop()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(inIntent: Intent?) {
        if (inIntent == null) return
        if (inIntent.getBooleanExtra("pick_custom_bg", false)) {
            inIntent.removeExtra("pick_custom_bg")
            pickCustomBgLauncher.launch("image/*")
            return
        }
        if (inIntent.getBooleanExtra("open_crop_bg", false)) {
            inIntent.removeExtra("open_crop_bg")
            if (hasCustomBackgroundFile()) {
                showCropCustomBgDialog()
            } else {
                pickCustomBgLauncher.launch("image/*")
            }
            return
        }
        if (inIntent.getBooleanExtra("open_color_picker", false)) {
            inIntent.removeExtra("open_color_picker")
            showCustomTextColorDialog()
        }
    }

    private fun hasCustomBackgroundFile(): Boolean =
        File(filesDir, "custom_kb_bg.gif").exists() || File(filesDir, "custom_kb_bg.jpg").exists()

    private fun isUriGif(uri: Uri): Boolean {
        val mime = contentResolver.getType(uri)?.lowercase().orEmpty()
        if (mime.contains("gif")) return true
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                val hdr = ByteArray(6)
                val read = input.read(hdr)
                if (read >= 6) {
                    val sig = String(hdr, Charsets.US_ASCII)
                    sig == "GIF87a" || sig == "GIF89a"
                } else {
                    false
                }
            } ?: false
        } catch (_: Throwable) {
            false
        }
    }

    private fun isEnglishAppLang(): Boolean {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        return ThemeColorPrefs.isEnglishAppLang(prefs)
    }

    private fun selectAppLanguage(lang: String) {
        getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", if (lang == "en") "en" else "km")
            .apply()
        refreshLocalizationUi()
        refreshThemeSelectionUi()
    }

    private fun refreshLocalizationUi() {
        val isEn = isEnglishAppLang()
        val density = resources.displayMetrics.density

        layoutLanguageToggle.background = GradientDrawable().apply {
            setColor(Color.parseColor("#F1F5F9"))
            cornerRadius = 10f * density
            setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor("#E2E8F0"))
        }
        fun styleLangBtn(btn: TextView, active: Boolean) {
            btn.background = if (active) GradientDrawable().apply {
                setColor(Color.parseColor("#1A73E8"))
                cornerRadius = 8f * density
            } else null
            btn.setTextColor(if (active) Color.WHITE else Color.parseColor("#475569"))
            btn.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
        styleLangBtn(btnLangKm, !isEn)
        styleLangBtn(btnLangEn, isEn)

        tvSetupSubtitle.text = if (isEn) "Khmer-English Flick Keyboard" else "ក្តារចុចខ្មែរ-អង់គ្លេស • វាយលឿន One UI"
        tvLanguageLabel.text = if (isEn) "Language" else "ភាសា"
        tvTestSectionTitle.text = if (isEn) "Test Typing" else "សាកល្បងវាយអក្សរ"
        btnClearTest.text = if (isEn) "Clear" else "សម្អាត"
        etTestBox.hint = if (isEn) "Tap here to test Khmer or English typing..." else "ចុចទីនេះដើម្បីសាកល្បងវាយអក្សរខ្មែរ ឬអង់គ្លេស..."
        tvTelegramLink.text = if (isEn) "Telegram Group" else "ក្រុម Telegram"
        tvThemeSectionTitle.text = if (isEn) "Keyboard Theme" else "ផ្ទៃក្តារចុច"
        btnThemeWhite.text = if (isEn) "White" else "ពណ៌ស"
        btnThemeDark.text = if (isEn) "Dark" else "ពណ៌ខ្មៅ"
        btnThemeDeepDark.text = if (isEn) "Deep Dark" else "ខ្មៅដិត"
        btnThemeCustom.text = if (isEn) "Photo" else "រូបភាព"
        btnCropCustomBg.text = if (isEn) "Crop / Zoom" else "កាត់ / ពង្រីក"
        btnClearCustomBg.text = if (isEn) "Remove" else "លុបរូប"
        tvCustomOpacityLabel.text = if (isEn) "Key Opacity" else "កម្រិតស្រអាប់គ្រាប់ចុច"
        tvTextColorPickerLabel.text = if (isEn) "Key Text Color (Top / Bottom)" else "ប្តូរពណ៌តួរអក្សរ (ខាងលើ / ខាងក្រោម)"
        tvCardInstall.text = if (isEn) "1. Enable Keyboard" else "១. បញ្ចូលក្តារចុច"
        tvCardActivate.text = if (isEn) "2. Select Keyboard" else "២. ដំណើរការក្តារចុច"
        tvCardGuide.text = if (isEn) "3. User Guide" else "៣. របៀបប្រើប្រាស់"
        tvCreatorCredit.text = if (isEn) "Created by Chhoun Narak" else "អ្នកបង្កើត៖ ឈួន ណារ៉ាក់"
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
            val isGif = isUriGif(uri)
            val gifFile = File(filesDir, "custom_kb_bg.gif")
            val jpgFile = File(filesDir, "custom_kb_bg.jpg")

            if (isGif) {
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(gifFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (jpgFile.exists()) jpgFile.delete()
            } else {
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
                FileOutputStream(jpgFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
                if (gifFile.exists()) gifFile.delete()
            }

            getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("keyboard_theme", KeyboardTheme.CUSTOM.id)
                .putBoolean("custom_bg_is_gif", isGif)
                .putFloat("custom_bg_zoom", 1f)
                .putFloat("custom_bg_pan_x", 0f)
                .putFloat("custom_bg_pan_y", 0f)
                .putLong("custom_bg_updated_at", System.currentTimeMillis())
                .apply()
            refreshThemeSelectionUi()
            showCropCustomBgDialog()
        } catch (_: Throwable) {
            val msg = if (isEnglishAppLang()) "Unable to open this image or GIF" else "មិនអាចបើករូបភាព ឬរូបចលនានេះបានទេ"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private inner class CropPreviewView(
        context: Context,
        initialZoom: Float,
        initialPanX: Float,
        initialPanY: Float,
        private val keyOpacity: Float,
        private val keyTextColor: Int
    ) : View(context) {

        var zoom: Float = initialZoom.coerceIn(1f, 3.5f)
        var panX: Float = initialPanX.coerceIn(-1f, 1f)
        var panY: Float = initialPanY.coerceIn(-1f, 1f)
        var onZoomChanged: ((Float) -> Unit)? = null

        private var animDrawable: AnimatedImageDrawable? = null
        private var bitmap: Bitmap? = null
        private var lastTouchX = 0f
        private var lastTouchY = 0f
        private var activePointerId = MotionEvent.INVALID_POINTER_ID

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(52, 0, 0, 0) }
        private val cropMatrix = Matrix()
        private val keyRect = RectF()
        private val keyFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            val ka = (keyOpacity.coerceIn(0.08f, 0.68f) * 255f).toInt().coerceIn(20, 175)
            color = Color.argb(ka, 15, 23, 42)
        }
        private val keyBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * resources.displayMetrics.density
            color = Color.argb(72, 255, 255, 255)
        }
        private val sampleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = keyTextColor
            textSize = 11f * resources.displayMetrics.density
            textAlign = Paint.Align.CENTER
            val lum = (0.299f * Color.red(keyTextColor) + 0.587f * Color.green(keyTextColor) + 0.114f * Color.blue(keyTextColor)) / 255f
            val sh = if (lum >= 0.52f) Color.argb(175, 0, 0, 0) else Color.argb(175, 255, 255, 255)
            setShadowLayer(2f * resources.displayMetrics.density, 0f, 1f * resources.displayMetrics.density, sh)
        }

        private val scaleDetector = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    zoom = (zoom * detector.scaleFactor).coerceIn(1f, 3.5f)
                    onZoomChanged?.invoke(zoom)
                    invalidate()
                    return true
                }
            }
        )

        init {
            val gifFile = File(context.filesDir, "custom_kb_bg.gif")
            val jpgFile = File(context.filesDir, "custom_kb_bg.jpg")
            try {
                if (gifFile.exists()) {
                    val decoded = ImageDecoder.decodeDrawable(ImageDecoder.createSource(gifFile))
                    if (decoded is AnimatedImageDrawable) {
                        decoded.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        decoded.callback = this
                        decoded.setVisible(true, true)
                        decoded.start()
                        animDrawable = decoded
                    } else {
                        bitmap = BitmapFactory.decodeFile(gifFile.absolutePath)
                    }
                } else if (jpgFile.exists()) {
                    bitmap = BitmapFactory.decodeFile(jpgFile.absolutePath)
                }
            } catch (_: Throwable) {
            }
        }

        fun updateZoomFromSlider(nextZoom: Float) {
            zoom = nextZoom.coerceIn(1f, 3.5f)
            invalidate()
        }

        fun resetTransform() {
            zoom = 1f
            panX = 0f
            panY = 0f
            onZoomChanged?.invoke(zoom)
            invalidate()
        }

        fun release() {
            animDrawable?.stop()
            animDrawable?.callback = null
            animDrawable = null
        }

        override fun verifyDrawable(who: Drawable): Boolean {
            return super.verifyDrawable(who) || who == animDrawable
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(200)
            val h = (w * 0.625f).toInt().coerceAtLeast(140)
            setMeasuredDimension(w, h)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val dstW = width.toFloat().coerceAtLeast(1f)
            val dstH = height.toFloat().coerceAtLeast(1f)
            canvas.drawRect(0f, 0f, dstW, dstH, bgPaint)

            canvas.save()
            canvas.clipRect(0f, 0f, dstW, dstH)
            val anim = animDrawable
            val bmp = bitmap
            if (anim != null && anim.intrinsicWidth > 0 && anim.intrinsicHeight > 0) {
                val srcW = anim.intrinsicWidth.toFloat()
                val srcH = anim.intrinsicHeight.toFloat()
                val baseScale = maxOf(dstW / srcW, dstH / srcH)
                val totalScale = baseScale * zoom
                val scaledW = srcW * totalScale
                val scaledH = srcH * totalScale
                val maxShiftX = ((scaledW - dstW) / 2f).coerceAtLeast(0f)
                val maxShiftY = ((scaledH - dstH) / 2f).coerceAtLeast(0f)
                val drawLeft = (dstW - scaledW) / 2f + panX * maxShiftX
                val drawTop = (dstH - scaledH) / 2f + panY * maxShiftY
                anim.setBounds(0, 0, anim.intrinsicWidth, anim.intrinsicHeight)
                canvas.translate(drawLeft, drawTop)
                canvas.scale(totalScale, totalScale)
                anim.draw(canvas)
            } else if (bmp != null && !bmp.isRecycled && bmp.width > 0 && bmp.height > 0) {
                val srcW = bmp.width.toFloat()
                val srcH = bmp.height.toFloat()
                val baseScale = maxOf(dstW / srcW, dstH / srcH)
                val totalScale = baseScale * zoom
                val scaledW = srcW * totalScale
                val scaledH = srcH * totalScale
                val maxShiftX = ((scaledW - dstW) / 2f).coerceAtLeast(0f)
                val maxShiftY = ((scaledH - dstH) / 2f).coerceAtLeast(0f)
                val drawLeft = (dstW - scaledW) / 2f + panX * maxShiftX
                val drawTop = (dstH - scaledH) / 2f + panY * maxShiftY
                cropMatrix.reset()
                cropMatrix.setScale(totalScale, totalScale)
                cropMatrix.postTranslate(drawLeft, drawTop)
                canvas.drawBitmap(bmp, cropMatrix, bmpPaint)
            }
            canvas.restore()
            canvas.drawRect(0f, 0f, dstW, dstH, scrimPaint)

            // Draw faint sample keys overlay to help frame the photo/GIF behind the keys
            val d = resources.displayMetrics.density
            val padX = 8f * d
            val topY = 26f * d
            val gap = 3.5f * d
            val rowH = ((dstH - topY - 8f * d - gap * 2f) / 3f).coerceAtLeast(18f * d)
            val colW = ((dstW - padX * 2f - gap * 9f) / 10f).coerceAtLeast(12f * d)
            val corner = 6f * d
            val sampleChars = arrayOf("ឆ", "ឹ", "េ", "រ", "ត", "យ", "ុ", "ិ", "ោ", "ផ")
            for (r in 0..2) {
                val rTop = topY + r * (rowH + gap)
                for (c in 0..9) {
                    val left = padX + c * (colW + gap)
                    keyRect.set(left, rTop, left + colW, rTop + rowH)
                    canvas.drawRoundRect(keyRect, corner, corner, keyFillPaint)
                    canvas.drawRoundRect(keyRect, corner, corner, keyBorderPaint)
                    if (r == 0) {
                        val ty = keyRect.centerY() - (sampleTextPaint.descent() + sampleTextPaint.ascent()) / 2f
                        canvas.drawText(sampleChars[c], keyRect.centerX(), ty, sampleTextPaint)
                    }
                }
            }
        }

        private fun getCurrentMaxShift(): Pair<Float, Float> {
            val dstW = width.toFloat().coerceAtLeast(1f)
            val dstH = height.toFloat().coerceAtLeast(1f)
            val anim = animDrawable
            val bmp = bitmap
            val srcW: Float
            val srcH: Float
            if (anim != null && anim.intrinsicWidth > 0 && anim.intrinsicHeight > 0) {
                srcW = anim.intrinsicWidth.toFloat()
                srcH = anim.intrinsicHeight.toFloat()
            } else if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                srcW = bmp.width.toFloat()
                srcH = bmp.height.toFloat()
            } else {
                return 0f to 0f
            }
            val baseScale = maxOf(dstW / srcW, dstH / srcH)
            val totalScale = baseScale * zoom
            val maxShiftX = ((srcW * totalScale - dstW) / 2f).coerceAtLeast(0f)
            val maxShiftY = ((srcH * totalScale - dstH) / 2f).coerceAtLeast(0f)
            return maxShiftX to maxShiftY
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activePointerId = event.getPointerId(0)
                    lastTouchX = event.x
                    lastTouchY = event.y
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val x = event.getX(idx)
                            val y = event.getY(idx)
                            val dx = x - lastTouchX
                            val dy = y - lastTouchY
                            lastTouchX = x
                            lastTouchY = y
                            val (maxShiftX, maxShiftY) = getCurrentMaxShift()
                            if (maxShiftX > 0.5f) {
                                panX = (panX + dx / maxShiftX).coerceIn(-1f, 1f)
                            }
                            if (maxShiftY > 0.5f) {
                                panY = (panY + dy / maxShiftY).coerceIn(-1f, 1f)
                            }
                            invalidate()
                        }
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    val pIdx = event.actionIndex
                    val pid = event.getPointerId(pIdx)
                    if (pid == activePointerId) {
                        val newIdx = if (pIdx == 0) 1 else 0
                        if (newIdx < event.pointerCount) {
                            activePointerId = event.getPointerId(newIdx)
                            lastTouchX = event.getX(newIdx)
                            lastTouchY = event.getY(newIdx)
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                }
            }
            return true
        }
    }

    private fun showCropCustomBgDialog() {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val isEn = isEnglishAppLang()
        val curZoom = prefs.getFloat("custom_bg_zoom", 1f).coerceIn(1f, 3.5f)
        val curPanX = prefs.getFloat("custom_bg_pan_x", 0f).coerceIn(-1f, 1f)
        val curPanY = prefs.getFloat("custom_bg_pan_y", 0f).coerceIn(-1f, 1f)
        val keyAlpha = prefs.getFloat("custom_bg_key_alpha", 0.28f).coerceIn(0.08f, 0.68f)
        val (topEnabled, topColor) = ThemeColorPrefs.readTopColor(prefs, KeyboardTheme.CUSTOM)
        val keyTextColor = if (topEnabled) topColor else KeyboardTheme.CUSTOM.defaultTextColors().first
        val density = resources.displayMetrics.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * density).toInt()
            setPadding(pad, (12 * density).toInt(), pad, (6 * density).toInt())
        }

        container.addView(TextView(this).apply {
            text = if (isEn) {
                "Drag photo to adjust position, or pinch / slide below to zoom"
            } else {
                "អូសរូបដើម្បីរំកិល និងប្រើការពង្រីកខាងក្រោម (ឬប្រើម្រាមដៃ២)"
            }
            textSize = 12f
            setTextColor(Color.parseColor("#475569"))
            setPadding(0, 0, 0, (10 * density).toInt())
        })

        val cropView = CropPreviewView(this, curZoom, curPanX, curPanY, keyAlpha, keyTextColor).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(cropView)

        val zoomHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (12 * density).toInt(), 0, (4 * density).toInt())
        }
        zoomHeader.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = if (isEn) "Zoom" else "ទំហំពង្រីក"
            textSize = 12.5f
            setTextColor(Color.parseColor("#0F172A"))
        })
        val tvZoomVal = TextView(this).apply {
            text = "${(curZoom * 100).toInt()}%"
            textSize = 12.5f
            setTextColor(Color.parseColor("#1A73E8"))
        }
        zoomHeader.addView(tvZoomVal)
        container.addView(zoomHeader)

        val zoomControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val seekZoom = SeekBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            max = 250
            progress = ((curZoom - 1f) * 100f).toInt().coerceIn(0, 250)
        }

        fun makeSmallBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#0F172A"))
            setPadding((11 * density).toInt(), (6 * density).toInt(), (11 * density).toInt(), (6 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E2E8F0"))
                cornerRadius = 8f * density
            }
            setOnClickListener { onClick() }
        }

        val btnMinus = makeSmallBtn("−") {
            val next = (cropView.zoom - 0.2f).coerceIn(1f, 3.5f)
            cropView.updateZoomFromSlider(next)
            seekZoom.progress = ((next - 1f) * 100f).toInt().coerceIn(0, 250)
            tvZoomVal.text = "${(next * 100).toInt()}%"
        }
        val btnPlus = makeSmallBtn("+") {
            val next = (cropView.zoom + 0.2f).coerceIn(1f, 3.5f)
            cropView.updateZoomFromSlider(next)
            seekZoom.progress = ((next - 1f) * 100f).toInt().coerceIn(0, 250)
            tvZoomVal.text = "${(next * 100).toInt()}%"
        }
        val btnReset = makeSmallBtn(if (isEn) "Reset" else "ដើម") {
            cropView.resetTransform()
            seekZoom.progress = 0
            tvZoomVal.text = "100%"
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (6 * density).toInt() }
        }

        seekZoom.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                if (!fromUser) return
                val next = (1f + p / 100f).coerceIn(1f, 3.5f)
                tvZoomVal.text = "${(next * 100).toInt()}%"
                cropView.updateZoomFromSlider(next)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        cropView.onZoomChanged = { z ->
            seekZoom.progress = ((z - 1f) * 100f).toInt().coerceIn(0, 250)
            tvZoomVal.text = "${(z * 100).toInt()}%"
        }

        zoomControls.addView(btnMinus)
        zoomControls.addView(seekZoom)
        zoomControls.addView(btnPlus)
        zoomControls.addView(btnReset)
        container.addView(zoomControls)

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (isEn) "Crop & Zoom Background" else "កាត់ និងពង្រីករូបផ្ទៃខាងក្រោយ")
            .setView(container)
            .setPositiveButton(if (isEn) "Save" else "រក្សាទុកទីតាំង") { _, _ ->
                prefs.edit()
                    .putString("keyboard_theme", KeyboardTheme.CUSTOM.id)
                    .putFloat("custom_bg_zoom", cropView.zoom.coerceIn(1f, 3.5f))
                    .putFloat("custom_bg_pan_x", cropView.panX.coerceIn(-1f, 1f))
                    .putFloat("custom_bg_pan_y", cropView.panY.coerceIn(-1f, 1f))
                    .putLong("custom_bg_updated_at", System.currentTimeMillis())
                    .apply()
                refreshThemeSelectionUi()
                Toast.makeText(
                    this,
                    if (isEn) "Position & zoom saved!" else "បានរក្សាទុកទីតាំង និងពង្រីករួចរាល់!",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton(if (isEn) "Close" else "បិទ", null)
            .create()
        dialog.setOnDismissListener { cropView.release() }
        dialog.show()
    }

    private fun defaultColorsForTheme(theme: KeyboardTheme): Pair<Int, Int> =
        theme.defaultTextColors()

    private fun previewKeyBgForTheme(theme: KeyboardTheme): Int = when (theme) {
        KeyboardTheme.ONEUI_WHITE -> Color.WHITE
        KeyboardTheme.ONEUI_DARK -> Color.parseColor("#2C303A")
        KeyboardTheme.DEEP_DARK -> Color.parseColor("#1C1E24")
        KeyboardTheme.CUSTOM -> Color.parseColor("#1C2436")
    }

    private fun hideSoftKeyboardNow() {
        try {
            etTestBox.clearFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(etTestBox.windowToken, 0)
        } catch (_: Throwable) {
        }
    }

    private fun buildPaletteGridColors(): Array<IntArray> {
        val hues = floatArrayOf(0f, 30f, 60f, 120f, 150f, 180f, 210f, 240f, 270f, 300f)
        val tints = floatArrayOf(0.78f, 0.58f, 0.38f, 0.18f, 0f)
        val shades = floatArrayOf(0.80f, 0.62f, 0.45f, 0.30f, 0.18f)
        val hsv = FloatArray(3)
        return Array(10) { r ->
            IntArray(11) { c ->
                if (c == 0) {
                    val g = ((1f - r / 9f) * 255f).toInt().coerceIn(0, 255)
                    Color.rgb(g, g, g)
                } else {
                    hsv[0] = hues[c - 1]
                    hsv[1] = 1f
                    hsv[2] = 1f
                    val base = Color.HSVToColor(hsv)
                    val br = Color.red(base)
                    val bg = Color.green(base)
                    val bb = Color.blue(base)
                    if (r < 5) {
                        val t = tints[r]
                        Color.rgb(
                            (br + (255 - br) * t).toInt().coerceIn(0, 255),
                            (bg + (255 - bg) * t).toInt().coerceIn(0, 255),
                            (bb + (255 - bb) * t).toInt().coerceIn(0, 255)
                        )
                    } else {
                        val f = shades[r - 5]
                        Color.rgb(
                            (br * f).toInt().coerceIn(0, 255),
                            (bg * f).toInt().coerceIn(0, 255),
                            (bb * f).toInt().coerceIn(0, 255)
                        )
                    }
                }
            }
        }
    }

    private fun drawCheckerboard(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, cellSize: Float) {
        val pLight = Paint().apply { color = Color.parseColor("#D4D4D8") }
        val pDark = Paint().apply { color = Color.parseColor("#9CA3AF") }
        canvas.drawRect(left, top, right, bottom, pLight)
        var y = top
        var row = 0
        while (y < bottom) {
            var x = left
            var col = row % 2
            while (x < right) {
                if (col % 2 == 1) {
                    canvas.drawRect(
                        x,
                        y,
                        minOf(right, x + cellSize),
                        minOf(bottom, y + cellSize),
                        pDark
                    )
                }
                x += cellSize
                col++
            }
            y += cellSize
            row++
        }
    }

    private inner class ColorGridView(
        context: Context,
        private val palette: Array<IntArray>,
        private val onPickRgb: (Int) -> Unit
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * density
            color = Color.WHITE
        }
        private val selShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.8f * density
            color = Color.argb(115, 0, 0, 0)
        }
        private val clipPath = Path()
        private val boundsRect = RectF()
        private val selRect = RectF()
        var selectedRgb: Int = Color.WHITE
            set(value) {
                field = value and 0x00FFFFFF
                invalidate()
            }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast((220 * density).toInt())
            val h = (w * 10f / 11f).toInt()
            setMeasuredDimension(w, h)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cw = width / 11f
            val ch = height / 10f
            boundsRect.set(0f, 0f, width.toFloat(), height.toFloat())
            clipPath.reset()
            clipPath.addRoundRect(boundsRect, 6f * density, 6f * density, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            var selR = -1
            var selC = -1
            for (r in 0 until 10) {
                for (c in 0 until 11) {
                    val col = palette[r][c]
                    cellPaint.color = col
                    canvas.drawRect(c * cw, r * ch, (c + 1) * cw + 0.5f, (r + 1) * ch + 0.5f, cellPaint)
                    if ((col and 0x00FFFFFF) == selectedRgb) {
                        selR = r
                        selC = c
                    }
                }
            }
            canvas.restore()
            if (selR >= 0 && selC >= 0) {
                val inset = 1.5f * density
                selRect.set(
                    selC * cw + inset,
                    selR * ch + inset,
                    (selC + 1) * cw - inset,
                    (selR + 1) * ch - inset
                )
                canvas.drawRoundRect(selRect, 3f * density, 3f * density, selShadowPaint)
                canvas.drawRoundRect(selRect, 3f * density, 3f * density, selPaint)
            }
        }

        private fun pickAt(x: Float, y: Float) {
            if (width <= 0 || height <= 0) return
            val c = ((x / width) * 11f).toInt().coerceIn(0, 10)
            val r = ((y / height) * 10f).toInt().coerceIn(0, 9)
            val picked = palette[r][c]
            selectedRgb = picked
            onPickRgb(picked)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    pickAt(event.x, event.y)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    pickAt(event.x, event.y)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private inner class OpacityCheckerBar(
        context: Context,
        private val onAlphaChanged: (Int) -> Unit
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = Color.argb(45, 255, 255, 255)
        }
        private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val thumbBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 0, 0, 0)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
        private val clipPath = Path()
        private val trackRect = RectF()
        var baseRgb: Int = Color.WHITE
            set(value) {
                field = value and 0x00FFFFFF
                invalidate()
            }
        var alphaVal: Int = 255
            set(value) {
                field = value.coerceIn(0, 255)
                invalidate()
            }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast((180 * density).toInt())
            val h = (26 * density).toInt()
            setMeasuredDimension(w, h)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val padX = 11f * density
            val barH = 18f * density
            val top = (height - barH) / 2f
            val bottom = top + barH
            val left = padX
            val right = width - padX
            if (right <= left) return

            trackRect.set(left, top, right, bottom)
            val r = barH / 2f
            clipPath.reset()
            clipPath.addRoundRect(trackRect, r, r, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            drawCheckerboard(canvas, left, top, right, bottom, 5f * density)
            val pure = (0xFF shl 24) or baseRgb
            val clear = baseRgb
            trackPaint.shader = LinearGradient(left, 0f, right, 0f, clear, pure, Shader.TileMode.CLAMP)
            canvas.drawRect(trackRect, trackPaint)
            canvas.restore()
            canvas.drawRoundRect(trackRect, r, r, strokePaint)

            val ratio = alphaVal / 255f
            val cx = left + ratio * (right - left)
            val cy = height / 2f
            val thumbR = 10.5f * density
            canvas.drawCircle(cx, cy, thumbR, thumbPaint)
            canvas.drawCircle(cx, cy, thumbR, thumbBorderPaint)
        }

        private fun updateFromX(x: Float) {
            val padX = 11f * density
            val span = (width - 2f * padX).coerceAtLeast(1f)
            val ratio = ((x - padX) / span).coerceIn(0f, 1f)
            val next = (ratio * 255f).toInt().coerceIn(0, 255)
            alphaVal = next
            onAlphaChanged(next)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    updateFromX(event.x)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    updateFromX(event.x)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private inner class SplitCapsulePreviewView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = Color.argb(60, 255, 255, 255)
        }
        private val clipPath = Path()
        private val rect = RectF()
        var currentColor: Int = Color.WHITE
            set(value) {
                field = value
                invalidate()
            }
        var newColor: Int = Color.WHITE
            set(value) {
                field = value
                invalidate()
            }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension((108 * density).toInt(), (32 * density).toInt())
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            rect.set(1f, 1f, width - 1f, height - 1f)
            val rad = rect.height() / 2f
            clipPath.reset()
            clipPath.addRoundRect(rect, rad, rad, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            drawCheckerboard(canvas, rect.left, rect.top, rect.right, rect.bottom, 5f * density)
            val midX = rect.centerX()
            fillPaint.color = currentColor
            canvas.drawRect(rect.left, rect.top, midX, rect.bottom, fillPaint)
            fillPaint.color = newColor
            canvas.drawRect(midX, rect.top, rect.right, rect.bottom, fillPaint)
            canvas.restore()
            canvas.drawRoundRect(rect, rad, rad, borderPaint)
        }
    }

    private inner class CheckerCircleSwatchView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
            color = Color.argb(65, 255, 255, 255)
        }
        private val clipPath = Path()
        var swatchColor: Int? = null
            set(value) {
                field = value
                invalidate()
            }
        var isSelectedSwatch: Boolean = false
            set(value) {
                field = value
                invalidate()
            }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = (minOf(width, height) / 2f) - 2f * density
            if (r <= 1f) return
            val col = swatchColor
            if (col == null) {
                fillPaint.color = Color.parseColor("#2E2E32")
                canvas.drawCircle(cx, cy, r, fillPaint)
                strokePaint.color = Color.argb(45, 255, 255, 255)
                strokePaint.strokeWidth = 1f * density
                canvas.drawCircle(cx, cy, r, strokePaint)
            } else {
                clipPath.reset()
                clipPath.addCircle(cx, cy, r, Path.Direction.CW)
                canvas.save()
                canvas.clipPath(clipPath)
                drawCheckerboard(canvas, cx - r, cy - r, cx + r, cy + r, 4.5f * density)
                fillPaint.color = col
                canvas.drawCircle(cx, cy, r, fillPaint)
                canvas.restore()
                strokePaint.color = if (isSelectedSwatch) Color.WHITE else Color.argb(80, 255, 255, 255)
                strokePaint.strokeWidth = if (isSelectedSwatch) 2.2f * density else 1f * density
                canvas.drawCircle(cx, cy, r, strokePaint)
            }
        }
    }

    private fun loadRecentColors(prefs: android.content.SharedPreferences): MutableList<Int> {
        val raw = prefs.getString("recent_text_colors_v1", null) ?: return mutableListOf()
        val list = mutableListOf<Int>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val c = arr.optInt(i)
                if (!list.contains(c)) list.add(c)
            }
        } catch (_: Throwable) {
        }
        return list.take(6).toMutableList()
    }

    private fun saveRecentColors(prefs: android.content.SharedPreferences, colors: List<Int>) {
        val arr = JSONArray()
        colors.take(6).forEach { arr.put(it) }
        prefs.edit().putString("recent_text_colors_v1", arr.toString()).apply()
    }

    private fun showCustomTextColorDialog() {
        hideSoftKeyboardNow()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val isEn = isEnglishAppLang()
        val activeTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val (defTop, defBottom) = defaultColorsForTheme(activeTheme)

        val (initTopEnabled, initTopColor) = ThemeColorPrefs.readTopColor(prefs, activeTheme)
        val (initBotEnabled, initBotColor) = ThemeColorPrefs.readBottomColor(prefs, activeTheme)

        var draftTopEnabled = initTopEnabled
        var draftTopColor = initTopColor
        var draftBotEnabled = initBotEnabled
        var draftBotColor = initBotColor
        var editingTop = true
        val recentList = loadRecentColors(prefs)

        val density = resources.displayMetrics.density
        val palette = buildPaletteGridColors()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#242426"))
                cornerRadius = 24f * density
                setStroke((1 * density).toInt().coerceAtLeast(1), Color.argb(32, 255, 255, 255))
            }
        }

        val topSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val hPad = (16 * density).toInt()
            setPadding(hPad, (16 * density).toInt(), hPad, (8 * density).toInt())
        }

        // Top / Bottom segmented selector
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val pad = (4 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1A1A1C"))
                cornerRadius = 12f * density
            }
        }

        fun makeTabBtn(label: String): Pair<LinearLayout, Pair<View, TextView>> {
            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams((13 * density).toInt(), (13 * density).toInt()).apply {
                    marginEnd = (7 * density).toInt()
                }
            }
            val tv = TextView(this).apply {
                text = label
                textSize = 12.5f
                gravity = Gravity.CENTER
            }
            val btn = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, (36 * density).toInt(), 1f)
                addView(dot)
                addView(tv)
            }
            return btn to (dot to tv)
        }

        val (btnTabTop, topTabViews) = makeTabBtn(if (isEn) "Top Text" else "អក្សរខាងលើ")
        val (btnTabBot, botTabViews) = makeTabBtn(if (isEn) "Bottom Text" else "អក្សរខាងក្រោម")
        tabBar.addView(btnTabTop)
        tabBar.addView(btnTabBot)
        topSection.addView(tabBar)

        // Current | [ Capsule ] | New
        val compareRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, (14 * density).toInt(), 0, (10 * density).toInt())
        }
        compareRow.addView(TextView(this).apply {
            text = if (isEn) "Current" else "បច្ចុប្បន្ន"
            textSize = 13f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor("#D4D4D8"))
            layoutParams = LinearLayout.LayoutParams((56 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = (12 * density).toInt()
            }
        })
        val capsuleView = SplitCapsulePreviewView(this)
        compareRow.addView(capsuleView)
        compareRow.addView(TextView(this).apply {
            text = if (isEn) "New" else "ថ្មី"
            textSize = 13f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor("#D4D4D8"))
            layoutParams = LinearLayout.LayoutParams((56 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = (12 * density).toInt()
            }
        })
        topSection.addView(compareRow)

        // Compact live keycap preview (Top/Bottom on active theme key fill)
        val previewStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (10 * density).toInt())
        }
        val keyPreviewCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((14 * density).toInt(), (5 * density).toInt(), (14 * density).toInt(), (5 * density).toInt())
            background = GradientDrawable().apply {
                setColor(previewKeyBgForTheme(activeTheme))
                cornerRadius = 10f * density
                setStroke((1 * density).toInt().coerceAtLeast(1), Color.argb(45, 255, 255, 255))
            }
        }
        val tvPreviewTopKh = TextView(this).apply {
            text = "ក"
            textSize = 14.5f
            gravity = Gravity.CENTER
        }
        val tvPreviewBotKh = TextView(this).apply {
            text = "ខ"
            textSize = 10.5f
            gravity = Gravity.CENTER
        }
        val khCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, 0, (12 * density).toInt(), 0)
            addView(tvPreviewTopKh)
            addView(tvPreviewBotKh)
        }
        val tvPreviewTopEn = TextView(this).apply {
            text = "A"
            textSize = 14.5f
            gravity = Gravity.CENTER
        }
        val tvPreviewBotEn = TextView(this).apply {
            text = "a"
            textSize = 10.5f
            gravity = Gravity.CENTER
        }
        val enCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding((12 * density).toInt(), 0, 0, 0)
            addView(tvPreviewTopEn)
            addView(tvPreviewBotEn)
        }
        keyPreviewCard.addView(khCol)
        keyPreviewCard.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams((1 * density).toInt().coerceAtLeast(1), (22 * density).toInt())
            setBackgroundColor(Color.argb(60, 148, 163, 184))
        })
        keyPreviewCard.addView(enCol)
        val tvAlphaPercent = TextView(this).apply {
            textSize = 11.5f
            setTextColor(Color.parseColor("#A1A1AA"))
            setPadding((10 * density).toInt(), 0, 0, 0)
        }
        previewStrip.addView(keyPreviewCard)
        previewStrip.addView(tvAlphaPercent)
        topSection.addView(previewStrip)

        // Late-bound UI refs
        lateinit var gridView: ColorGridView
        lateinit var opacityBar: OpacityCheckerBar
        val recentViews = mutableListOf<CheckerCircleSwatchView>()

        fun activeEffectiveDraftColor(): Int =
            if (editingTop) {
                if (draftTopEnabled) draftTopColor else defTop
            } else {
                if (draftBotEnabled) draftBotColor else defBottom
            }

        fun activeEffectiveInitColor(): Int =
            if (editingTop) {
                if (initTopEnabled) initTopColor else defTop
            } else {
                if (initBotEnabled) initBotColor else defBottom
            }

        fun setActiveDraftColor(col: Int) {
            if (editingTop) {
                draftTopEnabled = true
                draftTopColor = col
            } else {
                draftBotEnabled = true
                draftBotColor = col
            }
        }

        fun syncUi() {
            val topPreview = if (draftTopEnabled) draftTopColor else defTop
            val botPreview = if (draftBotEnabled) draftBotColor else defBottom
            val curActive = activeEffectiveDraftColor()
            val curInit = activeEffectiveInitColor()

            btnTabTop.background = if (editingTop) GradientDrawable().apply {
                setColor(Color.parseColor("#36363A"))
                cornerRadius = 9f * density
            } else null
            btnTabBot.background = if (!editingTop) GradientDrawable().apply {
                setColor(Color.parseColor("#36363A"))
                cornerRadius = 9f * density
            } else null

            topTabViews.second.setTextColor(if (editingTop) Color.WHITE else Color.parseColor("#A1A1AA"))
            botTabViews.second.setTextColor(if (!editingTop) Color.WHITE else Color.parseColor("#A1A1AA"))

            topTabViews.first.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(topPreview)
                setStroke((1 * density).toInt().coerceAtLeast(1), Color.argb(95, 255, 255, 255))
            }
            botTabViews.first.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(botPreview)
                setStroke((1 * density).toInt().coerceAtLeast(1), Color.argb(95, 255, 255, 255))
            }

            capsuleView.currentColor = curInit
            capsuleView.newColor = curActive

            tvPreviewTopKh.setTextColor(topPreview)
            tvPreviewTopEn.setTextColor(topPreview)
            tvPreviewBotKh.setTextColor(botPreview)
            tvPreviewBotEn.setTextColor(botPreview)
            tvAlphaPercent.text = "${((Color.alpha(curActive) / 255f) * 100f).toInt()}%"

            gridView.selectedRgb = curActive and 0x00FFFFFF
            opacityBar.baseRgb = curActive and 0x00FFFFFF
            opacityBar.alphaVal = Color.alpha(curActive)

            recentViews.forEachIndexed { idx, sw ->
                val rc = recentList.getOrNull(idx)
                sw.swatchColor = rc
                sw.isSelectedSwatch = rc != null && rc == curActive
            }
        }

        gridView = ColorGridView(this, palette) { rgbPicked ->
            val a = Color.alpha(activeEffectiveDraftColor())
            val nextCol = (a shl 24) or (rgbPicked and 0x00FFFFFF)
            setActiveDraftColor(nextCol)
            syncUi()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        topSection.addView(gridView)

        opacityBar = OpacityCheckerBar(this) { newAlpha ->
            val curRgb = activeEffectiveDraftColor() and 0x00FFFFFF
            setActiveDraftColor((newAlpha shl 24) or curRgb)
            syncUi()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (14 * density).toInt()
                bottomMargin = (8 * density).toInt()
            }
        }
        topSection.addView(opacityBar)

        // Recently used colors header + dotted line
        val recentHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (8 * density).toInt(), 0, (10 * density).toInt())
        }
        recentHeader.addView(TextView(this).apply {
            text = if (isEn) "Recently used colors" else "ពណ៌ដែលទើបប្រើថ្មីៗ"
            textSize = 12f
            setTextColor(Color.parseColor("#9E9EA4"))
            setPadding(0, 0, (10 * density).toInt(), 0)
        })
        recentHeader.addView(object : View(this) {
            private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#52525B")
                strokeWidth = 1.2f * density
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(2.5f * density, 4f * density), 0f)
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                canvas.drawLine(0f, height / 2f, width.toFloat(), height / 2f, dashPaint)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, (6 * density).toInt(), 1f)
        })
        topSection.addView(recentHeader)

        val recentRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, (10 * density).toInt())
        }
        val swatchSize = (38 * density).toInt()
        for (i in 0 until 6) {
            val slot = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, swatchSize + (4 * density).toInt(), 1f)
            }
            val sw = CheckerCircleSwatchView(this).apply {
                layoutParams = LinearLayout.LayoutParams(swatchSize, swatchSize)
                setOnClickListener {
                    val col = swatchColor ?: return@setOnClickListener
                    setActiveDraftColor(col)
                    syncUi()
                }
            }
            recentViews.add(sw)
            slot.addView(sw)
            recentRow.addView(slot)
        }
        topSection.addView(recentRow)
        root.addView(topSection)

        // Bottom Divider + [ លំនាំដើម | បោះបង់ | រួចរាល់ ]
        root.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * density).toInt().coerceAtLeast(1)
            )
            setBackgroundColor(Color.parseColor("#3A3A3E"))
        })

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (50 * density).toInt()
            )
        }

        val dialog = AlertDialog.Builder(this)
            .setView(root)
            .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        fun makeBottomBtn(label: String, textColorHex: String, bold: Boolean, onClick: () -> Unit): TextView =
            TextView(this).apply {
                text = label
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(textColorHex))
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { onClick() }
            }

        val btnDefault = makeBottomBtn(if (isEn) "Default" else "លំនាំដើម", "#D4D4D8", false) {
            if (editingTop) {
                draftTopEnabled = false
                draftTopColor = defTop
            } else {
                draftBotEnabled = false
                draftBotColor = defBottom
            }
            syncUi()
        }
        val btnCancel = makeBottomBtn(if (isEn) "Cancel" else "បោះបង់", "#60A5FA", false) {
            dialog.dismiss()
        }
        val btnDone = makeBottomBtn(if (isEn) "Done" else "រួចរាល់", "#60A5FA", true) {
            val updatedRecent = recentList.toMutableList()
            fun pushRec(col: Int) {
                updatedRecent.remove(col)
                updatedRecent.add(0, col)
            }
            if (draftBotEnabled && (!initBotEnabled || draftBotColor != initBotColor)) {
                pushRec(draftBotColor)
            }
            if (draftTopEnabled && (!initTopEnabled || draftTopColor != initTopColor)) {
                pushRec(draftTopColor)
            }
            if (draftTopEnabled && editingTop) pushRec(draftTopColor)
            if (draftBotEnabled && !editingTop) pushRec(draftBotColor)

            ThemeColorPrefs.saveColors(
                prefs,
                activeTheme,
                draftTopEnabled,
                draftTopColor,
                draftBotEnabled,
                draftBotColor
            )
            saveRecentColors(prefs, updatedRecent)
            refreshThemeSelectionUi()
            dialog.dismiss()
        }

        bottomBar.addView(btnDefault)
        bottomBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams((1 * density).toInt().coerceAtLeast(1), (20 * density).toInt())
            setBackgroundColor(Color.parseColor("#3A3A3E"))
        })
        bottomBar.addView(btnCancel)
        bottomBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams((1 * density).toInt().coerceAtLeast(1), (20 * density).toInt())
            setBackgroundColor(Color.parseColor("#3A3A3E"))
        })
        bottomBar.addView(btnDone)
        root.addView(bottomBar)

        btnTabTop.setOnClickListener {
            editingTop = true
            syncUi()
        }
        btnTabBot.setOnClickListener {
            editingTop = false
            syncUi()
        }

        syncUi()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        dialog.setOnDismissListener { hideSoftKeyboardNow() }
        dialog.show()
    }

    private fun refreshThemeSelectionUi() {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val isEn = ThemeColorPrefs.isEnglishAppLang(prefs)
        val activeTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val opacity = prefs.getFloat("custom_bg_key_alpha", 0.28f).coerceIn(0.08f, 0.68f)
        val topDotCol = ThemeColorPrefs.readTopColor(prefs, activeTheme).second
        val botDotCol = ThemeColorPrefs.readBottomColor(prefs, activeTheme).second
        val density = resources.displayMetrics.density

        tvActiveThemeBadge.text = activeTheme.label(isEn)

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

        val gifFile = File(filesDir, "custom_kb_bg.gif")
        val jpgFile = File(filesDir, "custom_kb_bg.jpg")
        val hasGif = gifFile.exists()
        val hasJpg = jpgFile.exists()
        val hasBg = hasGif || hasJpg
        layoutCustomThemeControls.visibility = if (activeTheme == KeyboardTheme.CUSTOM) View.VISIBLE else View.GONE
        btnCropCustomBg.visibility = if (hasBg) View.VISIBLE else View.GONE
        btnClearCustomBg.visibility = if (hasBg) View.VISIBLE else View.GONE
        btnPickCustomBg.text = if (isEn) {
            if (hasBg) "Change Photo / GIF" else "Photo / GIF"
        } else {
            if (hasBg) "ប្តូររូប / រូបចលនា" else "រូបភាព / រូបចលនា"
        }
        tvCustomOpacityValue.text = "${(opacity * 100).toInt()}%"
        seekCustomKeyOpacity.progress = ((opacity - 0.08f) * 100f).toInt().coerceIn(0, 60)

        viewTopTextColorDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(topDotCol)
            setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor("#94A3B8"))
        }
        viewBottomTextColorDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(botDotCol)
            setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor("#94A3B8"))
        }

        if (hasGif) {
            try {
                val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(gifFile))
                if (drawable is AnimatedImageDrawable) {
                    drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    drawable.start()
                }
                ivCustomBgPreview.setImageDrawable(drawable)
                ivCustomBgPreview.visibility = View.VISIBLE
            } catch (_: Throwable) {
                ivCustomBgPreview.visibility = View.GONE
            }
        } else if (hasJpg) {
            try {
                val thumb = BitmapFactory.decodeFile(jpgFile.absolutePath)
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
        val isEn = isEnglishAppLang()
        val guide = if (isEn) {
            """
                • Tap = Type top character
                • Flick Down = Type bottom character
                • Long-press ។ = Insert Khmer ៈ punctuation
                • Single tap Space = Insert space
                • Double-tap Spacebar fast = Save last typed word to Saved Words
                • Swipe Space left/right = Switch Language (Khmer ↔ English)
                • Hold Space & slide left/right = Move cursor
                • Built-in Next-Word Prediction & English Spell Check (100k+ words) work automatically
                • Swipe left across keyboard = Delete 1 character
                • Open App or tap Palette button = Switch Themes, set Photo/GIF, Crop/Zoom & customize top/bottom key text colors per theme
                • Two-finger swipe up/down = Show or hide the Number Row
                • Tap ⚙ on suggestion bar = Clipboard, Saved Words, 10 Samsung (5) & iPhone (5) Sounds, Size, and Keyboard Mode
            """.trimIndent()
        } else {
            """
                • ចុចធម្មតា = វាយអក្សរខាងលើ
                • អូសចុះក្រោម = វាយអក្សរខាងក្រោម
                • សង្កត់ ។ យូរបន្តិច = វាយសញ្ញា ៈ
                • ចុចដកឃ្លាម្ដង = ដកឃ្លាធម្មតា
                • ចុចដកឃ្លាលឿន ២ ដង = រក្សាទុកពាក្យចូលវចនានុក្រមផ្ទាល់ខ្លួន
                • អូសដកឃ្លាទៅឆ្វេង ឬស្ដាំ = ប្ដូរភាសា (ខ្មែរ ↔ អង់គ្លេស)
                • សង្កត់ដកឃ្លាឱ្យជាប់ រួចអូសឆ្វេង/ស្ដាំ = ផ្លាស់ទីទស្សន៍ទ្រនិច
                • ព្យាករណ៍ពាក្យបន្ទាប់ & អក្ខរាវិរុទ្ធ English (១០០,០០០+ ពាក្យ) ដំណើរការដោយស្វ័យប្រវត្តិ
                • អូសលើផ្ទៃក្តារចុចទៅឆ្វេង = លុបអក្សរ ១ តួ
                • បើកកម្មវិធី ឬចុចប៊ូតុងពណ៌ = ប្តូរផ្ទៃ, ដាក់រូបភាព/រូបចលនា, កាត់/ពង្រីក និងពណ៌អក្សរលើ/ក្រោមតាមផ្ទៃនីមួយៗ
                • អូសម្រាមដៃ ២ ចុះ/ឡើង = បិទ ឬបើកជួរលេខ
                • ចុច ⚙ កៀនឆ្វេងបន្ទាត់ទស្សទាយ = ក្តារតម្បៀតខ្ទាស់, ពាក្យបានរក្សាទុក, សំឡេង Samsung (៥) & iPhone (៥), ទំហំ និងទម្រង់ក្តារចុច
            """.trimIndent()
        }

        AlertDialog.Builder(this)
            .setTitle(
                if (isEn) {
                    "Khmer Easy Keyboard v1.5.3 Guide"
                } else {
                    "របៀបប្រើប្រាស់ Khmer Easy Keyboard v1.5.3"
                }
            )
            .setMessage(guide)
            .setPositiveButton(if (isEn) "OK" else "យល់ព្រម", null)
            .show()
    }
}
