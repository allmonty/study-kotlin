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

## Start here

A suggested path for an experienced developer new to Kotlin, about 4 hours in total:

1. **Run it and play a battle** (15 min): [Run it](#run-it) below, then step through [`arena.http`](arena.http).
2. **Get the mental model** (30 min): the first two sections of [comparation.md](comparation.md), the one-paragraph model and the comparison table, then skim [survival.md](survival.md) for the Spring and Gradle words you'll meet.
3. **The language** (1 h): [walkthrough.md](walkthrough.md) §2–§7 with the code open.
4. **Coroutines and Java interop** (1 h): walkthrough §8–§11. Read `BattleWorkerTest` alongside them.
5. **The architecture** (30 min): walkthrough §1 and [ADR 0001](docs/adr/0001-modular-monolith-with-roles.md), then `docker compose up` to see the roles scale.
6. **Practise**: the exercise ladder in walkthrough §12, nine levels from 30 minutes to a day.

## Run it

**Prerequisites:**
- JDK 25. Pinned versions for [asdf](https://asdf-vm.com/) are in `.tool-versions`.
- Docker, for the Postgres tests and compose.
- Node, because `scripts/check.sh` runs `npx jscpd`.

The first build downloads a few hundred MB of dependencies. The first `bootBuildImage` also pulls the Paketo builder (about 1 GB), and it has been seen to fail once with "lifecycle status 62"; just run it again.

```bash
./gradlew bootRun     # one process, both roles, in-memory storage, port 8080
```

Then run the requests in [`arena.http`](arena.http) from IntelliJ (or VS Code's REST Client). It carries the ids from one request to the next. Re-run the GET while a battle is FIGHTING and you'll see the log grow turn by turn. Prefer curl?

```bash
curl -s -XPOST localhost:8080/monsters -H 'content-type: application/json' -d '{"name":"Ember"}'
curl -s -XPOST localhost:8080/monsters -H 'content-type: application/json' -d '{"name":"Tide"}'
curl -s -XPOST localhost:8080/battles  -H 'content-type: application/json' \
     -d '{"challengerId":"<id1>","defenderId":"<id2>"}'   # 202 QUEUED
curl -s localhost:8080/battles/<battleId>                  # FIGHTING with a growing log, then FINISHED
```

Split roles on Postgres:

```bash
./gradlew bootBuildImage            # OCI image via buildpacks, no Dockerfile
docker compose up                   # postgres (5432) + 2 api (ports 8080-8081) + 2 workers
docker compose up --scale worker=4  # scale only the battle simulation
```

To debug one role from the IDE against that database, stop its containers and run it locally:

```bash
docker compose stop worker
./gradlew bootRun --args='--spring.profiles.active=worker,postgres'
docker compose exec postgres psql -U arena arena   # look at the battles table
```

## API

| Method | Path | Result |
|---|---|---|
| `POST` | `/monsters` `{name}` | 201, a monster with random stats and an element (FIRE / WATER / GRASS) |
| `GET` | `/monsters/{id}` | 200 or 404 |
| `POST` | `/battles` `{challengerId, defenderId}` | 202 QUEUED, or 400 for unknown or identical monsters (RFC 9457 problem detail with the reason) |
| `GET` | `/battles/{id}` | status (QUEUED / FIGHTING / FINISHED / FAILED), the log so far, winner |
| `GET` | `/battles/{id}/live` | server-sent events, one per turn, until the battle ends (`curl -N`) |
| `GET` | `/actuator/health` | health of any role |

## Learn from it

- **[walkthrough.md](walkthrough.md)**: a file-by-file tour of the Kotlin features that matter (value classes, sealed types, null safety, extension functions, coroutines, Flow, Java interop, DSLs).
- **[comparation.md](comparation.md)**: Kotlin vs Clojure vs Elixir, why companies choose Kotlin, and best practices.
- **[survival.md](survival.md)**: just enough Spring, Gradle and JVM to work with the code: Spring mapped to supervision trees, a mix/deps.edn → Gradle table, a JVM glossary and IntelliJ setup.
- **[ADR 0001](docs/adr/0001-modular-monolith-with-roles.md)**: why this architecture.

## Development

```bash
scripts/check.sh                                        # the quality gate: ktlint, detekt, warnings as errors, tests, duplication
./gradlew spotlessApply                                 # auto-format
./gradlew test --tests 'dev.study.arena.battles.*'      # some tests
./gradlew test --rerun                                  # run again even when Gradle says UP-TO-DATE
```

`./gradlew test` includes the Postgres tests (Testcontainers), so Docker must be running. The project follows the [better-code-agent](https://github.com/allmonty/better-code-agent) harness: see [AGENTS.md](AGENTS.md), `docs/` and `.claude/rules/`.

## License

[MIT](LICENSE)
