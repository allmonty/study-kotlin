# Kotlin vs Clojure vs Elixir

A comparison for someone fluent in Clojure and Elixir and new to Kotlin. Examples come from this repo, so you can check each claim in the code.

## The one-paragraph mental model

**Kotlin is a statically typed, mostly immutable-by-convention language on the JVM, built to make Java-ecosystem programming safe and concise.** From **Clojure** it shares the JVM: the libraries, the GC, the deployment model, Java interop. It leaves out the dynamism, the REPL-driven workflow, macros and data-as-maps. From **Elixir** it shares the taste for small immutable data, pattern-like dispatch (`sealed` + `when`) and cheap concurrency (coroutines). It leaves out the actor model, process isolation, preemption and "let it crash" supervision. Kotlin moves the checks to the **compiler**: nulls, exhaustiveness, types. The other two rely on runtime design.

## Side by side

| Topic | Clojure | Elixir | Kotlin |
|---|---|---|---|
| Typing | dynamic (spec/malli optional) | dynamic + gradual set-theoretic types (1.17+), Dialyzer | static, inferred; generics erased at runtime |
| Data | persistent maps/vectors, open | structs/maps, immutable | `data class` (closed, typed); `List` is a read-only *view*, not persistent |
| Update | `(assoc m :k v)` | `%{s \| k: v}` | `s.copy(k = v)` |
| Nothing | `nil`, punned everywhere | `nil` atom | `T?` is a separate type; `?.`, `?:`, smart casts |
| Branching on shape | multimethods, `case`, core.match | function-head pattern matching | `sealed` hierarchy + exhaustive `when` with smart casts |
| Errors | ex-info / data, exceptions | `{:ok, x} \| {:error, r}`, `with` | sealed result types (`QueueResult`); exceptions for bugs; no checked exceptions |
| Polymorphism | protocols (open, runtime) | protocols, behaviours | interfaces (nominal), extension functions (static, *not* dispatch) |
| Metaprogramming | macros | macros (hygienic) | **none in the language**: DSLs via lambdas-with-receiver; compiler plugins (KSP, all-open) |
| Concurrency | threads, atoms/refs/agents, core.async | processes + mailboxes, OTP | coroutines, structured concurrency, `Flow`, `Channel`, `Mutex` |
| Failure model | try/catch | supervisors restart processes | parent/child cancellation; nothing restarts; you catch |
| Scheduling | OS/JVM threads | preemptive (reductions) | cooperative (suspension points) on thread pools (`Dispatchers.Default`/`IO`) |
| Mutable state | atoms (CAS), refs (STM) | process state | `val`/`var`, `Mutex`, `StateFlow`, `AtomicReference` |
| Workflow | REPL-first | IEx + recompile | IDE-first (IntelliJ), compile/test loop. No REPL in current `kotlinc`: use `kotlinc -e '...'`, `.main.kts` scripts, IntelliJ scratch files or Kotlin Notebook |
| Build | deps.edn / Leiningen | mix | Gradle (Kotlin DSL) or Maven |
| Runtime | JVM | BEAM | JVM (also Kotlin/Native, Kotlin/JS, Wasm via Multiplatform) |

## The same idea three ways

### A closed set of outcomes

```clojure
;; Clojure: open data, dispatch at runtime; a missing case is a runtime error
(defmulti narrate :type)
(defmethod narrate :hit  [{:keys [attacker damage]}] (str attacker " hits for " damage))
(defmethod narrate :miss [{:keys [attacker]}]        (str attacker " misses"))
```

```elixir
# Elixir: tagged tuples + function heads; a missing clause is a FunctionClauseError
def narrate({:hit, attacker, damage}), do: "#{attacker} hits for #{damage}"
def narrate({:miss, attacker}),        do: "#{attacker} misses"
```

```kotlin
// Kotlin (battles/internal/domain/BattleEvent.kt): a missing case is a *compile* error
sealed interface BattleEvent { data class Hit(...) : BattleEvent; data class Miss(...) : BattleEvent; ... }
fun BattleEvent.narrate() = when (this) {
    is BattleEvent.Hit -> "${attacker.name} hits for $damage"   // smart cast: Hit's fields in scope
    is BattleEvent.Miss -> "${attacker.name} misses"
    ...
}
```

The trade-off: Clojure lets anyone add a new event type from outside, which is open extension. Kotlin forbids that, and in return every consumer is checked whenever a type is added.

### Expected failure

```elixir
with {:ok, a} <- fetch(challenger_id), {:ok, b} <- fetch(defender_id), do: {:ok, queue(a, b)}
```

```kotlin
// battles/internal/BattleService.kt
return missing?.let(QueueResult::UnknownMonster)
    ?: Battle.queue(challengerId, defenderId).also { battles.save(it) }.let(QueueResult::Queued)
```

There's no `with` in Kotlin. You get early `return`s, `?:`, and a sealed type the caller must `when` over. For heavier railway-style code, teams use Arrow's `Either` and its `either { ... bind() }` blocks.

### Fan-out with a bound

```elixir
Task.async_stream(battles, &fight/1, max_concurrency: 4) |> Enum.to_list()
```

```clojure
(let [ch (async/chan)] (async/pipeline-blocking 4 ch (map fight) (async/to-chan! battles)) ...)
```

```kotlin
// one way: a bounded pool of loops (BattleWorker); another, ad hoc:
coroutineScope { battles.map { async { semaphore.withPermit { fight(it) } } }.awaitAll() }
```

`coroutineScope { }` is the structured-concurrency primitive: it returns only when all children are done, and if one fails it cancels the rest and rethrows. That's roughly a `Task.async_stream` that also cleans up after itself on error.

## "A monolith that scales parts independently" in each world

- **Elixir:** you might not split at all. One release runs Phoenix and an **Oban** queue. BEAM schedules both preemptively, so a busy queue can't starve the web endpoints' latency the way it can on the JVM. When you do split, you start the same release on different nodes with different queue config. Oban claims jobs with **`FOR UPDATE SKIP LOCKED`**, the same trick `JdbcBattleRepository.claimNext` uses, so you already know this pattern.
- **Clojure:** the same as Kotlin, because it's the JVM. One uberjar and an env var or Integrant/Component system config that decides which components start in which process.
- **Kotlin/Spring (this repo):** one jar, **Spring profiles as roles** (`api`, `worker`). Spring Modulith keeps the modules honest inside the jar. Kubernetes or compose replicas per role scale processes, and coroutines (`app.arena.concurrency`) scale inside one. The JVM gives you no process isolation, so the isolation comes from **deploying roles as separate processes**. That's the core reason the pattern exists on the JVM.

## Habits to keep, habits to adjust

**Keep from Clojure/Elixir:**
- Immutable data, pure core, side effects at the edge. `BattleEngine` is a pure function of `(monsters, random)`.
- Data transformations with `map`/`filter`/`fold`. Kotlin's stdlib collection API is rich, and most of it is `inline`.
- Errors as values for expected failures.

**Adjust:**
- **Model with types, not maps.** A `Map<String, Any>` in Kotlin is a smell. Make a `data class`; it costs one line.
- **Lean on the compiler instead of the REPL.** Let exhaustive `when` and nullability tell you what a change broke. A fast `./gradlew test` replaces some REPL poking.
- **Nothing restarts your coroutine.** Catch per unit of work (`fightSafely`), use `SupervisorJob` so siblings survive, and let the *process* crash for real bugs (Kubernetes is your supervisor).
- **Cooperative scheduling.** A CPU-bound loop that never suspends hogs its thread, and BEAM would have preempted it. Use `Dispatchers.Default` for CPU work, `Dispatchers.IO` for blocking calls, and `yield()`/`ensureActive()` in long loops.
- **The shared heap is real.** Coroutines share memory. Keep shared things immutable, or guard them (`Mutex`, `ConcurrentHashMap`, `StateFlow`).
- **Interop has sharp edges.** Java types arrive as *platform types* (`String!`) whose nullability the compiler can't check, so validate them at the boundary.

## Why companies pick Kotlin

1. **The Java ecosystem, without Java's pain.** Every JVM library, Spring, Kafka clients and JDBC drivers work as they are, with null safety, data classes, sealed types and far less boilerplate. Kotlin and Java can live in the **same module**, so teams migrate one file at a time instead of rewriting.
2. **Null safety reduces the most common production crash.** NPEs move from runtime to compile time, except at Java boundaries.
3. **Hiring and onboarding.** A Java developer is productive in Kotlin within weeks, and the pool of JVM developers is huge. It's much easier to staff than Clojure or Elixir.
4. **Official Android language, so one language across the stack.** Google declared Android "Kotlin-first" in 2019. Backend and mobile can share people, and with **Kotlin Multiplatform** also business logic across Android, iOS, web and server.
5. **First-class framework support.** Spring has dedicated Kotlin support (coroutines in MVC/WebFlux, the `kotlin-spring` plugin, Kotlin DSLs), and Ktor and Micronaut are Kotlin-native.
6. **Tooling.** JetBrains builds both the language and IntelliJ, so refactoring, debugging, coroutine debugging and inspections are top class. Static types make large-codebase refactors (common in a monolith) mechanical.
7. **JVM operations.** Mature GC, JIT performance, JFR/async-profiler, OpenTelemetry agents, container images with buildpacks. Ops teams already know how to run it.
8. **Coroutines.** Readable async code (`suspend` reads like blocking code) with structured cancellation, which matters for services full of I/O.

The costs: slower compile than Java, Gradle complexity, `final`-by-default friction with proxy-based frameworks (solved by compiler plugins), occasional lag between new Kotlin releases and tools (in this repo, detekt had to be pinned to an older Kotlin), and the platform-type hole at Java boundaries.

## Kotlin best practices (the short list)

**Language**
- `val` over `var`, read-only collection types (`List`, not `MutableList`) in signatures, `data class` for data, `copy` for change.
- Never `!!` in production code. Use `?:`, `?.let`, `requireNotNull(x) { "why" }`.
- `sealed` hierarchies + exhaustive `when` (no `else`) for closed sets of states and results.
- `@JvmInline value class` for IDs and units, so you can't mix them up.
- Extension functions for mapping and helpers at the edges, not to scatter core behaviour around.
- Scope functions in moderation: one level deep, never nested `let` inside `apply` inside `run`.
- Prefer expression bodies (`fun x() = ...`) and `when` expressions; avoid flag arguments, and use named arguments at call sites with several literals.
- `require` for arguments, `check` for state, `error()` for impossible branches.

**Coroutines**
- Never `GlobalScope`. Every coroutine belongs to a scope with an owner and a lifecycle (`BattleWorker` + `SmartLifecycle`).
- `suspend` functions should be **main-safe**: wrap blocking calls in `withContext(Dispatchers.IO)` *inside* the function (`Jdbc*Repository`), so callers don't need to know.
- Never swallow `CancellationException`. Don't use `runCatching` around suspending code without rethrowing it.
- Inject dispatchers or the clock when you need deterministic tests; use `kotlinx-coroutines-test`'s `runTest` for virtual time.
- `Flow` for streams, `StateFlow` for observable state, `Channel` for hand-off between coroutines. Use `Mutex` rather than `synchronized` in suspending code.

**Interop and Spring**
- Know which Java code is annotated. JSpecify-annotated libraries (Spring 7, many newer libraries) are enforced by default since Kotlin 2.1. Unannotated ones (the JDK, JDBC) return platform types: treat those values as untrusted for nullability at the boundary. (`-Xjsr305=strict` is only for older JSR-305-annotated libraries.)
- Constructor injection with `private val`, `@ConfigurationProperties` on immutable data classes, the `kotlin-spring` plugin.
- With JPA, entities are *not* `data class`es: add the `kotlin-jpa` plugin and use plain classes with an id-based `equals`. Or skip JPA and use `JdbcClient` / jOOQ / Exposed.

**Build and quality**
- Gradle Kotlin DSL + version catalog (`gradle/libs.versions.toml`), a pinned JDK toolchain.
- `allWarningsAsErrors`, ktlint (format) and detekt (smells, complexity) in one gate (`scripts/check.sh`).
- Libraries: turn on **explicit API mode** so every public declaration has a declared visibility and type.
- Tests: JUnit 5 + `kotlin-test` (or Kotest), MockK only for things you don't own, Testcontainers for real databases, and architecture tests (Spring Modulith, ArchUnit) so module boundaries hold over time.
- Follow the official [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html). ktlint's default rules implement them.
