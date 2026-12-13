# Exercise the release installer in a disposable instance with a customized legacy handbook.
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$fixture = Join-Path $project ('build/install-check-' + [Guid]::NewGuid().ToString('N'))
$mods = New-Item -ItemType Directory -Path (Join-Path $fixture 'mods') -Force
$custom = New-Item -ItemType Directory -Path (Join-Path $fixture 'resourcepacks/Automatons-Guide') -Force
$page = Join-Path $custom.FullName 'my-page.md'
$options = Join-Path $fixture 'options.txt'
Set-Content -LiteralPath $page -Value '# Custom handbook notes'
Set-Content -LiteralPath $options -Value 'resourcePacks:["file/Other","file/Automatons-Guide"]'
Set-Content -LiteralPath (Join-Path $mods.FullName 'guideme-20.1.15.jar') -Value 'fixture dependency'
Set-Content -LiteralPath (Join-Path $mods.FullName 'automatons-previous.jar') -Value 'fixture previous release'
$pageHash = (Get-FileHash -LiteralPath $page).Hash
$optionsHash = (Get-FileHash -LiteralPath $options).Hash
& (Join-Path $PSScriptRoot 'install_test_instance.ps1') -InstanceDirectory $fixture
& (Join-Path $PSScriptRoot 'install_test_instance.ps1') -InstanceDirectory $fixture
if ((Get-FileHash -LiteralPath $page).Hash -ne $pageHash -or (Get-FileHash -LiteralPath $options).Hash -ne $optionsHash) {
    throw 'Installer changed the player guide or resource selections'
}
$installed = @(Get-ChildItem -LiteralPath $mods.FullName -Filter 'automatons-*.jar')
if ($installed.Count -ne 1 -or (Get-FileHash $installed[0].FullName).Hash -ne (Get-FileHash (Join-Path $project ('build/libs/' + $installed[0].Name))).Hash) {
    throw 'Installed JAR mismatch'
}
if (-not (Get-ChildItem (Join-Path $fixture '.automatons-release-backups') -Recurse -Filter 'automatons-previous.jar')) { throw 'Missing backup' }
Write-Output 'PASS: repeated installation preserved edited pages, resource choices and the previous JAR.'
