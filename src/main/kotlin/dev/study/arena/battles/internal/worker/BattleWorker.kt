package dev.study.arena.battles.internal.worker

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleEngine
import dev.study.arena.monsters.Monsters
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import org.slf4j.LoggerFactory
import org.springframework.context.SmartLifecycle
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import kotlin.random.Random
import kotlin.time.toKotlinDuration

/**
 * The `worker` role. Runs [ArenaProperties.concurrency] fighter coroutines that pull battles from the queue.
 * Scale inside a process with `concurrency`, across processes by running more `worker` pods.
 */
@Component
@Profile("worker")
class BattleWorker(
    private val battles: BattleRepository,
    private val monsters: Monsters,
    private val properties: ArenaProperties,
    // Default argument: Spring has no Random bean, so it uses the default; tests pass a seeded one.
    private val random: Random = Random.Default,
) : SmartLifecycle {
    private val log = LoggerFactory.getLogger(javaClass)

    // SupervisorJob: one fighter failing does not cancel its siblings.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("battle-worker"))

    @Volatile private var running = false

    override fun start() {
        running = true
        launchIn(scope)
        log.info("battle worker started with {} fighters", properties.concurrency)
    }

    override fun stop() {
        running = false
        // Structured concurrency: cancelling the parent job cancels every fighter; join waits for them to unwind.
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
    }

    override fun isRunning() = running

    /** Launches the fighters as children of [scope]. Tests pass `runTest`'s `backgroundScope` to control time. */
    fun launchIn(scope: CoroutineScope): Job =
        scope.launch {
            // supervisorScope: a failing fighter does not cancel the others (a plain launch parent would).
            supervisorScope {
                repeat(properties.concurrency) { n -> launch(CoroutineName("fighter-$n")) { fightLoop() } }
            }
        }

    private suspend fun fightLoop() {
        while (currentCoroutineContext().isActive) {
            val battle = claimOrNull()
            if (battle == null) {
                delay(properties.pollInterval.toKotlinDuration())
                continue
            }
            fightSafely(battle)
        }
    }

    // Catching Exception also catches CancellationException. ensureActive() rethrows when *we* are being
    // cancelled, so shutdown still works, while any other failure is handled.
    @Suppress("TooGenericExceptionCaught") // a broken claim must not kill the fighter loop
    private suspend fun claimOrNull(): Battle? =
        try {
            battles.claimNext()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            log.warn("claiming a battle failed; retrying after the poll interval", e)
            null
        }

    @Suppress("TooGenericExceptionCaught") // one broken battle must not kill the fighter loop
    private suspend fun fightSafely(battle: Battle) {
        try {
            fight(battle)
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            log.error("battle {} failed", battle.id, e)
        }
    }

    // shortcut: a battle claimed by a worker that dies stays FIGHTING forever; add a lease + requeue when it matters.
    private suspend fun fight(battle: Battle) {
        val challenger = monsters.find(battle.challengerId) ?: error("monster ${battle.challengerId} is gone")
        val defender = monsters.find(battle.defenderId) ?: error("monster ${battle.defenderId} is gone")
        val turnDelay = properties.turnDelay.toKotlinDuration()

        // Sequence can't suspend between items; turning it into a Flow can.
        val events =
            BattleEngine
                .fight(challenger, defender, random)
                .asFlow()
                .onEach { delay(turnDelay) }
                .toList()

        battles.save(battle.finish(events))
        log.info(
            "{} finished battle {} in {} turns",
            currentCoroutineContext()[CoroutineName]?.name,
            battle.id,
            events.last().turn,
        )
    }
}
