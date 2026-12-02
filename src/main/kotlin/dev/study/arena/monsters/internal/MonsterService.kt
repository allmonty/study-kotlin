package dev.study.arena.monsters.internal

import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.MonsterName
import dev.study.arena.monsters.Monsters
import org.springframework.stereotype.Service

@Service
class MonsterService(
    private val repository: MonsterRepository,
) : Monsters {
    suspend fun spawn(name: MonsterName): Monster = Monster.spawn(name).also { repository.save(it) }

    override suspend fun find(id: MonsterId): Monster? = repository.find(id)
}
