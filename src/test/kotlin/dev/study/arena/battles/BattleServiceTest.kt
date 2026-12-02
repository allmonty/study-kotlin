package dev.study.arena.battles

import dev.study.arena.battles.internal.BattleService
import dev.study.arena.battles.internal.QueueResult
import dev.study.arena.battles.internal.memory.InMemoryBattleRepository
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.Monsters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds

class BattleServiceTest {
    /** A monsters module that takes 100 ms per lookup, on runTest's virtual clock. */
    private val slowMonsters =
        object : Monsters {
            override suspend fun find(id: MonsterId): Monster {
                delay(LOOKUP_MS.milliseconds)
                return Monster.spawn(MonsterName("Ember"), Random(1)).copy(id = id)
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class) // reading the virtual clock is still marked experimental
    @Test
    fun `looks up both monsters concurrently`() =
        runTest {
            val result =
                BattleService(
                    InMemoryBattleRepository(),
                    slowMonsters,
                ).queue(MonsterId.random(), MonsterId.random())

            assertIs<QueueResult.Queued>(result)
            assertEquals(LOOKUP_MS, testScheduler.currentTime)
        }

    private companion object {
        const val LOOKUP_MS = 100L
    }
}
