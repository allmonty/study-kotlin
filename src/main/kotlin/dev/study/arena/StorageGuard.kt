package dev.study.arena

import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles

/**
 * In-memory storage lives inside one JVM, so both roles must share the process:
 * an api-only process would queue battles that no worker ever sees.
 */
@Configuration
@Profile("memory")
class StorageGuard(
    env: Environment,
) {
    init {
        val api = env.acceptsProfiles(Profiles.of("api"))
        val worker = env.acceptsProfiles(Profiles.of("worker"))
        check(api && worker) {
            "memory storage needs the api and worker roles in the same process; use the postgres profile to split them"
        }
    }
}
