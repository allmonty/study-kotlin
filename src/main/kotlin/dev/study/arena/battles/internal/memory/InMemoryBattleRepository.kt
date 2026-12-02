package dev.study.arena.battles.internal.memory

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.battles.internal.domain.BattleStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.toJavaDuration

@Repository
@Profile("memory")
class InMemoryBattleRepository(
    // A function as the clock: Spring uses the default, tests pass `{ now }` and move time by hand.
    private val now: () -> Instant = Instant::now,
) : BattleRepository {
    private val battles = ConcurrentHashMap<BattleId, Battle>()
    private val claimedAt = ConcurrentHashMap<BattleId, Instant>()

    // A coroutine Mutex suspends instead of blocking the thread while it waits.
    private val claimLock = Mutex()

    override suspend fun save(battle: Battle) {
        battles[battle.id] = battle
    }

    override suspend fun find(id: BattleId): Battle? = battles[id]

    override suspend fun claimNext(staleAfter: Duration): Battle? =
        claimLock.withLock {
            val now = now()
            val cutoff = now - staleAfter.toJavaDuration()
            battles.values
                .firstOrNull { it.status == BattleStatus.QUEUED || it.isStale(cutoff) }
                ?.requeue() // a re-claimed battle starts over
                ?.copy(status = BattleStatus.FIGHTING)
                ?.also {
                    battles[it.id] = it
                    claimedAt[it.id] = now
                }
        }

    private fun Battle.isStale(cutoff: Instant) =
        status == BattleStatus.FIGHTING && claimedAt[id]?.isBefore(cutoff) == true
}
