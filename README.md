# Sienna Virtual

An Android app cloning environment similar to Parallel Space. Run multiple isolated instances of the same app simultaneously on a single device for parallel accounts.

## Features

- **App Cloning**: Create multiple clones of any installed app
- **Storage Isolation**: Each clone gets completely separate data, cache, databases, and SharedPreferences
- **Parallel Execution**: Run multiple clones simultaneously alongside the original app
- **Device ID Randomization**: Generate unique IMEI, Android ID per clone for privacy
- **Signature Spoofing**: Clones appear with host app's signature for compatibility
- **Fake GPS**: Set custom location per clone for location-based apps
- **Network Control**: Configure network access per clone
- **Icon Badges**: Visual identification of clones with numbered/lettered badges

## Architecture

```
Sienna Virtual UI (Host App - Jetpack Compose)
    ↓
Virtual Core Engine (VirtualEngine, VActivityManager, VPackageManager, VStorageManager)
    ↓
Sandbox Container (20 processes :p0-:p19 with Stub Components)
    ↓
Android Framework Services (Hooked via Binder Proxies)
    ↓
Native PLT Hooks (File redirection, libc interception)
```

### Core Components

1. **VirtualEngine** - Singleton controller initializing all subsystems
2. **VContextWrapper** - Redirects all storage paths to virtualized locations
3. **ActivityThreadHook** - Intercepts activity launches to substitute stub→target components
4. **LoadedApkHook** - Provides virtualized resources and classloaders
5. **BinderInvocationHandler** - Dynamic proxies for system service interception
6. **VFileSystem** - Coordinates Java/native path redirection
7. **Native Hooks** - C/C++ PLT hooking for libc file operations

### Project Structure

```
SiennaVirtual/
├── app/                    # Host UI Module (Jetpack Compose)
├── virtual-core/           # Virtual Engine & Framework Core
│   ├── client/             # VContextWrapper, ActivityThreadHook, LoadedApkHook
│   ├── service/            # VActivityManager, VPackageManager, VStorageManager
│   ├── hook/               # BinderInvocationHandler, HookManager
│   ├── stub/               # StubActivity, StubService, StubProvider
│   └── vfs/                # VFileSystem, PathRedirector
├── virtual-native/         # C/C++ PLT Hooking & Native VFS
│   ├── hook/               # PLT hooking, file operation interception
│   └── vfs/                # Native path resolution
└── common/                 # Shared Models (AppInfo, CloneConfig, ProcessRecord)
```

## Requirements

- Android 10 (API 29) or higher
- `QUERY_ALL_PACKAGES` permission (for app listing)
- `MANAGE_EXTERNAL_STORAGE` permission (for virtual external storage)
- 64-bit device (arm64-v8a, x86_64)

## Building

### Quick Start (Local)

```bash
# Clone the repository
git clone https://github.com/sienna-virtual/sienna-virtual.git
cd sienna-virtual

# Generate Gradle wrapper (first time only)
./generate-wrapper.sh    # Linux/macOS
# or
./generate-wrapper.ps1   # Windows PowerShell

# Configure SDK/NDK paths
cp local.properties.example local.properties
# Edit local.properties with your SDK/NDK paths

# Build debug APK
./gradlew assembleDebug
```

### Build Commands

| Command | Description |
|---------|-------------|
| `./gradlew assembleDebug` | Build debug APK |
| `./gradlew assembleRelease` | Build signed release APK (requires keystore) |
| `./gradlew bundleRelease` | Build signed AAB for Play Store |
| `./gradlew clean` | Clean build outputs |
| `./gradlew lintDebug` | Run lint checks |
| `./gradlew testDebugUnitTest` | Run unit tests |

### GitHub Actions CI/CD

Automatic builds on push/PR/tag. See [`.github/workflows/build.yml`](.github/workflows/build.yml).

**Artifacts available:**
- Debug APK (30-day retention)
- Release APK (30-day retention)
- AAB Bundle (30-day retention)

**Create a release:**
```bash
git tag v1.0.0
git push origin v1.0.0
```

### Release Signing Setup

```bash
# 1. Generate keystore
keytool -genkeypair -alias sienna-virtual -keyalg RSA -keysize 2048 -validity 10000 -keystore release.keystore

# 2. Configure signing
cp keystore.properties.example keystore.properties
# Edit keystore.properties with your keystore details

# 3. Build release
./gradlew assembleRelease
```

For GitHub Actions, add secrets: `KEYSTORE_FILE` (base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

## Installation

1. Enable "Install unknown apps" for your file manager/browser
2. Transfer the APK to your device
3. Install and grant all requested permissions
4. Launch Sienna Virtual
5. Tap "+" to create your first clone

## Usage

1. **Create a Clone**: Tap the floating action button, select an app, customize name/badge
2. **Launch a Clone**: Tap the play button on any clone card
3. **Manage Clones**: Long-press or use the menu for settings, delete, backup
4. **Configure**: Per-clone settings for device ID, GPS, network, signature spoofing

## Permissions

| Permission | Purpose |
|------------|---------|
| `QUERY_ALL_PACKAGES` | Scan installed apps for cloning |
| `MANAGE_EXTERNAL_STORAGE` | Virtual external storage access |
| `REQUEST_INSTALL_PACKAGES` | Install cloned APKs |
| `INTERNET` | Network access for cloned apps |
| `FOREGROUND_SERVICE` | Keep virtual engine running |
| `SYSTEM_ALERT_WINDOW` | Overlay permissions (if needed) |

## Technical Details

### Storage Isolation

Each clone gets a unique virtual user ID (0-19) and isolated storage:

```
/data/data/com.sienna.virtual/virtual/data/user/<userId>/<packageName>/
├── files/
├── cache/
├── databases/
├── shared_prefs/
├── code_cache/
└── lib/
```

External storage:
```
/sdcard/Android/data/com.sienna.virtual/virtual/sdcard/user/<userId>/<packageName>/
├── files/
├── cache/
├── media/
└── obb/
```

### Process Isolation

20 pre-declared processes (`:p0` through `:p19`) each with:
- StubActivity (C0-C19) - 4 launch modes
- StubService (C0-C19)
- StubContentProvider (C0-C19)
- Shared StubBroadcastReceiver

### Compatibility

Tested with:
- WhatsApp, Telegram, Signal
- Instagram, Facebook, Twitter
- Games (PUBG, COD Mobile, etc.)
- Banking apps (with signature spoofing)

Known limitations:
- Apps with heavy native anti-tamper may detect virtualization
- Some system-level apps cannot be cloned
- Android 14+ may require additional compatibility work

## License

Apache License 2.0 - See LICENSE file for details.

## Contributing

1. Fork the repository
2. Create a feature branch
3. Commit your changes
4. Push to the branch
5. Open a Pull Request

## Acknowledgments

Inspired by:
- [VirtualApp](https://github.com/asLody/VirtualApp)
- [VirtualXposed](https://github.com/android-hacker/VirtualXposed)
- [Parallel Space](https://www.lbe.com/parallel_en.html)
- [Octopus](https://github.com/Octopus-App/Octopus)