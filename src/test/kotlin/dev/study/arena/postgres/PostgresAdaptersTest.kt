package dev.study.arena.postgres

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleEngine
import dev.study.arena.battles.internal.worker.BattleWorker
import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.internal.MonsterRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.context.ActiveProfiles
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** The api role alone, on Postgres: no worker runs, so the test controls every claim. */
@SpringBootTest
@ActiveProfiles("api", "postgres")
@Testcontainers
class PostgresAdaptersTest(
    @Autowired private val monsters: MonsterRepository,
    @Autowired private val battles: BattleRepository,
    @Autowired private val context: ApplicationContext,
    @Autowired private val jdbc: JdbcClient,
) {
    companion object {
        val LEASE = 5.minutes

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18-alpine")
    }

    @Test
    fun `monsters and finished battles round-trip through postgres`() =
        runBlocking {
            val (a, b) = Monster.spawn(MonsterName("Ember")) to Monster.spawn(MonsterName("Tide"))
            monsters.save(a)
            monsters.save(b)
            assertEquals(a, monsters.find(a.id))

            val battle = BattleEngine.fight(a, b, Random(1)).fold(Battle.queue(a.id, b.id), Battle::record)
            battles.save(battle)
            assertEquals(battle, battles.find(battle.id))
        }

    @Test
    fun `concurrent claimers never get the same battle`() =
        runBlocking {
            val (a, b) = Monster.spawn(MonsterName("Ember")) to Monster.spawn(MonsterName("Tide"))
            val queued = List(20) { Battle.queue(a.id, b.id).also { battles.save(it) } }.map { it.id }.toSet()

            val claimed =
                List(8) {
                    async(Dispatchers.IO) { buildList { while (true) add(battles.claimNext(LEASE)?.id ?: break) } }
                }.awaitAll().flatten()

            assertEquals(claimed.size, claimed.toSet().size, "a battle was claimed twice")
            assertTrue(claimed.toSet().containsAll(queued))
        }

    @Test
    fun `a battle whose lease ran out can be claimed again`() =
        runBlocking {
            val (a, b) = Monster.spawn(MonsterName("Ember")) to Monster.spawn(MonsterName("Tide"))
            val stale = Battle.queue(a.id, b.id).also { battles.save(it) }
            assertEquals(stale.id, battles.claimNext(LEASE)?.id)
            assertNull(battles.claimNext(LEASE), "a fresh claim must not be taken over")

            // Pretend the worker that claimed it crashed ten minutes ago.
            jdbc
                .sql(
                    "UPDATE battles SET claimed_at = now() - interval '10 minutes' WHERE id = :id",
                ).param("id", stale.id.value)
                .update()

            assertEquals(stale.id, battles.claimNext(LEASE)?.id)
        }

    @Test
    fun `the api role does not start a battle worker`() {
        assertTrue(context.getBeanNamesForType(BattleWorker::class.java).isEmpty())
    }
}
