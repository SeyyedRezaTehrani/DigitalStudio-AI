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
$package = Join-Path $buildPath 'DigitalStudio-AI.jar'
if (Test-Path -LiteralPath $classes) {
    Remove-Item -LiteralPath $classes -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sourceFiles = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Filter '*.java' -Recurse -File | Select-Object -ExpandProperty FullName)
& $compiler '--release' '8' '-encoding' 'UTF-8' '-classpath' (Join-Path $libraryPath '*') '-d' $classes @sourceFiles
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed.' }
& $jarTool 'cf' $package '-C' $classes '.' '-C' (Join-Path $PSScriptRoot 'resources') '.'
if ($LASTEXITCODE -ne 0) { throw 'Packaging failed.' }
Write-Output $package
