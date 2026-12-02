package dev.study.arena.battles

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleEngine
import dev.study.arena.battles.internal.domain.BattleStatus
import dev.study.arena.battles.internal.memory.InMemoryBattleRepository
import dev.study.arena.battles.internal.worker.ArenaProperties
import dev.study.arena.battles.internal.worker.BattleWorker
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.internal.MonsterService
import dev.study.arena.monsters.internal.memory.InMemoryMonsterRepository
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import java.time.Duration
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The worker on virtual time: `runTest` skips delays, so a 300 ms-per-turn battle runs instantly and exactly.
 * Real adapters (in-memory) instead of mocks, a fixed seed, and no Spring context.
 */
class BattleWorkerTest {
    private val monsterRepository = InMemoryMonsterRepository()
    private val battles = InMemoryBattleRepository()
    private val properties =
        ArenaProperties(
            concurrency = 1,
            turnDelay = Duration.ofMillis(TURN_MS),
            pollInterval = Duration.ofMillis(POLL_MS),
            maxBattleDuration = Duration.ofMinutes(1),
        )
    private val seed = 7

    private fun worker(
        repository: BattleRepository = battles,
        properties: ArenaProperties = this.properties,
    ) = BattleWorker(repository, MonsterService(monsterRepository), properties, Random(seed))

    /** `by real`: implement the interface by forwarding to `real`, overriding only what the test needs. */
    private class FlakyClaims(
        private val real: BattleRepository,
        private var failuresLeft: Int,
    ) : BattleRepository by real {
        override suspend fun claimNext(): Battle? {
            if (failuresLeft-- > 0) error("database unavailable")
            return real.claimNext()
        }
    }

    /** Saves that really suspend, like the JDBC adapter's withContext(IO): they throw if the caller is cancelled. */
    private class SuspendingSaves(
        private val real: BattleRepository,
    ) : BattleRepository by real {
        override suspend fun save(battle: Battle) {
            yield()
            real.save(battle)
        }
    }

    private class CountingClaims(
        private val real: BattleRepository,
    ) : BattleRepository by real {
        var claims = 0

        override suspend fun claimNext(): Battle? = real.claimNext().also { claims++ }
    }

    private suspend fun queueBattle(): Pair<Battle, Int> {
        val (a, b) = Monster.spawn(MonsterName("Ember"), Random(1)) to Monster.spawn(MonsterName("Tide"), Random(2))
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

    @Test
    fun `the log grows turn by turn while the battle is fought`() =
        runTest {
            val (battle, _) = queueBattle()
            worker().launchIn(backgroundScope)

            assertEquals(BattleStatus.FIGHTING, statusAfter(battle, TURN_MS))
            assertEquals(1, battles.find(battle.id)?.log?.size)
        }

    @Test
    fun `a failing claim backs off instead of killing the fighter`() =
        runTest {
            val (battle, events) = queueBattle()
            worker(FlakyClaims(battles, failuresLeft = 1)).launchIn(backgroundScope)

            assertEquals(BattleStatus.QUEUED, statusAfter(battle, 0))
            assertEquals(BattleStatus.FINISHED, statusAfter(battle, POLL_MS + events * TURN_MS))
        }

    @Test
    fun `a battle that cannot be fought ends as FAILED`() =
        runTest {
            val orphan = Battle.queue(MonsterId.random(), MonsterId.random()).also { battles.save(it) }
            worker().launchIn(backgroundScope)

            assertEquals(BattleStatus.FAILED, statusAfter(orphan, 0))
        }

    @Test
    fun `a battle that runs too long is called off as FAILED`() =
        runTest {
            val (battle, _) = queueBattle()
            worker(
                properties = properties.copy(maxBattleDuration = Duration.ofMillis(TURN_MS)),
            ).launchIn(backgroundScope)

            assertEquals(BattleStatus.FAILED, statusAfter(battle, TURN_MS))
            assertContains(
                battles
                    .find(battle.id)
                    ?.log
                    .orEmpty()
                    .last(),
                "it ran longer than 300ms",
            )
        }

    @Test
    fun `an idle worker polls once per interval, however many fighters it has`() =
        runTest {
            val counting = CountingClaims(battles)
            worker(counting, properties.copy(concurrency = 4)).launchIn(backgroundScope)

            testScheduler.advanceTimeBy((10 * POLL_MS).milliseconds)
            testScheduler.runCurrent()

            assertEquals(11, counting.claims) // at 0, 500, ..., 5000 ms
        }

    @Test
    fun `stopping while a claimed battle waits for a fighter hands it back too`() =
        runTest {
            val (first, _) = queueBattle()
            val (waiting, _) = queueBattle()
            val fighters = worker(SuspendingSaves(battles)).launchIn(backgroundScope) // one fighter
            assertEquals(BattleStatus.FIGHTING, statusAfter(first, TURN_MS))
            assertEquals(BattleStatus.FIGHTING, battles.find(waiting.id)?.status) // claimed, parked in send()

            fighters.cancelAndJoin()

            assertEquals(BattleStatus.QUEUED, battles.find(waiting.id)?.status)
        }

    @Test
    fun `stopping mid-battle hands the battle back to the queue`() =
        runTest {
            val (battle, _) = queueBattle()
            val fighters = worker(SuspendingSaves(battles)).launchIn(backgroundScope)
            assertEquals(BattleStatus.FIGHTING, statusAfter(battle, 2 * TURN_MS))

            fighters.cancelAndJoin()

            assertEquals(BattleStatus.QUEUED, battles.find(battle.id)?.status)
        }

    @Test
    fun `the worker fights again after a stop and start`() =
        runBlocking {
            // Spring's lifecycle uses real dispatchers, so this one test runs on real (but zero-delay) time.
            val fast = properties.copy(turnDelay = Duration.ZERO, pollInterval = Duration.ofMillis(5))
            val worker = BattleWorker(battles, MonsterService(monsterRepository), fast, Random(seed))
            worker.start()
            worker.stop()
            assertFalse(worker.isRunning)

            worker.start()
            val (battle, _) = queueBattle()
            try {
                withTimeout(5.seconds) {
                    while (battles.find(battle.id)?.status != BattleStatus.FINISHED) delay(5.milliseconds)
                }
            } finally {
                worker.stop()
            }
        }

    private companion object {
        const val TURN_MS = 300L
        const val POLL_MS = 500L
    }
}
