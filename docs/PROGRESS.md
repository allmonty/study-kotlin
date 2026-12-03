# Progress log

Append-only. Newest entry at the bottom. A few lines each, facts only.

<!--
## YYYY-MM-DD — <plan>: task N <title>
- Done: what changed (commit sha)
- Decided: choices made and why (link ADR if any)
- Next: the next task
- Blocked: open questions, or "none"
-->

## 2026-12-02 — battle-arena: task 1 bootstrap harness
- Done: better-code-agent templates and rules installed; AGENTS.md filled; ADR 0001; plan written.
- Decided: Spring Boot 4.2 + Modulith 2.2, Kotlin 2.5, hexagonal modules, roles as profiles (ADR 0001).
- Next: task 2, Gradle skeleton and check.sh.
- Blocked: none

## 2026-12-02 — battle-arena: task 2 gradle skeleton
- Done: Gradle 9.4 wrapper, version catalog, Spring Boot 4.2 app, context test, check.sh (spotless/ktlint, detekt, warnings-as-errors, tests, jscpd), CI setup steps, .tool-versions (asdf kotlin 2.5.0).
- Decided: detekt 2.0.0-alpha.7 (1.23 doesn't support Kotlin 2.5); its classpath is pinned to Kotlin 2.4.10 as detekt docs advise.
- Next: task 3, battle engine.
- Blocked: none

## 2026-12-02 — battle-arena: task 3 battle engine
- Done: Monster/Element/Stats public types in `monsters`; pure `BattleEngine` (lazy `sequence` of sealed `BattleEvent`s) + narration; unit tests for determinism, termination (500 seeds), speed order, element advantage.
- Next: task 4, monsters API + memory adapter.
- Blocked: none

## 2026-12-02 — battle-arena: task 4 monsters API
- Done: `Monsters` public API, `MonsterRepository` port, in-memory adapter, `MonsterController` (suspend, profile `api`); MockMvcTester API tests.
- Decided: default profiles `api,worker` so a bare run plays both roles; ports are `suspend` so adapters can be non-blocking; ktlint/detekt line length aligned at 120 via .editorconfig.
- Next: task 5, battles API.
- Blocked: none

## 2026-12-02 — battle-arena: task 5 battles API
- Done: immutable `Battle` aggregate, `BattleRepository` port + memory adapter, `BattleService` returning a sealed `QueueResult`, `BattleController` (202 + Location); API tests.
- Decided: expected failures are sealed result values, exceptions only at the HTTP edge. jscpd ignores import lines (separate commit).
- Next: task 6, coroutine worker.
- Blocked: none

## 2026-12-02 — battle-arena: task 6 coroutine worker
- Done: `claimNext` on the port (memory: coroutine `Mutex`), `ArenaProperties`, `BattleWorker` (SmartLifecycle, SupervisorJob scope, N fighter coroutines, Sequence→Flow with turn delay); test: 10 queued battles all finish.
- Decided: a fixed pool of fighter loops instead of a Semaphore — same bound, simpler. Defaults live only in application.yml.
- Next: task 7, boundary tests.
- Blocked: none

## 2026-12-02 — battle-arena: task 7 boundary tests
- Done: `ModularityTest` (Spring Modulith verify) and `HexagonalTest` (ArchUnit: domain has no Spring/JDBC/adapter deps; ports/services don't depend on adapters). Both shown to fail on a planted violation, then reverted.
- Next: task 8, Postgres adapters + memory guard.
- Blocked: none

## 2026-12-02 — battle-arena: task 8 postgres adapters
- Done: `schema.sql`, `JdbcMonsterRepository`, `JdbcBattleRepository` (upsert, text[] log, `FOR UPDATE SKIP LOCKED` claim), `StorageGuard`; Testcontainers tests (round-trip, 8 concurrent claimers × 20 battles, api role has no worker bean) and guard test. Removing SKIP LOCKED makes the claim test fail.
- Decided: storage is a profile (`memory`/`postgres`), see plan Notes and ADR 0001. No cross-module foreign keys.
- Next: task 9, deploy roles with docker compose.
- Blocked: none

## 2026-12-02 — battle-arena: flyway migrations (prep for task 9)
- Done: `schema.sql` → Flyway `V1__create_monsters_and_battles.sql`; `spring.sql.init` removed.
- Decided: replicas starting together raced on `schema.sql`; Flyway migrates under a lock.
- Next: task 9.
- Blocked: none

## 2026-12-02 — battle-arena: task 9 deploy roles
- Done: `bootBuildImage` config (Paketo, Java 25), `docker-compose.yml` with postgres + 2 api + 2 worker from one image. Verified: monster created on api-1, battle read on api-2, battles fought by both worker-1 and worker-2.
- Decided: buildpacks instead of a Dockerfile. The first image build failed once with lifecycle status 62 and succeeded on retry.
- Next: task 10, walkthrough.md.
- Blocked: none

## 2026-12-02 — battle-arena: task 10 walkthrough.md
- Done: walkthrough.md, file by file: roles/modules/hexagon, value classes, sealed types + exhaustive when, extension functions, sequence/Flow, scope functions, null safety and platform types, errors as values, inline lambdas, coroutines (structured concurrency, cancellation, dispatchers, Mutex), Spring+Kotlin (all-open, suspend controllers), DSLs; exercises.
- Next: task 11, comparation.md.
- Blocked: none

## 2026-12-02 — battle-arena: task 11 comparation.md
- Done: comparation.md (Kotlin vs Clojure vs Elixir table, same-idea-three-ways, scaling the monolith per ecosystem, habits, why companies pick Kotlin, best practices). Plan complete; all ACs ticked.
- Next: exercises in walkthrough.md §12; ROADMAP debt (battle lease).
- Blocked: none

## 2026-12-02 — learning-improvements: plan
- Done: a Kotlin-specialist review and a senior-learner review (subagents, not committed); plan written and approved (all phases; advanced features as exercises).
- Next: task 1, make the worker testable with runTest.
- Blocked: none

## 2026-12-02 — learning-improvements: task 1 testable worker
- Done: `BattleWorker.launchIn(scope)` with `supervisorScope`; injected `Random` (a Kotlin default arg, which Spring respects); `kotlinx-coroutines-test`; `BattleWorkerTest` on virtual time; the old Spring test renamed `BattleWorkerSmokeTest`.
- Decided: test through `launchIn(backgroundScope)` rather than injecting a dispatcher into `start()`; `runBlocking` in `stop()` would deadlock on a test dispatcher.
- Next: task 2, survive claim failures.
- Blocked: none

## 2026-12-02 — learning-improvements: task 2 claim failures
- Done: `claimOrNull()` catches, checks `ensureActive()`, logs, backs off; `fightSafely` uses the same idiom. The test uses a `by`-delegated flaky repository; it failed before the fix.
- Next: task 3, requeue on shutdown + restartable worker.
- Blocked: none

## 2026-12-02 — learning-improvements: task 3 requeue on stop, restartable worker
- Done: a fighter cancelled mid-battle saves `battle.requeue()` under `NonCancellable`; `start()` creates a fresh scope and `isRunning` reflects it. Both tests failed first. The restart test runs on real (zero-delay) time because Spring's lifecycle uses real dispatchers.
- Next: task 4, failed battles become FAILED.
- Blocked: none

## 2026-12-02 — learning-improvements: task 4 FAILED battles
- Done: `BattleStatus.FAILED`, `Battle.fail(reason)` appends the reason to the log; the worker saves it when a battle throws (test failed first). The loop guard now wraps the whole step (claim + fight + failure save) instead of only the claim, so a failing save can't kill the fighter either.
- Decided: no retry count; a failed battle needs a human. The status column is plain text, so no migration.
- Next: task 5, problem details.
- Blocked: none

## 2026-12-02 — learning-improvements: task 5 problem details
- Done: `spring.mvc.problemdetails.enabled: true`; API tests assert `$.detail` (failed before: Boot 4.2 drops the reason by default).
- Next: task 6, MonsterName value class.
- Blocked: none

## 2026-12-02 — learning-improvements: task 6 MonsterName
- Done: `MonsterName` value class (validated in `init`, `parse` for untrusted input); used by `Monster`, the service, the controller (→ 400) and the JDBC mapper; `MonsterNameTest`; walkthrough §7 updated.
- Next: task 7, StorageGuard requires both roles.
- Blocked: none

## 2026-12-02 — learning-improvements: task 7 storage guard
- Done: `check(api && worker)`; the guard test is parameterized over api-only, worker-only and no-role (the no-role case failed first).
- Next: task 8, build cleanup.
- Blocked: none

## 2026-12-02 — learning-improvements: task 8 build cleanup
- Done: dropped `-Xjsr305=strict` (JSpecify is enforced by default since Kotlin 2.1, which Spring 7 uses); `extraWarnings = true`; every dependency and the detekt Kotlin pin moved into the version catalog; `testLogging` prints full failures. Docs corrected. 33 tests green.
- Next: task 9, coroutineScope/async lookups.
- Blocked: none

## 2026-12-02 — learning-improvements: task 9 concurrent lookups
- Done: `BattleService.firstMissing` uses `coroutineScope { async }` + `awaitAll`; `queue` uses `when (val missing = ...)` instead of the scope-function chain. `BattleServiceTest` proves concurrency on the virtual clock (100 ms, was 200 ms).
- Decided: `List` instead of `vararg` (a value-class vararg doesn't compile); `@OptIn` for the experimental `currentTime`.
- Next: task 10, withTimeout per battle.
- Blocked: none

## 2026-12-02 — learning-improvements: task 10 battle timeout
- Done: `app.arena.max-battle-duration` (2m); the fight runs in `withTimeout`; a timeout becomes FAILED with "it ran longer than …". Virtual-time test failed first.
- Decided: the timeout gets its own reason because the exception's message differs between real and test dispatchers.
- Next: task 11, JDBC mapper cleanup.
- Blocked: none

## 2026-12-02 — learning-improvements: task 11 JDBC mappers
- Done: a file-private reified `ResultSet.enum<E>()` in each adapter; `getOrNull()` instead of `orElse(null)`; both mappers check platform-type columns with `requireNotNull`. Postgres tests green.
- Decided: one-line helper copied per adapter rather than a shared module (no cross-module coupling for one line).
- Next: task 12, Attack sub-interface + when guard.
- Blocked: none

## 2026-12-02 — learning-improvements: task 12 Attack + when guard
- Done: a nested sealed `BattleEvent.Attack` (Hit, Miss); `strike` returns `Attack`; `narrate` uses an `is Hit if critical` guard with its own phrasing; `NarrationTest` (the critical case failed first); the engine test's cast chain is replaced by `assertIs<Attack>`.
- Next: task 13, live log per turn.
- Blocked: none

## 2026-12-02 — learning-improvements: task 13 live log
- Done: `Battle.record(event)` reducer replaces `finish(events)`; the worker pipeline is `asFlow → onEach(delay) → runningFold(record) → drop(1) → onEach(save) → last()`, so the log grows per turn (test failed first). Walkthrough §5/§8 updated, including the corrected Sequence-vs-Flow explanation.
- Decided: one write per turn, a `shortcut:` and ROADMAP debt.
- Next: task 14, doc mismatch pass.
- Blocked: none

## 2026-12-02 — learning-improvements: task 14 doc corrections
- Done: corrected
  - the hexagon wording
  - value-class boxing (nullable reference stays unboxed; generics box; name mangling)
  - `@Autowired` in tests
  - CoroutineName / debug mode
  - virtual threads vs `Dispatchers.Unconfined`
  - the `synchronized` compile error
  - `$$` multi-dollar strings
  - `assertIs` reified vs contract
  - Gradle SAM-with-receiver
  - no REPL in kotlinc
  - the scheduling row
  - Modulith checking main code only

  Earlier commits already fixed jsr305, Sequence vs Flow, cancellation and shutdown.
- Next: task 15, arena.http + debug flag + compose port.
- Blocked: none

## 2026-12-02 — learning-improvements: task 15 playable front door
- Done: `arena.http` (captures ids, polls the battle, shows a problem detail); `bootRun` runs with `-Dkotlinx.coroutines.debug`; compose publishes Postgres 5432. Verified with bootRun + curl: the log grew 1 → 4 → 6 lines while FIGHTING; the 400 body has `detail`.
- Decided: no custom log pattern; Spring truncates thread names to 15 chars, and the walkthrough says so.
- Next: task 16, README start-here and run notes.
- Blocked: none

## 2026-12-02 — learning-improvements: task 16 README
- Done: a "Start here" path with time estimates; prerequisites (JDK, Docker, Node), first-build and buildpack notes; arena.http; how to debug one role against compose; FAILED status in the API table; test commands including `--rerun` (checked).
- Next: task 17, survival.md.
- Blocked: none

## 2026-12-02 — learning-improvements: task 17 survival.md
- Done: survival.md (70 lines): Spring concepts with Elixir/Clojure analogies, a mix/deps.edn → Gradle table, a JVM glossary, IntelliJ in five minutes. Linked from README, walkthrough and AGENTS. Commands checked (`--tests` wildcard, bootJar names, `asdf set -u`).
- Next: task 18, Try-it boxes and Dart/Python bridges.
- Blocked: none

## 2026-12-02 — learning-improvements: stronger shutdown test (found during task 18)
- Done: the stop-mid-battle test now uses a repository whose `save` suspends (`yield()`), like the JDBC adapter. Before, the in-memory save never suspended, so the test passed even without `NonCancellable`; now removing it fails the test (checked).
- Next: task 18, Try-it boxes.
- Blocked: none

## 2026-12-02 — learning-improvements: task 18 Try-it boxes
- Done: 7 Try-it experiments in the walkthrough (boxing script, sealed exhaustiveness, sequence laziness, sequential fan-out, NonCancellable, synchronized, SKIP LOCKED), each run once with the described result; Dart/Python bridges for data classes, sealed, null safety and coroutines/Flow; §0 points at arena.http.
- Next: task 19, exercise ladder.
- Blocked: none

## 2026-12-02 — learning-improvements: task 19 exercise ladder
- Done: walkthrough §12 is now nine graded levels:
  1. EARTH + balance test
  2. Flee
  3. lease
  4. SSE
  5. leaderboard
  6. Channel fan-out
  7. `by` metrics decorator
  8. sealed Battle state
  9. capstone: Gradle subprojects

  Each has a goal, files, a proof, a hint and what it teaches. Plan complete; all ACs ticked.
- Next: exercise solutions as branches, if wanted (open question in the plan).
- Blocked: none

## 2026-12-02 — exercise-solutions: levels 1–8 + §12 corrections
- Done: reference solutions on `solution/01-earth` … `solution/08-sealed-state`, each one commit, test-first, gate green, pushed. §12 hints corrected from what solving them showed; every level names its branch; the JUnit `Unit?` skip trap added to §11.
- Decided: no capstone solution (see the plan's Notes); its hint now lists the real blockers.
- Next: none planned. Possible: pin jscpd in check.sh (an npm resolution blip failed one CI run).
- Blocked: none

## 2026-12-02 — final review
- Clean gate (from `clean`) on main and all 8 solution branches: green, 0 failed, 0 skipped, executed = declared tests everywhere (main 38, branches 39–41).
- Smoke run (bootRun + HTTP) on all 9 refs: battle plays to FINISHED with the log growing per turn; problem detail and 404 correct; the live stream, leaderboard and claim metric answer on their branches.
- Docker split roles from main: 2 api + 2 workers on Postgres; monster created on api-1 and read on api-2; worker-1 stopped mid-fight with 4 battles in flight; worker-2 finished all 12, none stuck.
- Docs: every referenced file exists (except files exercises create); identifiers exist; fixed one stale snippet (`orElse(null)`), the level 7 path, and `git diff` → `git show` for viewing solutions.
- CI: green on every branch and main up to bc9f170.
- Open: none.

## 2026-12-03 — pin jscpd
- Done: `package.json` + `package-lock.json` pin jscpd 4.3.0 and its full dependency tree; check.sh runs `npm ci` when `node_modules` is missing, then the local binary. Cold run (no node_modules) green.
- Decided: lockfile rather than `jscpd@4.3.0` alone; the earlier CI failure was a transitive @babel range, which a top-level pin wouldn't have fixed.
