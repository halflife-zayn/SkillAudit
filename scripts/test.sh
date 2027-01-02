#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
sh scripts/build.sh
java -cp dist/skill-audit.jar SkillAudit --self-test
mkdir -p build/tests
javac -encoding UTF-8 -Xlint:all -cp dist/skill-audit.jar -d build/tests tests/skillaudit/*.java
java -cp "dist/skill-audit.jar:build/tests" skillaudit.SkillAuditReliabilityTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.ObjectOrientedDesignTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.SkillAuditInputTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.AgentThreatTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.ThreatLimitsTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.ImplementationReferenceTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.DocumentPrecisionTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.ContextCalibrationTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.CalibrationEvaluationTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.ExternalFeedbackTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.PrecisionMaintenanceTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.EvidencePresentationTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.PathFeedbackTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.ReviewContextTest
java -cp "dist/skill-audit.jar:build/tests" skillaudit.ConsolidatedRegressionTest
