param(
    [string]$ReleaseDirectory = '',
    [string]$InstanceDirectory = 'C:\Users\impsh\curseforge\minecraft\Instances\Rackworks Tester'
)
$ErrorActionPreference = 'Stop'
$instanceRoot = (Resolve-Path -LiteralPath $InstanceDirectory).Path
$running = Get-CimInstance Win32_Process -Filter "Name='javaw.exe' OR Name='java.exe'" | Where-Object { $_.CommandLine -and ($_.CommandLine.Replace('/','\') -match [regex]::Escape($instanceRoot)) }
if ($running) { throw 'Save and close Rackworks Tester before installing. No game process or files were changed.' }
$releaseVersion = '0.23.4'
if (-not $ReleaseDirectory) {
    if (Test-Path -LiteralPath (Join-Path $PSScriptRoot "automatons-$releaseVersion.jar")) { $ReleaseDirectory = $PSScriptRoot }
    else { $ReleaseDirectory = Join-Path (Split-Path -Parent $PSScriptRoot) 'build\libs' }
}
$sourceJar = Join-Path $ReleaseDirectory "automatons-$releaseVersion.jar"
$expected = (Get-FileHash -LiteralPath $sourceJar -Algorithm SHA256).Hash
$modsRoot = (Resolve-Path -LiteralPath (Join-Path $instanceRoot 'mods')).Path
$baseJars = @(Get-ChildItem -LiteralPath $modsRoot -File -Filter 'luminancy-*.jar')
if ($baseJars.Count -ne 1 -or $baseJars[0].Name -notmatch '^luminancy-(\d+\.\d+\.\d+)\.jar$' -or
    [version]$Matches[1] -lt [version]'0.5.0') {
    throw 'Install one Luminancy JAR, version 0.5.0 or later, before this add-on.'
}
$guideJar = Join-Path $modsRoot 'guideme-20.1.15.jar'
if (-not (Test-Path -LiteralPath $guideJar)) { throw 'Install required GuideME 20.1.15 before this release. No mod files were changed.' }
$targetJar = Join-Path $modsRoot "automatons-$releaseVersion.jar"
$stagedJar = Join-Path $modsRoot "automatons-$releaseVersion.jar.pending"
$backupRoot = [System.IO.Path]::GetFullPath((Join-Path $instanceRoot ('.automatons-release-backups\' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))))
if (-not $backupRoot.StartsWith($instanceRoot + '\')) { throw 'Backup path outside the designated instance' }
$oldJars = @(Get-ChildItem -LiteralPath $modsRoot -Filter 'automatons-*.jar' -File | Where-Object Name -Match '^automatons-\d+\.\d+\.\d+\.jar$')
foreach ($oldJar in $oldJars) { if ($oldJar.DirectoryName -ne $modsRoot) { throw 'Unexpected mod path' } }
New-Item -ItemType Directory -Path $backupRoot -Force | Out-Null
foreach ($oldJar in $oldJars) { Copy-Item -LiteralPath $oldJar.FullName -Destination (Join-Path $backupRoot $oldJar.Name) }
Copy-Item -LiteralPath $sourceJar -Destination $stagedJar
if ((Get-FileHash -LiteralPath $stagedJar -Algorithm SHA256).Hash -ne $expected) { throw 'Staged JAR hash mismatch; old mods remain installed' }
try {
    foreach ($oldJar in $oldJars) { Remove-Item -LiteralPath $oldJar.FullName }
    Move-Item -LiteralPath $stagedJar -Destination $targetJar
    if ((Get-FileHash -LiteralPath $targetJar -Algorithm SHA256).Hash -ne $expected) { throw 'Installed JAR hash mismatch' }
} catch {
    if (Test-Path -LiteralPath $targetJar) { Remove-Item -LiteralPath $targetJar }
    foreach ($oldJar in $oldJars) { Copy-Item -LiteralPath (Join-Path $backupRoot $oldJar.Name) -Destination $oldJar.FullName -Force }
    throw
}
Write-Output "Installed $targetJar"
Write-Output "SHA256 $expected"
Write-Output "Previous releases preserved in $backupRoot"
