# Plan: Exercise solutions

Status: approved
Roadmap: Exercise solutions

## Goal
Every level of the walkthrough §12 ladder has a reference solution on its own branch, and every hint in §12 is proven by actually solving the level.

## Acceptance criteria
- [ ] AC1: branches `solution/01-earth` … `solution/08-sealed-state` (and `solution/09-subprojects` if feasible) exist on GitHub, each cut from `main`, each with the level's proof test, with `scripts/check.sh` green.
- [ ] AC2: any hint, file name or claim in §12 that turned out wrong is fixed on `main`.
- [ ] AC3: §12 says where the solutions are.

## Out of scope
- Merging solutions into `main` (they stay exercises).

## Tasks
- [ ] 1. Level 1: EARTH — verify: balance test
- [ ] 2. Level 2: Flee — verify: engine test
- [ ] 3. Level 3: lease — verify: Postgres test
- [ ] 4. Level 4: SSE live battle — verify: API test + curl
- [ ] 5. Level 5: leaderboard — verify: API test, ModularityTest
- [ ] 6. Level 6: Channel fan-out — verify: claim-count test
- [ ] 7. Level 7: metered repository — verify: unit test + /actuator/metrics
- [ ] 8. Level 8: sealed Battle state — verify: existing tests
- [ ] 9. Capstone: Gradle subprojects — verify: check green (if feasible)
- [ ] 10. Fix §12 on main and point at the branches — verify: read-through

## Notes
