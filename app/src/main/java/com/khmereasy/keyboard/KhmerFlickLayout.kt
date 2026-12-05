package com.khmereasy.keyboard

enum class KeyboardMode {
    KHMER, ENGLISH, SYMBOLS, EMOJI
}

enum class KeyboardTheme(val id: String, val labelKm: String, val swatchHex: String, val borderHex: String) {
    ONEUI_WHITE("oneui-blue", "ពណ៌ស", "#FFFFFF", "#CBD5E1"),
    ONEUI_DARK("oneui-dark", "ពណ៌ខ្មៅ", "#111827", "#475569");

    companion object {
        fun fromId(id: String?): KeyboardTheme = when (id) {
            "oneui-dark" -> ONEUI_DARK
            else -> ONEUI_WHITE
        }
    }
}

enum class KeyboardSoundProfile(val id: String, val labelKm: String, val descKm: String) {
    IOS("ios", "iOS (iPhone)", "សំឡេងចុចដូច iPhone"),
    ONEUI7("oneui7", "One UI 7+", "សំឡេងទន់រលូន One UI 7+"),
    GBOARD("gboard", "Gboard", "សំឡេងស្រាល Google Gboard"),
    SYSTEM("system", "System (ទូរស័ព្ទ)", "សំឡេងដើមទូរស័ព្ទ");

    companion object {
        fun fromId(id: String?): KeyboardSoundProfile =
            entries.firstOrNull { it.id == id } ?: IOS
    }
}

enum class KeyRole {
    CHARACTER,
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
            DualFlickKey("sp_left", "?", if (isEn) "!" else "រ៉", role = KeyRole.SPACE_LEFT_PUNCT, weight = 0.9f),
            DualFlickKey("sp_mid", if (isEn) "Space" else "ដកឃ្លា", "\u200B", role = KeyRole.SPACE_CENTER, weight = 3.65f),
            DualFlickKey("sp_right", if (isEn) "." else "។", if (isEn) ":" else "រាំ", role = KeyRole.SPACE_RIGHT_PUNCT, weight = 0.9f),
            DualFlickKey("act_del", "⌫", role = KeyRole.BACKSPACE, weight = 1.2f),
            DualFlickKey("act_enter", "↵", role = KeyRole.ENTER, weight = 1.2f)
        )
    }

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
        "about", "all", "also", "app", "are", "back", "be", "because", "best", "but",
        "can", "come", "day", "do", "done", "email", "english", "family", "fine", "friend",
        "from", "get", "go", "great", "happy", "have", "help", "here", "home", "how",
        "just", "know", "like", "love", "make", "me", "message", "more", "my", "name",
        "need", "new", "nice", "now", "one", "open", "our", "out", "people", "phone",
        "really", "right", "save", "see", "send", "so", "some", "soon", "start", "sure",
        "take", "talk", "tell", "thank", "there", "they", "think", "this", "time", "today",
        "tomorrow", "up", "use", "very", "want", "way", "we", "well", "what", "when",
        "where", "who", "why", "will", "with", "work", "world", "would", "year", "your"
    )

    fun suggestWords(
        prefix: String,
        mode: KeyboardMode,
        customWords: Set<String> = emptySet(),
        wordFreq: Map<String, Int> = emptyMap()
    ): List<String> {
        if (prefix.isEmpty()) return emptyList()

        fun rank(candidates: List<String>): List<String> {
            val unique = candidates.distinct()
            val indexMap = HashMap<String, Int>(unique.size)
            unique.forEachIndexed { idx, w -> indexMap[w] = idx }
            return unique.sortedWith(
                compareByDescending<String> { if (customWords.contains(it)) 1 else 0 }
                    .thenByDescending { wordFreq[it] ?: 0 }
                    .thenBy { indexMap[it] ?: 0 }
            ).take(4)
        }

        if (mode == KeyboardMode.ENGLISH) {
            val freqKeys = wordFreq.keys.filter { k -> k.any { it in 'a'..'z' || it in 'A'..'Z' } }
            val pool = (customWords.toList() + freqKeys + englishDictionary).distinct()
            val prefixMatches = pool.filter { it.startsWith(prefix, ignoreCase = true) && !it.equals(prefix, ignoreCase = true) }
            if (prefixMatches.isNotEmpty()) return rank(prefixMatches)
            return rank(pool.filter { it.contains(prefix, ignoreCase = true) && !it.equals(prefix, ignoreCase = true) })
        }

        val freqKhKeys = wordFreq.keys.filter { k -> k.none { it in 'a'..'z' || it in 'A'..'Z' } }
        val pool = (customWords.toList() + freqKhKeys + khmerDictionary).distinct()
        val matches = pool.filter { it.startsWith(prefix) && it != prefix }
        if (matches.isNotEmpty()) return rank(matches)
        return rank(pool.filter { it.contains(prefix) && it != prefix })
    }
}
