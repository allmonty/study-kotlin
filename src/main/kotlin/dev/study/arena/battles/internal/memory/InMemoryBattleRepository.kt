package dev.study.arena.battles.internal.memory

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.battles.internal.domain.BattleStatus
import dev.study.arena.monsters.MonsterId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Repository
import java.util.concurrent.ConcurrentHashMap

@Repository
@Profile("memory")
class InMemoryBattleRepository : BattleRepository {
    private val battles = ConcurrentHashMap<BattleId, Battle>()

    // A coroutine Mutex suspends instead of blocking the thread while it waits.
    private val claimLock = Mutex()

    override suspend fun save(battle: Battle) {
        battles[battle.id] = battle
    }

    override suspend fun find(id: BattleId): Battle? = battles[id]

    override suspend fun claimNext(): Battle? =
        claimLock.withLock {
            battles.values
                .firstOrNull { it.status == BattleStatus.QUEUED }
                ?.copy(status = BattleStatus.FIGHTING)
                ?.also { battles[it.id] = it }
        }

    // groupingBy + eachCount is Clojure's `frequencies`.
    override suspend fun winsPerMonster(): Map<MonsterId, Int> =
        battles.values
            .mapNotNull {
                it.winnerId
            }.groupingBy { it }
            .eachCount()
}
