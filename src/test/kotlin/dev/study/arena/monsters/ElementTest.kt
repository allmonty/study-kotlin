package dev.study.arena.monsters

import kotlin.test.Test
import kotlin.test.assertEquals

class ElementTest {
    @Test
    fun `each element is strong against the one it beats and weak against its counter`() {
        Element.entries.forEach { e ->
            assertEquals(1.5, e.multiplierAgainst(e.beats))
            assertEquals(0.5, e.beats.multiplierAgainst(e))
            assertEquals(1.0, e.multiplierAgainst(e))
        }
    }

    @Test
    fun `every element is beaten by exactly one other`() {
        Element.entries.forEach { e -> assertEquals(1, Element.entries.count { it.beats == e }, "$e") }
    }
}
