param(
    [string]$DigitalStudioHome = 'D:\DigitalStudio',
    [switch]$RunTests
)

$ErrorActionPreference = 'Stop'
$buildPath = Join-Path $PSScriptRoot 'build'
$classes = Join-Path $buildPath 'classes'
$testClasses = Join-Path $buildPath 'test-classes'
$package = Join-Path $buildPath 'DigitalStudio-AI.jar'
$staging = Join-Path $buildPath 'DigitalStudio-AI.jar.tmp'
New-Item -ItemType Directory -Force -Path $buildPath | Out-Null
# Never let a failed build look successful because an old JAR exists.
foreach ($path in @($package, $staging, $classes, $testClasses)) {
    if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path -Recurse -Force }
}
try {
    $compiler = (Get-Command javac.exe -ErrorAction Stop).Source
    $jarTool = Join-Path (Split-Path -Parent $compiler) 'jar.exe'
    $javaTool = Join-Path (Split-Path -Parent $compiler) 'java.exe'
    $libraryPath = Join-Path $DigitalStudioHome 'lib'
    if (-not (Test-Path -LiteralPath (Join-Path $libraryPath 'openapi.jar'))) {
        throw "Cannot find openapi.jar in $libraryPath"
    }
    if (-not (Test-Path -LiteralPath $jarTool)) { throw 'jar.exe not found beside javac.exe.' }
    New-Item -ItemType Directory -Force -Path $classes | Out-Null
    $sourceFiles = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Filter '*.java' -Recurse -File | Select-Object -ExpandProperty FullName)
    if ($sourceFiles.Count -eq 0) { throw 'No Java sources found.' }
    $libCp = Join-Path $libraryPath '*'
    & $compiler '--release' '8' '-encoding' 'UTF-8' '-classpath' $libCp '-d' $classes @sourceFiles
    if ($LASTEXITCODE -ne 0) { throw 'Compilation failed. Use JDK 9 or newer (17 recommended).' }
    if ($RunTests) {
        New-Item -ItemType Directory -Force -Path $testClasses | Out-Null
        $tests = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'tests') -Filter '*.java' -Recurse -File | Select-Object -ExpandProperty FullName)
        $cp = "$classes;$libCp"
        & $compiler '--release' '8' '-encoding' 'UTF-8' '-classpath' $cp '-d' $testClasses @tests
        if ($LASTEXITCODE -ne 0) { throw 'Regression test compilation failed.' }
        foreach ($test in @('CoreRegression', 'ProtocolRegression', 'DiagnosticRetentionTest')) {
            & $javaTool '-Djava.awt.headless=true' '-classpath' "$testClasses;$cp" "digitalstudio.ai.$test"
            if ($LASTEXITCODE -ne 0) { throw "Regression test failed: $test" }
        }
    }
    & $jarTool 'cf' $staging '-C' $classes '.' '-C' (Join-Path $PSScriptRoot 'resources') '.'
    if ($LASTEXITCODE -ne 0) { throw 'Packaging failed.' }
    $entries = @(& $jarTool 'tf' $staging)
    if ($LASTEXITCODE -ne 0 -or $entries -notcontains 'META-INF/plugin.xml' -or $entries -notcontains 'digitalstudio/ai/AssistantPanel.class') {
        throw 'JAR validation failed.'
    }
    Move-Item -LiteralPath $staging -Destination $package
    Write-Output $package
} catch {
    if (Test-Path -LiteralPath $package) { Remove-Item -LiteralPath $package -Force }
    throw
} finally {
    if (Test-Path -LiteralPath $staging) { Remove-Item -LiteralPath $staging -Force }
}
