package dev.study.arena.monsters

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
class MonsterApiTest(
    @Autowired private val mvc: MockMvcTester,
) {
    private fun create(body: String) =
        mvc
            .post()
            .uri("/monsters")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .exchange()

    @Test
    fun `creates a monster with rolled stats and fetches it back`() {
        val created = create("""{"name":"Ember"}""")
        assertThat(created).hasStatus(HttpStatus.CREATED)
        assertThat(created).bodyJson().extractingPath("$.name").isEqualTo("Ember")
        val location = created.response.getHeader("Location")!!

        val fetched = mvc.get().uri(location).exchange()
        assertThat(fetched).hasStatusOk()
        assertThat(fetched)
            .bodyJson()
            .extractingPath("$.hp")
            .asNumber()
            .isNotNull()
    }

    @Test
    fun `rejects a blank name`() {
        val result = create("""{"name":"  "}""")
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("name must be 1-30 characters")
    }

    @Test
    fun `rejects a missing name`() {
        assertThat(create("""{}""")).hasStatus(HttpStatus.BAD_REQUEST)
    }

    @Test
    fun `unknown monster is 404`() {
        assertThat(mvc.get().uri("/monsters/00000000-0000-0000-0000-000000000000").exchange())
            .hasStatus(HttpStatus.NOT_FOUND)
    }
}
