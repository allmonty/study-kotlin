package dev.study.arena.battles

import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleEvent
import dev.study.arena.battles.internal.domain.BattleState
import dev.study.arena.battles.internal.domain.BattleStatus
import dev.study.arena.monsters.Element
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.Stats
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class BattleTest {
    private val stats = Stats(hp = 100, attack = 20, defense = 20, speed = 50)
    private val ember = Monster(MonsterId.random(), MonsterName("Ember"), Element.FIRE, stats)
    private val tide = Monster(MonsterId.random(), MonsterName("Tide"), Element.WATER, stats)
    private val queued = Battle.queue(ember.id, tide.id)

    @Test
    fun `turns can only be recorded while the battle is being fought`() {
        assertFailsWith<IllegalStateException> { queued.record(BattleEvent.Miss(1, ember, tide)) }
    }

    @Test
    fun `a knockout finishes the battle with its winner`() {
        val finished = queued.claim().record(BattleEvent.Knockout(1, winner = tide, loser = ember))

        val state = assertIs<BattleState.Finished>(finished.state)
        assertEquals(tide.id, state.winnerId)
        assertEquals(BattleStatus.FINISHED, finished.status)
    }

    @Test
    fun `requeueing forgets the log`() {
        val requeued = queued.claim().record(BattleEvent.Miss(1, ember, tide)).requeue()

        assertEquals(BattleState.Queued, requeued.state)
        assertEquals(emptyList(), requeued.log)
    }
}
