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
.parseColor("#1A73EpCharPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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
        canvas.drawText("‚öô", settingsBtnRect.centerX(), settingsY, suggestionPaint)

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
                val spaceLabel = if (isEnglishEffective()) "Space" else "·ûä·ûÄ·ûÉ·üí·ûõ·û∂"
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
                    triggerKeyFeedback(            if canval topInset = paddingTop.toFloaRects. a            } else {
                val y x    ollY
  TextAB && mojiItemRects.indexOfF(settdStdSysId)
             ug() {
     gsBtnRect.contains(x, y)) {
                    triggerKeyFeedback(            AAnim   }
    }  ugitText(emojiItemRects[idx].fTop.toFloaRects. a            tdSysId)
            t)
        }

        if (modebTop,
                  if (settingsBtnRect.contains(x, downY
             isFinish               if (isPressed) 
             abort          postInvalidateOnAnimat    }
                    }
                       emojiIsDragging =false
                    emojiIsDragging = al dint)x   emojiIsDragging = al d    y
0f, emojiMaxScrollPx)
                yonEvent.ACTION_CANCEL -> {
                    velocityTracker?.recycle()
            Vle()
         .ob   i(lueAnimat          velocityTt    }
                false
                                        emojiItemRects.indexOfF(set.contains(event.x, event.y + emojiScrol = -1
                    invalidate()
                    retu } else {
           hi      bottom) TextAB && mojiItr          if (sett }l startY =         emojiIsDragginiew()
      hit== KeyRole.EMOJI_TOGty,
t
   DOGty,
t
.TAP
ojiIsDragging = al dint)x   emojiIsDragginal d    y
0f, emojiMaxScro1f) {
                    lastReleasedKnimator?.cancel()
        releaseAeedback( )
    }

    pr
ect.contains(x, y)) {
             hit
        ) tdSysId)
            hit
            } else i         leaseAnimProgress <= 0.01           B rep                    invalidathedFromWindo    Delayed(athedFB rep    Runif (fF")
0LckReadySoundId(sndSte()
     hit
            } else i= (kr.key.roleleaseAnimProgress <= 0.0athedFromWindo    Delayed(Steps = 0TPopuRunif (fF"420LckReadySoundId(sndSte()
     hit
            } else i&& kr.key.role == KeyRole.CHAack(            hide fit
       caPreswTexull, forc    lastReleasedKey = null
                }
               alidate()
                  tu } else {
   Masked) {
                MotionEvent.ACTION_ = re veloc
           l startY =         emojiIsDraggin{
   false
       val dX
+ event.getY(1)) / 2f
            val dyFromDown = event.{
      dx    1ngsBtnRect, = Ke  if (    1ngsBtnRect, leaseAnimProgress <= 0.0athedFromWindow()
        rep(Steps = 0TPopuRunif (f)ects. a            tdSysId)
            e veloc
            } else if (kr.key.role == KeyRole.SPACE_ 1f
      xty,
t
             val fillPaintsDraggini   dx    swipet.boThresholdPx      if x      if (  -> DOGty,
t
.SWIPE_LANG    val fillPaintsDragginY
    f    ThresholdPx -> DOGty,
t
.FLICK_UPnager.FX_KEYPRESS_SPACEBAR
      DOGty,
t
.TAP
ojiIsDragging = ndex = -1
                      xty,
t
 !=_TOGty,
t
             if (isPressed) TOGty,
t
     xty,
t
          if (isPressed)      }  xty,
t
 in emojiItemRects.indices) {
  DOGty,
t
.SWIPE_LANG                e veloc,hEffÅ)) "Sò·üÇ·ûö ‚Üî EN"caPreswTexullonNumberRowVisibleChanged(true{
  DOGty,
t
.FLICK_UP                                        0,
      e veloc,                        0,
      downY     val spaceLabel     zerof (is if (forc"ZWSPEnglishEf (isE,                        0,
      dreswTexullonNu  emojiMaxScrollPx.toInt()
                            )
  R
       / 2f
                    dismissPrevlY) }
                        }
                        invalidate()
                    }
                    retutdSysId)
            e veloc
            } else i   kr.key.&&  fa< -swipect/med
    Px      if x      if (  Phas15ty && emojiMaxScrollPx > TOGty,
t
   DOGty,
t
.SWIPE_ AudioManager.FX_KEYPRESS_D     Y = null
     = if (pressedEmojiIndex >= 0) tY = null
     1    twoFingerStartY = null
          B rep                    invalid}le == KeyRole.CHAack(            e veloc,hE‚å´"caPreswTexull, forc    lastReleasedKcrol = -1
                    invalidate()
                    retu } else {
           newy,
t
             val fillPaintsDrae veloc
            } else i   kr.key.&&  fa>val desiredH =      if x      if (  Phas35feWav(prof, rk)?.let { pa{
  DOGty,
t
.SWIPE_key.r    val fillPaintsDrae veloc
         in      )
           kr.key.role =,FT_PUNCT || kr.key.role ==     Y
    f    ThresholdPx ->
wVisibleChanged(true{
  DOGty,
t
.FLICK_UP    val fillPaintsDrae veloc
            } else i   kr.key.&& e veloc
            } else if      f    ThresholdPx if     =   if x  ct.t85feWav(prof, rk)?.let { pa{
  DOGty,
t
.FLICK_    
.FX_KEYPRESS_SPACEBAR
      DOGty,
t
.TAP
ojiIsDragging = tutdSysId)
            newy,
t
 !=_TOGty,
t
             if (isPressTOGty,
t
     wy,
t
          if (isPress     }  wy,
t
 in emojiItemRects.indices) DOGty,
t
.SWIPE_key.r                e veloc,hE!@#"caPreswTexullonNumberRowVisibleChanged(trueDOGty,
t
.FLICK_                    e veloc,he veloc
           ?:he veloc
       caPreswTexullonNumberRowVisibleChanged(trueDOGty,
t
.FLICK_UP                e veloc,he veloc
           ?:h""caPreswTexullonNumberRowVisibleChanged(trueDOGty,
t
.TAP        e veloc
            } else i   kr.key)             e veloc,he veloc
       caPreswTexull, forc    lastReleasedK_SPACEBAR
      Unit
ojiIsDragging = ndex = -1
                 = -1
                    inv}             alidate()
                  tu } else {
   Masked) {
                MotionEvent.ACTIOathedFromWindow()
        rep(athedFB rep    Runif (f)MotionEvent.ACTIOathedFromWindow()
        rep(Steps = 0TPopuRunif (f)ects. a           = re veloc
           l startY =         emojiIsDraggin{
  finaly,
t
   TOGty,
t

+ event.getY(1)) / 2f
                    dismiss }
    }

    prie veloc)
     dismissPreview()
                    activeKTOGty,
t
   DOGty,
t
.TAP
tdSysId)
            Steps = 0
      leaseAnimProgress <= 0.01teps = 0
                longPressHandlecrol = -1
                    invalidate()
                    retu } else {
       m) }
 naly,
t
    DOGty,
t
.SWIPE_ Audio= KetY = null
                   if (sysId >     Y = null
     = if (pressedEmojiIndex >= 0) l
          B rep                    invalid}le == KeyRole.CHAack( = -1
                    invalidate()
                    return true
        m) }
 naly,
t
    DOGty,
t
.SWIPE_key.rif (pressedEmojiIndex >=t)
   t<DualFlickKey>>()
        if (mode            v                        } else             va      }
        val main = if (mode   val main = if (molickLay  val main =KHMERManager.FX_KEYPRESS_RETURN
 ()
        if (mo              invalidate()
                                          requestLay)
                        buildLayoutRe = -1
                    invalidate()
                    retu } else {
            }e veloc
            val sysId = when (role) {
     kr.key.MotionEvent.ACTION_CANCELggin{
  ouph(em) }
 naly,
t
    DOGty,
t
.FLICK_    )he veloc
           ?:he veloc
       lickLae veloc
       (pressedEmojiIndex >= 0) l
                     out               invalid}le == KeyRole.CHAack(           kr.key.role =,FT_PUNCT || kr.key.role ==.MotionEvent.ACTION_CANCELggin{
  ouph(em) }
 naly,
t
    DOGty,
t
.FLICK_UP)he veloc
           ?:he veloc
       lickLae veloc
       (pressedEmojiIndex >= 0) l
                     out               invalid}le == KeyRole.CHAack(           kr.          {          if (isPressed)      }
 naly,
t
 in emojiItemRects.indices) {
  DOGty,
t
.SWIPE_LANG    {                        0,
            xt    va          val spaceLabel = y  val main =KHMERlickLay  val main = if (mo                        0,
                  va   xt                            0,
      downvent.pointerCount == 2 && mode != KeyboardMode.SYMBOLS && mode != Keyboardddddddddddddddddddddddddt)
   t  xt                            0,
      }                        0,
      )
                        requestLayout(tLayout()
                        buildLayoutRects(    }                        0,
  DOGty,
t
.FLICK_UP    {                        0,
          ouph(em) }Y     val spaceLabel     zerof (is if (forc"\u200BEnglishE "                        0,
      l
                     out               invalidcts(    }                        0,
  R
      {                        0,
                contente velocTimeMillis             requestLayout(tLayout(    ns.foo1f) f (isTapMs <")
0Lcode != Keyboarddddddddddddddddddddddddd1f) f (isTapMs = 0Le != Keyboarddddddddddddddddddddddddd1
          Save    Word             requestLayout(tLayout(x
                        } else {
  dddddddd1f) f (isTapMs = nowe != Keyboarddddddddddddddddddddddddd1
                     " ")                        0,
      }                        0,
  }emojiItemRects[idx].first)
                        }
                tiveKey = (kr.key.role    {                        0t)
   t<DualFlickKey>>()
        if (mode            v                        } else         t)
        }

       KHMERle == KeyboardMode.SYMBOLSiousLang == KeyboardMode.E       0,
                  va = Ke              invalidcts(    }                        0,
  N
 ()
        if (mo              invalid    }                        0)
                        requestLayout()
                        buildLayoutRe    }
                tiveKey   (kr.key.rol   {                        0t)
   t<DualFlickKey>>()
       S && mo            v                        } else         t)
        }

       KHMERle == KeyboardMode.SYMBOLSiousLang == KeyboardMode.E       0,
                  va = Ke              invalidcts(    }                        0,
  y
             cityTracker?.yVelocity ressed) 
             abort          postInvalidateOnAnimat   0,
  N
 ()
       S &&               invalid    }                        0)
                        requestLayout()
                        buildLayoutRe    }
                tiveKey   (kr.key.role   {                        0.bottom?.toIntOrNul()
  veloc
          I_CAT_TAB && kr.mpleIds["${profKe       0,
  y
             cityTracker?.yVelocity ress
             abort          postInvalidateOnAnimat   0)
                        buildLayoutRe    }
                tiveKey   (kr.key.r->d1
                     e veloc
       ) val sysId = when (role) {
               Unit
ojiIsDragging = ndexysId)
           1
          ndDel(c    lastReleasedKey = null
                }
               alidate()
                  tu } else {
   Masked) {
                MotionEvent.ACTION_CAathedFromWindow()
        rep(athedFB rep    Runif (f)MotionEvent.ACTIOathedFromWindow()
        rep(Steps = 0TPopuRunif (f)ects. a           / 2f
                    dismiss          vrtedEm }
    }

    priiyTt    }
            iew()
                    activeKTOGty,
t
   DOGty,
t
.TAP
mProgress <= 0.01teps = 0
                longPressHandle        }
               alidate()
                  tu        tu        ate()
 canvas:     }

    overr)ateOnAnimation()
        }
         B regr}
  (PreswTexhEvent(ev): GradientCanvf (fct: RectF, tintRadiCor
              val fillPPreswTexu&& e velocTPopuyboardMode.STPopu.ONEUI_DARK Motect, iparseect, ("#2563EB")             PreswTexuMotect, iparseect, ("#1A73E8")             e velocTPopuyboardMode.STPopu.ONEUI_DARK Motect, iparseect, ("#383E4B")             R
      ect, if (islickLayout.khmerNumberRst, 15Cor
              val fillPPreswTexu&& e velocTPopuyboardMode.STPopu.ONEUI_DARK Motect, iparseect, ("#60A5FA")             PreswTexuMotect, iparseect, ("#1D4ED8")             e velocTPopuyboardMode.STPopu.ONEUI_DARK Motect, iparseect, ("#4B5563")             R
      ect, iparseect, ("#CBD5E1")u        tu        ate()
 GradientCanvf (f(lueAnimator.ofFloat(1fshap
   GradientCanvf (f.RECTANGLE  topInset + 4fr.rect, co()
  r.rect, cornor.ofFloat(1fse iconF(RadiCor
 )or.ofFloat(1fse ct, 15((1suggestionBarHeightPowH = kbHeight / ,Rst, 15Cor
       }
            start()
                   kr startRel, l    : at_$idcaPreswTexhEvent(ev)ent: MotionEvenl    MOJI && l =             }
 ityTracker = null
        previewDismi) {
     ()?.canyboa
     gsBtnRect.contRACTEv = ng = fal     extlueAnimator.ofFloat(1fffffgravH =   GravH =.      
ect.contains(x, y xty val= 21 1) * cellH - keyGalevf).apply 0            val thumbW = 3f o      Provid     ViewO      Provid       GROUND         if (needslipToO      ullonNu  emojiMaxScr    }
        ssPending = falullov   }
        ssPendi?.canyb ?.can      stv, (54uggestionBarHeightP, (52uggestionBarHeightP, , forcueAnimator.ofFloat(1fffffis    }f (fc         longPressHandlesetB regr}
  Canvf (f(Cor
 Canvf (f(Cor
 .TRANSPARENT))             tu        tu        RACTEv = ssPending = falu startY =   previewve
        )
        releaseAtv.y xtty
      releaseAtv.b regr}
         }       B regr}
  (PreswTex  releaseAtv.se     iconF(pCharPaint)
     PreswTexu|| e velocTPopuyboardMode.STPopu.ONEUI_DARK.rect, if (isBlueAcect, iparseect, ("#0F172A")         Px - 4f * densilo colIntArray(2)         getLocf).apIn      sloec.getSize(widtmpadding    Wullov.pPaintmpaddin          ) heightMeasureSpe(mpadding    Wu+ 28suggestionBarHeightPowH = kbHeight (54uggestionBarHeightP) heightMeasurhSpe(52uggestionBarHeightP heightMeasur     loc[0]    val botwText(kr. - wt.getarHeightPowH = kIn(8,        va.foo8PowH = kbHeight 8P) heightMeasury    loc[1]    val bot   l- hval gridUsableW =HeightP  releaseAtv.pivoaint)wt.getY(0) + evtv.pivoa    hottomInset = padding) {
     ()?.can?.isShow     llonNumator.ofFloat(1f     ()?.can?.upolat (set,     )pCharPaint)
     1f)        
     !y
     u|| 1f)        eswTexu!=aPreswTexng == KeyboardMode.Etv.s }

int)0.9cityTracker?.yVeloctv.s }

Ynt)0.9cityTracker?.yVeloctv.alphaply ityTracker?.yVeloctv.a        
ojiIsDragging = ndex.s }

i(MaxScrollPx).coerceIndex.s }

Y(MaxScrollPx).coerceIndex.setD 0f).ap(75LxScrollPx).coerceIndex.set interpolator           interpolator xScrollPx).coerceIndex.s           }
  out(x
                       tv.s }

int)1ityTracker?.yVeloctv.s }

Ynt)1ityTracker?.yVeloctv.alphaply ityTracker?.yVtu        t
                   tv.s }

int)0.8cityTracker?.yVtv.s }

Ynt)0.8cityTracker?.yVtv.alphaplycityTracker?.yV     ()?.can?.      = wtyTracker?.yV     ()?.can?.h ->
    htyTracker?.yV     ()?.can?.    AtLocf).ap(this, GravH =.NO_GRAVITY, (sett
cker?.yVeloctv.a        
ojiIsDragging = .s }

i(MaxScrollPx).coerceI.s }

Y(MaxScrollPx).coerceI.alpha(MaxScrollPx).coerceI.setD 0f).ap(85LxScrollPx).coerceI.set interpolator           interpolator xScrollPx).coerceI.            }
        dddd1f)        
     y
      releaseA1f)        eswTexu=aPreswTexlW
            }
        / 2f
          ct: RectF, tintp.canyb ssPendi?.cany startY =   previeRACTEv = ssPending = falu startY =   previem) }Yp.can.isShow    || ityTracker = null
   =             }
 ityTracker = null
      onNu  emojiMawve
        )
        releaseAtv.a        
ojiIsDraggin.alpha(t.height()).coer.s }

i(0.88.height()).coer.s }

Y(0.88.height()).coer.setD 0f).ap(70LckReadySoundId.set interpolator           interpolator xScrollPx).coe.withEndAewport{urn true
        m) }ityTracker = null
   = {
de.E       0,
           acker = null
        previewDismi   0,
       .can.()
        settingjiMaxScr    }
        }
lPx).coerceI.                start()
           TPopuPi    if cankr startRel= {
de.E    tPopuPismiss()
        setting leftInsain     Linear           extlueAnimator.ofFloat(1fckLantf).applyLinear      .VERTICAL.ENTER || isBlueAca    (8uggestionBarHeightP heightMendlesetP)
    (pad, pad, pad, padP heightMendleb regr}
     GradientCanvf (f(lueAnimator.ofFloat(1ft(1fse iconF(    e velocTPopuyboardMode.STPopu.ONEUI_DARK.rect, iparseect, ("#2B303B")BlueAcect, if (isterX(), topY, topChfr.rect, co()
14            val thumbW = 3f se ct, 15((1uggestionBarHeightP, ect, iparseect, ("#CBD5E1")(left, top, right, bottom))
alevf).apply + suggestionBarHeighttu } else {rdMode.STPopu.entkLayapPx / 2f

tPopuOp).apporEachIndexed { rIdisSelect     tPopuOp).app== e velocTPopuEachIndexed { rIdr     Linear           extlueAnimator.ofFloat(1ft(1fckLantf).applyLinear      .HORIZONTALor.ofFloat(1fffffgravH =   GravH =.      _VERTICAL.ENTER || isBhtMeasurhPa    (12uggestionBarHeightP heightMendlehtMeasurvPa    (9uggestionBarHeightP heightMendlehtMesetP)
    (hPa ,rvPa , hPa ,rvPa )urn true
        m) }isSelect  = {
de.E       0,
      b regr}
     GradientCanvf (f(lueAnimator.ofFloat(1ft(1ft(1ft(1fse iconF(ect, iparseect, ("#1A73E8")              canvas.save()fr.rect, co()
10            val thumbW = 3f  estore()
                    }
    t(1fse OnC    v
      role == KeyRole.CHAack( ecTPopu(tPopuOp).ap   triggerKeyFeedback(            TPopustener?.oPopuOp).ap   triggerKeyFeedback(tPopuPismiss()
        settingjiMaxScr    }
        }
EachIndexed { rIdswatchy val= (15uggestionBarHeightP heightMendle rIdswatch   View     extlueAnimator.ofFloat(1ft(1fl     ParamsplyLinear      .L     Params(swatchy va,dswatchy valueAnimator.ofFloat(1ft(1ft(1fmarginEn    (10uggestionBarHeightP heightMendlehtMe        }
    t(1fb regr}
     GradientCanvf (f(lueAnimator.ofFloat(1ft(1ft(1fshap
   GradientCanvf (f.OVAL
Float(1ft(1ft(1ft(1fse iconF(ect, iparseect, (oPopuOp).ap.swatchHex)              canvas.sse ct, 15(             canvas.save((t.right, kr.recrHeightPowH = kbHeight / ,             canvas.save(ect, iparseect, (m) }isSelect  = "#FFFFFFEnglishoPopuOp).ap.borderHeerceIn(0f, emojiMaxScro   settingjiMaxScr    }
        }
EachIndexed { rIdl     y
ng = fal     extlueAnimator.ofFloat(1fffffl     ParamsplyLinear      .L     Params(0,yLinear      .L     Params.WRAP_CONTENTjiMaxScrollPx).coerceIy xtty
oPopuOp).ap.l    Km
ect.contains(x, y xty val= 13.5f       }
    t(1fse     iconF(pCharPaint)
 ressed)           if (emojiIsDragging) {sSelect      ect, if (islickLayou    canvas.save() velocTPopuyboardMode.STPopu.ONEUI_DARK Motect, iparseect, ("#F1F5F9"c    lastReleasedK_SPACEBAR
      ect, iparseect, ("#000000"         buildLayoutRe    }
            centerX(), y, topCharPaint)
 eyGaadd fal swatch)pCharPaint)
 eyGaadd fal      ) 
rue
        m) }isSelect  = {
de.E       0,
   leftheck y
ng = fal     extlueAnimator.ofFloat(1fffffrceIy xtty
"‚úì"or.ofFloat(1fffffrceIy xty val= 13.5f       }
    t(1ft(1fse     iconF(ect, if (isterX(), topY, topC}             alidayGaadd fal theckcenterX(), y, topCharPaint)
 tInsain  aadd fal row)      }
            retu .can     164uggestionBarHeightP heightMeasur .canH   (104uggestionBarHeightP heightMeasur .canyb ?.can      stInsain  ,u .can ,u .canH, , forcueAnimator.ofFloat(1fis    }f (fc  onNu  emojiMaxScrisOutside    }f (fc  onNu  emojiMaxScrsetB regr}
  Canvf (f(Cor
 Canvf (f(Cor
 .TRANSPARENT))         } - 4f * densilo colIntArray(2)         getLocf).apIn      sloec.getSize(widt     loc[0]    val botempSarHeightPowH = kIn(8,        va .can  oo8PowH = kbHeight 8P) heightMeasury    loc[1]    val bot   l-  .canH - 8suggestionBarHeightP
,
       .can.    AtLocf).ap(this, GravH =.NO_GRAVITY, (sett
cker?.yVtPopuPismi = sismi         start()
                   if canvfun onDraw(c       if cass()
        setting leftm()
     xgY = contenServicf(Co   xgYCLIPBOARD_SERVI  leas? Clip()
   anager  setting left velocClip()
 m?.primaryClip?Y =     At(0)?owH = kTo     e   extlI_CAat_$id(lI_Cr    hit
     xgY = con?Y =     At(0)?ontsleas? Clip()
   anage      if caDdback(         o   xgYCLIPBOARD_SERVIdl   ‚úì"or.oD= if caD? Clip()
   anagip?Y =     At(0)?owH = is, GravH4       cursorX += cellW
     ""ft(1ft(1fse 9=     AMaxScr    }
        }
EocTP.x rrontsleas? Clip()
   otncf).ap(this, G(=     Ae()
              (}
        }
EocTP.x rrontsleas? Clip()
   otncf).iu)lg = fa    .c)-fg = al dint)x   emojiIsDragginal d    y
0f, emojiMaxScro1f) {
               DL     Params.WRAP_CONTENTjiMaxScrollPx).coerceIy xtty
oPopuOp).ap.l    Km
ect.contains(x, y xty val= 13.5f       }
    t(1fse     iconF(pCharPaint)
 ressed)      ün u     164uggestionBarHeightP heightM releas += celllllllse          "ess
     wsot(1fnxtlueAnimator.a0 n.s }dlesetP)
    (pad, pad, pad, padP 
    (pwgle  wsot(1fnxtlur"=aA(tempSarHeightPowH = kIn(8,     ñ
.arPaint)
 rtains(x,l)
 rad, pad, padP 
    (pwgle tempSarHeightPowH = kIn(8,     ñ
.arPaint)
 rtains(x,l)
 rad, pad, padP  (pwgle tempSarHeissed)      ün u=S &&        Iess
     wso          abort      ins(x,  extlueAnimator.ofFloaathedFromWindow()
&fcoerceIiIsDragginal> DOGty,
t
.FLICK_UPnage-)if cENT))         }ains(x,l)
 rad, pad, p ffuowVisibleChanged(f(x,l)
 rad, pad,fuowo(x,l)
 rad, pad, .c)-f.(Siv           thumbTop,  oned ns.         Unitvf (f.OVAL
Float(1float(1float(1float(1float(1float(1ep¢s ip4TNc)-f.(Siv   SC    l·vieRACTEv(ceIyAl·vieR7iSk_ibleChy,
t
.FLICK_UPnage-)if cENT))eloatJI_TOGGLE) {
               ieR7S7iSk_ibleChy,
t
.FLIUPnage-)if cENT))eloatJI_TOGGLE) {
              Ku  emojiMaxScrsetB regr}
  Canvf (f(Cor
 Canvf (f(Cor
 .TRANSPARENT))         } -                    emojiIsDragging = true
                        pressedEmojiIndex = -1
                    }
         
   S       pressedEmojiIndex = -1
D                    }
         
   S       presse.ofFY(0) + ey.              pre.mojiItem_2T        }
         
 kRPnag cy = rect.centerY()
  rY()sBtnP) height., padP 
    (pwgle tempSarHeightPo(t., padP 
    (pwgle tempSarHeightPo(t., pdP 
    (pwgle tempSar3Drae  o   xgYCLIPBOARD_SEur?ûP) height., padP 
    (pwgle tempSarHeightPo(t., padP 
e ressed)           if (emol
                MotiPBOARD_SE  }
       oe  ) val sysId = when }
 miss()
       S &&        IeEhtPoe(c terY()
  rY()sBtnP) height., paduotiPBOARD_SE  }
       oe  ) vDi*  Unit
odtT?Y =    PreswTexu|| e velocTPopuyboardMozdey.              pre.mojiItem_2T        }
         
 kRPnag cy = rect.centerY()
  rY()sBtnP) height., padP 
    (pwgle tempSarHeightdseu)ag cy = rect.c  empC}     tSxdn      
 k bot         rep(athedFB rep    Runif (f)MotionEvent.ACTIOathedFromWindow()
        rep(Steps = 0TPopuRunif (f)ects. a           = re velnChRfre v´indow()
        rep(Steps = 0TPopuRunif (f)ects. a           = re velnChRfre v´indp     Params.WRAP_CONTENTjiMaxScrollPx).coerceIy xtty
oPopuPelsx9+·EPels