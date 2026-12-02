# 0001. Modular monolith with deployment roles, hexagonal modules

Date: 2026-12-02
Status: accepted

## Context
The goal is one repository and one deployable artifact, but with parts that scale on their own: HTTP traffic and background battle simulation have very different load profiles. The domain (battle rules) is the interesting, long-lived part; storage should be swappable between an in-memory store (no setup, for learning) and Postgres (real multi-process deployments).

## Options
1. **Microservices**: one service per part. Independent scaling, but network calls, separate repos/pipelines, and distributed-transaction pain for a small team.
2. **Plain monolith**: one process does everything. Simple, but a CPU-heavy battle backlog competes with HTTP latency and you can only scale both together.
3. **Modular monolith with roles**: one jar split into feature modules with enforced boundaries; Spring profiles (`api`, `worker`) decide which parts a process runs. Deploy the same image N times with different profiles.

## Decision
Option 3, with Spring Boot + Spring Modulith. Modules: `monsters`, `battles`. Inside each module, hexagonal: a pure domain core, ports as interfaces, adapters for web, memory, Postgres and the worker. Storage is a Spring profile too, `memory` or `postgres`, which picks the storage adapters (originally planned as an `app.storage` property; a profile also lets `memory` switch off the JDBC DataSource cleanly).

Processes coordinate only through storage. Workers claim queued battles with `SELECT ... FOR UPDATE SKIP LOCKED`, so any number of worker pods can run without fighting the same battle twice. The in-memory adapter cannot be shared between processes, so the app refuses to start with the `memory` profile unless both roles run in the same process (`StorageGuard`).

## Consequences
- Easier: one build, one version, refactors across modules are compile-checked; scale `api` and `worker` separately; run everything locally with no Docker.
- Harder: modules share a runtime and a database, so a bad deploy affects all roles; boundaries need tooling to hold.
- Enforced by: `ModularityTest` (Spring Modulith `ApplicationModules.verify()`), `HexagonalTest` (ArchUnit: `..internal.domain..` depends on no Spring/JDBC), and the startup guard for memory storage.
- Next step if the team grows: move each module into its own Gradle subproject so the compiler enforces boundaries too.
