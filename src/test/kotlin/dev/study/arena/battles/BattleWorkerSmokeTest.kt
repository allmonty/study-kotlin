package dev.study.arena.battles

import dev.study.arena.battles.internal.BattleService
import dev.study.arena.battles.internal.QueueResult
import dev.study.arena.battles.internal.domain.BattleStatus
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.internal.MonsterRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** One end-to-end check that Spring wires and starts the worker; behaviour is covered by BattleWorkerTest. */
@SpringBootTest(properties = ["app.arena.turn-delay=0ms", "app.arena.poll-interval=10ms"])
class BattleWorkerSmokeTest(
    @Autowired private val battles: BattleService,
    @Autowired private val monsterRepository: MonsterRepository,
) {
    @Test
    fun `workers fight every queued battle to the end`() =
        runBlocking {
            val ids =
                List(10) {
                    val (a, b) = Monster.spawn(MonsterName("A$it")) to Monster.spawn(MonsterName("B$it"))
                    monsterRepository.save(a)
                    monsterRepository.save(b)
                    assertIs<QueueResult.Queued>(battles.queue(a.id, b.id)).battle.id
                }

            val finished =
                withTimeout(10.seconds) {
                    ids.map { id ->
                        var battle = battles.find(id)
                        while (battle?.status != BattleStatus.FINISHED) {
                            delay(10.milliseconds)
                            battle = battles.find(id)
                        }
                        battle
                    }
                }

            finished.forEach { battle ->
                assertTrue(battle.log.isNotEmpty())
                val ending = battle.log.last()
                assertTrue(ending.endsWith("wins!") || ending.endsWith("draw."), ending)
                if (ending.endsWith("wins!")) {
                    assertTrue(battle.winnerId in setOf(battle.challengerId, battle.defenderId))
                }
            }
            assertEquals(10, finished.size)
        }
}
