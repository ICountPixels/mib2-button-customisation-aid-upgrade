#!/bin/bash
# Prüft den gemeinsamen Lyrics-Kern mit JUnit (aus der Gradle-Installation).
set -euo pipefail
cd "$(dirname "$0")"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS || true
JU=${JUNIT:-/opt/gradle/lib/junit-4.13.2.jar:/opt/gradle/lib/hamcrest-core-1.3.jar}
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
javac -nowarn -Xlint:none -encoding UTF-8 -cp "$JU" -d "$T" $(find src test -name '*.java') 2>&1 | grep -v '^Note' || true
java -Dstdout.encoding=UTF-8 -cp "$JU:$T" org.junit.runner.JUnitCore KernTest
