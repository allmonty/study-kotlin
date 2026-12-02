package dev.study.arena.monsters.internal

import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId

/** Port: the core says what it needs; adapters in memory/ and postgres/ provide it. */
interface MonsterRepository {
    suspend fun save(monster: Monster)

    suspend fun find(id: MonsterId): Monster?
}
