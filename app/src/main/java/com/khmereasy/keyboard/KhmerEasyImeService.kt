package com.khmereasy.keyboard

import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import kotlin.math.roundToInt

class KhmerEasyImeService : InputMethodService(), FlickKeyboardView.OnKeyboardActionListener {

    private var rootContainer: FrameLayout? = null
    private var floatingCard: FrameLayout? = null
    private var kbShell: FrameLayout? = null
    private var keyboardView: FlickKeyboardView? = null
    private var dragHandleView: FloatingDragHandleView? = null
    private var sizeBadgeView: TextView? = null
    private val cornerHandles = mutableListOf<FloatingCornerHandleView>()

    private var keyboardStyleMode: KeyboardStyleMode = KeyboardStyleMode.GESTURE
    private val isFloatingMode: Boolean
        get() = keyboardStyleMode == KeyboardStyleMode.FLOATING
    private var floatXDp: Float = -1f
    private var floatYDp: Float = -1f
    private var floatWidthDp: Float = 308f
    private var floatHeightDp: Float = 268f
    private var isActivelyDraggingOrResizing: Boolean = false
    private var dragDownRawX: Float = 0f
    private var dragDownRawY: Float = 0f
    private var dragStartX: Float = 0f
    private var dragStartY: Float = 0f

    private val oneUiInterpolator = PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)

    private var hasPrunedInitialFreq = false
    private val customWords = linkedSetOf<String>()
    private val wordFreq = mutableMapOf<String, Int>()
    private val bigramFreq = mutableMapOf<String, Int>()
    private var clipboardManager: ClipboardManager? = null
    private var clipListenerRegistered = false
    private var lastLeftInset = 0
    private var lastTopInset = 0
    private var lastRightInset = 0
    private var lastBottomInset = 0
    private val idleHandler = Handler(Looper.getMainLooper())
    private val lightSleepRunnable = Runnable {
        keyboardView?.enterIdleSleep()
    }
    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        syncSystemClipboard()
    }

    private fun cancelIdleSleep() {
        idleHandler.removeCallbacks(lightSleepRunnable)
    }

    private fun scheduleIdleSleep() {
        idleHandler.removeCallbacks(lightSleepRunnable)
        idleHandler.postDelayed(lightSleepRunnable, 8_000L)
    }

    private fun setClipboardListening(active: Boolean) {
        val cm = clipboardManager ?: return
        if (active && !clipListenerRegistered) {
            try {
                cm.addPrimaryClipChangedListener(clipChangedListener)
                clipListenerRegistered = true
            } catch (_: Throwable) {
            }
        } else if (!active && clipListenerRegistered) {
            try {
                cm.removePrimaryClipChangedListener(clipChangedListener)
            } catch (_: Throwable) {
            } finally {
                clipListenerRegistered = false
            }
        }
    }

    private fun persistCustomWords(prefs: SharedPreferences) {
        val arr = JSONArray()
        customWords.forEach { arr.put(it) }
        prefs.edit()
            .putString("custom_words_v2", arr.toString())
            .putStringSet("custom_words", customWords.toSet())
            .apply()
    }

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(applicationContext)

        var migratedLegacy = false
        val rawCustomJson = prefs.getString("custom_words_v2", null)
        if (rawCustomJson != null) {
            try {
                val arr = JSONArray(rawCustomJson)
                for (i in 0 until arr.length()) {
                    val clean = KhmerFlickLayout.cleanWordToken(arr.optString(i, ""))
                    if (KhmerFlickLayout.isValidLearnableWord(clean)) {
                        customWords.add(clean)
                    } else {
                        migratedLegacy = true
                    }
                }
            } catch (_: Throwable) {
            }
        } else {
            prefs.getStringSet("custom_words", emptySet()).orEmpty().forEach { w ->
                val clean = KhmerFlickLayout.cleanWordToken(w)
                if (KhmerFlickLayout.isValidLearnableWord(clean)) {
                    customWords.add(clean)
                }
            }
            migratedLegacy = true
        }
        if (migratedLegacy) {
            persistCustomWords(prefs)
        }

        prefs.getStringSet("word_freq_v1", emptySet()).orEmpty().forEach { entry ->
            val idx = entry.lastIndexOf('\t')
            if (idx > 0) {
                val word = entry.substring(0, idx)
                val count = entry.substring(idx + 1).toIntOrNull()
                if (KhmerFlickLayout.isValidLearnableWord(word) && count != null && count > 0) {
                    wordFreq[word] = count
                }
            }
        }
        prefs.getStringSet("word_bigrams_v1", emptySet()).orEmpty().forEach { entry ->
            val lastTab = entry.lastIndexOf('\t')
            if (lastTab > 0) {
                val keyPart = entry.substring(0, lastTab)
                val count = entry.substring(lastTab + 1).toIntOrNull()
                val firstTab = keyPart.indexOf('\t')
                if (firstTab > 0 && count != null && count > 0) {
                    val prevTok = keyPart.substring(0, firstTab)
                    val nextTok = keyPart.substring(firstTab + 1)
                    if (KhmerFlickLayout.isValidLearnableWord(prevTok) && KhmerFlickLayout.isValidLearnableWord(nextTok)) {
                        bigramFreq[keyPart] = count
                    }
                }
            }
        }
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }

    override fun onDestroy() {
        cancelIdleSleep()
        setClipboardListening(false)
        floatingCard?.animate()?.cancel()
        sizeBadgeView?.animate()?.cancel()
        keyboardView?.enterIdleSleep()
        keyboardView?.releaseAudioResources()
        keyboardView = null
        kbShell = null
        dragHandleView = null
        sizeBadgeView = null
        cornerHandles.clear()
        floatingCard = null
        rootContainer = null
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            keyboardView?.enterIdleSleep()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            KhmerFlickLayout.releaseFullEnglishDictionary()
        }
    }

    private fun syncSystemClipboard() {
        try {
            val clipText = clipboardManager?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            if (clipText.isNullOrEmpty()) return
            val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
            val list = mutableListOf<String>()
            val raw = prefs.getString("clipboard_history_v1", null)
            if (raw != null) {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "")
                    if (s.isNotBlank() && s != clipText && !list.contains(s)) {
                        list.add(s)
                    }
                }
            }
            list.add(0, clipText)
            val outArr = JSONArray()
            list.take(25).forEach { outArr.put(it) }
            prefs.edit().putString("clipboard_history_v1", outArr.toString()).apply()
            keyboardView?.addClipboardItem(clipText)
        } catch (_: Throwable) {
        }
    }

    override fun onCreateInputView(): View {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val savedTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val isEn = ThemeColorPrefs.isEnglishAppLang(prefs)
        val savedScale = prefs.getFloat("keyboard_scale", 1.0f)
        val cornerDp = prefs.getFloat("key_corner_dp", 11f)
        val textScale = prefs.getFloat("key_text_scale", 1.0f)
        val zeroSpace = prefs.getBoolean("enable_zero_space", false)
        val soundOn = prefs.getBoolean("enable_sound", true)
        val soundProfile = KeyboardSoundProfile.fromId(prefs.getString("keyboard_sound_profile", null))
        val soundVolume = prefs.getFloat("sound_volume", 0.75f)
        val vibrationOn = prefs.getBoolean("enable_vibration", true)
        val vibrationStrength = prefs.getFloat("vibration_strength", 0.55f)
        val showNumbers = prefs.getBoolean("show_number_row", true)
        val legacyFloating = prefs.getBoolean("is_floating_mode", false)
        keyboardStyleMode = KeyboardStyleMode.fromId(prefs.getString("keyboard_style_mode", null), legacyFloating)
        floatXDp = prefs.getFloat("floating_x_dp", -1f)
        floatYDp = prefs.getFloat("floating_y_dp", -1f)
        floatWidthDp = prefs.getFloat("floating_width_dp", 308f).coerceIn(238f, 440f)
        floatHeightDp = prefs.getFloat("floating_height_dp", 268f).coerceIn(205f, 390f)

        val density = resources.displayMetrics.density
        val edgePadPx = (3f * density).roundToInt()
        val dragTabW = (92f * density).roundToInt()
        val dragTabH = (28f * density).roundToInt()
        val cornerHitPx = (28f * density).roundToInt()

        val kbView = FlickKeyboardView(this).apply {
            setAppLanguageEnglish(isEn)
            setTheme(savedTheme)
            reloadCustomBackgroundIfNeeded()
            setKeyboardScale(savedScale)
            setKeyCornerRadiusDp(cornerDp)
            setKeyTextScale(textScale)
            setZeroSpaceEnabled(zeroSpace)
            setSoundEnabled(soundOn)
            setSoundProfile(soundProfile)
            setSoundVolume(soundVolume)
            setVibrationEnabled(vibrationOn)
            setVibrationStrength(vibrationStrength)
            setEnglishAutoSpellEnabled(true)
            setNumberRowVisible(showNumbers)
            setKeyboardStyleMode(keyboardStyleMode)
            listener = this@KhmerEasyImeService
        }
        keyboardView = kbView

        val root = object : FrameLayout(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val effectiveHSpec = if (isFloatingMode && MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST) {
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(heightMeasureSpec), MeasureSpec.EXACTLY)
                } else {
                    heightMeasureSpec
                }
                super.onMeasure(widthMeasureSpec, effectiveHSpec)
            }

            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                super.onSizeChanged(w, h, oldw, oldh)
                if (isFloatingMode && !isActivelyDraggingOrResizing && w > 0 && h > 0) {
                    post { clampAndApplyFloatingLayout(animate = false) }
                }
            }
        }.apply {
            clipChildren = false
            clipToPadding = false
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (isFloatingMode) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        rootContainer = root

        val card = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        floatingCard = card

        val shell = FrameLayout(this).apply {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, 18f * density)
                }
            }
            addView(
                kbView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        kbShell = shell

        val badge = TextView(this).apply {
            textSize = 11.5f
            setTextColor(Color.WHITE)
            setPadding((11f * density).toInt(), (4f * density).toInt(), (11f * density).toInt(), (4f * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.argb(215, 15, 23, 42))
                cornerRadius = 999f
                setStroke((1f * density).toInt().coerceAtLeast(1), Color.parseColor("#5BC0B4"))
            }
            visibility = View.GONE
            alpha = 0f
        }
        sizeBadgeView = badge
        shell.addView(
            badge,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        card.addView(
            shell,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val handle = FloatingDragHandleView(this).apply {
            visibility = if (isFloatingMode) View.VISIBLE else View.GONE
        }
        dragHandleView = handle
        attachDragTouchListener(handle)
        card.addView(
            handle,
            FrameLayout.LayoutParams(dragTabW, dragTabH, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        )

        cornerHandles.clear()
        val corners = listOf(
            FloatingCornerHandleView.Corner.TL to (Gravity.TOP or Gravity.START),
            FloatingCornerHandleView.Corner.TR to (Gravity.TOP or Gravity.END),
            FloatingCornerHandleView.Corner.BL to (Gravity.BOTTOM or Gravity.START),
            FloatingCornerHandleView.Corner.BR to (Gravity.BOTTOM or Gravity.END)
        )
        corners.forEach { (corner, grav) ->
            val ch = FloatingCornerHandleView(this, corner).apply {
                visibility = if (isFloatingMode) View.VISIBLE else View.GONE
            }
            attachCornerResizeTouchListener(ch, corner, edgePadPx, dragTabH)
            val lp = FrameLayout.LayoutParams(cornerHitPx, cornerHitPx, grav)
            if (corner == FloatingCornerHandleView.Corner.BL || corner == FloatingCornerHandleView.Corner.BR) {
                lp.bottomMargin = (dragTabH - edgePadPx).coerceAtLeast(0)
            }
            card.addView(ch, lp)
            cornerHandles.add(ch)
        }

        root.addView(
            card,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
            val sysInsets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.captionBar() or
                    WindowInsetsCompat.Type.displayCutout()
            )
            lastLeftInset = sysInsets.left
            lastTopInset = sysInsets.top
            lastRightInset = sysInsets.right
            lastBottomInset = sysInsets.bottom

            if (isFloatingMode) {
                if (kbView.paddingLeft != 0 || kbView.paddingTop != 0 || kbView.paddingRight != 0 || kbView.paddingBottom != 0) {
                    kbView.setPadding(0, 0, 0, 0)
                    kbView.requestLayout()
                }
                if (!isActivelyDraggingOrResizing) {
                    clampAndApplyFloatingLayout(animate = false)
                }
            } else {
                val navInsets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.navigationBars() or
                        WindowInsetsCompat.Type.captionBar() or
                        WindowInsetsCompat.Type.displayCutout()
                )
                if (kbView.paddingLeft != navInsets.left ||
                    kbView.paddingRight != navInsets.right ||
                    kbView.paddingBottom != navInsets.bottom
                ) {
                    kbView.setPadding(navInsets.left, 0, navInsets.right, navInsets.bottom)
                    kbView.requestLayout()
                }
            }

            if (isFloatingMode) {
                applyFloatingWindowTransparency()
            } else {
                val currentTheme = KeyboardTheme.fromId(
                    getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE).getString("keyboard_theme", null)
                )
                applyExtractAreaStyling(currentTheme)
            }
            windowInsets
        }
        ViewCompat.requestApplyInsets(root)
        applyModeLayoutAndWindow(animateOneUi = false, themeOverride = savedTheme)
        return root
    }

    private fun themeSurfaceColor(theme: KeyboardTheme): Int = when (theme) {
        KeyboardTheme.CUSTOM -> Color.parseColor("#0B1020")
        KeyboardTheme.DEEP_DARK -> Color.parseColor("#000000")
        KeyboardTheme.ONEUI_DARK -> Color.parseColor("#17191E")
        else -> Color.parseColor("#E4ECF7")
    }

    private fun clearHorizontalMarginsAndPadding(v: View) {
        val lp = v.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            if (lp.leftMargin != 0 || lp.rightMargin != 0 || lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.leftMargin = 0
                lp.rightMargin = 0
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                v.layoutParams = lp
            }
        }
        if (v.paddingLeft != 0 || v.paddingRight != 0) {
            v.setPadding(0, v.paddingTop, 0, v.paddingBottom)
        }
    }

    private fun applyFloatingWindowTransparency() {
        val win = window?.window ?: return
        win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        win.decorView.setBackgroundColor(Color.TRANSPARENT)
        win.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            win.isNavigationBarContrastEnforced = false
        }
        win.findViewById<View>(android.R.id.content)?.setBackgroundColor(Color.TRANSPARENT)

        val inputArea = win.findViewById<ViewGroup>(android.R.id.inputArea)
        if (inputArea != null) {
            inputArea.setBackgroundColor(Color.TRANSPARENT)
            inputArea.clipChildren = false
            inputArea.clipToPadding = false
            clearHorizontalMarginsAndPadding(inputArea)
            val lp = inputArea.layoutParams
            if (lp != null && lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                if (lp is android.widget.LinearLayout.LayoutParams) {
                    lp.weight = 1f
                }
                inputArea.layoutParams = lp
            }
            val parent = inputArea.parent as? ViewGroup
            if (parent != null && parent != win.decorView) {
                parent.setBackgroundColor(Color.TRANSPARENT)
                parent.clipChildren = false
                parent.clipToPadding = false
            }
        }

        val extractArea = win.findViewById<View>(android.R.id.extractArea)
        extractArea?.setBackgroundColor(Color.TRANSPARENT)
        (extractArea?.parent as? ViewGroup)?.let { fsParent ->
            if (fsParent != win.decorView) {
                fsParent.setBackgroundColor(Color.TRANSPARENT)
            }
        }
        rootContainer?.setBackgroundColor(Color.TRANSPARENT)
    }

    private fun restoreDockedInputAreaLayout() {
        val win = window?.window ?: return
        val inputArea = win.findViewById<ViewGroup>(android.R.id.inputArea) ?: return
        val lp = inputArea.layoutParams
        if (lp != null && lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            if (lp is android.widget.LinearLayout.LayoutParams) {
                lp.weight = 0f
            }
            inputArea.layoutParams = lp
        }
    }

    private fun applyExtractAreaStyling(theme: KeyboardTheme) {
        if (isFloatingMode) {
            applyFloatingWindowTransparency()
            return
        }
        val win = window?.window ?: return
        val bgColor = themeSurfaceColor(theme)
        val density = resources.displayMetrics.density

        val inputArea = win.findViewById<ViewGroup>(android.R.id.inputArea)
        if (inputArea != null) {
            inputArea.setBackgroundColor(bgColor)
            clearHorizontalMarginsAndPadding(inputArea)
        }

        val extractArea = win.findViewById<ViewGroup>(android.R.id.extractArea) ?: return
        val fsParent = extractArea.parent as? ViewGroup
        if (fsParent != null && fsParent != win.decorView) {
            fsParent.setBackgroundColor(bgColor)
            clearHorizontalMarginsAndPadding(fsParent)
        }

        extractArea.setBackgroundColor(bgColor)
        val extractLp = extractArea.layoutParams
        if (extractLp is ViewGroup.MarginLayoutParams) {
            if (extractLp.leftMargin != 0 || extractLp.rightMargin != 0 || extractLp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                extractLp.leftMargin = 0
                extractLp.rightMargin = 0
                extractLp.width = ViewGroup.LayoutParams.MATCH_PARENT
                extractArea.layoutParams = extractLp
            }
        }

        val padH = (8 * density).toInt()
        val padV = (6 * density).toInt()
        val targetLeft = lastLeftInset + padH
        val targetRight = lastRightInset + padH
        if (extractArea.paddingLeft != targetLeft ||
            extractArea.paddingTop != padV ||
            extractArea.paddingRight != targetRight ||
            extractArea.paddingBottom != padV
        ) {
            extractArea.setPadding(targetLeft, padV, targetRight, padV)
        }

        val isDark = theme != KeyboardTheme.ONEUI_WHITE
        val fieldFill = when (theme) {
            KeyboardTheme.CUSTOM -> Color.parseColor("#1C2436")
            KeyboardTheme.DEEP_DARK -> Color.parseColor("#16181E")
            KeyboardTheme.ONEUI_DARK -> Color.parseColor("#252830")
            else -> Color.WHITE
        }
        val fieldStroke = if (isDark) Color.argb(60, 255, 255, 255) else Color.parseColor("#CBD5E1")
        val fieldText = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
        val fieldHint = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")
        val btnFill = if (theme == KeyboardTheme.CUSTOM) Color.parseColor("#4F46E5") else Color.parseColor("#1A73E8")

        fun styleChildren(group: ViewGroup) {
            for (i in 0 until group.childCount) {
                val child = group.getChildAt(i)
                when {
                    child is EditText || child.id == android.R.id.inputExtractEditText -> {
                        child.background = GradientDrawable().apply {
                            setColor(fieldFill)
                            cornerRadius = 11f * density
                            setStroke((1 * density).toInt().coerceAtLeast(1), fieldStroke)
                        }
                        val epH = (12 * density).toInt()
                        val epV = (8 * density).toInt()
                        child.setPadding(epH, epV, epH, epV)
                        if (child is EditText) {
                            child.setTextColor(fieldText)
                            child.setHintTextColor(fieldHint)
                        }
                    }
                    child is Button -> {
                        child.background = GradientDrawable().apply {
                            setColor(btnFill)
                            cornerRadius = 10f * density
                        }
                        child.setTextColor(Color.WHITE)
                        val bpH = (14 * density).toInt()
                        val bpV = (6 * density).toInt()
                        child.setPadding(bpH, bpV, bpH, bpV)
                    }
                    child is ViewGroup -> {
                        child.setBackgroundColor(Color.TRANSPARENT)
                        val clp = child.layoutParams
                        if (clp is ViewGroup.MarginLayoutParams && (clp.leftMargin != 0 || clp.rightMargin != 0)) {
                            clp.leftMargin = 0
                            clp.rightMargin = 0
                            child.layoutParams = clp
                        }
                        styleChildren(child)
                    }
                }
            }
        }
        styleChildren(extractArea)
    }

    private fun applyCurrentExtractStyling() {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val theme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        applyExtractAreaStyling(theme)
    }

    override fun onEvaluateFullscreenMode(): Boolean {
        if (isFloatingMode) return false
        return super.onEvaluateFullscreenMode()
    }

    override fun onConfigureWindow(win: Window, isFullscreen: Boolean, isKeyboardVisible: Boolean) {
        super.onConfigureWindow(win, isFullscreen, isKeyboardVisible)
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val theme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        if (isFloatingMode) {
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            applyFloatingWindowTransparency()
        } else {
            restoreDockedInputAreaLayout()
            win.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (isFullscreen) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
            )
            win.setBackgroundDrawable(ColorDrawable(themeSurfaceColor(theme)))
            applyCurrentExtractStyling()
        }
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        if (!isFloatingMode) return
        val root = rootContainer
        val totalH = if (root != null) {
            effectiveFloatingBoundsHeight(root)
        } else {
            window?.window?.decorView?.height?.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        }
        outInsets.contentTopInsets = totalH
        outInsets.visibleTopInsets = totalH
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        val card = floatingCard
        if (card != null && card.width > 0 && card.height > 0) {
            val margin = (10f * resources.displayMetrics.density).toInt()
            val loc = IntArray(2)
            card.getLocationInWindow(loc)
            val l = (loc[0] - margin).coerceAtLeast(0)
            val t = (loc[1] - margin).coerceAtLeast(0)
            val r = loc[0] + card.width + margin
            val b = loc[1] + card.height + margin
            outInsets.touchableRegion.set(l, t, r, b)
        } else {
            outInsets.touchableRegion.setEmpty()
        }
    }

    override fun onUpdateExtractingVisibility(ei: EditorInfo?) {
        super.onUpdateExtractingVisibility(ei)
        if (!isFloatingMode) applyCurrentExtractStyling()
    }

    override fun onUpdateExtractingViews(ei: EditorInfo?) {
        super.onUpdateExtractingViews(ei)
        if (!isFloatingMode) applyCurrentExtractStyling()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        rootContainer?.let { ViewCompat.requestApplyInsets(it) }
        if (isFloatingMode) {
            rootContainer?.post { clampAndApplyFloatingLayout(animate = false) }
        } else {
            applyCurrentExtractStyling()
        }
    }

    private fun updateNavigationBarAppearance(theme: KeyboardTheme) {
        val floatingThemeBorder = when (theme) {
            KeyboardTheme.CUSTOM -> Color.argb(145, 91, 192, 180)
            KeyboardTheme.DEEP_DARK -> Color.argb(110, 91, 192, 180)
            KeyboardTheme.ONEUI_DARK -> Color.argb(115, 91, 192, 180)
            else -> Color.argb(135, 71, 175, 165)
        }
        val surfaceColor = themeSurfaceColor(theme)
        dragHandleView?.setThemeColors(surfaceColor, floatingThemeBorder, theme != KeyboardTheme.ONEUI_WHITE)
        if (isFloatingMode) {
            val density = resources.displayMetrics.density
            kbShell?.foreground = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = 18f * density
                setStroke((1.5f * density).toInt().coerceAtLeast(1), floatingThemeBorder)
            }
        } else {
            kbShell?.foreground = null
        }

        window?.window?.let { win ->
            if (isFloatingMode) {
                WindowCompat.setDecorFitsSystemWindows(win, false)
                applyFloatingWindowTransparency()
            } else {
                WindowCompat.setDecorFitsSystemWindows(win, true)
                WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightNavigationBars =
                    (theme != KeyboardTheme.ONEUI_DARK && theme != KeyboardTheme.DEEP_DARK && theme != KeyboardTheme.CUSTOM)
                win.setBackgroundDrawable(ColorDrawable(surfaceColor))
            }
        }
        if (!isFloatingMode) {
            applyExtractAreaStyling(theme)
        }
    }

    private fun effectiveFloatingBoundsWidth(root: View): Int = maxOf(
        root.width,
        window?.window?.decorView?.width ?: 0,
        resources.displayMetrics.widthPixels
    )

    private fun effectiveFloatingBoundsHeight(root: View): Int = maxOf(
        root.height,
        window?.window?.decorView?.height ?: 0,
        resources.displayMetrics.heightPixels
    )

    private fun clampAndApplyFloatingLayout(animate: Boolean) {
        val root = rootContainer ?: return
        val card = floatingCard ?: return
        val shell = kbShell ?: return
        if (!isFloatingMode) return

        val density = resources.displayMetrics.density
        val edgePadPx = (3f * density).roundToInt()
        val dragTabH = (28f * density).roundToInt()

        val rootW = effectiveFloatingBoundsWidth(root)
        val rootH = effectiveFloatingBoundsHeight(root)

        val minCardX = lastLeftInset + 4f * density
        val maxCardRight = (rootW - lastRightInset - 4f * density).coerceAtLeast(minCardX + 240f * density)
        val minCardY = lastTopInset + 8f * density
        val maxCardBottom = (rootH - lastBottomInset - 6f * density).coerceAtLeast(minCardY + 230f * density)

        val maxKbWDp = ((maxCardRight - minCardX - edgePadPx * 2) / density).coerceAtLeast(238f)
        val maxKbHDp = ((maxCardBottom - minCardY - edgePadPx - dragTabH) / density).coerceAtLeast(205f)
        floatWidthDp = floatWidthDp.coerceIn(238f, minOf(440f, maxKbWDp))
        floatHeightDp = floatHeightDp.coerceIn(205f, minOf(390f, maxKbHDp))

        val kbW = (floatWidthDp * density).roundToInt()
        val kbH = (floatHeightDp * density).roundToInt()
        val cardW = kbW + edgePadPx * 2
        val cardH = kbH + edgePadPx + dragTabH

        val maxX = (maxCardRight - cardW).coerceAtLeast(minCardX)
        val maxY = (maxCardBottom - cardH).coerceAtLeast(minCardY)

        val targetX = if (floatXDp < 0f) {
            ((minCardX + maxCardRight - cardW) / 2f).coerceIn(minCardX, maxX)
        } else {
            (floatXDp * density).coerceIn(minCardX, maxX)
        }
        val targetY = if (floatYDp < 0f) {
            (maxCardBottom - cardH - 16f * density).coerceIn(minCardY, maxY)
        } else {
            (floatYDp * density).coerceIn(minCardY, maxY)
        }
        floatXDp = targetX / density
        floatYDp = targetY / density

        val shellLp = (shell.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(kbW, kbH)
        if (shellLp.width != kbW || shellLp.height != kbH ||
            shellLp.leftMargin != edgePadPx || shellLp.topMargin != edgePadPx ||
            shellLp.rightMargin != edgePadPx || shellLp.bottomMargin != dragTabH
        ) {
            shellLp.width = kbW
            shellLp.height = kbH
            shellLp.setMargins(edgePadPx, edgePadPx, edgePadPx, dragTabH)
            shell.layoutParams = shellLp
        }

        val cardLp = (card.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        if (cardLp.width != ViewGroup.LayoutParams.WRAP_CONTENT || cardLp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            cardLp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            cardLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            card.layoutParams = cardLp
        }

        card.x = targetX
        card.y = targetY
        if (animate) {
            playOneUiEnterAnimation(floating = true)
        }
        card.requestLayout()
        root.requestLayout()
    }

    private fun applyModeLayoutAndWindow(animateOneUi: Boolean, themeOverride: KeyboardTheme? = null) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val theme = themeOverride ?: KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val density = resources.displayMetrics.density
        val root = rootContainer
        val card = floatingCard
        val shell = kbShell
        val kbView = keyboardView

        kbView?.setKeyboardStyleMode(keyboardStyleMode)

        if (isFloatingMode) {
            root?.layoutParams = root?.layoutParams?.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.MATCH_PARENT
            }
            shell?.clipToOutline = true
            shell?.elevation = 12f * density
            dragHandleView?.visibility = View.VISIBLE
            cornerHandles.forEach { it.visibility = View.VISIBLE }
            kbView?.setPadding(0, 0, 0, 0)
            window?.window?.let { win ->
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            applyFloatingWindowTransparency()
            updateNavigationBarAppearance(theme)
            clampAndApplyFloatingLayout(animate = animateOneUi)
        } else {
            floatingCard?.animate()?.cancel()
            restoreDockedInputAreaLayout()
            root?.layoutParams = root?.layoutParams?.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.WRAP_CONTENT
            }
            card?.x = 0f
            card?.y = 0f
            card?.scaleX = 1f
            card?.scaleY = 1f
            card?.alpha = 1f
            card?.translationY = 0f
            card?.layoutParams = (card?.layoutParams as? FrameLayout.LayoutParams)?.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.WRAP_CONTENT
            }
            shell?.clipToOutline = false
            shell?.elevation = 0f
            shell?.foreground = null
            shell?.layoutParams = (shell?.layoutParams as? FrameLayout.LayoutParams)?.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                setMargins(0, 0, 0, 0)
            }
            dragHandleView?.visibility = View.GONE
            cornerHandles.forEach { it.visibility = View.GONE }
            sizeBadgeView?.visibility = View.GONE
            window?.window?.let { win ->
                val isFs = isFullscreenMode
                win.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    if (isFs) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            updateNavigationBarAppearance(theme)
            if (animateOneUi) {
                playOneUiEnterAnimation(floating = false)
            }
        }
        root?.let { ViewCompat.requestApplyInsets(it) }
    }

    private fun playOneUiEnterAnimation(floating: Boolean) {
        val card = floatingCard ?: return
        card.animate().cancel()
        if (floating) {
            val density = resources.displayMetrics.density
            card.alpha = 0.65f
            card.scaleX = 0.90f
            card.scaleY = 0.90f
            card.translationY = 18f * density
            card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(280L)
                .setInterpolator(oneUiInterpolator)
                .start()
        } else {
            val density = resources.displayMetrics.density
            card.alpha = 0.78f
            card.scaleX = 0.96f
            card.scaleY = 0.96f
            card.translationY = 16f * density
            card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(240L)
                .setInterpolator(oneUiInterpolator)
                .start()
        }
    }

    private fun beginFloatingDrag(rawX: Float, rawY: Float) {
        val card = floatingCard ?: return
        if (!isFloatingMode) return
        isActivelyDraggingOrResizing = true
        dragDownRawX = rawX
        dragDownRawY = rawY
        dragStartX = card.x
        dragStartY = card.y
        card.animate().cancel()
        card.animate()
            .scaleX(1.02f)
            .scaleY(1.02f)
            .setDuration(140L)
            .setInterpolator(oneUiInterpolator)
            .start()
    }

    private fun moveFloatingDrag(rawX: Float, rawY: Float) {
        val card = floatingCard ?: return
        val root = rootContainer ?: return
        if (!isFloatingMode) return
        val density = resources.displayMetrics.density
        val rootW = effectiveFloatingBoundsWidth(root)
        val rootH = effectiveFloatingBoundsHeight(root)
        val cardW = card.width.takeIf { it > 0 } ?: ((floatWidthDp + 6f) * density).roundToInt()
        val cardH = card.height.takeIf { it > 0 } ?: ((floatHeightDp + 31f) * density).roundToInt()
        val minX = lastLeftInset + 4f * density
        val maxX = (rootW - lastRightInset - 4f * density - cardW).coerceAtLeast(minX)
        val minY = lastTopInset + 8f * density
        val maxY = (rootH - lastBottomInset - 6f * density - cardH).coerceAtLeast(minY)
        val nx = (dragStartX + (rawX - dragDownRawX)).coerceIn(minX, maxX)
        val ny = (dragStartY + (rawY - dragDownRawY)).coerceIn(minY, maxY)
        card.x = nx
        card.y = ny
        floatXDp = nx / density
        floatYDp = ny / density
    }

    private fun endFloatingDrag() {
        val card = floatingCard ?: return
        val root = rootContainer
        isActivelyDraggingOrResizing = false
        card.animate().cancel()
        card.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180L)
            .setInterpolator(oneUiInterpolator)
            .start()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putFloat("floating_x_dp", floatXDp)
            .putFloat("floating_y_dp", floatYDp)
            .apply()
        card.requestLayout()
        root?.requestLayout()
    }

    override fun onFloatingBarDragStart(rawX: Float, rawY: Float) {
        beginFloatingDrag(rawX, rawY)
    }

    override fun onFloatingBarDragMove(rawX: Float, rawY: Float) {
        moveFloatingDrag(rawX, rawY)
    }

    override fun onFloatingBarDragEnd() {
        endFloatingDrag()
    }

    private fun attachDragTouchListener(handle: View) {
        handle.setOnTouchListener { _, ev ->
            if (!isFloatingMode || floatingCard == null || rootContainer == null) return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    beginFloatingDrag(ev.rawX, ev.rawY)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    moveFloatingDrag(ev.rawX, ev.rawY)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    endFloatingDrag()
                    true
                }
                else -> false
            }
        }
    }

    private fun attachCornerResizeTouchListener(
        handle: FloatingCornerHandleView,
        corner: FloatingCornerHandleView.Corner,
        edgePadPx: Int,
        dragTabH: Int
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var startCardX = 0f
        var startCardY = 0f
        var startKbW = 0f
        var startKbH = 0f
        var anchorRight = 0f
        var anchorBottom = 0f

        handle.setOnTouchListener { _, ev ->
            val card = floatingCard ?: return@setOnTouchListener false
            val shell = kbShell ?: return@setOnTouchListener false
            val root = rootContainer ?: return@setOnTouchListener false
            if (!isFloatingMode) return@setOnTouchListener false
            val density = resources.displayMetrics.density

            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isActivelyDraggingOrResizing = true
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startCardX = card.x
                    startCardY = card.y
                    startKbW = shell.width.toFloat()
                    startKbH = shell.height.toFloat()
                    anchorRight = startCardX + startKbW + edgePadPx * 2f
                    anchorBottom = startCardY + startKbH + edgePadPx + dragTabH
                    handle.setActive(true)
                    sizeBadgeView?.apply {
                        animate().cancel()
                        text = "${(startKbW / density).roundToInt()} × ${(startKbH / density).roundToInt()} dp"
                        visibility = View.VISIBLE
                        alpha = 0f
                        animate().alpha(1f).setDuration(130L).setInterpolator(oneUiInterpolator).start()
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val rootW = effectiveFloatingBoundsWidth(root)
                    val rootH = effectiveFloatingBoundsHeight(root)
                    val minCardX = lastLeftInset + 4f * density
                    val maxCardRight = rootW - lastRightInset - 4f * density
                    val minCardY = lastTopInset + 8f * density
                    val maxCardBottom = rootH - lastBottomInset - 6f * density

                    val minKbW = 238f * density
                    val minKbH = 205f * density
                    val maxKbW = 440f * density
                    val maxKbH = 390f * density

                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY

                    val newKbW: Float
                    val newCardX: Float
                    if (corner == FloatingCornerHandleView.Corner.TR || corner == FloatingCornerHandleView.Corner.BR) {
                        val availW = (maxCardRight - startCardX - edgePadPx * 2f).coerceAtLeast(minKbW)
                        newKbW = (startKbW + dx).coerceIn(minKbW, minOf(maxKbW, availW))
                        newCardX = startCardX
                    } else {
                        val availW = (anchorRight - minCardX - edgePadPx * 2f).coerceAtLeast(minKbW)
                        newKbW = (startKbW - dx).coerceIn(minKbW, minOf(maxKbW, availW))
                        newCardX = anchorRight - (newKbW + edgePadPx * 2f)
                    }

                    val newKbH: Float
                    val newCardY: Float
                    if (corner == FloatingCornerHandleView.Corner.BL || corner == FloatingCornerHandleView.Corner.BR) {
                        val availH = (maxCardBottom - startCardY - edgePadPx - dragTabH).coerceAtLeast(minKbH)
                        newKbH = (startKbH + dy).coerceIn(minKbH, minOf(maxKbH, availH))
                        newCardY = startCardY
                    } else {
                        val availH = (anchorBottom - minCardY - edgePadPx - dragTabH).coerceAtLeast(minKbH)
                        newKbH = (startKbH - dy).coerceIn(minKbH, minOf(maxKbH, availH))
                        newCardY = anchorBottom - (newKbH + edgePadPx + dragTabH)
                    }

                    card.x = newCardX
                    card.y = newCardY
                    floatXDp = newCardX / density
                    floatYDp = newCardY / density
                    floatWidthDp = newKbW / density
                    floatHeightDp = newKbH / density

                    val targetW = newKbW.roundToInt()
                    val targetH = newKbH.roundToInt()
                    val lp = shell.layoutParams
                    if (lp != null && (lp.width != targetW || lp.height != targetH)) {
                        lp.width = targetW
                        lp.height = targetH
                        shell.layoutParams = lp
                    }
                    sizeBadgeView?.text = "${floatWidthDp.roundToInt()} × ${floatHeightDp.roundToInt()} dp"
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isActivelyDraggingOrResizing = false
                    handle.setActive(false)
                    sizeBadgeView?.let { badge ->
                        badge.animate().cancel()
                        badge.animate()
                            .alpha(0f)
                            .setDuration(180L)
                            .setInterpolator(oneUiInterpolator)
                            .withEndAction { badge.visibility = View.GONE }
                            .start()
                    }
                    val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
                    prefs.edit()
                        .putFloat("floating_x_dp", floatXDp)
                        .putFloat("floating_y_dp", floatYDp)
                        .putFloat("floating_width_dp", floatWidthDp)
                        .putFloat("floating_height_dp", floatHeightDp)
                        .apply()
                    card.requestLayout()
                    root.requestLayout()
                    true
                }
                else -> false
            }
        }
    }

    override fun onThemeChanged(theme: KeyboardTheme) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("keyboard_theme", theme.id).apply()
        updateNavigationBarAppearance(theme)
    }

    override fun getKeyboardStyleMode(): KeyboardStyleMode = keyboardStyleMode

    override fun onKeyboardStyleModeChanged(style: KeyboardStyleMode) {
        if (keyboardStyleMode == style) return
        val wasFloating = isFloatingMode
        keyboardStyleMode = style
        val nowFloating = isFloatingMode
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("keyboard_style_mode", style.id)
            .putBoolean("is_floating_mode", nowFloating)
            .apply()
        if (wasFloating != nowFloating) {
            updateFullscreenMode()
            applyModeLayoutAndWindow(animateOneUi = true)
        } else {
            keyboardView?.setKeyboardStyleMode(style)
        }
    }

    override fun onResetFloatingBounds() {
        floatXDp = -1f
        floatYDp = -1f
        floatWidthDp = 308f
        floatHeightDp = 268f
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putFloat("floating_x_dp", -1f)
            .putFloat("floating_y_dp", -1f)
            .putFloat("floating_width_dp", 308f)
            .putFloat("floating_height_dp", 268f)
            .apply()
        if (isFloatingMode) {
            clampAndApplyFloatingLayout(animate = true)
        }
    }

    override fun getSavedWords(): List<String> = customWords.toList()

    override fun onDoubleSpaceSaveWord(): String? {
        val ic = currentInputConnection ?: return null
        val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        if (before.isEmpty()) return null
        val currentLine = before.substringAfterLast('\n')
        val trimmed = currentLine.trimEnd { it == ' ' || it == '\u200B' }
        if (trimmed.isEmpty()) return null
        val lastToken = trimmed.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        val clean = KhmerFlickLayout.cleanWordToken(lastToken)
        if (!KhmerFlickLayout.isValidLearnableWord(clean)) return null
        if (customWords.none { it.equals(clean, ignoreCase = true) }) {
            customWords.add(clean)
            val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
            persistCustomWords(prefs)
        }
        recordWordUsage(clean, 2)
        refreshSuggestions()
        return clean
    }

    override fun onSaveCustomWord(rawWord: String): String? {
        val collapsed = rawWord.trim().replace(Regex("[\\s\\u200B]+"), " ")
        if (collapsed.isEmpty()) return null
        val clean = if (collapsed.contains(' ')) {
            collapsed
        } else {
            KhmerFlickLayout.cleanWordToken(collapsed).ifEmpty { collapsed }
        }
        val hasLetterOrDigit = clean.any { it.isLetterOrDigit() || (it in '\u1780'..'\u17FF') }
        if (!hasLetterOrDigit || clean.length > 48) return null
        if (customWords.none { it.equals(clean, ignoreCase = true) }) {
            customWords.add(clean)
            val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
            persistCustomWords(prefs)
        }
        recordWordUsage(clean, 2)
        refreshSuggestions()
        return clean
    }

    private fun isWordAllowedToLearn(cleanWord: String): Boolean {
        if (!KhmerFlickLayout.isValidLearnableWord(cleanWord)) return false
        return customWords.any { it.equals(cleanWord, ignoreCase = true) } ||
            KhmerFlickLayout.isKnownDictionaryWord(cleanWord)
    }

    private fun persistFreqAndBigrams(prefs: SharedPreferences) {
        val encodedFreq = wordFreq.entries
            .sortedByDescending { it.value }
            .take(350)
            .map { "${it.key}\t${it.value}" }
            .toSet()
        val encodedBigrams = bigramFreq.entries
            .sortedByDescending { it.value }
            .take(400)
            .map { "${it.key}\t${it.value}" }
            .toSet()
        prefs.edit()
            .putStringSet("word_freq_v1", encodedFreq)
            .putStringSet("word_bigrams_v1", encodedBigrams)
            .apply()
    }

    private fun pruneUnknownFreqEntriesIfReady(prefs: SharedPreferences, force: Boolean = false) {
        if (!force && !KhmerFlickLayout.isFullEnglishDictionaryReady()) return
        val customLower = customWords.map { it.lowercase() }.toHashSet()
        fun allowed(w: String): Boolean {
            if (!KhmerFlickLayout.isValidLearnableWord(w)) return false
            if (customLower.contains(w.lowercase())) return true
            return KhmerFlickLayout.isKnownDictionaryWord(w)
        }
        var changed = false
        val wordIter = wordFreq.keys.iterator()
        while (wordIter.hasNext()) {
            val w = wordIter.next()
            if (!allowed(w)) {
                wordIter.remove()
                changed = true
            }
        }
        val bgIter = bigramFreq.keys.iterator()
        while (bgIter.hasNext()) {
            val k = bgIter.next()
            val tabIdx = k.indexOf('\t')
            if (tabIdx <= 0) {
                bgIter.remove()
                changed = true
                continue
            }
            val p = k.substring(0, tabIdx)
            val n = k.substring(tabIdx + 1)
            if (!allowed(p) || !allowed(n)) {
                bgIter.remove()
                changed = true
            }
        }
        if (changed) {
            persistFreqAndBigrams(prefs)
        }
    }

    override fun onDeleteSavedWord(word: String) {
        customWords.remove(word)
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        persistCustomWords(prefs)
        if (!KhmerFlickLayout.isKnownDictionaryWord(word)) {
            wordFreq.keys.removeAll { it.equals(word, ignoreCase = true) }
            val lower = word.lowercase()
            bigramFreq.keys.removeAll { key ->
                val idx = key.indexOf('\t')
                if (idx <= 0) true else key.substring(0, idx) == lower || key.substring(idx + 1).equals(word, ignoreCase = true)
            }
            persistFreqAndBigrams(prefs)
        }
        refreshSuggestions()
    }

    override fun onClearSavedWords() {
        val cleared = customWords.toList()
        customWords.clear()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        persistCustomWords(prefs)
        var changed = false
        for (word in cleared) {
            if (!KhmerFlickLayout.isKnownDictionaryWord(word)) {
                if (wordFreq.keys.removeAll { it.equals(word, ignoreCase = true) }) changed = true
                val lower = word.lowercase()
                if (bigramFreq.keys.removeAll { key ->
                    val idx = key.indexOf('\t')
                    if (idx <= 0) true else key.substring(0, idx) == lower || key.substring(idx + 1).equals(word, ignoreCase = true)
                }) changed = true
            }
        }
        if (changed) {
            persistFreqAndBigrams(prefs)
        }
        pruneUnknownFreqEntriesIfReady(prefs)
        refreshSuggestions()
    }

    override fun onKeyboardScaleChanged(scale: Float) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putFloat("keyboard_scale", scale).apply()
    }

    override fun onKeyCornerRadiusChanged(dp: Float) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putFloat("key_corner_dp", dp).apply()
    }

    override fun onKeyTextScaleChanged(scale: Float) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putFloat("key_text_scale", scale).apply()
    }

    override fun onSoundEnabledChanged(enabled: Boolean) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("enable_sound", enabled).apply()
    }

    override fun onSoundProfileChanged(profile: KeyboardSoundProfile) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("keyboard_sound_profile", profile.id).apply()
    }

    override fun onSoundVolumeChanged(volume: Float) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putFloat("sound_volume", volume).apply()
    }

    override fun onVibrationEnabledChanged(enabled: Boolean) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("enable_vibration", enabled).apply()
    }

    override fun onVibrationStrengthChanged(strength: Float) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putFloat("vibration_strength", strength).apply()
    }

    override fun onNumberRowVisibleChanged(visible: Boolean) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("show_number_row", visible).apply()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        cancelIdleSleep()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val savedTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val isEn = ThemeColorPrefs.isEnglishAppLang(prefs)
        val soundOn = prefs.getBoolean("enable_sound", true)
        val legacyFloating = prefs.getBoolean("is_floating_mode", false)
        val savedStyle = KeyboardStyleMode.fromId(prefs.getString("keyboard_style_mode", null), legacyFloating)
        val floatingChanged = (savedStyle == KeyboardStyleMode.FLOATING) != isFloatingMode
        val styleChanged = savedStyle != keyboardStyleMode
        keyboardStyleMode = savedStyle
        if (isFloatingMode) {
            floatXDp = prefs.getFloat("floating_x_dp", floatXDp)
            floatYDp = prefs.getFloat("floating_y_dp", floatYDp)
            floatWidthDp = prefs.getFloat("floating_width_dp", 308f).coerceIn(238f, 440f)
            floatHeightDp = prefs.getFloat("floating_height_dp", 268f).coerceIn(205f, 390f)
        }
        keyboardView?.setAppLanguageEnglish(isEn)
        keyboardView?.setTheme(savedTheme)
        keyboardView?.reloadCustomBackgroundIfNeeded()
        if (savedTheme == KeyboardTheme.CUSTOM) {
            keyboardView?.resumeCustomBgAnimation()
        }
        keyboardView?.setKeyCornerRadiusDp(prefs.getFloat("key_corner_dp", 11f))
        keyboardView?.setKeyTextScale(prefs.getFloat("key_text_scale", 1.0f))
        keyboardView?.setZeroSpaceEnabled(prefs.getBoolean("enable_zero_space", false))
        keyboardView?.setSoundEnabled(soundOn)
        keyboardView?.setSoundProfile(KeyboardSoundProfile.fromId(prefs.getString("keyboard_sound_profile", null)))
        keyboardView?.setSoundVolume(prefs.getFloat("sound_volume", 0.75f))
        val targetPkg = info?.packageName
        val isGameApp = if (!targetPkg.isNullOrEmpty()) {
            try {
                val ai = packageManager.getApplicationInfo(targetPkg, 0)
                ai.category == ApplicationInfo.CATEGORY_GAME
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }
        keyboardView?.setGameHostApp(isGameApp)
        if (soundOn) {
            keyboardView?.prepareAudioIfNeeded()
        }
        keyboardView?.setVibrationEnabled(prefs.getBoolean("enable_vibration", true))
        keyboardView?.setVibrationStrength(prefs.getFloat("vibration_strength", 0.55f))
        keyboardView?.setEnglishAutoSpellEnabled(true)
        keyboardView?.setNumberRowVisible(prefs.getBoolean("show_number_row", true))
        keyboardView?.setKeyboardStyleMode(keyboardStyleMode)
        if (!restarting) {
            keyboardView?.resetToMainLayer()
        }
        KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(applicationContext)
        if (floatingChanged) {
            updateFullscreenMode()
            applyModeLayoutAndWindow(animateOneUi = false, themeOverride = savedTheme)
        } else if (styleChanged) {
            rootContainer?.let { ViewCompat.requestApplyInsets(it) }
            updateNavigationBarAppearance(savedTheme)
        } else {
            rootContainer?.let { ViewCompat.requestApplyInsets(it) }
            updateNavigationBarAppearance(savedTheme)
        }
        setClipboardListening(true)
        syncSystemClipboard()
        if (!hasPrunedInitialFreq && KhmerFlickLayout.isFullEnglishDictionaryReady()) {
            hasPrunedInitialFreq = true
            pruneUnknownFreqEntriesIfReady(prefs)
        }
        refreshSuggestions()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        cancelIdleSleep()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val savedTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val isEn = ThemeColorPrefs.isEnglishAppLang(prefs)
        keyboardView?.setAppLanguageEnglish(isEn)
        keyboardView?.setTheme(savedTheme)
        keyboardView?.reloadCustomBackgroundIfNeeded()
        keyboardView?.resumeCustomBgAnimation()
        updateNavigationBarAppearance(savedTheme)
        if (isFloatingMode) {
            applyFloatingWindowTransparency()
            floatingCard?.let { card ->
                card.animate().cancel()
                card.alpha = 0.74f
                card.scaleX = 0.94f
                card.scaleY = 0.94f
                card.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(oneUiInterpolator)
                    .start()
            }
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        floatingCard?.animate()?.cancel()
        keyboardView?.pauseCustomBgAnimation()
        keyboardView?.resetToMainLayer()
        setClipboardListening(false)
        scheduleIdleSleep()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        floatingCard?.animate()?.cancel()
        keyboardView?.pauseCustomBgAnimation()
        keyboardView?.resetToMainLayer()
        setClipboardListening(false)
        scheduleIdleSleep()
    }

    private fun recordWordUsage(rawWord: String, weight: Int = 1, prevWord: String = "") {
        val clean = KhmerFlickLayout.cleanWordToken(rawWord)
        if (!isWordAllowedToLearn(clean)) return
        wordFreq[clean] = (wordFreq[clean] ?: 0) + weight

        val cleanPrev = KhmerFlickLayout.cleanWordToken(prevWord)
        if (isWordAllowedToLearn(cleanPrev) && !cleanPrev.equals(clean, ignoreCase = true)) {
            val bKey = "${cleanPrev.lowercase()}\t$clean"
            bigramFreq[bKey] = (bigramFreq[bKey] ?: 0) + weight
        }

        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        persistFreqAndBigrams(prefs)
    }

    private fun recordCurrentWordBeforeCursor() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(56, 0)?.toString().orEmpty()
        val cleaned = before.trimEnd { it.isWhitespace() || it == '\u200B' }
        val tokens = cleaned.split(Regex("[\\s\\u200B]+")).filter { it.isNotEmpty() }
        val lastWord = tokens.lastOrNull().orEmpty()
        val prevWord = if (tokens.size >= 2) tokens[tokens.size - 2] else ""
        if (lastWord.isNotEmpty()) {
            recordWordUsage(lastWord, 1, prevWord)
        }
    }

    override fun onCommitText(text: String) {
        val ic = currentInputConnection ?: return
        if (text == " " || text == "\u200B" || text == "\n" || text in setOf("។", "៖", ".", ",", "?", "!", ":")) {
            recordCurrentWordBeforeCursor()
        }
        ic.commitText(text, 1)
        refreshSuggestions()
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        refreshSuggestions()
    }

    override fun onEnter() {
        recordCurrentWordBeforeCursor()
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        if (info != null && (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
            val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
            if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action)
                keyboardView?.updateSuggestions(emptyList())
                return
            }
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        refreshSuggestions()
    }

    override fun onMoveCursor(delta: Int) {
        if (delta == 0) return
        val ic = currentInputConnection ?: return
        if (delta < 0) {
            val before = ic.getTextBeforeCursor(1, 0)
            if (before.isNullOrEmpty()) return
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
        } else {
            val after = ic.getTextAfterCursor(1, 0)
            if (after.isNullOrEmpty()) return
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
        refreshSuggestions()
    }

    override fun onApplySuggestion(word: String) {
        keyboardView?.resetDoubleSpaceTimer()
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(56, 0)?.toString().orEmpty()
        val parts = before.split(Regex("[\\s\\u200B]+"))
        val fragment = parts.lastOrNull().orEmpty()
        val prevWord = if (fragment.isEmpty()) {
            parts.dropLast(1).lastOrNull().orEmpty()
        } else if (parts.size >= 2) {
            parts[parts.size - 2]
        } else {
            ""
        }
        recordWordUsage(word, 2, prevWord)
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val zeroSpace = prefs.getBoolean("enable_zero_space", false)
        val isLatin = word.any { it in 'a'..'z' || it in 'A'..'Z' }
        val suffix = if (!isLatin && zeroSpace) "\u200B" else " "
        ic.beginBatchEdit()
        try {
            if (fragment.isNotEmpty() && word.startsWith(fragment)) {
                val remainder = word.substring(fragment.length)
                ic.commitText("$remainder$suffix", 1)
            } else {
                if (fragment.isNotEmpty()) {
                    ic.deleteSurroundingText(fragment.length, 0)
                }
                ic.commitText("$word$suffix", 1)
            }
        } finally {
            ic.endBatchEdit()
        }
        refreshSuggestions()
    }

    private fun refreshSuggestions() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val fragment = before.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        val activeMode = if (keyboardView?.isEnglishActive() == true) KeyboardMode.ENGLISH else KeyboardMode.KHMER
        if (fragment.isEmpty()) {
            if (activeMode == KeyboardMode.ENGLISH) {
                KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(applicationContext)
            }
            keyboardView?.updateSuggestions(
                KhmerFlickLayout.predictNextWords(before, activeMode, customWords, wordFreq, bigramFreq)
            )
            return
        }
        val isLatin = fragment.any { it in 'a'..'z' || it in 'A'..'Z' }
        if (isLatin || activeMode == KeyboardMode.ENGLISH) {
            KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(applicationContext)
        }
        val mode = if (isLatin) KeyboardMode.ENGLISH else activeMode
        keyboardView?.updateSuggestions(
            KhmerFlickLayout.suggestWords(fragment, mode, customWords, wordFreq, bigramFreq, before)
        )
    }

    private class FloatingCornerHandleView(
        context: Context,
        private val corner: Corner
    ) : View(context) {
        enum class Corner { TL, TR, BL, BR }

        private var active = false
        private val density = resources.displayMetrics.density
        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 5.4f * density
            color = Color.argb(120, 15, 23, 42)
        }
        private val bracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 3.4f * density
            color = Color.parseColor("#5BC0B4")
        }
        private val path = Path()

        fun setActive(isActive: Boolean) {
            if (active != isActive) {
                active = isActive
                bracketPaint.color = if (isActive) Color.parseColor("#7CE4D8") else Color.parseColor("#5BC0B4")
                bracketPaint.strokeWidth = (if (isActive) 4.2f else 3.4f) * density
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val pad = 2.5f * density
            val r = (12f * density).coerceAtMost(w * 0.45f)
            val leg = (11f * density).coerceAtMost(w - pad - r)
            path.reset()
            when (corner) {
                Corner.TL -> {
                    path.moveTo(pad, pad + r + leg)
                    path.lineTo(pad, pad + r)
                    path.quadTo(pad, pad, pad + r, pad)
                    path.lineTo(pad + r + leg, pad)
                }
                Corner.TR -> {
                    path.moveTo(w - pad - r - leg, pad)
                    path.lineTo(w - pad - r, pad)
                    path.quadTo(w - pad, pad, w - pad, pad + r)
                    path.lineTo(w - pad, pad + r + leg)
                }
                Corner.BL -> {
                    path.moveTo(pad, h - pad - r - leg)
                    path.lineTo(pad, h - pad - r)
                    path.quadTo(pad, h - pad, pad + r, h - pad)
                    path.lineTo(pad + r + leg, h - pad)
                }
                Corner.BR -> {
                    path.moveTo(w - pad - r - leg, h - pad)
                    path.lineTo(w - pad - r, h - pad)
                    path.quadTo(w - pad, h - pad, w - pad, h - pad - r)
                    path.lineTo(w - pad, h - pad - r - leg)
                }
            }
            canvas.drawPath(path, outlinePaint)
            canvas.drawPath(path, bracketPaint)
        }
    }

    private class FloatingDragHandleView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#17191E")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
            color = Color.argb(130, 91, 192, 180)
        }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 1.5f * density
            color = Color.parseColor("#CBD5E1")
        }
        private val tabPath = Path()
        private val iconPath = Path()

        fun setThemeColors(surfaceColor: Int, borderColor: Int, isDark: Boolean) {
            fillPaint.color = surfaceColor
            borderPaint.color = borderColor
            iconPaint.color = if (isDark) Color.parseColor("#CBD5E1") else Color.parseColor("#334155")
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val bPad = 1.2f * density
            val r = (h - bPad) * 0.72f

            tabPath.reset()
            tabPath.moveTo(0f, 0f)
            tabPath.lineTo(w, 0f)
            tabPath.cubicTo(w - 8f * density, 0f, w - 10f * density, h - bPad, w - 10f * density - r, h - bPad)
            tabPath.lineTo(10f * density + r, h - bPad)
            tabPath.cubicTo(10f * density, h - bPad, 8f * density, 0f, 0f, 0f)
            tabPath.close()

            canvas.drawPath(tabPath, fillPaint)
            canvas.drawPath(tabPath, borderPaint)

            val cx = w / 2f
            val cy = h * 0.48f
            val dotR = 2.6f * density
            canvas.drawCircle(cx, cy, dotR, iconPaint)

            val arrowDist = 6.2f * density
            val arrowLen = 2.2f * density
            iconPath.reset()
            // Left chevron <
            iconPath.moveTo(cx - arrowDist + arrowLen, cy - arrowLen)
            iconPath.lineTo(cx - arrowDist, cy)
            iconPath.lineTo(cx - arrowDist + arrowLen, cy + arrowLen)
            // Right chevron >
            iconPath.moveTo(cx + arrowDist - arrowLen, cy - arrowLen)
            iconPath.lineTo(cx + arrowDist, cy)
            iconPath.lineTo(cx + arrowDist - arrowLen, cy + arrowLen)
            // Up chevron ^
            iconPath.moveTo(cx - arrowLen, cy - arrowDist + arrowLen)
            iconPath.lineTo(cx, cy - arrowDist)
            iconPath.lineTo(cx + arrowLen, cy - arrowDist + arrowLen)
            // Down chevron v
            iconPath.moveTo(cx - arrowLen, cy + arrowDist - arrowLen)
            iconPath.lineTo(cx, cy + arrowDist)
            iconPath.lineTo(cx + arrowLen, cy + arrowDist - arrowLen)
            canvas.drawPath(iconPath, iconPaint)
        }
    }
}
