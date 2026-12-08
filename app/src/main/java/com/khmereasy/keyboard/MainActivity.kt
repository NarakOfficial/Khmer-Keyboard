package com.khmereasy.keyboard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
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
    private lateinit var btnCropCustomBg: TextView
    private lateinit var btnClearCustomBg: TextView
    private lateinit var tvCustomOpacityValue: TextView
    private lateinit var seekCustomKeyOpacity: SeekBar
    private lateinit var viewCustomTextColorDot: View
    private lateinit var tvCustomTextColorHex: TextView
    private lateinit var layoutTextColorSwatches: LinearLayout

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
        val btnClearTest = findViewById<TextView>(R.id.btnClearTest)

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
        tvCustomOpacityValue = findViewById(R.id.tvCustomOpacityValue)
        seekCustomKeyOpacity = findViewById(R.id.seekCustomKeyOpacity)
        viewCustomTextColorDot = findViewById(R.id.viewCustomTextColorDot)
        tvCustomTextColorHex = findViewById(R.id.tvCustomTextColorHex)
        layoutTextColorSwatches = findViewById(R.id.layoutTextColorSwatches)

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

        cardGuide.setOnClickListener {
            showUserGuideDialog()
        }

        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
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
            Toast.makeText(this, "មិនអាចបើករូបភាព ឬ GIF នេះបានទេ", Toast.LENGTH_SHORT).show()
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
        val curZoom = prefs.getFloat("custom_bg_zoom", 1f).coerceIn(1f, 3.5f)
        val curPanX = prefs.getFloat("custom_bg_pan_x", 0f).coerceIn(-1f, 1f)
        val curPanY = prefs.getFloat("custom_bg_pan_y", 0f).coerceIn(-1f, 1f)
        val keyAlpha = prefs.getFloat("custom_bg_key_alpha", 0.28f).coerceIn(0.08f, 0.68f)
        val keyTextColor = prefs.getInt("custom_key_text_color", Color.WHITE)
        val density = resources.displayMetrics.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * density).toInt()
            setPadding(pad, (12 * density).toInt(), pad, (6 * density).toInt())
        }

        container.addView(TextView(this).apply {
            text = "អូសរូបដើម្បីរំកិល និងប្រើ Zoom ខាងក្រោម (ឬ Pinch ២ម្រាម)"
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
            text = "ទំហំពង្រីក (Zoom)"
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
        val btnReset = makeSmallBtn("ដើម") {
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
            .setTitle("កាត់ និងពង្រីករូប Background")
            .setView(container)
            .setPositiveButton("រក្សាទុកទីតាំង") { _, _ ->
                prefs.edit()
                    .putString("keyboard_theme", KeyboardTheme.CUSTOM.id)
                    .putFloat("custom_bg_zoom", cropView.zoom.coerceIn(1f, 3.5f))
                    .putFloat("custom_bg_pan_x", cropView.panX.coerceIn(-1f, 1f))
                    .putFloat("custom_bg_pan_y", cropView.panY.coerceIn(-1f, 1f))
                    .putLong("custom_bg_updated_at", System.currentTimeMillis())
                    .apply()
                refreshThemeSelectionUi()
                Toast.makeText(this, "បានរក្សាទុកទីតាំង និងពង្រីករួចរាល់!", Toast.LENGTH_SHORT).show()
                etTestBox.requestFocus()
            }
            .setNegativeButton("បិទ", null)
            .create()
        dialog.setOnDismissListener { cropView.release() }
        dialog.show()
    }

    private fun showCustomTextColorDialog() {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val initial = prefs.getInt("custom_key_text_color", Color.WHITE)
        var r = Color.red(initial)
        var g = Color.green(initial)
        var b = Color.blue(initial)
        val density = resources.displayMetrics.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * density).toInt()
            setPadding(pad, (12 * density).toInt(), pad, (6 * density).toInt())
        }

        val previewBox = TextView(this).apply {
            text = "ឆ ឈ ក ខ A B C 1 2 3"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding((12 * density).toInt(), (14 * density).toInt(), (12 * density).toInt(), (14 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = 12f * density
            }
        }
        val hexTv = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 12.5f
            setTextColor(Color.parseColor("#475569"))
            setPadding(0, (8 * density).toInt(), 0, (4 * density).toInt())
        }

        fun updatePreview() {
            val col = Color.rgb(r, g, b)
            previewBox.setTextColor(col)
            hexTv.text = String.format("#%06X", 0xFFFFFF and col)
        }
        updatePreview()

        container.addView(previewBox)
        container.addView(hexTv)

        fun addChannelSlider(label: String, initialVal: Int, onChange: (Int) -> Unit) {
            val lbl = TextView(this).apply {
                text = "$label: $initialVal"
                textSize = 12f
                setTextColor(Color.parseColor("#0F172A"))
                setPadding(0, (6 * density).toInt(), 0, 0)
            }
            val bar = SeekBar(this).apply {
                max = 255
                progress = initialVal
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        lbl.text = "$label: $p"
                        onChange(p)
                        updatePreview()
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })
            }
            container.addView(lbl)
            container.addView(bar)
        }

        addChannelSlider("ក្រហម (Red)", r) { r = it }
        addChannelSlider("បៃតង (Green)", g) { g = it }
        addChannelSlider("ខៀវ (Blue)", b) { b = it }

        AlertDialog.Builder(this)
            .setTitle("ជ្រើសពណ៌តួអក្សរលើក្តារចុច")
            .setView(container)
            .setPositiveButton("ប្រើពណ៌នេះ") { _, _ ->
                val chosen = Color.rgb(r, g, b)
                prefs.edit()
                    .putString("keyboard_theme", KeyboardTheme.CUSTOM.id)
                    .putInt("custom_key_text_color", chosen)
                    .putLong("custom_bg_updated_at", System.currentTimeMillis())
                    .apply()
                refreshThemeSelectionUi()
                etTestBox.requestFocus()
            }
            .setNegativeButton("បោះបង់", null)
            .show()
    }

    private fun refreshThemeSelectionUi() {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val activeTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val opacity = prefs.getFloat("custom_bg_key_alpha", 0.28f).coerceIn(0.08f, 0.68f)
        val textColor = prefs.getInt("custom_key_text_color", Color.WHITE)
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

        val gifFile = File(filesDir, "custom_kb_bg.gif")
        val jpgFile = File(filesDir, "custom_kb_bg.jpg")
        val hasGif = gifFile.exists()
        val hasJpg = jpgFile.exists()
        val hasBg = hasGif || hasJpg
        layoutCustomThemeControls.visibility = if (activeTheme == KeyboardTheme.CUSTOM) View.VISIBLE else View.GONE
        btnCropCustomBg.visibility = if (hasBg) View.VISIBLE else View.GONE
        btnClearCustomBg.visibility = if (hasBg) View.VISIBLE else View.GONE
        btnPickCustomBg.text = if (hasBg) "ប្តូររូប / GIF" else "រូបភាព / GIF"
        tvCustomOpacityValue.text = "${(opacity * 100).toInt()}%"
        seekCustomKeyOpacity.progress = ((opacity - 0.08f) * 100f).toInt().coerceIn(0, 60)

        viewCustomTextColorDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(textColor)
            setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor("#94A3B8"))
        }
        tvCustomTextColorHex.text = String.format("#%06X", 0xFFFFFF and textColor)

        layoutTextColorSwatches.removeAllViews()
        val presets = intArrayOf(
            Color.WHITE,
            Color.parseColor("#0F172A"),
            Color.parseColor("#FEF08A"),
            Color.parseColor("#93C5FD"),
            Color.parseColor("#86EFAC"),
            Color.parseColor("#F9A8D4"),
            Color.parseColor("#FDBA74"),
            Color.parseColor("#C4B5FD")
        )
        val dotPx = (24 * density).toInt()
        presets.forEach { preset ->
            val selected = preset == textColor
            layoutTextColorSwatches.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dotPx, dotPx).apply {
                    marginEnd = (6 * density).toInt()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(preset)
                    setStroke(
                        if (selected) (2.5f * density).toInt().coerceAtLeast(2) else (1 * density).toInt().coerceAtLeast(1),
                        if (selected) Color.parseColor("#1A73E8") else Color.parseColor("#CBD5E1")
                    )
                }
                setOnClickListener {
                    prefs.edit()
                        .putString("keyboard_theme", KeyboardTheme.CUSTOM.id)
                        .putInt("custom_key_text_color", preset)
                        .putLong("custom_bg_updated_at", System.currentTimeMillis())
                        .apply()
                    refreshThemeSelectionUi()
                }
            })
        }
        layoutTextColorSwatches.addView(TextView(this).apply {
            text = "🎨 ផ្សេងទៀត"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#1E293B"))
            setPadding((9 * density).toInt(), (4 * density).toInt(), (9 * density).toInt(), (4 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F1F5F9"))
                cornerRadius = 999f
                setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor("#CBD5E1"))
            }
            setOnClickListener {
                showCustomTextColorDialog()
            }
        })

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
        val guide = """
            • ចុចធម្មតា (Tap) = វាយអក្សរខាងលើ
            • អូសចុះក្រោម (Flick Down) = វាយអក្សរខាងក្រោម
            • ចុច Space ម្ដង = ដកឃ្លាធម្មតា (Space)
            • អូស Space ទៅឆ្វេង ឬស្ដាំ = ប្ដូរភាសា (ខ្មែរ ↔ ENGLISH)
            • សង្កត់ Space ឱ្យជាប់ រួចអូសឆ្វេង/ស្ដាំ = ផ្លាស់ទី Cursor
            • ចុចលឿនលើ Space ២ដង = រក្សាទុកពាក្យដែលបានវាយ
            • អូសលើផ្ទៃ Keyboard ទៅឆ្វេង = លុបអក្សរ ១ តួ
            • សង្កត់ ··· ឬបើកកម្មវិធី = ប្តូរ Theme, ដាក់រូបភាព/GIF, កាត់/ពង្រីក និងពណ៌អក្សរ
            • កែអក្សរអង់គ្លេសស្វ័យប្រវត្តិ (Auto-Spell EN) ដោយវចនានុក្រមពេញ 125,000+ ពាក្យ
            • ចុច ⚙ កៀនឆ្វេងបន្ទាត់ទស្សទាយ = Settings + Clipboard + Sound + Vibration + Size
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("របៀបប្រើប្រាស់ Khmer Easy Keyboard v1.4.1")
            .setMessage(guide)
            .setPositiveButton("យល់ព្រម", null)
            .show()
    }
}
