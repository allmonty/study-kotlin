# AGENTS.md

Monster Battle Arena: a Kotlin/Spring Boot modular monolith for studying Kotlin. One jar, deployed in roles (`api`, `worker`) that scale on their own.

A map, not a manual. Only what an agent can't work out from the code. Add a line when you've had to correct the agent twice.

## Commands
- Check (must be green before any commit or "done"): `scripts/check.sh`
- Run one test: `./gradlew test --tests 'dev.study.arena.battles.BattleEngineTest'`
- Run the app (in-memory, both roles by default): `./gradlew bootRun`
- Run split roles on Postgres: `./gradlew bootBuildImage && docker compose up` (2 api + 2 worker replicas)
- Auto-format: `./gradlew spotlessApply`

## Where things are
- Rules: `.claude/rules/` (testing, architecture, security, code-quality, stack-practices, planning-memory, commits). Read the relevant one before that kind of work.
- Memory: `docs/ROADMAP.md`, `docs/PROGRESS.md`, `docs/plans/`, `docs/adr/`.
- Learning docs: `walkthrough.md`, `comparation.md`, `survival.md`, `arena.http` (keep them in sync when code they quote changes).

## Workflow
1. Start: read `git log --oneline -15`, the last entries of `docs/PROGRESS.md`, and the active plan; run the check.
2. Bigger than one commit: write a plan in `docs/plans/` and get it approved first.
3. One task at a time: test first, implement, check green, commit, log in `docs/PROGRESS.md`.
4. Done means: acceptance criteria met, check green with the output shown, plan and progress updated, committed.
5. Existing tests are the spec. Never delete, skip, loosen or rewrite an existing test to make a check pass. If tests contradict each other or one looks wrong, stop and ask which behaviour is intended.

## Conventions
- Spring Modulith modules are the top-level packages under `dev.study.arena` (`monsters`, `battles`). Other modules may use only a module's top-level package; everything in `internal` is private. Enforced by `ModularityTest`.
- Hexagonal inside a module: `internal/domain` is plain Kotlin (no Spring, no JDBC); ports are interfaces; adapters live in `web/`, `memory/`, `postgres/`, `worker/`. Enforced by `HexagonalTest`.
- Roles and storage are Spring profiles: `api` (controllers), `worker` (BattleWorker), `memory` or `postgres` (adapters). Default: `api,worker,memory`.
- Tests that need Postgres use Testcontainers and need Docker running.

## Gotchas
- `memory` storage only works with both roles in one process; the app refuses to start otherwise (ADR 0001).
