param([switch]$Village, [switch]$Worksites, [switch]$Forestry, [switch]$Machine, [switch]$Mining, [switch]$Expansion, [switch]$Courtyard, [switch]$Shelter, [switch]$Online)
# Preserve the preceding test world because GameTest does not remove all out-of-template entities.
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
$java17 = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.12.7-hotspot'
if (Test-Path -LiteralPath $java17) { $env:JAVA_HOME = $java17 }
$buildRoot = [System.IO.Path]::GetFullPath((Join-Path $projectRoot 'build'))
$worldPath = Join-Path $buildRoot 'gametest-redesign\world'
if (Test-Path -LiteralPath $worldPath) {
    $worldPath = (Resolve-Path -LiteralPath $worldPath).Path
    $backupRoot = Join-Path $buildRoot 'test-world-backups'
    $destination = [System.IO.Path]::GetFullPath((Join-Path $backupRoot ('release-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))))
    if (-not $worldPath.StartsWith($buildRoot + '\') -or -not $destination.StartsWith($buildRoot + '\')) { throw 'Test world must remain within project/build' }
    New-Item -ItemType Directory -Path $backupRoot -Force | Out-Null
    Move-Item -LiteralPath $worldPath -Destination $destination
}
$gradleArguments = @('--console=plain')
if (-not $Online) {
    # ForgeGradle's online certificate preflight is unnecessary for a cache-only build.
    $gradleArguments += @('--offline', '-Dnet.minecraftforge.gradle.check.certs=false')
}
if ($Village) { $gradleArguments += '-PgameTestNamespaces=automatons_village,automatons_hunting,automatons_housing,automatons_machine' }
if ($Worksites) { $gradleArguments += '-PworksiteTests' }
if ($Forestry) { $gradleArguments += '-PforestryTests' }
if ($Machine) { $gradleArguments += '-PmachineTests' }
if ($Mining) { $gradleArguments += '-PminingTests' }
if ($Expansion) { $gradleArguments += '-PexpansionTests' }
if ($Courtyard) { $gradleArguments += '-PcourtyardTests' }
if ($Shelter) { $gradleArguments += '-PshelterTests' }
& .\gradlew.bat @gradleArguments build runGameTestServer
exit $LASTEXITCODE
