package dev.study.arena.battles

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.memory.InMemoryBattleRepository
import dev.study.arena.battles.internal.metrics.MeteredBattleRepository
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import kotlin.test.assertEquals
import kotlin.test.assertIs

class MeteredBattleRepositoryTest {
    @Test
    fun `times every claim`() =
        runTest {
            val registry = SimpleMeterRegistry()
            val metered = MeteredBattleRepository(InMemoryBattleRepository(), registry)

            metered.claimNext()
            metered.claimNext()

            assertEquals(2, registry.get("arena.claim").timer().count())
        }

    @SpringBootTest
    class Wiring(
        @Autowired private val repository: BattleRepository,
    ) {
        @Test
        fun `the application's battle repository is metered`() {
            assertIs<MeteredBattleRepository>(repository)
        }
    }
}
