package dev.study.arena

import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModules

class ModularityTest {
    @Test
    fun `modules only use each other's top-level package and have no cycles`() {
        ApplicationModules.of(ArenaApplication::class.java).verify()
    }
}
