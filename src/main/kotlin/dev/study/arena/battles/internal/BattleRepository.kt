package dev.study.arena.battles.internal

import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import kotlin.time.Duration

/** Port for battle storage. */
interface BattleRepository {
    suspend fun save(battle: Battle)

    suspend fun find(id: BattleId): Battle?

    /**
     * Atomically moves one battle to FIGHTING and returns it; null when there is nothing to fight.
     * Takes a QUEUED battle, or a FIGHTING one claimed longer than [staleAfter] ago (its worker crashed).
     */
    suspend fun claimNext(staleAfter: Duration): Battle?
}
