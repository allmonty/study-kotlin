package dev.study.arena.battles.internal.postgres

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.monsters.MonsterId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.util.UUID
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration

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
                    INSERT INTO battles (id, challenger_id, defender_id, status, log, winner_id)
                    VALUES (:id, :challenger, :defender, :status, :log, :winner)
                    ON CONFLICT (id) DO UPDATE
                    SET status = EXCLUDED.status, log = EXCLUDED.log, winner_id = EXCLUDED.winner_id
                    """,
                ).param("id", battle.id.value)
                .param("challenger", battle.challengerId.value)
                .param("defender", battle.defenderId.value)
                .param("status", battle.status.name)
                .param("log", battle.log.toTypedArray())
                .param("winner", battle.winnerId?.value)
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
    // A re-claimed battle starts over (empty log). make_interval: pgjdbc can't bind a Duration, so pass seconds.
    override suspend fun claimNext(staleAfter: Duration): Battle? =
        withContext(Dispatchers.IO) {
            jdbc
                .sql(
                    """
                    UPDATE battles SET status = 'FIGHTING', claimed_at = now(), log = '{}', winner_id = NULL
                    WHERE id = (
                        SELECT id FROM battles
                        WHERE status = 'QUEUED'
                           OR (status = 'FIGHTING' AND claimed_at < now() - make_interval(secs => :staleSeconds))
                        ORDER BY queued_at LIMIT 1
                        FOR UPDATE SKIP LOCKED
                    )
                    RETURNING *
                    """,
                ).param("staleSeconds", staleAfter.inWholeSeconds.toDouble())
                .query { rs, _ -> rs.toBattle() }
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

private fun ResultSet.toBattle() =
    Battle(
        id = BattleId(uuid("id")),
        challengerId = MonsterId(uuid("challenger_id")),
        defenderId = MonsterId(uuid("defender_id")),
        status = enum("status"),
        log = (getArray("log").array as Array<*>).map { it as String },
        winnerId = uuidOrNull("winner_id")?.let(::MonsterId),
    )
