param(
    [string]$Version = "1.0.0"
)

$ErrorActionPreference = "Stop"
if ($Version -notmatch '^[0-9]+(\.[0-9]+){0,2}$') {
    throw "Version must contain one to three numeric components (for example 1.0.0)."
}

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RootDir = Split-Path -Parent $ScriptDir
$ProjectDir = Join-Path $RootDir "src/alice"
$DistDir = if ($env:ALICE_DIST_DIR) { $env:ALICE_DIST_DIR } else { Join-Path $RootDir "dist/desktop" }
$AppImageDir = Join-Path $DistDir "app-image"
$ArtifactDir = Join-Path $DistDir "artifacts"
$InputDir = Join-Path $ProjectDir "target/jpackage-input"

$JPackage = if ($env:JAVA_HOME) {
    Join-Path $env:JAVA_HOME "bin/jpackage.exe"
} else {
    (Get-Command jpackage.exe -ErrorAction Stop).Source
}
if (-not (Test-Path $JPackage)) {
    throw "jpackage was not found. Run with a Java 21 JDK and JAVA_HOME set."
}

if (Test-Path $DistDir) {
    Remove-Item -Recurse -Force $DistDir
}
New-Item -ItemType Directory -Force $AppImageDir, $ArtifactDir | Out-Null

Push-Location $ProjectDir
try {
    & .\mvnw.cmd --batch-mode -DskipTests clean package
    if ($LASTEXITCODE -ne 0) { throw "Maven package failed with exit code $LASTEXITCODE." }
    Copy-Item "target/alice-desktop.jar" $InputDir
} finally {
    Pop-Location
}

$CommonOptions = @(
    "--name", "ALICE",
    "--description", "Asset Ledger and Identity Chain for Enterprises",
    "--vendor", "A.L.I.C.E. Student Project",
    "--copyright", "Copyright 2026 A.L.I.C.E. Team",
    "--app-version", $Version,
    "--input", $InputDir,
    "--main-jar", "alice-desktop.jar",
    "--main-class", "com.alice.ui.DesktopLauncher",
    "--add-modules", "java.se,jdk.crypto.ec,jdk.unsupported",
    "--java-options", "-Dfile.encoding=UTF-8"
)
$WindowsOptions = @(
    "--win-menu",
    "--win-menu-group", "A.L.I.C.E.",
    "--win-shortcut",
    "--win-dir-chooser",
    "--win-per-user-install"
)

& $JPackage @CommonOptions --type app-image --dest $AppImageDir
if ($LASTEXITCODE -ne 0) { throw "jpackage app-image failed with exit code $LASTEXITCODE." }

$Architecture = switch ($env:PROCESSOR_ARCHITECTURE) {
    "AMD64" { "x64" }
    "ARM64" { "arm64" }
    default {
        if ([string]::IsNullOrWhiteSpace($env:PROCESSOR_ARCHITECTURE)) {
            "unknown"
        } else {
            ($env:PROCESSOR_ARCHITECTURE).ToLowerInvariant()
        }
    }
}
$PortableArchive = Join-Path $ArtifactDir "ALICE-$Version-windows-$Architecture-portable.zip"
Compress-Archive -Path (Join-Path $AppImageDir "ALICE") -DestinationPath $PortableArchive

& $JPackage @CommonOptions @WindowsOptions --type exe --dest $ArtifactDir
if ($LASTEXITCODE -ne 0) { throw "Windows EXE installer creation failed." }

# jpackage names the installer ALICE-<version>.exe. Give the public download an
# unmistakable setup-wizard name; the installed launcher remains ALICE.exe.
$GeneratedInstaller = Join-Path $ArtifactDir "ALICE-$Version.exe"
$SetupInstaller = Join-Path $ArtifactDir "ALICE-Setup-$Version.exe"
if (-not (Test-Path $GeneratedInstaller)) {
    throw "Expected jpackage output was not found: $GeneratedInstaller"
}
Move-Item $GeneratedInstaller $SetupInstaller

Copy-Item (Join-Path $ScriptDir "UNSIGNED-NOTICE.txt") $ArtifactDir
Write-Host "Created Windows $Architecture artifacts:"
Get-ChildItem -File $ArtifactDir | ForEach-Object { Write-Host $_.FullName }
