package dev.study.arena.battles

import dev.study.arena.battles.internal.BattleService
import dev.study.arena.battles.internal.QueueResult
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.internal.MonsterRepository
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpStatus
import org.springframework.test.web.servlet.assertj.MockMvcTester
import kotlin.test.assertIs

@SpringBootTest(properties = ["app.arena.turn-delay=10ms", "app.arena.poll-interval=10ms"])
@AutoConfigureMockMvc
class LiveBattleTest(
    @Autowired private val mvc: MockMvcTester,
    @Autowired private val battles: BattleService,
    @Autowired private val monsterRepository: MonsterRepository,
) {
    @Test
    fun `streams every turn as an event and ends with the result`() {
        val battleId =
            runBlocking {
                val (a, b) = Monster.spawn(MonsterName("Ember")) to Monster.spawn(MonsterName("Tide"))
                monsterRepository.save(a)
                monsterRepository.save(b)
                assertIs<QueueResult.Queued>(battles.queue(a.id, b.id)).battle.id
            }

        val result = mvc.get().uri("/battles/$battleId/live").exchange()

        assertThat(result).hasStatusOk()
        val body = result.response.contentAsString
        assertThat(body).contains("event:turn")
        assertThat(body.trim().lines().last()).containsAnyOf("wins!", "draw.")
    }

    @Test
    fun `an unknown battle is 404`() {
        assertThat(mvc.get().uri("/battles/00000000-0000-0000-0000-000000000000/live").exchange())
            .hasStatus(HttpStatus.NOT_FOUND)
    }
}
