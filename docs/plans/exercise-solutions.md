# Plan: Exercise solutions

Status: done
Roadmap: Exercise solutions

## Goal
Every level of the walkthrough §12 ladder has a reference solution on its own branch, and every hint in §12 is proven by actually solving the level.

## Acceptance criteria
- [x] AC1: branches `solution/01-earth` … `solution/08-sealed-state` (and `solution/09-subprojects` if feasible) exist on GitHub, each cut from `main`, each with the level's proof test, with `scripts/check.sh` green.
- [x] AC2: any hint, file name or claim in §12 that turned out wrong is fixed on `main`.
- [x] AC3: §12 says where the solutions are.

## Out of scope
- Merging solutions into `main` (they stay exercises).

## Tasks
- [x] 1. Level 1: EARTH — verify: balance test
- [x] 2. Level 2: Flee — verify: engine test
- [x] 3. Level 3: lease — verify: Postgres test
- [x] 4. Level 4: SSE live battle — verify: API test + curl
- [x] 5. Level 5: leaderboard — verify: API test, ModularityTest
- [x] 6. Level 6: Channel fan-out — verify: claim-count test
- [x] 7. Level 7: metered repository — verify: unit test + /actuator/metrics
- [x] 8. Level 8: sealed Battle state — verify: existing tests
- [ ] 9. Capstone: Gradle subprojects — verify: check green (if feasible). Not done: hints reviewed instead, see Notes
- [x] 10. Fix §12 on main and point at the branches — verify: read-through

## Notes
- Capstone skipped as a solution: the split forces moving most integration tests (they reach into other modules' internals), a test app per module, and a decision on migrations; a day-long reference diff. Its hint now lists those blockers instead.
- Hints corrected on main: level 2 (flat flee chance broke the element-advantage spec), level 3 (Duration binding, port signature, lease > max duration), plus missing traps for levels 4–8. Also found the JUnit `Unit?` skip trap (walkthrough §11).
