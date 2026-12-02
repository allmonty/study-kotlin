package dev.study.arena.battles.internal.postgres

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.battles.internal.domain.BattleStatus
import dev.study.arena.monsters.MonsterId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.util.UUID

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
                .orElse(null)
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
                .orElse(null)
        }
}

private fun ResultSet.uuid(column: String): UUID? = getObject(column, UUID::class.java)

private fun ResultSet.toBattle() =
    Battle(
        id = BattleId(requireNotNull(uuid("id"))),
        challengerId = MonsterId(requireNotNull(uuid("challenger_id"))),
        defenderId = MonsterId(requireNotNull(uuid("defender_id"))),
        status = BattleStatus.valueOf(getString("status")),
        log = (getArray("log").array as Array<*>).map { it as String },
        winnerId = uuid("winner_id")?.let(::MonsterId),
    )
