package dev.study.arena.battles.internal.domain

import dev.study.arena.monsters.Monster

/** Closed set of things that can happen in a turn: `when` over it must handle every case, or it won't compile. */
sealed interface BattleEvent {
    val turn: Int

    data class Hit(
        override val turn: Int,
        val attacker: Monster,
        val defender: Monster,
        val damage: Int,
        val critical: Boolean,
        val multiplier: Double,
        val hpLeft: Int,
    ) : BattleEvent

    data class Miss(
        override val turn: Int,
        val attacker: Monster,
        val defender: Monster,
    ) : BattleEvent

    data class Knockout(
        override val turn: Int,
        val winner: Monster,
        val loser: Monster,
    ) : BattleEvent

    data class Draw(
        override val turn: Int,
    ) : BattleEvent
}

fun BattleEvent.narrate(): String =
    when (this) {
        is BattleEvent.Hit -> {
            val crit = if (critical) " Critical hit!" else ""
            val effect =
                when {
                    multiplier > 1 -> " It's strong against ${defender.element}!"
                    multiplier < 1 -> " ${defender.name} resists it."
                    else -> ""
                }
            "Turn $turn: ${attacker.name} hits ${defender.name} for $damage.$crit$effect ${defender.name} has $hpLeft HP left."
        }

        is BattleEvent.Miss -> {
            "Turn $turn: ${attacker.name} attacks ${defender.name} and misses."
        }

        is BattleEvent.Knockout -> {
            "Turn $turn: ${loser.name} is knocked out. ${winner.name} wins!"
        }

        is BattleEvent.Draw -> {
            "Turn $turn: both monsters are exhausted. It's a draw."
        }
    }
