package dev.study.arena.battles

import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleEngine
import dev.study.arena.battles.internal.domain.BattleStatus
import dev.study.arena.battles.internal.memory.InMemoryBattleRepository
import dev.study.arena.battles.internal.worker.ArenaProperties
import dev.study.arena.battles.internal.worker.BattleWorker
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.internal.MonsterService
import dev.study.arena.monsters.internal.memory.InMemoryMonsterRepository
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.time.Duration
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

/**
 * The worker on virtual time: `runTest` skips delays, so a 300 ms-per-turn battle runs instantly and exactly.
 * Real adapters (in-memory) instead of mocks, a fixed seed, and no Spring context.
 */
class BattleWorkerTest {
    private val monsterRepository = InMemoryMonsterRepository()
    private val battles = InMemoryBattleRepository()
    private val properties =
        ArenaProperties(1, turnDelay = Duration.ofMillis(TURN_MS), pollInterval = Duration.ofMillis(POLL_MS))
    private val seed = 7

    private fun worker() = BattleWorker(battles, MonsterService(monsterRepository), properties, Random(seed))

    private suspend fun queueBattle(): Pair<Battle, Int> {
        val (a, b) = Monster.spawn("Ember", Random(1)) to Monster.spawn("Tide", Random(2))
        monsterRepository.save(a)
        monsterRepository.save(b)
        val battle = Battle.queue(a.id, b.id).also { battles.save(it) }
        val events = BattleEngine.fight(a, b, Random(seed)).count()
        return battle to events
    }

    private suspend fun TestScope.statusAfter(
        battle: Battle,
        ms: Long,
    ): BattleStatus? {
        testScheduler.advanceTimeBy(ms.milliseconds)
        testScheduler.runCurrent()
        return battles.find(battle.id)?.status
    }

    @Test
    fun `fights a queued battle at one turn delay per event`() =
        runTest {
            val (battle, events) = queueBattle()
            worker().launchIn(backgroundScope)

            assertEquals(BattleStatus.FIGHTING, statusAfter(battle, 0))
            assertEquals(BattleStatus.FIGHTING, statusAfter(battle, events * TURN_MS - 1))
            assertEquals(BattleStatus.FINISHED, statusAfter(battle, 1))
        }

    private companion object {
        const val TURN_MS = 300L
        const val POLL_MS = 500L
    }
}
