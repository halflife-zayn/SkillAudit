$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'build.ps1')
Push-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
try {
    & java -cp 'dist/skill-audit.jar' SkillAudit --self-test
    if ($LASTEXITCODE -ne 0) { throw 'Scanner self-test failed.' }
    New-Item -ItemType Directory -Path 'build/tests' -Force | Out-Null
    $testSources = @(Get-ChildItem -LiteralPath 'tests/skillaudit' -Filter '*.java' -File | ForEach-Object { $_.FullName })
    & javac -encoding UTF-8 -Xlint:all -cp 'dist/skill-audit.jar' -d 'build/tests' @testSources
    if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed.' }
    $classpath = "dist/skill-audit.jar$([IO.Path]::PathSeparator)build/tests"
    foreach ($test in @('skillaudit.SkillAuditReliabilityTest', 'skillaudit.ObjectOrientedDesignTest', 'skillaudit.SkillAuditInputTest', 'skillaudit.AgentThreatTest', 'skillaudit.ThreatLimitsTest', 'skillaudit.ImplementationReferenceTest', 'skillaudit.DocumentPrecisionTest', 'skillaudit.ContextCalibrationTest', 'skillaudit.CalibrationEvaluationTest', 'skillaudit.ExternalFeedbackTest', 'skillaudit.PrecisionMaintenanceTest', 'skillaudit.EvidencePresentationTest', 'skillaudit.PathFeedbackTest', 'skillaudit.ReviewContextTest', 'skillaudit.ConsolidatedRegressionTest')) {
        & java -cp $classpath $test
        if ($LASTEXITCODE -ne 0) { throw "Test failed: $test" }
    }
} finally { Pop-Location }

