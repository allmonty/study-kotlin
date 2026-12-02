package dev.study.arena

import org.junit.jupiter.api.Test
import org.springframework.boot.runApplication
import kotlin.test.assertContains
import kotlin.test.assertFails

class StorageGuardTest {
    @Test
    fun `memory storage refuses to run with only one role`() {
        val error =
            assertFails {
                runApplication<ArenaApplication>("--spring.profiles.active=api,memory", "--server.port=0").close()
            }
        val messages = generateSequence(error) { it.cause }.mapNotNull { it.message }.joinToString()
        assertContains(messages, "memory storage needs the api and worker roles")
    }
}
