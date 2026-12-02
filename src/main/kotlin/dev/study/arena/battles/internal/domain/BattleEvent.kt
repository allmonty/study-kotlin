package dev.study.arena.battles.internal.domain

import dev.study.arena.monsters.Monster

/** Closed set of things that can happen in a turn: `when` over it must handle every case, or it won't compile. */
sealed interface BattleEvent {
    val turn: Int

    /** A nested sealed level: every event where one monster swings at another. */
    sealed interface Attack : BattleEvent {
        val attacker: Monster
        val defender: Monster
    }

    /** The last event of every battle. */
    sealed interface Ending : BattleEvent {
        val winner: Monster?
    }

    data class Hit(
        override val turn: Int,
        override val attacker: Monster,
        override val defender: Monster,
        val damage: Int,
        val critical: Boolean,
        val multiplier: Double,
        val hpLeft: Int,
    ) : Attack

    data class Miss(
        override val turn: Int,
        override val attacker: Monster,
        override val defender: Monster,
    ) : Attack

    data class Knockout(
        override val turn: Int,
        override val winner: Monster,
        val loser: Monster,
    ) : Ending

    /** Not an Attack: nobody swings. The fleeing monster loses. */
    data class Flee(
        override val turn: Int,
        val fleer: Monster,
        override val winner: Monster,
    ) : Ending

    data class Draw(
        override val turn: Int,
    ) : Ending {
        override val winner: Monster? get() = null
    }
}

fun BattleEvent.narrate(): String =
    when (this) {
        // Guard condition (Kotlin 2.2): the type check and an extra condition in one branch, like Elixir's `when`.
        is BattleEvent.Hit if critical -> {
            "Turn $turn: ${attacker.name} lands a critical hit on ${defender.name} for $damage!${aftermath()}"
        }

        is BattleEvent.Hit -> {
            "Turn $turn: ${attacker.name} hits ${defender.name} for $damage.${aftermath()}"
        }

        is BattleEvent.Miss -> {
            "Turn $turn: ${attacker.name} attacks ${defender.name} and misses."
        }

        is BattleEvent.Knockout -> {
            "Turn $turn: ${loser.name} is knocked out. ${winner.name} wins!"
        }

        is BattleEvent.Flee -> {
            "Turn $turn: ${fleer.name} runs away. ${winner.name} wins!"
        }

        is BattleEvent.Draw -> {
            "Turn $turn: both monsters are exhausted. It's a draw."
        }
    }

private fun BattleEvent.Hit.aftermath(): String {
    val effect =
        when {
            multiplier > 1 -> " It's strong against ${defender.element}!"
            multiplier < 1 -> " ${defender.name} resists it."
            else -> ""
        }
    return "$effect ${defender.name} has $hpLeft HP left."
}
