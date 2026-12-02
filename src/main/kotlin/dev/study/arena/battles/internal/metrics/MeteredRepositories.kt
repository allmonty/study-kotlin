package dev.study.arena.battles.internal.metrics

import dev.study.arena.battles.internal.BattleRepository
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.config.BeanPostProcessor
import org.springframework.stereotype.Component

/**
 * Spring calls a BeanPostProcessor for every bean it creates and uses whatever it returns.
 * Returning a wrapper is how Spring's own proxies (@Transactional, ...) work.
 * ObjectProvider: look the registry up lazily, so this early bean doesn't force the registry to be built early.
 */
@Component
class MeteredRepositories(
    private val registry: ObjectProvider<MeterRegistry>,
) : BeanPostProcessor {
    override fun postProcessAfterInitialization(
        bean: Any,
        beanName: String,
    ): Any = if (bean is BattleRepository) MeteredBattleRepository(bean, registry.getObject()) else bean
}
