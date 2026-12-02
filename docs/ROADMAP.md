# Roadmap

Status: `planned` | `in progress` | `done` | `dropped`. Each milestone links its plan.

| Milestone | Status | Plan |
|---|---|---|
| Battle Arena MVP | done | [docs/plans/battle-arena.md](plans/battle-arena.md) |
| Exercise solutions | in progress | [docs/plans/exercise-solutions.md](plans/exercise-solutions.md) |
| Learning improvements | done | [docs/plans/learning-improvements.md](plans/learning-improvements.md) |

## Debt
Known shortcuts and limitations. Each has a `shortcut:` comment in the code.

- `battles/internal/worker/BattleWorker.kt` — one database write per battle turn (live log) — batch writes if Postgres becomes the bottleneck.
- `battles/internal/worker/BattleWorker.kt` — a battle claimed by a worker that crashes (no clean stop) stays FIGHTING forever — add a claimed-at lease and requeue before running workers on spot/preemptible nodes.
