package dev.study.arena.battles.internal.postgres

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.battles.internal.domain.BattleState
import dev.study.arena.battles.internal.domain.BattleStatus
import dev.study.arena.monsters.MonsterId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.util.UUID
import kotlin.jvm.optionals.getOrNull

@Repository
@Profile("postgres")
class JdbcBattleRepository(
    private val jdbc: JdbcClient,
) : BattleRepository {
    override suspend fun save(battle: Battle): Unit =
        withContext(Dispatchers.IO) {
            jdbc
                .sql(
                    """
                    INSERT INTO battles (id, challenger_id, defender_id, status, log, winner_id, failure_reason)
                    VALUES (:id, :challenger, :defender, :status, :log, :winner, :reason)
                    ON CONFLICT (id) DO UPDATE
                    SET status = EXCLUDED.status, log = EXCLUDED.log, winner_id = EXCLUDED.winner_id,
                        failure_reason = EXCLUDED.failure_reason
                    """,
                ).param("id", battle.id.value)
                .param("challenger", battle.challengerId.value)
                .param("defender", battle.defenderId.value)
                .param("status", battle.status.name)
                .param("log", battle.log.toTypedArray())
                .param("winner", battle.winnerId?.value)
                .param("reason", (battle.state as? BattleState.Failed)?.reason)
                .update()
        }

    override suspend fun find(id: BattleId): Battle? =
        withContext(Dispatchers.IO) {
            jdbc
                .sql("SELECT * FROM battles WHERE id = :id")
                .param("id", id.value)
                .query { rs, _ -> rs.toBattle() }
                .optional()
                .getOrNull()
        }

    // SKIP LOCKED: concurrent workers each grab a different row instead of waiting on the same one.
    override suspend fun claimNext(): Battle? =
        withContext(Dispatchers.IO) {
            jdbc
                .sql(
                    """
                    UPDATE battles SET status = 'FIGHTING'
                    WHERE id = (
                        SELECT id FROM battles WHERE status = 'QUEUED'
                        ORDER BY queued_at LIMIT 1
                        FOR UPDATE SKIP LOCKED
                    )
                    RETURNING *
                    """,
                ).query { rs, _ -> rs.toBattle() }
                .optional()
                .getOrNull()
        }
}

// The JDK's ResultSet has no nullability annotations, so every getter returns a platform type: check at the edge.
private fun ResultSet.uuidOrNull(column: String): UUID? = getObject(column, UUID::class.java)

private fun ResultSet.uuid(column: String): UUID = requireNotNull(uuidOrNull(column)) { "$column is null" }

/** `reified`: the type argument survives erasure because the function is inlined at each call site. */
private inline fun <reified E : Enum<E>> ResultSet.enum(column: String): E =
    enumValueOf(requireNotNull(getString(column)))

// The flat row becomes a rich type: the status column picks the state, and only that state's columns are read.
private fun ResultSet.toBattle(): Battle {
    val log = (getArray("log").array as Array<*>).map { it as String }
    val state =
        when (enum<BattleStatus>("status")) {
            BattleStatus.QUEUED -> BattleState.Queued
            BattleStatus.FIGHTING -> BattleState.Fighting(log)
            BattleStatus.FINISHED -> BattleState.Finished(log, uuidOrNull("winner_id")?.let(::MonsterId))
            BattleStatus.FAILED -> BattleState.Failed(log, requireNotNull(getString("failure_reason")))
        }
    return Battle(
        id = BattleId(uuid("id")),
        challengerId = MonsterId(uuid("challenger_id")),
        defenderId = MonsterId(uuid("defender_id")),
        state = state,
    )
}
