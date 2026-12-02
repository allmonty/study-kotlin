package dev.study.arena.battles.internal

import dev.study.arena.battles.Battles
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.Monsters
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
) : Battles {
    suspend fun queue(
        challengerId: MonsterId,
        defenderId: MonsterId,
    ): QueueResult {
        if (challengerId == defenderId) return QueueResult.SameMonster
        // `when` with a subject binding: `missing` is scoped to this expression only.
        return when (val missing = firstMissing(listOf(challengerId, defenderId))) {
            null -> QueueResult.Queued(Battle.queue(challengerId, defenderId).also { battles.save(it) })
            else -> QueueResult.UnknownMonster(missing)
        }
    }

    /**
     * Looks every id up concurrently. `coroutineScope` returns only when all `async` children finish,
     * and if one lookup fails it cancels the others and rethrows: structured fan-out.
     */
    private suspend fun firstMissing(ids: List<MonsterId>): MonsterId? =
        coroutineScope {
            ids
                .map { id -> async { id.takeIf { monsters.find(it) == null } } }
                .awaitAll()
                .firstNotNullOfOrNull { it }
        }

    suspend fun find(id: BattleId): Battle? = battles.find(id)

    override suspend fun winsPerMonster(): Map<MonsterId, Int> = battles.winsPerMonster()
}
