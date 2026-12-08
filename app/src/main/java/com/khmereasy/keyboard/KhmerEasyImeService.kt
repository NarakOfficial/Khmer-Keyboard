package com.khmereasy.keyboard

import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray

class KhmerEasyImeService : InputMethodService(), FlickKeyboardView.OnKeyboardActionListener {

    private var keyboardView: FlickKeyboardView? = null
    private val customWords = linkedSetOf<String>()
    private val wordFreq = mutableMapOf<String, Int>()
    private var clipboardManager: ClipboardManager? = null
    private var clipListenerRegistered = false
    private val idleHandler = Handler(Looper.getMainLooper())
    private val lightSleepRunnable = Runnable {
        keyboardView?.enterIdleSleep()
    }
    private val deepSleepRunnable = Runnable {
        KhmerFlickLayout.releaseFullEnglishDictionary()
    }
    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        syncSystemClipboard()
    }

    private fun cancelIdleSleep() {
        idleHandler.removeCallbacks(lightSleepRunnable)
        idleHandler.removeCallbacks(deepSleepRunnable)
    }

    private fun scheduleIdleSleep() {
        idleHandler.removeCallbacks(lightSleepRunnable)
        idleHandler.removeCallbacks(deepSleepRunnable)
        idleHandler.postDelayed(lightSleepRunnable, 8_000L)
        idleHandler.postDelayed(deepSleepRunnable, 45_000L)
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

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        customWords.addAll(prefs.getStringSet("custom_words", emptySet()).orEmpty())
        prefs.getStringSet("word_freq_v1", emptySet()).orEmpty().forEach { entry ->
            val idx = entry.lastIndexOf('\t')
            if (idx > 0) {
                val word = entry.substring(0, idx)
                val count = entry.substring(idx + 1).toIntOrNull()
                if (word.isNotEmpty() && count != null && count > 0) {
                    wordFreq[word] = count
                }
            }
        }
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }

    override fun onDestroy() {
        cancelIdleSleep()
        setClipboardListening(false)
        keyboardView?.enterIdleSleep()
        keyboardView = null
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            keyboardView?.enterIdleSleep()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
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
        val savedScale = prefs.getFloat("keyboard_scale", 1.0f)
        val cornerDp = prefs.getFloat("key_corner_dp", 11f)
        val textScale = prefs.getFloat("key_text_scale", 1.0f)
        val zeroSpace = prefs.getBoolean("enable_zero_space", false)
        val soundOn = prefs.getBoolean("enable_sound", true)
        val soundProfile = KeyboardSoundProfile.fromId(prefs.getString("keyboard_sound_profile", null))
        val soundVolume = prefs.getFloat("sound_volume", 0.75f)
        val vibrationOn = prefs.getBoolean("enable_vibration", true)
        val vibrationStrength = prefs.getFloat("vibration_strength", 0.55f)
        val enAutoSpell = prefs.getBoolean("enable_en_auto_spell", true)
        val showNumbers = prefs.getBoolean("show_number_row", true)
        val view = FlickKeyboardView(this)
        view.setTheme(savedTheme)
        view.reloadCustomBackgroundIfNeeded()
        view.setKeyboardScale(savedScale)
        view.setKeyCornerRadiusDp(cornerDp)
        view.setKeyTextScale(textScale)
        view.setZeroSpaceEnabled(zeroSpace)
        view.setSoundEnabled(soundOn)
        view.setSoundProfile(soundProfile)
        view.setSoundVolume(soundVolume)
        view.setVibrationEnabled(vibrationOn)
        view.setVibrationStrength(vibrationStrength)
        view.setEnglishAutoSpellEnabled(enAutoSpell)
        view.setNumberRowVisible(showNumbers)
        view.listener = this
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or
                    WindowInsetsCompat.Type.captionBar() or
                    WindowInsetsCompat.Type.displayCutout()
            )
            if (v.paddingLeft != insets.left || v.paddingRight != insets.right || v.paddingBottom != insets.bottom) {
                v.setPadding(insets.left, 0, insets.right, insets.bottom)
                v.requestLayout()
            }
            windowInsets
        }
        ViewCompat.requestApplyInsets(view)
        updateNavigationBarAppearance(savedTheme)
        keyboardView = view
        return view
    }

    private fun updateNavigationBarAppearance(theme: KeyboardTheme) {
        window?.window?.let { win ->
            WindowCompat.setDecorFitsSystemWindows(win, true)
            WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightNavigationBars =
                (theme != KeyboardTheme.ONEUI_DARK && theme != KeyboardTheme.DEEP_DARK && theme != KeyboardTheme.CUSTOM)
            val bgColor = when (theme) {
                KeyboardTheme.CUSTOM -> Color.parseColor("#0B1020")
                KeyboardTheme.DEEP_DARK -> Color.parseColor("#000000")
                KeyboardTheme.ONEUI_DARK -> Color.parseColor("#17191E")
                else -> Color.parseColor("#E4ECF7")
            }
            win.setBackgroundDrawable(ColorDrawable(bgColor))
        }
    }

    override fun onThemeChanged(theme: KeyboardTheme) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("keyboard_theme", theme.id).apply()
        updateNavigationBarAppearance(theme)
    }

    override fun getSavedWords(): List<String> = customWords.toList()

    override fun onDeleteSavedWord(word: String) {
        customWords.remove(word)
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("custom_words", customWords.toSet()).apply()
        refreshSuggestions()
    }

    override fun onClearSavedWords() {
        customWords.clear()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("custom_words", emptySet()).apply()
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

    override fun onEnglishAutoSpellChanged(enabled: Boolean) {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("enable_en_auto_spell", enabled).apply()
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
        val soundOn = prefs.getBoolean("enable_sound", true)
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
        if (soundOn) {
            keyboardView?.prepareAudioIfNeeded()
        }
        keyboardView?.setVibrationEnabled(prefs.getBoolean("enable_vibration", true))
        keyboardView?.setVibrationStrength(prefs.getFloat("vibration_strength", 0.55f))
        keyboardView?.setEnglishAutoSpellEnabled(prefs.getBoolean("enable_en_auto_spell", true))
        keyboardView?.setNumberRowVisible(prefs.getBoolean("show_number_row", true))
        if (!restarting) {
            keyboardView?.resetToMainLayer()
        }
        if (keyboardView?.isEnglishActive() == true) {
            KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(applicationContext)
        }
        keyboardView?.let { ViewCompat.requestApplyInsets(it) }
        updateNavigationBarAppearance(savedTheme)
        setClipboardListening(true)
        syncSystemClipboard()
        keyboardView?.updateSuggestions(emptyList())
    }

    override fun onWindowShown() {
        super.onWindowShown()
        cancelIdleSleep()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val savedTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        keyboardView?.setTheme(savedTheme)
        keyboardView?.reloadCustomBackgroundIfNeeded()
        keyboardView?.resumeCustomBgAnimation()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        keyboardView?.pauseCustomBgAnimation()
        keyboardView?.resetToMainLayer()
        setClipboardListening(false)
        scheduleIdleSleep()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        keyboardView?.pauseCustomBgAnimation()
        keyboardView?.resetToMainLayer()
        setClipboardListening(false)
        scheduleIdleSleep()
    }

    private fun recordWordUsage(rawWord: String, weight: Int = 1) {
        val clean = rawWord.trim { it.isWhitespace() || it == '\u200B' || it in setOf('?', '!', '.', ',', '។', '៖') }
        if (clean.isEmpty() || clean.length > 22) return
        wordFreq[clean] = (wordFreq[clean] ?: 0) + weight
        val encoded = wordFreq.entries
            .sortedByDescending { it.value }
            .take(300)
            .map { "${it.key}\t${it.value}" }
            .toSet()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("word_freq_v1", encoded).apply()
    }

    private fun tryAutoSpellEnglishBeforeCursor() {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enable_en_auto_spell", true)) return
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        val lastChar = before.last()
        if (!(lastChar in 'a'..'z' || lastChar in 'A'..'Z' || lastChar == '\'')) return
        val match = Regex("([A-Za-z']+)$").find(before) ?: return
        val word = match.groupValues[1]
        if (word.length < 2) return
        KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(applicationContext)
        val corrected = KhmerFlickLayout.autoCorrectEnglishWord(word, customWords, wordFreq)
        if (corrected != null && corrected != word) {
            ic.deleteSurroundingText(word.length, 0)
            ic.commitText(corrected, 1)
            recordWordUsage(corrected, 1)
        }
    }

    private fun recordCurrentWordBeforeCursor() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
        val cleaned = before.trimEnd { it.isWhitespace() || it == '\u200B' }
        val lastWord = cleaned.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        if (lastWord.isNotEmpty()) {
            recordWordUsage(lastWord, 1)
        }
    }

    override fun onCommitText(text: String) {
        val ic = currentInputConnection ?: return
        if (text == " " || text == "\u200B" || text == "\n" || text in setOf("។", ".", ",", "?", "!")) {
            if (text == " " || text in setOf(".", ",", "?", "!")) {
                tryAutoSpellEnglishBeforeCursor()
            }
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
        tryAutoSpellEnglishBeforeCursor()
        recordCurrentWordBeforeCursor()
        keyboardView?.updateSuggestions(emptyList())
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        if (info != null && (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
            val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
            if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action)
                return
            }
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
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
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        val fragment = before.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        if (fragment.isNotEmpty()) {
            ic.deleteSurroundingText(fragment.length, 0)
        }
        recordWordUsage(word, 2)
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val zeroSpace = prefs.getBoolean("enable_zero_space", false)
        val isLatin = word.any { it in 'a'..'z' || it in 'A'..'Z' }
        val suffix = if (!isLatin && zeroSpace) "\u200B" else " "
        ic.commitText("$word$suffix", 1)
        refreshSuggestions()
    }

    override fun onSaveLastWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
        val cleaned = before.trimEnd { it.isWhitespace() || it == '\u200B' }
        val lastWord = cleaned.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        if (lastWord.isNotEmpty()) {
            customWords.add(lastWord)
            recordWordUsage(lastWord, 2)
            val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
            prefs.edit().putStringSet("custom_words", customWords.toSet()).apply()
            refreshSuggestions()
        }
    }

    private fun refreshSuggestions() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        val fragment = before.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        if (fragment.isEmpty()) {
            keyboardView?.updateSuggestions(emptyList())
            return
        }
        val isLatin = fragment.any { it in 'a'..'z' || it in 'A'..'Z' }
        if (isLatin) {
            KhmerFlickLayout.ensureFullEnglishDictionaryLoaded(applicationContext)
        }
        val mode = if (isLatin) KeyboardMode.ENGLISH else KeyboardMode.KHMER
        keyboardView?.updateSuggestions(KhmerFlickLayout.suggestWords(fragment, mode, customWords, wordFreq))
    }
}
