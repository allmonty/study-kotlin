package dev.study.arena.battles.internal

import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.Monsters
import org.springframework.stereotype.Service

/** Expected failures are values, not exceptions: callers must handle every case. */
sealed interface QueueResult {
    data class Queued(
        val battle: Battle,
    ) : QueueResult

    data class UnknownMonster(
        val id: MonsterId,
    ) : QueueResult

    data object SameMonster : QueueResult
}

@Service
class BattleService(
    private val battles: BattleRepository,
    private val monsters: Monsters,
) {
    suspend fun queue(
        challengerId: MonsterId,
        defenderId: MonsterId,
    ): QueueResult {
        if (challengerId == defenderId) return QueueResult.SameMonster
        val missing = listOf(challengerId, defenderId).firstOrNull { monsters.find(it) == null }

        return missing?.let(QueueResult::UnknownMonster)
            ?: Battle.queue(challengerId, defenderId).also { battles.save(it) }.let(QueueResult::Queued)
    }

    suspend fun find(id: BattleId): Battle? = battles.find(id)
}
