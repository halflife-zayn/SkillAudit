#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
sh scripts/build.sh
java -cp dist/skill-audit.jar SkillAudit --self-test
mkdir -p build/tests
javac -encoding UTF-8 -Xlint:all -cp dist/skill-audit.jar -d build/tests tests/skillaudit/*.java
java -cp "dist/skill-audit.jar:build/tests" skillaudit.SkillAuditReliabilityTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.ObjectOrientedDesignTest
