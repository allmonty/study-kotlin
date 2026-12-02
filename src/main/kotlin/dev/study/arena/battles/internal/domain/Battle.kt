package dev.study.arena.battles.internal.domain

import dev.study.arena.monsters.MonsterId
import java.util.UUID

@JvmInline
value class BattleId(
    val value: UUID,
) {
    override fun toString() = value.toString()

    companion object {
        fun random() = BattleId(UUID.randomUUID())
    }
}

enum class BattleStatus { QUEUED, FIGHTING, FINISHED, FAILED }

/** Immutable: every state change returns a new copy, so a Battle can be shared across coroutines safely. */
data class Battle(
    val id: BattleId,
    val challengerId: MonsterId,
    val defenderId: MonsterId,
    val status: BattleStatus = BattleStatus.QUEUED,
    val log: List<String> = emptyList(),
    val winnerId: MonsterId? = null,
) {
    init {
        require(challengerId != defenderId) { "a monster cannot fight itself" }
    }

    fun finish(events: List<BattleEvent>): Battle =
        copy(
            status = BattleStatus.FINISHED,
            log = events.map(BattleEvent::narrate),
            winnerId = (events.lastOrNull() as? BattleEvent.Knockout)?.winner?.id,
        )

    fun fail(reason: String): Battle =
        copy(
            status = BattleStatus.FAILED,
            log =
                log + "The battle was called off: $reason",
        )

    fun requeue(): Battle = copy(status = BattleStatus.QUEUED, log = emptyList(), winnerId = null)

    companion object {
        fun queue(
            challengerId: MonsterId,
            defenderId: MonsterId,
        ) = Battle(BattleId.random(), challengerId, defenderId)
    }
}
