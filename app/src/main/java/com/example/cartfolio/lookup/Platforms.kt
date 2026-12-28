package com.example.cartfolio.lookup

/** The consoles and handhelds the app knows by name, and other ways people and shops write them. */
object Platforms {

    class Platform(val name: String, vararg val aliases: String)

    val all = listOf(
        Platform("Nintendo Switch 2", "Switch 2", "NS2"),
        Platform("Nintendo Switch", "Switch", "NSW"),
        Platform("Wii U"),
        Platform("Wii", "Nintendo Wii"),
        Platform("GameCube", "Game Cube", "NGC", "GCN"),
        Platform("Nintendo 64", "N64"),
        Platform("Super Nintendo", "SNES", "Super Nintendo Entertainment System", "Super Famicom", "Super NES"),
        Platform("Famicom Disk System", "FDS"),
        Platform("NES", "Nintendo Entertainment System", "Famicom"),
        Platform("Nintendo 3DS", "3DS", "New Nintendo 3DS", "2DS"),
        Platform("Nintendo DS", "NDS", "DS"),
        Platform("Game Boy Advance", "GBA", "Gameboy Advance"),
        Platform("Game Boy Color", "GBC", "Gameboy Color"),
        Platform("Game Boy", "Gameboy", "GB"),
        Platform("Virtual Boy"),
        Platform("PlayStation 5", "PS5", "Play Station 5"),
        Platform("PlayStation 4", "PS4", "Play Station 4"),
        Platform("PlayStation 3", "PS3", "Play Station 3"),
        Platform("PlayStation 2", "PS2", "Play Station 2"),
        Platform("PS Vita", "PlayStation Vita", "PSVita", "Vita"),
        Platform("PSP", "PlayStation Portable"),
        Platform("PlayStation", "PS1", "PSX", "PSone", "PlayStation 1", "Play Station"),
        Platform("Xbox Series X|S", "Xbox Series X", "Xbox Series S", "Xbox Series", "XSX"),
        Platform("Xbox One", "XB1", "XBONE"),
        Platform("Xbox 360", "X360"),
        Platform("Xbox", "Original Xbox"),
        Platform("Sega CD", "Mega CD", "Mega-CD"),
        Platform("Sega 32X", "32X"),
        Platform("Genesis / Mega Drive", "Genesis", "Mega Drive", "Megadrive"),
        Platform("Saturn", "Sega Saturn"),
        Platform("Dreamcast", "Sega Dreamcast"),
        Platform("Game Gear", "Gamegear"),
        Platform("Master System", "SMS", "Mark III"),
        Platform("Atari 2600", "VCS"),
        Platform("Atari 5200"),
        Platform("Atari 7800"),
        Platform("Atari Jaguar", "Jaguar"),
        Platform("Atari Lynx", "Lynx"),
        Platform("TurboGrafx-CD", "PC Engine CD", "TurboGrafx CD"),
        Platform("TurboGrafx-16", "PC Engine", "TurboGrafx", "TG16"),
        Platform("Neo Geo CD"),
        Platform("Neo Geo Pocket Color", "Neo Geo Pocket", "NGPC"),
        Platform("Neo Geo", "AES", "NeoGeo"),
        Platform("3DO"),
        Platform("ColecoVision", "Coleco"),
        Platform("Intellivision"),
        Platform("Odyssey 2", "Odyssey2"),
        Platform("Vectrex"),
        Platform("Philips CD-i", "CD-i", "CDi"),
        Platform("PC", "Windows", "PC DVD", "PC CD"),
    )

    private val byName = all.associateBy { it.name }

    /** Every word someone might type for this platform, such as "snes" or "mega" and "drive". */
    fun words(name: String): Set<String> =
        (listOf(name) + byName[name]?.aliases.orEmpty()).flatMap { Words.of(it) }.toSet()

    private val names = all.flatMap { p -> (listOf(p.name) + p.aliases).map { Words.of(it) } }.toSet()

    /** True when the text is a platform and nothing else. */
    fun isName(text: String) = Words.of(text) in names

    class Found(val name: String, val range: IntRange)

    // Short forms that are also ordinary words or letters in a title are left to exact names
    private val ambiguous = setOf("DS", "GB", "Jaguar", "Lynx", "Vita", "Genesis", "Saturn", "Windows", "Coleco", "AES", "VCS", "SMS", "Mark III", "Turbografx")

    private val patterns = all.flatMap { p -> (listOf(p.name) + p.aliases).map { it to p.name } }
        .sortedByDescending { it.first.length }
        .map { (text, name) -> Regex("(?<![\\w-])" + Regex.escape(text) + "(?!\\w)", RegexOption.IGNORE_CASE) to (text to name) }

    /** The platform named in a shop's title, looking from the end because titles usually put it last. */
    fun find(title: String): Found? {
        var best: Found? = null
        for ((pattern, names) in patterns) {
            val (text, name) = names
            val m = pattern.findAll(title).lastOrNull() ?: continue
            // "Saturn" counts in brackets or after a dash, but not in "Moons of Saturn"
            if (text in ambiguous && !title.take(m.range.first).trimEnd().let { it.isNotEmpty() && it.last() in "([-–|,/" }) continue
            // Longer names were tried first, so only replace one with something further along that doesn't overlap
            if (best == null || m.range.first > best.range.last) best = Found(name, m.range)
        }
        return best
    }
}

/** Splits text into plain words, so that searches don't depend on accents, punctuation or numerals. */
object Words {

    private val numerals = mapOf(
        "ii" to "2", "iii" to "3", "iv" to "4", "v" to "5", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9",
        "x" to "10", "xi" to "11", "xii" to "12", "xiii" to "13", "xiv" to "14", "xv" to "15", "xvi" to "16",
    )

    /** "Final Fantasy VII & Friends" -> final, fantasy, 7, and, friends */
    fun of(text: String): List<String> {
        var s = text
        if (s.any { it.code > 127 }) {
            s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        }
        val words = ArrayList<String>()
        val word = StringBuilder()
        fun end() {
            if (word.isEmpty()) return
            val w = word.toString()
            words += numerals[w] ?: w
            word.clear()
        }
        for (c in s) when {
            c.isLetterOrDigit() -> word.append(c.lowercaseChar())
            // "Yoshi's", "R.C." and "Dr." stay in one piece
            c == '\'' || c == '’' || c == '.' -> Unit
            c == '&' -> { end(); words += "and" }
            else -> end()
        }
        end()
        return words
    }
}
