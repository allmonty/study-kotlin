package dev.study.arena

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.runApplication
import kotlin.test.assertContains
import kotlin.test.assertFails

class StorageGuardTest {
    @ParameterizedTest
    @ValueSource(strings = ["api,memory", "worker,memory", "memory"])
    fun `memory storage refuses to run without both roles`(profiles: String) {
        val error =
            assertFails {
                runApplication<ArenaApplication>("--spring.profiles.active=$profiles", "--server.port=0").close()
            }
        val messages = generateSequence(error) { it.cause }.mapNotNull { it.message }.joinToString()
        assertContains(messages, "memory storage needs the api and worker roles")
    }
}
