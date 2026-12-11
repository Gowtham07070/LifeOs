#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
kotlinc core/src/main/kotlin/com/lifeos/core/*.kt core/src/test/kotlin/com/lifeos/core/Smoke.kt -include-runtime -d "$work/tests.jar"
java -jar "$work/tests.jar"
