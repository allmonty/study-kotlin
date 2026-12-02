#!/usr/bin/env bash
# The project's single quality gate: format check, lint, compile (warnings as errors), tests, duplication.
# The better-code-agent Stop hook runs this before the agent may finish.
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew --quiet spotlessCheck detekt check
# import blocks are not real duplication
npx --yes jscpd@4 --silent --threshold 3 --min-lines 8 --ignore-pattern "import .*" src
