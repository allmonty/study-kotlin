package dev.study.arena.monsters

/** The only door into this module for other modules (Spring Modulith hides `internal`). */
interface Monsters {
    suspend fun find(id: MonsterId): Monster?
}
