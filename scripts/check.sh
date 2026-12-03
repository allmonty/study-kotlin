#!/usr/bin/env bash
# The project's single quality gate: format check, lint, compile (warnings as errors), tests, duplication.
# The better-code-agent Stop hook runs this before the agent may finish.
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew --quiet spotlessCheck detekt check
# jscpd's whole dependency tree is pinned by package-lock.json; npm ci installs exactly that.
[ -x node_modules/.bin/jscpd ] || npm ci --silent --no-audit --no-fund
# import blocks are not real duplication
node_modules/.bin/jscpd --silent --threshold 3 --min-lines 8 --ignore-pattern "import .*" src
