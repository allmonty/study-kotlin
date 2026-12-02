# Plan: Learning improvements (from the Kotlin-specialist and senior-learner reviews)

Status: approved
Roadmap: Learning improvements

## Goal
A senior Clojure/Elixir engineer can run, poke at, and *trust* the project: there are no doc/code mismatches, failures explain themselves, and the worker code is production-correct. They can also progress through graded exercises that have a clear finish line. Main stays small: optional features become exercises, not code in `main`.

## Acceptance criteria
- [x] AC1: a failing `claimNext()` (e.g. a DB blip) does not kill the fighters; they back off and continue (test).
- [x] AC2: stopping a worker mid-battle puts the battle back to QUEUED; the worker can be started again after stop (test).
- [x] AC3: a battle that throws ends as FAILED instead of staying FIGHTING (test).
- [x] AC4: the worker is unit-tested with `runTest` and virtual time: no real sleeps, fixed seed, no Spring context.
- [x] AC5: 400/404 responses carry the reason as RFC 9457 `detail` (test).
- [x] AC6: monster-name validation lives in the domain (`MonsterName` value class), not only the controller.
- [x] AC7: while a battle is FIGHTING, `GET /battles/{id}` shows the log growing turn by turn.
- [x] AC8: every factual mismatch listed in both reviews is fixed in walkthrough.md / comparation.md / code comments.
- [x] AC9: `arena.http` plays a full battle without copying ids by hand; README has a "Start here" path and the run prerequisites.
- [x] AC10: `survival.md` covers Spring, Gradle-for-mix/deps.edn users, and a JVM glossary in ≤150 lines.
- [x] AC11: walkthrough §12 is a graded ladder: each level has a goal, files, a test that proves it, and a hint.

## Out of scope
- A CLI or web UI; Arrow, Kotest, MockK or Ktor in the build; Kotlin Notebooks; context parameters (still a preview feature).
- Exercise solutions as git branches (possible follow-up; see Open questions).

## Design
Same architecture (ADR 0001). The worker gets an injected `CoroutineScope` factory, a `Random` and the clock via the test dispatcher, so it is testable without Spring. `BattleStatus` gains `FAILED`; the `status` column is plain text, so no migration is needed. Docs follow the code: any commit that changes quoted code updates walkthrough.md in the same commit.

## Tasks
Each task is one commit, test-first where it changes behaviour, with `scripts/check.sh` green.

**A. Correctness (worker and API)**
- [x] 1. `refactor(worker)`: inject the scope/dispatcher and `Random`; add `kotlinx-coroutines-test`; a `runTest` unit test with virtual time; slim `BattleWorkerTest` to one smoke test. — verify: new unit test (S4, AC4)
- [x] 2. `fix(worker)`: claim failures back off, using the `catch (e: Exception) { ensureActive() }` idiom (replaces the double catch). — verify: a fake repo whose first claim throws (M1, N9, AC1)
- [x] 3. `fix(worker)`: requeue the in-flight battle under `withContext(NonCancellable)` on stop; create the scope in `start()` so the worker can restart. — verify: `advanceTimeBy` mid-battle, stop, then QUEUED; then start/stop/start (M2, S2, AC2)
- [x] 4. `fix(worker)`: a battle that fails becomes FAILED. — verify: unit test (S3, AC3)
- [x] 5. `fix(api)`: enable problem details; assert `$.detail`. — verify: API tests (S1, AC5)
- [x] 6. `refactor(monsters)`: `MonsterName` value class with validation; the controller maps to 400. — verify: domain + API tests (S9, AC6)
- [x] 7. `fix`: StorageGuard requires both roles (`api && worker`). — verify: guard test for the memory-only profile (N4)
- [x] 8. `build`: drop `-Xjsr305` (JSpecify is strict by default); move starters and pins into the version catalog; `testLogging` with the full exception format. — verify: check green (M3, N10, P2)

**B. Kotlin features where they fit naturally**
- [x] 9. `refactor(battles)`: `coroutineScope { async }` for the two monster lookups; plain statements instead of the `?.let ?: also.let` chain. — verify: API tests (G3, N1)
- [x] 10. `feat(worker)`: `withTimeout(maxBattleDuration)` per battle (`kotlin.time.Duration` in `ArenaProperties`). — verify: runTest with a slow fake (G4)
- [x] 11. `refactor(adapters)`: a reified `ResultSet.enum<E>()`, `getOrNull()`, and consistent `requireNotNull` in both mappers. — verify: Postgres tests (G5, N2, N3)
- [x] 12. `refactor(battles)`: an `Attack` sealed sub-interface (Hit/Miss) and a `when` guard condition for critical hits in `narrate`. — verify: engine tests (G6, N8)
- [x] 13. `feat(worker)`: persist the log each turn, so `onEach` has a real side effect (`shortcut:` comment: one write per turn). — verify: a test sees FIGHTING with a non-empty log (P4, S5, AC7)

**C. Learning material**
- [x] 14. `docs`: fix every remaining mismatch:
  - CoroutineName/debug mode
  - cancellation wording
  - the REPL (use `kotlinc -e` / `.main.kts`)
  - value-class boxing
  - assertIs contract vs reified
  - Sequence vs Flow
  - virtual threads vs `Dispatchers.Unconfined`
  - `@Autowired` in tests
  - the hexagon wording
  - the `synchronized` compile error
  - `$$` raw strings
  - Gradle's SAM-with-receiver

  — verify: read-through against the code (AC8)
- [x] 15. `feat(dev)`: `arena.http`, `bootRun` with `-Dkotlinx.coroutines.debug`, the Postgres port published in compose. — verify: run the file end to end (P3, AC9)
- [x] 16. `docs(readme)`: a "Start here" path with time estimates, prerequisites (Node, Docker, the first-build size), `--rerun`, and debugging one role against compose. — verify: read-through (P8, P9, AC9)
- [x] 17. `docs`: `survival.md` (Spring in one page with Elixir analogies, a mix/deps.edn → Gradle table, a JVM glossary), linked from the README and the walkthrough. — verify: ≤150 lines, links resolve (P6, AC10)
- [ ] 18. `docs(walkthrough)`: "Try it" boxes per section (each experiment run once to confirm it) and short Dart/Python bridges. — verify: every experiment was run (P7, P8)
- [ ] 19. `docs(walkthrough)`: §12 becomes a graded ladder, with starter tests written in the doc. The levels:
  1. `EARTH` plus a balance test
  2. a new `BattleEvent`
  3. the claim lease
  4. SSE live battle
  5. the leaderboard via a public `Battles` API or Modulith events
  6. a `Channel` fan-out
  7. a `by`-delegation metrics decorator
  8. the sealed Battle state
  9. Gradle subprojects (capstone)

  — verify: each level's hint is checked against the code (P5, AC11)

## Test plan
- Unit tests (`runTest`, fakes for the ports, fixed `Random`): worker behaviour (AC1–AC4, timeout).
- API (MockMvcTester): problem details, `MonsterName` 400s.
- Integration (Testcontainers): adapter refactors, live log on Postgres.
- Docs: every "Try it" experiment and `arena.http` request is run once before committing.

## Open questions
- Exercise solutions: publish them as `solution/NN-*` branches later? (Not part of this plan.)

## Notes
- Sources: the Kotlin specialist and senior learner reviews (2026-12-02), not committed. IDs like M1/S4/P3 refer to them.
- Deliberately left as exercises rather than main code, to keep main small: the sealed Battle state, the Channel fan-out, the delegation decorator and SSE.
