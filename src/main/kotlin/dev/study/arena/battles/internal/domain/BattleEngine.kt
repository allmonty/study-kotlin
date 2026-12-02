package dev.study.arena.battles.internal.domain

import dev.study.arena.monsters.Monster
import kotlin.random.Random

/** Pure rules: same monsters + same seed = same battle. No I/O, no Spring, no clock. */
object BattleEngine {
    const val MAX_TURNS = 100
    private const val MISS_CHANCE = 0.1
    private const val CRIT_CHANCE = 0.1
    private const val CRIT_MULTIPLIER = 1.5
    private const val FLEE_CHANCE = 0.2
    private const val BADLY_HURT = 0.25

    /** Lazily yields one event per turn, so a caller can pace (or stop) the fight between turns. */
    fun fight(
        challenger: Monster,
        defender: Monster,
        random: Random,
    ): Sequence<BattleEvent> =
        sequence {
            val challengerFirst = challenger.stats.speed >= defender.stats.speed
            val (first, second) = if (challengerFirst) challenger to defender else defender to challenger
            var attacker = Fighter(first, first.stats.hp)
            var target = Fighter(second, second.stats.hp)

            for (turn in 1..MAX_TURNS) {
                if (attacker.badlyHurt && random.nextDouble() < FLEE_CHANCE) {
                    yield(BattleEvent.Flee(turn, fleer = attacker.monster, winner = target.monster))
                    return@sequence
                }
                val event = strike(turn, attacker, target, random)
                yield(event)
                if (event is BattleEvent.Hit) target = target.copy(hp = event.hpLeft)
                if (target.hp == 0) {
                    yield(BattleEvent.Knockout(turn, winner = attacker.monster, loser = target.monster))
                    return@sequence
                }
                attacker = target.also { target = attacker } // swap turns
            }
            yield(BattleEvent.Draw(MAX_TURNS))
        }

    private fun strike(
        turn: Int,
        attacker: Fighter,
        target: Fighter,
        random: Random,
    ): BattleEvent.Attack {
        val (a, d) = attacker.monster to target.monster
        if (random.nextDouble() < MISS_CHANCE) return BattleEvent.Miss(turn, a, d)

        val critical = random.nextDouble() < CRIT_CHANCE
        val multiplier = a.element.multiplierAgainst(d.element)
        val base = a.stats.attack.toDouble() * a.stats.attack / (a.stats.attack + d.stats.defense)
        val damage = (base * multiplier * (if (critical) CRIT_MULTIPLIER else 1.0)).toInt().coerceAtLeast(1)
        val hpLeft = (target.hp - damage).coerceAtLeast(0)
        return BattleEvent.Hit(turn, a, d, damage, critical, multiplier, hpLeft)
    }

    private data class Fighter(
        val monster: Monster,
        val hp: Int,
    ) {
        val badlyHurt get() = hp < monster.stats.hp * BADLY_HURT
    }
}
