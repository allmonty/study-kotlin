package dev.study.arena.battles

import dev.study.arena.monsters.MonsterId

/** The battles module's public read API: other modules (the leaderboard) see this, never `internal`. */
interface Battles {
    suspend fun winsPerMonster(): Map<MonsterId, Int>
}
