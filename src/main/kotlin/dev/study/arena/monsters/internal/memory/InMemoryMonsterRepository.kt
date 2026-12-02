package dev.study.arena.monsters.internal.memory

import dev.study.arena.monsters.Monster
import dev.study.arena.monsters.MonsterId
import dev.study.arena.monsters.internal.MonsterRepository
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Repository
import java.util.concurrent.ConcurrentHashMap

@Repository
@Profile("memory")
class InMemoryMonsterRepository : MonsterRepository {
    private val monsters = ConcurrentHashMap<MonsterId, Monster>()

    override suspend fun save(monster: Monster) {
        monsters[monster.id] = monster
    }

    override suspend fun find(id: MonsterId): Monster? = monsters[id]
}
