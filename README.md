# RootSMB

**RootSMB** is a rooted Android companion app for running and managing a personal SMB/NAS server, a browser-based file server, and wireless screen tools.

It provides a native Jetpack Compose control panel and a standalone Alpine runtime, with legacy Termux support for existing installations.

[![Build Android APK](https://github.com/Tonight37/RootSMB/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/Tonight37/RootSMB/actions/workflows/build-apk.yml)
[![Latest release](https://img.shields.io/github/v/release/Tonight37/RootSMB)](https://github.com/Tonight37/RootSMB/releases/latest)

## Screenshots

These are real captures from the RootSMB Android app and its browser-based admin dashboard. Expand to browse the screenshots.

<details>
<summary>View app and admin screenshots</summary>
<br>

<table>
  <tr>
    <td align="center"><strong>Android app · Control</strong><br><img src="public/assets/screenshots/scrcpy_2027-01-02_04-00-39-430.png" alt="RootSMB Android control screen" width="160"></td>
    <td align="center"><strong>Web admin · Status</strong><br><img src="public/assets/screenshots/Screenshot_20270102_041659_Edge.jpg" alt="RootSMB web admin dashboard" width="160"></td>
  </tr>
  <tr>
    <td align="center"><strong>Web admin · Movie tools</strong><br><img src="public/assets/screenshots/Screenshot_20270102_041724_Edge.jpg" alt="RootSMB movie conversion tools" width="160"></td>
    <td align="center"><strong>Web admin · Screen tools</strong><br><img src="public/assets/screenshots/Screenshot_20270102_041807_Edge.jpg" alt="RootSMB wireless screen configuration" width="160"></td>
  </tr>
  <tr>
    <td align="center"><strong>Web admin · Terminal</strong><br><img src="public/assets/screenshots/Screenshot_20270102_041820_Edge.jpg" alt="RootSMB admin terminal" width="160"></td>
    <td align="center"><strong>Web admin · Appearance</strong><br><img src="public/assets/screenshots/Screenshot_20270102_041844_Edge.jpg" alt="RootSMB customization studio" width="160"></td>
  </tr>
</table>
</details>

## Main features

### SMB and web file server

- Start, stop, or restart the SMB, web, and admin services independently.
- Configure SMB identity, credentials, share names and paths, SMB protocol, fallback port, web root, and service ports.
- Connect through SMB or manage files in a browser on the local network.
- Choose **FileBrowser Quantum**, **Classic File Browser**, or **miniserve** as the web backend.
- Keep the previous web backend available if an update or startup check fails.
- Update FileBrowser Quantum from the app or with `smb webupdate`.
- View live SMB, web, admin, and installation logs.

### Extra users

- Create, edit, disable, enable, and delete additional SMB and web users.
- Assign each user one or more folders.
- Use read-only or read/write access per folder.
- Synchronize users across SMB and the supported web backends.
- Search users and copy connection details.
- View recent SMB connections and web visitor activity.
- Sign out web sessions when supported by the active backend.

### Admin dashboard

The bundled web admin page provides a separate dashboard on the configured admin port:

- User and connected-device management
- Service status and restart controls
- Battery, storage, memory, uptime, and wake-lock information
- Searchable, filterable, downloadable activity logs
- A password-protected terminal mode for `smb` commands
- Watchdog status and automatic service recovery
- Light and dark themes with customizable accent colors

### Download and manage subtitles

The Movies tab in the web admin page includes a complete subtitle workflow:

- Search a movie folder and detect subtitle and embedded-track status.
- Search **SubDL**, **OpenSubtitles**, or both providers.
- Configure a SubDL API key and OpenSubtitles API key.
- Use an optional OpenSubtitles account for downloads.
- Search by movie title, year, season, episode, language, and release information.
- Optionally use OpenSubtitles movie hashing for better exact-match results.
- Download subtitles as clean UTF-8 `.srt` and `.vtt` sidecar files.
- Automatically normalize Arabic Windows-1256, UTF-16, BOM, and Latin-1 subtitle encodings.
- Preserve exact video basenames so players can discover the subtitle files.
- Save exact-match default subtitle pairs for automatic loading.
- Set a specific subtitle as the default.
- Rename and normalize mismatched subtitle names for Quantum and VLC.
- Delete subtitle sidecars from the admin page.
- Embed available subtitle tracks into a new `*.sub.mp4` or `*.sub.mkv` copy.
- Use FFmpeg stream copy for embedded subtitles, preserving the original video and audio.
- Set the default embedded track language and enable embedded-subtitle support in FileBrowser Quantum.

Subtitle provider credentials are stored on the server side in the standalone or Termux runtime.

### Browser-playable movie conversion

Find movies that browsers may not understand and create web-compatible copies without modifying the originals.

- Scan internal storage, an SD card, or another mounted folder.
- Detect container and codec compatibility with `ffprobe`.
- Convert video to browser-friendly H.264/YUV420p MP4 with AAC or MP3 audio.
- Choose the cheapest effective fix:
  - Re-wrap the container when audio and video are already compatible
  - Replace unsupported audio while keeping H.264 video
  - Full re-encode when the codec or pixel format is incompatible
- Preserve source files and create a neighboring `*.web.mp4` copy.
- Check progress and cancel an active conversion job.
- Run conversion from the app, the web admin page, or `smb` commands.

Supported source containers include MKV, MP4, M4V, MOV, AVI, WMV, FLV, TS/M2TS/MTS, MPG/MPEG, VOB, WebM, 3GP, DivX/ASF, and OGV.

```bash
smb movies setup
smb movies check /storage/emulated/0/Movies
smb movies convert /storage/emulated/0/Movies
smb movies status
smb movies stop
```

### Wireless screen tools

- Enable ADB over TCP on port 5555.
- Mirror an Android screen through a browser or the included viewer.
- Capture PNG snapshots and record MP4 clips.
- Save captures to `Pictures/RootSMB` and `Movies/RootSMB`.
- Stream through hardware H.264, WebCodecs/MSE fragmented MP4, or GPU JPEG fallback.
- Choose a screen, camera, or supported isolated virtual display.
- Configure resolution, frame rate, bitrate, codec, transport, and source.
- Optionally hide the physical display, show touch gestures, or keep the device awake.
- Detect encoder capabilities and run mirroring diagnostics.
- Copy a `scrcpy --tcpip=<phone-ip>:5555` command for desktop use.

### Runtime and maintenance

- Run with a bundled architecture-specific Alpine root filesystem.
- Preserve legacy Termux support.
- Deploy, pull, edit, validate, import, and export the bundled `smb` script.
- Install or update standalone runtime packages and web backends.
- Preserve configuration values across script updates.
- Automatically create snapshots before updates and imports, with restore support.
- Compare script edits with a diff view.
- Enable boot-time startup and a foreground keep-alive service.
- Hold app, Termux, or kernel wake locks.
- Run health checks and inspect root, storage, network, process, and service diagnostics.
- Track command history, active jobs, elapsed time, cancellation, and console output.
- Customize the app theme, colors, font, density, and terminal appearance.

## Requirements

- A compatible rooted Android device
  - Magisk
  - KernelSU
  - APatch
- Root granted to RootSMB
- Android 7.0 or newer (`minSdk 24`)
- A local network for SMB, web, and admin access
- FFmpeg for movie conversion and subtitle embedding

> [!WARNING]
> RootSMB changes root-level services and system configuration. It exposes network services and may expose device storage. Only use it on a device and network you control, change default credentials, and keep access behind a trusted LAN.

## Download

Download the latest APK from the [GitHub Releases page](https://github.com/Tonight37/RootSMB/releases/latest).

The GitHub Actions workflow builds and uploads a debug APK. Android may require enabling installation from the selected browser or file manager.

## Getting started

1. Install and open RootSMB.
2. Grant root access when prompted.
3. Open **Config** and set the server name, credentials, share, web root, and ports.
4. Use **Deploy** or **Install Runtime** to prepare the standalone Alpine runtime or legacy Termux environment.
5. Start the required services from **Control**.
6. Open the displayed SMB address, file-browser URL, or admin URL on the local network.

For subtitle management, open the admin page, choose **Movies**, select a folder, open the **Subtitles** tab, and configure one or both providers.

## Runtime modes

### Standalone Alpine

RootSMB bundles architecture-specific Alpine minirootfs assets and can install Samba and supporting components under `/data/local/rootsmb`.

This is the recommended mode for a self-contained setup.

### Legacy Termux

Legacy mode manages the server script from a Termux prefix. Existing Termux installations remain supported.

Use the runtime selector in the app to switch modes. Updated bundled scripts preserve existing configuration values.

## App navigation

| Tab | Purpose |
| --- | --- |
| **Control** | Root status, runtime setup, service controls, telemetry, actions, and live job status |
| **Screen** | Wireless mirroring, ADB, captures, recordings, logs, and diagnostics |
| **Users** | Extra SMB/web accounts, folder permissions, synchronization, and connection details |
| **Config** | Server variables, credentials, storage, network, and web backend settings |
| **Editor** | Script editing, syntax checks, import/export, pull/deploy, diff, and snapshots |
| **Console** | Command output, filters, history, auto-scroll, and job cancellation |

## Script commands

The bundled `smb` script provides service management and diagnostics:

```bash
smb start
smb stop
smb restart
smb status
smb logs
smb doctor
smb passwd
smb autostart on
smb who
smb webupdate
smb movies setup
smb movies check /storage/emulated/0/Movies
smb movies convert /storage/emulated/0/Movies
smb movies status
smb movies stop
smb version
```

Additional commands can control SMB, web, or admin services separately. Availability depends on the deployed script and runtime.

## Building from source

### Prerequisites

- JDK 21
- Android SDK Platform 36 and 37
- Android SDK Build Tools
- Gradle, provided by the repository's Gradle Wrapper

### Build

```bash
./gradlew assembleDebug
```

The generated APK is written to:

```text
app/build/outputs/apk/debug/
```

The build workflow restores and verifies the canonical debug keystore. Local builds use the signing configuration in `app/build.gradle.kts`.

## Tests

Run the JVM and Robolectric suite:

```bash
./gradlew test
```

Run instrumentation tests with a compatible emulator or Android device:

```bash
./gradlew connectedAndroidTest
```

## Project structure

```text
app/src/main/java/com/example/
├── data/       Configuration, repositories, root engine, models, and script parsing
├── remote/     Screen capture, streaming, and fragmented MP4 muxing
├── service/    Boot receiver and foreground keep-alive service
└── ui/         Jetpack Compose screens, components, themes, and state

app/src/main/assets/
├── alpine/     Architecture-specific bundled Alpine root filesystems
└── smb_script.sh
```

## Contributing

Bug reports and focused improvements are welcome. Before submitting a change:

1. Preserve standalone and legacy-Termux behavior.
2. Update tests for state, parser, root-engine, and subtitle changes.
3. Run the relevant Gradle checks.
4. Avoid committing credentials, signing keys, or local SDK configuration.

## License

Original RootSMB code is licensed under the [MIT License](LICENSE).

Bundled Alpine root filesystems and third-party components remain subject to their respective licenses. Review and retain upstream notices when redistributing those components.
