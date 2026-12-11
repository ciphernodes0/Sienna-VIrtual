<#
.SYNOPSIS
Generates Gradle wrapper files for Sienna Virtual

.DESCRIPTION
Downloads and sets up the Gradle wrapper (gradlew, gradlew.bat, gradle-wrapper.jar, gradle-wrapper.properties)
Required for building the project on any machine without pre-installed Gradle.

.NOTES
Run this script from the project root directory.
Requires internet connection to download Gradle distribution.
#>

param(
    [string]$GradleVersion = "8.5",
    [string]$DistributionType = "bin"  # bin or all
)

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "  Sienna Virtual - Gradle Wrapper Setup" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host ""

# Check if we're in the right directory
if (-not (Test-Path "settings.gradle.kts")) {
    Write-Error "Error: Run this script from the project root directory (where settings.gradle.kts exists)"
    exit 1
}

Write-Host "Target Gradle Version: $GradleVersion" -ForegroundColor Yellow
Write-Host "Distribution Type: $DistributionType" -ForegroundColor Yellow
Write-Host ""

# Create gradle/wrapper directory
$wrapperDir = "gradle/wrapper"
if (-not (Test-Path $wrapperDir)) {
    New-Item -ItemType Directory -Path $wrapperDir -Force | Out-Null
    Write-Host "Created directory: $wrapperDir" -ForegroundColor Green
}

# Update gradle-wrapper.properties
$propsFile = "$wrapperDir/gradle-wrapper.properties"
$propsContent = @"
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-$GradleVersion-$DistributionType.zip
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
"@

Set-Content -Path $propsFile -Value $propsContent -Encoding UTF8
Write-Host "Updated: $propsFile" -ForegroundColor Green

# Download gradle-wrapper.jar if not exists
$jarFile = "$wrapperDir/gradle-wrapper.jar"
if (-not (Test-Path $jarFile)) {
    Write-Host "Downloading gradle-wrapper.jar..." -ForegroundColor Yellow
    $jarUrl = "https://github.com/gradle/gradle/raw/v$GradleVersion/gradle/wrapper/gradle-wrapper.jar"

    try {
        Invoke-WebRequest -Uri $jarUrl -OutFile $jarFile -UseBasicParsing
        Write-Host "Downloaded: $jarFile" -ForegroundColor Green
    }
    catch {
        Write-Warning "Failed to download from GitHub. Trying Gradle services..."
        try {
            $fallbackUrl = "https://services.gradle.org/distributions/gradle-$GradleVersion-$DistributionType.zip"
            # Extract wrapper.jar from zip
            $tempZip = "$env:TEMP\gradle-$GradleVersion-$DistributionType.zip"
            Invoke-WebRequest -Uri $fallbackUrl -OutFile $tempZip -UseBasicParsing

            # Extract just the wrapper jar
            Expand-Archive -Path $tempZip -DestinationPath "$env:TEMP\gradle-extract" -Force
            $sourceJar = "$env:TEMP\gradle-extract\gradle-$GradleVersion\gradle\wrapper\gradle-wrapper.jar"
            if (Test-Path $sourceJar) {
                Copy-Item -Path $sourceJar -Destination $jarFile -Force
                Write-Host "Extracted: $jarFile" -ForegroundColor Green
            }
            else {
                Write-Error "Could not find gradle-wrapper.jar in distribution"
                exit 1
            }
        }
        catch {
            Write-Error "Failed to download Gradle wrapper: $_"
            exit 1
        }
    }
}
else {
    Write-Host "Already exists: $jarFile" -ForegroundColor Gray
}

# Verify gradlew exists
if (-not (Test-Path "gradlew")) {
    Write-Warning "gradlew not found - you may need to copy it from a Gradle installation or run 'gradle wrapper' after installing Gradle"
}
else {
    Write-Host "Found: gradlew" -ForegroundColor Green
}

if (-not (Test-Path "gradlew.bat")) {
    Write-Warning "gradlew.bat not found"
}
else {
    Write-Host "Found: gradlew.bat" -ForegroundColor Green
}

# Make gradlew executable (on Unix-like systems)
if (Test-Path "gradlew") {
    try {
        # This works on Windows with Git Bash/WSL
        $null = & git update-index --chmod=+x gradlew 2>$null
    }
    catch { }
}

Write-Host ""
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "  Setup Complete!" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host ""
Write-Host "Next steps:" -ForegroundColor Yellow
Write-Host "  1. Copy local.properties.example to local.properties and configure SDK/NDK paths"
Write-Host "  2. Run ./gradlew assembleDebug to build the debug APK"
Write-Host "  3. For release builds, copy keystore.properties.example to keystore.properties"
Write-Host ""