# Roadmap

Status: `planned` | `in progress` | `done` | `dropped`. Each milestone links its plan.

| Milestone | Status | Plan |
|---|---|---|
| Battle Arena MVP | in progress | [docs/plans/battle-arena.md](plans/battle-arena.md) |

## Debt
Known shortcuts and limitations. Each has a `shortcut:` comment in the code.

- `battles/internal/worker/BattleWorker.kt` — a battle claimed by a worker that dies stays FIGHTING forever — add a claimed-at lease and requeue before running workers on spot/preemptible nodes.
