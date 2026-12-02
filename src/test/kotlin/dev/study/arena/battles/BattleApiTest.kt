package dev.study.arena.battles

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
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.assertj.MockMvcTester

@SpringBootTest
@AutoConfigureMockMvc
class BattleApiTest(
    @Autowired private val mvc: MockMvcTester,
    @Autowired private val monsterRepository: MonsterRepository,
) {
    private fun saved(name: String) =
        Monster.spawn(MonsterName(name)).also { runBlocking { monsterRepository.save(it) } }

    private fun queue(
        challenger: Any,
        defender: Any,
    ) = mvc
        .post()
        .uri("/battles")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""{"challengerId":"$challenger","defenderId":"$defender"}""")
        .exchange()

    @Test
    fun `queues a battle between two monsters`() {
        val result = queue(saved("Ember").id, saved("Tide").id)
        assertThat(result).hasStatus(HttpStatus.ACCEPTED)
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("QUEUED")

        val location = result.response.getHeader("Location")!!
        assertThat(mvc.get().uri(location).exchange()).hasStatusOk()
    }

    @Test
    fun `rejects an unknown monster`() {
        assertThat(queue(saved("Ember").id, "00000000-0000-0000-0000-000000000000"))
            .hasStatus(HttpStatus.BAD_REQUEST)
    }

    @Test
    fun `rejects a monster fighting itself`() {
        val ember = saved("Ember").id
        val result = queue(ember, ember)
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("a monster cannot fight itself")
    }

    @Test
    fun `unknown battle is 404`() {
        assertThat(mvc.get().uri("/battles/00000000-0000-0000-0000-000000000000").exchange())
            .hasStatus(HttpStatus.NOT_FOUND)
    }
}
