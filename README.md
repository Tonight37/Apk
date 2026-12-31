# RootSMB

**RootSMB** is a Kotlin and Jetpack Compose Android app for running and managing a Samba/NAS server on a rooted Android device. It combines a native control panel with a standalone Alpine runtime or legacy Termux integration, a browser file interface, a remote admin interface, and wireless screen tools.

[![Build Android APK](https://github.com/Tonight37/RootSMB/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/Tonight37/RootSMB/actions/workflows/build-apk.yml)
[![Latest release](https://img.shields.io/github/v/release/Tonight37/RootSMB)](https://github.com/Tonight37/RootSMB/releases/latest)

## Features

### Server and storage

- Start, stop, restart, and monitor Samba, the web file server, and the admin server.
- Configure SMB server name, login, password, share name, share path, SD-card share, protocol version, and service ports.
- Connect through SMB or browse and manage files from a browser on the local network.
- Use one of three web backends:
  - **FileBrowser Quantum** for the modern web interface
  - **Classic File Browser**
  - **miniserve** as a lightweight fallback
- Create, edit, and remove additional web users and synchronize their access with the server configuration.
- View SMB connections and web-page activity, including the latest request activity.
- Run server commands and receive filtered console output with command history.
- Inspect root, storage, network, process, service, wake-lock, and runtime diagnostics.

### Browser-playable movie conversion

RootSMB can find movies that browsers may not understand and make web-compatible copies without changing the originals.

- Scan an internal-storage, SD-card, or other mounted folder for supported movie formats.
- Detect container and codec compatibility using `ffprobe`, including video codec, audio codec, pixel format, profile, wrapper, and duration.
- Create a neighboring `*.web.mp4` copy for direct browser playback.
- Automatically choose the cheapest effective fix:
  - **Re-wrap** when the picture and sound are already compatible but the container is not.
  - **Fix sound** when compatible H.264 video is paired with unsupported audio such as DTS or Dolby formats.
  - **Full re-encode** when the video codec or pixel format is not broadly browser-compatible.
- Preserve source files; web copies are added beside the original movie.
- Show scan progress, conversion progress, status, and errors.
- Select or convert movies from the bundled admin page's Movies tab.
- Stop a running conversion job or inspect it through the `smb movies` commands.

Supported source extensions include MKV, MP4, M4V, MOV, AVI, WMV, FLV, TS/M2TS/MTS, MPG/MPEG, VOB, WebM, 3GP, DivX/ASF, and OGV. The intended browser baseline is H.264/YUV420p video with AAC or MP3 audio inside MP4.

```bash
smb movies setup
smb movies check /storage/emulated/0/Movies
smb movies convert /storage/emulated/0/Movies
smb movies status
smb movies stop
```

The standalone runtime installs the required ffmpeg tools when using **Movies Setup** or `smb movies setup`.

### Wireless screen tools

- Enable ADB over TCP and start a wireless screen session.
- Mirror the screen through a browser or open the included viewer.
- Capture PNG snapshots and record MP4 clips.
- Save screenshots and recordings to `Pictures/RootSMB` and `Movies/RootSMB`.
- Stream with hardware H.264, WebCodecs/MSE fragmented MP4, or GPU JPEG fallback.
- Choose screen, camera, or isolated virtual-display sources where supported.
- Configure resolution, frame rate, bitrate, codec, transport, and source.
- Optionally turn off the physical display, show touch gestures, or keep the device awake.
- Detect Android API support and available encoder capabilities.

### Runtime and maintenance

- Run with a bundled architecture-specific Alpine root filesystem without requiring Termux.
- Continue to support legacy Termux installations and preserve configuration when deploying updated scripts.
- Deploy and update the bundled `smb` script.
- Install or update the standalone runtime and selected web backend.
- Save automatic snapshots before updates and imports, with restore support.
- Edit, validate, import, export, deploy, or pull server scripts.
- Enable automatic startup for SMB, web, admin, and keep-alive services after reboot.
- Manage app and kernel wake locks.
- Update FileBrowser Quantum while retaining the previous backend if an update fails.
- Provide live log views for SMB, web, admin, and installation activity.

## Requirements

- A compatible rooted Android device:
  - Magisk
  - KernelSU
  - APatch
- Root granted to RootSMB
- Android 7.0 or newer (`minSdk 24`)
- A local network connection for SMB and browser access
- FFmpeg tools for movie conversion, installed through **Movies Setup** or `smb movies setup`

> [!WARNING]
> RootSMB performs root-level service and system configuration. Grant root access and enable network services only on devices you control. Use strong credentials, keep the device and LAN trusted, and do not expose RootSMB to public or untrusted networks.

## Download

Download the latest APK from the [GitHub Releases page](https://github.com/Tonight37/RootSMB/releases/latest).

The build workflow produces a debug APK. Android may require enabling installation from the selected browser or file manager.

## Getting started

1. Install and open RootSMB.
2. Grant root access when prompted.
3. Open **Config** and set the server name, login, password, share, web/admin ports, and protocol settings.
4. Use **Deploy** or **Install Runtime** to prepare the standalone Alpine runtime or legacy Termux environment.
5. Start SMB, web, and admin services from **Control**.
6. Connect to the displayed SMB address, file-browser URL, or admin URL on the local network.

The standalone runtime does not require Termux. Legacy Termux mode remains available for devices already using Termux.

## Runtime modes

### Standalone Alpine

RootSMB can install a bundled Alpine minirootfs and the required Samba and supporting components under a standalone prefix.

This is the recommended mode for a self-contained setup.

### Legacy Termux

Legacy mode manages the server script from a Termux prefix. The script and runtime must remain compatible with the installed Termux environment.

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
smb movies setup
smb movies check /storage/emulated/0/Movies
smb movies convert /storage/emulated/0/Movies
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
├── data/       Configuration, repositories, root engine, models, and script parsing
├── remote/     Screen capture, streaming, and fragmented MP4 muxing
├── service/    Boot receiver and foreground keep-alive service
└── ui/         Jetpack Compose screens, components, and state

app/src/main/assets/
├── alpine/     Architecture-specific bundled Alpine root filesystems
└── smb_script.sh
```

## Security

- RootSMB exposes network services and may expose device storage through SMB and the web interface.
- Change the default credentials before use.
- Prefer a private or trusted local network.
- Review service ports and configured share paths before starting the server.
- The app blocks or confirms destructive commands in many workflows, but root access should always be treated as full device access.
- Movie conversion creates copies beside originals and does not intentionally modify or delete source media.
- RootSMB is intended for personal devices and controlled LAN environments, not public or untrusted networks.

## Contributing

Bug reports and focused improvements are welcome. Before submitting a change:

1. Preserve standalone and legacy-Termux behavior.
2. Add or update tests for state, parser, and root-engine changes.
3. Run the relevant Gradle checks.
4. Avoid committing credentials, signing keys, or local SDK configuration.

## License

Original RootSMB code is licensed under the [MIT License](LICENSE).

Bundled Alpine root filesystems and other third-party components remain subject to their respective licenses. Review and retain the applicable upstream notices when redistributing those components.
