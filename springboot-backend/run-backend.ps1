# run-backend.ps1
# This script ensures Apache Maven is downloaded locally and runs the Spring Boot backend.

$ErrorActionPreference = "Stop"

# Define local Maven directory
$MavenVersion = "3.9.9"
$MavenDir = Join-Path $PSScriptRoot ".maven"
$MavenZip = Join-Path $PSScriptRoot "apache-maven-$MavenVersion-bin.zip"
$MavenHome = Join-Path $MavenDir "apache-maven-$MavenVersion"
$MvnPath = Join-Path $MavenHome "bin\mvn.cmd"

if (-not (Test-Path $MvnPath)) {
    Write-Host "Local Maven not found. Downloading Apache Maven $MavenVersion..." -ForegroundColor Cyan
    if (-not (Test-Path $MavenDir)) {
        New-Item -ItemType Directory -Path $MavenDir | Out-Null
    }
    
    $DownloadUrl = "https://archive.apache.org/dist/maven/maven-3/$MavenVersion/binaries/apache-maven-$MavenVersion-bin.zip"
    Write-Host "Downloading from $DownloadUrl..." -ForegroundColor Gray
    Invoke-WebRequest -Uri $DownloadUrl -OutFile $MavenZip
    
    Write-Host "Extracting Maven..." -ForegroundColor Cyan
    Expand-Archive -Path $MavenZip -DestinationPath $MavenDir -Force
    
    Write-Host "Cleaning up zip file..." -ForegroundColor Gray
    Remove-Item -Path $MavenZip -Force
    
    Write-Host "Maven installed successfully at $MavenHome" -ForegroundColor Green
} else {
    Write-Host "Found local Maven at $MavenHome" -ForegroundColor Green
}

# Set the environment variable path to include our local Maven bin folder
$env:PATH = "$(Join-Path $MavenHome 'bin');$env:PATH"

# Load environment variables from .env file if it exists
$EnvFile = Join-Path $PSScriptRoot "..\.env"
if (Test-Path $EnvFile) {
    Write-Host "Loading environment variables from $EnvFile..." -ForegroundColor Gray
    Get-Content $EnvFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
            $key, $val = $line -split '=', 2
            $key = $key.Trim()
            $val = $val.Trim().Trim('"').Trim("'")
            [System.Environment]::SetEnvironmentVariable($key, $val, [System.EnvironmentVariableTarget]::Process)
            Write-Host "Set env: $key" -ForegroundColor Gray
        }
    }
}

Write-Host "Starting Spring Boot backend..." -ForegroundColor Cyan
# Start Spring Boot
& $MvnPath spring-boot:run -Dspring-boot.run.profiles=dev

