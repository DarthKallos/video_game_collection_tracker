package com.example.cartfolio.lookup

/**
 * Shop titles pack everything into one line: "Super Mario Odyssey - Nintendo Switch",
 * "Halo 3 Limited Edition (Xbox 360) [video game]", "Sony DualShock 4 Controller for PS4".
 * This picks out the name, platform, edition and what kind of thing it is.
 * Anything it misses can be filled in when reviewing the game.
 */
object TitleParser {

    data class Parsed(
        val name: String,
        val platform: String? = null,
        val edition: String? = null,
        val type: String = "Game",
    )

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    private val accessory = rx(
        """\b(?:headsets?|chargers?|charging|adapters?|cables?|memory cards?|cases?|carrying|skins?|stands?|docks?|batter(?:y|ies)|screen protectors?|power supply|remote|grips?)\b""",
    )
    private val controller = rx("""\b(?:controllers?|gamepads?|joy-?cons?|joysticks?|dual ?shock|dual ?sense|arcade stick|steering wheel|zapper|light gun)\b""")
    private val console = rx("""\bconsoles?\b|\b\d+ ?(?:GB|TB)\b.*\bsystem\b|\bhandheld system\b""")

    private val edition = rx(
        """\b((?:collector'?s|limited|special|deluxe|day one|launch|gold|ultimate|complete|legendary|anniversary|definitive|game of the year|goty|steelbook|premium) edition|greatest hits|platinum hits|player'?s choice|nintendo selects|essentials)\b""",
    )
    private val noise = rx(
        """\b(?:brand new|factory sealed|new sealed|sealed|pre-?owned|refurbished|used|video games?|region free|import|physical (?:copy|edition)|standard edition|(?:us|usa|uk|eu|pal|ntsc|japan(?:ese)?) version|free shipping|complete in box|cib)\b""",
    )
    private val makersBefore = rx("""\b(?:for |on )?(?:the )?(?:sony|microsoft|nintendo|sega)?\s*$""")
    private val emptyBrackets = Regex("""[(\[]\s*[-,/|]*\s*[)\]]""")

    fun parse(title: String): Parsed {
        val found = Platforms.find(title)
        val type = when {
            controller.containsMatchIn(title) -> "Controller"
            console.containsMatchIn(title) -> "Console"
            found != null && accessory.containsMatchIn(title) -> "Accessory"
            else -> "Game"
        }
        // A controller or console is named after its platform, so leave those titles whole
        if (type != "Game") return Parsed(tidy(title).ifEmpty { title }, found?.name, null, type)

        var name = title
        var platform = found
        if (found != null) {
            name = without(title, found)
            // "Xbox Series X, Xbox One": the same box works on both, so use the one named first
            while (true) {
                val other = Platforms.find(name)?.takeIf { it.range.first > 0 } ?: break
                if (name.substring(other.range.last + 1).any(Char::isLetterOrDigit)) break
                platform = other
                name = without(name, other)
            }
        }
        val special = edition.find(name)
        if (special != null) name = name.removeRange(special.range)
        name = tidy(name.replace(noise, " "))
        return Parsed(name.ifEmpty { tidy(title) }, platform?.name, special?.value?.trim()?.replaceFirstChar(Char::uppercase))
    }

    private fun without(title: String, platform: Platforms.Found) =
        title.substring(0, platform.range.first).replace(makersBefore, "") + title.substring(platform.range.last + 1)

    private fun tidy(s: String): String {
        var t = s
        repeat(2) { t = t.replace(emptyBrackets, " ") }
        return t.replace(Regex("""\s+"""), " ")
            .replace(Regex("""\s+([,:;])"""), "$1")
            .replace(Regex("""(?:\s*[-–|,/:]\s*){2,}"""), " - ")
            .trim(' ', '-', '–', '|', ',', '/', ':', ';')
    }
}
