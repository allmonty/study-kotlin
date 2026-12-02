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

/**
 * What a battle *is* right now. Each state carries only the data that makes sense for it:
 * a queued battle has no log, only a finished one has a result, only a failed one has a reason.
 * Illegal combinations (QUEUED with a winner, FINISHED with no log) can't even be constructed.
 */
sealed interface BattleState {
    val log: List<String>

    data object Queued : BattleState {
        override val log: List<String> get() = emptyList()
    }

    data class Fighting(
        override val log: List<String> = emptyList(),
    ) : BattleState

    data class Finished(
        override val log: List<String>,
        val winnerId: MonsterId?,
    ) : BattleState

    data class Failed(
        override val log: List<String>,
        val reason: String,
    ) : BattleState
}

/** Immutable: every state change returns a new copy, so a Battle can be shared across coroutines safely. */
data class Battle(
    val id: BattleId,
    val challengerId: MonsterId,
    val defenderId: MonsterId,
    val state: BattleState = BattleState.Queued,
) {
    init {
        require(challengerId != defenderId) { "a monster cannot fight itself" }
    }

    /** The flat label stored in the `status` column and shown over HTTP, derived from the state's type. */
    val status: BattleStatus
        get() =
            when (state) {
                BattleState.Queued -> BattleStatus.QUEUED
                is BattleState.Fighting -> BattleStatus.FIGHTING
                is BattleState.Finished -> BattleStatus.FINISHED
                is BattleState.Failed -> BattleStatus.FAILED
            }

    val log: List<String> get() = state.log

    val winnerId: MonsterId? get() = (state as? BattleState.Finished)?.winnerId

    fun claim(): Battle = copy(state = BattleState.Fighting())

    /** Applies one turn: appends its narration and, on the final event, records the result. */
    fun record(event: BattleEvent): Battle {
        val fighting = checkNotNull(state as? BattleState.Fighting) { "battle $id is not being fought: $state" }
        val log = fighting.log + event.narrate()
        val next =
            when (event) {
                is BattleEvent.Knockout -> BattleState.Finished(log, event.winner.id)
                is BattleEvent.Draw -> BattleState.Finished(log, winnerId = null)
                is BattleEvent.Attack -> BattleState.Fighting(log) // one branch covers the nested sealed group
            }
        return copy(state = next)
    }

    fun fail(reason: String): Battle =
        copy(state = BattleState.Failed(log + "The battle was called off: $reason", reason))

    fun requeue(): Battle = copy(state = BattleState.Queued)

    companion object {
        fun queue(
            challengerId: MonsterId,
            defenderId: MonsterId,
        ) = Battle(BattleId.random(), challengerId, defenderId)
    }
}
