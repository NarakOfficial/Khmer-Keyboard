package com.khmereasy.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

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
        fun onSoundEnabledChanged(enabled: Boolean)
        fun onVibrationEnabledChanged(enabled: Boolean)
    }

    var listener: OnKeyboardActionListener? = null

    private var mode: KeyboardMode = KeyboardMode.KHMER
    private var previousLang: KeyboardMode = KeyboardMode.KHMER
    private var currentTheme: KeyboardTheme = KeyboardTheme.ONEUI_LIGHT
    private var keyHeightScale: Float = 1.0f
    private var showNumberRow: Boolean = true
    private var zeroSpaceEnabled: Boolean = false
    private var soundEnabled: Boolean = true
    private var vibrationEnabled: Boolean = true
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private var activeEmojiCatIndex: Int = 0
    private var emojiPageOffset: Int = 0
    private var suggestions: List<String> = emptyList()
    private val clipboardHistory = mutableListOf<String>()

    private val density = resources.displayMetrics.density
    private val flickThresholdPx = 22f * density
    private val swipeDeleteStartPx = 34f * density
    private val swipeLangThresholdPx = 26f * density
    private val suggestionBarHeightPx = 40f * density
    private val keyGapPx = 4.5f * density
    private val cornerRadiusPx = 11f * density

    private enum class DragState { TAP, FLICK_DOWN, FLICK_UP, SWIPE_DELETE, SWIPE_RIGHT, SWIPE_LANG }

    private data class KeyRect(val key: DualFlickKey, val rect: RectF)
    private val keyRects = mutableListOf<KeyRect>()
    private val suggestionRects = mutableListOf<Pair<String, RectF>>()
    private val settingsBtnRect = RectF()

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
        textSize = 17f * density
        textAlign = Paint.Align.CENTER
    }
    private val suggestionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 13.5f * density
        textAlign = Paint.Align.CENTER
    }

    fun setTheme(theme: KeyboardTheme) {
        currentTheme = theme
        when (theme) {
            KeyboardTheme.ONEUI_LIGHT -> {
                bgPaint.color = Color.WHITE
                keyPaint.color = Color.WHITE
                keyBorderPaint.color = Color.parseColor("#E2E8F0")
                keyShadowPaint.color = Color.parseColor("#E2E8F0")
                keyPressedPaint.color = Color.parseColor("#F1F5F9")
                actionKeyPaint.color = Color.parseColor("#F3F4F6")
                enterKeyPaint.color = Color.parseColor("#1A73E8")
                toolbarPaint.color = Color.WHITE
                topCharPaint.color = Color.BLACK
                bottomCharPaint.color = Color.parseColor("#334155")
                suggestionPaint.color = Color.BLACK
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
            }
            KeyboardTheme.ONEUI_BLUE -> {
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

    fun setZeroSpaceEnabled(enabled: Boolean) {
        zeroSpaceEnabled = enabled
        invalidate()
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
    }

    fun setVibrationEnabled(enabled: Boolean) {
        vibrationEnabled = enabled
        isHapticFeedbackEnabled = enabled
    }

    private fun triggerKeyFeedback(role: KeyRole? = null) {
        if (vibrationEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (soundEnabled) {
            val fx = when (role) {
                KeyRole.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KeyRole.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                KeyRole.SPACE_CENTER -> AudioManager.FX_KEYPRESS_SPACEBAR
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            audioManager?.playSoundEffect(fx)
        }
    }

    fun updateSuggestions(words: List<String>) {
        suggestions = words
        buildLayoutRects()
        invalidate()
    }

    private fun buildRows(): List<List<DualFlickKey>> {
        val rows = mutableListOf<List<DualFlickKey>>()
        if (mode == KeyboardMode.EMOJI) {
            val cats = KhmerFlickLayout.samsungEmojiCategories
            rows.add(cats.mapIndexed { idx, c -> DualFlickKey("ecat_$idx", c.icon, idx.toString(), role = KeyRole.EMOJI_CAT_TAB) })
            val emojis = cats.getOrElse(activeEmojiCatIndex) { cats.first() }.emojis
            val chunked = emojis.drop(emojiPageOffset * 21).take(21).chunked(7)
            chunked.forEachIndexed { rIdx, list ->
                rows.add(list.mapIndexed { cIdx, em -> DualFlickKey("em_${rIdx}_$cIdx", em, role = KeyRole.EMOJI_ITEM) })
            }
            while (rows.size < 4) {
                rows.add(emptyList())
            }
            rows.add(KhmerFlickLayout.bottomRow(mode))
            return rows
        }
        if (showNumberRow) {
            rows.add(if (mode == KeyboardMode.ENGLISH) KhmerFlickLayout.englishNumberRow else KhmerFlickLayout.khmerNumberRow)
        }
        val main = when (mode) {
            KeyboardMode.KHMER -> KhmerFlickLayout.khmerMainRows
            KeyboardMode.ENGLISH -> KhmerFlickLayout.englishMainRows
            KeyboardMode.SYMBOLS -> KhmerFlickLayout.symbolRows
            KeyboardMode.EMOJI -> emptyList()
        }
        rows.addAll(main)
        rows.add(KhmerFlickLayout.bottomRow(mode))
        return rows
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val rowCount = if (showNumberRow) 5 else 4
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

    private fun buildLayoutRects() {
        keyRects.clear()
        suggestionRects.clear()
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

        val rows = buildRows()
        val kbTop = topInset + suggestionBarHeightPx + 5f * density
        val kbHeight = (height - bottomInset - kbTop - 8f * density).coerceAtLeast(1f)
        val rowH = kbHeight / rows.size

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

        for (kr in keyRects) {
            val isPressed = activeKey?.key?.id == kr.key.id
            val shadowRect = RectF(kr.rect.left, kr.rect.top + 1.5f * density, kr.rect.right, kr.rect.bottom + 1.5f * density)
            canvas.drawRoundRect(shadowRect, cornerRadiusPx, cornerRadiusPx, keyShadowPaint)

            val isActiveEmojiCat = kr.key.role == KeyRole.EMOJI_CAT_TAB && kr.key.bottom?.toIntOrNull() == activeEmojiCatIndex
            val fillPaint = when {
                kr.key.role == KeyRole.ENTER -> enterKeyPaint
                isPressed || isActiveEmojiCat -> keyPressedPaint
                kr.key.role == KeyRole.CHARACTER || kr.key.role == KeyRole.EMOJI_ITEM ||
                    kr.key.role == KeyRole.SPACE_CENTER ||
                    kr.key.role == KeyRole.SPACE_LEFT_PUNCT || kr.key.role == KeyRole.SPACE_RIGHT_PUNCT -> keyPaint
                else -> actionKeyPaint
            }
            canvas.drawRoundRect(kr.rect, cornerRadiusPx, cornerRadiusPx, fillPaint)
            if (currentTheme == KeyboardTheme.ONEUI_LIGHT && kr.key.role != KeyRole.ENTER) {
                canvas.drawRoundRect(kr.rect, cornerRadiusPx, cornerRadiusPx, keyBorderPaint)
            }

            if (kr.key.role == KeyRole.ENTER) {
                val y = kr.rect.centerY() - (enterTextPaint.descent() + enterTextPaint.ascent()) / 2f
                canvas.drawText(kr.key.top, kr.rect.centerX(), y, enterTextPaint)
            } else if (kr.key.bottom != null && kr.key.role == KeyRole.CHARACTER) {
                canvas.drawText(kr.key.top, kr.rect.centerX(), kr.rect.top + 19f * density, topCharPaint)
                canvas.drawText(kr.key.bottom, kr.rect.centerX(), kr.rect.bottom - 6.5f * density, bottomCharPaint)
            } else if (kr.key.role == KeyRole.SPACE_CENTER) {
                val spaceLabel = if (mode == KeyboardMode.ENGLISH || (mode == KeyboardMode.SYMBOLS && previousLang == KeyboardMode.ENGLISH)) "Space" else "ដកឃ្លា"
                val y = kr.rect.centerY() - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                canvas.drawText(spaceLabel, kr.rect.centerX(), y, topCharPaint)
            } else {
                val y = kr.rect.centerY() - (topCharPaint.descent() + topCharPaint.ascent()) / 2f
                canvas.drawText(kr.key.top, kr.rect.centerX(), y, topCharPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount == 2) {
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
                        requestLayout()
                        buildLayoutRects()
                        invalidate()
                    } else if (dy > 36f * density && showNumberRow) {
                        showNumberRow = false
                        twoFingerStartY = null
                        requestLayout()
                        buildLayoutRects()
                        invalidate()
                    }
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

                val hit = keyRects.firstOrNull { it.rect.contains(x, y) } ?: return false
                activeKey = hit
                dragState = DragState.TAP
                downX = x
                downY = y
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
                                if (mode != KeyboardMode.ENGLISH && zeroSpaceEnabled) "ZWSP" else "Space",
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
                                mode = if (mode == KeyboardMode.ENGLISH) KeyboardMode.KHMER else KeyboardMode.ENGLISH
                                previousLang = mode
                                buildLayoutRects()
                            }
                            DragState.FLICK_UP -> {
                                val out = if (mode != KeyboardMode.ENGLISH && zeroSpaceEnabled) "\u200B" else " "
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
                            previousLang = if (mode == KeyboardMode.ENGLISH) KeyboardMode.ENGLISH else KeyboardMode.KHMER
                            KeyboardMode.SYMBOLS
                        }
                        buildLayoutRects()
                    }
                    KeyRole.LANGUAGE_TOGGLE -> {
                        mode = if (mode == KeyboardMode.ENGLISH) KeyboardMode.KHMER else KeyboardMode.ENGLISH
                        previousLang = mode
                        buildLayoutRects()
                    }
                    KeyRole.EMOJI_TOGGLE -> {
                        mode = if (mode == KeyboardMode.EMOJI) previousLang else {
                            if (mode == KeyboardMode.KHMER || mode == KeyboardMode.ENGLISH) previousLang = mode
                            KeyboardMode.EMOJI
                        }
                        buildLayoutRects()
                    }
                    KeyRole.EMOJI_CAT_TAB -> {
                        val nextIdx = current.key.bottom?.toIntOrNull() ?: 0
                        if (activeEmojiCatIndex == nextIdx) {
                            val total = KhmerFlickLayout.samsungEmojiCategories[nextIdx].emojis.size
                            emojiPageOffset = if ((emojiPageOffset + 1) * 21 < total) emojiPageOffset + 1 else 0
                        } else {
                            activeEmojiCatIndex = nextIdx
                            emojiPageOffset = 0
                        }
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
                activeKey = null
                dragState = DragState.TAP
                longPressHandled = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun showPreview(kr: KeyRect, label: String, isAccent: Boolean) {
        if (label.isEmpty()) return
        if (previewPopup == null) {
            val tv = TextView(context).apply {
                gravity = Gravity.CENTER
                textSize = 20f
                elevation = 8f * density
            }
            previewTextView = tv
            previewPopup = PopupWindow(tv, (76 * density).toInt(), (48 * density).toInt(), false).apply {
                isTouchable = false
            }
        }
        previewTextView?.apply {
            text = label
            setBackgroundColor(if (isAccent) Color.parseColor("#1A73E8") else Color.WHITE)
            setTextColor(if (isAccent) Color.WHITE else Color.parseColor("#0F172A"))
        }
        val loc = IntArray(2)
        getLocationInWindow(loc)
        val w = (76 * density).toInt()
        val h = (48 * density).toInt()
        val x = (loc[0] + kr.rect.centerX() - w / 2f).toInt().coerceIn(8, width - w - 8)
        val y = (loc[1] + kr.rect.top - h - 6f * density).toInt()
        if (previewPopup?.isShowing == true) {
            previewPopup?.update(x, y, w, h)
        } else {
            previewPopup?.showAtLocation(this, Gravity.NO_GRAVITY, x, y)
        }
    }

    private fun dismissPreview() {
        previewPopup?.dismiss()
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
        val popupH = (138 * density).toInt()
        val popup = PopupWindow(container, popupW, popupH, false).apply {
            isTouchable = true
            isOutsideTouchable = true
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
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

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (10 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.parseColor("#1E2128") else Color.WHITE)
                cornerRadius = 14f * density
                setStroke((1 * density).toInt(), Color.parseColor("#CBD5E1"))
            }
            elevation = 12f * density
        }

        var activeTab = 0
        val tabBar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val quickToggleBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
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

        val tabTitles = listOf("Clipboard", "ពាក្យរក្សាទុក", "ទំហំ")
        val tabViews = mutableListOf<TextView>()

        fun buildQuickToggle(label: String, isOn: Boolean, marginEndPx: Int, onClickToggle: () -> Unit): LinearLayout {
            val pillRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = marginEndPx
                }
                setPadding((8 * density).toInt(), (6 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
                background = GradientDrawable().apply {
                    setColor(if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.parseColor("#2C303A") else Color.parseColor("#F1F5F9"))
                    cornerRadius = 8f * density
                }
                setOnClickListener { onClickToggle() }
            }
            pillRow.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = label
                textSize = 11.5f
                setTextColor(if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.WHITE else Color.BLACK)
            })
            pillRow.addView(TextView(context).apply {
                text = if (isOn) "បើក" else "បិទ"
                textSize = 10.5f
                setTextColor(Color.WHITE)
                setPadding((7 * density).toInt(), (2 * density).toInt(), (7 * density).toInt(), (2 * density).toInt())
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(if (isOn) "#1A73E8" else "#94A3B8"))
                    cornerRadius = 9f * density
                }
            })
            return pillRow
        }

        fun renderQuickToggles() {
            quickToggleBar.removeAllViews()
            quickToggleBar.addView(buildQuickToggle("សំឡេងចុច", soundEnabled, (4 * density).toInt()) {
                val next = !soundEnabled
                setSoundEnabled(next)
                listener?.onSoundEnabledChanged(next)
                renderQuickToggles()
            })
            quickToggleBar.addView(buildQuickToggle("រំញ័រពេលចុច", vibrationEnabled, 0) {
                val next = !vibrationEnabled
                setVibrationEnabled(next)
                listener?.onVibrationEnabledChanged(next)
                renderQuickToggles()
            })
        }

        fun renderBody() {
            bodyList.removeAllViews()
            tabViews.forEachIndexed { idx, tv ->
                val selected = idx == activeTab
                tv.setTextColor(
                    if (selected) Color.WHITE
                    else if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.WHITE
                    else Color.BLACK
                )
                tv.background = GradientDrawable().apply {
                    setColor(
                        if (selected) Color.parseColor("#1A73E8")
                        else if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.parseColor("#2C303A")
                        else Color.parseColor("#F1F5F9")
                    )
                    cornerRadius = 8f * density
                }
            }

            when (activeTab) {
                0 -> {
                    if (clipboardHistory.isEmpty()) {
                        bodyList.addView(TextView(context).apply {
                            text = "មិនទាន់មានអត្ថបទក្នុង Clipboard ទេ"
                            textSize = 13f
                            setPadding((8 * density).toInt(), (16 * density).toInt(), (8 * density).toInt(), (8 * density).toInt())
                            setTextColor(Color.parseColor("#64748B"))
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
                                setTextColor(if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.WHITE else Color.BLACK)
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
                                    renderBody()
                                }
                            })
                            bodyList.addView(row)
                        }
                    }
                }
                1 -> {
                    val saved = listener?.getSavedWords().orEmpty()
                    if (saved.isEmpty()) {
                        bodyList.addView(TextView(context).apply {
                            text = "មិនទាន់មានពាក្យរក្សាទុកទេ"
                            textSize = 12.5f
                            setPadding((8 * density).toInt(), (14 * density).toInt(), (8 * density).toInt(), (8 * density).toInt())
                            setTextColor(Color.parseColor("#64748B"))
                        })
                    } else {
                        bodyList.addView(TextView(context).apply {
                            text = "លុបពាក្យរក្សាទុកទាំងអស់"
                            textSize = 12.5f
                            setTextColor(Color.parseColor("#DC2626"))
                            setPadding((8 * density).toInt(), (6 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
                            setOnClickListener {
                                listener?.onClearSavedWords()
                                renderBody()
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
                                setTextColor(if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.WHITE else Color.BLACK)
                            })
                            row.addView(TextView(context).apply {
                                text = "លុប"
                                textSize = 12.5f
                                setTextColor(Color.parseColor("#DC2626"))
                                setPadding((10 * density).toInt(), 0, 0, 0)
                                setOnClickListener {
                                    listener?.onDeleteSavedWord(w)
                                    renderBody()
                                }
                            })
                            bodyList.addView(row)
                        }
                    }
                }
                2 -> {
                    val sizes = listOf("តូច (Compact)" to 0.85f, "ធម្មតា (Normal)" to 1.0f, "ធំ (Tall)" to 1.18f)
                    sizes.forEach { (label, scale) ->
                        val active = abs(keyHeightScale - scale) < 0.04f
                        bodyList.addView(TextView(context).apply {
                            text = if (active) "✓ $label" else label
                            textSize = 14f
                            setPadding((10 * density).toInt(), (10 * density).toInt(), (10 * density).toInt(), (10 * density).toInt())
                            setTextColor(
                                if (active) Color.parseColor("#1A73E8")
                                else if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.WHITE
                                else Color.BLACK
                            )
                            setOnClickListener {
                                setKeyboardScale(scale)
                                listener?.onKeyboardScaleChanged(scale)
                                renderBody()
                            }
                        })
                    }
                }
            }
        }

        tabTitles.forEachIndexed { idx, title ->
            val tabBtn = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (4 * density).toInt()
                }
                text = title
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding((6 * density).toInt(), (7 * density).toInt(), (6 * density).toInt(), (7 * density).toInt())
                setOnClickListener {
                    activeTab = idx
                    renderBody()
                }
            }
            tabViews.add(tabBtn)
            tabBar.addView(tabBtn)
        }
        tabBar.addView(TextView(context).apply {
            text = "✕"
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding((10 * density).toInt(), (6 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
            setTextColor(if (currentTheme == KeyboardTheme.ONEUI_DARK) Color.WHITE else Color.BLACK)
            setOnClickListener { settingsPopup?.dismiss() }
        })

        root.addView(tabBar)
        root.addView(quickToggleBar)
        root.addView(bodyContainer)
        renderQuickToggles()
        renderBody()

        val popupW = (width - 16f * density).toInt().coerceAtLeast(240)
        val popupH = (242 * density).toInt()
        val popup = PopupWindow(root, popupW, popupH, false).apply {
            isTouchable = true
            isOutsideTouchable = true
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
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
