package dev.study.arena.battles.internal

import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.monsters.MonsterId

/** Port for battle storage. */
interface BattleRepository {
    suspend fun save(battle: Battle)

    suspend fun find(id: BattleId): Battle?

    /** Atomically moves one QUEUED battle to FIGHTING and returns it; null when the queue is empty. */
    suspend fun claimNext(): Battle?

    /** How many battles each monster has won; monsters without a win are absent. */
    suspend fun winsPerMonster(): Map<MonsterId, Int>
}
