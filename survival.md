# Survival guide: Spring, Gradle and the JVM

The walkthrough teaches Kotlin. To *run* Kotlin at work you also need just enough Spring, Gradle and JVM vocabulary. This page gives you that, mapped to what you know from Elixir and Clojure.

## Spring in one page

**The application context ≈ your supervision tree + `config/runtime.exs`.** At startup Spring builds a graph of objects called **beans**, wires them together, starts the ones with a lifecycle, and tears them down in reverse on shutdown. In Clojure terms it's Integrant/Component, driven by annotations instead of a config map.

| Spring | What it does here | Elixir / Clojure analogy |
|---|---|---|
| **Bean** | An object Spring creates and owns, e.g. `MonsterService`, `BattleWorker` | a child in the supervision tree; an Integrant component |
| **Component scan** | `@SpringBootApplication` on `ArenaApplication` scans its package and subpackages for annotated classes | listing children in `Application.start/2`, but discovered automatically |
| **Stereotypes** | `@Service`, `@Repository`, `@Component`, `@RestController` all mean "make this a bean". The name documents the role (`@Repository` also translates DB exceptions) | module naming conventions |
| **Injection by type** | `BattleService(monsters: Monsters)` gets the one bean that implements `Monsters` (`MonsterService`). Zero or two candidates is a startup error | `ig/ref` resolved by type instead of key |
| **Auto-configuration** | Spring Boot adds beans based on what's on the classpath: a JDBC driver means a `DataSource`, Flyway means migrations, and so on | library `Application`s that start themselves when listed as deps |
| **Excluding auto-config** | The `memory` profile excludes `DataSourceAutoConfiguration` (`application.yml`), so no database connection is attempted | not starting a dependency's application |
| **Profiles** | Named switches. `@Profile("worker")` beans exist only when `worker` is active. This repo uses them as **roles** (`api`, `worker`) and **storage** (`memory`, `postgres`) | `MIX_ENV` crossed with "which children start" |
| **Default vs active profiles** | `spring.profiles.default: api,worker,memory` applies only when nothing sets `SPRING_PROFILES_ACTIVE` (env) or `--spring.profiles.active=...` (arg) | defaults in `config.exs` overridden by `runtime.exs` |
| **Multi-document YAML** | `---` separates documents in `application.yml`; one with `spring.config.activate.on-profile: postgres` applies only under that profile | `config/prod.exs` |
| **`@ConfigurationProperties`** | Binds `app.arena.*` into the immutable `ArenaProperties` data class at startup | `Application.fetch_env!` once into a struct |
| **Relaxed binding** | `APP_ARENA_CONCURRENCY=8` (env) overrides `app.arena.concurrency` | `System.get_env` in `runtime.exs` |
| **`SmartLifecycle`** | `start()` after all beans exist, `stop()` on shutdown: how `BattleWorker` owns its coroutine scope | `init/1` and `terminate/2` of a GenServer |
| **Proxies** | For some annotations (`@Configuration`, `@Transactional`, ...) Spring wraps your bean in a generated subclass. Kotlin classes are `final` by default, hence the `kotlin-spring` plugin that opens them | — (the BEAM doesn't need this trick) |
| **`@SpringBootTest`** | Boots the real context in a test. Contexts are **cached** per configuration, so tests with different `properties` or profiles each boot a new context (slower) | `start_supervised` of the whole app |
| **`@Autowired` in tests** | JUnit, not Spring, creates test classes, so constructor parameters need `@Autowired`. Production code needs no annotation | — |

**When something's missing at startup** ("No qualifying bean of type X"), ask: is the class annotated? Is it under `dev.study.arena`? Is its `@Profile` active? Is a `@ConditionalOn...` false?

## Gradle for mix / deps.edn users

| You know | Here | Note |
|---|---|---|
| `mix.exs` / `deps.edn` | `build.gradle.kts` (+ `settings.gradle.kts`) | The build script is Kotlin code |
| versions in `mix.exs` | `gradle/libs.versions.toml` (version catalog), used as `libs.spring.boot.starter.webmvc` | Most libraries have no version: the Spring Boot BOM (a curated version list) picks it |
| `mix.lock` | none by default | Dependency locking exists but is opt-in; the BOM and catalog pin most things |
| `mix deps.get` | automatic on the first build | Cached in `~/.gradle` |
| `mix deps.tree` / `clj -X:deps tree` | `./gradlew dependencies --configuration runtimeClasspath` | How you'd find that ArchUnit arrives through `spring-modulith-starter-test` |
| `mix compile` / `mix test` | `./gradlew build` / `./gradlew test` | `./gradlew` is the **wrapper**: it downloads the pinned Gradle version, so no global install is needed |
| `mix test path:line` | `./gradlew test --tests 'dev.study.arena.battles.BattleEngineTest'` (or `'*.BattleEngineTest.same seed*'`) | |
| tests always run | Gradle skips unchanged tasks (`UP-TO-DATE`) | `--rerun` forces them |
| `mix format` / cljfmt | `./gradlew spotlessApply` (ktlint) | `spotlessCheck` in the gate |
| `MIX_ENV=prod mix release` | `./gradlew bootJar` → `build/libs/battle-arena-0.1.0.jar`, or `bootBuildImage` for a container | The `-plain.jar` next to it has no dependencies; ignore it |
| `iex -S mix` | no equivalent | Use tests, `kotlinc -e 'println(1 + 1)'`, `.main.kts` scripts or IntelliJ scratch files |
| `mix help` | `./gradlew tasks` | |
| dependency scopes | `implementation` (compile + run), `runtimeOnly` (run only, e.g. the JDBC driver), `testImplementation` | Like `only: :test` |

`bootRun` takes app arguments as `--args='--spring.profiles.active=worker,postgres'`.

## JVM glossary

- **Bytecode / JIT.** Kotlin compiles to JVM bytecode. The JIT compiler optimises hot code while it runs, so a JVM service gets faster over its first minutes (*warm-up*).
- **Boxing.** Wrapping a primitive or value-class value in a heap object so it can sit where an `Object` is expected (generics, `Any`). One small allocation.
- **Type erasure.** Generic type arguments don't exist at runtime: a `List<String>` is just a `List`. That's why `as List<String>` warns, and why `reified` (inline functions) exists.
- **Platform type (`String!`).** A value from Java code without nullability annotations. Kotlin can't check it, so validate it at the boundary. The JDK and JDBC are unannotated; Spring 7 is annotated (JSpecify).
- **Reflection.** Inspecting classes at runtime. Spring and Jackson use it heavily, and `kotlin-reflect` lets them see Kotlin details like default arguments and nullability.
- **Fat jar.** One jar with your code and every dependency, runnable with `java -jar`. Spring Boot's `bootJar` builds one.
- **Classpath.** The list of jars the JVM loads classes from; `implementation` and `runtimeOnly` decide what lands on it.
- **Heap / GC.** One shared heap per process (not per process like the BEAM), collected by a tracing GC. Size it with `-Xmx` or `JAVA_TOOL_OPTIONS`; buildpack images compute a memory budget at start (you'll see it in the compose logs).
- **Virtual threads (Project Loom).** Cheap JVM threads that make blocking calls cheap. Enabled for Tomcat in `application.yml`; see walkthrough §8 for how they relate to coroutines.
- **Buildpacks.** `bootBuildImage` turns the jar into a container image with a tuned JRE, without a Dockerfile.
- **`OpenJDK ... Sharing is only supported for boot loader classes`.** A harmless warning during tests: a Java agent changed the boot classpath, so class-data sharing (a startup optimisation) is partly off.

## IntelliJ in five minutes

1. *File → Open* the repo folder. IntelliJ detects Gradle and imports it. Set the project SDK to JDK 25 (*Project Structure → SDK*).
2. Run or debug any test from the green arrow in the gutter. *Run → Edit Configurations* can do the same for `ArenaApplication` with `Active profiles: worker,postgres`.
3. While debugging the worker, open the **Coroutines** tab in the Debug window to see every fighter coroutine and what it's suspended on.
4. `arena.http` runs right in the editor (the HTTP Client is built in).
5. *File → New → Scratch File → Kotlin* gives you a throwaway file you can run. That's the closest thing to a REPL.
6. If `kotlinc` complains about "no version set" outside the repo, it's asdf: `asdf set -u kotlin 2.5.0` sets a user-wide default.
