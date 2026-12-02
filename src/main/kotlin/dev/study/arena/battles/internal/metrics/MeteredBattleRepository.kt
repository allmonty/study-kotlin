package dev.study.arena.battles.internal.metrics

import dev.study.arena.battles.internal.BattleRepository
import dev.study.arena.battles.internal.domain.Battle
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer

/**
 * Decorator by delegation: `by inner` forwards every BattleRepository method to [inner],
 * so only the one method we care about is written out. In Java this is a class full of forwarding methods.
 */
class MeteredBattleRepository(
    private val inner: BattleRepository,
    private val registry: MeterRegistry,
) : BattleRepository by inner {
    private val claims = Timer.builder("arena.claim").description("time to claim the next battle").register(registry)

    // Timer.record takes a plain (non-suspending) lambda, so measure with a Sample around the suspend call.
    override suspend fun claimNext(): Battle? {
        val sample = Timer.start(registry)
        try {
            return inner.claimNext()
        } finally {
            sample.stop(claims)
        }
    }
}
