param(
    [string]$DigitalStudioHome = 'D:\DigitalStudio'
)

$ErrorActionPreference = 'Stop'
$compiler = (Get-Command javac.exe -ErrorAction Stop).Source
$jarTool = Join-Path (Split-Path -Parent $compiler) 'jar.exe'
$libraryPath = Join-Path $DigitalStudioHome 'lib'
if (-not (Test-Path -LiteralPath (Join-Path $libraryPath 'openapi.jar'))) {
    throw "Cannot find openapi.jar in $libraryPath"
}

$buildPath = Join-Path $PSScriptRoot 'build'
$classes = Join-Path $buildPath 'classes'
$package = Join-Path $buildPath 'DigitalStudio-AI-Probe.jar'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
& $compiler '--release' '8' '-classpath' (Join-Path $libraryPath '*') '-d' $classes (Join-Path $PSScriptRoot 'src\digitalstudio\ai\SelectionProbeAction.java')
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed.' }
& $jarTool 'cf' $package '-C' $classes '.' '-C' (Join-Path $PSScriptRoot 'resources') '.'
if ($LASTEXITCODE -ne 0) { throw 'Packaging failed.' }
Write-Output $package
