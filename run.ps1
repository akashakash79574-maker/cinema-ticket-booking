param(
    [int]$Port = 8080
)

$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

function Find-JdkBin {
    if (Get-Command javac -ErrorAction SilentlyContinue) {
        return ""
    }
    $candidates = @()
    if ($env:JAVA_HOME) {
        $candidates += Join-Path $env:JAVA_HOME "bin"
    }
    $jdkRoot = Join-Path $env:USERPROFILE ".jdks"
    if (Test-Path $jdkRoot) {
        Get-ChildItem $jdkRoot -Directory | Sort-Object Name -Descending | ForEach-Object {
            $candidates += Join-Path $_.FullName "bin"
        }
    }
    foreach ($dir in @("C:\Program Files\Java", "C:\Program Files\Eclipse Adoptium", "C:\Program Files\Microsoft")) {
        if (Test-Path $dir) {
            Get-ChildItem $dir -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | ForEach-Object {
                $candidates += Join-Path $_.FullName "bin"
            }
        }
    }
    foreach ($bin in $candidates) {
        if (Test-Path (Join-Path $bin "javac.exe")) {
            return $bin
        }
    }
    throw "Could not find javac. Please install JDK 17+ or set JAVA_HOME."
}

$bin = Find-JdkBin
$javac = if ($bin) { Join-Path $bin "javac.exe" } else { "javac" }
$java  = if ($bin) { Join-Path $bin "java.exe"  } else { "java" }

if (-not (Test-Path "out")) {
    New-Item -ItemType Directory -Path "out" | Out-Null
}

Write-Host "Compiling Java sources..." -ForegroundColor Cyan
$sources = Get-ChildItem -Path "src" -Filter "*.java" | Select-Object -ExpandProperty FullName
& $javac -d out $sources
if ($LASTEXITCODE -ne 0) {
    throw "Java compilation failed."
}

Write-Host "Starting CineLux server on http://localhost:$Port ..." -ForegroundColor Green
& $java -cp out Main $Port
