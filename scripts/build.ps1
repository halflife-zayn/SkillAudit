$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $projectRoot
$classes = $null
try {
    New-Item -ItemType Directory -Path 'build', 'dist' -Force | Out-Null
    $classes = Join-Path $projectRoot ('build/classes-' + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $classes | Out-Null
    $sources = @(Get-ChildItem -LiteralPath 'src/skillaudit' -Filter '*.java' -File | ForEach-Object { $_.FullName })
    $sources += @('SkillAudit.java', 'SkillAuditGui.java')
    & javac --release 21 -encoding UTF-8 -Xlint:all -d $classes @sources
    if ($LASTEXITCODE -ne 0) { throw 'Compilation failed. JDK 21 or newer is required.' }
    & jar --create --file 'dist/skill-audit.jar' --main-class SkillAuditGui -C $classes .
    if ($LASTEXITCODE -ne 0) { throw 'JAR creation failed.' }
    Write-Output 'Built dist/skill-audit.jar'
} finally {
    if ($classes -and (Test-Path -LiteralPath $classes)) {
        $resolved = [IO.Path]::GetFullPath($classes)
        $expectedParent = [IO.Path]::GetFullPath((Join-Path $projectRoot 'build'))
        if ([IO.Path]::GetDirectoryName($resolved) -eq $expectedParent -and [IO.Path]::GetFileName($resolved).StartsWith('classes-')) {
            Remove-Item -LiteralPath $resolved -Recurse -Force
        }
    }
    Pop-Location
}
