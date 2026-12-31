# RootSMB

**RootSMB** is a Kotlin and Jetpack Compose Android app for managing a root-accessible SMB/NAS server on a rooted device.

It provides a native control interface for deploying and maintaining the Samba runtime, configuring shares and credentials, monitoring services, reviewing logs, and mirroring or capturing the device screen.

[![Build Android APK](https://github.com/Tonight37/Apk/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/Tonight37/Apk/actions/workflows/build-apk.yml?query=branch%3Amain)
[![Latest release](https://img.shields.io/github/v/release/Tonight37/Apk)](https://github.com/Tonight37/Apk/releases/latest)

## Features

- **Standalone or Termux runtime** — use a bundled Alpine-based runtime without Termux, or manage an existing Termux installation.
- **SMB service control** — start, stop, restart, and monitor Samba from the dashboard.
- **Web and admin interfaces** — manage the local file browser and additional users through the bundled web services.
- **Visual configuration** — edit SMB credentials, shares, network settings, protocol versions, and service ports.
- **Script editor** — validate, import, export, deploy, or pull the server script.
- **Snapshots** — automatically retain restore points before updates and imports.
- **Live console** — run supported server commands or root commands with output filtering and command history.
- **Boot autostart** — optionally start SMB, web, admin, and keep-alive services after a reboot.
- **Wake-lock management** — keep the server responsive by controlling app and kernel wake locks.
- **Wireless screen tools** — configure ADB-over-TCP, mirror the screen, capture snapshots, and record clips.
- **Runtime diagnostics** — view root, storage, network, service, and standalone-runtime status.

## Requirements

- An Android device with a compatible root implementation:
  - Magisk
  - KernelSU
  - APatch
- Root granted to RootSMB
- Android 7.0 or newer (`minSdk 24`)
- A local network connection for SMB and web access

> [!WARNING]
> This app performs root-level service and system configuration. Grant root access and enable network services only on devices you control. Use a strong SMB password and keep the device and local network trusted.

## Download

Download the latest APK from the [GitHub Releases page](https://github.com/Tonight37/Apk/releases/latest).

The build workflow produces a debug APK. Android may require enabling installation from the selected browser or file manager.

## Getting started

1. Install and open RootSMB.
2. Grant root access when prompted.
3. Open **Config** and set the server name, login, password, share, and ports.
4. Review the SMB protocol and network settings.
5. Use **Deploy** or **Install Runtime** to prepare the standalone Alpine runtime or Termux environment.
6. Start the services from the **Control** dashboard.
7. Connect to the displayed SMB address, web page, or admin page on the local network.

The standalone runtime does not require Termux. Legacy Termux mode remains available for devices already using Termux.

## Runtime modes

### Standalone Alpine

RootSMB can bootstrap a bundled Alpine minirootfs and install the required Samba and supporting components directly under a standalone prefix.

This is the recommended mode for a self-contained setup.

### Legacy Termux

Legacy mode installs and manages the server script in a Termux prefix. The script and runtime must remain compatible with the installed Termux environment.

Use the runtime selector in the app to switch modes. Existing configuration values are preserved when an updated bundled script is deployed.

## Built-in script commands

The bundled `smb` script supports service management and diagnostics, for example:

```bash
smb start
smb stop
smb restart
smb status
smb logs
smb doctor
smb passwd
smb autostart on
```

Exact command availability depends on the deployed runtime and script version.

## Building from source

### Prerequisites

- JDK 21
- Android SDK Platform 36 and 37
- Android SDK Build Tools
- Gradle, provided through the repository's Gradle Wrapper

### Build

```bash
./gradlew assembleDebug
```

The generated APK is written to:

```text
app/build/outputs/apk/debug/
```

The repository workflow restores a canonical debug keystore and verifies the APK certificate before uploading it. Local builds use the signing configuration in `app/build.gradle.kts`.

## Tests

Run the JVM and Robolectric test suite:

```bash
./gradlew test
```

Run Android instrumentation tests where a compatible emulator or device is connected:

```bash
./gradlew connectedAndroidTest
```

## Project structure

```text
app/src/main/java/com/example/
├── data/       Repository, root engine, models, and script parsing
├── remote/     Screen capture and streaming support
├── service/    Boot receiver and foreground keep-alive service
└── ui/         Jetpack Compose screens, components, and state

app/src/main/assets/
├── alpine/     Architecture-specific bundled Alpine root filesystems
└── smb_script.sh
```

## Security notes

- RootSMB exposes network services and may expose device storage through SMB.
- Change the default credentials before use.
- Prefer a private or trusted local network.
- Review service ports and configured share paths before starting the server.
- Scripts with destructive commands can be blocked by the app's confirmation and validation logic, but root access should always be treated as full device access.
- The app is intended for personal devices and controlled LAN environments, not for public or untrusted networks.

## Contributing

Bug reports and focused improvements are welcome. Before submitting a change:

1. Preserve existing standalone and legacy-Termux behavior.
2. Add or update tests for state, parser, or root-engine changes.
3. Run the relevant Gradle checks.
4. Avoid committing credentials, signing keys, or local SDK configuration.

## License

Original RootSMB code is licensed under the [MIT License](LICENSE).

Bundled Alpine root filesystems and other third-party components remain subject to their respective licenses. Review and retain the applicable upstream notices when redistributing those components.
