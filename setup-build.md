# Sienna Virtual - Build Setup Guide

## Prerequisites

### Local Development
- **JDK 17** (Temurin/OpenJDK recommended)
- **Android SDK** (API 34 / Android 14)
- **Android NDK** 26.1.10909125
- **CMake** 3.22.1+
- **Git**

### GitHub Actions (CI/CD)
No local setup needed - builds run on GitHub's hosted runners.

---

## Quick Start (Local Build)

### 1. Clone Repository
```bash
git clone https://github.com/your-username/SiennaVirtual.git
cd SiennaVirtual
```

### 2. Generate Gradle Wrapper
```bash
# Linux/macOS
./gradlew wrapper --gradle-version 8.5

# Windows
gradlew.bat wrapper --gradle-version 8.5
```

### 3. Configure Local SDK Paths
```bash
# Copy example and edit
cp local.properties.example local.properties

# Edit local.properties with your SDK/NDK paths
# Windows example:
# sdk.dir=C:\\Users\\yourname\\AppData\\Local\\Android\\Sdk
# ndk.dir=C:\\Users\\yourname\\AppData\\Local\\Android\\Sdk\\ndk\\26.1.10909125
```

### 4. Configure Signing (Release Builds Only)
```bash
# Copy example and edit
cp keystore.properties.example keystore.properties

# Edit keystore.properties with your keystore info:
# storeFile=../keystore/release.keystore
# storePassword=your_password
# keyAlias=sienna-virtual
# keyPassword=your_password
```

### 5. Build Debug APK
```bash
# Linux/macOS
./gradlew assembleDebug

# Windows
gradlew.bat assembleDebug
```

### 6. Install on Device
```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

---

## Build Commands Reference

| Command | Description |
|---------|-------------|
| `./gradlew assembleDebug` | Build debug APK |
| `./gradlew assembleRelease` | Build signed release APK |
| `./gradlew bundleRelease` | Build signed AAB for Play Store |
| `./gradlew clean` | Clean build outputs |
| `./gradlew lintDebug` | Run lint checks |
| `./gradlew testDebugUnitTest` | Run unit tests |
| `./gradlew connectedAndroidTest` | Run instrumented tests (requires device) |

---

## GitHub Actions CI/CD

### Automatic Builds
The workflow at `.github/workflows/build.yml` runs on:
- **Push** to `main` or `develop` branches
- **Pull requests** to `main` or `develop`
- **Tag pushes** matching `v*` (e.g., `v1.0.0`)
- **Manual trigger** via workflow_dispatch

### Artifacts Produced
- **Debug APK**: `app-debug` (30-day retention)
- **Release APK**: `app-release` (30-day retention)
- **AAB Bundle**: `app-bundle` (30-day retention)

### Releases
When you push a tag like `v1.0.0`:
1. Release APK and AAB are built
2. GitHub Release is created automatically
3. Artifacts are attached to the release

### Manual Build Trigger
Go to Actions → Build Sienna Virtual → Run workflow → Select `debug` or `release`

---

## Signing Setup for Release Builds

### Generate Keystore
```bash
keytool -genkeypair \
  -alias sienna-virtual \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -keystore release.keystore \
  -storepass your_password \
  -keypass your_password \
  -dname "CN=Sienna Virtual, OU=Development, O=Sienna Virtual, L=City, ST=State, C=US"
```

### GitHub Secrets (for CI Release Builds)
Add these secrets in GitHub Repository Settings → Secrets → Actions:

| Secret Name | Value |
|-------------|-------|
| `KEYSTORE_FILE` | Base64 encoded keystore file |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias (e.g., `sienna-virtual`) |
| `KEY_PASSWORD` | Key password |

### Encode Keystore for GitHub
```bash
base64 -w 0 release.keystore | pbcopy  # macOS
base64 -w 0 release.keystore | clip     # Windows (PowerShell: [Convert]::ToBase64String([IO.File]::ReadAllBytes("release.keystore")) | Set-Clipboard)
```

---

## Troubleshooting

### Gradle Wrapper Missing
```bash
gradle wrapper --gradle-version 8.5
# or download from https://services.gradle.org/distributions/gradle-8.5-bin.zip
```

### NDK Not Found
```bash
# Install via SDK Manager
sdkmanager "ndk;26.1.10909125"

# Or set in local.properties
ndk.dir=/path/to/ndk/26.1.10909125
```

### CMake Not Found
```bash
sdkmanager "cmake;3.22.1"
```

### Out of Memory
Increase Gradle heap in `gradle.properties`:
```properties
org.gradle.jvmargs=-Xmx8g -XX:MaxMetaspaceSize=2g
```

### Native Build Fails
```bash
# Clean native build cache
./gradlew clean
rm -rf .cxx .externalNativeBuild
./gradlew assembleDebug
```

---

## APK Locations

| Build Type | Location |
|------------|----------|
| Debug | `app/build/outputs/apk/debug/app-debug.apk` |
| Release | `app/build/outputs/apk/release/app-release.apk` |
| AAB | `app/build/outputs/bundle/release/app-release.aab` |

---

## Device Installation

### Enable Unknown Sources
Settings → Security → Install unknown apps → Allow for your file manager

### Install via ADB (Recommended)
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Install via File Transfer
1. Copy APK to device
2. Open with file manager
3. Tap to install

---

## Required Permissions on Device

On first launch, grant these permissions:
- **All files access** (`MANAGE_EXTERNAL_STORAGE`) - for virtual storage
- **Query all packages** (`QUERY_ALL_PACKAGES`) - to list installable apps
- **Install unknown apps** - for installing cloned APKs

---

## Support

- **Issues**: GitHub Issues
- **Discussions**: GitHub Discussions
- **Wiki**: Project Wiki for detailed documentation