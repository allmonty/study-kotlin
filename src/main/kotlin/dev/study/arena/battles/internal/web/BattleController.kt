package dev.study.arena.battles.internal.web

import dev.study.arena.battles.internal.BattleService
import dev.study.arena.battles.internal.QueueResult
import dev.study.arena.battles.internal.domain.Battle
import dev.study.arena.battles.internal.domain.BattleId
import dev.study.arena.monsters.MonsterId
import org.springframework.context.annotation.Profile
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.net.URI
import java.util.UUID

data class QueueBattleRequest(
    val challengerId: UUID,
    val defenderId: UUID,
)

data class BattleResponse(
    val id: String,
    val challengerId: String,
    val defenderId: String,
    val status: String,
    val winnerId: String?,
    val log: List<String>,
)

fun Battle.toResponse() =
    BattleResponse(
        id = id.toString(),
        challengerId = challengerId.toString(),
        defenderId = defenderId.toString(),
        status = status.name,
        winnerId = winnerId?.toString(),
        log = log,
    )

@RestController
@Profile("api")
@RequestMapping("/battles")
class BattleController(
    private val battles: BattleService,
) {
    @PostMapping
    suspend fun queue(
        @RequestBody request: QueueBattleRequest,
    ): ResponseEntity<BattleResponse> =
        when (val result = battles.queue(MonsterId(request.challengerId), MonsterId(request.defenderId))) {
            is QueueResult.Queued -> {
                ResponseEntity
                    .accepted()
                    .location(URI("/battles/${result.battle.id}"))
                    .body(result.battle.toResponse())
            }

            is QueueResult.UnknownMonster -> {
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "no monster ${result.id}")
            }

            QueueResult.SameMonster -> {
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "a monster cannot fight itself")
            }
        }

    @GetMapping("/{id}")
    suspend fun get(
        @PathVariable id: UUID,
    ): BattleResponse =
        battles.find(BattleId(id))?.toResponse()
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "no battle $id")
}
