# Plan: Monster Battle Arena

Status: approved
Roadmap: Battle Arena MVP

## Goal
Players create monsters and queue battles over HTTP; workers fight the battles in the background and the turn-by-turn log can be read back. The `api` and `worker` roles run from one jar and scale on their own.

## Acceptance criteria
- [x] AC1: `POST /monsters {name}` creates a monster with random stats and an element; `GET /monsters/{id}` returns it, 404 if unknown; 400 on blank name.
- [x] AC2: `POST /battles {challengerId, defenderId}` returns 202 QUEUED; 400 if a monster doesn't exist or both are the same.
- [x] AC3: a worker fights a queued battle; `GET /battles/{id}` then shows FINISHED, the log and the winner.
- [x] AC4: battle engine is deterministic for a seed, always ends, and applies element advantage.
- [x] AC5: `app.storage=memory|postgres` selects the adapters; memory refuses to start unless both roles run.
- [x] AC6: with Postgres, two workers never fight the same battle.
- [x] AC7: module and hexagonal boundaries are enforced by tests.
- [ ] AC8: `docker compose up` runs postgres + api + worker from the same image.
- [ ] AC9: `walkthrough.md` and `comparation.md` exist.

## Out of scope
- Auth, Kafka, JPA, Kubernetes manifests, Gradle subprojects per module.

## Design
See ADR 0001. Packages: `dev.study.arena.{monsters,battles}`, each with `internal/{domain,web,memory,postgres,worker}`.

## Tasks
- [x] 1. Bootstrap harness, ADR, plan — verify: files exist
- [x] 2. Gradle + Spring Boot skeleton, check.sh — verify: `scripts/check.sh`
- [x] 3. Pure battle engine — verify: unit tests
- [x] 4. Monsters API + memory adapter — verify: API test
- [x] 5. Battles API + memory adapter — verify: API test
- [x] 6. Coroutine battle worker — verify: test queued battle reaches FINISHED
- [x] 7. Module + hexagonal boundary tests — verify: ModularityTest, HexagonalTest
- [x] 8. Postgres adapters + memory guard — verify: Testcontainers, 2 workers × 20 battles
- [ ] 9. Deploy roles (image + compose) — verify: `docker compose up` + curl
- [ ] 10. walkthrough.md — verify: read-through
- [ ] 11. comparation.md — verify: read-through

## Test plan
Unit: engine. API (MockMvc, memory): monsters, battles, worker. Integration (Testcontainers): Postgres adapters, concurrent claims. Structural: Modulith + ArchUnit.

## Open questions
- none

## Notes
- 2026-12-02, task 8: storage selection became a Spring profile (`memory`/`postgres`) instead of the `app.storage` property, so the memory profile can exclude the JDBC DataSource. AC5 is met with profiles. ADR 0001 updated.
