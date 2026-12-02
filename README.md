# Monster Battle Arena

[![check](https://github.com/allmonty/study-kotlin/actions/workflows/check.yml/badge.svg)](https://github.com/allmonty/study-kotlin/actions/workflows/check.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

A small Kotlin + Spring Boot project for learning Kotlin through a pattern common in industry: a **modular monolith whose parts are deployed and scaled independently**.

Create monsters, queue battles between them, and let background workers fight them turn by turn.

## The idea

- **One repo, one jar.** The code is split into modules (`monsters`, `battles`). [Spring Modulith](https://spring.io/projects/spring-modulith) tests enforce the boundaries between them.
- **Roles are Spring profiles.** `api` serves HTTP; `worker` fights battles. The same image runs as N api replicas and M worker replicas.
- **Coroutines inside a worker.** Each worker fights several battles at once (`app.arena.concurrency`).
- **Hexagonal modules.** A pure Kotlin domain, ports as interfaces, and adapters for web, memory, Postgres and the worker.
- **Storage is a profile too.** `memory` needs no setup. `postgres` lets roles run as separate processes, and workers share the queue with `FOR UPDATE SKIP LOCKED`.

```
 HTTP ──► api ×N  ──┐
                    ├──► Postgres (battle queue)
 worker ×M ─────────┘    each worker: K fighter coroutines
```

## Run it

Requires JDK 25. Pinned versions are in `.tool-versions` for [asdf](https://asdf-vm.com/).

```bash
./gradlew bootRun     # one process, both roles, in-memory storage, port 8080
```

```bash
curl -s -XPOST localhost:8080/monsters -H 'content-type: application/json' -d '{"name":"Ember"}'
curl -s -XPOST localhost:8080/monsters -H 'content-type: application/json' -d '{"name":"Tide"}'
curl -s -XPOST localhost:8080/battles  -H 'content-type: application/json' \
     -d '{"challengerId":"<id1>","defenderId":"<id2>"}'   # 202 QUEUED
curl -s localhost:8080/battles/<battleId>                  # FINISHED, with the turn-by-turn log
```

Split roles on Postgres (requires Docker):

```bash
./gradlew bootBuildImage            # OCI image via buildpacks, no Dockerfile
docker compose up                   # postgres + 2 api (ports 8080-8081) + 2 workers
docker compose up --scale worker=4  # scale only the battle simulation
```

## API

| Method | Path | Result |
|---|---|---|
| `POST` | `/monsters` `{name}` | 201, a monster with random stats and an element (FIRE / WATER / GRASS) |
| `GET` | `/monsters/{id}` | 200 or 404 |
| `POST` | `/battles` `{challengerId, defenderId}` | 202 QUEUED, or 400 for unknown or identical monsters (RFC 9457 problem detail with the reason) |
| `GET` | `/battles/{id}` | status (QUEUED / FIGHTING / FINISHED), log, winner |
| `GET` | `/actuator/health` | health of any role |

## Learn from it

- **[walkthrough.md](walkthrough.md)**: a file-by-file tour of the Kotlin features that matter (value classes, sealed types, null safety, extension functions, coroutines, Flow, Java interop, DSLs).
- **[comparation.md](comparation.md)**: Kotlin vs Clojure vs Elixir, why companies choose Kotlin, and best practices.
- **[ADR 0001](docs/adr/0001-modular-monolith-with-roles.md)**: why this architecture.

## Development

```bash
scripts/check.sh         # the quality gate: ktlint, detekt, warnings as errors, tests, duplication
./gradlew spotlessApply  # auto-format
```

Postgres tests use Testcontainers, so Docker must be running. The project follows the [better-code-agent](https://github.com/allmonty/better-code-agent) harness: see [AGENTS.md](AGENTS.md), `docs/` and `.claude/rules/`.

## License

[MIT](LICENSE)
