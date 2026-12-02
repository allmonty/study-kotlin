package dev.study.arena.monsters

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MonsterNameTest {
    @Test
    fun `parse trims surrounding whitespace`() {
        assertEquals(MonsterName("Ember"), MonsterName.parse("  Ember "))
    }

    @Test
    fun `parse rejects blank and too long names`() {
        assertNull(MonsterName.parse("   "))
        assertNull(MonsterName.parse("x".repeat(MonsterName.MAX_LENGTH + 1)))
    }

    @Test
    fun `an invalid name cannot be constructed directly either`() {
        assertFailsWith<IllegalArgumentException> { MonsterName("") }
    }
}
