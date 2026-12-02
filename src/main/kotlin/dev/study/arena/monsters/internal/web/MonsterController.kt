package dev.study.arena.monsters.internal.web

import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.internal.MonsterService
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

data class CreateMonsterRequest(
    val name: String,
)

data class MonsterResponse(
    val id: String,
    val name: String,
    val element: String,
    val hp: Int,
    val attack: Int,
    val defense: Int,
    val speed: Int,
)

fun Monster.toResponse() =
    MonsterResponse(id.toString(), name.value, element.name, stats.hp, stats.attack, stats.defense, stats.speed)

@RestController
@Profile("api")
@RequestMapping("/monsters")
class MonsterController(
    private val monsters: MonsterService,
) {
    @PostMapping
    suspend fun create(
        @RequestBody request: CreateMonsterRequest,
    ): ResponseEntity<MonsterResponse> {
        val name =
            MonsterName.parse(request.name)
                ?: throw ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "name must be 1-${MonsterName.MAX_LENGTH} characters",
                )
        val monster = monsters.spawn(name)
        return ResponseEntity.created(URI("/monsters/${monster.id}")).body(monster.toResponse())
    }

    @GetMapping("/{id}")
    suspend fun get(
        @PathVariable id: UUID,
    ): MonsterResponse =
        monsters.find(MonsterId(id))?.toResponse()
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "no monster $id")
}
