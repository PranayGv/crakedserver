#!/usr/bin/env pwsh
# Build script for LMStudioChatPlugin
# Downloads portable Maven if needed, then builds the plugin JAR

$ErrorActionPreference = "Stop"
$JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot"
$env:JAVA_HOME = $JAVA_HOME
$env:PATH = "$JAVA_HOME\bin;$env:PATH"

$ProjectDir = $PSScriptRoot
$ToolsDir = Join-Path $ProjectDir ".tools"
$MavenVersion = "3.9.6"
$MavenDir = Join-Path $ToolsDir "apache-maven-$MavenVersion"
$MvnCmd = Join-Path $MavenDir "bin\mvn.cmd"

Write-Host "=== LMStudioChatPlugin Build ===" -ForegroundColor Cyan
Write-Host "Using JAVA_HOME: $JAVA_HOME"
Write-Host ""

# Download portable Maven if not present
if (-not (Test-Path $MvnCmd)) {
    Write-Host "Downloading Apache Maven $MavenVersion..." -ForegroundColor Yellow
    New-Item -ItemType Directory -Path $ToolsDir -Force | Out-Null

    $MavenZipUrl = "https://archive.apache.org/dist/maven/maven-3/$MavenVersion/binaries/apache-maven-$MavenVersion-bin.zip"
    $MavenZip = Join-Path $ToolsDir "maven.zip"
    
    Write-Host "  URL: $MavenZipUrl"
    Invoke-WebRequest -Uri $MavenZipUrl -OutFile $MavenZip
    
    Write-Host "  Extracting..."
    Expand-Archive -Path $MavenZip -DestinationPath $ToolsDir -Force
    Remove-Item $MavenZip
    
    Write-Host "Maven installed to: $MavenDir" -ForegroundColor Green
}

Write-Host ""
Write-Host "Building plugin with Maven..." -ForegroundColor Yellow
Write-Host ""

# Run Maven package
& $MvnCmd package -f "$ProjectDir\pom.xml"

if ($LASTEXITCODE -eq 0) {
    Write-Host ""
    Write-Host "=== BUILD SUCCESSFUL ===" -ForegroundColor Green
    $JarFile = Get-ChildItem -Path "$ProjectDir\target" -Filter "*.jar" | Select-Object -First 1
    if ($JarFile) {
        Write-Host "Output JAR: $($JarFile.FullName)" -ForegroundColor Cyan
        
        # Copy to plugins directory
        $PluginsDir = Split-Path $ProjectDir -Parent | Join-Path -ChildPath "plugins"
        $DestPath = Join-Path $PluginsDir $JarFile.Name
        Copy-Item -Path $JarFile.FullName -Destination $DestPath -Force
        Write-Host "Copied to: $DestPath" -ForegroundColor Green
        Write-Host ""
        Write-Host "Plugin is ready! Restart your Minecraft server to load it." -ForegroundColor Green
    }
} else {
    Write-Host ""
    Write-Host "=== BUILD FAILED ===" -ForegroundColor Red
    exit 1
}
