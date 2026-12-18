package com.khmereasy.keyboard

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

enum class KeyboardMode {
    KHMER, ENGLISH, SYMBOLS, EMOJI
}

enum class KeyboardTheme(
    val id: String,
    val labelKm: String,
    val labelEn: String,
    val swatchHex: String,
    val borderHex: String
) {
    ONEUI_WHITE("oneui-blue", "ពណ៌ស", "White", "#FFFFFF", "#CBD5E1"),
    ONEUI_DARK("oneui-dark", "ពណ៌ខ្មៅ", "Dark", "#111827", "#475569"),
    DEEP_DARK("deep-dark", "ខ្មៅដិត", "Deep Dark", "#000000", "#334155"),
    CUSTOM("custom", "ផ្ទាល់ខ្លួន (រូបភាព)", "Custom Photo", "#6366F1", "#A5B4FC");

    fun label(isEn: Boolean): String = if (isEn) labelEn else labelKm

    fun defaultTextColors(): Pair<Int, Int> = when (this) {
        ONEUI_WHITE -> Color.parseColor("#0F172A") to Color.parseColor("#3B82F6")
        ONEUI_DARK -> Color.WHITE to Color.parseColor("#CBD5E1")
        DEEP_DARK -> Color.parseColor("#F1F5F9") to Color.parseColor("#94A3B8")
        CUSTOM -> Color.WHITE to Color.argb(200, 255, 255, 255)
    }

    companion object {
        fun fromId(id: String?): KeyboardTheme = when (id) {
            "oneui-dark" -> ONEUI_DARK
            "deep-dark" -> DEEP_DARK
            "custom" -> CUSTOM
            else -> ONEUI_WHITE
        }
    }
}

object ThemeColorPrefs {
    fun topEnabledKey(theme: KeyboardTheme): String = "custom_top_text_enabled_${theme.id}"
    fun topColorKey(theme: KeyboardTheme): String = "custom_top_text_color_${theme.id}"
    fun bottomEnabledKey(theme: KeyboardTheme): String = "custom_bottom_text_enabled_${theme.id}"
    fun bottomColorKey(theme: KeyboardTheme): String = "custom_bottom_text_color_${theme.id}"

    fun readTopColor(prefs: SharedPreferences, theme: KeyboardTheme): Pair<Boolean, Int> {
        val def = theme.defaultTextColors().first
        val keyEn = topEnabledKey(theme)
        val keyCol = topColorKey(theme)
        if (prefs.contains(keyEn)) {
            val enabled = prefs.getBoolean(keyEn, false)
            val color = prefs.getInt(keyCol, def)
            return enabled to color
        }
        if (theme == KeyboardTheme.CUSTOM && prefs.getBoolean("custom_top_text_enabled", false)) {
            return true to prefs.getInt("custom_top_text_color", def)
        }
        return false to def
    }

    fun readBottomColor(prefs: SharedPreferences, theme: KeyboardTheme): Pair<Boolean, Int> {
        val def = theme.defaultTextColors().second
        val keyEn = bottomEnabledKey(theme)
        val keyCol = bottomColorKey(theme)
        if (prefs.contains(keyEn)) {
            val enabled = prefs.getBoolean(keyEn, false)
            val color = prefs.getInt(keyCol, def)
            return enabled to color
        }
        if (theme == KeyboardTheme.CUSTOM && prefs.getBoolean("custom_bottom_text_enabled", false)) {
            return true to prefs.getInt("custom_bottom_text_color", def)
        }
        return false to def
    }

    fun saveColors(
        prefs: SharedPreferences,
        theme: KeyboardTheme,
        topEnabled: Boolean,
        topColor: Int,
        bottomEnabled: Boolean,
        bottomColor: Int
    ) {
        prefs.edit()
            .putBoolean(topEnabledKey(theme), topEnabled)
            .putInt(topColorKey(theme), topColor)
            .putBoolean(bottomEnabledKey(theme), bottomEnabled)
            .putInt(bottomColorKey(theme), bottomColor)
            .apply()
    }

    fun isEnglishAppLang(prefs: SharedPreferences): Boolean =
        prefs.getString("app_language", "km") == "en"
}

enum class KeyboardSoundProfile(
    val id: String,
    val isIphone: Boolean,
    val labelKm: String,
    val descKm: String,
    val labelEn: String,
    val descEn: String
) {
    // 5 Samsung Galaxy Keyboard sounds modeled on Samsung_Keyboard_sound.mp3
    SAMSUNG_ORIGINAL(
        "samsung_original",
        false,
        "Samsung Original",
        "គំរូសំឡេង Samsung ដើម (MP3)",
        "Samsung Original",
        "Authentic Samsung reference click"
    ),
    SAMSUNG_DEEP_SOFT(
        "samsung_deep_soft",
        false,
        "Samsung ទន់ជ្រៅ",
        "សំឡេងឈើធ្ងន់ទន់ ស្ងាត់ល្អ",
        "Samsung Soft Deep",
        "Warm deep cushioned knock"
    ),
    SAMSUNG_CRYSTAL(
        "samsung_crystal",
        false,
        "Samsung កញ្ចក់ថ្លា",
        "សំឡេងភ្លឺស្រួយ ខ្ពស់ច្បាស់",
        "Samsung Crystal",
        "Bright high crystalline tap"
    ),
    SAMSUNG_MECHANICAL(
        "samsung_mechanical",
        false,
        "Samsung មេកានិច",
        "សំឡេងណែនដៃ បែបមេកានិច",
        "Samsung Tactile Pop",
        "Punchy switch snap + thock"
    ),
    SAMSUNG_WATERDROP(
        "samsung_waterdrop",
        false,
        "Samsung តំណក់ទឹក",
        "សំឡេងតំណក់ទឹក Nature UX",
        "Samsung Water Drop",
        "Classic rising droplet pop"
    ),
    // 5 iPhone Keyboard sounds modeled on iphone_Keyboard_sound.mp3
    IPHONE_ORIGINAL(
        "iphone_original",
        true,
        "iPhone Original Tock",
        "គំរូសំឡេង iPhone ដើម (MP3)",
        "iPhone Original Tock",
        "Authentic iPhone Tock reference"
    ),
    IPHONE_DEEP_THOCK(
        "iphone_deep_thock",
        true,
        "iPhone ធ្ងន់ណែន",
        "សំឡេង Tock ធ្ងន់ ប្រអប់ឈើ",
        "iPhone Heavy Thock",
        "Deep heavy unibody thock"
    ),
    IPHONE_CRISP_AIR(
        "iphone_crisp_air",
        true,
        "iPhone ស្រួយរហ័ស",
        "សំឡេងខ្លីស្រួយ ច្បាស់រហ័ស",
        "iPhone Ultra Crisp",
        "Razor-tight sharp micro tick"
    ),
    IPHONE_CREAMY_SOFT(
        "iphone_creamy_soft",
        true,
        "iPhone មូលស្រទន់",
        "សំឡេងមូលទន់ មិនរំខាន",
        "iPhone Creamy Soft",
        "Smooth silicone-damped pop"
    ),
    IPHONE_CLASSIC_RETRO(
        "iphone_classic_retro",
        true,
        "iPhone បុរាណច្បាស់",
        "សំឡេងចុចពីរោះ បែបបុរាណ",
        "iPhone Classic Retro",
        "Crisp dual-pulse classic click"
    );

    fun label(isEn: Boolean): String = if (isEn) labelEn else labelKm
    fun desc(isEn: Boolean): String = if (isEn) descEn else descKm

    companion object {
        fun fromId(id: String?): KeyboardSoundProfile {
            val hit = entries.firstOrNull { it.id == id }
            if (hit != null) return hit
            if (id != null && (id.startsWith("iphone_") || id.startsWith("ipad_") || id.startsWith("ios"))) {
                return IPHONE_ORIGINAL
            }
            return SAMSUNG_ORIGINAL
        }
    }
}

enum class KeyboardStyleMode(val id: String) {
    STANDARD("standard"),
    GESTURE("gesture"),
    FLOATING("floating");

    companion object {
        fun fromId(id: String?, legacyFloating: Boolean = false): KeyboardStyleMode = when (id) {
            "standard" -> STANDARD
            "gesture" -> GESTURE
            "floating" -> FLOATING
            else -> if (legacyFloating) FLOATING else GESTURE
        }
    }
}

enum class KeyRole {
    CHARACTER,
    SHIFT,
    SYM_PAGE_TOGGLE,
    SYMBOLS_TOGGLE,
    EMOJI_TOGGLE,
    SPACE_LEFT_PUNCT,
    SPACE_CENTER,
    SPACE_RIGHT_PUNCT,
    BACKSPACE,
    ENTER,
    EMOJI_ITEM,
    EMOJI_CAT_TAB
}

data class DualFlickKey(
    val id: String,
    val top: String,
    val bottom: String? = null,
    val role: KeyRole = KeyRole.CHARACTER,
    val weight: Float = 1f
)

data class EmojiCategory(
    val id: String,
    val icon: String,
    val emojis: List<String>
)

object KhmerFlickLayout {

    fun formatStandardKeyLabel(ch: String): String {
        if (ch.length == 1) {
            val code = ch[0].code
            if ((code in 0x17B6..0x17D3) || code == 0x17DD) {
                return "\u25CC$ch"
            }
        }
        return ch
    }

    private fun stdKeys(prefix: String, chars: List<String>): List<DualFlickKey> =
        chars.mapIndexed { idx, ch -> DualFlickKey("${prefix}_$idx", ch) }

    private val stdKhmerUnshifted0 = stdKeys("sk_u0", listOf("៍", "័", "៏", "៌", "៎", "់", "៉", "៊", "ឥ", "ឲ"))
    private val stdKhmerUnshifted1 = stdKeys("sk_u1", listOf("ឆ", "ឹ", "េ", "រ", "ត", "យ", "ុ", "ិ", "ោ", "ផ"))
    private val stdKhmerUnshifted2 = stdKeys("sk_u2", listOf("ា", "ស", "ដ", "ថ", "ង", "ហ", "្", "ក", "ល", "ើ"))
    private val stdKhmerUnshifted3 = stdKeys("sk_u3", listOf("ឋ", "ខ", "ច", "វ", "ប", "ន", "ម", "ៗ"))

    private val stdKhmerShifted0 = stdKeys("sk_s0", listOf("ឦ", "ឧ", "ឩ", "ឪ", "ឫ", "ឭ", "ឮ", "ឯ", "ឰ", "ឱ"))
    private val stdKhmerShifted1 = stdKeys("sk_s1", listOf("ឈ", "ឺ", "ែ", "ឬ", "ទ", "ួ", "ូ", "ី", "ៅ", "ភ"))
    private val stdKhmerShifted2 = stdKeys("sk_s2", listOf("ឿ", "ៃ", "ឌ", "ធ", "អ", "ះ", "ញ", "គ", "ឡ", "ៈ"))
    private val stdKhmerShifted3 = stdKeys("sk_s3", listOf("ឍ", "ឃ", "ជ", "ៀ", "ព", "ណ", "ំ", "៕"))

    private val stdEnDigits = stdKeys("se_d", listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"))
    private val stdEnLower1 = stdKeys("se_l1", listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"))
    private val stdEnLower2 = stdKeys("se_l2", listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"))
    private val stdEnLower3 = stdKeys("se_l3", listOf("z", "x", "c", "v", "b", "n", "m"))

    private val stdEnUpper1 = stdKeys("se_u1", listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"))
    private val stdEnUpper2 = stdKeys("se_u2", listOf("A", "S", "D", "F", "G", "H", "J", "K", "L"))
    private val stdEnUpper3 = stdKeys("se_u3", listOf("Z", "X", "C", "V", "B", "N", "M"))

    private val stdSym1_1 = stdKeys("ss1_1", listOf("+", "×", "÷", "=", "/", "_", "<", ">", "[", "]"))
    private val stdSym1_2 = stdKeys("ss1_2", listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")"))
    private val stdSym1_3 = stdKeys("ss1_3", listOf("-", "'", "\"", ":", ";", ",", "?"))

    private val stdSym2_1 = stdKeys("ss2_1", listOf("\u0060", "~", "\\", "|", "{", "}", "€", "£", "¥", "₩"))
    private val stdSym2_2 = stdKeys("ss2_2", listOf("°", "•", "○", "●", "□", "■", "♠", "♡", "◇", "♣"))
    private val stdSym2_3 = stdKeys("ss2_3", listOf("☆", "▪", "¤", "《", "》", "¡", "¿"))

    fun standardKhmerRows(shifted: Boolean): List<List<DualFlickKey>> {
        val r3Core = if (shifted) stdKhmerShifted3 else stdKhmerUnshifted3
        return listOf(
            if (shifted) stdKhmerShifted0 else stdKhmerUnshifted0,
            if (shifted) stdKhmerShifted1 else stdKhmerUnshifted1,
            if (shifted) stdKhmerShifted2 else stdKhmerUnshifted2,
            buildList {
                add(DualFlickKey("std_shift_kh", "⇧", role = KeyRole.SHIFT, weight = 1.15f))
                addAll(r3Core)
                add(DualFlickKey("std_del_kh", "⌫", role = KeyRole.BACKSPACE, weight = 1.15f))
            }
        )
    }

    fun standardEnglishRows(shifted: Boolean): List<List<DualFlickKey>> {
        val r3Core = if (shifted) stdEnUpper3 else stdEnLower3
        return listOf(
            stdEnDigits,
            if (shifted) stdEnUpper1 else stdEnLower1,
            if (shifted) stdEnUpper2 else stdEnLower2,
            buildList {
                add(DualFlickKey("std_shift_en", "⇧", role = KeyRole.SHIFT, weight = 1.45f))
                addAll(r3Core)
                add(DualFlickKey("std_del_en", "⌫", role = KeyRole.BACKSPACE, weight = 1.45f))
            }
        )
    }

    fun standardSymbolRows(page: Int): List<List<DualFlickKey>> {
        val isPage1 = page != 2
        val r3Core = if (isPage1) stdSym1_3 else stdSym2_3
        return listOf(
            stdEnDigits,
            if (isPage1) stdSym1_1 else stdSym2_1,
            if (isPage1) stdSym1_2 else stdSym2_2,
            buildList {
                add(DualFlickKey("std_sym_page", if (isPage1) "1/2" else "2/2", role = KeyRole.SYM_PAGE_TOGGLE, weight = 1.45f))
                addAll(r3Core)
                add(DualFlickKey("std_del_sym", "⌫", role = KeyRole.BACKSPACE, weight = 1.45f))
            }
        )
    }

    fun standardBottomRow(mode: KeyboardMode, previousLang: KeyboardMode = KeyboardMode.KHMER): List<DualFlickKey> {
        val isEn = mode == KeyboardMode.ENGLISH ||
            ((mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) && previousLang == KeyboardMode.ENGLISH)
        return listOf(
            DualFlickKey("std_act_sym", if (mode == KeyboardMode.SYMBOLS) "ABC" else "!#1", role = KeyRole.SYMBOLS_TOGGLE, weight = 1.45f),
            DualFlickKey("std_comma", ",", role = KeyRole.SPACE_LEFT_PUNCT, weight = 1.0f),
            DualFlickKey("std_space", if (isEn) "English (US)" else "ខ្មែរយូនីកូដ", "\u200B", role = KeyRole.SPACE_CENTER, weight = 5.1f),
            DualFlickKey("std_period", if (mode == KeyboardMode.KHMER) "។" else ".", role = KeyRole.SPACE_RIGHT_PUNCT, weight = 1.0f),
            DualFlickKey("std_enter", "↵", role = KeyRole.ENTER, weight = 1.45f)
        )
    }

    val khmerNumberRow: List<DualFlickKey> = listOf(
        DualFlickKey("n1", "១", "!"),
        DualFlickKey("n2", "២", "ៗ"),
        DualFlickKey("n3", "៣", "ឯ"),
        DualFlickKey("n4", "៤", "៛"),
        DualFlickKey("n5", "៥", "%"),
        DualFlickKey("n6", "៦", "៍"),
        DualFlickKey("n7", "៧", "័"),
        DualFlickKey("n8", "៨", "៏"),
        DualFlickKey("n9", "៩", "៌"),
        DualFlickKey("n0", "០", "៊")
    )

    val englishNumberRow: List<DualFlickKey> = listOf(
        DualFlickKey("en1", "1", "!"),
        DualFlickKey("en2", "2", "@"),
        DualFlickKey("en3", "3", "#"),
        DualFlickKey("en4", "4", "$"),
        DualFlickKey("en5", "5", "%"),
        DualFlickKey("en6", "6", "&"),
        DualFlickKey("en7", "7", "*"),
        DualFlickKey("en8", "8", "("),
        DualFlickKey("en9", "9", ")"),
        DualFlickKey("en0", "0", "=")
    )

    val khmerMainRows: List<List<DualFlickKey>> = listOf(
        listOf(
            DualFlickKey("kr1_1", "ឆ", "ឈ"),
            DualFlickKey("kr1_2", "ឹ", "ឺ"),
            DualFlickKey("kr1_3", "េ", "ែ"),
            DualFlickKey("kr1_4", "រ", "ឬ"),
            DualFlickKey("kr1_5", "ត", "ទ"),
            DualFlickKey("kr1_6", "យ", "ួ"),
            DualFlickKey("kr1_7", "ុ", "ូ"),
            DualFlickKey("kr1_8", "ិ", "ី"),
            DualFlickKey("kr1_9", "ោ", "ៅ"),
            DualFlickKey("kr1_10", "ផ", "ភ")
        ),
        listOf(
            DualFlickKey("kr2_1", "ា", "ាំ"),
            DualFlickKey("kr2_2", "ស", "ៃ"),
            DualFlickKey("kr2_3", "ដ", "ឌ"),
            DualFlickKey("kr2_4", "ថ", "ធ"),
            DualFlickKey("kr2_5", "ង", "អ"),
            DualFlickKey("kr2_6", "ហ", "ះ"),
            DualFlickKey("kr2_7", "្", "ញ"),
            DualFlickKey("kr2_8", "ក", "គ"),
            DualFlickKey("kr2_9", "ល", "ឡ"),
            DualFlickKey("kr2_10", "់", "៉")
        ),
        listOf(
            DualFlickKey("kr3_1", "ឋ", "ឍ"),
            DualFlickKey("kr3_2", "ខ", "ឃ"),
            DualFlickKey("kr3_3", "ច", "ជ"),
            DualFlickKey("kr3_4", "វ", "េះ"),
            DualFlickKey("kr3_5", "ប", "ព"),
            DualFlickKey("kr3_6", "ន", "ណ"),
            DualFlickKey("kr3_7", "ម", "ំ"),
            DualFlickKey("kr3_8", "ុំ", "ុះ"),
            DualFlickKey("kr3_9", "ៀ", "ឿ"),
            DualFlickKey("kr3_10", "ើ", "ោះ")
        )
    )

    val khmerSymbolRows: List<List<DualFlickKey>> = listOf(
        listOf(
            DualFlickKey("ks0_1", "1"), DualFlickKey("ks0_2", "2"),
            DualFlickKey("ks0_3", "3"), DualFlickKey("ks0_4", "4"),
            DualFlickKey("ks0_5", "5"), DualFlickKey("ks0_6", "6"),
            DualFlickKey("ks0_7", "7"), DualFlickKey("ks0_8", "8"),
            DualFlickKey("ks0_9", "9"), DualFlickKey("ks0_10", "0")
        ),
        listOf(
            DualFlickKey("ks1_1", "៙"), DualFlickKey("ks1_2", "៚"),
            DualFlickKey("ks1_3", "៕"), DualFlickKey("ks1_4", "-"),
            DualFlickKey("ks1_5", "="), DualFlickKey("ks1_6", "$"),
            DualFlickKey("ks1_7", ","), DualFlickKey("ks1_8", "ៈ"),
            DualFlickKey("ks1_9", "\""), DualFlickKey("ks1_10", "&")
        ),
        listOf(
            DualFlickKey("ks2_1", "ឥ"), DualFlickKey("ks2_2", "ឫ"),
            DualFlickKey("ks2_3", "ឧ"), DualFlickKey("ks2_4", "ឱ"),
            DualFlickKey("ks2_5", "ឲ"), DualFlickKey("ks2_6", "#"),
            DualFlickKey("ks2_7", "ឪ"), DualFlickKey("ks2_8", "ឳ"),
            DualFlickKey("ks2_9", "ឭ"), DualFlickKey("ks2_10", "ឮ")
        ),
        listOf(
            DualFlickKey("ks3_1", "@"), DualFlickKey("ks3_2", "ឰ"),
            DualFlickKey("ks3_3", "ឩ"), DualFlickKey("ks3_4", "+"),
            DualFlickKey("ks3_5", "៎"), DualFlickKey("ks3_6", "("),
            DualFlickKey("ks3_7", ")"), DualFlickKey("ks3_8", "÷"),
            DualFlickKey("ks3_9", "ឦ"), DualFlickKey("ks3_10", ".")
        )
    )

    val englishSymbolRows: List<List<DualFlickKey>> = listOf(
        listOf(
            DualFlickKey("es0_1", "<"), DualFlickKey("es0_2", ">"),
            DualFlickKey("es0_3", "^"), DualFlickKey("es0_4", "~"),
            DualFlickKey("es0_5", "%"), DualFlickKey("es0_6", "+"),
            DualFlickKey("es0_7", "-"), DualFlickKey("es0_8", "*"),
            DualFlickKey("es0_9", "/"), DualFlickKey("es0_10", "=")
        ),
        listOf(
            DualFlickKey("es1_1", "•"), DualFlickKey("es1_2", "°"),
            DualFlickKey("es1_3", "÷"), DualFlickKey("es1_4", "π"),
            DualFlickKey("es1_5", "¶"), DualFlickKey("es1_6", "√"),
            DualFlickKey("es1_7", "¢"), DualFlickKey("es1_8", "£"),
            DualFlickKey("es1_9", "¥"), DualFlickKey("es1_10", "€")
        ),
        listOf(
            DualFlickKey("es2_1", "!"), DualFlickKey("es2_2", "$"),
            DualFlickKey("es2_3", "("), DualFlickKey("es2_4", ")"),
            DualFlickKey("es2_5", "&"), DualFlickKey("es2_6", "#"),
            DualFlickKey("es2_7", ":"), DualFlickKey("es2_8", "|"),
            DualFlickKey("es2_9", "_")
        ),
        listOf(
            DualFlickKey("es3_1", "«"), DualFlickKey("es3_2", "»"),
            DualFlickKey("es3_3", "{"), DualFlickKey("es3_4", "}"),
            DualFlickKey("es3_5", "["), DualFlickKey("es3_6", "]"),
            DualFlickKey("es3_7", ";"), DualFlickKey("es3_8", "'"),
            DualFlickKey("es3_9", "\"")
        )
    )

    val englishMainRows: List<List<DualFlickKey>> = listOf(
        listOf(
            DualFlickKey("eq", "q", "Q"), DualFlickKey("ew", "w", "W"),
            DualFlickKey("ee", "e", "E"), DualFlickKey("er", "r", "R"),
            DualFlickKey("et", "t", "T"), DualFlickKey("ey", "y", "Y"),
            DualFlickKey("eu", "u", "U"), DualFlickKey("ei", "i", "I"),
            DualFlickKey("eo", "o", "O"), DualFlickKey("ep", "p", "P")
        ),
        listOf(
            DualFlickKey("ea", "a", "A"), DualFlickKey("es", "s", "S"),
            DualFlickKey("ed", "d", "D"), DualFlickKey("ef", "f", "F"),
            DualFlickKey("eg", "g", "G"), DualFlickKey("eh", "h", "H"),
            DualFlickKey("ej", "j", "J"), DualFlickKey("ek", "k", "K"),
            DualFlickKey("el", "l", "L")
        ),
        listOf(
            DualFlickKey("eat", "@"),
            DualFlickKey("ez", "z", "Z"), DualFlickKey("ex", "x", "X"),
            DualFlickKey("ec", "c", "C"), DualFlickKey("ev", "v", "V"),
            DualFlickKey("eb", "b", "B"), DualFlickKey("en", "n", "N"),
            DualFlickKey("em", "m", "M"),
            DualFlickKey("ecomma", ",")
        )
    )

    fun bottomRow(mode: KeyboardMode, previousLang: KeyboardMode = KeyboardMode.KHMER): List<DualFlickKey> {
        val isEn = mode == KeyboardMode.ENGLISH ||
            ((mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) && previousLang == KeyboardMode.ENGLISH)
        return listOf(
            DualFlickKey("act_sym", if (mode == KeyboardMode.SYMBOLS) (if (isEn) "ABC" else "កខ") else "...", role = KeyRole.SYMBOLS_TOGGLE, weight = 1.15f),
            DualFlickKey("act_emoji", "", role = KeyRole.EMOJI_TOGGLE, weight = 1.0f),
            DualFlickKey("sp_left", "?", if (isEn) "!" else null, role = KeyRole.SPACE_LEFT_PUNCT, weight = 0.9f),
            DualFlickKey("sp_mid", if (isEn) "Space" else "ដកឃ្លា", "\u200B", role = KeyRole.SPACE_CENTER, weight = 3.65f),
            DualFlickKey("sp_right", if (isEn) "." else "។", if (isEn) ":" else null, role = KeyRole.SPACE_RIGHT_PUNCT, weight = 0.9f),
            DualFlickKey("act_del", "⌫", role = KeyRole.BACKSPACE, weight = 1.2f),
            DualFlickKey("act_enter", "↵", role = KeyRole.ENTER, weight = 1.2f)
        )
    }

    val samsungEmojiCategories: List<EmojiCategory> = listOf(
        EmojiCategory(
            "recent", "🕒", emptyList()
        ),
        EmojiCategory(
            "smileys", "😊", listOf(
                "😀", "😃", "😄", "😁", "😆", "🥹", "😅", "😂", "🤣", "🥲",
                "☺️", "😊", "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘",
                "😗", "😙", "😚", "😋", "😛", "😝", "😜", "🤪", "🤨", "🧐",
                "🤓", "😎", "🥸", "🤩", "🥳", "🙂‍↕️", "🙂‍↔️", "😏", "😒", "😞",
                "😔", "😟", "😕", "🫤", "🙁", "☹️", "😣", "😖", "😫", "😩",
                "🥺", "😢", "😭", "😤", "😠", "😡", "🤬", "🤯", "😳", "🥵",
                "🥶", "😱", "😨", "😰", "😥", "😓", "🫣", "🤗", "🫡", "🤔",
                "🫢", "🤭", "🤫", "🤥", "😶", "🫥", "😶‍🌫️", "😐", "😑", "😬",
                "🫠", "🙄", "😯", "😦", "😧", "😮", "😲", "🥱", "😴", "🤤",
                "😪", "😮‍💨", "😵", "😵‍💫", "🫨", "🫩", "🫪", "🤐", "🥴", "🤢",
                "🤮", "🤧", "😷", "🤒", "🤕", "🤑", "🤠", "😈", "👿", "👹",
                "👺", "🤡", "💩", "👻", "💀", "☠️", "👽", "👾", "🤖", "🎃",
                "🗿", "😺", "😸", "😹", "😻", "😼", "😽", "🙀", "😿", "😾",
                "🙈", "🙉", "🙊", "💋", "💌", "🗨️", "🫯",
                "👋", "🤚", "🖐️", "✋", "🖖", "🫱", "🫲", "🫳", "🫴", "🫷",
                "🫸", "👌", "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘", "🤙",
                "👈", "👉", "👆", "🖕", "👇", "☝️", "🫵", "👍", "👎", "✊",
                "👊", "🤛", "🤜", "👏", "🙌", "🫶", "👐", "🤲", "🤝", "🙏",
                "✍️", "💅", "🤳", "💪", "🦾", "🦿", "🦵", "🦶", "👂", "🦻",
                "👃", "🧠", "🫀", "🫁", "🦷", "🦴", "👀", "👁️", "👅", "👄",
                "🫦", "👶", "👧", "🧒", "👦", "👩", "🧑", "👨", "👩‍🦱", "🧑‍🦱",
                "👨‍🦱", "👩‍🦰", "🧑‍🦰", "👨‍🦰", "👱‍♀️", "👱", "👱‍♂️", "👩‍🦳", "🧑‍🦳", "👨‍🦳",
                "👩‍🦲", "🧑‍🦲", "👨‍🦲", "🧔‍♀️", "🧔", "🧔‍♂️", "👵", "🧓", "👴",
                "🙍‍♀️", "🙍", "🙍‍♂️", "🙎‍♀️", "🙎", "🙎‍♂️", "🙅‍♀️", "🙅", "🙅‍♂️",
                "🙆‍♀️", "🙆", "🙆‍♂️", "💁‍♀️", "💁", "💁‍♂️", "🙋‍♀️", "🙋", "🙋‍♂️",
                "🧏‍♀️", "🧏", "🧏‍♂️", "🙇‍♀️", "🙇", "🙇‍♂️", "🤦‍♀️", "🤦", "🤦‍♂️",
                "🤷‍♀️", "🤷", "🤷‍♂️", "👩‍⚕️", "🧑‍⚕️", "👨‍⚕️", "👩‍🎓", "🧑‍🎓", "👨‍🎓",
                "👩‍🏫", "🧑‍🏫", "👨‍🏫", "👩‍⚖️", "🧑‍⚖️", "👨‍⚖️", "👩‍🌾", "🧑‍🌾", "👨‍🌾",
                "👩‍🍳", "🧑‍🍳", "👨‍🍳", "👩‍🔧", "🧑‍🔧", "👨‍🔧", "👩‍🏭", "🧑‍🏭", "👨‍🏭",
                "👩‍💼", "🧑‍💼", "👨‍💼", "👩‍🔬", "🧑‍🔬", "👨‍🔬", "👩‍💻", "🧑‍💻", "👨‍💻",
                "👩‍🎤", "🧑‍🎤", "👨‍🎤", "👩‍🎨", "🧑‍🎨", "👨‍🎨", "👩‍✈️", "🧑‍✈️", "👨‍✈️",
                "👩‍🚀", "🧑‍🚀", "👨‍🚀", "👩‍🚒", "🧑‍🚒", "👨‍🚒", "👮‍♀️", "👮", "👮‍♂️",
                "🕵️‍♀️", "🕵️", "🕵️‍♂️", "💂‍♀️", "💂", "💂‍♂️", "🥷", "👷‍♀️", "👷", "👷‍♂️",
                "🫅", "🤴", "👸", "👳‍♀️", "👳", "👳‍♂️", "👲", "🧕", "🤵‍♀️", "🤵", "🤵‍♂️",
                "👰‍♀️", "👰", "👰‍♂️", "🤰", "🫃", "🫄", "🤱", "👩‍🍼", "🧑‍🍼", "👨‍🍼",
                "👼", "🎅", "🤶", "🧑‍🎄", "🦸‍♀️", "🦸", "🦸‍♂️", "🦹‍♀️", "🦹", "🦹‍♂️",
                "🧙‍♀️", "🧙", "🧙‍♂️", "🧚‍♀️", "🧚", "🧚‍♂️", "🧛‍♀️", "🧛", "🧛‍♂️",
                "🧜‍♀️", "🧜", "🧜‍♂️", "🧝‍♀️", "🧝", "🧝‍♂️", "🧞‍♀️", "🧞", "🧞‍♂️",
                "🧟‍♀️", "🧟", "🧟‍♂️", "🧌", "🫈",
                "💆‍♀️", "💆", "💆‍♂️", "💇‍♀️", "💇", "💇‍♂️", "🚶‍♀️", "🚶", "🚶‍♂️",
                "🧍‍♀️", "🧍", "🧍‍♂️", "🧎‍♀️", "🧎", "🧎‍♂️", "👩‍🦯", "🧑‍🦯", "👨‍🦯",
                "👩‍🦼", "🧑‍🦼", "👨‍🦼", "👩‍🦽", "🧑‍🦽", "👨‍🦽", "🏃‍♀️", "🏃", "🏃‍♂️",
                "💃", "🕺", "🕴️", "👯‍♀️", "👯", "👯‍♂️", "🧖‍♀️", "🧖", "🧖‍♂️",
                "🧗‍♀️", "🧗", "🧗‍♂️", "🧘‍♀️", "🧘", "🧘‍♂️", "🛀", "🛌",
                "🫂", "👥", "👤", "🗣️", "👣", "🧑‍🤝‍🧑", "👭", "👫", "👬",
                "👩‍❤️‍💋‍👨", "👨‍❤️‍💋‍👨", "👩‍❤️‍💋‍👩", "💏", "👨‍❤️‍👨", "👩‍❤️‍👨", "👩‍❤️‍👩", "💑",
                "👨‍👩‍👦", "👨‍👩‍👧", "👨‍👩‍👧‍👦", "👨‍👩‍👦‍👦", "👨‍👩‍👧‍👧", "👩‍👦", "👨‍👦",
                "🧑‍🧑‍🧒", "🧑‍🧑‍🧒‍🧒", "🧑‍🧒", "🧑‍🧒‍🧒", "👪", "🫆"
            )
        ),
        EmojiCategory(
            "animals", "🐶", listOf(
                "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐻‍❄️", "🐨",
                "🐯", "🦁", "🐮", "🐷", "🐽", "🐸", "🐵", "🐒", "🐔", "🐧",
                "🐦", "🐦‍⬛", "🐦‍🔥", "🐤", "🐣", "🐥", "🦆", "🦅", "🦉", "🦇",
                "🐺", "🐗", "🐴", "🦄", "🫎", "🫏", "🐝", "🪱", "🐛", "🦋",
                "🐌", "🐞", "🐜", "🪰", "🪲", "🪳", "🦟", "🦗", "🕷️", "🕸️",
                "🦂", "🐢", "🐍", "🦎", "🦖", "🦕", "🐙", "🦑", "🪼", "🦐",
                "🦞", "🦀", "🐡", "🐠", "🐟", "🐬", "🐳", "🐋", "🦈", "🦭",
                "🐊", "🐅", "🐆", "🦓", "🦍", "🦧", "🦣", "🐘", "🦛", "🦏",
                "🐪", "🐫", "🦒", "🦘", "🦬", "🐃", "🐂", "🐄", "🐎", "🐖",
                "🐏", "🐑", "🦙", "🐐", "🦌", "🐕", "🐩", "🦮", "🐕‍🦺", "🐈",
                "🐈‍⬛", "🪽", "🪶", "🐓", "🦃", "🦤", "🦚", "🦜", "🦢", "🦩",
                "🕊️", "🐇", "🦝", "🦨", "🦡", "🦫", "🦦", "🦥", "🐁", "🐀",
                "🐿️", "🦔", "🐾", "🐉", "🐲", "🌵", "🎄", "🌲", "🌳", "🌴",
                "🪾", "🪵", "🌱", "🌿", "☘️", "🍀", "🎍", "🪴", "🎋", "🍃",
                "🍂", "🍁", "🪹", "🪺", "🍄", "🍄‍🟫", "🐚", "🪸", "🪨", "🌾",
                "💐", "🌷", "🌹", "🥀", "🪻", "🪷", "🌺", "🌸", "🌼", "🌻",
                "🌞", "🌝", "🌛", "🌜", "🌚", "🌕", "🌖", "🌗", "🌘", "🌑",
                "🌒", "🌓", "🌔", "🌙", "🌎", "🌍", "🌏", "🪐", "💫", "⭐",
                "🌟", "🌠", "✨", "⚡", "☄️", "💥", "🔥", "🌪️", "🌈", "☀️", "🌤️",
                "⛅", "🌥️", "☁️", "🌦️", "🌧️", "⛈️", "🌩️", "🌨️", "❄️", "☃️",
                "⛄", "🌬️", "💨", "💧", "💦", "🫧", "☔", "☂️", "🌂", "🌊", "🌫️"
            )
        ),
        EmojiCategory(
            "food", "🍔", listOf(
                "🍏", "🍎", "🍐", "🍊", "🍋", "🍋‍🟩", "🍌", "🍉", "🍇", "🍓",
                "🫐", "🍈", "🍒", "🍑", "🥭", "🍍", "🥥", "🥝", "🍅", "🍆",
                "🥑", "🫛", "🥦", "🥬", "🥒", "🌶️", "🫑", "🌽", "🥕", "🫒",
                "🧄", "🧅", "🫚", "🫜", "🥔", "🍠", "🥐", "🥯", "🍞", "🥖",
                "🥨", "🧀", "🥚", "🍳", "🧈", "🥞", "🧇", "🥓", "🥩", "🍗",
                "🍖", "🦴", "🌭", "🍔", "🍟", "🍕", "🫓", "🥪", "🥙", "🧆",
                "🌮", "🌯", "🫔", "🥗", "🥘", "🫕", "🥫", "🍝", "🍜", "🍲",
                "🍛", "🍣", "🍱", "🥟", "🦪", "🍤", "🍙", "🍚", "🍘", "🍥",
                "🥠", "🥮", "🍢", "🍡", "🍧", "🍨", "🍦", "🥧", "🧁", "🍰",
                "🎂", "🍮", "🍭", "🍬", "🍫", "🍿", "🍩", "🍪", "🌰", "🥜",
                "🫘", "🍯", "🥛", "🍼", "🫖", "☕", "🍵", "🧃", "🥤", "🧋",
                "🫙", "🍶", "🍺", "🍻", "🥂", "🍷", "🥃", "🍸", "🍹", "🧉",
                "🍾", "🧊", "🥄", "🍴", "🍽️", "🥣", "🥡", "🥢", "🧂"
            )
        ),
        EmojiCategory(
            "activities", "⚽", listOf(
                "⚽", "🏀", "🏈", "⚾", "🥎", "🎾", "🏐", "🏉", "🥏", "🎱",
                "🪀", "🏓", "🏸", "🏒", "🏑", "🥍", "🏏", "🪃", "🥅", "⛳",
                "🪁", "🏹", "🎣", "🤿", "🥊", "🥋", "🎽", "🛹", "🛼", "🛷",
                "⛸️", "🥌", "🎿", "⛷️", "🏂", "🪂",
                "🏋️‍♀️", "🏋️", "🏋️‍♂️", "🤼‍♀️", "🤼", "🤼‍♂️", "🤸‍♀️", "🤸", "🤸‍♂️",
                "⛹️‍♀️", "⛹️", "⛹️‍♂️", "🤺", "🤾‍♀️", "🤾", "🤾‍♂️", "🏌️‍♀️", "🏌️", "🏌️‍♂️",
                "🏇", "🧘", "🏄‍♀️", "🏄", "🏄‍♂️", "🏊‍♀️", "🏊", "🏊‍♂️",
                "🤽‍♀️", "🤽", "🤽‍♂️", "🚣‍♀️", "🚣", "🚣‍♂️", "🧗",
                "🚵‍♀️", "🚵", "🚵‍♂️", "🚴‍♀️", "🚴", "🚴‍♂️",
                "🏆", "🥇", "🥈", "🥉", "🏅", "🎖️", "🏵️", "🎗️",
                "🎫", "🎟️", "🎪", "🤹‍♀️", "🤹", "🤹‍♂️", "🎭", "🩰", "🧑‍🩰", "🎨", "🎬",
                "🎤", "🎧", "🎼", "🎹", "🥁", "🪘", "🪇", "🎷", "🎺", "🪗",
                "🎸", "🪕", "🎻", "🪈", "🪉", "🪊",
                "🎲", "♟️", "🎯", "🎳", "🎮", "🕹️", "🧩", "🪩", "🪅", "🎊",
                "🎉", "🎈", "🎁", "🧧", "🎑", "🎐", "🎎", "🎄", "🎆", "🎇",
                "🧨", "✨", "🎃", "🎀", "🧸", "🪄", "🎰", "🃏", "🀄", "🎴",
                "🪢", "🧶", "🪡", "🧵"
            )
        ),
        EmojiCategory(
            "travel", "✈️", listOf(
                "🚗", "🚕", "🚙", "🚌", "🚎", "🏎️", "🚓", "🚑", "🚒", "🚐",
                "🛻", "🚚", "🚛", "🚜", "🦯", "🦽", "🦼", "🩼", "🛴", "🚲",
                "🛵", "🏍️", "🛺", "🚨", "🚔", "🚍", "🚘", "🚖", "🛞", "🚡",
                "🚠", "🚟", "🚃", "🚋", "🚞", "🚝", "🚄", "🚅", "🚈", "🚂",
                "🚆", "🚇", "🚊", "🚉", "✈️", "🛫", "🛬", "🛩️", "💺", "🛰️",
                "🚀", "🛸", "🚁", "🛶", "⛵", "🚤", "🛥️", "🛳️", "⛴️", "🚢",
                "⚓", "🛟", "⛽", "🚧", "🚦", "🚥", "🚏", "🛤️", "🛣️", "🗺️",
                "🗿", "🗽", "🗼", "🏰", "🏯", "🏟️", "🎡", "🎢", "🎠", "🛝",
                "⛲", "⛱️", "🏖️", "🏝️", "🏜️", "🏞️", "🛘", "🌋", "⛰️", "🏔️",
                "🗻", "🏕️", "⛺", "🛖", "🏠", "🏡", "🏘️", "🏚️", "🏗️", "🏭",
                "🏢", "🏬", "🏣", "🏤", "🏥", "🏦", "🏨", "🏪", "🏫", "🏩",
                "💒", "🏛️", "⛪", "🕌", "🛕", "🕍", "⛩️", "🕋", "🌁", "🌃",
                "🏙️", "🌄", "🌅", "🌆", "🌇", "🌉", "♨️", "🌌", "🌍", "🌎",
                "🌏", "🌐", "🧭"
            )
        ),
        EmojiCategory(
            "objects", "💡", listOf(
                "⌚", "📱", "📲", "💻", "⌨️", "🖥️", "🖨️", "🖱️", "🖲️", "🕹️",
                "🗜️", "💽", "💾", "💿", "📀", "📼", "📷", "📸", "📹", "🎥",
                "📽️", "🎞️", "📞", "☎️", "📟", "📠", "📺", "📻", "🎙️", "🎚️",
                "🎛️", "🧭", "⏱️", "⏲️", "⏰", "🕰️", "⌛", "⏳",
                "🕛", "🕧", "🕐", "🕜", "🕑", "🕝", "🕒", "🕞", "🕓", "🕟", "🕔", "🕠",
                "🕕", "🕡", "🕖", "🕢", "🕗", "🕣", "🕘", "🕤", "🕙", "🕥", "🕚", "🕦",
                "📡", "🔋", "🪫", "🔌", "💡", "🔦", "🕯️", "🪔", "🏮", "🧯", "🛢️",
                "💸", "💵", "💴", "💶", "💷", "🪙", "💰", "💳", "🧾", "🪎", "🪪",
                "💎", "⚖️", "🪜", "🧰", "🪛", "🔧", "🔨", "⚒️", "🛠️", "⛏️",
                "🪚", "🔩", "⚙️", "🪏", "🪤", "🧱", "⛓️", "⛓️‍💥", "🧲", "🪝",
                "🔫", "💣", "🧨", "🪓", "🔪", "🗡️", "⚔️", "🛡️", "🚬", "⚰️",
                "🪦", "⚱️", "🏺", "🔮", "📿", "🧿", "🪬", "💈", "⚗️", "🔭",
                "🔬", "🩻", "🕳️", "🩹", "🩺", "💊", "💉", "🩸", "🧬", "🦠",
                "🧫", "🧪", "🌡️", "🧹", "🪠", "🧺", "🧻", "🚽", "🚿", "🛁",
                "🧼", "🫧", "🪥", "🪒", "🧽", "🪣", "🧴", "🛎️", "🔑", "🗝️",
                "🚪", "🪑", "🛋️", "🛏️", "🛌", "🧸", "🪆", "🖼️", "🪞", "🪟",
                "🛍️", "🛒", "🎀", "🎏", "🪭", "🪮", "👑", "👒", "🎩", "🎓",
                "🧢", "🪖", "⛑️", "👓", "🕶️", "🥽", "💍", "💄", "👜", "👛",
                "👝", "🎒", "💼", "🧳", "🩴", "👞", "👟", "🥾", "🥿", "👠",
                "👡", "👢", "🧦", "🧤", "🧣", "👕", "👖", "👔", "🦺", "🥼",
                "👗", "🧥", "👘", "🥻", "🩱", "👚", "👙", "🩳", "🩲",
                "✉️", "📩", "📨", "📧", "📥", "📤", "📦", "🏷️", "🪧", "📪",
                "📫", "📬", "📭", "📮", "📯", "📜", "📃", "📄", "📑", "📊",
                "📈", "📉", "🗒️", "🗓️", "📆", "📅", "🗑️", "📇", "🗃️", "🗳️",
                "🗄️", "📋", "📁", "📂", "🗂️", "🗞️", "📰", "📓", "📔", "📒",
                "📕", "📗", "📘", "📙", "📚", "📖", "🔖", "🧷", "🔗", "📎",
                "🖇️", "📐", "📏", "🧮", "📌", "📍", "✂️", "🖊️", "🖋️", "✒️",
                "🖌️", "🖍️", "📝", "✏️", "🔍", "🔎", "🔏", "🔐", "🔒", "🔓"
            )
        ),
        EmojiCategory(
            "symbols", "❤️", listOf(
                "🩷", "❤️", "🧡", "💛", "💚", "🩵", "💙", "💜", "🖤", "🩶",
                "🤍", "🤎", "💔", "❤️‍🔥", "❤️‍🩹", "❣️", "💕", "💞", "💓", "💗",
                "💖", "💘", "💝", "💟", "☮️", "✝️", "☪️", "🕉️", "☸️", "🪯",
                "✡️", "🔯", "🕎", "☯️", "☦️", "🛐", "⛎", "♈", "♉", "♊",
                "♋", "♌", "♍", "♎", "♏", "♐", "♑", "♒", "♓", "🆔",
                "⚛️", "⚕️", "������", "☢️", "☣️", "📴", "📳", "🈶", "🈚", "🈸", "🈺",
                "🈷️", "✴️", "🆚", "💮", "🉐", "㊙️", "㊗️", "🈴", "🈵", "🈹",
                "🈲", "🅰️", "🅱️", "🆎", "🆑", "🅾️", "🆘", "❌", "⭕", "🛑",
                "⛔", "📛", "🚫", "💯", "💢", "♨️", "🚷", "🚯", "🚳", "🚱",
                "🔞", "📵", "🚭", "❗", "❕", "❓", "❔", "‼️", "⁉️", "🔅",
                "🔆", "〽️", "⚠️", "🚸", "🔱", "⚜️", "🔰", "♻️", "✅", "🈯",
                "💹", "❇️", "✳️", "❎", "🌐", "💠", "Ⓜ️", "🌀", "💤", "🏧",
                "🚾", "♿", "🅿️", "🛗", "🚼", "🚻", "🚺", "🚹", "🚰", "🚮",
                "🈳", "🈂️", "🈁️", "🛂", "🛃", "🛄", "🛅", "🛜", "📶", "🎦",
                "ℹ️", "🆒️", "🆓️", "🆕️", "🆖️", "🆗️", "🆙️", "🔠", "🔡", "🔢", "🔣", "🔤",
                "0️⃣", "1️⃣", "2️⃣", "3️⃣", "4️⃣", "5️⃣", "6️⃣", "7️⃣", "8️⃣", "9️⃣", "🔟", "#️⃣", "*️⃣",
                "🫟", "🔇", "🔈", "🔉", "🔊", "🔔", "🔕", "📣", "📢", "🎵", "🎶",
                "💬", "💭", "🗯️", "♠️", "♣️", "♥️", "♦️", "🃏", "🎴", "🀄",
                "▶️", "⏸️", "⏯️", "⏹️", "⏺️", "⏏️", "⏭️", "⏩️", "⏮️", "⏪️",
                "◀️", "🔼", "⏫️", "🔽", "⏬️", "🔀", "🔁", "🔂",
                "⬆️", "↗️", "➡️", "↘️", "⬇️", "↙️", "⬅️", "↖️", "↕️", "↔️",
                "↩️", "↪️", "⤴️", "⤵️", "🔄", "🔃", "➕", "➖", "➗", "✖️",
                "🟰", "♾️", "💲", "💱", "⚧️", "♂️", "♀️", "™️", "©️", "®️",
                "〰️", "➰", "➿", "🔚", "🔙", "🔛", "🔝", "🔜", "✔️", "☑️",
                "🔘", "🔴", "🟠", "🟡", "🟢", "🔵", "🟣", "⚫", "⚪", "🟤",
                "🔺", "🔻", "🔸", "🔹", "🔶", "🔷", "🔳", "🔲", "▪️", "▫️",
                "◾", "◽", "◼️", "◻️", "🟥", "🟧", "🟨", "🟩", "🟦", "🟪",
                "⬛", "⬜", "🟫"
            )
        ),
        EmojiCategory(
            "flags", "🇰🇭", listOf(
                "🇰🇭", "🇹🇭", "🇻🇳", "🇱🇦", "🇲🇲", "🇸🇬", "🇲🇾", "🇮🇩", "🇵🇭", "🇧🇳",
                "🇯🇵", "🇰🇷", "🇨🇳", "🇹🇼", "🇭🇰", "🇲🇴", "🇮🇳", "🇵🇰", "🇧🇩", "🇱🇰",
                "🇳🇵", "🇦🇺", "🇳🇿", "🇺🇸", "🇨🇦", "🇲🇽", "🇧🇷", "🇦🇷", "🇨🇱", "🇨🇴",
                "🇵🇪", "🇬🇧", "🇫🇷", "🇩🇪", "🇮🇹", "🇪🇸", "🇵🇹", "🇳🇱", "🇧🇪", "🇨🇭",
                "🇦🇹", "🇸🇪", "🇳🇴", "🇩🇰", "🇫🇮", "🇮🇪", "🇵🇱", "🇬🇷", "🇹🇷", "🇷🇺",
                "🇺🇦", "🇸🇦", "🇦🇪", "🇶🇦", "🇰🇼", "🇪🇬", "🇿🇦", "🇳🇬", "🇰🇪", "🇪🇺",
                "🇺🇳", "🏁", "🚩", "🎌", "🏴", "🏳️", "🏳️‍🌈", "🏳️‍⚧️", "🏴‍☠️",
                "🇦🇨", "🇦🇩", "🇦🇫", "🇦🇬", "🇦🇮", "🇦🇱", "🇦🇲", "🇦🇴", "🇦🇶", "🇦🇸",
                "🇦🇼", "🇦🇽", "🇦🇿", "🇧🇦", "🇧🇧", "🇧🇫", "🇧🇬", "🇧🇭", "🇧🇮", "🇧🇯",
                "🇧🇱", "🇧🇲", "🇧🇴", "🇧🇶", "🇧🇸", "🇧🇹", "🇧🇻", "🇧🇼", "🇧🇾", "🇧🇿",
                "🇨🇨", "🇨🇩", "🇨🇫", "🇨🇬", "🇨🇮", "🇨🇰", "🇨🇲", "🇨🇵", "🇨🇶", "🇨🇷",
                "🇨🇺", "🇨🇻", "🇨🇼", "🇨🇽", "🇨🇾", "🇨🇿", "🇩🇬", "🇩🇯", "🇩🇲", "🇩🇴",
                "🇩🇿", "🇪🇦", "🇪🇨", "🇪🇪", "🇪🇭", "🇪🇷", "🇪🇹", "🇫🇯", "🇫🇰", "🇫🇲",
                "🇫🇴", "🇬🇦", "🇬🇩", "🇬🇪", "🇬🇫", "🇬🇬", "🇬🇭", "🇬🇮", "🇬🇱", "🇬🇲",
                "🇬🇳", "🇬🇵", "🇬🇶", "🇬🇸", "🇬🇹", "🇬🇺", "🇬🇼", "🇬🇾", "🇭🇲", "🇭🇳",
                "🇭🇷", "🇭🇹", "🇭🇺", "🇮🇨", "🇮🇱", "🇮🇲", "🇮🇴", "🇮🇶", "🇮🇷", "🇮🇸",
                "🇯🇪", "🇯🇲", "🇯🇴", "🇰🇬", "🇰🇮", "🇰🇲", "🇰🇳", "🇰🇵", "🇰🇾", "🇰🇿",
                "🇱🇧", "🇱🇨", "🇱🇮", "🇱🇷", "🇱🇸", "🇱🇹", "🇱🇺", "🇱🇻", "🇱🇾", "🇲🇦",
                "🇲🇨", "🇲🇩", "🇲🇪", "🇲🇫", "🇲🇬", "🇲🇭", "🇲🇰", "🇲🇱", "🇲🇳", "🇲🇵",
                "🇲🇶", "🇲🇷", "🇲🇸", "🇲🇹", "🇲🇺", "🇲🇻", "🇲🇼", "🇲🇿", "🇳🇦", "🇳🇨",
                "🇳🇪", "🇳🇫", "🇳🇮", "🇳🇷", "🇳🇺", "🇴🇲", "🇵🇦", "🇵🇫", "🇵🇬", "🇵🇲",
                "🇵🇳", "🇵🇷", "🇵🇸", "🇵🇼", "🇵🇾", "🇷🇪", "🇷🇴", "🇷🇸", "🇷🇼", "🇸🇧",
                "🇸🇨", "🇸🇩", "🇸🇭", "🇸🇮", "🇸🇯", "🇸🇰", "🇸🇱", "🇸🇲", "🇸🇳", "🇸🇴",
                "🇸🇷", "🇸🇸", "🇸🇹", "🇸🇻", "🇸🇽", "🇸🇾", "🇸🇿", "🇹🇦", "🇹🇨", "🇹🇩",
                "🇹🇫", "🇹🇬", "🇹🇯", "🇹🇰", "🇹🇱", "🇹🇲", "🇹🇳", "🇹🇴", "🇹🇹", "🇹🇻",
                "🇹🇿", "🇺🇬", "🇺🇲", "🇺🇾", "🇺🇿", "🇻🇦", "🇻🇨", "🇻🇪", "🇻🇬", "🇻🇮", "🇻🇺",
                "🇼🇫", "🇼🇸", "🇽🇰", "🇾🇪", "🇾🇹", "🇿🇲", "🇿🇼"
            )
        )
    )

    val khmerDictionary: List<String> = listOf(
        // ក
        "កំពុង", "ការងារ", "ក៏", "កើត", "កាន់", "កូន", "កម្ពុជា", "ក្តារចុច", "កម្មវិធី", "កន្លែង", "កុំ",
        // ខ
        "ខ្ញុំ", "ខែ", "ខ្លាំង", "ខ្លួន", "ខុស", "ខាង", "ខ្មែរ", "ខ្ញុំបាទ", "ខំប្រឹង",
        // គ
        "គាត់", "គេ", "គឺ", "គិត", "គ្រួសារ", "គ្នា", "គ្រប់", "គួរ", "គោរព",
        // ង
        "ងាយស្រួល", "ងើប", "ងងឹត",
        // ច
        "ចង់", "ចាស", "ចូល", "ច្រើន", "ចុច", "ចាំ", "ច្បាស់", "ចាប់ផ្តើម", "ចេញ", "ចិត្ត",
        // ឆ
        "ឆាប់", "ឆ្ងាញ់", "ឆ្លើយ", "ឆ្នាំ",
        // ជ
        "ជា", "ជាមួយ", "ជួយ", "ជួប", "ជម្រាបសួរ", "ជិត", "ជ្រើសរើស", "ជាង",
        // ឈ
        "ឈ្មោះ", "ឈប់", "ឈឺ",
        // ញ
        "ញ៉ាំ", "ញញឹម", "ញឹកញាប់",
        // ដ
        "ដោយ", "ដែល", "ដឹង", "ដូច", "ដើម្បី", "ដើរ", "ដល់", "ដាក់", "ដោះស្រាយ",
        // ត
        "ទៅ", "តើ", "ត្រូវ", "តែ", "តូច", "ត្រឡប់", "ត្រូវហើយ", "តម្លៃ", "តាម",
        // ថ
        "ថ្ងៃនេះ", "ថ្ងៃ", "ថ្មី", "ថ្ងៃស្អែក", "ថ្លៃ", "ថែម", "ថត",
        // ទ
        "ទូរស័ព្ទ", "ទាំងអស់", "ទីនេះ", "ទៀត", "ទិញ", "ទទួល", "ទឹក", "ទុក", "ទាំង",
        // ធ
        "ធ្វើ", "ធ្វើការ", "ធំ", "ធម្មតា", "ធ្លាប់",
        // ន
        "នេះ", "នោះ", "នៅ", "នឹង", "នាង", "នាងខ្ញុំ", "នាក់", "និយាយ", "នាំ",
        // ប
        "បាទ", "បាន", "បង", "ប្អូន", "ប៉ុន្មាន", "បន្តិច", "បើក", "បិទ", "ប្រទេស", "ប្រើប្រាស់", "ប្រាប់", "បច្ចេកវិទ្យា", "បាត់ដំបង",
        // ផ
        "ផ្ទះ", "ផង", "ផ្សេង", "ផ្លូវ", "ផ្តល់",
        // ព
        "ពេល", "ពី", "ពិត", "ព្រោះ", "ពួកយើង", "ពាក្យ", "ពេញ", "ព្រឹក", "ព័ត៌មាន",
        // ភ
        "ភ្នំពេញ", "ភាសាខ្មែរ", "ភ្លេច", "ភ្លាម", "ភ្ជាប់",
        // ម
        "មាន", "មិន", "មក", "មួយ", "ម៉ោង", "មនុស្ស", "មិត្តភក្តិ", "មិនអីទេ", "មើល", "ម្តង", "ម្ហូប",
        // យ
        "យើង", "យក", "យល់", "យូរ", "យ៉ាងណា", "យប់",
        // រ
        "របស់", "រួច", "រៀន", "រក", "រស់នៅ", "រហូត", "រ៉", "រាំ", "រីករាយ", "រក្សាទុក", "រៀនសូត្រ",
        // ល
        "ល្អ", "លេង", "លុយ", "លឿន", "ល្អណាស់", "លើ", "លុប", "ល្ងាច", "ស្អាត",
        // វ
        "វា", "វាយ", "វិញ", "វេលា", "វីដេអូ",
        // ស
        "សួស្តី", "សុខសប្បាយ", "ស្រលាញ់", "សូម", "សប្បាយ", "សំខាន់", "សាលារៀន", "សំណាងល្អ", "សៀមរាប", "ស្គាល់", "សុំទោស",
        // ហ
        "ហើយ", "ហៅ", "ហេតុអ្វី", "ហ្នឹង", "ហាង", "ហាត់",
        // ឡ
        "ឡើង", "ឡាន",
        // អ & ស្រៈពេញតួ
        "អរគុណ", "អ្នក", "អរគុណច្រើន", "អ្វី", "អាច", "អត់", "អស់", "អនុញ្ញាត", "អាហារ",
        "ឥឡូវ", "ឧទាហរណ៍", "ឯកសារ", "ឱកាស"
    )

    val englishDictionary: List<String> = listOf(
        "the", "to", "and", "you", "that", "it", "for", "is", "in", "on",
        "hello", "thanks", "good", "morning", "night", "please", "sorry", "ok", "yes", "no",
        "Khmer", "Keyboard", "Easy", "Cambodia", "Phnom Penh", "Android", "One UI",
        "about", "above", "account", "across", "act", "action", "active", "add", "address", "after",
        "again", "against", "age", "agree", "air", "all", "allow", "almost", "alone", "already",
        "also", "always", "amazing", "among", "amount", "animal", "another", "answer", "any", "anyone",
        "anything", "app", "apple", "apply", "are", "area", "around", "arrive", "art", "article",
        "ask", "at", "audio", "auto", "available", "away", "awesome", "baby", "back", "bad",
        "bag", "balance", "ball", "bank", "base", "basic", "be", "beautiful", "because", "become",
        "bed", "been", "before", "begin", "behind", "believe", "best", "better", "between", "big",
        "bill", "birthday", "bit", "black", "blue", "board", "body", "book", "both", "box",
        "boy", "break", "bring", "brother", "build", "business", "busy", "but", "button", "buy",
        "by", "call", "camera", "can", "cannot", "car", "card", "care", "carry", "case",
        "cat", "catch", "center", "certain", "chance", "change", "chat", "check", "child", "children",
        "choice", "choose", "city", "class", "clean", "clear", "click", "close", "clothes", "cloud",
        "coffee", "cold", "color", "come", "common", "company", "compare", "complete", "computer", "confirm",
        "connect", "contact", "continue", "control", "cook", "cool", "copy", "correct", "cost", "could",
        "country", "couple", "course", "cover", "create", "credit", "cup", "current", "custom", "cut",
        "daily", "dance", "dark", "data", "date", "daughter", "day", "deal", "dear", "decide",
        "deep", "default", "delete", "deliver", "design", "detail", "device", "dictionary", "different", "dinner",
        "direct", "do", "doctor", "document", "does", "dog", "doing", "done", "door", "double",
        "down", "download", "dream", "drink", "drive", "drop", "during", "each", "early", "earth",
        "east", "easy", "eat", "edit", "education", "effect", "effort", "either", "else", "email",
        "emoji", "end", "energy", "english", "enjoy", "enough", "enter", "equal", "error", "especially",
        "even", "evening", "ever", "every", "everyone", "everything", "example", "excited", "excuse", "expect",
        "experience", "explain", "extra", "eye", "face", "fact", "fail", "fall", "family", "famous",
        "far", "fast", "father", "favorite", "feel", "feeling", "few", "field", "file", "fill",
        "film", "final", "finally", "find", "fine", "finger", "finish", "fire", "first", "fish",
        "five", "fix", "floor", "flower", "fly", "focus", "follow", "food", "foot", "forever",
        "forget", "form", "forward", "four", "free", "fresh", "friday", "friend", "from", "front",
        "fruit", "full", "fun", "funny", "future", "game", "garden", "general", "get", "gift",
        "girl", "give", "glad", "glass", "go", "goal", "gold", "gone", "goodbye", "government",
        "great", "green", "group", "grow", "guess", "guide", "guy", "habit", "hair", "half",
        "hand", "handle", "happen", "happy", "hard", "have", "he", "head", "health", "hear",
        "heart", "heat", "heavy", "help", "her", "here", "hey", "hi", "high", "him",
        "history", "hit", "hold", "holiday", "home", "honest", "hope", "hospital", "hot", "hotel",
        "hour", "house", "how", "however", "huge", "human", "hundred", "hungry", "hurry", "hurt",
        "idea", "if", "image", "imagine", "important", "improve", "include", "indeed", "info", "information",
        "input", "inside", "install", "instead", "interest", "internet", "into", "invite", "issue", "item",
        "its", "job", "join", "journey", "joy", "just", "keep", "key", "keyboard", "kid",
        "kind", "king", "kitchen", "know", "knowledge", "language", "large", "last", "late", "later",
        "laugh", "learn", "least", "leave", "left", "less", "lesson", "let", "letter", "level",
        "life", "light", "like", "line", "link", "list", "listen", "little", "live", "local",
        "location", "long", "look", "lose", "loss", "lot", "loud", "love", "low", "luck",
        "lucky", "lunch", "machine", "magazine", "magic", "mail", "main", "make", "man", "manage",
        "many", "map", "mark", "market", "marry", "match", "matter", "may", "maybe", "me",
        "meal", "mean", "meaning", "media", "medical", "meet", "meeting", "member", "memory", "mention",
        "menu", "message", "middle", "might", "mile", "milk", "million", "mind", "minute", "miss",
        "mistake", "mobile", "mode", "model", "modern", "mom", "moment", "monday", "money", "month",
        "more", "most", "mother", "mountain", "mouse", "mouth", "move", "movie", "much", "music",
        "must", "my", "myself", "name", "nation", "nature", "near", "nearly", "necessary", "need",
        "network", "never", "new", "news", "next", "nice", "nine", "no", "nobody", "noise",
        "none", "normal", "north", "not", "note", "nothing", "notice", "now", "number", "nurse",
        "object", "ocean", "of", "off", "offer", "office", "often", "oil", "okay", "old",
        "on", "once", "one", "online", "only", "open", "opinion", "option", "or", "orange",
        "order", "other", "our", "out", "outside", "over", "own", "owner", "page", "pain",
        "paint", "pair", "paper", "parent", "park", "part", "partner", "party", "pass", "past",
        "path", "pay", "payment", "peace", "pen", "people", "per", "percent", "perfect", "perhaps",
        "period", "person", "personal", "phone", "photo", "pick", "picture", "piece", "place", "plan",
        "plane", "plant", "play", "player", "plus", "point", "police", "policy", "poor", "popular",
        "position", "possible", "post", "power", "practice", "prepare", "present", "pretty", "price", "print",
        "private", "probably", "problem", "process", "produce", "product", "program", "project", "promise", "protect",
        "proud", "provide", "public", "pull", "push", "put", "quality", "question", "quick", "quickly",
        "quiet", "quite", "radio", "rain", "raise", "range", "rate", "rather", "reach", "read",
        "ready", "real", "reality", "realize", "really", "reason", "receive", "recent", "record", "red",
        "reduce", "reflect", "region", "relate", "relax", "release", "remain", "remember", "remove", "repair",
        "repeat", "reply", "report", "request", "require", "research", "reset", "resource", "respect", "respond",
        "response", "rest", "result", "return", "review", "rice", "rich", "ride", "right", "ring",
        "rise", "river", "road", "rock", "role", "room", "round", "route", "rule", "run",
        "safe", "safety", "same", "sample", "saturday", "save", "say", "scale", "school", "science",
        "screen", "search", "season", "seat", "second", "secret", "section", "security", "see", "seem",
        "select", "self", "sell", "send", "sense", "sentence", "serious", "serve", "service", "set",
        "setting", "settings", "seven", "several", "shake", "shape", "share", "she", "shine", "shirt",
        "shoe", "shop", "short", "should", "shoulder", "show", "shut", "side", "sign", "signal",
        "silent", "simple", "simply", "since", "sing", "single", "sister", "sit", "site", "situation",
        "six", "size", "skill", "skin", "sky", "sleep", "slide", "slow", "small", "smart",
        "smile", "smoke", "smooth", "snow", "so", "social", "soft", "software", "solution", "solve",
        "some", "someone", "something", "sometimes", "son", "song", "soon", "sorry", "sort", "sound",
        "source", "south", "space", "speak", "special", "specific", "speech", "speed", "spell", "spend",
        "sport", "spot", "spring", "square", "staff", "stage", "stand", "standard", "star", "start",
        "state", "station", "stay", "step", "stick", "still", "stock", "stop", "store", "story",
        "straight", "strange", "street", "strong", "student", "study", "stuff", "style", "subject", "success",
        "such", "sudden", "sugar", "suggest", "summer", "sun", "sunday", "super", "support", "sure",
        "surface", "surprise", "sweet", "swim", "switch", "system", "table", "take", "talk", "tall",
        "tap", "task", "taste", "tea", "teach", "teacher", "team", "technology", "tell", "ten",
        "term", "test", "text", "than", "thank", "thanks", "their", "them", "theme", "then",
        "there", "these", "they", "thing", "think", "third", "this", "those", "though", "thought",
        "thousand", "three", "through", "throw", "thursday", "ticket", "time", "tired", "title", "today",
        "together", "tomorrow", "tone", "tonight", "too", "tool", "top", "topic", "total", "touch",
        "town", "track", "trade", "train", "training", "travel", "tree", "trip", "trouble", "true",
        "trust", "truth", "try", "tuesday", "turn", "twelve", "twenty", "twice", "two", "type",
        "under", "understand", "unit", "until", "up", "update", "upload", "upon", "us", "use",
        "useful", "user", "usually", "vacation", "value", "various", "version", "very", "video", "view",
        "village", "visit", "voice", "volume", "wait", "wake", "walk", "wall", "want", "war",
        "warm", "wash", "watch", "water", "way", "we", "wear", "weather", "web", "website",
        "wednesday", "week", "weekend", "welcome", "well", "west", "what", "whatever", "when", "where",
        "whether", "which", "while", "white", "who", "whole", "whom", "whose", "why", "wide",
        "wife", "will", "win", "wind", "window", "winter", "wish", "with", "within", "without",
        "woman", "wonder", "wonderful", "word", "work", "worker", "world", "worry", "worth", "would",
        "write", "writer", "wrong", "year", "yellow", "yesterday", "yet", "young", "your", "yourself",
        "zero", "zone", "i", "a", "am", "was", "were", "has", "had", "our",
        "yeah", "yep", "nope", "afternoon", "working", "playing", "eating", "drinking", "sleeping",
        "reading", "learning", "trying", "waiting", "watching", "coming", "making", "getting", "taking", "giving",
        "i'm", "i've", "i'll", "i'd", "you're", "you've", "you'll", "don't", "can't", "won't",
        "didn't", "doesn't", "isn't", "aren't", "wasn't", "weren't", "haven't", "hasn't", "couldn't", "wouldn't",
        "shouldn't", "it's", "that's", "what's", "there's", "here's", "we're", "we've", "we'll", "they're",
        "they've", "they'll"
    )

    private val englishCommonTypos: Map<String, String> = mapOf(
        "teh" to "the",
        "hte" to "the",
        "adn" to "and",
        "nad" to "and",
        "taht" to "that",
        "tath" to "that",
        "waht" to "what",
        "hwat" to "what",
        "wht" to "what",
        "wehn" to "when",
        "whn" to "when",
        "whre" to "where",
        "wher" to "where",
        "yuo" to "you",
        "yuor" to "your",
        "yur" to "your",
        "youre" to "you're",
        "im" to "I'm",
        "ive" to "I've",
        "dont" to "don't",
        "cant" to "can't",
        "wont" to "won't",
        "didnt" to "didn't",
        "doesnt" to "doesn't",
        "isnt" to "isn't",
        "arent" to "aren't",
        "havent" to "haven't",
        "hasnt" to "hasn't",
        "wouldnt" to "wouldn't",
        "couldnt" to "couldn't",
        "shouldnt" to "shouldn't",
        "whats" to "what's",
        "thats" to "that's",
        "theres" to "there's",
        "helo" to "hello",
        "hllo" to "hello",
        "helllo" to "hello",
        "thx" to "thanks",
        "thnks" to "thanks",
        "thnaks" to "thanks",
        "thanx" to "thanks",
        "thnak" to "thank",
        "thnk" to "thank",
        "plz" to "please",
        "pls" to "please",
        "plese" to "please",
        "pleas" to "please",
        "sory" to "sorry",
        "sorrry" to "sorry",
        "godd" to "good",
        "goood" to "good",
        "grate" to "great",
        "goodby" to "goodbye",
        "mornig" to "morning",
        "mroning" to "morning",
        "nigth" to "night",
        "tonigth" to "tonight",
        "tomorow" to "tomorrow",
        "tommorow" to "tomorrow",
        "yestday" to "yesterday",
        "becuase" to "because",
        "becasue" to "because",
        "beacuse" to "because",
        "realy" to "really",
        "relly" to "really",
        "freind" to "friend",
        "frend" to "friend",
        "famly" to "family",
        "famliy" to "family",
        "mesage" to "message",
        "messge" to "message",
        "keybord" to "keyboard",
        "keybaord" to "keyboard",
        "khmre" to "Khmer",
        "recieve" to "receive",
        "beleive" to "believe",
        "seperate" to "separate",
        "definately" to "definitely",
        "occured" to "occurred",
        "untill" to "until",
        "wich" to "which",
        "whcih" to "which",
        "wiht" to "with",
        "wtih" to "with",
        "frmo" to "from",
        "fomr" to "from",
        "jsut" to "just",
        "konw" to "know",
        "knwo" to "know",
        "knoe" to "know",
        "liek" to "like",
        "lvoe" to "love",
        "lov" to "love",
        "maek" to "make",
        "tiem" to "time",
        "todya" to "today",
        "wnat" to "want",
        "watn" to "want",
        "writting" to "writing",
        "writte" to "write",
        "langauge" to "language",
        "englsih" to "english",
        "abotu" to "about",
        "ahve" to "have",
        "alwyas" to "always",
        "beter" to "better",
        "bussiness" to "business",
        "calender" to "calendar",
        "chcek" to "check",
        "clcik" to "click",
        "cna" to "can",
        "comapny" to "company",
        "coudl" to "could",
        "diferent" to "different",
        "enogh" to "enough",
        "evry" to "every",
        "exmaple" to "example",
        "firts" to "first",
        "forgt" to "forget",
        "geting" to "getting",
        "hlep" to "help",
        "hwo" to "how",
        "maby" to "maybe",
        "nevr" to "never",
        "nwo" to "now",
        "opne" to "open",
        "peopel" to "people",
        "phto" to "photo",
        "pohne" to "phone",
        "probaly" to "probably",
        "probly" to "probably",
        "queston" to "question",
        "qucik" to "quick",
        "readey" to "ready",
        "remembr" to "remember",
        "rigth" to "right",
        "scool" to "school",
        "shoudl" to "should",
        "simpel" to "simple",
        "somethign" to "something",
        "sometims" to "sometimes",
        "speling" to "spelling",
        "stroy" to "story",
        "studnt" to "student",
        "sucess" to "success",
        "techer" to "teacher",
        "thnik" to "think",
        "thougth" to "thought",
        "throught" to "through",
        "togther" to "together",
        "undrstand" to "understand",
        "usally" to "usually",
        "vrey" to "very",
        "viedo" to "video",
        "watr" to "water",
        "weathr" to "weather",
        "welcom" to "welcome",
        "woek" to "work",
        "wrok" to "work",
        "wrold" to "world",
        "woudl" to "would",
        "yeas" to "yeah"
    )

    private val englishWordSet: Set<String> by lazy {
        val out = HashSet<String>(englishDictionary.size + 256)
        englishDictionary.forEach { out.add(it.lowercase()) }
        englishCommonTypos.values.forEach { out.add(it.lowercase()) }
        nextWordBigramsEn.forEach { (k, list) ->
            out.add(k.lowercase())
            list.forEach { out.add(it.lowercase()) }
        }
        englishSentenceStarters.forEach { out.add(it.lowercase()) }
        out
    }

    private val khmerWordSet: Set<String> by lazy {
        val out = HashSet<String>(khmerDictionary.size + 128)
        khmerDictionary.forEach { out.add(it) }
        nextWordBigramsKm.forEach { (k, list) ->
            out.add(k)
            list.forEach { out.add(it) }
        }
        khmerSentenceStarters.forEach { out.add(it) }
        out
    }

    @Volatile
    private var fullDictReady: Boolean = false

    @Volatile
    private var fullDictLoading: Boolean = false

    @Volatile
    private var fullDictWords: Array<String> = emptyArray()

    fun isFullEnglishDictionaryReady(): Boolean = fullDictReady

    fun getFullEnglishWordCount(): Int =
        if (fullDictReady) fullDictWords.size else englishDictionary.size

    fun releaseFullEnglishDictionary() {
        if (!fullDictReady || fullDictLoading) return
        fullDictReady = false
        fullDictWords = emptyArray()
    }

    private fun compareIgnoreCase(a: String, b: String): Int {
        val minLen = minOf(a.length, b.length)
        for (i in 0 until minLen) {
            val ca = a[i].lowercaseChar()
            val cb = b[i].lowercaseChar()
            if (ca != cb) return ca.code - cb.code
        }
        return a.length - b.length
    }

    private fun startsWithIgnoreCase(word: String, lowerPrefix: String): Boolean {
        if (word.length < lowerPrefix.length) return false
        for (i in lowerPrefix.indices) {
            if (word[i].lowercaseChar() != lowerPrefix[i]) return false
        }
        return true
    }

    fun ensureFullEnglishDictionaryLoaded(context: Context) {
        if (fullDictReady || fullDictLoading) return
        fullDictLoading = true
        val appCtx = context.applicationContext
        Thread {
            try {
                val rawList = ArrayList<String>(128000)
                var prev: String? = null
                var alreadySorted = true
                appCtx.assets.open("en_us_dict.gz").use { rawIn ->
                    GZIPInputStream(rawIn).use { gzIn ->
                        BufferedReader(InputStreamReader(gzIn, Charsets.UTF_8)).use { reader ->
                            var line = reader.readLine()
                            while (line != null) {
                                val w = line.trim()
                                if (w.isNotEmpty()) {
                                    val prevWord = prev
                                    if (alreadySorted && prevWord != null && compareIgnoreCase(prevWord, w) > 0) {
                                        alreadySorted = false
                                    }
                                    prev = w
                                    rawList.add(w)
                                }
                                line = reader.readLine()
                            }
                        }
                    }
                }
                val arr = rawList.toTypedArray()
                rawList.clear()
                if (!alreadySorted) {
                    arr.sortWith { a, b -> compareIgnoreCase(a, b) }
                }
                fullDictWords = arr
                fullDictReady = true
            } catch (_: Throwable) {
            } finally {
                fullDictLoading = false
            }
        }.apply {
            isDaemon = true
            name = "EnDictLoader"
        }.start()
    }

    private fun binarySearchPrefix(words: Array<String>, lowerPrefix: String): Int {
        var lo = 0
        var hi = words.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (compareIgnoreCase(words[mid], lowerPrefix) < 0) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }
        return lo
    }

    private fun containsExactIgnoreCase(words: Array<String>, lowerWord: String): Boolean {
        var lo = 0
        var hi = words.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val cmp = compareIgnoreCase(words[mid], lowerWord)
            when {
                cmp < 0 -> lo = mid + 1
                cmp > 0 -> hi = mid - 1
                else -> return true
            }
        }
        return false
    }

    private fun collectFullDictFuzzyCandidates(lower: String, maxDist: Int): List<String> {
        if (!fullDictReady || lower.length < 2) return emptyList()
        val words = fullDictWords
        if (words.isEmpty()) return emptyList()
        val results = ArrayList<String>(128)
        val chars = ArrayList<Char>(2)
        chars.add(lower[0])
        if (lower[1] != lower[0]) chars.add(lower[1])
        val minLen = (lower.length - maxDist).coerceAtLeast(2)
        val maxLen = (lower.length + maxDist).coerceAtMost(24)
        for (ch in chars) {
            val prefixStr = ch.toString()
            var idx = binarySearchPrefix(words, prefixStr)
            var scanned = 0
            while (idx < words.size && scanned < 4500) {
                val w = words[idx]
                if (w.isEmpty() || w[0].lowercaseChar() != ch) break
                scanned++
                if (w.length in minLen..maxLen) {
                    results.add(w)
                    if (results.size >= 900) return results
                }
                idx++
            }
        }
        return results
    }

    private fun matchCase(typed: String, replacement: String): String {
        if (typed.isEmpty() || replacement.isEmpty()) return replacement
        if (replacement.any { it in 'A'..'Z' }) return replacement
        if (typed.all { !it.isLetter() || it.isUpperCase() } && typed.any { it.isLetter() }) {
            return replacement.uppercase()
        }
        if (typed[0].isUpperCase()) {
            return replacement[0].uppercaseChar() + replacement.substring(1)
        }
        return replacement
    }

    private fun damerauLevenshtein(a: String, b: String, maxDist: Int = 2): Int {
        val m = a.length
        val n = b.length
        if (kotlin.math.abs(m - n) > maxDist) return maxDist + 1
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxDist) return maxDist + 1
        }
        return dp[m][n]
    }

    fun cleanWordToken(raw: String): String = raw.trim { ch ->
        ch.isWhitespace() ||
            ch == '\u200B' ||
            ch in setOf('?', '!', '.', ',', '។', '៖', 'ៈ', ';', ':', '"', '\'', '(', ')', '[', ']', '{', '}')
    }

    fun isValidLearnableWord(raw: String): Boolean {
        val clean = cleanWordToken(raw)
        if (clean.isEmpty() || clean.length > 24) return false
        if (clean.any { it in '0'..'9' || it.code in 0x17E0..0x17E9 }) return false
        val hasLetter = clean.any { it in 'A'..'Z' || it in 'a'..'z' || it.code in 0x1780..0x17DC }
        if (!hasLetter) return false
        if (clean.length < 2 && clean != "I" && clean != "i" && clean != "a") return false
        return true
    }

    fun isKnownDictionaryWord(raw: String): Boolean {
        val clean = cleanWordToken(raw)
        if (clean.isEmpty()) return false
        val hasEn = clean.any { it in 'A'..'Z' || it in 'a'..'z' }
        val hasKh = clean.any { it.code in 0x1780..0x17DC }
        if (hasKh && khmerWordSet.contains(clean)) return true
        if (hasEn) {
            val lower = clean.lowercase()
            if (englishWordSet.contains(lower)) return true
            if (fullDictReady && containsExactIgnoreCase(fullDictWords, lower)) return true
        }
        return false
    }

    fun autoCorrectEnglishWord(
        word: String,
        customWords: Collection<String> = emptySet(),
        wordFreq: Map<String, Int> = emptyMap()
    ): String? {
        if (word == "i") return "I"
        if (word.length < 2) return null
        if (word.any { it in '0'..'9' }) return null
        val lower = word.lowercase()
        if (customWords.any { it.equals(word, ignoreCase = true) }) return null
        if (englishWordSet.contains(lower) || (fullDictReady && containsExactIgnoreCase(fullDictWords, lower))) return null

        englishCommonTypos[lower]?.let { typoFix ->
            return if (typoFix[0] in 'A'..'Z') typoFix else matchCase(word, typoFix)
        }

        val maxD = if (lower.length <= 4) 1 else 2
        val extraFull = collectFullDictFuzzyCandidates(lower, maxD)
        val seen = HashSet<String>(englishDictionary.size + extraFull.size + 32)
        val pool = ArrayList<String>(englishDictionary.size + extraFull.size + 32)
        for (w in customWords) {
            if (w.any { c -> c in 'a'..'z' || c in 'A'..'Z' } && seen.add(w)) pool.add(w)
        }
        for (w in englishDictionary) if (seen.add(w)) pool.add(w)
        for (w in extraFull) if (seen.add(w)) pool.add(w)

        var bestWord: String? = null
        var bestDist = maxD + 1
        var bestScore = Int.MIN_VALUE

        for (cand in pool) {
            val cLower = cand.lowercase()
            if (cLower == lower) continue
            val d = damerauLevenshtein(lower, cLower, maxD)
            if (d <= maxD) {
                val sameStart = if (cLower.firstOrNull() == lower.firstOrNull()) 25 else 0
                val curatedBonus = if (englishWordSet.contains(cLower)) 15 else 0
                val freqBonus = wordFreq[cand] ?: 0
                val score = sameStart + curatedBonus + freqBonus - d * 40
                if (d < bestDist || (d == bestDist && score > bestScore)) {
                    bestDist = d
                    bestScore = score
                    bestWord = cand
                }
            }
        }
        return bestWord?.let { matchCase(word, it) }
    }

    private val englishSentenceStarters: List<String> = listOf(
        "I", "Hello", "Hi", "Thank", "Please", "How", "What", "We", "You", "The",
        "Good", "Yes", "No", "Sorry", "Can", "It's", "Today", "Let's"
    )

    private val khmerSentenceStarters: List<String> = listOf(
        "សួស្តី", "ខ្ញុំ", "តើ", "បាទ", "ចាស", "សូម", "អរគុណ", "ថ្ងៃនេះ", "យើង", "គាត់", "មិន", "ល្អ"
    )

    private val nextWordBigramsEn: Map<String, List<String>> = mapOf(
        "i" to listOf("am", "have", "will", "want", "need", "think", "like", "love", "can", "would", "know", "was"),
        "i'm" to listOf("good", "fine", "sorry", "here", "ready", "going", "busy", "happy", "working", "tired"),
        "i've" to listOf("been", "got", "had", "seen", "done"),
        "i'll" to listOf("be", "go", "send", "call", "check", "try"),
        "you" to listOf("are", "can", "have", "want", "need", "will", "should", "know", "look", "did"),
        "you're" to listOf("welcome", "right", "amazing", "the", "very", "so", "good"),
        "we" to listOf("are", "can", "will", "have", "need", "should", "want", "went"),
        "they" to listOf("are", "were", "have", "will", "can", "want", "said"),
        "he" to listOf("is", "was", "has", "will", "can", "said", "wants"),
        "she" to listOf("is", "was", "has", "will", "can", "said", "wants"),
        "it" to listOf("is", "was", "will", "works", "takes", "looks", "seems", "depends"),
        "it's" to listOf("ok", "okay", "fine", "good", "great", "time", "not", "a"),
        "that" to listOf("is", "was", "would", "will", "looks", "sounds", "means"),
        "that's" to listOf("great", "good", "true", "fine", "why", "okay", "right"),
        "this" to listOf("is", "morning", "week", "year", "one", "way", "weekend"),
        "there" to listOf("is", "are", "was", "were", "will"),
        "what" to listOf("is", "are", "do", "did", "time", "about", "happened", "a"),
        "how" to listOf("are", "to", "much", "many", "do", "did", "about", "is", "was"),
        "when" to listOf("will", "is", "are", "did", "do", "you", "we"),
        "where" to listOf("are", "is", "did", "do", "can", "we", "you"),
        "why" to listOf("did", "are", "is", "do", "not", "you"),
        "who" to listOf("is", "are", "was", "will", "did", "knows"),
        "hello" to listOf("everyone", "there", "my", "friend", "how"),
        "hi" to listOf("there", "everyone", "how", "my"),
        "thank" to listOf("you", "God", "everyone", "goodness"),
        "thanks" to listOf("for", "a", "so", "very", "again"),
        "good" to listOf("morning", "afternoon", "evening", "night", "luck", "job", "idea", "news"),
        "have" to listOf("a", "to", "been", "you", "some", "fun", "lunch", "dinner"),
        "has" to listOf("been", "to", "a", "the", "not"),
        "had" to listOf("a", "to", "been", "no", "some"),
        "do" to listOf("you", "not", "we", "they", "it", "this", "that"),
        "did" to listOf("you", "not", "they", "it", "we"),
        "don't" to listOf("know", "worry", "want", "have", "think", "forget", "need"),
        "can" to listOf("you", "we", "I", "not", "help", "do", "get", "make"),
        "can't" to listOf("wait", "believe", "find", "do", "help", "go"),
        "will" to listOf("be", "you", "do", "have", "get", "go", "make", "come"),
        "would" to listOf("you", "be", "like", "love", "have"),
        "want" to listOf("to", "a", "some", "you", "me", "more"),
        "need" to listOf("to", "a", "help", "some", "more", "you"),
        "going" to listOf("to", "out", "home", "back", "on"),
        "looking" to listOf("for", "forward", "at", "good", "great"),
        "waiting" to listOf("for", "to", "on", "you"),
        "love" to listOf("you", "this", "it", "to", "my"),
        "like" to listOf("to", "this", "that", "it", "a"),
        "miss" to listOf("you", "it", "my", "home"),
        "sorry" to listOf("for", "to", "about", "I'm", "I"),
        "please" to listOf("help", "wait", "send", "check", "let", "tell", "come", "call"),
        "let" to listOf("me", "us", "know", "go", "see"),
        "let's" to listOf("go", "see", "do", "talk", "meet", "try"),
        "see" to listOf("you", "the", "what", "if", "how"),
        "talk" to listOf("to", "about", "soon", "later"),
        "call" to listOf("me", "you", "back", "later"),
        "send" to listOf("me", "it", "a", "the"),
        "check" to listOf("out", "it", "the", "this", "your"),
        "happy" to listOf("birthday", "new", "to", "for", "with"),
        "welcome" to listOf("to", "back", "home"),
        "in" to listOf("the", "a", "my", "Cambodia", "Phnom", "English", "Khmer"),
        "on" to listOf("the", "my", "your", "time", "Monday", "Friday"),
        "at" to listOf("the", "home", "work", "school", "night"),
        "to" to listOf("the", "be", "do", "go", "get", "make", "see", "you", "my"),
        "for" to listOf("the", "you", "me", "a", "my", "this", "sure"),
        "with" to listOf("you", "me", "the", "my", "us", "this"),
        "from" to listOf("the", "Cambodia", "me", "home", "my"),
        "about" to listOf("the", "it", "this", "that", "you"),
        "the" to listOf("best", "same", "first", "next", "new", "world", "app", "phone", "time", "day"),
        "a" to listOf("lot", "good", "great", "little", "few", "new", "bit"),
        "my" to listOf("friend", "family", "phone", "home", "name", "work", "life"),
        "your" to listOf("name", "phone", "work", "family", "time", "help"),
        "our" to listOf("team", "family", "work", "plan", "app"),
        "very" to listOf("good", "nice", "much", "happy", "well", "important", "fast"),
        "so" to listOf("much", "good", "happy", "sorry", "nice", "fast"),
        "too" to listOf("much", "many", "late", "bad", "hard", "fast"),
        "yes" to listOf("please", "I", "it", "sure", "of"),
        "no" to listOf("problem", "worries", "way", "thanks", "need"),
        "are" to listOf("you", "we", "they", "there", "not", "good", "ok"),
        "is" to listOf("it", "this", "that", "the", "a", "not", "good"),
        "am" to listOf("good", "fine", "here", "going", "working", "ready"),
        "khmer" to listOf("language", "keyboard", "easy", "people", "food")
    )

    private val nextWordBigramsKm: Map<String, List<String>> = mapOf(
        "សួស្តី" to listOf("បង", "អូន", "អ្នក", "ទាំងអស់គ្នា", "មិត្តភក្តិ", "លោកគ្រូ", "អ្នកគ្រូ"),
        "តើ" to listOf("អ្នក", "បង", "អូន", "មាន", "ថ្ងៃនេះ", "ពេលណា", "នៅឯណា", "ធ្វើអ្វី"),
        "អ្នក" to listOf("សុខសប្បាយជាទេ", "នៅឯណា", "ទៅណា", "ធ្វើអ្វី", "ចង់", "អាច"),
        "ខ្ញុំ" to listOf("សូម", "ចង់", "កំពុង", "បាន", "នឹង", "មិន", "ស្រលាញ់", "ទៅ", "នៅ", "មាន"),
        "ខ្ញុំបាទ" to listOf("សូម", "អរគុណ", "ជម្រាបសួរ", "ចង់", "បាន"),
        "នាងខ្ញុំ" to listOf("សូម", "អរគុណ", "ជម្រាបសួរ", "ចង់", "បាន"),
        "យើង" to listOf("នឹង", "ត្រូវ", "អាច", "កំពុង", "ទៅ", "ចង់", "មាន"),
        "គាត់" to listOf("កំពុង", "បាន", "នឹង", "មិន", "ទៅ", "នៅ", "មាន"),
        "គេ" to listOf("កំពុង", "បាន", "នឹង", "មិន", "ទៅ", "មាន"),
        "សូម" to listOf("អរគុណ", "ជួយ", "ទោស", "ស្វាគមន៍", "មេត្តា", "អភ័យទោស", "អញ្ជើញ"),
        "សុំ" to listOf("ទោស", "ជួយ", "សួរ", "មើល", "យក", "ទឹក"),
        "អរគុណ" to listOf("ច្រើន", "បង", "អូន", "អ្នក", "ណាស់", "សម្រាប់"),
        "ជម្រាប" to listOf("សួរ", "លា"),
        "សុខសប្បាយ" to listOf("ជាទេ", "ទេ", "ធម្មតា"),
        "មិន" to listOf("អីទេ", "បាន", "ដឹង", "ចង់", "មាន", "អាច", "ទៅ", "មែនទេ"),
        "កំពុង" to listOf("ធ្វើការ", "រៀន", "ញ៉ាំ", "ទៅ", "មើល", "ដើរ", "និយាយ", "រង់ចាំ"),
        "ចង់" to listOf("ទៅ", "ញ៉ាំ", "ទិញ", "រៀន", "ដឹង", "និយាយ", "ធ្វើ", "ជួប"),
        "ត្រូវ" to listOf("ការ", "ទៅ", "ធ្វើ", "ហើយ", "តែ", "ចាំ"),
        "បាន" to listOf("ហើយ", "ទេ", "មក", "ទៅ", "ឃើញ", "ទទួល"),
        "មាន" to listOf("អ្វី", "ទេ", "ការងារ", "បញ្ហា", "ពេល", "ច្រើន", "លុយ"),
        "ទៅ" to listOf("ផ្ទះ", "ធ្វើការ", "សាលារៀន", "ផ្សារ", "លេង", "ណា", "ជាមួយ"),
        "មក" to listOf("ពី", "ដល់", "លេង", "វិញ", "ទីនេះ", "ផ្ទះ"),
        "នៅ" to listOf("ផ្ទះ", "កន្លែង", "ទីនេះ", "ភ្នំពេញ", "សាលា", "ឯណា"),
        "ធ្វើ" to listOf("ការ", "អ្វី", "បាន", "ល្អ", "ម្ហូប"),
        "ញ៉ាំ" to listOf("បាយ", "អាហារ", "អី", "ហើយនៅ"),
        "និយាយ" to listOf("ជាមួយ", "ពី", "គ្នា", "លេង", "ការពិត"),
        "ល្អ" to listOf("ណាស់", "ហើយ", "ទេ", "ច្រើន"),
        "ថ្ងៃនេះ" to listOf("ខ្ញុំ", "យើង", "មាន", "ការងារ"),
        "ថ្ងៃស្អែក" to listOf("ខ្ញុំ", "យើង", "ជួបគ្នា", "ទៅ"),
        "ពេល" to listOf("នេះ", "ណា", "ព្រឹក", "ល្ងាច", "យប់", "ទំនេរ"),
        "ភាសា" to listOf("ខ្មែរ", "អង់គ្លេស"),
        "ក្តារចុច" to listOf("ខ្មែរ", "ងាយស្រួល"),
        "រីករាយ" to listOf("ថ្ងៃ", "ពេល", "ជាមួយ"),
        "សំណាង" to listOf("ល្អ"),
        "បង" to listOf("សុខសប្បាយជាទេ", "នៅឯណា", "ចង់", "ទៅ"),
        "អូន" to listOf("សុខសប្បាយជាទេ", "នៅឯណា", "ចង់", "ទៅ")
    )

    fun predictNextWords(
        textBeforeCursor: String,
        mode: KeyboardMode,
        customWords: Collection<String> = emptySet(),
        wordFreq: Map<String, Int> = emptyMap(),
        bigramFreq: Map<String, Int> = emptyMap()
    ): List<String> {
        if (mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) return emptyList()
        val isEn = mode == KeyboardMode.ENGLISH
        val currentLine = textBeforeCursor.substringAfterLast('\n')
        val trimmedEnd = currentLine.trimEnd { it.isWhitespace() || it == '\u200B' }
        if (trimmedEnd.isEmpty() || trimmedEnd.last() in setOf('.', '?', '!', '។', '៕', ',', ':', ';', '(', '[', '"', '«')) {
            return emptyList()
        }

        val lastTokenRaw = trimmedEnd.split(Regex("[\\s\\u200B]+")).lastOrNull().orEmpty()
        val prevWord = cleanWordToken(lastTokenRaw)
        if (prevWord.isEmpty() || !isValidLearnableWord(prevWord)) {
            return emptyList()
        }
        val prevLower = prevWord.lowercase()

        val customLowerSet = customWords.map { it.lowercase() }.toHashSet()
        fun isAllowedCandidate(w: String): Boolean {
            val clean = cleanWordToken(w)
            if (clean.isEmpty() || !isValidLearnableWord(clean)) return false
            return customLowerSet.contains(clean.lowercase()) || isKnownDictionaryWord(clean)
        }

        val out = ArrayList<String>(14)
        val seen = HashSet<String>(24)

        fun pushNext(w: String) {
            val clean = w.trim()
            if (clean.isEmpty()) return
            if (seen.add(clean.lowercase())) {
                out.add(clean)
            }
        }

        // 1. User-learned bigram transitions (strictly dictionary or explicitly saved words)
        bigramFreq.entries
            .filter { it.key.startsWith("${prevLower}\t") }
            .sortedByDescending { it.value }
            .map { it.key.substring(prevLower.length + 1) }
            .filter { isAllowedCandidate(it) && !it.equals(prevWord, ignoreCase = true) }
            .forEach(::pushNext)

        // 2. Curated language-specific bigrams
        if (isEn) {
            nextWordBigramsEn[prevLower]?.forEach(::pushNext)
        } else {
            (nextWordBigramsKm[prevWord] ?: nextWordBigramsKm[prevLower])?.forEach(::pushNext)
        }

        // 3. Frequent valid dictionary/saved words (only after a recognized word)
        if (out.isNotEmpty() || isAllowedCandidate(prevWord)) {
            wordFreq.entries
                .filter { (w, c) ->
                    c > 0 &&
                        isAllowedCandidate(w) &&
                        !w.equals(prevWord, ignoreCase = true) &&
                        if (isEn) w.any { it in 'a'..'z' || it in 'A'..'Z' } else w.any { it.code in 0x1780..0x17DC }
                }
                .sortedByDescending { it.value }
                .forEach { pushNext(it.key) }

            customWords
                .filter { w ->
                    isValidLearnableWord(w) &&
                        !w.equals(prevWord, ignoreCase = true) &&
                        if (isEn) w.any { it in 'a'..'z' || it in 'A'..'Z' } else w.any { it.code in 0x1780..0x17DC }
                }
                .forEach(::pushNext)
        }

        return out.take(14)
    }

    fun suggestWords(
        prefix: String,
        mode: KeyboardMode,
        customWords: Collection<String> = emptySet(),
        wordFreq: Map<String, Int> = emptyMap(),
        bigramFreq: Map<String, Int> = emptyMap(),
        textBeforeCursor: String = prefix
    ): List<String> {
        if (mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.EMOJI) return emptyList()
        if (prefix.isEmpty()) {
            return predictNextWords(textBeforeCursor, mode, customWords, wordFreq, bigramFreq)
        }

        val validCustom = customWords.filter { isValidLearnableWord(it) }
        val customSet = validCustom.toHashSet()

        fun rank(candidates: List<String>): List<String> {
            val unique = candidates.distinct()
            val indexMap = HashMap<String, Int>(unique.size)
            unique.forEachIndexed { idx, w -> indexMap[w] = idx }
            return unique.sortedWith(
                compareBy<String> { if (it.length > 18) 1 else 0 }
                    .thenByDescending { if (customSet.contains(it)) 1 else 0 }
                    .thenByDescending { wordFreq[it] ?: 0 }
                    .thenBy { indexMap[it] ?: 0 }
            ).take(18)
        }

        if (mode == KeyboardMode.ENGLISH) {
            if (prefix.any { it in '0'..'9' } && prefix.none { it in 'a'..'z' || it in 'A'..'Z' }) {
                return emptyList()
            }
            val lower = prefix.lowercase()
            val customEn = validCustom.filter { k -> k.any { it in 'a'..'z' || it in 'A'..'Z' } }
            val pool = (customEn + englishDictionary).distinct()
            val out = mutableListOf<String>()
            val seenLower = HashSet<String>(24)

            fun pushUnique(w: String) {
                if (seenLower.add(w.lowercase())) {
                    out.add(w)
                }
            }

            val isKnown = englishWordSet.contains(lower) ||
                (fullDictReady && containsExactIgnoreCase(fullDictWords, lower)) ||
                customEn.any { it.equals(prefix, ignoreCase = true) }
            if (!isKnown && prefix.length >= 2) {
                val typoFix = englishCommonTypos[lower]
                if (typoFix != null) {
                    pushUnique(if (typoFix[0] in 'A'..'Z') typoFix else matchCase(prefix, typoFix))
                } else {
                    val spellFix = autoCorrectEnglishWord(prefix, customEn, wordFreq)
                    if (spellFix != null && !spellFix.equals(prefix, ignoreCase = true)) {
                        pushUnique(spellFix)
                    }
                }
            }

            val curatedPrefix = rank(pool.filter { it.startsWith(prefix, ignoreCase = true) && !it.equals(prefix, ignoreCase = true) })
            curatedPrefix.forEach { pushUnique(matchCase(prefix, it)) }

            if (out.size < 18 && fullDictReady) {
                val words = fullDictWords
                val startIdx = binarySearchPrefix(words, lower)
                val fullMatches = ArrayList<String>(32)
                var scanned = 0
                var i = startIdx
                while (i < words.size && scanned < 1500) {
                    val word = words[i]
                    if (!startsWithIgnoreCase(word, lower)) break
                    scanned++
                    if (!word.equals(lower, ignoreCase = true) &&
                        !seenLower.contains(word.lowercase()) &&
                        word.length <= 18 &&
                        word.all { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' }
                    ) {
                        fullMatches.add(word)
                    }
                    i++
                }
                val sortedFull = fullMatches.sortedWith(
                    compareBy<String> { if (it == it.lowercase()) 0 else 1 }
                        .thenBy { it.length }
                        .thenBy { it.lowercase() }
                )
                for (cand in sortedFull) {
                    pushUnique(matchCase(prefix, cand))
                    if (out.size >= 18) break
                }
            }

            if (out.size < 18 && prefix.length >= 2) {
                val maxD = if (prefix.length <= 4) 1 else 2
                val fuzzyPool = (pool + collectFullDictFuzzyCandidates(lower, maxD)).distinct()
                val fuzzy = fuzzyPool
                    .filter { !it.equals(prefix, ignoreCase = true) && !seenLower.contains(it.lowercase()) }
                    .mapNotNull { w ->
                        val d = damerauLevenshtein(lower, w.lowercase(), maxD)
                        if (d <= maxD) w to d else null
                    }
                    .sortedWith(
                        compareBy<Pair<String, Int>> { it.second }
                            .thenByDescending { wordFreq[it.first] ?: 0 }
                            .thenByDescending { if (englishWordSet.contains(it.first.lowercase())) 1 else 0 }
                    )
                    .map { matchCase(prefix, it.first) }
                for (cand in fuzzy) {
                    pushUnique(cand)
                    if (out.size >= 18) break
                }
            }
            return out.take(18)
        }

        if (prefix.any { it in '0'..'9' || it.code in 0x17E0..0x17E9 } &&
            prefix.none { it.code in 0x1780..0x17DC }
        ) {
            return emptyList()
        }
        val customKh = validCustom.filter { k -> k.any { it.code in 0x1780..0x17DC } }
        val pool = (customKh + khmerDictionary).distinct()
        val matches = pool.filter { it.startsWith(prefix) && it != prefix }
        if (matches.isNotEmpty()) return rank(matches)
        return rank(pool.filter { it.contains(prefix) && it != prefix })
    }
}
