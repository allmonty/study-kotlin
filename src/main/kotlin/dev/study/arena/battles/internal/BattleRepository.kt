package dev.study.arena.battles.internal

import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId

/** Port for battle storage. */
interface BattleRepository {
    suspend fun save(battle: Battle)

    suspend fun find(id: BattleId): Battle?
}
