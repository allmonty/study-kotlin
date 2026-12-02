package dev.study.arena.battles.internal.worker

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** Bound from `app.arena.*` in application.yml; constructor binding makes it immutable after startup. */
@ConfigurationProperties("app.arena")
data class ArenaProperties(
    /** Battles one worker process fights at the same time. */
    val concurrency: Int,
    /** Pause between turns, so a battle takes visible time. */
    val turnDelay: Duration,
    /** How long an idle fighter waits before asking the queue again. */
    val pollInterval: Duration,
    /** A battle still running after this is called off as FAILED, so one stuck battle can't hold a fighter. */
    val maxBattleDuration: Duration,
)
