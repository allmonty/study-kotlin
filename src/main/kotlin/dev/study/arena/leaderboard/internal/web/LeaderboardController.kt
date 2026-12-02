package dev.study.arena.leaderboard.internal.web

import dev.study.arena.battles.Battles
import dev.study.arena.monsters.Monsters
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.springframework.context.annotation.Profile
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

data class LeaderboardEntry(
    val monsterId: String,
    val name: String,
    val wins: Int,
)

/** The `leaderboard` role: reads two other modules only through their public APIs. */
@RestController
@Profile("leaderboard")
class LeaderboardController(
    private val battles: Battles,
    private val monsters: Monsters,
) {
    // shortcut: one lookup per ranked monster (concurrent) and no paging; add a top-N query when it grows.
    @GetMapping("/leaderboard")
    suspend fun leaderboard(): List<LeaderboardEntry> =
        coroutineScope {
            battles
                .winsPerMonster()
                .entries
                .sortedByDescending { it.value }
                .map { (id, wins) ->
                    async { monsters.find(id)?.let { LeaderboardEntry(id.toString(), it.name.value, wins) } }
                }.awaitAll()
                .filterNotNull()
        }
}
