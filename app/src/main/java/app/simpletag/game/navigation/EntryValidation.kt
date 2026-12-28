package app.simpletag.game.navigation

import java.util.Locale

object EntryValidation {
    fun nickname(input: String): String? {
        val name = input.trim()
        val length = name.codePointCount(0, name.length)
        return name.takeIf { length in 1..20 && name.none(Char::isISOControl) }
    }

    fun roomCode(input: String): String? {
        val code = input.trim()
        return code.takeIf {
            it.length == 4 && it.all { char -> char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' }
        }?.uppercase(Locale.ROOT)
    }
}
