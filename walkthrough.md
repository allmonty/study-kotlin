# Walkthrough: Monster Battle Arena

A guided reading of this repo for someone who already knows Clojure and Elixir. It skips syntax basics and stops where Kotlin does something you wouldn't expect from those languages, or from Java.

Read it with the code open. Each section names a file, the Kotlin ideas it shows, and why they matter in a real codebase. Most sections end with a **Try it** box: a small experiment whose result is described, so you can check your understanding (run file experiments on a copy, or `git restore` afterwards). For one-liners, use `kotlinc -e '...'`. Current `kotlinc` has no interactive REPL. New to Spring, Gradle or JVM terms (bean, profile, BOM, boxing, erasure)? Keep [survival.md](survival.md) open alongside.

---

## 0. Run it

Easiest: run `./gradlew bootRun`, then the requests in [`arena.http`](arena.http). Or by hand:

```bash
./gradlew bootRun                         # one process, roles api+worker, in-memory storage
curl -s -XPOST localhost:8080/monsters -H 'content-type: application/json' -d '{"name":"Ember"}'
curl -s -XPOST localhost:8080/monsters -H 'content-type: application/json' -d '{"name":"Tide"}'
curl -s -XPOST localhost:8080/battles  -H 'content-type: application/json' \
     -d '{"challengerId":"<id1>","defenderId":"<id2>"}'          # 202 QUEUED
curl -s localhost:8080/battles/<battleId>                         # FIGHTING with a growing log, then FINISHED

./gradlew bootBuildImage && docker compose up                     # postgres + 2 api + 2 worker replicas
docker compose up --scale worker=5                                # scale only the battle simulation
scripts/check.sh                                                  # the whole quality gate
```

---

## 1. The shape: one jar, many roles

```
                 ┌──────────── same image: battle-arena:latest ────────────┐
 HTTP ──► api ×N (SPRING_PROFILES_ACTIVE=api,postgres)    worker ×M (worker,postgres)
             │  MonsterController, BattleController          │  BattleWorker: K fighter coroutines
             └──────────────► Postgres ◄─────────────────────┘  claim with FOR UPDATE SKIP LOCKED
```

Your new company most likely does something like this. "Monolith" describes the **code**: one repo, one build, one artifact, and refactors across modules are checked by the compiler. "Scale parts independently" describes the **deployment**: the same artifact starts with different *roles*, and each role gets its own replica count. There are three knobs:

| Knob | Where | Scales |
|---|---|---|
| Replicas per role | `docker-compose.yml` `deploy.replicas` / k8s Deployment | processes (horizontal) |
| `app.arena.concurrency` | `application.yml` | coroutines inside one worker process |
| `SKIP LOCKED` claim | `JdbcBattleRepository.claimNext` | makes the first two safe to turn up |

Roles are **Spring profiles**. `@Profile("api")` on the controllers and `@Profile("worker")` on `BattleWorker` decide which beans exist in a process. Storage is a profile too: `memory` or `postgres` picks the adapter beans. The default (`application.yml`) is `api,worker,memory`, which is everything in one JVM with no database.

Inside, two structures stack up:

- **Modules** (Spring Modulith): each top-level package under `dev.study.arena` is a module (`monsters`, `battles`). Other modules may only touch a module's top-level package; `internal/` is private. `ModularityTest` fails the build if anyone cheats. (It checks main code only: tests may reach into `internal` to set up data, as `BattleApiTest` does with `MonsterRepository`.)
- **Hexagon per module**: the domain is plain Kotlin: `internal/domain` plus the module's public top-level types (`Monster`, `MonsterName`, `Monsters`), which are domain types too. Ports are interfaces (`MonsterRepository`, `BattleRepository`). Adapters sit at the edges: `web/`, `memory/`, `postgres/`, `worker/`. `HexagonalTest` (ArchUnit) keeps Spring and JDBC out of the domain.

> Kotlin's `internal` keyword means "visible inside the same *Gradle module*", not the same package. This repo is one Gradle module, so `internal` can't enforce the boundaries. That's why the boundaries are tests. The usual next step for a growing monolith is one Gradle subproject per module. Then `internal` and the compiler enforce the boundaries for free.

---

## 2. `monsters/Monster.kt`: types that cost nothing

```kotlin
@JvmInline
value class MonsterId(val value: UUID)
```

**Value classes.** At runtime, `MonsterId` *is* a `UUID`: no wrapper object, no allocation. At compile time you can't pass a `BattleId` where a `MonsterId` is expected. Clojure gives you a bare UUID and a docstring; Elixir gives you a typespec that Dialyzer may or may not enforce. Here the compiler stops the mistake. The wrapper object only appears (*boxing*: allocating a small object to hold the value) when the value is used as a generic type argument (`ConcurrentHashMap<MonsterId, Monster>`, `listOf(challengerId, defenderId)`), as an interface or `Any`, or as a nullable whose underlying type is a primitive (`Int?`). `MonsterId?` wraps a reference type, so it stays a plain nullable `UUID`. Boxing costs one allocation; the type safety is worth it either way. Functions that take value classes get mangled JVM names (`find-hI9h0ro`), which makes them awkward to call from Java.

```kotlin
enum class Element { FIRE, WATER, GRASS;
    val beats: Element get() = when (this) { FIRE -> GRASS; WATER -> FIRE; GRASS -> WATER }
```

**Enums are classes** with properties and methods. `when (this)` over an enum has **no `else`**, because the compiler knows all three cases. Add `EARTH` and every `when` without an `else` stops compiling until you handle it. Exhaustiveness checking does the job a grep would otherwise do.

```kotlin
data class Stats(val hp: Int, ...) { init { require(hp > 0 && ...) { "stats must be positive: $this" } } }
```

**`data class`** generates `equals`, `hashCode`, `toString`, `copy(...)` and `component1..N` (used by destructuring). Equality is structural (`==` calls `equals`); `===` is reference identity. This is the closest Kotlin gets to Clojure's value semantics, but only one level deep: a `data class` holding a `MutableList` is still mutable inside.

**`require` / `check` / `error`** are the standard preconditions. They throw `IllegalArgumentException` for bad input and `IllegalStateException` for bad state. `init {}` runs after the primary constructor, so an invalid `Stats` can't exist.

**`companion object`** replaces Java's `static`. It's a real singleton object attached to the class: `Stats.roll(random)`, `Monster.spawn(name)`. Note `random: Random = Random.Default`: **default arguments** replace Java's overloads and builders. Combined with **named arguments** (`Monster(id = ..., name = ...)`), you seldom need a builder pattern.

> **From Python/Dart:** a `data class` is a `@dataclass(frozen=True)`, or a Dart class with `==`/`copyWith` generated for you.
>
> **Try it: see boxing happen.** Save as `boxing.main.kts` and run `kotlinc -script boxing.main.kts`:
> ```kotlin
> @JvmInline value class MonsterId(val value: String)
> val id = MonsterId("a")
> val asAny: Any = id
> println(asAny::class)            // class ...MonsterId: stored as Any, so it was boxed
> println(listOf(id)[0]::class)    // same: generics box
> println(id)                      // MonsterId(value=a)
> ```

---

## 3. `battles/internal/domain/BattleEvent.kt`: sealed hierarchies

```kotlin
sealed interface BattleEvent {
    val turn: Int
    sealed interface Attack : BattleEvent { val attacker: Monster; val defender: Monster }
    data class Hit(...) : Attack
    data class Miss(...) : Attack
    data class Knockout(...) : BattleEvent
    data class Draw(override val turn: Int) : BattleEvent
}
```

**`sealed`** means every subtype is known at compile time (same package and module). It is Kotlin's algebraic data type, the closest thing to Elixir's tagged tuples `{:hit, ...} | {:miss, ...}`, but checked. Sealed hierarchies can **nest**: `Attack` groups the two events where one monster swings at another, so code that only cares about "who attacked?" writes `assertIs<BattleEvent.Attack>(event).attacker` (`BattleEngineTest`) instead of checking each case, and `BattleEngine.strike` can promise it returns an `Attack`. Then:

```kotlin
fun BattleEvent.narrate(): String = when (this) {
    is BattleEvent.Hit if critical -> "Turn $turn: ${attacker.name} lands a critical hit on ${defender.name} for $damage!..."
    is BattleEvent.Hit -> "Turn $turn: ${attacker.name} hits ${defender.name} for $damage...."
    is BattleEvent.Miss -> ...
    is BattleEvent.Knockout -> ...
    is BattleEvent.Draw -> ...
}
```

Four things happen here:

1. **`when` as an expression** must be exhaustive over a sealed type. There's no `else`, so a new event type is a compile error here rather than a runtime `FunctionClauseError`.
2. **Smart casts.** Inside `is BattleEvent.Hit ->`, `this` *is* a `Hit`, so `attacker` and `damage` are accessible with no cast. The compiler tracks the type through the check. This is the closest thing Kotlin has to function-head pattern matching. It doesn't destructure deeply like Elixir, but the type narrowing is checked.
3. **Guard conditions** (`is Hit if critical ->`, stable since Kotlin 2.2) add a condition to a branch, like Elixir's `when` in a function head. The plain `is Hit ->` after it catches the rest, and exhaustiveness is still checked.
4. **Extension function.** `narrate` is declared *outside* the class, as `fun BattleEvent.narrate()`, yet called like a method: `event.narrate()`. It compiles to a static function `narrate(event)`, so it is **statically dispatched** and can't see private members. That makes it like a Clojure function in another namespace with method-call syntax, *not* like a protocol (no runtime dispatch). Use it to keep presentation out of the data type, as here, or to add helpers to types you don't own (`ResultSet.toMonster()` below). `private fun BattleEvent.Hit.aftermath()` shows it also works on a single subtype, kept private to the file.

> **From Dart:** Dart 3's `sealed class` + exhaustive `switch` is the same idea.
>
> **Try it: let the compiler find every place to change.** Add `data class Heal(override val turn: Int) : BattleEvent` next to `Draw` and run `./gradlew compileKotlin`. You get exactly two errors, ``'when' expression must be exhaustive. Add the 'is Heal' branch``, in `narrate()` and in `Battle.record()`. That's the whole list of code that needs to learn about healing.

---

## 4. `battles/internal/domain/BattleEngine.kt`: lazy sequences and a pure core

```kotlin
object BattleEngine {
    fun fight(challenger: Monster, defender: Monster, random: Random): Sequence<BattleEvent> =
        sequence {
            val (first, second) = if (challengerFirst) challenger to defender else defender to challenger
            var attacker = Fighter(first, first.stats.hp)
            var target = Fighter(second, second.stats.hp)
            for (turn in 1..MAX_TURNS) {
                val event = strike(turn, attacker, target, random)
                yield(event)
                ...
                if (target.hp == 0) { yield(Knockout(...)); return@sequence }
                attacker = target.also { target = attacker } // swap turns
            }
            yield(BattleEvent.Draw(MAX_TURNS))
        }
```

- **`object`** declares a singleton in one keyword. It's stateless here, so it works as a namespace of pure functions, like a Clojure ns.
- **`sequence { yield(x) }`** is a lazy generator, like `lazy-seq` or Elixir's `Stream.unfold`, but written as straight-line imperative code. Under the hood it's a *coroutine*: `yield` suspends the block until the consumer asks for the next item. A caller can take one turn at a time, and the worker does exactly that.
- **Pure core, impure shell.** Randomness is a *parameter* (`random: Random`), not a global, so `Random(42)` replays the same battle. `BattleEngineTest` checks determinism, termination over 500 seeds, turn order and element advantage with no mocks. That's the same discipline you use in Clojure; Kotlin just doesn't force it, so the ArchUnit test does.
- **`a to b`** is an *infix function* that builds a `Pair`, and `val (first, second) = pair` destructures it through `component1/2`. Kotlin's infix functions and operator overloading are how its DSLs read naturally.
- **`return@sequence`** is a *labeled return*. A bare `return` inside a lambda returns from the enclosing *function*, and only when the lambda is `inline`. Labels say which scope you mean.
- **`attacker = target.also { target = attacker }`** is the idiomatic swap. `also` runs a block with the value as `it` and returns the value unchanged. The five **scope functions** (`let`, `run`, `with`, `apply`, `also`) differ only in two ways: does the block see the value as `it` or as `this`, and does it return the value or the block's result. Use them sparingly. They're good for "do X then return this" and for null-guarded chains, and unreadable when nested.
- **`var` vs `val`.** Locals can be mutable when it's clearer; the *data* (`Fighter`, `Monster`) stays immutable and changes through `copy(hp = ...)`. Idiomatic Kotlin is "immutable by default, local mutation allowed", unlike Clojure (immutable everywhere) or Elixir (rebinding only).

> **Try it: watch laziness.**
> ```bash
> kotlinc -e 'val s = sequence { println("gen 1"); yield(1); println("gen 2"); yield(2) }; println(s.first())'
> ```
> It prints `gen 1` and `1`, and never `gen 2`: the generator stopped at the first `yield` because nobody asked for more.

---

## 5. `battles/internal/domain/Battle.kt`: an immutable aggregate

```kotlin
fun record(event: BattleEvent): Battle {
    val next = copy(log = log + event.narrate())
    return when (event) {
        is BattleEvent.Knockout -> next.copy(status = BattleStatus.FINISHED, winnerId = event.winner.id)
        is BattleEvent.Draw -> next.copy(status = BattleStatus.FINISHED)
        is BattleEvent.Attack -> next
    }
}
```

- **`copy(...)` with named args** is the Kotlin version of `(assoc battle :status :finished)` / `%{battle | status: :finished}`. It's typed, and a misspelled field is a compile error.
- **A reducer.** `record` is `(state, event) -> state`, so a whole battle is a fold: `events.fold(Battle.queue(a, b), Battle::record)` (`PostgresAdaptersTest`), exactly `(reduce record battle events)`. The worker uses the streaming version (§8).
- **`Battle::record`** is a *function reference* to a member: as a function it takes the receiver as its first argument, `(Battle, BattleEvent) -> Battle`, which is the shape `fold` wants.
- **Exhaustive over a nested sealed type.** `is BattleEvent.Attack` covers both `Hit` and `Miss` in one branch, and the compiler still knows the `when` is complete.
- **`log + event.narrate()`**: `+` on a read-only `List` returns a *new* list (operator overloading via `plus`). It copies, which is fine for a few dozen lines but isn't a persistent data structure like Clojure's vectors.

### Null safety (the feature you'll use the most)

`MonsterId?` and `MonsterId` are *different types*. You can't call `.id` on a `Battle?` without handling null first, using `?.` (propagate null), `?:` (the *elvis* operator: default or bail), or a smart-cast `if (x != null)`. `!!` ("I swear it's not null") exists, and the codebase uses it **zero** times in main code. Treat it as a code smell. It's the main reason NPEs mostly disappear from Kotlin codebases. Compare `nil` punning in Clojure, where nil flows everywhere silently.

> **From Dart:** `?.`, `??` (Kotlin's `?:`) and `!` (Kotlin's `!!`) are the same operators. Kotlin adds smart casts after checks, and platform types at the Java boundary (§10).

---

## 6. `battles/internal/BattleService.kt`: errors as values

```kotlin
sealed interface QueueResult {
    data class Queued(val battle: Battle) : QueueResult
    data class UnknownMonster(val id: MonsterId) : QueueResult
    data object SameMonster : QueueResult
}

suspend fun queue(challengerId: MonsterId, defenderId: MonsterId): QueueResult {
    if (challengerId == defenderId) return QueueResult.SameMonster
    return when (val missing = firstMissing(listOf(challengerId, defenderId))) {
        null -> QueueResult.Queued(Battle.queue(challengerId, defenderId).also { battles.save(it) })
        else -> QueueResult.UnknownMonster(missing)
    }
}

private suspend fun firstMissing(ids: List<MonsterId>): MonsterId? = coroutineScope {
    ids.map { id -> async { id.takeIf { monsters.find(it) == null } } }
        .awaitAll()
        .firstNotNullOfOrNull { it }
}
```

- Kotlin has **no checked exceptions**. Expected failures are best modelled as a **sealed result**, the typed version of Elixir's `{:ok, x} | {:error, reason}`. The controller *must* map every case (`when` is exhaustive). Exceptions are for bugs and infrastructure failures. (Arrow's `Either` and Kotlin's `Result<T>` also exist; a small sealed type per use case is the most common choice.)
- **`data object`** is a singleton with a readable `toString`, for cases that carry no data.
- **`when (val missing = ...)`** binds a value scoped to the `when`. In the `else` branch the compiler knows `missing` isn't null (a smart cast).
- **Structured fan-out: `coroutineScope { async {} }`.** Each lookup runs in its own `async`, and `awaitAll()` collects them, so two 100 ms lookups take 100 ms (`BattleServiceTest` checks it on the virtual clock). `coroutineScope` doesn't return until every child is done, and if one lookup throws it cancels the other and rethrows: no leaked work. It's `Task.async_stream` with cleanup built in.
- **Suspend calls inside lambdas.** `monsters.find(it)` is called inside `takeIf { }`. That's allowed because `takeIf` is an **`inline` function**: its lambda is pasted into the caller at compile time, so it runs inside the coroutine. The same mechanism allows non-local `return` from inside `forEach`. Most `Iterable` operators in the stdlib are `inline`, which is also why they don't allocate lambda objects. (`async { }` is different: its lambda is itself a `suspend` lambda.)
- **No `vararg` of a value class.** `firstMissing(vararg ids: MonsterId)` doesn't compile ("prohibited vararg parameter type"), hence the `List`.
- **`monsters: Monsters`**: `battles` depends on the *public interface* of the `monsters` module, never on `MonsterRepository`. Spring injects `MonsterService`, which implements it. This is the only coupling between the modules.

> **Try it: make the fan-out sequential.** Replace the `coroutineScope { ... }` body of `firstMissing` with `ids.firstOrNull { monsters.find(it) == null }` and run `./gradlew test --tests '*BattleServiceTest'`. It fails with `expected: <100> but was: <200>`: on the virtual clock, two lookups now take twice as long.

---

## 7. `monsters/internal/web/MonsterController.kt`: Kotlin meets Spring

```kotlin
@RestController
@Profile("api")
class MonsterController(private val monsters: MonsterService) {
    @PostMapping
    suspend fun create(@RequestBody request: CreateMonsterRequest): ResponseEntity<MonsterResponse> { ... }

    @GetMapping("/{id}")
    suspend fun get(@PathVariable id: UUID): MonsterResponse =
        monsters.find(MonsterId(id))?.toResponse()
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "no monster $id")
}
```

- **Constructor injection with `private val` in the primary constructor**: no `@Autowired`, no field, no setter. Declaring a property and injecting it is one line. (Tests do write `@Autowired` on constructor parameters: JUnit creates test classes, not Spring, so Spring needs the hint there.)
- **`suspend` controllers.** Spring MVC 7 runs a `suspend fun` handler as a coroutine (it needs `kotlinx-coroutines-reactor` on the classpath). It's the same code you'd write in WebFlux.
- **`?: throw`.** `throw` is an *expression* of type `Nothing` (the bottom type), so it fits on the right of `?:`. The same trick works with `?: return` and `?: error("...")`.
- **Non-null request fields.** `CreateMonsterRequest(val name: String)`: if the JSON has no `name`, the Jackson Kotlin module refuses to construct the object, and the request fails with 400 (`rejects a missing name` test). The Kotlin type *is* the schema at the trust boundary.
- **Validated value classes.** The name rule lives in the domain, not the controller: `MonsterName` (`monsters/Monster.kt`) checks itself in `init`, so no layer can create an invalid one. `MonsterName.parse(raw)` is the variant for untrusted input: it trims and returns `null` instead of throwing, and the controller turns that `null` into a 400 with `?: throw`.
- **`fun Monster.toResponse()`** is the DTO mapping as an extension, kept in the web adapter so the domain knows nothing about JSON.
- **Why the `kotlin-spring` plugin (`build.gradle.kts`)?** Kotlin classes and methods are **`final` by default**. Spring creates subclass proxies for `@Configuration`, `@Transactional` and so on, and it can't subclass a final class. The *all-open* compiler plugin makes Spring-annotated classes `open` automatically. With JPA you'd also need `kotlin-jpa` (no-arg constructors), one reason this project uses `JdbcClient` instead.

---

## 8. `battles/internal/worker/BattleWorker.kt`: coroutines in depth

This is the file to study twice.

```kotlin
@Component
@Profile("worker")
class BattleWorker(...) : SmartLifecycle {
    @Volatile private var scope: CoroutineScope? = null

    override fun start() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("battle-worker")).also { launchIn(it) }
    }
    override fun stop() { scope?.let { runBlocking { it.coroutineContext.job.cancelAndJoin() } }; scope = null }

    fun launchIn(scope: CoroutineScope): Job = scope.launch {
        supervisorScope { repeat(properties.concurrency) { n -> launch(CoroutineName("fighter-$n")) { fightLoop() } } }
    }
```

`launchIn` takes the scope as a parameter. Spring passes the worker's own scope, while `BattleWorkerTest` passes `runTest`'s `backgroundScope`, whose scheduler runs on **virtual time**: a battle at 300 ms per turn finishes instantly, and the test asserts the exact millisecond it ends. That's the standard way to test coroutine code: inject the scope (or dispatcher) and the randomness, never sleep.

**Coroutines vs BEAM processes vs threads.** A coroutine is a suspendable computation. `suspend fun` compiles into a state machine (continuation-passing style), so when it hits `delay` or I/O it *returns its thread to the pool* and resumes later, possibly on a different thread. Thousands are cheap, like BEAM processes. The differences from Elixir:

| | Elixir process | Kotlin coroutine |
|---|---|---|
| Memory | isolated heap, share nothing | shared heap: immutability is *your* discipline |
| Scheduling | preemptive (reductions) | **cooperative**: suspends only at suspension points |
| Failure | links/monitors, supervisors restart | **structured concurrency**: a child failure cancels the parent scope, no restarts |
| Messaging | mailboxes | `Channel`, `Flow`, or shared state + `Mutex` |

**Structured concurrency** is the key idea. Every coroutine is launched *in a scope*, and a scope can't finish until its children finish. Cancelling a scope cancels every child (`stop()` → `cancelAndJoin()`). In the default policy, if a child throws, the parent and all siblings are cancelled. `SupervisorJob` (on a scope) and `supervisorScope { }` (inside a coroutine) change that: siblings survive a failing child. That's the closest thing to a `:one_for_one` supervisor, except nothing restarts. That's why `fightSafely` catches per-battle errors itself.

**`CoroutineContext` is a map you `+` together**: a `Job` (lifecycle), a `Dispatcher` (which threads), a `CoroutineName` (for debugging: in kotlinx *debug mode* (`-Dkotlinx.coroutines.debug`, also switched on by `-ea`, which Gradle tests use) it's appended to the thread name, like `DefaultDispatcher-worker-2 @fighter-2#5`, which you see in stack traces, `jstack` and IntelliJ's debugger. `./gradlew bootRun` turns debug mode on. Spring's console log pattern cuts thread names to 15 characters, which hides the suffix, so the `fighter-2` in the worker's log lines comes from the worker logging the name explicitly). `Dispatchers.Default` is sized for CPU work; `Dispatchers.IO` is an elastic pool for blocking calls.

```kotlin
    private suspend fun fightLoop() {
        while (currentCoroutineContext().isActive) {
            try {
                val battle = battles.claimNext()
                if (battle == null) delay(pollInterval) else fightSafely(battle)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()   // rethrows if *this* coroutine is being cancelled
                log.warn("worker step failed; retrying after the poll interval", e)
                delay(pollInterval)
            }
        }
    }
```

**Cancellation is cooperative.** `cancel()` doesn't kill anything; it sets a flag and makes the *next suspension point* (`delay`, `claimNext`) throw `CancellationException`. A loop that never suspends can't be cancelled. That's why the loop checks `isActive` and always suspends.

**Nothing restarts a coroutine, so guard every loop step.** Without this guard, a single database blip in `claimNext()` would escape the loop and end the fighter for good, while the app still reported healthy. `BattleWorkerTest` checks this with a repository whose first claim fails.

**The classic coroutine bug:** `catch (e: Exception)` and `runCatching {}` also catch `CancellationException`, which can turn "please stop" into "log and keep going". The modern idiom is `ensureActive()` in the catch block. It rethrows only when *your* coroutine is cancelled, so a `TimeoutCancellationException` from an inner `withTimeout` is still handled as an ordinary failure.

```kotlin
        val finished = BattleEngine.fight(challenger, defender, random)
            .asFlow()
            .onEach { delay(turnDelay) }
            .runningFold(battle, Battle::record)   // emits the battle after every turn
            .drop(1)                               // skip the initial, unchanged battle
            .onEach { battles.save(it) }           // one write per turn: GET shows the fight unfold
            .last()
```

**`Sequence` vs `Flow`.** The engine returns a lazy `Sequence`. You *can* suspend while consuming one: a plain `for (event in events) { delay(turnDelay); ... }` compiles, because the loop body is ordinary code in a suspend function. What can't suspend is the `sequence { }` builder body and the non-inline sequence *operators* (`Sequence.map`, `onEach`…). A **`Flow`** is the suspending stream: a cold, async pipeline whose operators all take suspending lambdas. `asFlow()` lets the worker write pacing, folding and saving as one pipeline without touching the pure engine. `runningFold` is Clojure's `reductions` (Elixir's `Stream.scan`): it emits every intermediate state, and the worker saves each one, so polling `GET /battles/{id}` shows the log grow turn by turn.

**Concurrency limit.** Exactly `concurrency` fighter loops exist, so at most that many battles run per process. That's simpler than a `Semaphore` and has the same bound. To scale further, run more `worker` replicas. `SKIP LOCKED` lets them share the queue.

**`SmartLifecycle`** ties the scope to Spring: `start()` after the context is ready, `stop()` on shutdown. A cancelled scope can never launch again, so `start()` creates a fresh one each time.

```kotlin
        try {
            withTimeout(maxBattleDuration) { fight(battle) }
        } catch (e: Exception) {
            if (!currentCoroutineContext().isActive) {
                withContext(NonCancellable) { battles.save(battle.requeue()) }
                throw e
            }
            val reason = when (e) {
                is TimeoutCancellationException -> "it ran longer than $maxBattleDuration"
                else -> e.message ?: e.javaClass.simpleName
            }
            battles.save(battle.fail(reason))
        }
```

**`withTimeout` cancels, it doesn't kill.** When the time runs out, the block is *cancelled* and `withTimeout` throws `TimeoutCancellationException`, a subclass of `CancellationException`. That's why the check here is "is *my* coroutine still active?" and not "is this a `CancellationException`?". Only the first means shutdown. A battle that hangs becomes FAILED, and the fighter moves on.

**Cleanup in a cancelled coroutine needs `NonCancellable`.** When a rolling deploy stops a worker mid-battle, the fighter is already cancelled, so *any* suspending call (`battles.save`) would throw at once. `withContext(NonCancellable)` runs that one block anyway and hands the battle back to the queue for another worker. It's the coroutine version of a `finally` that must not be skipped. Use it only for short cleanup.

> **Coroutines vs virtual threads.** `application.yml` also sets `spring.threads.virtual.enabled: true`, so Tomcat serves each request on a JVM virtual thread (Project Loom). Virtual threads make *blocking* code cheap. Coroutines add *structure*: scopes, cancellation, `Flow`. They don't stack the way you might assume, though. Spring starts a `suspend` handler with `Dispatchers.Unconfined`, and after the first `withContext(Dispatchers.IO)` the coroutine runs on platform IO threads, so the virtual thread only runs the start of the request. For MVC + JDBC, plain blocking `fun` handlers on virtual threads are simpler and scale as well. `suspend` pays off when you fan out (`BattleService`'s concurrent lookups), cancel, or stream. This project uses `suspend` throughout so you can learn it; in a Kotlin shop you'll meet both styles.

> **From Python asyncio / Dart:** there's no `await` keyword. Calling a `suspend fun` waits for it implicitly; you write `async { }` + `await()` only when you *want* concurrency. `coroutineScope { }` is Python's `asyncio.TaskGroup`. A `Flow` is like an async generator or a Dart `Stream`, but cold: nothing runs until someone collects it, and each collector runs it again.
>
> **Try it: drop `NonCancellable`.** In `fightSafely`, replace `withContext(NonCancellable) { battles.save(battle.requeue()) }` with a plain `battles.save(battle.requeue())` and run `./gradlew test --tests '*BattleWorkerTest'`. The test `stopping mid-battle hands the battle back to the queue` fails: in a cancelled coroutine, a save that really suspends (as JDBC does) throws instead of running.

---

## 9. `battles/internal/memory/InMemoryBattleRepository.kt`: `Mutex`, not `synchronized`

```kotlin
private val claimLock = Mutex()
override suspend fun claimNext(): Battle? = claimLock.withLock {
    battles.values.firstOrNull { it.status == QUEUED }?.copy(status = FIGHTING)?.also { battles[it.id] = it }
}
```

`kotlinx.coroutines.sync.Mutex` **suspends** a waiting coroutine instead of blocking its thread. You can't even wrap a `suspend` call in `synchronized`: the compiler rejects it ("the 'delay' suspension point is inside a critical section"), because the coroutine could resume on another thread while "holding" the monitor. The `?.copy(...)?.also {...}` chain reads as "if there's a queued battle, mark it fighting, store it, return it".

`StorageGuard.kt` explains why this adapter only works when `api` and `worker` share one JVM, and refuses to boot otherwise. That's `check()` in an `init` block, failing fast at startup.

> **Try it: the compiler guards `synchronized`.** With the coroutines jar from the Gradle cache on the classpath (`find ~/.gradle -name 'kotlinx-coroutines-core-jvm-*.jar'`), compile:
> ```kotlin
> import kotlinx.coroutines.*
> val lock = Any()
> suspend fun f() { synchronized(lock) { delay(1) } }
> ```
> `kotlinc -cp <that jar> sync.kt` fails with `the 'delay' suspension point is inside a critical section`.

---

## 10. `battles/internal/postgres/JdbcBattleRepository.kt`: Java interop and blocking I/O

```kotlin
override suspend fun claimNext(): Battle? = withContext(Dispatchers.IO) {
    jdbc.sql("""
        UPDATE battles SET status = 'FIGHTING'
        WHERE id = (SELECT id FROM battles WHERE status = 'QUEUED'
                    ORDER BY queued_at LIMIT 1 FOR UPDATE SKIP LOCKED)
        RETURNING *
    """).query { rs, _ -> rs.toBattle() }.optional().getOrNull()
}
```

- **`withContext(Dispatchers.IO)`** moves the blocking JDBC call off the caller's thread and suspends until it's done. That's how blocking libraries fit into suspending ports.
- **`"""raw strings"""`** hold multi-line SQL with no escaping. `$name` would interpolate. For SQL or JSON full of literal `$`, Kotlin 2.2's multi-dollar strings flip the rule: in `$$"""... $1 ..."""` a single `$` is literal and `$$name` interpolates.
- **`SKIP LOCKED`**: each worker's subquery skips rows another transaction has locked, so N workers pull N different battles with no coordinator. `PostgresAdaptersTest` runs 8 concurrent claimers over 20 battles. Delete those two words and the test fails.
- **Platform types, the null-safety hole.** Java methods like `rs.getString("name")` return `String!`, a "platform type" the compiler can't verify. Kotlin lets you treat it as `String` *or* `String?`; if it's really null you get an NPE at that line. Annotated Java libraries close the hole for you: Spring 7 is fully annotated with **JSpecify**, and Kotlin 2.1+ enforces those annotations strictly by default, so a Spring method that can return null comes back as `String?` with no compiler flag. (Older guides tell you to add `-Xjsr305=strict`; that flag only covers the older JSR-305 annotations.) The JDK and JDBC are *not* annotated, so `ResultSet` values stay platform types. There, validate explicitly at the edge with `requireNotNull(...)` / `?.let(::MonsterId)`, as `toBattle()` does. **Validate at the Java boundary; trust types inside.**
- **`inline fun <reified E : Enum<E>> ResultSet.enum(column: String): E = enumValueOf(...)`** reads any enum column: `element = enum("element")`, `status = enum("status")`, with the type inferred from the target. Normally type arguments are erased at runtime, so a generic function can't ask "which enum is `E`?". `inline` + `reified` copies the function body into each call site with the real type filled in. This is how `runApplication<ArenaApplication>()` and `assertIs<Knockout>()` work too.
- **`.optional().getOrNull()`** (`kotlin.jvm.optionals`) turns a Java `Optional` into a Kotlin nullable: Kotlin code uses `T?`, not `Optional<T>`.
- **`(getArray("log").array as Array<*>).map { it as String }`**: generics are erased on the JVM. `as Array<String>` would be an *unchecked cast* warning, and `allWarningsAsErrors` would fail the build. Casting each element is the honest version.

> **Try it: break the queue.** Delete `FOR UPDATE SKIP LOCKED` from `claimNext` and run `./gradlew test --tests '*PostgresAdaptersTest'` (Docker running). `concurrent claimers never get the same battle` fails: without the lock, two claimers can grab the same row.

---

## 11. Config, tests and build

- **`ArenaProperties`**: `@ConfigurationProperties` on a `data class` with only `val`s, bound through the constructor, so config is immutable and typed (`Duration` parses `300ms`). `toKotlinDuration()` bridges `java.time.Duration` to `kotlin.time.Duration`, which you can also write as `10.milliseconds` (extension *properties* on `Int`).
- **Tests**:
  - Backtick names (`` fun `same seed gives the same battle`() ``) are legal identifiers in Kotlin.
  - `kotlin.test`'s `assertIs<Knockout>(x)` does two things. It *returns* `x` typed as `Knockout`, because it is `inline` with a **reified** type parameter. And through a compiler **contract** (`returns() implies (value is T)`), the *original variable* is smart-cast after the call too.
  - `List(10) { ... }` builds a list from an index lambda, and `buildList { while (true) add(next() ?: break) }` shows `break` as an expression inside elvis.
  - `runBlocking` bridges JUnit's blocking world into coroutines. Use it only at the top (tests, `main`), never inside suspending code.
  - **Trap:** with an expression body, `fun test() = runBlocking { ... }` returns whatever the last expression is. If that's `Unit?` (say `x?.let { assertEquals(...) }`), the method returns `Object`, and **JUnit silently skips it**: no failure, no warning. Write `runBlocking<Unit> { }` or use a block body. The solution branches hit this once. The tell is a test count lower than the number of `@Test`s.
- **`build.gradle.kts`** is Kotlin too. Inside `spotless { }`, `this` is the Spotless extension, so its methods are called bare. That's the idea of **lambdas with receivers**, the same as `sequence { yield() }` and `buildList { add() }`, and it's how Kotlin DSLs (Ktor routing, kotlinx.html) are built. (Gradle gets there slightly differently: its blocks take a Java `Action<T>`, which Gradle's *SAM-with-receiver* compiler plugin turns into a receiver; Compose also relies on a compiler plugin.) Kotlin has no macros. DSLs come from typed lambdas, so the IDE autocompletes them.
- **The gate (`scripts/check.sh`)**: ktlint formatting, detekt (complexity, magic numbers, return count…), compiler warnings as errors, tests, and jscpd duplication. A detekt finding is a design hint more often than a nuisance.

---

## 12. Exercise ladder

Each level has a **goal**, the **files** to touch, a **proof** (the test you write first and watch fail), a **hint**, and what it **teaches**. The levels get harder, so do them in order. Work on a branch; `scripts/check.sh` green is your finish line. Reference solutions for levels 1–8 live on the `solution/NN-*` branches (`git fetch`, then e.g. `git show origin/solution/03-lease`). Each is one commit whose message explains the design, and each passes the gate. Try the level first.

### Level 1: a fourth element (30 min)
- **Goal:** add `EARTH` and keep the game fair: every element beats exactly one other and is beaten by exactly one other.
- **Files:** `monsters/Monster.kt`, `monsters/ElementTest.kt`.
- **Proof:** add this test first. It passes today, and it should *fail* after a naive `EARTH -> WATER`:
  ```kotlin
  @Test
  fun `every element is beaten by exactly one other`() {
      Element.entries.forEach { e -> assertEquals(1, Element.entries.count { it.beats == e }, "$e") }
  }
  ```
- **Hint:** the compiler flags `beats`, because its `when (this)` has no `else`. It can't flag `multiplierAgainst`, which has one. The fix is a single cycle through all four elements.
- **Teaches:** what exhaustiveness checks catch (shapes) and what only tests catch (rules).
- **Solution:** `solution/01-earth`.

### Level 2: monsters can flee (1 h)
- **Goal:** a badly hurt monster (below 25% of its max HP) flees instead of attacking, with a 20% chance per turn. The battle ends and the other monster wins. (A flat chance on every turn would make fire flee from grass and break `element advantage wins most battles`; the existing tests are the spec.)
- **Files:** `battles/internal/domain/BattleEvent.kt`, `BattleEngine.kt`, `Battle.kt`, `BattleEngineTest.kt`.
- **Proof:** an engine test over a few hundred seeds: some battles end with `Flee`, and in each one the winner is the monster that didn't flee.
- **Hint:** add `data class Flee(...) : BattleEvent` and let the compiler list every `when` to update (it may report them one file at a time). `Flee` isn't an `Attack`: nobody swings. Two existing engine tests assume battles end only in a knockout or a draw. That assumption is exactly what this level changes, so group `Knockout`, `Flee` and `Draw` under a sealed `Ending` with a `winner: Monster?`, and let those tests ask for any `Ending`.
- **Solution:** `solution/02-flee`.
- **Teaches:** growing a sealed hierarchy; keeping the engine pure and deterministic.

### Level 3: the lease (2 h, Docker)
- **Goal:** pay off the ROADMAP debt. A battle whose worker *crashed* (no clean stop) stays `FIGHTING` forever. After `app.arena.lease` (e.g. `5m`), another worker may claim it again.
- **Files:** a new `db/migration/V2__battle_lease.sql` (`claimed_at timestamptz`), the `BattleRepository` port, both adapters' `claimNext`, `ArenaProperties`, `BattleWorker`, `PostgresAdaptersTest`.
- **Proof:** save a `FIGHTING` battle whose `claimed_at` is older than the lease, then check that `claimNext()` returns it. A fresh `FIGHTING` battle must not be returned.
- **Hint:**
  - Pass the lease through the port, as `claimNext(staleAfter: Duration)`, so adapters don't depend on the worker's config.
  - In SQL: `WHERE status = 'QUEUED' OR (status = 'FIGHTING' AND claimed_at < now() - make_interval(secs => :staleSeconds))`, and the `UPDATE` sets `claimed_at = now()`. pgjdbc can't bind a `Duration`, so pass seconds.
  - A re-claimed battle should start over with an empty log.
  - Require `lease > max-battle-duration`, or a healthy battle could be taken over.
  - The memory adapter needs a clock: inject `now: () -> Instant = Instant::now` and move time by hand in its test.
- **Solution:** `solution/03-lease`.
- **Teaches:** Flyway migrations, keeping the two adapters behind one port in agreement, and an at-least-once queue (a slow worker and a re-claimer can both finish a battle; is that OK here?).

### Level 4: stream a live battle (1–2 h)
- **Goal:** `GET /battles/{id}/live` streams each new log line as a server-sent event and closes when the battle ends.
- **Files:** `battles/internal/web/BattleController.kt`.
- **Proof:** `curl -N localhost:8080/battles/<id>/live` prints lines as they happen. For a test, MockMvcTester's `exchange()` waits for async results.
- **Hint:** Spring MVC accepts a `Flow` return value (with `produces = [MediaType.TEXT_EVENT_STREAM_VALUE]`), even from a `suspend fun`, which lets you answer 404 before streaming starts. Build it with `flow { }`: poll `battles.find(id)`, `emit` the lines you haven't sent yet, `delay`, and stop when the status isn't `FIGHTING` or `QUEUED`. Polling the repository works across processes, because the worker saves every turn.
- **Teaches:** the `flow { }` builder, `emit`, cold streams (each client gets its own polling loop), and cancellation when the client disconnects.
- **Solution:** `solution/04-live`.

### Level 5: a leaderboard module (half a day)
- **Goal:** a new module `leaderboard` with `GET /leaderboard` (wins per monster), under its own role profile.
- **Files:** a new package `dev.study.arena.leaderboard`, plus a public way to read battles: today `battles` exposes nothing at its top level.
- **Proof:** `ModularityTest` stays green, and an API test shows the leaderboard after a battle.
- **Hint:** two designs.
  - (a) A public `Battles` query interface in the `battles` top-level package, implemented internally. It's simple and synchronous.
  - (b) A `BattleFinished` event published by the worker and handled with Spring Modulith's `@ApplicationModuleListener`. In-process events don't reach another process, so with split roles the listener runs in the *worker* process and writes its own `leaderboard` table.

  Start with (a). Add the new role to `spring.profiles.default` so local runs and tests include it.
- **Teaches:** module APIs vs events, which is the core design question in a modular monolith.
- **Solution:** `solution/05-leaderboard` (design a).

### Level 6: one poller, many fighters (1–2 h)
- **Goal:** instead of N fighters each polling the database, one coroutine claims battles and hands them to N fighters through a `Channel`.
- **Files:** `battles/internal/worker/BattleWorker.kt`.
- **Proof:** every existing `BattleWorkerTest` stays green. Add one that counts `claimNext()` calls while the queue is empty (wrap the repository with `by`, as `FlakyClaims` does): one per poll interval, not N.
- **Hint:**
  - Use `val battles = Channel<Battle>()`. A rendezvous channel means the poller only claims when a fighter is free.
  - The poller runs `send`; each fighter runs `for (b in battles)`. Both live inside the same `supervisorScope`.
  - Two traps:
    - If the worker stops while the poller is parked in `send()`, that battle is already claimed: requeue it under `NonCancellable`, and test it.
    - The old loop's `try/catch` is gone, so each loop needs its own guard.
- **Solution:** `solution/06-channel`.
- **Teaches:** `Channel`, back-pressure, and fan-out. It's the GenStage producer/consumer shape.

### Level 7: measure the queue with delegation (1 h)
- **Goal:** time every `claimNext()` with Micrometer (already on the classpath through Actuator) and show it at `/actuator/metrics/arena.claim`.
- **Files:** a new package `battles/internal/metrics/` with `MeteredBattleRepository.kt` and a Spring `BeanPostProcessor` that wraps whichever `BattleRepository` bean exists.
- **Proof:** a unit test wraps the in-memory repository with a `SimpleMeterRegistry` and checks that the timer count goes up.
- **Hint:** `class MeteredBattleRepository(private val inner: BattleRepository, registry: MeterRegistry) : BattleRepository by inner` overrides only `claimNext`. The `BeanPostProcessor` returns the wrapper from `postProcessAfterInitialization` when `bean is BattleRepository`. That's exactly how Spring proxies work (see survival.md).
  - `Timer.record { }` can't wrap a `suspend` call: use `Timer.start(registry)` and `sample.stop(timer)` in a `finally`.
  - Take the registry as `ObjectProvider<MeterRegistry>`, so this early bean doesn't build it too soon.
  - Add `metrics` to `management.endpoints.web.exposure.include`.
- **Solution:** `solution/07-metrics`.
- **Teaches:** interface delegation (`by`) instead of decorator boilerplate, and a look under Spring's hood.

### Level 8: make illegal states unrepresentable (half a day)
- **Goal:** today a `Battle` can be `QUEUED` with a winner, or `FINISHED` with an empty log. Replace `status`/`log`/`winnerId` with a sealed state: `Queued`, `Fighting(log)`, `Finished(log, winnerId?)`, `Failed(log, reason)`.
- **Files:** `Battle.kt`, both repositories' mappers, `BattleController.toResponse`, the tests.
- **Proof:** the existing tests, adapted only where they construct battles. The HTTP response stays the same.
- **Hint:**
  - Let `claim`, `record`, `fail` and `requeue` become functions from one state to the next, and have `record` refuse a battle that isn't `Fighting`.
  - Keep `status`, `log` and `winnerId` as *derived* read-only properties, so the HTTP layer and most callers don't change.
  - The mapper picks the state from the `status` column. The failure reason needs its own column (a V2 migration).
- **Solution:** `solution/08-sealed-state`.
- **Teaches:** sealed classes for domain modelling, and mapping a rich type to a flat table.

### Capstone: Gradle subprojects (a day)
- **Goal:** split into `:monsters`, `:battles` and `:app` Gradle subprojects, and replace the `internal` *packages* with Kotlin's `internal` *modifier*.
- **Proof:** `scripts/check.sh` green, and `ModularityTest` can go, because the compiler now enforces the boundaries.
- **Hint:** plan the tests before moving code. Many integration tests reach into other modules' internals (e.g. `MonsterRepository` to seed data). Once those are Kotlin `internal`, a test must live in the owning module's test source set, which sees its `internal`, or go through public APIs (HTTP, `Monsters`). A `@SpringBootTest` in `:battles` also needs an application class to boot. Keep the Flyway migrations in `:app`, which owns the database schema.
- **Solution:** none yet. This is the open-ended one.
- **Teaches:** how most large Kotlin monoliths are actually laid out.
