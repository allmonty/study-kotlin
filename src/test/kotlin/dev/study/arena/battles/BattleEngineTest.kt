package dev.study.arena.battles

import dev.study.arena.battles.internal.domain.BattleEngine
import dev.study.arena.battles.internal.domain.BattleEvent
import dev.study.arena.monsters.Element
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.Stats
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BattleEngineTest {
    private fun monster(
        name: String,
        element: Element = Element.FIRE,
        stats: Stats = Stats(hp = 100, attack = 20, defense = 20, speed = 50),
    ) = Monster(MonsterId.random(), MonsterName(name), element, stats)

    @Test
    fun `same seed gives the same battle`() {
        val (a, b) = monster("Ember") to monster("Tide", Element.WATER)
        assertEquals(
            BattleEngine.fight(a, b, Random(42)).toList(),
            BattleEngine.fight(a, b, Random(42)).toList(),
        )
    }

    @Test
    fun `every battle ends (knockout, flight or draw) within the turn limit`() {
        repeat(500) { seed ->
            val random = Random(seed)
            val events =
                BattleEngine
                    .fight(
                        Monster.spawn(MonsterName("A"), random),
                        Monster.spawn(MonsterName("B"), random),
                        random,
                    ).toList()
            val last = events.last()
            assertIs<BattleEvent.Ending>(last, "seed $seed ended with $last")
            assertTrue(events.size <= BattleEngine.MAX_TURNS + 1)
        }
    }

    @Test
    fun `the faster monster attacks first`() {
        val slow = monster("Slow", stats = Stats(100, 20, 20, speed = 1))
        val fast = monster("Fast", stats = Stats(100, 20, 20, speed = 99))
        val first = BattleEngine.fight(slow, fast, Random(1)).first()
        assertEquals(fast, assertIs<BattleEvent.Attack>(first).attacker)
    }

    @Test
    fun `element advantage wins most battles between otherwise equal monsters`() {
        val fire = monster("Ember", Element.FIRE)
        val grass = monster("Leafy", Element.GRASS)
        val fireWins =
            (0 until 200).count { seed ->
                val ending = BattleEngine.fight(fire, grass, Random(seed)).last()
                (ending as? BattleEvent.Ending)?.winner == fire
            }
        assertTrue(fireWins > 180, "fire won only $fireWins of 200")
    }

    @Test
    fun `knockout names the monster left standing`() {
        val strong = monster("Strong", stats = Stats(120, 30, 30, 50))
        val weak = monster("Weak", stats = Stats(80, 10, 10, 50))
        val ko = assertIs<BattleEvent.Knockout>(BattleEngine.fight(strong, weak, Random(7)).last())
        assertEquals(strong, ko.winner)
    }

    @Test
    fun `a badly hurt monster sometimes flees and the other one wins`() {
        val flees =
            (0 until 300).mapNotNull { seed ->
                val random = Random(seed)
                BattleEngine
                    .fight(
                        Monster.spawn(MonsterName("A"), random),
                        Monster.spawn(MonsterName("B"), random),
                        random,
                    ).last()
                    as? BattleEvent.Flee
            }
        assertTrue(flees.isNotEmpty(), "no battle ended in a flight")
        flees.forEach { assertNotEquals(it.fleer, it.winner) }
    }
}
