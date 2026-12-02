package dev.study.arena.leaderboard

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleEvent
import dev.study.arena.monsters.Element
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.Stats
import dev.study.arena.monsters.internal.MonsterRepository
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.assertj.MockMvcTester

@SpringBootTest
@AutoConfigureMockMvc
class LeaderboardApiTest(
    @Autowired private val mvc: MockMvcTester,
    @Autowired private val monsters: MonsterRepository,
    @Autowired private val battles: BattleRepository,
) {
    private val stats = Stats(hp = 100, attack = 20, defense = 20, speed = 50)

    private fun monster(name: String) =
        Monster(MonsterId.random(), MonsterName(name), Element.FIRE, stats).also { runBlocking { monsters.save(it) } }

    private fun win(
        winner: Monster,
        loser: Monster,
    ) = runBlocking { battles.save(Battle.queue(winner.id, loser.id).record(BattleEvent.Knockout(1, winner, loser))) }

    @Test
    fun `ranks monsters by wins`() {
        val (champ, rookie, loser) = listOf(monster("Champ"), monster("Rookie"), monster("Loser"))
        win(champ, loser)
        win(champ, rookie)
        win(rookie, loser)

        val result = mvc.get().uri("/leaderboard").exchange()

        assertThat(result).hasStatusOk()
        val names = result.response.contentAsString
        assertThat(names.indexOf("Champ")).isLessThan(names.indexOf("Rookie"))
        assertThat(result).bodyJson().extractingPath("$[?(@.name == 'Champ')].wins").isEqualTo(listOf(2))
        assertThat(names).doesNotContain("Loser")
    }
}
