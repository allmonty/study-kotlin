package dev.study.arena.monsters

import java.util.UUID
import kotlin.random.Random
import kotlin.random.nextInt

/** Zero-cost wrapper: compiles to a plain UUID, but the compiler won't let you pass a BattleId here. */
@JvmInline
value class MonsterId(
    val value: UUID,
) {
    override fun toString() = value.toString()

    companion object {
        fun random() = MonsterId(UUID.randomUUID())
    }
}

/** Validated value class: the `init` check runs on every construction, so an invalid name can't exist. */
@JvmInline
value class MonsterName(
    val value: String,
) {
    init {
        require(isValid(value)) { "name must be 1-$MAX_LENGTH characters" }
    }

    override fun toString() = value

    companion object {
        const val MAX_LENGTH = 30

        /** For untrusted input: trims, then returns null instead of throwing when the name is invalid. */
        fun parse(raw: String): MonsterName? = raw.trim().takeIf(::isValid)?.let(::MonsterName)

        private fun isValid(name: String) = name.isNotBlank() && name.length <= MAX_LENGTH
    }
}

/** A cycle of four: every element beats exactly one other and is beaten by exactly one. */
enum class Element {
    FIRE,
    WATER,
    GRASS,
    EARTH,
    ;

    val beats: Element
        get() =
            // One cycle through all four, so each element beats one and is beaten by one.
            when (this) {
                FIRE -> GRASS
                GRASS -> EARTH
                EARTH -> WATER
                WATER -> FIRE
            }

    fun multiplierAgainst(defender: Element): Double =
        when {
            beats == defender -> STRONG
            defender.beats == this -> WEAK
            else -> NEUTRAL
        }

    private companion object {
        const val STRONG = 1.5
        const val WEAK = 0.5
        const val NEUTRAL = 1.0
    }
}

data class Stats(
    val hp: Int,
    val attack: Int,
    val defense: Int,
    val speed: Int,
) {
    init {
        require(hp > 0 && attack > 0 && defense > 0 && speed > 0) { "stats must be positive: $this" }
    }

    companion object {
        private val HP = 80..120
        private val POWER = 10..30
        private val SPEED = 1..100

        fun roll(random: Random) =
            Stats(
                hp = random.nextInt(HP),
                attack = random.nextInt(POWER),
                defense = random.nextInt(POWER),
                speed = random.nextInt(SPEED),
            )
    }
}

data class Monster(
    val id: MonsterId,
    val name: MonsterName,
    val element: Element,
    val stats: Stats,
) {
    companion object {
        fun spawn(
            name: MonsterName,
            random: Random = Random.Default,
        ) = Monster(
            id = MonsterId.random(),
            name = name,
            element = Element.entries.random(random),
            stats = Stats.roll(random),
        )
    }
}
