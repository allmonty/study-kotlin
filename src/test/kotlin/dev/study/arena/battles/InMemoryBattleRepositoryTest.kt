package dev.study.arena.battles

import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.memory.InMemoryBattleRepository
import dev.study.arena.monsters.MonsterId
import kotlinx.coroutines.test.runTest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

class InMemoryBattleRepositoryTest {
    private var now = Instant.parse("2026-01-01T00:00:00Z")
    private val battles = InMemoryBattleRepository(now = { now })

    @Test
    fun `a battle whose lease ran out can be claimed again`() =
        runTest {
            val stale = Battle.queue(MonsterId.random(), MonsterId.random()).also { battles.save(it) }
            assertEquals(stale.id, battles.claimNext(5.minutes)?.id)
            assertNull(battles.claimNext(5.minutes), "a fresh claim must not be taken over")

            now += 10.minutes.toJavaDuration()

            assertEquals(stale.id, battles.claimNext(5.minutes)?.id)
        }
}
