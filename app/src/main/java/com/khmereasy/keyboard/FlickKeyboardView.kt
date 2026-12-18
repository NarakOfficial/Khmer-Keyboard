package com.khmereasy.keyboard

import android.animation.ValueAnimator
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.util.Base64
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.OverScroller
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

class FlickKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface OnKeyboardActionListener {
        fun onCommitText(text: String)
        fun onBackspace()
        fun onEnter()
        fun onMoveCursor(delta: Int)
        fun onApplySuggestion(word: String)
        fun onDoubleSpaceSaveWord(): String?
        fun onSaveCustomWord(rawWord: String): String?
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
        fun onVibrationStrengthChanged(strength: Float)
        fun onNumberRowVisibleChanged(visible: Boolean)
        fun getKeyboardStyleMode(): KeyboardStyleMode
        fun onKeyboardStyleModeChanged(style: KeyboardStyleMode)
        fun onResetFloatingBounds()
        fun onFloatingBarDragStart(rawX: Float, rawY: Float)
        fun onFloatingBarDragMove(rawX: Float, rawY: Float)
        fun onFloatingBarDragEnd()
    }

    var listener: OnKeyboardActionListener? = null

    private enum class ShiftState { OFF, ON, CAPS }

    private var mode: KeyboardMode = KeyboardMode.KHMER
    private var previousLang: KeyboardMode = KeyboardMode.KHMER
    private var currentTheme: KeyboardTheme = KeyboardTheme.ONEUI_WHITE
    private var keyHeightScale: Float = 1.0f
    private var keyCornerRadiusDp: Float = 11f
    private var keyTextScale: Float = 1.0f
    private var keyboardStyleMode: KeyboardStyleMode = KeyboardStyleMode.GESTURE
    private val isStandardStyle: Boolean
        get() = keyboardStyleMode == KeyboardStyleMode.STANDARD
    private var isFloatingMode: Boolean = false
    private var standardShift: ShiftState = ShiftState.OFF
    private var standardSymPage: Int = 1
    private var lastShiftTapMs: Long = 0L
    private var lastSpaceTapTimeMs: Long = 0L
    private var holdPreviewUntilMs: Long = 0L
    private var floatingWidthRatio: Float = 1.0f
    private var showNumberRow: Boolean = true
    private var zeroSpaceEnabled: Boolean = false
    private var soundEnabled: Boolean = true
    private var soundProfile: KeyboardSoundProfile = KeyboardSoundProfile.SAMSUNG_ORIGINAL
    private var soundVolume: Float = 0.75f
    private var vibrationEnabled: Boolean = true
    private var vibrationStrength: Float = 0.55f
    private var englishAutoSpell: Boolean = true

    private val cachedVibrator: Vibrator? by lazy {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private val notificationManager by lazy {
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    }
    private var soundPool: SoundPool? = null
    @Volatile
    private var soundPoolPreparing = false
    private val loadedSoundIds = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
    private val profileSampleIds = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val loadedProfiles = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var gameSoundPool: SoundPool? = null
    @Volatile
    private var gameSoundPoolPreparing = false
    private val gameLoadedSoundIds = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
    private val gameProfileSampleIds = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val gameLoadedProfiles = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private var activeEmojiCatIndex: Int = 1
    private var recentEmojisLoaded: Boolean = false
    private val recentEmojis = mutableListOf<String>()
    private var suggestions: List<String> = emptyList()
    private val clipboardHistory = mutableListOf<String>()

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVelocity = ViewConfiguration.get(context).scaledMaximumFlingVelocity
    private val flickThresholdPx = 14f * density
    private val flickReleaseThresholdPx = 6f * density
    private val flickMinVelocityPx = 320f * density
    private val swipeDeleteStartPx = 34f * density
    private val swipeLangThresholdPx = 22f * density
    private val keyHitMarginPx = 22f * density
    private var suggestionBarHeightPx = 40f * density
    private var keyGapPx = 4.5f * density
    private var cornerRadiusPx = keyCornerRadiusDp * density

    private enum class DragState { TAP, FLICK_DOWN, FLICK_UP, SWIPE_DELETE, SWIPE_RIGHT, SWIPE_LANG }

    private data class KeyRect(val key: DualFlickKey, val rect: RectF)
    private val keyRects = mutableListOf<KeyRect>()
    private val suggestionRects = mutableListOf<Pair<String, RectF>>()
    private val quickSettingsTabRects = mutableListOf<Pair<String, RectF>>()
    private val settingsBtnRect = RectF()

    // Scrollable suggestion bar state
    private val sugViewportRect = RectF()
    private val sugScroller = OverScroller(context)
    private var sugVelTracker: VelocityTracker? = null
    private var sugScrollX = 0f
    private var sugMaxScrollX = 0f
    private var sugTouchTracking = false
    private var sugIsDragging = false
    private var sugDownX = 0f
    private var sugTouchLastX = 0f
    private var pressedSuggestionIndex = -1
    private var pressedQuickTabIndex = -1
    private var pressedEditBtn = false
    private var quickTabTouchTracking = false
    private var quickTabDownX = 0f
    private var quickTabDownY = 0f
    private var quickTabWasPopupOpen = false
    private var quickTabPrevActiveId: String? = null
    private var quickTabPrevEditMode = false
    private var isSettingsToolbarOpen = false
    private var activeSettingsTabId: String? = null
    private var isSettingsEditMode = false
    private val settingsEditBtnRect = RectF()
    private var settingsBarAnimProgress: Float = 0f
    private var settingsBarAnimator: ValueAnimator? = null
    private val idleSettingsTabRects = LinkedHashMap<String, RectF>()
    private val targetSettingsTabRects = LinkedHashMap<String, RectF>()
    private val morphDrawRect = RectF()
    private var isAddSavedWordMode = false
    private val addSavedWordDraft = StringBuilder()
    private val addWordBarPillRect = RectF()
    private val addWordSaveBtnRect = RectF()
    private val addWordCancelBtnRect = RectF()
    private var addWordActionTouch: Int = 0

    // Scrollable emoji panel state
    private val emojiViewportRect = RectF()
    private val emojiRecentHeaderRect = RectF()
    private val clearRecentEmojiBtnRect = RectF()
    private var clearRecentEmojiTouchDown = false
    private val emojiCatBarRects = mutableListOf<Pair<Int, RectF>>()
    private var emojiCatBarTouchTracking = false
    private var emojiCatBarDownX = 0f
    private var emojiCatBarDownY = 0f
    private var pressedEmojiCatBarIndex = -1
    private val emojiItemRects = mutableListOf<Pair<String, RectF>>()
    private val emojiScroller = OverScroller(context)
    private var velocityTracker: VelocityTracker? = null
    private var emojiScrollY = 0f
    private var emojiMaxScrollPx = 0f
    private var emojiTouchTracking = false
    private var emojiIsDragging = false
    private var emojiDownX = 0f
    private var emojiDownY = 0f
    private var emojiTouchLastY = 0f
    private var pressedEmojiIndex = -1
    private val supportedEmojiCache = HashMap<Int, List<String>>()
    private var floatingBarDragTracking = false

    private data class PointerState(
        val pointerId: Int,
        var keyRect: KeyRect,
        val downX: Float,
        val downY: Float,
        val downTime: Long,
        var lastX: Float = downX,
        var lastY: Float = downY,
        var dragState: DragState = DragState.TAP,
        var flickProgress: Float = 0f,
        var flickDx: Float = 0f,
        var flickDy: Float = 0f,
        var deletedSteps: Int = 0,
        var longPressHandled: Boolean = false,
        var committed: Boolean = false,
        var cancelled: Boolean = false,
        var velocityTracker: VelocityTracker? = null
    )

    private val pointerStates = linkedMapOf<Int, PointerState>()
    private var primaryPointerId: Int = -1
    private var longPressTargetPointerId: Int = -1
    private var spaceLongPressTargetId: Int = -1
    private var punctLongPressTargetId: Int = -1
    private var spaceCursorMode = false
    private var spaceCursorPointerId: Int = -1
    private var spaceCursorLastX = 0f
    private var spaceCursorAccDx = 0f
    private val spaceCursorStepPx = 11f * density
    private var twoFingerTrackActive = false
    private var twoFingerGestureLocked = false
    private var suppressTouchUntilAllUp = false
    private var twoFingerDidDecide = false
    private var twoFingerDirection = 0
    private var twoFingerAnchorX0 = 0f
    private var twoFingerAnchorY0 = 0f
    private var twoFingerAnchorX1 = 0f
    private var twoFingerAnchorY1 = 0f
    private var twoFingerLockScreenAvgY = 0f
    private var twoFingerLockBaseProgress = 1f
    private var twoFingerVelTracker: VelocityTracker? = null
    private val oneUiEaseInterpolator = PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)
    private var numberRowProgress: Float = if (showNumberRow) 1f else 0f
    private var measuredRowUnits: Float = if (showNumberRow) 5f else 4f
    private var numberRowAnimator: ValueAnimator? = null
    private var numberRowKeyIds = mutableSetOf<String>()
    private var cachedRingerMode: Int = AudioManager.RINGER_MODE_NORMAL
    private var lastRingerCheckMs: Long = 0L
    private var cachedAudioMode: Int = AudioManager.MODE_NORMAL
    private var lastAudioModeCheckMs: Long = 0L
    private var cachedDndActive: Boolean = false
    private var lastDndCheckMs: Long = 0L
    private var isGameHostApp: Boolean = false

    private val repeatHandler = Handler(Looper.getMainLooper())
    private val repeatBackspaceRunnable = object : Runnable {
        override fun run() {
            val hasBackspace = pointerStates.values.any { !it.cancelled && it.keyRect.key.role == KeyRole.BACKSPACE }
            if (hasBackspace) {
                dispatchBackspace()
                repeatHandler.postDelayed(this, 60L)
            }
        }
    }
    private val longPressThemeRunnable = Runnable {
        val current = pointerStates[longPressTargetPointerId]
        if (current != null && !current.cancelled && !current.committed && current.keyRect.key.role == KeyRole.SYMBOLS_TOGGLE) {
            current.longPressHandled = true
            performKeyVibration(kind = 2)
            showThemePickerPopup(current.keyRect)
            invalidate()
        }
    }
    private val longPressPunctRunnable = Runnable {
        val current = pointerStates[punctLongPressTargetId]
        if (current != null &&
            !current.cancelled &&
            !current.committed &&
            current.keyRect.key.role == KeyRole.SPACE_RIGHT_PUNCT &&
            current.dragState == DragState.TAP &&
            !isEnglishEffective() &&
            current.keyRect.key.top == "។"
        ) {
            current.longPressHandled = true
            performKeyVibration(kind = 2)
            showPreview(current.keyRect, "ៈ", isAccent = true)
            dispatchTypedText("ៈ")
            invalidate()
        }
    }
    private val longPressSpaceCursorRunnable = Runnable {
        val current = pointerStates[spaceLongPressTargetId]
        if (current != null &&
            !current.cancelled &&
            !current.committed &&
            current.keyRect.key.role == KeyRole.SPACE_CENTER
        ) {
            current.longPressHandled = true
            lastSpaceTapTimeMs = 0L
            spaceCursorMode = true
            spaceCursorPointerId = current.pointerId
            spaceCursorLastX = current.lastX
            spaceCursorAccDx = 0f
            performKeyVibration(kind = 2)
            invalidate()
        }
    }

    private var previewPopup: PopupWindow? = null
    private var previewTextView: TextView? = null
    private var lastPreviewLabel: String = ""
    private var lastPreviewAccent: Boolean = false
    private val previewBgCache = HashMap<String, GradientDrawable>()
    private val idleDismissPreviewRunnable = Runnable {
        holdPreviewUntilMs = 0L
        previewPopup?.dismiss()
    }
    private var spaceSavedBadgeText: String? = null
    private var spaceSavedBadgeUntilMs: Long = 0L
    private val clearSavedBadgeRunnable = Runnable {
        spaceSavedBadgeText = null
        spaceSavedBadgeUntilMs = 0L
        invalidate()
    }
    private var pressAnimProgress = 0f
    private var pressAnimator: ValueAnimator? = null
    private var lastReleasedKey: KeyRect? = null
    private var releaseAnimProgress = 0f
    private var releaseAnimator: ValueAnimator? = null
    private var themePopup: PopupWindow? = null
    private var settingsPanelOverlay: FrameLayout? = null
    private var settingsPanelRootView: LinearLayout? = null
    private var settingsPanelSwitchAction: ((tabId: String?, editMode: Boolean) -> Unit)? = null
    private var isSettingsPanelShowing: Boolean = false
    private var reopenToolbarAfterAddWord = false

    private var isDarkSurfaceTheme: Boolean = false
    private var accentPrimaryColor: Int = Color.parseColor("#1A73E8")
    private var flickAccentTextColor: Int = Color.parseColor("#1D4ED8")
    private var customBgBitmap: Bitmap? = null
    private var customBgAnimatedDrawable: AnimatedImageDrawable? = null
    private var customBgLoadedAt: Long = -1L
    private var customBgKeyAlpha: Float = 0.28f
    private var customBgZoom: Float = 1f
    private var customBgPanX: Float = 0f
    private var customBgPanY: Float = 0f
    private var customTopTextEnabled: Boolean = false
    private var customTopTextColor: Int = Color.WHITE
    private var customBottomTextEnabled: Boolean = false
    private var customBottomTextColor: Int = Color.parseColor("#CBD5E1")
    private var isEnglishAppLang: Boolean = false
    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null ||
            key.startsWith("custom_top_text_") ||
            key.startsWith("custom_bottom_text_") ||
            key == "keyboard_theme" ||
            key == "custom_bg_key_alpha" ||
            key == "custom_bg_updated_at" ||
            key == "app_language" ||
            key == "settings_tab_order_v3"
        ) {
            post {
                val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                val nextTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
                loadAppLanguagePref()
                loadTextColorPrefs(nextTheme)
                setTheme(nextTheme)
                rebuildSuggestionRects()
                reloadCustomBackgroundIfNeeded()
                invalidate()
            }
        }
    }
    private val customBgMatrix = Matrix()
    private val customBgBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val customFallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val customScrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(52, 0, 0, 0)
    }
    private val customKeyBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = Color.argb(64, 255, 255, 255)
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val keyShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
    private val keyPressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
    private val keyFlickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DBEAFE") }
    private val actionKeyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F3F4F6") }
    private val enterKeyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1A73E8") }
    private val toolbarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val scrollThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8") }
    private val emptyHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 13f * density
        textAlign = Paint.Align.CENTER
    }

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
        textSize = 15f * this@FlickKeyboardView.density
        textAlign = Paint.Align.CENTER
    }
    private val sugTextPaint = TextPaint(suggestionPaint).apply {
        color = Color.BLACK
        textSize = 15f * this@FlickKeyboardView.density
        textAlign = Paint.Align.CENTER
    }
    private val sugDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        strokeWidth = 1f * density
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
    private val shiftArrowPath = Path()
    private val gearPath = Path()
    private val enterIconPath = Path()
    private val quickTabTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
    }
    private val addWordTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
    }
    private val addWordStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val oneUiPillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val quickIconPath = Path()
    private val quickIconRect = RectF()
    private val quickIconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val quickIconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private fun dispatchTypedText(text: String) {
        if (isAddSavedWordMode) {
            addSavedWordDraft.append(text)
            invalidate()
        } else {
            listener?.onCommitText(text)
        }
    }

    private fun dispatchBackspace() {
        if (isAddSavedWordMode) {
            val len = addSavedWordDraft.length
            if (len > 0) {
                val removeCount = if (len >= 2 && Character.isLowSurrogate(addSavedWordDraft[len - 1])) 2 else 1
                addSavedWordDraft.delete(len - removeCount, len)
                invalidate()
            }
        } else {
            listener?.onBackspace()
        }
    }

    private fun animateSettingsBar(open: Boolean, immediate: Boolean = false) {
        val target = if (open) 1f else 0f
        settingsBarAnimator?.cancel()
        settingsBarAnimator = null
        rebuildSuggestionRects()
        if (immediate || abs(settingsBarAnimProgress - target) < 0.005f) {
            settingsBarAnimProgress = target
            invalidate()
            return
        }
        settingsBarAnimator = ValueAnimator.ofFloat(settingsBarAnimProgress, target).apply {
            duration = 215L
            interpolator = oneUiEaseInterpolator
            addUpdateListener { anim ->
                settingsBarAnimProgress = (anim.animatedValue as Float).coerceIn(0f, 1f)
                invalidate()
            }
            start()
        }
    }

    private fun dismissSettingsPanel(animate: Boolean) {
        isSettingsPanelShowing = false
        settingsPanelSwitchAction = null
        val overlay = settingsPanelOverlay
        val card = settingsPanelRootView
        settingsPanelOverlay = null
        settingsPanelRootView = null
        if (overlay != null) {
            overlay.isClickable = false
            overlay.setOnClickListener(null)
            overlay.animate().cancel()
            card?.animate()?.cancel()
            if (animate) {
                card?.animate()
                    ?.scaleX(0.96f)
                    ?.scaleY(0.96f)
                    ?.translationY(-5f * density)
                    ?.setDuration(150L)
                    ?.setInterpolator(oneUiEaseInterpolator)
                    ?.start()
                overlay.animate()
                    .alpha(0f)
                    .setDuration(150L)
                    .setInterpolator(oneUiEaseInterpolator)
                    .withEndAction {
                        (overlay.parent as? ViewGroup)?.removeView(overlay)
                    }
                    .start()
            } else {
                (overlay.parent as? ViewGroup)?.removeView(overlay)
            }
        }
        invalidate()
    }

    private fun closeSettingsToolbarAndPopup() {
        isSettingsToolbarOpen = false
        activeSettingsTabId = null
        isSettingsEditMode = false
        dismissSettingsPanel(animate = true)
        animateSettingsBar(false)
    }

    private fun beginAddSavedWordMode() {
        reopenToolbarAfterAddWord = isSettingsToolbarOpen
        isSettingsToolbarOpen = false
        activeSettingsTabId = null
        isSettingsEditMode = false
        settingsBarAnimator?.cancel()
        settingsBarAnimProgress = 0f
        dismissSettingsPanel(animate = false)
        isAddSavedWordMode = true
        addSavedWordDraft.clear()
        addWordActionTouch = 0
        if (mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) {
            mode = previousLang
            requestLayout()
            buildLayoutRects()
        } else {
            rebuildSuggestionRects()
        }
        invalidate()
    }

    private fun confirmAddSavedWord() {
        val raw = addSavedWordDraft.toString().trim()
        val saved = if (raw.isNotEmpty()) listener?.onSaveCustomWord(raw) else null
        isAddSavedWordMode = false
        addSavedWordDraft.clear()
        addWordActionTouch = 0
        if (saved != null) {
            performKeyVibration(kind = 1)
        }
        val keepToolbar = reopenToolbarAfterAddWord
        reopenToolbarAfterAddWord = false
        isSettingsToolbarOpen = keepToolbar
        isSettingsEditMode = false
        activeSettingsTabId = "saved"
        if (keepToolbar) {
            animateSettingsBar(true, immediate = true)
        } else {
            rebuildSuggestionRects()
            invalidate()
        }
        showSettingsPopup("saved", editMode = false, openToolbar = keepToolbar)
    }

    private fun cancelAddSavedWord() {
        isAddSavedWordMode = false
        addSavedWordDraft.clear()
        addWordActionTouch = 0
        val keepToolbar = reopenToolbarAfterAddWord
        reopenToolbarAfterAddWord = false
        isSettingsToolbarOpen = keepToolbar
        isSettingsEditMode = false
        activeSettingsTabId = "saved"
        if (keepToolbar) {
            animateSettingsBar(true, immediate = true)
        } else {
            rebuildSuggestionRects()
            invalidate()
        }
        showSettingsPopup("saved", editMode = false, openToolbar = keepToolbar)
    }

    private fun getOrderedSettingsTabs(): List<String> {
        val defaultTabIds = listOf("clipboard", "saved", "sound", "size", "mode")
        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        return prefs.getString("settings_tab_order_v3", null)
            ?.split(",")
            ?.filter { it in defaultTabIds }
            ?.toMutableList()
            ?.takeIf { it.size == defaultTabIds.size }
            ?: defaultTabIds
    }

    private fun settingsTabLabel(id: String): String = when (id) {
        "clipboard" -> if (isEnglishAppLang) "Clip" else "ក្តារតម្បៀត"
        "saved" -> if (isEnglishAppLang) "Saved" else "រក្សាទុក"
        "sound" -> if (isEnglishAppLang) "Sound" else "សំឡេង"
        "size" -> if (isEnglishAppLang) "Size" else "ទំហំ"
        else -> if (isEnglishAppLang) "Mode" else "ទម្រង់"
    }

    private fun drawOneUiVectorIconOnCanvas(
        canvas: Canvas,
        iconType: String,
        left: Float,
        top: Float,
        size: Float,
        tintColor: Int,
        strokePaint: Paint,
        fillPaint: Paint,
        path: Path,
        rect: RectF
    ) {
        if (size <= 1f) return
        val s = size / 24f
        strokePaint.color = tintColor
        fillPaint.color = tintColor
        strokePaint.strokeWidth = (1.85f * s).coerceAtLeast(1.25f * density)

        fun px(x: Float) = left + x * s
        fun py(y: Float) = top + y * s

        when (iconType) {
            "clipboard" -> {
                rect.set(px(5f), py(5.5f), px(19f), py(20.5f))
                canvas.drawRoundRect(rect, 2.5f * s, 2.5f * s, strokePaint)
                rect.set(px(8.5f), py(3.2f), px(15.5f), py(6.8f))
                canvas.drawRoundRect(rect, 1.5f * s, 1.5f * s, strokePaint)
                canvas.drawLine(px(8.5f), py(11f), px(15.5f), py(11f), strokePaint)
                canvas.drawLine(px(8.5f), py(15f), px(13.5f), py(15f), strokePaint)
            }
            "saved" -> {
                path.reset()
                path.moveTo(px(6f), py(5.5f))
                path.quadTo(px(6f), py(3.8f), px(7.8f), py(3.8f))
                path.lineTo(px(16.2f), py(3.8f))
                path.quadTo(px(18f), py(3.8f), px(18f), py(5.5f))
                path.lineTo(px(18f), py(20f))
                path.lineTo(px(12f), py(15.8f))
                path.lineTo(px(6f), py(20f))
                path.close()
                canvas.drawPath(path, strokePaint)
            }
            "sound" -> {
                path.reset()
                path.moveTo(px(4.5f), py(9.5f))
                path.lineTo(px(8.2f), py(9.5f))
                path.lineTo(px(12.8f), py(5.5f))
                path.lineTo(px(12.8f), py(18.5f))
                path.lineTo(px(8.2f), py(14.5f))
                path.lineTo(px(4.5f), py(14.5f))
                path.close()
                canvas.drawPath(path, strokePaint)
                rect.set(px(13.2f), py(8.5f), px(17.4f), py(15.5f))
                canvas.drawArc(rect, -48f, 96f, false, strokePaint)
                rect.set(px(14.2f), py(5.8f), px(20.6f), py(18.2f))
                canvas.drawArc(rect, -52f, 104f, false, strokePaint)
            }
            "size" -> {
                rect.set(px(3.5f), py(4.5f), px(20.5f), py(19.5f))
                canvas.drawRoundRect(rect, 2.8f * s, 2.8f * s, strokePaint)
                path.reset()
                path.moveTo(px(13.5f), py(8f))
                path.lineTo(px(17f), py(8f))
                path.lineTo(px(17f), py(11.5f))
                path.moveTo(px(17f), py(8f))
                path.lineTo(px(13f), py(12f))
                path.moveTo(px(10.5f), py(16f))
                path.lineTo(px(7f), py(16f))
                path.lineTo(px(7f), py(12.5f))
                path.moveTo(px(7f), py(16f))
                path.lineTo(px(11f), py(12f))
                canvas.drawPath(path, strokePaint)
            }
            "mode", "standard_kb" -> {
                rect.set(px(3f), py(5.5f), px(21f), py(18.5f))
                canvas.drawRoundRect(rect, 3.2f * s, 3.2f * s, strokePaint)
                canvas.drawCircle(px(7f), py(9.5f), 1.0f * s, fillPaint)
                canvas.drawCircle(px(10.3f), py(9.5f), 1.0f * s, fillPaint)
                canvas.drawCircle(px(13.7f), py(9.5f), 1.0f * s, fillPaint)
                canvas.drawCircle(px(17f), py(9.5f), 1.0f * s, fillPaint)
                canvas.drawLine(px(7.5f), py(14.8f), px(16.5f), py(14.8f), strokePaint)
            }
            "gesture_kb" -> {
                rect.set(px(3f), py(5.5f), px(21f), py(18.5f))
                canvas.drawRoundRect(rect, 3.2f * s, 3.2f * s, strokePaint)
                path.reset()
                path.moveTo(px(7f), py(14.5f))
                path.quadTo(px(11f), py(8.5f), px(14.5f), py(12.5f))
                path.quadTo(px(16f), py(14.5f), px(17.5f), py(9.5f))
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(px(17.5f), py(9.5f), 1.3f * s, fillPaint)
            }
            "floating_kb" -> {
                rect.set(px(3f), py(3.8f), px(21f), py(20.2f))
                canvas.drawRoundRect(rect, 3.2f * s, 3.2f * s, strokePaint)
                rect.set(px(6.5f), py(8.5f), px(17.5f), py(15.5f))
                canvas.drawRoundRect(rect, 2f * s, 2f * s, strokePaint)
                canvas.drawLine(px(9.5f), py(17.8f), px(14.5f), py(17.8f), strokePaint)
            }
            "edit" -> {
                path.reset()
                path.moveTo(px(15.2f), py(4.5f))
                path.lineTo(px(19.5f), py(8.8f))
                path.lineTo(px(9f), py(19.3f))
                path.lineTo(px(4.5f), py(19.5f))
                path.lineTo(px(4.7f), py(15f))
                path.close()
                canvas.drawPath(path, strokePaint)
            }
            "vibration" -> {
                rect.set(px(7.5f), py(4.2f), px(16.5f), py(19.8f))
                canvas.drawRoundRect(rect, 2.4f * s, 2.4f * s, strokePaint)
                path.reset()
                path.moveTo(px(4.5f), py(8f))
                path.lineTo(px(3f), py(10f))
                path.lineTo(px(4.5f), py(12f))
                path.lineTo(px(3f), py(14f))
                path.lineTo(px(4.5f), py(16f))
                path.moveTo(px(19.5f), py(8f))
                path.lineTo(px(21f), py(10f))
                path.lineTo(px(19.5f), py(12f))
                path.lineTo(px(21f), py(14f))
                path.lineTo(px(19.5f), py(16f))
                canvas.drawPath(path, strokePaint)
            }
            "reset" -> {
                rect.set(px(4.5f), py(4.5f), px(19.5f), py(19.5f))
                canvas.drawArc(rect, -45f, 275f, false, strokePaint)
                path.reset()
                path.moveTo(px(5.2f), py(5.5f))
                path.lineTo(px(4.8f), py(9.8f))
                path.lineTo(px(9.1f), py(9.4f))
                canvas.drawPath(path, strokePaint)
            }
            "check" -> {
                path.reset()
                path.moveTo(px(5f), py(12.5f))
                path.lineTo(px(9.8f), py(17.2f))
                path.lineTo(px(19f), py(7f))
                canvas.drawPath(path, strokePaint)
            }
            "delete_circle" -> {
                canvas.drawCircle(px(12f), py(12f), 9.4f * s, fillPaint)
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = (2.35f * s).coerceAtLeast(1.6f * density)
                canvas.drawLine(px(7.6f), py(12f), px(16.4f), py(12f), strokePaint)
            }
            "add" -> {
                strokePaint.strokeWidth = (2.2f * s).coerceAtLeast(1.5f * density)
                canvas.drawLine(px(6f), py(12f), px(18f), py(12f), strokePaint)
                canvas.drawLine(px(12f), py(6f), px(12f), py(18f), strokePaint)
            }
            "close" -> {
                strokePaint.strokeWidth = (2.1f * s).coerceAtLeast(1.4f * density)
                canvas.drawLine(px(7f), py(7f), px(17f), py(17f), strokePaint)
                canvas.drawLine(px(17f), py(7f), px(7f), py(17f), strokePaint)
            }
        }
    }

    private fun isEnglishEffective(): Boolean =
        mode == KeyboardMode.ENGLISH ||
            ((mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) && previousLang == KeyboardMode.ENGLISH)

    private fun hasCustomBackgroundFile(): Boolean =
        File(context.filesDir, "custom_kb_bg.gif").exists() ||
            File(context.filesDir, "custom_kb_bg.jpg").exists()

    private fun launchCustomBgPicker() {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("pick_custom_bg", true)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    private fun launchCustomBgCropper() {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("open_crop_bg", true)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    private fun launchCustomTextColorPicker() {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("open_color_picker", true)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    fun isEnglishActive(): Boolean = isEnglishEffective()

    fun pauseCustomBgAnimation() {
        customBgAnimatedDrawable?.let {
            if (it.isRunning) it.stop()
        }
    }

    fun resumeCustomBgAnimation() {
        if (currentTheme != KeyboardTheme.CUSTOM || visibility != View.VISIBLE) return
        if (customBgLoadedAt == -1L && hasCustomBackgroundFile()) {
            reloadCustomBackgroundIfNeeded()
            return
        }
        customBgAnimatedDrawable?.let {
            it.callback = this
            it.setVisible(true, true)
            if (!it.isRunning) it.start()
        }
    }

    fun enterIdleSleep() {
        repeatHandler.removeCallbacksAndMessages(null)
        pressAnimator?.cancel()
        releaseAnimator?.cancel()
        numberRowAnimator?.cancel()
        settingsBarAnimator?.cancel()
        settingsBarAnimProgress = 0f
        sugScroller.abortAnimation()
        emojiScroller.abortAnimation()
        clearAllPointers()
        forceDismissPreview()
        themePopup?.dismiss()
        dismissSettingsPanel(animate = false)
        isSettingsToolbarOpen = false
        activeSettingsTabId = null
        isSettingsEditMode = false
        previewBgCache.clear()
        supportedEmojiCache.clear()
        if (customBgBitmap != null || customBgAnimatedDrawable != null) {
            customBgBitmap = null
            customBgAnimatedDrawable?.stop()
            customBgAnimatedDrawable?.callback = null
            customBgAnimatedDrawable = null
            customBgLoadedAt = -1L
        }
    }

    override fun verifyDrawable(who: Drawable): Boolean {
        return super.verifyDrawable(who) || who == customBgAnimatedDrawable
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(prefChangeListener)
        loadAppLanguagePref()
        loadTextColorPrefs(currentTheme)
        setTheme(currentTheme)
        if (currentTheme == KeyboardTheme.CUSTOM && visibility == View.VISIBLE) {
            resumeCustomBgAnimation()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != View.VISIBLE) {
            pauseCustomBgAnimation()
        } else if (currentTheme == KeyboardTheme.CUSTOM) {
            resumeCustomBgAnimation()
        }
    }

    fun setCustomKeyOpacity(alphaRatio: Float) {
        customBgKeyAlpha = alphaRatio.coerceIn(0.08f, 0.68f)
        if (currentTheme == KeyboardTheme.CUSTOM) {
            setTheme(KeyboardTheme.CUSTOM)
        } else {
            invalidate()
        }
    }

    fun setAppLanguageEnglish(isEn: Boolean) {
        if (isEnglishAppLang != isEn) {
            isEnglishAppLang = isEn
            invalidate()
        }
    }

    private fun loadAppLanguagePref(): Boolean {
        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val isEn = ThemeColorPrefs.isEnglishAppLang(prefs)
        val changed = isEn != isEnglishAppLang
        isEnglishAppLang = isEn
        return changed
    }

    private fun loadTextColorPrefs(theme: KeyboardTheme = currentTheme): Boolean {
        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val (topEn, topCol) = ThemeColorPrefs.readTopColor(prefs, theme)
        val (botEn, botCol) = ThemeColorPrefs.readBottomColor(prefs, theme)
        val changed = topEn != customTopTextEnabled ||
            topCol != customTopTextColor ||
            botEn != customBottomTextEnabled ||
            botCol != customBottomTextColor
        customTopTextEnabled = topEn
        customTopTextColor = topCol
        customBottomTextEnabled = botEn
        customBottomTextColor = botCol
        return changed
    }

    fun reloadCustomBackgroundIfNeeded(force: Boolean = false) {
        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val savedAlpha = prefs.getFloat("custom_bg_key_alpha", 0.28f).coerceIn(0.08f, 0.68f)
        val alphaChanged = abs(savedAlpha - customBgKeyAlpha) > 0.005f
        customBgKeyAlpha = savedAlpha

        val langChanged = loadAppLanguagePref()
        val textColorChanged = loadTextColorPrefs(currentTheme)

        val nextZoom = prefs.getFloat("custom_bg_zoom", 1f).coerceIn(1f, 3.5f)
        val nextPanX = prefs.getFloat("custom_bg_pan_x", 0f).coerceIn(-1f, 1f)
        val nextPanY = prefs.getFloat("custom_bg_pan_y", 0f).coerceIn(-1f, 1f)
        val transformChanged = abs(nextZoom - customBgZoom) > 0.002f ||
            abs(nextPanX - customBgPanX) > 0.002f ||
            abs(nextPanY - customBgPanY) > 0.002f
        customBgZoom = nextZoom
        customBgPanX = nextPanX
        customBgPanY = nextPanY

        if (langChanged || textColorChanged || (alphaChanged && currentTheme == KeyboardTheme.CUSTOM)) {
            setTheme(currentTheme)
        }

        val updatedAt = prefs.getLong("custom_bg_updated_at", 0L)
        val gifFile = File(context.filesDir, "custom_kb_bg.gif")
        val jpgFile = File(context.filesDir, "custom_kb_bg.jpg")
        val hasGif = gifFile.exists()
        val hasJpg = jpgFile.exists()

        if (!hasGif && !hasJpg) {
            if (customBgBitmap != null || customBgAnimatedDrawable != null) {
                customBgBitmap = null
                customBgAnimatedDrawable?.stop()
                customBgAnimatedDrawable?.callback = null
                customBgAnimatedDrawable = null
            }
            customBgLoadedAt = updatedAt
            invalidate()
            return
        }

        val needsReload = force ||
            updatedAt != customBgLoadedAt ||
            (hasGif && customBgAnimatedDrawable == null && customBgBitmap == null) ||
            (!hasGif && hasJpg && customBgBitmap == null)

        if (needsReload) {
            try {
                if (hasGif) {
                    customBgAnimatedDrawable?.stop()
                    customBgAnimatedDrawable?.callback = null
                    customBgAnimatedDrawable = null
                    customBgBitmap = null
                    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(gifFile))
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        drawable.callback = this
                        drawable.setVisible(true, true)
                        drawable.start()
                        customBgAnimatedDrawable = drawable
                    } else {
                        customBgBitmap = BitmapFactory.decodeFile(gifFile.absolutePath)
                    }
                    customBgLoadedAt = updatedAt
                    invalidate()
                    return
                }
                if (hasJpg) {
                    customBgAnimatedDrawable?.stop()
                    customBgAnimatedDrawable?.callback = null
                    customBgAnimatedDrawable = null
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(jpgFile.absolutePath, boundsOpts)
                    var sample = 1
                    val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                    while (maxDim / sample > 1024) {
                        sample *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val decoded = BitmapFactory.decodeFile(jpgFile.absolutePath, decodeOpts)
                    if (decoded != null) {
                        customBgBitmap = decoded
                        customBgLoadedAt = updatedAt
                        invalidate()
                        return
                    }
                }
            } catch (_: Throwable) {
            }
        }
        if (transformChanged) {
            invalidate()
        }
    }

    fun setTheme(theme: KeyboardTheme) {
        currentTheme = theme
        loadTextColorPrefs(theme)
        invalidatePreviewBgCache()
        if (theme != KeyboardTheme.CUSTOM) {
            topCharPaint.clearShadowLayer()
            bottomCharPaint.clearShadowLayer()
            enterTextPaint.clearShadowLayer()
            suggestionPaint.clearShadowLayer()
            sugTextPaint.clearShadowLayer()
            emptyHintPaint.clearShadowLayer()
        }
        when (theme) {
            KeyboardTheme.ONEUI_WHITE -> {
                isDarkSurfaceTheme = false
                bgPaint.color = Color.parseColor("#E4ECF7")
                keyPaint.color = Color.WHITE
                keyShadowPaint.color = Color.parseColor("#C2D2EB")
                keyPressedPaint.color = Color.parseColor("#DCEAFE")
                keyFlickPaint.color = Color.parseColor("#C7DDFC")
                actionKeyPaint.color = Color.parseColor("#CDD9EC")
                enterKeyPaint.color = Color.parseColor("#1A73E8")
                toolbarPaint.color = Color.parseColor("#EFF4FB")
                accentPrimaryColor = Color.parseColor("#1A73E8")
                flickAccentTextColor = Color.parseColor("#1D4ED8")
                topCharPaint.color = Color.parseColor("#0F172A")
                bottomCharPaint.color = Color.parseColor("#3B82F6")
                suggestionPaint.color = Color.parseColor("#1E293B")
                sugTextPaint.color = suggestionPaint.color
                sugDividerPaint.color = Color.parseColor("#CBD5E1")
                scrollThumbPaint.color = Color.parseColor("#60A5FA")
                emptyHintPaint.color = Color.parseColor("#64748B")
            }
            KeyboardTheme.ONEUI_DARK -> {
                isDarkSurfaceTheme = true
                bgPaint.color = Color.parseColor("#17191E")
                keyPaint.color = Color.parseColor("#2C303A")
                keyShadowPaint.color = Color.parseColor("#0B0D11")
                keyPressedPaint.color = Color.parseColor("#243B61")
                keyFlickPaint.color = Color.parseColor("#1D4ED8")
                actionKeyPaint.color = Color.parseColor("#22262F")
                enterKeyPaint.color = Color.parseColor("#2563EB")
                toolbarPaint.color = Color.parseColor("#1E2128")
                accentPrimaryColor = Color.parseColor("#2563EB")
                flickAccentTextColor = Color.WHITE
                topCharPaint.color = Color.WHITE
                bottomCharPaint.color = Color.parseColor("#CBD5E1")
                suggestionPaint.color = Color.WHITE
                sugTextPaint.color = Color.WHITE
                sugDividerPaint.color = Color.parseColor("#334155")
                scrollThumbPaint.color = Color.parseColor("#64748B")
                emptyHintPaint.color = Color.parseColor("#94A3B8")
            }
            KeyboardTheme.DEEP_DARK -> {
                isDarkSurfaceTheme = true
                bgPaint.color = Color.parseColor("#000000")
                keyPaint.color = Color.parseColor("#1C1E24")
                keyShadowPaint.color = Color.parseColor("#000000")
                keyPressedPaint.color = Color.parseColor("#2D323E")
                keyFlickPaint.color = Color.parseColor("#1D4ED8")
                actionKeyPaint.color = Color.parseColor("#121418")
                enterKeyPaint.color = Color.parseColor("#2563EB")
                toolbarPaint.color = Color.parseColor("#090A0D")
                accentPrimaryColor = Color.parseColor("#2563EB")
                flickAccentTextColor = Color.parseColor("#93C5FD")
                topCharPaint.color = Color.parseColor("#F1F5F9")
                bottomCharPaint.color = Color.parseColor("#94A3B8")
                suggestionPaint.color = Color.parseColor("#F1F5F9")
                sugTextPaint.color = Color.parseColor("#F1F5F9")
                sugDividerPaint.color = Color.parseColor("#1E293B")
                scrollThumbPaint.color = Color.parseColor("#475569")
                emptyHintPaint.color = Color.parseColor("#64748B")
            }
            KeyboardTheme.CUSTOM -> {
                isDarkSurfaceTheme = true
                val ka = (customBgKeyAlpha.coerceIn(0.08f, 0.68f) * 255f).toInt().coerceIn(20, 175)
                val actA = (ka * 1.18f).toInt().coerceIn(28, 195)
                val barA = (ka * 0.72f).toInt().coerceIn(18, 140)
                bgPaint.color = Color.parseColor("#0B1020")
                keyPaint.color = Color.argb(ka, 15, 23, 42)
                keyShadowPaint.color = Color.TRANSPARENT
                keyPressedPaint.color = Color.argb((ka + 65).coerceAtMost(215), 99, 102, 241)
                keyFlickPaint.color = Color.argb((ka + 85).coerceAtMost(230), 79, 70, 229)
                actionKeyPaint.color = Color.argb(actA, 15, 23, 42)
                enterKeyPaint.color = Color.argb(215, 79, 70, 229)
                toolbarPaint.color = Color.argb(barA, 10, 15, 28)
                accentPrimaryColor = Color.parseColor("#6366F1")
                flickAccentTextColor = Color.parseColor("#C7D2FE")
                val tc = Color.WHITE
                val subTc = Color.argb(200, 255, 255, 255)
                topCharPaint.color = tc
                bottomCharPaint.color = subTc
                suggestionPaint.color = tc
                sugTextPaint.color = tc
                sugDividerPaint.color = Color.argb(72, 255, 255, 255)
                scrollThumbPaint.color = Color.argb(150, 255, 255, 255)
                emptyHintPaint.color = subTc
                reloadCustomBackgroundIfNeeded()
            }
        }
        applyCustomTextColorOverrides(theme)
        invalidate()
    }

    private fun applyCustomTextColorOverrides(theme: KeyboardTheme) {
        if (customTopTextEnabled) {
            val tc = customTopTextColor
            topCharPaint.color = tc
            suggestionPaint.color = tc
            sugTextPaint.color = tc
            if (theme != KeyboardTheme.CUSTOM && !customBottomTextEnabled) {
                emptyHintPaint.color = tc
            }
        }
        if (customBottomTextEnabled) {
            val bc = customBottomTextColor
            bottomCharPaint.color = bc
            emptyHintPaint.color = bc
        }
        if (theme == KeyboardTheme.CUSTOM) {
            val topForLum = topCharPaint.color
            val lumTop = (0.299f * Color.red(topForLum) + 0.587f * Color.green(topForLum) + 0.114f * Color.blue(topForLum)) / 255f
            val shTop = if (lumTop >= 0.52f) Color.argb(175, 0, 0, 0) else Color.argb(175, 255, 255, 255)
            val botForLum = bottomCharPaint.color
            val lumBot = (0.299f * Color.red(botForLum) + 0.587f * Color.green(botForLum) + 0.114f * Color.blue(botForLum)) / 255f
            val shBot = if (lumBot >= 0.52f) Color.argb(175, 0, 0, 0) else Color.argb(175, 255, 255, 255)
            topCharPaint.setShadowLayer(2.5f * density, 0f, 1f * density, shTop)
            bottomCharPaint.setShadowLayer(2f * density, 0f, 1f * density, shBot)
            enterTextPaint.setShadowLayer(2.5f * density, 0f, 1f * density, Color.argb(165, 0, 0, 0))
            suggestionPaint.setShadowLayer(2.5f * density, 0f, 1f * density, shTop)
            sugTextPaint.setShadowLayer(2.5f * density, 0f, 1f * density, shTop)
            emptyHintPaint.setShadowLayer(2f * density, 0f, 1f * density, shBot)
        }
    }

    private fun updateScaledTextSizes() {
        val effScale = if (isFloatingMode) {
            keyTextScale * (0.80f + 0.20f * floatingWidthRatio)
        } else {
            keyTextScale
        }
        topCharPaint.textSize = 16.5f * density * effScale
        bottomCharPaint.textSize = 11f * density * effScale
        enterTextPaint.textSize = 15.5f * density * effScale
        suggestionPaint.textSize = if (isFloatingMode) {
            14f * density * (0.86f + 0.14f * floatingWidthRatio)
        } else {
            15f * density
        }
        emojiTextPaint.textSize = if (isFloatingMode) {
            20f * density * (0.85f + 0.15f * floatingWidthRatio)
        } else {
            22f * density
        }
    }

    fun setKeyboardStyleMode(style: KeyboardStyleMode) {
        val floating = style == KeyboardStyleMode.FLOATING
        val styleChanged = keyboardStyleMode != style
        val floatingChanged = isFloatingMode != floating
        if (styleChanged || floatingChanged) {
            keyboardStyleMode = style
            isFloatingMode = floating
            standardShift = ShiftState.OFF
            standardSymPage = 1
            suggestionBarHeightPx = if (floating) 35f * density else 40f * density
            keyGapPx = if (floating) 3.2f * density else 4.5f * density
            updateScaledTextSizes()
            requestLayout()
            buildLayoutRects()
            invalidate()
        }
    }

    fun setFloatingMode(floating: Boolean) {
        val target = if (floating) {
            KeyboardStyleMode.FLOATING
        } else if (keyboardStyleMode == KeyboardStyleMode.FLOATING) {
            KeyboardStyleMode.GESTURE
        } else {
            keyboardStyleMode
        }
        setKeyboardStyleMode(target)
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
        invalidatePreviewBgCache()
        invalidate()
    }

    fun setKeyTextScale(scale: Float) {
        keyTextScale = scale.coerceIn(0.78f, 1.32f)
        updateScaledTextSizes()
        invalidate()
    }

    fun setEnglishAutoSpellEnabled(enabled: Boolean) {
        englishAutoSpell = true
    }

    fun setNumberRowVisible(visible: Boolean, animate: Boolean = false) {
        val targetProgress = if (visible) 1f else 0f
        val targetRows = if (visible) 5f else 4f
        if (!animate) {
            numberRowAnimator?.cancel()
            val changed = showNumberRow != visible ||
                abs(numberRowProgress - targetProgress) > 0.001f ||
                abs(measuredRowUnits - targetRows) > 0.001f
            showNumberRow = visible
            numberRowProgress = targetProgress
            measuredRowUnits = targetRows
            if (changed) {
                requestLayout()
                buildLayoutRects()
                invalidate()
            }
            return
        }
        if (showNumberRow != visible ||
            abs(numberRowProgress - targetProgress) > 0.001f ||
            abs(measuredRowUnits - targetRows) > 0.001f
        ) {
            showNumberRow = visible
            animateNumberRowTo(visible)
        }
    }

    private fun animateNumberRowTo(visible: Boolean) {
        val targetProgress = if (visible) 1f else 0f
        val targetRows = if (visible) 5f else 4f
        val startProgress = numberRowProgress
        val startRows = measuredRowUnits
        numberRowAnimator?.cancel()
        if (abs(startProgress - targetProgress) < 0.005f && abs(startRows - targetRows) < 0.005f) {
            numberRowProgress = targetProgress
            measuredRowUnits = targetRows
            requestLayout()
            buildLayoutRects()
            invalidate()
            return
        }
        numberRowAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 240L
            interpolator = oneUiEaseInterpolator
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                numberRowProgress = startProgress + (targetProgress - startProgress) * f
                measuredRowUnits = startRows + (targetRows - startRows) * f
                requestLayout()
                buildLayoutRects()
                invalidate()
            }
            start()
        }
    }

    fun resetDoubleSpaceTimer() {
        lastSpaceTapTimeMs = 0L
    }

    fun resetToMainLayer() {
        lastSpaceTapTimeMs = 0L
        isAddSavedWordMode = false
        addSavedWordDraft.clear()
        addWordActionTouch = 0
        forceDismissPreview()
        clearAllPointers()
        themePopup?.dismiss()
        dismissSettingsPanel(animate = false)
        isSettingsToolbarOpen = false
        activeSettingsTabId = null
        isSettingsEditMode = false
        settingsBarAnimator?.cancel()
        settingsBarAnimProgress = 0f
        standardShift = ShiftState.OFF
        standardSymPage = 1
        if (mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) {
            mode = previousLang
            requestLayout()
            buildLayoutRects()
            invalidate()
        } else if (isStandardStyle) {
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
        if (enabled) {
            prepareAudioIfNeeded()
        } else {
            releaseAudioResources()
        }
    }

    fun setSoundProfile(profile: KeyboardSoundProfile) {
        soundProfile = profile
        if (soundEnabled) {
            prepareAudioIfNeeded()
        }
    }

    fun prepareAudioIfNeeded() {
        if (!soundEnabled) return
        ensureSoundPoolAsync(soundProfile)
        if (isGameHostApp || isDndActiveNow(System.currentTimeMillis())) {
            ensureGameSoundPoolAsync(soundProfile)
        }
    }

    fun setGameHostApp(isGame: Boolean) {
        isGameHostApp = isGame
        if (isGame && soundEnabled) {
            ensureGameSoundPoolAsync(soundProfile)
        }
    }

    fun setSoundVolume(volume: Float) {
        soundVolume = volume.coerceIn(0.05f, 1.0f)
    }

    fun setVibrationEnabled(enabled: Boolean) {
        vibrationEnabled = enabled
        isHapticFeedbackEnabled = enabled
    }

    fun setVibrationStrength(strength: Float) {
        vibrationStrength = strength.coerceIn(0.05f, 1.0f)
    }

    private fun performKeyVibration(kind: Int = 0, forcePreview: Boolean = false) {
        if (!forcePreview && !vibrationEnabled) return
        val strength = vibrationStrength.coerceIn(0.05f, 1.0f)
        val vib = cachedVibrator
        if (vib != null && vib.hasVibrator()) {
            try {
                val durMs = when (kind) {
                    2 -> (4L + (strength * 34f).toLong()).coerceIn(4L, 40L)
                    1 -> (2L + (strength * 14f).toLong()).coerceIn(2L, 18L)
                    else -> (2L + (strength * 24f).toLong()).coerceIn(2L, 28L)
                }
                if (vib.hasAmplitudeControl()) {
                    val amp = when (kind) {
                        2 -> (14 + (strength * 240f).toInt()).coerceIn(14, 255)
                        1 -> (10 + (strength * 210f).toInt()).coerceIn(10, 225)
                        else -> (12 + (strength * 242f).toInt()).coerceIn(12, 255)
                    }
                    vib.vibrate(VibrationEffect.createOneShot(durMs, amp))
                } else {
                    vib.vibrate(VibrationEffect.createOneShot(durMs, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                return
            } catch (_: Throwable) {
            }
        }
        val fb = when (kind) {
            2 -> HapticFeedbackConstants.LONG_PRESS
            1 -> HapticFeedbackConstants.CLOCK_TICK
            else -> HapticFeedbackConstants.KEYBOARD_TAP
        }
        performHapticFeedback(fb)
    }

    private val samsungStdPcm: DoubleArray by lazy {
        decodePcm16(
            "AAAAAAAAAAABAAEA/////wIAAQABAAYABwABAP//AQD8//7/CQALAAcAAQD6//n//f/8//b/BwASAPf/7v8EAOz/8P9HAHkAhQCUAIUAigCfAI4AcgBPADkANwDp/5r/tf+N/xL/5f7i/vv+WP96/2//n//O/xAAXQBvAPwAzAG4AZgBGwL3AUYBOwH7ALH/0f6R/lr9RvyP/ET8SPsL+5z6Qfpo+zL9Cf9xARAEJAY0B8EHswgFCXQGAAJkAMcBzgBa/QD8eP2N/k/8hfnn+pz9p/5W/2H/aAKLCecKGQZyBngKhgZI+unyjvUJ+FT3iPez9Yzy4O//6uDpBvBR92v/AAeICv4NkhE1EiASQBJSEfgMhATO/Xb8uv7aAeACBwU9C80NJwkZBeMEqAAk9RvsAefa3HDTm9KL1KvZauV48mH/rw5XIBAzsUI0TDBQlE6oR3o8xC2XHC4KU/XY2kLA566DonCaQ6KRtQzKqeQDA2sa6SysP8hOR1Q5U2RSuExmPHUn5RCp9lfbb8MEsWWiuZq5oMSt17rBzU7mwf4cFtIqMDwpSapO2kyhRng+ky+EGRwMcQSI8HDd/Ndt03bO58xdzMzShN+Q67D27P6PB+UUWxsVF4kWqxvYGs0UUBJ2EQEMvgT+/w36P/NR9J73CPIE8ET4S/v3+c78BABoBfcJ3gZxBScIfQdvBS0CYf7B/lj+zvpK+vn7B/0m/rj9W/xS/dz+Yf4F/Wz8SP+dAx0Cg/6q/6UA3v+1//n+WAACAgQAw//BAdUBWAEyAFH/YQAZAUQBWQG6AScDvwJNAfIBvALTAqYB4/6n/TD9n/tL+jH5VPnj+lH7gftv/Cv9qv4yAD0AwwBUAoYCFALcAiIDawJSAQn/+/3X/tX+aP9IAKH/RADRAJ/+Qf3l/Zz+pf5C/kb/5wDiAIoALQHXAQQBWv+D/6EAbwC6/4b/tf+P/5H/gwAOAZMBdgLsAUkBJAEUAPz/0ABkAEv/Qv6B/a782ftd/KP99/6e/zj/GwGzA4QC2gG4A6wDBAJfAPv+kf6a/TL8n/yM/Sf9X/0S/8r/Of9Y/8z/r/8r//f+iv9q//f+a/8U/wD/8/9f/zj/yACDAQwCowK6AicDZAL8AAsB1QDT/4P/mv9f/9r+rP7B/sr+6f6N/rr+EgBxAGQAYgHQAXgBZgF4AT0BqACBAMcA1wCcANP/nv8dAH//Iv/z/yAAKQBtAEAATwB2AE0A5f+E/wkAWgCq/7z/EgBt/y3/WP/u/sP++/6e/mv+r/6c/m//yACcAPkATwLlAT8BZgHjAJcAYAC8/6D/LP9f/i/+4/3O/Sj+J/6C/kf/wv9rAA0BQQGsAUwCTQKKAdUArQCBAPH/uf8JAND/HP/z/ub+vP4s/47/dv/K/1cAWgA9AI0A0gB1ABoAPgBNACsADQADAGUAnABNAGkAvACdAIYAVADt/9P/vP+e/8r/6f8GACgA/P/w/woA9/8TADMAKgBgAGUADQAbAEcACQDS/9f/yv/D//H/EAD3/+7//f/8//r/9v/4/xIAHgAKABIAKgALAO3/EwAZAOf/7v8PAAgAAwD+////FAATAAAAAAAGAAMA/P/5//L/7//6//z/9/8CAAYA//8BAAIAAAAAAA=="
        )
    }

    private val iphoneStdPcm: DoubleArray by lazy {
        decodePcm16(
            "AAD+//v/9f/w//D/9P/6////AgAEAAYAEQAdAB0AIAAgAAwAAQD4/9//0//O/8L/y//b/+D/6P/z//f/+v8SADAALgAgACgALAAmAB0AEgAIAO//4P/U/7P/qv/F/97/+f8OAA4ABwAbAD0AMAAnABIA1//+/wkAqP/X/wAAn//H//n/1f8gACkA4//1/9D/sf/e/wIASABmAIEArgBtAFYAPwAQAHYA/v/+/5wAffl66GjR67NenHCaoqXWslXFPdyT84gLACLvNFVErU5KU79S80wuQo0zMCIgD8f7iulN2R3M4sLivX69d8EvyS/UjOFo8Lj/IA4MG7MlIC1pMU4yjy8HKmYiAxlWDtoCavfA7EHjvtvZ1p7UONXJ2O3e+eZz8MX6KwUiDxIYNB8cJKEmlCYHJDQfZBgbEBQHzv2+9IXswOXO4A/ent1c3z3j5+jJ75X3vv+6B1QP4xWxGp8dZh4FHQ4amBW+DyIJIAIL+3b03u5/6mrn6eVj5o7oC+zZ8I/2j/x/AicILQ0uEfATVhVGFeoTQBFfDekIGQQH/0T6B/Z/8inw8O667q7vlfFo9Oz3qvuT/3ED3ga6CcwL7gw7DaoMSwtSCdEG8APyABn+mPuG+Qv4Nvf39lv3W/jV+ZP7SP0A/8EAJAItA/kDVgRmBDIEkQO6AuABDgFSAK7/Rv8k/yf/Yf+4/+z/EAAnACkAPwA7APf/wf++/8z/zP+8/6P/mP+a/6z/zP/1/xAAGwAnACIAFAAdADAALQApADAAJwAJAPf/8v/w//L/5f+8/5j/mv+4/7z/sf/H//f/JwBEAEgATwBfAGgAZgBWAD8ANAAiAAIA8v/s/+D/0/++/6P/lv+s/9D/5f8LADsARgA/ADsAFwDy/+n/4//X/9P/1//u/wIACwAQAAkABQASACcANgBCAD8ANgAtACIAFgACAOz/5v/V/8L/0f/r//z/EQAVABIAFAAYACYANwA5ADAAIQAEAO//3v/Z/+j/9f/5/wAABAAEAAkADAAKAAoACAAIAAcABQALAA4AAwD7//f/8v/x//H/9v/6////BwANAAgABQAEAPj/8P/2//j/+P/+/wIAAgAAAP7//v8BAAMABAAFAAQABAAEAAIA//8CAAMA/v/6//v//v8CAAIA/f/8//7//v8AAP////////////////////////7//v///wEAAgACAAEAAQAAAAAAAAD/////AAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=="
        )
    }

    private val iphoneModPcm: DoubleArray by lazy {
        decodePcm16(
            "AAD+//z/+//4//b/9P/z//P/9f/5////AwAIAA8AEQASABUAFwAcACAAHgAbABYADgAMAAEA7v/j/9n/yv/K/8j/yv/f/+X/7/8TAB8AKgBSAFAATgBvAFYAKwAtAAcA5f/1/9n/zv/n/8z/zv/y/9z/4/8JAO7/9/8UAOz/+/8iAPL/AAAkAPL/CwArAOn/AgAnAOD/7v8dACkAtQAJAboAfQCh/0n+n/1W/Fj6F/k09srwAOyR5v7e/tl/2LPWZtVE1XvUUtVd2ZbdtuDl4nvk4eia8fD89QtoHoMwvkG5UaRchWKQZUxk1l6rV5JOOkOuNt4oFhq6Ck36RupN3MjPcMXxvrq7Jbt5vXTC+smv08reXevp+E0GfBOwH6ApCzLUOFU8Uz3tPPI5bDScLTYl4hpkD08D9/bV6pjf0dWmzaHHJ8RywpjCdsUQysHPe9eI4PPpYvQi//UIkxK5G9siXyjSLFYvzi+1LvQrnifQIa4a4BKsCucBMPlN8S7qquNJ3m/az9dN1n3WUtgO29je9eOo6Y/vBfau/PkCtwieDbMRSxXFF8kYXxljGYwXjxTHEX8OLwr1BQ4C+f0k+uP2G/T+8Xrwf+9v7wLw3vBk8lj0MPZE+Kj67vwn/ycBqgIZBFIF9wWcBisH7gaMBj8GKQW3A7cCowFSAD3/Sf56/Qv9uvyY/MH87PxE/ef9W/6z/mH/IgC6AF8BEgLTApEDDgRbBJoEmARhBD8E8gNmA9wCNAJtAeUAfwDs/2T/7P5N/tz9w/2a/W/9X/0t/R39a/2h/df9f/5C/+D/tQCIAQcCgwL7Aj0DdAOfA6MDvgPeA+MD7APXA4MDPQP5ApMCPQLuAX8BKwHcAGoAFAD1/9f/tf+f/6H/vv/O/7r/o/+I/0v/EP/7/gL/Ev8X/yD/P/9o/3//iv+Y/7P/3v8bAIMA9QA2AYoBCQJYAogC2QISAyADNAMtAwkD9QKqAiICxwFdAZoAFADn/4P/AP+1/mb+8P2o/Zz9o/2s/dP9NP6l/vf+S/+h/9f/BQAtAD8AbQCzAMMAtwDQANAAqgCqAJoAWABWAH8AcQCGANAA1QC1ANcA/gAJASsBTwFYAUsBHQHyAL4ATQDn/77/Zv/y/sP+n/5b/jb+Gf73/ff98P3s/Tb+n/77/oz/JAB6ANMAPQF6AbMBAAIdAhQCEAL7AdkBqAFxAUYBDgHHAKUAjwBPACAAEgDs/8P/uP+z/7X/x//c/wAAMABIAE8ATQApAPD/zv+s/3r/S/8i//X+3P7e/vv+Kf9N/3f/u//8/zUAhQDNAAQBTgGiAegBLwJoAo4CpAKTAl8CKwLQAVsB+ACWADEA7f+0/3T/V/9K/zz/TP9m/3X/i/+k/7b/1f/9/x0ARQBtAIUAmwCrAK4AowCMAHIAVgA0ABgADQAKAA4AHAAyAEMAVgBqAHwAkwCoAL0AygDNAMoAwACyAKYAlAB5AF4AQAAcAPn/3v/D/6n/l/+O/4v/j/+b/6//xP/b//b/DQAfADAAPwBKAFYAYQBoAGgAZABbAE8AQwA2ACgAGAAIAPv/7//q/+r/6//u//T/+f/9/wEABwAKAAsACwAKAAgABgAFAAMAAQD///3//P/7//r/+f/6//z//v8AAA=="
        )
    }

    private fun decodePcm16(b64: String): DoubleArray {
        val raw = Base64.decode(b64, Base64.DEFAULT)
        val count = raw.size / 2
        val out = DoubleArray(count)
        for (i in 0 until count) {
            val lo = raw[i * 2].toInt() and 0xFF
            val hi = raw[i * 2 + 1].toInt() shl 8
            out[i] = (hi or lo).toShort().toDouble() / 32768.0
        }
        return out
    }

    private fun resamplePcm(src: DoubleArray, rate: Double, outLen: Int): DoubleArray {
        val out = DoubleArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * rate
            val idx = pos.toInt()
            if (idx >= src.size - 1 || idx < 0) break
            val frac = pos - idx
            out[i] = src[idx] * (1.0 - frac) + src[idx + 1] * frac
        }
        return out
    }

    private fun writeProfileWav(profile: KeyboardSoundProfile, roleKey: String): String? {
        return try {
            val file = File(context.cacheDir, "kb_snd_v9_${profile.id}_$roleKey.wav")
            if (file.exists() && file.length() > 64L) return file.absolutePath
            val sampleRate = 44100
            val numSamples = (sampleRate * 21) / 1000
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
            fun runBiquad(fc: Double, q: Double, input: DoubleArray): DoubleArray {
                val w0 = 2.0 * PI * fc / sampleRate.toDouble()
                val alpha = sin(w0) / (2.0 * q)
                val cosW0 = cos(w0)
                val a0 = 1.0 + alpha
                val b0 = alpha / a0
                val b2 = -alpha / a0
                val a1 = (-2.0 * cosW0) / a0
                val a2 = (1.0 - alpha) / a0
                val out = DoubleArray(input.size)
                var x1 = 0.0
                var x2 = 0.0
                var y1 = 0.0
                var y2 = 0.0
                for (idx in input.indices) {
                    val x = input[idx]
                    val y = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
                    x2 = x1
                    x1 = x
                    y2 = y1
                    y1 = y
                    out[idx] = y
                }
                return out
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

            val isMod = roleKey != "std"
            val isSpace = roleKey == "space"
            val isDel = roleKey == "del"
            val pitchShift = when {
                isSpace -> 0.72
                isDel -> 0.78
                isMod -> 0.86
                else -> 1.0
            }
            val samples = DoubleArray(numSamples)
            val srD = sampleRate.toDouble()

            when (profile) {
                KeyboardSoundProfile.SAMSUNG_ORIGINAL -> {
                    val rs = resamplePcm(samsungStdPcm, pitchShift, numSamples)
                    System.arraycopy(rs, 0, samples, 0, numSamples)
                }
                KeyboardSoundProfile.SAMSUNG_DEEP_SOFT -> {
                    val rs = resamplePcm(samsungStdPcm, 0.54 * pitchShift, numSamples)
                    for (i in 0 until numSamples) {
                        val t = i.toDouble() / srD
                        val body = sin(2.0 * PI * (360.0 * pitchShift) * t) * exp(-t / 0.0046) * (1.0 - exp(-t / 0.0012))
                        samples[i] = rs[i] * 0.78 + body * 0.48
                    }
                }
                KeyboardSoundProfile.SAMSUNG_CRYSTAL -> {
                    val rs = resamplePcm(samsungStdPcm, 1.58 * pitchShift, numSamples)
                    val exc = DoubleArray(numSamples)
                    exc[0] = 1.0
                    if (numSamples > 1) exc[1] = -0.45
                    val bp = runBiquad(3900.0 * pitchShift, 2.5, exc)
                    for (i in 0 until numSamples) {
                        samples[i] = rs[i] * 0.72 + bp[i] * 1.15
                    }
                }
                KeyboardSoundProfile.SAMSUNG_MECHANICAL -> {
                    val exc = DoubleArray(numSamples)
                    exc[0] = 1.0
                    if (numSamples > 1) exc[1] = 0.4
                    if (numSamples > 2) exc[2] = -0.35
                    val snap = runBiquad(3300.0 * pitchShift, 2.4, exc)
                    for (i in 0 until numSamples) {
                        val t = i.toDouble() / srD
                        val thock = sin(2.0 * PI * (480.0 * pitchShift) * t) * exp(-t / 0.0042) * (1.0 - exp(-t / 0.0004))
                        samples[i] = snap[i] * 1.1 + thock * 0.62
                    }
                }
                KeyboardSoundProfile.SAMSUNG_WATERDROP -> {
                    var phase = 0.0
                    val f0 = 880.0 * pitchShift
                    val f1 = 2350.0 * pitchShift
                    for (i in 0 until numSamples) {
                        val t = i.toDouble() / srD
                        val freq = f0 + (f1 - f0) * (1.0 - exp(-t / 0.0065))
                        phase += 2.0 * PI * freq / srD
                        val env = (1.0 - exp(-t / 0.0012)) * exp(-t / 0.0052)
                        val body = sin(2.0 * PI * (560.0 * pitchShift) * t) * exp(-t / 0.004)
                        samples[i] = (sin(phase) * 0.85 + body * 0.3) * env
                    }
                }
                KeyboardSoundProfile.IPHONE_ORIGINAL -> {
                    val src = if (isMod) iphoneModPcm else iphoneStdPcm
                    val rs = resamplePcm(src, 1.0, numSamples)
                    System.arraycopy(rs, 0, samples, 0, numSamples)
                }
                KeyboardSoundProfile.IPHONE_DEEP_THOCK -> {
                    val rs = resamplePcm(iphoneModPcm, 0.56 * if (isMod) 0.88 else 1.0, numSamples)
                    for (i in 0 until numSamples) {
                        val t = i.toDouble() / srD
                        val body = sin(2.0 * PI * (420.0 * pitchShift) * t) * exp(-t / 0.0042) * (1.0 - exp(-t / 0.0004))
                        samples[i] = rs[i] * 0.82 + body * 0.52
                    }
                }
                KeyboardSoundProfile.IPHONE_CRISP_AIR -> {
                    val rs = resamplePcm(iphoneStdPcm, 1.65 * if (isMod) 0.78 else 1.0, numSamples)
                    val exc = DoubleArray(numSamples)
                    exc[0] = 1.0
                    if (numSamples > 1) exc[1] = 0.3
                    val bp = runBiquad(3100.0 * pitchShift, 2.2, exc)
                    for (i in 0 until numSamples) {
                        samples[i] = rs[i] * 0.8 + bp[i] * 0.85
                    }
                }
                KeyboardSoundProfile.IPHONE_CREAMY_SOFT -> {
                    var phase = 0.0
                    val f0 = 1450.0 * pitchShift
                    val f1 = 620.0 * pitchShift
                    for (i in 0 until numSamples) {
                        val t = i.toDouble() / srD
                        val freq = f1 + (f0 - f1) * exp(-t / 0.0028)
                        phase += 2.0 * PI * freq / srD
                        val env = (1.0 - exp(-t / 0.0011)) * exp(-t / 0.0032)
                        samples[i] = sin(phase) * env
                    }
                }
                KeyboardSoundProfile.IPHONE_CLASSIC_RETRO -> {
                    val exc1 = DoubleArray(numSamples)
                    exc1[0] = 1.0
                    if (numSamples > 1) exc1[1] = 0.5
                    val exc2 = DoubleArray(numSamples)
                    val delayIdx = ((0.0015 * srD).toInt()).coerceIn(10, numSamples - 2)
                    exc2[delayIdx] = 1.0
                    exc2[delayIdx + 1] = -0.45
                    val b1 = runBiquad(3850.0 * pitchShift, 2.4, exc1)
                    val b2 = runBiquad(1420.0 * pitchShift, 2.2, exc2)
                    for (i in 0 until numSamples) {
                        samples[i] = b1[i] * 0.95 + b2[i] * 1.45
                    }
                }
            }

            var peak = 0.0
            for (i in 0 until numSamples) {
                val a = abs(samples[i])
                if (a > peak) peak = a
            }
            val targetPeak = if (profile == KeyboardSoundProfile.SAMSUNG_DEEP_SOFT || profile == KeyboardSoundProfile.IPHONE_CREAMY_SOFT) {
                22200.0
            } else {
                25500.0
            }
            val scale = if (peak > 1e-5) targetPeak / peak else 1.0
            for (i in 0 until numSamples) {
                putShortLE(44 + i * 2, (samples[i] * scale).toInt().coerceIn(-32767, 32767))
            }

            FileOutputStream(file).use { it.write(buf) }
            file.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    @Synchronized
    private fun createOrGetSoundPool(): SoundPool {
        soundPool?.let { return it }
        listOf("std", "space", "del", "enter").forEach { n ->
            try {
                File(context.cacheDir, "samsung_key_$n.wav").delete()
                File(context.cacheDir, "std_tap_v2_$n.wav").delete()
                listOf(
                    "ios", "oneui7", "oneui8", "ios18", "gboard", "mechanical", "typewriter", "waterdrop", "system",
                    "samsung_oneui6", "samsung_galaxy_s", "samsung_cushion", "iphone_tock", "iphone_pro", "iphone_classic",
                    "gboard_pixel", "gboard_material", "gboard_aosp",
                    "samsung_oneui8", "samsung_s25_ultra", "samsung_s24", "samsung_s23", "samsung_z_fold",
                    "samsung_z_flip", "samsung_tab_s", "samsung_note", "samsung_ripple", "samsung_touchwiz",
                    "iphone_17_pro", "iphone_16_pro", "iphone_15_pro", "iphone_14_pro", "iphone_13",
                    "iphone_11", "iphone_x", "iphone_8", "iphone_soft", "ipad_pro"
                ).forEach { oldId ->
                    File(context.cacheDir, "kb_snd_v3_${oldId}_$n.wav").delete()
                    File(context.cacheDir, "kb_snd_v4_${oldId}_$n.wav").delete()
                    File(context.cacheDir, "kb_snd_v5_${oldId}_$n.wav").delete()
                    File(context.cacheDir, "kb_snd_v6_${oldId}_$n.wav").delete()
                    File(context.cacheDir, "kb_snd_v7_${oldId}_$n.wav").delete()
                    File(context.cacheDir, "kb_snd_v8_${oldId}_$n.wav").delete()
                }
                KeyboardSoundProfile.entries.forEach { p ->
                    File(context.cacheDir, "kb_snd_v7_${p.id}_$n.wav").delete()
                    File(context.cacheDir, "kb_snd_v8_${p.id}_$n.wav").delete()
                }
            } catch (_: Throwable) {
            }
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loadedSoundIds.add(sampleId)
        }
        soundPool = pool
        return pool
    }

    @Synchronized
    private fun loadProfileSamples(pool: SoundPool, targetProfile: KeyboardSoundProfile) {
        if (!loadedProfiles.add(targetProfile.id)) return
        listOf("std", "space", "del", "enter").forEach { rk ->
            writeProfileWav(targetProfile, rk)?.let { path ->
                val id = pool.load(path, 1)
                if (id > 0) profileSampleIds["${targetProfile.id}_$rk"] = id
            }
        }
    }

    private fun ensureSoundPoolAsync(targetProfile: KeyboardSoundProfile) {
        val alreadyReady = soundPool != null && loadedProfiles.contains(targetProfile.id)
        if (alreadyReady || soundPoolPreparing) return
        soundPoolPreparing = true
        Thread {
            try {
                val pool = createOrGetSoundPool()
                loadProfileSamples(pool, targetProfile)
            } catch (_: Throwable) {
            } finally {
                soundPoolPreparing = false
            }
        }.apply {
            isDaemon = true
            name = "KbAudioPrep"
        }.start()
    }

    @Synchronized
    private fun createOrGetGameSoundPool(): SoundPool {
        gameSoundPool?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) gameLoadedSoundIds.add(sampleId)
        }
        gameSoundPool = pool
        return pool
    }

    @Synchronized
    private fun loadGameProfileSamples(pool: SoundPool, targetProfile: KeyboardSoundProfile) {
        if (!gameLoadedProfiles.add(targetProfile.id)) return
        listOf("std", "space", "del", "enter").forEach { rk ->
            writeProfileWav(targetProfile, rk)?.let { path ->
                val id = pool.load(path, 1)
                if (id > 0) gameProfileSampleIds["${targetProfile.id}_$rk"] = id
            }
        }
    }

    private fun ensureGameSoundPoolAsync(targetProfile: KeyboardSoundProfile) {
        val alreadyReady = gameSoundPool != null && gameLoadedProfiles.contains(targetProfile.id)
        if (alreadyReady || gameSoundPoolPreparing) return
        gameSoundPoolPreparing = true
        Thread {
            try {
                val pool = createOrGetGameSoundPool()
                loadGameProfileSamples(pool, targetProfile)
            } catch (_: Throwable) {
            } finally {
                gameSoundPoolPreparing = false
            }
        }.apply {
            isDaemon = true
            name = "KbGameAudioPrep"
        }.start()
    }

    private fun ensureGameSoundPool() {
        val pool = createOrGetGameSoundPool()
        loadGameProfileSamples(pool, soundProfile)
    }

    private fun ensureSoundPool() {
        val pool = createOrGetSoundPool()
        loadProfileSamples(pool, soundProfile)
    }

    @Synchronized
    fun releaseAudioResources() {
        soundPool?.release()
        soundPool = null
        loadedSoundIds.clear()
        profileSampleIds.clear()
        loadedProfiles.clear()
        soundPoolPreparing = false
        gameSoundPool?.release()
        gameSoundPool = null
        gameLoadedSoundIds.clear()
        gameProfileSampleIds.clear()
        gameLoadedProfiles.clear()
        gameSoundPoolPreparing = false
    }

    private fun pickReadySoundId(vararg ids: Int): Int {
        for (id in ids) {
            if (id > 0 && loadedSoundIds.contains(id)) return id
        }
        return 0
    }

    private fun pickReadyGameSoundId(vararg ids: Int): Int {
        for (id in ids) {
            if (id > 0 && gameLoadedSoundIds.contains(id)) return id
        }
        return 0
    }

    private fun isDndActiveNow(nowMs: Long): Boolean {
        if (nowMs - lastDndCheckMs > 800L) {
            val filterMuted = try {
                (notificationManager?.currentInterruptionFilter
                    ?: NotificationManager.INTERRUPTION_FILTER_ALL) != NotificationManager.INTERRUPTION_FILTER_ALL
            } catch (_: Throwable) {
                false
            }
            val zenMuted = try {
                Settings.Global.getInt(context.contentResolver, "zen_mode", 0) != 0
            } catch (_: Throwable) {
                false
            }
            cachedDndActive = filterMuted || zenMuted
            lastDndCheckMs = nowMs
        }
        return cachedDndActive
    }

    private fun playSystemKeyEffect(role: KeyRole?, vol: Float) {
        val fx = when (role) {
            KeyRole.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
            KeyRole.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            KeyRole.SPACE_CENTER -> AudioManager.FX_KEYPRESS_SPACEBAR
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        val scaledVol = (vol * 0.92f).coerceIn(0.04f, 1.0f)
        try {
            audioManager?.playSoundEffect(fx, scaledVol)
        } catch (_: Throwable) {
        }
    }

    private fun triggerKeyFeedback(role: KeyRole? = null, forcePreview: Boolean = false) {
        if (!forcePreview && vibrationEnabled) {
            performKeyVibration(kind = 0)
        }
        if (forcePreview || soundEnabled) {
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastRingerCheckMs > 1200L) {
                cachedRingerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
                lastRingerCheckMs = nowMs
            }
            val dndActive = isDndActiveNow(nowMs)
            if (!forcePreview) {
                if (!dndActive && cachedRingerMode != AudioManager.RINGER_MODE_NORMAL) return
                if (dndActive && !isGameHostApp && cachedRingerMode == AudioManager.RINGER_MODE_VIBRATE) return
            }
            if (nowMs - lastAudioModeCheckMs > 800L) {
                cachedAudioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
                lastAudioModeCheckMs = nowMs
            }
            val vol = soundVolume.coerceIn(0.05f, 1.0f)
            val roleKey = when (role) {
                KeyRole.BACKSPACE -> "del"
                KeyRole.ENTER -> "enter"
                KeyRole.SPACE_CENTER -> "space"
                else -> "std"
            }
            val profKey = soundProfile.id
            val useGamePool = dndActive ||
                isGameHostApp ||
                cachedAudioMode == AudioManager.MODE_IN_COMMUNICATION ||
                cachedAudioMode == AudioManager.MODE_IN_CALL
            if (useGamePool) {
                ensureGameSoundPool()
                val gameSampleId = pickReadyGameSoundId(
                    gameProfileSampleIds["${profKey}_$roleKey"] ?: 0,
                    gameProfileSampleIds["${profKey}_std"] ?: 0
                )
                val gameStreamId = if (gameSampleId > 0) {
                    gameSoundPool?.play(gameSampleId, vol, vol, 1, 0, 1.0f) ?: 0
                } else {
                    0
                }
                if (gameStreamId == 0 && !dndActive) {
                    playSystemKeyEffect(role, vol)
                }
                return
            }
            ensureSoundPool()
            val sampleId = pickReadySoundId(
                profileSampleIds["${profKey}_$roleKey"] ?: 0,
                profileSampleIds["${profKey}_std"] ?: 0
            )
            val streamId = if (sampleId > 0) {
                soundPool?.play(sampleId, vol, vol, 1, 0, 1.0f) ?: 0
            } else {
                0
            }
            if (streamId == 0 && !forcePreview) {
                playSystemKeyEffect(role, vol)
            }
        }
    }

    fun updateSuggestions(words: List<String>) {
        if (suggestions == words) return
        suggestions = words
        sugScroller.abortAnimation()
        sugScrollX = 0f
        pressedSuggestionIndex = -1
        rebuildSuggestionRects()
        invalidate()
    }

    private fun loadRecentEmojis() {
        if (recentEmojisLoaded) return
        recentEmojisLoaded = true
        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("recent_emojis_v1", null) ?: return
        try {
            val arr = JSONArray(raw)
            val loaded = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotEmpty() && !loaded.contains(s)) {
                    loaded.add(s)
                }
            }
            recentEmojis.clear()
            recentEmojis.addAll(loaded.take(35))
        } catch (_: Throwable) {
        }
    }

    private fun saveRecentEmojis() {
        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val arr = JSONArray()
        recentEmojis.take(35).forEach { arr.put(it) }
        prefs.edit().putString("recent_emojis_v1", arr.toString()).apply()
    }

    private fun recordRecentEmoji(emoji: String) {
        if (emoji.isEmpty()) return
        loadRecentEmojis()
        recentEmojis.remove(emoji)
        recentEmojis.add(0, emoji)
        while (recentEmojis.size > 35) {
            recentEmojis.removeAt(recentEmojis.lastIndex)
        }
        saveRecentEmojis()
    }

    private fun clearRecentEmojis() {
        loadRecentEmojis()
        recentEmojis.clear()
        saveRecentEmojis()
        emojiScrollY = 0f
        emojiMaxScrollPx = 0f
        clearRecentEmojiTouchDown = false
        buildLayoutRects()
        invalidate()
    }

    private fun getSupportedEmojis(catIndex: Int): List<String> {
        if (catIndex == 0) {
            loadRecentEmojis()
            val filteredRecent = recentEmojis.filter { em -> emojiTextPaint.hasGlyph(em) }
            return if (filteredRecent.isNotEmpty()) filteredRecent else recentEmojis.toList()
        }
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
        if (isStandardStyle) {
            if (mode == KeyboardMode.SYMBOLS) {
                rows.addAll(KhmerFlickLayout.standardSymbolRows(standardSymPage))
                rows.add(KhmerFlickLayout.standardBottomRow(mode, previousLang))
                return rows
            }
            val shifted = standardShift != ShiftState.OFF
            val main = if (mode == KeyboardMode.ENGLISH) {
                KhmerFlickLayout.standardEnglishRows(shifted)
            } else {
                KhmerFlickLayout.standardKhmerRows(shifted)
            }
            rows.addAll(main)
            rows.add(KhmerFlickLayout.standardBottomRow(mode, previousLang))
            return rows
        }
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
        if (showNumberRow || numberRowProgress > 0.001f) {
            rows.add(if (mode == KeyboardMode.ENGLISH) KhmerFlickLayout.englishNumberRow else KhmerFlickLayout.khmerNumberRow)
        }
        val main = if (mode == KeyboardMode.ENGLISH) KhmerFlickLayout.englishMainRows else KhmerFlickLayout.khmerMainRows
        rows.addAll(main)
        rows.add(KhmerFlickLayout.bottomRow(mode, previousLang))
        return rows
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val effectiveRows = if (isStandardStyle || mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) 5f else measuredRowUnits.coerceIn(4f, 5f)
        val desiredH = (effectiveRows * 52f * density * keyHeightScale + suggestionBarHeightPx + 14f * density).toInt() + paddingTop + paddingBottom
        setMeasuredDimension(w, resolveSize(desiredH, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            val wDp = w / density
            floatingWidthRatio = if (isFloatingMode) (wDp / 356f).coerceIn(0.66f, 1.0f) else 1.0f
            updateScaledTextSizes()
        }
        if (w > 0 && h > 0) {
            customFallbackPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    Color.parseColor("#1E1B4B"),
                    Color.parseColor("#312E81"),
                    Color.parseColor("#0F172A")
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        buildLayoutRects()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        buildLayoutRects()
    }

    private fun startPressAnim() {
        pressAnimator?.cancel()
        pressAnimator = ValueAnimator.ofFloat(0.55f, 1f).apply {
            duration = 38L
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
            duration = 75L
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
        customBgAnimatedDrawable?.stop()
        try {
            context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(prefChangeListener)
        } catch (_: Throwable) {
        }
        super.onDetachedFromWindow()
        repeatHandler.removeCallbacksAndMessages(null)
        pressAnimator?.cancel()
        releaseAnimator?.cancel()
        numberRowAnimator?.cancel()
        settingsBarAnimator?.cancel()
        clearAllPointers()
        sugScroller.abortAnimation()
        sugVelTracker?.recycle()
        sugVelTracker = null
        twoFingerVelTracker?.recycle()
        twoFingerVelTracker = null
        velocityTracker?.recycle()
        velocityTracker = null
        previewTextView?.animate()?.cancel()
        previewPopup?.dismiss()
        themePopup?.dismiss()
        dismissSettingsPanel(animate = false)
        previewBgCache.clear()
        supportedEmojiCache.clear()
        releaseAudioResources()
    }

    override fun computeScroll() {
        var needsPost = false
        if (sugScroller.computeScrollOffset()) {
            sugScrollX = sugScroller.currX.toFloat().coerceIn(0f, sugMaxScrollX)
            needsPost = true
        }
        if (emojiScroller.computeScrollOffset()) {
            emojiScrollY = emojiScroller.currY.toFloat().coerceIn(0f, emojiMaxScrollPx)
            needsPost = true
        }
        if (needsPost) {
            postInvalidateOnAnimation()
        }
    }

    private fun rebuildSuggestionRects() {
        suggestionRects.clear()
        quickSettingsTabRects.clear()
        idleSettingsTabRects.clear()
        targetSettingsTabRects.clear()
        emojiCatBarRects.clear()
        settingsEditBtnRect.setEmpty()
        addWordBarPillRect.setEmpty()
        addWordSaveBtnRect.setEmpty()
        addWordCancelBtnRect.setEmpty()
        sugViewportRect.setEmpty()
        if (width <= 0 || height <= 0) {
            sugMaxScrollX = 0f
            sugScrollX = 0f
            return
        }
        val leftInset = paddingLeft.toFloat()
        val rightInset = paddingRight.toFloat()
        val topInset = paddingTop.toFloat()
        val padH = 5f * density
        val contentLeft = leftInset + padH
        val contentRight = (width - rightInset - padH).coerceAtLeast(contentLeft + 1f)
        val settingsW = 38f * density
        val sugStart = contentLeft + settingsW + 8f * density
        val sugUsableW = (contentRight - sugStart).coerceAtLeast(1f)
        val topY = topInset + 2f * density
        val botY = topInset + suggestionBarHeightPx - 2f * density
        sugViewportRect.set(sugStart, topY, contentRight, botY)

        if (isAddSavedWordMode) {
            sugMaxScrollX = 0f
            sugScrollX = 0f
            val pillTop = topInset + 3.5f * density
            val pillBot = topInset + suggestionBarHeightPx - 3.5f * density
            val btnGap = 4f * density
            val cancelW = if (isFloatingMode) 28f * density else 32f * density
            val saveW = if (isFloatingMode) 32f * density else 36f * density
            addWordCancelBtnRect.set(contentRight - cancelW, pillTop, contentRight, pillBot)
            addWordSaveBtnRect.set(addWordCancelBtnRect.left - btnGap - saveW, pillTop, addWordCancelBtnRect.left - btnGap, pillBot)
            addWordBarPillRect.set(sugStart, pillTop, (addWordSaveBtnRect.left - btnGap).coerceAtLeast(sugStart + 24f * density), pillBot)
            return
        }

        val tabs = getOrderedSettingsTabs()
        val pillTop = topInset + 3.5f * density
        val pillBot = topInset + suggestionBarHeightPx - 3.5f * density

        // Precompute idle 2-tab (Clip + Saved) rects expanding cleanly across 100% of sugViewportRect
        val idleTabs = tabs.filter { it == "clipboard" || it == "saved" }
        val idleGap = if (isFloatingMode) 3.5f * density else 5f * density
        val idleTotalGap = idleGap * (idleTabs.size - 1).coerceAtLeast(0)
        val idlePillW = ((sugUsableW - idleTotalGap) / idleTabs.size.coerceAtLeast(1)).coerceAtLeast(1f)
        var idleCurX = sugStart
        idleTabs.forEachIndexed { idx, tabId ->
            val rightX = if (idx == idleTabs.lastIndex) contentRight else idleCurX + idlePillW
            idleSettingsTabRects[tabId] = RectF(idleCurX, pillTop, rightX, pillBot)
            idleCurX = rightX + idleGap
        }

        // Precompute full 5-tab + Edit rects across sugViewportRect
        val targetGap = if (isFloatingMode) 2.2f * density else 3f * density
        val editW = if (isFloatingMode) 26f * density else 30f * density
        settingsEditBtnRect.set(contentRight - editW, pillTop, contentRight, pillBot)
        val tabsRight = (settingsEditBtnRect.left - targetGap).coerceAtLeast(sugStart + 1f)
        val tabsUsableW = (tabsRight - sugStart).coerceAtLeast(1f)
        val targetTotalGap = targetGap * (tabs.size - 1).coerceAtLeast(0)
        val targetPillW = ((tabsUsableW - targetTotalGap) / tabs.size.coerceAtLeast(1)).coerceAtLeast(1f)
        var targetCurX = sugStart
        tabs.forEachIndexed { idx, tabId ->
            val rightX = if (idx == tabs.lastIndex) tabsRight else targetCurX + targetPillW
            targetSettingsTabRects[tabId] = RectF(targetCurX, pillTop, rightX, pillBot)
            targetCurX = rightX + targetGap
        }

        settingsPanelOverlay?.let { ov ->
            val lp = ov.layoutParams as? FrameLayout.LayoutParams
            val targetTop = (topInset + suggestionBarHeightPx).toInt()
            val availBodyH = (height - topInset - suggestionBarHeightPx - paddingBottom).toInt()
            val targetH = availBodyH.coerceIn((140 * density).toInt(), (315 * density).toInt())
            val targetBottom = paddingBottom
            if (lp != null && (lp.topMargin != targetTop || lp.height != targetH || lp.bottomMargin != targetBottom)) {
                lp.topMargin = targetTop
                lp.height = targetH
                lp.bottomMargin = targetBottom
                ov.layoutParams = lp
                val vPadPx = (3f * density).toInt()
                (settingsPanelRootView?.layoutParams as? FrameLayout.LayoutParams)?.let { rLp ->
                    rLp.height = (targetH - vPadPx * 2).coerceAtLeast((140 * density).toInt())
                    settingsPanelRootView?.layoutParams = rLp
                }
            }
        }

        if (isSettingsToolbarOpen) {
            sugMaxScrollX = 0f
            sugScrollX = 0f
            tabs.forEach { tabId ->
                targetSettingsTabRects[tabId]?.let { quickSettingsTabRects.add(tabId to it) }
            }
            return
        }

        if (!isSettingsPanelShowing && mode == KeyboardMode.EMOJI) {
            sugMaxScrollX = 0f
            sugScrollX = 0f
            val cats = KhmerFlickLayout.samsungEmojiCategories
            val catGap = if (isFloatingMode) 2f * density else 3f * density
            val totalCatGap = catGap * (cats.size - 1).coerceAtLeast(0)
            val catW = ((sugUsableW - totalCatGap) / cats.size.coerceAtLeast(1)).coerceAtLeast(1f)
            var curX = sugStart
            cats.forEachIndexed { idx, _ ->
                val rightX = if (idx == cats.lastIndex) contentRight else curX + catW
                emojiCatBarRects.add(idx to RectF(curX, pillTop, rightX, pillBot))
                curX = rightX + catGap
            }
            return
        }

        if (!isSettingsPanelShowing && suggestions.isNotEmpty()) {
            sugTextPaint.textSize = suggestionPaint.textSize
            val gap = 4f * density
            val chipPad = 24f * density
            val minChipW = 58f * density
            val naturalWidths = suggestions.map { word ->
                (sugTextPaint.measureText(word) + chipPad).coerceAtLeast(minChipW)
            }
            val totalNaturalW = naturalWidths.sum() + gap * (naturalWidths.size - 1)
            if (totalNaturalW <= sugUsableW) {
                val extraPerChip = (sugUsableW - totalNaturalW) / naturalWidths.size
                var curX = sugStart
                suggestions.forEachIndexed { idx, word ->
                    val w = naturalWidths[idx] + extraPerChip
                    val rightX = if (idx == suggestions.lastIndex) contentRight else curX + w
                    suggestionRects.add(word to RectF(curX, topY, rightX, botY))
                    curX = rightX + gap
                }
                sugMaxScrollX = 0f
                sugScrollX = 0f
            } else {
                var curX = sugStart
                suggestions.forEachIndexed { idx, word ->
                    val w = naturalWidths[idx]
                    val rightX = curX + w
                    suggestionRects.add(word to RectF(curX, topY, rightX, botY))
                    curX = rightX + gap
                }
                val contentEnd = curX - gap
                sugMaxScrollX = (contentEnd - contentRight).coerceAtLeast(0f)
                sugScrollX = sugScrollX.coerceIn(0f, sugMaxScrollX)
            }
        } else {
            sugMaxScrollX = 0f
            sugScrollX = 0f
            idleTabs.forEach { tabId ->
                idleSettingsTabRects[tabId]?.let { quickSettingsTabRects.add(tabId to it) }
            }
        }
    }

    private fun buildLayoutRects() {
        keyRects.clear()
        suggestionRects.clear()
        emojiItemRects.clear()
        emojiViewportRect.setEmpty()
        emojiRecentHeaderRect.setEmpty()
        clearRecentEmojiBtnRect.setEmpty()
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

        rebuildSuggestionRects()

        val kbTop = topInset + suggestionBarHeightPx + 5f * density
        val kbBottom = (height - bottomInset - 8f * density).coerceAtLeast(kbTop + 1f)
        val kbHeight = (kbBottom - kbTop).coerceAtLeast(1f)

        if (mode == KeyboardMode.EMOJI) {
            val bottomH = (kbHeight * 0.20f).coerceIn(40f * density, 54f * density)
            val emojis = getSupportedEmojis(activeEmojiCatIndex)
            val showRecentHeader = activeEmojiCatIndex == 0 && emojis.isNotEmpty()
            val recentHeaderH = if (showRecentHeader) 26f * density else 0f
            val rawViewportTop = kbTop
            val viewportTop = rawViewportTop + recentHeaderH
            val viewportBottom = (kbBottom - bottomH - 4f * density).coerceAtLeast(viewportTop + 1f)
            if (showRecentHeader) {
                emojiRecentHeaderRect.set(contentLeft, rawViewportTop, contentRight, viewportTop - 2f * density)
                val pillW = if (isFloatingMode) 84f * density else 98f * density
                val pillH = 21f * density
                clearRecentEmojiBtnRect.set(
                    (contentRight - pillW - 2f * density).coerceAtLeast(contentLeft + 80f * density),
                    emojiRecentHeaderRect.centerY() - pillH * 0.5f,
                    contentRight - 2f * density,
                    emojiRecentHeaderRect.centerY() + pillH * 0.5f
                )
            }
            emojiViewportRect.set(contentLeft, viewportTop, contentRight, viewportBottom)

            val cols = 7
            val gridUsableW = (usableW - 6f * density).coerceAtLeast(cols.toFloat())
            val cellW = gridUsableW / cols
            val cellH = 44f * density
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

            val bottomRow = if (isStandardStyle) {
                KhmerFlickLayout.standardBottomRow(mode, previousLang)
            } else {
                KhmerFlickLayout.bottomRow(mode, previousLang)
            }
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

        numberRowKeyIds.clear()
        val rows = buildRows()
        val isNormalLayer = mode == KeyboardMode.KHMER || mode == KeyboardMode.ENGLISH
        val hasNumberRowSlot = !isStandardStyle && isNormalLayer && (showNumberRow || numberRowProgress > 0.001f)

        if (hasNumberRowSlot && rows.size > 1) {
            val remainingRows = rows.size - 1
            val totalUnits = (remainingRows.toFloat() + numberRowProgress).coerceAtLeast(1f)
            val unitH = kbHeight / totalUnits
            val numRowAreaH = unitH * numberRowProgress

            rows.forEachIndexed { rIdx, row ->
                val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
                var cursorX = contentLeft
                val top: Float
                val bottom: Float
                if (rIdx == 0) {
                    val slideOffset = -(1f - numberRowProgress) * unitH * 0.65f
                    top = kbTop + slideOffset + keyGapPx / 2f
                    bottom = kbTop + slideOffset + unitH - keyGapPx / 2f
                } else {
                    val bodyIdx = rIdx - 1
                    val bodyTop = kbTop + numRowAreaH
                    top = bodyTop + bodyIdx * unitH + keyGapPx / 2f
                    bottom = bodyTop + (bodyIdx + 1) * unitH - keyGapPx / 2f
                }

                row.forEach { key ->
                    if (rIdx == 0) numberRowKeyIds.add(key.id)
                    val cellW = usableW * (key.weight / totalWeight)
                    val rect = RectF(cursorX + keyGapPx / 2f, top, cursorX + cellW - keyGapPx / 2f, bottom)
                    keyRects.add(KeyRect(key, rect))
                    cursorX += cellW
                }
            }
            return
        }

        val rowH = kbHeight / rows.size.coerceAtLeast(1)

        rows.forEachIndexed { rIdx, row ->
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            val centerEnglishMidRow = isStandardStyle && mode == KeyboardMode.ENGLISH && rIdx == 2 && row.size == 9
            val rowUsableW = if (centerEnglishMidRow) usableW * 0.9f else usableW
            var cursorX = if (centerEnglishMidRow) contentLeft + usableW * 0.05f else contentLeft
            val top = kbTop + rIdx * rowH + keyGapPx / 2f
            val bottom = kbTop + (rIdx + 1) * rowH - keyGapPx / 2f

            row.forEach { key ->
                val cellW = rowUsableW * (key.weight / totalWeight)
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

    private fun drawShiftArrowIcon(canvas: Canvas, rect: RectF, tintColor: Int, capsLock: Boolean) {
        val cx = rect.centerX()
        val cy = rect.centerY() - if (capsLock) 1.5f * density else 0f
        val halfHead = (minOf(rect.width(), rect.height()) * 0.24f).coerceIn(6.5f * density, 9.5f * density)
        val stemHalf = halfHead * 0.42f
        val topY = cy - halfHead * 0.85f
        val wingY = cy + halfHead * 0.12f
        val baseY = cy + halfHead * 0.78f

        shiftArrowPath.reset()
        shiftArrowPath.moveTo(cx, topY)
        shiftArrowPath.lineTo(cx + halfHead, wingY)
        shiftArrowPath.lineTo(cx + stemHalf, wingY)
        shiftArrowPath.lineTo(cx + stemHalf, baseY)
        shiftArrowPath.lineTo(cx - stemHalf, baseY)
        shiftArrowPath.lineTo(cx - stemHalf, wingY)
        shiftArrowPath.lineTo(cx - halfHead, wingY)
        shiftArrowPath.close()

        iconStrokePaint.color = tintColor
        canvas.drawPath(shiftArrowPath, iconStrokePaint)
        if (capsLock) {
            iconFillPaint.color = tintColor
            val barW = halfHead * 1.1f
            val barTop = baseY + 2.4f * density
            canvas.drawRoundRect(
                cx - barW / 2f,
                barTop,
                cx + barW / 2f,
                barTop + 2f * density,
                1f * density,
                1f * density,
                iconFillPaint
            )
        }
    }

    private fun drawOneUiSettingsGearIcon(canvas: Canvas, rect: RectF, tintColor: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val rOuter = (minOf(rect.width(), rect.height()) * 0.31f).coerceIn(7.0f * density, 10.2f * density)
        val rInner = rOuter * 0.72f
        val rFlank = rOuter * 0.87f
        val rValley = rInner * 0.96f
        val rHole = rOuter * 0.285f

        fun px(deg: Float, rad: Float): Float = cx + rad * cos(Math.toRadians(deg.toDouble())).toFloat()
        fun py(deg: Float, rad: Float): Float = cy + rad * sin(Math.toRadians(deg.toDouble())).toFloat()

        gearPath.reset()
        gearPath.fillType = Path.FillType.EVEN_ODD
        for (i in 0 until 6) {
            val base = -90f + i * 60f
            val p0x = px(base - 23f, rInner)
            val p0y = py(base - 23f, rInner)
            if (i == 0) {
                gearPath.moveTo(p0x, p0y)
            } else {
                gearPath.quadTo(px(base - 30f, rValley), py(base - 30f, rValley), p0x, p0y)
            }
            gearPath.quadTo(px(base - 17f, rInner), py(base - 17f, rInner), px(base - 13.5f, rFlank), py(base - 13.5f, rFlank))
            gearPath.quadTo(px(base - 10.5f, rOuter), py(base - 10.5f, rOuter), px(base - 6.5f, rOuter), py(base - 6.5f, rOuter))
            gearPath.lineTo(px(base + 6.5f, rOuter), py(base + 6.5f, rOuter))
            gearPath.quadTo(px(base + 10.5f, rOuter), py(base + 10.5f, rOuter), px(base + 13.5f, rFlank), py(base + 13.5f, rFlank))
            gearPath.quadTo(px(base + 17f, rInner), py(base + 17f, rInner), px(base + 23f, rInner), py(base + 23f, rInner))
        }
        gearPath.quadTo(px(-120f, rValley), py(-120f, rValley), px(-113f, rInner), py(-113f, rInner))
        gearPath.close()
        gearPath.addCircle(cx, cy, rHole, Path.Direction.CW)

        iconFillPaint.color = tintColor
        canvas.drawPath(gearPath, iconFillPaint)
    }

    private fun drawOneUiEnterIcon(canvas: Canvas, rect: RectF, tintColor: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val iw = (minOf(rect.width(), rect.height()) * 0.42f).coerceIn(13f * density, 18.5f * density)
        val ih = iw * 0.68f
        val rightX = cx + iw * 0.44f
        val leftX = cx - iw * 0.46f
        val topY = cy - ih * 0.42f
        val arrowY = cy + ih * 0.10f
        val bendR = (iw * 0.22f).coerceAtMost((arrowY - topY).coerceAtLeast(1f))
        val headX = iw * 0.27f
        val headY = ih * 0.35f

        enterIconPath.reset()
        enterIconPath.moveTo(rightX, topY)
        enterIconPath.lineTo(rightX, arrowY - bendR)
        enterIconPath.quadTo(rightX, arrowY, rightX - bendR, arrowY)
        enterIconPath.lineTo(leftX, arrowY)
        enterIconPath.moveTo(leftX + headX, arrowY - headY)
        enterIconPath.lineTo(leftX, arrowY)
        enterIconPath.lineTo(leftX + headX, arrowY + headY)

        val savedStrokeW = iconStrokePaint.strokeWidth
        iconStrokePaint.color = tintColor
        iconStrokePaint.strokeWidth = 2.0f * density
        canvas.drawPath(enterIconPath, iconStrokePaint)
        iconStrokePaint.strokeWidth = savedStrokeW
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val topInset = paddingTop.toFloat()
        val isCustomTheme = currentTheme == KeyboardTheme.CUSTOM
        if (isCustomTheme) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            val anim = customBgAnimatedDrawable
            val bmp = customBgBitmap
            val dstW = width.toFloat().coerceAtLeast(1f)
            val dstH = (height.toFloat() - topInset).coerceAtLeast(1f)
            val zoom = customBgZoom.coerceIn(1f, 3.5f)
            val panX = customBgPanX.coerceIn(-1f, 1f)
            val panY = customBgPanY.coerceIn(-1f, 1f)
            canvas.save()
            canvas.clipRect(0f, topInset, width.toFloat(), height.toFloat())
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
                val drawTop = topInset + (dstH - scaledH) / 2f + panY * maxShiftY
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
                val drawTop = topInset + (dstH - scaledH) / 2f + panY * maxShiftY
                customBgMatrix.reset()
                customBgMatrix.setScale(totalScale, totalScale)
                customBgMatrix.postTranslate(drawLeft, drawTop)
                canvas.drawBitmap(bmp, customBgMatrix, customBgBitmapPaint)
            } else {
                canvas.drawRect(0f, topInset, width.toFloat(), height.toFloat(), customFallbackPaint)
            }
            canvas.restore()
            canvas.drawRect(0f, topInset, width.toFloat(), height.toFloat(), customScrimPaint)
        } else {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        }
        canvas.drawRect(0f, topInset, width.toFloat(), topInset + suggestionBarHeightPx, toolbarPaint)

        val radiusPx = cornerRadiusPx
        val isSettingsOpen = isSettingsToolbarOpen
        val settingsBtnRadius = minOf(radiusPx, 10f * density)
        canvas.drawRoundRect(
            settingsBtnRect,
            settingsBtnRadius,
            settingsBtnRadius,
            if (isSettingsOpen) enterKeyPaint else actionKeyPaint
        )
        if (isCustomTheme && !isSettingsOpen) {
            canvas.drawRoundRect(settingsBtnRect, settingsBtnRadius, settingsBtnRadius, customKeyBorderPaint)
        }
        val settingsTint = if (isSettingsOpen) enterTextPaint.color else suggestionPaint.color
        drawOneUiSettingsGearIcon(canvas, settingsBtnRect, settingsTint)

        val animP = settingsBarAnimProgress.coerceIn(0f, 1f)
        if (isAddSavedWordMode && !addWordBarPillRect.isEmpty) {
            val pillRad = minOf(radiusPx, 11f * density)
            val oneUiBlue = Color.parseColor("#387AFF")
            canvas.drawRoundRect(addWordBarPillRect, pillRad, pillRad, keyPaint)
            addWordStrokePaint.color = oneUiBlue
            addWordStrokePaint.strokeWidth = 1.2f * density
            canvas.drawRoundRect(addWordBarPillRect, pillRad, pillRad, addWordStrokePaint)

            val iconSz = 13f * density
            val iconLeft = addWordBarPillRect.left + 8f * density
            val iconTop = addWordBarPillRect.centerY() - iconSz * 0.5f
            drawOneUiVectorIconOnCanvas(
                canvas,
                "saved",
                iconLeft,
                iconTop,
                iconSz,
                oneUiBlue,
                quickIconStrokePaint,
                quickIconFillPaint,
                quickIconPath,
                quickIconRect
            )

            val textStart = iconLeft + iconSz + 6f * density
            val textAvailW = (addWordBarPillRect.right - textStart - 10f * density).coerceAtLeast(4f)
            val draftStr = addSavedWordDraft.toString()
            addWordTextPaint.textSize = if (isFloatingMode) 11.5f * density else 12.8f * density
            if (draftStr.isEmpty()) {
                addWordTextPaint.color = emptyHintPaint.color
                val hint = if (isEnglishAppLang) "Type word to save..." else "វាយពាក្យថ្មីដើម្បីរក្សាទុក..."
                val shownHint = TextUtils.ellipsize(hint, addWordTextPaint, textAvailW, TextUtils.TruncateAt.END).toString()
                val textY = addWordBarPillRect.centerY() - (addWordTextPaint.descent() + addWordTextPaint.ascent()) / 2f
                canvas.drawText(shownHint, textStart, textY, addWordTextPaint)
            } else {
                addWordTextPaint.color = suggestionPaint.color
                val shownDraft = TextUtils.ellipsize(draftStr, addWordTextPaint, textAvailW, TextUtils.TruncateAt.START).toString()
                val textY = addWordBarPillRect.centerY() - (addWordTextPaint.descent() + addWordTextPaint.ascent()) / 2f
                canvas.drawText(shownDraft, textStart, textY, addWordTextPaint)
                val cursorX = (textStart + addWordTextPaint.measureText(shownDraft) + 1.5f * density)
                    .coerceAtMost(addWordBarPillRect.right - 6f * density)
                addWordStrokePaint.color = oneUiBlue
                addWordStrokePaint.strokeWidth = 1.6f * density
                canvas.drawLine(
                    cursorX,
                    addWordBarPillRect.top + 7f * density,
                    cursorX,
                    addWordBarPillRect.bottom - 7f * density,
                    addWordStrokePaint
                )
            }

            val hasDraft = draftStr.trim().isNotEmpty()
            oneUiPillPaint.color = if (hasDraft) oneUiBlue else actionKeyPaint.color
            canvas.drawRoundRect(addWordSaveBtnRect, pillRad, pillRad, oneUiPillPaint)
            val saveIconSz = 14f * density
            drawOneUiVectorIconOnCanvas(
                canvas,
                "check",
                addWordSaveBtnRect.centerX() - saveIconSz * 0.5f,
                addWordSaveBtnRect.centerY() - saveIconSz * 0.5f,
                saveIconSz,
                if (hasDraft) Color.WHITE else emptyHintPaint.color,
                quickIconStrokePaint,
                quickIconFillPaint,
                quickIconPath,
                quickIconRect
            )

            canvas.drawRoundRect(addWordCancelBtnRect, pillRad, pillRad, actionKeyPaint)
            val closeIconSz = 13f * density
            drawOneUiVectorIconOnCanvas(
                canvas,
                "close",
                addWordCancelBtnRect.centerX() - closeIconSz * 0.5f,
                addWordCancelBtnRect.centerY() - closeIconSz * 0.5f,
                closeIconSz,
                suggestionPaint.color,
                quickIconStrokePaint,
                quickIconFillPaint,
                quickIconPath,
                quickIconRect
            )
        } else if (!isSettingsToolbarOpen && !isSettingsPanelShowing && animP <= 0.01f && mode == KeyboardMode.EMOJI && emojiCatBarRects.isNotEmpty() && !sugViewportRect.isEmpty) {
            canvas.save()
            canvas.clipRect(sugViewportRect)
            val cats = KhmerFlickLayout.samsungEmojiCategories
            val catRadius = minOf(radiusPx, 10f * density)
            val prevEmojiSize = emojiTextPaint.textSize
            emojiTextPaint.textSize = if (isFloatingMode) 13.5f * density else 15.5f * density
            emojiCatBarRects.forEach { (catIdx, rect) ->
                val isSelected = catIdx == activeEmojiCatIndex
                val isPressed = catIdx == pressedEmojiCatBarIndex
                if (isPressed) {
                    canvas.save()
                    canvas.scale(0.92f, 0.92f, rect.centerX(), rect.centerY())
                }
                val bgPaint = if (isSelected || isPressed) keyPressedPaint else actionKeyPaint
                canvas.drawRoundRect(rect, catRadius, catRadius, bgPaint)
                if (isCustomTheme && !isSelected) {
                    canvas.drawRoundRect(rect, catRadius, catRadius, customKeyBorderPaint)
                }
                val iconStr = cats.getOrNull(catIdx)?.icon ?: ""
                if (iconStr.isNotEmpty()) {
                    val iconY = rect.centerY() - (emojiTextPaint.descent() + emojiTextPaint.ascent()) / 2f
                    canvas.drawText(iconStr, rect.centerX(), iconY, emojiTextPaint)
                }
                if (isPressed) {
                    canvas.restore()
                }
            }
            emojiTextPaint.textSize = prevEmojiSize
            canvas.restore()
        } else if (!isSettingsToolbarOpen && !isSettingsPanelShowing && animP <= 0.01f && suggestionRects.isNotEmpty() && !sugViewportRect.isEmpty) {
            canvas.save()
            canvas.clipRect(sugViewportRect)
            canvas.translate(-sugScrollX, 0f)
            sugTextPaint.textSize = suggestionPaint.textSize
            sugTextPaint.color = suggestionPaint.color
            val viewLeft = sugViewportRect.left + sugScrollX
            val viewRight = sugViewportRect.right + sugScrollX
            val chipRadius = 8f * density
            suggestionRects.forEachIndexed { idx, (word, rect) ->
                if (rect.right >= viewLeft && rect.left <= viewRight) {
                    if (idx > 0) {
                        val divX = rect.left - 2f * density
                        canvas.drawLine(
                            divX,
                            rect.top + 6f * density,
                            divX,
                            rect.bottom - 6f * density,
                            sugDividerPaint
                        )
                    }
                    if (idx == pressedSuggestionIndex && !sugIsDragging) {
                        canvas.drawRoundRect(
                            rect.left + 1f * density,
                            rect.top + 1f * density,
                            rect.right - 1f * density,
                            rect.bottom - 1f * density,
                            chipRadius,
                            chipRadius,
                            keyPressedPaint
                        )
                    }
                    val y = rect.centerY() - (sugTextPaint.descent() + sugTextPaint.ascent()) / 2f
                    canvas.drawText(word, rect.centerX(), y, sugTextPaint)
                }
            }
            canvas.restore()
        } else if (targetSettingsTabRects.isNotEmpty() && !sugViewportRect.isEmpty) {
            canvas.save()
            canvas.clipRect(sugViewportRect)
            val pillRadius = minOf(radiusPx, 11f * density)
            val iconSize = if (isFloatingMode) 11f * density else 12.2f * density
            val gapBetween = if (isFloatingMode) 2.2f * density else 3.2f * density
            quickTabTextPaint.textSize = if (isFloatingMode) 8.3f * density else 9.4f * density
            val padInner = 3.5f * density
            val savedTextAlpha = quickTabTextPaint.alpha
            val savedStrokeAlpha = quickIconStrokePaint.alpha
            val savedFillAlpha = quickIconFillPaint.alpha
            val savedActionAlpha = actionKeyPaint.alpha
            val savedPressedAlpha = keyPressedPaint.alpha
            val savedBorderAlpha = customKeyBorderPaint.alpha

            fun drawQuickPill(tabId: String, rect: RectF, isActiveTab: Boolean, isPressedTab: Boolean, alphaFrac: Float, scaleFrac: Float) {
                val aFrac = alphaFrac.coerceIn(0f, 1f)
                if (aFrac <= 0.01f) return
                val needScale = scaleFrac < 0.999f
                if (needScale) {
                    canvas.save()
                    canvas.scale(scaleFrac, 0.88f + 0.12f * scaleFrac, rect.centerX(), rect.centerY())
                }
                if (isActiveTab) {
                    oneUiPillPaint.color = Color.parseColor("#387AFF")
                    oneUiPillPaint.alpha = (255 * aFrac).toInt().coerceIn(0, 255)
                    canvas.drawRoundRect(rect, pillRadius, pillRadius, oneUiPillPaint)
                    oneUiPillPaint.alpha = 255
                } else {
                    val fill = if (isPressedTab) keyPressedPaint else actionKeyPaint
                    val origAlpha = fill.alpha
                    fill.alpha = (origAlpha * aFrac).toInt().coerceIn(0, 255)
                    canvas.drawRoundRect(rect, pillRadius, pillRadius, fill)
                    fill.alpha = origAlpha
                    if (isCustomTheme) {
                        customKeyBorderPaint.alpha = (savedBorderAlpha * aFrac).toInt().coerceIn(0, 255)
                        canvas.drawRoundRect(rect, pillRadius, pillRadius, customKeyBorderPaint)
                        customKeyBorderPaint.alpha = savedBorderAlpha
                    }
                }
                val fgBase = if (isActiveTab) Color.WHITE else suggestionPaint.color
                val fgAlpha = (Color.alpha(fgBase) * aFrac).toInt().coerceIn(0, 255)
                val fgColor = Color.argb(fgAlpha, Color.red(fgBase), Color.green(fgBase), Color.blue(fgBase))
                quickTabTextPaint.color = fgColor
                val maxLabelW = (rect.width() - iconSize - gapBetween - padInner * 2f).coerceAtLeast(1f)
                val rawLabel = settingsTabLabel(tabId)
                val shownLabel = TextUtils.ellipsize(
                    rawLabel,
                    quickTabTextPaint,
                    maxLabelW,
                    TextUtils.TruncateAt.END
                ).toString()
                val textW = quickTabTextPaint.measureText(shownLabel)
                val contentW = (iconSize + gapBetween + textW).coerceAtMost(rect.width() - padInner * 1.5f)
                val startX = rect.centerX() - contentW * 0.5f
                val iconTop = rect.centerY() - iconSize * 0.5f
                drawOneUiVectorIconOnCanvas(
                    canvas,
                    tabId,
                    startX,
                    iconTop,
                    iconSize,
                    fgColor,
                    quickIconStrokePaint,
                    quickIconFillPaint,
                    quickIconPath,
                    quickIconRect
                )
                val textX = startX + iconSize + gapBetween
                val textY = rect.centerY() - (quickTabTextPaint.descent() + quickTabTextPaint.ascent()) / 2f
                canvas.drawText(shownLabel, textX, textY, quickTabTextPaint)
                if (needScale) {
                    canvas.restore()
                }
            }

            fun drawEditButton(alphaFrac: Float, scaleFrac: Float) {
                if (settingsEditBtnRect.isEmpty || alphaFrac <= 0.01f) return
                val needScale = scaleFrac < 0.999f
                if (needScale) {
                    canvas.save()
                    canvas.scale(scaleFrac, 0.88f + 0.12f * scaleFrac, settingsEditBtnRect.centerX(), settingsEditBtnRect.centerY())
                }
                if (isSettingsEditMode) {
                    oneUiPillPaint.color = Color.parseColor("#387AFF")
                    oneUiPillPaint.alpha = (255 * alphaFrac).toInt().coerceIn(0, 255)
                    canvas.drawRoundRect(settingsEditBtnRect, pillRadius, pillRadius, oneUiPillPaint)
                    oneUiPillPaint.alpha = 255
                } else {
                    val fill = if (pressedEditBtn) keyPressedPaint else actionKeyPaint
                    val origAlpha = fill.alpha
                    fill.alpha = (origAlpha * alphaFrac).toInt().coerceIn(0, 255)
                    canvas.drawRoundRect(settingsEditBtnRect, pillRadius, pillRadius, fill)
                    fill.alpha = origAlpha
                    if (isCustomTheme) {
                        customKeyBorderPaint.alpha = (savedBorderAlpha * alphaFrac).toInt().coerceIn(0, 255)
                        canvas.drawRoundRect(settingsEditBtnRect, pillRadius, pillRadius, customKeyBorderPaint)
                        customKeyBorderPaint.alpha = savedBorderAlpha
                    }
                }
                val fgBase = if (isSettingsEditMode) Color.WHITE else suggestionPaint.color
                val fgColor = Color.argb((Color.alpha(fgBase) * alphaFrac).toInt().coerceIn(0, 255), Color.red(fgBase), Color.green(fgBase), Color.blue(fgBase))
                val editIconSz = if (isFloatingMode) 12f * density else 13.5f * density
                drawOneUiVectorIconOnCanvas(
                    canvas,
                    "edit",
                    settingsEditBtnRect.centerX() - editIconSz * 0.5f,
                    settingsEditBtnRect.centerY() - editIconSz * 0.5f,
                    editIconSz,
                    fgColor,
                    quickIconStrokePaint,
                    quickIconFillPaint,
                    quickIconPath,
                    quickIconRect
                )
                if (needScale) {
                    canvas.restore()
                }
            }

            val morphFromTwoIdle = suggestions.isEmpty() || (!isSettingsToolbarOpen && isSettingsPanelShowing)
            if (morphFromTwoIdle) {
                val emergeAlpha = ((animP - 0.12f) / 0.88f).coerceIn(0f, 1f)
                val emergeScale = 0.72f + 0.28f * emergeAlpha
                if (emergeAlpha > 0.01f) {
                    targetSettingsTabRects.forEach { (tabId, tRect) ->
                        if (tabId != "clipboard" && tabId != "saved") {
                            val qIdx = quickSettingsTabRects.indexOfFirst { it.first == tabId }
                            val isAct = !isSettingsEditMode && tabId == activeSettingsTabId && (isSettingsToolbarOpen || isSettingsPanelShowing)
                            val isPrs = qIdx >= 0 && qIdx == pressedQuickTabIndex
                            drawQuickPill(tabId, tRect, isAct, isPrs, emergeAlpha, emergeScale)
                        }
                    }
                    drawEditButton(emergeAlpha, emergeScale)
                }
                targetSettingsTabRects.forEach { (tabId, tRect) ->
                    if (tabId == "clipboard" || tabId == "saved") {
                        val idleR = idleSettingsTabRects[tabId] ?: tRect
                        morphDrawRect.set(
                            idleR.left + (tRect.left - idleR.left) * animP,
                            idleR.top + (tRect.top - idleR.top) * animP,
                            idleR.right + (tRect.right - idleR.right) * animP,
                            idleR.bottom + (tRect.bottom - idleR.bottom) * animP
                        )
                        val qIdx = quickSettingsTabRects.indexOfFirst { it.first == tabId }
                        val isAct = !isSettingsEditMode && tabId == activeSettingsTabId && (isSettingsToolbarOpen || isSettingsPanelShowing)
                        val isPrs = qIdx >= 0 && qIdx == pressedQuickTabIndex
                        drawQuickPill(tabId, morphDrawRect, isAct, isPrs, 1f, 1f)
                    }
                }
            } else {
                val emergeAlpha = animP.coerceIn(0f, 1f)
                val emergeScale = 0.86f + 0.14f * emergeAlpha
                targetSettingsTabRects.forEach { (tabId, tRect) ->
                    val qIdx = quickSettingsTabRects.indexOfFirst { it.first == tabId }
                    val isAct = !isSettingsEditMode && tabId == activeSettingsTabId && (isSettingsToolbarOpen || isSettingsPanelShowing)
                    val isPrs = qIdx >= 0 && qIdx == pressedQuickTabIndex
                    drawQuickPill(tabId, tRect, isAct, isPrs, emergeAlpha, emergeScale)
                }
                drawEditButton(emergeAlpha, emergeScale)
            }

            quickTabTextPaint.alpha = savedTextAlpha
            quickIconStrokePaint.alpha = savedStrokeAlpha
            quickIconFillPaint.alpha = savedFillAlpha
            actionKeyPaint.alpha = savedActionAlpha
            keyPressedPaint.alpha = savedPressedAlpha
            customKeyBorderPaint.alpha = savedBorderAlpha
            canvas.restore()
        }

        if (mode == KeyboardMode.EMOJI && !emojiViewportRect.isEmpty) {
            if (!emojiRecentHeaderRect.isEmpty && !clearRecentEmojiBtnRect.isEmpty) {
                val savedAlign = emptyHintPaint.textAlign
                val savedSize = emptyHintPaint.textSize
                emptyHintPaint.textAlign = Paint.Align.LEFT
                emptyHintPaint.textSize = if (isFloatingMode) 10f * density else 11f * density
                val hdrLabel = if (isEnglishAppLang) "Recent Used (${emojiItemRects.size})" else "ប្រើថ្មីៗ (${emojiItemRects.size})"
                val hdrY = emojiRecentHeaderRect.centerY() - (emptyHintPaint.descent() + emptyHintPaint.ascent()) / 2f
                canvas.drawText(hdrLabel, emojiRecentHeaderRect.left + 6f * density, hdrY, emptyHintPaint)
                emptyHintPaint.textAlign = savedAlign
                emptyHintPaint.textSize = savedSize

                if (clearRecentEmojiTouchDown) {
                    canvas.save()
                    canvas.scale(0.94f, 0.94f, clearRecentEmojiBtnRect.centerX(), clearRecentEmojiBtnRect.centerY())
                }
                val clrRad = clearRecentEmojiBtnRect.height() * 0.5f
                canvas.drawRoundRect(
                    clearRecentEmojiBtnRect,
                    clrRad,
                    clrRad,
                    if (clearRecentEmojiTouchDown) keyPressedPaint else actionKeyPaint
                )
                if (isCustomTheme) {
                    canvas.drawRoundRect(clearRecentEmojiBtnRect, clrRad, clrRad, customKeyBorderPaint)
                }
                val clearColor = Color.parseColor("#EF4444")
                val clearText = if (isEnglishAppLang) "Clear Recent" else "សម្អាតថ្មីៗ"
                val prevClrSize = quickTabTextPaint.textSize
                val prevClrColor = quickTabTextPaint.color
                val prevClrAlign = quickTabTextPaint.textAlign
                quickTabTextPaint.textSize = if (isFloatingMode) 9f * density else 10f * density
                quickTabTextPaint.color = clearColor
                quickTabTextPaint.textAlign = Paint.Align.LEFT
                val cIconSz = 11.5f * density
                val cGap = 3.5f * density
                val cTextW = quickTabTextPaint.measureText(clearText)
                val cTotalW = (cIconSz + cGap + cTextW).coerceAtMost(clearRecentEmojiBtnRect.width() - 8f * density)
                val cStartX = clearRecentEmojiBtnRect.centerX() - cTotalW * 0.5f
                drawOneUiVectorIconOnCanvas(
                    canvas,
                    "delete_circle",
                    cStartX,
                    clearRecentEmojiBtnRect.centerY() - cIconSz * 0.5f,
                    cIconSz,
                    clearColor,
                    quickIconStrokePaint,
                    quickIconFillPaint,
                    quickIconPath,
                    quickIconRect
                )
                val cTextY = clearRecentEmojiBtnRect.centerY() - (quickTabTextPaint.descent() + quickTabTextPaint.ascent()) / 2f
                canvas.drawText(clearText, cStartX + cIconSz + cGap, cTextY, quickTabTextPaint)
                quickTabTextPaint.textSize = prevClrSize
                quickTabTextPaint.color = prevClrColor
                quickTabTextPaint.textAlign = prevClrAlign
                if (clearRecentEmojiTouchDown) {
                    canvas.restore()
                }
            }
            if (emojiItemRects.isEmpty() && activeEmojiCatIndex == 0) {
                val emptyY = emojiViewportRect.centerY() - (emptyHintPaint.descent() + emptyHintPaint.ascent()) / 2f
                val emptyText = if (isEnglishAppLang) "No recently used emojis yet" else "មិនទាន់មានរូបអារម្មណ៍ប្រើថ្មីៗទេ"
                canvas.drawText(emptyText, emojiViewportRect.centerX(), emptyY, emptyHintPaint)
            } else {
                canvas.save()
                canvas.clipRect(emojiViewportRect)
                canvas.translate(0f, -emojiScrollY)
                val viewTop = emojiViewportRect.top + emojiScrollY
                val viewBottom = emojiViewportRect.bottom + emojiScrollY
                val emRadius = maxOf(9f * density, radiusPx * 0.85f)
                emojiItemRects.forEachIndexed { idx, (emoji, rect) ->
                    if (rect.bottom >= viewTop && rect.top <= viewBottom) {
                        val isPressed = idx == pressedEmojiIndex
                        val fill = if (isPressed) keyPressedPaint else keyPaint
                        if (isPressed) {
                            canvas.save()
                            canvas.scale(0.92f, 0.92f, rect.centerX(), rect.centerY())
                        }
                        canvas.drawRoundRect(rect, emRadius, emRadius, fill)
                        if (isCustomTheme) {
                            canvas.drawRoundRect(rect, emRadius, emRadius, customKeyBorderPaint)
                        }
                        val y = rect.centerY() - (emojiTextPaint.descent() + emojiTextPaint.ascent()) / 2f
                        canvas.drawText(emoji, rect.centerX(), y, emojiTextPaint)
                        if (isPressed) {
                            canvas.restore()
                        }
                    }
                }
                canvas.restore()
            }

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

        val kbClipTop = topInset + suggestionBarHeightPx + 2f * density
        val needsKeyClip = !isStandardStyle && (mode == KeyboardMode.KHMER || mode == KeyboardMode.ENGLISH) && numberRowProgress < 0.999f
        if (needsKeyClip) {
            canvas.save()
            canvas.clipRect(0f, kbClipTop, width.toFloat(), height.toFloat())
        }

        for (kr in keyRects) {
            val isAnimNumRowKey = needsKeyClip && numberRowKeyIds.contains(kr.key.id)
            val numAlphaRatio = if (isAnimNumRowKey) ((numberRowProgress - 0.10f) / 0.90f).coerceIn(0f, 1f) else 1f
            val numScaleX = if (isAnimNumRowKey) (0.94f + 0.06f * numberRowProgress) else 1f
            val numScaleY = if (isAnimNumRowKey) (0.78f + 0.22f * numberRowProgress) else 1f

            val activePs = pointerStates.values.firstOrNull { !it.cancelled && it.keyRect.key.id == kr.key.id }
            val isPressed = activePs != null
            val isReleasing = !isPressed && lastReleasedKey?.key?.id == kr.key.id && releaseAnimProgress > 0.01f
            val isFlickEngaged = activePs != null && (activePs.dragState == DragState.FLICK_DOWN || activePs.dragState == DragState.FLICK_UP)
            val flickProg = activePs?.flickProgress ?: 0f
            val isActiveEmojiCat = kr.key.role == KeyRole.EMOJI_CAT_TAB && kr.key.bottom?.toIntOrNull() == activeEmojiCatIndex
            val isBlueActiveKey = (kr.key.role == KeyRole.SYMBOLS_TOGGLE && mode == KeyboardMode.SYMBOLS) ||
                (kr.key.role == KeyRole.EMOJI_TOGGLE && mode == KeyboardMode.EMOJI)

            val pressScale = when {
                isPressed -> 1f - 0.045f * pressAnimProgress
                isReleasing -> 1f - 0.045f * releaseAnimProgress
                else -> 1f
            }
            val slideX = if (!isStandardStyle && activePs != null && activePs.keyRect.key.role == KeyRole.CHARACTER) {
                (activePs.flickDx * 0.14f).coerceIn(-3.5f * density, 3.5f * density)
            } else 0f
            val slideY = if (!isStandardStyle && activePs != null && activePs.keyRect.key.role == KeyRole.CHARACTER) {
                (activePs.flickDy * 0.14f).coerceIn(-2.5f * density, 4.5f * density)
            } else 0f
            val needsTransform = pressScale < 0.999f || abs(slideX) > 0.1f || abs(slideY) > 0.1f || isAnimNumRowKey
            if (needsTransform) {
                canvas.save()
                canvas.translate(slideX, slideY)
                canvas.scale(pressScale * numScaleX, pressScale * numScaleY, kr.rect.centerX(), kr.rect.centerY())
            }

            var savedShadowAlpha = 255
            var savedKeyAlpha = 255
            var savedPressedAlpha = 255
            var savedFlickAlpha = 255
            var savedActionAlpha = 255
            var savedEnterAlpha = 255
            var savedTopAlpha = 255
            var savedBotAlpha = 255
            var savedEnterTextAlpha = 255

            if (isAnimNumRowKey) {
                savedShadowAlpha = keyShadowPaint.alpha
                savedKeyAlpha = keyPaint.alpha
                savedPressedAlpha = keyPressedPaint.alpha
                savedFlickAlpha = keyFlickPaint.alpha
                savedActionAlpha = actionKeyPaint.alpha
                savedEnterAlpha = enterKeyPaint.alpha
                savedTopAlpha = topCharPaint.alpha
                savedBotAlpha = bottomCharPaint.alpha
                savedEnterTextAlpha = enterTextPaint.alpha

                keyShadowPaint.alpha = (savedShadowAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                keyPaint.alpha = (savedKeyAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                keyPressedPaint.alpha = (savedPressedAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                keyFlickPaint.alpha = (savedFlickAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                actionKeyPaint.alpha = (savedActionAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                enterKeyPaint.alpha = (savedEnterAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                topCharPaint.alpha = (savedTopAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                bottomCharPaint.alpha = (savedBotAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                enterTextPaint.alpha = (savedEnterTextAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
            }

            if (!isCustomTheme) {
                val shadowDy = 1.5f * density
                tempShadowRect.set(kr.rect.left, kr.rect.top + shadowDy, kr.rect.right, kr.rect.bottom + shadowDy)
                canvas.drawRoundRect(tempShadowRect, radiusPx, radiusPx, keyShadowPaint)
            }

            val fillPaint = when {
                isBlueActiveKey -> enterKeyPaint
                kr.key.role == KeyRole.SPACE_CENTER && spaceCursorMode -> enterKeyPaint
                isFlickEngaged -> keyFlickPaint
                isPressed || isReleasing || isActiveEmojiCat -> keyPressedPaint
                kr.key.role == KeyRole.CHARACTER || kr.key.role == KeyRole.EMOJI_ITEM ||
                    kr.key.role == KeyRole.SPACE_CENTER ||
                    kr.key.role == KeyRole.SPACE_LEFT_PUNCT || kr.key.role == KeyRole.SPACE_RIGHT_PUNCT -> keyPaint
                else -> actionKeyPaint
            }
            canvas.drawRoundRect(kr.rect, radiusPx, radiusPx, fillPaint)
            if (isCustomTheme) {
                val savedBorderAlpha = customKeyBorderPaint.alpha
                if (isAnimNumRowKey) {
                    customKeyBorderPaint.alpha = (savedBorderAlpha * numAlphaRatio).toInt().coerceIn(0, 255)
                }
                canvas.drawRoundRect(kr.rect, radiusPx, radiusPx, customKeyBorderPaint)
                if (isAnimNumRowKey) {
                    customKeyBorderPaint.alpha = savedBorderAlpha
                }
            }

            if (kr.key.role == KeyRole.EMOJI_TOGGLE) {
                drawEmojiOutlineIcon(canvas, kr.rect, if (isBlueActiveKey) Color.WHITE else topCharPaint.color)
            } else if (kr.key.role == KeyRole.SHIFT) {
                val shiftTint = if (standardShift != ShiftState.OFF) Color.parseColor("#3B82F6") else topCharPaint.color
                drawShiftArrowIcon(canvas, kr.rect, shiftTint, standardShift == ShiftState.CAPS)
            } else if (kr.key.role == KeyRole.ENTER) {
                drawOneUiEnterIcon(canvas, kr.rect, topCharPaint.color)
            } else if (isBlueActiveKey) {
                val y = kr.rect.centerY() - (enterTextPaint.descent() + enterTextPaint.ascent()) / 2f
                canvas.drawText(kr.key.top, kr.rect.centerX(), y, enterTextPaint)
            } else if (!isStandardStyle && kr.key.bottom != null && kr.key.role == KeyRole.CHARACTER) {
                val topY = kr.rect.top + kr.rect.height() * 0.41f - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                val botY = kr.rect.top + kr.rect.height() * 0.77f - (bottomCharPaint.descent() + bottomCharPaint.ascent()) / 2f
                if (flickProg > 0.05f) {
                    val savedTopAlphaInner = topCharPaint.alpha
                    val savedBotSize = bottomCharPaint.textSize
                    val savedBotColor = bottomCharPaint.color
                    topCharPaint.alpha = (savedTopAlphaInner * (1f - 0.68f * flickProg)).toInt().coerceIn(0, 255)
                    canvas.drawText(kr.key.top, kr.rect.centerX(), topY, topCharPaint)
                    topCharPaint.alpha = savedTopAlphaInner

                    val boostScale = 1f + 0.32f * flickProg
                    bottomCharPaint.textSize = savedBotSize * boostScale
                    if (isFlickEngaged) {
                        bottomCharPaint.color = flickAccentTextColor
                    }
                    val liftedBotY = botY - (4.5f * density * flickProg)
                    canvas.drawText(kr.key.bottom, kr.rect.centerX(), liftedBotY, bottomCharPaint)
                    bottomCharPaint.textSize = savedBotSize
                    bottomCharPaint.color = savedBotColor
                } else {
                    canvas.drawText(kr.key.top, kr.rect.centerX(), topY, topCharPaint)
                    canvas.drawText(kr.key.bottom, kr.rect.centerX(), botY, bottomCharPaint)
                }
            } else if (kr.key.role == KeyRole.SPACE_CENTER) {
                val savedBadge = spaceSavedBadgeText
                val showSavedBadge = !savedBadge.isNullOrEmpty() && SystemClock.uptimeMillis() < spaceSavedBadgeUntilMs
                if (spaceCursorMode) {
                    val y = kr.rect.centerY() - (enterTextPaint.descent() + enterTextPaint.ascent()) / 2f
                    val cursorLabel = if (isEnglishAppLang) "◀   Cursor   ▶" else "◀   ទស្សន៍ទ្រនិច   ▶"
                    canvas.drawText(cursorLabel, kr.rect.centerX(), y, enterTextPaint)
                } else if (showSavedBadge && savedBadge != null) {
                    val savedSize = topCharPaint.textSize
                    val savedColor = topCharPaint.color
                    topCharPaint.textSize = savedSize * 0.78f
                    topCharPaint.color = accentPrimaryColor
                    val sy = kr.rect.centerY() - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                    canvas.drawText("✓ $savedBadge", kr.rect.centerX(), sy, topCharPaint)
                    topCharPaint.color = savedColor
                    topCharPaint.textSize = savedSize
                } else if (isStandardStyle) {
                    val spaceLabel = if (isEnglishEffective()) "English (US)" else "ខ្មែរយូនីកូដ"
                    val savedSize = topCharPaint.textSize
                    val savedAlpha = topCharPaint.alpha
                    topCharPaint.textSize = savedSize * 0.76f
                    val sy = kr.rect.centerY() - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                    canvas.drawText(spaceLabel, kr.rect.centerX(), sy, topCharPaint)
                    topCharPaint.alpha = (savedAlpha * 0.65f).toInt().coerceIn(0, 255)
                    val arrowInset = 13f * density
                    canvas.drawText("‹", kr.rect.left + arrowInset, sy, topCharPaint)
                    canvas.drawText("›", kr.rect.right - arrowInset, sy, topCharPaint)
                    topCharPaint.alpha = savedAlpha
                    topCharPaint.textSize = savedSize
                } else {
                    val spaceLabel = if (isEnglishEffective()) "Space" else "ដកឃ្លា"
                    val y = kr.rect.centerY() - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                    canvas.drawText(spaceLabel, kr.rect.centerX(), y, topCharPaint)
                }
            } else {
                val label = if (isStandardStyle && kr.key.role == KeyRole.CHARACTER) {
                    KhmerFlickLayout.formatStandardKeyLabel(kr.key.top)
                } else {
                    kr.key.top
                }
                val y = kr.rect.centerY() - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                canvas.drawText(label, kr.rect.centerX(), y, topCharPaint)
                if (kr.key.role == KeyRole.SPACE_RIGHT_PUNCT && !isEnglishEffective() && kr.key.top == "។") {
                    val savedBotSize = bottomCharPaint.textSize
                    val savedBotAlign = bottomCharPaint.textAlign
                    val savedBotAlphaInner = bottomCharPaint.alpha
                    bottomCharPaint.textSize = savedBotSize * 0.80f
                    bottomCharPaint.textAlign = Paint.Align.RIGHT
                    bottomCharPaint.alpha = (savedBotAlphaInner * 0.72f).toInt().coerceIn(0, 255)
                    canvas.drawText("ៈ", kr.rect.right - 5.5f * density, kr.rect.top + 11.5f * density, bottomCharPaint)
                    bottomCharPaint.textSize = savedBotSize
                    bottomCharPaint.textAlign = savedBotAlign
                    bottomCharPaint.alpha = savedBotAlphaInner
                }
            }

            if (isAnimNumRowKey) {
                keyShadowPaint.alpha = savedShadowAlpha
                keyPaint.alpha = savedKeyAlpha
                keyPressedPaint.alpha = savedPressedAlpha
                keyFlickPaint.alpha = savedFlickAlpha
                actionKeyPaint.alpha = savedActionAlpha
                enterKeyPaint.alpha = savedEnterAlpha
                topCharPaint.alpha = savedTopAlpha
                bottomCharPaint.alpha = savedBotAlpha
                enterTextPaint.alpha = savedEnterTextAlpha
            }

            if (needsTransform) {
                canvas.restore()
            }
        }

        if (needsKeyClip) {
            canvas.restore()
        }
    }

    private fun clearAllPointers() {
        for (ps in pointerStates.values) {
            ps.velocityTracker?.recycle()
            ps.velocityTracker = null
        }
        pointerStates.clear()
        primaryPointerId = -1
        longPressTargetPointerId = -1
        spaceLongPressTargetId = -1
        punctLongPressTargetId = -1
        spaceCursorMode = false
        spaceCursorPointerId = -1
        spaceCursorAccDx = 0f
        twoFingerTrackActive = false
        floatingBarDragTracking = false
        quickTabTouchTracking = false
        pressedQuickTabIndex = -1
        emojiCatBarTouchTracking = false
        pressedEmojiCatBarIndex = -1
        clearRecentEmojiTouchDown = false
        sugTouchTracking = false
        sugIsDragging = false
        pressedSuggestionIndex = -1
        sugVelTracker?.recycle()
        sugVelTracker = null
    }

    private fun resetTwoFingerState() {
        twoFingerTrackActive = false
        twoFingerGestureLocked = false
        twoFingerDidDecide = false
        twoFingerDirection = 0
        twoFingerVelTracker?.recycle()
        twoFingerVelTracker = null
    }

    private fun finishTwoFingerRowToggle() {
        if (twoFingerDidDecide) return
        twoFingerDidDecide = true
        twoFingerVelTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
        val vy = twoFingerVelTracker?.yVelocity ?: 0f
        val dragDeltaProgress = abs(numberRowProgress - twoFingerLockBaseProgress)
        val targetVisible = when {
            vy < -220f * density -> true
            vy > 220f * density -> false
            dragDeltaProgress > 0.06f -> {
                if (twoFingerLockBaseProgress < 0.5f) numberRowProgress >= 0.30f else numberRowProgress > 0.70f
            }
            twoFingerDirection < 0 -> true
            twoFingerDirection > 0 -> false
            else -> numberRowProgress >= 0.5f
        }
        if (vibrationEnabled) {
            performKeyVibration(kind = 1)
        }
        showNumberRow = targetVisible
        listener?.onNumberRowVisibleChanged(targetVisible)
        animateNumberRowTo(targetVisible)
    }

    private fun findHitKey(x: Float, y: Float): KeyRect? {
        keyRects.firstOrNull { it.rect.contains(x, y) }?.let { return it }
        if (y < paddingTop + suggestionBarHeightPx - 4f * density) return null
        var best: KeyRect? = null
        var bestDistSq = keyHitMarginPx * keyHitMarginPx
        for (kr in keyRects) {
            val r = kr.rect
            val cx = x.coerceIn(r.left, r.right)
            val cy = y.coerceIn(r.top, r.bottom)
            val dx = x - cx
            val dy = y - cy
            val distSq = dx * dx + dy * dy
            if (distSq <= bestDistSq) {
                bestDistSq = distSq
                best = kr
            }
        }
        return best
    }

    private fun evaluateDragState(ps: PointerState, curX: Float, curY: Float, isRelease: Boolean): DragState {
        val dx = curX - ps.downX
        val dy = curY - ps.downY
        val key = ps.keyRect.key
        var vx = 0f
        var vy = 0f
        if (isRelease) {
            ps.velocityTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
            vx = ps.velocityTracker?.xVelocity ?: 0f
            vy = ps.velocityTracker?.yVelocity ?: 0f
        }

        if (key.role == KeyRole.SPACE_CENTER) {
            return when {
                ps.dragState == DragState.SWIPE_LANG && abs(dx) > 10f * density -> DragState.SWIPE_LANG
                abs(dx) > swipeLangThresholdPx && abs(dx) > abs(dy) * 1.05f -> DragState.SWIPE_LANG
                isRelease && abs(vx) > flickMinVelocityPx && abs(dx) > 9f * density && abs(dx) > abs(dy) * 1.1f -> DragState.SWIPE_LANG
                ps.dragState == DragState.FLICK_UP && dy < -flickReleaseThresholdPx -> DragState.FLICK_UP
                dy < -flickThresholdPx && -dy >= abs(dx) * 0.60f -> DragState.FLICK_UP
                isRelease && vy < -flickMinVelocityPx && dy < -7f * density && -dy >= abs(dx) * 0.60f -> DragState.FLICK_UP
                else -> DragState.TAP
            }
        }

        if (key.role == KeyRole.CHARACTER) {
            if (isStandardStyle) {
                return DragState.TAP
            }
            if (ps.dragState == DragState.SWIPE_DELETE ||
                (ps.dragState != DragState.FLICK_DOWN && dx < -swipeDeleteStartPx && abs(dx) > abs(dy) * 1.25f)
            ) {
                return DragState.SWIPE_DELETE
            }
            if (ps.dragState == DragState.SWIPE_RIGHT ||
                (ps.dragState != DragState.FLICK_DOWN && dx > 48f * density && abs(dx) > abs(dy) * 1.4f)
            ) {
                return DragState.SWIPE_RIGHT
            }
            if (key.bottom != null) {
                if (ps.dragState == DragState.FLICK_DOWN && dy > flickReleaseThresholdPx) {
                    return DragState.FLICK_DOWN
                }
                if (dy > flickThresholdPx && dy >= abs(dx) * 0.65f) {
                    return DragState.FLICK_DOWN
                }
                if (isRelease && vy > flickMinVelocityPx && dy > 7f * density && dy >= abs(dx) * 0.65f) {
                    return DragState.FLICK_DOWN
                }
            }
            return DragState.TAP
        }

        if (!isStandardStyle && (key.role == KeyRole.SPACE_LEFT_PUNCT || key.role == KeyRole.SPACE_RIGHT_PUNCT) && key.bottom != null) {
            if (ps.dragState == DragState.FLICK_UP && dy < -flickReleaseThresholdPx) {
                return DragState.FLICK_UP
            }
            if (dy < -flickThresholdPx && -dy >= abs(dx) * 0.60f) {
                return DragState.FLICK_UP
            }
            if (isRelease && vy < -flickMinVelocityPx && dy < -7f * density && -dy >= abs(dx) * 0.60f) {
                return DragState.FLICK_UP
            }
        }

        return DragState.TAP
    }

    private fun updatePreviewForPointer(ps: PointerState) {
        val dx = ps.lastX - ps.downX
        val dy = ps.lastY - ps.downY
        when (ps.keyRect.key.role) {
            KeyRole.CHARACTER -> {
                val topLabel = if (isStandardStyle) KhmerFlickLayout.formatStandardKeyLabel(ps.keyRect.key.top) else ps.keyRect.key.top
                when (ps.dragState) {
                    DragState.SWIPE_DELETE -> showPreview(ps.keyRect, "⌫", isAccent = false, glideDx = dx, glideDy = dy)
                    DragState.SWIPE_RIGHT -> showPreview(ps.keyRect, "!@#", isAccent = true, glideDx = dx, glideDy = dy)
                    DragState.FLICK_DOWN -> showPreview(
                        ps.keyRect,
                        ps.keyRect.key.bottom ?: topLabel,
                        isAccent = true,
                        glideDx = dx,
                        glideDy = dy
                    )
                    else -> showPreview(ps.keyRect, topLabel, isAccent = false, glideDx = dx, glideDy = dy)
                }
            }
            KeyRole.SPACE_LEFT_PUNCT, KeyRole.SPACE_RIGHT_PUNCT -> {
                if (ps.dragState == DragState.FLICK_UP) {
                    showPreview(ps.keyRect, ps.keyRect.key.bottom ?: "", isAccent = true, glideDx = dx, glideDy = dy)
                } else {
                    dismissPreview()
                }
            }
            KeyRole.SPACE_CENTER -> {
                when (ps.dragState) {
                    DragState.SWIPE_LANG -> showPreview(
                        ps.keyRect,
                        if (isEnglishAppLang) "Khmer ↔ EN" else "ខ្មែរ ↔ អង់គ្លេស",
                        isAccent = true,
                        glideDx = dx,
                        glideDy = dy
                    )
                    DragState.FLICK_UP -> showPreview(
                        ps.keyRect,
                        if (!isEnglishEffective() && zeroSpaceEnabled) {
                            if (isEnglishAppLang) "ZWSP" else "ចន្លោះតភ្ជាប់"
                        } else {
                            if (isEnglishAppLang) "Space" else "ដកឃ្លា"
                        },
                        isAccent = true,
                        glideDx = dx,
                        glideDy = dy
                    )
                    else -> dismissPreview()
                }
            }
            else -> Unit
        }
    }

    private fun flushOlderPointers(beforeTime: Long) {
        val pending = pointerStates.values
            .filter {
                !it.committed &&
                    !it.cancelled &&
                    it.downTime <= beforeTime &&
                    (it.keyRect.key.role == KeyRole.CHARACTER ||
                        it.keyRect.key.role == KeyRole.SPACE_CENTER ||
                        it.keyRect.key.role == KeyRole.SPACE_LEFT_PUNCT ||
                        it.keyRect.key.role == KeyRole.SPACE_RIGHT_PUNCT ||
                        it.keyRect.key.role == KeyRole.ENTER)
            }
            .sortedBy { it.downTime }
        for (older in pending) {
            commitPointer(older, older.lastX, older.lastY)
        }
    }

    private fun commitPointer(ps: PointerState, upX: Float, upY: Float) {
        if (ps.committed || ps.cancelled) return
        ps.committed = true
        if (ps.longPressHandled) return

        val finalState = evaluateDragState(ps, upX, upY, isRelease = true)
        if (!isStandardStyle && (finalState == DragState.SWIPE_DELETE || ps.deletedSteps > 0)) {
            lastSpaceTapTimeMs = 0L
            if (ps.deletedSteps == 0) {
                dispatchBackspace()
            }
            return
        }
        if (!isStandardStyle && finalState == DragState.SWIPE_RIGHT) {
            lastSpaceTapTimeMs = 0L
            mode = if (mode == KeyboardMode.SYMBOLS) previousLang else {
                previousLang = if (mode == KeyboardMode.ENGLISH) KeyboardMode.ENGLISH else KeyboardMode.KHMER
                KeyboardMode.SYMBOLS
            }
            requestLayout()
            buildLayoutRects()
            return
        }

        when (ps.keyRect.key.role) {
            KeyRole.CHARACTER -> {
                lastSpaceTapTimeMs = 0L
                val out = if (!isStandardStyle && finalState == DragState.FLICK_DOWN) {
                    ps.keyRect.key.bottom ?: ps.keyRect.key.top
                } else {
                    ps.keyRect.key.top
                }
                dispatchTypedText(out)
                if (isStandardStyle && standardShift == ShiftState.ON) {
                    standardShift = ShiftState.OFF
                    buildLayoutRects()
                }
            }
            KeyRole.SHIFT -> {
                lastSpaceTapTimeMs = 0L
                val now = System.currentTimeMillis()
                standardShift = when (standardShift) {
                    ShiftState.OFF -> {
                        lastShiftTapMs = now
                        ShiftState.ON
                    }
                    ShiftState.ON -> {
                        if (now - lastShiftTapMs < 360L) ShiftState.CAPS else ShiftState.OFF
                    }
                    ShiftState.CAPS -> ShiftState.OFF
                }
                requestLayout()
                buildLayoutRects()
            }
            KeyRole.SYM_PAGE_TOGGLE -> {
                lastSpaceTapTimeMs = 0L
                standardSymPage = if (standardSymPage == 1) 2 else 1
                buildLayoutRects()
            }
            KeyRole.SPACE_LEFT_PUNCT, KeyRole.SPACE_RIGHT_PUNCT -> {
                lastSpaceTapTimeMs = 0L
                val out = if (!isStandardStyle && finalState == DragState.FLICK_UP) {
                    ps.keyRect.key.bottom ?: ps.keyRect.key.top
                } else {
                    ps.keyRect.key.top
                }
                dispatchTypedText(out)
            }
            KeyRole.SPACE_CENTER -> {
                when (finalState) {
                    DragState.SWIPE_LANG -> {
                        lastSpaceTapTimeMs = 0L
                        val nextLang = if (isEnglishEffective()) KeyboardMode.KHMER else KeyboardMode.ENGLISH
                        if (nextLang == KeyboardMode.ENGLISH) {
                            KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(context)
                        }
                        previousLang = nextLang
                        mode = nextLang
                        standardShift = ShiftState.OFF
                        standardSymPage = 1
                        emojiScroller.abortAnimation()
                        requestLayout()
                        buildLayoutRects()
                    }
                    DragState.FLICK_UP -> {
                        lastSpaceTapTimeMs = 0L
                        val out = if (!isEnglishEffective() && zeroSpaceEnabled) "\u200B" else " "
                        dispatchTypedText(out)
                    }
                    else -> {
                        if (isAddSavedWordMode) {
                            lastSpaceTapTimeMs = 0L
                            dispatchTypedText(" ")
                        } else {
                            val now = SystemClock.uptimeMillis()
                            val isDoubleSpace = lastSpaceTapTimeMs > 0L && (now - lastSpaceTapTimeMs) <= 340L
                            if (isDoubleSpace) {
                                lastSpaceTapTimeMs = 0L
                                val savedWord = listener?.onDoubleSpaceSaveWord()
                                if (savedWord != null) {
                                    performKeyVibration(kind = 1)
                                    spaceSavedBadgeText = savedWord
                                    spaceSavedBadgeUntilMs = now + 380L
                                    repeatHandler.removeCallbacks(clearSavedBadgeRunnable)
                                    repeatHandler.postDelayed(clearSavedBadgeRunnable, 400L)
                                    invalidate()
                                } else {
                                    listener?.onCommitText(" ")
                                }
                            } else {
                                lastSpaceTapTimeMs = now
                                listener?.onCommitText(" ")
                            }
                        }
                    }
                }
            }
            KeyRole.SYMBOLS_TOGGLE -> {
                mode = if (mode == KeyboardMode.SYMBOLS) previousLang else {
                    if (mode == KeyboardMode.KHMER || mode == KeyboardMode.ENGLISH) {
                        previousLang = mode
                    }
                    standardSymPage = 1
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
                    loadRecentEmojis()
                    activeEmojiCatIndex = if (recentEmojis.isNotEmpty()) 0 else 1
                    emojiScrollY = 0f
                    emojiScroller.abortAnimation()
                    KeyboardMode.EMOJI
                }
                requestLayout()
                buildLayoutRects()
            }
            KeyRole.EMOJI_CAT_TAB -> {
                activeEmojiCatIndex = ps.keyRect.key.bottom?.toIntOrNull() ?: 1
                emojiScrollY = 0f
                emojiScroller.abortAnimation()
                buildLayoutRects()
            }
            KeyRole.EMOJI_ITEM -> {
                recordRecentEmoji(ps.keyRect.key.top)
                if (activeEmojiCatIndex == 0) buildLayoutRects()
                dispatchTypedText(ps.keyRect.key.top)
            }
            KeyRole.BACKSPACE -> Unit
            KeyRole.ENTER -> {
                if (isAddSavedWordMode) {
                    confirmAddSavedWord()
                } else {
                    listener?.onEnter()
                }
            }
        }
    }

    private fun handleKeyDownPointer(pid: Int, x: Float, y: Float, downTime: Long, event: MotionEvent): Boolean {
        val hit = findHitKey(x, y) ?: return false
        val vt = VelocityTracker.obtain().apply { addMovement(event) }
        val ps = PointerState(
            pointerId = pid,
            keyRect = hit,
            downX = x,
            downY = y,
            downTime = downTime,
            velocityTracker = vt
        )
        pointerStates[pid] = ps
        primaryPointerId = pid
        lastReleasedKey = null
        releaseAnimator?.cancel()
        holdPreviewUntilMs = 0L
        if (hit.key.role != KeyRole.SPACE_CENTER) {
            lastSpaceTapTimeMs = 0L
        }
        startPressAnim()
        triggerKeyFeedback(hit.key.role)

        if (hit.key.role == KeyRole.BACKSPACE) {
            dispatchBackspace()
            repeatHandler.removeCallbacks(repeatBackspaceRunnable)
            repeatHandler.postDelayed(repeatBackspaceRunnable, 340L)
        } else if (hit.key.role == KeyRole.SYMBOLS_TOGGLE) {
            longPressTargetPointerId = pid
            repeatHandler.removeCallbacks(longPressThemeRunnable)
            repeatHandler.postDelayed(longPressThemeRunnable, 420L)
        } else if (hit.key.role == KeyRole.SPACE_RIGHT_PUNCT && !isEnglishEffective() && hit.key.top == "។") {
            punctLongPressTargetId = pid
            repeatHandler.removeCallbacks(longPressPunctRunnable)
            repeatHandler.postDelayed(longPressPunctRunnable, 380L)
            dismissPreview()
        } else if (hit.key.role == KeyRole.SPACE_CENTER) {
            spaceLongPressTargetId = pid
            repeatHandler.removeCallbacks(longPressSpaceCursorRunnable)
            repeatHandler.postDelayed(longPressSpaceCursorRunnable, 520L)
            dismissPreview()
        } else if (hit.key.role == KeyRole.CHARACTER) {
            val previewChar = if (isStandardStyle) KhmerFlickLayout.formatStandardKeyLabel(hit.key.top) else hit.key.top
            showPreview(hit, previewChar, isAccent = false)
        } else {
            dismissPreview()
        }
        invalidate()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (floatingBarDragTracking) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    listener?.onFloatingBarDragMove(event.rawX, event.rawY)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    floatingBarDragTracking = false
                    listener?.onFloatingBarDragEnd()
                    return true
                }
                else -> return true
            }
        }
        if (addWordActionTouch != 0) {
            when (event.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    val action = addWordActionTouch
                    addWordActionTouch = 0
                    if (action == 1 && addWordSaveBtnRect.contains(event.x, event.y)) {
                        triggerKeyFeedback(null)
                        confirmAddSavedWord()
                    } else if (action == 2 && addWordCancelBtnRect.contains(event.x, event.y)) {
                        triggerKeyFeedback(null)
                        cancelAddSavedWord()
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    addWordActionTouch = 0
                    return true
                }
                else -> return true
            }
        }
        if (quickTabTouchTracking) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val movedDist = abs(event.x - quickTabDownX) + abs(event.y - quickTabDownY)
                    if (isFloatingMode && movedDist > touchSlop) {
                        quickTabTouchTracking = false
                        pressedQuickTabIndex = -1
                        pressedEditBtn = false
                        floatingBarDragTracking = true
                        listener?.onFloatingBarDragStart(event.rawX, event.rawY)
                        invalidate()
                        return true
                    }
                    val idx = quickSettingsTabRects.indexOfFirst { it.second.contains(event.x, event.y) }
                    val hitEdit = isSettingsToolbarOpen && !settingsEditBtnRect.isEmpty && settingsEditBtnRect.contains(event.x, event.y)
                    if (idx != pressedQuickTabIndex || hitEdit != pressedEditBtn) {
                        pressedQuickTabIndex = idx
                        pressedEditBtn = hitEdit
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val releasedIdx = quickSettingsTabRects.indexOfFirst { it.second.contains(event.x, event.y) }
                    val releasedEdit = isSettingsToolbarOpen && !settingsEditBtnRect.isEmpty && settingsEditBtnRect.contains(event.x, event.y)
                    val targetIdx = if (pressedQuickTabIndex >= 0 && pressedQuickTabIndex == releasedIdx) {
                        pressedQuickTabIndex
                    } else {
                        -1
                    }
                    val wasPressedEdit = pressedEditBtn
                    quickTabTouchTracking = false
                    pressedQuickTabIndex = -1
                    pressedEditBtn = false

                    if (wasPressedEdit && releasedEdit) {
                        triggerKeyFeedback(null)
                        if (quickTabWasPopupOpen && quickTabPrevEditMode) {
                            invalidate()
                        } else {
                            isSettingsToolbarOpen = true
                            isSettingsEditMode = true
                            activeSettingsTabId = null
                            showSettingsPopup(null, editMode = true, openToolbar = true)
                        }
                    } else if (targetIdx in quickSettingsTabRects.indices) {
                        val tabId = quickSettingsTabRects[targetIdx].first
                        triggerKeyFeedback(null)
                        if (quickTabWasPopupOpen && !quickTabPrevEditMode && quickTabPrevActiveId == tabId) {
                            if (isSettingsToolbarOpen) {
                                invalidate()
                            } else {
                                dismissSettingsPanel(animate = true)
                                isSettingsEditMode = false
                                activeSettingsTabId = null
                                rebuildSuggestionRects()
                                invalidate()
                            }
                        } else {
                            val keepToolbar = isSettingsToolbarOpen
                            isSettingsEditMode = false
                            activeSettingsTabId = tabId
                            rebuildSuggestionRects()
                            showSettingsPopup(tabId, editMode = false, openToolbar = keepToolbar)
                        }
                    } else {
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    quickTabTouchTracking = false
                    pressedQuickTabIndex = -1
                    pressedEditBtn = false
                    invalidate()
                    return true
                }
                else -> return true
            }
        }
        if (emojiCatBarTouchTracking) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val movedDist = abs(event.x - emojiCatBarDownX) + abs(event.y - emojiCatBarDownY)
                    if (isFloatingMode && movedDist > touchSlop) {
                        emojiCatBarTouchTracking = false
                        pressedEmojiCatBarIndex = -1
                        floatingBarDragTracking = true
                        listener?.onFloatingBarDragStart(event.rawX, event.rawY)
                        invalidate()
                        return true
                    }
                    val hitIdx = emojiCatBarRects.indexOfFirst { it.second.contains(event.x, event.y) }
                    val newCatIdx = if (hitIdx >= 0) emojiCatBarRects[hitIdx].first else -1
                    if (newCatIdx != pressedEmojiCatBarIndex) {
                        pressedEmojiCatBarIndex = newCatIdx
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val hitIdx = emojiCatBarRects.indexOfFirst { it.second.contains(event.x, event.y) }
                    val releasedCatIdx = if (hitIdx >= 0) emojiCatBarRects[hitIdx].first else -1
                    val targetCatIdx = if (pressedEmojiCatBarIndex >= 0 && pressedEmojiCatBarIndex == releasedCatIdx) {
                        pressedEmojiCatBarIndex
                    } else {
                        -1
                    }
                    emojiCatBarTouchTracking = false
                    pressedEmojiCatBarIndex = -1
                    if (targetCatIdx >= 0) {
                        triggerKeyFeedback(KeyRole.EMOJI_CAT_TAB)
                        activeEmojiCatIndex = targetCatIdx
                        emojiScrollY = 0f
                        emojiScroller.abortAnimation()
                        buildLayoutRects()
                    }
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    emojiCatBarTouchTracking = false
                    pressedEmojiCatBarIndex = -1
                    invalidate()
                    return true
                }
                else -> return true
            }
        }
        if (sugTouchTracking) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    sugVelTracker?.addMovement(event)
                    val dxFromDown = event.x - sugDownX
                    if (!sugIsDragging && abs(dxFromDown) > touchSlop * 0.65f) {
                        sugIsDragging = true
                        pressedSuggestionIndex = -1
                    }
                    if (sugIsDragging && sugMaxScrollX > 0f) {
                        val deltaX = sugTouchLastX - event.x
                        sugScrollX = (sugScrollX + deltaX).coerceIn(0f, sugMaxScrollX)
                        sugTouchLastX = event.x
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    sugVelTracker?.addMovement(event)
                    sugVelTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                    val vx = sugVelTracker?.xVelocity ?: 0f
                    sugVelTracker?.recycle()
                    sugVelTracker = null

                    if (sugIsDragging) {
                        if (abs(vx) > minFlingVelocity && sugMaxScrollX > 0f) {
                            sugScroller.fling(
                                sugScrollX.toInt(),
                                0,
                                (-vx).toInt(),
                                0,
                                0,
                                sugMaxScrollX.toInt(),
                                0,
                                0
                            )
                            postInvalidateOnAnimation()
                        }
                    } else {
                        val worldX = event.x + sugScrollX
                        val idx = if (pressedSuggestionIndex >= 0) {
                            pressedSuggestionIndex
                        } else {
                            suggestionRects.indexOfFirst { worldX >= it.second.left && worldX <= it.second.right }
                        }
                        if (idx in suggestionRects.indices) {
                            val chosen = suggestionRects[idx].first
                            triggerKeyFeedback(null)
                            listener?.onApplySuggestion(chosen)
                        }
                    }
                    sugTouchTracking = false
                    sugIsDragging = false
                    pressedSuggestionIndex = -1
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    sugVelTracker?.recycle()
                    sugVelTracker = null
                    sugTouchTracking = false
                    sugIsDragging = false
                    pressedSuggestionIndex = -1
                    invalidate()
                    return true
                }
            }
        }
        if (clearRecentEmojiTouchDown) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val inside = clearRecentEmojiBtnRect.contains(event.x, event.y)
                    if (!inside) {
                        clearRecentEmojiTouchDown = false
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val inside = clearRecentEmojiBtnRect.contains(event.x, event.y)
                    clearRecentEmojiTouchDown = false
                    if (inside) {
                        triggerKeyFeedback(KeyRole.CHARACTER)
                        clearRecentEmojis()
                    } else {
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    clearRecentEmojiTouchDown = false
                    invalidate()
                    return true
                }
            }
            return true
        }
        if (emojiTouchTracking) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
                    val dyFromDown = event.y - emojiDownY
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
                            val chosen = emojiItemRects[idx].first
                            triggerKeyFeedback(KeyRole.CHARACTER)
                            recordRecentEmoji(chosen)
                            if (activeEmojiCatIndex == 0) {
                                buildLayoutRects()
                            }
                            dispatchTypedText(chosen)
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

        if (suppressTouchUntilAllUp) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (twoFingerGestureLocked && !twoFingerDidDecide) {
                        twoFingerVelTracker?.addMovement(event)
                        if (event.pointerCount >= 2) {
                            val rawOff = event.rawY - event.y
                            val curScreenAvgY = ((event.getY(0) + event.getY(1)) / 2f) + rawOff
                            val deltaY = curScreenAvgY - twoFingerLockScreenAvgY
                            val dragSpan = 56f * density
                            numberRowProgress = (twoFingerLockBaseProgress - deltaY / dragSpan).coerceIn(0f, 1f)
                            buildLayoutRects()
                            invalidate()
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    if (twoFingerGestureLocked && !twoFingerDidDecide) {
                        twoFingerVelTracker?.addMovement(event)
                        finishTwoFingerRowToggle()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (twoFingerGestureLocked && !twoFingerDidDecide) {
                        twoFingerVelTracker?.addMovement(event)
                        finishTwoFingerRowToggle()
                    }
                    suppressTouchUntilAllUp = false
                    resetTwoFingerState()
                    clearAllPointers()
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    suppressTouchUntilAllUp = false
                    resetTwoFingerState()
                    clearAllPointers()
                    if (abs(numberRowProgress - (if (showNumberRow) 1f else 0f)) > 0.005f) {
                        animateNumberRowTo(showNumberRow)
                    }
                    invalidate()
                    return true
                }
                else -> return true
            }
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                clearAllPointers()
                resetTwoFingerState()
                suppressTouchUntilAllUp = false
                val x = event.x
                val y = event.y
                if (settingsBtnRect.contains(x, y)) {
                    triggerKeyFeedback(null)
                    if (isAddSavedWordMode) {
                        isAddSavedWordMode = false
                        addSavedWordDraft.clear()
                    }
                    if (isSettingsToolbarOpen) {
                        closeSettingsToolbarAndPopup()
                    } else {
                        isSettingsToolbarOpen = true
                        activeSettingsTabId = "mode"
                        isSettingsEditMode = false
                        animateSettingsBar(true)
                        showSettingsPopup("mode", editMode = false, openToolbar = true)
                    }
                    return true
                }
                if (isAddSavedWordMode && sugViewportRect.contains(x, y)) {
                    if (addWordSaveBtnRect.contains(x, y)) {
                        addWordActionTouch = 1
                        return true
                    }
                    if (addWordCancelBtnRect.contains(x, y)) {
                        addWordActionTouch = 2
                        return true
                    }
                    return true
                }
                if (!isAddSavedWordMode && !isSettingsToolbarOpen && !isSettingsPanelShowing && mode == KeyboardMode.EMOJI && emojiCatBarRects.isNotEmpty() && sugViewportRect.contains(x, y)) {
                    val hitIdx = emojiCatBarRects.indexOfFirst { it.second.contains(x, y) }
                    if (hitIdx >= 0) {
                        emojiCatBarTouchTracking = true
                        emojiCatBarDownX = x
                        emojiCatBarDownY = y
                        pressedEmojiCatBarIndex = emojiCatBarRects[hitIdx].first
                        invalidate()
                        return true
                    }
                }
                if (!isAddSavedWordMode && !isSettingsToolbarOpen && !isSettingsPanelShowing && suggestionRects.isNotEmpty() && sugViewportRect.contains(x, y)) {
                    if (!sugScroller.isFinished) {
                        sugScroller.abortAnimation()
                    }
                    sugTouchTracking = true
                    sugIsDragging = false
                    sugDownX = x
                    sugTouchLastX = x
                    sugVelTracker?.recycle()
                    sugVelTracker = VelocityTracker.obtain().apply { addMovement(event) }
                    val worldX = x + sugScrollX
                    pressedSuggestionIndex = suggestionRects.indexOfFirst { worldX >= it.second.left && worldX <= it.second.right }
                    invalidate()
                    return true
                }
                if (!isAddSavedWordMode && (isSettingsToolbarOpen || isSettingsPanelShowing || suggestions.isEmpty()) && sugViewportRect.contains(x, y)) {
                    val idx = quickSettingsTabRects.indexOfFirst { it.second.contains(x, y) }
                    val hitEdit = isSettingsToolbarOpen && !settingsEditBtnRect.isEmpty && settingsEditBtnRect.contains(x, y)
                    if (idx >= 0 || hitEdit) {
                        quickTabTouchTracking = true
                        quickTabDownX = x
                        quickTabDownY = y
                        pressedQuickTabIndex = idx
                        pressedEditBtn = hitEdit
                        quickTabWasPopupOpen = isSettingsPanelShowing
                        quickTabPrevActiveId = activeSettingsTabId
                        quickTabPrevEditMode = isSettingsEditMode
                        invalidate()
                        return true
                    }
                    if ((isSettingsToolbarOpen || isSettingsPanelShowing) && !isFloatingMode) {
                        return true
                    }
                }
                if (isFloatingMode && y < paddingTop + suggestionBarHeightPx) {
                    floatingBarDragTracking = true
                    listener?.onFloatingBarDragStart(event.rawX, event.rawY)
                    return true
                }

                if (isSettingsToolbarOpen || isSettingsPanelShowing) {
                    return true
                }

                if (mode == KeyboardMode.EMOJI && !clearRecentEmojiBtnRect.isEmpty && clearRecentEmojiBtnRect.contains(x, y)) {
                    clearRecentEmojiTouchDown = true
                    invalidate()
                    return true
                }

                if (mode == KeyboardMode.EMOJI && emojiViewportRect.contains(x, y)) {
                    if (!emojiScroller.isFinished) {
                        emojiScroller.abortAnimation()
                    }
                    emojiTouchTracking = true
                    emojiIsDragging = false
                    emojiDownX = x
                    emojiDownY = y
                    emojiTouchLastY = y
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                    pressedEmojiIndex = emojiItemRects.indexOfFirst { it.second.contains(x, y + emojiScrollY) }
                    invalidate()
                    return true
                }

                val pid = event.getPointerId(0)
                return handleKeyDownPointer(pid, x, y, event.eventTime, event)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                val handled = handleKeyDownPointer(pid, x, y, event.eventTime, event)
                if (!isStandardStyle &&
                    event.pointerCount == 2 &&
                    mode != KeyboardMode.SYMBOLS &&
                    mode != KeyboardMode.EMOJI &&
                    pointerStates.size == 2
                ) {
                    val p0 = pointerStates.values.elementAt(0)
                    val p1 = pointerStates.values.elementAt(1)
                    if (!p0.committed && !p1.committed && abs(p1.downTime - p0.downTime) < 350L) {
                        val idx0 = event.findPointerIndex(p0.pointerId)
                        val idx1 = event.findPointerIndex(p1.pointerId)
                        if (idx0 >= 0 && idx1 >= 0) {
                            twoFingerTrackActive = true
                            twoFingerGestureLocked = false
                            twoFingerDidDecide = false
                            twoFingerAnchorX0 = event.getX(idx0)
                            twoFingerAnchorY0 = event.getY(idx0)
                            twoFingerAnchorX1 = event.getX(idx1)
                            twoFingerAnchorY1 = event.getY(idx1)
                            twoFingerVelTracker?.recycle()
                            twoFingerVelTracker = VelocityTracker.obtain().apply { addMovement(event) }
                        }
                    } else {
                        twoFingerTrackActive = false
                    }
                } else {
                    twoFingerTrackActive = false
                }
                return handled || pointerStates.isNotEmpty()
            }

            MotionEvent.ACTION_MOVE -> {
                if (pointerStates.isEmpty()) return false

                if (twoFingerTrackActive && event.pointerCount == 2 && mode != KeyboardMode.SYMBOLS && mode != KeyboardMode.EMOJI) {
                    val psList = pointerStates.values.toList()
                    if (psList.size == 2 && !psList[0].committed && !psList[1].committed) {
                        twoFingerVelTracker?.addMovement(event)
                        val idx0 = event.findPointerIndex(psList[0].pointerId)
                        val idx1 = event.findPointerIndex(psList[1].pointerId)
                        if (idx0 >= 0 && idx1 >= 0) {
                            val dx0 = event.getX(idx0) - twoFingerAnchorX0
                            val dy0 = event.getY(idx0) - twoFingerAnchorY0
                            val dx1 = event.getX(idx1) - twoFingerAnchorX1
                            val dy1 = event.getY(idx1) - twoFingerAnchorY1
                            val avgDy = (dy0 + dy1) / 2f
                            val avgDx = (dx0 + dx1) / 2f
                            val minFingerTravel = 8f * density
                            val avgTrigger = 12f * density
                            val sameUp = dy0 < -minFingerTravel && dy1 < -minFingerTravel &&
                                avgDy < -avgTrigger && -avgDy >= abs(avgDx) * 0.60f
                            val sameDown = dy0 > minFingerTravel && dy1 > minFingerTravel &&
                                avgDy > avgTrigger && avgDy >= abs(avgDx) * 0.60f
                            if (sameUp || sameDown) {
                                twoFingerGestureLocked = true
                                suppressTouchUntilAllUp = true
                                twoFingerDidDecide = false
                                twoFingerDirection = if (sameUp) -1 else 1
                                twoFingerLockBaseProgress = numberRowProgress
                                val rawOff = event.rawY - event.y
                                twoFingerLockScreenAvgY = ((event.getY(idx0) + event.getY(idx1)) / 2f) + rawOff
                                repeatHandler.removeCallbacks(repeatBackspaceRunnable)
                                repeatHandler.removeCallbacks(longPressThemeRunnable)
                                repeatHandler.removeCallbacks(longPressSpaceCursorRunnable)
                                repeatHandler.removeCallbacks(longPressPunctRunnable)
                                clearAllPointers()
                                forceDismissPreview()
                                if (vibrationEnabled) {
                                    performKeyVibration(kind = 1)
                                }
                                invalidate()
                                return true
                            }
                        }
                    }
                }

                for (i in 0 until event.pointerCount) {
                    val pid = event.getPointerId(i)
                    val ps = pointerStates[pid] ?: continue
                    if (ps.cancelled || ps.committed) continue
                    val x = event.getX(i)
                    val y = event.getY(i)
                    ps.lastX = x
                    ps.lastY = y
                    ps.velocityTracker?.addMovement(event)

                    if (spaceCursorMode && pid == spaceCursorPointerId) {
                        val stepDx = x - spaceCursorLastX
                        spaceCursorLastX = x
                        spaceCursorAccDx += stepDx
                        while (spaceCursorAccDx >= spaceCursorStepPx) {
                            spaceCursorAccDx -= spaceCursorStepPx
                            listener?.onMoveCursor(1)
                            if (vibrationEnabled) {
                                performKeyVibration(kind = 1)
                            }
                        }
                        while (spaceCursorAccDx <= -spaceCursorStepPx) {
                            spaceCursorAccDx += spaceCursorStepPx
                            listener?.onMoveCursor(-1)
                            if (vibrationEnabled) {
                                performKeyVibration(kind = 1)
                            }
                        }
                        continue
                    }

                    val dx = x - ps.downX
                    val dy = y - ps.downY
                    ps.flickDx = dx
                    ps.flickDy = dy

                    if (pid == longPressTargetPointerId && (abs(dx) > 18f * density || abs(dy) > 18f * density)) {
                        repeatHandler.removeCallbacks(longPressThemeRunnable)
                    }
                    if (pid == punctLongPressTargetId && (abs(dx) > 16f * density || abs(dy) > 16f * density)) {
                        repeatHandler.removeCallbacks(longPressPunctRunnable)
                    }
                    if (pid == spaceLongPressTargetId && (abs(dx) > 14f * density || abs(dy) > 14f * density)) {
                        repeatHandler.removeCallbacks(longPressSpaceCursorRunnable)
                    }

                    ps.flickProgress = when {
                        ps.keyRect.key.role == KeyRole.CHARACTER && ps.keyRect.key.bottom != null && dy > 0f ->
                            ((dy - 3f * density) / (flickThresholdPx - 3f * density)).coerceIn(0f, 1f)
                        ((ps.keyRect.key.role == KeyRole.SPACE_LEFT_PUNCT ||
                            ps.keyRect.key.role == KeyRole.SPACE_RIGHT_PUNCT) && ps.keyRect.key.bottom != null ||
                            ps.keyRect.key.role == KeyRole.SPACE_CENTER) && dy < 0f ->
                            ((-dy - 3f * density) / (flickThresholdPx - 3f * density)).coerceIn(0f, 1f)
                        else -> 0f
                    }

                    val newState = evaluateDragState(ps, x, y, isRelease = false)
                    if (newState == DragState.SWIPE_DELETE && ps.deletedSteps == 0) {
                        ps.deletedSteps = 1
                        dispatchBackspace()
                    }

                    if (newState != ps.dragState) {
                        ps.dragState = newState
                        if (vibrationEnabled && (newState == DragState.FLICK_DOWN || newState == DragState.FLICK_UP || newState == DragState.SWIPE_LANG)) {
                            performKeyVibration(kind = 1)
                        }
                    }

                    if (pid == primaryPointerId) {
                        updatePreviewForPointer(ps)
                    }
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (twoFingerTrackActive && event.pointerCount == 2 && pointerStates.size == 2 &&
                    mode != KeyboardMode.SYMBOLS && mode != KeyboardMode.EMOJI
                ) {
                    val psList = pointerStates.values.toList()
                    val idx0 = event.findPointerIndex(psList[0].pointerId)
                    val idx1 = event.findPointerIndex(psList[1].pointerId)
                    if (idx0 >= 0 && idx1 >= 0) {
                        twoFingerVelTracker?.addMovement(event)
                        twoFingerVelTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                        val vy = twoFingerVelTracker?.yVelocity ?: 0f
                        val dy0 = event.getY(idx0) - twoFingerAnchorY0
                        val dy1 = event.getY(idx1) - twoFingerAnchorY1
                        val avgDy = (dy0 + dy1) / 2f
                        val fastUp = dy0 < -6f * density && dy1 < -6f * density && (avgDy < -10f * density || vy < -200f * density)
                        val fastDown = dy0 > 6f * density && dy1 > 6f * density && (avgDy > 10f * density || vy > 200f * density)
                        if (fastUp || fastDown) {
                            twoFingerGestureLocked = true
                            suppressTouchUntilAllUp = true
                            twoFingerDidDecide = false
                            twoFingerDirection = if (fastUp) -1 else 1
                            twoFingerLockBaseProgress = numberRowProgress
                            repeatHandler.removeCallbacks(repeatBackspaceRunnable)
                            repeatHandler.removeCallbacks(longPressThemeRunnable)
                            repeatHandler.removeCallbacks(longPressSpaceCursorRunnable)
                            repeatHandler.removeCallbacks(longPressPunctRunnable)
                            clearAllPointers()
                            forceDismissPreview()
                            finishTwoFingerRowToggle()
                            invalidate()
                            return true
                        }
                    }
                }
                twoFingerTrackActive = false
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val upX = event.getX(idx)
                val upY = event.getY(idx)
                if (pid == longPressTargetPointerId) {
                    repeatHandler.removeCallbacks(longPressThemeRunnable)
                    longPressTargetPointerId = -1
                }
                if (pid == punctLongPressTargetId) {
                    repeatHandler.removeCallbacks(longPressPunctRunnable)
                    punctLongPressTargetId = -1
                }
                if (pid == spaceLongPressTargetId) {
                    repeatHandler.removeCallbacks(longPressSpaceCursorRunnable)
                    spaceLongPressTargetId = -1
                }
                if (pid == spaceCursorPointerId) {
                    spaceCursorMode = false
                    spaceCursorPointerId = -1
                    spaceCursorAccDx = 0f
                }
                val ps = pointerStates.remove(pid)
                if (ps != null) {
                    ps.velocityTracker?.addMovement(event)
                    if (ps.keyRect.key.role == KeyRole.BACKSPACE &&
                        pointerStates.values.none { !it.cancelled && it.keyRect.key.role == KeyRole.BACKSPACE }
                    ) {
                        repeatHandler.removeCallbacks(repeatBackspaceRunnable)
                    }
                    if (!ps.cancelled) {
                        flushOlderPointers(ps.downTime)
                        commitPointer(ps, upX, upY)
                        startReleaseAnim(ps.keyRect)
                    }
                    ps.velocityTracker?.recycle()
                    ps.velocityTracker = null
                }
                if (pointerStates.isEmpty()) {
                    primaryPointerId = -1
                    dismissPreview()
                } else {
                    val rem = pointerStates.values.lastOrNull { !it.cancelled && !it.committed }
                    primaryPointerId = rem?.pointerId ?: -1
                    if (rem == null) dismissPreview()
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                resetTwoFingerState()
                suppressTouchUntilAllUp = false
                repeatHandler.removeCallbacks(repeatBackspaceRunnable)
                repeatHandler.removeCallbacks(longPressThemeRunnable)
                repeatHandler.removeCallbacks(longPressSpaceCursorRunnable)
                repeatHandler.removeCallbacks(longPressPunctRunnable)
                longPressTargetPointerId = -1
                spaceLongPressTargetId = -1
                punctLongPressTargetId = -1

                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val upX = event.getX(idx)
                val upY = event.getY(idx)
                val ps = pointerStates.remove(pid)
                if (ps != null) {
                    ps.velocityTracker?.addMovement(event)
                    if (!ps.cancelled) {
                        flushOlderPointers(ps.downTime)
                        commitPointer(ps, upX, upY)
                        startReleaseAnim(ps.keyRect)
                    }
                    ps.velocityTracker?.recycle()
                    ps.velocityTracker = null
                }
                clearAllPointers()
                dismissPreview()
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                resetTwoFingerState()
                suppressTouchUntilAllUp = false
                repeatHandler.removeCallbacks(repeatBackspaceRunnable)
                repeatHandler.removeCallbacks(longPressThemeRunnable)
                repeatHandler.removeCallbacks(longPressSpaceCursorRunnable)
                repeatHandler.removeCallbacks(longPressPunctRunnable)
                forceDismissPreview()
                pointerStates.values.firstOrNull()?.let { startReleaseAnim(it.keyRect) }
                clearAllPointers()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun invalidatePreviewBgCache() {
        previewBgCache.clear()
    }

    private fun getPreviewBackground(isAccent: Boolean): GradientDrawable {
        val cacheKey = "${currentTheme.id}_$isAccent"
        previewBgCache[cacheKey]?.let { return it }
        val fillColor = when {
            isAccent && currentTheme == KeyboardTheme.CUSTOM -> Color.parseColor("#4F46E5")
            isAccent && currentTheme == KeyboardTheme.DEEP_DARK -> Color.parseColor("#2563EB")
            isAccent && currentTheme == KeyboardTheme.ONEUI_DARK -> Color.parseColor("#2563EB")
            isAccent -> Color.parseColor("#1A73E8")
            currentTheme == KeyboardTheme.CUSTOM -> Color.parseColor("#1E2430")
            currentTheme == KeyboardTheme.DEEP_DARK -> Color.parseColor("#262932")
            currentTheme == KeyboardTheme.ONEUI_DARK -> Color.parseColor("#383E4B")
            else -> Color.WHITE
        }
        val strokeColor = when {
            isAccent && (currentTheme == KeyboardTheme.ONEUI_DARK || currentTheme == KeyboardTheme.DEEP_DARK) -> Color.parseColor("#60A5FA")
            isAccent && currentTheme == KeyboardTheme.CUSTOM -> Color.parseColor("#A5B4FC")
            isAccent -> Color.parseColor("#1D4ED8")
            currentTheme == KeyboardTheme.CUSTOM -> Color.parseColor("#475569")
            currentTheme == KeyboardTheme.DEEP_DARK -> Color.parseColor("#343844")
            currentTheme == KeyboardTheme.ONEUI_DARK -> Color.parseColor("#4B5563")
            else -> Color.parseColor("#CBD5E1")
        }
        val drawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerRadiusPx
            setColor(fillColor)
            setStroke((1.2f * density).toInt().coerceAtLeast(1), strokeColor)
        }
        previewBgCache[cacheKey] = drawable
        return drawable
    }

    private fun showPreview(
        kr: KeyRect,
        label: String,
        isAccent: Boolean,
        glideDx: Float = 0f,
        glideDy: Float = 0f
    ) {
        if (label.isEmpty()) return
        repeatHandler.removeCallbacks(idleDismissPreviewRunnable)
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
        tv.textSize = if (label.length > 5) 14.5f else 21f
        tv.maxLines = 1
        tv.ellipsize = TextUtils.TruncateAt.END
        if (lastPreviewLabel != label) {
            tv.text = label
        }
        tv.background = getPreviewBackground(isAccent)
        tv.setTextColor(
            if (isAccent || isDarkSurfaceTheme) Color.WHITE else Color.parseColor("#0F172A")
        )

        val loc = IntArray(2)
        getLocationInWindow(loc)
        val measuredTextW = tv.paint.measureText(label)
        val windowW = rootView?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val maxPopupW = (windowW - 20f * density).toInt().coerceAtLeast((120 * density).toInt())
        val w = (measuredTextW + 28f * density).toInt().coerceIn((54 * density).toInt(), maxPopupW)
        val h = (52 * density).toInt()
        val offsetX = (glideDx * 0.35f).coerceIn(-10f * density, 10f * density)
        val offsetY = (glideDy * 0.28f).coerceIn(-8f * density, 12f * density)
        val x = (loc[0] + kr.rect.centerX() - w / 2f + offsetX).toInt().coerceIn(8, (windowW - w - 8).coerceAtLeast(8))
        val y = (loc[1] + kr.rect.top - h - 6f * density + offsetY).toInt().coerceAtLeast(4)

        tv.pivotX = w / 2f
        tv.pivotY = h.toFloat()

        if (previewPopup?.isShowing == true) {
            previewPopup?.update(x, y, w, h)
            tv.visibility = View.VISIBLE
            tv.alpha = 1f
            if (isAccent && (lastPreviewLabel != label || lastPreviewAccent != isAccent)) {
                tv.scaleX = 0.92f
                tv.scaleY = 0.92f
                tv.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(50L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                tv.scaleX = 1f
                tv.scaleY = 1f
            }
        } else {
            tv.visibility = View.VISIBLE
            tv.scaleX = 1f
            tv.scaleY = 1f
            tv.alpha = 1f
            previewPopup?.width = w
            previewPopup?.height = h
            previewPopup?.showAtLocation(this, Gravity.NO_GRAVITY, x, y)
        }
        lastPreviewLabel = label
        lastPreviewAccent = isAccent
    }

    private fun dismissPreview() {
        if (SystemClock.uptimeMillis() < holdPreviewUntilMs) return
        val popup = previewPopup ?: return
        val tv = previewTextView ?: return
        tv.animate().cancel()
        if (popup.isShowing) {
            tv.visibility = View.INVISIBLE
            repeatHandler.removeCallbacks(idleDismissPreviewRunnable)
            repeatHandler.postDelayed(idleDismissPreviewRunnable, 450L)
        }
    }

    private fun forceDismissPreview() {
        holdPreviewUntilMs = 0L
        repeatHandler.removeCallbacks(idleDismissPreviewRunnable)
        previewTextView?.animate()?.cancel()
        previewPopup?.dismiss()
    }

    private fun showThemePickerPopup(kr: KeyRect) {
        forceDismissPreview()
        themePopup?.dismiss()
        val containerFill = when (currentTheme) {
            KeyboardTheme.CUSTOM -> Color.parseColor("#151B29")
            KeyboardTheme.DEEP_DARK -> Color.parseColor("#121418")
            KeyboardTheme.ONEUI_DARK -> Color.parseColor("#2B303B")
            else -> Color.WHITE
        }
        val containerStroke = when (currentTheme) {
            KeyboardTheme.CUSTOM -> "#334155"
            KeyboardTheme.DEEP_DARK -> "#272A32"
            KeyboardTheme.ONEUI_DARK -> "#334155"
            else -> "#CBD5E1"
        }
        val activeHex = when (currentTheme) {
            KeyboardTheme.CUSTOM -> "#6366F1"
            KeyboardTheme.DEEP_DARK -> "#2563EB"
            KeyboardTheme.ONEUI_DARK -> "#2563EB"
            else -> "#1A73E8"
        }
        val rowRadius = minOf(cornerRadiusPx, 12f * density)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (8 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(containerFill)
                cornerRadius = 16f * density
                setStroke((1 * density).toInt(), Color.parseColor(containerStroke))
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
                        setColor(Color.parseColor(activeHex))
                        cornerRadius = rowRadius
                    }
                }
                setOnClickListener {
                    setTheme(themeOption)
                    listener?.onThemeChanged(themeOption)
                    themePopup?.dismiss()
                    if (themeOption == KeyboardTheme.CUSTOM && !hasCustomBackgroundFile()) {
                        launchCustomBgPicker()
                    }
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
                text = themeOption.label(isEnglishAppLang)
                textSize = 13.5f
                setTextColor(
                    when {
                        isSelected -> Color.WHITE
                        isDarkSurfaceTheme -> Color.parseColor("#F1F5F9")
                        else -> Color.parseColor("#0F172A")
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

        container.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * density).toInt().coerceAtLeast(1)
            ).apply {
                topMargin = (5 * density).toInt()
                bottomMargin = (5 * density).toInt()
            }
            setBackgroundColor(Color.parseColor(containerStroke))
        })

        val hasPhoto = hasCustomBackgroundFile()
        val pickBtnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
        }
        val pickBtn = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = if (isEnglishAppLang) {
                if (hasPhoto) "🖼 Photo / GIF" else "🖼 Add Photo / GIF"
            } else {
                if (hasPhoto) "🖼 ប្តូររូប / ចលនា" else "🖼 ដាក់រូប / ចលនា"
            }
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding((6 * density).toInt(), (7 * density).toInt(), (6 * density).toInt(), (7 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#4F46E5"))
                cornerRadius = 9f * density
            }
            setOnClickListener {
                setTheme(KeyboardTheme.CUSTOM)
                listener?.onThemeChanged(KeyboardTheme.CUSTOM)
                themePopup?.dismiss()
                launchCustomBgPicker()
            }
        }
        pickBtnRow.addView(pickBtn)

        if (hasPhoto) {
            pickBtnRow.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (5 * density).toInt() }
                text = if (isEnglishAppLang) "Crop" else "កាត់"
                textSize = 11.5f
                setTextColor(if (isDarkSurfaceTheme) Color.WHITE else Color.parseColor("#0F172A"))
                setPadding((8 * density).toInt(), (7 * density).toInt(), (8 * density).toInt(), (7 * density).toInt())
                background = GradientDrawable().apply {
                    setColor(if (isDarkSurfaceTheme) Color.parseColor("#334155") else Color.parseColor("#E2E8F0"))
                    cornerRadius = 9f * density
                }
                setOnClickListener {
                    setTheme(KeyboardTheme.CUSTOM)
                    listener?.onThemeChanged(KeyboardTheme.CUSTOM)
                    themePopup?.dismiss()
                    launchCustomBgCropper()
                }
            })

            pickBtnRow.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (5 * density).toInt() }
                text = if (isEnglishAppLang) "Delete" else "លុប"
                textSize = 11.5f
                setTextColor(Color.parseColor("#EF4444"))
                setPadding((8 * density).toInt(), (7 * density).toInt(), (8 * density).toInt(), (7 * density).toInt())
                background = GradientDrawable().apply {
                    setColor(if (isDarkSurfaceTheme) Color.parseColor("#2A1B24") else Color.parseColor("#FEE2E2"))
                    cornerRadius = 9f * density
                }
                setOnClickListener {
                    try {
                        File(context.filesDir, "custom_kb_bg.jpg").delete()
                        File(context.filesDir, "custom_kb_bg.gif").delete()
                    } catch (_: Throwable) {
                    }
                    customBgBitmap = null
                    customBgAnimatedDrawable?.stop()
                    customBgAnimatedDrawable?.callback = null
                    customBgAnimatedDrawable = null
                    context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean("custom_bg_is_gif", false)
                        .putFloat("custom_bg_zoom", 1f)
                        .putFloat("custom_bg_pan_x", 0f)
                        .putFloat("custom_bg_pan_y", 0f)
                        .putLong("custom_bg_updated_at", System.currentTimeMillis())
                        .apply()
                    themePopup?.dismiss()
                    invalidate()
                }
            })
        }
        container.addView(pickBtnRow)

        val opacityHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt(), 0)
        }
        opacityHeader.addView(TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = if (isEnglishAppLang) "Key Opacity" else "កម្រិតថ្លាគ្រាប់ចុច"
            textSize = 11.5f
            setTextColor(if (isDarkSurfaceTheme) Color.parseColor("#CBD5E1") else Color.parseColor("#475569"))
        })
        val opacityValTv = TextView(context).apply {
            text = "${(customBgKeyAlpha * 100).toInt()}%"
            textSize = 11.5f
            setTextColor(Color.parseColor(activeHex))
        }
        opacityHeader.addView(opacityValTv)
        container.addView(opacityHeader)

        container.addView(SeekBar(context).apply {
            max = 60
            progress = ((customBgKeyAlpha - 0.08f) * 100f).toInt().coerceIn(0, 60)
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val nextAlpha = (0.08f + p / 100f).coerceIn(0.08f, 0.68f)
                    opacityValTv.text = "${(nextAlpha * 100).toInt()}%"
                    if (currentTheme != KeyboardTheme.CUSTOM) {
                        setTheme(KeyboardTheme.CUSTOM)
                        listener?.onThemeChanged(KeyboardTheme.CUSTOM)
                    }
                    setCustomKeyOpacity(nextAlpha)
                    context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                        .edit()
                        .putFloat("custom_bg_key_alpha", nextAlpha)
                        .apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        })

        // Unified Top/Bottom Key Text Color Picker Button (works for all Themes)
        container.addView(TextView(context).apply {
            text = if (isEnglishAppLang) "🎨 Key Text Color (Top / Bottom)" else "🎨 ពណ៌តួអក្សរ (លើ / ក្រោម)"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(if (isDarkSurfaceTheme) Color.WHITE else Color.parseColor("#0F172A"))
            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = (6 * density).toInt()
                rightMargin = (6 * density).toInt()
                topMargin = (2 * density).toInt()
                bottomMargin = (4 * density).toInt()
            }
            background = GradientDrawable().apply {
                setColor(if (isDarkSurfaceTheme) Color.parseColor("#334155") else Color.parseColor("#E2E8F0"))
                cornerRadius = 9f * density
            }
            setOnClickListener {
                themePopup?.dismiss()
                launchCustomTextColorPicker()
            }
        })

        val maxAvailW = (width - paddingLeft - paddingRight - 12f * density).toInt().coerceAtLeast((180 * density).toInt())
        val popupW = (242 * density).toInt().coerceAtMost(maxAvailW)
        container.measure(
            MeasureSpec.makeMeasureSpec(popupW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        val popupH = container.measuredHeight.coerceAtLeast((200 * density).toInt())
        val popup = PopupWindow(container, popupW, popupH, false).apply {
            isTouchable = true
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        val loc = IntArray(2)
        getLocationInWindow(loc)
        val windowW = rootView?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val x = (loc[0] + kr.rect.left).toInt().coerceIn(8, (windowW - popupW - 8).coerceAtLeast(8))
        val y = (loc[1] + kr.rect.top - popupH - 8f * density).toInt().coerceAtLeast(8)
        popup.showAtLocation(this, Gravity.NO_GRAVITY, x, y)
        themePopup = popup
    }

    private fun loadClipboardHistory() {
        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("clipboard_history_v1", null) ?: return
        try {
            val arr = JSONArray(raw)
            val loaded = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotBlank() && !loaded.contains(s)) {
                    loaded.add(s)
                }
            }
            clipboardHistory.clear()
            clipboardHistory.addAll(loaded.take(25))
        } catch (_: Throwable) {
        }
    }

    private fun saveClipboardHistory() {
        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val arr = JSONArray()
        clipboardHistory.take(25).forEach { arr.put(it) }
        prefs.edit().putString("clipboard_history_v1", arr.toString()).apply()
    }

    fun addClipboardItem(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) return
        if (clipboardHistory.isEmpty()) {
            loadClipboardHistory()
        }
        clipboardHistory.remove(clean)
        clipboardHistory.add(0, clean)
        while (clipboardHistory.size > 25) {
            clipboardHistory.removeAt(clipboardHistory.lastIndex)
        }
        saveClipboardHistory()
    }

    private fun showSettingsPopup(initialTabId: String? = null, editMode: Boolean = false, openToolbar: Boolean = true) {
        forceDismissPreview()
        loadClipboardHistory()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val currentClip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
        if (!currentClip.isNullOrEmpty()) {
            addClipboardItem(currentClip)
        }

        val prefs = context.getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val defaultTabIds = listOf("clipboard", "saved", "sound", "size", "mode")

        val requestedTabId: String = initialTabId?.takeIf { it in defaultTabIds }
            ?: activeSettingsTabId?.takeIf { it in defaultTabIds }
            ?: "mode"
        val requestedEditMode = openToolbar && editMode

        // In-place live switch when overlay is already attached -> zero key flash, smooth slide
        val existingSwitch = settingsPanelSwitchAction
        if (settingsPanelOverlay != null && existingSwitch != null && settingsPanelOverlay!!.parent != null) {
            isSettingsToolbarOpen = openToolbar
            isSettingsEditMode = requestedEditMode
            activeSettingsTabId = if (requestedEditMode) null else requestedTabId
            isSettingsPanelShowing = true
            if (openToolbar) {
                animateSettingsBar(true)
            } else {
                rebuildSuggestionRects()
                invalidate()
            }
            existingSwitch(activeSettingsTabId, requestedEditMode)
            return
        }

        dismissSettingsPanel(animate = false)

        val tabOrder = prefs.getString("settings_tab_order_v3", null)
            ?.split(",")
            ?.filter { it in defaultTabIds }
            ?.toMutableList()
            ?.takeIf { it.size == defaultTabIds.size }
            ?: defaultTabIds.toMutableList()

        fun saveSettingsOrder() {
            prefs.edit()
                .putString("settings_tab_order_v3", tabOrder.joinToString(","))
                .apply()
            rebuildSuggestionRects()
            invalidate()
        }

        val isEn = isEnglishAppLang
        fun tabLabel(id: String): String = when (id) {
            "clipboard" -> if (isEn) "Clip" else "ក្តារតម្បៀត"
            "saved" -> if (isEn) "Saved" else "រក្សាទុក"
            "sound" -> if (isEn) "Sound" else "សំឡេង"
            "size" -> if (isEn) "Size" else "ទំហំ"
            else -> if (isEn) "Mode" else "ទម្រង់"
        }

        val isDark = isDarkSurfaceTheme
        val textMain = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
        val cardFill = when (currentTheme) {
            KeyboardTheme.CUSTOM -> Color.parseColor("#1E293B")
            KeyboardTheme.DEEP_DARK -> Color.parseColor("#1C1E24")
            KeyboardTheme.ONEUI_DARK -> Color.parseColor("#2C303A")
            else -> Color.parseColor("#F1F5F9")
        }
        val subText = when (currentTheme) {
            KeyboardTheme.CUSTOM -> Color.parseColor("#CBD5E1")
            KeyboardTheme.DEEP_DARK -> Color.parseColor("#94A3B8")
            KeyboardTheme.ONEUI_DARK -> Color.parseColor("#94A3B8")
            else -> Color.parseColor("#64748B")
        }
        val rootBgHex = when (currentTheme) {
            KeyboardTheme.CUSTOM -> "#111827"
            KeyboardTheme.DEEP_DARK -> "#090A0D"
            KeyboardTheme.ONEUI_DARK -> "#1E2128"
            else -> "#FFFFFF"
        }
        val strokeHex = when (currentTheme) {
            KeyboardTheme.CUSTOM -> "#334155"
            KeyboardTheme.DEEP_DARK -> "#272A32"
            KeyboardTheme.ONEUI_DARK -> "#334155"
            else -> "#CBD5E1"
        }
        val oneUiBlue = "#387AFF"
        val accentHex = oneUiBlue
        val reorderBgHex = when (currentTheme) {
            KeyboardTheme.CUSTOM -> "#334155"
            KeyboardTheme.DEEP_DARK -> "#2D323E"
            KeyboardTheme.ONEUI_DARK -> "#3B4252"
            else -> "#E2E8F0"
        }

        class OneUiVectorIconView(
            ctx: Context,
            private val iconType: String,
            initialTint: Int
        ) : View(ctx) {
            private var tint: Int = initialTint
            private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = initialTint
            }
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = initialTint
            }
            private val iconPath = Path()
            private val iconRect = RectF()

            fun setTintColor(color: Int) {
                if (tint == color) return
                tint = color
                strokePaint.color = color
                fillPaint.color = color
                invalidate()
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val size = minOf(width, height).toFloat()
                if (size <= 1f) return
                val left = (width - size) * 0.5f
                val top = (height - size) * 0.5f
                drawOneUiVectorIconOnCanvas(
                    canvas,
                    iconType,
                    left,
                    top,
                    size,
                    tint,
                    strokePaint,
                    fillPaint,
                    iconPath,
                    iconRect
                )
            }
        }

        class OneUiSwitchView(
            ctx: Context,
            initialChecked: Boolean,
            private val trackOnColor: Int,
            private val trackOffColor: Int
        ) : View(ctx) {
            private var checked = initialChecked
            private var progress = if (initialChecked) 1f else 0f
            private var animator: ValueAnimator? = null
            private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
            }
            private val trackRect = RectF()

            fun setChecked(next: Boolean, animate: Boolean) {
                if (checked == next && animator == null) return
                checked = next
                animator?.cancel()
                val target = if (next) 1f else 0f
                if (!animate) {
                    progress = target
                    invalidate()
                    return
                }
                animator = ValueAnimator.ofFloat(progress, target).apply {
                    duration = 210L
                    interpolator = oneUiEaseInterpolator
                    addUpdateListener { anim ->
                        progress = anim.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            }

            private fun blendColor(from: Int, to: Int, t: Float): Int {
                val clamped = t.coerceIn(0f, 1f)
                val a = (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * clamped).toInt()
                val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * clamped).toInt()
                val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * clamped).toInt()
                val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * clamped).toInt()
                return Color.argb(a, r, g, b)
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 2f || h <= 2f) return
                val rad = h * 0.5f
                trackRect.set(0f, 0f, w, h)
                trackPaint.color = blendColor(trackOffColor, trackOnColor, progress)
                canvas.drawRoundRect(trackRect, rad, rad, trackPaint)

                val inset = 2.3f * density
                val thumbR = (rad - inset).coerceAtLeast(3f * density)
                val cx = (inset + thumbR) + progress * (w - (inset + thumbR) * 2f)
                val cy = h * 0.5f
                thumbPaint.color = Color.argb(40, 0, 0, 0)
                canvas.drawCircle(cx, cy + 0.8f * density, thumbR + 0.3f * density, thumbPaint)
                thumbPaint.color = Color.WHITE
                canvas.drawCircle(cx, cy, thumbR, thumbPaint)
            }
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (9 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor(rootBgHex))
                cornerRadius = 18f * density
                setStroke((1 * density).toInt(), Color.parseColor(strokeHex))
            }
            elevation = 14f * density
        }

        var activeTabId: String = requestedTabId
        var isEditMode: Boolean = requestedEditMode
        isSettingsToolbarOpen = openToolbar
        isSettingsEditMode = isEditMode
        activeSettingsTabId = if (isEditMode) null else activeTabId
        isSettingsPanelShowing = true
        if (openToolbar) {
            animateSettingsBar(true)
        } else {
            rebuildSuggestionRects()
            invalidate()
        }
        if (activeTabId == "clipboard" && !isEditMode) {
            val latestClip2 = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
            if (!latestClip2.isNullOrEmpty()) {
                addClipboardItem(latestClip2)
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

        lateinit var renderAll: () -> Unit

        fun animateBodyEntrance() {
            bodyList.animate().cancel()
            bodyList.alpha = 0f
            bodyList.translationY = 7f * density
            bodyList.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(190L)
                .setInterpolator(oneUiEaseInterpolator)
                .start()
        }

        fun buildSwitchPill(
            iconType: String,
            title: String,
            initialOn: Boolean,
            marginEndPx: Int,
            onToggle: (Boolean) -> Unit
        ): LinearLayout {
            var checkedState = initialOn
            val accentColor = Color.parseColor(accentHex)
            val offTrack = if (isDark) Color.parseColor("#475569") else Color.parseColor("#CBD5E1")
            val iconView = OneUiVectorIconView(context, iconType, if (checkedState) accentColor else subText).apply {
                val px = (14.5f * density).toInt()
                layoutParams = LinearLayout.LayoutParams(px, px).apply {
                    marginEnd = (6 * density).toInt()
                }
            }
            val switchView = OneUiSwitchView(context, checkedState, accentColor, offTrack).apply {
                layoutParams = LinearLayout.LayoutParams((34 * density).toInt(), (19 * density).toInt())
            }
            val pillRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, (38 * density).toInt(), 1f).apply {
                    marginEnd = marginEndPx
                }
                setPadding((8 * density).toInt(), 0, (7 * density).toInt(), 0)
                background = GradientDrawable().apply {
                    setColor(cardFill)
                    cornerRadius = 12f * density
                }
                setOnClickListener {
                    checkedState = !checkedState
                    switchView.setChecked(checkedState, animate = true)
                    iconView.setTintColor(if (checkedState) accentColor else subText)
                    onToggle(checkedState)
                }
            }
            pillRow.addView(iconView)
            pillRow.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (4 * density).toInt()
                }
                text = title
                textSize = if (isFloatingMode) 10.2f else 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(textMain)
            })
            pillRow.addView(switchView)
            return pillRow
        }

        fun addSliderControl(
            title: String,
            valueLabel: String,
            maxProgress: Int,
            currentProgress: Int,
            onStopTracking: (() -> Unit)? = null,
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
                textSize = 12f
                setTextColor(textMain)
            })
            val valTv = TextView(context).apply {
                text = valueLabel
                textSize = 11.5f
                setTextColor(Color.parseColor(accentHex))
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
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {
                        onStopTracking?.invoke()
                    }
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
                    cornerRadius = 8f * density
                }
                setOnClickListener { if (enabled) onClick() }
            }
        }

        renderAll = {
            bodyList.removeAllViews()

            if (isEditMode) {
                bodyList.addView(TextView(context).apply {
                    text = if (isEn) "Reorder Tabs (Left → Right)" else "រៀបចំលំដាប់ផ្ទាំង (ឆ្វេង → ស្ដាំ)"
                    textSize = 11.5f
                    setTextColor(subText)
                    setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (6 * density).toInt())
                })
                tabOrder.forEachIndexed { idx, id ->
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding((9 * density).toInt(), (7 * density).toInt(), (9 * density).toInt(), (7 * density).toInt())
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = (4 * density).toInt() }
                        background = GradientDrawable().apply {
                            setColor(cardFill)
                            cornerRadius = 10f * density
                        }
                    }
                    row.addView(OneUiVectorIconView(context, id, textMain).apply {
                        val px = (15 * density).toInt()
                        layoutParams = LinearLayout.LayoutParams(px, px).apply {
                            marginEnd = (8 * density).toInt()
                        }
                    })
                    row.addView(TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        text = tabLabel(id)
                        textSize = 12.5f
                        setTextColor(textMain)
                    })
                    row.addView(makeReorderButton("▲", idx > 0, reorderBgHex, textMain) {
                        val tmp = tabOrder[idx - 1]
                        tabOrder[idx - 1] = tabOrder[idx]
                        tabOrder[idx] = tmp
                        saveSettingsOrder()
                        renderAll()
                    })
                    row.addView(makeReorderButton("▼", idx < tabOrder.size - 1, reorderBgHex, textMain) {
                        val tmp = tabOrder[idx + 1]
                        tabOrder[idx + 1] = tabOrder[idx]
                        tabOrder[idx] = tmp
                        saveSettingsOrder()
                        renderAll()
                    })
                    bodyList.addView(row)
                }

                bodyList.addView(TextView(context).apply {
                    text = if (isEn) "Reset to Default" else "កំណត់ឡើងវិញតាមដើម"
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#DC2626"))
                    setPadding((8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
                    setOnClickListener {
                        tabOrder.clear()
                        tabOrder.addAll(defaultTabIds)
                        saveSettingsOrder()
                        renderAll()
                    }
                })
            } else {
                when (activeTabId) {
                "clipboard" -> {
                    val clipHead = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding((4 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (6 * density).toInt())
                    }
                    clipHead.addView(TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        text = if (isEn) "Saved Clipboard (${clipboardHistory.size})" else "ក្តារតម្បៀតបានរក្សាទុក (${clipboardHistory.size})"
                        textSize = 12f
                        setTextColor(subText)
                    })
                    if (clipboardHistory.isNotEmpty()) {
                        clipHead.addView(TextView(context).apply {
                            text = if (isEn) "Clear All" else "សម្អាតទាំងអស់"
                            textSize = 11.5f
                            setTextColor(Color.parseColor("#DC2626"))
                            setPadding((6 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (2 * density).toInt())
                            setOnClickListener {
                                clipboardHistory.clear()
                                saveClipboardHistory()
                                renderAll()
                            }
                        })
                    }
                    bodyList.addView(clipHead)

                    if (clipboardHistory.isEmpty()) {
                        bodyList.addView(TextView(context).apply {
                            text = if (isEn) {
                                "No saved clipboard items yet.\nCopy text anywhere, then tap Clipboard to view."
                            } else {
                                "មិនទាន់មានទិន្នន័យចម្លងទុកទេ។\nចម្លងអក្សរនៅកន្លែងណាមួយ រួចចុច ក្តារតម្បៀត ដើម្បីមើល។"
                            }
                            textSize = 12.5f
                            gravity = Gravity.CENTER
                            setPadding((12 * density).toInt(), (24 * density).toInt(), (12 * density).toInt(), (16 * density).toInt())
                            setTextColor(subText)
                        })
                    } else {
                        clipboardHistory.toList().forEach { clip ->
                            val row = LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply { bottomMargin = (5 * density).toInt() }
                                background = GradientDrawable().apply {
                                    setColor(cardFill)
                                    cornerRadius = 11f * density
                                }
                            }
                            row.addView(TextView(context).apply {
                                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                text = clip
                                textSize = 13f
                                maxLines = 2
                                ellipsize = TextUtils.TruncateAt.END
                                setTextColor(textMain)
                                setOnClickListener {
                                    listener?.onCommitText(clip)
                                    closeSettingsToolbarAndPopup()
                                }
                            })
                            row.addView(LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER
                                layoutParams = LinearLayout.LayoutParams(
                                    (32 * density).toInt(),
                                    (28 * density).toInt()
                                ).apply { marginStart = (6 * density).toInt() }
                                addView(OneUiVectorIconView(context, "delete_circle", Color.parseColor("#EF4444")).apply {
                                    val px = (19 * density).toInt()
                                    layoutParams = LinearLayout.LayoutParams(px, px)
                                })
                                setOnClickListener {
                                    clipboardHistory.remove(clip)
                                    saveClipboardHistory()
                                    renderAll()
                                }
                            })
                            bodyList.addView(row)
                        }
                    }
                }
                "saved" -> {
                    val saved = listener?.getSavedWords().orEmpty()
                    val savedHead = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding((4 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (6 * density).toInt())
                    }
                    savedHead.addView(TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        text = if (isEn) "Saved Words (${saved.size})" else "ពាក្យបានរក្សាទុក (${saved.size})"
                        textSize = 12f
                        setTextColor(subText)
                    })
                    savedHead.addView(LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(
                            (28 * density).toInt(),
                            (26 * density).toInt()
                        ).apply {
                            if (saved.isNotEmpty()) marginEnd = (6 * density).toInt()
                        }
                        background = GradientDrawable().apply {
                            setColor(cardFill)
                            cornerRadius = 13f * density
                        }
                        addView(OneUiVectorIconView(context, "add", Color.parseColor(accentHex)).apply {
                            val px = (15 * density).toInt()
                            layoutParams = LinearLayout.LayoutParams(px, px)
                        })
                        setOnClickListener {
                            dismissSettingsPanel(animate = false)
                            beginAddSavedWordMode()
                        }
                    })
                    if (saved.isNotEmpty()) {
                        savedHead.addView(TextView(context).apply {
                            text = if (isEn) "Clear All" else "សម្អាតទាំងអស់"
                            textSize = 11.5f
                            setTextColor(Color.parseColor("#DC2626"))
                            setPadding((6 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (2 * density).toInt())
                            setOnClickListener {
                                listener?.onClearSavedWords()
                                renderAll()
                            }
                        })
                    }
                    bodyList.addView(savedHead)

                    if (saved.isEmpty()) {
                        bodyList.addView(TextView(context).apply {
                            text = if (isEn) {
                                "No saved words yet. Double-tap Spacebar fast to save a word."
                            } else {
                                "មិនទាន់មានពាក្យរក្សាទុកទេ។ ចុចដកឃ្លា (Space) លឿន ២ ដងដើម្បីរក្សាទុកពាក្យ។"
                            }
                            textSize = 12f
                            setPadding((8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt(), (8 * density).toInt())
                            setTextColor(subText)
                        })
                    } else {
                        saved.forEach { w ->
                            val row = LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding((10 * density).toInt(), (7 * density).toInt(), (10 * density).toInt(), (7 * density).toInt())
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply { bottomMargin = (4 * density).toInt() }
                                background = GradientDrawable().apply {
                                    setColor(cardFill)
                                    cornerRadius = 11f * density
                                }
                            }
                            row.addView(TextView(context).apply {
                                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                text = w
                                textSize = 14f
                                setTextColor(textMain)
                            })
                            row.addView(LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER
                                layoutParams = LinearLayout.LayoutParams(
                                    (32 * density).toInt(),
                                    (28 * density).toInt()
                                ).apply { marginStart = (6 * density).toInt() }
                                addView(OneUiVectorIconView(context, "delete_circle", Color.parseColor("#EF4444")).apply {
                                    val px = (19 * density).toInt()
                                    layoutParams = LinearLayout.LayoutParams(px, px)
                                })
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
                    val switchRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = (7 * density).toInt() }
                    }
                    switchRow.addView(
                        buildSwitchPill(
                            "sound",
                            if (isEn) "Key Sound" else "សំឡេងចុច",
                            soundEnabled,
                            (5 * density).toInt()
                        ) { next ->
                            setSoundEnabled(next)
                            listener?.onSoundEnabledChanged(next)
                        }
                    )
                    switchRow.addView(
                        buildSwitchPill(
                            "vibration",
                            if (isEn) "Vibration" else "ញ័រពេលចុច",
                            vibrationEnabled,
                            0
                        ) { next ->
                            setVibrationEnabled(next)
                            listener?.onVibrationEnabledChanged(next)
                        }
                    )
                    bodyList.addView(switchRow)

                    fun renderSoundGroup(groupTitle: String, profiles: List<KeyboardSoundProfile>, topGapDp: Int) {
                        bodyList.addView(TextView(context).apply {
                            text = groupTitle
                            textSize = 11f
                            setTextColor(subText)
                            setPadding((2 * density).toInt(), (topGapDp * density).toInt(), (2 * density).toInt(), (4 * density).toInt())
                        })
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
                                            setColor(if (selected) Color.parseColor(accentHex) else cardFill)
                                            cornerRadius = 11f * density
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
                                        text = prof.label(isEn)
                                        textSize = 11.5f
                                        maxLines = 1
                                        ellipsize = TextUtils.TruncateAt.END
                                        setTextColor(if (selected) Color.WHITE else textMain)
                                    })
                                    if (selected) {
                                        titleRow.addView(OneUiVectorIconView(context, "check", Color.WHITE).apply {
                                            val px = (13 * density).toInt()
                                            layoutParams = LinearLayout.LayoutParams(px, px)
                                        })
                                    }
                                    card.addView(titleRow)
                                    card.addView(TextView(context).apply {
                                        text = prof.desc(isEn)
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
                    }

                    renderSoundGroup(
                        if (isEn) "Samsung Galaxy Keyboard (5)" else "Samsung Galaxy Keyboard (៥)",
                        KeyboardSoundProfile.entries.filter { !it.isIphone },
                        topGapDp = 2
                    )
                    renderSoundGroup(
                        if (isEn) "iPhone Keyboard (5)" else "iPhone Keyboard (៥)",
                        KeyboardSoundProfile.entries.filter { it.isIphone },
                        topGapDp = 8
                    )

                    addSliderControl(
                        if (isEn) "Key Volume" else "កម្រិតសំឡេង",
                        "${(soundVolume * 100f).roundToInt()}%",
                        95,
                        ((soundVolume - 0.05f) * 100f).roundToInt(),
                        onStopTracking = { triggerKeyFeedback(KeyRole.CHARACTER, forcePreview = true) }
                    ) { p, labelTv ->
                        val nextVol = (0.05f + p / 100f).coerceIn(0.05f, 1.0f)
                        labelTv.text = "${(nextVol * 100f).roundToInt()}%"
                        setSoundVolume(nextVol)
                        listener?.onSoundVolumeChanged(nextVol)
                    }

                    addSliderControl(
                        if (isEn) "Vibration Strength" else "កម្លាំងញ័រ",
                        "${(vibrationStrength * 100f).roundToInt()}%",
                        95,
                        ((vibrationStrength - 0.05f) * 100f).roundToInt(),
                        onStopTracking = { performKeyVibration(kind = 0, forcePreview = true) }
                    ) { p, labelTv ->
                        val nextStr = (0.05f + p / 100f).coerceIn(0.05f, 1.0f)
                        labelTv.text = "${(nextStr * 100f).roundToInt()}%"
                        if (!vibrationEnabled) {
                            setVibrationEnabled(true)
                            listener?.onVibrationEnabledChanged(true)
                        }
                        setVibrationStrength(nextStr)
                        listener?.onVibrationStrengthChanged(nextStr)
                    }
                }
                "size" -> {
                    addSliderControl(
                        if (isEn) "Keyboard Height" else "កម្ពស់ក្តារចុច",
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
                        if (isEn) "Corner Radius" else "ភាពមូលជ្រុងគ្រាប់ចុច",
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
                        if (isEn) "Key Text Size" else "ទំហំតួអក្សរ",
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
                else -> {
                    val activeStyle = listener?.getKeyboardStyleMode() ?: keyboardStyleMode
                    bodyList.addView(TextView(context).apply {
                        text = if (isEn) "Choose Keyboard Mode" else "ជ្រើសរើសទម្រង់ក្តារចុច"
                        textSize = 12f
                        setTextColor(subText)
                        setPadding((4 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (8 * density).toInt())
                    })

                    fun buildModeCard(
                        iconType: String,
                        title: String,
                        subtitle: String,
                        selected: Boolean,
                        onSelect: () -> Unit
                    ): LinearLayout {
                        return LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                bottomMargin = (6 * density).toInt()
                            }
                            setPadding((11 * density).toInt(), (9 * density).toInt(), (11 * density).toInt(), (9 * density).toInt())
                            background = GradientDrawable().apply {
                                setColor(if (selected) Color.parseColor(accentHex) else cardFill)
                                cornerRadius = 12f * density
                            }
                            setOnClickListener { onSelect() }
                            val titleRow = LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                            }
                            titleRow.addView(OneUiVectorIconView(context, iconType, if (selected) Color.WHITE else Color.parseColor(accentHex)).apply {
                                val px = (15 * density).toInt()
                                layoutParams = LinearLayout.LayoutParams(px, px).apply {
                                    marginEnd = (7 * density).toInt()
                                }
                            })
                            titleRow.addView(TextView(context).apply {
                                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                text = title
                                textSize = 13f
                                setTextColor(if (selected) Color.WHITE else textMain)
                            })
                            if (selected) {
                                titleRow.addView(OneUiVectorIconView(context, "check", Color.WHITE).apply {
                                    val px = (14 * density).toInt()
                                    layoutParams = LinearLayout.LayoutParams(px, px)
                                })
                            }
                            addView(titleRow)
                            addView(TextView(context).apply {
                                text = subtitle
                                textSize = 10.5f
                                setPadding((22 * density).toInt(), (3 * density).toInt(), 0, 0)
                                setTextColor(if (selected) Color.parseColor("#DBEAFE") else subText)
                            })
                        }
                    }

                    bodyList.addView(
                        buildModeCard(
                            "standard_kb",
                            "Standard Keyboard",
                            if (isEn) "5-row tap layout · Shift & 1/2 symbols" else "ក្តារចុចស្តង់ដារ · មាន Shift និងផ្ទាំងសញ្ញា 1/2",
                            activeStyle == KeyboardStyleMode.STANDARD
                        ) {
                            closeSettingsToolbarAndPopup()
                            listener?.onKeyboardStyleModeChanged(KeyboardStyleMode.STANDARD)
                        }
                    )
                    bodyList.addView(
                        buildModeCard(
                            "gesture_kb",
                            "Gesture Keyboard",
                            if (isEn) "Dual-character flick keyboard · Tap or flick down" else "ក្តារចុចអូស · ចុចលើ ឬអូសចុះក្រោម",
                            activeStyle == KeyboardStyleMode.GESTURE
                        ) {
                            closeSettingsToolbarAndPopup()
                            listener?.onKeyboardStyleModeChanged(KeyboardStyleMode.GESTURE)
                        }
                    )
                    bodyList.addView(
                        buildModeCard(
                            "floating_kb",
                            "Floating Keyboard",
                            if (isEn) "Movable floating keyboard with 4-corner resize" else "ក្តារចុចអណ្តែត · អូសផ្លាស់ទី និងពង្រីកជ្រុង ៤",
                            activeStyle == KeyboardStyleMode.FLOATING
                        ) {
                            closeSettingsToolbarAndPopup()
                            listener?.onKeyboardStyleModeChanged(KeyboardStyleMode.FLOATING)
                        }
                    )

                    if (activeStyle == KeyboardStyleMode.FLOATING) {
                        bodyList.addView(TextView(context).apply {
                            text = if (isEn) {
                                "Drag the bottom handle to move. Drag any of the 4 corners to resize."
                            } else {
                                "អូសសញ្ញាខាងក្រោមដើម្បីប្ដូរទីតាំង · អូសជ្រុងទាំង ៤ ដើម្បីពង្រីក/បង្រួម។"
                            }
                            textSize = 11f
                            setTextColor(subText)
                            setPadding((4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (8 * density).toInt())
                        })
                        val resetRow = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER
                            setPadding((10 * density).toInt(), (9 * density).toInt(), (10 * density).toInt(), (9 * density).toInt())
                            background = GradientDrawable().apply {
                                setColor(cardFill)
                                cornerRadius = 11f * density
                            }
                            setOnClickListener {
                                listener?.onResetFloatingBounds()
                                closeSettingsToolbarAndPopup()
                            }
                        }
                        resetRow.addView(OneUiVectorIconView(context, "reset", Color.parseColor(accentHex)).apply {
                            val px = (14 * density).toInt()
                            layoutParams = LinearLayout.LayoutParams(px, px).apply {
                                marginEnd = (6 * density).toInt()
                            }
                        })
                        resetRow.addView(TextView(context).apply {
                            text = if (isEn) "Reset Position & Size" else "កំណត់ទីតាំង និងទំហំឡើងវិញ"
                            textSize = 12f
                            setTextColor(Color.parseColor(accentHex))
                        })
                        bodyList.addView(resetRow)
                    }
                }
                }
            }
        }

        root.addView(bodyContainer)
        renderAll()

        val host = parent as? ViewGroup ?: return
        val sidePadPx = (5f * density).toInt()
        val vPadPx = (3f * density).toInt()
        val availH = (height - paddingTop - suggestionBarHeightPx - paddingBottom).toInt()
        val panelH = availH.coerceIn((140 * density).toInt(), (315 * density).toInt())
        val cardH = (panelH - vPadPx * 2).coerceAtLeast((140 * density).toInt())
        val overlay = FrameLayout(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(sidePadPx, vPadPx, sidePadPx, vPadPx)
            isClickable = true
            isFocusable = false
            setOnClickListener {
                closeSettingsToolbarAndPopup()
            }
        }
        root.isClickable = true
        overlay.addView(
            root,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                cardH
            )
        )
        val overlayLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            panelH,
            Gravity.TOP
        ).apply {
            topMargin = (paddingTop + suggestionBarHeightPx).toInt()
            bottomMargin = paddingBottom
        }
        val insertIdx = (host.indexOfChild(this) + 1).coerceIn(0, host.childCount)
        host.addView(overlay, insertIdx, overlayLp)
        settingsPanelOverlay = overlay
        settingsPanelRootView = root

        settingsPanelSwitchAction = { nextTabId, nextEditMode ->
            val prevIdx = if (isEditMode) tabOrder.size else tabOrder.indexOf(activeTabId).coerceAtLeast(0)
            val resolvedTab = nextTabId?.takeIf { it in defaultTabIds } ?: activeTabId
            val nextIdx = if (nextEditMode) tabOrder.size else tabOrder.indexOf(resolvedTab).coerceAtLeast(0)
            val changed = (isEditMode != nextEditMode) || (!nextEditMode && activeTabId != resolvedTab)
            isEditMode = nextEditMode
            activeTabId = resolvedTab
            if (activeTabId == "clipboard" && !isEditMode) {
                loadClipboardHistory()
                val latestClipNow = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                    ?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                if (!latestClipNow.isNullOrEmpty()) {
                    addClipboardItem(latestClipNow)
                }
            }
            renderAll()
            bodyContainer.scrollTo(0, 0)
            if (changed) {
                val dir = if (nextIdx >= prevIdx) 1f else -1f
                bodyList.animate().cancel()
                bodyList.alpha = 0f
                bodyList.translationX = dir * 24f * density
                bodyList.translationY = 0f
                bodyList.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(195L)
                    .setInterpolator(oneUiEaseInterpolator)
                    .start()
            }
        }

        overlay.alpha = 0f
        root.scaleX = 0.96f
        root.scaleY = 0.96f
        root.translationY = -5f * density
        overlay.animate()
            .alpha(1f)
            .setDuration(180L)
            .setInterpolator(oneUiEaseInterpolator)
            .start()
        root.animate()
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(210L)
            .setInterpolator(oneUiEaseInterpolator)
            .start()
        invalidate()
    }
}
