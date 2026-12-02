package dev.study.arena.battles

import dev.study.arena.battles.internal.domain.BattleEvent
import dev.study.arena.battles.internal.domain.narrate
import dev.study.arena.monsters.Element
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.Stats
import kotlin.test.Test
import kotlin.test.assertEquals

class NarrationTest {
    private val stats = Stats(hp = 100, attack = 20, defense = 20, speed = 50)
    private val ember = Monster(MonsterId.random(), MonsterName("Ember"), Element.FIRE, stats)
    private val leafy = Monster(MonsterId.random(), MonsterName("Leafy"), Element.GRASS, stats)

    private fun hit(critical: Boolean) = BattleEvent.Hit(3, ember, leafy, 15, critical, multiplier = 1.5, hpLeft = 40)

    @Test
    fun `a normal hit`() {
        assertEquals(
            "Turn 3: Ember hits Leafy for 15. It's strong against GRASS! Leafy has 40 HP left.",
            hit(critical = false).narrate(),
        )
    }

    @Test
    fun `a critical hit gets its own line`() {
        assertEquals(
            "Turn 3: Ember lands a critical hit on Leafy for 15! It's strong against GRASS! Leafy has 40 HP left.",
            hit(critical = true).narrate(),
        )
    }
}
