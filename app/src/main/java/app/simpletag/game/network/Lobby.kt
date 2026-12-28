package app.simpletag.game.network

import app.simpletag.game.navigation.EntryValidation
import java.util.UUID
import app.simpletag.game.vision.Profile

internal fun token() = UUID.randomUUID().toString()

internal data class Player(
    val id: String,
    val name: String,
    val bravo: Boolean = false,
    val ready: Boolean = false,
    val profile: Profile? = null
) {
    val registered get() = profile != null
}

internal data class Lobby(
    val code: String,
    val host: String,
    val players: List<Player>,
    val locked: Boolean = false,
    val epoch: Long = 1,
    val instance: String = token().take(8)
) {
    val canStart: Boolean get() = players.size in 2..4 &&
        players.count { it.bravo } in 1..2 && players.count { !it.bravo } in 1..2 &&
        players.all { it.ready && it.registered }

    // Nicknames cannot contain control characters.
    fun encode() = listOf(code, host, epoch, locked, instance).joinToString("\t") +
        players.joinToString("") { "\t${it.id}\t${it.name}\t${it.bravo}\t${it.ready}\t${it.profile?.encode().orEmpty()}" }

    companion object {
        fun decode(fields: List<String>): Lobby {
            val players = fields.drop(5).chunked(5).map {
                require(it[0].length == 36 && EntryValidation.nickname(it[1]) == it[1])
                Player(it[0], it[1], it[2].toBooleanStrict(), it[3].toBooleanStrict(),
                    it[4].takeIf(String::isNotEmpty)?.let(Profile::decode))
            }
            require(players.size in 1..4 && players.distinctBy { it.id }.size == players.size)
            require(players.any { it.id == fields[1] })
            return Lobby(fields[0], fields[1], players, fields[3].toBooleanStrict(), fields[2].toLong(), fields[4])
        }
    }
}

internal data class RoomView(
    val status: String,
    val lobby: Lobby? = null,
    val me: String = "",
    val requests: List<Player> = emptyList(),
    val frozen: Boolean = false,
    val port: Int = 0,
    val ended: Boolean = false,
    val fight: Fight? = null,
    val credential: String? = null
) {
    val hosting get() = lobby?.host == me
}

internal class RoomLifetime {
    private var picking = false
    fun pickerOpened() { picking = true }
    fun pickerReturned() { picking = false }
    fun disconnectOnStop() = !picking
}

internal class CodeLookup(private val code: String) {
    private val matches = mutableSetOf<String>()
    fun found(name: String): Boolean {
        if (!name.startsWith("ST-$code-", ignoreCase = true)) return false
        return matches.add(name)
    }
    fun lost(name: String) { matches.remove(name) }
    val collision get() = matches.size > 1
    val single get() = matches.singleOrNull()
    fun conflicts(instance: String) = matches.any { !it.startsWith("ST-$code-$instance-") }
}
