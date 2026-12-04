package com.khmereasy.keyboard

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class KhmerEasyImeService : InputMethodService(), FlickKeyboardView.OnKeyboardActionListener {

    private var keyboardView: FlickKeyboardView? = null
    private val customWords = linkedSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        customWords.addAll(prefs.getStringSet("custom_words", emptySet()).orEmpty())
    }

    override fun onCreateInputView(): View {
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val savedTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        val savedScale = prefs.getFloat("keyboard_scale", 1.0f)
        val zeroSpace = prefs.getBoolean("enable_zero_space", true)
        val view = FlickKeyboardView(this)
        view.setTheme(savedTheme)
        view.setKeyboardScale(savedScale)
        view.setZeroSpaceEnabled(zeroSpace)
        view.listener = this
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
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
            WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightNavigationBars =
                (theme != KeyboardTheme.ONEUI_DARK)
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

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val savedTheme = KeyboardTheme.fromId(prefs.getString("keyboard_theme", null))
        keyboardView?.setZeroSpaceEnabled(prefs.getBoolean("enable_zero_space", true))
        keyboardView?.let { ViewCompat.requestApplyInsets(it) }
        updateNavigationBarAppearance(savedTheme)
        refreshSuggestions()
    }

    override fun onCommitText(text: String) {
        val ic = currentInputConnection ?: return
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

    override fun onApplySuggestion(word: String) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        val fragment = before.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        if (fragment.isNotEmpty()) {
            ic.deleteSurroundingText(fragment.length, 0)
        }
        val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
        val zeroSpace = prefs.getBoolean("enable_zero_space", true)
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
            val prefs = getSharedPreferences("khmer_easy_prefs", Context.MODE_PRIVATE)
            prefs.edit().putStringSet("custom_words", customWords.toSet()).apply()
            refreshSuggestions()
        }
    }

    private fun refreshSuggestions() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        val fragment = before.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        val isLatin = fragment.any { it in 'a'..'z' || it in 'A'..'Z' }
        val mode = if (isLatin) KeyboardMode.ENGLISH else KeyboardMode.KHMER
        keyboardView?.updateSuggestions(KhmerFlickLayout.suggestWords(fragment, mode, customWords))
    }
}
