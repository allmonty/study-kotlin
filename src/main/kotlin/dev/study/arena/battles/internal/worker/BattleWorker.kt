package dev.study.arena.battles.internal.worker

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleEngine
import dev.study.arena.monsters.Monsters
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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

    // A fresh scope per start(): a cancelled scope can't launch anything, so reusing one would make restarts silent.
    @Volatile private var scope: CoroutineScope? = null

    override fun start() {
        // SupervisorJob: one fighter failing does not cancel its siblings.
        scope =
            CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("battle-worker")).also { launchIn(it) }
        log.info("battle worker started with {} fighters", properties.concurrency)
    }

    override fun stop() {
        // Structured concurrency: cancelling the parent job cancels every fighter; join waits for them to unwind.
        scope?.let { runBlocking { it.coroutineContext.job.cancelAndJoin() } }
        scope = null
    }

    override fun isRunning() = scope?.isActive == true

    /** Launches the fighters as children of [scope]. Tests pass `runTest`'s `backgroundScope` to control time. */
    fun launchIn(scope: CoroutineScope): Job =
        scope.launch {
            // supervisorScope: a failing fighter does not cancel the others (a plain launch parent would).
            supervisorScope {
                repeat(properties.concurrency) { n -> launch(CoroutineName("fighter-$n")) { fightLoop() } }
            }
        }

    // Catching Exception also catches CancellationException. ensureActive() rethrows when *we* are being
    // cancelled, so shutdown still works, while any other failure (e.g. the database is down) is retried.
    @Suppress("TooGenericExceptionCaught") // nothing restarts a coroutine, so no single step may end the loop
    private suspend fun fightLoop() {
        val pollInterval = properties.pollInterval.toKotlinDuration()
        while (currentCoroutineContext().isActive) {
            try {
                val battle = battles.claimNext()
                if (battle == null) delay(pollInterval) else fightSafely(battle)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                log.warn("worker step failed; retrying after the poll interval", e)
                delay(pollInterval)
            }
        }
    }

    private val maxBattleDuration = properties.maxBattleDuration.toKotlinDuration()

    @Suppress("TooGenericExceptionCaught") // one broken battle must not kill the fighter loop
    private suspend fun fightSafely(battle: Battle) {
        try {
            // Throws TimeoutCancellationException, a CancellationException, but *we* are still active,
            // so the isActive check below treats it as an ordinary failure instead of a shutdown.
            withTimeout(maxBattleDuration) { fight(battle) }
        } catch (e: Exception) {
            if (!currentCoroutineContext().isActive) {
                // Shutting down mid-battle: hand it back so another worker fights it. The coroutine is already
                // cancelled, so any suspending call would throw at once; NonCancellable lets this one save run.
                withContext(NonCancellable) { battles.save(battle.requeue()) }
                throw e
            }
            log.error("battle {} failed", battle.id, e)
            val reason =
                when (e) {
                    is TimeoutCancellationException -> "it ran longer than $maxBattleDuration"
                    else -> e.message ?: e.javaClass.simpleName
                }
            battles.save(battle.fail(reason))
        }
    }

    // shortcut: a battle claimed by a worker that crashes (no clean stop) stays FIGHTING; add a lease when it matters.
    private suspend fun fight(battle: Battle) {
        val challenger = monsters.find(battle.challengerId) ?: error("monster ${battle.challengerId} is gone")
        val defender = monsters.find(battle.defenderId) ?: error("monster ${battle.defenderId} is gone")
        val turnDelay = properties.turnDelay.toKotlinDuration()

        // The pure engine yields events; the Flow adds the effects: pace each turn, fold it into the battle, save.
        val finished =
            BattleEngine
                .fight(challenger, defender, random)
                .asFlow()
                .onEach { delay(turnDelay) }
                .runningFold(battle, Battle::record) // like Clojure's `reductions`: emits every intermediate state
                .drop(1) // the initial, unchanged battle
                // shortcut: one write per turn so pollers see the fight unfold; batch if the DB becomes a bottleneck.
                .onEach { battles.save(it) }
                .last()

        log.info(
            "{} finished battle {} after {} events",
            currentCoroutineContext()[CoroutineName]?.name,
            battle.id,
            finished.log.size,
        )
    }
}
