param([Parameter(ValueFromRemainingArguments = $true)] [string[]] $Tasks)

if (-not $Tasks) { $Tasks = @("assemble") }

$jdk = Join-Path $HOME ".jdks\jdk-25.0.5.1+2"
if (-not (Test-Path (Join-Path $jdk "bin\java.exe"))) {
    Write-Host "Java 25 was not found at $jdk. Install Temurin 25 there, or edit this script."
    exit 1
}

$env:JAVA_HOME = $jdk
$env:Path = (Join-Path $jdk "bin") + ";" + $env:Path

foreach ($loader in "fabric", "forge") {
    New-Item -ItemType Directory -Force (Join-Path $PSScriptRoot "projects\$loader\build\test-results") | Out-Null
}

& (Join-Path $PSScriptRoot "gradlew.bat") @Tasks --console=plain "-Porg.gradle.java.installations.auto-download=false" "-Porg.gradle.java.installations.paths=$($jdk -replace '\\', '/')"
exit $LASTEXITCODE
