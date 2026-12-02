package dev.study.arena.monsters.internal.postgres

import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.Stats
import dev.study.arena.monsters.internal.MonsterRepository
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
class JdbcMonsterRepository(
    private val jdbc: JdbcClient,
) : MonsterRepository {
    // JDBC blocks a thread; Dispatchers.IO is the pool meant for that, so callers' threads stay free.
    override suspend fun save(monster: Monster): Unit =
        withContext(Dispatchers.IO) {
            jdbc
                .sql(
                    """
                    INSERT INTO monsters (id, name, element, hp, attack, defense, speed)
                    VALUES (:id, :name, :element, :hp, :attack, :defense, :speed)
                    """,
                ).param("id", monster.id.value)
                .param("name", monster.name.value)
                .param("element", monster.element.name)
                .param("hp", monster.stats.hp)
                .param("attack", monster.stats.attack)
                .param("defense", monster.stats.defense)
                .param("speed", monster.stats.speed)
                .update()
        }

    override suspend fun find(id: MonsterId): Monster? =
        withContext(Dispatchers.IO) {
            jdbc
                .sql("SELECT * FROM monsters WHERE id = :id")
                .param("id", id.value)
                .query { rs, _ -> rs.toMonster() }
                .optional()
                .getOrNull()
        }
}

// The JDK's ResultSet has no nullability annotations, so every getter returns a platform type: check at the edge.
private fun ResultSet.toMonster() =
    Monster(
        id = MonsterId(requireNotNull(getObject("id", UUID::class.java))),
        name = MonsterName(requireNotNull(getString("name"))),
        element = enum("element"),
        stats = Stats(getInt("hp"), getInt("attack"), getInt("defense"), getInt("speed")),
    )

/** `reified`: the type argument survives erasure because the function is inlined at each call site. */
private inline fun <reified E : Enum<E>> ResultSet.enum(column: String): E =
    enumValueOf(requireNotNull(getString(column)))
