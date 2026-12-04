package com.khmereasy.keyboard

enum class KeyboardMode {
    KHMER, ENGLISH, SYMBOLS, EMOJI
}

enum class KeyboardTheme(val id: String, val labelKm: String, val swatchHex: String, val borderHex: String) {
    ONEUI_LIGHT("oneui-light", "ពណ៌ស", "#FFFFFF", "#CBD5E1"),
    ONEUI_DARK("oneui-dark", "ពណ៌ខ្មៅ", "#111827", "#475569"),
    ONEUI_BLUE("oneui-blue", "ពណ៌ខៀវ", "#2563EB", "#60A5FA");

    companion object {
        fun fromId(id: String?): KeyboardTheme =
            entries.firstOrNull { it.id == id } ?: ONEUI_LIGHT
    }
}

enum class KeyRole {
    CHARACTER,
    SYMBOLS_TOGGLE,
    EMOJI_TOGGLE,
    LANGUAGE_TOGGLE,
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

    val khmerNumberRow: List<DualFlickKey> = listOf(
        DualFlickKey("n1", "១", "!"),
        DualFlickKey("n2", "២", "ៗ"),
        DualFlickKey("n3", "៣", "ឨ"),
        DualFlickKey("n4", "៤", "៛"),
        DualFlickKey("n5", "៥", "%"),
        DualFlickKey("n6", "៦", "៍"),
        DualFlickKey("n7", "៧", "័"),
        DualFlickKey("n8", "៨", "៏"),
        DualFlickKey("n9", "៩", "៎"),
        DualFlickKey("n0", "០", "៑")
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
            DualFlickKey("kr1_2", "ឺ", "ឹ"),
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

    val symbolRows: List<List<DualFlickKey>> = listOf(
        listOf(
            DualFlickKey("sr1_1", "!", "1"),
            DualFlickKey("sr1_2", "ៗ", "2"),
            DualFlickKey("sr1_3", "ឯ", "3"),
            DualFlickKey("sr1_4", "៛", "4"),
            DualFlickKey("sr1_5", "%", "5"),
            DualFlickKey("sr1_6", "៌", "6"),
            DualFlickKey("sr1_7", "័", "7"),
            DualFlickKey("sr1_8", "៏", "8"),
            DualFlickKey("sr1_9", "៎", "9"),
            DualFlickKey("sr1_10", "៑", "0")
        ),
        listOf(
            DualFlickKey("sr2_1", "&", "១"),
            DualFlickKey("sr2_2", "@", "២"),
            DualFlickKey("sr2_3", "ឥ", "៣"),
            DualFlickKey("sr2_4", "ឬ", "៤"),
            DualFlickKey("sr2_5", "ឫ", "៥"),
            DualFlickKey("sr2_6", "ឮ", "៦"),
            DualFlickKey("sr2_7", "ឧ", "៧"),
            DualFlickKey("sr2_8", "ឦ", "៨"),
            DualFlickKey("sr2_9", "ឱ", "៩"),
            DualFlickKey("sr2_10", "ឲ", "០")
        ),
        listOf(
            DualFlickKey("sr3_1", ".", ";"),
            DualFlickKey("sr3_2", ",", "$"),
            DualFlickKey("sr3_3", "[", "+"),
            DualFlickKey("sr3_4", "]", "-"),
            DualFlickKey("sr3_5", "(", "*"),
            DualFlickKey("sr3_6", ")", "/"),
            DualFlickKey("sr3_7", "ឪ", "ឳ"),
            DualFlickKey("sr3_8", "\"", "'"),
            DualFlickKey("sr3_9", ":", "៖"),
            DualFlickKey("sr3_10", "៕", "ឭ")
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

    fun bottomRow(mode: KeyboardMode): List<DualFlickKey> = listOf(
        DualFlickKey("act_sym", if (mode == KeyboardMode.SYMBOLS) "កខ" else "...", role = KeyRole.SYMBOLS_TOGGLE, weight = 1.1f),
        DualFlickKey("act_emoji", "☺", role = KeyRole.EMOJI_TOGGLE, weight = 0.95f),
        DualFlickKey("act_lang", "🌐", role = KeyRole.LANGUAGE_TOGGLE, weight = 0.95f),
        DualFlickKey("sp_left", "?", if (mode == KeyboardMode.ENGLISH) "!" else "រ៉", role = KeyRole.SPACE_LEFT_PUNCT, weight = 0.85f),
        DualFlickKey("sp_mid", if (mode == KeyboardMode.ENGLISH) "ENGLISH" else "ខ្មែរ", "\u200B", role = KeyRole.SPACE_CENTER, weight = 2.9f),
        DualFlickKey("sp_right", if (mode == KeyboardMode.ENGLISH) "." else "។", if (mode == KeyboardMode.ENGLISH) ":" else "រាំ", role = KeyRole.SPACE_RIGHT_PUNCT, weight = 0.85f),
        DualFlickKey("act_del", "⌫", role = KeyRole.BACKSPACE, weight = 1.2f),
        DualFlickKey("act_enter", "↵", role = KeyRole.ENTER, weight = 1.2f)
    )

    val samsungEmojiCategories: List<EmojiCategory> = listOf(
        EmojiCategory(
            "smileys", "😊", listOf(
                "😀", "😃", "😄", "😁", "😆", "🥹", "😅", "😂", "🤣", "🥲",
                "☺️", "😊", "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘",
                "😗", "😙", "😚", "😋", "😛", "😝", "😜", "🤪", "🤨", "🧐",
                "🤓", "😎", "🥸", "🤩", "🥳", "🙂‍↕️", "🙂‍↔️", "😏", "😒", "😞",
                "😔", "😟", "😕", "🙁", "☹️", "😣", "😖", "😫", "😩", "🥺",
                "😢", "😭", "😤", "😠", "😡", "🤬", "🤯", "😳", "🥵", "🥶",
                "😱", "😨", "😰", "😥", "😓", "🫣", "🤗", "🫡", "🤔", "🫢",
                "🤭", "🤫", "🤥", "😶", "🫥", "😐", "😑", "😬", "🫠", "🙄",
                "😯", "😦", "😧", "😮", "😲", "🥱", "😴", "🤤", "😪", "😵",
                "😵‍💫", "🫨", "🫪", "🤐", "🥴", "🤢", "🤮", "🤧", "😷", "🤒",
                "🤕", "🤑", "🤠", "😈", "👿", "👋", "🤚", "🖐️", "✋", "👌",
                "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘", "🤙", "👈", "👉",
                "👆", "👇", "☝️", "🫵", "👍", "👎", "✊", "👊", "👏", "🙌",
                "🫶", "👐", "🤲", "🤝", "🙏", "💪", "🫂", "🫆"
            )
        ),
        EmojiCategory(
            "animals", "🐶", listOf(
                "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐻‍❄️", "🐨",
                "🐯", "🦁", "🐮", "🐷", "🐸", "🐵", "🙈", "🙉", "🙊", "🐔",
                "🐧", "🐦", "🐦‍⬛", "🐦‍🔥", "🦆", "🦅", "🦉", "🐺", "🐴", "🦄",
                "🫎", "🫏", "🐝", "🦋", "🐢", "🐍", "🦖", "🐙", "🦑", "🪼",
                "🐬", "🐳", "🦈", "🐘", "🦒", "🪽", "🪶", "🦚", "🦜", "🦢",
                "🦩", "🌵", "🌲", "🌳", "🌴", "🪾", "🌱", "🍀", "🍁", "🍄",
                "🍄‍🟫", "💐", "🌷", "🌹", "🪻", "🪷", "🌺", "🌸", "🌻", "🌞",
                "🌙", "⭐", "🌟", "✨", "🔥", "🌈", "☀️", "☁️", "🌧️", "❄️", "🌊"
            )
        ),
        EmojiCategory(
            "food", "🍔", listOf(
                "🍏", "🍎", "🍐", "🍊", "🍋", "🍋‍🟩", "🍌", "🍉", "🍇", "🍓",
                "🫐", "🍒", "🍑", "🥭", "🍍", "🥥", "🥝", "🍅", "🥑", "🫛",
                "🥦", "🌶️", "🌽", "🥕", "🧄", "🧅", "🫚", "🫜", "🥐", "🍞",
                "🧀", "🥚", "🍳", "🥞", "🥓", "🍗", "🍔", "🍟", "🍕", "🥪",
                "🌮", "🌯", "🥗", "🍝", "🍜", "🍲", "🍛", "🍣", "🍱", "🥟",
                "🍤", "🍚", "🎂", "🍰", "🧁", "🍩", "🍪", "🍫", "🍿", "🍯",
                "🥛", "☕", "🍵", "🧃", "🥤", "🧋", "🍺", "🍻", "🥂", "🍷", "🧊"
            )
        ),
        EmojiCategory(
            "activities", "⚽", listOf(
                "⚽", "🏀", "🏈", "⚾", "🎾", "🏐", "🎱", "🏓", "🏸", "🥊",
                "🥋", "🛹", "⛷️", "🏊", "🚴", "🏆", "🥇", "🥈", "🥉", "🏅",
                "🎭", "🎨", "🎬", "🎤", "🎧", "🎼", "🎹", "🥁", "🪇", "🎷",
                "🎸", "🎻", "🪈", "🪉", "🎲", "🎯", "🎮", "🧩", "🪩", "🪅",
                "🎊", "🎉", "🎈", "🎁"
            )
        ),
        EmojiCategory(
            "travel", "✈️", listOf(
                "🚗", "🚕", "🚙", "🚌", "🏎️", "🚓", "🚑", "🚒", "🚚", "🚲",
                "🛵", "🏍️", "🛺", "✈️", "🛫", "🛬", "🚀", "🛸", "🚁", "⛵",
                "🚤", "🚢", "⚓", "🛟", "🗺️", "🗽", "🗼", "🏰", "🏯", "🎡",
                "🏖️", "🏝️", "🌋", "🏔️", "🏕️", "🏠", "🏡", "🏢", "🏥", "🏫",
                "🏛️", "🛕", "🌃", "🏙️", "🌅", "🌇", "🌌", "🌍", "🌎", "🌏"
            )
        ),
        EmojiCategory(
            "objects", "💡", listOf(
                "⌚", "📱", "💻", "⌨️", "🖥️", "📷", "📸", "📹", "📞", "📺",
                "🎙️", "⏰", "📡", "🔋", "🪫", "🔌", "💡", "🔦", "🕯️", "💸",
                "💵", "🪙", "💰", "💳", "🪪", "💎", "🔧", "🔨", "🛠️", "🪏",
                "🧲", "🔮", "🧿", "🪬", "🔭", "🔬", "💊", "🩹", "🔑", "🗝️",
                "🚪", "🛋️", "🛏️", "🧸", "🛍️", "🛒", "🎀", "🪭", "🪮", "✉️",
                "📦", "📊", "📅", "📋", "📚", "📖", "📌", "✂️", "📝", "✏️",
                "🔍", "🔐", "🔒", "🔓"
            )
        ),
        EmojiCategory(
            "symbols", "❤️", listOf(
                "🩷", "❤️", "🧡", "💛", "💚", "🩵", "💙", "💜", "🖤", "🩶",
                "🤍", "🤎", "💔", "❤️‍🔥", "❤️‍🩹", "❣️", "💕", "💞", "💓", "💗",
                "💖", "💘", "💝", "☮️", "☸️", "🪯", "💯", "💢", "❗", "❓",
                "‼️", "⁉️", "⚠️", "♻️", "✅", "🌐", "🛜", "🫟", "🔔", "💬",
                "💭", "➕", "➖", "✖️", "➗", "♾️", "✔️", "🔴", "🟠", "🟡",
                "🟢", "🔵", "🟣", "⚫", "⚪"
            )
        ),
        EmojiCategory(
            "flags", "🇰🇭", listOf(
                "🇰🇭", "🇹🇭", "🇻🇳", "🇱🇦", "🇲🇲", "🇸🇬", "🇲🇾", "🇮🇩", "🇵🇭", "🇧🇳",
                "🇯🇵", "🇰🇷", "🇨🇳", "🇹🇼", "🇭🇰", "🇮🇳", "🇦🇺", "🇺🇸", "🇨🇦", "🇬🇧",
                "🇫🇷", "🇩🇪", "🇮🇹", "🇪🇸", "🇧🇷", "🇪🇺", "🇺🇳", "🏁", "🚩", "🏳️‍🌈"
            )
        )
    )

    val khmerDictionary: List<String> = listOf(
        "សួស្តី", "សុខសប្បាយ", "អរគុណ", "អរគុណច្រើន", "ខ្ញុំ", "អ្នក", "យើង",
        "កម្ពុជា", "ភ្នំពេញ", "សៀមរាប", "ភាសាខ្មែរ", "ក្តារចុច", "ទូរស័ព្ទ",
        "កម្មវិធី", "ស្រលាញ់", "បាទ", "ចាស", "ទេ", "កំពុង", "ធ្វើការ",
        "ប្រទេស", "មិត្តភក្តិ", "គ្រួសារ", "ងាយស្រួល", "ល្អណាស់", "ថ្ងៃនេះ",
        "សំណាងល្អ", "រ៉", "រាំ", "មិនអីទេ"
    )

    fun suggestWords(prefix: String, mode: KeyboardMode, customWords: Set<String> = emptySet()): List<String> {
        if (mode == KeyboardMode.ENGLISH) {
            val pool = (customWords + listOf("Hello", "Khmer", "Easy", "Android", "One UI")).distinct()
            return if (prefix.isEmpty()) pool.take(4)
            else pool.filter { it.startsWith(prefix, ignoreCase = true) }.take(4)
        }
        val pool = (customWords + khmerDictionary).distinct()
        if (prefix.isEmpty()) return pool.take(4)
        return pool.filter { it.startsWith(prefix) && it != prefix }.take(4)
    }
}
