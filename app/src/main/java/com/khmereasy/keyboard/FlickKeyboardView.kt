package com.khmereasy.keyboard

import android.animation.ValueAnimator
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.OverScroller
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class FlickKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface OnKeyboardActionListener {
        fun onCommitText(text: String)
        fun onBackspace()
        fun onEnter()
        fun onApplySuggestion(word: String)
        fun onSaveLastWord()
        fun onThemeChanged(theme: KeyboardTheme)
        fun getSavedWords(): List<String>
        fun onDeleteSavedWord(word: String)
        fun onClearSavedWords()
        fun onKeyboardScaleChanged(scale: Float)
        fun onKeyCornerRadiusChanged(dp: Float)
        fun onKeyTextScaleChanged(scale: Float)
        fun onSoundEnabledChanged(enabled: Boolean)
        fun onSoundProfileChanged(profile: KeyboardSoundProfile)
        fun onSoundVolumeChanged(volume: Float)
        fun onVibrationEnabledChanged(enabled: Boolean)
        fun onEnglishAutoSpellChanged(enabled: Boolean)
        fun onNumberRowVisibleChanged(visible: Boolean)
    }

    var listener: OnKeyboardActionListener? = null

    private var mode: KeyboardMode = KeyboardMode.KHMER
    private var previousLang: KeyboardMode = KeyboardMode.KHMER
    private var currentTheme: KeyboardTheme = KeyboardTheme.ONEUI_WHITE
    private var keyHeightScale: Float = 1.0f
    private var keyCornerRadiusDp: Float = 11f
    private var keyTextScale: Float = 1.0f
    private var showNumberRow: Boolean = true
    private var zeroSpaceEnabled: Boolean = false
    private var soundEnabled: Boolean = true
    private var soundProfile: KeyboardSoundProfile = KeyboardSoundProfile.IOS
    private var soundVolume: Float = 0.75f
    private var vibrationEnabled: Boolean = true
    private var englishAutoSpell: Boolean = true

    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private var soundPool: SoundPool? = null
    private val loadedSoundIds = mutableSetOf<Int>()
    private val profileSampleIds = mutableMapOf<String, Int>()
    private var sndStdSysId = 0
    private var sndSpaceSysId = 0
    private var sndDelSysId = 0
    private var sndEnterSysId = 0

    private var activeEmojiCatIndex: Int = 0
    private var suggestions: List<String> = emptyList()
    private val clipboardHistory = mutableListOf<String>()

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVelocity = ViewConfiguration.get(context).scaledMaximumFlingVelocity
    private val flickThresholdPx = 22f * density
    private val swipeDeleteStartPx = 34f * density
    private val swipeLangThresholdPx = 26f * density
    private val suggestionBarHeightPx = 40f * density
    private val keyGapPx = 4.5f * density
    private var cornerRadiusPx = keyCornerRadiusDp * density

    private enum class DragState { TAP, FLICK_DOWN, FLICK_UP, SWIPE_DELETE, SWIPE_RIGHT, SWIPE_LANG }

    private data class KeyRect(val key: DualFlickKey, val rect: RectF)
    private val keyRects = mutableListOf<KeyRect>()
    private val suggestionRects = mutableListOf<Pair<String, RectF>>()
    private val settingsBtnRect = RectF()

    // Scrollable emoji panel state
    private val emojiViewportRect = RectF()
    private val emojiItemRects = mutableListOf<Pair<String, RectF>>()
    private val emojiScroller = OverScroller(context)
    private var velocityTracker: VelocityTracker? = null
    private var emojiScrollY = 0f
    private var emojiMaxScrollPx = 0f
    private var emojiTouchTracking = false
    private var emojiIsDragging = false
    private var emojiTouchLastY = 0f
    private var pressedEmojiIndex = -1
    private val supportedEmojiCache = HashMap<Int, List<String>>()

    private var activeKey: KeyRect? = null
    private var dragState: DragState = DragState.TAP
    private var downX = 0f
    private var downY = 0f
    private var deletedSteps = 0
    private var lastSpaceTapMs = 0L
    private var longPressHandled = false
    private var twoFingerStartY: Float? = null

    private val repeatHandler = Handler(Looper.getMainLooper())
    private val repeatBackspaceRunnable = object : Runnable {
        override fun run() {
            if (activeKey?.key?.role == KeyRole.BACKSPACE) {
                listener?.onBackspace()
                repeatHandler.postDelayed(this, 65L)
            }
        }
    }
    private val longPressThemeRunnable = Runnable {
        val current = activeKey
        if (current?.key?.role == KeyRole.SYMBOLS_TOGGLE) {
            longPressHandled = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            showThemePickerPopup(current)
            invalidate()
        }
    }

    private var previewPopup: PopupWindow? = null
    private var previewTextView: TextView? = null
    private var lastPreviewLabel: String = ""
    private var lastPreviewAccent: Boolean = false
    private var previewDismissPending = false
    private var pressAnimProgress = 0f
    private var pressAnimator: ValueAnimator? = null
    private var lastReleasedKey: KeyRect? = null
    private var releaseAnimProgress = 0f
    private var releaseAnimator: ValueAnimator? = null
    private var themePopup: PopupWindow? = null
    private var settingsPopup: PopupWindow? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val keyBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val keyShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
    private val keyPressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
    private val actionKeyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F3F4F6") }
    private val enterKeyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1A73E8") }
    private val toolbarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val scrollThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8") }

    private val topCharPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 16.5f * density
        textAlign = Paint.Align.CENTER
    }
    private val bottomCharPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        textSize = 11f * density
        textAlign = Paint.Align.CENTER
    }
    private val enterTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 15.5f * density
        textAlign = Paint.Align.CENTER
    }
    private val suggestionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 13.5f * density
        textAlign = Paint.Align.CENTER
    }
    private val emojiTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 22f * density
        textAlign = Paint.Align.CENTER
    }
    private val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 1.75f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }
    private val smileArcRect = RectF()
    private val tempShadowRect = RectF()

    private fun isEnglishEffective(): Boolean =
        mode == KeyboardMode.ENGLISH ||
            ((mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) && previousLang == KeyboardMode.ENGLISH)

    fun setTheme(theme: KeyboardTheme) {
        currentTheme = theme
        when (theme) {
            KeyboardTheme.ONEUI_WHITE -> {
                bgPaint.color = Color.parseColor("#E4ECF7")
                keyPaint.color = Color.WHITE
                keyBorderPaint.color = Color.TRANSPARENT
                keyShadowPaint.color = Color.parseColor("#C2D2EB")
                keyPressedPaint.color = Color.parseColor("#DCEAFE")
                actionKeyPaint.color = Color.parseColor("#CDD9EC")
                enterKeyPaint.color = Color.parseColor("#1A73E8")
                toolbarPaint.color = Color.parseColor("#EFF4FB")
                topCharPaint.color = Color.parseColor("#0F172A")
                bottomCharPaint.color = Color.parseColor("#3B82F6")
                suggestionPaint.color = Color.parseColor("#1E293B")
                scrollThumbPaint.color = Color.parseColor("#60A5FA")
            }
            KeyboardTheme.ONEUI_DARK -> {
                bgPaint.color = Color.parseColor("#17191E")
                keyPaint.color = Color.parseColor("#2C303A")
                keyBorderPaint.color = Color.TRANSPARENT
                keyShadowPaint.color = Color.parseColor("#0B0D11")
                keyPressedPaint.color = Color.parseColor("#243B61")
                actionKeyPaint.color = Color.parseColor("#22262F")
                enterKeyPaint.color = Color.parseColor("#2563EB")
                toolbarPaint.color = Color.parseColor("#1E2128")
                topCharPaint.color = Color.WHITE
                bottomCharPaint.color = Color.parseColor("#CBD5E1")
                suggestionPaint.color = Color.WHITE
                scrollThumbPaint.color = Color.parseColor("#64748B")
            }
        }
        invalidate()
    }

    fun setKeyboardScale(scale: Float) {
        keyHeightScale = scale.coerceIn(0.82f, 1.25f)
        requestLayout()
        buildLayoutRects()
        invalidate()
    }

    fun setKeyCornerRadiusDp(dp: Float) {
        keyCornerRadiusDp = dp.coerceIn(2f, 20f)
        cornerRadiusPx = keyCornerRadiusDp * density
        invalidate()
    }

    fun setKeyTextScale(scale: Float) {
        keyTextScale = scale.coerceIn(0.78f, 1.32f)
        topCharPaint.textSize = 16.5f * density * keyTextScale
        bottomCharPaint.textSize = 11f * density * keyTextScale
        enterTextPaint.textSize = 15.5f * density * keyTextScale
        invalidate()
    }

    fun setEnglishAutoSpellEnabled(enabled: Boolean) {
        englishAutoSpell = enabled
    }

    fun setNumberRowVisible(visible: Boolean) {
        if (showNumberRow != visible) {
            showNumberRow = visible
            requestLayout()
            buildLayoutRects()
            invalidate()
        }
    }

    fun resetToMainLayer() {
        dismissPreview()
        themePopup?.dismiss()
        settingsPopup?.dismiss()
        if (mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) {
            mode = previousLang
            requestLayout()
            buildLayoutRects()
            invalidate()
        }
    }

    fun setZeroSpaceEnabled(enabled: Boolean) {
        zeroSpaceEnabled = enabled
        invalidate()
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
        if (enabled) ensureSoundPool()
    }

    fun setSoundProfile(profile: KeyboardSoundProfile) {
        soundProfile = profile
        if (soundEnabled) ensureSoundPool()
    }

    fun setSoundVolume(volume: Float) {
        soundVolume = volume.coerceIn(0.2f, 1.0f)
    }

    fun setVibrationEnabled(enabled: Boolean) {
        vibrationEnabled = enabled
        isHapticFeedbackEnabled = enabled
    }

    private fun writeProfileWav(profile: KeyboardSoundProfile, roleKey: String): String? {
        return try {
            val file = File(context.cacheDir, "kb_snd_v3_${profile.id}_$roleKey.wav")
            if (file.exists() && file.length() > 64L) return file.absolutePath
            val sampleRate = 44100
            val durMs = when (profile) {
                KeyboardSoundProfile.ONEUI7 -> 14
                KeyboardSoundProfile.IOS -> 11
                else -> 9
            }
            val numSamples = (sampleRate * durMs) / 1000
            val dataBytes = numSamples * 2
            val totalSize = 44 + dataBytes
            val buf = ByteArray(totalSize)
            fun putStr(off: Int, s: String) {
                for (i in s.indices) buf[off + i] = s[i].code.toByte()
            }
            fun putIntLE(off: Int, v: Int) {
                buf[off] = (v and 0xFF).toByte()
                buf[off + 1] = ((v ushr 8) and 0xFF).toByte()
                buf[off + 2] = ((v ushr 16) and 0xFF).toByte()
                buf[off + 3] = ((v ushr 24) and 0xFF).toByte()
            }
            fun putShortLE(off: Int, v: Int) {
                buf[off] = (v and 0xFF).toByte()
                buf[off + 1] = ((v ushr 8) and 0xFF).toByte()
            }
            putStr(0, "RIFF")
            putIntLE(4, 36 + dataBytes)
            putStr(8, "WAVE")
            putStr(12, "fmt ")
            putIntLE(16, 16)
            putShortLE(20, 1)
            putShortLE(22, 1)
            putIntLE(24, sampleRate)
            putIntLE(28, sampleRate * 2)
            putShortLE(32, 2)
            putShortLE(34, 16)
            putStr(36, "data")
            putIntLE(40, dataBytes)

            var phase = 0.0
            var edgePhase = 0.0
            var seed = 0x13579BDFL
            var lp = 0.0
            val isMod = roleKey != "std"
            val isDel = roleKey == "del"

            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate.toDouble()
                val rawSample = when (profile) {
                    KeyboardSoundProfile.IOS -> {
                        val f0 = if (isDel) 860.0 else if (isMod) 980.0 else 1480.0
                        val f1 = if (isDel) 245.0 else if (isMod) 280.0 else 420.0
                        val freq = f1 + (f0 - f1) * exp(-t * 320.0)
                        phase += 2.0 * PI * freq / sampleRate.toDouble()
                        val edgeF = if (isMod) 1850.0 else 2600.0
                        edgePhase += 2.0 * PI * edgeF / sampleRate.toDouble()
                        val attack = 1.0 - exp(-t * 4200.0)
                        val body = sin(phase) * exp(-t * 350.0)
                        val edge = 0.28 * sin(edgePhase) * exp(-t * 950.0)
                        (body + edge) * attack * 15000.0
                    }
                    KeyboardSoundProfile.ONEUI7 -> {
                        val f0 = if (isMod) 460.0 else 620.0
                        val f1 = if (isMod) 185.0 else 245.0
                        val freq = f1 + (f0 - f1) * exp(-t * 230.0)
                        phase += 2.0 * PI * freq / sampleRate.toDouble()
                        edgePhase += 2.0 * PI * (freq * 1.55) / sampleRate.toDouble()
                        val attack = 1.0 - exp(-t * 1800.0)
                        val body = sin(phase) + 0.16 * sin(edgePhase) * exp(-t * 450.0)
                        body * attack * exp(-t * 250.0) * 14500.0
                    }
                    else -> {
                        val f0 = if (isMod) 740.0 else 1140.0
                        val f1 = if (isMod) 205.0 else 275.0
                        val freq = f1 + (f0 - f1) * exp(-t * 420.0)
                        phase += 2.0 * PI * freq / sampleRate.toDouble()
                        seed = (seed * 1664525L + 1013904223L) and 0xFFFFFFFFL
                        val noise = ((seed ushr 16).toInt() / 32768.0) - 1.0
                        lp += 0.30 * (noise - lp)
                        val attack = 1.0 - exp(-t * 3800.0)
                        val tick = (0.78 * sin(phase) + 0.22 * lp) * attack * exp(-t * 480.0)
                        tick * 13500.0
                    }
                }
                val sample = rawSample.toInt().coerceIn(-32767, 32767)
                putShortLE(44 + i * 2, sample)
            }
            FileOutputStream(file).use { it.write(buf) }
            file.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    private fun tryLoadSound(pool: SoundPool, paths: List<String>): Int {
        for (path in paths) {
            try {
                val f = File(path)
                if (f.exists() && f.canRead() && f.length() > 0L) {
                    val id = pool.load(path, 1)
                    if (id > 0) return id
                }
            } catch (_: Throwable) {
            }
        }
        return 0
    }

    private fun ensureSoundPool() {
        if (soundPool != null) return
        listOf("std", "space", "del", "enter").forEach { n ->
            try {
                File(context.cacheDir, "samsung_key_$n.wav").delete()
                File(context.cacheDir, "std_tap_v2_$n.wav").delete()
            } catch (_: Throwable) {
            }
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loadedSoundIds.add(sampleId)
        }
        sndStdSysId = tryLoadSound(
            pool,
            listOf(
                "/system/media/audio/ui/KeypressStandard.ogg",
                "/product/media/audio/ui/KeypressStandard.ogg",
                "/system_ext/media/audio/ui/KeypressStandard.ogg",
                "/system/product/media/audio/ui/KeypressStandard.ogg"
            )
        )
        sndSpaceSysId = tryLoadSound(
            pool,
            listOf(
                "/system/media/audio/ui/KeypressSpacebar.ogg",
                "/product/media/audio/ui/KeypressSpacebar.ogg",
                "/system_ext/media/audio/ui/KeypressSpacebar.ogg",
                "/system/product/media/audio/ui/KeypressSpacebar.ogg"
            )
        )
        sndDelSysId = tryLoadSound(
            pool,
            listOf(
                "/system/media/audio/ui/KeypressDelete.ogg",
                "/product/media/audio/ui/KeypressDelete.ogg",
                "/system_ext/media/audio/ui/KeypressDelete.ogg",
                "/system/product/media/audio/ui/KeypressDelete.ogg"
            )
        )
        sndEnterSysId = tryLoadSound(
            pool,
            listOf(
                "/system/media/audio/ui/KeypressReturn.ogg",
                "/product/media/audio/ui/KeypressReturn.ogg",
                "/system_ext/media/audio/ui/KeypressReturn.ogg",
                "/system/product/media/audio/ui/KeypressReturn.ogg"
            )
        )

        listOf(KeyboardSoundProfile.IOS, KeyboardSoundProfile.ONEUI7, KeyboardSoundProfile.GBOARD).forEach { prof ->
            listOf("std", "space", "del", "enter").forEach { rk ->
                writeProfileWav(prof, rk)?.let { path ->
                    val id = pool.load(path, 1)
                    if (id > 0) profileSampleIds["${prof.id}_$rk"] = id
                }
            }
        }
        soundPool = pool
    }

    private fun pickReadySoundId(vararg ids: Int): Int {
        for (id in ids) {
            if (id > 0 && loadedSoundIds.contains(id)) return id
        }
        return 0
    }

    private fun triggerKeyFeedback(role: KeyRole? = null, forcePreview: Boolean = false) {
        if (!forcePreview && vibrationEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (forcePreview || soundEnabled) {
            val ringer = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            if (!forcePreview && ringer != AudioManager.RINGER_MODE_NORMAL) return
            ensureSoundPool()
            val roleKey = when (role) {
                KeyRole.BACKSPACE -> "del"
                KeyRole.ENTER -> "enter"
                KeyRole.SPACE_CENTER -> "space"
                else -> "std"
            }
            val vol = soundVolume.coerceIn(0.2f, 1.0f)

            if (soundProfile == KeyboardSoundProfile.SYSTEM) {
                val sysTouchSoundOn = try {
                    Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1) == 1
                } catch (_: Throwable) {
                    true
                }
                val sysVol = audioManager?.getStreamVolume(AudioManager.STREAM_SYSTEM) ?: 0
                if (sysTouchSoundOn && sysVol > 0) {
                    val fx = when (role) {
                        KeyRole.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                        KeyRole.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                        KeyRole.SPACE_CENTER -> AudioManager.FX_KEYPRESS_SPACEBAR
                        else -> AudioManager.FX_KEYPRESS_STANDARD
                    }
                    audioManager?.playSoundEffect(fx, vol)
                    return
                }
                val sysId = when (role) {
                    KeyRole.BACKSPACE -> pickReadySoundId(sndDelSysId, sndStdSysId)
                    KeyRole.ENTER -> pickReadySoundId(sndEnterSysId, sndStdSysId)
                    KeyRole.SPACE_CENTER -> pickReadySoundId(sndSpaceSysId, sndStdSysId)
                    else -> pickReadySoundId(sndStdSysId)
                }
                if (sysId > 0) {
                    soundPool?.play(sysId, vol, vol, 1, 0, 1.0f)
                    return
                }
            }

            if (soundProfile == KeyboardSoundProfile.GBOARD) {
                val sysId = when (role) {
                    KeyRole.BACKSPACE -> pickReadySoundId(sndDelSysId, sndStdSysId)
                    KeyRole.ENTER -> pickReadySoundId(sndEnterSysId, sndStdSysId)
                    KeyRole.SPACE_CENTER -> pickReadySoundId(sndSpaceSysId, sndStdSysId)
                    else -> pickReadySoundId(sndStdSysId)
                }
                if (sysId > 0) {
                    soundPool?.play(sysId, vol, vol, 1, 0, 1.0f)
                    return
                }
            }

            val profKey = if (soundProfile == KeyboardSoundProfile.SYSTEM) KeyboardSoundProfile.GBOARD.id else soundProfile.id
            val sampleId = pickReadySoundId(
                profileSampleIds["${profKey}_$roleKey"] ?: 0,
                profileSampleIds["${profKey}_std"] ?: 0
            )
            if (sampleId > 0) {
                soundPool?.play(sampleId, vol, vol, 1, 0, 1.0f)
            }
        }
    }

    fun updateSuggestions(words: List<String>) {
        suggestions = words
        buildLayoutRects()
        invalidate()
    }

    private fun getSupportedEmojis(catIndex: Int): List<String> {
        supportedEmojiCache[catIndex]?.let { return it }
        val cats = KhmerFlickLayout.samsungEmojiCategories
        val raw = cats.getOrElse(catIndex) { cats.first() }.emojis
        val filtered = raw.filter { em -> emojiTextPaint.hasGlyph(em) }
        val result = if (filtered.isNotEmpty()) filtered else raw
        supportedEmojiCache[catIndex] = result
        return result
    }

    private fun buildRows(): List<List<DualFlickKey>> {
        val rows = mutableListOf<List<DualFlickKey>>()
        if (mode == KeyboardMode.SYMBOLS) {
            val sym = if (previousLang == KeyboardMode.ENGLISH) {
                KhmerFlickLayout.englishSymbolRows
            } else {
                KhmerFlickLayout.khmerSymbolRows
            }
            rows.addAll(sym)
            rows.add(KhmerFlickLayout.bottomRow(mode, previousLang))
            return rows
        }
        if (showNumberRow) {
            rows.add(if (mode == KeyboardMode.ENGLISH) KhmerFlickLayout.englishNumberRow else KhmerFlickLayout.khmerNumberRow)
        }
        val main = if (mode == KeyboardMode.ENGLISH) KhmerFlickLayout.englishMainRows else KhmerFlickLayout.khmerMainRows
        rows.addAll(main)
        rows.add(KhmerFlickLayout.bottomRow(mode, previousLang))
        return rows
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val rowCount = if (showNumberRow || mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) 5 else 4
        val desiredH = (rowCount * 52f * density * keyHeightScale + suggestionBarHeightPx + 14f * density).toInt() + paddingTop + paddingBottom
        setMeasuredDimension(w, resolveSize(desiredH, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        buildLayoutRects()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        buildLayoutRects()
    }

    private fun startPressAnim() {
        pressAnimator?.cancel()
        pressAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 65L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                pressAnimProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun startReleaseAnim(released: KeyRect) {
        releaseAnimator?.cancel()
        lastReleasedKey = released
        releaseAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 115L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                releaseAnimProgress = anim.animatedValue as Float
                if (releaseAnimProgress <= 0.01f) {
                    lastReleasedKey = null
                }
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        repeatHandler.removeCallbacksAndMessages(null)
        pressAnimator?.cancel()
        releaseAnimator?.cancel()
        velocityTracker?.recycle()
        velocityTracker = null
        previewDismissPending = false
        previewTextView?.animate()?.cancel()
        previewPopup?.dismiss()
        themePopup?.dismiss()
        settingsPopup?.dismiss()
        soundPool?.release()
        soundPool = null
        loadedSoundIds.clear()
        profileSampleIds.clear()
        sndStdSysId = 0
        sndSpaceSysId = 0
        sndDelSysId = 0
        sndEnterSysId = 0
    }

    override fun computeScroll() {
        if (emojiScroller.computeScrollOffset()) {
            emojiScrollY = emojiScroller.currY.toFloat().coerceIn(0f, emojiMaxScrollPx)
            postInvalidateOnAnimation()
        }
    }

    private fun buildLayoutRects() {
        keyRects.clear()
        suggestionRects.clear()
        emojiItemRects.clear()
        emojiViewportRect.setEmpty()
        if (width <= 0 || height <= 0) return

        val leftInset = paddingLeft.toFloat()
        val rightInset = paddingRight.toFloat()
        val topInset = paddingTop.toFloat()
        val bottomInset = paddingBottom.toFloat()

        val padH = 5f * density
        val contentLeft = leftInset + padH
        val contentRight = (width - rightInset - padH).coerceAtLeast(contentLeft + 1f)
        val usableW = (contentRight - contentLeft).coerceAtLeast(1f)

        val settingsW = 38f * density
        settingsBtnRect.set(
            contentLeft,
            topInset + 4f * density,
            contentLeft + settingsW,
            topInset + suggestionBarHeightPx - 4f * density
        )

        val sugStart = contentLeft + settingsW + 4f * density
        val sugUsableW = (contentRight - sugStart).coerceAtLeast(1f)
        val sugCount = suggestions.size.coerceAtLeast(1)
        val sugW = sugUsableW / sugCount
        suggestions.forEachIndexed { idx, word ->
            suggestionRects.add(
                word to RectF(
                    sugStart + idx * sugW,
                    topInset + 2f * density,
                    sugStart + (idx + 1) * sugW,
                    topInset + suggestionBarHeightPx - 2f * density
                )
            )
        }

        val kbTop = topInset + suggestionBarHeightPx + 5f * density
        val kbBottom = (height - bottomInset - 8f * density).coerceAtLeast(kbTop + 1f)
        val kbHeight = (kbBottom - kbTop).coerceAtLeast(1f)

        if (mode == KeyboardMode.EMOJI) {
            val cats = KhmerFlickLayout.samsungEmojiCategories
            val tabH = (kbHeight * 0.16f).coerceIn(34f * density, 44f * density)
            val bottomH = (kbHeight * 0.20f).coerceIn(40f * density, 54f * density)

            val tabW = usableW / cats.size.coerceAtLeast(1)
            cats.forEachIndexed { idx, cat ->
                val tabRect = RectF(
                    contentLeft + idx * tabW + keyGapPx / 2f,
                    kbTop + keyGapPx / 2f,
                    contentLeft + (idx + 1) * tabW - keyGapPx / 2f,
                    kbTop + tabH - keyGapPx / 2f
                )
                keyRects.add(KeyRect(DualFlickKey("ecat_$idx", cat.icon, idx.toString(), role = KeyRole.EMOJI_CAT_TAB), tabRect))
            }

            val viewportTop = kbTop + tabH + 4f * density
            val viewportBottom = (kbBottom - bottomH - 4f * density).coerceAtLeast(viewportTop + 1f)
            emojiViewportRect.set(contentLeft, viewportTop, contentRight, viewportBottom)

            val cols = 7
            val gridUsableW = (usableW - 6f * density).coerceAtLeast(cols.toFloat())
            val cellW = gridUsableW / cols
            val cellH = 44f * density
            val emojis = getSupportedEmojis(activeEmojiCatIndex)
            emojis.forEachIndexed { idx, em ->
                val r = idx / cols
                val c = idx % cols
                val left = contentLeft + c * cellW + keyGapPx / 2f
                val top = viewportTop + r * cellH + keyGapPx / 2f
                val right = contentLeft + (c + 1) * cellW - keyGapPx / 2f
                val bottom = viewportTop + (r + 1) * cellH - keyGapPx / 2f
                emojiItemRects.add(em to RectF(left, top, right, bottom))
            }
            val totalRows = (emojis.size + cols - 1) / cols
            val totalContentH = totalRows * cellH
            emojiMaxScrollPx = (totalContentH - emojiViewportRect.height()).coerceAtLeast(0f)
            emojiScrollY = emojiScrollY.coerceIn(0f, emojiMaxScrollPx)

            val bottomRow = KhmerFlickLayout.bottomRow(mode, previousLang)
            val totalWeight = bottomRow.sumOf { it.weight.toDouble() }.toFloat()
            var cursorX = contentLeft
            val bTop = kbBottom - bottomH + keyGapPx / 2f
            val bBottom = kbBottom - keyGapPx / 2f
            bottomRow.forEach { key ->
                val cellW2 = usableW * (key.weight / totalWeight)
                val rect = RectF(cursorX + keyGapPx / 2f, bTop, cursorX + cellW2 - keyGapPx / 2f, bBottom)
                keyRects.add(KeyRect(key, rect))
                cursorX += cellW2
            }
            return
        }

        val rows = buildRows()
        val rowH = kbHeight / rows.size.coerceAtLeast(1)

        rows.forEachIndexed { rIdx, row ->
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            var cursorX = contentLeft
            val top = kbTop + rIdx * rowH + keyGapPx / 2f
            val bottom = kbTop + (rIdx + 1) * rowH - keyGapPx / 2f

            row.forEach { key ->
                val cellW = usableW * (key.weight / totalWeight)
                val rect = RectF(cursorX + keyGapPx / 2f, top, cursorX + cellW - keyGapPx / 2f, bottom)
                keyRects.add(KeyRect(key, rect))
                cursorX += cellW
            }
        }
    }

    private fun drawEmojiOutlineIcon(canvas: Canvas, rect: RectF, tintColor: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = (minOf(rect.width(), rect.height()) * 0.27f).coerceIn(7.5f * density, 11f * density)
        iconStrokePaint.color = tintColor
        iconFillPaint.color = tintColor
        canvas.drawCircle(cx, cy, r, iconStrokePaint)
        val eyeOffsetX = r * 0.34f
        val eyeOffsetY = r * 0.22f
        val eyeR = (r * 0.11f).coerceAtLeast(1.1f * density)
        canvas.drawCircle(cx - eyeOffsetX, cy - eyeOffsetY, eyeR, iconFillPaint)
        canvas.drawCircle(cx + eyeOffsetX, cy - eyeOffsetY, eyeR, iconFillPaint)
        smileArcRect.set(cx - r * 0.45f, cy - r * 0.15f, cx + r * 0.45f, cy + r * 0.55f)
        canvas.drawArc(smileArcRect, 15f, 150f, false, iconStrokePaint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val topInset = paddingTop.toFloat()
        canvas.drawRect(0f, topInset, width.toFloat(), topInset + suggestionBarHeightPx, toolbarPaint)

        canvas.drawRoundRect(settingsBtnRect, 8f * density, 8f * density, actionKeyPaint)
        val settingsY = settingsBtnRect.centerY() - (suggestionPaint.descent() + suggestionPaint.ascent()) / 2f
        canvas.drawText("⚙", settingsBtnRect.centerX(), settingsY, suggestionPaint)

        for ((word, rect) in suggestionRects) {
            val y = rect.centerY() - (suggestionPaint.descent() + suggestionPaint.ascent()) / 2f
            canvas.drawText(word, rect.centerX(), y, suggestionPaint)
        }

        if (mode == KeyboardMode.EMOJI && !emojiViewportRect.isEmpty) {
            canvas.save()
            canvas.clipRect(emojiViewportRect)
            canvas.translate(0f, -emojiScrollY)
            val viewTop = emojiViewportRect.top + emojiScrollY
            val viewBottom = emojiViewportRect.bottom + emojiScrollY
            emojiItemRects.forEachIndexed { idx, (emoji, rect) ->
                if (rect.bottom >= viewTop && rect.top <= viewBottom) {
                    val isPressed = idx == pressedEmojiIndex
                    val fill = if (isPressed) keyPressedPaint else keyPaint
                    if (isPressed) {
                        canvas.save()
                        canvas.scale(0.92f, 0.92f, rect.centerX(), rect.centerY())
                    }
                    canvas.drawRoundRect(rect, 9f * density, 9f * density, fill)
                    val y = rect.centerY() - (emojiTextPaint.descent() + emojiTextPaint.ascent()) / 2f
                    canvas.drawText(emoji, rect.centerX(), y, emojiTextPaint)
                    if (isPressed) {
                        canvas.restore()
                    }
                }
            }
            canvas.restore()

            if (emojiMaxScrollPx > 1f) {
                val trackH = emojiViewportRect.height()
                val totalH = trackH + emojiMaxScrollPx
                val thumbH = ((trackH / totalH) * trackH).coerceAtLeast(22f * density)
                val scrollFraction = (emojiScrollY / emojiMaxScrollPx).coerceIn(0f, 1f)
                val thumbTop = emojiViewportRect.top + scrollFraction * (trackH - thumbH)
                val thumbW = 3f * density
                canvas.drawRoundRect(
                    emojiViewportRect.right - thumbW,
                    thumbTop,
                    emojiViewportRect.right,
                    thumbTop + thumbH,
                    thumbW / 2f,
                    thumbW / 2f,
                    scrollThumbPaint
                )
            }
        }

        for (kr in keyRects) {
            val isPressed = activeKey?.key?.id == kr.key.id
            val isReleasing = !isPressed && lastReleasedKey?.key?.id == kr.key.id && releaseAnimProgress > 0.01f
            val isActiveEmojiCat = kr.key.role == KeyRole.EMOJI_CAT_TAB && kr.key.bottom?.toIntOrNull() == activeEmojiCatIndex
            val isBlueActiveKey = (kr.key.role == KeyRole.SYMBOLS_TOGGLE && mode == KeyboardMode.SYMBOLS) ||
                (kr.key.role == KeyRole.EMOJI_TOGGLE && mode == KeyboardMode.EMOJI)
            val isBlueKey = kr.key.role == KeyRole.ENTER || isBlueActiveKey

            val pressScale = when {
                isPressed -> 1f - 0.055f * pressAnimProgress
                isReleasing -> 1f - 0.055f * releaseAnimProgress
                else -> 1f
            }
            val needsScale = pressScale < 0.999f
            if (needsScale) {
                canvas.save()
                canvas.scale(pressScale, pressScale, kr.rect.centerX(), kr.rect.centerY())
            }

            tempShadowRect.set(kr.rect.left, kr.rect.top + 1.5f * density, kr.rect.right, kr.rect.bottom + 1.5f * density)
            canvas.drawRoundRect(tempShadowRect, cornerRadiusPx, cornerRadiusPx, keyShadowPaint)

            val fillPaint = when {
                isBlueKey -> enterKeyPaint
                isPressed || isReleasing || isActiveEmojiCat -> keyPressedPaint
                kr.key.role == KeyRole.CHARACTER || kr.key.role == KeyRole.EMOJI_ITEM ||
                    kr.key.role == KeyRole.SPACE_CENTER ||
                    kr.key.role == KeyRole.SPACE_LEFT_PUNCT || kr.key.role == KeyRole.SPACE_RIGHT_PUNCT -> keyPaint
                else -> actionKeyPaint
            }
            canvas.drawRoundRect(kr.rect, cornerRadiusPx, cornerRadiusPx, fillPaint)

            if (kr.key.role == KeyRole.EMOJI_TOGGLE) {
                drawEmojiOutlineIcon(canvas, kr.rect, if (isBlueActiveKey) Color.WHITE else topCharPaint.color)
            } else if (isBlueKey) {
                val y = kr.rect.centerY() - (enterTextPaint.descent() + enterTextPaint.ascent()) / 2f
                canvas.drawText(kr.key.top, kr.rect.centerX(), y, enterTextPaint)
            } else if (kr.key.bottom != null && kr.key.role == KeyRole.CHARACTER) {
                val topY = kr.rect.top + kr.rect.height() * 0.41f - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                val botY = kr.rect.top + kr.rect.height() * 0.77f - (bottomCharPaint.descent() + bottomCharPaint.ascent()) / 2f
                canvas.drawText(kr.key.top, kr.rect.centerX(), topY, topCharPaint)
                canvas.drawText(kr.key.bottom, kr.rect.centerX(), botY, bottomCharPaint)
            } else if (kr.key.role == KeyRole.SPACE_CENTER) {
                val spaceLabel = if (isEnglishEffective()) "Space" else "ដកឃ្លា"
                val y = kr.rect.centerY() - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                canvas.drawText(spaceLabel, kr.rect.centerX(), y, topCharPaint)
            } else {
                val y = kr.rect.centerY() - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                canvas.drawText(kr.key.top, kr.rect.centerX(), y, topCharPaint)
            }

            if (needsScale) {
                canvas.restore()
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount == 2 && mode != KeyboardMode.SYMBOLS && mode != KeyboardMode.EMOJI) {
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> {
                    twoFingerStartY = (event.getY(0) + event.getY(1)) / 2f
                    dismissPreview()
                    activeKey = null
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val startY = twoFingerStartY ?: return true
                    val avgY = (event.getY(0) + event.getY(1)) / 2f
                    val dy = avgY - startY
                    if (dy < -36f * density && !showNumberRow) {
                        showNumberRow = true
                        twoFingerStartY = null
                        listener?.onNumberRowVisibleChanged(true)
                        requestLayout()
                        buildLayoutRects()
                        invalidate()
                    } else if (dy > 36f * density && showNumberRow) {
                        showNumberRow = false
                        twoFingerStartY = null
                        listener?.onNumberRowVisibleChanged(false)
                        requestLayout()
                        buildLayoutRects()
                        invalidate()
                    }
                    return true
                }
            }
        }

        if (emojiTouchTracking) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
                    val dyFromDown = event.y - downY
                    if (!emojiIsDragging && abs(dyFromDown) > touchSlop) {
                        emojiIsDragging = true
                        pressedEmojiIndex = -1
                    }
                    if (emojiIsDragging) {
                        val deltaY = emojiTouchLastY - event.y
                        emojiScrollY = (emojiScrollY + deltaY).coerceIn(0f, emojiMaxScrollPx)
                        emojiTouchLastY = event.y
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    velocityTracker?.addMovement(event)
                    velocityTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                    val vy = velocityTracker?.yVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null

                    if (emojiIsDragging) {
                        if (abs(vy) > minFlingVelocity && emojiMaxScrollPx > 0f) {
                            emojiScroller.fling(
                                0,
                                emojiScrollY.toInt(),
                                0,
                                (-vy).toInt(),
                                0,
                                0,
                                0,
                                emojiMaxScrollPx.toInt()
                            )
                            postInvalidateOnAnimation()
                        }
                    } else {
                        val idx = if (pressedEmojiIndex >= 0) {
                            pressedEmojiIndex
                        } else {
                            emojiItemRects.indexOfFirst { it.second.contains(event.x, event.y + emojiScrollY) }
                        }
                        if (idx in emojiItemRects.indices) {
                            triggerKeyFeedback(KeyRole.CHARACTER)
                            listener?.onCommitText(emojiItemRects[idx].first)
                        }
                    }
                    emojiTouchTracking = false
                    emojiIsDragging = false
                    pressedEmojiIndex = -1
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    velocityTracker?.recycle()
                    velocityTracker = null
                    emojiTouchTracking = false
                    emojiIsDragging = false
                    pressedEmojiIndex = -1
                    invalidate()
                    return true
                }
            }
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                twoFingerStartY = null
                deletedSteps = 0
                longPressHandled = false
                val x = event.x
                val y = event.y
                if (settingsBtnRect.contains(x, y)) {
                    triggerKeyFeedback(null)
                    showSettingsPopup()
                    return true
                }
                val sug = suggestionRects.firstOrNull { it.second.contains(x, y) }
                if (sug != null) {
                    triggerKeyFeedback(null)
                    listener?.onApplySuggestion(sug.first)
                    return true
                }

                if (mode == KeyboardMode.EMOJI && emojiViewportRect.contains(x, y)) {
                    if (!emojiScroller.isFinished) {
                        emojiScroller.abortAnimation()
                    }
                    emojiTouchTracking = true
                    emojiIsDragging = false
                    downX = x
                    downY = y
                    emojiTouchLastY = y
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                    pressedEmojiIndex = emojiItemRects.indexOfFirst { it.second.contains(x, y + emojiScrollY) }
                    invalidate()
                    return true
                }

                val hit = keyRects.firstOrNull { it.rect.contains(x, y) } ?: return false
                activeKey = hit
                dragState = DragState.TAP
                downX = x
                downY = y
                lastReleasedKey = null
                releaseAnimator?.cancel()
                startPressAnim()
                triggerKeyFeedback(hit.key.role)

                if (hit.key.role == KeyRole.BACKSPACE) {
                    listener?.onBackspace()
                    repeatHandler.postDelayed(repeatBackspaceRunnable, 360L)
                } else if (hit.key.role == KeyRole.SYMBOLS_TOGGLE) {
                    repeatHandler.postDelayed(longPressThemeRunnable, 420L)
                } else if (hit.key.role == KeyRole.CHARACTER) {
                    showPreview(hit, hit.key.top, isAccent = false)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val current = activeKey ?: return false
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dx) > 18f * density || abs(dy) > 18f * density) {
                    repeatHandler.removeCallbacks(longPressThemeRunnable)
                }

                if (current.key.role == KeyRole.SPACE_CENTER) {
                    val nextState = when {
                        abs(dx) > swipeLangThresholdPx && abs(dx) > abs(dy) -> DragState.SWIPE_LANG
                        dy < -flickThresholdPx -> DragState.FLICK_UP
                        else -> DragState.TAP
                    }
                    if (nextState != dragState) {
                        dragState = nextState
                        when (nextState) {
                            DragState.SWIPE_LANG -> showPreview(current, "ខ្មែរ ↔ EN", isAccent = true)
                            DragState.FLICK_UP -> showPreview(
                                current,
                                if (!isEnglishEffective() && zeroSpaceEnabled) "ZWSP" else "Space",
                                isAccent = true
                            )
                            else -> dismissPreview()
                        }
                        invalidate()
                    }
                    return true
                }

                if (current.key.role == KeyRole.CHARACTER && dx < -swipeDeleteStartPx && abs(dx) > abs(dy) * 1.15f) {
                    dragState = DragState.SWIPE_DELETE
                    if (deletedSteps == 0) {
                        deletedSteps = 1
                        listener?.onBackspace()
                    }
                    showPreview(current, "⌫", isAccent = false)
                    invalidate()
                    return true
                }

                val newState = when {
                    current.key.role == KeyRole.CHARACTER && dx > 52f * density && abs(dx) > abs(dy) * 1.35f ->
                        DragState.SWIPE_RIGHT
                    current.key.role in listOf(KeyRole.SPACE_LEFT_PUNCT, KeyRole.SPACE_RIGHT_PUNCT) && dy < -flickThresholdPx ->
                        DragState.FLICK_UP
                    current.key.role == KeyRole.CHARACTER && current.key.bottom != null && dy > flickThresholdPx && dy >= abs(dx) * 0.85f ->
                        DragState.FLICK_DOWN
                    else -> DragState.TAP
                }

                if (newState != dragState) {
                    dragState = newState
                    when (newState) {
                        DragState.SWIPE_RIGHT -> showPreview(current, "!@#", isAccent = true)
                        DragState.FLICK_DOWN -> showPreview(current, current.key.bottom ?: current.key.top, isAccent = true)
                        DragState.FLICK_UP -> showPreview(current, current.key.bottom ?: "", isAccent = true)
                        DragState.TAP -> if (current.key.role == KeyRole.CHARACTER) showPreview(current, current.key.top, isAccent = false)
                        else -> Unit
                    }
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                repeatHandler.removeCallbacks(repeatBackspaceRunnable)
                repeatHandler.removeCallbacks(longPressThemeRunnable)
                val current = activeKey ?: return false
                val finalState = dragState
                dismissPreview()
                startReleaseAnim(current)
                activeKey = null
                dragState = DragState.TAP

                if (longPressHandled) {
                    longPressHandled = false
                    invalidate()
                    return true
                }

                if (finalState == DragState.SWIPE_DELETE || deletedSteps > 0) {
                    if (deletedSteps == 0) {
                        listener?.onBackspace()
                    }
                    invalidate()
                    return true
                }
                if (finalState == DragState.SWIPE_RIGHT) {
                    mode = if (mode == KeyboardMode.SYMBOLS) previousLang else {
                        previousLang = if (mode == KeyboardMode.ENGLISH) KeyboardMode.ENGLISH else KeyboardMode.KHMER
                        KeyboardMode.SYMBOLS
                    }
                    requestLayout()
                    buildLayoutRects()
                    invalidate()
                    return true
                }

                when (current.key.role) {
                    KeyRole.CHARACTER -> {
                        val out = if (finalState == DragState.FLICK_DOWN) current.key.bottom ?: current.key.top else current.key.top
                        listener?.onCommitText(out)
                    }
                    KeyRole.SPACE_LEFT_PUNCT, KeyRole.SPACE_RIGHT_PUNCT -> {
                        val out = if (finalState == DragState.FLICK_UP) current.key.bottom ?: current.key.top else current.key.top
                        listener?.onCommitText(out)
                    }
                    KeyRole.SPACE_CENTER -> {
                        when (finalState) {
                            DragState.SWIPE_LANG -> {
                                val nextLang = if (isEnglishEffective()) KeyboardMode.KHMER else KeyboardMode.ENGLISH
                                previousLang = nextLang
                                if (mode != KeyboardMode.SYMBOLS && mode != KeyboardMode.EMOJI) {
                                    mode = nextLang
                                }
                                requestLayout()
                                buildLayoutRects()
                            }
                            DragState.FLICK_UP -> {
                                val out = if (!isEnglishEffective() && zeroSpaceEnabled) "\u200B" else " "
                                listener?.onCommitText(out)
                            }
                            else -> {
                                val now = System.currentTimeMillis()
                                if (now - lastSpaceTapMs < 360L) {
                                    lastSpaceTapMs = 0L
                                    listener?.onSaveLastWord()
                                } else {
                                    lastSpaceTapMs = now
                                    listener?.onCommitText(" ")
                                }
                            }
                        }
                    }
                    KeyRole.SYMBOLS_TOGGLE -> {
                        mode = if (mode == KeyboardMode.SYMBOLS) previousLang else {
                            if (mode == KeyboardMode.KHMER || mode == KeyboardMode.ENGLISH) {
                                previousLang = mode
                            }
                            KeyboardMode.SYMBOLS
                        }
                        requestLayout()
                        buildLayoutRects()
                    }
                    KeyRole.EMOJI_TOGGLE -> {
                        mode = if (mode == KeyboardMode.EMOJI) previousLang else {
                            if (mode == KeyboardMode.KHMER || mode == KeyboardMode.ENGLISH) {
                                previousLang = mode
                            }
                            emojiScrollY = 0f
                            emojiScroller.abortAnimation()
                            KeyboardMode.EMOJI
                        }
                        requestLayout()
                        buildLayoutRects()
                    }
                    KeyRole.EMOJI_CAT_TAB -> {
                        activeEmojiCatIndex = current.key.bottom?.toIntOrNull() ?: 0
                        emojiScrollY = 0f
                        emojiScroller.abortAnimation()
                        buildLayoutRects()
                    }
                    KeyRole.EMOJI_ITEM -> listener?.onCommitText(current.key.top)
                    KeyRole.BACKSPACE -> Unit
                    KeyRole.ENTER -> listener?.onEnter()
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                repeatHandler.removeCallbacks(repeatBackspaceRunnable)
                repeatHandler.removeCallbacks(longPressThemeRunnable)
                dismissPreview()
                activeKey?.let { startReleaseAnim(it) }
                activeKey = null
                dragState = DragState.TAP
                longPressHandled = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun buildPreviewBackground(isAccent: Boolean): GradientDrawable {
        val fillColor = when {
            isAccent && currentTheme == KeyboardTheme.ONEUI_DARK -> Color.parseColor("#2563EB")
            isAccent -> Color.parseColor("#1A73E8")
            currentTheme == KeyboardTheme.ONEUI_DARK -> Color.parseColor("#383E4B")
            else -> Color.WHITE
        }
        val strokeColor = when {
            isAccent && currentTheme == KeyboardTheme.ONEUI_DARK -> Color.parseColor("#60A5FA")
            isAccent -> Color.parseColor("#1D4ED8")
            currentTheme == KeyboardTheme.ONEUI_DARK -> Color.parseColor("#4B5563")
            else -> Color.parseColor("#CBD5E1")
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerRadiusPx
            setColor(fillColor)
            setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
        }
    }

    private fun showPreview(kr: KeyRect, label: String, isAccent: Boolean) {
        if (label.isEmpty()) return
        previewDismissPending = false
        if (previewPopup == null) {
            val tv = TextView(context).apply {
                gravity = Gravity.CENTER
                textSize = 21f
                elevation = 10f * density
                outlineProvider = ViewOutlineProvider.BACKGROUND
                clipToOutline = true
            }
            previewTextView = tv
            previewPopup = PopupWindow(tv, (54 * density).toInt(), (52 * density).toInt(), false).apply {
                isTouchable = false
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            }
        }
        val tv = previewTextView ?: return
        tv.animate().cancel()
        tv.text = label
        tv.background = buildPreviewBackground(isAccent)
        tv.setTextColor(
            if (isAccent || currentTheme == KeyboardTheme.ONEUI_DARK) Color.WHITE else Color.parseColor("#0F172A")
        )

        val loc = IntArray(2)
        getLocationInWindow(loc)
        val measuredTextW = tv.paint.measureText(label)
        val w = (measuredTextW + 28f * density).toInt().coerceAtLeast((54 * density).toInt())
        val h = (52 * density).toInt()
        val x = (loc[0] + kr.rect.centerX() - w / 2f).toInt().coerceIn(8, (width - w - 8).coerceAtLeast(8))
        val y = (loc[1] + kr.rect.top - h - 6f * density).toInt()

        tv.pivotX = w / 2f
        tv.pivotY = h.toFloat()

        if (previewPopup?.isShowing == true) {
            previewPopup?.update(x, y, w, h)
            if (lastPreviewLabel != label || lastPreviewAccent != isAccent) {
                tv.scaleX = 0.90f
                tv.scaleY = 0.90f
                tv.alpha = 1f
                tv.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(75L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                tv.scaleX = 1f
                tv.scaleY = 1f
                tv.alpha = 1f
            }
        } else {
            tv.scaleX = 0.80f
            tv.scaleY = 0.80f
            tv.alpha = 0f
            previewPopup?.width = w
            previewPopup?.height = h
            previewPopup?.showAtLocation(this, Gravity.NO_GRAVITY, x, y)
            tv.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(85L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
        lastPreviewLabel = label
        lastPreviewAccent = isAccent
    }

    private fun dismissPreview() {
        val popup = previewPopup ?: return
        val tv = previewTextView ?: return
        if (!popup.isShowing || previewDismissPending) return
        previewDismissPending = true
        tv.animate().cancel()
        tv.animate()
            .alpha(0f)
            .scaleX(0.88f)
            .scaleY(0.88f)
            .setDuration(70L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                if (previewDismissPending) {
                    previewDismissPending = false
                    popup.dismiss()
                }
            }
            .start()
    }

    private fun showThemePickerPopup(kr: KeyRect) {
        themePopup?.dismiss()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (8 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.parseColor("#2B303B") else Color.WHITE)
                cornerRadius = 14f * density
                setStroke((1 * density).toInt(), Color.parseColor("#CBD5E1"))
            }
            elevation = 12f * density
        }

        KeyboardTheme.entries.forEach { themeOption ->
            val isSelected = themeOption == currentTheme
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val hPad = (12 * density).toInt()
                val vPad = (9 * density).toInt()
                setPadding(hPad, vPad, hPad, vPad)
                if (isSelected) {
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#1A73E8"))
                        cornerRadius = 10f * density
                    }
                }
                setOnClickListener {
                    setTheme(themeOption)
                    listener?.onThemeChanged(themeOption)
                    themePopup?.dismiss()
                }
            }

            val swatchSize = (15 * density).toInt()
            val swatch = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(swatchSize, swatchSize).apply {
                    marginEnd = (10 * density).toInt()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(themeOption.swatchHex))
                    setStroke(
                        (1.5f * density).toInt().coerceAtLeast(1),
                        Color.parseColor(if (isSelected) "#FFFFFF" else themeOption.borderHex)
                    )
                }
            }

            val label = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = themeOption.labelKm
                textSize = 13.5f
                setTextColor(
                    when {
                        isSelected -> Color.WHITE
                        currentTheme == KeyboardTheme.ONEUI_DARK -> Color.parseColor("#F1F5F9")
                        else -> Color.parseColor("#000000")
                    }
                )
            }

            row.addView(swatch)
            row.addView(label)

            if (isSelected) {
                val check = TextView(context).apply {
                    text = "✓"
                    textSize = 13.5f
                    setTextColor(Color.WHITE)
                }
                row.addView(check)
            }

            container.addView(row)
        }

        val popupW = (164 * density).toInt()
        val popupH = (104 * density).toInt()
        val popup = PopupWindow(container, popupW, popupH, false).apply {
            isTouchable = true
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        val loc = IntArray(2)
        getLocationInWindow(loc)
        val x = (loc[0] + kr.rect.left).toInt().coerceIn(8, (width - popupW - 8).coerceAtLeast(8))
        val y = (loc[1] + kr.rect.top - popupH - 8f * density).toInt()
        popup.showAtLocation(this, Gravity.NO_GRAVITY, x, y)
        themePopup = popup
    }

    private fun showSettingsPopup() {
        settingsPopup?.dismiss()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val currentClip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
        if (!currentClip.isNullOrEmpty() && !clipboardHistory.contains(currentClip)) {
            clipboardHistory.add(0, currentClip)
        }

        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val defaultTabIds = listOf("clipboard", "saved", "sound", "size")
        val defaultToggleIds = listOf("sound", "vibration", "autospell", "numrow")

        val tabOrder = prefs.getString("settings_tab_order_v2", null)
            ?.split(",")
            ?.filter { it in defaultTabIds }
            ?.toMutableList()
            ?.takeIf { it.size == defaultTabIds.size }
            ?: defaultTabIds.toMutableList()

        val toggleOrder = prefs.getString("quick_toggle_order", null)
            ?.split(",")
            ?.filter { it in defaultToggleIds }
            ?.toMutableList()
            ?.takeIf { it.size == defaultToggleIds.size }
            ?: defaultToggleIds.toMutableList()

        val hiddenToggles = prefs.getStringSet("quick_toggle_hidden", emptySet()).orEmpty().toMutableSet()

        fun saveSettingsOrder() {
            prefs.edit()
                .putString("settings_tab_order_v2", tabOrder.joinToString(","))
                .putString("quick_toggle_order", toggleOrder.joinToString(","))
                .putStringSet("quick_toggle_hidden", hiddenToggles.toSet())
                .apply()
        }

        fun tabLabel(id: String): String = when (id) {
            "clipboard" -> "Clipboard"
            "saved" -> "រក្សាទុក"
            "sound" -> "សំឡេង"
            else -> "ទំហំ"
        }

        fun toggleLabel(id: String): String = when (id) {
            "sound" -> "សំឡេងចុច"
            "vibration" -> "រំញ័រពេលចុច"
            "autospell" -> "Auto-Spell EN"
            else -> "ជួរលេខ"
        }

        fun toggleState(id: String): Boolean = when (id) {
            "sound" -> soundEnabled
            "vibration" -> vibrationEnabled
            "autospell" -> englishAutoSpell
            else -> showNumberRow
        }

        fun flipToggle(id: String) {
            when (id) {
                "sound" -> {
                    val next = !soundEnabled
                    setSoundEnabled(next)
                    listener?.onSoundEnabledChanged(next)
                }
                "vibration" -> {
                    val next = !vibrationEnabled
                    setVibrationEnabled(next)
                    listener?.onVibrationEnabledChanged(next)
                }
                "autospell" -> {
                    val next = !englishAutoSpell
                    setEnglishAutoSpellEnabled(next)
                    listener?.onEnglishAutoSpellChanged(next)
                }
                "numrow" -> {
                    val next = !showNumberRow
                    setNumberRowVisible(next)
                    listener?.onNumberRowVisibleChanged(next)
                }
            }
        }

        val isDark = currentTheme == KeyboardTheme.ONEUI_DARK
        val textMain = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
        val cardFill = if (isDark) Color.parseColor("#2C303A") else Color.parseColor("#F1F5F9")
        val subText = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (10 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(if (isDark) Color.parseColor("#1E2128") else Color.WHITE)
                cornerRadius = 16f * density
                setStroke((1 * density).toInt(), Color.parseColor(if (isDark) "#334155" else "#CBD5E1"))
            }
            elevation = 14f * density
        }

        var activeTabId = tabOrder.first()
        var isEditMode = false

        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tabBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val editBtn = TextView(context).apply {
            text = "✎"
            textSize = 14f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams((32 * density).toInt(), (34 * density).toInt()).apply {
                marginStart = (4 * density).toInt()
            }
        }
        val closeBtn = TextView(context).apply {
            text = "✕"
            textSize = 14f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams((30 * density).toInt(), (34 * density).toInt()).apply {
                marginStart = (4 * density).toInt()
            }
            setTextColor(textMain)
            setOnClickListener { settingsPopup?.dismiss() }
        }
        topBar.addView(tabBar)
        topBar.addView(editBtn)
        topBar.addView(closeBtn)

        val quickToggleContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (6 * density).toInt()
                bottomMargin = (4 * density).toInt()
            }
        }
        val bodyContainer = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val bodyList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        bodyContainer.addView(bodyList)

        fun buildQuickToggle(id: String, marginEndPx: Int, renderAll: () -> Unit): LinearLayout {
            val isOn = toggleState(id)
            val pillRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, (34 * density).toInt(), 1f).apply {
                    marginEnd = marginEndPx
                }
                setPadding((8 * density).toInt(), 0, (7 * density).toInt(), 0)
                background = GradientDrawable().apply {
                    setColor(cardFill)
                    cornerRadius = 9f * density
                }
                setOnClickListener {
                    flipToggle(id)
                    renderAll()
                }
            }
            pillRow.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = toggleLabel(id)
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(textMain)
            })
            pillRow.addView(TextView(context).apply {
                text = if (isOn) "បើក" else "បិទ"
                textSize = 10f
                setTextColor(Color.WHITE)
                setPadding((7 * density).toInt(), (2 * density).toInt(), (7 * density).toInt(), (2 * density).toInt())
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(if (isOn) "#1A73E8" else "#94A3B8"))
                    cornerRadius = 8f * density
                }
            })
            return pillRow
        }

        lateinit var renderAll: () -> Unit

        fun renderQuickToggles() {
            quickToggleContainer.removeAllViews()
            if (isEditMode) {
                quickToggleContainer.visibility = View.GONE
                return
            }
            val visibleIds = toggleOrder.filter { !hiddenToggles.contains(it) }
            if (visibleIds.isEmpty()) {
                quickToggleContainer.visibility = View.GONE
                return
            }
            quickToggleContainer.visibility = View.VISIBLE
            var idx = 0
            while (idx < visibleIds.size) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx > 0) topMargin = (5 * density).toInt()
                    }
                }
                val firstId = visibleIds[idx]
                val secondId = visibleIds.getOrNull(idx + 1)
                row.addView(buildQuickToggle(firstId, (5 * density).toInt()) { renderAll() })
                if (secondId != null) {
                    row.addView(buildQuickToggle(secondId, 0) { renderAll() })
                } else {
                    row.addView(View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, (34 * density).toInt(), 1f)
                    })
                }
                quickToggleContainer.addView(row)
                idx += 2
            }
        }

        fun addSliderControl(
            title: String,
            valueLabel: String,
            maxProgress: Int,
            currentProgress: Int,
            onValueChange: (Int, TextView) -> Unit
        ) {
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((6 * density).toInt(), (8 * density).toInt(), (6 * density).toInt(), (2 * density).toInt())
            }
            header.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = title
                textSize = 12.5f
                setTextColor(textMain)
            })
            val valTv = TextView(context).apply {
                text = valueLabel
                textSize = 12f
                setTextColor(Color.parseColor("#1A73E8"))
            }
            header.addView(valTv)
            bodyList.addView(header)

            bodyList.addView(SeekBar(context).apply {
                max = maxProgress
                progress = currentProgress.coerceIn(0, maxProgress)
                setPadding((8 * density).toInt(), (2 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) onValueChange(p, valTv)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })
            })
        }

        fun makeReorderButton(label: String, enabled: Boolean, bgHex: String, fgColor: Int, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(fgColor)
                alpha = if (enabled) 1f else 0.35f
                isEnabled = enabled
                setPadding((8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (4 * density).toInt() }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = 7f * density
                }
                setOnClickListener { if (enabled) onClick() }
            }
        }

        renderAll = {
            tabBar.removeAllViews()
            tabOrder.forEachIndexed { idx, tabId ->
                val selected = !isEditMode && tabId == activeTabId
                tabBar.addView(TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (34 * density).toInt(), 1f).apply {
                        if (idx < tabOrder.size - 1) marginEnd = (4 * density).toInt()
                    }
                    text = tabLabel(tabId)
                    textSize = 10.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setPadding((2 * density).toInt(), 0, (2 * density).toInt(), 0)
                    setTextColor(if (selected) Color.WHITE else textMain)
                    background = GradientDrawable().apply {
                        setColor(if (selected) Color.parseColor("#1A73E8") else cardFill)
                        cornerRadius = 9f * density
                    }
                    setOnClickListener {
                        isEditMode = false
                        activeTabId = tabId
                        renderAll()
                    }
                })
            }

            editBtn.setTextColor(if (isEditMode) Color.WHITE else textMain)
            editBtn.background = GradientDrawable().apply {
                setColor(if (isEditMode) Color.parseColor("#1A73E8") else cardFill)
                cornerRadius = 9f * density
            }

            renderQuickToggles()
            bodyList.removeAllViews()

            if (isEditMode) {
                bodyList.addView(TextView(context).apply {
                    text = "រៀបលំដាប់ Tab (ឆ្វេង → ស្ដាំ)"
                    textSize = 11.5f
                    setTextColor(subText)
                    setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
                })
                tabOrder.forEachIndexed { idx, id ->
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding((8 * density).toInt(), (5 * density).toInt(), (8 * density).toInt(), (5 * density).toInt())
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = (4 * density).toInt() }
                        background = GradientDrawable().apply {
                            setColor(cardFill)
                            cornerRadius = 8f * density
                        }
                    }
                    row.addView(TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        text = tabLabel(id)
                        textSize = 12.5f
                        setTextColor(textMain)
                    })
                    row.addView(makeReorderButton("▲", idx > 0, if (isDark) "#3B4252" else "#E2E8F0", textMain) {
                        val tmp = tabOrder[idx - 1]
                        tabOrder[idx - 1] = tabOrder[idx]
                        tabOrder[idx] = tmp
                        saveSettingsOrder()
                        renderAll()
                    })
                    row.addView(makeReorderButton("▼", idx < tabOrder.size - 1, if (isDark) "#3B4252" else "#E2E8F0", textMain) {
                        val tmp = tabOrder[idx + 1]
                        tabOrder[idx + 1] = tabOrder[idx]
                        tabOrder[idx] = tmp
                        saveSettingsOrder()
                        renderAll()
                    })
                    bodyList.addView(row)
                }

                bodyList.addView(TextView(context).apply {
                    text = "រៀបទីតាំង & បិទ/បើកប៊ូតុងកំណត់រហ័ស"
                    textSize = 11.5f
                    setTextColor(subText)
                    setPadding((6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
                })
                toggleOrder.forEachIndexed { idx, id ->
                    val visible = !hiddenToggles.contains(id)
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding((8 * density).toInt(), (5 * density).toInt(), (8 * density).toInt(), (5 * density).toInt())
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = (4 * density).toInt() }
                        background = GradientDrawable().apply {
                            setColor(cardFill)
                            cornerRadius = 8f * density
                        }
                    }
                    row.addView(TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        text = toggleLabel(id)
                        textSize = 12f
                        setTextColor(textMain)
                        alpha = if (visible) 1f else 0.55f
                    })
                    row.addView(makeReorderButton(
                        if (visible) "បង្ហាញ" else "លាក់",
                        true,
                        if (visible) "#1A73E8" else "#94A3B8",
                        Color.WHITE
                    ) {
                        if (visible) hiddenToggles.add(id) else hiddenToggles.remove(id)
                        saveSettingsOrder()
                        renderAll()
                    })
                    row.addView(makeReorderButton("▲", idx > 0, if (isDark) "#3B4252" else "#E2E8F0", textMain) {
                        val tmp = toggleOrder[idx - 1]
                        toggleOrder[idx - 1] = toggleOrder[idx]
                        toggleOrder[idx] = tmp
                        saveSettingsOrder()
                        renderAll()
                    })
                    row.addView(makeReorderButton("▼", idx < toggleOrder.size - 1, if (isDark) "#3B4252" else "#E2E8F0", textMain) {
                        val tmp = toggleOrder[idx + 1]
                        toggleOrder[idx + 1] = toggleOrder[idx]
                        toggleOrder[idx] = tmp
                        saveSettingsOrder()
                        renderAll()
                    })
                    bodyList.addView(row)
                }

                bodyList.addView(TextView(context).apply {
                    text = "កំណត់លំដាប់ដូចដើម (Reset)"
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#DC2626"))
                    setPadding((8 * density).toInt(), (8 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
                    setOnClickListener {
                        tabOrder.clear()
                        tabOrder.addAll(defaultTabIds)
                        toggleOrder.clear()
                        toggleOrder.addAll(defaultToggleIds)
                        hiddenToggles.clear()
                        saveSettingsOrder()
                        renderAll()
                    }
                })
            } else {
                when (activeTabId) {
                "clipboard" -> {
                    if (clipboardHistory.isEmpty()) {
                        bodyList.addView(TextView(context).apply {
                            text = "មិនទាន់មានអត្ថបទក្នុង Clipboard ទេ"
                            textSize = 13f
                            setPadding((8 * density).toInt(), (16 * density).toInt(), (8 * density).toInt(), (8 * density).toInt())
                            setTextColor(subText)
                        })
                    } else {
                        clipboardHistory.toList().forEach { clip ->
                            val row = LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding((8 * density).toInt(), (8 * density).toInt(), (8 * density).toInt(), (8 * density).toInt())
                            }
                            row.addView(TextView(context).apply {
                                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                text = clip
                                textSize = 13.5f
                                maxLines = 1
                                ellipsize = TextUtils.TruncateAt.END
                                setTextColor(textMain)
                                setOnClickListener {
                                    listener?.onCommitText(clip)
                                    settingsPopup?.dismiss()
                                }
                            })
                            row.addView(TextView(context).apply {
                                text = "លុប"
                                textSize = 12f
                                setTextColor(Color.parseColor("#DC2626"))
                                setPadding((8 * density).toInt(), 0, 0, 0)
                                setOnClickListener {
                                    clipboardHistory.remove(clip)
                                    renderAll()
                                }
                            })
                            bodyList.addView(row)
                        }
                    }
                }
                "saved" -> {
                    val saved = listener?.getSavedWords().orEmpty()
                    if (saved.isEmpty()) {
                        bodyList.addView(TextView(context).apply {
                            text = "មិនទាន់មានពាក្យរក្សាទុកទេ"
                            textSize = 12.5f
                            setPadding((8 * density).toInt(), (14 * density).toInt(), (8 * density).toInt(), (8 * density).toInt())
                            setTextColor(subText)
                        })
                    } else {
                        bodyList.addView(TextView(context).apply {
                            text = "លុបពាក្យរក្សាទុកទាំងអស់"
                            textSize = 12.5f
                            setTextColor(Color.parseColor("#DC2626"))
                            setPadding((8 * density).toInt(), (6 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
                            setOnClickListener {
                                listener?.onClearSavedWords()
                                renderAll()
                            }
                        })
                        saved.forEach { w ->
                            val row = LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding((8 * density).toInt(), (7 * density).toInt(), (8 * density).toInt(), (7 * density).toInt())
                            }
                            row.addView(TextView(context).apply {
                                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                text = w
                                textSize = 14f
                                setTextColor(textMain)
                            })
                            row.addView(TextView(context).apply {
                                text = "លុប"
                                textSize = 12.5f
                                setTextColor(Color.parseColor("#DC2626"))
                                setPadding((10 * density).toInt(), 0, 0, 0)
                                setOnClickListener {
                                    listener?.onDeleteSavedWord(w)
                                    renderAll()
                                }
                            })
                            bodyList.addView(row)
                        }
                    }
                }
                "sound" -> {
                    val profiles = KeyboardSoundProfile.entries
                    var idx = 0
                    while (idx < profiles.size) {
                        val row = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                if (idx > 0) topMargin = (5 * density).toInt()
                            }
                        }
                        for (col in 0..1) {
                            val prof = profiles.getOrNull(idx + col)
                            if (prof == null) {
                                row.addView(View(context).apply {
                                    layoutParams = LinearLayout.LayoutParams(0, (48 * density).toInt(), 1f)
                                })
                            } else {
                                val selected = soundProfile == prof
                                val card = LinearLayout(context).apply {
                                    orientation = LinearLayout.VERTICAL
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                        if (col == 0) marginEnd = (5 * density).toInt()
                                    }
                                    setPadding((9 * density).toInt(), (7 * density).toInt(), (9 * density).toInt(), (7 * density).toInt())
                                    background = GradientDrawable().apply {
                                        setColor(if (selected) Color.parseColor("#1A73E8") else cardFill)
                                        cornerRadius = 10f * density
                                    }
                                    setOnClickListener {
                                        setSoundProfile(prof)
                                        listener?.onSoundProfileChanged(prof)
                                        if (!soundEnabled) {
                                            setSoundEnabled(true)
                                            listener?.onSoundEnabledChanged(true)
                                        }
                                        triggerKeyFeedback(KeyRole.CHARACTER, forcePreview = true)
                                        renderAll()
                                    }
                                }
                                val titleRow = LinearLayout(context).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    gravity = Gravity.CENTER_VERTICAL
                                }
                                titleRow.addView(TextView(context).apply {
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    text = prof.labelKm
                                    textSize = 11.5f
                                    maxLines = 1
                                    ellipsize = TextUtils.TruncateAt.END
                                    setTextColor(if (selected) Color.WHITE else textMain)
                                })
                                if (selected) {
                                    titleRow.addView(TextView(context).apply {
                                        text = "✓"
                                        textSize = 11.5f
                                        setTextColor(Color.WHITE)
                                    })
                                }
                                card.addView(titleRow)
                                card.addView(TextView(context).apply {
                                    text = prof.descKm
                                    textSize = 9.5f
                                    maxLines = 1
                                    ellipsize = TextUtils.TruncateAt.END
                                    setTextColor(if (selected) Color.parseColor("#DBEAFE") else subText)
                                })
                                row.addView(card)
                            }
                        }
                        bodyList.addView(row)
                        idx += 2
                    }

                    addSliderControl(
                        "កម្រិតសំឡេងចុច (Volume)",
                        "${(soundVolume * 100).toInt()}%",
                        80,
                        ((soundVolume - 0.2f) * 100f).toInt()
                    ) { p, labelTv ->
                        val nextVol = (0.2f + p / 100f).coerceIn(0.2f, 1.0f)
                        labelTv.text = "${(nextVol * 100).toInt()}%"
                        setSoundVolume(nextVol)
                        listener?.onSoundVolumeChanged(nextVol)
                    }
                }
                else -> {
                    addSliderControl(
                        "កម្ពស់ក្តារចុច",
                        "${(keyHeightScale * 100).toInt()}%",
                        43,
                        ((keyHeightScale - 0.82f) * 100f).toInt()
                    ) { p, labelTv ->
                        val nextScale = (0.82f + p / 100f).coerceIn(0.82f, 1.25f)
                        labelTv.text = "${(nextScale * 100).toInt()}%"
                        setKeyboardScale(nextScale)
                        listener?.onKeyboardScaleChanged(nextScale)
                    }

                    addSliderControl(
                        "គែមគ្រាប់ប៊ូតុង (Corner Radius)",
                        "${keyCornerRadiusDp.toInt()}dp",
                        18,
                        (keyCornerRadiusDp - 2f).toInt()
                    ) { p, labelTv ->
                        val nextDp = (2f + p).coerceIn(2f, 20f)
                        labelTv.text = "${nextDp.toInt()}dp"
                        setKeyCornerRadiusDp(nextDp)
                        listener?.onKeyCornerRadiusChanged(nextDp)
                    }

                    addSliderControl(
                        "ទំហំអក្សរលើក្តារចុច (Text Size)",
                        "${(keyTextScale * 100).toInt()}%",
                        54,
                        ((keyTextScale - 0.78f) * 100f).toInt()
                    ) { p, labelTv ->
                        val nextText = (0.78f + p / 100f).coerceIn(0.78f, 1.32f)
                        labelTv.text = "${(nextText * 100).toInt()}%"
                        setKeyTextScale(nextText)
                        listener?.onKeyTextScaleChanged(nextText)
                    }
                    }
                }
            }
        }

        editBtn.setOnClickListener {
            isEditMode = !isEditMode
            renderAll()
        }

        root.addView(topBar)
        root.addView(quickToggleContainer)
        root.addView(bodyContainer)
        renderAll()

        val popupW = (width - paddingLeft - paddingRight - 16f * density).toInt().coerceAtLeast(240)
        val availH = (height - suggestionBarHeightPx - paddingTop - paddingBottom - 8f * density).toInt()
        val popupH = availH.coerceIn((235 * density).toInt(), (315 * density).toInt())
        val popup = PopupWindow(root, popupW, popupH, false).apply {
            isTouchable = true
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        val loc = IntArray(2)
        getLocationInWindow(loc)
        popup.showAtLocation(
            this,
            Gravity.NO_GRAVITY,
            loc[0] + paddingLeft + (8 * density).toInt(),
            (loc[1] + paddingTop + suggestionBarHeightPx + 4f * density).toInt()
        )
        settingsPopup = popup
    }
}
