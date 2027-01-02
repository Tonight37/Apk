#!/usr/bin/env bash
# ============================================================
# A30s file server manager (v64) -- Standalone Alpine + Termux
# smb-rev: 6400
# smb-patch: 0
# SMB share + FileBrowser Quantum web page (classic File Browser / miniserve fallback) + admin page, one main login (admin / admin123)
#
#   smb start     [all|smb|web|admin]   set everything up and (re)start all or one service
#   smb stop      [all|smb|web|admin]   stop all services, or only one
#   smb restart   [all|smb|web|admin]   restart all services, or only one
#   smb smb       [start|stop|restart|status]   control ONLY the SMB server (smbd/nmbd)
#   smb web       [start|stop|restart|status]   control ONLY the web page (keeps Admin & SMB running)
#   smb admin     [start|stop|restart|status|sync]   control ONLY the user admin page (:8081)
#   smb wakelock  [on|off|status]       hold or release Termux/kernel wake lock
#   smb doctor                          one-shot health check (ports, PIDs, storage, wake lock, agent)
#   smb webupdate get the newest FileBrowser Quantum (keeps the old one if the update fails)
#   smb movies    setup | check | convert | status | stop  -- make movies browsers can't play playable (or use the Movies tab)
#   smb status    what's running, ports, shares, addresses
#   smb test      log in from the phone itself (SMB and web)
#   smb who       devices connected to SMB now
#   smb logs      SMB log  (smb logs web = web page log,
#                           smb logs install = download/install log)
#   smb follow    watch the SMB log live (smb follow web = web page log)
#   smb conf      the settings the servers are really using
#
# NEW since v10 -- extra SMB users, each limited to the folders you pick:
#   smb admin     (re)start only the user admin page:  http://<phone-ip>:8081
#                 (log in with the main login. Add / edit / disable / delete users,
#                  set passwords, pick folders (read-only or read & write), see who
#                  is connected and disconnect them, copy connection details).
#                  Every extra user gets the SAME login on the web page (port 8080) too,
#                  limited to the same folders, with its own read-only / read & write setting.
#   smb users     list the extra users and their folders
#   smb passwd    change the main password for SMB, the web page and the admin page together
#                 (also possible on the admin page, under About)
#   smb autostart on|off|status    bring everything back by itself after a reboot
#   smb install   copy this file to $PREFIX/bin/smb (so the `smb` command is this version)
#   smb logs admin / smb follow admin    the admin page's log (every change is logged)
#   smb version   which version this is
# v13: a watchdog (on the admin page's Status tab) restarts SMB, the web page and the name
#      service if they stop, and shows battery, storage, uptime and what it restarted.
# v14: a new look for the admin page (bottom tabs, light/dark and accent colours), a Log tab
#      (sign-ins, wrong passwords, user changes, restarts: searchable, filterable, downloadable),
#      and the main username can be changed together with the password (About tab).
# v15: an optional Terminal tab on the admin page (switch it on under About): quick buttons for
#      the smb commands, wake lock on/off, free space, reboot..., and a command box. Commands run
#      as the Termux user (or root, if you choose), need the password to unlock, lock again after
#      10 idle minutes and are all written to the Log tab. Sign-ins now survive a restart of the
#      admin page, so "Restart everything" from the page doesn't sign you out.
# v17: the web page is now FileBrowser Quantum (the modern fork: new look, multiple sources, previews).
#      If Quantum can't be downloaded or won't start, the script falls back to classic File Browser, then miniserve,
#      with the same login. Quantum has no way to give one user several folders inside a single source, so each
#      folder an extra user is given becomes its own source (a "drive" in the sidebar). Sources live in Quantum's
#      config file, so the admin page rewrites it and restarts Quantum whenever web users change -- and rebuilds
#      Quantum's user list from its own records (users' sidebar/view settings and share links don't survive that).
#      Extra users need their web password set once more (edit the user on the admin page and type it again).
#      Set WEB_SERVER="filebrowser" below to go back to classic File Browser.
# v19: the Connected tab (and the count at the top) now lists web page visitors next to the SMB ones: who, from which
#      device, and how long ago they last did something. Quantum has no live connections to count, so it is read from
#      Quantum's own request log -- someone counts as connected while they made a request in the last 5 minutes.
#      Quantum is now started with its log clock set to UTC so the times can't be off by a time zone.
# v20: every web visitor on the Connected tab has a Sign out button. Quantum's logins are signed tokens, not live
#      connections, so one person can't be signed out alone: the button replaces the signing key and restarts Quantum,
#      which signs EVERYONE out of the web page at once (they can log straight back in). To keep one person out, use
#      Disable on the Users tab.
# NEW PHONE: 1) root it (Magisk, KernelSU or APatch)   2) install Termux (from F-Droid)   3) put this file in the phone's
#   Download folder   4) in Termux install it as the `smb` command (root reads the file, so Termux needs no storage permission):
#      su -c 'cat /storage/emulated/0/Download/smbV22.sh' > ~/smb.new && bash -n ~/smb.new && mv ~/smb.new $PREFIX/bin/smb && chmod +x $PREFIX/bin/smb && echo INSTALLED
#   5) then run:  smb start     When Magisk/KernelSU asks whether Termux may use root, tap Grant. The rest is automatic.
# v23: the movie tool has a screen on the admin page (the Movies tab): choose any folder (internal storage, SD card or
#      anywhere), Check it, tick the movies to make web copies of, watch the progress, stop it. It needs ffmpeg once:
#      run  smb movies setup  in Termux (the page tells you if it's missing).
# v22: movies that don't play in a browser. A browser only plays MP4 with H.264 picture and AAC/MP3 sound; VLC plays
#      everything, browsers don't. "smb movies check" lists the movies that won't play everywhere and why, and "smb movies
#      convert" makes a web-friendly copy next to each one (Movie.mkv -> Movie.web.mp4), using the cheapest fix that works
#      (re-wrap, or fix just the sound, or a full re-encode). Originals are never touched. Needs ffmpeg (installed for you).
# v21.2: smb start used to restart the web page four times (its self-test makes two throw-away users, and every
#        change to a web user restarts Quantum), sometimes with two restarts overlapping. The self-test users are now
#        ignored by the web page, and restarts take turns (a lock shared by the admin page and this command).
# v21.1: bug-fix release. The admin page now refuses (with a clear message instead of an internal error) any request
#        whose data is the wrong kind, and a username or password can no longer sneak in a trailing new-line.
# v21: works on any rooted phone that has Termux. On a new phone just run this file (bash smbV21.sh): it checks root
#      (and says what to do if Termux hasn't been given it), finds the phone's storage, installs what is missing
#      (Samba, Python, the web page program) and skips what is already there, asks Android not to put Termux to
#      sleep, installs the `smb` command, and ends by listing what it installed. Nothing here is tied to one phone.
#      smb webupdate fetches the newest Quantum (keeping the old one if that fails); QB_VERSION below pins a version.
# Extra users are saved in $PREFIX/var/lib/a30s-admin, so they survive
# `smb start`, `smb stop`, Termux restarts and phone reboots.
#
# File Browser isn't in Termux's package list, so the script searches
# for a working source by itself: GitHub (3 network modes), checksum-
# verified GitHub mirrors, then Alpine Linux mirrors. If none works it
# falls back to miniserve (Termux's own repo) so the web page still
# comes up with the same login. If Termux's curl is broken (a half-
# updated phone: "CANNOT LINK EXECUTABLE curl") the script repairs it
# itself, and it searches Termux's own package mirrors if needed.
# ============================================================

ulimit -f unlimited >/dev/null 2>&1 || true

SMB_USER="admin"
SMB_PASS="admin123"       # SMB and web page use this; keep ' and % out of it
SERVER_NAME="RootSMB"     # max 15 characters, no spaces
SHARE_NAME="storage"
SHARE_PATH="/storage/emulated/0"
SDCARD_SHARE="sdcard"     # name of the SD card share/folder, if a card is inserted
FALLBACK_PORT=8445        # SMB port used when Android blocks 445
MIN_PROTOCOL="SMB2_10"    # SMB1 is off either way

WEB_PORT=8080
WEB_TITLE="RootSMB"       # shown at the top of the web page (no spaces)
WEB_SERVER="quantum"      # quantum (falls back to File Browser, then miniserve) | auto = File Browser, else miniserve
                          # | filebrowser | miniserve
QB_VERSION="latest"       # which Quantum release to download: latest, or one to pin, e.g. v2.0.2-stable
WEB_ROOT="/storage"       # folder the web page shows: /storage = internal storage (emulated/0)
                          # AND the SD card (its own folder); or /storage/emulated/0 = internal only

ADMIN_PORT=8081           # user admin page (add/remove extra SMB users)

# --- download sources (searched in this order) ---
# Public GitHub mirrors: only ever used for the pinned v2.22.0 file, whose
# official SHA-256 is checked, so a mirror cannot slip in a different program.
GH_MIRRORS="https://ghfast.top/ https://gh-proxy.com/ https://ghproxy.net/ https://mirror.ghproxy.com/ https://gh.llkk.cc/ https://github.moeyy.xyz/ https://ghproxy.cc/"
ALPINE_MIRRORS="https://dl-cdn.alpinelinux.org/alpine https://mirrors.edge.kernel.org/alpine https://mirror.leaseweb.com/alpine https://uk.alpinelinux.org/alpine https://mirror.yandex.ru/mirrors/alpine https://mirrors.tuna.tsinghua.edu.cn/alpine https://mirrors.ustc.edu.cn/alpine https://ftp.halifax.rwth-aachen.de/alpine https://mirror.csclub.uwaterloo.ca/alpine https://ftp.acc.umu.se/mirror/alpinelinux.org"
TERMUX_MIRRORS="https://packages.termux.dev/apt/termux-main https://packages-cf.termux.dev/apt/termux-main https://termux.mentality.rip/termux-main https://mirror.accum.se/mirror/termux.dev/termux-main https://mirrors.utermux.dev/termux/termux-main https://termux.3san.dev/termux/termux-main https://mirror.rinarin.dev/termux/termux-main https://termux.niranjan.co/termux-main"
APT_OPTS="-o Acquire::http::Timeout=20 -o Acquire::https::Timeout=20 -o Acquire::Retries=1"
FB_PIN_VERSION="v2.22.0"  # official SHA-256 of this release's files:
FB_PIN_SHA_ARM64="26033be8f05ac10f0557647fea4f6a782e3526d5136b63c74c74a5d20e24e1c3"
FB_PIN_SHA_ARMV7="cd02b1b56be1172082421e5403582ee4e501daaf1af4afd3744170d0bf0ed9a7"
FB_PIN_SHA_AMD64="4017a0c1407bbbd781d4abf4941697a802c448b2d3b818c66a978e39f96c9619"

if [ -z "$PREFIX" ]; then
    # Prefer the location of the script itself so Legacy Termux is never hijacked by an existing Standalone install.
    _self_path=$(readlink -f "$0" 2>/dev/null || echo "$0")
    case "$_self_path" in
        /data/data/com.termux/*)
            PREFIX="/data/data/com.termux/files/usr" ;;
        /data/local/rootsmb/*)
            PREFIX="/data/local/rootsmb/usr" ;;
        *)
            if [ -f /etc/alpine-release ]; then
                PREFIX="/data/local/rootsmb/usr"
            elif [ -d /data/data/com.termux/files/usr/bin ] && [ -x /data/data/com.termux/files/usr/bin/bash ]; then
                PREFIX="/data/data/com.termux/files/usr"
            elif [ -x /data/local/rootsmb/usr/bin/smb-chroot ]; then
                PREFIX="/data/local/rootsmb/usr"
            elif [ -d /data/data/com.termux/files/usr ]; then
                PREFIX="/data/data/com.termux/files/usr"
            fi ;;
    esac
    unset _self_path
fi
[ -n "$PREFIX" ] || { echo "PREFIX is not set (run via RootSMB Standalone or Termux)."; exit 1; }

is_alpine() {
    [ -f /etc/alpine-release ] || [ -f "${PREFIX%/usr}/rootfs/etc/alpine-release" ]
}

# In Standalone mode on the Android host, re-exec transparently inside the Alpine chroot.
if [ ! -f /etc/alpine-release ] && [ -x "$PREFIX/bin/smb-chroot" ]; then
    export PREFIX
    _run_script="$0"
    case "$_run_script" in
        "$PREFIX"/*|"/storage/"*) ;;
        *)
            mkdir -p "$PREFIX/tmp" 2>/dev/null || true
            _staged="$PREFIX/tmp/smb_run_$$.sh"
            if cp -f "$0" "$_staged" 2>/dev/null && chmod 755 "$_staged" 2>/dev/null; then
                _run_script="$_staged"
            fi
            unset _staged ;;
    esac
    exec "$PREFIX/bin/smb-chroot" /bin/bash "$_run_script" "$@"
fi

# Resolve a binary safely for both Standalone Alpine (avoiding #!/system/bin/sh host shims) and Termux.
is_host_shim() {
    [ -f "$1" ] && head -n 1 "$1" 2>/dev/null | grep -q '^#!/system/bin/sh'
}

tool_bin() {
    local name=$1 p found
    if is_alpine; then
        for p in "/usr/sbin/$name" "/usr/bin/$name" "/sbin/$name" "/bin/$name" "/usr/local/sbin/$name" "/usr/local/bin/$name"; do
            if [ -x "$p" ] && ! is_host_shim "$p"; then
                echo "$p"
                return 0
            fi
        done
        found=$(command -v "$name" 2>/dev/null || true)
        if [ -n "$found" ] && [ -x "$found" ] && ! is_host_shim "$found"; then
            echo "$found"
            return 0
        fi
        if [ -x "$PREFIX/bin/$name" ] && ! is_host_shim "$PREFIX/bin/$name"; then
            echo "$PREFIX/bin/$name"
            return 0
        fi
        echo "/usr/bin/$name"
        return 1
    else
        if [ -x "$PREFIX/bin/$name" ]; then
            echo "$PREFIX/bin/$name"
            return 0
        fi
        found=$(command -v "$name" 2>/dev/null || true)
        if [ -n "$found" ] && [ -x "$found" ]; then
            echo "$found"
            return 0
        fi
        echo "$PREFIX/bin/$name"
        return 1
    fi
}

if is_alpine; then
    [ -n "$HOME" ] || HOME="${PREFIX%/usr}/home"
    mkdir -p "$HOME" "$PREFIX/tmp" 2>/dev/null || true
    NOHUP=$(tool_bin nohup 2>/dev/null || true)
    [ -x "$NOHUP" ] && ! is_host_shim "$NOHUP" || NOHUP=""
    LDP=""
else
    NOHUP="$PREFIX/bin/nohup"
    LDP="LD_LIBRARY_PATH=$PREFIX/lib"   # Termux programs need this under su
fi

CONF="$PREFIX/etc/samba/smb.conf"
USERMAP="$PREFIX/etc/samba/smbusers"
LOGDIR="$PREFIX/var/log/samba"
LOGFILE="$LOGDIR/samba.log"

WEB_DIR="$PREFIX/var/lib/a30s-web"
WEB_LOG="$WEB_DIR/web.log"
INSTALL_LOG="$WEB_DIR/install.log"
FB_DB="$WEB_DIR/filebrowser.db"
WEB_ENV="HOME=$WEB_DIR TMPDIR=$PREFIX/tmp"

ADMIN_DIR="$PREFIX/var/lib/a30s-admin"   # extra users live here (survives restarts)
ADMIN_PY="$ADMIN_DIR/smbadmin.py"
ADMIN_LOG="$ADMIN_DIR/admin.log"
ADMIN_INC="$ADMIN_DIR/shares.conf"       # the extra users' shares (smb.conf includes this)
ADMIN_MAIN_A="$ADMIN_DIR/main-$SHARE_NAME.conf"    # protection rule inside the main share (set by the admin page)
ADMIN_MAIN_S="$ADMIN_DIR/main-$SDCARD_SHARE.conf"  # same, inside the SD card share
ADMIN_ENV="HOME=$ADMIN_DIR TMPDIR=$PREFIX/tmp PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1"
BOOT_TERMUX="$HOME/.termux/boot/a30s-smb"     # used by the Termux:Boot app
BOOT_MAGISK="/data/adb/service.d/a30s-smb.sh" # legacy Magisk hook
BOOT_ROOTSMB="/data/adb/service.d/rootsmb-autostart.sh" # RootSMB Magisk/KernelSU hook
BOOT_LOG="$HOME/a30s-boot.log"

# The main username and password can be changed on the admin page (the password also with: smb passwd).
# The new ones are kept in files and win over the ones at the top of this script, so they survive restarts.
if [ -r "$ADMIN_DIR/main.user" ]; then
    _u=$(head -n1 "$ADMIN_DIR/main.user" 2>/dev/null)
    case "$_u" in ""|*[!A-Za-z0-9_.-]*) ;; *) SMB_USER=$_u ;; esac
    unset _u
fi
if [ -r "$ADMIN_DIR/main.pass" ]; then
    _p=$(head -n1 "$ADMIN_DIR/main.pass" 2>/dev/null)
    [ -n "$_p" ] && SMB_PASS=$_p
    unset _p
fi

# ---------- helpers ----------

# quote a value so it can sit safely inside a command that root will run
shq() { local s=$1 q="'"; printf "'%s'" "${s//$q/$q\\$q$q}"; }

_SU_MODE=""
# Normally runs through su (with mount-master when supported). When already root (Standalone chroot or Magisk boot script) runs directly.
as_root() {
    if [ "$(id -u)" = 0 ]; then
        if is_alpine; then
            env -u LD_LIBRARY_PATH -u LD_PRELOAD PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:$PREFIX/bin:/system/bin:/system/xbin:/vendor/bin" /bin/sh -c "$1"
        else
            env -u LD_LIBRARY_PATH -u LD_PRELOAD PATH="/system/bin:/system/xbin:/vendor/bin" /system/bin/sh -c "$1"
        fi
    else
        if [ -z "$_SU_MODE" ]; then
            if su -mm -c true </dev/null >/dev/null 2>&1; then
                _SU_MODE="-mm"
            elif su --mount-master -c true </dev/null >/dev/null 2>&1; then
                _SU_MODE="--mount-master"
            else
                _SU_MODE="plain"
            fi
        fi
        case "$_SU_MODE" in
            plain) su -c "$1" ;;
            *)     su "$_SU_MODE" -c "$1" ;;
        esac
    fi
}

# files/folders this script makes should belong to Termux, even when root runs it
own() {
    [ "$(id -u)" = 0 ] || return 0
    local o
    o=$(stat -c '%u:%g' "$PREFIX" 2>/dev/null) && chown "$o" "$@" 2>/dev/null
    return 0
}
mk() { mkdir -p "$@"; own "$@"; }

# Per-service watchdog hold & intentional-stop markers (prevents the admin watchdog
# from fighting manual stops or double-restarting services during an update).
svc_hold() {
    mk "$ADMIN_DIR" 2>/dev/null
    local now; now=$(date +%s 2>/dev/null || echo 1)
    as_root "printf '%s\n' '$now' > '$ADMIN_DIR/hold.$1'" >/dev/null 2>&1
}
svc_unhold() {
    as_root "rm -f '$ADMIN_DIR/hold.$1'" >/dev/null 2>&1
}
svc_mark_stopped() {
    mk "$ADMIN_DIR" 2>/dev/null
    as_root "touch '$ADMIN_DIR/stopped.$1' && rm -f '$ADMIN_DIR/hold.$1'" >/dev/null 2>&1
}
svc_clear_stopped() {
    local s
    if [ "$1" = all ]; then
        as_root "rm -f '$ADMIN_DIR/stopped.smb' '$ADMIN_DIR/stopped.web' '$ADMIN_DIR/stopped.admin'" >/dev/null 2>&1
    else
        for s in "$@"; do
            as_root "rm -f '$ADMIN_DIR/stopped.$s'" >/dev/null 2>&1
        done
    fi
}
svc_is_stopped() { as_root "test -f '$ADMIN_DIR/stopped.$1'" >/dev/null 2>&1; }

# print AND keep in the install log
log() { echo "$*"; { echo "$*" >> "$INSTALL_LOG"; } 2>/dev/null; }

port_listening() {
    local hex
    hex=$(printf '%04X' "$1" 2>/dev/null)
    if [ -r /proc/net/tcp ] && grep -qiE ":${hex} [0-9A-F]+:[0-9A-F]+ 0A " /proc/net/tcp /proc/net/tcp6 2>/dev/null; then
        return 0
    fi
    (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null
}

active_port() {
    local p
    for p in 445 "$FALLBACK_PORT"; do
        if port_listening "$p"; then echo "$p"; return 0; fi
    done
    return 1
}

get_ip() {
    local addr iface dq='\([0-9]\{1,3\}\(\.[0-9]\{1,3\}\)\{3\}\)'
    for iface in wlan0 wlan1 wlan2 swlan0 softap0 ap0 rndis0 usb0 eth0; do
        addr=$(ip -4 addr show "$iface" 2>/dev/null | awk '/inet /{print $2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
        [ -n "$addr" ] && { echo "$addr"; return 0; }
    done
    addr=$(ip -4 addr show scope global 2>/dev/null | awk '!/ (rmnet|ccmni|pdp|dummy|tun|lo)/ && /inet /{print $2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
    [ -z "$addr" ] && addr=$(ip -4 addr show scope global 2>/dev/null | awk '/inet /{print $2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
    [ -z "$addr" ] && addr=$(ifconfig wlan0 2>/dev/null | sed -n "s/.*inet[ addr:]*$dq.*/\1/p" | grep -v '^127\.' | head -n1)
    [ -z "$addr" ] && addr=$(ifconfig 2>/dev/null | sed -n "s/.*inet[ addr:]*$dq.*/\1/p" | grep -v '^127\.' | head -n1)
    if [ -z "$addr" ] && command -v su >/dev/null 2>&1; then     # some Android versions hide addresses from apps; root can read them
        addr=$(as_root "for i in wlan0 wlan1 wlan2 swlan0 softap0 ap0 rndis0 usb0 eth0; do ip -4 addr show \$i 2>/dev/null; done; ip -4 addr show scope global 2>/dev/null" 2>/dev/null \
            | awk '/inet /{print $2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
    fi
    echo "$addr"
}

# ---------- works on any rooted phone with Termux (new in v21) ----------
NEW_STUFF=""        # what this run had to install (listed at the end of smb start)
ROOT_OK=""

# CPU type of the runtime environment, normalized to uname names.
cpu_arch() {
    if command -v dpkg >/dev/null 2>&1; then
        case "$(dpkg --print-architecture 2>/dev/null)" in
            aarch64) echo aarch64; return 0 ;;
            arm)     echo armv7l; return 0 ;;
            x86_64)  echo x86_64; return 0 ;;
            i686)    echo i686; return 0 ;;
        esac
    fi
    case "$(uname -m)" in
        aarch64|arm64)   echo aarch64 ;;
        armv7*|armv8l|arm) echo armv7l ;;
        x86_64|amd64)    echo x86_64 ;;
        i*86)            echo i686 ;;
        *)               uname -m ;;
    esac
}

phone_info() {
    local brand model rel sdk
    command -v getprop >/dev/null 2>&1 || return 0
    brand=$(getprop ro.product.manufacturer 2>/dev/null); model=$(getprop ro.product.model 2>/dev/null)
    rel=$(getprop ro.build.version.release 2>/dev/null); sdk=$(getprop ro.build.version.sdk 2>/dev/null)
    echo "-> Phone: ${brand:-?} ${model:-?}, Android ${rel:-?} (API ${sdk:-?}), $(cpu_arch) [$(is_alpine && echo Standalone-Alpine || echo Termux)]"
}

# Check root availability (already uid 0 in Standalone chroot or boot hooks).
check_root() {
    local out
    [ -n "$ROOT_OK" ] && return 0
    if [ "$(id -u)" = 0 ]; then ROOT_OK=1; return 0; fi
    if ! command -v su >/dev/null 2>&1; then
        echo "ERROR: this phone has no 'su' command."
        echo "   Root the phone (Magisk, KernelSU or APatch) and grant RootSMB root access."
        return 1
    fi
    echo "-> Checking root access (if a root permission pop-up appears, tap GRANT / ALLOW)..."
    if command -v timeout >/dev/null 2>&1; then
        out=$(timeout 60 su -c id 2>&1 < /dev/null)
    else
        out=$(su -c id 2>&1 < /dev/null)
    fi
    case "$out" in
        *uid=0*) ROOT_OK=1; echo "-> Root access: OK"; return 0 ;;
    esac
    echo "ERROR: Root access was not granted."
    echo "   Magisk / KernelSU / APatch: open your root manager > Superuser > enable RootSMB."
    [ -n "$out" ] && echo "   su said: $(echo "$out" | head -n1)"
    return 1
}

# True if directory contains real user folders/files beyond an Android/obb FUSE stub.
has_real_storage_entries() {
    as_root "
      [ -d '$1' ] || exit 1
      for _e in '$1'/* '$1'/.*; do
        _b=\${_e##*/}
        case \"\$_b\" in ''|.|..|Android|obb|.nomedia) continue ;; esac
        [ -e \"\$_e\" ] && exit 0
      done
      exit 1
    " >/dev/null 2>&1
}

# Make sure SHARE_PATH (the phone's main storage) exists and has real content; avoid Android/-only FUSE stubs.
fix_share_path() {
    local p fallback=""
    if has_real_storage_entries "$SHARE_PATH"; then
        return 0
    fi
    for p in /storage/emulated/0 /mnt/pass_through/0/emulated/0 /mnt/user/0/emulated/0 /mnt/runtime/full/emulated/0 /mnt/runtime/write/emulated/0 /data/media/0 /storage/self/primary /sdcard; do
        if has_real_storage_entries "$p"; then
            if [ "$p" != "$SHARE_PATH" ]; then
                echo "-> $SHARE_PATH had no real user folders (FUSE stub) -- using $p as main storage."
                SHARE_PATH=$p
                case "$SHARE_PATH" in "$WEB_ROOT"/*) ;; *) WEB_ROOT=$SHARE_PATH ;; esac
            fi
            return 0
        fi
        if [ -z "$fallback" ] && as_root "test -d '$p' && [ -n \"\$(ls -A '$p' 2>/dev/null | head -n 1)\" ]" >/dev/null 2>&1; then
            fallback=$p
        fi
    done
    if [ -n "$fallback" ]; then
        if [ "$fallback" != "$SHARE_PATH" ]; then
            echo "-> $SHARE_PATH wasn't populated -- using $fallback as the phone's main storage."
            SHARE_PATH=$fallback
            case "$SHARE_PATH" in "$WEB_ROOT"/*) ;; *) WEB_ROOT=$SHARE_PATH ;; esac
        fi
        return 0
    fi
    as_root "test -d '$SHARE_PATH'" >/dev/null 2>&1 && return 0
    for p in /storage/emulated/0 /mnt/pass_through/0/emulated/0 /data/media/0 /storage/self/primary /sdcard; do
        if as_root "test -d '$p'" >/dev/null 2>&1; then
            echo "-> $SHARE_PATH wasn't found -- using $p as the phone's main storage."
            SHARE_PATH=$p
            case "$SHARE_PATH" in "$WEB_ROOT"/*) ;; *) WEB_ROOT=$SHARE_PATH ;; esac   # the web page must be able to show it
            return 0
        fi
    done
    echo "ERROR: couldn't find the phone's internal storage (tried $SHARE_PATH, /data/media/0 and /sdcard)."
    return 1
}

termux_pkg_name() {
    if is_alpine; then
        echo "com.aistudio.rootsmb.kqvxtr"
        return 0
    fi
    local pk
    pk=$(basename "$(dirname "$(dirname "$PREFIX")")")
    case "$pk" in ""|*[!A-Za-z0-9._]*) pk=com.termux ;; esac
    echo "$pk"
}

# Best effort: ask Android not to put RootSMB / Termux to sleep.
android_tune() {
    local pk
    pk=$(termux_pkg_name)
    as_root "dumpsys deviceidle whitelist +$pk; cmd appops set $pk RUN_IN_BACKGROUND allow; cmd appops set $pk RUN_ANY_IN_BACKGROUND allow" >/dev/null 2>&1
    echo "-> Asked Android to keep $pk unrestricted in the background (best effort)."
}

_active_wakelocks_cmd() {
    /system/bin/dumpsys power 2>/dev/null | awk '
      /^Wake Locks:/ { inwl=1; next }
      inwl && (/^[A-Za-z]/ || /^[[:space:]]*$/) { inwl=0 }
      inwl && /^[[:space:]]+[A-Z_]+_WAKE_LOCK/ && !/DISABLED/ { print }
    '
}

_write_wakelock_want() {
    local val="$1" dir="$PREFIX/var/lib/a30s-admin" ts
    ts=$(date +%s 2>/dev/null || echo 0)
    mkdir -p "$dir" 2>/dev/null || true
    printf '%s %s000\n' "$val" "$ts" > "$dir/wakelock.want" 2>/dev/null || true
}

wakelock_held_raw() {
    local tuid pat
    pat="a30s_smb|rootsmb_server|RootSMB"
    if ! is_alpine; then
        tuid=$(stat -c '%u' "$PREFIX" 2>/dev/null)
        pat="$pat|termux"
        if [ -n "$tuid" ] && [ "$tuid" -gt 0 ] 2>/dev/null; then
            pat="$pat|uid=${tuid}[ )]"
        fi
    fi
    as_root "
      grep -qwE 'a30s_smb|rootsmb_server' /sys/power/wake_lock 2>/dev/null && exit 0
      /system/bin/dumpsys power 2>/dev/null | awk '/^Wake Locks:/{inwl=1;next} inwl && (/^[A-Za-z]/ || /^[[:space:]]*$/){inwl=0} inwl && /^[[:space:]]+[A-Z_]+_WAKE_LOCK/ && !/DISABLED/{print}' | grep -qiE \"$pat\"
    " >/dev/null 2>&1
}

cmd_wakelock() {
    local sub="${1:-status}" pk kheld theld kwritable
    pk=$(termux_pkg_name)
    case "$sub" in
        on|hold|enable)
            check_root || return 1
            _write_wakelock_want 1
            as_root "
              [ -w /sys/power/wake_lock ] && (printf 'a30s_smb' > /sys/power/wake_lock 2>/dev/null || printf 'a30s_smb\n' > /sys/power/wake_lock 2>/dev/null || true)
            "
            if ! is_alpine; then
                as_root "/system/bin/am startservice --user 0 -n '$pk/com.termux.app.TermuxService' -a com.termux.service_wake_lock >/dev/null 2>&1 || true"
                command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock >/dev/null 2>&1 || true
            fi
            sleep 1
            kwritable=$(as_root "[ -w /sys/power/wake_lock ] && echo 1 || echo 0" 2>/dev/null)
            kheld=$(as_root "grep -qwE 'a30s_smb|rootsmb_server' /sys/power/wake_lock 2>/dev/null && echo 1 || echo 0" 2>/dev/null)
            theld=$(as_root "/system/bin/dumpsys power 2>/dev/null | awk '/^Wake Locks:/{inwl=1;next} inwl && (/^[A-Za-z]/ || /^[[:space:]]*$/){inwl=0} inwl && /^[[:space:]]+[A-Z_]+_WAKE_LOCK/ && !/DISABLED/{print}' | grep -qiE 'termux|a30s_smb|rootsmb_server|RootSMB' && echo 1 || echo 0" 2>/dev/null)
            echo "== Wake Lock: $([ "$kheld" = 1 ] || [ "$theld" = 1 ] && echo 'ON' || echo 'UNAVAILABLE') =="
            echo "   Kernel partial wake lock (/sys/power/wake_lock): $([ "$kheld" = 1 ] && echo 'HELD (a30s_smb)' || ([ "$kwritable" = 1 ] && echo 'not held (kernel rejected)' || echo 'unavailable (read-only/missing)'))"
            echo "   Android PowerManager lock: $([ "$theld" = 1 ] && echo 'ACTIVE' || echo 'not active')"
            ;;
        off|release|unlock|disable)
            check_root || return 1
            _write_wakelock_want 0
            as_root "
              if [ -w /sys/power/wake_unlock ]; then
                for _wl in a30s_smb rootsmb_server; do
                  printf '%s\n' \"\$_wl\" > /sys/power/wake_unlock 2>/dev/null || printf '%s' \"\$_wl\" > /sys/power/wake_unlock 2>/dev/null || true
                done
              fi
            "
            if ! is_alpine; then
                as_root "/system/bin/am startservice --user 0 -n '$pk/com.termux.app.TermuxService' -a com.termux.service_wake_unlock >/dev/null 2>&1 || true"
                command -v termux-wake-unlock >/dev/null 2>&1 && termux-wake-unlock >/dev/null 2>&1 || true
            fi
            echo "== Wake Lock: OFF =="
            echo "   Released a30s_smb / rootsmb_server kernel wake locks."
            ;;
        status)
            echo "== Wake Lock =="
            if wakelock_held_raw; then
                echo "   HELD (phone CPU stays awake while screen is off)"
            else
                echo "   RELEASED (Android Doze may throttle transfers when screen is off)"
            fi
            as_root "grep -oE 'a30s_smb|rootsmb_server' /sys/power/wake_lock 2>/dev/null | sed 's/^/   kernel: /'; /system/bin/dumpsys power 2>/dev/null | awk '/^Wake Locks:/{inwl=1;next} inwl && (/^[A-Za-z]/ || /^[[:space:]]*$/){inwl=0} inwl && /^[[:space:]]+[A-Z_]+_WAKE_LOCK/ && !/DISABLED/{print}' | grep -iE 'a30s_smb|rootsmb_server|RootSMB|termux' | head -5 | sed 's/^/   power: /'" 2>/dev/null || true
            ;;
        *)
            echo "Use: smb wakelock [on|off|status]"
            return 1
            ;;
    esac
}

check_login_text() {
    case "$SMB_USER" in
        ""|[!A-Za-z0-9]*|*[!A-Za-z0-9_.-]*)
            echo "ERROR: SMB_USER (near the top of this script) must start with a letter or digit and use only letters, digits, _ . and -"
            return 1 ;;
    esac
    if [ ${#SMB_USER} -gt 32 ]; then echo "ERROR: SMB_USER (near the top of this script) can be at most 32 characters."; return 1; fi
    case "$SMB_PASS" in
        "")
            echo "ERROR: SMB_PASS (near the top of this script) is empty."; return 1 ;;
        *[[:space:][:cntrl:]\'%]*)
            echo "ERROR: SMB_PASS (near the top of this script) must not contain spaces, a quote (') or a percent sign (%)."; return 1 ;;
    esac
    return 0
}

preflight() {
    echo "== Checking this phone =="
    check_login_text || return 1
    phone_info
    check_root || return 1
    mk "$WEB_DIR" "$ADMIN_DIR" "$PREFIX/tmp" 2>/dev/null          # (so the install log can start right away)
    fix_share_path || return 1
    android_tune
}

# first run on a phone: make the `smb` command exist (this file becomes it), and say what's left to do
auto_install_cmd() {
    local self dest="$PREFIX/bin/smb"
    self=$(readlink -f "$0" 2>/dev/null)
    [ -f "$self" ] || return 0
    [ "$self" = "$(readlink -f "$dest" 2>/dev/null)" ] && return 0
    cmp -s "$self" "$dest" 2>/dev/null && return 0
    cmd_install
}

finish_up() {
    if [ -n "$NEW_STUFF" ]; then
        echo "Installed on this run:$NEW_STUFF"
    else
        echo "Everything this phone needs was already installed -- nothing new to install."
    fi
    auto_install_cmd
    if is_alpine; then
        if ! as_root "test -f $BOOT_ROOTSMB" >/dev/null 2>&1; then
            echo "Tip: Boot Auto-Start is also managed in the RootSMB app (or run: smb autostart on)."
        fi
    elif [ ! -f "$BOOT_TERMUX" ] && ! as_root "test -f $BOOT_MAGISK" >/dev/null 2>&1 && ! as_root "test -f $BOOT_ROOTSMB" >/dev/null 2>&1; then
        echo "Tip: to bring everything back by itself after a reboot, run:  smb autostart on"
    fi
}

# Removable SD card / USB drive under /storage or /mnt/media_rw (works across Android 8-16 & Alpine chroot).
find_sdcard() {
    local sd="" cand=""
    sd=$(as_root "
        pick_ok() {
            for p in \$1; do
                base=\${p##*/}
                case \"\$base\" in ''|emulated|self|enc_emulated|obb|.*) continue ;; esac
                if [ -d \"\$p\" ]; then
                    echo \"\$p\"
                    return 0
                fi
            done
            return 1
        }
        # 1) Prefer /storage/<id> from /proc/mounts and /proc/self/mountinfo
        cands=\$( { awk '\$2 ~ /^\\/storage\\/[^\\/]+$/ {print \$2}' /proc/mounts /proc/self/mountinfo 2>/dev/null; \
                   awk '\$5 ~ /^\\/storage\\/[^\\/]+$/ {print \$5}' /proc/self/mountinfo 2>/dev/null; } | sort -u )
        if [ -n \"\$cands\" ] && pick_ok \"\$cands\"; then exit 0; fi
        # 2) Direct /storage/<id> directory fallback (non-empty or mounted)
        for d in /storage/*; do
            [ -d \"\$d\" ] || continue
            base=\${d##*/}
            case \"\$base\" in emulated|self|enc_emulated|obb|.*) continue ;; esac
            if [ -n \"\$(ls -A \"\$d\" 2>/dev/null | head -n 1)\" ]; then
                echo \"\$d\"
                exit 0
            fi
        done
        # 3) Check /mnt/media_rw/<id> (real underlying mount on Android 11+ / isolated namespaces)
        cands=\$( { awk '\$2 ~ /^\\/mnt\\/media_rw\\/[^\\/]+$/ {print \$2}' /proc/mounts /proc/self/mountinfo 2>/dev/null; \
                   awk '\$5 ~ /^\\/mnt\\/media_rw\\/[^\\/]+$/ {print \$5}' /proc/self/mountinfo 2>/dev/null; } | sort -u )
        if [ -n \"\$cands\" ] && pick_ok \"\$cands\"; then exit 0; fi
        for d in /mnt/media_rw/*; do
            [ -d \"\$d\" ] || continue
            base=\${d##*/}
            case \"\$base\" in emulated|self|enc_emulated|obb|.*) continue ;; esac
            if [ -d \"/storage/\$base\" ]; then
                echo \"/storage/\$base\"
                exit 0
            fi
            echo \"\$d\"
            exit 0
        done
        # 4) Fallback to /mnt/runtime/(full|write|default)/<id>
        for root in /mnt/runtime/full /mnt/runtime/write /mnt/runtime/default; do
            for d in \"\$root\"/*; do
                [ -d \"\$d\" ] || continue
                base=\${d##*/}
                case \"\$base\" in emulated|self|enc_emulated|obb|.*) continue ;; esac
                if [ -d \"/storage/\$base\" ]; then
                    echo \"/storage/\$base\"
                    exit 0
                fi
                echo \"\$d\"
                exit 0
            done
        done
        # 5) Last resort: any non-reserved directory in /storage/*
        for d in /storage/*; do
            [ -d \"\$d\" ] || continue
            base=\${d##*/}
            case \"\$base\" in emulated|self|enc_emulated|obb|.*) continue ;; esac
            echo \"\$d\"
            exit 0
        done
    " 2>/dev/null | head -n1 | tr -d '\r')
    [ -n "$sd" ] && { echo "$sd"; return 0; }
    return 1
}

sdcard_in_conf() { grep -q "^\[$SDCARD_SHARE\]" "$CONF" 2>/dev/null; }

web_root() { echo "$WEB_ROOT"; }

web_backend() { cat "$WEB_DIR/backend" 2>/dev/null; }

print_connect_info() {
    local port=$1 addr shares="$SHARE_NAME"
    sdcard_in_conf && shares="$shares, $SDCARD_SHARE"
    addr=$(get_ip)
    echo "Server name: $SERVER_NAME    Login: $SMB_USER (password: top of the script)"
    echo "Phone IP:    ${addr:-not found -- connect the phone to Wi-Fi first, then run: smb status}"
    echo "Shares:      $shares"
    if [ "$port" = 445 ]; then
        echo "Windows:     \\\\$addr\\$SHARE_NAME"
        echo "Mac/Linux:   smb://$addr/$SHARE_NAME"
    else
        echo "Port:        $port  (type it into the app; Windows Explorer can't use a custom port)"
        echo "Mac:         smb://$addr:$port/$SHARE_NAME"
    fi
    echo "Apps (CX...): host $addr | port $port | user $SMB_USER | shares: $shares"
    if port_listening "$WEB_PORT"; then
        echo "Web page:    http://$addr:$WEB_PORT   (login: $SMB_USER, same password)"
    fi
    if port_listening "$ADMIN_PORT"; then
        echo "User admin:  http://$addr:$ADMIN_PORT   (login: $SMB_USER, same password) -- add extra users here"
    fi
}

write_config() {
    mk "$LOGDIR" "$PREFIX/var/lib/samba/private" "$(dirname "$CONF")" "$ADMIN_DIR"
    [ -f "$ADMIN_INC" ]  || : > "$ADMIN_INC"
    [ -f "$ADMIN_MAIN_A" ] || echo "# no extra users" > "$ADMIN_MAIN_A"
    [ -f "$ADMIN_MAIN_S" ] || echo "# no extra users" > "$ADMIN_MAIN_S"
    rm -f "$USERMAP" "$CONF"     # (a root-owned leftover can't be overwritten, but can be replaced)

    # Termux has no real Unix account for SMB_USER, so the SMB login is mapped onto root.
    # (The user admin page adds the extra users to this file when it starts.)
    cat > "$USERMAP" <<EOF
root = $SMB_USER ${SMB_USER,,} ${SMB_USER^^}
EOF

    cat > "$CONF" <<EOF
[global]
   workgroup = WORKGROUP
   netbios name = $SERVER_NAME
   server string = $SERVER_NAME
   security = user
   map to guest = Never
   restrict anonymous = 2
   username map = $USERMAP

   server min protocol = $MIN_PROTOCOL
   server max protocol = SMB3_11
   unix extensions = no
   allow insecure wide links = yes

   max connections = 0
   deadtime = 15
   use sendfile = yes
   aio read size = 1
   aio write size = 1
   strict locking = no
   strict sync = no
   store dos attributes = no
   map archive = no
   ea support = no
   access based share enum = yes

   log file = $LOGFILE
   log level = 1 auth:3
   max log size = 1000
   load printers = no
   printcap name = /dev/null
   disable spoolss = yes
   smb ports = 445 139

[$SHARE_NAME]
   path = $SHARE_PATH
   force user = root
   force group = root
   follow symlinks = yes
   wide links = yes
   create mask = 0666
   directory mask = 0777
   browsable = yes
   read only = no
   guest ok = no
   include = $ADMIN_MAIN_A
EOF

    local sd
    if sd=$(find_sdcard); then
        echo "-> SD card found at $sd -- sharing it as \\\\$SERVER_NAME\\$SDCARD_SHARE"
        cat >> "$CONF" <<EOF

[$SDCARD_SHARE]
   path = $sd
   force user = root
   force group = root
   follow symlinks = yes
   wide links = yes
   create mask = 0666
   directory mask = 0777
   browsable = yes
   read only = no
   guest ok = no
   include = $ADMIN_MAIN_S
EOF
    else
        echo "-> No SD card detected (sharing internal storage only)."
    fi

    # the extra users' shares (made by the user admin page)
    cat >> "$CONF" <<EOF

# shares of the extra users (written by the user admin page, smb admin)
include = $ADMIN_INC
EOF

    local tp_bin
    tp_bin=$(tool_bin testparm 2>/dev/null || true)
    if [ -n "$tp_bin" ] && [ -x "$tp_bin" ] && ! "$tp_bin" -s "$CONF" >/dev/null 2>&1; then
        echo "ERROR: smb.conf check reported a problem -- run: smb conf"
    fi
}

# kill_procs [-9] name...
kill_procs() {
    local flag="" n cmd=""
    [ "$1" = "-9" ] && { flag="-9"; shift; }
    local sig=15
    [ "$flag" = "-9" ] && sig=9
    # last resort for phones whose Android has neither pkill nor killall: walk /proc and signal by process name
    local scan='pk() { for d in /proc/[0-9]*; do read -r c < $d/comm 2>/dev/null || continue; case $c in "$2"*) kill -$1 ${d#/proc/} 2>/dev/null;; esac; done; };'
    for n in "$@"; do
        cmd="$cmd pkill $flag $n 2>/dev/null || killall $flag $n 2>/dev/null || { $scan pk $sig $n; };"
    done
    as_root "$cmd" >/dev/null 2>&1
}

# Kills smbd/nmbd and WAITS until they're really gone.
stop_daemons() {
    local i
    kill_procs smbd nmbd
    for i in 1 2 3 4 5 6 7 8; do
        active_port >/dev/null || break
        sleep 1
    done
    kill_procs -9 smbd nmbd
    sleep 1
    ! active_port >/dev/null
}

stop_web() {
    local i
    kill_procs filebrowser miniserve fbquantum
    as_root "pkill -x fbquantum" >/dev/null 2>&1
    for i in 1 2 3 4 5; do
        port_listening "$WEB_PORT" || break
        sleep 1
    done
    kill_procs -9 filebrowser miniserve fbquantum
    as_root "pkill -9 -x fbquantum" >/dev/null 2>&1
    sleep 1
    ! port_listening "$WEB_PORT"
}

set_login() {
    local out sp_bin
    sp_bin=$(tool_bin smbpasswd)
    out=$(as_root "printf '%s\n%s\n' $(shq "$SMB_PASS") $(shq "$SMB_PASS") | $LDP $(shq "$sp_bin") -s -a -c $(shq "$CONF") root" 2>&1)
    if [ $? -ne 0 ]; then
        echo "ERROR: couldn't set the login password. smbpasswd said:"
        echo "$out" | sed 's/^/     /'
        return 1
    fi
    echo "-> SMB login set for $SMB_USER."
}

start_smbd() {
    local smbd_bin
    smbd_bin=$(tool_bin smbd)
    as_root "ulimit -f unlimited 2>/dev/null || true; $LDP $(shq "$smbd_bin") -D --configfile=$(shq "$CONF") $1"
}

# ---------- finding a working source ----------

# apt-get update, and if the current Termux mirror fails, search the others.
# (Uses apt directly: the "pkg" wrapper itself needs a working curl.)
apt_update_any() {
    local m
    apt-get $APT_OPTS update && return 0
    log "-> Couldn't update the Termux package list -- searching for a working mirror..."
    [ -f "$PREFIX/etc/apt/sources.list.orig-a30s" ] \
        || cp "$PREFIX/etc/apt/sources.list" "$PREFIX/etc/apt/sources.list.orig-a30s" 2>/dev/null
    for m in $TERMUX_MIRRORS; do
        log "   trying $m"
        echo "deb $m stable main" > "$PREFIX/etc/apt/sources.list"
        if apt-get $APT_OPTS update; then
            log "   works: $m"
            return 0
        fi
    done
    cp "$PREFIX/etc/apt/sources.list.orig-a30s" "$PREFIX/etc/apt/sources.list" 2>/dev/null
    log "ERROR: no Termux mirror could be reached."
    return 1
}

# true when apt already has Termux's package list (a brand-new Termux doesn't, until the first update)
apt_lists_ready() { ls "$PREFIX/var/lib/apt/lists" 2>/dev/null | grep -q 'Packages'; }

pkg_install() {
    if is_alpine; then
        local mapped="" p pkg_list="" m
        for p in "$@"; do
            case "$p" in
                samba)     mapped="bash samba samba-server samba-common-tools samba-client python3 curl ca-certificates tzdata procps-ng util-linux-misc" ;;
                python)    mapped="python3" ;;
                miniserve) mapped="miniserve" ;;
                ffmpeg)    mapped="ffmpeg" ;;
                *)         mapped="$p" ;;
            esac
            pkg_list="$pkg_list $mapped"
        done
        if apk update >/dev/null 2>&1 && apk add --no-cache $pkg_list; then
            :
        else
            for m in http://dl-cdn.alpinelinux.org/alpine/v3.25 http://mirror.leaseweb.com/alpine/v3.25 http://mirrors.edge.kernel.org/alpine/v3.25; do
                printf '%s/main\n%s/community\n' "$m" "$m" > /etc/apk/repositories
                if apk update >/dev/null 2>&1 && apk add --no-cache $pkg_list; then
                    break
                fi
            done
        fi
        # Ensure host $PREFIX/bin shims exist for newly installed tools like miniserve or ffmpeg.
        local t
        for t in smbd nmbd smbpasswd smbclient smbstatus pdbedit testparm python3 curl miniserve ffmpeg ffprobe; do
            if [ ! -e "$PREFIX/bin/$t" ]; then
                local real_t=""
                for cand in "/usr/sbin/$t" "/usr/bin/$t" "/sbin/$t" "/bin/$t"; do
                    if [ -x "$cand" ] && ! is_host_shim "$cand"; then
                        real_t="$cand"
                        break
                    fi
                done
                if [ -n "$real_t" ]; then
                    cat > "$PREFIX/bin/$t" <<SHIM
#!/system/bin/sh
if [ -f /etc/alpine-release ]; then
  exec $real_t "\$@"
fi
exec "$PREFIX/bin/smb-chroot" $real_t "\$@"
SHIM
                    chmod 755 "$PREFIX/bin/$t"
                fi
            fi
        done
        NEW_STUFF="$NEW_STUFF $*"
        return 0
    fi
    local conf="-o Dpkg::Options::=--force-confold -o Dpkg::Options::=--force-confdef"
    if ! apt_lists_ready; then
        log "-> Downloading Termux's package list (first run on this phone)..."
        apt_update_any
    fi
    DEBIAN_FRONTEND=noninteractive apt-get $APT_OPTS $conf install -y "$@" && { NEW_STUFF="$NEW_STUFF $*"; return 0; }
    log "-> Install of $* failed -- refreshing the package list and retrying..."
    apt_update_any && DEBIAN_FRONTEND=noninteractive apt-get $APT_OPTS $conf install -y "$@" && { NEW_STUFF="$NEW_STUFF $*"; return 0; }
    log "ERROR: couldn't install $*."
    return 1
}

curl_works() { curl --version >/dev/null 2>&1; }

# Termux's curl breaks when its packages are half-updated. In Standalone Alpine install curl via apk if missing.
ensure_curl() {
    curl_works && return 0
    [ -n "$CURL_REPAIR_TRIED" ] && return 1      # already tried this run
    CURL_REPAIR_TRIED=1
    if is_alpine; then
        log "-> Installing curl in Standalone Alpine..."
        pkg_install curl ca-certificates >/dev/null 2>&1 || true
        curl_works && return 0
        log "ERROR: curl could not be installed in Alpine."
        return 1
    fi
    log "-> curl is broken on this phone (Termux packages are half-updated)."
    log "   Repairing: updating all Termux packages -- this can take a few minutes..."
    if apt_update_any; then
        DEBIAN_FRONTEND=noninteractive apt-get $APT_OPTS -y -o Dpkg::Options::=--force-confold full-upgrade
    fi
    curl_works && { log "-> curl repaired."; return 0; }
    log "   Still broken -- reinstalling curl and its libraries..."
    DEBIAN_FRONTEND=noninteractive apt-get $APT_OPTS -y --reinstall -o Dpkg::Options::=--force-confold install curl libcurl openssl ca-certificates
    curl_works && { log "-> curl repaired."; return 0; }
    log "ERROR: curl is still broken. Run these two commands, then try again:"
    log "   apt-get update && apt-get -y full-upgrade"
    return 1
}

# dl URL OUT BAR [extra curl options]   -- BAR non-empty shows a progress bar
dl() {
    local url=$1 out=$2 flag="-s" res rc
    [ -n "$3" ] && flag="-#"
    shift 3
    res=$(curl -fL $flag "$@" --connect-timeout 8 --max-time 420 -o "$out" -w '%{errormsg}' "$url")
    rc=$?
    DL_RC=$rc
    DL_ERR="${res:-curl exit code $rc}"
    return $rc
}

# like dl, but on network-type failures also tries IPv4-only and a public
# DNS-over-HTTPS server (for phones/networks whose DNS can't find the site)
dl_robust() {
    local first
    dl "$1" "$2" "$3" && return 0
    first=$DL_ERR
    case $DL_RC in 6|7|28|35|56) ;; *) return 1 ;; esac
    dl "$1" "$2" "$3" -4 && return 0
    dl "$1" "$2" "$3" --doh-url https://1.1.1.1/dns-query && return 0
    DL_ERR="$first (IPv4-only and DNS-over-HTTPS didn't help either)"
    return 1
}

# put a program in $PREFIX/bin and check it really runs on this phone
use_fb_binary() {
    local v
    cp "$1" "$PREFIX/bin/filebrowser" && chmod 755 "$PREFIX/bin/filebrowser"
    if v=$("$PREFIX/bin/filebrowser" version 2>&1); then
        log "    OK: $(echo "$v" | head -n1)"
        NEW_STUFF="$NEW_STUFF File-Browser"
        return 0
    fi
    log "    failed: the program won't run on this phone ($(echo "$v" | head -n1))"
    rm -f "$PREFIX/bin/filebrowser"
    return 1
}

# try_fb_url LABEL URL [SHA256] [robust]
try_fb_url() {
    local label=$1 url=$2 sha=$3 mode=$4
    log "  - $label"
    rm -rf "$TMPD/fbx"; mkdir -p "$TMPD/fbx"; rm -f "$TMPD/fb.tar.gz"
    if [ -n "$mode" ]; then
        dl_robust "$url" "$TMPD/fb.tar.gz" bar || { log "    failed: $DL_ERR"; return 1; }
    else
        dl "$url" "$TMPD/fb.tar.gz" bar || { log "    failed: $DL_ERR"; return 1; }
    fi
    if [ -n "$sha" ] && ! echo "$sha  $TMPD/fb.tar.gz" | sha256sum -c - >/dev/null 2>&1; then
        log "    rejected: the file didn't match the official checksum"
        return 1
    fi
    if ! tar -xzf "$TMPD/fb.tar.gz" -C "$TMPD/fbx" 2>/dev/null || [ ! -f "$TMPD/fbx/filebrowser" ]; then
        log "    failed: that wasn't a File Browser download"
        return 1
    fi
    use_fb_binary "$TMPD/fbx/filebrowser"
}

# Alpine Linux ships File Browser too, on many independent mirrors.
try_alpine() {
    local arch=$1 aarch m ver
    case "$arch" in
        arm64) aarch=aarch64 ;; armv7) aarch=armv7 ;; amd64) aarch=x86_64 ;; *) aarch=x86 ;;
    esac
    for m in $ALPINE_MIRRORS; do
        log "  - Alpine mirror: $m"
        rm -f "$TMPD/index.tgz" "$TMPD/fb.apk"; rm -rf "$TMPD/apk"; mkdir -p "$TMPD/apk"
        if ! dl "$m/edge/testing/$aarch/APKINDEX.tar.gz" "$TMPD/index.tgz" ""; then
            log "    failed: $DL_ERR"; continue
        fi
        ver=$(tar -xzOf "$TMPD/index.tgz" APKINDEX 2>/dev/null | awk '
            BEGIN { RS=""; FS="\n" }
            { p=0; v=""
              for (i=1; i<=NF; i++) { if ($i=="P:filebrowser") p=1; if ($i ~ /^V:/) v=substr($i,3) }
              if (p && v!="") { print v; exit } }')
        if [ -z "$ver" ]; then log "    failed: File Browser isn't listed on this mirror"; continue; fi
        if ! dl "$m/edge/testing/$aarch/filebrowser-$ver.apk" "$TMPD/fb.apk" bar; then
            log "    failed: $DL_ERR"; continue
        fi
        if ! tar -xzf "$TMPD/fb.apk" -C "$TMPD/apk" usr/bin/filebrowser 2>/dev/null || [ ! -f "$TMPD/apk/usr/bin/filebrowser" ]; then
            log "    failed: couldn't unpack the package"; continue
        fi
        use_fb_binary "$TMPD/apk/usr/bin/filebrowser" && return 0
    done
    return 1
}

# Searches every source until a File Browser program runs on this phone.
install_filebrowser() {
    local arch sha pinurl url p
    if [ -x "$PREFIX/bin/filebrowser" ] && "$PREFIX/bin/filebrowser" version >/dev/null 2>&1; then
        log "-> File Browser is already installed."
        return 0
    fi
    case "$(cpu_arch)" in
        aarch64|arm64)  arch=arm64; sha=$FB_PIN_SHA_ARM64 ;;
        armv7l|armv8l)  arch=armv7; sha=$FB_PIN_SHA_ARMV7 ;;
        x86_64)         arch=amd64; sha=$FB_PIN_SHA_AMD64 ;;
        i686|i386)      arch=386;   sha="" ;;
        *) log "ERROR: unknown phone CPU type: $(cpu_arch)"; return 1 ;;
    esac
    ensure_curl || { log "ERROR: can't download without a working curl."; return 1; }
    TMPD="$WEB_DIR/dl"
    rm -rf "$TMPD"; mkdir -p "$TMPD"

    log "== Getting File Browser ($arch): trying every source until one works =="

    log "[1] GitHub (official), newest release"
    url=""
    if dl_robust "https://api.github.com/repos/filebrowser/filebrowser/releases/latest" "$TMPD/rel.json" ""; then
        url=$(grep -o '"browser_download_url": *"[^"]*"' "$TMPD/rel.json" | cut -d'"' -f4 \
            | grep -E "/linux[-_]$arch[^/]*\.tar\.gz$" | head -n1)
    else
        log "  - asking GitHub which file is newest: $DL_ERR"
    fi
    if [ -n "$url" ] && try_fb_url "$url" "$url" "" robust; then rm -rf "$TMPD"; return 0; fi
    url="https://github.com/filebrowser/filebrowser/releases/latest/download/linux-$arch-filebrowser.tar.gz"
    if try_fb_url "$url" "$url" "" robust; then rm -rf "$TMPD"; return 0; fi

    pinurl="https://github.com/filebrowser/filebrowser/releases/download/$FB_PIN_VERSION/linux-$arch-filebrowser.tar.gz"
    log "[2] GitHub (official), File Browser $FB_PIN_VERSION (older, checksum-verified)"
    if try_fb_url "$pinurl" "$pinurl" "$sha" robust; then rm -rf "$TMPD"; return 0; fi

    log "[3] GitHub mirrors, same $FB_PIN_VERSION file (checksum-verified)"
    if [ -n "$sha" ]; then
        for p in $GH_MIRRORS; do
            if try_fb_url "$p" "$p$pinurl" "$sha" ""; then rm -rf "$TMPD"; return 0; fi
        done
    else
        log "  - skipped (no official checksum for this CPU type)"
    fi

    log "[4] Alpine Linux mirrors"
    if try_alpine "$arch"; then rm -rf "$TMPD"; return 0; fi

    rm -rf "$TMPD"
    log "ERROR: couldn't get File Browser from any source. Details: smb logs install"
    return 1
}

# ---------- web page ----------

# run File Browser's own commands as root against its settings file
fb() { as_root "$LDP $WEB_ENV $PREFIX/bin/filebrowser --database $FB_DB $*"; }

# waits for the web page to answer; if it doesn't, shows why and cleans up
wait_web() {
    local i
    for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
        port_listening "$WEB_PORT" && return 0
        sleep 1
    done
    log "ERROR: it didn't start. Its log says:"
    as_root "tail -n 15 $WEB_LOG" 2>&1 | sed 's/^/     /'
    stop_web >/dev/null 2>&1
    return 1
}

effective_web_root() {
    local r
    r=$(web_root)
    case "$SHARE_PATH" in
        "$r"|"$r"/*) ;;
        *)
            echo "$SHARE_PATH"
            return 0
            ;;
    esac
    if [ "$r" = "/storage" ]; then
        if ! as_root "test -r '$r/emulated' && test -x '$r/emulated' && ls -A '$r/emulated' 2>/dev/null | grep -qx '0'" >/dev/null 2>&1; then
            echo "$SHARE_PATH"
            return 0
        fi
        if [ "$SHARE_PATH" != "/storage/emulated/0" ] || ! has_real_storage_entries "/storage/emulated/0"; then
            echo "$SHARE_PATH"
            return 0
        fi
    fi
    echo "$r"
}

start_filebrowser() {
    local out out2 root
    install_filebrowser || return 1
    mk "$WEB_DIR" "$ADMIN_DIR" "$PREFIX/tmp" 2>/dev/null || true
    as_root "chmod 755 $(shq "$WEB_DIR") 2>/dev/null || true; chmod 1777 $(shq "$PREFIX/tmp") 2>/dev/null || true; [ -d /tmp ] && chmod 1777 /tmp 2>/dev/null || true" >/dev/null 2>&1 || true
    root=$(effective_web_root)
    echo "$root" > "$WEB_DIR/effective_root" 2>/dev/null || true

    if [ ! -f "$FB_DB" ]; then
        out=$(fb config init 2>&1) || {
            log "ERROR: File Browser couldn't create its settings:"; echo "$out" | sed 's/^/     /'; return 1; }
    fi
    out=$(fb config set --address 0.0.0.0 --port "$WEB_PORT" --root "$root" 2>&1) || {
        log "ERROR: File Browser rejected its settings:"; echo "$out" | sed 's/^/     /'; return 1; }
    # optional extras (newer versions refuse passwords under 12 characters;
    # older ones don't know this setting and just ignore it)
    fb config set --minimum-password-length 4 >/dev/null 2>&1 || true
    fb config set --branding.name "$WEB_TITLE" >/dev/null 2>&1 || true

    # same login as SMB: create it, or reset its password (and ensure admin + root scope) if it exists
    out=$(fb users add "$SMB_USER" "$SMB_PASS" --perm.admin --scope / 2>&1)
    if [ $? -eq 0 ]; then
        fb users update "$SMB_USER" --viewMode mosaic >/dev/null 2>&1 || true
        log "-> Web login created for $SMB_USER."
    else
        out2=$(fb users update "$SMB_USER" --password "$SMB_PASS" --perm.admin --scope / 2>&1)
        if [ $? -ne 0 ]; then
            out2=$(fb users update "$SMB_USER" --password "$SMB_PASS" 2>&1)
        fi
        if [ $? -ne 0 ]; then
            log "ERROR: File Browser wouldn't accept the login. It said:"
            echo "$out"  | sed 's/^/     /'
            echo "$out2" | sed 's/^/     /'
            if echo "$out$out2" | grep -qiE 'short|length'; then
                log "   It wants a password of 12+ characters. Use a longer SMB_PASS (applies to both) to use File Browser."
            fi
            return 1
        fi
        log "-> Web login for $SMB_USER set to the same password as SMB."
    fi

    # a private admin account for the user admin page: it manages the extra users' web logins with it
    # (random password, new on every start, only ever stored for the admin page)
    FB_API_USER="a30s-api"
    FB_API_PASS=$(tr -dc 'A-Za-z0-9' </dev/urandom | head -c 24)
    out=$(fb users add "$FB_API_USER" "$FB_API_PASS" --perm.admin --scope / 2>&1)
    if [ $? -ne 0 ]; then
        out=$(fb users update "$FB_API_USER" --password "$FB_API_PASS" --perm.admin --scope / 2>&1) || \
        out=$(fb users update "$FB_API_USER" --password "$FB_API_PASS" 2>&1) || {
            log "-> (couldn't set up the web page's helper account, using CLI sync fallback: $out)"
            FB_API_PASS=""
        }
    fi
    if [ -n "$FB_API_PASS" ]; then
        mk "$ADMIN_DIR" 2>/dev/null || true
        as_root "printf '{\"user\":\"%s\",\"pass\":\"%s\"}\n' $(shq "$FB_API_USER") $(shq "$FB_API_PASS") > $(shq "$ADMIN_DIR/fb_api.json") && chmod 600 $(shq "$ADMIN_DIR/fb_api.json")" >/dev/null 2>&1 || true
    else
        as_root "rm -f $(shq "$ADMIN_DIR/fb_api.json")" >/dev/null 2>&1 || true
    fi

    log "-> Starting File Browser..."
    as_root "ulimit -f unlimited 2>/dev/null || true; $LDP $WEB_ENV $NOHUP $PREFIX/bin/filebrowser --database $FB_DB > $WEB_LOG 2>&1 < /dev/null &"
    wait_web
}

start_miniserve() {
    local root mbin pybin out rc ms_extra=""
    mbin=$(tool_bin miniserve 2>/dev/null || true)
    if [ ! -x "$mbin" ] || is_host_shim "$mbin"; then
        log "-> Installing miniserve..."
        pkg_install miniserve || return 1
        mbin=$(tool_bin miniserve 2>/dev/null || true)
        [ -x "$mbin" ] || { log "ERROR: miniserve didn't install."; return 1; }
    fi
    mk "$WEB_DIR" "$ADMIN_DIR" "$PREFIX/tmp" 2>/dev/null || true
    as_root "chmod 755 $(shq "$WEB_DIR") 2>/dev/null || true; chmod 1777 $(shq "$PREFIX/tmp") 2>/dev/null || true; [ -d /tmp ] && chmod 1777 /tmp 2>/dev/null || true" >/dev/null 2>&1 || true
    root=$(effective_web_root)
    echo "$root" > "$WEB_DIR/effective_root" 2>/dev/null || true
    pybin=$(tool_bin python3 2>/dev/null || true)
    if [ -n "$pybin" ] && [ -x "$pybin" ] && ! is_host_shim "$pybin"; then
        write_admin_app
        log "-> Starting miniserve with all saved users (root: $root)..."
        out=$(as_root "ulimit -f unlimited 2>/dev/null || true; printf '%s\n' $(shq "$SMB_PASS") | $LDP $ADMIN_ENV $(shq "$pybin") $(shq "$ADMIN_PY") ms-start --user $(shq "$SMB_USER") --port $WEB_PORT --root $(shq "$root") --title $(shq "$WEB_TITLE") --bin $(shq "$mbin") --prefix $(shq "$PREFIX") --web-dir $(shq "$WEB_DIR") --log $(shq "$WEB_LOG")" 2>&1)
        rc=$?
        [ -n "$out" ] && echo "$out" | sed 's/^/   /'
        if [ $rc -eq 0 ]; then
            return 0
        fi
        log "-> Multi-user miniserve start failed, falling back to direct start (extra users won't be loaded until repaired)..."
    fi
    local help_txt
    help_txt=$("$mbin" --help 2>&1 || true)
    printf '%s' "$help_txt" | grep -q -- '--mkdir' && ms_extra="$ms_extra --mkdir"
    printf '%s' "$help_txt" | grep -q -- '--overwrite-files' && ms_extra="$ms_extra --overwrite-files"
    log "-> Starting miniserve (root: $root)..."
    as_root "ulimit -f unlimited 2>/dev/null || true; $LDP $WEB_ENV $NOHUP $mbin --interfaces 0.0.0.0 --port $WEB_PORT --auth $(shq "$SMB_USER:$SMB_PASS") --title $(shq "$WEB_TITLE") --dirs-first$ms_extra --upload-files -- $(shq "$root") > $WEB_LOG 2>&1 < /dev/null &"
    wait_web
}

# ---------- FileBrowser Quantum (new in v17) ----------
# One program file from GitHub (the same download helpers as classic File Browser). The admin program
# (smbadmin.py) writes its config file and creates its users, so the web page and admin page always agree.
QB_BIN="$PREFIX/bin/fbquantum"      # short name on purpose: "pkill -x" matches the exact process name

install_quantum() {
    local arch asset url p v
    if [ -x "$QB_BIN" ] && "$QB_BIN" version >/dev/null 2>&1; then
        log "-> FileBrowser Quantum is already installed."
        return 0
    fi
    case "$(cpu_arch)" in
        aarch64|arm64)  arch=arm64 ;;
        armv7l|armv8l|i686) log "-> FileBrowser Quantum needs a 64-bit system, and Termux on this phone is 32-bit ($(cpu_arch))."; return 1 ;;
        x86_64)         arch=amd64 ;;
        *) log "ERROR: unknown phone CPU type: $(cpu_arch)"; return 1 ;;
    esac
    ensure_curl || { log "ERROR: can't download without a working curl."; return 1; }
    mk "$WEB_DIR"
    TMPD="$WEB_DIR/dl"
    rm -rf "$TMPD"; mkdir -p "$TMPD"
    asset="linux-$arch-filebrowser"
    if [ -z "$QB_VERSION" ] || [ "$QB_VERSION" = latest ]; then
        url="https://github.com/gtsteffaniak/filebrowser/releases/latest/download/$asset"
    else
        url="https://github.com/gtsteffaniak/filebrowser/releases/download/$QB_VERSION/$asset"
    fi
    log "== Getting FileBrowser Quantum ($arch, ${QB_VERSION:-latest}): trying every source until one works =="
    for p in "" $GH_MIRRORS; do
        log "  - ${p:-GitHub (official)}"
        rm -f "$TMPD/qb.bin"
        if [ -z "$p" ]; then
            dl_robust "$url" "$TMPD/qb.bin" bar || { log "    failed: $DL_ERR"; continue; }
        else
            dl "$p$url" "$TMPD/qb.bin" bar || { log "    failed: $DL_ERR"; continue; }
        fi
        if [ "$(wc -c < "$TMPD/qb.bin" 2>/dev/null || echo 0)" -lt 5000000 ]; then
            log "    failed: that wasn't the program (too small)"
            continue
        fi
        cp "$TMPD/qb.bin" "$QB_BIN" && chmod 755 "$QB_BIN"
        if v=$("$QB_BIN" version 2>&1); then
            log "    OK: $(echo "$v" | head -n1)"
            NEW_STUFF="$NEW_STUFF FileBrowser-Quantum"
            rm -rf "$TMPD"
            return 0
        fi
        log "    failed: the program won't run on this phone ($(echo "$v" | head -n1))"
        rm -f "$QB_BIN"
    done
    rm -rf "$TMPD"
    log "ERROR: couldn't get FileBrowser Quantum from any source. Details: smb logs install"
    return 1
}

start_quantum() {
    local out rc pybin
    ensure_python || return 1
    install_quantum || return 1
    mk "$WEB_DIR" "$ADMIN_DIR" "$PREFIX/tmp"
    as_root "chmod 755 $(shq "$WEB_DIR") 2>/dev/null || true; chmod 1777 $(shq "$PREFIX/tmp") 2>/dev/null || true; [ -d /tmp ] && chmod 1777 /tmp 2>/dev/null || true" >/dev/null 2>&1 || true
    rm -f "$WEB_DIR/effective_root" 2>/dev/null || true
    write_admin_app
    pybin=$(tool_bin python3)
    log "-> Starting FileBrowser Quantum (the first start can take up to a minute on this phone)..."
    out=$(as_root "ulimit -f unlimited 2>/dev/null || true; printf '%s\n' $(shq "$SMB_PASS") | $LDP $ADMIN_ENV $(shq "$pybin") $(shq "$ADMIN_PY") qb-start --user $(shq "$SMB_USER") --port $WEB_PORT --root $(shq "$WEB_ROOT") --share-path $(shq "$SHARE_PATH") --prefix $(shq "$PREFIX") --web-dir $(shq "$WEB_DIR") --log $(shq "$WEB_LOG") --title $(shq "$WEB_TITLE") --bin $(shq "$QB_BIN")" 2>&1)
    rc=$?
    [ -n "$out" ] && echo "$out" | sed 's/^/   /'
    if [ $rc -ne 0 ]; then
        log "ERROR: FileBrowser Quantum didn't start. Its log says:"
        as_root "tail -n 15 $WEB_LOG" 2>&1 | sed 's/^/     /'
        stop_web >/dev/null 2>&1
        return 1
    fi
}

start_web() {
    local order b
    mk "$WEB_DIR" "$PREFIX/tmp"
    rm -f "$INSTALL_LOG"
    : > "$INSTALL_LOG"
    echo "== Setting up web page =="
    ensure_curl || log "-> Carrying on without curl (only the miniserve fallback can work now)."
    if ! stop_web; then
        log "ERROR: something else is using port $WEB_PORT. Change WEB_PORT at the top of the script."
        return 1
    fi
    case "$WEB_SERVER" in
        filebrowser|miniserve) order="$WEB_SERVER" ;;
        quantum) order="quantum filebrowser miniserve" ;;
        *) order="filebrowser miniserve" ;;
    esac
    rm -f "$WEB_DIR/backend"
    for b in $order; do
        if "start_$b"; then
            echo "$b" > "$WEB_DIR/backend"
            log "-> Web page is up on port $WEB_PORT ($b, login: $SMB_USER)."
            return 0
        fi
        if [ "$b" = quantum ]; then
            log "-> FileBrowser Quantum didn't work out -- trying classic File Browser (same login) instead."
        fi
        if [ "$b" = filebrowser ] && [ "$order" != filebrowser ]; then
            log "-> File Browser didn't work out -- trying miniserve (same login) instead."
        fi
    done
    log "ERROR: the web page could not be started. Full details: smb logs install"
    return 1
}

# checks the web login works, your storage opens, and anonymous is refused
test_web() {
    local b tok code anon lp ok=0 base="http://127.0.0.1:$WEB_PORT" q_user jq_user jq_pass
    port_listening "$WEB_PORT" || { echo "FAIL  the web page isn't running -- run: smb start"; return 1; }
    curl_works || { echo "??    curl isn't working (run: smb web to repair it) -- can't test the web login"; return 1; }
    b=$(web_backend)
    local eroot="$WEB_ROOT"
    [ -r "$WEB_DIR/effective_root" ] && eroot=$(head -n1 "$WEB_DIR/effective_root" 2>/dev/null || echo "$WEB_ROOT")
    lp=${SHARE_PATH#"$eroot"}; lp=${lp#/}          # e.g. emulated/0/ (or empty when served directly)
    [ "$lp" = "$SHARE_PATH" ] && lp=""
    [ -n "$lp" ] && lp="$lp/"
    q_user=${SMB_USER//+/%2B}; q_user=${q_user// /%20}
    jq_user=${SMB_USER//\\/\\\\}; jq_user=${jq_user//\"/\\\"}
    jq_pass=${SMB_PASS//\\/\\\\}; jq_pass=${jq_pass//\"/\\\"}

    if [ "$b" = quantum ]; then
        tok=$(curl -s -m 8 -X POST -H "X-Password: $SMB_PASS" "$base/api/auth/login?username=$q_user")
        case "$tok" in
            eyJ*) code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $tok" "$base/api/users") ;;
            *)    code="login refused" ;;
        esac
        anon="$base/api/users"
    elif [ "$b" = filebrowser ]; then
        tok=$(curl -s -m 8 -X POST -H 'Content-Type: application/json' \
            -d "{\"username\":\"$jq_user\",\"password\":\"$jq_pass\"}" "$base/api/login")
        case "$tok" in
            eyJ*) code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' -H "X-Auth: $tok" "$base/api/resources/$lp") ;;
            *)    code="login refused" ;;
        esac
        anon="$base/api/resources/"
    else
        code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' -u "$SMB_USER:$SMB_PASS" "$base/$lp")
        anon="$base/"
    fi
    if [ "$code" = 200 ]; then
        echo "PASS  web page (${b:-unknown}): logging in as $SMB_USER works and your storage opens"
    else
        ok=1
        echo "FAIL  web page (${b:-unknown}): login/storage check gave: $code"
        echo "      -> if the login worked but no files show, run: smb logs web"
    fi

    code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' "$anon")
    if [ "$code" = 401 ] || [ "$code" = 403 ]; then
        echo "PASS  web page: anonymous access is refused"
    else
        ok=1
        echo "FAIL  web page: anonymous access gave HTTP $code (expected 401)"
    fi
    return $ok
}

# ---------- user admin page (new in v11) ----------
# Extra SMB users, each limited to the folders you choose.
# Samba needs a Unix account behind every login and Termux only has one, so each
# extra login borrows an Android built-in account name (radio, wifi, ...) purely
# as the key for its own password. Every extra share forces file access as root,
# exactly like the main login, and the main shares refuse the extra users
# (path rule in main-*.conf), so an extra user only ever sees the folders you gave it.

write_admin_app() {
    mk "$ADMIN_DIR"
    rm -f "$ADMIN_PY"
    cat > "$ADMIN_PY" <<'PYEOF'
#!/usr/bin/env python3
"""A30s user admin page -- part of the smb script (v12).
The smb script writes this file out on every start; edit the script, not this file.

Samba needs a Unix account behind every login, and Termux only has one real account.
So each extra login borrows an Android built-in account name (radio, wifi, ...) purely as
the key for its own password. Every extra share forces file access as root (exactly like
the main login). The main shares and every extra share are reached through per-login folders
(links/), so a login that has no folder there can't open the share at all.
"""
import base64, calendar, fcntl, hashlib, hmac, http.client, io, json, os, re, resource, secrets, select, shutil, signal, socket, struct, subprocess, sys, tempfile, threading, time, zipfile, zlib
import urllib.error, urllib.parse, urllib.request
from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs


def _unlimit_fsize():
    """Clear any inherited RLIMIT_FSIZE (e.g., from web terminal wrappers) before spawning Quantum, ffmpeg, or large I/O."""
    try:
        soft, hard = resource.getrlimit(resource.RLIMIT_FSIZE)
        inf = getattr(resource, "RLIM_INFINITY", -1)
        if soft != hard:
            resource.setrlimit(resource.RLIMIT_FSIZE, (hard, hard))
        if hard != inf and os.geteuid() == 0:
            resource.setrlimit(resource.RLIMIT_FSIZE, (inf, inf))
    except (OSError, ValueError, AttributeError):
        pass

DIR = os.path.dirname(os.path.abspath(__file__))
CFG_FILE = os.path.join(DIR, "admin.json")
DB_FILE = os.path.join(DIR, "users.json")
PID_FILE = os.path.join(DIR, "admin.pid")
INC_FILE = os.path.join(DIR, "shares.conf")
MODE_FILE = os.path.join(DIR, "mode")          # how the main shares are protected (path / lists / denylist)
LOCK_FILE = os.path.join(DIR, "lockdown")      # exists = extra users switched off (safety check failed)
WEBOFF_FILE = os.path.join(DIR, "weboff")      # exists = extra web logins switched off (safety check failed)
LINKS = os.path.join(DIR, "links")             # folders of symlinks used by the "path" protection
MODES = ("path", "lists", "denylist")
ACT_FILE = os.path.join(DIR, "activity.log")      # one JSON line per happening: the Log tab reads this
CATS = ("signin", "security", "users", "account", "watchdog", "web", "terminal", "system")
MAIN_USER_FILE = os.path.join(DIR, "main.user")   # the main username once changed on the admin page (the script reads it)
MAIN_PASS_FILE = os.path.join(DIR, "main.pass")   # the main password once changed on the admin page (the script reads it)
WD_OFF_FILE = os.path.join(DIR, "watchdog_off")   # exists = the watchdog is paused
EVENTS_FILE = os.path.join(DIR, "events.log")     # restarts and other happenings, newest last
PW_OK = re.compile(r"^[A-Za-z0-9_.@#+=:,-]{6,64}$")
WD = {}                                            # watchdog bookkeeping per service
COOKIE = "a30s_sid"
SESS_FILE = os.path.join(DIR, "sessions.json")  # sign-ins survive a restart of the admin page (only hashes are stored)
SESS = {}                                       # sha256(login token) -> [expires, lifetime]
TERM_ON_FILE = os.path.join(DIR, "terminal_on")   # exists = the Terminal tab is switched on
JOBS_DIR = os.path.join(DIR, "jobs")              # one output file per command run from the Terminal tab
UNLOCK = {}                                       # who -> time until which the Terminal is unlocked
UNLOCK_SECS = 600
SESS_LOCK = threading.Lock()
SCREEN_LOCK = threading.Lock()
STREAM_RUN_LOCK = threading.Lock()
INPUT_LOCK = threading.Lock()
INPUT_AGENT = {
    "proc": None,
    "ready": False,
    "spawning": False,
    "dead_until": 0.0,
    "last_used": 0.0,
}
_CTRL_CLIENTS = set()
_CTRL_CLIENTS_LOCK = threading.Lock()
SCREEN_CFG_FILE = os.path.join(DIR, "screen_config.json")
SCREEN_CFG_DEFAULTS = {
    "source": "screen",
    "size": "720",
    "fps": 60,
    "bitrate": 4000000,
    "codec": "auto",
    "screen_off": False,
    "show_touches": False,
    "stay_awake": False,
}
SCREEN_STATE = {
    "gen": 0, "cg": 0, "w": 720, "h": 1560, "rot": 0, "geo_at": 0.0,
    "awake": True, "awake_at": 0.0, "wake_w": None, "procs": [], "last_audit": 0.0,
    "apk": "", "apk_at": 0.0, "apk_fail_at": 0.0, "apk_mtime": 0.0, "apk_size": 0,
    "agent_unsupported": False, "agent_unsupported_until": 0.0, "mse_failed_until": 0.0,
    "engine": "", "bridge": "", "enc": "", "note": "", "dev": None,
    "pref_bridge": "", "force_bin": "", "last_err": "",
    "tx_fps": 0.0, "tx_kbps": 0.0, "tx_drops": 0,
    "neg_size": "", "neg_fps": 0, "neg_bps": 0,
    "screen_off_status": "", "virtual_display_id": 0,
    "diag_cache": None, "diag_at": 0.0,
}
SCREEN_PRESETS = {
    "fast": {"scale": 480, "fps": 30, "qv": 10, "jpgq": 58, "bps": "2000000"},
    "balanced": {"scale": 720, "fps": 30, "qv": 7, "jpgq": 72, "bps": "4000000"},
    "sharp": {"scale": 1080, "fps": 60, "qv": 4, "jpgq": 82, "bps": "8000000"},
    "smooth": {"scale": 720, "fps": 60, "qv": 6, "jpgq": 74, "bps": "8000000"},
    "crisp": {"scale": 1080, "fps": 60, "qv": 4, "jpgq": 84, "bps": "12000000"},
    "turbo": {"scale": 480, "fps": 60, "qv": 9, "jpgq": 60, "bps": "4000000"},
    "saver": {"scale": 720, "fps": 30, "qv": 8, "jpgq": 68, "bps": "2000000"},
}
SCREEN_KEYS = {
    "back": "4", "home": "3", "recents": "187",
    "power": "26", "volup": "24", "voldown": "25", "mute": "164",
    "enter": "66", "del": "67", "tab": "61", "space": "62", "menu": "82",
    "notif": "83", "escape": "111", "search": "84", "forward": "125",
    "up": "19", "down": "20", "left": "21", "right": "22", "dpad_center": "23",
    "home_key": "122", "end_key": "123", "pgup": "92", "pgdn": "93",
    "media_play": "85", "media_next": "87", "media_prev": "88",
}
STORAGE = os.environ.get("A30S_STORAGE", "/storage")
LOCK = threading.RLock()
CTX = threading.local()
FAILS = {}          # client ip -> [wrong-password count, first time, last time]
NAME_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9_.-]{0,31}$")
SD_RE = re.compile(r"^(?!emulated$|self$|enc_emulated$|obb$)[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")
SD_SKIP = {"emulated", "self", "enc_emulated", "obb"}
POOL = ["shell", "radio", "bluetooth", "wifi", "nfc", "gps", "mtp", "drm", "dhcp",
        "mdnsr", "usb", "keystore", "log", "input", "audio", "camera", "compass", "vpn"] \
    + ["u0_a%d" % n for n in range(900, 960)]
RESERVED = {"root", "nobody", "guest", "a30s-api"} | set(POOL)


# ---------------------------------------------------------------- basics

def audit(msg, cat="system", lvl="info"):
    """One line per happening: to the admin log (smb logs admin) and to the activity log the Log tab shows."""
    ip, now = getattr(CTX, "ip", "cli"), time.strftime("%Y-%m-%d %H:%M:%S")
    print("%s [%s] %s" % (now, ip, msg), flush=True)
    try:
        with open(ACT_FILE, "a") as f:
            f.write(json.dumps({"t": now, "cat": cat, "lvl": lvl, "ip": ip, "msg": msg}) + "\n")
        if os.path.getsize(ACT_FILE) > 400000:
            keep = open(ACT_FILE).read().splitlines()[-1500:]
            write_atomic(ACT_FILE, "\n".join(keep) + "\n")
    except OSError:
        pass


def device_name(ua):
    ua = ua or ""
    os_ = ("Android" if "Android" in ua else "iPhone/iPad" if ("iPhone" in ua or "iPad" in ua) else
           "Windows" if "Windows" in ua else "Mac" if "Macintosh" in ua else "Linux" if "Linux" in ua else "an unknown device")
    br = ("Firefox" if "Firefox" in ua else "Edge" if ("Edg/" in ua or "EdgA" in ua) else
          "Chrome" if ("Chrome" in ua or "CriOS" in ua) else "Safari" if "Safari" in ua else "a browser")
    return "%s on %s" % (br, os_)


def read_log(cat="all", q="", limit=60, offset=0):
    """Newest first. Returns (entries, total matching)."""
    rows = []
    try:
        for line in open(ACT_FILE):
            try:
                rows.append(json.loads(line))
            except ValueError:
                pass
    except OSError:
        pass
    q = (q or "").strip().lower()
    out = [r for r in reversed(rows)
           if (cat in ("", "all") or r.get("cat") == cat)
           and (not q or q in r.get("msg", "").lower() or q in str(r.get("ip", "")).lower())]
    return out[offset:offset + limit], len(out)


def log_summary():
    cut = time.time() - 86400
    failed, last = 0, None
    for r in read_log("all", "", 100000)[0]:
        try:
            ts = time.mktime(time.strptime(r["t"], "%Y-%m-%d %H:%M:%S"))
        except (KeyError, ValueError):
            continue
        if r.get("cat") == "security" and r.get("msg", "").startswith("wrong login") and ts >= cut:
            failed += 1
        if last is None and r.get("cat") == "signin" and r.get("msg", "").startswith("signed in"):
            last = {"t": r["t"], "ip": r.get("ip"), "msg": r["msg"]}
    return {"failed24h": failed, "lastSignin": last}


def load_json(path, default):
    try:
        with open(path) as f:
            return json.load(f)
    except Exception:
        return default


def write_atomic(path, text, mode=0o644):
    tmp = path + ".tmp"
    with open(tmp, "w") as f:
        f.write(text)
    os.chmod(tmp, mode)
    os.replace(tmp, path)


def cfg():
    c = load_json(CFG_FILE, None)
    if not c:
        sys.exit("The admin page isn't set up yet -- run: smb admin")
    return c


def pw_hash(pw, salt):
    return hashlib.pbkdf2_hmac("sha256", pw.encode(), salt.encode(), 20000).hex()


def _is_host_shim(path):
    try:
        with open(path, "rb") as f:
            return f.readline().startswith(b"#!/system/bin/sh")
    except OSError:
        return False


def tool(name):
    if os.path.exists("/etc/alpine-release"):
        for d in ("/usr/sbin", "/usr/bin", "/sbin", "/bin", "/usr/local/sbin", "/usr/local/bin"):
            cand = os.path.join(d, name)
            if os.path.isfile(cand) and os.access(cand, os.X_OK) and not _is_host_shim(cand):
                return cand
        found = shutil.which(name)
        if found and not _is_host_shim(found):
            return found
    p = os.path.join(cfg()["prefix"], "bin", name)
    return p


def run(cmd, inp=None, env=None, timeout=30):
    try:
        r = subprocess.run(cmd, input=inp, capture_output=True, text=True, timeout=timeout, env=env)
        return r.returncode == 0, (r.stdout + r.stderr).strip()
    except FileNotFoundError:
        return False, os.path.basename(cmd[0]) + " not found"
    except Exception as e:
        return False, str(e)


def kill_name(name, sig=signal.SIGTERM):
    """Signal every process whose name is exactly `name` (like pkill -x, but read straight from /proc, so it works on
    phones whose Android has no pkill). True if at least one was signalled."""
    hit = False
    for pid in os.listdir("/proc"):
        if not pid.isdigit() or int(pid) == os.getpid():
            continue
        try:
            with open("/proc/%s/comm" % pid) as f:
                comm = f.read().strip()
        except OSError:
            continue
        if comm == name:
            try:
                os.kill(int(pid), sig)
                hit = True
            except OSError:
                pass
    return hit


def spawn(cmd, env=None):
    """Start a daemon and don't wait for its output (it keeps running after the command returns)."""
    try:
        return subprocess.run(cmd, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                              env=env, timeout=15).returncode == 0
    except (OSError, subprocess.SubprocessError):
        return False


def load_db():
    d = load_json(DB_FILE, {})
    return d if isinstance(d, dict) else {}


def save_db(d):
    write_atomic(DB_FILE, json.dumps(d, indent=1), 0o600)


def variants(n):
    return list(dict.fromkeys([n, n.lower(), n.upper()]))


def get_mode():
    try:
        with open(MODE_FILE) as f:
            m = f.read().strip()
    except OSError:
        m = ""
    return m if m in MODES else "path"


def set_mode(m):
    if m not in MODES:
        raise ValueError("mode must be one of: " + ", ".join(MODES))
    write_atomic(MODE_FILE, m + "\n")


def lockdown_reason():
    try:
        with open(LOCK_FILE) as f:
            return f.read().strip() or "safety check failed"
    except OSError:
        return ""


def sd_paths():
    """Find removable SD card / USB mount paths across /storage and /mnt/media_rw."""
    found = {}
    for root in (STORAGE, "/mnt/media_rw"):
        try:
            names = sorted(os.listdir(root))
        except OSError:
            continue
        for n in names:
            if n in SD_SKIP or n.startswith(".") or not SD_RE.fullmatch(n):
                continue
            full = os.path.join(root, n)
            if not os.path.isdir(full):
                continue
            # Prefer /storage/<id> over /mnt/media_rw/<id> when both exist.
            if n not in found:
                found[n] = full
            elif root == STORAGE:
                try:
                    if os.listdir(full):
                        found[n] = full
                except OSError:
                    pass
    return [found[k] for k in sorted(found.keys())]


def sd_path():
    paths = sd_paths()
    return paths[0] if paths else ""


def main_file(share):
    return os.path.join(DIR, "main-%s.conf" % share)


def find_user(users, name):
    if name is not None and not isinstance(name, str):
        raise ValueError("The username must be text")
    return next((k for k in users if k.lower() == (name or "").lower()), None)


# ---------------------------------------------------------------- samba glue

def smb_set_password(acct, pw):
    return run([tool("smbpasswd"), "-s", "-a", "-c", cfg()["conf"], acct], "%s\n%s\n" % (pw, pw))


def smb_remove(acct):
    return run([tool("smbpasswd"), "-x", "-c", cfg()["conf"], acct])


def pdb_accounts():
    """Names that really have a password stored (None = couldn't check)."""
    ok, out = run([tool("pdbedit"), "-L", "-s", cfg()["conf"]])
    if not ok:
        return None
    have = set()
    for line in out.splitlines():
        p = line.split(":")
        if len(p) >= 2 and p[1].isdigit():
            have.add(p[0].lower())
    return have


def reload_samba():
    ok, _ = run([tool("smbcontrol"), "-s", cfg()["conf"], "all", "reload-config"])
    if ok:
        return ""
    ok = kill_name("smbd", signal.SIGHUP)
    if ok:
        return ""
    return "Saved, but Samba wasn't told to reload (is it running?). It applies at the next: smb start"


def sessions():
    """Devices connected right now: [{pid, user, machine, protocol}] (None = smbstatus unavailable)."""
    ok, out = run([tool("smbstatus"), "-b", "-s", cfg()["conf"]])
    if not ok:
        return None
    rows = []
    for line in out.splitlines():
        t = line.split()
        if len(t) < 4 or not t[0].isdigit():
            continue
        i, proto = 4, ""
        if i < len(t) and t[i].startswith("("):
            while i < len(t) and not t[i].endswith(")"):
                i += 1
            i += 1
        if i < len(t):
            proto = t[i]
        rows.append({"pid": int(t[0]), "user": t[1], "machine": t[3], "protocol": proto})
    return rows


def login_names(users):
    """Samba-side account -> the login name people type."""
    m = {"root": cfg()["user"]}
    for name, u in users.items():
        m[u["acct"]] = name
    return m


def kick(names):
    """Drop live connections of these login names. Returns how many were dropped."""
    rows = sessions() or []
    users = load_db()
    names = {n.lower() for n in names}
    who = login_names(users)
    n = 0
    for r in rows:
        if who.get(r["user"], r["user"]).lower() in names:
            try:
                os.kill(r["pid"], signal.SIGTERM)
                n += 1
            except OSError:
                pass
    return n


def label(path):
    if path == STORAGE:
        return "Everything"
    if path in (
        STORAGE + "/emulated/0",
        "/mnt/pass_through/0/emulated/0",
        "/mnt/user/0/emulated/0",
        "/mnt/runtime/full/emulated/0",
        "/mnt/runtime/write/emulated/0",
        "/data/media/0",
        "/sdcard",
    ):
        return "Internal"
    base = os.path.basename(path)
    if os.path.dirname(path) in (STORAGE, "/mnt/media_rw") and SD_RE.fullmatch(base) and base not in SD_SKIP:
        return "SDcard"
    base = re.sub(r"[^A-Za-z0-9_.-]", "_", base).lstrip(".")
    return base or "folder"


def share_rows(name, user, taken):
    rows = []
    for f in user.get("folders", []):
        base = ("%s-%s" % (name, label(f["path"])))[:60]
        s, n = base, 2
        while s.lower() in taken:
            s, n = "%s%d" % (base, n), n + 1
        taken.add(s.lower())
        rows.append((s, f))
    return rows


def build_links(c, users, active):
    """Folders of symlinks: links/main/<share>/<login> -> the main share, links/ux/<login>/<share> -> an extra's folder.
    A share's path ends in %U (the name typed at login), so a login that has no link simply can't open the share."""
    new = LINKS + ".new"
    shutil.rmtree(new, ignore_errors=True)
    main = c["user"]
    mains = {c.get("share", "storage"): c.get("share_path") or STORAGE + "/emulated/0"}
    sd = sd_path()
    if sd:
        mains[c.get("sd_share", "sdcard")] = sd
    for share, target in mains.items():
        d = os.path.join(new, "main", share)
        os.makedirs(d)
        for n in variants(main) + ["root"]:
            os.symlink(target, os.path.join(d, n))
    taken = set()
    for name in active:
        u = users[name]
        for share, f in share_rows(name, u, taken):
            for v in variants(name) + [u["acct"]]:
                d = os.path.join(new, "ux", v)
                os.makedirs(d, exist_ok=True)
                os.symlink(f["path"], os.path.join(d, share))
    old = LINKS + ".old"
    shutil.rmtree(old, ignore_errors=True)
    if os.path.isdir(LINKS):
        os.rename(LINKS, old)
    os.rename(new, LINKS)
    shutil.rmtree(old, ignore_errors=True)


def render():
    """Rewrite the files Samba reads, from the saved user list."""
    c = cfg()
    users = load_db()
    main = c["user"]
    mode, lock = get_mode(), lockdown_reason()
    names = sorted(users, key=str.lower)
    active = [n for n in names if not users[n].get("disabled")]
    guard = bool(users) and not lock          # extra users exist -> the main shares get the protection rule
    umap = ["root = " + " ".join(variants(main))]
    shares, taken = ["# generated by the user admin page -- change users there\n"], set()
    if not lock:
        for name in active:
            u = users[name]
            acct = u["acct"]
            umap.append("%s = %s" % (acct, " ".join(variants(name))))
            for share, f in share_rows(name, u, taken):
                ro = "no" if f.get("rw") else "yes"
                if mode == "path":
                    shares.append("[%s]\n   path = %s\n   force user = root\n   force group = root\n"
                                  "   follow symlinks = yes\n   wide links = yes\n   create mask = 0666\n   directory mask = 0777\n"
                                  "   read only = %s\n   browseable = yes\n   guest ok = no\n\n"
                                  % (share, os.path.join(LINKS, "ux", "%U", share), ro))
                else:
                    shares.append("[%s]\n   path = %s\n   valid users = %s %s\n   force user = root\n   force group = root\n"
                                  "   follow symlinks = yes\n   wide links = yes\n   create mask = 0666\n   directory mask = 0777\n"
                                  "   read only = %s\n   browseable = yes\n   guest ok = no\n\n"
                                  % (share, f["path"], acct, name, ro))
    write_atomic(c["usermap"], "\n".join(umap) + "\n")
    write_atomic(INC_FILE, "".join(shares))
    # the rule put inside each main share while extra users exist
    everyone = []
    for n in names:
        everyone += [users[n]["acct"], n]
    for share in dict.fromkeys([c.get("share", "storage"), c.get("sd_share", "sdcard")]):
        if not guard:
            rule = "# no extra users\n"
        elif mode == "path":
            rule = "   path = %s\n" % os.path.join(LINKS, "main", share, "%U")
        elif mode == "lists":
            rule = "   valid users = root %s\n" % main
        else:
            rule = "   invalid users = %s\n" % " ".join(everyone)
        write_atomic(main_file(share), rule)
    if mode == "path" and users and not lock:
        build_links(c, users, active)
    else:
        shutil.rmtree(LINKS, ignore_errors=True)
    warns = []
    have = pdb_accounts()
    if have is not None:
        for name in names:
            if users[name]["acct"].lower() not in have:
                warns.append("WARN: %s has no password stored -- set a new one on the admin page" % name)
    return warns


def apply_changes():
    warns = render()
    w = reload_samba()
    if w:
        warns.append(w)
    return warns


# ---------------------------------------------------------------- user changes

ALLOWED_STORAGE_ROOTS = (
    STORAGE,
    "/data/media/0",
    "/mnt/pass_through/0/emulated/0",
    "/mnt/user/0/emulated/0",
    "/mnt/runtime/full/emulated/0",
    "/mnt/runtime/write/emulated/0",
    "/mnt/media_rw",
)


def _in_allowed_storage(p):
    return any(p == root or p.startswith(root + "/") for root in ALLOWED_STORAGE_ROOTS)


def clean_folder(p):
    p = os.path.normpath(str(p or ""))
    if not _in_allowed_storage(p):
        raise ValueError("Folders must be inside " + STORAGE)
    if re.search(r"[%\r\n\t]", p):
        raise ValueError("That folder name has a character that can't be used: " + p)
    if not os.path.isdir(p):
        raise ValueError("Not a folder: " + p)
    return p


def clean_folders(items):
    out, seen = [], set()
    if items is not None and not isinstance(items, list):
        raise ValueError("Folders must be a list")
    for it in items or []:
        if not isinstance(it, dict):
            raise ValueError("Each folder must have a path and a read/write setting")
        p = clean_folder(it.get("path"))
        if p not in seen:
            seen.add(p)
            out.append({"path": p, "rw": bool(it.get("rw"))})
    return out


def check_name(name):
    if not isinstance(name, str) or not NAME_RE.fullmatch(name):
        raise ValueError("Username: 1-32 letters, numbers, _ . - (start with a letter or number)")
    if name.lower() == cfg()["user"].lower() or name.lower() in RESERVED:
        raise ValueError("That username is reserved -- pick another")


def pick_account(users, pw):
    used = {u["acct"] for u in users.values()}
    last, fails = "", 0
    for acct in POOL:
        if acct in used:
            continue
        ok, msg = smb_set_password(acct, pw)
        if ok:
            return acct, ""
        last, fails = msg, fails + 1
        if fails >= 8:
            break
    return None, last or "no free login slot left"


def set_user(name, pw, folders, web="auto"):
    """Create or update (SMB login + web page login). Returns (warnings, [share names])."""
    with LOCK:
        users = load_db()
        key = find_user(users, name)
        fl = clean_folders(folders)
        pw = pw or ""
        if not isinstance(pw, str):
            raise ValueError("The password must be text")
        if pw and (len(pw) < 4 or "\n" in pw):
            raise ValueError("Password: at least 4 characters, one line")
        if key is None:
            check_name(name)
            if not pw:
                raise ValueError("A new user needs a password")
            acct, err = pick_account(users, pw)
            if not acct:
                raise ValueError("Couldn't create the login: " + err)
            key = name
            users[key] = {"acct": acct, "folders": fl, "created": time.strftime("%Y-%m-%d"), "web_rw": "auto"}
            audit("added user %s with %d folder(s)" % (key, len(fl)), "users")
        else:
            if pw:
                ok, msg = smb_set_password(users[key]["acct"], pw)
                if not ok:
                    raise ValueError("Couldn't change the password: " + msg)
                audit("changed the password of %s" % key, "users")
            if fl != users[key].get("folders", []):
                audit("changed the folders of %s (%d now)" % (key, len(fl)), "users")
            users[key]["folders"] = fl
        users[key]["web_rw"] = web if web in ("ro", "rw") else "auto"
        save_db(users)
        if pw:
            _save_extra_webpw(key, pw)
        warns = apply_changes()
        warns += web_warn(fb_apply, key, users[key], pw or _get_extra_webpw(key))
        if pw or not fl:
            kick([key])
        shares = [s for s, _ in share_rows(key, users[key], set())]
        return warns, shares


def toggle_user(name, disabled):
    with LOCK:
        users = load_db()
        key = find_user(users, name)
        if key is None:
            raise ValueError("No such user")
        users[key]["disabled"] = bool(disabled)
        save_db(users)
        run([tool("smbpasswd"), "-d" if disabled else "-e", "-c", cfg()["conf"], users[key]["acct"]])
        audit("%s %s" % ("disabled" if disabled else "enabled", key), "users")
        warns = apply_changes()
        warns += web_warn(fb_apply, key, users[key], _get_extra_webpw(key))
        if disabled:
            kick([key])
        return warns


def del_user(name):
    with LOCK:
        users = load_db()
        key = find_user(users, name)
        if key is None:
            raise ValueError("No such user")
        kick([key])
        smb_remove(users[key]["acct"])
        del users[key]
        save_db(users)
        _del_extra_webpw(key)
        audit("deleted user %s" % key, "users", "warn")
        return apply_changes() + web_warn(fb_remove, key)


# ---------------------------------------------------------------- health + watchdog

def event(msg):
    """A noteworthy happening (restart, gave up, back again): goes to the log and the Status tab."""
    bad = any(w in msg for w in ("could not", "keeps stopping", "error"))
    audit(msg, "watchdog", "error" if bad else "warn" if "down" in msg else "info")


def recent_events(n=8):
    return ["%s  %s" % (r["t"], r["msg"]) for r in read_log("watchdog", "", n)[0]]


def proc_running(name):
    try:
        for pid in os.listdir("/proc"):
            if pid.isdigit():
                try:
                    with open("/proc/%s/comm" % pid) as fc:
                        comm = fc.read().strip()
                    if comm == name:
                        with open("/proc/%s/stat" % pid) as fs:
                            stat = fs.read()
                        if stat[stat.rindex(")") + 2:][:1] != "Z":      # a dead process nobody collected yet doesn't count
                            return True
                except (OSError, ValueError):
                    pass
    except OSError:
        pass
    return False


def port_ok(p):
    try:
        hx = ":%04X" % int(p)
        for fn in ("/proc/net/tcp", "/proc/net/tcp6"):
            try:
                with open(fn) as f:
                    for line in f:
                        cols = line.split()
                        if len(cols) >= 4 and cols[1].upper().endswith(hx) and cols[3] == "0A":
                            return True
            except (OSError, IndexError):
                pass
        with socket.create_connection(("127.0.0.1", int(p)), timeout=2.0):
            return True
    except (OSError, ValueError):
        return False


def svc_stopped(name):
    return os.path.exists(os.path.join(DIR, "stopped." + name))


def svc_set_stopped(name, stopped):
    p = os.path.join(DIR, "stopped." + name)
    if stopped:
        write_atomic(p, "stopped\n")
        try:
            os.remove(os.path.join(DIR, "hold." + name))
        except OSError:
            pass
    else:
        try:
            os.remove(p)
        except OSError:
            pass


def svc_set_hold(name, held):
    p = os.path.join(DIR, "hold." + name)
    if held:
        write_atomic(p, str(int(time.time())) + "\n")
    else:
        try:
            os.remove(p)
        except OSError:
            pass


def svc_held(name):
    """True when stopped intentionally or while an explicit smb CLI restart is running."""
    if svc_stopped(name):
        return True
    p = os.path.join(DIR, "hold." + name)
    try:
        age = time.time() - os.path.getmtime(p)
        return 0 <= age < 300
    except OSError:
        return False


def services():
    c = cfg()
    port = smb_port()
    be = fb_backend()
    smb_up = bool(port) and proc_running("smbd")
    smb_stopped = not smb_up and svc_stopped("smb")
    nmbd_up = proc_running("nmbd")
    web_up = port_ok(c.get("web_port", 8080))
    web_stopped = not web_up and svc_stopped("web")
    return [
        {"id": "smb", "name": "SMB file sharing", "ok": smb_up,
         "optional": smb_stopped, "stopped": smb_stopped,
         "detail": ("port %s" % port) if smb_up else ("stopped intentionally" if smb_stopped else "not answering")},
        {"id": "nmbd", "name": "Network name (so the phone shows up by name)", "ok": nmbd_up,
         "detail": "stopped intentionally" if smb_stopped else "optional", "optional": True},
        {"id": "web", "name": "Web page", "ok": web_up,
         "optional": web_stopped, "stopped": web_stopped,
         "detail": "%s, %s" % (be or "?", ("port %s" % c.get("web_port", 8080)) if web_up else ("stopped intentionally" if web_stopped else "not answering"))},
        {"id": "admin", "name": "User admin page (this page)", "ok": True, "detail": "port %s" % c.get("port", 8081)},
    ]


def _active_power_wakelocks():
    """Return only active (non-DISABLED) lines inside the 'Wake Locks:' section of dumpsys power."""
    try:
        r = subprocess.run(["/system/bin/dumpsys", "power"], capture_output=True, text=True, timeout=4)
    except (OSError, subprocess.SubprocessError):
        return None
    if r.returncode != 0 and not r.stdout:
        return None
    in_wl = False
    active = []
    for line in r.stdout.splitlines():
        if line.startswith("Wake Locks:"):
            in_wl = True
            continue
        if in_wl:
            if not line.strip() or (line and not line[0].isspace()):
                in_wl = False
                continue
            up = line.upper()
            if "_WAKE_LOCK" in up and "DISABLED" not in up:
                active.append(line)
    return active


def _write_wakelock_want(on):
    try:
        os.makedirs(DIR, exist_ok=True)
        write_atomic(os.path.join(DIR, "wakelock.want"), "%d %d\n" % (1 if on else 0, int(time.time() * 1000)))
    except OSError:
        pass


def wakelock_state():
    sources = []
    kernel = False
    termux = False
    app = False
    kernel_writable = os.access("/sys/power/wake_lock", os.W_OK)
    try:
        with open("/sys/power/wake_lock") as f:
            held_tokens = set(f.read().split())
            if "a30s_smb" in held_tokens or "rootsmb_server" in held_tokens:
                kernel = True
                sources.append("Kernel (a30s_smb)")
    except OSError:
        pass
    is_alp = os.path.exists("/etc/alpine-release")
    try:
        tuid = "" if is_alp else str(term_ids()[0])
    except Exception:
        tuid = ""
    active_lines = _active_power_wakelocks() or []
    for line in active_lines:
        low = line.lower()
        if "rootsmb" in low:
            app = True
            if "App" not in sources:
                sources.append("App")
        if "termux" in low or (tuid and tuid != "0" and re.search(r"\buid=%s(?:[ )]|$)" % re.escape(tuid), low)):
            termux = True
            if "Termux" not in sources:
                sources.append("Termux")
    return {
        "held": kernel or termux or app,
        "kernel": kernel,
        "termux": termux,
        "app": app,
        "kernel_writable": kernel_writable,
        "sources": sources,
    }


def set_wakelock(on):
    pk = "com.termux"
    is_alp = os.path.exists("/etc/alpine-release")
    try:
        pk = "com.aistudio.rootsmb.kqvxtr" if is_alp else (os.path.basename(os.path.dirname(os.path.dirname(cfg()["prefix"]))) or "com.termux")
    except Exception:
        pass
    _write_wakelock_want(on)
    if on:
        for payload in ("a30s_smb", "a30s_smb\n"):
            try:
                with open("/sys/power/wake_lock", "w") as f:
                    f.write(payload)
                break
            except OSError:
                continue
        act = "com.termux.service_wake_lock"
    else:
        for name in ("a30s_smb", "rootsmb_server"):
            for payload in (name, name + "\n"):
                try:
                    with open("/sys/power/wake_unlock", "w") as f:
                        f.write(payload)
                    break
                except OSError:
                    continue
        act = "com.termux.service_wake_unlock"
    if not is_alp:
        try:
            subprocess.run(["/system/bin/am", "startservice", "--user", "0", "-n",
                            "%s/com.termux.app.TermuxService" % pk, "-a", act],
                           stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=4)
        except (OSError, subprocess.SubprocessError):
            pass
    time.sleep(0.15)
    audit("wake lock turned %s from admin page" % ("ON" if on else "off"), "system")
    return wakelock_state()


def read_num(path, scale=1.0):
    try:
        with open(path) as f:
            return float(f.read().split()[0]) / scale
    except (OSError, ValueError):
        return None


def disk(path):
    try:
        st = os.statvfs(path)
        return {"free": st.f_bavail * st.f_frsize, "total": st.f_blocks * st.f_frsize}
    except OSError:
        return None


def battery_dir(base="/sys/class/power_supply"):
    """The phone's battery in sysfs. It is called 'battery' on most phones, but not all."""
    try:
        names = ["battery", "Battery", "BAT0", "bms"] + sorted(os.listdir(base))
    except OSError:
        return base + "/battery"
    for n in names:
        d = os.path.join(base, n)
        try:
            with open(d + "/type") as f:
                if f.read().strip().lower() == "battery" and os.path.exists(d + "/capacity"):
                    return d
        except OSError:
            continue
    return base + "/battery"


def api_status():
    c = cfg()
    bat = battery_dir()
    level = read_num(bat + "/capacity")
    try:
        with open(bat + "/status") as f:
            charging = f.read().strip().lower() in ("charging", "full")
    except OSError:
        charging = None
    mem = {}
    try:
        with open("/proc/meminfo") as f:
            for line in f:
                k, v = line.split(":", 1)
                if k in ("MemTotal", "MemAvailable"):
                    mem[k] = int(v.split()[0]) * 1024
    except (OSError, ValueError):
        pass
    sd = sd_path()
    rows = sessions()
    wrows = web_sessions()
    load_avg = None
    try:
        parts = open("/proc/loadavg").read().split()
        if len(parts) >= 2:
            load_avg = "%s / %s" % (parts[0], parts[1])
    except OSError:
        pass
    return {
        "services": services(),
        "wakelock": wakelock_state(),
        "watchdog": {"on": not os.path.exists(WD_OFF_FILE), "events": recent_events(),
                     "restarts": {k: len([t for t in v["restarts"] if time.time() - t < 1800]) for k, v in WD.items()}},
        "phone": {"battery": None if level is None else {"level": int(level), "charging": charging,
                                                         "temp": read_num(bat + "/temp", 10.0)},
                  "internal": disk(c.get("share_path") or STORAGE + "/emulated/0"),
                  "sd": disk(sd) if sd else None,
                  "mem": {"free": mem.get("MemAvailable"), "total": mem.get("MemTotal")} if mem else None,
                  "uptime": read_num("/proc/uptime"),
                  "load": load_avg},
        "connected": None if rows is None else len(rows),
        "web_connected": None if wrows is None else len(wrows),
    }


def restart_smb():
    c = cfg()
    env = fb_env()
    smbd, fb = tool("smbd"), int(c.get("fallback_port") or 8445)
    kill_name("nmbd")
    kill_name("smbd")
    for _ in range(12):
        if not proc_running("smbd") and not smb_port():
            break
        time.sleep(0.25)
    kill_name("smbd", signal.SIGKILL)
    kill_name("nmbd", signal.SIGKILL)
    time.sleep(0.5)
    for args, port in (([], 445), (["-p", str(fb)], fb)):
        spawn([smbd, "-D", "--configfile=" + c["conf"]] + args, env=env)
        for _ in range(8):
            time.sleep(0.25)
            if port_ok(port):
                restart_nmbd()
                return "port %d" % port
        kill_name("smbd", signal.SIGKILL)
        time.sleep(0.5)
    raise OSError("smbd would not start (smb logs)")


def restart_nmbd():
    c = cfg()
    spawn([tool("nmbd"), "-D", "--configfile=" + c["conf"]], env=fb_env())
    time.sleep(0.5)
    return ""


def restart_web():
    be = fb_backend()
    if be == "quantum":
        qb_reload([], force=True)
        return "quantum"
    if be == "filebrowser":
        fb_stop()
        fb_start()
        return "filebrowser"
    if be == "miniserve":
        ms_reload([], force=True)
        return "miniserve"
    raise FBError("Restart web from here supports Quantum, File Browser, or miniserve (run: smb web restart)")


SVC_CTRL_LOCK = threading.Lock()


def stop_smb_service():
    svc_set_stopped("smb", True)
    WD.setdefault("smb", {"fails": 0, "restarts": []})["fails"] = 0
    WD.setdefault("nmbd", {"fails": 0, "restarts": []})["fails"] = 0
    kill_name("smbd")
    kill_name("nmbd")
    for _ in range(16):
        if not smb_port() and not proc_running("smbd"):
            return "stopped"
        time.sleep(0.25)
    kill_name("smbd", signal.SIGKILL)
    kill_name("nmbd", signal.SIGKILL)
    time.sleep(0.5)
    if smb_port():
        raise OSError("SMB server did not stop")
    return "stopped"


def stop_web_service():
    svc_set_stopped("web", True)
    WD.setdefault("web", {"fails": 0, "restarts": []})["fails"] = 0
    port = int(cfg().get("web_port", 8080))
    for name in ("fbquantum", "filebrowser", "miniserve"):
        kill_name(name)
    for _ in range(16):
        if not port_ok(port):
            return "stopped"
        time.sleep(0.25)
    for name in ("fbquantum", "filebrowser", "miniserve"):
        kill_name(name, signal.SIGKILL)
    time.sleep(0.5)
    if port_ok(port):
        raise OSError("Web page did not stop")
    return "stopped"


def control_service(sid, act):
    if sid not in ("smb", "web"):
        raise ValueError("Unknown service: " + str(sid))
    if act not in ("start", "stop", "restart"):
        raise ValueError("Unknown action: " + str(act))
    with SVC_CTRL_LOCK:
        if sid == "smb":
            if act == "stop":
                res = stop_smb_service()
                audit("SMB server stopped from admin page", "system", "warn")
            else:
                svc_set_stopped("smb", False)
                svc_set_hold("smb", True)
                try:
                    WD.setdefault("smb", {"fails": 0, "restarts": []})["fails"] = 0
                    res = restart_smb()
                finally:
                    svc_set_hold("smb", False)
                audit("SMB server %sed from admin page (%s)" % (act, res), "system")
            return res
        else:
            if act == "stop":
                res = stop_web_service()
                audit("Web page stopped from admin page", "web", "warn")
            else:
                svc_set_stopped("web", False)
                svc_set_hold("web", True)
                try:
                    WD.setdefault("web", {"fails": 0, "restarts": []})["fails"] = 0
                    res = restart_web()
                finally:
                    svc_set_hold("web", False)
                audit("Web page %sed from admin page (%s)" % (act, res), "web")
            return res


def wd_try(name, ok, restart_fn, label, min_fails=2):
    """Restart a stopped service, but only after consecutive bad checks and at most 3 times in 30 minutes."""
    st = WD.setdefault(name, {"fails": 0, "restarts": []})
    if ok:
        st["fails"], st["quiet"] = 0, False
        return
    st["fails"] += 1
    if st["fails"] < min_fails:
        return
    now = time.time()
    st["restarts"] = [t for t in st["restarts"] if now - t < 1800]
    if len(st["restarts"]) >= 3:
        if not st.get("quiet"):
            st["quiet"] = True
            event("%s keeps stopping -- not restarting it again for a while (try: smb start, smb logs)" % label)
        return
    st["quiet"] = False
    st["restarts"].append(now)
    try:
        r = restart_fn()
        event("%s was down -> restarted%s" % (label, (" (%s)" % r) if r else ""))
        st["fails"] = 0
    except (FBError, OSError, ValueError) as e:
        event("%s was down and could not be restarted: %s" % (label, e))


def watchdog_tick():
    sv = {x["id"]: x for x in services()}
    if svc_held("smb"):
        WD.setdefault("smb", {"fails": 0, "restarts": []})["fails"] = 0
        WD.setdefault("nmbd", {"fails": 0, "restarts": []})["fails"] = 0
    else:
        wd_try("smb", sv["smb"]["ok"], restart_smb, "SMB server")
        if sv["smb"]["ok"]:
            wd_try("nmbd", sv["nmbd"]["ok"], restart_nmbd, "Network name service")
    be = fb_backend()
    if be in ("filebrowser", "quantum", "miniserve"):
        if svc_held("web"):
            WD.setdefault("web", {"fails": 0, "restarts": []})["fails"] = 0
        else:
            # Never prematurely kill a live web server experiencing transient I/O load while streaming a movie
            wproc = "fbquantum" if be == "quantum" else ("miniserve" if be == "miniserve" else "filebrowser")
            web_alive = proc_exists(wproc)
            wd_try("web", sv["web"]["ok"], restart_web, "Web page", min_fails=4 if web_alive else 2)
    if be in ("filebrowser", "quantum", "miniserve") and not svc_held("web"):
        qb_trim_log()


def watchdog_loop():
    CTX.ip = "watchdog"
    time.sleep(float(os.environ.get("A30S_WD_DELAY", "90")))     # let `smb start` finish before judging anything
    env_tick = os.environ.get("A30S_WD_TICK")
    while True:
        try:
            if not os.path.exists(WD_OFF_FILE):
                watchdog_tick()
            jobs_janitor()
        except Exception as e:
            audit("watchdog error: %s: %s" % (type(e).__name__, e), "watchdog", "error")
        if env_tick:
            sleep_s = float(env_tick)
        elif os.path.exists(WD_OFF_FILE) or (svc_stopped("smb") and svc_stopped("web")):
            sleep_s = 120.0
        elif any(v.get("fails", 0) > 0 for v in WD.values()):
            sleep_s = 20.0
        else:
            sleep_s = 60.0
        time.sleep(sleep_s)


def health_text():
    st = api_status()
    out = []
    for s in st["services"]:
        state_lbl = "OK" if s["ok"] else ("STOPPED" if s.get("stopped") else ("off" if s.get("optional") else "DOWN"))
        out.append("   %-8s %s  (%s)" % (state_lbl, s["name"], s["detail"]))
    ph = st["phone"]
    if ph["battery"]:
        b = ph["battery"]
        out.append("   battery %d%%%s%s" % (b["level"], ", charging" if b["charging"] else "",
                                            (", %.0f C" % b["temp"]) if b["temp"] else ""))
    for k, nm in (("internal", "internal storage"), ("sd", "SD card")):
        d = ph[k]
        if d:
            out.append("   %s: %.1f GB free of %.1f GB" % (nm, d["free"] / 1e9, d["total"] / 1e9))
    out.append("   watchdog: %s" % ("on (restarts SMB, the web page and the name service if they stop)" if st["watchdog"]["on"] else "PAUSED"))
    for e in st["watchdog"]["events"][:5]:
        out.append("     " + e)
    return "\n".join(out)


# ---------------------------------------------------------------- main login password

def fb_set_main(name, new_name=None, pw=None):
    """Rename and/or give a new password to the main login on the web page. Raises FBError if it can't."""
    be = fb_backend()
    if pw:
        try:
            write_atomic(QB_PASS_FILE, pw + "\n", 0o600)
        except OSError:
            pass
    if be == "quantum":
        return qb_set_main(name, new_name, pw)
    if be == "miniserve":
        return ms_set_main(name, new_name, pw)
    try:
        ex = fb_find(fb_list(), name)
        if ex is None:
            raise FBError("the web page has no login called %s" % name)
        if new_name and new_name != name:
            st, body = fb_call("PUT", "/api/users/%s" % ex["id"],
                               {"what": "user", "which": ["username"], "data": {"id": ex["id"], "username": new_name}})
            if st != 200:
                raise FBError("HTTP %d %s" % (st, body.strip()[:120]))
        if pw:
            st, body = fb_call("PUT", "/api/users/%s" % ex["id"],
                               {"what": "user", "which": ["password"], "data": {"id": ex["id"], "password": pw}})
            if st != 200:
                raise FBError("HTTP %d %s" % (st, body.strip()[:120]))
        FBTOK[0] = ""
    except FBError as first:
        args = ["users", "update", name]
        if new_name and new_name != name:
            args += ["--username", new_name]
        if pw:
            args += ["--password", pw]
        with FBCLI:
            fb_stop()
            try:
                ok, out = fb_cli(*args)
            finally:
                fb_start()
        if not ok:
            raise FBError("%s | command line: %s" % (first, out.strip()[:150]))


def keep_for_script(path, text):
    """The script runs as the Termux user, so these files must belong to it."""
    write_atomic(path, text, 0o600)
    try:
        st = os.stat(cfg()["prefix"])
        os.chown(path, st.st_uid, st.st_gid)
    except OSError:
        pass


def set_main_account(current, new_user=None, new_pw=None):
    """Change the main login's username and/or password everywhere: the web page, SMB, this admin page, and the
    script's saved copy. Returns warnings; raises ValueError (nothing changed) if it can't."""
    c = cfg()
    old = c["user"]
    new_user = (new_user or old).strip()
    new_pw = new_pw or ""
    rename, repass = new_user != old, bool(new_pw)
    if not rename and not repass:
        raise ValueError("Nothing to change")
    if rename:
        if not NAME_RE.fullmatch(new_user):
            raise ValueError("Username: 1-32 letters, numbers, _ . - (start with a letter or number)")
        if (new_user.lower() in RESERVED or new_user.lower() == c.get("fb_user", "a30s-api").lower()
                or find_user(load_db(), new_user)):
            raise ValueError("That username is taken or reserved -- pick another")
    if repass:
        if current is not None and new_pw == current:
            raise ValueError("That is already the password")
        if not PW_OK.fullmatch(new_pw):
            raise ValueError("New password: 6-64 characters, letters, numbers and _ . @ # + = : , - only")
    with LOCK:
        warns, fb_done = [], False
        if fb_backend() in ("filebrowser", "quantum", "miniserve"):
            try:                                   # first, because it is the part most likely to refuse
                fb_set_main(old, new_user if rename else None, new_pw if repass else None)
                fb_done = True
            except FBError as e:
                raise ValueError("The web page wouldn't accept the change, so nothing was changed: %s" % e)
        else:
            warns.append("The web page is using %s, which keeps the old login until the next: smb start" % (fb_backend() or "something else"))
        if repass:
            ok, msg = smb_set_password("root", new_pw)
            if not ok:
                if fb_done:                        # put the web page back as it was
                    try:
                        fb_set_main(new_user if rename else old, old if rename else None, current if (repass and current) else None)
                    except FBError:
                        warns.append("could not undo the web page change -- run: smb start")
                raise ValueError("Couldn't change the SMB password: " + msg)
            keep_for_script(MAIN_PASS_FILE, new_pw + "\n")
        if rename:
            keep_for_script(MAIN_USER_FILE, new_user + "\n")
        c["user"] = new_user
        if repass:
            salt = secrets.token_hex(8)
            c["salt"], c["hash"] = salt, pw_hash(new_pw, salt)
        write_atomic(CFG_FILE, json.dumps(c, indent=1), 0o600)
        audit("main login changed: %s" % ", ".join(
            (["username %s -> %s" % (old, new_user)] if rename else []) + (["password"] if repass else [])), "account", "warn")
        warns += apply_changes()                  # the SMB user mapping and links use the new name
        return warns


def set_main_password(new, current=None):
    return set_main_account(current, None, new)


# ---------------------------------------------------------------- terminal (commands from the admin page)
# Off by default. When on, it must be unlocked with the password (and locks itself again after 10 idle minutes).
# Commands run detached, with their output going to a file, so they keep running (and can be read afterwards)
# even if the command restarts this very admin page (smb start).

class NeedConfirm(Exception):
    pass


WAKE_HELD = r"""active_wl() { /system/bin/dumpsys power 2>/dev/null | awk '/^Wake Locks:/{inwl=1;next} inwl && (/^[A-Za-z]/ || /^[[:space:]]*$/){inwl=0} inwl && /^[[:space:]]+[A-Z_]+_WAKE_LOCK/ && !/DISABLED/{print}'; }
held() { grep -qwE "a30s_smb|rootsmb_server" /sys/power/wake_lock 2>/dev/null || active_wl | grep -qiE "a30s_smb|rootsmb_server|RootSMB|termux|uid=__TUID__[ )]"; }
show() { echo "Kernel (/sys/power/wake_lock): $(cat /sys/power/wake_lock 2>/dev/null | tr '\n' ' ')"; echo "Android PowerManager:"; active_wl | head -8; }
"""
WAKE_ON = WAKE_HELD + r"""if held; then echo "RESULT: the wake lock is already ON."; exit 0; fi
echo "Acquiring kernel wake lock (a30s_smb)..."
[ -w /sys/power/wake_lock ] && (printf '%s' 'a30s_smb' > /sys/power/wake_lock 2>/dev/null || printf '%s\n' 'a30s_smb' > /sys/power/wake_lock 2>/dev/null || true)
if [ ! -f /etc/alpine-release ]; then
  /system/bin/am startservice --user 0 -n com.termux/com.termux.app.TermuxService -a com.termux.service_wake_lock 2>&1 || true
fi
sleep 1
if held; then echo "RESULT: the wake lock is now ON."; exit 0; fi
echo "RESULT: kernel sysfs wake_lock unavailable on this kernel; RootSMB keep-alive service still manages PowerManager lock."
show
exit 0
"""
WAKE_OFF = WAKE_HELD + r"""if ! held; then echo "RESULT: the wake lock is already OFF."; exit 0; fi
echo "Releasing kernel wake lock (a30s_smb / rootsmb_server)..."
if [ -w /sys/power/wake_unlock ]; then
  for _wl in a30s_smb rootsmb_server; do
    printf '%s' "$_wl" > /sys/power/wake_unlock 2>/dev/null || printf '%s\n' "$_wl" > /sys/power/wake_unlock 2>/dev/null || true
  done
fi
if [ ! -f /etc/alpine-release ]; then
  /system/bin/am startservice --user 0 -n com.termux/com.termux.app.TermuxService -a com.termux.service_wake_unlock 2>&1 || true
fi
sleep 1
if ! held; then echo "RESULT: the wake lock is now OFF."; exit 0; fi
echo "RESULT: PowerManager lock is still held by an active app/service."
show
exit 0
"""
WAKE_CHECK = WAKE_HELD + r"""if held; then echo "RESULT: the wake lock is ON."; else echo "RESULT: the wake lock is OFF."; fi
show
"""
BUTTONS = [
    {"id": "start", "group": "Services", "label": "Start all", "cmd": "smb start"},
    {"id": "restart", "group": "Services", "label": "Restart everything", "cmd": "smb start",
     "confirm": "This restarts SMB, the web page and this admin page. The page reconnects by itself after about a minute."},
    {"id": "stop", "group": "Services", "label": "Stop everything", "cmd": "smb stop",
     "confirm": "This stops SMB, the web page and this admin page. To use them again run  smb start  in Termux."},
    {"id": "restart-smb", "group": "Services", "label": "Restart SMB", "cmd": "smb smb restart"},
    {"id": "smb-stop", "group": "Services", "label": "Stop SMB", "cmd": "smb smb stop",
     "confirm": "Stop only the SMB file server (Web and Admin stay running)?"},
    {"id": "restart-web", "group": "Services", "label": "Restart Web", "cmd": "smb web restart"},
    {"id": "web-stop", "group": "Services", "label": "Stop Web", "cmd": "smb web stop",
     "confirm": "Stop only the web page (SMB and Admin stay running)?"},
    {"id": "restart-admin", "group": "Services", "label": "Restart Admin", "cmd": "smb admin",
     "confirm": "Restart the admin page? It reconnects automatically in a few seconds."},
    {"id": "admin-stop", "group": "Services", "label": "Stop Admin", "cmd": "smb admin stop",
     "confirm": "Stop only this admin page (SMB and Web stay running)?"},
    {"id": "status", "group": "Diagnostics", "label": "Status", "cmd": "smb status"},
    {"id": "test", "group": "Diagnostics", "label": "Self-test", "cmd": "smb test"},
    {"id": "doctor", "group": "Diagnostics", "label": "Doctor", "cmd": "smb doctor"},
    {"id": "who", "group": "Diagnostics", "label": "Connected", "cmd": "smb who"},
    {"id": "users", "group": "Diagnostics", "label": "Extra users", "cmd": "smb users"},
    {"id": "conf", "group": "Diagnostics", "label": "Active conf", "cmd": "smb conf"},
    {"id": "version", "group": "Diagnostics", "label": "Version", "cmd": "smb version"},
    {"id": "autostart", "group": "Diagnostics", "label": "Boot status", "cmd": "smb autostart status"},
    {"id": "autostart-on", "group": "Diagnostics", "label": "Autostart ON", "cmd": "smb autostart on"},
    {"id": "autostart-off", "group": "Diagnostics", "label": "Autostart OFF", "cmd": "smb autostart off",
     "confirm": "Remove Magisk and Termux:Boot startup scripts so servers stay off after reboot?"},
    {"id": "logs", "group": "Logs", "label": "SMB log", "cmd": "smb logs"},
    {"id": "logs-web", "group": "Logs", "label": "Web log", "cmd": "smb logs web"},
    {"id": "logs-admin", "group": "Logs", "label": "Admin log", "cmd": "smb logs admin"},
    {"id": "logs-install", "group": "Logs", "label": "Install log", "cmd": "smb logs install"},
    {"id": "webupdate", "group": "Movies & Web", "label": "Update Web", "cmd": "smb webupdate"},
    {"id": "movies-setup", "group": "Movies & Web", "label": "Movies setup", "cmd": "smb movies setup"},
    {"id": "movies-check", "group": "Movies & Web", "label": "Movies check", "cmd": "smb movies check"},
    {"id": "movies-convert", "group": "Movies & Web", "label": "Convert movies", "cmd": "smb movies convert"},
    {"id": "movies-status", "group": "Movies & Web", "label": "Movies status", "cmd": "smb movies status"},
    {"id": "movies-stop", "group": "Movies & Web", "label": "Movies stop", "cmd": "smb movies stop",
     "confirm": "Stop the running movie conversion job?"},
    {"id": "wake-on", "group": "Phone", "label": "Wake lock ON", "cmd": WAKE_ON, "root": True},
    {"id": "wake-off", "group": "Phone", "label": "Wake lock OFF", "cmd": WAKE_OFF, "root": True},
    {"id": "wake-check", "group": "Phone", "label": "Wake status", "cmd": WAKE_CHECK, "root": True},
    {"id": "storage", "group": "Phone", "label": "Free space", "cmd": "df -h /storage/emulated/0"},
    {"id": "ip", "group": "Phone", "label": "IP address", "cmd": "ip -4 addr show | grep inet"},
    {"id": "battery", "group": "Phone", "label": "Battery",
     "cmd": 'for d in /sys/class/power_supply/*; do [ "$(cat $d/type 2>/dev/null | tr A-Z a-z)" = battery ] && [ -r "$d/capacity" ] && { echo "$(cat $d/capacity)%  $(cat $d/status 2>/dev/null)"; break; }; done'},
    {"id": "id", "group": "Phone", "label": "Who am I (id)", "cmd": "id", "root": True},
    {"id": "ports", "group": "Phone", "label": "Open ports",
     "cmd": "ss -tuln 2>/dev/null || cat /proc/net/tcp /proc/net/tcp6 | head -n 40", "root": True},
    {"id": "procs", "group": "Phone", "label": "Server procs",
     "cmd": "ps -A | grep -E 'smbd|nmbd|quantum|filebrowser|smbadmin|miniserve'", "root": True},
    {"id": "reboot", "group": "Phone", "label": "Reboot phone", "cmd": "/system/bin/reboot", "root": True,
     "confirm": "This restarts the whole phone. Everything starts again by itself only if autostart is set up."},
    {"id": "poweroff", "group": "Phone", "label": "Power off", "cmd": "/system/bin/reboot -p", "root": True,
     "confirm": "This turns the phone OFF. You will have to switch it on by hand."},
]
DANGER = [
    (re.compile(r"\brm\s+(-\S*\s+)*-\S*[rR]|\brm\s+.*--recursive"), "deletes folders and everything inside them for good"),
    (re.compile(r"\b(mkfs\S*|fdisk|parted|wipefs|blkdiscard)\b"), "can erase a whole drive"),
    (re.compile(r"\bdd\s[^|;]*\b(of|if)="), "dd can overwrite a whole drive"),
    (re.compile(r">\s*/dev/(?!null)"), "writes straight to a device"),
    (re.compile(r"\b(reboot|shutdown|poweroff|halt)\b"), "restarts or turns off the phone"),
    (re.compile(r"\b(chmod|chown)\s+(-\S*\s+)*-\S*R"), "changes permissions on a whole folder tree"),
    (re.compile(r"\b(pkill|killall)\b|\bkill\s+-9\s+-1\b"), "stops running programs"),
    (re.compile(r":\(\)\s*\{"), "is a fork bomb"),
]


def term_enabled():
    return os.path.exists(TERM_ON_FILE)


def sys_env():
    e = dict(os.environ)
    e.pop("LD_LIBRARY_PATH", None)
    e.pop("LD_PRELOAD", None)
    path = e.get("PATH") or ""
    for bp in ("/system/bin", "/system/xbin", "/vendor/bin"):
        if bp not in path:
            path = (path + ":" + bp) if path else bp
    e["PATH"] = path
    e.setdefault("ANDROID_ROOT", "/system")
    e.setdefault("ANDROID_DATA", "/data")
    return e


_HOST_EXEC_CACHE = None


def _host_exec_prefix():
    """When running inside the Standalone Alpine chroot, enter Android PID 1's mount namespace and root."""
    global _HOST_EXEC_CACHE
    if _HOST_EXEC_CACHE is not None:
        return list(_HOST_EXEC_CACHE)
    if not os.path.exists("/etc/alpine-release"):
        _HOST_EXEC_CACHE = []
        return []
    bins = []
    which_ns = shutil.which("nsenter")
    if which_ns:
        bins.append([which_ns])
    for cand in ("/usr/bin/nsenter", "/bin/nsenter", "/system/bin/nsenter"):
        if os.path.isfile(cand) and os.access(cand, os.X_OK):
            item = [cand]
            if item not in bins:
                bins.append(item)
    for bb in ("/data/adb/magisk/busybox", "/data/adb/ksu/bin/busybox", "/data/adb/ap/bin/busybox", "/sbin/.magisk/busybox/busybox"):
        if os.path.isfile(bb) and os.access(bb, os.X_OK):
            bins.append([bb, "nsenter"])
    probe = [
        "/system/bin/sh", "-c",
        "test ! -e /etc/alpine-release && (test -x /system/bin/app_process64 || test -x /system/bin/app_process32 || test -x /system/bin/screencap)",
    ]
    base_env = sys_env()
    for base in bins:
        for flags in (["-t", "1", "-m", "-r", "--"], ["-t", "1", "-m", "-r/proc/1/root", "--"]):
            prefix = base + flags
            try:
                r = subprocess.run(
                    prefix + probe,
                    stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                    env=base_env, timeout=2.0,
                )
                if r.returncode == 0:
                    _HOST_EXEC_CACHE = list(prefix)
                    return list(_HOST_EXEC_CACHE)
            except (OSError, subprocess.SubprocessError):
                continue
    _HOST_EXEC_CACHE = []
    return []


def _host_cmd(cmd):
    p = _host_exec_prefix()
    return (p + list(cmd)) if p else list(cmd)


def term_ids():
    st = os.stat(cfg()["prefix"])
    return st.st_uid, st.st_gid


def uid_groups(uid):
    """The extra groups the Termux app runs with (network, storage...). Taken from a running Termux process."""
    try:
        for pid in os.listdir("/proc"):
            if not pid.isdigit():
                continue
            try:
                txt = open("/proc/%s/status" % pid).read()
            except OSError:
                continue
            m = re.search(r"^Uid:\s+(\d+)", txt, re.M)
            g = re.search(r"^Groups:[ \t]*(.*)$", txt, re.M)
            if m and int(m.group(1)) == uid and g and g.group(1).split():
                return [int(x) for x in g.group(1).split()]
    except OSError:
        pass
    return [3003, 1015, 1028, 9997]


def term_env():
    c = cfg()
    p = c["prefix"]
    is_alp = os.path.exists("/etc/alpine-release")
    path = ("/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:%s/bin:/system/bin:/system/xbin:/vendor/bin" % p) if is_alp \
        else ("%s/bin:%s/bin/applets:/system/bin:/system/xbin" % (p, p))
    shell_bin = "/bin/bash" if (is_alp and os.path.exists("/bin/bash")) else os.path.join(p, "bin", "bash")
    return {"PREFIX": p, "HOME": c.get("home") or os.path.join(os.path.dirname(p), "home"),
            "TMPDIR": "/tmp" if is_alp else os.path.join(p, "tmp"),
            "LANG": "C.UTF-8" if is_alp else "en_US.UTF-8",
            "TERM": "dumb", "SHELL": shell_bin,
            "PATH": path, "DEBIAN_FRONTEND": "noninteractive",
            "ANDROID_ROOT": "/system", "ANDROID_DATA": "/data", "EXTERNAL_STORAGE": "/sdcard"}


def unlock_key(token):
    return tok_hash(token) if token else "basic"


def term_left(key):
    return max(0, int(UNLOCK.get(key, 0) - time.time()))


def term_touch(key):
    if term_left(key) > 0:
        UNLOCK[key] = time.time() + UNLOCK_SECS


def term_check(key):
    if not term_enabled():
        raise PermissionError("The terminal is switched off (About tab)")
    if term_left(key) <= 0:
        raise PermissionError("The terminal is locked -- unlock it with your password")


def job_paths(jid):
    return (os.path.join(JOBS_DIR, jid + ".json"), os.path.join(JOBS_DIR, jid + ".out"), os.path.join(JOBS_DIR, jid + ".rc"))


def boot_id():
    try:
        return open("/proc/sys/kernel/random/boot_id").read().strip()
    except OSError:
        return ""


def proc_start(pid):
    """When a process started (ticks since boot) and whether it is alive and not a zombie.
    Used to tell OUR command apart from some other program that was handed the same process number."""
    try:
        st = open("/proc/%d/stat" % pid).read()
        rest = st[st.rindex(")") + 2:].split()
        return "" if rest[0] == "Z" else rest[19]
    except (OSError, ValueError, IndexError):
        return ""


def job_alive(meta):
    """True only if the process we started is still running. A recycled process number (after a reboot, or a
    long time) never counts, and neither does a record from an older version that can't be verified."""
    pid = int(meta.get("pid") or 0)
    if pid <= 1 or pid == os.getpid():
        return False
    if not meta.get("pstart") or not meta.get("boot") or meta["boot"] != boot_id():
        return False
    return proc_start(pid) == meta["pstart"]


def start_job(cmd, as_root, button=""):
    c = cfg()
    cmd = (cmd or "").strip()
    if not cmd or len(cmd) > 4000 or "\x00" in cmd:
        raise ValueError("Type a command first")
    os.makedirs(JOBS_DIR, exist_ok=True)
    jid = secrets.token_hex(4)
    mp, op, rp = job_paths(jid)
    is_alp = os.path.exists("/etc/alpine-release")
    uid, gid = (0, 0) if is_alp else term_ids()
    for p in (op, rp):
        open(p, "wb").close()
        os.chmod(p, 0o666 if (not as_root and not is_alp) else 0o644)
        if not as_root and uid > 0:
            os.chown(p, uid, gid)
    env = term_env()
    wrapper = '"$1" -c "$2" > "$3" 2>&1 < /dev/null; echo $? > "$4"'
    sh_bin = "/bin/sh" if is_alp else "/system/bin/sh"
    bash_bin = ("/bin/bash" if os.path.exists("/bin/bash") else "/usr/bin/bash") if is_alp else os.path.join(c["prefix"], "bin", "bash")
    argv = [sh_bin, "-c", wrapper, "term", bash_bin, cmd, op, rp]
    kw = {}
    if not as_root and not is_alp and uid > 0:
        kw = {"user": uid, "group": gid, "extra_groups": uid_groups(uid)}
    try:
        p = subprocess.Popen(argv, env=env, cwd=env["HOME"] if os.path.isdir(env["HOME"]) else "/", stdin=subprocess.DEVNULL,
                             stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True, **kw)
    except (OSError, ValueError) as e:
        raise ValueError("Couldn't start it%s: %s" % ("" if as_root else " (try switching on Run as Root)", e))
    threading.Thread(target=p.wait, daemon=True).start()          # collect the exit status
    meta = {"id": jid, "cmd": cmd, "root": bool(as_root), "started": time.time(), "pid": p.pid, "button": button,
            "boot": boot_id(), "pstart": proc_start(p.pid)}
    write_atomic(mp, json.dumps(meta), 0o644)
    audit("terminal (%s): %s" % ("root" if as_root else "user", cmd[:300]), "terminal", "warn" if as_root else "info")
    return jid


def job_info(jid, frm=0):
    if not re.fullmatch(r"[0-9a-f]{8}", jid or ""):
        raise ValueError("No such command")
    mp, op, rp = job_paths(jid)
    meta = load_json(mp, None)
    if not meta:
        raise ValueError("No such command (it was cleaned up)")
    try:
        with open(op, "rb") as f:
            f.seek(max(0, int(frm)))
            data = f.read(262144)
        pos = max(0, int(frm)) + len(data)
    except OSError:
        data, pos = b"", 0
    rc_txt = ""
    try:
        rc_txt = open(rp).read().strip()
    except OSError:
        pass
    done, rc = False, None
    if rc_txt:
        done = True
        try:
            rc = int(rc_txt)
        except ValueError:
            rc = -1
    elif not job_alive(meta):
        done, rc = True, -9
    return {"id": jid, "cmd": meta["cmd"], "root": meta["root"], "started": meta["started"], "out": data.decode("utf-8", "replace"),
            "pos": pos, "done": done, "rc": rc}


def list_jobs(n=15):
    out = []
    try:
        names = [f[:-5] for f in os.listdir(JOBS_DIR) if f.endswith(".json")]
    except OSError:
        return out
    metas = [m for m in (load_json(job_paths(j)[0], None) for j in names) if m]
    for m in sorted(metas, key=lambda m: -m["started"])[:n]:
        i = job_info(m["id"], 10 ** 12)          # (a huge offset: we only want the status, not the output)
        out.append({"id": m["id"], "cmd": m["cmd"], "root": m["root"], "started": m["started"], "done": i["done"], "rc": i["rc"]})
    return out


def kill_job(jid):
    meta = load_json(job_paths(jid)[0], None)
    if not meta or not job_alive(meta):          # never signal a process we can't prove is our own command
        return False
    pid = int(meta["pid"])
    try:
        if os.getpgid(pid) == pid and pid != os.getpgrp():
            os.killpg(pid, signal.SIGTERM)       # the command was started in its own process group
        else:
            os.kill(pid, signal.SIGTERM)
    except OSError:
        return False
    audit("terminal: stopped a running command (%s)" % meta["cmd"][:80], "terminal", "warn")
    return True


def jobs_janitor():
    now = time.time()
    try:
        names = [f[:-5] for f in os.listdir(JOBS_DIR) if f.endswith(".json")]
    except OSError:
        return
    metas = sorted((m for m in (load_json(job_paths(j)[0], None) for j in names) if m), key=lambda m: -m["started"])
    for i, m in enumerate(metas):
        age = now - m["started"]
        alive = job_alive(m)
        if alive and age > 1800:
            kill_job(m["id"])
        elif not alive and (age > 86400 or i >= 30):
            for p in job_paths(m["id"]):
                try:
                    os.remove(p)
                except OSError:
                    pass
        elif not alive:
            op = job_paths(m["id"])[1]
            try:
                if os.path.getsize(op) > 8 * 1024 * 1024:
                    with open(op, "rb") as f:
                        f.seek(-2 * 1024 * 1024, os.SEEK_END)
                        f.readline()
                        tail = f.read()
                    with open(op, "wb") as f:
                        f.write(b"... [earlier output trimmed]\n" + tail)
            except OSError:
                pass


def term_run(key, cmd, as_root, confirm=False, button=""):
    term_check(key)
    if button:
        b = next((x for x in BUTTONS if x["id"] == button), None)
        if not b:
            raise ValueError("Unknown button")
        cmd, as_root = b["cmd"].replace("__TUID__", str(term_ids()[0])), bool(b.get("root"))
        if b.get("confirm") and not confirm:
            raise NeedConfirm(b["confirm"])
    elif not confirm:
        for rx, why in DANGER:
            if rx.search(cmd or ""):
                raise NeedConfirm("This command %s." % why)
    term_touch(key)
    return start_job(cmd, as_root, button)


def wake_state():
    """True / False if the kernel or app wake lock is held, None if it can't be told."""
    try:
        with open("/sys/power/wake_lock") as f:
            held = set(f.read().split())
            if "a30s_smb" in held or "rootsmb_server" in held:
                return True
    except OSError:
        pass
    active_lines = _active_power_wakelocks()
    if active_lines is None:
        return None
    is_alp = os.path.exists("/etc/alpine-release")
    try:
        uid = -1 if is_alp else term_ids()[0]
    except OSError:
        uid = -1
    for line in active_lines:
        l = line.lower()
        if "rootsmb" in l or "a30s_smb" in l or "termux" in l or (uid > 0 and re.search(r"uid=%d[ )]" % uid, l)):
            return True
    return False


def api_term_info(key):
    return {"enabled": term_enabled(), "unlocked": term_enabled() and term_left(key) > 0, "seconds_left": term_left(key) if term_enabled() else 0,
            "wake": wake_state() if term_enabled() and term_left(key) > 0 else None,
            "buttons": [{k: v for k, v in b.items() if k != "cmd"} for b in BUTTONS]}


# ---------------------------------------------------------------- remote screen (scrcpy-style, zero idle drain)

def screen_ffmpeg():
    try:
        p = mv_tool(cfg().get("prefix", ""), "ffmpeg")
        if p and os.path.exists(p):
            return p
    except Exception:
        pass
    return shutil.which("ffmpeg") or ""


def _find_apk_in_data_app(pkg):
    """Zero-subprocess lookup supporting Android 7-10 (/data/app/pkg-*/) and Android 11-15+ (/data/app/~~*/pkg-*/)."""
    best_p, best_mt = "", -1.0
    try:
        with os.scandir("/data/app") as it:
            for e1 in it:
                if not e1.is_dir():
                    continue
                if e1.name == pkg or e1.name.startswith(pkg + "-"):
                    cand = os.path.join(e1.path, "base.apk")
                    try:
                        mt = os.stat(cand).st_mtime
                        if mt > best_mt:
                            best_p, best_mt = cand, mt
                    except OSError:
                        pass
                elif e1.name.startswith("~~"):
                    try:
                        with os.scandir(e1.path) as sub:
                            for e2 in sub:
                                if e2.is_dir() and (e2.name == pkg or e2.name.startswith(pkg + "-")):
                                    cand = os.path.join(e2.path, "base.apk")
                                    try:
                                        mt = os.stat(cand).st_mtime
                                        if mt > best_mt:
                                            best_p, best_mt = cand, mt
                                    except OSError:
                                        pass
                    except OSError:
                        pass
    except OSError:
        pass
    return best_p, best_mt


def _refresh_staged_apk(src_apk, staged_apk):
    """Copy base.apk to staged_apk atomically when missing or different in size/mtime."""
    try:
        st_src = os.stat(src_apk)
        if st_src.st_size <= 0:
            return staged_apk if (os.path.isfile(staged_apk) and os.path.getsize(staged_apk) > 0) else ""
        need_copy = True
        if os.path.isfile(staged_apk):
            try:
                st_dst = os.stat(staged_apk)
                if st_dst.st_size == st_src.st_size and abs(st_dst.st_mtime - st_src.st_mtime) < 1.0:
                    need_copy = False
            except OSError:
                pass
        if need_copy:
            os.makedirs(os.path.dirname(staged_apk), exist_ok=True)
            tmp_p = staged_apk + ".tmp"
            shutil.copyfile(src_apk, tmp_p)
            os.chmod(tmp_p, 0o444)
            os.utime(tmp_p, (st_src.st_atime, st_src.st_mtime))
            os.replace(tmp_p, staged_apk)
            SCREEN_STATE["agent_unsupported"] = False
            SCREEN_STATE["agent_unsupported_until"] = 0.0
            SCREEN_STATE["mse_failed_until"] = 0.0
            INPUT_AGENT["dead_until"] = 0.0
        elif (st_dst.st_mode & 0o222) != 0:
            os.chmod(staged_apk, 0o444)
        return staged_apk
    except OSError:
        return src_apk


def screen_apk(force=False):
    now = time.time()
    cached = SCREEN_STATE.get("apk") or ""
    if not force and cached and (now - SCREEN_STATE.get("apk_at", 0.0)) < 60.0 and os.path.exists(cached):
        return cached
    apk, mt, sz = "", 0.0, 0
    staged_apk = os.path.join(DIR, "ScreenAgent.apk")
    if not force and not os.path.isfile(staged_apk) and (now - SCREEN_STATE.get("apk_fail_at", 0.0)) < 15.0:
        return ""
    pkg = "com.aistudio.rootsmb.kqvxtr"
    live_apk = ""
    if os.path.exists("/system/bin/app_process"):
        live_apk, _ = _find_apk_in_data_app(pkg)
        if not live_apk and (force or not os.path.isfile(staged_apk)):
            ok, out = run(_host_cmd(["/system/bin/pm", "path", pkg]), env=sys_env(), timeout=6.0)
            if ok:
                for ln in out.splitlines():
                    p = ln[8:].strip() if ln.startswith("package:") else ""
                    if p.endswith(".apk") and os.path.exists(p):
                        live_apk = p
                        break
    if live_apk and os.path.isfile(live_apk) and os.path.getsize(live_apk) > 0:
        apk = _refresh_staged_apk(live_apk, staged_apk)
    elif os.path.isfile(staged_apk) and os.path.getsize(staged_apk) > 0:
        try:
            if (os.stat(staged_apk).st_mode & 0o222) != 0:
                os.chmod(staged_apk, 0o444)
        except OSError:
            pass
        apk = staged_apk
    if apk:
        try:
            st_f = os.stat(apk)
            mt, sz = st_f.st_mtime, st_f.st_size
        except OSError:
            pass
        if mt != SCREEN_STATE.get("apk_mtime", 0.0) or sz != SCREEN_STATE.get("apk_size", 0):
            SCREEN_STATE.update({"agent_unsupported": False, "agent_unsupported_until": 0.0, "mse_failed_until": 0.0, "apk_mtime": mt, "apk_size": sz})
            INPUT_AGENT["dead_until"] = 0.0
    SCREEN_STATE["apk"] = apk
    SCREEN_STATE["apk_at"] = now if apk else 0.0
    SCREEN_STATE["apk_fail_at"] = 0.0 if apk else now
    return apk


_AGENT_ENV_KEYS = (
    "BOOTCLASSPATH", "DEX2OATBOOTCLASSPATH", "SYSTEMSERVERCLASSPATH",
    "ANDROID_ART_ROOT", "ANDROID_RUNTIME_ROOT", "ANDROID_I18N_ROOT",
    "ANDROID_TZDATA_ROOT", "ANDROID_ROOT", "ANDROID_DATA", "EXTERNAL_STORAGE",
)
_INIT_ENV_CACHE = None


def _adb_tcp_listening(port=5555):
    hex_port = "%04X" % int(port)
    for path in ("/proc/net/tcp", "/proc/net/tcp6"):
        try:
            with open(path, "r", encoding="utf-8", errors="ignore") as f:
                next(f, None)
                for ln in f:
                    cols = ln.split()
                    if len(cols) >= 4 and cols[3] == "0A":
                        if cols[1].upper().endswith(":" + hex_port):
                            return True
        except OSError:
            pass
    return False


def _set_adb_tcp(enable=True, port=5555):
    target_val = str(int(port)) if enable else "-1"
    run(_host_cmd(["/system/bin/setprop", "service.adb.tcp.port", target_val]), env=sys_env(), timeout=2.0)
    ok_r, _ = run(_host_cmd(["/system/bin/setprop", "ctl.restart", "adbd"]), env=sys_env(), timeout=3.0)
    if not ok_r:
        run(_host_cmd(["/system/bin/stop", "adbd"]), env=sys_env(), timeout=2.0)
        run(_host_cmd(["/system/bin/start", "adbd"]), env=sys_env(), timeout=2.0)
    deadline = time.time() + 1.8
    listening = _adb_tcp_listening(port)
    while time.time() < deadline and listening != bool(enable):
        time.sleep(0.18)
        listening = _adb_tcp_listening(port)
    audit("ADB over TCP :%d %s" % (int(port), "enabled" if listening else "disabled"), "terminal")
    return {"ok": True, "adb5555": listening, "port": int(port)}


def agent_bin():
    forced = SCREEN_STATE.get("force_bin") or ""
    if forced and os.path.exists(forced):
        return forced
    for p in ("/system/bin/app_process64", "/system/bin/app_process32", "/system/bin/app_process"):
        if os.path.exists(p):
            return p
    return "/system/bin/app_process"


def _pid1_env():
    global _INIT_ENV_CACHE
    if _INIT_ENV_CACHE is not None and _INIT_ENV_CACHE.get("BOOTCLASSPATH"):
        return dict(_INIT_ENV_CACHE)
    out = {}

    def ingest_environ_file(path):
        try:
            raw = open(path, "rb").read()
            for item in raw.split(b"\x00"):
                if b"=" in item:
                    k, v = item.split(b"=", 1)
                    ks = k.decode("utf-8", "ignore")
                    if ks in _AGENT_ENV_KEYS and not out.get(ks):
                        vs = v.decode("utf-8", "ignore")
                        if vs:
                            out[ks] = vs
        except OSError:
            pass

    ingest_environ_file("/proc/1/environ")

    # Android 10/11+ defines BOOTCLASSPATH and ART roots inside init.environ.rc rather than PID 1 environ.
    for rc in ("/init.environ.rc", "/system/etc/init/hw/init.environ.rc", "/vendor/etc/init/hw/init.environ.rc"):
        if os.path.isfile(rc):
            try:
                with open(rc, "r", encoding="utf-8", errors="ignore") as f:
                    for raw_ln in f:
                        ln = raw_ln.strip()
                        if not ln.startswith("export "):
                            continue
                        parts = ln.split(None, 2)
                        if len(parts) == 3 and parts[1] in _AGENT_ENV_KEYS and not out.get(parts[1]):
                            val = parts[2].strip().strip('"').strip("'")
                            if val:
                                out[parts[1]] = val
            except OSError:
                pass

    # Fallback: read live zygote64/zygote/system_server environ if BOOTCLASSPATH is still missing.
    if not out.get("BOOTCLASSPATH"):
        try:
            for pid in os.listdir("/proc"):
                if not pid.isdigit():
                    continue
                try:
                    comm = open("/proc/%s/comm" % pid, "r", errors="ignore").read().strip()
                except OSError:
                    continue
                if comm in ("zygote64", "zygote", "main", "system_server"):
                    ingest_environ_file("/proc/%s/environ" % pid)
                    if out.get("BOOTCLASSPATH"):
                        break
        except OSError:
            pass

    _INIT_ENV_CACHE = dict(out)
    return out


def agent_env(apk):
    e = sys_env()
    for k, v in _pid1_env().items():
        if not e.get(k):
            e[k] = v
    e["CLASSPATH"] = apk
    path = e.get("PATH") or ""
    if "/system/bin" not in path:
        e["PATH"] = "/system/bin:/system/xbin" + (":" + path if path else "")
    e.setdefault("ANDROID_ROOT", "/system")
    e.setdefault("ANDROID_DATA", "/data")
    for k, d in (
        ("ANDROID_ART_ROOT", "/apex/com.android.art"),
        ("ANDROID_RUNTIME_ROOT", "/apex/com.android.runtime"),
        ("ANDROID_I18N_ROOT", "/apex/com.android.i18n"),
        ("ANDROID_TZDATA_ROOT", "/apex/com.android.tzdata"),
    ):
        if not e.get(k) and os.path.isdir(d):
            e[k] = d
    if os.path.isdir("/data/local/tmp") and os.access("/data/local/tmp", os.W_OK):
        e["TMPDIR"] = "/data/local/tmp"
    elif _host_exec_prefix() and e.get("TMPDIR") == "/tmp":
        e["TMPDIR"] = "/data/local/tmp"
    return e


def screen_awake(force=False):
    now = time.time()
    # Avoid synchronous dumpsys power stalls in frame hot loops (use 15s cache while actively streaming).
    cache_ttl = 15.0 if SCREEN_STATE.get("procs") else 5.0
    if not force and SCREEN_STATE["awake_at"] > 0.0 and (now - SCREEN_STATE["awake_at"]) < cache_ttl:
        return SCREEN_STATE["awake"]

    sysfs_saw_on = False
    try:
        dirs = []
        if os.path.isdir("/sys/class/backlight"):
            for d in os.listdir("/sys/class/backlight"):
                dirs.append(os.path.join("/sys/class/backlight", d))
        if os.path.isdir("/sys/class/leds/lcd-backlight"):
            dirs.append("/sys/class/leds/lcd-backlight")
        for base in dirs:
            blp = os.path.join(base, "bl_power")
            node_off = False
            if os.path.isfile(blp):
                with open(blp) as f:
                    pv = f.read().strip()
                if pv.isdigit() and int(pv) >= 1:
                    node_off = True
            if not node_off:
                for bnode in ("actual_brightness", "brightness"):
                    bp = os.path.join(base, bnode)
                    if os.path.isfile(bp):
                        with open(bp) as f:
                            val = f.read().strip()
                        if val.isdigit() and int(val) > 0:
                            sysfs_saw_on = True
                            break
            if sysfs_saw_on:
                break
    except OSError:
        pass
    if sysfs_saw_on:
        SCREEN_STATE["awake"] = True
        SCREEN_STATE["awake_at"] = now
        return True

    awake = None
    ok, out = run(_host_cmd(["/system/bin/dumpsys", "power"]), env=sys_env(), timeout=2.0)
    if ok and out:
        low = out.lower()
        # Check explicit global wakefulness state first so auxiliary displays/AOD never cause false sleep.
        m_wake = re.search(r"\b(?:m)?wakefulness=(awake|asleep|dozing)\b", low)
        if m_wake:
            awake = (m_wake.group(1) == "awake")
        if awake is None:
            ok_d, out_d = run(_host_cmd(["/system/bin/dumpsys", "display"]), env=sys_env(), timeout=2.0)
            if ok_d and out_d:
                low_d = out_d.lower()
                m_ds = re.search(r"(?:display\s+state|mscreenstate)\s*=\s*(on|off|doze|doze_suspend)", low_d)
                if m_ds:
                    awake = (m_ds.group(1) == "on")
        if awake is None:
            if ("mwakefulness=asleep" in low or "mwakefulness=dozing" in low
                    or "wakefulness=asleep" in low or "wakefulness=dozing" in low
                    or "display power: state=off" in low or "display power: state=doze" in low):
                awake = False
            elif ("mwakefulness=awake" in low or "wakefulness=awake" in low
                  or "display power: state=on" in low or "mscreenon=true" in low
                  or "interactive=true" in low or "screenstate=on" in low):
                awake = True
    if awake is None:
        # Never infer sleep from missing dumpsys or auxiliary backlight sysfs nodes; preserve last known state.
        awake = SCREEN_STATE["awake"]
    SCREEN_STATE["awake"] = awake
    SCREEN_STATE["awake_at"] = now
    return awake


def screen_dims(force=False):
    now = time.time()
    if not force and SCREEN_STATE["geo_at"] > 0 and (now - SCREEN_STATE["geo_at"]) < 15.0 and SCREEN_STATE["w"] > 0:
        return SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["rot"]
    w, h, rot = SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["rot"]
    got = False
    ok_d, out_d = run(_host_cmd(["/system/bin/dumpsys", "display"]), env=sys_env(), timeout=2.5)
    if ok_d:
        m = (re.search(r"mOverrideDisplayInfo=DisplayInfo\{[^\n]*?\bdisplayId\s+0\b[^\n]*?\breal\s+(\d+)\s*x\s*(\d+)\b[^\n]*?\brotation\s+(\d)", out_d)
             or re.search(r"mBaseDisplayInfo=DisplayInfo\{[^\n]*?\bdisplayId\s+0\b[^\n]*?\breal\s+(\d+)\s*x\s*(\d+)\b[^\n]*?\brotation\s+(\d)", out_d)
             or re.search(r"mOverrideDisplayInfo=DisplayInfo\{[^\n]*?\breal\s+(\d+)\s*x\s*(\d+)\b[^\n]*?\brotation\s+(\d)", out_d)
             or re.search(r"mBaseDisplayInfo=DisplayInfo\{[^\n]*?\breal\s+(\d+)\s*x\s*(\d+)\b[^\n]*?\brotation\s+(\d)", out_d)
             or re.search(r"DisplayInfo\{[^\n]*?\breal\s+(\d+)\s*x\s*(\d+)\b[^\n]*?\brotation\s+(\d)", out_d))
        if m:
            dw, dh, drot = int(m.group(1)), int(m.group(2)), int(m.group(3))
            if dw >= 240 and dh >= 240:
                w, h, rot, got = dw, dh, drot, True
    if not got:
        ok, out = run(_host_cmd(["/system/bin/wm", "size"]), env=sys_env(), timeout=2.5)
        if ok:
            m = re.search(r"Override size:\s*(\d+)x(\d+)", out) or re.search(r"Physical size:\s*(\d+)x(\d+)", out)
            if m:
                w, h = int(m.group(1)), int(m.group(2))
        ok2, out2 = run(_host_cmd(["/system/bin/dumpsys", "input"]), env=sys_env(), timeout=2.5)
        if ok2:
            m2 = re.search(r"SurfaceOrientation:\s*(\d)", out2)
            if m2:
                rot = int(m2.group(1))
                if rot in (1, 3) and w < h:
                    w, h = h, w
                elif rot in (0, 2) and w > h:
                    w, h = h, w
    SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["rot"] = max(240, w), max(240, h), rot
    SCREEN_STATE["geo_at"] = now
    return SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["rot"]


def _fast_dims():
    if SCREEN_STATE["geo_at"] > 0 and SCREEN_STATE["w"] > 0:
        age = time.time() - SCREEN_STATE["geo_at"]
        if age < (6.0 if SCREEN_STATE.get("procs") else 15.0):
            return SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["rot"]
    return screen_dims(force=False)


def _kill_proc_tree(proc, graceful=False):
    if not proc:
        return
    try:
        if proc.stdin:
            try:
                proc.stdin.close()
            except OSError:
                pass
            try:
                proc.wait(timeout=0.45 if graceful else 0.12)
            except subprocess.TimeoutExpired:
                pass
        if proc.poll() is None:
            try:
                os.killpg(proc.pid, signal.SIGTERM)
            except OSError:
                proc.terminate()
            try:
                proc.wait(timeout=0.45 if graceful else 0.22)
            except subprocess.TimeoutExpired:
                try:
                    os.killpg(proc.pid, signal.SIGKILL)
                except OSError:
                    proc.kill()
                try:
                    proc.wait(timeout=0.35)
                except subprocess.TimeoutExpired:
                    pass
    except Exception:
        pass


def _stop_input_agent():
    with INPUT_LOCK:
        proc = INPUT_AGENT.get("proc")
        INPUT_AGENT["proc"] = None
        INPUT_AGENT["ready"] = False
    if proc is not None:
        _kill_proc_tree(proc)


def stop_screen_stream(bump_gen=True, target_cg=None, stop_input=False):
    with SCREEN_LOCK:
        if target_cg is not None:
            try:
                if int(target_cg) != SCREEN_STATE.get("cg", 0):
                    return
            except (TypeError, ValueError):
                return
        if bump_gen:
            SCREEN_STATE["gen"] += 1
        ww = SCREEN_STATE.get("wake_w")
        procs = list(SCREEN_STATE.get("procs") or [])
    if ww is not None:
        try:
            os.write(ww, b"x")
        except OSError:
            pass
    was_scr_off = bool(SCREEN_STATE.get("screen_off_status") == "ok")
    for p in procs:
        _kill_proc_tree(p, graceful=was_scr_off)
    if stop_input:
        _stop_input_agent()


def _frame_sig(buf):
    n = len(buf)
    if n <= 65536:
        return zlib.adler32(buf)
    step = max(4096, n // 16)
    acc = n
    mv = memoryview(buf)
    for i in range(0, n, step):
        acc = zlib.adler32(mv[i:i + 512], acc)
    return acc


def _capture_single_frame(ff, q_name):
    preset = SCREEN_PRESETS.get(q_name, SCREEN_PRESETS["balanced"])
    if ff:
        try:
            r = subprocess.run(_host_cmd(["/system/bin/screencap"]), capture_output=True, env=sys_env(), timeout=3)
            raw = r.stdout
            if len(raw) >= 16:
                fw, fh, _fmt = struct.unpack("<III", raw[:12])
                if 100 <= fw <= 4096 and 100 <= fh <= 4096:
                    SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["geo_at"] = fw, fh, time.time()
                    pixels = raw[12:12 + fw * fh * 4]
                    if len(pixels) == fw * fh * 4:
                        vf = "scale='min(%d,iw)':-2:flags=fast_bilinear" % preset["scale"]
                        ff_r = subprocess.run(
                            [ff, "-hide_banner", "-loglevel", "error", "-nostdin",
                             "-f", "rawvideo", "-pix_fmt", "rgba", "-s", "%dx%d" % (fw, fh),
                             "-i", "pipe:0", "-vf", vf, "-vframes", "1",
                             "-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", str(preset["qv"]), "pipe:1"],
                            input=pixels, capture_output=True, env=mv_env(cfg().get("prefix", "")), timeout=3,
                        )
                        if ff_r.returncode == 0 and ff_r.stdout:
                            return "image/jpeg", ff_r.stdout
        except (OSError, subprocess.SubprocessError):
            pass
    r2 = subprocess.run(_host_cmd(["/system/bin/screencap", "-p"]), capture_output=True, env=sys_env(), timeout=4)
    png = r2.stdout
    if len(png) > 24 and png[:8] == b"\x89PNG\r\n\x1a\n":
        try:
            fw, fh = struct.unpack(">II", png[16:24])
            if 100 <= fw <= 4096 and 100 <= fh <= 4096:
                SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["geo_at"] = fw, fh, time.time()
        except struct.error:
            pass
        return "image/png", png
    raise RuntimeError("Could not capture screen frame")


def _screen_device_props():
    cached = SCREEN_STATE.get("dev")
    if cached:
        return cached
    model, release, sdk = "Android", "", 29
    ok, out = run(
        _host_cmd(["/system/bin/sh", "-c", "getprop ro.product.model; getprop ro.build.version.release; getprop ro.build.version.sdk"]),
        env=sys_env(), timeout=1.8,
    )
    if ok and out:
        lines = out.splitlines()
        if len(lines) >= 1 and lines[0].strip():
            model = lines[0].strip()
        if len(lines) >= 2 and lines[1].strip():
            release = lines[1].strip()
        if len(lines) >= 3 and lines[2].strip().isdigit():
            sdk = int(lines[2].strip())
    info = {"model": model, "release": release, "sdk": sdk, "camera_supported": sdk >= 31}
    SCREEN_STATE["dev"] = info
    return info


def _normalize_screen_cfg(raw, base=None):
    d = dict(SCREEN_CFG_DEFAULTS)
    if isinstance(base, dict):
        d.update({k: base[k] for k in SCREEN_CFG_DEFAULTS if k in base})
    if isinstance(raw, dict):
        if "source" in raw and raw.get("source") is not None:
            src = str(raw.get("source")).lower()
            if src in ("screen", "camera", "virtual"):
                d["source"] = src
        if "size" in raw and raw.get("size") is not None:
            sz = str(raw.get("size")).lower()
            if sz in ("1080", "720", "480", "360", "auto"):
                d["size"] = sz
        if "fps" in raw and raw.get("fps") is not None:
            try:
                fps = int(raw.get("fps"))
                d["fps"] = 60 if fps >= 50 else (15 if fps <= 20 else 30)
            except (TypeError, ValueError):
                pass
        if "bitrate" in raw and raw.get("bitrate") is not None:
            try:
                bps = int(raw.get("bitrate"))
                d["bitrate"] = 12000000 if bps >= 10000000 else (8000000 if bps >= 6000000 else (2000000 if bps <= 2800000 else 4000000))
            except (TypeError, ValueError):
                pass
        if "codec" in raw and raw.get("codec") is not None:
            codec = str(raw.get("codec")).lower()
            if codec in ("auto", "h264", "gpu", "mjpeg"):
                d["codec"] = codec
        if "screen_off" in raw and raw.get("screen_off") is not None:
            d["screen_off"] = bool(raw.get("screen_off"))
        if "show_touches" in raw and raw.get("show_touches") is not None:
            d["show_touches"] = bool(raw.get("show_touches"))
        if "stay_awake" in raw and raw.get("stay_awake") is not None:
            d["stay_awake"] = bool(raw.get("stay_awake"))
    return d


def load_screen_cfg():
    return _normalize_screen_cfg(load_json(SCREEN_CFG_FILE, SCREEN_CFG_DEFAULTS))


def save_screen_cfg(raw, apply_sys=True, force_sys=False):
    prev = load_screen_cfg()
    cfg_obj = _normalize_screen_cfg(raw, base=prev)
    write_atomic(SCREEN_CFG_FILE, json.dumps(cfg_obj, indent=1), 0o644)
    warnings = []
    if apply_sys:
        if force_sys or cfg_obj["show_touches"] != prev["show_touches"]:
            st_val = "1" if cfg_obj["show_touches"] else "0"
            ok_st, out_st = run(_host_cmd(["/system/bin/settings", "put", "system", "show_touches", st_val]), env=sys_env(), timeout=2.5)
            if not ok_st:
                warnings.append("Show Touches setting failed: %s" % (out_st.strip()[:80] or "permission denied"))
        if force_sys or cfg_obj["stay_awake"] != prev["stay_awake"]:
            stay_val = "true" if cfg_obj["stay_awake"] else "false"
            stay_plug = "7" if cfg_obj["stay_awake"] else "0"
            ok_p, out_p = run(_host_cmd(["/system/bin/settings", "put", "global", "stay_on_while_plugged_in", stay_plug]), env=sys_env(), timeout=2.5)
            ok_s, out_s = run(_host_cmd(["/system/bin/svc", "power", "stayon", stay_val]), env=sys_env(), timeout=2.5)
            if not (ok_p or ok_s):
                warnings.append("Stay Awake setting failed: %s" % ((out_p or out_s).strip()[:80] or "permission denied"))
    if cfg_obj["source"] != "virtual":
        SCREEN_STATE["virtual_display_id"] = 0
        if INPUT_AGENT.get("ready"):
            _send_via_input_agent("V 0\n", allow_spawn=False)
    if not cfg_obj["screen_off"]:
        SCREEN_STATE["screen_off_status"] = ""
    return cfg_obj, warnings


def _screen_captures_dir():
    base = STORAGE + "/emulated/0"
    if not os.path.isdir(base):
        base = DIR
    d = os.path.join(base, "Pictures", "RootSMB")
    try:
        os.makedirs(d, exist_ok=True)
    except OSError:
        d = os.path.join(DIR, "captures")
        os.makedirs(d, exist_ok=True)
    return d


def api_screen_recordings():
    dirs = [_screen_captures_dir()]
    mov_dir = os.path.join(STORAGE + "/emulated/0", "Movies", "RootSMB")
    if os.path.isdir(mov_dir) and mov_dir not in dirs:
        dirs.append(mov_dir)
    items = []
    for folder in dirs:
        try:
            for name in os.listdir(folder):
                low = name.lower()
                if not low.endswith((".png", ".jpg", ".jpeg", ".mp4", ".webm")):
                    continue
                fp = os.path.join(folder, name)
                try:
                    st = os.stat(fp)
                except OSError:
                    continue
                if st.st_size <= 0:
                    continue
                items.append({
                    "name": name,
                    "path": fp,
                    "size": st.st_size,
                    "mtime": st.st_mtime,
                    "kind": "video" if low.endswith((".mp4", ".webm")) else "image",
                })
        except OSError:
            pass
    items.sort(key=lambda x: -x["mtime"])
    return {"items": items[:40], "dir": dirs[0]}


def api_screen_snapshot(key):
    term_check(key)
    term_touch(key)
    ff = screen_ffmpeg()
    c_obj = load_screen_cfg()
    q_name = "sharp" if c_obj["size"] == "1080" else ("fast" if c_obj["size"] == "480" else "balanced")
    ctype, data = _capture_single_frame(ff, q_name)
    ext = "png" if ctype == "image/png" else "jpg"
    fname = "RootSMB_%s.%s" % (time.strftime("%Y%m%d_%H%M%S"), ext)
    out_dir = _screen_captures_dir()
    out_path = os.path.join(out_dir, fname)
    with open(out_path, "wb") as f:
        f.write(data)
    audit("saved screen snapshot: %s" % fname, "terminal")
    return {"ok": True, "name": fname, "path": out_path, "size": len(data)}


def api_screen_info(key, fast=False):
    enabled = term_enabled()
    unlocked = enabled and term_left(key) > 0
    if unlocked:
        _prewarm_input_agent()
    active_procs = bool(SCREEN_STATE.get("procs"))
    if fast or active_procs:
        awake = screen_awake(force=False) if unlocked else True
        w, h, rot = SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["rot"]
        if SCREEN_STATE["geo_at"] == 0.0 and unlocked:
            w, h, rot = screen_dims(force=True)
    else:
        awake = screen_awake(force=False) if unlocked else True
        w, h, rot = screen_dims(force=(SCREEN_STATE["geo_at"] == 0.0)) if unlocked else (SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["rot"])
    apk = screen_apk()
    gpu_ok = bool(apk) and time.time() >= SCREEN_STATE.get("agent_unsupported_until", 0.0)
    ff = screen_ffmpeg()
    has_sr = os.path.exists("/system/bin/screenrecord")
    dev = _screen_device_props()
    scfg = load_screen_cfg()
    eng = SCREEN_STATE.get("engine") or ("h264-hw" if (gpu_ok and scfg["codec"] in ("auto", "h264")) else ("gpu" if gpu_ok else ("h264" if (ff and has_sr) else ("raw" if ff else "png"))))
    return {
        "enabled": enabled,
        "unlocked": unlocked,
        "seconds_left": term_left(key) if enabled else 0,
        "awake": awake,
        "w": w,
        "h": h,
        "rot": rot,
        "gpu": gpu_ok,
        "ffmpeg": bool(ff),
        "live_drag": _can_live_drag(),
        "engine": eng,
        "bridge": SCREEN_STATE.get("bridge") or "",
        "pref_bridge": SCREEN_STATE.get("pref_bridge") or "",
        "enc": SCREEN_STATE.get("enc") or "",
        "note": SCREEN_STATE.get("note") or "",
        "tx_fps": round(float(SCREEN_STATE.get("tx_fps") or 0.0), 1),
        "tx_kbps": round(float(SCREEN_STATE.get("tx_kbps") or 0.0), 1),
        "tx_drops": int(SCREEN_STATE.get("tx_drops") or 0),
        "neg_size": SCREEN_STATE.get("neg_size") or "",
        "neg_fps": int(SCREEN_STATE.get("neg_fps") or 0),
        "neg_bps": int(SCREEN_STATE.get("neg_bps") or 0),
        "screen_off_status": SCREEN_STATE.get("screen_off_status") or "",
        "virtual_display_id": int(SCREEN_STATE.get("virtual_display_id") or 0),
        "adb5555": _adb_tcp_listening(5555),
        "presets": list(SCREEN_PRESETS.keys()),
        "device": dev,
        "config": scfg,
    }


def api_screen_diag(key, force=False):
    term_check(key)
    now = time.time()
    cached = SCREEN_STATE.get("diag_cache")
    if not force and cached and (now - float(SCREEN_STATE.get("diag_at") or 0.0)) < 20.0:
        out = dict(cached)
        out["adb5555"] = _adb_tcp_listening(5555)
        out["tx_fps"] = round(float(SCREEN_STATE.get("tx_fps") or 0.0), 1)
        out["tx_kbps"] = round(float(SCREEN_STATE.get("tx_kbps") or 0.0), 1)
        out["tx_drops"] = int(SCREEN_STATE.get("tx_drops") or 0)
        return out

    if force:
        SCREEN_STATE["agent_unsupported"] = False
        SCREEN_STATE["agent_unsupported_until"] = 0.0
        SCREEN_STATE["pref_bridge"] = ""
    apk = screen_apk(force=force)
    ff = screen_ffmpeg()
    agent_info = None
    probe_err = ""
    if apk:
        for bpath in (agent_bin(), "/system/bin/app_process32"):
            if not os.path.exists(bpath):
                continue
            ok, out = run(_host_cmd([bpath, "/", "com.example.remote.ScreenAgent", "--info"]), env=agent_env(apk), timeout=5.0)
            if ok and out.strip():
                first_ln = out.strip().splitlines()[0].strip()
                try:
                    agent_info = json.loads(first_ln)
                    if bpath == "/system/bin/app_process32" and not SCREEN_STATE.get("force_bin"):
                        SCREEN_STATE["force_bin"] = bpath
                    break
                except ValueError as ve:
                    probe_err = "invalid --info JSON: %s" % ve
            else:
                probe_err = (out or "").strip()[:200]
                if any(tok in probe_err for tok in ("Exec format error", "dlopen failed", "CANNOT LINK EXECUTABLE", "library")):
                    continue
                break
    res = {
        "ok": bool(agent_info),
        "apk": apk,
        "agent_bin": agent_bin(),
        "host_exec": (" ".join(_host_exec_prefix()) if _host_exec_prefix() else ("chroot" if os.path.exists("/etc/alpine-release") else "direct")),
        "ffmpeg": bool(ff),
        "screenrecord": os.path.exists("/system/bin/screenrecord"),
        "adb5555": _adb_tcp_listening(5555),
        "pref_bridge": SCREEN_STATE.get("pref_bridge") or "auto",
        "active_bridge": SCREEN_STATE.get("bridge") or "",
        "active_engine": SCREEN_STATE.get("engine") or "",
        "active_enc": SCREEN_STATE.get("enc") or "",
        "tx_fps": round(float(SCREEN_STATE.get("tx_fps") or 0.0), 1),
        "tx_kbps": round(float(SCREEN_STATE.get("tx_kbps") or 0.0), 1),
        "tx_drops": int(SCREEN_STATE.get("tx_drops") or 0),
        "last_err": SCREEN_STATE.get("last_err") or probe_err,
        "agent": agent_info,
    }
    SCREEN_STATE["diag_cache"] = res
    SCREEN_STATE["diag_at"] = now
    return res


def _sock_unsent(handler):
    try:
        fd = handler.connection.fileno()
        if fd >= 0:
            return struct.unpack("I", fcntl.ioctl(fd, 0x5411, struct.pack("I", 0)))[0]
    except Exception:
        pass
    return 0


def _tune_screen_stream_socket(handler, bitrate_bps=4000000):
    try:
        sndbuf = max(196608, min(524288, int(bitrate_bps or 4000000) // 16))
        handler.connection.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        handler.connection.setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, sndbuf)
        handler.connection.setsockopt(socket.SOL_SOCKET, socket.SO_SNDTIMEO, struct.pack("@ll", 3, 0))
    except (OSError, struct.error, ValueError):
        pass


_SOCK_UNSENT_LIMIT = 98304


def _sock_unsent_limit(bitrate_bps=4000000):
    try:
        return max(65536, min(262144, int(bitrate_bps or 4000000) // 32))
    except (TypeError, ValueError):
        return _SOCK_UNSENT_LIMIT


_WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"


def _ws_accept_key(client_key):
    digest = hashlib.sha1((str(client_key).strip() + _WS_GUID).encode("ascii")).digest()
    return base64.b64encode(digest).decode("ascii")


def _ws_encode_frame(opcode, payload=b""):
    if isinstance(payload, str):
        payload = payload.encode("utf-8")
    n = len(payload)
    b0 = 0x80 | (opcode & 0x0F)
    if n < 126:
        hdr = struct.pack("!BB", b0, n)
    elif n < 65536:
        hdr = struct.pack("!BBH", b0, 126, n)
    else:
        hdr = struct.pack("!BBQ", b0, 127, n)
    return hdr + payload


def _ws_read_exact(rfile, n):
    out = bytearray()
    while len(out) < n:
        chunk = rfile.read(n - len(out))
        if not chunk:
            return None
        out.extend(chunk)
    return bytes(out)


def _ws_read_message(rfile, max_len=262144):
    acc = bytearray()
    msg_op = None
    while True:
        hdr = _ws_read_exact(rfile, 2)
        if not hdr:
            return None, b""
        b0, b1 = hdr[0], hdr[1]
        fin = (b0 & 0x80) != 0
        opcode = b0 & 0x0F
        masked = (b1 & 0x80) != 0
        plen = b1 & 0x7F
        if plen == 126:
            ext = _ws_read_exact(rfile, 2)
            if not ext:
                return None, b""
            plen = struct.unpack("!H", ext)[0]
        elif plen == 127:
            ext = _ws_read_exact(rfile, 8)
            if not ext:
                return None, b""
            plen = struct.unpack("!Q", ext)[0]
        if plen > max_len or len(acc) + plen > max_len:
            return None, b""
        mask = _ws_read_exact(rfile, 4) if masked else b""
        if masked and not mask:
            return None, b""
        payload = _ws_read_exact(rfile, plen) if plen else b""
        if plen and payload is None:
            return None, b""
        if masked and plen:
            pb = bytearray(payload)
            mv = (mask[0], mask[1], mask[2], mask[3])
            for i in range(plen):
                pb[i] ^= mv[i & 3]
            payload = bytes(pb)
        if opcode in (0x8, 0x9, 0xA):
            return opcode, payload
        if msg_op is None:
            msg_op = opcode
        acc.extend(payload)
        if fin:
            return msg_op, bytes(acc)


def _ws_send_frame(wfile, opcode, payload=b"", lock=None):
    pkt = _ws_encode_frame(opcode, payload)
    if lock is not None:
        with lock:
            wfile.write(pkt)
            wfile.flush()
    else:
        wfile.write(pkt)
        wfile.flush()


def _ws_handshake(handler):
    upg = (handler.headers.get("Upgrade") or "").strip().lower()
    ws_key = (handler.headers.get("Sec-WebSocket-Key") or "").strip()
    if upg != "websocket" or not ws_key:
        handler.err(400, "Expected WebSocket upgrade")
        return False
    accept = _ws_accept_key(ws_key)
    handler.send_response(101, "Switching Protocols")
    handler.send_header("Upgrade", "websocket")
    handler.send_header("Connection", "Upgrade")
    handler.send_header("Sec-WebSocket-Accept", accept)
    handler.send_header("Cache-Control", "no-store")
    handler.end_headers()
    try:
        handler.connection.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
    except OSError:
        pass
    handler.close_connection = True
    return True


def _build_stream_packet(frame_bytes, fw=0, fh=0, pkt_magic=b"RSM1", flags=0):
    w = max(1, min(65535, int(fw or SCREEN_STATE.get("w") or 720)))
    h = max(1, min(65535, int(fh or SCREEN_STATE.get("h") or 1560)))
    if pkt_magic == b"RSH1":
        hdr = b"RSH1" + struct.pack(">IHHB3x", len(frame_bytes), w, h, flags & 0xFF)
    else:
        hdr = b"RSM1" + struct.pack(">IHH", len(frame_bytes), w, h)
    return hdr + frame_bytes


def _send_stream_frame(handler, binary, ctype, frame_bytes, fw=0, fh=0, pkt_magic=b"RSM1", flags=0, ws_lock=None):
    if ws_lock is not None:
        pkt = _build_stream_packet(frame_bytes, fw, fh, pkt_magic, flags)
        _ws_send_frame(handler.wfile, 0x2, pkt, ws_lock)
    elif binary:
        pkt = _build_stream_packet(frame_bytes, fw, fh, pkt_magic, flags)
        handler.wfile.write(pkt)
        handler.wfile.flush()
    else:
        hdr = ("--frame\r\nContent-Type: %s\r\nContent-Length: %d\r\n\r\n" % (ctype, len(frame_bytes))).encode()
        handler.wfile.write(hdr + frame_bytes + b"\r\n")
        handler.wfile.flush()


def _pop_latest_jpeg(buf):
    latest = None
    while True:
        soi = buf.find(b"\xff\xd8")
        if soi < 0:
            if len(buf) > 262144:
                buf.clear()
            return latest
        if soi > 0:
            del buf[:soi]
        eoi = buf.find(b"\xff\xd9", 2)
        if eoi < 0:
            return latest
        latest = bytes(buf[:eoi + 2])
        del buf[:eoi + 2]


def _pop_agent_packets(buf):
    """Parse RSM1 (JPEG/PNG) and RSH1 (H.264 NAL) frames cleanly.
    - Uses O(1) prefix checks when aligned so large frames never cause quadratic scans.
    - RSH1 packets are returned in strict order (inter-frame P/IDR dependency).
    - RSM1 packets collapse to only the newest complete frame in `buf` for lowest latency.
    """
    rsh_list = []
    latest_rsm = None
    while True:
        if len(buf) < 4:
            break
        head = bytes(buf[:4])
        if head == b"RSH1":
            is_h = True
        elif head == b"RSM1":
            is_h = False
        else:
            i_m = buf.find(b"RSM1")
            i_h = buf.find(b"RSH1")
            if i_m < 0 and i_h < 0:
                if len(buf) > 3:
                    del buf[:-3]
                break
            if i_h >= 0 and (i_m < 0 or i_h < i_m):
                del buf[:i_h]
                is_h = True
            else:
                del buf[:i_m]
                is_h = False

        if is_h:
            if len(buf) < 16:
                break
            plen, ow, oh, flags = struct.unpack_from(">IHHB", buf, 4)
            if plen <= 0 or plen > 8 * 1024 * 1024:
                del buf[:4]
                continue
            total = 16 + plen
            if len(buf) < total:
                break
            frame = bytes(buf[16:total])
            del buf[:total]
            rsh_list.append(("RSH1", frame, ow, oh, flags))
        else:
            if len(buf) < 12:
                break
            jlen, ow, oh = struct.unpack_from(">IHH", buf, 4)
            if jlen <= 0 or jlen > 8 * 1024 * 1024:
                del buf[:4]
                continue
            total = 12 + jlen
            if len(buf) < total:
                break
            if jlen >= 2 and buf[12:14] not in (b"\xff\xd8", b"\x89P"):
                del buf[:4]
                continue
            frame = bytes(buf[12:total])
            del buf[:total]
            latest_rsm = ("RSM1", frame, ow, oh, 0)
    if latest_rsm is not None:
        rsh_list.append(latest_rsm)
    return rsh_list


def _pop_latest_agent_packet(buf):
    pkts = _pop_agent_packets(buf)
    if not pkts:
        return None
    last = pkts[-1]
    return last[1], last[2], last[3]


def _drain_stderr(pipe, store):
    try:
        for raw_ln in pipe:
            s = raw_ln.decode("utf-8", "replace").strip()
            if s:
                store["last"] = s[:180]
                if "BRIDGE_FALLBACK" in s:
                    SCREEN_STATE["bridge"] = "DisplayManager"
                    SCREEN_STATE["pref_bridge"] = "dm"
                if "H264_ZERO_FRAMES_ABORT" in s:
                    SCREEN_STATE["last_err"] = s[:180]
                    if "bridge=SurfaceControl" in s:
                        SCREEN_STATE["pref_bridge"] = "dm"
                if "UNSUPPORTED_DISPLAY" in s or "Exec format error" in s or "init error" in s:
                    SCREEN_STATE["last_err"] = s[:180]
                if "AGENT_READY" in s:
                    store["ready"] = True
                    SCREEN_STATE["agent_unsupported"] = False
                    SCREEN_STATE["agent_unsupported_until"] = 0.0
                    if "container=fmp4" in s:
                        store["codec"] = "h264-mse"
                    elif "codec=h264" in s:
                        store["codec"] = "h264-hw"
                    elif "codec=jpeg" in s:
                        store["codec"] = "gpu"
                    m_br = re.search(r"bridge=(\S+)", s)
                    if m_br:
                        SCREEN_STATE["bridge"] = m_br.group(1)
                    m_en = re.search(r"enc=(\S+)", s)
                    if m_en:
                        SCREEN_STATE["enc"] = m_en.group(1)
                    m_sz = re.search(r"size=(\d+x\d+)", s)
                    if m_sz:
                        SCREEN_STATE["neg_size"] = m_sz.group(1)
                    m_fp = re.search(r"fps=(\d+)", s)
                    if m_fp:
                        SCREEN_STATE["neg_fps"] = int(m_fp.group(1))
                    m_bp = re.search(r"bps=(\d+)", s)
                    if m_bp:
                        SCREEN_STATE["neg_bps"] = int(m_bp.group(1))
                if "AGENT_DIM" in s:
                    m_sz = re.search(r"size=(\d+x\d+)", s)
                    if m_sz:
                        SCREEN_STATE["neg_size"] = m_sz.group(1)
                if "SCREEN_OFF=ok" in s:
                    SCREEN_STATE["screen_off_status"] = "ok"
                elif "SCREEN_OFF=unsupported" in s:
                    SCREEN_STATE["screen_off_status"] = "unsupported"
                    SCREEN_STATE["note"] = "Screen Off Mirror is unsupported on this device ROM."
                if "VIRTUAL_DISPLAY_ID=" in s:
                    m_vd = re.search(r"VIRTUAL_DISPLAY_ID=(\d+)", s)
                    if m_vd:
                        vd_id = int(m_vd.group(1))
                        SCREEN_STATE["virtual_display_id"] = vd_id
                        if vd_id > 0 and INPUT_AGENT.get("ready"):
                            _send_via_input_agent("V %d\n" % vd_id, allow_spawn=False)
                if "VIRTUAL_FALLBACK=1" in s:
                    SCREEN_STATE["virtual_display_id"] = 0
                    SCREEN_STATE["note"] = "Isolated Virtual Screen unavailable on this ROM; mirroring main screen instead."
                if "logical=" in s:
                    m_dim = re.search(r"logical=(\d+)x(\d+)", s)
                    if m_dim:
                        lw, lh = int(m_dim.group(1)), int(m_dim.group(2))
                        if 100 <= lw <= 4096 and 100 <= lh <= 4096:
                            SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["geo_at"] = lw, lh, time.time()
    except Exception:
        pass
    finally:
        try:
            pipe.close()
        except OSError:
            pass


def _resolve_stream_params(q_name, scfg, override=None):
    p = dict(SCREEN_PRESETS.get(q_name, SCREEN_PRESETS["balanced"]))
    c = dict(scfg)
    if isinstance(override, dict):
        for k, v in override.items():
            if v not in (None, ""):
                c[k] = v
    c = _normalize_screen_cfg(c)
    if override and override.get("_use_preset"):
        size_val = str(p["scale"])
        fps_val = int(p["fps"])
        bps_val = int(p["bps"])
    else:
        size_val = "0" if c["size"] == "auto" else c["size"]
        fps_val = int(c["fps"])
        bps_val = int(c["bitrate"])
    # Map both resolution and bitrate into JPEG quality / ffmpeg qv so Bitrate affects GPU JPEG & MJPEG too.
    base_jpgq = 82 if size_val in ("0", "1080") else (74 if size_val == "720" else (62 if size_val == "480" else 50))
    base_qv = 4 if size_val in ("0", "1080") else (7 if size_val == "720" else (10 if size_val == "480" else 13))
    bps_delta_j = 8 if bps_val >= 10000000 else (4 if bps_val >= 6000000 else (-8 if bps_val <= 2800000 else 0))
    bps_delta_q = -2 if bps_val >= 10000000 else (-1 if bps_val >= 6000000 else (2 if bps_val <= 2800000 else 0))
    jpgq = max(40, min(92, base_jpgq + bps_delta_j))
    qv = max(2, min(18, base_qv + bps_delta_q))
    pref_bridge = SCREEN_STATE.get("pref_bridge") or "auto"
    return {
        "source": c["source"],
        "size": size_val,
        "scale": 1080 if size_val in ("0", "auto") else int(size_val),
        "fps": fps_val,
        "bitrate": bps_val,
        "bps": str(bps_val),
        "codec": c["codec"],
        "bridge": pref_bridge,
        "screen_off": bool(c["screen_off"]),
        "jpgq": jpgq,
        "qv": qv,
    }


def _run_screen_agent(handler, my_gen, key, apk, ff, q_name, sparams, r_wake, binary, ws_lock=None, r_cli=None):
    """Tier 1: Hardware MediaCodec H.264 (RSH1) or GPU ImageReader JPEG (RSM1) via ScreenAgent."""
    use_bin = bool(binary or ws_lock is not None)
    req_codec = "jpeg" if (not use_bin or sparams["codec"] in ("gpu", "mjpeg")) else ("h264" if sparams["codec"] == "h264" else "auto")
    SCREEN_STATE["engine"] = "h264-hw" if req_codec in ("auto", "h264") else "gpu"
    SCREEN_STATE["bridge"] = ""
    SCREEN_STATE["enc"] = ""
    SCREEN_STATE["tx_fps"] = 0.0
    SCREEN_STATE["tx_kbps"] = 0.0
    SCREEN_STATE["tx_drops"] = 0
    cmd = [
        agent_bin(), "/", "com.example.remote.ScreenAgent",
        "--size", str(sparams["size"]),
        "--fps", str(sparams["fps"]),
        "--bitrate", str(sparams["bitrate"]),
        "--codec", req_codec,
        "--source", str(sparams["source"]),
        "--jpgq", str(sparams["jpgq"]),
    ]
    if sparams.get("bridge") in ("dm", "sc", "virtual"):
        cmd += ["--bridge", sparams["bridge"]]
    if sparams.get("screen_off") and sparams.get("source") == "screen":
        cmd.append("--screen-off")

    proc = None
    err_info = {"last": "", "ready": False, "codec": ""}
    buf = bytearray()
    frames_sent = 0
    initial_sent = False
    started_at = time.time()
    stat_at = started_at
    stat_frames = 0
    stat_bytes = 0
    pending_rsm = None
    rsh_wait_key = False
    wlist = [fd for fd in ()]
    try:
        proc = subprocess.Popen(
            _host_cmd(cmd), stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
            env=agent_env(apk), start_new_session=True, bufsize=0,
        )
        threading.Thread(target=_drain_stderr, args=(proc.stderr, err_info), daemon=True).start()
        with SCREEN_LOCK:
            SCREEN_STATE["procs"] = [proc]
        fd = proc.stdout.fileno()
        os.set_blocking(fd, False)
        wlist = [fd] + ([r_wake] if r_wake is not None else []) + ([r_cli] if r_cli is not None else [])
        last_awake_chk = time.time()

        while SCREEN_STATE["gen"] == my_gen and term_enabled() and term_left(key) > 0:
            now = time.time()
            if err_info.get("codec"):
                SCREEN_STATE["engine"] = err_info["codec"]
            if now - stat_at >= 1.0:
                dt = now - stat_at
                SCREEN_STATE["tx_fps"] = round(stat_frames / dt, 1)
                SCREEN_STATE["tx_kbps"] = round((stat_bytes / 1024.0) / dt, 1)
                stat_at = now
                stat_frames = 0
                stat_bytes = 0
            if now - last_awake_chk >= 10.0 and not sparams.get("screen_off"):
                last_awake_chk = now
                if not screen_awake(force=False):
                    return "sleep"
            if pending_rsm is not None and _sock_unsent(handler) <= _sock_unsent_limit(sparams["bitrate"]):
                p_frame, p_w, p_h = pending_rsm
                _send_stream_frame(handler, use_bin, "image/jpeg", p_frame, p_w, p_h, b"RSM1", 0, ws_lock=ws_lock)
                frames_sent += 1
                stat_frames += 1
                stat_bytes += len(p_frame) + 12
                pending_rsm = None

            wait_s = 0.012 if pending_rsm is not None else 0.14
            rlist, _, _ = select.select(wlist, [], [], wait_s)
            if (r_wake is not None and r_wake in rlist) or (r_cli is not None and r_cli in rlist):
                return "stop"
            if not rlist:
                if proc.poll() is not None:
                    break
                if frames_sent == 0 and (now - started_at) >= 4.2:
                    SCREEN_STATE["last_err"] = err_info.get("last") or "Agent timed out waiting for first frame"
                    break
                if frames_sent == 0 and not initial_sent and req_codec == "jpeg" and (now - started_at) >= (0.35 if err_info["ready"] else 0.90):
                    initial_sent = True
                    try:
                        ctype0, data0 = _capture_single_frame(ff, q_name)
                        _send_stream_frame(handler, use_bin, ctype0, data0, ws_lock=ws_lock)
                        frames_sent += 1
                        stat_frames += 1
                        stat_bytes += len(data0)
                    except (BrokenPipeError, ConnectionResetError, OSError):
                        return "sock"
                    except Exception:
                        pass
                continue

            eof = False
            while True:
                try:
                    chunk = os.read(fd, 131072)
                except BlockingIOError:
                    break
                if not chunk:
                    eof = True
                    break
                buf.extend(chunk)
                if len(buf) > 16 * 1024 * 1024:
                    buf.clear()
                    break

            pkts = _pop_agent_packets(buf)
            for magic, frame, ow, oh, flags in pkts:
                if 100 <= ow <= 4096 and 100 <= oh <= 4096:
                    SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["geo_at"] = ow, oh, time.time()
                SCREEN_STATE["note"] = ""
                if magic == "RSH1":
                    SCREEN_STATE["engine"] = "h264-hw"
                    is_cfg_or_key = (flags & 3) != 0
                    if not is_cfg_or_key and (rsh_wait_key or _sock_unsent(handler) > _sock_unsent_limit(sparams["bitrate"])):
                        rsh_wait_key = True
                        SCREEN_STATE["tx_drops"] = int(SCREEN_STATE.get("tx_drops") or 0) + 1
                        continue
                    if flags & 2:
                        rsh_wait_key = False
                    _send_stream_frame(handler, True, "video/h264", frame, ow, oh, b"RSH1", flags, ws_lock=ws_lock)
                    frames_sent += 1
                    stat_frames += 1
                    stat_bytes += len(frame) + 16
                else:
                    SCREEN_STATE["engine"] = "gpu"
                    if _sock_unsent(handler) <= _sock_unsent_limit(sparams["bitrate"]) or frames_sent == 0:
                        _send_stream_frame(handler, use_bin, "image/jpeg", frame, ow, oh, b"RSM1", 0, ws_lock=ws_lock)
                        frames_sent += 1
                        stat_frames += 1
                        stat_bytes += len(frame) + 12
                        pending_rsm = None
                    else:
                        if pending_rsm is not None:
                            SCREEN_STATE["tx_drops"] = int(SCREEN_STATE.get("tx_drops") or 0) + 1
                        pending_rsm = (frame, ow, oh)
            if eof:
                break
    except (BrokenPipeError, ConnectionResetError, OSError):
        return "sock"
    finally:
        _kill_proc_tree(proc)
        with SCREEN_LOCK:
            SCREEN_STATE["procs"] = []

    if SCREEN_STATE["gen"] != my_gen:
        return "stop"
    rc = proc.poll() if proc else None
    msg = err_info["last"] or ("exit %s" % rc if rc is not None else "")
    if rc in (126, 127) or "Exec format error" in msg or "dlopen failed" in msg:
        if agent_bin() != "/system/bin/app_process32" and os.path.exists("/system/bin/app_process32"):
            SCREEN_STATE["force_bin"] = "/system/bin/app_process32"
    if rc == 4 and "CAMERA_REQUIRES_API_31" in msg:
        SCREEN_STATE["note"] = msg
        return "camera_unsupported"
    if frames_sent == 0 or (rc == 2 and "UNSUPPORTED_DISPLAY" in msg):
        if rc == 2 and ("UNSUPPORTED_DISPLAY" in msg or "NoSuchMethodException" in msg):
            SCREEN_STATE["agent_unsupported"] = True
            SCREEN_STATE["agent_unsupported_until"] = time.time() + 15.0
        if msg:
            SCREEN_STATE["note"] = msg
            SCREEN_STATE["last_err"] = msg
            audit("screen agent fallback: %s" % msg, "terminal", "warn")
        return "fallback"
    return "eof"


def _run_screenrecord_ffmpeg(handler, my_gen, key, ff, q_name, sparams, r_wake, binary, ws_lock=None, r_cli=None):
    """Tier 2: Persistent hardware screenrecord -> ffmpeg low-latency MJPEG (works over WS bin or HTTP)."""
    if not ff or not os.path.exists("/system/bin/screenrecord"):
        return "fallback"
    use_bin = bool(binary or ws_lock is not None)
    SCREEN_STATE["engine"] = "h264"
    SCREEN_STATE["bridge"] = "screenrecord"
    SCREEN_STATE["enc"] = "ffmpeg-mjpeg"
    use_custom_size = True
    sent_boot = False

    while SCREEN_STATE["gen"] == my_gen and term_enabled() and term_left(key) > 0:
        if r_wake is not None or r_cli is not None:
            watches_rw = ([r_wake] if r_wake is not None else []) + ([r_cli] if r_cli is not None else [])
            if watches_rw:
                rw0, _, _ = select.select(watches_rw, [], [], 0.0)
                if rw0:
                    return "stop"
        if not sparams.get("screen_off") and not screen_awake(force=False):
            return "sleep"
        if not sent_boot and screen_awake(force=True):
            sent_boot = True
            try:
                ctype0, data0 = _capture_single_frame(ff, q_name)
                _send_stream_frame(handler, use_bin, ctype0, data0, ws_lock=ws_lock)
            except (BrokenPipeError, ConnectionResetError, OSError):
                return "sock"
            except Exception:
                pass

        dw, dh, _ = screen_dims(force=False)
        short = min(dw, dh)
        use_size_arg = use_custom_size and sparams["scale"] < short
        if use_size_arg:
            ratio = sparams["scale"] / float(max(1, short))
            sw = max(256, int(round((dw * ratio) / 16.0)) * 16)
            sh = max(256, int(round((dh * ratio) / 16.0)) * 16)
            sr_cmd = ["/system/bin/screenrecord", "--output-format=h264", "--time-limit", "180",
                      "--bit-rate", sparams["bps"], "--size", "%dx%d" % (sw, sh), "-"]
        else:
            sr_cmd = ["/system/bin/screenrecord", "--output-format=h264", "--time-limit", "180",
                      "--bit-rate", sparams["bps"], "-"]

        ff_cmd = [
            ff, "-hide_banner", "-loglevel", "error", "-nostdin",
            "-avioflags", "direct",
            "-fflags", "+nobuffer+flush_packets+discardcorrupt",
            "-flags", "low_delay",
            "-strict", "experimental",
            "-fpsprobesize", "0", "-probesize", "8192", "-analyzeduration", "120000",
            "-threads", "2",
            "-f", "h264", "-i", "pipe:0",
            "-an", "-sn", "-dn",
            "-vsync", "0",
            "-threads", "2",
        ]
        if not use_size_arg and short > sparams["scale"]:
            ff_cmd += ["-vf", "scale='min(%d,iw)':-2:flags=fast_bilinear" % sparams["scale"]]
        ff_cmd += [
            "-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", str(sparams["qv"]),
            "-flush_packets", "1", "pipe:1",
        ]

        sr_proc = None
        ff_proc = None
        frames_sent = 0
        started_at = time.time()
        pending = None
        sr_err = {"last": ""}
        ff_err = {"last": ""}
        try:
            sr_proc = subprocess.Popen(
                _host_cmd(sr_cmd), stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                env=sys_env(), start_new_session=True, bufsize=0,
            )
            ff_proc = subprocess.Popen(
                ff_cmd, stdin=sr_proc.stdout, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                env=mv_env(cfg().get("prefix", "")), start_new_session=True, bufsize=0,
            )
            sr_proc.stdout.close()
            threading.Thread(target=_drain_stderr, args=(sr_proc.stderr, sr_err), daemon=True).start()
            threading.Thread(target=_drain_stderr, args=(ff_proc.stderr, ff_err), daemon=True).start()
            with SCREEN_LOCK:
                SCREEN_STATE["procs"] = [sr_proc, ff_proc]
            fd = ff_proc.stdout.fileno()
            os.set_blocking(fd, False)
            wlist = [fd] + ([r_wake] if r_wake is not None else []) + ([r_cli] if r_cli is not None else [])
            buf = bytearray()
            last_awake_chk = time.time()

            while SCREEN_STATE["gen"] == my_gen and term_enabled() and term_left(key) > 0:
                now = time.time()
                if now - last_awake_chk >= 5.0 and not sparams.get("screen_off"):
                    last_awake_chk = now
                    if not screen_awake(force=False):
                        return "sleep"
                if pending is not None and _sock_unsent(handler) <= _SOCK_UNSENT_LIMIT:
                    _send_stream_frame(handler, use_bin, "image/jpeg", pending, dw, dh, b"RSM1", 0, ws_lock=ws_lock)
                    frames_sent += 1
                    pending = None

                wait_s = 0.012 if pending is not None else 0.35
                rlist, _, _ = select.select(wlist, [], [], wait_s)
                if (r_wake is not None and r_wake in rlist) or (r_cli is not None and r_cli in rlist):
                    return "stop"
                if not rlist:
                    if sr_proc.poll() is not None or ff_proc.poll() is not None:
                        break
                    if frames_sent == 0 and (now - started_at) >= 3.5:
                        break
                    continue

                eof = False
                while True:
                    try:
                        chunk = os.read(fd, 131072)
                    except BlockingIOError:
                        break
                    if not chunk:
                        eof = True
                        break
                    buf.extend(chunk)
                latest_frame = _pop_latest_jpeg(buf)
                if latest_frame is not None:
                    if _sock_unsent(handler) <= _SOCK_UNSENT_LIMIT or frames_sent == 0:
                        _send_stream_frame(handler, use_bin, "image/jpeg", latest_frame, dw, dh, b"RSM1", 0, ws_lock=ws_lock)
                        frames_sent += 1
                        pending = None
                    else:
                        pending = latest_frame
                if eof:
                    break
        except (BrokenPipeError, ConnectionResetError, OSError):
            return "sock"
        finally:
            _kill_proc_tree(sr_proc)
            _kill_proc_tree(ff_proc)
            with SCREEN_LOCK:
                SCREEN_STATE["procs"] = []

        if SCREEN_STATE["gen"] != my_gen:
            return "stop"
        if frames_sent == 0:
            if use_custom_size:
                use_custom_size = False
                continue
            note = sr_err["last"] or ff_err["last"] or "H.264 fallback timed out"
            if note:
                SCREEN_STATE["note"] = note
            return "fallback"
    return "eof"


def _run_persistent_raw_fallback(handler, my_gen, key, ff, sparams, r_wake, binary):
    """Tier 3: Multi-threaded persistent ffmpeg raw-to-mjpeg pipeline (or PNG fallback)."""
    SCREEN_STATE["engine"] = "raw" if ff else "png"
    ff_proc = None
    ff_dims = (0, 0)
    last_sig = None
    buf = bytearray()
    env_sys = sys_env()
    env_mv = mv_env(cfg().get("prefix", ""))
    try:
        while SCREEN_STATE["gen"] == my_gen and term_enabled() and term_left(key) > 0:
            if r_wake is not None:
                rw, _, _ = select.select([r_wake], [], [], 0.0)
                if rw:
                    return
            if not sparams.get("screen_off") and not screen_awake(force=False):
                return
            t0 = time.time()
            if ff:
                try:
                    r = subprocess.run(_host_cmd(["/system/bin/screencap"]), capture_output=True, env=env_sys, timeout=3)
                    raw = r.stdout
                    if len(raw) >= 16:
                        fw, fh, _fmt = struct.unpack("<III", raw[:12])
                        pixels = raw[12:12 + fw * fh * 4]
                        if 100 <= fw <= 4096 and 100 <= fh <= 4096 and len(pixels) == fw * fh * 4:
                            SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["geo_at"] = fw, fh, time.time()
                            sig = _frame_sig(pixels)
                            if sig == last_sig:
                                time.sleep(0.08)
                                continue
                            if _sock_unsent(handler) > _SOCK_UNSENT_LIMIT and last_sig is not None:
                                time.sleep(0.025)
                                continue
                            if ff_proc is None or ff_proc.poll() is not None or ff_dims != (fw, fh):
                                _kill_proc_tree(ff_proc)
                                buf.clear()
                                ff_cmd = [
                                    ff, "-hide_banner", "-loglevel", "error", "-nostdin",
                                    "-f", "rawvideo", "-pix_fmt", "rgba", "-s", "%dx%d" % (fw, fh),
                                    "-i", "pipe:0", "-threads", "2",
                                ]
                                if min(fw, fh) > sparams["scale"]:
                                    ff_cmd += ["-vf", "scale='min(%d,iw)':-2:flags=fast_bilinear" % sparams["scale"]]
                                ff_cmd += [
                                    "-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", str(sparams["qv"]),
                                    "-flush_packets", "1", "pipe:1",
                                ]
                                ff_proc = subprocess.Popen(
                                    ff_cmd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                                    env=env_mv, start_new_session=True, bufsize=0,
                                )
                                os.set_blocking(ff_proc.stdout.fileno(), False)
                                ff_dims = (fw, fh)
                                with SCREEN_LOCK:
                                    SCREEN_STATE["procs"] = [ff_proc]
                            ff_proc.stdin.write(pixels)
                            ff_proc.stdin.flush()
                            fd = ff_proc.stdout.fileno()
                            deadline = time.time() + 1.5
                            frame = None
                            while time.time() < deadline:
                                watches = [fd] + ([r_wake] if r_wake is not None else [])
                                rl, _, _ = select.select(watches, [], [], 0.25)
                                if r_wake is not None and r_wake in rl:
                                    return
                                if fd in rl:
                                    eof_ff = False
                                    while True:
                                        try:
                                            chunk = os.read(fd, 65536)
                                        except BlockingIOError:
                                            break
                                        if not chunk:
                                            eof_ff = True
                                            break
                                        buf.extend(chunk)
                                    frame = _pop_latest_jpeg(buf)
                                    if frame is not None or eof_ff:
                                        break
                            if frame is not None:
                                _send_stream_frame(handler, binary, "image/jpeg", frame, fw, fh)
                                last_sig = sig
                            elapsed = time.time() - t0
                            time.sleep(max(0.015, (1.0 / max(5, sparams["fps"])) - elapsed))
                            continue
                except (BrokenPipeError, ConnectionResetError, OSError):
                    return
                except subprocess.SubprocessError:
                    _kill_proc_tree(ff_proc)
                    ff_proc = None
            try:
                r2 = subprocess.run(_host_cmd(["/system/bin/screencap", "-p"]), capture_output=True, env=env_sys, timeout=4)
                png = r2.stdout
                if len(png) > 24 and png[:8] == b"\x89PNG\r\n\x1a\n":
                    pw = ph = 0
                    try:
                        pw, ph = struct.unpack(">II", png[16:24])
                        if 100 <= pw <= 4096 and 100 <= ph <= 4096:
                            SCREEN_STATE["w"], SCREEN_STATE["h"], SCREEN_STATE["geo_at"] = pw, ph, time.time()
                    except struct.error:
                        pass
                    sig = _frame_sig(png)
                    if sig != last_sig or last_sig is None:
                        _send_stream_frame(handler, binary, "image/png", png, pw, ph)
                        last_sig = sig
                    else:
                        time.sleep(0.14)
            except (BrokenPipeError, ConnectionResetError, OSError):
                return
            except Exception:
                time.sleep(0.25)
            time.sleep(0.15)
    finally:
        _kill_proc_tree(ff_proc)
        with SCREEN_LOCK:
            SCREEN_STATE["procs"] = []


def stream_screen(handler, key, q_name, binary=False, cg=0, override=None):
    term_check(key)
    if q_name not in SCREEN_PRESETS:
        q_name = "balanced"
    sparams = _resolve_stream_params(q_name, load_screen_cfg(), override)
    with SCREEN_LOCK:
        SCREEN_STATE["gen"] += 1
        my_gen = SCREEN_STATE["gen"]
        try:
            SCREEN_STATE["cg"] = int(cg or 0)
        except (TypeError, ValueError):
            SCREEN_STATE["cg"] = 0
        ww = SCREEN_STATE.get("wake_w")
        old_procs = list(SCREEN_STATE.get("procs") or [])
    if ww is not None:
        try:
            os.write(ww, b"x")
        except OSError:
            pass
    for p in old_procs:
        _kill_proc_tree(p)

    now_a = time.time()
    if now_a - SCREEN_STATE["last_audit"] >= 30.0:
        SCREEN_STATE["last_audit"] = now_a
        audit("remote screen streaming (%s %sp %dfps %s)" % (sparams["source"], sparams["size"], sparams["fps"], sparams["codec"]), "terminal")

    if not STREAM_RUN_LOCK.acquire(timeout=4.0):
        handler.err(503, "Previous stream busy, retrying")
        return

    r_wake = w_wake = None
    try:
        if SCREEN_STATE["gen"] != my_gen:
            return
        r_wake, w_wake = os.pipe()
        os.set_blocking(r_wake, False)
        with SCREEN_LOCK:
            SCREEN_STATE["wake_w"] = w_wake

        handler.send_response(200)
        if binary:
            handler.send_header("Content-Type", "application/octet-stream")
            handler.send_header("X-Accel-Buffering", "no")
        else:
            handler.send_header("Content-Type", "multipart/x-mixed-replace; boundary=frame")
        handler.send_header("Cache-Control", "no-store, no-cache, must-revalidate")
        handler.send_header("Pragma", "no-cache")
        handler.send_header("Connection", "close")
        handler.end_headers()
        _tune_screen_stream_socket(handler, sparams["bitrate"])

        apk = screen_apk()
        ff = screen_ffmpeg()
        has_sr = os.path.exists("/system/bin/screenrecord")
        use_gpu = bool(apk) and time.time() >= SCREEN_STATE.get("agent_unsupported_until", 0.0)
        use_sr = bool(ff and has_sr)
        use_custom_size = True
        sent_boot = False

        while SCREEN_STATE["gen"] == my_gen and term_enabled() and term_left(key) > 0:
            if not sparams.get("screen_off") and not screen_awake(force=False):
                return
            if use_gpu:
                res = _run_screen_agent(handler, my_gen, key, apk, ff, q_name, sparams, r_wake, binary)
                if res in ("stop", "sleep", "sock", "camera_unsupported"):
                    return
                if res == "fallback":
                    use_gpu = False
                continue

            if use_sr:
                res_sr = _run_screenrecord_ffmpeg(handler, my_gen, key, ff, q_name, sparams, r_wake, binary)
                if res_sr in ("stop", "sleep", "sock"):
                    return
                use_sr = False
            else:
                _run_persistent_raw_fallback(handler, my_gen, key, ff, sparams, r_wake, binary)
                return
    finally:
        with SCREEN_LOCK:
            if SCREEN_STATE.get("wake_w") == w_wake:
                SCREEN_STATE["wake_w"] = None
            SCREEN_STATE["procs"] = []
            SCREEN_STATE["engine"] = ""
            SCREEN_STATE["bridge"] = ""
            SCREEN_STATE["enc"] = ""
        for fd_x in (r_wake, w_wake):
            if fd_x is not None:
                try:
                    os.close(fd_x)
                except OSError:
                    pass
        STREAM_RUN_LOCK.release()


def stream_screen_mp4(handler, key, q_name, cg=0, override=None):
    """Zero-copy hardware H.264 fragmented MP4 (fMP4) passthrough for browser MSE playback.
    Works on plain HTTP LAN (no HTTPS required) at 30-60 FPS with minimal CPU and bandwidth.
    """
    term_check(key)
    if q_name not in SCREEN_PRESETS:
        q_name = "balanced"
    sparams = _resolve_stream_params(q_name, load_screen_cfg(), override)
    apk = screen_apk()
    if not apk or time.time() < SCREEN_STATE.get("agent_unsupported_until", 0.0) or (sparams.get("codec") != "h264" and time.time() < SCREEN_STATE.get("mse_failed_until", 0.0)):
        handler.err(503, "Hardware H.264 agent unavailable")
        return

    with SCREEN_LOCK:
        SCREEN_STATE["gen"] += 1
        my_gen = SCREEN_STATE["gen"]
        try:
            SCREEN_STATE["cg"] = int(cg or 0)
        except (TypeError, ValueError):
            SCREEN_STATE["cg"] = 0
        ww = SCREEN_STATE.get("wake_w")
        old_procs = list(SCREEN_STATE.get("procs") or [])
    if ww is not None:
        try:
            os.write(ww, b"x")
        except OSError:
            pass
    for p in old_procs:
        _kill_proc_tree(p)

    now_a = time.time()
    if now_a - SCREEN_STATE["last_audit"] >= 30.0:
        SCREEN_STATE["last_audit"] = now_a
        audit("remote screen MSE H.264 (%s %sp %dfps)" % (sparams["source"], sparams["size"], sparams["fps"]), "terminal")

    if not STREAM_RUN_LOCK.acquire(timeout=4.0):
        handler.err(503, "Previous stream busy, retrying")
        return

    r_wake = w_wake = proc = None
    err_info = {"last": "", "ready": False, "codec": ""}
    try:
        if SCREEN_STATE["gen"] != my_gen:
            return
        r_wake, w_wake = os.pipe()
        os.set_blocking(r_wake, False)
        with SCREEN_LOCK:
            SCREEN_STATE["wake_w"] = w_wake
            SCREEN_STATE["engine"] = "h264-mse"

        cmd = [
            agent_bin(), "/", "com.example.remote.ScreenAgent",
            "--size", str(sparams["size"]),
            "--fps", str(sparams["fps"]),
            "--bitrate", str(sparams["bitrate"]),
            "--codec", "h264",
            "--container", "fmp4",
            "--source", str(sparams["source"]),
            "--jpgq", str(sparams["jpgq"]),
        ]
        if sparams.get("bridge") in ("dm", "sc", "virtual"):
            cmd += ["--bridge", sparams["bridge"]]
        if sparams.get("screen_off") and sparams.get("source") == "screen":
            cmd.append("--screen-off")

        proc = subprocess.Popen(
            _host_cmd(cmd), stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
            env=agent_env(apk), start_new_session=True, bufsize=0,
        )
        threading.Thread(target=_drain_stderr, args=(proc.stderr, err_info), daemon=True).start()
        with SCREEN_LOCK:
            SCREEN_STATE["procs"] = [proc]

        fd = proc.stdout.fileno()
        os.set_blocking(fd, False)

        # Wait up to 4.4s for BOTH ftyp+moov init AND first moof keyframe before committing HTTP 200.
        first_chunk = bytearray()
        deadline = time.time() + 4.4
        while time.time() < deadline and SCREEN_STATE["gen"] == my_gen:
            rl, _, _ = select.select([fd, r_wake], [], [], 0.15)
            if r_wake in rl:
                return
            if rl:
                eof0 = False
                while True:
                    try:
                        c0 = os.read(fd, 131072)
                    except BlockingIOError:
                        break
                    if not c0:
                        eof0 = True
                        break
                    first_chunk.extend(c0)
                if b"moov" in first_chunk and b"moof" in first_chunk:
                    break
                if eof0 or proc.poll() is not None:
                    break
            elif proc.poll() is not None:
                break

        if SCREEN_STATE["gen"] != my_gen:
            return
        first_bytes = bytes(first_chunk)
        if not first_bytes or b"moov" not in first_bytes or b"moof" not in first_bytes:
            rc = proc.poll()
            msg = err_info["last"] or ("header only (no H.264 frames)" if first_bytes else ("exit %s" % rc if rc is not None else "no data"))
            SCREEN_STATE["note"] = msg
            SCREEN_STATE["last_err"] = msg
            SCREEN_STATE["mse_failed_until"] = time.time() + 15.0
            if rc in (126, 127) or "Exec format error" in msg or "dlopen failed" in msg:
                if agent_bin() != "/system/bin/app_process32" and os.path.exists("/system/bin/app_process32"):
                    SCREEN_STATE["force_bin"] = "/system/bin/app_process32"
            if rc == 2 and ("UNSUPPORTED_DISPLAY" in msg or "NoSuchMethodException" in msg):
                SCREEN_STATE["agent_unsupported"] = True
                SCREEN_STATE["agent_unsupported_until"] = time.time() + 15.0
            if rc == 4 and "CAMERA_REQUIRES_API_31" in msg:
                handler.err(400, msg)
                return
            handler.err(503, "H.264 MSE unavailable: %s" % msg)
            return

        handler.send_response(200)
        handler.send_header("Content-Type", "video/mp4")
        handler.send_header("X-Accel-Buffering", "no")
        handler.send_header("Cache-Control", "no-store, no-cache, must-revalidate")
        handler.send_header("Pragma", "no-cache")
        handler.send_header("Connection", "close")
        handler.end_headers()
        _tune_screen_stream_socket(handler, sparams["bitrate"])

        SCREEN_STATE["note"] = ""
        SCREEN_STATE["mse_failed_until"] = 0.0
        SCREEN_STATE["tx_fps"] = 0.0
        SCREEN_STATE["tx_kbps"] = 0.0
        SCREEN_STATE["tx_drops"] = 0
        stat_at = time.time()
        stat_frames = first_bytes.count(b"moof")
        stat_bytes = len(first_bytes)
        handler.wfile.write(first_bytes)
        handler.wfile.flush()
        last_awake_chk = time.time()

        while SCREEN_STATE["gen"] == my_gen and term_enabled() and term_left(key) > 0:
            now = time.time()
            if now - stat_at >= 1.0:
                dt = max(0.2, now - stat_at)
                SCREEN_STATE["tx_fps"] = round(stat_frames / dt, 1)
                SCREEN_STATE["tx_kbps"] = round((stat_bytes / 1024.0) / dt, 1)
                stat_at = now
                stat_frames = 0
                stat_bytes = 0
            if now - last_awake_chk >= 10.0 and not sparams.get("screen_off"):
                last_awake_chk = now
                if not screen_awake(force=False):
                    return
            rl, _, _ = select.select([fd, r_wake], [], [], 0.35)
            if r_wake in rl:
                return
            if not rl:
                if proc.poll() is not None:
                    break
                continue
            eof = False
            while True:
                try:
                    chunk = os.read(fd, 131072)
                except BlockingIOError:
                    break
                if not chunk:
                    eof = True
                    break
                stat_bytes += len(chunk)
                stat_frames += chunk.count(b"moof")
                handler.wfile.write(chunk)
            handler.wfile.flush()
            if eof:
                break
    except (BrokenPipeError, ConnectionResetError, OSError):
        return
    finally:
        _kill_proc_tree(proc)
        with SCREEN_LOCK:
            if SCREEN_STATE.get("wake_w") == w_wake:
                SCREEN_STATE["wake_w"] = None
            SCREEN_STATE["procs"] = []
            SCREEN_STATE["engine"] = ""
            SCREEN_STATE["bridge"] = ""
            SCREEN_STATE["enc"] = ""
        for fd_x in (r_wake, w_wake):
            if fd_x is not None:
                try:
                    os.close(fd_x)
                except OSError:
                    pass
        STREAM_RUN_LOCK.release()


def _start_ws_reader(handler, ws_lock, w_cli):
    def _pump():
        try:
            while True:
                op, payload = _ws_read_message(handler.rfile, 65536)
                if op is None or op == 0x8:
                    try:
                        _ws_send_frame(handler.wfile, 0x8, b"", ws_lock)
                    except OSError:
                        pass
                    break
                if op == 0x9:
                    try:
                        _ws_send_frame(handler.wfile, 0xA, payload, ws_lock)
                    except OSError:
                        break
        except Exception:
            pass
        finally:
            try:
                os.write(w_cli, b"c")
            except OSError:
                pass
    threading.Thread(target=_pump, daemon=True).start()


def ws_screen_video(handler, key, q_name, cg=0, override=None, mode="bin"):
    """Full-duplex binary WebSocket video stream for MSE fMP4 or RSH1/RSM1 packets."""
    term_check(key)
    if q_name not in SCREEN_PRESETS:
        q_name = "balanced"
    sparams = _resolve_stream_params(q_name, load_screen_cfg(), override)
    is_mse = (mode == "mse")
    apk = screen_apk()
    ff = screen_ffmpeg()
    if is_mse and (not apk or time.time() < SCREEN_STATE.get("agent_unsupported_until", 0.0) or (sparams.get("codec") != "h264" and time.time() < SCREEN_STATE.get("mse_failed_until", 0.0))):
        if (handler.headers.get("Upgrade") or "").strip().lower() == "websocket" and _ws_handshake(handler):
            try:
                _ws_send_frame(handler.wfile, 0x1, json.dumps({"type": "err", "fallback": "gpu", "msg": "Hardware H.264 agent unavailable"}))
                _ws_send_frame(handler.wfile, 0x8, b"")
            except OSError:
                pass
        else:
            handler.err(503, "Hardware H.264 agent unavailable")
        return

    with SCREEN_LOCK:
        SCREEN_STATE["gen"] += 1
        my_gen = SCREEN_STATE["gen"]
        try:
            SCREEN_STATE["cg"] = int(cg or 0)
        except (TypeError, ValueError):
            SCREEN_STATE["cg"] = 0
        ww = SCREEN_STATE.get("wake_w")
        old_procs = list(SCREEN_STATE.get("procs") or [])
    if ww is not None:
        try:
            os.write(ww, b"x")
        except OSError:
            pass
    for p in old_procs:
        _kill_proc_tree(p)

    now_a = time.time()
    if now_a - SCREEN_STATE["last_audit"] >= 30.0:
        SCREEN_STATE["last_audit"] = now_a
        audit("remote screen WS %s (%s %sp %dfps)" % ("MSE" if is_mse else sparams["codec"], sparams["source"], sparams["size"], sparams["fps"]), "terminal")

    if not STREAM_RUN_LOCK.acquire(timeout=4.0):
        handler.err(503, "Previous stream busy, retrying")
        return

    r_wake = w_wake = r_cli = w_cli = proc = None
    try:
        if SCREEN_STATE["gen"] != my_gen:
            return
        r_wake, w_wake = os.pipe()
        os.set_blocking(r_wake, False)
        r_cli, w_cli = os.pipe()
        os.set_blocking(r_cli, False)
        ws_lock = threading.Lock()
        with SCREEN_LOCK:
            SCREEN_STATE["wake_w"] = w_wake

        if is_mse:
            if not _ws_handshake(handler):
                return
            _tune_screen_stream_socket(handler, sparams["bitrate"])
            _start_ws_reader(handler, ws_lock, w_cli)
            with SCREEN_LOCK:
                SCREEN_STATE["engine"] = "h264-mse"
                SCREEN_STATE["bridge"] = ""
                SCREEN_STATE["enc"] = ""
                SCREEN_STATE["tx_fps"] = 0.0
                SCREEN_STATE["tx_kbps"] = 0.0
                SCREEN_STATE["tx_drops"] = 0
            err_info = {"last": "", "ready": False, "codec": ""}
            cmd = [
                agent_bin(), "/", "com.example.remote.ScreenAgent",
                "--size", str(sparams["size"]),
                "--fps", str(sparams["fps"]),
                "--bitrate", str(sparams["bitrate"]),
                "--codec", "h264",
                "--container", "fmp4",
                "--source", str(sparams["source"]),
                "--jpgq", str(sparams["jpgq"]),
            ]
            if sparams.get("bridge") in ("dm", "sc", "virtual"):
                cmd += ["--bridge", sparams["bridge"]]
            if sparams.get("screen_off") and sparams.get("source") == "screen":
                cmd.append("--screen-off")
            proc = subprocess.Popen(
                _host_cmd(cmd), stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                env=agent_env(apk), start_new_session=True, bufsize=0,
            )
            threading.Thread(target=_drain_stderr, args=(proc.stderr, err_info), daemon=True).start()
            with SCREEN_LOCK:
                SCREEN_STATE["procs"] = [proc]
            fd = proc.stdout.fileno()
            os.set_blocking(fd, False)

            first_chunk = bytearray()
            deadline = time.time() + 4.4
            while time.time() < deadline and SCREEN_STATE["gen"] == my_gen:
                rl, _, _ = select.select([fd, r_wake, r_cli], [], [], 0.15)
                if r_wake in rl or r_cli in rl:
                    return
                if rl:
                    eof0 = False
                    while True:
                        try:
                            c0 = os.read(fd, 131072)
                        except BlockingIOError:
                            break
                        if not c0:
                            eof0 = True
                            break
                        first_chunk.extend(c0)
                    if b"moov" in first_chunk and b"moof" in first_chunk:
                        break
                    if eof0 or proc.poll() is not None:
                        break
                elif proc.poll() is not None:
                    break

            if SCREEN_STATE["gen"] != my_gen:
                return
            first_bytes = bytes(first_chunk)
            if not first_bytes or b"moov" not in first_bytes or b"moof" not in first_bytes:
                rc = proc.poll()
                msg = err_info["last"] or ("header only (no H.264 frames)" if first_bytes else ("exit %s" % rc if rc is not None else "no data"))
                SCREEN_STATE["note"] = msg
                SCREEN_STATE["last_err"] = msg
                SCREEN_STATE["mse_failed_until"] = time.time() + 15.0
                if rc in (126, 127) or "Exec format error" in msg or "dlopen failed" in msg:
                    if agent_bin() != "/system/bin/app_process32" and os.path.exists("/system/bin/app_process32"):
                        SCREEN_STATE["force_bin"] = "/system/bin/app_process32"
                if rc == 2 and ("UNSUPPORTED_DISPLAY" in msg or "NoSuchMethodException" in msg):
                    SCREEN_STATE["agent_unsupported"] = True
                    SCREEN_STATE["agent_unsupported_until"] = time.time() + 15.0
                fb_mode = "none" if (rc == 4 and "CAMERA_REQUIRES_API_31" in msg) else "gpu"
                try:
                    _ws_send_frame(handler.wfile, 0x1, json.dumps({
                        "type": "err",
                        "fallback": fb_mode,
                        "msg": "H.264 MSE unavailable: %s" % msg,
                    }), ws_lock)
                    _ws_send_frame(handler.wfile, 0x8, b"", ws_lock)
                except OSError:
                    pass
                return

            SCREEN_STATE["note"] = ""
            SCREEN_STATE["mse_failed_until"] = 0.0
            _ws_send_frame(handler.wfile, 0x2, first_bytes, ws_lock)
            last_awake_chk = time.time()
            stat_at = last_awake_chk
            stat_frames = first_bytes.count(b"moof")
            stat_bytes = len(first_bytes)
            batch = bytearray()

            while SCREEN_STATE["gen"] == my_gen and term_enabled() and term_left(key) > 0:
                now = time.time()
                if now - stat_at >= 1.0:
                    dt = max(0.2, now - stat_at)
                    SCREEN_STATE["tx_fps"] = round(stat_frames / dt, 1)
                    SCREEN_STATE["tx_kbps"] = round((stat_bytes / 1024.0) / dt, 1)
                    stat_at = now
                    stat_frames = 0
                    stat_bytes = 0
                if now - last_awake_chk >= 10.0 and not sparams.get("screen_off"):
                    last_awake_chk = now
                    if not screen_awake(force=False):
                        return
                rl, _, _ = select.select([fd, r_wake, r_cli], [], [], 0.30)
                if r_wake in rl or r_cli in rl:
                    return
                if not rl:
                    if proc.poll() is not None:
                        break
                    continue
                eof = False
                batch.clear()
                while True:
                    try:
                        chunk = os.read(fd, 131072)
                    except BlockingIOError:
                        break
                    if not chunk:
                        eof = True
                        break
                    batch.extend(chunk)
                    stat_bytes += len(chunk)
                    stat_frames += chunk.count(b"moof")
                    if len(batch) >= 131072:
                        _ws_send_frame(handler.wfile, 0x2, bytes(batch), ws_lock)
                        batch.clear()
                if batch:
                    _ws_send_frame(handler.wfile, 0x2, bytes(batch), ws_lock)
                    batch.clear()
                if eof:
                    break
        else:
            if not _ws_handshake(handler):
                return
            _tune_screen_stream_socket(handler, sparams["bitrate"])
            _start_ws_reader(handler, ws_lock, w_cli)
            use_gpu = bool(apk) and time.time() >= SCREEN_STATE.get("agent_unsupported_until", 0.0)
            use_sr = bool(ff and os.path.exists("/system/bin/screenrecord"))
            while SCREEN_STATE["gen"] == my_gen and term_enabled() and term_left(key) > 0:
                rw_chk, _, _ = select.select([r_wake, r_cli], [], [], 0.0)
                if rw_chk:
                    return
                if not sparams.get("screen_off") and not screen_awake(force=False):
                    return
                if use_gpu:
                    res = _run_screen_agent(handler, my_gen, key, apk, ff, q_name, sparams, r_wake, True, ws_lock=ws_lock, r_cli=r_cli)
                    if res in ("stop", "sleep", "sock", "camera_unsupported"):
                        return
                    if res == "fallback":
                        use_gpu = False
                    continue
                if use_sr:
                    res_sr = _run_screenrecord_ffmpeg(handler, my_gen, key, ff, q_name, sparams, r_wake, True, ws_lock=ws_lock, r_cli=r_cli)
                    if res_sr in ("stop", "sleep", "sock"):
                        return
                    use_sr = False
                    continue
                # Tier 4 final fallback: single-frame capture over binary WS packets
                SCREEN_STATE["engine"] = "raw" if ff else "png"
                try:
                    ctypes, data = _capture_single_frame(ff, q_name)
                    fw, fh, _ = _fast_dims()
                    pkt = _build_stream_packet(data, fw, fh, b"RSM1", 0)
                    _ws_send_frame(handler.wfile, 0x2, pkt, ws_lock)
                except (BrokenPipeError, ConnectionResetError, OSError):
                    return
                except Exception:
                    pass
                rw2, _, _ = select.select([r_wake, r_cli], [], [], max(0.05, 1.0 / max(5, sparams["fps"])))
                if rw2:
                    return
    except (BrokenPipeError, ConnectionResetError, OSError):
        return
    finally:
        _kill_proc_tree(proc)
        with SCREEN_LOCK:
            if SCREEN_STATE.get("wake_w") == w_wake:
                SCREEN_STATE["wake_w"] = None
            SCREEN_STATE["procs"] = []
            SCREEN_STATE["engine"] = ""
            SCREEN_STATE["bridge"] = ""
            SCREEN_STATE["enc"] = ""
        for fd_x in (r_wake, w_wake, r_cli, w_cli):
            if fd_x is not None:
                try:
                    os.close(fd_x)
                except OSError:
                    pass
        STREAM_RUN_LOCK.release()


def _can_live_drag():
    return bool(screen_apk()) and time.time() >= INPUT_AGENT.get("dead_until", 0.0)


def _broadcast_ctrl_state(awake=None, live_drag=None):
    with _CTRL_CLIENTS_LOCK:
        clients = list(_CTRL_CLIENTS)
    if not clients:
        return
    msg = json.dumps({
        "type": "pong",
        "awake": SCREEN_STATE["awake"] if awake is None else bool(awake),
        "live_drag": _can_live_drag() if live_drag is None else bool(live_drag),
    })
    for handler, ws_lock in clients:
        try:
            _ws_send_frame(handler.wfile, 0x1, msg, ws_lock)
        except OSError:
            pass


def ws_screen_ctrl(handler, key):
    """Persistent bidirectional WebSocket for sub-2ms touch, drag, keyboard, and clipboard input."""
    term_check(key)
    if not _ws_handshake(handler):
        return
    _prewarm_input_agent()
    ws_lock = threading.Lock()
    client_entry = (handler, ws_lock)
    with _CTRL_CLIENTS_LOCK:
        _CTRL_CLIENTS.add(client_entry)
    try:
        handler.connection.settimeout(45.0)
    except OSError:
        pass
    try:
        _ws_send_frame(handler.wfile, 0x1, json.dumps({
            "type": "ready",
            "seconds_left": term_left(key),
            "awake": SCREEN_STATE["awake"],
            "live_drag": _can_live_drag(),
        }), ws_lock)
        last_pong = time.time()
        while True:
            try:
                op, payload = _ws_read_message(handler.rfile, 65536)
            except (socket.timeout, TimeoutError):
                if not term_enabled() or term_left(key) <= 0:
                    _ws_send_frame(handler.wfile, 0x1, json.dumps({"type": "locked"}), ws_lock)
                    _ws_send_frame(handler.wfile, 0x8, b"", ws_lock)
                    return
                _ws_send_frame(handler.wfile, 0x9, b"hb", ws_lock)
                continue
            if op is None or op == 0x8:
                try:
                    _ws_send_frame(handler.wfile, 0x8, b"", ws_lock)
                except OSError:
                    pass
                return
            if op == 0x9:
                _ws_send_frame(handler.wfile, 0xA, payload, ws_lock)
                continue
            if op == 0xA:
                continue
            if not term_enabled() or term_left(key) <= 0:
                _ws_send_frame(handler.wfile, 0x1, json.dumps({"type": "locked"}), ws_lock)
                _ws_send_frame(handler.wfile, 0x8, b"", ws_lock)
                return
            try:
                d = json.loads(payload.decode("utf-8", "replace"))
            except ValueError:
                continue
            if not isinstance(d, dict):
                continue
            kind = str(d.get("type") or "")
            if kind == "ping":
                term_touch(key)
                _ws_send_frame(handler.wfile, 0x1, json.dumps({
                    "type": "pong",
                    "seconds_left": term_left(key),
                    "awake": SCREEN_STATE["awake"],
                    "live_drag": _can_live_drag(),
                }), ws_lock)
                continue
            res = screen_input(key, d)
            now = time.time()
            if kind != "move" or (now - last_pong) >= 2.0:
                last_pong = now
                _ws_send_frame(handler.wfile, 0x1, json.dumps({
                    "type": "ack",
                    "kind": kind,
                    "live_drag": bool(res.get("live_drag")),
                    "awake": bool(res.get("awake", SCREEN_STATE["awake"])),
                    "seconds_left": int(res.get("seconds_left", term_left(key))),
                }), ws_lock)
    except (BrokenPipeError, ConnectionResetError, OSError, PermissionError):
        try:
            _ws_send_frame(handler.wfile, 0x1, json.dumps({"type": "locked"}), ws_lock)
        except OSError:
            pass
        return
    finally:
        with _CTRL_CLIENTS_LOCK:
            _CTRL_CLIENTS.discard(client_entry)


def _format_agent_input_line(kind, w, h, d):
    def clamp_px(norm, limit):
        nv = max(0.0, min(1.0, float(norm)))
        return max(0, min(limit - 1, int(round(nv * (limit - 1)))))

    if kind == "down":
        px, py = clamp_px(d.get("x", 0.5), w), clamp_px(d.get("y", 0.5), h)
        return "D %d %d\n" % (px, py), (px, py)
    if kind == "move":
        px, py = clamp_px(d.get("x", 0.5), w), clamp_px(d.get("y", 0.5), h)
        return "M %d %d\n" % (px, py), (px, py)
    if kind == "up":
        px, py = clamp_px(d.get("x", 0.5), w), clamp_px(d.get("y", 0.5), h)
        return "U %d %d\n" % (px, py), (px, py)
    if kind == "tap":
        px, py = clamp_px(d.get("x", 0.5), w), clamp_px(d.get("y", 0.5), h)
        return "C %d %d\n" % (px, py), (px, py)
    if kind == "swipe":
        px1, py1 = clamp_px(d.get("x1", 0.5), w), clamp_px(d.get("y1", 0.5), h)
        px2, py2 = clamp_px(d.get("x2", 0.5), w), clamp_px(d.get("y2", 0.5), h)
        ms = max(40, min(1500, int(d.get("ms") or 180)))
        return "S %d %d %d %d %d\n" % (px1, py1, px2, py2, ms), (px1, py1, px2, py2, ms)
    if kind == "key":
        kname = str(d.get("key") or "").lower()
        code = SCREEN_KEYS.get(kname)
        if not code:
            raise ValueError("Unsupported key")
        return "K %s\n" % code, (kname, code)
    if kind == "text":
        txt = str(d.get("text") or "")[:300].replace("\r\n", "\n").replace("\r", "\n")
        if not txt:
            return "", txt
        b64 = base64.b64encode(txt.encode("utf-8")).decode("ascii")
        return "T %s\n" % b64, txt
    raise ValueError("Unknown screen input type")


def _readline_fd(fd, timeout_s):
    deadline = time.time() + timeout_s
    buf = bytearray()
    while time.time() < deadline:
        rem = max(0.01, deadline - time.time())
        rl, _, _ = select.select([fd], [], [], rem)
        if not rl:
            break
        chunk = os.read(fd, 512)
        if not chunk:
            return ""
        buf.extend(chunk)
        nl = buf.find(b"\n")
        if nl >= 0:
            return buf[:nl].decode("utf-8", "replace").strip()
    return ""


def _drain_input_stdout(proc):
    try:
        for _ln in proc.stdout:
            pass
    except OSError:
        pass
    with INPUT_LOCK:
        if INPUT_AGENT.get("proc") is proc:
            INPUT_AGENT["proc"] = None
            INPUT_AGENT["ready"] = False


def _ensure_input_proc_locked(allow_spawn=True):
    apk = screen_apk()
    if not apk:
        return None
    now = time.time()
    if now < INPUT_AGENT.get("dead_until", 0.0):
        return None
    proc = INPUT_AGENT.get("proc")
    if proc is not None and proc.poll() is not None:
        _kill_proc_tree(proc)
        proc = None
        INPUT_AGENT["proc"] = None
        INPUT_AGENT["ready"] = False
    if proc is None:
        if not allow_spawn:
            return None
        bins = [agent_bin()]
        if bins[0] != "/system/bin/app_process32" and os.path.exists("/system/bin/app_process32"):
            bins.append("/system/bin/app_process32")
        last_err = ""
        for bpath in bins:
            err_info = {"last": "", "ready": False, "codec": ""}
            p_try = None
            try:
                p_try = subprocess.Popen(
                    _host_cmd([bpath, "/", "com.example.remote.ScreenAgent", "--input"]),
                    stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                    env=agent_env(apk), start_new_session=True, bufsize=0,
                )
                threading.Thread(target=_drain_stderr, args=(p_try.stderr, err_info), daemon=True).start()
                ready = _readline_fd(p_try.stdout.fileno(), 6.0)
                if ready == "READY":
                    if bpath == "/system/bin/app_process32" and not SCREEN_STATE.get("force_bin"):
                        SCREEN_STATE["force_bin"] = bpath
                    INPUT_AGENT["proc"] = p_try
                    INPUT_AGENT["ready"] = True
                    INPUT_AGENT["dead_until"] = 0.0
                    threading.Thread(target=_drain_input_stdout, args=(p_try,), daemon=True).start()
                    return p_try
                rc = p_try.poll()
                last_err = err_info.get("last") or ("input exit %s" % rc if rc is not None else "input READY timeout")
                _kill_proc_tree(p_try)
                if any(tok in last_err for tok in ("Exec format error", "dlopen failed", "CANNOT LINK EXECUTABLE")) or rc in (126, 127):
                    continue
                break
            except OSError as exc:
                last_err = str(exc)
                _kill_proc_tree(p_try)
        if last_err:
            SCREEN_STATE["last_err"] = last_err
        INPUT_AGENT["dead_until"] = time.time() + 2.0
        return None
    return proc


def _prewarm_input_agent():
    if INPUT_AGENT.get("ready") or INPUT_AGENT.get("spawning"):
        return
    if not screen_apk() or time.time() < INPUT_AGENT.get("dead_until", 0.0):
        return
    INPUT_AGENT["spawning"] = True

    def _boot():
        became_ready = False
        try:
            with INPUT_LOCK:
                became_ready = (_ensure_input_proc_locked(allow_spawn=True) is not None)
        finally:
            INPUT_AGENT["spawning"] = False
        if became_ready:
            _broadcast_ctrl_state(live_drag=True)

    threading.Thread(target=_boot, daemon=True).start()


def _send_via_input_agent(line, allow_spawn=True):
    if not screen_apk():
        return False
    with INPUT_LOCK:
        proc = _ensure_input_proc_locked(allow_spawn=allow_spawn)
        if proc is None:
            return False
        try:
            payload = line.encode("utf-8")
            os.write(proc.stdin.fileno(), payload)
            INPUT_AGENT["last_used"] = time.time()
            return True
        except OSError:
            _kill_proc_tree(proc)
            INPUT_AGENT["proc"] = None
            INPUT_AGENT["ready"] = False
            return False


def screen_input(key, d):
    term_check(key)
    term_touch(key)
    kind = str(d.get("type") or "")
    w, h, rot = _fast_dims()
    line, parsed = _format_agent_input_line(kind, w, h, d)
    if kind == "text" and not parsed:
        return {"ok": True, "w": w, "h": h, "rot": rot, "awake": screen_awake(force=False), "seconds_left": term_left(key)}

    # Instant non-blocking path (<1ms): persistent ScreenAgent --input daemon
    if kind in ("down", "move", "up"):
        used_agent = _send_via_input_agent(line, allow_spawn=(kind != "move"))
        if used_agent:
            return {"ok": True, "live_drag": True, "w": w, "h": h, "rot": rot,
                    "awake": SCREEN_STATE["awake"], "seconds_left": term_left(key)}
        if kind in ("down", "move"):
            _prewarm_input_agent()
            return {"ok": True, "live_drag": _can_live_drag(), "w": w, "h": h, "rot": rot,
                    "awake": SCREEN_STATE["awake"], "seconds_left": term_left(key)}
        px, py = parsed
        subprocess.run(_host_cmd(["/system/bin/input", "tap", str(px), str(py)]),
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=sys_env(), timeout=4)
        return {"ok": True, "live_drag": _can_live_drag(), "w": w, "h": h, "rot": rot,
                "awake": screen_awake(force=False), "seconds_left": term_left(key)}

    if kind == "key" and parsed[0] == "notif":
        env = sys_env()
        r = subprocess.run(_host_cmd(["/system/bin/cmd", "statusbar", "expand-notifications"]),
                           stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env, timeout=4)
        if r.returncode != 0:
            subprocess.run(_host_cmd(["/system/bin/input", "keyevent", "83"]),
                           stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env, timeout=4)
        return {"ok": True, "live_drag": _can_live_drag(), "w": w, "h": h, "rot": rot,
                "awake": screen_awake(force=True), "seconds_left": term_left(key)}

    if line and _send_via_input_agent(line, allow_spawn=True):
        if kind == "key" and parsed[0] == "power":
            SCREEN_STATE["awake_at"] = 0.0
            audit("remote screen key: power", "terminal")
        return {"ok": True, "live_drag": True, "w": w, "h": h, "rot": rot,
                "awake": screen_awake(force=(kind == "key")), "seconds_left": term_left(key)}

    # Legacy shell fallback (/system/bin/input)
    env = sys_env()
    if kind == "tap":
        px, py = parsed
        subprocess.run(_host_cmd(["/system/bin/input", "tap", str(px), str(py)]),
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env, timeout=4)
    elif kind == "swipe":
        px1, py1, px2, py2, ms = parsed
        subprocess.run(_host_cmd(["/system/bin/input", "swipe", str(px1), str(py1), str(px2), str(py2), str(ms)]),
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env, timeout=5)
    elif kind == "key":
        kname, code = parsed
        subprocess.run(_host_cmd(["/system/bin/input", "keyevent", code]),
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env, timeout=4)
        if kname == "power":
            SCREEN_STATE["awake_at"] = 0.0
            audit("remote screen key: power", "terminal")
    elif kind == "text":
        lines = parsed.split("\n")
        for idx, seg in enumerate(lines):
            clean_line = "".join(ch for ch in seg if 32 <= ord(ch) <= 126)
            if clean_line:
                encoded = clean_line.replace("%", "").replace(" ", "%s")
                if encoded:
                    subprocess.run(_host_cmd(["/system/bin/input", "text", encoded]),
                                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env, timeout=6)
            if idx < len(lines) - 1:
                subprocess.run(_host_cmd(["/system/bin/input", "keyevent", "66"]),
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env, timeout=4)
    return {"ok": True, "live_drag": _can_live_drag(), "w": w, "h": h, "rot": rot,
            "awake": screen_awake(force=(kind == "key")), "seconds_left": term_left(key)}


# ---------------------------------------------------------------- web page logins (File Browser)
# Every extra user also gets a File Browser login with the same password, limited to their folders.
# File Browser can't set read/write per folder, so permissions there are per user: read only, or read & write.

PERM_KEYS = ("admin", "execute", "create", "rename", "modify", "delete", "share", "download")
FBTOK = [""]


class FBError(Exception):
    pass


def fb_perm(kind):
    p = dict.fromkeys(PERM_KEYS, False)
    if kind in ("ro", "rw"):
        p["download"] = True
    if kind == "rw":
        p.update(create=True, rename=True, modify=True, delete=True)
    return p


def fb_backend():
    try:
        return open(cfg().get("backend_file", "")).read().strip()
    except OSError:
        return ""


def _fb_raw(method, path, body=None, token=""):
    c = cfg()
    hdr = {"Content-Type": "application/json"}
    if token:
        hdr["X-Auth"] = token
    try:
        conn = http.client.HTTPConnection("127.0.0.1", int(c.get("web_port", 8080)), timeout=6)
        conn.request(method, path, json.dumps(body) if body is not None else None, hdr)
        r = conn.getresponse()
        data = r.read().decode("utf-8", "replace")
        conn.close()
    except OSError as e:
        raise FBError("the web page isn't answering (%s)" % e)
    return r.status, data


def fb_login():
    c = cfg()
    api_user, api_pass = c.get("fb_user", ""), c.get("fb_pass", "")
    # Prefer fb_api.json when present (written on every classic File Browser restart).
    fb_api_file = os.path.join(DIR, "fb_api.json")
    api_rec = load_json(fb_api_file, None)
    if isinstance(api_rec, dict) and api_rec.get("user") and api_rec.get("pass"):
        api_user, api_pass = str(api_rec["user"]), str(api_rec["pass"])
    if not api_user or not api_pass:
        raise FBError("the web page's helper account isn't set up -- run: smb start")
    st, data = _fb_raw("POST", "/api/login", {"username": api_user, "password": api_pass})
    if st != 200:
        raise FBError("the web page refused the helper account (HTTP %d) -- run: smb start" % st)
    FBTOK[0] = data.strip()


def fb_call(method, path, body=None, retry=True):
    if not FBTOK[0]:
        fb_login()
    st, data = _fb_raw(method, path, body, FBTOK[0])
    if st in (401, 403) and retry:
        FBTOK[0] = ""
        return fb_call(method, path, body, False)
    return st, data


def fb_list():
    st, data = fb_call("GET", "/api/users")
    if st != 200:
        raise FBError("couldn't read the web page's users (HTTP %d)" % st)
    try:
        return json.loads(data)
    except ValueError:
        raise FBError("the web page gave an unreadable user list")


def fb_find(lst, name):
    return next((u for u in lst if str(u.get("username", "")).lower() == name.lower()), None)


def inside(p, root):
    return p == root or p.startswith(root.rstrip("/") + "/")


def web_kind(u):
    """'none' | 'ro' | 'rw' -- what the web page login may do."""
    if u.get("disabled"):
        return "none"
    if not u.get("folders"):
        if fb_backend() == "miniserve":
            return "rw"
        return "none"
    if fb_backend() == "miniserve":
        return "rw"
    m = u.get("web_rw") or "auto"
    if m in ("ro", "rw"):
        return m
    return "rw" if all(f.get("rw") for f in u["folders"]) else "ro"


def _effective_root():
    c = cfg()
    wd = c.get("web_dir") or ""
    if wd:
        ef = os.path.join(wd, "effective_root")
        try:
            er = open(ef, "r", encoding="utf-8", errors="ignore").readline().strip()
            if er and os.path.isdir(er):
                return os.path.normpath(er)
        except OSError:
            pass
    return os.path.normpath(c.get("web_root") or STORAGE)


def web_target(name, u, notes):
    """The folder (inside the web page's root) this login is confined to: its one folder, or a folder of links."""
    c = cfg()
    root = _effective_root()
    base = os.path.join(c.get("share_path") or STORAGE + "/emulated/0", ".a30s-web")
    folders = [] if u.get("disabled") else u.get("folders", [])
    usable = []
    for f in folders:
        if inside(f["path"], root):
            usable.append(f)
        else:
            notes.append("the web page can't show %s (outside %s)" % (f["path"], root))
    if len(usable) == 1:
        target = usable[0]["path"]
    else:
        target = os.path.join(base, name if usable else "_empty")
        os.makedirs(base, mode=0o755, exist_ok=True)
        os.makedirs(target, mode=0o755, exist_ok=True)
        try:
            os.chmod(base, 0o755)
            os.chmod(target, 0o755)
        except OSError:
            pass
        for n in os.listdir(target):
            p = os.path.join(target, n)
            if os.path.islink(p):
                os.remove(p)
        taken = set()
        for f in usable:
            nm, k = label(f["path"]), 2
            while nm.lower() in taken:
                nm, k = "%s%d" % (label(f["path"]), k), k + 1
            taken.add(nm.lower())
            os.symlink(f["path"], os.path.join(target, nm))
    if not inside(target, root):
        raise FBError("the web page's root (%s) doesn't contain %s" % (root, target))
    rel = os.path.relpath(target, root).replace(os.sep, "/")
    return "/" if rel == "." else "/" + rel


def _same_scope(a, b):
    return os.path.normpath("/" + str(a or "").strip("/")) == os.path.normpath("/" + str(b or "").strip("/"))


def fb_apply_rest(name, u, password=None):
    """Make this extra user's web login match the saved settings (via the web page's HTTP interface)."""
    notes = []
    if fb_backend() != "filebrowser":
        return []
    if os.path.exists(WEBOFF_FILE):
        fb_remove(name)
        return ["Extra web logins are switched off (the safety check failed)."]
    kind = web_kind(u)
    if kind == "none":
        fb_remove_rest(name)
        return []
    password = password or _get_extra_webpw(name)
    scope = web_target(name, u, notes)
    perm = fb_perm(kind)
    ex = fb_find(fb_list(), name)
    if ex is None:
        if not password:
            return notes + ["%s has no web login yet -- set a password to create it." % name]
        data = {"username": name, "password": password, "scope": scope, "locale": "en", "lockPassword": True,
                "viewMode": "mosaic", "hideDotfiles": True, "singleClick": False, "commands": [], "rules": [],
                "perm": perm, "sorting": {"by": "name", "asc": True}}
        st, body = fb_call("POST", "/api/users", {"what": "user", "which": [], "data": data})
        if st in (400, 422):
            st, body = fb_call("POST", "/api/users", {"what": "user", "which": ["all"], "data": data})
        if st in (400, 422):
            st, body = fb_call("POST", "/api/users", data)
        if st not in (200, 201):
            raise FBError("the web page wouldn't create the login for %s: %s" % (name, body.strip()[:150] or "HTTP %d" % st))
        ex = fb_find(fb_list(), name)
        if ex is None:
            raise FBError("created the web login for %s but can't find it again" % name)
    elif password:
        st, body = fb_call("PUT", "/api/users/%s" % ex["id"],
                           {"what": "user", "which": ["password"], "data": {"id": ex["id"], "password": password}})
        if st != 200:
            raise FBError("the web page wouldn't change the password of %s: %s" % (name, body.strip()[:150] or "HTTP %d" % st))
    st, body = fb_call("PUT", "/api/users/%s" % ex["id"],
                       {"what": "user", "which": ["scope", "perm"], "data": {"id": ex["id"], "scope": scope, "perm": perm}})
    if st != 200:
        st1, body1 = fb_call("PUT", "/api/users/%s" % ex["id"],
                             {"what": "user", "which": ["scope"], "data": {"id": ex["id"], "scope": scope}})
        st2, body2 = fb_call("PUT", "/api/users/%s" % ex["id"],
                             {"what": "user", "which": ["perm"], "data": {"id": ex["id"], "perm": perm}})
        if st1 != 200 or st2 != 200:
            raise FBError("the web page wouldn't set the folder/permissions of %s: %s" % (name, (body or body1 or body2).strip()[:150] or "HTTP %d" % st))
    now = fb_find(fb_list(), name) or {}
    now_perm = now.get("perm") or {}
    got = {k: bool(now_perm.get(k)) for k in PERM_KEYS if k in now_perm}
    want = {k: perm[k] for k in got}
    if not _same_scope(now.get("scope"), scope) or (got and got != want):
        raise FBError("the web page didn't keep the folder/permissions of %s (wanted %s, it has %s)"
                      % (name, scope, now.get("scope")))
    return notes


def fb_remove_rest(name):
    if fb_backend() != "filebrowser":
        return
    ex = fb_find(fb_list(), name)
    if ex is not None:
        st, body = fb_call("DELETE", "/api/users/%s" % ex["id"])
        if st not in (200, 204, 404):
            raise FBError("the web page wouldn't delete the login of %s (HTTP %d)" % (name, st))


# --- the other way in: File Browser's own command line (what this script already uses for the main login).
# It needs the web page stopped for a moment, so it is only the fallback when the HTTP interface refuses.
FBCLI = threading.RLock()


def fb_port_open():
    try:
        with socket.create_connection(("127.0.0.1", int(cfg().get("web_port", 8080))), timeout=0.5):
            return True
    except OSError:
        return False


def fb_env():
    c = cfg()
    e = dict(os.environ)
    if os.path.exists("/etc/alpine-release"):
        e.pop("LD_LIBRARY_PATH", None)
        e.pop("LD_PRELOAD", None)
        tmp = "/tmp"
    else:
        tmp = os.path.join(c["prefix"], "tmp")
        e["LD_LIBRARY_PATH"] = os.path.join(c["prefix"], "lib")
    wdir = c.get("web_dir") or DIR
    for d, mode in ((wdir, 0o755), (tmp, 0o1777)):
        try:
            os.makedirs(d, mode=mode, exist_ok=True)
            os.chmod(d, mode)
        except OSError:
            pass
    e.update(HOME=wdir, TMPDIR=tmp)
    return e


def fb_cli(*args):
    c = cfg()
    if not c.get("fb_bin") or not os.path.exists(c["fb_bin"]):
        raise FBError("File Browser's program wasn't found")
    return run([c["fb_bin"], "--database", c["fb_db"]] + list(args), env=fb_env())


def fb_stop():
    kill_name("filebrowser")
    for _ in range(24):
        if not fb_port_open():
            return
        time.sleep(0.25)
    kill_name("filebrowser", signal.SIGKILL)
    time.sleep(1)
    if fb_port_open():
        raise FBError("couldn't stop the web page for a moment to change its users")


def fb_start():
    _unlimit_fsize()
    c = cfg()
    with open(c.get("web_log") or os.devnull, "ab") as lg:
        p = subprocess.Popen([c["fb_bin"], "--database", c["fb_db"]], stdin=subprocess.DEVNULL, stdout=lg,
                             stderr=subprocess.STDOUT, start_new_session=True, env=fb_env())
    threading.Thread(target=p.wait, daemon=True).start()
    try:
        with open("/proc/%d/oom_score_adj" % p.pid, "w") as f:
            f.write("-500")
    except OSError:
        pass
    for _ in range(40):
        if fb_port_open():
            FBTOK[0] = ""
            return
        time.sleep(0.25)
    raise FBError("the web page didn't come back up after the change -- run: smb start")


def fb_flags(scope, perm, lock=True):
    f = ["--scope", scope] + ["--perm.%s=%s" % (k, "true" if perm[k] else "false") for k in PERM_KEYS]
    return f + (["--lockPassword=true"] if lock else [])


def fb_apply_cli(name, u, password=None):
    kind = web_kind(u)
    if kind == "none":
        fb_remove_cli(name)
        return []
    notes = []
    password = password or _get_extra_webpw(name)
    scope = web_target(name, u, notes)
    perm = fb_perm(kind)
    with FBCLI:
        fb_stop()
        try:
            out = ""
            for lock in (True, False):          # --lockPassword isn't known to very old versions
                fl = fb_flags(scope, perm, lock)
                out2 = ""
                if password:
                    ok, out = fb_cli("users", "add", name, password, *fl)
                    if not ok:
                        ok, out2 = fb_cli("users", "update", name, "--password", password, *fl)
                        out = out2 if "unknown flag" in out2 else (out if "unknown flag" in out else out2)
                else:
                    ok, out = fb_cli("users", "update", name, *fl)
                    if not ok and "unknown flag" not in out:
                        return notes + ["%s has no web login yet -- set a password to create it." % name]
                if ok:
                    return notes
                if "unknown flag" not in (out + "\n" + out2):
                    break
            raise FBError("File Browser's command line refused: %s" % out.strip()[:200])
        finally:
            fb_start()


def fb_remove_cli(name):
    with FBCLI:
        fb_stop()
        try:
            fb_cli("users", "rm", name)
        finally:
            fb_start()


def fb_apply(name, u, password=None):
    """Make this extra user's web login match the saved settings. Returns a list of warnings."""
    be = fb_backend()
    if be == "quantum":
        return qb_apply(name, u, password)
    if be == "miniserve":
        return ms_apply(name, u, password)
    if be != "filebrowser":
        return []
    try:
        return fb_apply_rest(name, u, password)
    except FBError as e:
        audit("web page HTTP interface failed for %s (%s) -- trying File Browser's command line" % (name, e), "web", "warn")
        try:
            return fb_apply_cli(name, u, password)
        except FBError as e2:
            raise FBError("%s | command line: %s" % (e, e2))


def fb_remove(name):
    """Delete this user's web login and its folder of links (the real folders are never touched)."""
    c = cfg()
    base = os.path.join(c.get("share_path") or STORAGE + "/emulated/0", ".a30s-web", name)
    if os.path.isdir(base) and not os.path.islink(base):
        shutil.rmtree(base, ignore_errors=True)
    be = fb_backend()
    if be == "quantum":
        return qb_remove(name)
    if be == "miniserve":
        return ms_remove(name)
    if be != "filebrowser":
        return []
    try:
        fb_remove_rest(name)
    except FBError as e:
        audit("web page HTTP interface failed deleting %s (%s) -- trying File Browser's command line" % (name, e), "web", "warn")
        fb_remove_cli(name)
    return []


def web_diag():
    """Prints exactly what the web page answers (used by the self-test when something is wrong)."""
    c = cfg()
    api_user, api_pass = c.get("fb_user", ""), c.get("fb_pass", "")
    api_rec = load_json(os.path.join(DIR, "fb_api.json"), None)
    if isinstance(api_rec, dict) and api_rec.get("user") and api_rec.get("pass"):
        api_user, api_pass = str(api_rec["user"]), str(api_rec["pass"])
    print("web page program: %r   File Browser binary: %s" % (fb_backend(), "found" if c.get("fb_bin") and os.path.exists(c["fb_bin"]) else "MISSING"))
    print("helper account: %s, its password is stored: %s" % (api_user or "(none)", "yes" if api_pass else "NO"))
    try:
        fb_login()
        print("helper login: ok")
        names = ", ".join(sorted(str(x.get("username")) for x in fb_list()))
        print("users on the web page: " + names)
    except FBError as e:
        print("helper login/list FAILED: %s" % e)
        return
    probe = {"username": "zzdiag", "password": "diagpass-123456", "scope": "/", "locale": "en", "lockPassword": True,
             "viewMode": "mosaic", "commands": [], "rules": [], "perm": fb_perm("ro"),
             "sorting": {"by": "name", "asc": True}}
    try:
        old = fb_find(fb_list(), "zzdiag")
        if old:
            fb_call("DELETE", "/api/users/%s" % old["id"])
        st, body = fb_call("POST", "/api/users", {"what": "user", "which": [], "data": probe})
        print("create a test user over HTTP: HTTP %d  %s" % (st, body.strip()[:160]))
        ex = fb_find(fb_list(), "zzdiag")
        if ex:
            st, body = _fb_raw("POST", "/api/login", {"username": "zzdiag", "password": "diagpass-123456"})
            print("log in as the test user: HTTP %d  %s" % (st, "token ok" if body.startswith("eyJ") else body.strip()[:120]))
            fb_call("DELETE", "/api/users/%s" % ex["id"])
    except FBError as e:
        print("test user over HTTP FAILED: %s" % e)


# ---------------------------------------------------------------- FileBrowser Quantum (when the web page is Quantum)
# Quantum keeps its folders ("sources") in a config file and its users in a database. Everything here is built only
# from what is documented: a config file, GET /health, POST /api/auth/login and POST /api/users. So whenever web users
# change, the config is rewritten, the user database is thrown away and Quantum starts again with every user created
# fresh from our own records. One hidden internal account (QB_API_USER) is used to create the real ones.
QB_FILE = os.path.join(DIR, "qb.json")             # what the script told us + a secret key + the internal account's password
QB_PASS_FILE = os.path.join(DIR, "qb-main.pass")   # the main login's password (private)
QB_WEBPW = os.path.join(DIR, "qb-webpw.json")      # the extra users' web passwords (private)
QB_FP = os.path.join(DIR, "qb.fingerprint")        # what Quantum was last started with (to skip needless restarts)
QB_API_USER = "a30s-api"
QBLOCK = threading.RLock()
MS_FILE = os.path.join(DIR, "ms.json")
MS_AUTH_FILE = os.path.join(DIR, "miniserve.auth")
MS_FP = os.path.join(DIR, "ms.fingerprint")
MSLOCK = threading.RLock()


def _save_extra_webpw(name, pw):
    if not name or not pw:
        return
    pws = load_json(QB_WEBPW, {})
    pws = pws if isinstance(pws, dict) else {}
    low = str(name).lower()
    for k in [k for k in pws if str(k).lower() == low and k != name]:
        del pws[k]
    pws[name] = pw
    write_atomic(QB_WEBPW, json.dumps(pws), 0o600)


def _get_extra_webpw(name):
    pws = load_json(QB_WEBPW, {})
    if not isinstance(pws, dict):
        return None
    if name in pws:
        return pws[name]
    low = str(name).lower()
    for k, v in pws.items():
        if str(k).lower() == low:
            return v
    return None


def _del_extra_webpw(name):
    pws = load_json(QB_WEBPW, {})
    if not isinstance(pws, dict):
        return
    low = str(name).lower()
    gone = [k for k in pws if str(k).lower() == low]
    if gone:
        for k in gone:
            del pws[k]
        write_atomic(QB_WEBPW, json.dumps(pws), 0o600)


def qb_settings():
    s = load_json(QB_FILE, None)
    if not s or not s.get("prefix") or not s.get("bin"):
        raise FBError("FileBrowser Quantum isn't set up yet -- run: smb start")
    return s


def qb_http(s, method, path, body=None, headers=None, timeout=10):
    """-> (http status or 0, text)"""
    req = urllib.request.Request("http://127.0.0.1:%d%s" % (int(s["port"]), path), method=method,
                                 data=None if body is None else json.dumps(body).encode(), headers=headers or {})
    if body is not None:
        req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "replace")
    except (OSError, ValueError) as e:
        return 0, str(e)


def qb_up(s):
    return qb_http(s, "GET", "/health", timeout=2)[0] == 200


def qb_login(s, user, pw):
    st, txt = qb_http(s, "POST", "/api/auth/login?username=" + urllib.parse.quote(user, safe=""), headers={"X-Password": pw})
    tok = txt.strip().strip('"')
    return tok if st == 200 and tok else None


def qb_ffmpeg_dir(prefix=""):
    """Return directory containing both executable ffmpeg and ffprobe, or empty string."""
    cands = []
    if os.path.exists("/etc/alpine-release"):
        cands += ["/usr/local/bin", "/usr/bin"]
    if prefix:
        cands.append(os.path.join(prefix, "bin"))
    if not os.path.exists("/etc/alpine-release"):
        cands += ["/usr/local/bin", "/usr/bin"]
    w = shutil.which("ffmpeg")
    if w:
        cands.append(os.path.dirname(os.path.realpath(w)))
    seen = set()
    for d in cands:
        if not d or d in seen:
            continue
        seen.add(d)
        ff = os.path.join(d, "ffmpeg")
        fp = os.path.join(d, "ffprobe")
        if os.path.isfile(ff) and os.access(ff, os.X_OK) and os.path.isfile(fp) and os.access(fp, os.X_OK):
            return d
    return ""


def qb_env(s):
    e = dict(os.environ)
    wdir = s.get("web_dir") or DIR
    if os.path.exists("/etc/alpine-release"):
        e.pop("LD_LIBRARY_PATH", None)
        e.pop("LD_PRELOAD", None)
        tmp = "/tmp"
        path = "/usr/local/bin:/usr/bin:/bin:" + os.path.join(s["prefix"], "bin") + os.pathsep + e.get("PATH", "")
    else:
        tmp = os.path.join(s["prefix"], "tmp")
        e["LD_LIBRARY_PATH"] = os.path.join(s["prefix"], "lib")
        path = os.path.join(s["prefix"], "bin") + os.pathsep + e.get("PATH", "")
    ffdir = qb_ffmpeg_dir(s.get("prefix") or "")
    if ffdir and ffdir not in path.split(os.pathsep):
        path = ffdir + os.pathsep + path
    for d, mode in ((wdir, 0o755), (tmp, 0o1777)):
        try:
            os.makedirs(d, mode=mode, exist_ok=True)
            os.chmod(d, mode)
        except OSError:
            pass
    e.update(HOME=wdir, TMPDIR=tmp, PATH=path, TZ="UTC", GOGC=e.get("GOGC") or "50")      # UTC timestamps + tighter Go GC for phone RAM
    return e


def _has_entries(path):
    try:
        return os.path.isdir(path) and bool(os.listdir(path))
    except OSError:
        return False


def _has_real_internal_entries(path):
    try:
        if not os.path.isdir(path):
            return False
        return any(n not in ("Android", "obb", ".nomedia") for n in os.listdir(path))
    except OSError:
        return False


def qb_main_paths(s):
    root = os.path.normpath(s.get("root") or STORAGE)
    cands = [
        os.path.normpath(s.get("share_path") or STORAGE + "/emulated/0"),
        STORAGE + "/emulated/0",
        "/mnt/pass_through/0/emulated/0",
        "/mnt/user/0/emulated/0",
        "/mnt/runtime/full/emulated/0",
        "/mnt/runtime/write/emulated/0",
        "/data/media/0",
        "/sdcard",
    ]
    if root == os.path.normpath(STORAGE):
        chosen = (
            next((p for p in cands if _has_real_internal_entries(p)), None)
            or next((p for p in cands if _has_entries(p)), None)
            or next((p for p in cands if os.path.isdir(p)), "")
        )
        paths = [chosen] if chosen else []
    else:
        chosen = (
            root if _has_real_internal_entries(root)
            else next((p for p in cands if _has_real_internal_entries(p)), None)
            or (root if os.path.isdir(root) else next((p for p in cands if os.path.isdir(p)), ""))
        )
        paths = [chosen] if chosen else []
    try:
        for sp in sd_paths():
            if sp not in paths:
                paths.append(sp)
    except OSError:
        pass
    return [p for p in paths if os.path.isdir(p)]


def qb_plan(notes):
    """-> (sources {path: name}, users [{name, password, admin, scopes [(source name, 'ro'|'rw')]}])"""
    s = qb_settings()
    root = os.path.normpath(s.get("root") or STORAGE)
    main = s["user"]
    try:
        mainpw = open(QB_PASS_FILE).read().split("\n")[0]
    except OSError:
        mainpw = ""
    if not mainpw:
        raise FBError("the main password for the web page isn't known yet -- run: smb start")
    sources, used, users = {}, set(), []

    def src(path):
        if path not in sources:
            base, name, n = label(path), label(path), 2
            while name.lower() in used:
                name, n = "%s%d" % (base, n), n + 1
            used.add(name.lower())
            sources[path] = name
        return sources[path]

    main_paths = qb_main_paths(s)
    if not main_paths:
        notes.append("WARNING: no readable internal or SD card storage folder was found inside the runtime")
    users.append({"name": main, "password": mainpw, "admin": True, "scopes": [(src(p), "rw") for p in main_paths]})
    if not os.path.exists(WEBOFF_FILE):
        pws = load_json(QB_WEBPW, {})
        pws = pws if isinstance(pws, dict) else {}
        db = load_db()
        for name in sorted(db, key=str.lower):
            if name in SELFTEST_USERS:
                continue
            kind = web_kind(db[name])
            if kind == "none":
                continue
            if name.lower() in (main.lower(), QB_API_USER):
                notes.append("%s: that name can't be used on the web page" % name)
                continue
            upw = _get_extra_webpw(name)
            if not upw:
                notes.append("%s has no web login yet -- set a password to create it." % name)
                continue
            sd_list = []
            try:
                sd_list = sd_paths()
            except OSError:
                pass
            scopes = []
            for f in db[name].get("folders", []):
                p = os.path.normpath(f["path"])
                in_root = inside(p, root) or any(inside(p, sp) for sp in sd_list)
                if not in_root:
                    notes.append("%s: the web page can't show %s (outside %s)" % (name, f["path"], root))
                elif not os.path.isdir(p):
                    notes.append("%s: the web page skipped %s (the folder isn't there)" % (name, f["path"]))
                else:
                    scopes.append((src(p), kind))
            if scopes:
                users.append({"name": name, "password": upw, "admin": False, "scopes": scopes})
    return sources, users


def qb_defaults(users):
    """Per-source default permissions, written into the config. Quantum falls back to them whenever a user's own
    permissions are left out (or ignored), and admins get full access on every source anyway. So each folder's
    default is what the extra users who reach it are allowed: read & write if they all may write, read-only
    otherwise (a mixed folder stays read-only, so a failure never gives anyone extra access)."""
    kinds = {}
    for u in users:
        if not u["admin"]:
            for n, k in u["scopes"]:
                kinds.setdefault(n, set()).add(k)
    return {n: ("rw" if kinds.get(n, {"rw"}) == {"rw"} else "ro") for u in users for n, _ in u["scopes"]}


def qb_config(s, sources, defaults, level):
    """level 2 = full + media subtitle extraction/ffmpegPath, 1 = full without integrations, 0 = bare minimal."""
    q = json.dumps
    c = ["http:", "  port: %d" % int(s["port"]), "server:", "  database:", "    path: %s" % q(s["db"])]
    if level >= 1:
        cache_dir = os.path.join(s.get("web_dir") or DIR, "cache")
        c += ["  cacheDir: %s" % q(cache_dir), "  logging:", "    - output: stdout", '      levels: "info|warning|error"']
    c += ["  sources:"]
    for path, name in sorted(sources.items(), key=lambda kv: kv[1].lower()):
        rw = defaults.get(name) == "rw"
        c += ["    - name: %s" % q(name), "      path: %s" % q(path), "      config:", "        defaultEnabled: false",
              "        defaultPermissions:", "          view: true", "          download: true",
              "          modify: %s" % q(rw).lower(), "          create: %s" % q(rw).lower(), "          delete: %s" % q(rw).lower()]
    if level >= 1:
        c += ["auth:", "  key: %s" % q(s["key"]), "  tokenExpirationHours: 168", "  methods:", "    password:",
              "      enabled: true", "      signup: false", "      minLength: 4",
              "      adminUsername: %s" % q(QB_API_USER), "      adminPassword: %s" % q(s["api_pass"]),
              "frontend:", "  name: %s" % q(s.get("title") or "RootSMB")]
        if level >= 2:
            c += ["integrations:", "  media:", "    extractEmbeddedSubtitles: true"]
            ffdir = qb_ffmpeg_dir(s.get("prefix") or "")
            if ffdir:
                c += ["    ffmpegPath: %s" % q(ffdir)]
    else:
        c += ["auth:", "  adminUsername: %s" % q(QB_API_USER), "  adminPassword: %s" % q(s["api_pass"]), "  key: %s" % q(s["key"])]
    return "\n".join(c) + "\n"


QB_PERMKEYS = ("view", "download", "modify", "create", "delete")


def qb_scope_perms(kind):
    return {k: (kind == "rw" or k in ("view", "download")) for k in QB_PERMKEYS}


def qb_user_perms(u):
    return {"admin": bool(u["admin"]), "api": False, "share": bool(u["admin"]), "realtime": False}


def qb_user_body(u, defaults):
    scopes = []
    for n, k in u["scopes"]:
        # Always send explicit per-scope permissions (with configured=True) so admin & rw users
        # keep upload/create/modify/delete rights even when another user shares the source read-only.
        scopes.append({"name": n, "scope": "/", "permissions": dict(qb_scope_perms(k), configured=True)})
    return {"which": [], "data": {"username": u["name"], "password": u["password"], "loginMethod": "password",
                                  "permissions": qb_user_perms(u), "scopes": scopes}}


def qb_auth(s, tok):
    return {"Authorization": "Bearer " + tok, "X-Password": s["api_pass"]}      # Quantum asks for the admin's password again


def qb_list_users(s, tok):
    st, txt = qb_http(s, "GET", "/api/users", headers=qb_auth(s, tok))
    if st != 200:
        return None
    try:
        data = json.loads(txt)
    except ValueError:
        return None
    if isinstance(data, dict):
        data = data.get("users") or data.get("data") or []
    return {str(x.get("username")): x for x in data if isinstance(x, dict)}


def _qb_find(have, name):
    if name in have:
        return have[name]
    low = name.lower()
    for k, v in have.items():
        if str(k).lower() == low:
            return v
    return None


def qb_check(have, users):
    """What Quantum actually stored, compared with what we asked for -> [(user, 'missing'|'admin'|'scopes')]"""
    bad = []
    for u in users:
        h = _qb_find(have, u["name"])
        if h is None:
            bad.append((u["name"], "missing"))
            continue
        if u["admin"] and not (h.get("permissions") or {}).get("admin"):
            bad.append((u["name"], "admin"))
        got = {x.get("name"): (x.get("permissions") or {}) for x in (h.get("scopes") or []) if isinstance(x, dict)}
        for n, k in u["scopes"]:
            want = qb_scope_perms(k)
            if n not in got or any(bool(got[n].get(f)) != want[f] for f in QB_PERMKEYS):
                bad.append((u["name"], "scopes"))
                break
    return bad


def qb_fix(s, tok, u, kinds, have=None):
    """Ask Quantum (PATCH/PUT, partial update) to fix what it didn't take. The field-name spelling and ID
    format differ between Quantum versions, so safe variants are tried, checking after each one."""
    rec = _qb_find(have or {}, u["name"]) or {}
    targets = []
    if rec.get("id") is not None:
        targets.append(urllib.parse.quote(str(rec["id"]), safe=""))
    targets.append(urllib.parse.quote(u["name"], safe=""))
    for kind in kinds:
        if kind == "admin":
            data, names = {"permissions": qb_user_perms(u)}, (["permissions"], ["Permissions"])
        elif kind == "scopes":
            data = {"scopes": [{"name": n, "scope": "/", "permissions": dict(qb_scope_perms(k), configured=True)} for n, k in u["scopes"]]}
            names = (["scopes"], ["Scopes"])
        else:
            continue
        fixed = False
        for target in targets:
            for method in ("PATCH", "PUT"):
                for which in names:
                    st, _ = qb_http(s, method, "/api/users/" + target, {"which": which, "data": data},
                                    headers=qb_auth(s, tok))
                    if st in (404, 405):
                        break
                    if kind not in {k for _, k in qb_check(qb_list_users(s, tok) or {}, [u])}:
                        fixed = True
                        break
                if fixed:
                    break
            if fixed:
                break


def qb_fingerprint(sources, users):
    return hashlib.sha256(json.dumps([sources, users], sort_keys=True).encode()).hexdigest()


SELFTEST_USERS = ("zz_test", "zz_test2")     # made and deleted by smb test: the SMB checks need them, the web page doesn't
QB_LOCKFILE = os.path.join(DIR, "qb.lock")


class QbFileLock:
    """Lock shared by every process that restarts Quantum (the admin page and the smb command): one at a time, so two
    restarts can never overlap and leave two copies running or none."""
    def __enter__(self):
        self.f = open(QB_LOCKFILE, "a")
        end = time.time() + 300
        while True:
            try:
                fcntl.flock(self.f, fcntl.LOCK_EX | fcntl.LOCK_NB)
                return self
            except OSError:
                if time.time() > end:
                    self.f.close()
                    raise FBError("another restart of the web page is taking too long")
                time.sleep(0.2)

    def __exit__(self, *a):
        try:
            fcntl.flock(self.f, fcntl.LOCK_UN)
        finally:
            self.f.close()


def proc_exists(name):
    """Is a process with exactly this name still running? (A process that has died but not been collected yet doesn't count.)"""
    for pid in os.listdir("/proc"):
        if not pid.isdigit() or int(pid) == os.getpid():
            continue
        try:
            with open("/proc/%s/comm" % pid) as f:
                if f.read().strip() != name:
                    continue
            with open("/proc/%s/stat" % pid) as f:
                if f.read().rsplit(")", 1)[1].split()[0] == "Z":
                    continue
            return True
        except (OSError, IndexError):
            continue
    return False


def qb_stop(s):
    kill_name("fbquantum")
    for _ in range(40):
        if not qb_up(s) and not proc_exists("fbquantum"):
            return
        time.sleep(0.15)
    kill_name("fbquantum", signal.SIGKILL)
    for _ in range(20):
        if not qb_up(s) and not proc_exists("fbquantum"):
            return
        time.sleep(0.15)
    raise FBError("couldn't stop the web page for a moment to change its users")


def qb_spawn(s, cfgfile, level, truncate):
    """Start Quantum with this config file and wait until it answers. True if it came up."""
    _unlimit_fsize()
    wdir = s.get("web_dir") or DIR
    for sub in ("cache", "tmp"):
        d = os.path.join(wdir, sub)
        try:
            os.makedirs(d, mode=0o755, exist_ok=True)
            os.chmod(d, 0o755)
            for fn in os.listdir(d):
                if fn.startswith("speed_test_") and fn.endswith(".tmp"):
                    try:
                        os.remove(os.path.join(d, fn))
                    except OSError:
                        pass
        except OSError:
            pass
    with open(s.get("log") or os.devnull, "wb" if truncate else "ab") as lg:
        lg.write(("\n== %s: starting FileBrowser Quantum (config level %d) ==\n" % (time.strftime("%H:%M:%S"), level)).encode())
        lg.flush()
        p = subprocess.Popen([s["bin"], "-c", cfgfile], cwd=wdir, stdin=subprocess.DEVNULL,
                             stdout=lg, stderr=subprocess.STDOUT, start_new_session=True, env=qb_env(s))
    threading.Thread(target=p.wait, daemon=True).start()
    try:                                       # root may lower the odds that Android kills it when memory runs low
        with open("/proc/%d/oom_score_adj" % p.pid, "w") as f:
            f.write("-500")
    except OSError:
        pass
    for _ in range(int(s.get("wait", 90)) * 5):
        time.sleep(0.2)
        if p.poll() is not None:
            return False
        if qb_up(s):
            return True
    p.kill()
    return False


def qb_promote(s, name, cfgfile, level):
    """Quantum's own command-line way to make a user an admin. It needs Quantum stopped, so: stop, promote, start."""
    qb_stop(s)
    try:
        r = subprocess.run([s["bin"], "user", "promote", name, "-c", cfgfile], cwd=s.get("web_dir") or DIR,
                           env=qb_env(s), capture_output=True, text=True, timeout=60)
        ok = r.returncode == 0
    except (OSError, subprocess.SubprocessError):
        ok = False
    if not qb_spawn(s, cfgfile, level, False):
        raise FBError("FileBrowser Quantum wouldn't start again after making %s an admin (smb logs web)" % name)
    return ok


def qb_run(s, sources, users, fresh=False):
    """Stop Quantum, start it again with these folders, create these users and check what Quantum really stored.
    Tries the config with extras first and the bare one if this Quantum version refuses it. Returns notes; raises
    FBError if it can't be done."""
    notes = []
    defaults = qb_defaults(users)
    with QBLOCK:
        qb_stop(s)
        for ext in (s["db"], s["db"] + "-wal", s["db"] + "-shm"):
            try:
                os.remove(ext)
            except OSError:
                pass
        cfgfile = os.path.join(s.get("web_dir") or DIR, "quantum.yaml")
        up, first, level = False, True, 2
        saved_level = int(s.get("level", 2))
        for level in [l for l in (2, 1, 0) if l <= saved_level]:
            write_atomic(cfgfile, qb_config(s, sources, defaults, level), 0o600)
            up = qb_spawn(s, cfgfile, level, fresh and first)
            first = False
            if up:
                if level != saved_level or "level" not in s:
                    s["level"] = level
                    write_atomic(QB_FILE, json.dumps(s, indent=1), 0o600)
                break
        if not up:
            raise FBError("FileBrowser Quantum wouldn't start (smb logs web)")
        tok = None
        for _ in range(50):
            tok = qb_login(s, QB_API_USER, s["api_pass"])
            if tok:
                break
            time.sleep(0.2)
        if not tok:
            raise FBError("FileBrowser Quantum is running but its internal login was refused (smb logs web)")
        for i, u in enumerate(users):
            body = qb_user_body(u, defaults)
            st, txt = qb_http(s, "POST", "/api/users", body, headers=qb_auth(s, tok))
            if st in (400, 422):
                alt = json.loads(json.dumps(body))
                alt["data"]["permissions"].pop("realtime", None)
                st, txt = qb_http(s, "POST", "/api/users", alt, headers=qb_auth(s, tok))
            if st in (400, 422):
                st, txt = qb_http(s, "POST", "/api/users", body["data"], headers=qb_auth(s, tok))
            if st not in (200, 201):
                msg = "%s: the web login wasn't created (HTTP %s: %s)" % (u["name"], st, txt.strip()[:120])
                if i == 0:
                    raise FBError(msg)
                notes.append(msg)
        # Quantum can quietly ignore permissions on create: read the users back, fix what's wrong
        have = qb_list_users(s, tok)
        if have is None:
            notes.append("couldn't read back Quantum's users to confirm their permissions")
        else:
            bad = [b for b in qb_check(have, users) if b[1] != "missing"]
            fixed = False
            for u in users:
                kinds = [k for n, k in bad if n == u["name"]]
                if kinds:
                    qb_fix(s, tok, u, kinds, have=have)
                    fixed = True
            if fixed:
                bad = [b for b in qb_check(qb_list_users(s, tok) or {}, users) if b[1] != "missing"]
            if (users[0]["name"], "admin") in bad:
                if qb_promote(s, users[0]["name"], cfgfile, level):
                    tok = qb_login(s, QB_API_USER, s["api_pass"]) or tok
                    bad = [b for b in qb_check(qb_list_users(s, tok) or {}, users) if b[1] != "missing"]
            for n, k in sorted(set(bad)):
                notes.append("%s: Quantum didn't take the %s permissions -- check them under Settings > User management" %
                             (n, "folder" if k == "scopes" else "admin"))
        write_atomic(QB_FP, qb_fingerprint(sources, users), 0o600)
    return notes


def qb_trim_log(limit=8 * 1024 * 1024, keep=2 * 1024 * 1024):
    """The web page's log would grow forever (every request is logged): when it gets big keep only the end."""
    try:
        path = cfg().get("web_log") or qb_settings().get("log")
        if not path or os.path.getsize(path) <= limit:
            return
        with open(path, "rb") as f:
            f.seek(-keep, os.SEEK_END)
            f.readline()
            tail = f.read()
        with open(path, "r+b") as f:        # the program writes in append mode, so it simply carries on at the new end
            f.truncate(0)
            f.write(tail)
            f.flush()
    except (FBError, OSError):
        pass


WEB_ACTIVE_SECS = 300      # someone counts as "connected" on the web page while they made a request this recently
# One request per line, e.g.:  2026/11/05 21:44:50 POST    | 200 | 192.0.2.10      | admin    | 2ms     | "/api/users"
WEB_LOG_RE = re.compile(r'^(\d{4})/(\d\d)/(\d\d) (\d\d):(\d\d):(\d\d) [A-Z]+\s*\| (\d{3}) \| (\S+)\s*\| (.+?)\s*\| \S+\s*\| "([^"]*)"')
ANSI_RE = re.compile(r"\x1b\[[0-9;]*m")


def web_sessions(window=WEB_ACTIVE_SECS):
    """Who is using the web page right now: [{name, ip, ago (seconds), hits}], newest first.
    None when the web page isn't FileBrowser Quantum (the others don't tell us). Quantum has no live connections to
    count, so this reads the end of its request log (each line has the user and the address)."""
    try:
        if fb_backend() != "quantum":
            return None
        qs = qb_settings()
        path, cutoff = qs.get("log"), int(qs.get("signout_at") or 0)
        with open(path, "rb") as f:
            f.seek(0, os.SEEK_END)
            f.seek(max(0, f.tell() - 400000))
            text = f.read().decode("utf-8", "replace")
        now, seen = time.time(), {}
        for line in text.splitlines():
            m = WEB_LOG_RE.match(ANSI_RE.sub("", line))
            if not m:
                continue
            y, mo, d, h, mi, sec, status, ip, user, req = m.groups()
            if int(status) >= 400 or user in ("", "N/A", QB_API_USER):
                continue
            if ip in ("127.0.0.1", "::1") and (req.startswith("/api/auth/") or req.split("?")[0] == "/api/users"):
                continue                        # the phone's own login test, not a person
            t = calendar.timegm((int(y), int(mo), int(d), int(h), int(mi), int(sec)))
            if now - t > window or t - now > 300 or t <= cutoff:       # too old / nonsense / before the last sign-out
                continue
            r = seen.setdefault((user, ip), {"name": user, "ip": ip, "ago": window, "hits": 0})
            r["hits"] += 1
            r["ago"] = max(0, min(r["ago"], int(now - t)))
        return sorted(seen.values(), key=lambda r: (r["ago"], r["name"].lower()))
    except Exception:                           # a log we can't read must never break the Connected tab
        return []


def web_signout():
    """Sign every web page visitor out. Quantum's logins are signed tokens (not live connections) and it can't cancel
    them one by one, so: replace the key they are signed with and restart Quantum -- every old token then stops
    working at once. Visitors can log straight back in with their password."""
    if fb_backend() != "quantum":
        raise ValueError("Signing visitors out only works with FileBrowser Quantum.")
    with QBLOCK:
        s = qb_settings()
        old_key, old_at = s.get("key"), s.get("signout_at")
        s["key"], s["signout_at"] = secrets.token_urlsafe(32), int(time.time())
        write_atomic(QB_FILE, json.dumps(s, indent=1), 0o600)
        try:
            qb_reload([], force=True)
        except FBError:
            s["key"], s["signout_at"] = old_key, old_at       # nothing changed: keep things as they were
            write_atomic(QB_FILE, json.dumps(s, indent=1), 0o600)
            raise
    audit("signed everyone out of the web page", "users")
    return {"ok": True, "msg": "Everyone is signed out of the web page"}


def qb_reload(notes, force=False):
    """Make Quantum match the saved users. Restarts it only when something actually changed."""
    if not force and os.path.exists(os.path.join(DIR, "stopped.web")):
        notes.append("Web page is stopped -- changes will apply when you start it.")
        return
    s = qb_settings()
    with QBLOCK, QbFileLock():
        if force:
            s["level"] = 2      # always retry full subtitle config on forced restart
        sources, users = qb_plan(notes)
        try:
            same = open(QB_FP).read() == qb_fingerprint(sources, users)
        except OSError:
            same = False
        if same and not force and qb_up(s):
            return
        notes.extend(qb_run(s, sources, users))


def qb_boot(a, pw):
    """smbadmin.py qb-start ...: called by the smb script on every start."""
    old = load_json(QB_FILE, {}) or {}
    web_dir = opt(a, "--web-dir")
    s = {"user": opt(a, "--user"), "port": int(opt(a, "--port", "8080")), "root": opt(a, "--root", STORAGE),
         "share_path": opt(a, "--share-path", STORAGE + "/emulated/0"), "prefix": opt(a, "--prefix"),
         "web_dir": web_dir, "log": opt(a, "--log"), "title": opt(a, "--title", "RootSMB"), "bin": opt(a, "--bin"),
         "db": os.path.join(web_dir or DIR, "quantum.sqlite"),
         "key": old.get("key") or secrets.token_urlsafe(32), "api_pass": old.get("api_pass") or secrets.token_urlsafe(24),
         "level": 2, "wait": int(old.get("wait", 90)),      # retried with full subtitle config on every smb start
         "signout_at": int(old.get("signout_at") or 0)}
    if not s["user"] or not s["prefix"] or not s["bin"] or not pw:
        raise FBError("qb-start needs --user, --prefix, --bin and the password on stdin")
    notes = []
    with QBLOCK, QbFileLock():
        write_atomic(QB_FILE, json.dumps(s, indent=1), 0o600)
        write_atomic(QB_PASS_FILE, pw + "\n", 0o600)
        sources, users = qb_plan(notes)
        notes.extend(qb_run(s, sources, users, fresh=True))
    try:
        ver = subprocess.run([s["bin"], "version"], capture_output=True, text=True, timeout=10, env=qb_env(s)).stdout.strip().splitlines()[0]
    except (OSError, subprocess.SubprocessError, IndexError):
        ver = ""
    name = ver if "uantum" in ver else "FileBrowser Quantum" + (" (%s)" % ver if ver else "")
    notes.append("-> %s is up on port %d (%d folder(s), %d login(s))." % (name[:60], s["port"], len(sources), len(users)))
    return notes


def qb_apply(name, u, password=None):
    notes = []
    with QBLOCK:
        if os.path.exists(WEBOFF_FILE):
            qb_reload(notes)
            return ["Extra web logins are switched off (the safety check failed)."]
        if password:
            _save_extra_webpw(name, password)
        qb_reload(notes)
    return [n for n in notes if n.split(" ")[0].rstrip(":") == name]


def qb_remove(name):
    with QBLOCK:
        _del_extra_webpw(name)
        qb_reload([])


def qb_set_main(name, new_name=None, pw=None):
    with QBLOCK:
        s = qb_settings()
        keep_user, keep_pw = s["user"], None
        try:
            keep_pw = open(QB_PASS_FILE).read()
        except OSError:
            pass
        if new_name and new_name != name:
            s["user"] = new_name
            write_atomic(QB_FILE, json.dumps(s, indent=1), 0o600)
        if pw:
            write_atomic(QB_PASS_FILE, pw + "\n", 0o600)
        try:
            qb_reload([], force=True)
        except FBError:
            s["user"] = keep_user
            write_atomic(QB_FILE, json.dumps(s, indent=1), 0o600)
            if keep_pw is not None:
                write_atomic(QB_PASS_FILE, keep_pw, 0o600)
            raise


# ---------------------------------------------------------------- miniserve multi-user sync (port 8080)

def ms_settings():
    s = load_json(MS_FILE, None)
    if not s or not s.get("bin"):
        raise FBError("miniserve isn't set up yet -- run: smb web start")
    return s


def ms_env(s):
    e = dict(os.environ)
    wdir = s.get("web_dir") or DIR
    if os.path.exists("/etc/alpine-release"):
        e.pop("LD_LIBRARY_PATH", None)
        e.pop("LD_PRELOAD", None)
        tmp = "/tmp"
    else:
        tmp = os.path.join(s.get("prefix") or "", "tmp")
        e["LD_LIBRARY_PATH"] = os.path.join(s.get("prefix") or "", "lib")
    for d, mode in ((wdir, 0o755), (tmp, 0o1777)):
        try:
            os.makedirs(d, mode=mode, exist_ok=True)
            os.chmod(d, mode)
        except OSError:
            pass
    e.update(HOME=wdir, TMPDIR=tmp)
    return e


def ms_up(s):
    try:
        with socket.create_connection(("127.0.0.1", int(s.get("port", 8080))), timeout=0.5):
            return True
    except OSError:
        return False


def ms_detect_caps(s):
    try:
        r = subprocess.run([s["bin"], "--help"], capture_output=True, text=True, timeout=6, env=ms_env(s))
        txt = (r.stdout or "") + "\n" + (r.stderr or "")
    except (OSError, subprocess.SubprocessError):
        txt = ""
    return {
        "use_auth_file": "--auth-file" in txt,
        "use_sha256": "sha256" in txt.lower(),
        "use_mkdir": "--mkdir" in txt,
        "use_overwrite": "--overwrite-files" in txt,
    }


def ms_supports_auth_file(s):
    return ms_detect_caps(s)["use_auth_file"]


def ms_format_auth(user, pw, use_sha256=True):
    """Format a miniserve auth entry. SHA-256 avoids breaking passwords that contain ':'."""
    if use_sha256:
        return "%s:sha256:%s" % (user, hashlib.sha256(pw.encode("utf-8")).hexdigest())
    return "%s:%s" % (user, pw)


def ms_auth_entries(s, notes=None):
    main_u = s.get("user") or ""
    main_p = ""
    try:
        if os.path.isfile(MAIN_USER_FILE):
            su = open(MAIN_USER_FILE, "r", encoding="utf-8", errors="ignore").readline().strip()
            if su:
                main_u = su
    except OSError:
        pass
    try:
        if os.path.isfile(MAIN_PASS_FILE):
            main_p = open(MAIN_PASS_FILE, "r", encoding="utf-8", errors="ignore").readline().rstrip("\r\n")
    except OSError:
        pass
    if not main_p:
        try:
            main_p = open(QB_PASS_FILE, "r", encoding="utf-8", errors="ignore").readline().rstrip("\r\n")
        except OSError:
            main_p = ""
    entries = []
    if main_u and main_p:
        entries.append((main_u, main_p))
    if not os.path.exists(WEBOFF_FILE):
        db = load_db()
        for name in sorted(db, key=str.lower):
            if name in SELFTEST_USERS:
                continue
            u = db[name]
            if web_kind(u) == "none":
                continue
            if name.lower() in (main_u.lower(), QB_API_USER):
                continue
            pw = _get_extra_webpw(name)
            if not pw or "\n" in pw or "\r" in pw:
                if notes is not None:
                    notes.append("%s has no web login yet -- set a password to create it." % name)
                continue
            entries.append((name, pw))
    return entries


def ms_stop(s):
    kill_name("miniserve")
    for _ in range(40):
        if not ms_up(s) and not proc_exists("miniserve"):
            return
        time.sleep(0.15)
    kill_name("miniserve", signal.SIGKILL)
    for _ in range(20):
        if not ms_up(s) and not proc_exists("miniserve"):
            return
        time.sleep(0.15)
    raise FBError("couldn't stop miniserve to update its users")


def ms_build_cmd(s, entries):
    use_sha256 = bool(s.get("use_sha256", False))
    cmd = [s["bin"], "--interfaces", "0.0.0.0", "--port", str(int(s.get("port", 8080))),
           "--title", str(s.get("title") or "RootSMB"), "--dirs-first"]
    if s.get("use_mkdir"):
        cmd.append("--mkdir")
    if s.get("use_overwrite"):
        cmd.append("--overwrite-files")
    if s.get("use_auth_file"):
        write_atomic(MS_AUTH_FILE, "".join(ms_format_auth(u, p, use_sha256) + "\n" for u, p in entries), 0o600)
        cmd += ["--auth-file", MS_AUTH_FILE]
    else:
        for u, p in entries:
            cmd += ["--auth", ms_format_auth(u, p, use_sha256)]
    # Keep --upload-files immediately before "--" so optional upload-dir parsing never consumes another flag.
    cmd += ["--upload-files", "--", str(s.get("root") or STORAGE)]
    return cmd


def ms_fingerprint(s, entries):
    caps = [bool(s.get(k)) for k in ("use_auth_file", "use_sha256", "use_mkdir", "use_overwrite")]
    return hashlib.sha256(json.dumps([s.get("root"), s.get("port"), s.get("title"), caps, entries], sort_keys=True).encode()).hexdigest()


def ms_run(s, entries):
    fp = ms_fingerprint(s, entries)
    cmd = ms_build_cmd(s, entries)
    _unlimit_fsize()
    with MSLOCK:
        ms_stop(s)
        with open(s.get("log") or os.devnull, "ab") as lg:
            lg.write(("\n== %s: starting miniserve (%d login(s)) ==\n" % (time.strftime("%H:%M:%S"), len(entries))).encode())
            lg.flush()
            p = subprocess.Popen(cmd, cwd=s.get("web_dir") or DIR, stdin=subprocess.DEVNULL,
                                 stdout=lg, stderr=subprocess.STDOUT, start_new_session=True, env=ms_env(s))
        threading.Thread(target=p.wait, daemon=True).start()
        try:
            with open("/proc/%d/oom_score_adj" % p.pid, "w") as f:
                f.write("-500")
        except OSError:
            pass
        for _ in range(66):
            if p.poll() is not None:
                raise FBError("miniserve exited early (check: smb logs web)")
            if ms_up(s):
                write_atomic(MS_FP, fp, 0o600)
                return
            time.sleep(0.15)
        p.kill()
        raise FBError("miniserve didn't start on port %s (check: smb logs web)" % s.get("port", 8080))


def ms_reload(notes, force=False):
    if not force and os.path.exists(os.path.join(DIR, "stopped.web")):
        notes.append("Web page is stopped -- changes will apply when you start it.")
        return
    s = ms_settings()
    if "use_mkdir" not in s or "use_sha256" not in s:
        s.update(ms_detect_caps(s))
        write_atomic(MS_FILE, json.dumps(s, indent=1), 0o600)
    with MSLOCK:
        entries = ms_auth_entries(s, notes)
        fp = ms_fingerprint(s, entries)
        try:
            same = open(MS_FP).read().strip() == fp
        except OSError:
            same = False
        if same and not force and ms_up(s):
            return
        try:
            ms_run(s, entries)
        except FBError:
            if s.get("use_sha256") or s.get("use_mkdir") or s.get("use_overwrite"):
                s["use_sha256"] = False
                s["use_mkdir"] = False
                s["use_overwrite"] = False
                write_atomic(MS_FILE, json.dumps(s, indent=1), 0o600)
                ms_run(s, entries)
            else:
                raise


def ms_boot(a, pw):
    web_dir = opt(a, "--web-dir")
    s = {
        "user": opt(a, "--user"),
        "port": int(opt(a, "--port", "8080")),
        "root": opt(a, "--root", STORAGE),
        "title": opt(a, "--title", "RootSMB"),
        "bin": opt(a, "--bin"),
        "prefix": opt(a, "--prefix"),
        "web_dir": web_dir,
        "log": opt(a, "--log"),
    }
    if not s["user"] or not s["bin"] or not pw:
        raise FBError("ms-start needs --user, --bin and the password on stdin")
    s.update(ms_detect_caps(s))
    notes = []
    with MSLOCK:
        write_atomic(MS_FILE, json.dumps(s, indent=1), 0o600)
        write_atomic(QB_PASS_FILE, pw + "\n", 0o600)
        entries = ms_auth_entries(s, notes)
        try:
            ms_run(s, entries)
        except FBError:
            # Compatibility fallback if an older miniserve rejects sha256/--mkdir/--overwrite-files.
            if s.get("use_sha256") or s.get("use_mkdir") or s.get("use_overwrite"):
                s["use_sha256"] = False
                s["use_mkdir"] = False
                s["use_overwrite"] = False
                write_atomic(MS_FILE, json.dumps(s, indent=1), 0o600)
                ms_run(s, entries)
            else:
                raise
    return notes + ["-> miniserve is up on port %d (%d login(s))." % (s["port"], len(entries))]


def ms_apply(name, u, password=None):
    notes = []
    with MSLOCK:
        if os.path.exists(WEBOFF_FILE):
            ms_reload(notes)
            return ["Extra web logins are switched off (the safety check failed)."] + notes
        if password:
            _save_extra_webpw(name, password)
        ms_reload(notes)
    return notes


def ms_remove(name):
    notes = []
    with MSLOCK:
        _del_extra_webpw(name)
        ms_reload(notes)
    return notes


def ms_set_main(name, new_name=None, pw=None):
    with MSLOCK:
        s = ms_settings()
        keep_user = s["user"]
        if new_name and new_name != name:
            s["user"] = new_name
            write_atomic(MS_FILE, json.dumps(s, indent=1), 0o600)
        if pw:
            write_atomic(QB_PASS_FILE, pw + "\n", 0o600)
        try:
            ms_reload([], force=True)
        except FBError:
            s["user"] = keep_user
            write_atomic(MS_FILE, json.dumps(s, indent=1), 0o600)
            raise


# ================================================================ movies that browsers can't play (new in v22, HLS & max-quality in v61, upload/auth fixes in v62): smb movies check|convert|status|stop
# A browser plays a movie with its own built-in player, so a file only works if that browser knows how it is packed.
# Every browser knows MP4 + H.264 picture + AAC (or MP3) sound. Anything else (MKV/AVI wrappers, H.265/HEVC, Dolby or DTS
# sound, 10-bit, or HLS .m3u8 segmented video directories) plays in VLC or downloaders but not directly as a single file everywhere.
# "smb movies check" finds those files and HLS streams and "smb movies convert" makes a universal high-quality copy next to
# each one ("Movie.mkv" -> "Movie.web.mp4" or "Folder/index.m3u8" -> "Folder/Folder.web.mp4"). Originals are never touched.
# Whenever picture and/or sound are already compatible it uses lossless -c copy (zero quality loss).
MOVIE_EXT = (".mkv", ".mp4", ".m4v", ".mov", ".avi", ".wmv", ".flv", ".ts", ".m2ts", ".mts", ".mpg", ".mpeg", ".vob",
             ".webm", ".3gp", ".divx", ".asf", ".ogv")
HLS_EXT = (".m3u8", ".m3u")
GENERIC_HLS_STEMS = {"index", "playlist", "master", "main", "stream", "video", "chunklist", "manifest"}
SEG_CAND_EXT = (".m4s", ".ts", ".aac", ".m4a", ".mts", ".m2ts")
WEB_SUFFIX = ".web.mp4"
GOOD_AUDIO = ("aac", "mp3")
MV_QUALITY_MODES = ("highest", "balanced")
MV_STATUS = os.path.join(DIR, "movies.json")
MV_PLAN = os.path.join(DIR, "movies.plan.json")
MV_LOG = os.path.join(DIR, "movies.log")
MV_LOCK = os.path.join(DIR, "movies.lock")
MV_ORDER = {"remux": 0, "audio": 1, "convert": 2}
MV_LABEL = {"ok": "OK", "remux": "RE-WRAP", "audio": "FIX SOUND", "convert": "RE-ENCODE", "broken": "UNREADABLE"}
VNAMES = {"hevc": "H.265 (HEVC)", "mpeg4": "MPEG-4/DivX/Xvid", "msmpeg4v3": "old DivX", "msmpeg4v2": "old DivX", "msmpeg4v1": "old DivX",
          "wmv1": "Windows Media", "wmv2": "Windows Media", "wmv3": "Windows Media", "vc1": "Windows Media (VC-1)",
          "mpeg2video": "MPEG-2", "mpeg1video": "MPEG-1", "vp9": "VP9", "vp8": "VP8", "av1": "AV1", "h263": "H.263",
          "mjpeg": "Motion JPEG", "theora": "Theora", "flv1": "Flash video", "prores": "ProRes", "dnxhd": "DNxHD"}
ANAMES = {"ac3": "Dolby AC3", "eac3": "Dolby Digital Plus", "dts": "DTS", "truehd": "Dolby TrueHD", "flac": "FLAC",
          "opus": "Opus", "vorbis": "Vorbis", "wmav2": "Windows Media", "wmav1": "Windows Media", "wmapro": "Windows Media",
          "mp2": "MP2", "alac": "Apple Lossless"}
_MV_FILTERS_CACHE = {}


def mv_tool(prefix, name):
    if os.path.exists("/etc/alpine-release"):
        found = shutil.which(name)
        if found:
            return found
    p = os.path.join(prefix or "", "bin", name)
    return p if (prefix and os.path.exists(p)) else (shutil.which(name) or name)


def mv_env(prefix):
    e = dict(os.environ)
    if os.path.exists("/etc/alpine-release"):
        e.pop("LD_LIBRARY_PATH", None)
        e.pop("LD_PRELOAD", None)
        e.setdefault("TMPDIR", "/tmp")
        if prefix:
            e["PATH"] = "/usr/local/bin:/usr/bin:/bin:" + os.path.join(prefix, "bin") + os.pathsep + e.get("PATH", "")
        return e
    if prefix:
        lib = os.path.join(prefix, "lib")
        e["LD_LIBRARY_PATH"] = lib + (os.pathsep + e["LD_LIBRARY_PATH"] if e.get("LD_LIBRARY_PATH") else "")
        e["PATH"] = os.path.join(prefix, "bin") + os.pathsep + e.get("PATH", "")
        if os.path.isdir(os.path.join(prefix, "tmp")):
            e.setdefault("TMPDIR", os.path.join(prefix, "tmp"))
    return e


def _mv_has_zscale(prefix):
    if prefix in _MV_FILTERS_CACHE:
        return _MV_FILTERS_CACHE[prefix]
    ok = False
    try:
        r = subprocess.run([mv_tool(prefix, "ffmpeg"), "-hide_banner", "-filters"],
                           capture_output=True, text=True, timeout=15, env=mv_env(prefix))
        txt = r.stdout or ""
        ok = bool(re.search(r"\bzscale\b", txt) and re.search(r"\btonemap\b", txt))
    except (OSError, subprocess.SubprocessError):
        ok = False
    _MV_FILTERS_CACHE[prefix] = ok
    return ok


def _mv_nat_key(s):
    return [int(x) if x.isdigit() else x.lower() for x in re.split(r"(\d+)", str(s or ""))]


def mv_web_path(src):
    d = os.path.dirname(src)
    stem, ext = os.path.splitext(os.path.basename(src))
    low_ext = ext.lower()
    if low_ext in HLS_EXT or (low_ext == ".mp4" and stem.lower().startswith("init")):
        parent_name = os.path.basename(d)
        if (stem.lower() in GENERIC_HLS_STEMS or stem.lower().startswith("init")) and parent_name and parent_name not in ("0", "emulated", "storage"):
            return os.path.join(d, parent_name + WEB_SUFFIX)
    return os.path.join(d, stem + WEB_SUFFIX)


def mv_has_web_copy(src):
    return os.path.exists(mv_web_path(src)) or os.path.exists(os.path.splitext(src)[0] + WEB_SUFFIX)


def _mv_is_orphan_fmp4_dir(dirpath, files=None):
    if files is None:
        try:
            files = sorted(os.listdir(dirpath))
        except OSError:
            return False, None, []
    inits = sorted((f for f in files if f.lower().startswith("init") and f.lower().endswith(".mp4")), key=_mv_nat_key)
    m4s = sorted((f for f in files if f.lower().endswith(".m4s") and not f.startswith(".")), key=_mv_nat_key)
    has_m3u8 = any(f.lower().endswith(HLS_EXT) and not f.startswith(".") for f in files)
    if not has_m3u8 and inits and len(m4s) >= 2:
        return True, os.path.join(dirpath, inits[0]), [os.path.join(dirpath, x) for x in m4s]
    return False, None, []


def _mv_hls_attr(line, key):
    m = re.search(r'(?:^|[,\s:])' + re.escape(key) + r'="([^"]*)"', line)
    if m:
        return m.group(1)
    m = re.search(r'(?:^|[,\s:])' + re.escape(key) + r'=([^,\s]*)', line)
    return m.group(1) if m else ""


def _mv_build_local_index(base_dir):
    by_exact, by_lower = {}, {}
    try:
        for root, dirs, files in os.walk(base_dir):
            rel_depth = os.path.relpath(root, base_dir)
            depth = 0 if rel_depth == "." else rel_depth.count(os.sep) + 1
            if depth >= 2:
                dirs[:] = []
            dirs[:] = sorted(d for d in dirs if not d.startswith("."))
            for f in files:
                if f.startswith("."):
                    continue
                fp = os.path.realpath(os.path.join(root, f))
                by_exact.setdefault(f, fp)
                by_lower.setdefault(f.lower(), fp)
    except OSError:
        pass
    return by_exact, by_lower


def _mv_resolve_local_file(base_dir, ref, local_index=None):
    raw = str(ref or "").strip().strip('"').strip("'")
    if not raw or raw.startswith("data:"):
        return None
    clean = urllib.parse.urlsplit(raw).path if "://" in raw else raw.split("?", 1)[0].split("#", 1)[0]
    clean = urllib.parse.unquote(clean).replace("\\", "/").strip()
    if not clean:
        return None
    cands = []
    if not os.path.isabs(clean):
        cands.append(os.path.join(base_dir, clean))
    elif clean.startswith(STORAGE) or inside(clean, base_dir):
        cands.append(clean)
    bn = os.path.basename(clean.rstrip("/"))
    if bn:
        cands.append(os.path.join(base_dir, bn))
        if local_index:
            exact, low = local_index
            if bn in exact:
                cands.append(exact[bn])
            elif bn.lower() in low:
                cands.append(low[bn.lower()])
    for c in cands:
        try:
            rp = os.path.realpath(c)
            if os.path.isfile(rp):
                return rp
        except OSError:
            pass
    return None


def _mv_plan_json_hints(base_dir, local_index):
    hints = {}
    pjson = os.path.join(base_dir, "plan.json")
    if not os.path.isfile(pjson):
        return hints
    try:
        data = json.load(open(pjson, errors="replace"))
    except (OSError, ValueError):
        return hints

    def walk_obj(obj):
        if isinstance(obj, dict):
            u = obj.get("url") or obj.get("uri") or obj.get("src")
            f = obj.get("file") or obj.get("filename") or obj.get("name") or obj.get("path") or obj.get("dest")
            if isinstance(u, str) and isinstance(f, str):
                rp = _mv_resolve_local_file(base_dir, f, local_index)
                if rp:
                    hints[u.strip()] = rp
            for v in obj.values():
                walk_obj(v)
        elif isinstance(obj, list):
            for v in obj:
                walk_obj(v)

    walk_obj(data)
    return hints


def mv_hls_inspect(path, _seen=None):
    """Parse an HLS playlist (or orphan init+m4s folder) into resolved local paths, total bytes, and metadata."""
    real = os.path.realpath(path)
    base_dir = os.path.dirname(real)
    seen = set(_seen or ())
    seen.add(real)
    out = {"kind": "hls", "path": path, "resolved_lines": None, "audio_lines": None, "audio_files": set(),
           "all_files": set(), "child_playlists": set(), "seg_files": [], "init_file": None, "is_fmp4": False,
           "is_ts": False, "audio_is_ts": False, "byterange": False, "discontinuity": False,
           "encrypted": False, "drm": False, "total_bytes": 0, "seg_count": 0, "duration": 0.0,
           "error": ""}
    if not path.lower().endswith(HLS_EXT):
        is_orph, init_p, m4s_list = _mv_is_orphan_fmp4_dir(base_dir)
        if not is_orph or os.path.realpath(init_p) != real:
            out["error"] = "not an HLS playlist"
            return out
        init_rp = os.path.realpath(init_p)
        seg_rps = [os.path.realpath(x) for x in m4s_list]
        lines = ["#EXTM3U", "#EXT-X-VERSION:7", "#EXT-X-TARGETDURATION:10", "#EXT-X-MEDIA-SEQUENCE:0",
                 "#EXT-X-PLAYLIST-TYPE:VOD", '#EXT-X-MAP:URI="%s"' % init_rp]
        for sp in seg_rps:
            lines.extend(["#EXTINF:6.0,", sp])
        lines.append("#EXT-X-ENDLIST")
        all_f = {init_rp} | set(seg_rps)
        out.update(resolved_lines=lines, all_files=all_f, seg_files=seg_rps, init_file=init_rp,
                   is_fmp4=True, seg_count=len(seg_rps),
                   total_bytes=sum(os.path.getsize(x) for x in all_f if os.path.isfile(x)))
        return out

    try:
        raw_txt = open(real, "r", encoding="utf-8-sig", errors="replace").read()
    except OSError as e:
        out["error"] = "couldn't read playlist (%s)" % e
        return out
    lines = [ln.strip() for ln in raw_txt.replace("\r\n", "\n").replace("\r", "\n").split("\n") if ln.strip()]
    local_index = _mv_build_local_index(base_dir)

    # Master playlist: pick highest resolution / highest bandwidth local variant + matching audio playlist.
    if any(ln.startswith("#EXT-X-STREAM-INF") for ln in lines):
        audio_tracks = []
        variants = []
        i = 0
        while i < len(lines):
            ln = lines[i]
            if ln.startswith("#EXT-X-MEDIA:"):
                if _mv_hls_attr(ln, "TYPE").upper() == "AUDIO":
                    auri = _mv_hls_attr(ln, "URI")
                    arp = _mv_resolve_local_file(base_dir, auri, local_index) if auri else None
                    if arp:
                        out["child_playlists"].add(arp)
                    audio_tracks.append({
                        "group": _mv_hls_attr(ln, "GROUP-ID"),
                        "default": _mv_hls_attr(ln, "DEFAULT").upper() == "YES",
                        "auto": _mv_hls_attr(ln, "AUTOSELECT").upper() == "YES",
                        "path": arp,
                    })
            elif ln.startswith("#EXT-X-STREAM-INF:"):
                res_s = _mv_hls_attr(ln, "RESOLUTION")
                pixels = 0
                if "x" in res_s.lower():
                    try:
                        rw, rh = res_s.lower().split("x", 1)
                        pixels = int(rw) * int(rh)
                    except ValueError:
                        pixels = 0
                try:
                    bw = int(_mv_hls_attr(ln, "BANDWIDTH") or 0)
                except ValueError:
                    bw = 0
                agrp = _mv_hls_attr(ln, "AUDIO")
                j = i + 1
                while j < len(lines) and lines[j].startswith("#"):
                    j += 1
                if j < len(lines):
                    vrp = _mv_resolve_local_file(base_dir, lines[j], local_index)
                    if vrp:
                        out["child_playlists"].add(vrp)
                    variants.append({"pixels": pixels, "bw": bw, "audio": agrp, "path": vrp})
                i = j
            i += 1
        local_vars = [v for v in variants if v["path"] and v["path"] not in seen]
        if not local_vars:
            out["error"] = "HLS master playlist has no downloaded stream files"
            return out
        local_vars.sort(key=lambda v: (v["pixels"], v["bw"]), reverse=True)
        best = local_vars[0]
        child = mv_hls_inspect(best["path"], seen)
        child["child_playlists"].update(out["child_playlists"])
        child["child_playlists"].add(best["path"])
        child["path"] = path
        if best["audio"]:
            atr = [t for t in audio_tracks if t["group"] == best["audio"] and t["path"] and t["path"] not in seen]
            atr.sort(key=lambda t: (t["default"], t["auto"]), reverse=True)
            if atr:
                ach = mv_hls_inspect(atr[0]["path"], seen)
                child["child_playlists"].add(atr[0]["path"])
                if not ach["error"] and ach["resolved_lines"]:
                    child["audio_lines"] = ach["resolved_lines"]
                    child["audio_is_ts"] = bool(ach.get("is_ts"))
                    child["all_files"].update(ach["all_files"])
                    child["total_bytes"] = sum(os.path.getsize(x) for x in child["all_files"] if os.path.isfile(x))
        return child

    hints = _mv_plan_json_hints(base_dir, local_index)
    out_lines = []
    seg_entries = []
    inits_seen = []
    cur_dur = 0.0
    total_dur = 0.0
    has_endlist = False
    for ln in lines:
        if ln.startswith("#EXT-X-ENDLIST"):
            has_endlist = True
            out_lines.append(ln)
            continue
        if ln.startswith("#EXTINF:"):
            try:
                cur_dur = float(ln.split(":", 1)[1].split(",", 1)[0].strip())
            except ValueError:
                cur_dur = 0.0
            total_dur += max(0.0, cur_dur)
            out_lines.append(ln)
            continue
        if ln.startswith("#EXT-X-KEY:"):
            meth = _mv_hls_attr(ln, "METHOD").upper()
            if meth.startswith("SAMPLE-AES") or meth in ("FAIRPLAY", "WIDEVINE", "PLAYREADY"):
                out["drm"] = True
                out["error"] = "DRM-protected HLS stream cannot be converted"
                return out
            if meth and meth != "NONE":
                out["encrypted"] = True
                kuri = _mv_hls_attr(ln, "URI")
                if kuri and not kuri.startswith("data:"):
                    krp = hints.get(kuri) or _mv_resolve_local_file(base_dir, kuri, local_index)
                    if not krp:
                        out["error"] = "missing HLS decryption key file"
                        return out
                    out["all_files"].add(krp)
                    ln = re.sub(r'URI="[^"]*"', lambda _m, _p=krp: 'URI="%s"' % _p, ln, count=1)
            out_lines.append(ln)
            continue
        if ln.startswith("#EXT-X-MAP:"):
            muri = _mv_hls_attr(ln, "URI")
            mrp = hints.get(muri) or _mv_resolve_local_file(base_dir, muri, local_index)
            if not mrp:
                inits = sorted((os.path.realpath(os.path.join(base_dir, f)) for f in os.listdir(base_dir)
                                if f.lower().startswith("init") and f.lower().endswith(".mp4")), key=_mv_nat_key) if os.path.isdir(base_dir) else []
                if len(inits) == 1:
                    mrp = inits[0]
            if not mrp:
                out["error"] = "missing HLS init file (%s)" % (os.path.basename(muri) or "init.mp4")
                return out
            out["all_files"].add(mrp)
            inits_seen.append(mrp)
            if 'URI="' in ln:
                ln = re.sub(r'URI="[^"]*"', lambda _m, _p=mrp: 'URI="%s"' % _p, ln, count=1)
            else:
                ln = re.sub(r'URI=[^,\s]*', lambda _m, _p=mrp: 'URI="%s"' % _p, ln, count=1)
            out_lines.append(ln)
            continue
        if ln.startswith("#EXT-X-BYTERANGE:"):
            out["byterange"] = True
            out_lines.append(ln)
            continue
        if ln.startswith("#EXT-X-DISCONTINUITY"):
            out["discontinuity"] = True
            out_lines.append(ln)
            continue
        if ln.startswith("#"):
            out_lines.append(ln)
            continue
        rp = hints.get(ln) or _mv_resolve_local_file(base_dir, ln, local_index)
        seg_entries.append([len(out_lines), ln, rp])
        out_lines.append(rp or ln)

    if not seg_entries:
        out["error"] = "no video segments listed in HLS playlist"
        return out

    missing = [e for e in seg_entries if not e[2]]
    if missing:
        try:
            local_segs = sorted(
                (os.path.realpath(os.path.join(base_dir, f)) for f in os.listdir(base_dir)
                 if not f.startswith(".") and not f.lower().startswith("init")
                 and not f.lower().endswith(WEB_SUFFIX)
                 and f.lower().endswith(SEG_CAND_EXT + (".mp4",))),
                key=_mv_nat_key,
            )
        except OSError:
            local_segs = []
        if len(local_segs) == len(seg_entries):
            for idx, e in enumerate(seg_entries):
                e[2] = local_segs[idx]
                out_lines[e[0]] = local_segs[idx]
            missing = []
    if missing:
        out["error"] = "incomplete HLS download (%d of %d segments missing)" % (len(missing), len(seg_entries))
        return out

    if not has_endlist:
        out_lines.append("#EXT-X-ENDLIST")

    seg_files = [e[2] for e in seg_entries]
    out["all_files"].add(real)
    out["all_files"].update(seg_files)
    out["resolved_lines"] = out_lines
    out["seg_files"] = seg_files
    out["seg_count"] = len(seg_files)
    out["duration"] = total_dur
    out["init_file"] = inits_seen[0] if len(set(inits_seen)) == 1 else None
    out["is_fmp4"] = bool(inits_seen) or any(s.lower().endswith(".m4s") for s in seg_files[:5])
    out["is_ts"] = (not out["is_fmp4"]) and any(s.lower().endswith((".ts", ".aac", ".mts", ".m2ts")) for s in seg_files[:5])
    out["audio_is_ts"] = out["is_ts"]
    out["total_bytes"] = sum(os.path.getsize(x) for x in out["all_files"] if os.path.isfile(x))
    return out


class _MvTmpM3u8:
    def __init__(self, hls):
        self.hls = hls
        self.files = []
        self.main_path = None
        self.audio_path = None

    def __enter__(self):
        os.makedirs(DIR, exist_ok=True)
        with tempfile.NamedTemporaryFile("w", prefix=".mv_hls_v_", suffix=".m3u8", dir=DIR, delete=False, encoding="utf-8") as f:
            f.write("\n".join(self.hls["resolved_lines"]) + "\n")
            self.main_path = f.name
            self.files.append(f.name)
        if self.hls.get("audio_lines"):
            with tempfile.NamedTemporaryFile("w", prefix=".mv_hls_a_", suffix=".m3u8", dir=DIR, delete=False, encoding="utf-8") as af:
                af.write("\n".join(self.hls["audio_lines"]) + "\n")
                self.audio_path = af.name
                self.files.append(af.name)
        return self

    def __exit__(self, *a):
        for fp in self.files:
            try:
                os.remove(fp)
            except OSError:
                pass


def _mv_fmp4_pipe_probe(prefix, hls):
    init_f = hls.get("init_file")
    segs = hls.get("seg_files") or []
    if not init_f or not segs or hls.get("encrypted"):
        raise ValueError("HLS playlist unreadable")
    sample = [init_f] + segs[:2]
    cmd = [mv_tool(prefix, "ffprobe"), "-v", "error", "-print_format", "json", "-show_format", "-show_streams", "-f", "mp4", "pipe:0"]
    p = subprocess.Popen(cmd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, env=mv_env(prefix))
    try:
        for fp in sample:
            with open(fp, "rb") as rf:
                while True:
                    buf = rf.read(131072)
                    if not buf:
                        break
                    p.stdin.write(buf)
        p.stdin.close()
    except (OSError, BrokenPipeError):
        pass
    out_b, err_b = p.communicate(timeout=60)
    if p.returncode != 0 or not out_b.strip():
        raise ValueError((err_b.decode(errors="replace").strip().splitlines() or ["ffprobe couldn't read fMP4 HLS"])[-1][:120])
    return json.loads(out_b.decode(errors="replace"))


def mv_probe(prefix, path, hls=None):
    is_hls = bool(hls and hls.get("kind") == "hls") or path.lower().endswith(HLS_EXT)
    if is_hls:
        hls = hls or mv_hls_inspect(path)
        if hls.get("error"):
            raise ValueError(hls["error"])
        with _MvTmpM3u8(hls) as tmps:
            cmd = [mv_tool(prefix, "ffprobe"), "-v", "error", "-allowed_extensions", "ALL",
                   "-protocol_whitelist", "file,crypto,data", "-print_format", "json", "-show_format", "-show_streams", tmps.main_path]
            try:
                r = subprocess.run(cmd, capture_output=True, text=True, timeout=120, env=mv_env(prefix))
            except (OSError, subprocess.SubprocessError) as e:
                raise ValueError("ffprobe couldn't run (%s)" % e)
            if r.returncode != 0 or not r.stdout.strip():
                if hls.get("is_fmp4") and hls.get("init_file") and not hls.get("encrypted"):
                    hls["fmp4_pipe_preferred"] = True
                    return _mv_fmp4_pipe_probe(prefix, hls)
                msg = (r.stderr.strip().splitlines() or ["ffprobe couldn't read HLS"])[-1]
                raise ValueError(msg[:120])
            try:
                info = json.loads(r.stdout)
            except ValueError:
                raise ValueError("ffprobe gave an unreadable answer")
            if tmps.audio_path:
                try:
                    ar = subprocess.run(
                        [mv_tool(prefix, "ffprobe"), "-v", "error", "-allowed_extensions", "ALL",
                         "-protocol_whitelist", "file,crypto,data", "-print_format", "json", "-show_streams", tmps.audio_path],
                        capture_output=True, text=True, timeout=60, env=mv_env(prefix),
                    )
                    if ar.returncode == 0 and ar.stdout.strip():
                        aj = json.loads(ar.stdout)
                        for s in (aj.get("streams") or []):
                            if s.get("codec_type") == "audio":
                                s["from_audio_input"] = True
                                info.setdefault("streams", []).append(s)
                except (OSError, subprocess.SubprocessError, ValueError):
                    pass
            return info
    try:
        r = subprocess.run([mv_tool(prefix, "ffprobe"), "-v", "error", "-print_format", "json", "-show_format", "-show_streams", path],
                           capture_output=True, text=True, timeout=120, env=mv_env(prefix))
    except (OSError, subprocess.SubprocessError) as e:
        raise ValueError("ffprobe couldn't run (%s)" % e)
    if r.returncode != 0 or not r.stdout.strip():
        msg = (r.stderr.strip().splitlines() or ["ffprobe couldn't read it"])[-1]
        raise ValueError((msg.split(": ", 1)[1] if msg.startswith(path + ": ") else msg)[:120])
    try:
        return json.loads(r.stdout)
    except ValueError:
        raise ValueError("ffprobe gave an unreadable answer")


def _mv_parse_fps(rate_str):
    s = str(rate_str or "").strip()
    if "/" in s:
        try:
            num, den = s.split("/", 1)
            d = float(den)
            return float(num) / d if d > 0 else 0.0
        except (ValueError, ZeroDivisionError):
            return 0.0
    try:
        return float(s)
    except ValueError:
        return 0.0


def mv_classify(path, info, hls=None):
    """What does a browser/device need from this file or HLS stream? -> dict with action, why, and stream metadata."""
    ext = os.path.splitext(path)[1].lower()
    is_hls = bool(hls and hls.get("kind") == "hls") or ext in HLS_EXT
    fmt = (info.get("format") or {}).get("format_name", "") or ""
    streams = info.get("streams") or []
    vids = [s for s in streams if s.get("codec_type") == "video" and not (s.get("disposition") or {}).get("attached_pic")]
    auds = [s for s in streams if s.get("codec_type") == "audio"]
    try:
        dur = float((info.get("format") or {}).get("duration") or 0)
    except (TypeError, ValueError):
        dur = 0.0
    if dur <= 0 and vids:
        try:
            dur = float(vids[0].get("duration") or 0)
        except (TypeError, ValueError):
            dur = 0.0
    if dur <= 0 and hls:
        dur = float(hls.get("duration") or 0)
    if not vids:
        return {"action": "broken", "why": "there is no picture in it", "duration": dur}
    v = vids[0]
    a = next((s for s in auds if (s.get("disposition") or {}).get("default")), auds[0] if auds else None)
    vc, pix, prof = v.get("codec_name") or "?", v.get("pix_fmt") or "", v.get("profile") or ""
    ac = (a.get("codec_name") or "?") if a else ""
    try:
        ch = int((a or {}).get("channels") or 2)
    except (TypeError, ValueError):
        ch = 2
    try:
        sr = int((a or {}).get("sample_rate") or 48000)
    except (TypeError, ValueError):
        sr = 48000
    vord = 0
    aord = 0
    if a and not a.get("from_audio_input"):
        same_in_auds = [s for s in auds if not s.get("from_audio_input")]
        try:
            aord = same_in_auds.index(a)
        except ValueError:
            aord = 0
    w = int(v.get("width") or 0)
    h = int(v.get("height") or 0)
    fps = _mv_parse_fps(v.get("avg_frame_rate") or v.get("r_frame_rate"))
    fo = (v.get("field_order") or "").lower()
    interlaced = fo in ("tt", "bb", "tb", "bt")
    ctrc = (v.get("color_transfer") or "").lower()
    cpri = (v.get("color_primaries") or "").lower()
    csp = (v.get("color_space") or "").lower()
    crng = (v.get("color_range") or "").lower()
    hdr = ctrc in ("smpte2084", "arib-std-b67") or "10" in pix or "12" in pix
    is_ts = bool(hls.get("is_ts")) if is_hls else (ext in (".ts", ".m2ts", ".mts", ".aac"))
    audio_is_ts = bool(hls.get("audio_is_ts", is_ts)) if is_hls else is_ts
    is_fmp4 = bool(hls.get("is_fmp4")) if is_hls else False
    out = {
        "video": vc, "audio": ac or "none", "duration": dur, "width": w, "height": h, "fps": fps,
        "channels": ch, "sample_rate": sr, "interlaced": interlaced, "hdr": hdr,
        "color_primaries": cpri, "color_transfer": ctrc, "color_space": csp, "color_range": crng,
        "vindex": v.get("index", 0), "aindex": a.get("index") if a else None, "vord": vord, "aord": aord,
        "has_separate_audio": bool(a and a.get("from_audio_input")),
        "kind": "hls" if is_hls else "file", "is_ts": is_ts, "audio_is_ts": audio_is_ts, "is_fmp4": is_fmp4,
        "segments": hls.get("seg_count", 0) if hls else 0,
    }
    h264_ok = vc == "h264" and pix in ("yuv420p", "yuvj420p") and not any(x in prof for x in ("10", "4:2:2", "4:4:4", "Predictive", "Intra"))
    audio_ok = a is None or ac in GOOD_AUDIO
    aname = "uncompressed" if ac.startswith("pcm") else ANAMES.get(ac, ac.upper() or "this kind of")
    seg_note = ("%d segments" % hls["seg_count"]) if (hls and hls.get("seg_count")) else "segmented"
    if not is_hls and ext == ".webm" and vc in ("vp8", "vp9") and (a is None or ac in ("opus", "vorbis")):
        out.update(action="ok", why="WebM: plays in most browsers")
    elif h264_ok and audio_ok:
        if not is_hls and ext in (".mp4", ".m4v") and "mp4" in fmt.split(","):
            out.update(action="ok", why="plays everywhere")
        elif is_hls:
            out.update(action="remux", why="HLS (%s) -> single MP4 (zero quality loss)" % seg_note)
        else:
            out.update(action="remux", why="the %s wrapper isn't understood by browsers (zero quality loss)" % (ext.lstrip(".").upper() or "file"))
    elif h264_ok:
        out.update(action="audio", why=("%s sound in HLS (%s) -> high-rate AAC (picture untouched)" % (aname, seg_note)) if is_hls else ("%s sound isn't played by browsers (picture untouched)" % aname))
    else:
        if vc != "h264":
            n = VNAMES.get(vc, vc.upper())
            why = ("%s HLS (%s)" % (n, seg_note)) if is_hls else ("%s picture: %s" % (n, "only some devices play it" if vc in ("hevc", "vp9", "av1") else "needs H.264 conversion"))
        else:
            why = ("H.264 in a non-standard form (%s %s)" % (pix or "?", prof or "")).strip()
        out.update(action="convert", why=why)
    return out


def mv_hm(sec):
    sec = int(sec or 0)
    return "%d:%02d" % (sec // 3600, sec % 3600 // 60)


def mv_gb(n):
    return "%.1f GB" % (n / 1e9) if n >= 1e9 else "%d MB" % (n // 1000000)


def mv_files(folder):
    """Every movie file or HLS segmented video under folder (skipping hidden/Android dirs, our .web.mp4 copies, and HLS chunks)."""
    skip_paths = set()
    for root, dirs, files in os.walk(folder):
        dirs[:] = sorted(d for d in dirs if not d.startswith(".") and d not in ("Android", "lost+found"))
        sorted_files = sorted(f for f in files if not f.startswith("."))
        hls_files = [f for f in sorted_files if f.lower().endswith(HLS_EXT)]
        if hls_files:
            # Inspect master playlists first so their variant/audio .m3u8 files enter skip_paths cleanly.
            masters, others = [], []
            for f in hls_files:
                fp = os.path.join(root, f)
                try:
                    head = open(fp, "r", encoding="utf-8-sig", errors="replace").read(4096)
                except OSError:
                    head = ""
                (masters if "#EXT-X-STREAM-INF" in head else others).append(fp)
            for fp in masters + others:
                rp = os.path.realpath(fp)
                if rp in skip_paths:
                    continue
                hls = mv_hls_inspect(fp)
                skip_paths.update(hls.get("child_playlists") or ())
                skip_paths.update(hls.get("all_files") or ())
                yield fp
            for f in sorted_files:
                low = f.lower()
                if low.endswith(".m4s") or (low.startswith("init") and low.endswith(".mp4")):
                    skip_paths.add(os.path.realpath(os.path.join(root, f)))
        else:
            is_orph, init_p, m4s_list = _mv_is_orphan_fmp4_dir(root, sorted_files)
            if is_orph and init_p:
                skip_paths.add(os.path.realpath(init_p))
                for mp in m4s_list:
                    skip_paths.add(os.path.realpath(mp))
                for f in sorted_files:
                    if f.lower().startswith("init") and f.lower().endswith(".mp4"):
                        skip_paths.add(os.path.realpath(os.path.join(root, f)))
                yield init_p
        for f in sorted_files:
            low = f.lower()
            if not low.endswith(MOVIE_EXT) or low.endswith(WEB_SUFFIX):
                continue
            fp = os.path.join(root, f)
            if os.path.realpath(fp) in skip_paths:
                continue
            yield fp


def mv_scan(prefix, folder, tell=None):
    items = []
    for p in mv_files(folder):
        hls = mv_hls_inspect(p) if (p.lower().endswith(HLS_EXT) or os.path.basename(p).lower().startswith("init")) else None
        if hls and hls.get("kind") == "hls" and not p.lower().endswith(HLS_EXT):
            # Confirm orphan init*.mp4 marker vs ordinary file named init*.mp4
            is_orph, _, _ = _mv_is_orphan_fmp4_dir(os.path.dirname(p))
            if not is_orph:
                hls = None
        try:
            sz = hls["total_bytes"] if (hls and hls.get("total_bytes")) else os.path.getsize(p)
            it = {"path": p, "size": sz, "out_path": mv_web_path(p)}
        except OSError:
            continue
        it["web_copy"] = mv_has_web_copy(p)
        try:
            it.update(mv_classify(p, mv_probe(prefix, p, hls=hls), hls=hls))
        except (ValueError, KeyError) as e:
            it.update(action="broken", why="couldn't be read (%s)" % e,
                      kind="hls" if hls else "file", segments=(hls or {}).get("seg_count", 0))
        items.append(it)
        if tell:
            tell(len(items))
    return items


def mv_folder(p):
    if not p:
        raise ValueError("Tell me which folder, for example:  smb movies check /storage/emulated/0/Movies")
    real = os.path.realpath(p)
    if not os.path.isdir(real):
        raise ValueError("%s isn't a folder" % p)
    if os.path.normpath(real) == os.path.normpath(STORAGE):
        raise ValueError("Pick a folder inside the phone's storage (for example %s/emulated/0/Movies), not %s itself" % (STORAGE, STORAGE))
    if not inside(real, STORAGE):
        raise ValueError("The folder must be inside the phone's storage (%s)" % STORAGE)
    return real


def mv_args(rest):
    o = {"prefix": "", "default": "", "only": "remux,audio,convert", "quality": "highest", "json": False, "all": False, "dry": False}
    folder, i = "", 0
    while i < len(rest):
        x = rest[i]
        if x in ("--prefix", "--only", "--default", "--quality"):
            if i + 1 >= len(rest):
                raise ValueError("%s needs a value" % x)
            o[x[2:]] = rest[i + 1]
            i += 2
            continue
        if x == "--json":
            o["json"] = True
        elif x == "--all":
            o["all"] = True
        elif x in ("--dry-run", "--dry"):
            o["dry"] = True
        elif x.startswith("--"):
            raise ValueError("I don't know the option %s" % x)
        elif not folder:
            folder = x
        else:
            raise ValueError("Only one folder at a time")
        i += 1
    only = [w for w in o["only"].split(",") if w]
    if not only or any(w not in MV_ORDER for w in only):
        raise ValueError("--only can list: remux, audio, convert (separated by commas)")
    o["only"] = only
    if o["quality"] not in MV_QUALITY_MODES:
        raise ValueError("--quality must be: highest or balanced")
    return folder, o


def mv_running():
    f = open(MV_LOCK, "a")
    try:
        fcntl.flock(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
        return False
    except OSError:
        return True
    finally:
        f.close()


def mv_status_read():
    try:
        with open(MV_STATUS) as f:
            return json.load(f)
    except (OSError, ValueError):
        return None


def mv_summary(items):
    c = {k: 0 for k in MV_LABEL}
    secs = 0.0
    for it in items:
        c[it["action"]] += 1
        if it["action"] == "convert":
            secs += it.get("duration") or 0
    return c, secs


def mv_check(prefix, folder, o):
    items = mv_scan(prefix, folder)
    if o["json"]:
        print(json.dumps(items))
        return 0
    print("Looked at %d movie(s) in %s\n" % (len(items), folder))
    todo = [i for i in items if i["action"] != "ok" and not i["web_copy"]]
    todo.sort(key=lambda i: (MV_ORDER.get(i["action"], 3), i["path"]))
    base = folder.rstrip("/") + "/"
    if todo:
        print("These need conversion to play on every device:")
        for it in todo:
            print("  %-10s %s  (%s%s)\n             %s" % (MV_LABEL[it["action"]], it["path"][len(base):] if it["path"].startswith(base) else it["path"],
                  mv_gb(it["size"]), ", " + mv_hm(it.get("duration")) + " h" if it.get("duration") else "", it["why"]))
        print()
    fine = [i for i in items if i["action"] == "ok" and not i["web_copy"]]
    withweb = [i for i in items if i["web_copy"]]
    if o["all"] and fine:
        print("These are fine:")
        for it in fine:
            print("  OK         %s" % (it["path"][len(base):] if it["path"].startswith(base) else it["path"]))
        print()
    c, secs = mv_summary(todo)
    doable = c["remux"] + c["audio"] + c["convert"]
    print("Fine as they are: %d%s" % (len(fine), "" if o["all"] or not fine else "   (add --all to list them)"))
    if withweb:
        print("Already have a web copy (%s): %d" % (WEB_SUFFIX, len(withweb)))
    if doable:
        parts = []
        if c["remux"]:
            parts.append("%d to re-wrap (seconds each, zero loss)" % c["remux"])
        if c["audio"]:
            parts.append("%d to fix the sound (picture untouched)" % c["audio"])
        if c["convert"]:
            parts.append("%d to re-encode at full resolution / highest quality (%s of video)" % (c["convert"], mv_hm(secs) + " h"))
        print("Need work: %d  ->  %s" % (doable, ", ".join(parts)))
    if c["broken"]:
        print("Unreadable: %d (damaged, missing segments, or encrypted)" % c["broken"])
    if doable:
        print("\nTo make universal copies of them (originals stay untouched):  smb movies convert %s" % folder)
    elif not c["broken"] or not todo:
        print("\nNothing to do: every movie here already plays on every device or has a web copy.")
    return 0


def mv_plan_cmd(item, prefix, action, threads, quality="highest", input_override=None, audio_override=None, pipe_fmp4=False):
    src = input_override or item["path"]
    final = item.get("out_path") or mv_web_path(item["path"])
    q = quality if quality in MV_QUALITY_MODES else "highest"
    is_hls_in = (not pipe_fmp4) and (bool(input_override) or str(src).lower().endswith(HLS_EXT))
    cmd = [mv_tool(prefix, "ffmpeg"), "-hide_banner", "-nostdin", "-y", "-fflags", "+genpts"]
    if pipe_fmp4:
        cmd += ["-f", "mp4", "-i", "pipe:0"]
    else:
        if is_hls_in:
            cmd += ["-allowed_extensions", "ALL", "-protocol_whitelist", "file,crypto,data"]
        cmd += ["-i", src]
        if audio_override:
            cmd += ["-allowed_extensions", "ALL", "-protocol_whitelist", "file,crypto,data", "-i", audio_override]
    if audio_override:
        cmd += ["-map", "0:v:0", "-map", "1:a:0"]
    elif pipe_fmp4:
        cmd += ["-map", "0:v:0", "-map", "0:a:0?"]
    else:
        cmd += ["-map", "0:v:%d" % int(item.get("vord") or 0)]
        if item.get("aindex") is not None:
            cmd += ["-map", "0:a:%d" % int(item.get("aord") or 0)]
    cmd += ["-map_metadata", "0", "-sn", "-dn"]
    is_ts_adts = bool(item.get("audio_is_ts", item.get("is_ts"))) and item.get("audio") == "aac"
    ch = int(item.get("channels") or 2)
    ac_out = "1" if ch == 1 else "2"
    sr_in = int(item.get("sample_rate") or 48000)
    sr_out = "44100" if sr_in == 44100 else "48000"
    abps = "320k" if q == "highest" else "256k"

    if action == "remux":
        cmd += ["-c", "copy", "-avoid_negative_ts", "make_zero"]
        if is_ts_adts:
            cmd += ["-bsf:a", "aac_adtstoasc"]
    elif action == "audio":
        cmd += ["-c:v", "copy", "-c:a", "aac", "-b:a", abps, "-ac", ac_out, "-ar", sr_out, "-avoid_negative_ts", "make_zero"]
    else:
        w = int(item.get("width") or 0)
        h = int(item.get("height") or 0)
        fps = float(item.get("fps") or 0)
        lvl = "5.2" if ((w > 1920 or h > 1080) and fps > 32) else ("5.1" if (w > 1920 or h > 1080) else "4.2")
        crf = "16" if q == "highest" else "19"
        preset = "medium" if q == "highest" else "fast"
        vf = []
        if item.get("interlaced"):
            vf.append("yadif=0:-1:0")
        tone_mapped = False
        if item.get("hdr") and _mv_has_zscale(prefix):
            vf.append("zscale=t=linear:npl=100,format=gbrpf32le,zscale=p=bt709,tonemap=tonemap=hable:desat=0,zscale=t=bt709:m=bt709:r=tv")
            tone_mapped = True
        if w <= 0 or h <= 0 or (w % 2 != 0) or (h % 2 != 0):
            vf.append("scale=trunc(iw/2)*2:trunc(ih/2)*2")
        if vf:
            cmd += ["-vf", ",".join(vf)]
        cmd += ["-c:v", "libx264", "-preset", preset, "-crf", crf, "-pix_fmt", "yuv420p",
                "-profile:v", "high", "-level", lvl, "-threads", str(threads)]
        if tone_mapped:
            cmd += ["-color_primaries", "bt709", "-color_trc", "bt709", "-colorspace", "bt709", "-color_range", "tv"]
        else:
            valid_c = {"bt709", "bt470bg", "smpte170m", "smpte240m", "bt2020nc", "bt2020", "bt470m"}
            if (item.get("color_primaries") or "") in valid_c:
                cmd += ["-color_primaries", item["color_primaries"]]
            if (item.get("color_transfer") or "") in valid_c:
                cmd += ["-color_trc", item["color_transfer"]]
            if (item.get("color_space") or "") in valid_c:
                cmd += ["-colorspace", item["color_space"]]
            if (item.get("color_range") or "") in ("tv", "pc", "mpeg", "jpeg"):
                cmd += ["-color_range", item["color_range"]]
        if item.get("audio") in GOOD_AUDIO:
            cmd += ["-c:a", "copy"]
            if is_ts_adts:
                cmd += ["-bsf:a", "aac_adtstoasc"]
        else:
            cmd += ["-c:a", "aac", "-b:a", abps, "-ac", ac_out, "-ar", sr_out]
    cmd += ["-movflags", "+faststart", "-progress", "pipe:1", "-nostats", "-f", "mp4", final + ".part"]
    return cmd, final


def mv_write_status(st):
    st["updated"] = time.time()
    write_atomic(MV_STATUS, json.dumps(st))


def mv_launch(prefix, folder, todo, quality="highest"):
    """Start the background converter for these scanned items (the same worker for the smb command and the admin page)."""
    if mv_running():
        raise ValueError("A conversion is already running -- see it with:  smb movies status   (stop it with:  smb movies stop)")
    q = quality if quality in MV_QUALITY_MODES else "highest"
    write_atomic(MV_PLAN, json.dumps({"folder": folder, "prefix": prefix, "quality": q, "items": todo}))
    try:
        os.remove(MV_STATUS)
    except OSError:
        pass
    log = open(MV_LOG, "ab")
    p = subprocess.Popen([sys.executable, os.path.abspath(sys.argv[0]), "movies", "worker"], stdin=subprocess.DEVNULL, stdout=log, stderr=log,
                         start_new_session=True, env=mv_env(prefix))
    threading.Thread(target=p.wait, daemon=True).start()        # collect it when it ends (the admin page runs for days)
    for _ in range(40):
        time.sleep(0.25)
        st = mv_status_read()
        if st and st.get("worker_pid"):
            return
    raise ValueError("The converter didn't start -- look at the end of:  %s" % MV_LOG)


def mv_convert(prefix, folder, o):
    items = mv_scan(prefix, folder)
    todo = [i for i in items if i["action"] in o["only"] and not i["web_copy"]]
    todo.sort(key=lambda i: (MV_ORDER[i["action"]], i["size"]))
    c, secs = mv_summary(todo)
    if not todo:
        print("Nothing to convert in %s (everything plays already, has a web copy, or isn't in --only)." % folder)
        return 0
    q = o.get("quality", "highest")
    print("%d movie(s) to convert (%s quality): %d re-wrap, %d fix sound, %d re-encode (%s h of video)." % (
        len(todo), q, c["remux"], c["audio"], c["convert"], mv_hm(secs)))
    for it in todo[:12]:
        tag = MV_LABEL[it["action"]] + (" HLS" if it.get("kind") == "hls" else "")
        rel = os.path.basename(it.get("out_path") or mv_web_path(it["path"]))
        print("  %-13s %s -> %s" % (tag, os.path.basename(it["path"]), rel))
    if len(todo) > 12:
        print("  ... and %d more" % (len(todo) - 12))
    if o["dry"]:
        print("\n(dry run: nothing was started)")
        return 0
    mv_launch(prefix, folder, todo, quality=q)
    print("\nStarted. It keeps going in the background, even if you close Termux.")
    print("   see how far it is:  smb movies status")
    print("   stop it:            smb movies stop")
    print("   (keep the phone charging: re-encoding makes it work hard and warm)")
    return 0


def _mv_parse_progress_time(line):
    if line.startswith(("out_time_us=", "out_time_ms=")):
        try:
            return int(line.split("=", 1)[1].strip()) / 1e6
        except ValueError:
            return None
    if line.startswith("out_time="):
        v = line.split("=", 1)[1].strip()
        if ":" in v:
            try:
                hh, mm, ss = v.split(":", 2)
                return int(hh) * 3600 + int(mm) * 60 + float(ss)
            except ValueError:
                return None
    return None


def mv_worker():
    lockf = open(MV_LOCK, "a")
    try:
        fcntl.flock(lockf, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except OSError:
        return 1
    try:
        os.nice(19)                         # be gentle: the file server and the rest of the phone come first
    except OSError:
        pass
    plan = json.load(open(MV_PLAN))
    prefix, folder, items = plan.get("prefix", ""), plan["folder"], plan["items"]
    quality = plan.get("quality", "highest")
    if quality not in MV_QUALITY_MODES:
        quality = "highest"
    threads = max(1, (os.cpu_count() or 4) // 2)
    st = {"state": "running", "folder": folder, "quality": quality, "started": time.time(), "worker_pid": os.getpid(),
          "total": len(items), "done": 0, "failed": 0, "skipped": 0, "current": None, "results": []}
    holder, stop = [None], [False]

    def on_term(sig, frm):
        stop[0] = True
        if holder[0] is not None:
            try:
                holder[0].terminate()
            except OSError:
                pass
    signal.signal(signal.SIGTERM, on_term)
    signal.signal(signal.SIGINT, on_term)
    for root, dirs, files in os.walk(folder):          # leftovers of an interrupted run
        for f in files:
            if f.endswith(WEB_SUFFIX + ".part"):
                try:
                    os.remove(os.path.join(root, f))
                except OSError:
                    pass
    mv_write_status(st)
    errlog = os.path.join(DIR, "movies.ffmpeg.log")

    def result(it, what, note=""):
        nm = os.path.basename(it.get("out_path") or mv_web_path(it["path"])).replace(WEB_SUFFIX, "") if it.get("kind") == "hls" else os.path.basename(it["path"])
        st["results"].append({"name": nm, "result": what, "note": note})
        st["results"] = st["results"][-40:]

    def run_attempt(it, attempt, input_ov, audio_ov, pipe_hls):
        cmd, final = mv_plan_cmd(it, prefix, attempt, threads, quality=quality,
                                 input_override=input_ov, audio_override=audio_ov, pipe_fmp4=bool(pipe_hls))
        last = [0.0]
        with open(errlog, "wb") as ef:
            p = subprocess.Popen(
                cmd,
                stdin=(subprocess.PIPE if pipe_hls else subprocess.DEVNULL),
                stdout=subprocess.PIPE, stderr=ef, env=mv_env(prefix),
            )
            holder[0] = p
            feeder = None
            if pipe_hls:
                def feed_fmp4():
                    try:
                        all_parts = [pipe_hls["init_file"]] + list(pipe_hls.get("seg_files") or [])
                        for fp in all_parts:
                            if stop[0]:
                                break
                            with open(fp, "rb") as rf:
                                while not stop[0]:
                                    buf = rf.read(262144)
                                    if not buf:
                                        break
                                    p.stdin.write(buf)
                        p.stdin.close()
                    except (OSError, BrokenPipeError):
                        try:
                            p.stdin.close()
                        except OSError:
                            pass
                feeder = threading.Thread(target=feed_fmp4, daemon=True)
                feeder.start()
            for raw_line in p.stdout:
                line = raw_line.decode("utf-8", errors="replace").strip()
                t = _mv_parse_progress_time(line)
                if t is not None and it.get("duration") and time.time() - last[0] >= 1.5:
                    st["current"]["percent"] = max(0, min(99, int(100 * t / it["duration"])))
                    mv_write_status(st)
                    last[0] = time.time()
            rc = p.wait()
            if feeder:
                feeder.join(timeout=2.0)
            holder[0] = None
        return rc, final

    for n, it in enumerate(items, 1):
        if stop[0]:
            break
        out_path = it.get("out_path") or mv_web_path(it["path"])
        name = os.path.basename(out_path).replace(WEB_SUFFIX, "") if it.get("kind") == "hls" else os.path.basename(it["path"])
        if mv_has_web_copy(it["path"]) or os.path.exists(out_path):
            st["skipped"] += 1
            result(it, "skipped", "already has a web copy")
            mv_write_status(st)
            continue
        if not os.path.exists(it["path"]):
            st["skipped"] += 1
            result(it, "skipped", "the file is gone")
            mv_write_status(st)
            continue
        is_hls = it.get("kind") == "hls" or it["path"].lower().endswith(HLS_EXT)
        hls = mv_hls_inspect(it["path"]) if is_hls else None
        if hls and hls.get("error"):
            st["failed"] += 1
            result(it, "failed", hls["error"])
            mv_write_status(st)
            continue
        need_size = hls["total_bytes"] if (hls and hls.get("total_bytes")) else it["size"]
        need = int(need_size * (1.6 if it["action"] == "convert" else 1.1)) + 300000000
        try:
            free = shutil.disk_usage(os.path.dirname(out_path)).free
        except OSError:
            free = need
        if free < need:
            st["failed"] += 1
            result(it, "failed", "not enough free space (needs about %s)" % mv_gb(need))
            mv_write_status(st)
            continue
        action, ok = it["action"], False
        last_err = ""
        # Try requested zero-loss/fast action first; for fMP4 HLS allow direct binary fMP4 remux fallback before lossy re-encode.
        plan_steps = []
        can_fmp4_pipe = bool(hls and hls.get("is_fmp4") and hls.get("init_file") and not hls.get("encrypted") and not hls.get("audio_lines") and not hls.get("byterange") and not hls.get("discontinuity"))
        if can_fmp4_pipe and hls.get("fmp4_pipe_preferred"):
            plan_steps.append((action, True))
        plan_steps.append((action, False))
        if can_fmp4_pipe and not hls.get("fmp4_pipe_preferred"):
            plan_steps.append((action, True))
        if action != "convert":
            plan_steps.append(("convert", False))
            if can_fmp4_pipe:
                plan_steps.append(("convert", True))

        def _exec_steps(input_ov, audio_ov):
            nonlocal ok, last_err
            for attempt, use_pipe in plan_steps:
                if stop[0]:
                    break
                st["current"] = {"name": name, "action": attempt, "percent": 0, "n": n, "of": len(items),
                                 "since": time.time(), "kind": ("hls" if is_hls else "file")}
                mv_write_status(st)
                rc, final = run_attempt(it, attempt, input_ov, audio_ov, hls if use_pipe else None)
                part = final + ".part"
                if stop[0]:
                    try:
                        os.remove(part)
                    except OSError:
                        pass
                    return final
                good = False
                if rc == 0 and os.path.exists(part):
                    try:
                        chk = mv_classify(final, mv_probe(prefix, part))
                        dur_ok = (not it.get("duration")) or (chk["duration"] > 0 and abs(chk["duration"] - it["duration"]) <= max(5.0, 0.05 * it["duration"]))
                        good = (chk["action"] == "ok") and dur_ok
                    except ValueError:
                        good = False
                if good:
                    os.replace(part, final)
                    ok = True
                    return final
                try:
                    os.remove(part)
                except OSError:
                    pass
                try:
                    tail = open(errlog, errors="replace").read().strip().splitlines()[-6:]
                except OSError:
                    tail = []
                if tail:
                    last_err = next((t.strip() for t in reversed(tail) if t.strip()), "")[:90]
                with open(MV_LOG, "a") as lg:
                    lg.write("%s: %s%s of %s failed (exit %s)\n    %s\n" % (
                        time.strftime("%F %T"), attempt, (" [fmp4-pipe]" if use_pipe else ""), it["path"], rc, "\n    ".join(tail)))
            return out_path

        if hls:
            with _MvTmpM3u8(hls) as tmps:
                final_out = _exec_steps(tmps.main_path, tmps.audio_path)
        else:
            final_out = _exec_steps(None, None)

        if stop[0]:
            try:
                os.remove(final_out + ".part")
            except OSError:
                pass
            break
        if ok:
            st["done"] += 1
            try:
                result(it, "done", "%s -> %s" % (mv_gb(need_size), mv_gb(os.path.getsize(final_out))))
            except OSError:
                result(it, "done")
        else:
            st["failed"] += 1
            result(it, "failed", last_err or ("see %s" % MV_LOG))
        st["current"] = None
        mv_write_status(st)
    st["state"] = "stopped" if stop[0] else "done"
    st["current"], st["finished"] = None, time.time()
    mv_write_status(st)
    return 0


def mv_status():
    st = mv_status_read()
    if not st:
        print("No conversion has been started yet.  (smb movies check FOLDER  /  smb movies convert FOLDER)")
        return 0
    alive = mv_running()
    state = st.get("state")
    if state == "running" and not alive:
        state = "interrupted"
    print("Movie conversion: %s" % {"running": "RUNNING", "done": "finished", "stopped": "stopped", "interrupted": "INTERRUPTED (the phone restarted or it was killed -- run convert again to carry on)"}.get(state, state))
    print("Folder: %s  (quality: %s)" % (st.get("folder"), st.get("quality") or "highest"))
    cur = st.get("current")
    if cur and state == "running":
        print("Now:    file %d of %d: %s (%s) %d%%" % (cur["n"], cur["of"], cur["name"], MV_LABEL.get(cur["action"], cur["action"]).lower(), cur["percent"]))
    print("Done: %d   failed: %d   skipped: %d   of %d" % (st.get("done", 0), st.get("failed", 0), st.get("skipped", 0), st.get("total", 0)))
    for r in (st.get("results") or [])[-8:]:
        print("   %-8s %s%s" % (r["result"], r["name"], ("  (" + r["note"] + ")") if r.get("note") else ""))
    if st.get("started"):
        print("Started %d min ago" % ((time.time() - st["started"]) // 60))
    return 0


def mv_stop_msg():
    st = mv_status_read()
    pid = (st or {}).get("worker_pid")
    if not pid or not mv_running():
        return "Nothing is being converted right now."
    try:
        with open("/proc/%d/cmdline" % pid, "rb") as f:
            cl = f.read()
    except OSError:
        cl = b""
    if b"movies" not in cl or b"worker" not in cl:
        return "The converter isn't running any more."
    os.kill(pid, signal.SIGTERM)
    for _ in range(40):
        time.sleep(0.25)
        if not mv_running():
            break
    return "Stopped. Files already converted are kept; convert again later to carry on with the rest."


def mv_stop():
    print(mv_stop_msg())
    return 0


# ---- the admin page's Movies tab (the same scan and worker as the smb command, behind the page's own sign-in) ----
MVJOB = {"state": "idle", "folder": "", "total": 0, "scanned": 0, "items": [], "error": "", "t": 0}
MVJLOCK = threading.Lock()       # guards MVJOB
MVLAUNCH = threading.Lock()      # one conversion start at a time


def mv_prefix():
    return cfg().get("prefix") or ""


def mv_tools_ok(prefix):
    return all(shutil.which(t) or os.path.exists(os.path.join(prefix, "bin", t)) for t in ("ffmpeg", "ffprobe"))


def mv_light(it, folder):
    base = folder.rstrip("/") + "/"
    p = it["path"]
    out_p = it.get("out_path") or mv_web_path(p)
    return {"path": p, "name": os.path.basename(p), "out_name": os.path.basename(out_p),
            "rel": p[len(base):] if p.startswith(base) else p, "size": it.get("size", 0),
            "duration": it.get("duration", 0), "action": it["action"], "why": it.get("why", ""),
            "video": it.get("video", ""), "audio": it.get("audio", ""),
            "width": it.get("width", 0), "height": it.get("height", 0),
            "kind": it.get("kind", "file"), "segments": it.get("segments", 0),
            "hdr": bool(it.get("hdr")), "web_copy": mv_has_web_copy(p)}


def api_movies():
    prefix = mv_prefix()
    with MVJLOCK:
        job = dict(MVJOB)
        items = list(MVJOB["items"])
    job["items"] = [mv_light(i, job["folder"]) for i in items]
    cv = mv_status_read()
    if cv:
        alive = mv_running()
        cv = dict(cv, alive=alive)
        if cv.get("state") == "running" and not alive:
            cv["state"] = "interrupted"
    default = os.path.join(cfg().get("share_path") or STORAGE + "/emulated/0", "Movies")
    return {"tools": mv_tools_ok(prefix), "scan": job, "convert": cv, "default": default if os.path.isdir(default) else ""}


def mv_scan_job(prefix, real):
    try:
        total = sum(1 for _ in mv_files(real))
        with MVJLOCK:
            MVJOB["total"] = total

        def tell(n):
            with MVJLOCK:
                MVJOB["scanned"] = n
        items = mv_scan(prefix, real, tell)
        with MVJLOCK:
            MVJOB.update(items=items, state="done", t=time.time())
    except Exception as e:                       # whatever goes wrong, the page must see an end state, not "scanning" forever
        with MVJLOCK:
            MVJOB.update(state="error", error=str(e)[:200], t=time.time())


def api_movies_scan(folder):
    real = mv_folder(folder)
    prefix = mv_prefix()
    if not mv_tools_ok(prefix):
        raise ValueError("The movie tools (ffmpeg) aren't installed yet. Run once in Termux:  smb movies setup")
    if mv_running():
        raise ValueError("A conversion is running. Wait for it to finish, or stop it first.")
    with MVJLOCK:
        if MVJOB["state"] == "scanning":
            raise ValueError("Already looking at a folder: wait a moment.")
        MVJOB.update(state="scanning", folder=real, total=0, scanned=0, items=[], error="", t=time.time())
    threading.Thread(target=mv_scan_job, args=(prefix, real), daemon=True).start()
    return {"ok": True}


def api_movies_convert(paths, quality="highest"):
    if not isinstance(paths, list) or not paths:
        raise ValueError("Pick at least one movie.")
    q = str(quality or "highest").lower()
    if q not in MV_QUALITY_MODES:
        q = "highest"
    prefix = mv_prefix()
    with MVJLOCK:
        if MVJOB["state"] != "done":
            raise ValueError("Check the folder first.")
        by = {i["path"]: i for i in MVJOB["items"]}
        folder = MVJOB["folder"]
    todo = []
    for p in paths:
        it = by.get(p) if isinstance(p, str) else None
        if it is None:
            raise ValueError("A movie you picked isn't in the list any more. Check the folder again.")
        if it["action"] in MV_ORDER and not mv_has_web_copy(p) and it not in todo:
            todo.append(it)
    if not todo:
        raise ValueError("Nothing to convert in what you picked (they may already have web copies).")
    todo.sort(key=lambda i: (MV_ORDER[i["action"]], i["size"]))
    with MVLAUNCH:
        mv_launch(prefix, folder, todo, quality=q)
    audit("started converting %d movie(s) (%s quality) in %s" % (len(todo), q, folder), "system")
    return {"ok": True, "n": len(todo), "quality": q}


def api_movies_stop():
    msg = mv_stop_msg()
    audit("movie conversion: %s" % msg, "system")
    return {"ok": True, "msg": msg}


def movies_cli(args):
    try:
        sys.stdout.reconfigure(errors="replace")
    except Exception:
        pass
    sub = args[0] if args else ""
    try:
        if sub == "worker":
            return mv_worker()
        folder, o = mv_args(args[1:])
        if not folder and o["default"] and os.path.isdir(o["default"]):
            folder = o["default"]
        if sub == "status":
            return mv_status()
        if sub == "stop":
            return mv_stop()
        if sub in ("check", "convert"):
            real = mv_folder(folder)
            return mv_check(o["prefix"], real, o) if sub == "check" else mv_convert(o["prefix"], real, o)
        raise ValueError("Use:  smb movies check|convert|status|stop  [FOLDER]")
    except ValueError as e:
        print("ERROR: %s" % e)
        return 1


def web_warn(fn, *a):
    try:
        return fn(*a) or []
    except (FBError, ValueError, OSError) as e:
        audit("web page login problem: %s" % e, "web", "warn")
        return ["Web page: %s" % e]


def web_info():
    return {"backend": fb_backend(), "off": os.path.exists(WEBOFF_FILE)}


# ---------------------------------------------------------------- online subtitles (v64)
# Searches SubDL (API key only) and OpenSubtitles (API key + optional account login for downloads + moviehash).
# Decodes Arabic Windows-1256 / UTF-16 / BOM / Latin-1 into clean UTF-8, keeps exact video basename (including .web),
# saves .srt + .vtt + exact-match default auto-load pair, and supports lossless ffmpeg embedding into .sub.mp4/.sub.mkv.

SUBS_CFG_FILE = os.path.join(DIR, "subs_config.json")
SUBS_LOCK = threading.Lock()
SUBS_OS_JWT = {"token": "", "user": "", "exp": 0.0}
SUBS_MAX_BYTES = 10 * 1024 * 1024
SUBS_MAX_ZIP_FILES = 200
SUBS_MAX_ZIP_TOTAL = 50 * 1024 * 1024
SUBS_MAX_EMBED_TRACKS = 6
SUBS_USER_AGENT = "RootSMB v64"
SUBS_ALLOW_HOSTS = (
    "api.subdl.com", "dl.subdl.com", "subdl.com",
    "api.opensubtitles.com", "dl.opensubtitles.com", "www.opensubtitles.com", "opensubtitles.com",
    "dl.opensubtitles.org", "www.opensubtitles.org", "opensubtitles.org",
)
SUBS_ALLOW_SUFFIXES = (".subdl.com", ".opensubtitles.com", ".opensubtitles.org")
SUBS_LANGS = {
    "ar": "Arabic", "en": "English", "fr": "French", "es": "Spanish",
    "de": "German", "tr": "Turkish", "it": "Italian", "ru": "Russian",
    "pt": "Portuguese", "hi": "Hindi", "nl": "Dutch", "pl": "Polish",
    "zh": "Chinese", "ja": "Japanese", "ko": "Korean", "fa": "Persian",
    "id": "Indonesian", "sv": "Swedish", "el": "Greek", "he": "Hebrew",
    "uk": "Ukrainian", "ro": "Romanian", "cs": "Czech", "ur": "Urdu",
}
SUBS_LANG_ISO3 = {
    "ar": "ara", "en": "eng", "fr": "fra", "es": "spa",
    "de": "deu", "tr": "tur", "it": "ita", "ru": "rus",
    "pt": "por", "hi": "hin", "nl": "nld", "pl": "pol",
    "zh": "zho", "ja": "jpn", "ko": "kor", "fa": "fas",
    "id": "ind", "sv": "swe", "el": "ell", "he": "heb",
    "uk": "ukr", "ro": "ron", "cs": "ces", "ur": "urd",
}
SUBS_LANG_ALIASES = {
    "ara": "ar", "arabic": "ar", "arb": "ar",
    "eng": "en", "english": "en", "en-us": "en", "en-gb": "en",
    "fre": "fr", "fra": "fr", "french": "fr",
    "spa": "es", "spanish": "es", "es-es": "es", "es-la": "es",
    "ger": "de", "deu": "de", "german": "de",
    "tur": "tr", "turkish": "tr",
    "ita": "it", "italian": "it",
    "rus": "ru", "russian": "ru",
    "por": "pt", "pob": "pt", "pt-br": "pt", "pt-pt": "pt", "portuguese": "pt", "brazillian portuguese": "pt", "brazilian portuguese": "pt",
    "hin": "hi", "hindi": "hi",
    "dut": "nl", "nld": "nl", "dutch": "nl",
    "pol": "pl", "polish": "pl",
    "chi": "zh", "zho": "zh", "zh-cn": "zh", "zh-tw": "zh", "chinese": "zh", "chinese bg code": "zh",
    "jpn": "ja", "japanese": "ja",
    "kor": "ko", "korean": "ko",
    "per": "fa", "fas": "fa", "farsi": "fa", "persian": "fa", "farsi_persian": "fa",
    "ind": "id", "indonesian": "id",
    "swe": "sv", "swedish": "sv",
    "gre": "el", "ell": "el", "greek": "el",
    "heb": "he", "hebrew": "he",
    "ukr": "uk", "ukrainian": "uk",
    "rum": "ro", "ron": "ro", "romanian": "ro",
    "cze": "cs", "ces": "cs", "czech": "cs",
    "urd": "ur", "urdu": "ur",
}
_SUBS_NOISE = re.compile(
    r"\b(?:2160p|1080p|1080i|720p|576p|480p|360p|4k|8k|uhd|fhd|hd|sd|"
    r"bluray|blu-ray|bdrip|brrip|bdremux|remux|web-?dl|web-?rip|web|hdtv|hdrip|dvdrip|dvdscr|hdcam|cam|tc|ts|"
    r"x264|x265|h\.?264|h\.?265|hevc|av1|xvid|divx|mpeg2|vp9|"
    r"aac(?:\d\.\d)?|ac3|eac3|ddp?(?:\d\.\d)?|dts(?:-hd)?|truehd|atmos|flac|mp3|opus|"
    r"hdr10\+?|hdr|dolby\.?vision|dv|10bit|8bit|proper|repack|internal|extended|unrated|theatrical|"
    r"director'?s?\.?cut|imax|dual|multi|subbed|dubbed|nf|amzn|dsnp|hmax|atvp|hulu|pcok|pmtp|"
    r"yts|yify|rarbg|eztv|ettv|evo|galaxyrg|galaxy|sparks|geckos|ntb|framestor|tigole|qxr|psa)\b",
    re.I,
)
_SUBS_LANG_RE = re.compile(r"^[a-z]{2,3}(?:-[a-z0-9]{2,4})?$")
_SUBS_TIME_SRT = re.compile(r"(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})")
_SUBS_TIME_ASS = re.compile(r"^(\d+):(\d{2}):(\d{2})\.(\d{1,3})$")
_SUBS_IPV4_RE = re.compile(r"^\d{1,3}(?:\.\d{1,3}){3}$")


def subs_norm_lang(code):
    raw = str(code or "").strip().lower().replace("_", "-")
    if not raw:
        return "und"
    if raw in SUBS_LANGS:
        return raw
    if raw in SUBS_LANG_ALIASES:
        return SUBS_LANG_ALIASES[raw]
    base = raw.split("-", 1)[0]
    if base in SUBS_LANGS:
        return base
    if base in SUBS_LANG_ALIASES:
        return SUBS_LANG_ALIASES[base]
    return raw if _SUBS_LANG_RE.match(raw) else "und"


def subs_lang_label(code):
    c = subs_norm_lang(code)
    return SUBS_LANGS.get(c, c.upper() if c != "und" else "Unknown")


def _subs_hint(secret):
    s = str(secret or "")
    if not s:
        return ""
    if len(s) >= 8:
        return "••••" + s[-4:]
    return "saved"


def subs_load_cfg():
    d = load_json(SUBS_CFG_FILE, {}) or {}
    if not isinstance(d, dict):
        d = {}
    langs = []
    for x in (d.get("default_langs") or ["ar", "en"]):
        c = subs_norm_lang(x)
        if c != "und" and c not in langs:
            langs.append(c)
    if not langs:
        langs = ["ar", "en"]
    prov = str(d.get("provider") or "both").lower()
    if prov not in ("both", "subdl", "opensubtitles"):
        prov = "both"
    return {
        "subdl_key": str(d.get("subdl_key") or "").strip(),
        "os_key": str(d.get("os_key") or "").strip(),
        "os_user": str(d.get("os_user") or "").strip(),
        "os_pass": str(d.get("os_pass") or ""),
        "default_langs": langs[:8],
        "provider": prov,
        "overwrite": bool(d.get("overwrite", True)),
        "make_default": bool(d.get("make_default", True)),
    }


def subs_save_cfg(d):
    with SUBS_LOCK:
        cur = subs_load_cfg()
        if d.get("clear_subdl"):
            cur["subdl_key"] = ""
        elif str(d.get("subdl_key") or "").strip():
            cur["subdl_key"] = str(d["subdl_key"]).strip()
        if d.get("clear_os"):
            cur["os_key"] = ""
        elif str(d.get("os_key") or "").strip():
            cur["os_key"] = str(d["os_key"]).strip()
        if d.get("clear_os_login"):
            cur["os_user"] = ""
            cur["os_pass"] = ""
            SUBS_OS_JWT.update(token="", user="", exp=0.0)
        else:
            if "os_user" in d and str(d.get("os_user") or "").strip():
                new_u = str(d["os_user"]).strip()
                if new_u != cur["os_user"]:
                    SUBS_OS_JWT.update(token="", user="", exp=0.0)
                cur["os_user"] = new_u
            if str(d.get("os_pass") or ""):
                cur["os_pass"] = str(d["os_pass"])
                SUBS_OS_JWT.update(token="", user="", exp=0.0)
        if "provider" in d:
            p = str(d.get("provider") or "both").lower()
            if p not in ("both", "subdl", "opensubtitles"):
                raise ValueError("Provider must be both, subdl, or opensubtitles.")
            cur["provider"] = p
        if "default_langs" in d and isinstance(d["default_langs"], list):
            langs = []
            for x in d["default_langs"]:
                c = subs_norm_lang(x)
                if c != "und" and c not in langs:
                    langs.append(c)
            cur["default_langs"] = (langs or ["ar", "en"])[:8]
        if "overwrite" in d:
            cur["overwrite"] = bool(d.get("overwrite"))
        if "make_default" in d:
            cur["make_default"] = bool(d.get("make_default"))
        write_atomic(SUBS_CFG_FILE, json.dumps(cur, indent=2) + "\n", mode=0o600)
    return subs_public_cfg()


def subs_quantum_status():
    be = ""
    try:
        be = fb_backend()
    except Exception:
        be = ""
    prefix = ""
    try:
        prefix = cfg().get("prefix") or ""
    except Exception:
        prefix = ""
    ffdir = qb_ffmpeg_dir(prefix)
    running = False
    level = 0
    if be == "quantum":
        try:
            qs = qb_settings()
            level = int(qs.get("level", 0))
            running = bool(qb_up(qs))
            if not ffdir and qs.get("prefix"):
                ffdir = qb_ffmpeg_dir(qs["prefix"])
        except Exception:
            running = False
            level = 0
    return {
        "backend": be,
        "running": running,
        "level": level,
        "embedded_enabled": bool(be == "quantum" and level >= 2),
        "ffmpeg_dir": ffdir,
        "has_ffmpeg": bool(ffdir),
    }


def subs_public_cfg():
    c = subs_load_cfg()
    return {
        "has_subdl_key": bool(c["subdl_key"]),
        "subdl_hint": _subs_hint(c["subdl_key"]),
        "has_os_key": bool(c["os_key"]),
        "os_hint": _subs_hint(c["os_key"]),
        "has_os_login": bool(c["os_user"] and c["os_pass"]),
        "os_user": c["os_user"],
        "default_langs": c["default_langs"],
        "provider": c["provider"],
        "overwrite": c["overwrite"],
        "make_default": c["make_default"],
        "langs": [[k, v] for k, v in SUBS_LANGS.items()],
        "quantum": subs_quantum_status(),
    }


def subs_clean_query(filename):
    raw = os.path.basename(str(filename or ""))
    stem = raw
    if stem.lower().endswith(WEB_SUFFIX):
        stem = stem[:-len(WEB_SUFFIX)]
    else:
        stem, _ = os.path.splitext(stem)
    # Strip bracketed release tags like [YTS.MX] or (1080p)
    work = re.sub(r"\[[^\]]*\]", " ", stem)
    work = work.replace(".", " ").replace("_", " ")
    # Extract season/episode first
    season, episode = None, None
    m_se = re.search(r"\bS(\d{1,2})\s*E(\d{1,3})\b", work, re.I)
    if not m_se:
        m_se = re.search(r"\b(\d{1,2})x(\d{2,3})\b", work, re.I)
    if m_se:
        season, episode = int(m_se.group(1)), int(m_se.group(2))
        work = work[:m_se.start()] + " " + work[m_se.end():]
    # Extract year (preferring last valid year in name)
    year = None
    years = list(re.finditer(r"(?:\(|\b)(19\d{2}|20\d{2})(?:\)|\b)", work))
    if years:
        ym = years[-1]
        yval = int(ym.group(1))
        if 1900 <= yval <= 2099:
            year = yval
            # Trim everything after year if release noise follows
            after = work[ym.end():]
            before = work[:ym.start()]
            if before.strip():
                work = before if (not after.strip() or _SUBS_NOISE.search(after)) else (before + " " + after)
            else:
                work = after
    work = re.sub(r"\([^)]*\)", " ", work)
    # Cut at first technical tag token when title precedes it
    m_cut = _SUBS_NOISE.search(work)
    if m_cut and work[:m_cut.start()].strip():
        work = work[:m_cut.start()]
    work = re.sub(r"[-]+$", " ", work)
    work = re.sub(r"\s+", " ", work).strip(" -.")
    if not work:
        work = re.sub(r"\s+", " ", stem.replace(".", " ").replace("_", " ")).strip()
    return {"query": work, "year": year, "season": season, "episode": episode, "raw": raw}


def subs_movie_hash(path):
    """Standard OpenSubtitles 64-bit hash (size + first 64KB + last 64KB)."""
    chunk = 65536
    try:
        fsize = os.path.getsize(path)
        if fsize < chunk * 2:
            return ""
        h = fsize
        with open(path, "rb") as f:
            buf = f.read(chunk)
            for (val,) in struct.iter_unpack("<Q", buf):
                h = (h + val) & 0xFFFFFFFFFFFFFFFF
            f.seek(fsize - chunk)
            buf = f.read(chunk)
            for (val,) in struct.iter_unpack("<Q", buf):
                h = (h + val) & 0xFFFFFFFFFFFFFFFF
        return "%016x" % h
    except (OSError, struct.error):
        return ""


def subs_check_media_path(p):
    if not p or not isinstance(p, str):
        raise ValueError("Missing movie file path.")
    real = os.path.realpath(p)
    if not os.path.isfile(real):
        raise ValueError("Movie file not found.")
    if not inside(real, STORAGE):
        raise ValueError("Movie file must be inside phone storage.")
    if os.path.splitext(real)[1].lower() not in MOVIE_EXT:
        raise ValueError("Unsupported video file type.")
    return real


def subs_check_sub_path(p):
    if not p or not isinstance(p, str):
        raise ValueError("Missing subtitle file path.")
    real = os.path.realpath(p)
    if not os.path.isfile(real):
        raise ValueError("Subtitle file not found.")
    if not inside(real, STORAGE):
        raise ValueError("Subtitle file must be inside phone storage.")
    if os.path.splitext(real)[1].lower() not in (".srt", ".vtt"):
        raise ValueError("Only .srt and .vtt subtitle files can be deleted here.")
    return real


def subs_exact_stem(video_path):
    """Keep exact video basename (including .web on Movie.web.mp4) so Quantum & VLC auto-load sidecars."""
    return os.path.splitext(os.path.basename(video_path))[0]


def subs_video_stem(video_path):
    """Legacy v63 stem that stripped .web.mp4; kept to discover old sidecars for upgrading."""
    base = os.path.basename(video_path)
    if base.lower().endswith(WEB_SUFFIX):
        return base[:-len(WEB_SUFFIX)]
    return os.path.splitext(base)[0]


def subs_find_tracks(video_path):
    d = os.path.dirname(video_path)
    exact_stem = subs_exact_stem(video_path)
    legacy_stem = subs_video_stem(video_path)
    exact_low = exact_stem.lower()
    legacy_low = legacy_stem.lower()
    tracks = []
    try:
        entries = sorted(os.listdir(d), key=str.lower)
    except OSError:
        return tracks
    for name in entries:
        low = name.lower()
        if not low.endswith((".srt", ".vtt")):
            continue
        ext = os.path.splitext(low)[1]
        no_ext = name[:-len(ext)]
        no_ext_low = no_ext.lower()
        matched_tail = None
        is_default = False
        needs_rename = False
        # Match exact basename FIRST so Movie.web.ar.srt is never flagged as legacy Movie.ar.srt
        if no_ext_low == exact_low:
            matched_tail = ""
            is_default = True
        elif no_ext_low.startswith(exact_low + "."):
            matched_tail = no_ext[len(exact_stem) + 1:]
        elif legacy_low != exact_low and no_ext_low == legacy_low:
            matched_tail = ""
            needs_rename = True
        elif legacy_low != exact_low and no_ext_low.startswith(legacy_low + "."):
            matched_tail = no_ext[len(legacy_stem) + 1:]
            needs_rename = True
        if matched_tail is None:
            continue
        parts = [p for p in matched_tail.split(".") if p]
        lang = "und"
        is_hi = False
        is_forced = False
        for p in parts:
            pl = p.lower()
            if pl in ("hi", "sdh", "cc"):
                is_hi = True
            elif pl == "forced":
                is_forced = True
            elif lang == "und":
                cand = subs_norm_lang(pl)
                if cand != "und":
                    lang = cand
        fp = os.path.join(d, name)
        try:
            sz = os.path.getsize(fp)
        except OSError:
            continue
        tracks.append({
            "path": fp,
            "name": name,
            "ext": ext,
            "lang": lang,
            "label": subs_lang_label(lang),
            "size": sz,
            "is_hi": is_hi,
            "is_forced": is_forced,
            "is_default": is_default,
            "needs_rename": needs_rename,
        })
    tracks.sort(key=lambda t: (0 if t["is_default"] else 1, 1 if t["needs_rename"] else 0, t["lang"], 0 if t["ext"] == ".srt" else 1, t["name"].lower()))
    return tracks


def subs_video_meta(fp):
    tracks = subs_find_tracks(fp)
    langs = []
    for t in tracks:
        if t["lang"] != "und" and t["lang"] not in langs:
            langs.append(t["lang"])
    has_default = any(t.get("is_default") for t in tracks)
    needs_fix = any(t.get("needs_rename") for t in tracks) or (bool(tracks) and not has_default)
    d = os.path.dirname(fp)
    estem = subs_exact_stem(fp)
    emb_name = ""
    for suf in (".sub.mp4", ".sub.mkv"):
        cand = os.path.join(d, estem + suf)
        if os.path.isfile(cand):
            emb_name = os.path.basename(cand)
            break
    return tracks, langs, has_default, needs_fix, emb_name


def subs_list_folder(folder):
    real = mv_folder(folder)
    skip = {".thumbnails", ".trash", ".trashes", "lost+found", "$recycle.bin", "system volume information"}
    items = []
    for root, dirs, files in os.walk(real):
        rel_root = os.path.relpath(root, real)
        low_parts = set(p.lower() for p in rel_root.replace("\\", "/").split("/") if p and p != ".")
        if "android" in low_parts and ("data" in low_parts or "obb" in low_parts):
            dirs[:] = []
            continue
        dirs[:] = sorted([x for x in dirs if not x.startswith(".") and x.lower() not in skip], key=str.lower)
        for fn in sorted(files, key=str.lower):
            if fn.startswith("."):
                continue
            ext = os.path.splitext(fn)[1].lower()
            if ext not in MOVIE_EXT:
                continue
            if fn.lower() in ("init0.mp4", "init.mp4"):
                continue
            fp = os.path.join(root, fn)
            try:
                sz = os.path.getsize(fp)
            except OSError:
                continue
            if sz < 512 * 1024 and ext == ".ts":
                # Skip tiny HLS .ts segments
                continue
            tracks, langs, has_default, needs_fix, emb_name = subs_video_meta(fp)
            rel = os.path.relpath(fp, real)
            q_info = subs_clean_query(fn)
            if os.path.splitext(fn)[0].lower() in GENERIC_HLS_STEMS:
                q_info = subs_clean_query(os.path.basename(root))
            fn_low = fn.lower()
            items.append({
                "path": fp,
                "rel": rel,
                "name": fn,
                "dir": root,
                "size": sz,
                "ext": ext,
                "is_web_copy": fn_low.endswith(WEB_SUFFIX),
                "is_embedded_copy": fn_low.endswith((".sub.mp4", ".sub.mkv")),
                "has_embedded": bool(emb_name),
                "embedded_name": emb_name,
                "has_default": has_default,
                "needs_fix": needs_fix,
                "query_info": q_info,
                "tracks": tracks,
                "track_langs": langs,
                "has_ar": "ar" in langs,
                "has_en": "en" in langs,
            })
            if len(items) >= 500:
                break
        if len(items) >= 500:
            break
    items.sort(key=lambda x: x["rel"].lower())
    return {"folder": real, "items": items, "truncated": len(items) >= 500}


def subs_decode_bytes(raw, lang_hint=""):
    if not raw:
        return "", "utf-8"
    if isinstance(raw, str):
        t = raw.lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n").replace("\x00", "")
        return t, "utf-8"
    # BOM detection first
    if raw.startswith(b"\xef\xbb\xbf"):
        enc = "utf-8-sig"
        return raw.decode(enc).replace("\r\n", "\n").replace("\r", "\n").replace("\x00", ""), enc
    if raw.startswith((b"\xff\xfe\x00\x00", b"\x00\x00\xfe\xff")):
        enc = "utf-32"
        return raw.decode(enc, errors="replace").lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n").replace("\x00", ""), enc
    if raw.startswith((b"\xff\xfe", b"\xfe\xff")):
        enc = "utf-16"
        return raw.decode(enc, errors="replace").lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n").replace("\x00", ""), enc
    # Strict UTF-8
    try:
        return raw.decode("utf-8").lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n").replace("\x00", ""), "utf-8"
    except UnicodeDecodeError:
        pass
    lh = subs_norm_lang(lang_hint)
    candidates = []
    if lh in ("ar", "fa", "ur"):
        candidates = ["cp1256", "iso8859_6"]
    elif lh in ("ru", "uk", "bg"):
        candidates = ["cp1251", "iso8859_5"]
    elif lh == "tr":
        candidates = ["cp1254", "iso8859_9"]
    elif lh == "el":
        candidates = ["cp1253", "iso8859_7"]
    elif lh == "he":
        candidates = ["cp1255", "iso8859_8"]
    elif lh in ("pl", "cs", "ro"):
        candidates = ["cp1250", "iso8859_2"]
    candidates += ["cp1252", "latin-1"]
    for enc in candidates:
        try:
            txt = raw.decode(enc).lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n").replace("\x00", "")
            return txt, enc
        except UnicodeDecodeError:
            continue
    return raw.decode("latin-1", errors="replace").replace("\r\n", "\n").replace("\r", "\n").replace("\x00", ""), "latin-1"


def _ass_ts_to_srt(ts):
    m = _SUBS_TIME_ASS.match(ts.strip())
    if not m:
        return "00:00:00,000"
    h, mi, s, frac = int(m.group(1)), int(m.group(2)), int(m.group(3)), m.group(4)
    ms = int(frac.ljust(3, "0")[:3])
    return "%02d:%02d:%02d,%03d" % (h, mi, s, ms)


def subs_ass_to_srt(text):
    out = []
    idx = 1
    in_events = False
    fmt = None
    for line in text.split("\n"):
        s = line.strip()
        if s.lower() == "[events]":
            in_events = True
            continue
        if in_events and s.startswith("[") and s.endswith("]"):
            in_events = False
            continue
        if not in_events:
            continue
        if s.lower().startswith("format:"):
            fmt = [x.strip().lower() for x in s[7:].split(",")]
            continue
        if not s.lower().startswith("dialogue:"):
            continue
        cols = fmt or ["layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text"]
        parts = s[9:].split(",", max(0, len(cols) - 1))
        if len(parts) < len(cols):
            continue
        row = {cols[i]: parts[i].strip() for i in range(len(cols))}
        t0 = _ass_ts_to_srt(row.get("start", ""))
        t1 = _ass_ts_to_srt(row.get("end", ""))
        body = row.get("text", "")
        body = re.sub(r"\{[^}]*\}", "", body)
        body = body.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ").strip()
        if not body:
            continue
        out.append("%d\n%s --> %s\n%s" % (idx, t0, t1, body))
        idx += 1
    return ("\n\n".join(out) + "\n") if out else text


def _pad_ts(ts, sep):
    m = _SUBS_TIME_SRT.match(ts.strip())
    if not m:
        return ts
    return "%02d:%s:%s%s%s" % (int(m.group(1)), m.group(2), m.group(3), sep, m.group(4))


def subs_srt_to_vtt(text):
    clean = text.lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n").strip()
    if clean.upper().startswith("WEBVTT"):
        return clean + "\n"
    blocks = re.split(r"\n{2,}", clean)
    cues = []
    for blk in blocks:
        lines = [ln.rstrip() for ln in blk.split("\n")]
        lines = [ln for ln in lines if ln != ""]
        if not lines:
            continue
        t_idx = -1
        for i, ln in enumerate(lines[:3]):
            if "-->" in ln and _SUBS_TIME_SRT.search(ln):
                t_idx = i
                break
        if t_idx < 0:
            continue
        tline = _SUBS_TIME_SRT.sub(lambda m: "%02d:%s:%s.%s" % (int(m.group(1)), m.group(2), m.group(3), m.group(4)), lines[t_idx])
        body = lines[t_idx + 1:]
        if not body:
            continue
        cues.append(tline + "\n" + "\n".join(body))
    if not cues:
        # Simple fallback line conversion
        converted = _SUBS_TIME_SRT.sub(lambda m: "%02d:%s:%s.%s" % (int(m.group(1)), m.group(2), m.group(3), m.group(4)), clean)
        return "WEBVTT\n\n" + converted + "\n"
    return "WEBVTT\n\n" + "\n\n".join(cues) + "\n"


def subs_vtt_to_srt(text):
    clean = text.lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n").strip()
    clean = re.sub(r"^WEBVTT[^\n]*\n+", "", clean, flags=re.I)
    blocks = re.split(r"\n{2,}", clean)
    cues = []
    idx = 1
    for blk in blocks:
        lines = [ln.rstrip() for ln in blk.split("\n") if ln.strip() != ""]
        if not lines or lines[0].upper().startswith(("NOTE", "STYLE", "REGION")):
            continue
        t_idx = -1
        for i, ln in enumerate(lines[:2]):
            if "-->" in ln and _SUBS_TIME_SRT.search(ln):
                t_idx = i
                break
        if t_idx < 0:
            continue
        tline = _SUBS_TIME_SRT.sub(lambda m: "%02d:%s:%s,%s" % (int(m.group(1)), m.group(2), m.group(3), m.group(4)), lines[t_idx])
        tline = re.sub(r"(-->\s*\d{2}:\d{2}:\d{2},\d{3}).*$", r"\1", tline)
        body = lines[t_idx + 1:]
        if not body:
            continue
        cues.append("%d\n%s\n%s" % (idx, tline, "\n".join(body)))
        idx += 1
    return ("\n\n".join(cues) + "\n") if cues else clean + "\n"


def subs_extract_from_zip(raw_zip, match_hint="", season=None, episode=None):
    if len(raw_zip) > SUBS_MAX_BYTES:
        raise ValueError("Subtitle archive is too large.")
    try:
        zf = zipfile.ZipFile(io.BytesIO(raw_zip))
    except zipfile.BadZipFile:
        raise ValueError("Downloaded subtitle archive was invalid or corrupted.")
    with zf:
        infos = zf.infolist()
        if len(infos) > SUBS_MAX_ZIP_FILES:
            raise ValueError("Subtitle archive has too many files.")
        total_uncomp = 0
        cands = []
        hint_tokens = set(re.findall(r"[a-z0-9]+", str(match_hint or "").lower())) - {"the", "a", "an", "and", "of", "to", "in", "mp4", "mkv", "avi", "srt", "vtt", "web"}
        ep_pats = []
        if season is not None and episode is not None:
            ep_pats = [
                re.compile(r"s0*%de0*%d(?!\d)" % (int(season), int(episode)), re.I),
                re.compile(r"\b0*%dx0*%d(?!\d)" % (int(season), int(episode)), re.I),
            ]
        for info in infos:
            if info.is_dir():
                continue
            name = info.filename.replace("\\", "/")
            # Guard against zip-slip and symlinks
            if name.startswith("/") or name.startswith("..") or "/../" in ("/" + name):
                raise ValueError("Subtitle archive contains an unsafe file path.")
            if (info.external_attr >> 16) & 0o170000 == 0o120000:
                continue
            if info.file_size <= 0 or info.file_size > SUBS_MAX_BYTES:
                raise ValueError("Subtitle archive entry exceeds safe size limit.")
            total_uncomp += info.file_size
            if total_uncomp > SUBS_MAX_ZIP_TOTAL:
                raise ValueError("Subtitle archive exceeds safe uncompressed size limit.")
            low = name.lower()
            if "__macosx/" in low:
                continue
            ext = os.path.splitext(low)[1]
            if ext not in (".srt", ".vtt", ".ass", ".ssa"):
                continue
            score = 0
            if ext == ".srt":
                score += 40
            elif ext == ".vtt":
                score += 25
            else:
                score += 10
            base_low = os.path.basename(low)
            if ep_pats and any(p.search(base_low) for p in ep_pats):
                score += 500
            ftokens = set(re.findall(r"[a-z0-9]+", base_low))
            score += len(hint_tokens & ftokens) * 15
            cands.append((score, info.file_size, info))
        if not cands:
            raise ValueError("No .srt, .vtt, or .ass subtitle file was found inside the download.")
        cands.sort(key=lambda x: (x[0], x[1]), reverse=True)
        best = cands[0][2]
        data = zf.read(best)
        if len(data) > SUBS_MAX_BYTES:
            raise ValueError("Extracted subtitle file is too large.")
        return os.path.basename(best.filename), data


def subs_safe_url(url):
    u = urlparse(str(url or "").strip())
    if u.scheme != "https" or not u.hostname:
        raise ValueError("Blocked non-HTTPS subtitle URL.")
    if u.username or u.password:
        raise ValueError("Blocked URL with embedded credentials.")
    host = u.hostname.lower().rstrip(".")
    if host == "localhost" or _SUBS_IPV4_RE.match(host) or ":" in host:
        raise ValueError("Blocked invalid subtitle host.")
    if host not in SUBS_ALLOW_HOSTS and not any(host.endswith(suf) for suf in SUBS_ALLOW_SUFFIXES):
        raise ValueError("Blocked untrusted subtitle host: %s" % host)
    return u.geturl()


class _SubsSafeRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        safe = subs_safe_url(urllib.parse.urljoin(req.full_url, newurl))
        return urllib.request.Request(safe, headers=req.headers, method="GET")


def _subs_opener():
    return urllib.request.build_opener(_SubsSafeRedirect())


def subs_http_bytes(url, method="GET", headers=None, body=None, timeout=25):
    safe = subs_safe_url(url)
    hdrs = {"User-Agent": SUBS_USER_AGENT}
    if headers:
        hdrs.update(headers)
    data = json.dumps(body).encode("utf-8") if body is not None else None
    if data is not None and "Content-Type" not in hdrs:
        hdrs["Content-Type"] = "application/json"
    req = urllib.request.Request(safe, data=data, headers=hdrs, method=method)
    try:
        with _subs_opener().open(req, timeout=timeout) as resp:
            chunks = []
            total = 0
            while True:
                buf = resp.read(65536)
                if not buf:
                    break
                total += len(buf)
                if total > SUBS_MAX_BYTES:
                    raise ValueError("Subtitle download exceeded 10 MB limit.")
                chunks.append(buf)
            return resp.status, b"".join(chunks), resp.headers
    except urllib.error.HTTPError as e:
        raw = b""
        try:
            raw = e.read(4096)
        except Exception:
            pass
        msg = ""
        try:
            j = json.loads(raw.decode("utf-8", "ignore"))
            msg = str(j.get("message") or j.get("error") or "")
        except Exception:
            pass
        raise RuntimeError("HTTP %d%s" % (e.code, (": " + msg) if msg else ""))
    except urllib.error.URLError as e:
        raise RuntimeError("Network error: %s" % (e.reason or e))


def subs_http_json(url, method="GET", headers=None, body=None, timeout=18):
    hdrs = {"Accept": "application/json"}
    if headers:
        hdrs.update(headers)
    _, raw, _ = subs_http_bytes(url, method=method, headers=hdrs, body=body, timeout=timeout)
    try:
        return json.loads(raw.decode("utf-8", "replace"))
    except ValueError:
        raise RuntimeError("Subtitle service returned invalid JSON.")


def subs_convert_text_pair(raw_bytes, src_name="", lang_hint=""):
    txt, enc = subs_decode_bytes(raw_bytes, lang_hint=lang_hint)
    if not txt.strip():
        raise ValueError("Subtitle file is empty.")
    low_src = str(src_name or "").lower()
    if low_src.endswith((".ass", ".ssa")) or txt.lstrip().startswith("[Script Info]"):
        srt_text = subs_ass_to_srt(txt)
        vtt_text = subs_srt_to_vtt(srt_text)
    elif txt.lstrip().upper().startswith("WEBVTT") or low_src.endswith(".vtt"):
        vtt_text = subs_srt_to_vtt(txt)
        srt_text = subs_vtt_to_srt(vtt_text)
    else:
        srt_text = txt.rstrip() + "\n"
        vtt_text = subs_srt_to_vtt(srt_text)
    return srt_text, vtt_text, enc


def subs_save_pair(video_path, lang, raw_bytes, src_name="", overwrite=True, make_default=True):
    real_vid = subs_check_media_path(video_path)
    norm_lang = subs_norm_lang(lang)
    if norm_lang == "und":
        norm_lang = "en"
    srt_text, vtt_text, enc = subs_convert_text_pair(raw_bytes, src_name=src_name, lang_hint=norm_lang)
    d = os.path.dirname(real_vid)
    stem = subs_exact_stem(real_vid)
    base_name = "%s.%s" % (stem, norm_lang)
    srt_path = os.path.join(d, base_name + ".srt")
    vtt_path = os.path.join(d, base_name + ".vtt")
    if not overwrite and (os.path.exists(srt_path) or os.path.exists(vtt_path)):
        i = 2
        while i <= 20:
            cand = "%s.%s.%d" % (stem, norm_lang, i)
            s_c, v_c = os.path.join(d, cand + ".srt"), os.path.join(d, cand + ".vtt")
            if not os.path.exists(s_c) and not os.path.exists(v_c):
                srt_path, vtt_path = s_c, v_c
                break
            i += 1
    write_atomic(srt_path, srt_text, mode=0o644)
    write_atomic(vtt_path, vtt_text, mode=0o644)
    def_srt_name = ""
    def_vtt_name = ""
    if make_default:
        def_srt = os.path.join(d, stem + ".srt")
        def_vtt = os.path.join(d, stem + ".vtt")
        write_atomic(def_srt, srt_text, mode=0o644)
        write_atomic(def_vtt, vtt_text, mode=0o644)
        def_srt_name = os.path.basename(def_srt)
        def_vtt_name = os.path.basename(def_vtt)
    return {
        "srt": srt_path,
        "vtt": vtt_path,
        "srt_name": os.path.basename(srt_path),
        "vtt_name": os.path.basename(vtt_path),
        "default_srt_name": def_srt_name,
        "default_vtt_name": def_vtt_name,
        "is_default": bool(make_default),
        "lang": norm_lang,
        "label": subs_lang_label(norm_lang),
        "encoding": enc,
    }


def subs_read_track_lang(sub_path, video_path):
    for tr in subs_find_tracks(video_path):
        if os.path.realpath(tr["path"]) == os.path.realpath(sub_path):
            return tr["lang"], bool(tr.get("needs_rename"))
    return "und", False


def subs_set_default(video_path, sub_path):
    real_vid = subs_check_media_path(video_path)
    real_sub = subs_check_sub_path(sub_path)
    if os.path.dirname(real_sub) != os.path.dirname(real_vid):
        raise ValueError("Subtitle file must be in the same folder as the movie.")
    lang, needs_rename = subs_read_track_lang(real_sub, real_vid)
    with open(real_sub, "rb") as f:
        raw = f.read(SUBS_MAX_BYTES + 1)
    if len(raw) > SUBS_MAX_BYTES:
        raise ValueError("Subtitle file exceeds 10 MB limit.")
    srt_text, vtt_text, enc = subs_convert_text_pair(raw, src_name=os.path.basename(real_sub), lang_hint="" if lang == "und" else lang)
    d = os.path.dirname(real_vid)
    stem = subs_exact_stem(real_vid)
    if needs_rename and lang != "und":
        write_atomic(os.path.join(d, "%s.%s.srt" % (stem, lang)), srt_text, mode=0o644)
        write_atomic(os.path.join(d, "%s.%s.vtt" % (stem, lang)), vtt_text, mode=0o644)
    def_srt = os.path.join(d, stem + ".srt")
    def_vtt = os.path.join(d, stem + ".vtt")
    write_atomic(def_srt, srt_text, mode=0o644)
    write_atomic(def_vtt, vtt_text, mode=0o644)
    tracks, langs, has_default, needs_fix, emb_name = subs_video_meta(real_vid)
    return {
        "ok": True,
        "srt_name": os.path.basename(def_srt),
        "vtt_name": os.path.basename(def_vtt),
        "encoding": enc,
        "lang": lang,
        "tracks": tracks,
        "track_langs": langs,
        "has_default": has_default,
        "needs_fix": needs_fix,
        "has_embedded": bool(emb_name),
        "embedded_name": emb_name,
    }


def _subs_file_is_clean_utf8(path):
    try:
        with open(path, "rb") as f:
            data = f.read(SUBS_MAX_BYTES + 1)
        if len(data) > SUBS_MAX_BYTES or b"\x00" in data:
            return False
        if data.startswith((b"\xef\xbb\xbf", b"\xff\xfe", b"\xfe\xff")):
            return False
        data.decode("utf-8")
        return True
    except (OSError, UnicodeDecodeError):
        return False


def subs_fix_names(folder):
    c = subs_load_cfg()
    pref_langs = list(c.get("default_langs") or ["ar", "en"])
    for x in ("ar", "en"):
        if x not in pref_langs:
            pref_langs.append(x)
    data = subs_list_folder(folder)
    fixed_videos = 0
    written_files = 0
    converted_utf8 = 0
    for it in data["items"]:
        vid = it["path"]
        d = os.path.dirname(vid)
        stem = subs_exact_stem(vid)
        tracks = it.get("tracks") or []
        if not tracks:
            continue
        vid_touched = False
        # 1. Upgrade legacy stripped-stem sidecars & non-UTF-8 exact sidecars
        for tr in tracks:
            tp = tr["path"]
            lang = tr["lang"]
            clean = _subs_file_is_clean_utf8(tp)
            if not tr.get("needs_rename") and clean:
                # Ensure exact-stem sibling .vtt/.srt exists if language-tagged
                if lang != "und" and not tr.get("is_default"):
                    sib = os.path.join(d, "%s.%s.%s" % (stem, lang, "vtt" if tr["ext"] == ".srt" else "srt"))
                    if not os.path.exists(sib):
                        with open(tp, "rb") as f:
                            raw = f.read(SUBS_MAX_BYTES + 1)
                        if len(raw) <= SUBS_MAX_BYTES:
                            srt_text, vtt_text, _ = subs_convert_text_pair(raw, src_name=tr["name"], lang_hint=lang)
                            write_atomic(sib, vtt_text if tr["ext"] == ".srt" else srt_text, mode=0o644)
                            written_files += 1
                            vid_touched = True
                continue
            with open(tp, "rb") as f:
                raw = f.read(SUBS_MAX_BYTES + 1)
            if len(raw) > SUBS_MAX_BYTES:
                continue
            srt_text, vtt_text, enc = subs_convert_text_pair(raw, src_name=tr["name"], lang_hint="" if lang == "und" else lang)
            if not clean:
                converted_utf8 += 1
            if tr.get("needs_rename"):
                if lang != "und":
                    write_atomic(os.path.join(d, "%s.%s.srt" % (stem, lang)), srt_text, mode=0o644)
                    write_atomic(os.path.join(d, "%s.%s.vtt" % (stem, lang)), vtt_text, mode=0o644)
                    written_files += 2
                else:
                    write_atomic(os.path.join(d, stem + ".srt"), srt_text, mode=0o644)
                    write_atomic(os.path.join(d, stem + ".vtt"), vtt_text, mode=0o644)
                    written_files += 2
                vid_touched = True
            elif not clean:
                write_atomic(tp, vtt_text if tr["ext"] == ".vtt" else srt_text, mode=0o644)
                written_files += 1
                vid_touched = True
        # 2. Ensure exact-match default auto-load pair (<exact_stem>.srt + .vtt) exists
        fresh_tracks = subs_find_tracks(vid)
        has_def_srt = any(t["is_default"] and t["ext"] == ".srt" for t in fresh_tracks)
        has_def_vtt = any(t["is_default"] and t["ext"] == ".vtt" for t in fresh_tracks)
        if not (has_def_srt and has_def_vtt):
            best = None
            non_def = [t for t in fresh_tracks if not t.get("needs_rename")] or fresh_tracks
            for pl in pref_langs:
                hit = next((t for t in non_def if t["lang"] == pl and t["ext"] == ".srt"), None) or next((t for t in non_def if t["lang"] == pl), None)
                if hit:
                    best = hit
                    break
            if not best:
                best = next((t for t in non_def if t["ext"] == ".srt"), None) or (non_def[0] if non_def else None)
            if best:
                with open(best["path"], "rb") as f:
                    raw = f.read(SUBS_MAX_BYTES + 1)
                if len(raw) <= SUBS_MAX_BYTES:
                    srt_text, vtt_text, _ = subs_convert_text_pair(raw, src_name=best["name"], lang_hint="" if best["lang"] == "und" else best["lang"])
                    if not has_def_srt:
                        write_atomic(os.path.join(d, stem + ".srt"), srt_text, mode=0o644)
                        written_files += 1
                    if not has_def_vtt:
                        write_atomic(os.path.join(d, stem + ".vtt"), vtt_text, mode=0o644)
                        written_files += 1
                    vid_touched = True
        if vid_touched:
            fixed_videos += 1
    refreshed = subs_list_folder(folder)
    return {
        "ok": True,
        "folder": refreshed["folder"],
        "items": refreshed["items"],
        "fixed_videos": fixed_videos,
        "written_files": written_files,
        "converted_utf8": converted_utf8,
    }


def subs_embed_to_video(video_path, default_lang=""):
    """Losslessly mux subtitle sidecars into <exact_stem>.sub.mp4 (mov_text) or .sub.mkv (srt) with -c:v copy -c:a copy."""
    real_vid = subs_check_media_path(video_path)
    if real_vid.lower().endswith((".sub.mp4", ".sub.mkv")):
        raise ValueError("This file already has embedded subtitles.")
    prefix = ""
    try:
        prefix = cfg().get("prefix") or ""
    except Exception:
        prefix = ""
    ffdir = qb_ffmpeg_dir(prefix)
    if not ffdir:
        raise RuntimeError("ffmpeg is not installed yet — run 'smb movies setup' first.")
    ffbin = os.path.join(ffdir, "ffmpeg")
    tracks = subs_find_tracks(real_vid)
    if not tracks:
        raise ValueError("No subtitle files found next to this movie yet.")
    # Deduplicate by language: prefer exact-stem .srt over .vtt, non-legacy over legacy
    by_lang = {}
    for tr in tracks:
        if tr.get("is_default"):
            continue
        lg = tr["lang"] or "und"
        cur = by_lang.get(lg)
        if not cur:
            by_lang[lg] = tr
        else:
            def _rank(t):
                return (0 if not t.get("needs_rename") else 1, 0 if t["ext"] == ".srt" else 1, 1 if t.get("is_hi") else 0)
            if _rank(tr) < _rank(cur):
                by_lang[lg] = tr
    if not by_lang:
        # Only exact-match default track exists
        def_tr = next((t for t in tracks if t.get("is_default") and t["ext"] == ".srt"), None) or tracks[0]
        by_lang[def_tr["lang"] or "und"] = def_tr
    selected = sorted(by_lang.values(), key=lambda t: (0 if t["lang"] == "ar" else (1 if t["lang"] == "en" else 2), t["lang"]))
    if len(selected) > SUBS_MAX_EMBED_TRACKS:
        raise ValueError("Too many subtitle tracks (%d); maximum is %d embedded tracks." % (len(selected), SUBS_MAX_EMBED_TRACKS))
    want_def = subs_norm_lang(default_lang) if default_lang else ""
    def_idx = 0
    if want_def and want_def != "und":
        for i, tr in enumerate(selected):
            if tr["lang"] == want_def:
                def_idx = i
                break
    d = os.path.dirname(real_vid)
    stem = subs_exact_stem(real_vid)
    in_ext = os.path.splitext(real_vid)[1].lower()
    if in_ext in (".mp4", ".m4v", ".mov"):
        out_path = os.path.join(d, stem + ".sub.mp4")
        sub_codec = "mov_text"
        extra_flags = ["-movflags", "+faststart"]
    else:
        out_path = os.path.join(d, stem + ".sub.mkv")
        sub_codec = "srt"
        extra_flags = []
    if not inside(out_path, STORAGE):
        raise ValueError("Output path must stay inside phone storage.")
    tmp_out = out_path + ".tmp"
    tmp_dir = tempfile.mkdtemp(prefix="a30s_sub_")
    try:
        temp_srts = []
        for idx, tr in enumerate(selected):
            with open(tr["path"], "rb") as f:
                raw = f.read(SUBS_MAX_BYTES + 1)
            if len(raw) > SUBS_MAX_BYTES:
                raise ValueError("Subtitle file %s exceeds 10 MB limit." % tr["name"])
            srt_text, _, _ = subs_convert_text_pair(raw, src_name=tr["name"], lang_hint="" if tr["lang"] == "und" else tr["lang"])
            sp = os.path.join(tmp_dir, "track_%d.srt" % idx)
            with open(sp, "w", encoding="utf-8", newline="\n") as f:
                f.write(srt_text)
            temp_srts.append(sp)
        cmd = [ffbin, "-y", "-hide_banner", "-loglevel", "error", "-i", real_vid]
        for sp in temp_srts:
            cmd += ["-sub_charenc", "UTF-8", "-i", sp]
        cmd += ["-map", "0:v:0", "-map", "0:a?"]
        for idx in range(len(temp_srts)):
            cmd += ["-map", "%d:0" % (idx + 1)]
        cmd += ["-c:v", "copy", "-c:a", "copy", "-c:s", sub_codec]
        for idx, tr in enumerate(selected):
            iso3 = SUBS_LANG_ISO3.get(tr["lang"], "und")
            title = tr["label"] + (" (HI)" if tr.get("is_hi") else "")
            cmd += ["-metadata:s:s:%d" % idx, "language=%s" % iso3,
                    "-metadata:s:s:%d" % idx, "title=%s" % title,
                    "-disposition:s:%d" % idx, "default" if idx == def_idx else "0"]
        cmd += extra_flags + [tmp_out]
        res = subprocess.run(cmd, capture_output=True, text=True, timeout=180, env=mv_env(prefix))
        if res.returncode != 0:
            err_txt = (res.stderr or res.stdout or "").strip()
            raise RuntimeError("ffmpeg failed to embed subtitles: %s" % (err_txt[-300:] or ("exit %d" % res.returncode)))
        os.chmod(tmp_out, 0o644)
        os.replace(tmp_out, out_path)
    finally:
        shutil.rmtree(tmp_dir, ignore_errors=True)
        if os.path.exists(tmp_out):
            try:
                os.remove(tmp_out)
            except OSError:
                pass
    tracks, langs, has_default, needs_fix, emb_name = subs_video_meta(real_vid)
    return {
        "ok": True,
        "output_path": out_path,
        "embedded_name": os.path.basename(out_path),
        "track_count": len(selected),
        "langs": [t["lang"] for t in selected],
        "has_embedded": bool(emb_name),
        "tracks": tracks,
        "track_langs": langs,
        "has_default": has_default,
        "needs_fix": needs_fix,
    }


def subs_search_subdl(query, year, langs, season, episode, c):
    if not c.get("subdl_key"):
        return [], "SubDL API key not set."
    params = {
        "api_key": c["subdl_key"],
        "film_name": query,
        "languages": ",".join(l.upper() for l in langs),
        "subs_per_page": "20",
    }
    if year:
        params["year"] = str(int(year))
    if season is not None and episode is not None:
        params["type"] = "tv"
        params["season_number"] = str(int(season))
        params["episode_number"] = str(int(episode))
    url = "https://api.subdl.com/api/v1/subtitles?" + urllib.parse.urlencode(params)
    j = subs_http_json(url)
    if not j.get("status"):
        return [], str(j.get("error") or "SubDL returned no match.")
    out = []
    for s in (j.get("subtitles") or [])[:30]:
        u_path = str(s.get("url") or "").strip()
        if not u_path.startswith("/"):
            continue
        lg = subs_norm_lang(s.get("lang") or s.get("language") or "")
        out.append({
            "provider": "subdl",
            "id": "subdl:" + u_path,
            "url_path": u_path,
            "file_id": None,
            "lang": lg,
            "lang_label": subs_lang_label(lg),
            "name": str(s.get("subtitle_name") or s.get("name") or s.get("release_name") or "Subtitle"),
            "release": str(s.get("release_name") or ""),
            "author": str(s.get("author") or ""),
            "hi": bool(s.get("hi") or s.get("hearing_impaired")),
            "ai": False,
            "downloads": 0,
            "rating": 0,
            "hash_match": False,
        })
    return out, ""


def subs_search_os(query, year, langs, season, episode, moviehash, c):
    if not c.get("os_key"):
        return [], "OpenSubtitles API key not set."
    params = []
    if query:
        params.append(("query", query))
    if langs:
        params.append(("languages", ",".join(sorted(set(l.lower() for l in langs)))))
    if moviehash:
        params.append(("moviehash", moviehash))
    if year:
        params.append(("year", str(int(year))))
    if season is not None:
        params.append(("season_number", str(int(season))))
    if episode is not None:
        params.append(("episode_number", str(int(episode))))
    params.sort(key=lambda kv: kv[0])
    url = "https://api.opensubtitles.com/api/v1/subtitles?" + urllib.parse.urlencode(params)
    j = subs_http_json(url, headers={"Api-Key": c["os_key"]})
    out = []
    for row in (j.get("data") or [])[:30]:
        attr = row.get("attributes") or {}
        files = attr.get("files") or []
        f0 = files[0] if files else {}
        fid = f0.get("file_id")
        if not fid:
            continue
        lg = subs_norm_lang(attr.get("language") or "")
        out.append({
            "provider": "opensubtitles",
            "id": "os:%s" % fid,
            "url_path": "",
            "file_id": int(fid),
            "lang": lg,
            "lang_label": subs_lang_label(lg),
            "name": str(f0.get("file_name") or attr.get("release") or "Subtitle"),
            "release": str(attr.get("release") or ""),
            "author": str((attr.get("uploader") or {}).get("name") or ""),
            "hi": bool(attr.get("hearing_impaired")),
            "ai": bool(attr.get("ai_translated")),
            "downloads": int(attr.get("download_count") or 0),
            "rating": float(attr.get("ratings") or 0),
            "hash_match": bool(moviehash and attr.get("moviehash_match")),
        })
    return out, ""


def subs_os_login(c, force=False):
    if not c.get("os_key"):
        raise ValueError("OpenSubtitles API key is not saved.")
    if not c.get("os_user") or not c.get("os_pass"):
        raise ValueError("OpenSubtitles downloads need a free OpenSubtitles username and password saved in Subtitle settings (SubDL only needs an API key).")
    now = time.time()
    if not force and SUBS_OS_JWT["token"] and SUBS_OS_JWT["user"] == c["os_user"] and now < SUBS_OS_JWT["exp"]:
        return SUBS_OS_JWT["token"]
    j = subs_http_json(
        "https://api.opensubtitles.com/api/v1/login",
        method="POST",
        headers={"Api-Key": c["os_key"]},
        body={"username": c["os_user"], "password": c["os_pass"]},
    )
    tok = str(j.get("token") or "")
    if not tok:
        raise RuntimeError("OpenSubtitles login did not return a session token.")
    SUBS_OS_JWT.update(token=tok, user=c["os_user"], exp=now + 6 * 3600)
    return tok


def subs_download_subdl(url_path, c, match_hint="", season=None, episode=None):
    if not c.get("subdl_key"):
        raise ValueError("SubDL API key is not saved.")
    p = str(url_path or "").strip()
    if not p.startswith("/") or ".." in p:
        raise ValueError("Invalid SubDL download path.")
    url = "https://dl.subdl.com" + p + ("&" if "?" in p else "?") + urllib.parse.urlencode({"api_key": c["subdl_key"]})
    _, raw, _ = subs_http_bytes(url, headers={"x-api-key": c["subdl_key"]})
    if raw[:2] == b"PK":
        return subs_extract_from_zip(raw, match_hint=match_hint, season=season, episode=episode)
    return "subtitle.srt", raw


def subs_download_os(file_id, c, match_hint="", season=None, episode=None):
    fid = int(file_id)
    tok = subs_os_login(c, force=False)
    try:
        j = subs_http_json(
            "https://api.opensubtitles.com/api/v1/download",
            method="POST",
            headers={"Api-Key": c["os_key"], "Authorization": "Bearer " + tok},
            body={"file_id": fid},
        )
    except RuntimeError as e:
        if "HTTP 401" in str(e):
            tok = subs_os_login(c, force=True)
            j = subs_http_json(
                "https://api.opensubtitles.com/api/v1/download",
                method="POST",
                headers={"Api-Key": c["os_key"], "Authorization": "Bearer " + tok},
                body={"file_id": fid},
            )
        else:
            raise
    link = str(j.get("link") or "").strip()
    if not link:
        raise RuntimeError("OpenSubtitles did not return a download link.")
    fname = str(j.get("file_name") or "subtitle.srt")
    _, raw, _ = subs_http_bytes(link)
    if raw[:2] == b"PK":
        return subs_extract_from_zip(raw, match_hint=match_hint, season=season, episode=episode)
    return fname, raw


def api_subs_config_get():
    return subs_public_cfg()


def api_subs_config_save(d):
    res = subs_save_cfg(d)
    audit("updated subtitle settings", "system")
    return {"ok": True, "config": res}


def api_subs_list(folder):
    if not folder:
        default = os.path.join(cfg().get("share_path") or STORAGE + "/emulated/0", "Movies")
        if os.path.isdir(default):
            folder = default
        else:
            return {"folder": "", "items": [], "truncated": False}
    return subs_list_folder(folder)


def api_subs_search(d):
    c = subs_load_cfg()
    video_path = str(d.get("video_path") or "").strip()
    real_vid = subs_check_media_path(video_path) if video_path else ""
    query = str(d.get("query") or "").strip()
    if not query and real_vid:
        query = subs_clean_query(os.path.basename(real_vid))["query"]
    if not query:
        raise ValueError("Enter a movie or show name to search.")
    year = None
    if str(d.get("year") or "").strip().isdigit():
        yv = int(str(d["year"]).strip())
        if 1900 <= yv <= 2099:
            year = yv
    season = int(d["season"]) if str(d.get("season") or "").strip().isdigit() else None
    episode = int(d["episode"]) if str(d.get("episode") or "").strip().isdigit() else None
    langs = []
    raw_langs = d.get("langs") if isinstance(d.get("langs"), list) else c["default_langs"]
    for x in raw_langs:
        lc = subs_norm_lang(x)
        if lc != "und" and lc not in langs:
            langs.append(lc)
    if not langs:
        langs = ["ar", "en"]
    prov = str(d.get("provider") or c["provider"] or "both").lower()
    if prov not in ("both", "subdl", "opensubtitles"):
        prov = "both"
    use_hash = bool(d.get("use_hash", True)) and bool(real_vid)
    moviehash = subs_movie_hash(real_vid) if (use_hash and prov in ("both", "opensubtitles") and c.get("os_key")) else ""

    results = []
    warnings = []
    want_subdl = prov in ("both", "subdl")
    want_os = prov in ("both", "opensubtitles")
    if want_subdl:
        try:
            r, w = subs_search_subdl(query, year, langs, season, episode, c)
            results.extend(r)
            if w:
                warnings.append(w)
        except Exception as e:
            warnings.append("SubDL: %s" % e)
    if want_os:
        try:
            r, w = subs_search_os(query, year, langs, season, episode, moviehash, c)
            results.extend(r)
            if w:
                warnings.append(w)
        except Exception as e:
            warnings.append("OpenSubtitles: %s" % e)
    # Sort: hash matches first, then requested language order, then downloads/rating
    lorder = {lg: i for i, lg in enumerate(langs)}
    results.sort(key=lambda r: (
        0 if r.get("hash_match") else 1,
        lorder.get(r.get("lang"), 99),
        0 if r.get("provider") == "subdl" else 1,
        -(r.get("downloads") or 0),
    ))
    return {"ok": True, "query": query, "moviehash": moviehash, "results": results, "warnings": warnings}


def api_subs_download(d):
    c = subs_load_cfg()
    video_path = str(d.get("video_path") or "").strip()
    real_vid = subs_check_media_path(video_path)
    prov = str(d.get("provider") or "").lower()
    lang = subs_norm_lang(d.get("lang") or "en")
    season = int(d["season"]) if str(d.get("season") or "").strip().isdigit() else None
    episode = int(d["episode"]) if str(d.get("episode") or "").strip().isdigit() else None
    hint = str(d.get("release") or os.path.basename(real_vid))
    overwrite = bool(d["overwrite"]) if "overwrite" in d else c["overwrite"]
    make_default = bool(d["make_default"]) if "make_default" in d else c["make_default"]
    if prov == "subdl":
        src_name, raw = subs_download_subdl(d.get("url_path"), c, match_hint=hint, season=season, episode=episode)
    elif prov == "opensubtitles":
        src_name, raw = subs_download_os(d.get("file_id"), c, match_hint=hint, season=season, episode=episode)
    else:
        raise ValueError("Unsupported subtitle provider.")
    saved = subs_save_pair(real_vid, lang, raw, src_name=src_name, overwrite=overwrite, make_default=make_default)
    tracks, langs, has_default, needs_fix, emb_name = subs_video_meta(real_vid)
    audit("downloaded %s subtitle (%s) for %s" % (saved["label"], prov, os.path.basename(real_vid)), "system")
    return {
        "ok": True, "saved": saved, "tracks": tracks, "track_langs": langs,
        "has_default": has_default, "needs_fix": needs_fix,
        "has_embedded": bool(emb_name), "embedded_name": emb_name,
    }


def api_subs_delete(d):
    sub_path = subs_check_sub_path(str(d.get("path") or ""))
    video_path = str(d.get("video_path") or "").strip()
    os.remove(sub_path)
    audit("deleted subtitle %s" % os.path.basename(sub_path), "system")
    if video_path:
        tracks, langs, has_default, needs_fix, emb_name = subs_video_meta(subs_check_media_path(video_path))
        return {
            "ok": True, "tracks": tracks, "track_langs": langs,
            "has_default": has_default, "needs_fix": needs_fix,
            "has_embedded": bool(emb_name), "embedded_name": emb_name,
        }
    return {"ok": True, "tracks": []}


def api_subs_set_default(d):
    res = subs_set_default(str(d.get("video_path") or "").strip(), str(d.get("path") or "").strip())
    audit("set default subtitle %s" % res["srt_name"], "system")
    return res


def api_subs_fix_names(d):
    folder = str(d.get("folder") or "").strip()
    if not folder:
        raise ValueError("Choose a movies folder first.")
    res = subs_fix_names(folder)
    audit("fixed subtitle names for %d movie(s) (%d file(s))" % (res["fixed_videos"], res["written_files"]), "system")
    return res


def api_subs_embed(d):
    res = subs_embed_to_video(str(d.get("video_path") or "").strip(), str(d.get("default_lang") or "").strip())
    audit("embedded %d subtitle track(s) into %s" % (res["track_count"], res["embedded_name"]), "system")
    return res


def api_subs_quantum_restart():
    be = fb_backend()
    if be != "quantum":
        raise ValueError("FileBrowser Quantum is not the active web backend.")
    notes = []
    qb_reload(notes, force=True)
    qs = subs_quantum_status()
    audit("restarted FileBrowser Quantum for subtitles (level %d)" % qs["level"], "web")
    return {"ok": True, "quantum": qs, "notes": notes}


# ---------------------------------------------------------------- web page

PAGE = r"""<!doctype html><html lang=en data-theme=dark data-accent=green data-bg=mesh data-card=elevated data-radius=standard data-density=comfy data-font=md data-motion=on><head><meta charset=utf-8>
<meta name=viewport content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name=color-scheme content="dark light">
<title>RootSMB</title>
<script>try{var _p=function(k,d){return localStorage.getItem(k)||d},_t=_p('a30s_theme','dark'),_de=document.documentElement.dataset;_de.theme=_t==='amoled'?'amoled':(_t==='dark'||(_t==='auto'&&matchMedia('(prefers-color-scheme: dark)').matches))?'dark':'light';_de.accent=_p('a30s_accent','green');_de.bg=_p('a30s_bg','mesh');_de.card=_p('a30s_card','elevated');_de.radius=_p('a30s_radius','standard');_de.density=_p('a30s_density','comfy');_de.font=_p('a30s_font','md');_de.motion=_p('a30s_motion','on')}catch(e){}</script>
<style>
:root{--acrgb:4,120,87;--ac:rgb(var(--acrgb));--ac2rgb:2,132,199;--on-ac:#ffffff;--ac-tx:rgb(var(--acrgb));--bg:#edf2f7;--bg-mesh:radial-gradient(60% 45% at 8% -5%,rgba(var(--acrgb),.14),transparent 70%),radial-gradient(50% 42% at 96% 12%,rgba(var(--ac2rgb),.12),transparent 70%),radial-gradient(45% 40% at 50% 105%,rgba(var(--acrgb),.07),transparent 70%),radial-gradient(rgba(15,23,42,.058) 1px,transparent 1px);--hdr:rgba(237,242,247,.90);--card:rgba(255,255,255,.97);--card-solid:#ffffff;--tx:#09111e;--mut:#4c5f76;--ln:rgba(15,23,42,.09);--ln-hi:rgba(15,23,42,.18);--chip:rgba(226,232,240,.80);--ok:#047857;--okbg:#d1fae5;--okrgb:4,120,87;--bad:#e11d48;--badbg:#ffe4e6;--warn:#b45309;--warnbg:#fef3c7;--sh:0 1px 2px rgba(15,23,42,.05),0 12px 28px -12px rgba(15,23,42,.12),inset 0 1px 0 rgba(255,255,255,.96);--sh-lg:0 24px 58px -16px rgba(15,23,42,.22),inset 0 1px 0 rgba(255,255,255,.96);--nav-bg:rgba(255,255,255,.94);--nav-sh:0 14px 36px -6px rgba(15,23,42,.16),0 1px 0 rgba(255,255,255,.9) inset;--rad-card:20px;--rad-btn:13px;--rad-in:13px;--pad-card:18px;--gap-card:13px;--fs:15.5px;color-scheme:light}
:root[data-theme=dark]{--acrgb:16,217,142;--ac2rgb:45,212,247;--on-ac:#021f15;--ac-tx:rgb(var(--acrgb));--bg:#05080d;--bg-mesh:radial-gradient(62% 48% at 10% -6%,rgba(var(--acrgb),.16),transparent 68%),radial-gradient(52% 44% at 96% 18%,rgba(var(--ac2rgb),.13),transparent 68%),radial-gradient(48% 42% at 22% 104%,rgba(var(--acrgb),.09),transparent 68%),radial-gradient(rgba(148,163,184,.085) 1px,transparent 1px);--hdr:rgba(5,8,13,.88);--card:rgba(13,20,32,.97);--card-solid:#0d1420;--tx:#f1f5fa;--mut:#92a7bf;--ln:rgba(148,163,184,.14);--ln-hi:rgba(148,163,184,.27);--chip:rgba(24,36,54,.88);--ok:#34eba5;--okbg:rgba(16,217,142,.15);--okrgb:16,217,142;--bad:#ff6b7f;--badbg:rgba(255,92,114,.15);--warn:#fbbf24;--warnbg:rgba(251,191,36,.15);--sh:0 1px 0 rgba(255,255,255,.06) inset,0 14px 36px -14px rgba(0,0,0,.66);--sh-lg:0 28px 68px -18px rgba(0,0,0,.84),inset 0 1px 0 rgba(255,255,255,.08);--nav-bg:rgba(10,15,24,.94);--nav-sh:0 18px 44px -10px rgba(0,0,0,.78),inset 0 1px 0 rgba(255,255,255,.08);color-scheme:dark}
:root[data-theme=amoled]{--acrgb:16,217,142;--ac2rgb:45,212,247;--on-ac:#021f15;--ac-tx:rgb(var(--acrgb));--bg:#000000;--bg-mesh:radial-gradient(58% 44% at 10% -6%,rgba(var(--acrgb),.11),transparent 68%),radial-gradient(48% 40% at 96% 18%,rgba(var(--ac2rgb),.08),transparent 68%),radial-gradient(rgba(148,163,184,.065) 1px,transparent 1px);--hdr:rgba(0,0,0,.90);--card:#070a0f;--card-solid:#070a0f;--tx:#f5f8fc;--mut:#8fa4bc;--ln:rgba(148,163,184,.16);--ln-hi:rgba(148,163,184,.30);--chip:#101620;--ok:#34eba5;--okbg:rgba(16,217,142,.15);--okrgb:16,217,142;--bad:#ff6b7f;--badbg:rgba(255,92,114,.16);--warn:#fbbf24;--warnbg:rgba(251,191,36,.16);--sh:0 1px 0 rgba(255,255,255,.05) inset,0 10px 28px -12px rgba(0,0,0,.9);--sh-lg:0 24px 60px -16px rgba(0,0,0,.95),inset 0 1px 0 rgba(255,255,255,.08);--nav-bg:rgba(5,7,11,.96);--nav-sh:0 18px 42px -10px rgba(0,0,0,.95),inset 0 1px 0 rgba(255,255,255,.07);color-scheme:dark}
:root[data-accent=blue]{--acrgb:37,99,235;--ac2rgb:14,165,233;--on-ac:#ffffff;--ac-tx:rgb(var(--acrgb))}
:root[data-theme=dark][data-accent=blue],:root[data-theme=amoled][data-accent=blue]{--acrgb:59,130,246;--ac2rgb:56,189,248;--on-ac:#04152d;--ac-tx:#60a5fa}
:root[data-accent=green]{--acrgb:4,120,87;--ac2rgb:2,132,199;--on-ac:#ffffff;--ac-tx:rgb(var(--acrgb))}
:root[data-theme=dark][data-accent=green],:root[data-theme=amoled][data-accent=green]{--acrgb:16,217,142;--ac2rgb:45,212,247;--on-ac:#021f15;--ac-tx:#34eba5}
:root[data-accent=purple]{--acrgb:124,58,237;--ac2rgb:219,39,119;--on-ac:#ffffff;--ac-tx:rgb(var(--acrgb))}
:root[data-theme=dark][data-accent=purple],:root[data-theme=amoled][data-accent=purple]{--acrgb:168,85,247;--ac2rgb:236,72,153;--on-ac:#1e0635;--ac-tx:#c084fc}
:root[data-accent=orange]{--acrgb:234,88,12;--ac2rgb:217,119,6;--on-ac:#ffffff;--ac-tx:rgb(var(--acrgb))}
:root[data-theme=dark][data-accent=orange],:root[data-theme=amoled][data-accent=orange]{--acrgb:249,115,22;--ac2rgb:251,191,36;--on-ac:#240d01;--ac-tx:#fb923c}
:root[data-accent=pink]{--acrgb:219,39,119;--ac2rgb:124,58,237;--on-ac:#ffffff;--ac-tx:rgb(var(--acrgb))}
:root[data-theme=dark][data-accent=pink],:root[data-theme=amoled][data-accent=pink]{--acrgb:236,72,153;--ac2rgb:168,85,247;--on-ac:#2c061b;--ac-tx:#f472b6}
:root[data-accent=red]{--acrgb:220,38,38;--ac2rgb:234,88,12;--on-ac:#ffffff;--ac-tx:rgb(var(--acrgb))}
:root[data-theme=dark][data-accent=red],:root[data-theme=amoled][data-accent=red]{--acrgb:239,68,68;--ac2rgb:249,115,22;--on-ac:#2f0505;--ac-tx:#f87171}
:root[data-bg=aurora]{--bg-mesh:radial-gradient(62% 48% at 10% -6%,rgba(var(--acrgb),.15),transparent 68%),radial-gradient(52% 44% at 96% 18%,rgba(var(--ac2rgb),.12),transparent 68%)}
:root[data-bg=flat] body::before{display:none}
:root[data-card=flat]{--sh:none;--sh-lg:0 18px 44px -16px rgba(0,0,0,.5)}
:root[data-card=flat] .card,:root[data-card=flat] .kpi{border-color:var(--ln-hi)}
:root[data-card=flat] .card::before{display:none}
:root[data-radius=soft]{--rad-card:26px;--rad-btn:18px;--rad-in:16px}
:root[data-radius=sharp]{--rad-card:10px;--rad-btn:7px;--rad-in:7px}
:root[data-density=compact]{--pad-card:12px;--gap-card:9px}
:root[data-density=compact] .frow{padding:7px 6px}
:root[data-density=compact] .kpi{padding:9px 11px}
:root[data-density=compact] .btn.big{padding:11px}
:root[data-font=sm]{--fs:14px}
:root[data-font=lg]{--fs:17px}
:root[data-motion=off] *,:root[data-motion=off] *::before,:root[data-motion=off] *::after{animation-duration:.01ms!important;animation-iteration-count:1!important;transition-duration:.01ms!important}
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html{-webkit-text-size-adjust:100%;scroll-behavior:smooth}
body{margin:0;min-height:100vh;background-color:var(--bg);color:var(--tx);font:var(--fs)/1.48 "Plus Jakarta Sans","Inter","SF Pro Text","Segoe UI Variable",system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;font-variant-numeric:tabular-nums;overflow-x:hidden}
body::before{content:"";position:fixed;inset:0;z-index:-1;pointer-events:none;background-image:var(--bg-mesh);background-size:auto,auto,auto,24px 24px;transform:translateZ(0);contain:strict}
:root[data-bg=aurora] body::before{background-size:auto,auto}
:root[data-theme=amoled][data-bg=mesh] body::before{background-size:auto,auto,24px 24px}
:focus-visible{outline:2px solid var(--ac);outline-offset:2px}
::-webkit-scrollbar{width:8px;height:8px}::-webkit-scrollbar-track{background:transparent}::-webkit-scrollbar-thumb{background:var(--ln-hi);border-radius:999px}::-webkit-scrollbar-thumb:hover{background:rgba(var(--acrgb),.48)}
.wrap{max-width:780px;margin:0 auto;padding:0 14px calc(112px + env(safe-area-inset-bottom))}
svg.i{width:19px;height:19px;stroke:currentColor;fill:none;stroke-width:2;stroke-linecap:round;stroke-linejoin:round;flex:none}
svg.i.s{width:15px;height:15px}svg.i.l{width:24px;height:24px}
.hdr{position:sticky;top:0;z-index:8;margin:0 -14px 14px;padding:calc(12px + env(safe-area-inset-top)) 16px 12px;background:var(--hdr);-webkit-backdrop-filter:blur(22px) saturate(1.55);backdrop-filter:blur(22px) saturate(1.55);border-bottom:1px solid var(--ln);display:flex;align-items:center;gap:12px}
.logo{width:42px;height:42px;border-radius:14px;background:linear-gradient(135deg,rgb(var(--acrgb)),rgb(var(--ac2rgb)));color:var(--on-ac);display:grid;place-items:center;flex:none;font-weight:850;font-size:19px;letter-spacing:-.04em;box-shadow:0 8px 22px -4px rgba(var(--acrgb),.48),inset 0 1px 0 rgba(255,255,255,.45)}
h1{font-size:19px;font-weight:800;margin:0;line-height:1.18;letter-spacing:-.025em}h2{font-size:17px;font-weight:750;margin:0 0 3px;letter-spacing:-.02em}
.sub{color:var(--mut);font-size:13px;margin:2px 0;word-break:break-word;line-height:1.42}
.grow{flex:1;min-width:0}
.ibtn{width:42px;height:42px;border:1px solid var(--ln);border-radius:var(--rad-btn);background:var(--chip);color:var(--tx);display:grid;place-items:center;flex:none;cursor:pointer;transition:transform .12s ease,border-color .16s ease,background-color .16s ease}
.ibtn:hover{border-color:rgba(var(--acrgb),.52);background:rgba(var(--acrgb),.13)}
.ibtn:active{transform:scale(.92)}
.ibtn.ac{color:var(--ac-tx);border-color:rgba(var(--acrgb),.32);background:rgba(var(--acrgb),.11)}
.ibtn.spin svg{animation:spin .7s linear infinite}
@keyframes spin{to{transform:rotate(360deg)}}
.pills{display:flex;flex-wrap:wrap;gap:7px;margin:0 0 16px}
.chip{display:inline-flex;align-items:center;gap:5.5px;font-size:12px;font-weight:650;letter-spacing:.01em;border-radius:999px;padding:4px 11px;background:var(--chip);color:var(--mut);border:1px solid var(--ln);white-space:nowrap;text-decoration:none;transition:border-color .15s ease,transform .12s ease}
a.chip:hover{border-color:rgba(var(--acrgb),.55);transform:translateY(-1px)}
.chip.ok{background:var(--okbg);color:var(--ok);border-color:rgba(var(--okrgb),.32)}
.chip.bad{background:var(--badbg);color:var(--bad);border-color:rgba(255,92,114,.32)}
.chip.warn{background:var(--warnbg);color:var(--warn);border-color:rgba(251,191,36,.32)}
.chip.ac{background:rgba(var(--acrgb),.14);color:var(--ac-tx);border-color:rgba(var(--acrgb),.34)}
.chip.info{background:rgba(var(--ac2rgb),.14);color:rgb(var(--ac2rgb));border-color:rgba(var(--ac2rgb),.32)}
.sacts{display:flex;align-items:center;gap:6px;flex:none;flex-wrap:wrap}
.card{position:relative;background:var(--card);border:1px solid var(--ln);border-radius:var(--rad-card);padding:var(--pad-card);margin:0 0 var(--gap-card);box-shadow:var(--sh);contain:layout style;transition:border-color .18s ease,transform .15s ease}
.card::before{content:"";position:absolute;left:18px;right:18px;top:0;height:1px;background:linear-gradient(90deg,transparent,rgba(255,255,255,.20),rgba(var(--acrgb),.30),transparent);pointer-events:none;border-radius:999px}
:root[data-theme=light] .card::before{background:linear-gradient(90deg,transparent,rgba(255,255,255,.95),transparent)}
.card:hover{border-color:rgba(var(--acrgb),.30)}
#app.anim .card{animation:rise .22s cubic-bezier(.22,1,.36,1) both}
#app.anim .card:nth-child(2){animation-delay:.02s}#app.anim .card:nth-child(3){animation-delay:.04s}#app.anim .card:nth-child(4){animation-delay:.06s}#app.anim .card:nth-child(5){animation-delay:.08s}
.card.off{opacity:.64}
@keyframes rise{from{opacity:0;transform:translateY(6px)}to{opacity:1;transform:none}}
@keyframes dotPing{0%{transform:scale(.62);opacity:.68}100%{transform:scale(1.62);opacity:0}}
.row{display:flex;align-items:center;gap:12px}
.av{width:44px;height:44px;border-radius:var(--rad-btn);display:grid;place-items:center;color:#fff;font-weight:800;font-size:17px;flex:none;box-shadow:0 6px 16px -6px rgba(0,0,0,.42),inset 0 1px 0 rgba(255,255,255,.32);text-shadow:0 1px 2px rgba(0,0,0,.22)}
.frow{display:flex;align-items:center;gap:11px;padding:11px 6px;margin:0 -6px;border-top:1px solid var(--ln);border-radius:10px;transition:background-color .14s ease}
.frow:hover{background:rgba(148,163,184,.06)}
.frow .fi{color:var(--mut)}
.fname{font-weight:650;word-break:break-word;font-size:14.5px}
.btns{display:flex;flex-wrap:wrap;gap:8px;margin-top:14px}
.btn{display:inline-flex;align-items:center;justify-content:center;gap:7px;border:1px solid rgba(255,255,255,.16);border-radius:var(--rad-btn);background:linear-gradient(135deg,rgb(var(--acrgb)),rgba(var(--acrgb),.86));color:var(--on-ac);padding:10px 16px;font-size:14.5px;font-weight:750;letter-spacing:-.005em;box-shadow:0 8px 20px -7px rgba(var(--acrgb),.58),inset 0 1px 0 rgba(255,255,255,.30);transition:transform .12s ease,filter .14s ease,border-color .15s ease;cursor:pointer;text-decoration:none}
.btn:hover:not(:disabled){filter:brightness(1.07);transform:translateY(-1px)}
.btn:active:not(:disabled){transform:scale(.96)}
.btn:disabled,.mini:disabled{opacity:.52;cursor:not-allowed;filter:none;transform:none}
.btn.g{background:var(--chip);color:var(--tx);border-color:var(--ln);box-shadow:inset 0 1px 0 rgba(255,255,255,.04)}
.btn.g:hover:not(:disabled){background:rgba(var(--acrgb),.12);border-color:rgba(var(--acrgb),.42);filter:none}
.btn.danger{background:var(--badbg);color:var(--bad);border-color:rgba(255,92,114,.34);box-shadow:none}
.btn.danger:hover:not(:disabled){border-color:rgba(255,92,114,.62);filter:none}
.btn.big{width:100%;padding:14px;font-size:15.5px;border-radius:var(--rad-btn)}
.btn.sm{padding:8px 13px;font-size:13px;border-radius:calc(var(--rad-btn) - 2px);min-height:38px}
.mini{border:1px solid var(--ln);border-radius:calc(var(--rad-btn) - 3px);background:var(--chip);color:var(--tx);padding:6px 12px;min-height:36px;font-size:12.5px;font-weight:650;display:inline-flex;align-items:center;gap:5px;cursor:pointer;text-decoration:none;transition:transform .1s ease,border-color .15s ease,background-color .15s ease}
.mini:hover:not(:disabled){border-color:rgba(var(--acrgb),.45);background:rgba(var(--acrgb),.10)}
.mini:active:not(:disabled){transform:scale(.95)}
.mini.ok{background:var(--okbg);color:var(--ok);border-color:rgba(var(--okrgb),.35)}
.mini.bad{color:var(--bad);border-color:rgba(255,92,114,.25)}
.mini.bad:hover:not(:disabled){background:var(--badbg);border-color:rgba(255,92,114,.55)}
input,select,textarea{width:100%;background:rgba(0,0,0,.04);color:var(--tx);border:1px solid var(--ln-hi);border-radius:var(--rad-in);padding:12px 13px;font-size:15.5px;font-family:inherit;margin:5px 0 12px;transition:border-color .15s ease,box-shadow .15s ease}
:root[data-theme=dark] input,:root[data-theme=dark] select,:root[data-theme=dark] textarea,:root[data-theme=amoled] input,:root[data-theme=amoled] select,:root[data-theme=amoled] textarea{background:rgba(3,6,11,.78)}
input:focus,select:focus,textarea:focus{outline:none;border-color:var(--ac);box-shadow:0 0 0 3.5px rgba(var(--acrgb),.22)}
input:disabled,select:disabled,textarea:disabled{opacity:.58}
label,.sec{font-size:11.5px;font-weight:750;color:var(--mut);display:block;letter-spacing:.075em;text-transform:uppercase}.hint{font-weight:450;text-transform:none;letter-spacing:0}
.pw{display:flex;gap:8px;align-items:flex-start;flex-wrap:wrap}.pw input{flex:1 1 180px;margin-bottom:0}.pw .btn{padding:12px 14px;margin-top:5px}
.seg{display:flex;flex-wrap:wrap;background:var(--chip);border:1px solid var(--ln);border-radius:var(--rad-btn);padding:3.5px;flex:none;gap:3px}
.seg button{flex:1 1 auto;min-width:58px;border:0;background:none;color:var(--mut);padding:7.5px 9px;border-radius:calc(var(--rad-btn) - 3px);font-size:12.5px;font-weight:650;cursor:pointer;transition:background-color .16s ease,color .16s ease}
.seg button.on{background:var(--ac);color:var(--on-ac);box-shadow:0 4px 12px -4px rgba(var(--acrgb),.52)}
.bar{display:flex;align-items:center;gap:12px;padding:calc(14px + env(safe-area-inset-top)) 0 14px}
.crumbs{display:flex;flex-wrap:wrap;gap:4px;margin:10px 0;font-size:13.5px}.crumbs span{color:var(--ac-tx);font-weight:650;cursor:pointer}.crumbs span:hover{text-decoration:underline}.crumbs i{color:var(--mut);font-style:normal}
.quick{display:flex;gap:8px;flex-wrap:wrap}
.dir{display:flex;align-items:center;gap:10px;padding:12px 6px;margin:0 -6px;border-top:1px solid var(--ln);border-radius:10px;transition:background-color .14s ease}.dir:hover{background:rgba(var(--acrgb),.06)}.dir .nm{flex:1;min-width:0;word-break:break-all;font-weight:650;cursor:pointer}
.empty{text-align:center;color:var(--mut);padding:34px 14px}.empty .big{width:58px;height:58px;border-radius:20px;background:linear-gradient(135deg,rgba(var(--acrgb),.16),rgba(var(--ac2rgb),.10));border:1px solid rgba(var(--acrgb),.26);display:grid;place-items:center;margin:0 auto 12px;color:var(--ac-tx)}
.ci{border-top:1px solid var(--ln);margin-top:14px;padding-top:12px}
.kv{display:flex;align-items:center;gap:8px;margin:7px 0;font-size:13.5px}.kv span{width:78px;color:var(--mut);flex:none;font-weight:600}
.kv code{flex:1;min-width:0;word-break:break-all;background:var(--chip);border:1px solid var(--ln);border-radius:9px;padding:6px 10px;font:12.5px/1.35 ui-monospace,"JetBrains Mono",Menlo,Consolas,monospace}
.note{font-size:12.5px;color:var(--mut);margin:8px 0 0;line-height:1.45}
.msg{padding:11px 14px;border-radius:13px;margin:0 0 12px;font-size:13.5px;border:1px solid transparent;display:flex;align-items:flex-start;gap:8px}.msg.bad{background:var(--badbg);color:var(--bad);border-color:rgba(255,92,114,.32)}.msg.ok{background:var(--okbg);color:var(--ok);border-color:rgba(var(--okrgb),.32)}
.chk{display:flex;gap:9px;align-items:center;margin:4px 0 14px;font-weight:550;color:var(--tx);font-size:14px;text-transform:none;letter-spacing:0;cursor:pointer}.chk input{width:auto;margin:0;accent-color:var(--ac)}
.modal{position:fixed;inset:0;background:rgba(2,6,14,.68);-webkit-backdrop-filter:blur(10px);backdrop-filter:blur(10px);display:grid;place-items:center;padding:16px;z-index:40;overflow-y:auto}
.modal .card{max-width:420px;width:100%;margin:auto;box-shadow:var(--sh-lg);border-color:var(--ln-hi)}
.modal.wide .card{max-width:520px;max-height:88vh;overflow-y:auto}
#toast{position:fixed;left:50%;bottom:calc(96px + env(safe-area-inset-bottom));transform:translate(-50%,12px);max-width:90%;padding:11px 18px;border-radius:var(--rad-btn);background:rgba(15,23,42,.95);-webkit-backdrop-filter:blur(14px);backdrop-filter:blur(14px);border:1px solid rgba(148,163,184,.28);color:#f8fafc;font-size:13.5px;font-weight:600;opacity:0;pointer-events:none;transition:opacity .2s ease,transform .2s ease;z-index:50;text-align:center;box-shadow:0 14px 32px rgba(0,0,0,.42)}
#toast.show{opacity:1;transform:translate(-50%,0)}#toast.bad{background:rgba(190,18,60,.96);border-color:rgba(255,150,170,.38)}
ul{margin:8px 0 0;padding-left:20px;color:var(--mut);font-size:13.5px}li{margin:5px 0}
.nav{position:fixed;left:10px;right:10px;bottom:max(8px,env(safe-area-inset-bottom));z-index:9;background:var(--nav-bg);-webkit-backdrop-filter:blur(22px) saturate(1.65);backdrop-filter:blur(22px) saturate(1.65);border:1px solid var(--ln-hi);border-radius:var(--rad-card);padding:6px;box-shadow:var(--nav-sh)}
.nav .brand{display:none}
.nav .in{display:flex;max-width:760px;margin:0 auto;gap:2px;overflow-x:auto;scrollbar-width:none}.nav .in::-webkit-scrollbar{display:none}
.nav button{flex:1;min-width:54px;border:0;background:none;color:var(--mut);padding:7px 4px;border-radius:calc(var(--rad-card) - 6px);font-size:10.5px;font-weight:650;display:flex;flex-direction:column;align-items:center;gap:3px;cursor:pointer;transition:background-color .16s ease,color .16s ease,transform .1s ease}
.nav button:hover{color:var(--tx);background:rgba(148,163,184,.09)}
.nav button:active{transform:scale(.94)}
.nav button.on{color:var(--ac-tx);background:rgba(var(--acrgb),.16);box-shadow:inset 0 0 0 1px rgba(var(--acrgb),.32)}
.nav.six button{font-size:10px}.nav.seven button,.nav.eight button{font-size:9.5px;min-width:52px;padding:7px 3px}.nav.seven button span,.nav.eight button span{white-space:nowrap}
.dot{width:10px;height:10px;border-radius:50%;flex:none;background:var(--mut)}.dot.ok{position:relative;background:var(--ok)}.dot.ok::after{content:"";position:absolute;inset:-4px;border-radius:50%;border:2px solid var(--ok);opacity:0;pointer-events:none;animation:dotPing 2.2s ease-out infinite;will-change:transform,opacity}.dot.bad{background:var(--bad);box-shadow:0 0 0 4px var(--badbg)}.dot.warn{background:#f59e0b;box-shadow:0 0 0 4px var(--warnbg)}
.hero{display:flex;align-items:center;gap:14px}.ring{width:50px;height:50px;border-radius:var(--rad-btn);display:grid;place-items:center;flex:none;border:1px solid transparent}
.ring.ok{background:var(--okbg);color:var(--ok);border-color:rgba(var(--okrgb),.32)}.ring.bad{background:var(--badbg);color:var(--bad);border-color:rgba(255,92,114,.34)}.ring.warn{background:var(--warnbg);color:var(--warn);border-color:rgba(251,191,36,.34)}
.tiles{display:grid;grid-template-columns:1fr 1fr;gap:10px}
.kpis{display:grid;grid-template-columns:repeat(2,1fr);gap:9px;margin:0 0 var(--gap-card)}
.kpis.three{grid-template-columns:repeat(3,1fr)}
.kpi{background:var(--card);border:1px solid var(--ln);border-radius:calc(var(--rad-card) - 4px);padding:12px 14px;box-shadow:var(--sh);transition:border-color .16s ease,transform .14s ease}.kpi:hover{border-color:rgba(var(--acrgb),.38);transform:translateY(-1px)}
.kpi .kn{font-size:22px;font-weight:800;line-height:1.12;letter-spacing:-.025em}.kpi .kl{font-size:11px;font-weight:700;color:var(--mut);text-transform:uppercase;letter-spacing:.06em;margin-top:3px}
.kpi.ok .kn{color:var(--ok)}.kpi.warn .kn{color:var(--warn)}.kpi.bad .kn{color:var(--bad)}.kpi.ac .kn{color:var(--ac-tx)}
.qbar{display:flex;flex-wrap:wrap;gap:8px;margin-top:12px}
.pws{margin-top:8px}.pws-bar{height:5px;border-radius:999px;background:var(--ln);overflow:hidden}.pws-bar i{display:block;height:100%;border-radius:999px;transition:width .24s ease,background-color .24s ease}
.pws-lbl{font-size:11.5px;font-weight:650;color:var(--mut);margin-top:4px;display:flex;justify-content:space-between;align-items:center}
.tile{background:var(--chip);border:1px solid var(--ln);border-radius:calc(var(--rad-card) - 4px);padding:14px;contain:layout style;transition:border-color .16s ease}.tile:hover{border-color:var(--ln-hi)}.tile .v{font-size:23px;font-weight:800;line-height:1.15;letter-spacing:-.025em}.tile .k{font-size:11.5px;color:var(--mut);font-weight:700;text-transform:uppercase;letter-spacing:.05em;display:flex;align-items:center;gap:6px;margin-bottom:5px}
.meter{height:8px;border-radius:999px;background:var(--ln);overflow:hidden;margin:8px 0 4px}.meter i{display:block;height:100%;border-radius:999px;background:linear-gradient(90deg,rgba(var(--acrgb),.82),rgb(var(--ac2rgb)));transition:width .35s ease}.meter i.warn{background:linear-gradient(90deg,#f59e0b,#f97316)}.meter i.hot{background:linear-gradient(90deg,#f97316,var(--bad))}.meter i.good{background:linear-gradient(90deg,rgba(var(--acrgb),.85),var(--ok))}
.ev{font-size:12.5px;color:var(--mut);padding:8px 0;border-top:1px solid var(--ln);word-break:break-word;font-family:ui-monospace,"JetBrains Mono",Menlo,Consolas,monospace}
.filters{display:flex;gap:6px;overflow-x:auto;padding:2px 0 8px;margin:0 -2px;scrollbar-width:none}.filters::-webkit-scrollbar{display:none}
.fchip{border:1px solid var(--ln);border-radius:999px;padding:7px 14px;font-size:13px;font-weight:650;background:var(--chip);color:var(--mut);white-space:nowrap;display:inline-flex;align-items:center;gap:6px;cursor:pointer;transition:background-color .14s ease,border-color .14s ease,color .14s ease}
.fchip.on{background:var(--ac);border-color:transparent;color:var(--on-ac);box-shadow:0 6px 14px -5px rgba(var(--acrgb),.52)}
.search{position:relative}.search input{padding-left:40px;margin:0}.search svg{position:absolute;left:13px;top:50%;transform:translateY(-50%);color:var(--mut);pointer-events:none}
.day{font-size:11px;font-weight:750;color:var(--mut);text-transform:uppercase;letter-spacing:.08em;margin:16px 0 4px}
.entry{display:flex;gap:11px;padding:11px 6px;margin:0 -6px;border-top:1px solid var(--ln);border-radius:10px;transition:background-color .14s ease}
.entry:hover{background:rgba(148,163,184,.05)}
.eic{width:34px;height:34px;border-radius:11px;display:grid;place-items:center;flex:none;background:var(--chip);color:var(--mut);border:1px solid var(--ln)}
.eic.warn{background:var(--warnbg);color:var(--warn);border-color:rgba(251,191,36,.28)}.eic.error{background:var(--badbg);color:var(--bad);border-color:rgba(255,92,114,.3)}.eic.ok{background:var(--okbg);color:var(--ok);border-color:rgba(var(--okrgb),.28)}
.entry .m{font-size:14px;word-break:break-word}.entry .t{font-size:12px;color:var(--mut);margin-top:2px;font-family:ui-monospace,"JetBrains Mono",Menlo,Consolas,monospace}
.sw{display:grid;grid-template-columns:repeat(6,1fr);gap:8px;margin-top:8px}.sw button{height:40px;border-radius:var(--rad-btn);border:2px solid transparent;padding:0;cursor:pointer;display:grid;place-items:center;color:#fff;box-shadow:0 6px 14px -5px rgba(0,0,0,.42),inset 0 1px 0 rgba(255,255,255,.32);transition:transform .12s ease,border-color .15s ease}.sw button:hover{transform:scale(1.06)}.sw button.on{border-color:var(--tx);transform:scale(1.06);box-shadow:0 0 0 3px rgba(var(--acrgb),.32),0 8px 18px -6px rgba(0,0,0,.5)}
.cprev{background:var(--chip);border:1px solid rgba(var(--acrgb),.38);border-radius:var(--rad-card);padding:12px;margin:10px 0 14px;display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap}
.termout{background:#04070c;color:#dce8fa;border:1px solid rgba(var(--acrgb),.24);border-radius:14px;padding:14px;font:12.5px/1.52 ui-monospace,"JetBrains Mono",Menlo,Consolas,monospace;white-space:pre-wrap;word-break:break-word;max-height:52vh;overflow:auto;margin:10px 0 0;min-height:84px;box-shadow:inset 0 2px 14px rgba(0,0,0,.55)}
.qgrid{display:grid;grid-template-columns:repeat(2,1fr);gap:8px;margin-top:10px}.qgrid .btn{justify-content:flex-start;padding:11px 13px;font-size:13.5px;text-align:left;border-radius:12px}
.qgrid .btn.hot{background:rgba(var(--acrgb),.13);color:var(--ac-tx);border-color:rgba(var(--acrgb),.34);box-shadow:none}.qgrid .btn.warnb{background:var(--warnbg);color:var(--warn);border-color:rgba(251,191,36,.34);box-shadow:none}
.cmdrow{display:flex;gap:8px;align-items:flex-start}.cmdrow input{margin:0;font-family:ui-monospace,"JetBrains Mono",Menlo,Consolas,monospace;font-size:14.5px}.cmdrow .btn{padding:12px 18px}
.job{display:flex;gap:10px;align-items:center;padding:10px 6px;margin:0 -6px;border-top:1px solid var(--ln);border-radius:10px}.job:hover{background:rgba(148,163,184,.05)}.job code{font-size:12.5px;word-break:break-all;font-family:ui-monospace,"JetBrains Mono",Menlo,Consolas,monospace}
.scrwrap{display:flex;flex-direction:column;gap:14px}
@media(min-width:740px){.scrwrap{flex-direction:row;align-items:flex-start}.scrside{width:316px;flex:none}}
.scrstage{flex:1;min-width:0;display:flex;flex-direction:column;align-items:center}
.scrstage.full{position:fixed;inset:0;z-index:60;background:radial-gradient(80% 60% at 50% 0%,rgba(var(--acrgb),.08),#02060d 65%);padding:max(10px,env(safe-area-inset-top)) 12px max(10px,env(safe-area-inset-bottom));justify-content:space-between;gap:10px}
.scrbar{display:none;width:100%;max-width:1240px;background:rgba(10,16,26,.90);border:1px solid rgba(148,163,184,.22);border-radius:16px;padding:8px 12px;gap:8px;align-items:center;flex-wrap:wrap;color:#f8fafc;-webkit-backdrop-filter:blur(16px);backdrop-filter:blur(16px);box-shadow:0 16px 38px rgba(0,0,0,.45);flex:none}
.scrstage.full .scrbar{display:flex}
.scrbar .scrbar-acts,.scrbar .scrbar-q{display:flex;gap:5px;flex-wrap:wrap;align-items:center}
.scrbar .mini{background:rgba(255,255,255,.09);border-color:rgba(255,255,255,.14);color:#f1f5f9;min-height:33px}
.scrbar .mini.on{background:var(--ac);border-color:transparent;color:var(--on-ac)}
.scrbar .mini.bad{color:#fda4af}
.scrbar-txt{display:flex;gap:6px;align-items:center;flex:1 1 150px;min-width:125px;max-width:260px}
.scrbar-txt input{margin:0;padding:6.5px 10px;font-size:13.5px;border-radius:10px;background:rgba(2,6,14,.82);color:#fff;border-color:rgba(148,163,184,.28)}
.scrbezel{position:relative;display:inline-flex;align-items:center;justify-content:center;max-width:100%;background:#04070d;border:4px solid #1e293b;border-radius:26px;overflow:hidden;box-shadow:0 24px 60px -12px rgba(0,0,0,.62),0 0 0 1px rgba(255,255,255,.08),inset 0 0 0 1px rgba(255,255,255,.04);user-select:none;-webkit-user-select:none;touch-action:none;cursor:crosshair;line-height:0;outline:none;transition:border-color .2s ease,box-shadow .2s ease}
.scrbezel:focus,.scrbezel:hover{border-color:rgba(var(--acrgb),.68);box-shadow:0 24px 60px -12px rgba(0,0,0,.65),0 0 0 3px rgba(var(--acrgb),.18)}
.scrbezel canvas,.scrbezel img,.scrbezel video{display:block;width:auto;height:auto;max-width:min(100%,410px);pointer-events:none;touch-action:none;background:#04070d}
.scrbezel.land canvas,.scrbezel.land img,.scrbezel.land video{max-width:min(100%,680px)}
.scrbezel.fit canvas,.scrbezel.fit img,.scrbezel.fit video{max-height:70vh}
.scrbezel.wait,.scrbezel.off{min-width:248px;min-height:336px}
.scrstage.full .scrbezel{flex:1;min-height:0;max-width:100%;max-height:100%;display:flex;border-color:#334155;border-radius:20px}
.scrstage.full .scrbezel canvas,.scrstage.full .scrbezel img,.scrstage.full .scrbezel video{max-width:100%;max-height:100%;width:auto;height:auto;object-fit:contain}
.scrstage.full .scrbezel.land canvas,.scrstage.full .scrbezel.land img,.scrstage.full .scrbezel.land video{max-width:100%}
.scrstage.full .scrhint{color:#94a3b8;font-size:12px;margin:0}
.scrtip{display:flex;align-items:center;gap:6px;margin-top:8px;flex-wrap:wrap}
.scrtip code{font-size:11.5px;background:var(--chip);border:1px solid var(--ln);padding:3.5px 8px;border-radius:8px;word-break:break-all;font-family:ui-monospace,"JetBrains Mono",Menlo,Consolas,monospace}
.scrover{position:absolute;inset:0;background:rgba(4,7,13,.86);-webkit-backdrop-filter:blur(8px);backdrop-filter:blur(8px);display:flex;flex-direction:column;align-items:center;justify-content:center;padding:22px;text-align:center;color:#e2e8f0;gap:10px;line-height:1.45}
.scrwait{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:9px;color:#cbd5e1;font-size:13.5px;font-weight:600;background:rgba(4,7,13,.68);pointer-events:none;line-height:1.4}
.tapdot{position:absolute;width:30px;height:30px;margin:-15px 0 0 -15px;border-radius:50%;border:2.5px solid rgb(var(--ac2rgb));background:rgba(var(--ac2rgb),.24);pointer-events:none;animation:tapring .42s ease-out forwards}
.tapdot.hold{left:0;top:0;width:24px;height:24px;margin:-12px 0 0 -12px;border-width:2px;background:rgba(var(--ac2rgb),.34);animation:none;opacity:.94;will-change:transform}
@keyframes tapring{0%{transform:scale(.42);opacity:1}100%{transform:scale(1.5);opacity:0}}
.hwgrid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:10px}
.hwgrid .btn{padding:10px 6px;font-size:12.5px;justify-content:center;border-radius:11px}
.scrtabs{display:flex;border-bottom:1px solid var(--ln);margin:10px 0 2px;gap:6px}
.scrtabs button{flex:1;border:0;background:none;color:var(--mut);padding:10px 6px;font-size:13.5px;font-weight:700;border-bottom:2.5px solid transparent;cursor:pointer;transition:color .14s ease,border-color .14s ease}
.scrtabs button.on{color:var(--ac-tx);border-bottom-color:var(--ac)}
.scrcfg-lbl{font-size:11px;font-weight:750;text-transform:uppercase;letter-spacing:.07em;color:var(--mut);margin:12px 0 6px}
.scropts{display:flex;flex-wrap:wrap;gap:6px}
.scropts button{flex:1 1 auto;min-height:38px;border:1px solid var(--ln);background:var(--chip);color:var(--tx);border-radius:11px;padding:7px 10px;font-size:12.5px;font-weight:650;cursor:pointer;transition:background-color .14s ease,border-color .14s ease,color .14s ease,transform .1s ease}
.scropts button:hover:not(:disabled){border-color:rgba(var(--acrgb),.45);transform:translateY(-1px)}
.scropts button.on{background:rgba(var(--acrgb),.18);border-color:var(--ac);color:var(--ac-tx);box-shadow:inset 0 0 0 1px rgba(var(--acrgb),.28)}
.scropts button:disabled{opacity:.4}
.scrnotice{margin-top:8px;font-size:12px;color:var(--warn);background:var(--warnbg);border:1px solid rgba(251,191,36,.3);padding:7px 11px;border-radius:10px}
.scrsw{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:9px 0;border-top:1px solid var(--ln);font-size:13.5px;font-weight:550}
.scrsw:first-child{border-top:0}
.scrrec{display:flex;align-items:center;gap:10px;padding:11px 0;border-top:1px solid var(--ln)}
.tick{width:26px;height:26px;border-radius:9px;border:2px solid var(--ln-hi);background:none;color:var(--on-ac);display:flex;align-items:center;justify-content:center;padding:0;flex:none;margin-right:10px;cursor:pointer}.tick.on{background:var(--ac);border-color:var(--ac)}.tick .i{width:15px;height:15px}
.wrap.loginbg{min-height:100vh;width:100%;max-width:440px;margin:0 auto;display:flex;flex-direction:column;justify-content:center;align-items:stretch;padding:24px 16px 48px}
.loginbg .logo{width:70px;height:70px;border-radius:22px;font-size:31px;margin:0 auto 20px;box-shadow:0 16px 42px -8px rgba(var(--acrgb),.58),inset 0 1px 0 rgba(255,255,255,.45)}
.loginbg .card{width:100%;padding:28px 24px;border-radius:24px;box-shadow:var(--sh-lg);border-color:var(--ln-hi)}
.pwrow{position:relative}.pwrow input{padding-right:66px}.pwrow .pwtog{position:absolute;right:6px;top:50%;transform:translateY(-50%);border:0;background:transparent;color:var(--mut);font-size:12px;font-weight:700;padding:8px 10px;border-radius:9px;cursor:pointer}.pwrow .pwtog:hover{color:var(--tx);background:rgba(148,163,184,.12)}
@media(min-width:960px){
 .nav{left:14px;top:14px;bottom:14px;right:auto;width:228px;border-radius:24px;padding:18px 12px 14px;display:flex;flex-direction:column;gap:14px}
 .nav .brand{display:flex;align-items:center;gap:11px;padding:4px 6px 14px;border-bottom:1px solid var(--ln)}
 .nav .brand .logo{width:36px;height:36px;border-radius:12px;font-size:16px}
 .nav .brand .bt{min-width:0;flex:1}
 .nav .brand .bt b{display:flex;align-items:center;gap:6px;font-size:14.5px;letter-spacing:-.02em;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
 .nav .brand .bt .vtag{font-size:9.5px;font-weight:800;padding:1.5px 6px;border-radius:999px;background:rgba(var(--acrgb),.15);color:var(--ac-tx);border:1px solid rgba(var(--acrgb),.3)}
 .nav .brand .bt span{display:flex;align-items:center;gap:5px;font-size:11.5px;color:var(--mut);margin-top:2px}
 .nav .in{flex-direction:column;max-width:none;margin:0;gap:4px;overflow-y:auto;overflow-x:visible;width:100%;flex:1}
 .nav button,.nav.six button,.nav.seven button,.nav.eight button{flex:none;flex-direction:row;justify-content:flex-start;gap:12px;width:100%;padding:11px 13px;border-radius:13px;font-size:14px;min-width:0}
 .nav button.on{box-shadow:inset 3px 0 0 var(--ac),inset 0 0 0 1px rgba(var(--acrgb),.28)}
 body.has-nav .wrap{max-width:1180px;margin:0 auto 0 256px;padding:0 28px 48px}
 body.has-nav .hdr{margin:0 -28px 18px;padding:14px 28px}
 body.has-nav .tiles{grid-template-columns:repeat(4,1fr)}
 body.has-nav .kpis{grid-template-columns:repeat(4,1fr)}
 body.has-nav .qgrid{grid-template-columns:repeat(3,1fr)}
 body.has-nav #toast{left:calc(50% + 128px);bottom:28px}
}
.subgrid{display:grid;grid-template-columns:1fr 1fr;gap:10px}
@media(max-width:520px){.subgrid{grid-template-columns:1fr}}
.subchips{display:flex;flex-wrap:wrap;gap:6px;margin-top:6px}
.subchip{display:inline-flex;align-items:center;gap:4px;border:1px solid var(--ln-hi);background:var(--chip);color:var(--tx);border-radius:999px;padding:3px 9px;font-size:12px;font-weight:650}
.subchip.ok{background:var(--okbg);color:var(--ok);border-color:rgba(var(--okrgb),.32)}
.subchip.ac{background:rgba(var(--acrgb),.15);color:var(--ac-tx);border-color:rgba(var(--acrgb),.32)}
.subchip.warn{background:var(--warnbg);color:var(--warn);border-color:rgba(245,158,11,.35)}
.subchip button{border:0;background:none;color:inherit;padding:0 2px;cursor:pointer;font-size:14px;line-height:1;opacity:.78}.subchip button:hover{opacity:1;color:var(--bad)}
.subchip button.substar{font-size:12.5px;opacity:.72}.subchip button.substar:hover{opacity:1;color:var(--warn)}
.subacts{display:flex;flex-wrap:wrap;gap:6px;flex:none;align-items:center}
.subres{padding:11px 0;border-top:1px solid var(--ln);display:flex;align-items:flex-start;gap:10px}
.subres:first-child{border-top:0}
.subres .rtitle{font-weight:650;font-size:13.5px;word-break:break-word;line-height:1.35}
.subres .rmeta{display:flex;flex-wrap:wrap;gap:5px;margin-top:5px;align-items:center}
@media(prefers-reduced-motion:reduce){*{animation-duration:.01ms!important;transition-duration:.01ms!important}}
</style></head><body><div id=app></div><div id=toast></div>
<script>
const $=s=>document.querySelector(s);
const E=s=>String(s==null?'':s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const IC={
 film:'<rect x="2" y="2" width="20" height="20" rx="2.18" ry="2.18"/><line x1="7" y1="2" x2="7" y2="22"/><line x1="17" y1="2" x2="17" y2="22"/><line x1="2" y1="12" x2="22" y2="12"/><line x1="2" y1="7" x2="7" y2="7"/><line x1="2" y1="17" x2="7" y2="17"/><line x1="17" y1="17" x2="22" y2="17"/><line x1="17" y1="7" x2="22" y2="7"/>',
 users:'<path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
 link:'<path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/>',
 activity:'<polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/>',
 file:'<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/><line x1="16" y1="13" x2="8" y2="13"/><line x1="16" y1="17" x2="8" y2="17"/>',
 info:'<circle cx="12" cy="12" r="10"/><line x1="12" y1="16" x2="12" y2="12"/><line x1="12" y1="8" x2="12.01" y2="8"/>',
 out:'<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/>',
 in:'<path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4"/><polyline points="10 17 15 12 10 7"/><line x1="15" y1="12" x2="3" y2="12"/>',
 refresh:'<polyline points="23 4 23 10 17 10"/><polyline points="1 20 1 14 7 14"/><path d="M3.51 9a9 9 0 0 1 14.85-3.36L23 10M1 14l4.64 4.36A9 9 0 0 0 20.49 15"/>',
 folder:'<path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/>',
 trash:'<polyline points="3 6 5 6 21 6"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6m5 0V4a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1v2"/>',
 edit:'<path d="M17 3a2.828 2.828 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5L17 3z"/>',
 plus:'<line x1="12" y1="5" x2="12" y2="19"/><line x1="5" y1="12" x2="19" y2="12"/>',
 back:'<polyline points="15 18 9 12 15 6"/>',
 search:'<circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/>',
 power:'<path d="M18.36 6.64a9 9 0 1 1-12.73 0"/><line x1="12" y1="2" x2="12" y2="12"/>',
 shield:'<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>',
 key:'<path d="M21 2l-2 2m-7.61 7.61a5.5 5.5 0 1 1-7.778 7.778 5.5 5.5 0 0 1 7.777-7.777zm0 0L15.5 7.5m0 0l3 3L22 7l-3-3m-3.5 3.5L19 4"/>',
 globe:'<circle cx="12" cy="12" r="10"/><line x1="2" y1="12" x2="22" y2="12"/><path d="M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"/>',
 server:'<rect x="2" y="2" width="20" height="8" rx="2" ry="2"/><rect x="2" y="14" width="20" height="8" rx="2" ry="2"/><line x1="6" y1="6" x2="6.01" y2="6"/><line x1="6" y1="18" x2="6.01" y2="18"/>',
 down:'<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/>',
 battery:'<rect x="1" y="6" width="18" height="12" rx="2" ry="2"/><line x1="23" y1="13" x2="23" y2="11"/>',
 disk:'<line x1="22" y1="12" x2="2" y2="12"/><path d="M5.45 5.11L2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/><line x1="6" y1="16" x2="6.01" y2="16"/><line x1="10" y1="16" x2="10.01" y2="16"/>',
 clock:'<circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>',
 chip:'<rect x="4" y="4" width="16" height="16" rx="2" ry="2"/><rect x="9" y="9" width="6" height="6"/><line x1="9" y1="1" x2="9" y2="4"/><line x1="15" y1="1" x2="15" y2="4"/><line x1="9" y1="20" x2="9" y2="23"/><line x1="15" y1="20" x2="15" y2="23"/><line x1="20" y1="9" x2="23" y2="9"/><line x1="20" y1="14" x2="23" y2="14"/><line x1="1" y1="9" x2="4" y2="9"/><line x1="1" y1="14" x2="4" y2="14"/>',
 check:'<polyline points="20 6 9 17 4 12"/>',
 x:'<line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/>',
 alert:'<path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/>',
 eye:'<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/>',
 terminal:'<polyline points="4 17 10 11 4 5"/><line x1="12" y1="19" x2="20" y2="19"/>',
 zap:'<polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/>',
 moon:'<path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/>',
 wifi:'<path d="M5 12.55a11 11 0 0 1 14.08 0"/><path d="M1.42 9a16 16 0 0 1 21.16 0"/><path d="M8.53 16.11a6 6 0 0 1 6.95 0"/><line x1="12" y1="20" x2="12.01" y2="20"/>',
 sliders:'<line x1="4" y1="21" x2="4" y2="14"/><line x1="4" y1="10" x2="4" y2="3"/><line x1="12" y1="21" x2="12" y2="12"/><line x1="12" y1="8" x2="12" y2="3"/><line x1="20" y1="21" x2="20" y2="16"/><line x1="20" y1="12" x2="20" y2="3"/><line x1="1" y1="14" x2="7" y2="14"/><line x1="9" y1="8" x2="15" y2="8"/><line x1="17" y1="16" x2="23" y2="16"/>',
 monitor:'<rect x="5" y="2" width="14" height="20" rx="2" ry="2"/><line x1="12" y1="18" x2="12.01" y2="18"/>',
 home:'<path d="M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><polyline points="9 22 9 12 15 12 15 22"/>',
 layers:'<rect x="4" y="4" width="16" height="16" rx="2" ry="2"/>',
 volup:'<polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><path d="M15.54 8.46a5 5 0 0 1 0 7.07"/><path d="M19.07 4.93a10 10 0 0 1 0 14.14"/>',
 voldown:'<polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><path d="M15.54 8.46a5 5 0 0 1 0 7.07"/>',
 max:'<polyline points="15 3 21 3 21 9"/><polyline points="9 21 3 21 3 15"/><line x1="21" y1="3" x2="14" y2="10"/><line x1="3" y1="21" x2="10" y2="14"/>',
 min:'<polyline points="4 14 10 14 10 20"/><polyline points="20 10 14 10 14 4"/><line x1="14" y1="10" x2="21" y2="3"/><line x1="3" y1="21" x2="10" y2="14"/>',
 palette:'<circle cx="13.5" cy="6.5" r=".5" fill="currentColor"/><circle cx="17.5" cy="10.5" r=".5" fill="currentColor"/><circle cx="8.5" cy="7.5" r=".5" fill="currentColor"/><circle cx="6.5" cy="12.5" r=".5" fill="currentColor"/><path d="M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c.926 0 1.648-.746 1.648-1.688 0-.437-.18-.835-.437-1.125-.29-.289-.438-.652-.438-1.125a1.64 1.64 0 0 1 1.668-1.668h1.996c3.051 0 5.555-2.503 5.555-5.554C21.965 6.012 17.461 2 12 2z"/>',
 cc:'<rect x="2" y="4" width="20" height="16" rx="2" ry="2"/><path d="M10 10a2 2 0 1 0 0 4"/><path d="M16 10a2 2 0 1 0 0 4"/>'
};
const ic=(n,c)=>`<svg class="i ${c||''}" viewBox="0 0 24 24" aria-hidden="true">${IC[n]||''}</svg>`;
const CATS=[['all','All','file'],['signin','Sign-ins','in'],['security','Security','shield'],['users','Users','users'],['account','Account','key'],['watchdog','Watchdog','activity'],['web','Web page','globe'],['terminal','Terminal','terminal'],['system','System','server']];
const CATIC=Object.fromEntries(CATS.map(c=>[c[0],c[2]]));
let S={tab:'users',_anim:true,_bootTab:false,customOpen:false,refreshing:false,users:[],userQ:'',info:{main:'',host:'',sd:[],shares:[]},conn:null,edit:null,pick:null,open:null,confirm:null,timer:null,tt:null,mv:{folder:'',data:null,sel:{},seen:0,err:'',busy:false},
 subs:{subtab:'convert',folder:'',items:[],loaded:false,loading:false,err:'',q:'',flt:'all',fixBusy:false,qbBusy:false,embedBusy:{},defBusy:{},cfg:null,cfgOpen:false,cfgBusy:false,cfgErr:'',cfgForm:{subdl_key:'',os_key:'',os_user:'',os_pass:'',provider:'both',default_langs:['ar','en'],overwrite:true,make_default:true,clear_subdl:false,clear_os:false,clear_os_login:false},search:null},
 login:false,loginBusy:false,lg:{u:'',p:'',r:false,show:false},loginErr:'',loginNote:'',status:null,svcBusy:{},wkBusy:false,wdBusy:false,wsyncBusy:false,acctBusy:false,yesBusy:false,kickBusy:{},userBusy:{},
 _lastAll:'',_lastConn:'',_lastStatus:'',_lastMv:'',
 acct:{u:'',cur:'',nw:'',rep:'',show:false},log:{cat:'all',q:'',entries:[],total:0,limit:60,summary:null,loaded:false,qt:null}};

S.term={loaded:false,enabled:false,unlocked:false,until:0,wake:null,buttons:[],jobs:[],job:null,root:false,cmd:'',pw:'',epw:'',busy:false,poll:null,tick:null};
S.scr={loaded:false,enabled:false,unlocked:false,unlockBusy:false,until:0,awake:true,w:720,h:1560,gpu:true,ffmpeg:true,engine:'gpu',bridge:'',prefBridge:'',enc:'',note:'',
 txFps:0,txKbps:0,txDrops:0,negSize:'',negFps:0,negBps:0,screenOffStatus:'',virtualDisplayId:0,adb5555:false,adbBusy:false,diag:null,diagBusy:false,
 source:'screen',size:'720',fps:60,bitrate:4000000,codec:'auto',screenOff:false,showTouches:false,stayAwake:false,
 subtab:'cfg',device:{model:'',release:'',sdk:0,camera_supported:false},recs:[],logs:[],cfgBusy:false,cfgSeq:0,snapBusy:false,
 q:(function(){try{return localStorage.getItem('a30s_scr_q')||'balanced'}catch(e){return 'balanced'}})(),
 mode:(function(){try{return localStorage.getItem('a30s_scr_mode')||'auto'}catch(e){return 'auto'}})(),
 paused:true,fit:true,full:false,hasFrame:false,gen:0,streamSig:'',streamMode:'',abortCtrl:null,
 ctrlWs:null,ctrlWsReady:false,ctrlWsTimer:null,ctrlWsRetry:null,vidWs:null,vidTransport:'',decodeSeq:0,paintedSeq:0,activeDecodes:0,
 decoding:false,pendingPkt:null,readyPkt:null,painting:false,ctx:null,ctxCv:null,
 h264Dec:null,h264CfgKey:'',h264GotKey:false,h264SpsPps:null,h264Errs:0,h264Ts:0,runtimeFallback:'',wcWarned:false,
 liveInput:true,hover:false,fpsActual:0,fpsN:0,fpsT:0,kbps:0,bytesWin:0,bytesT:0,text:'',pw:'',err:'',softErr:0,busy:false,errN:0,consecFails:0,boundEl:null,hideT:null,binFails:0,binErr:'',binWatchT:null,mjpegPoll:null,mseObjUrl:'',mseVidTimer:null,msePlayT:null,mseFails:0,retryT:null,poll:null,tick:null};

function getPref(k,d){try{return localStorage.getItem(k)||d}catch(e){return d}}
function setPref(k,v){try{localStorage.setItem(k,v)}catch(e){}}
function resetPrefs(){try{['a30s_theme','a30s_accent','a30s_bg','a30s_card','a30s_radius','a30s_density','a30s_font','a30s_motion','a30s_poll','a30s_start_tab','a30s_mv_quality'].forEach(k=>localStorage.removeItem(k))}catch(e){}}
function theme(){return getPref('a30s_theme','dark')}
function accent(){return getPref('a30s_accent','green')}
function bgMode(){return getPref('a30s_bg','mesh')}
function cardMode(){return getPref('a30s_card','elevated')}
function radMode(){return getPref('a30s_radius','standard')}
function densMode(){return getPref('a30s_density','comfy')}
function fontMode(){return getPref('a30s_font','md')}
function motionMode(){return getPref('a30s_motion','on')}
function pollMode(){return getPref('a30s_poll','normal')}
function startTab(){return getPref('a30s_start_tab','users')}
function mvQuality(){return getPref('a30s_mv_quality','highest')==='balanced'?'balanced':'highest'}
function applyTheme(){const t=theme(),de=document.documentElement.dataset;
 de.theme=t==='amoled'?'amoled':(t==='dark'||(t==='auto'&&window.matchMedia&&matchMedia('(prefers-color-scheme: dark)').matches))?'dark':'light';
 de.accent=accent();de.bg=bgMode();de.card=cardMode();de.radius=radMode();de.density=densMode();de.font=fontMode();de.motion=motionMode()}
async function api(p,b,ms){
 const ac=typeof AbortController!=='undefined'?new AbortController():null;
 const isLong=/^\/api\/(save|delete|toggle|web-sync|web-signout|service|account|password|movies-|wakelock|term-run|subs\/(search|download|fix-names|embed|quantum-restart))/.test(p);
 const wait=ms||(p.indexOf('/api/screen/')===0?8000:p==='/api/subs/embed'?180000:isLong?90000:22000);
 let timedOut=false;
 const t=ac?setTimeout(()=>{timedOut=true;try{ac.abort()}catch(e){}},wait):null;
 let r;
 try{
  const opts=b?{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(b)}:{};
  if(ac)opts.signal=ac.signal;
  r=await fetch(p,opts);
 }catch(err){
  if(timedOut||(err&&err.name==='AbortError')){
   throw new Error('Request took too long — wait a few seconds and tap Refresh to check if it finished.');
  }
  throw err;
 }finally{if(t)clearTimeout(t)}
 let j={};try{j=await r.json()}catch(e){}
 if(r.status===401&&p!=='/api/login'){goLogin('Session expired — please sign in again.');throw new Error('signin')}
 if(!r.ok){const er=new Error(j.error||('Error '+r.status));er.confirm=j.confirm;throw er}return j}
function toast(t,bad){if(t==='signin')return;const el=$('#toast');el.textContent=t;el.className='show'+(bad?' bad':'');clearTimeout(S.tt);S.tt=setTimeout(()=>el.className='',bad?4800:2300)}
function pretty(p){
 if(p==='/storage')return 'Everything (internal + SD card)';
 const ints=['/storage/emulated/0','/mnt/pass_through/0/emulated/0','/mnt/user/0/emulated/0','/mnt/runtime/full/emulated/0','/mnt/runtime/write/emulated/0','/data/media/0'];
 for(const b of ints){
  if(p===b)return 'Internal storage';
  if(p.indexOf(b+'/')===0)return 'Internal / '+p.slice(b.length+1).split('/').join(' / ');
 }
 const m=p.match(/^\/(?:storage|mnt\/media_rw)\/([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})(\/.*)?$/);
 if(m)return 'SD card'+(m[2]?' / '+m[2].slice(1).split('/').join(' / '):'');
 return p}
function copy(t,btn){
 const done=ok=>{toast(ok?'Copied':'Couldn\'t copy - select the text instead',!ok);
  if(ok&&btn&&btn.classList&&btn.classList.contains('mini')){
   if(!btn.dataset.orig)btn.dataset.orig=btn.textContent;
   btn.classList.add('ok');btn.textContent='Copied';
   clearTimeout(btn._cpT);btn._cpT=setTimeout(()=>{btn.classList.remove('ok');if(btn.dataset.orig)btn.textContent=btn.dataset.orig},1400);
  }};
 if(navigator.clipboard&&window.isSecureContext){navigator.clipboard.writeText(t).then(()=>done(true),()=>done(false));return}
 const a=document.createElement('textarea');a.value=t;a.style.cssText='position:fixed;opacity:0';document.body.appendChild(a);a.select();
 let ok=false;try{ok=document.execCommand('copy')}catch(e){}a.remove();done(ok)}
function genPw(){const al='abcdefghjkmnpqrstuvwxyz23456789';const a=new Uint32Array(10);
 if(window.crypto&&crypto.getRandomValues)crypto.getRandomValues(a);else for(let i=0;i<10;i++)a[i]=Math.random()*4e9;
 return Array.from(a,x=>al[x%al.length]).join('')}
function pwStrength(pw){
 const s=String(pw||'');if(!s)return{pct:0,lbl:'',col:'var(--mut)'};
 let sc=0;if(s.length>=4)sc++;if(s.length>=8)sc++;if(s.length>=12)sc++;
 if(/[A-Z]/.test(s)&&/[a-z]/.test(s))sc++;if(/\d/.test(s))sc++;if(/[^A-Za-z0-9]/.test(s))sc++;
 if(sc<=2)return{pct:25,lbl:'Weak',col:'var(--bad)'};
 if(sc<=3)return{pct:52,lbl:'Fair',col:'var(--warn)'};
 if(sc<=4)return{pct:78,lbl:'Good',col:'rgb(var(--ac2rgb))'};
 return{pct:100,lbl:'Strong',col:'var(--ok)'}}
function pwStrHtml(pw){const r=pwStrength(pw);if(!r.lbl)return '';return `<div class=pws-bar><i style="width:${r.pct}%;background:${r.col}"></i></div><div class=pws-lbl><span style="color:${r.col}">${r.lbl} password</span><span>${String(pw).length} chars</span></div>`}
function avatar(n){let h=0;for(const c of n)h=(h*31+c.charCodeAt(0))%360;
 return `<div class=av style="background:linear-gradient(135deg,hsl(${h} 68% 54%),hsl(${(h+42)%360} 68% 42%))">${E((n[0]||'?').toUpperCase())}</div>`}
const fmtB=n=>{if(n==null)return '?';const u=['B','KB','MB','GB','TB'];let i=0;while(n>=1024&&i<4){n/=1024;i++}return n.toFixed(i>1?1:0)+' '+u[i]};
const fmtUp=sec=>{if(sec==null)return '?';const d=Math.floor(sec/86400),h=Math.floor(sec%86400/3600),m=Math.floor(sec%3600/60);return (d?d+' d ':'')+(h||d?h+' h ':'')+m+' min'};
const meter=(used,total,cls)=>{const raw=total?Math.round(used*100/total):0,p=Math.max(0,Math.min(100,raw));return `<div class=meter><i style="width:${p}%" class="${cls||(p>=90?'hot':p>=70?'warn':'good')}"></i></div>`};

/* ---------- loading ---------- */
async function loadUsers(){S.users=(await api('/api/users')).users}
async function loadInfo(){S.info=await api('/api/info');if(!S.acct.u)S.acct.u=S.info.main}
async function loadConn(bg){
 if(bg&&document.hidden)return;
 try{S.conn=await api('/api/connected')}catch(e){if(e.message==='signin')return;S.conn={error:e.message,rows:null}}
 const sig=JSON.stringify(S.conn);
 if(bg&&(S.confirm||document.hidden||sig===S._lastConn))return;
 S._lastConn=sig;
 if(S.tab==='conn'&&!S.edit&&!S.pick)render()}
async function loadStatus(bg){
 if(bg&&document.hidden)return;
 try{S.status=await api('/api/status');if(S.status&&S.status.wakelock&&S.info)S.info.wake=S.status.wakelock}catch(e){if(e.message==='signin')return;S.status={error:e.message}}
 const sig=JSON.stringify(S.status);
 if(bg&&(S.confirm||document.hidden||sig===S._lastStatus))return;
 S._lastStatus=sig;
 if(S.tab==='status'&&!S.edit&&!S.pick)render()}
async function loadLog(listOnly){
 if(listOnly&&document.hidden)return;
 const g=S.log;
 try{const r=await api('/api/log?cat='+encodeURIComponent(g.cat)+'&q='+encodeURIComponent(g.q)+'&limit='+g.limit);
  g.entries=r.entries;g.total=r.total;g.summary=r.summary;g.loaded=true;g.err=''}
 catch(e){if(e.message==='signin')return;g.loaded=true;g.err=e.message}
 if(S.edit||S.pick||S.tab!=='log'||S.confirm||document.hidden)return;
 if(listOnly&&$('#loglist')){$('#loglist').innerHTML=logList()}else render()}
async function loadAll(bg){
 if(bg&&document.hidden)return;
 try{await Promise.all([loadInfo(),loadUsers()]);
  if(!S._bootTab){S._bootTab=true;const st=startTab();const allowed=['users','conn','status','log'].concat(S.info&&S.info.term&&S.info.term.enabled?['screen']:[]);if(allowed.includes(st))S.tab=st}
  const sig=JSON.stringify([S.info,S.users]);if(bg&&(S.confirm||S.customOpen||document.hidden||S.tab==='about'||sig===S._lastAll)){if(!S.edit&&!S.pick&&!S.confirm)schedulePoll();return}S._lastAll=sig;render();if(!bg){loadConn();loadStatus()}}
 catch(e){if(!bg)toast(e.message,true);if(!S.confirm&&!document.hidden)render()}}

/* ---------- pieces ---------- */
function head(){
 const i=S.info,sm=S.conn&&S.conn.rows?S.conn.rows.length:null,wb=S.conn&&S.conn.web?S.conn.web.length:0,n=(sm===null&&!wb)?null:(sm||0)+wb;
 const ini=E(((i.server||i.main||'R')[0]||'R').toUpperCase());
 const wkObj=S.status&&S.status.wakelock?S.status.wakelock:i.wake;
 const wk=wkObj?wkObj.held:null;
 const wkKernel=wkObj?!!wkObj.kernel:false;
 const webHref=i.host&&i.web_port?`http://${E(i.host)}:${E(i.web_port)}`:'';
 return `<div class=hdr><div class=logo>${ini}</div><div class=grow><div class=row style="gap:7px"><h1>${E(i.server||'RootSMB')}</h1>${i.version?`<span class="chip ac" style="padding:2px 8px;font-size:10.5px">${E(i.version)}</span>`:''}</div>
 <div class=row style="gap:6px;margin-top:2px"><span class=sub style="margin:0">${E(i.host)}</span>${i.host?`<button class=mini style="min-height:28px;padding:3px 9px;font-size:11px" data-copy="${E(i.host)}">Copy IP</button>`:''}</div></div>
 <button class="ibtn ac" data-act=custom title="Customize look &amp; feel" aria-label="Customize">${ic('palette')}</button>
 <button class="ibtn${S.refreshing?' spin':''}" data-act=refresh title="Refresh" aria-label="Refresh">${ic('refresh')}</button>
 <button class=ibtn data-act=signout title="Sign out" aria-label="Sign out">${ic('out')}</button></div>
 <div class=pills><span class="chip ${i.smb_port?'ok':'bad'}">${i.smb_port?'SMB :'+i.smb_port:'SMB stopped'}</span>
 ${i.web_up&&webHref?`<a class="chip ac" href="${webHref}" target=_blank rel=noopener>${ic('globe','s')} Open Web :${E(i.web_port)}</a>`:`<span class=chip>Web :${E(i.web_port||'8080')} off</span>`}
 ${wk!=null?`<span class="chip ${wk?(wkKernel?'ok':'warn'):''}">${ic(wk?'zap':'moon','s')} ${wk?(wkKernel?'Wake lock ON':'App lock only'):'Wake lock off'}</span>`:''}
 ${i.default_creds?`<span class="chip warn">${ic('alert','s')} Default login</span>`:''}
 <span class=chip>${S.users.length} user${S.users.length==1?'':'s'}</span>${n===null?'':`<span class=chip>${n} connected</span>`}</div>`}
function nav(){
 const i=S.info,ini=E(((i.server||i.main||'R')[0]||'R').toUpperCase());
 const T=[['users','Users','users'],['conn','Connected','link'],['status','Status','activity'],['movies','Movies','film'],['log','Log','file'],['screen','Screen','monitor']];
 if(i.term&&i.term.enabled)T.push(['term','Terminal','terminal']);
 T.push(['about','About','info']);
 const cls=T.length>=8?'eight':T.length>6?'seven':T.length>5?'six':'';
 const brand=`<div class=brand><div class=logo>${ini}</div><div class=bt><b>${E(i.server||'RootSMB')}<i class=vtag>${E(i.version||'v64')}</i></b><span><i class="dot ${i.smb_port?'ok':'bad'}" style="width:7px;height:7px"></i>${i.smb_port?'Online':'Stopped'}</span></div></div>`;
 return `<div class="nav ${cls}"><div class=in>`+brand+T.map(t=>`<button class="${S.tab===t[0]?'on':''}" data-act=tab data-t="${t[0]}">${ic(t[2])}<span>${t[1]}</span></button>`).join('')+'</div></div>'}
const kv=(l,v)=>`<div class=kv><span>${E(l)}</span><code>${E(v)}</code><button class=mini data-copy="${E(v)}">Copy</button></div>`;

/* ---------- users ---------- */
function usersListHtml(){
 const q=String(S.userQ||'').trim().toLowerCase();
 const rows=q?S.users.filter(u=>u.name.toLowerCase().includes(q)||(u.folders||[]).some(f=>pretty(f.path).toLowerCase().includes(q)||f.path.toLowerCase().includes(q))):S.users;
 if(!S.users.length)return `<div class=empty><div class=big>${ic('users','l')}</div><b>No extra users yet</b><div class=sub>Add one to give someone access to only the folders you choose.</div></div>`;
 if(!rows.length)return `<div class=empty><div class=big>${ic('search','l')}</div><b>No matching users</b><div class=sub>Try a different name or folder search.</div></div>`;
 return rows.map(userCard).join('')}
function vUsers(){
 const lock=S.info.lockdown?`<div class=card><span class="chip bad">${ic('alert','s')} Extra users are switched off</span>
 <div class=sub style="margin-top:8px">${E(S.info.lockdown)}. Nobody but ${E(S.info.main)} can log in until it is fixed. Run <b>smb start</b> to check again.</div></div>`:'';
 const wi=S.info.web||{};
 const wban=wi.off?`<div class=card><div class=row style="justify-content:space-between;gap:8px;flex-wrap:wrap"><span class="chip bad">${ic('alert','s')} Extra web logins are switched off</span><button class="btn sm" data-act=webenable ${S.wsyncBusy?'disabled':''}>${ic('refresh','s')} ${S.wsyncBusy?'Enabling...':'Re-enable &amp; sync'}</button></div><div class=sub style="margin-top:8px">The safety check previously paused extra web logins, so only ${E(S.info.main)} can use the web page. Tap <b>Re-enable &amp; sync</b> or run <b>smb start</b>.</div></div>`:
  (wi.backend==='miniserve'?`<div class=card><span class="chip ac">${ic('globe','s')} Miniserve active on :${E(S.info.web_port||8080)}</span><div class=sub style="margin-top:8px">Extra users are synced to miniserve's login list automatically. Note: miniserve serves one root folder with no per-user folder isolation.</div></div>`:'');
 const tot=S.users.length,act=S.users.filter(u=>!u.disabled).length,dis=tot-act,wok=S.users.filter(u=>!u.disabled&&u.web&&u.web.has!==false&&u.web.kind!=='none').length;
 const kpis=`<div class=kpis><div class="kpi ac"><div class=kn>${tot}</div><div class=kl>Total</div></div><div class="kpi ok"><div class=kn>${act}</div><div class=kl>Active</div></div><div class="kpi ${dis?'warn':''}"><div class=kn>${dis}</div><div class=kl>Disabled</div></div><div class="kpi"><div class=kn>${wok}</div><div class=kl>Web OK</div></div></div>`;
 const main=`<div class=card><div class=row>${avatar(S.info.main||'R')}<div class=grow><b>${E(S.info.main)}</b> <span class="chip ac">main login</span>
 <div class=sub>Full access to everything. Change its name or password under About.</div></div></div></div>`;
 const search=S.users.length>=2?`<div class=search style="margin-bottom:12px">${ic('search','s')}<input data-userq placeholder="Filter users or folders  (/)" value="${E(S.userQ)}" autocomplete=off autocapitalize=off spellcheck=false></div>`:'';
 const bar=`<div class=row style="gap:8px;margin-top:4px"><button class="btn big" style="flex:1" data-act=new>${ic('plus')} Add user</button><button class="btn g" style="padding:14px 16px;border-radius:15px" data-act=websync ${S.wsyncBusy?'disabled':''}>${ic('refresh','s')} ${S.wsyncBusy?'Syncing...':'Sync web'}</button></div>`;
 return lock+wban+kpis+main+search+`<div id=userlist>${usersListHtml()}</div>`+bar}
function userCard(u){
 const n=E(u.name),busyState=S.userBusy[u.name],busy=!!busyState,deleting=busyState==='del',w=u.web||{};
 const fl=(u.folders||[]).map(f=>`<div class=frow><span class=fi>${ic('folder','s')}</span><div class=grow><div class=fname>${E(pretty(f.path))}</div></div>
 <span class="chip ${f.rw?'ok':''}">${f.rw?'Read &amp; write':'Read only'}</span></div>`).join('')||
 `<div class=frow><span class=fi>${ic('folder','s')}</span><div class="sub grow" style="margin:0">No folders yet - tap Edit to add some.</div></div>`;
 const wk={none:'no access',ro:'read only',rw:'read & write'}[w.kind]||'no access';
 const wb=w.has===false?'<span class="chip warn">no web login - set a password</span>':`<span class="chip ${w.kind==='rw'?'ok':''}">Web: ${wk}</span>`;
 const chips=(u.disabled?'<span class="chip bad">disabled</span> ':'')+(u.has_pw?'':'<span class="chip bad">no password</span> ')+wb;
 const open=S.open===u.name;
 return `<div class="card ${u.disabled?'off':''}"><div class=row>${avatar(u.name)}<div class=grow><b>${n}</b><div style="margin-top:5px">${chips}</div></div></div>
 <div style="margin-top:10px">${fl}</div>
 <div class=btns><button class="btn sm" data-act=edit data-n="${n}" ${busy?'disabled':''}>${ic('edit','s')} Edit</button>
 <button class="btn sm g" data-act=info data-n="${n}">${ic('link','s')} ${open?'Hide':'How to connect'}</button>
 <button class="btn sm g" data-act=toggle data-n="${n}" ${busy?'disabled':''}>${ic('power','s')} ${busy&&!deleting?'Working...':(u.disabled?'Enable':'Disable')}</button>
 <button class="btn sm danger" data-act=ask data-n="${n}" ${busy?'disabled':''}>${ic('trash','s')} ${deleting?'Deleting...':'Delete'}</button></div>${open?connectInfo(u):''}</div>`}
function connectInfo(u){
 const h=S.info.host,p=S.info.smb_port||445,ps=p===445?'':':'+p;
 if(!u.shares||!u.shares.length)return '<div class=ci><div class=note>Give this user a folder first.</div></div>';
 return '<div class=ci>'+u.shares.map(s=>`<div style="margin-bottom:10px"><b>${E(s.name)}</b>
 ${kv('Address','smb://'+h+ps+'/'+s.name)}${p===445?kv('Windows','\\\\'+h+'\\'+s.name):''}</div>`).join('')+
 `<div class=sub>For apps (CX Explorer, Solid Explorer, ...):</div>${kv('Host',h)}${kv('Port',String(p))}${kv('Username',u.name)}
 <div class=note>Password is the one you set for ${E(u.name)}. ${p===445?'':'Windows Explorer can\'t use port '+p+'; use an app or a Mac/Linux address.'}</div></div>`}

function vEdit(){
 const e=S.edit;
 const fl=e.folders.map((f,i)=>`<div class=frow><span class=fi>${ic('folder','s')}</span><div class=grow><div class=fname>${E(pretty(f.path))}</div></div>
 <div class=seg><button class="${f.rw?'':'on'}" data-act=rw data-i=${i} data-v=0>Read</button><button class="${f.rw?'on':''}" data-act=rw data-i=${i} data-v=1>Write</button></div>
 <button class="mini bad" data-act=rm data-i=${i}>${ic('x','s')}</button></div>`).join('')||'<div class=frow><div class=sub style="margin:0">No folders yet.</div></div>';
 return `<div class=wrap><div class=bar><button class=ibtn data-act=cancel>${ic('back')}</button><h1>${e.isNew?'Add user':'Edit '+E(e.name)}</h1></div>
 ${e.err?`<div class="msg bad" style="margin-bottom:12px">${E(e.err)}</div>`:''}
 <div class=card><label>Username</label>
 <input data-bind=name value="${E(e.name)}" ${e.isNew?'':'disabled'} autocapitalize=off autocomplete=off spellcheck=false placeholder="e.g. alex">
 <label>${e.isNew?'Password':'New password'} <span class=hint>(${e.isNew?'at least 4 characters':'leave empty to keep the current one'})</span></label>
 <div class=pw><input data-bind=pw type="${e.show?'text':'password'}" value="${E(e.pw)}" autocomplete=new-password autocapitalize=off>
 <button class="btn g" data-act=eye>${e.show?'Hide':'Show'}</button><button class="btn g" data-act=gen>Generate</button>${e.pw?`<button class=mini data-copy="${E(e.pw)}">Copy</button>`:''}</div><div class=pws id=pwstr>${pwStrHtml(e.pw)}</div></div>
 <div class=card><div class=row style="margin-bottom:2px"><div class="sec grow">Folders this user can open</div><span class="chip ${e.folders.length?'ac':''}">${e.folders.length}</span></div><div style="margin-top:6px">${fl}</div>
 <div class=btns><button class="btn g sm" data-act=pick>${ic('plus','s')} Add folder</button></div></div>
 <div class=card><div class=sec>Web page access (port ${E(S.info.web_port)})</div>
 <div class=note style="margin:4px 0 10px">The web page uses the same username, password and folders. SMB is set per folder above; the web page can only be set once for all of this user's folders.</div>
 <div class=seg style="display:flex"><button class="${e.web==='auto'?'on':''}" data-act=web data-v=auto>Auto</button>
 <button class="${e.web==='ro'?'on':''}" data-act=web data-v=ro>Read only</button>
 <button class="${e.web==='rw'?'on':''}" data-act=web data-v=rw>Read &amp; write</button></div>
 <div class=note>${e.web==='auto'?'Auto: read &amp; write only if every folder above is read &amp; write, otherwise read only.':e.web==='ro'?'Can look at and download files, but not change anything.':'Can also upload, rename, edit and delete files in all of this user\'s folders.'}</div></div>
 <button class="btn big" data-act=save ${e.saving?'disabled':''}>${e.saving?'Saving...':'Save'}</button></div>`}

function vPick(){
 const r=S.pick,mv=r.mode==='movies'||r.mode==='subs',isSub=r.mode==='subs',have=p=>mv?false:!!(S.edit&&(S.edit.folders||[]).some(f=>f.path===p));
 const roots=['/storage/emulated/0','/mnt/pass_through/0/emulated/0','/mnt/user/0/emulated/0','/mnt/runtime/full/emulated/0','/mnt/runtime/write/emulated/0','/data/media/0','/storage','/mnt/media_rw','/mnt','/data/media'];
 let root=roots.find(b=>r.path===b||r.path.indexOf(b+'/')===0)||'/storage';
 let rel=r.path===root?[]:r.path.slice(root.length+1).split('/').filter(Boolean);
 let acc=root;
 const rootLbl=root.endsWith('/emulated/0')||root==='/data/media/0'?'Internal':'Storage';
 const crumbs=[`<span data-act=go data-p="${E(root)}">${rootLbl}</span>`].concat(rel.map(s=>{acc+='/'+s;return `<i>/</i><span data-act=go data-p="${E(acc)}">${E(s)}</span>`})).join(' ');
 const intPath=S.info.internal||'/storage/emulated/0';
 const quick=[`<button class=mini data-act=go data-p="${E(intPath)}">Internal storage</button>`]
  .concat((S.info.sd||[]).map(p=>`<button class=mini data-act=go data-p="${E(p)}">SD card</button>`)).join('');
 const mvAct=isSub?'usesubs':'usemv';
 const use=p=>mv?`<button class=mini data-act=${mvAct} data-p="${E(p)}">Choose</button>`:(have(p)?'<span class="chip ok">Added</span>':`<button class=mini data-act=addp data-p="${E(p)}">+ Add</button>`);
 const dirs=(r.dirs||[]).map(d=>{const p=r.path+'/'+d;return `<div class=dir><span class=fi style="color:var(--mut)">${ic('folder','s')}</span><span class=nm data-act=go data-p="${E(p)}">${E(d)}</span>
  ${use(p)}</div>`}).join('')||
  '<div class=dir><span class=sub style="margin:0">No subfolders here</span></div>';
 const here=mv?(r.path==='/storage'?'':'<button class="btn sm" data-act='+mvAct+' data-p="'+E(r.path)+'">Use this folder</button>'):(have(r.path)?'<span class="chip ok">Added</span>':'<button class="btn sm" data-act=addp data-p="'+E(r.path)+'">Add this</button>');
 return `<div class=wrap><div class=bar><button class=ibtn data-act=donepick>${ic('back')}</button><h1>${isSub?'Pick folder for subtitles':mv?'Pick the movie folder':'Pick folders'}</h1></div>
 <div class=card><div class=quick>${quick}</div><div class=crumbs>${crumbs}</div>
 <div class=row><div class=grow><div class=sub style="margin:0">This folder:</div><div class=fname>${E(pretty(r.path))}</div></div>
 ${here}</div>
 <div style="margin-top:10px">${dirs}</div></div>
 <div class=note>${mv?'Tap a folder name to open it, then tap &quot;Choose&quot; on the folder that holds your movies. Internal storage, the SD card or anywhere else works.':'Tap a folder name to open it, or &quot;+ Add&quot; to give the user that folder. Pick as many as you like, then go back.'}</div></div>`}

/* ---------- connected ---------- */
function vConn(){
 const c=S.conn;
 if(!c)return '<div class=empty>Loading...</div>';
 const ago=t=>t<10?'just now':t<60?t+' s ago':Math.floor(t/60)+' min ago';
 const web=(c.web||[]).map(r=>`<div class=card><div class=row>${avatar(r.name||'?')}
 <div class=grow><b>${E(r.name)}</b><div class=sub>${E(r.ip)} &middot; Web page &middot; ${ago(r.ago)}${r.hits>1?' &middot; '+r.hits+' requests':''}</div></div>
 <button class="mini bad" data-act=wask data-n="${E(r.name)}">Sign out</button></div></div>`).join('');
 const smbN=c.rows?c.rows.length:0,webN=c.web?c.web.length:null,winM=Math.round((c.web_window||300)/60);
 const kpis=`<div class="kpis three"><div class="kpi ${smbN?'ok':''}"><div class=kn>${c.rows?smbN:'?'}</div><div class=kl>SMB clients</div></div><div class="kpi ${webN?'ac':''}"><div class=kn>${webN==null?'—':webN}</div><div class=kl>Web visitors</div></div><div class=kpi><div class=kn>${winM}m</div><div class=kl>Window</div></div></div>`;
 const actbar=`<div class=btns style="margin-top:10px"><button class="btn g sm" data-act=connref>${ic('refresh','s')} Refresh</button></div>`;
 const note='<div class=note>Updates every few seconds. '+(c.web==null?'Web page visitors are listed when FileBrowser Quantum is active (miniserve and classic File Browser do not expose live visitor logs).':'Web page visitors are listed while they are active (a request in the last '+winM+' minutes): the web page has no live connections to count and can only sign everybody out at once.')+'</div>';
 if(c.error)return kpis+`<div class=card><span class="chip bad">Couldn't read the SMB connections</span><div class=sub style="margin-top:8px">${E(c.error)}</div></div>`+web+actbar+note;
 const smb=c.rows.map(r=>`<div class=card><div class=row>${avatar(r.name||'?')}
 <div class=grow><b>${E(r.name)}</b><div class=sub>${E(r.machine)} &middot; ${E(r.protocol||'SMB')}</div></div>
 <button class="mini bad" data-act=kick data-pid="${r.pid}">Disconnect</button></div></div>`).join('');
 return kpis+(smb+web||`<div class=empty><div class=big>${ic('link','l')}</div><b>Nobody is connected</b><div class=sub>Devices using SMB or the web page right now show up here.</div></div>`)+actbar+note}

/* ---------- status ---------- */
function vStatus(){
 const st=S.status;
 if(!st)return '<div class=empty>Loading...</div>';
 if(st.error)return `<div class=card><span class="chip bad">Couldn't read the status</span><div class=sub style="margin-top:8px">${E(st.error)}</div></div>`;
 const bad=st.services.filter(x=>!x.ok&&!x.optional&&!x.stopped);
 const paused=st.services.filter(x=>!x.ok&&x.stopped);
 const top=bad.length?`<div class=card><div class=hero><div class="ring bad">${ic('alert','l')}</div><div class=grow><h2>${E(bad.map(x=>x.name).join(', '))} not running</h2>
  <div class=sub style="margin:0">${st.watchdog.on?'The watchdog will try to restart it, or tap Start below.':'The watchdog is paused - tap Start below or turn the watchdog on.'}</div></div></div></div>`:
  paused.length?`<div class=card><div class=hero><div class="ring warn">${ic('power','l')}</div><div class=grow><h2>${E(paused.map(x=>x.name).join(', '))} paused</h2>
  <div class=sub style="margin:0">Stopped on purpose (watchdog won't restart until you tap Start).</div></div></div></div>`:
  `<div class=card><div class=hero><div class="ring ok">${ic('check','l')}</div><div class=grow><h2>Everything is running</h2><div class=sub style="margin:0">SMB, the web page and this page are all answering.</div></div></div></div>`;
 const svcBtns=x=>{
  if(x.id!=='smb'&&x.id!=='web')return '';
  const busy=!!S.svcBusy[x.id];
  if(busy)return '<span class="chip ac">Working...</span>';
  return x.ok?`<button class=mini data-act=svcact data-id="${x.id}" data-sact=restart>${ic('refresh','s')} Restart</button><button class="mini bad" data-act=svcact data-id="${x.id}" data-sact=stop>${ic('power','s')} Stop</button>`
   :`<button class="btn sm" data-act=svcact data-id="${x.id}" data-sact=start>${ic('power','s')} Start</button>`};
 const svc=st.services.map(x=>`<div class=frow><span class="dot ${x.ok?'ok':(x.stopped||x.optional?'warn':'bad')}"></span>
  <div class=grow><div class=fname>${E(x.name)}</div><div class=sub style="margin:0">${E(x.detail)}</div></div>
  <div class=sacts><span class="chip ${x.ok?'ok':(x.stopped?'warn':(x.optional?'':'bad'))}">${x.ok?'Running':(x.stopped?'Stopped':(x.optional?'Off':'DOWN'))}</span>${svcBtns(x)}</div></div>`).join('');
 const wk=st.wakelock||{};
 const wkLbl=wk.held?(wk.kernel?'Held':'App only'):'Off';
 const wkCls=wk.held?(wk.kernel?'ok':'warn'):'';
 const wkDesc=wk.held
  ?(wk.kernel?'Phone CPU stays awake for transfers'+(wk.sources&&wk.sources.length?' ('+E(wk.sources.join(', '))+')':''):'App partial lock is active, but kernel sysfs lock is off or unavailable'+(wk.sources&&wk.sources.length?' ('+E(wk.sources.join(', '))+')':''))
  :'Android Doze may pause or slow transfers when the screen turns off.';
 const wkCard=`<div class=card><div class=row><span class="ring ${wkCls}" style="${wk.held?'':'background:var(--chip);color:var(--mut)'}">${ic(wk.held?'zap':'moon','l')}</span><div class=grow>
  <b>Wake lock</b> <span class="chip ${wkCls}">${wkLbl}</span>
  <div class=sub style="margin-bottom:0">${wkDesc}</div></div>
  <button class="btn sm ${wk.held?'danger':''}" data-act=wakelock ${S.wkBusy?'disabled':''}>${S.wkBusy?'Working...':(wk.held?'Release':'Hold')}</button></div></div>`;
 const ph=st.phone,b=ph.battery;
 let warn='';
 if(b&&b.level<15&&!b.charging)warn+='<span class="chip bad">Battery low - plug the phone in</span> ';
 if(b&&b.temp&&b.temp>=43)warn+=`<span class="chip bad">Hot: ${b.temp.toFixed(0)} &deg;C</span> `;
 [['internal','Internal storage'],['sd','SD card']].forEach(k=>{const d=ph[k[0]];if(d&&d.total&&d.free/d.total<0.1)warn+=`<span class="chip bad">${k[1]} almost full</span> `});
 const tiles=[];
 if(b)tiles.push(`<div class=tile><div class=k>${ic('battery','s')} Battery</div><div class=v>${b.level}%</div><div class=sub style="margin:0">${b.charging?'charging':'on battery'}${b.temp?' &middot; '+b.temp.toFixed(0)+' &deg;C':''}</div></div>`);
 tiles.push(`<div class=tile><div class=k>${ic('clock','s')} Up for</div><div class=v style="font-size:17px;padding-top:3px">${fmtUp(ph.uptime)}</div><div class=sub style="margin:0">${st.connected==null?'':st.connected+' SMB'}${st.web_connected==null?'':(st.connected==null?'':' &middot; ')+st.web_connected+' web'}</div></div>`);
 if(ph.load)tiles.push(`<div class=tile><div class=k>${ic('chip','s')} CPU load</div><div class=v style="font-size:17px;padding-top:3px">${E(ph.load)}</div><div class=sub style="margin:0">1m / 5m average</div></div>`);
 const host=S.info.host||'';
 const qbar=host?`<div class=qbar><button class=mini data-copy="http://${E(host)}:${E(S.info.web_port||8080)}">${ic('globe','s')} Copy Web URL</button><button class=mini data-copy="http://${E(host)}:${E(location.port||'8081')}">${ic('server','s')} Copy Admin URL</button><button class="mini bad" data-act=restartall ${(S.svcBusy.smb||S.svcBusy.web)?'disabled':''}>${ic('refresh','s')} Restart SMB &amp; Web</button></div>`:'';
 const bars=[['internal','Internal storage'],['sd','SD card']].filter(k=>ph[k[0]]).map(k=>{const d=ph[k[0]];
  return `<div style="margin-top:14px"><div class=row><div class=grow><b>${k[1]}</b></div><span class=sub style="margin:0">${fmtB(d.free)} free of ${fmtB(d.total)}</span></div>${meter(d.total-d.free,d.total)}</div>`}).join('');
 const mem=ph.mem?`<div style="margin-top:14px"><div class=row><div class=grow><b>Memory</b></div><span class=sub style="margin:0">${fmtB(ph.mem.free)} free of ${fmtB(ph.mem.total)}</span></div>${meter(ph.mem.total-ph.mem.free,ph.mem.total)}</div>`:'';
 const wd=st.watchdog;
 const rs=Object.keys(wd.restarts).filter(k=>wd.restarts[k]>0).map(k=>k+': '+wd.restarts[k]).join(', ');
 const evs=wd.events.length?wd.events.map(e=>`<div class=ev>${E(e)}</div>`).join(''):'<div class=sub>Nothing has needed restarting.</div>';
 return top+`<div class=card><div class=sec>Services</div><div style="margin-top:4px">${svc}</div>${qbar}</div>`+wkCard+`
 <div class=card><div class=sec>Phone</div>${warn?'<div style="margin:8px 0">'+warn+'</div>':''}<div class=tiles style="margin-top:8px">${tiles.join('')}</div>${bars}${mem}</div>
 <div class=card><div class=row><div class=grow><b>Watchdog</b> <span class="chip ${wd.on?'ok':'bad'}">${wd.on?'on':'paused'}</span>
  <div class=sub style="margin-bottom:0">Restarts SMB, the web page and the name service if they stop (checked every 60 seconds when healthy, at most 3 times in 30 minutes).${rs?' Restarts lately: '+E(rs)+'.':''}</div></div></div>
  <div class=btns><button class="btn g sm" data-act=wd ${S.wdBusy?'disabled':''}>${S.wdBusy?'Working...':(wd.on?'Pause watchdog':'Turn watchdog on')}</button></div>
  <div style="margin-top:10px">${evs}</div></div>`}

/* ---------- movies ---------- */
const MVL={ok:'OK',remux:'Re-wrap',audio:'Fix sound',convert:'Re-encode',broken:'Unreadable'};
const mvDo=i=>(i.action==='remux'||i.action==='audio'||i.action==='convert')&&!i.web_copy;
const fmtDur=s=>s?Math.floor(s/3600)+':'+String(Math.floor(s%3600/60)).padStart(2,'0')+' h':'';
function mvBusy(){const d=S.mv.data;if(!d)return false;const c=d.convert;return d.scan.state==='scanning'||!!(c&&c.state==='running'&&c.alive)}
async function loadMovies(bg){
 if(bg&&document.hidden)return;
 const m=S.mv;
 try{const d=await api('/api/movies');m.data=d;m.err='';
  if(!m.folder&&d.default)m.folder=d.default;
  if(d.scan.state==='done'&&d.scan.t!==m.seen){m.seen=d.scan.t;m.sel={};d.scan.items.forEach(i=>{if(mvDo(i))m.sel[i.path]=true})}}
 catch(e){if(e.message==='signin')return;m.err=e.message}
 const sig=JSON.stringify([m.data,m.err]);
 if(bg&&(S.confirm||document.hidden||sig===S._lastMv))return;
 S._lastMv=sig;
 if(S.tab==='movies'&&!S.edit&&!S.pick)render()}
function mvConvCard(cv){
 const run=cv.state==='running'&&cv.alive,cur=cv.current;
 const title={running:'Making web copies...',done:'Finished',stopped:'Stopped',interrupted:'Interrupted'}[cv.state]||cv.state;
 const qChip=`<span class="chip ac">${cv.quality==='balanced'?'Balanced (CRF 19)':'Highest Quality (CRF 16)'}</span>`;
 const why=cv.state==='interrupted'?'<div class=note>It was stopped by a restart of the phone (or killed). Check the folder again and start it again to carry on: finished copies are kept.</div>':'';
 const prog=run&&cur?`<div class=sub style="margin:8px 0 0">File ${cur.n} of ${cur.of}: <b>${E(cur.name)}</b> (${cur.kind==='hls'?'HLS &middot; ':''}${E((MVL[cur.action]||cur.action).toLowerCase())})</div>${meter(cur.percent,100,'')}<div class=sub style="margin:0">${cur.percent}%</div>`:'';
 const res=(cv.results||[]).slice(-6).reverse().map(r=>`<div class=frow><span class="chip ${r.result==='done'?'ok':r.result==='failed'?'bad':''}">${E(r.result)}</span><div class=grow><div class=fname>${E(r.name)}</div>${r.note?`<div class=sub style="margin:0">${E(r.note)}</div>`:''}</div></div>`).join('');
 return `<div class=card><div class=row><span class="ring ${run?'':(cv.failed?'bad':'ok')}">${ic(run?'film':(cv.failed?'alert':'check'),'l')}</span><div class=grow><h2>${E(title)}</h2>
  <div class=sub style="margin:0">Done ${cv.done||0} &middot; failed ${cv.failed||0} &middot; skipped ${cv.skipped||0} &middot; of ${cv.total||0} &nbsp;${qChip}</div></div></div>${prog}${why}
  ${run?`<div class=note>It keeps going in the background, even if you close this page. Keep the phone charging: re-encoding makes it work hard and warm.</div>
  <div class=btns><button class="btn danger sm" data-act=mvstop>${ic('power','s')} Stop</button></div>`:''}
  ${res?'<div style="margin-top:10px">'+res+'</div>':''}</div>`}
const SUB_QUICK_LANGS=[['ar','Arabic'],['en','English'],['fr','French'],['es','Spanish'],['de','German'],['tr','Turkish'],['it','Italian'],['ru','Russian'],['pt','Portuguese'],['hi','Hindi']];
async function loadSubsConfig(quiet){
 const sb=S.subs;
 try{
  const c=await api('/api/subs/config');sb.cfg=c;
  sb.cfgForm.provider=c.provider||'both';
  sb.cfgForm.default_langs=(c.default_langs&&c.default_langs.length)?c.default_langs.slice():['ar','en'];
  sb.cfgForm.overwrite=c.overwrite!==false;
  sb.cfgForm.make_default=c.make_default!==false;
  if(!c.has_subdl_key&&!c.has_os_key&&!quiet)sb.cfgOpen=true;
 }catch(e){if(e.message==='signin')return;sb.cfgErr=e.message}
 if(S.tab==='movies'&&sb.subtab==='subs'&&!S.edit&&!S.pick)render()}
async function loadSubsList(folder){
 const sb=S.subs;if(sb.loading)return;
 const f=folder!=null?folder:(sb.folder||S.mv.folder||'');
 sb.loading=true;sb.err='';render();
 try{
  const r=await api('/api/subs/list'+(f?'?folder='+encodeURIComponent(f):''));
  sb.folder=r.folder||f;sb.items=r.items||[];sb.loaded=true;
  if(r.folder&&!S.mv.folder)S.mv.folder=r.folder;
 }catch(e){if(e.message==='signin')return;sb.err=e.message}
 finally{sb.loading=false;if(S.tab==='movies'&&sb.subtab==='subs'&&!S.edit&&!S.pick)render()}}
function subsApplyItem(it,res){
 if(!it||!res)return;
 it.tracks=res.tracks||[];
 it.track_langs=res.track_langs||[...new Set(it.tracks.map(t=>t.lang).filter(l=>l&&l!=='und'))];
 it.has_ar=it.track_langs.indexOf('ar')>=0;
 it.has_en=it.track_langs.indexOf('en')>=0;
 it.has_default=res.has_default!=null?!!res.has_default:it.tracks.some(t=>t.is_default);
 it.needs_fix=res.needs_fix!=null?!!res.needs_fix:(it.tracks.some(t=>t.needs_rename)||(it.tracks.length>0&&!it.has_default));
 if(res.has_embedded!=null)it.has_embedded=!!res.has_embedded;
 if(res.embedded_name!=null)it.embedded_name=res.embedded_name;
}
function subsListHtml(){
 const sb=S.subs,q=String(sb.q||'').trim().toLowerCase(),flt=sb.flt||'all',hasFf=!!(sb.cfg&&sb.cfg.quantum&&sb.cfg.quantum.has_ffmpeg);
 const list=(sb.items||[]).filter(it=>{
  if(flt==='no_ar'&&it.has_ar)return false;
  if(flt==='no_en'&&it.has_en)return false;
  if(flt==='none'&&it.tracks&&it.tracks.length)return false;
  if(flt==='fix'&&!it.needs_fix)return false;
  if(q&&it.rel.toLowerCase().indexOf(q)<0&&((it.query_info&&it.query_info.query)||'').toLowerCase().indexOf(q)<0)return false;
  return true;
 });
 if(!list.length)return `<div class=empty style="padding:18px 8px"><div class=big>${ic('cc','l')}</div><b>${sb.items.length?'No movies match that filter':'No videos found in this folder'}</b><div class=sub>${sb.items.length?'Try switching filters or clearing the search box.':'Choose another folder that holds your movie files.'}</div></div>`;
 return list.map(it=>{
  const eb=!!(sb.embedBusy&&sb.embedBusy[it.path]);
  const chips=(it.tracks||[]).map(t=>{
   const cls=t.needs_rename?'warn':(t.is_default?'ok':(t.lang==='ar'||t.lang==='en'?'ok':'ac'));
   const lbl=t.is_default?('Default '+E(t.ext)):(E((t.lang||'??').toUpperCase())+' '+E(t.ext)+(t.is_hi?' HI':'')+(t.needs_rename?' · old name':''));
   const db=!!(sb.defBusy&&sb.defBusy[t.path]);
   const star=(!t.is_default&&!it.is_embedded_copy)?`<button type=button class=substar data-act=subdefault data-p="${E(t.path)}" data-v="${E(it.path)}" data-n="${E(t.name)}" title="Set as default auto-load (${E(t.name)})" aria-label="Set ${E(t.name)} as default" ${db?'disabled':''}>&#9733;</button>`:'';
   return `<span class="subchip ${cls}" title="${E(t.name)}">${lbl}${star}<button type=button data-act=subdel data-p="${E(t.path)}" data-v="${E(it.path)}" data-n="${E(t.name)}" aria-label="Delete ${E(t.name)}">&times;</button></span>`;
  }).join('');
  const metaBadges=(it.is_embedded_copy?' &middot; <b style="color:var(--ok)">Embedded copy</b>':(it.has_embedded?` &middot; <span style="color:var(--ok)">Embedded: ${E(it.embedded_name)}</span>`:''))
   +(it.is_web_copy?' &middot; Web copy':'')
   +(it.needs_fix?' &middot; <span style="color:var(--warn)">Needs name fix</span>':'');
  const embBtn=(!it.is_embedded_copy&&it.tracks&&it.tracks.length&&hasFf)
   ?`<button class="btn g sm" data-act=subembed data-v="${E(it.path)}" ${eb?'disabled':''} title="Losslessly embed subtitles into a new copy (zero quality loss)">${eb?'Embedding...':'Embed'}</button>`:'';
  return `<div class=frow style="align-items:flex-start"><span class=fi style="margin-top:2px">${ic('film','s')}</span><div class=grow><div class=fname>${E(it.rel)}</div>
   <div class=sub style="margin:2px 0 0">${fmtB(it.size)}${metaBadges}</div>
   <div class=subchips>${chips||'<span class=sub style="margin:0">No subtitles yet</span>'}</div></div>
   <div class=subacts>${embBtn}<button class="btn sm" data-act=subopen data-v="${E(it.path)}">${ic('search','s')} Find</button></div></div>`;
 }).join('')}
function subsQuantumCard(){
 const sb=S.subs,q=sb.cfg&&sb.cfg.quantum;
 if(!q)return '';
 const isQ=q.backend==='quantum';
 const badges=isQ
  ?((q.running&&q.embedded_enabled)?'<span class="chip ok">Quantum subtitles active</span>':(q.running?`<span class="chip warn">Quantum on legacy level ${q.level}</span>`:'<span class="chip bad">Quantum stopped</span>'))
   +(q.has_ffmpeg?' <span class="chip ok">ffmpeg ready</span>':' <span class="chip warn">ffmpeg missing</span>')
  :`<span class=chip>Web backend: ${E(q.backend||'none')}</span>`+(q.has_ffmpeg?' <span class="chip ok">ffmpeg ready</span>':' <span class="chip warn">ffmpeg missing</span>');
 const hint=isQ
  ?((q.running&&q.embedded_enabled)
    ?'Exact-match sidecars (<b>Movie.web.srt</b> / <b>.vtt</b>) and embedded tracks are enabled for Quantum &amp; VLC.'
    :'Restart Quantum once to enable <code>extractEmbeddedSubtitles</code>'+(q.has_ffmpeg?' and <code>ffmpegPath</code>':'')+'.')
  :'Exact-match <b>Movie.web.srt</b> &amp; <b>.vtt</b> auto-load in VLC and SMB apps; Embed creates a universal copy with zero quality loss.';
 const btn=isQ?`<button class="btn ${q.embedded_enabled&&q.running?'g':'sm'} sm" data-act=subqbrestart ${sb.qbBusy?'disabled':''} style="flex:none">${sb.qbBusy?'Restarting...':'Restart Quantum'}</button>`:'';
 return `<div class=card><div class=row><span class=fi>${ic('globe','s')}</span><div class=grow><b>Quantum &amp; VLC subtitle readiness</b><div style="margin-top:4px">${badges}</div><div class=sub style="margin:6px 0 0">${hint}</div></div>${btn}</div></div>`}
function subsCfgCard(){
 const sb=S.subs,c=sb.cfg,f=sb.cfgForm;
 const hasAny=!!(c&&(c.has_subdl_key||c.has_os_key));
 const status=hasAny
  ?`${c.has_subdl_key?'<span class="chip ok">SubDL ready</span> ':''}${c.has_os_key?'<span class="chip ok">OpenSubtitles ready'+(c.has_os_login?' (login saved)':' (search only)')+'</span>':''}`
  :'<span class="chip warn">Add an API key to search online</span>';
 if(!sb.cfgOpen)return `<div class=card><div class=row><span class=fi>${ic('key','s')}</span><div class=grow><b>Subtitle sources</b><div style="margin-top:4px">${status}</div></div><button class="btn g sm" data-act=subcfg>Settings</button></div></div>`;
 const langBtns=SUB_QUICK_LANGS.map(([code,lbl])=>{const on=(f.default_langs||[]).indexOf(code)>=0;return `<button type=button class="fchip ${on?'on':''}" data-act=subcfglang data-l="${code}">${E(lbl)} (${code.toUpperCase()})</button>`}).join('');
 return `<div class=card><div class=row><span class=fi>${ic('key','s')}</span><div class=grow><h2>Subtitle sources</h2><div class=sub style="margin:0">Keys are stored privately (owner-only, chmod 600) on the phone and are never shown back.</div></div><button class="btn g sm" data-act=subcfg>Hide</button></div>
  ${sb.cfgErr?`<div class="msg bad" style="margin-top:10px">${E(sb.cfgErr)}</div>`:''}
  <div style="margin-top:12px"><label>SubDL API key <span class=hint>&mdash; easiest default (works with API key only) ${c&&c.has_subdl_key?'&middot; <b>Saved ('+E(c.subdl_hint)+')</b>':''}</span></label>
  <div class=pw><input type=password autocomplete=off data-subcfg=subdl_key value="${E(f.subdl_key)}" placeholder="${c&&c.has_subdl_key?'Saved — leave blank to keep':'Paste free SubDL API key'}">${c&&c.has_subdl_key?`<button type=button class="btn g sm" data-act=subclr data-k=subdl>${f.clear_subdl?'Undo clear':'Clear'}</button>`:''}</div></div>
  <div style="margin-top:8px"><label>OpenSubtitles API key <span class=hint>&mdash; optional backup + movie-hash match ${c&&c.has_os_key?'&middot; <b>Saved ('+E(c.os_hint)+')</b>':''}</span></label>
  <div class=pw><input type=password autocomplete=off data-subcfg=os_key value="${E(f.os_key)}" placeholder="${c&&c.has_os_key?'Saved — leave blank to keep':'Paste free OpenSubtitles API key'}">${c&&c.has_os_key?`<button type=button class="btn g sm" data-act=subclr data-k=os>${f.clear_os?'Undo clear':'Clear'}</button>`:''}</div></div>
  <div class=subgrid style="margin-top:4px">
   <div><label>OpenSubtitles username <span class=hint>(needed for OS downloads)</span></label><input type=text autocomplete=off data-subcfg=os_user value="${E(f.os_user)}" placeholder="Optional username"></div>
   <div><label>OpenSubtitles password <span class=hint>${c&&c.has_os_login?'Saved — blank keeps it':'Optional'}</span></label><input type=password autocomplete=off data-subcfg=os_pass value="${E(f.os_pass)}" placeholder="${c&&c.has_os_login?'Saved — leave blank to keep':'Optional password'}"></div>
  </div>
  ${c&&c.has_os_login?`<div style="margin:-4px 0 8px"><button type=button class="mini bad" data-act=subclr data-k=os_login>${f.clear_os_login?'Undo clear login':'Clear saved OpenSubtitles login'}</button></div>`:''}
  <label style="margin-top:6px">Default search source</label>
  <div class=seg style="display:flex;margin:5px 0 12px">${[['both','Both'],['subdl','SubDL'],['opensubtitles','OpenSubtitles']].map(([v,l])=>`<button type=button class="${f.provider===v?'on':''}" data-act=subcfgprov data-v="${v}">${l}</button>`).join('')}</div>
  <label>Default languages</label>
  <div class=filters style="margin-top:5px;flex-wrap:wrap">${langBtns}</div>
  <label class=chk style="margin-top:8px"><input type=checkbox data-subcfg-ow ${f.overwrite?'checked':''}> Replace existing <code>.srt</code> / <code>.vtt</code> of the same language</label>
  <label class=chk style="margin-top:4px"><input type=checkbox data-subcfg-def ${f.make_default?'checked':''}> Set as default auto-load (<code>Video.srt</code> + <code>Video.vtt</code> for Quantum &amp; VLC)</label>
  <div class=btns><button class="btn sm" data-act=subsave ${sb.cfgBusy?'disabled':''}>${sb.cfgBusy?'Saving...':'Save subtitle settings'}</button></div></div>`}
function vSubtitles(){
 const sb=S.subs;
 const fixN=(sb.items||[]).filter(x=>x.needs_fix).length;
 const folder=`<div class=card><div class=row><span class=fi>${ic('folder','s')}</span><div class=grow><div class=sub style="margin:0">Movies folder</div><div class=fname>${sb.folder?E(pretty(sb.folder)):'No folder chosen yet'}</div></div></div>
  <div class=btns><button class="btn g sm" data-act=subpick ${sb.loading?'disabled':''}>${ic('folder','s')} Choose folder</button><button class="btn sm" data-act=subscan ${sb.loading?'disabled':''}>${ic('refresh','s')} ${sb.loading?'Scanning...':'Scan folder'}</button>${sb.loaded&&sb.items.length?`<button class="btn ${fixN?'':'g'} sm" data-act=subfix ${(sb.fixBusy||sb.loading)?'disabled':''}>${sb.fixBusy?'Fixing...':'Fix names for Quantum &amp; VLC'+(fixN?' ('+fixN+')':'')}</button>`:''}</div>
  <div class=note>Saves clean UTF-8 subtitles using the exact video name (keeping <b>.web</b> on <b>Movie.web.mp4</b>) plus a default auto-load pair (<b>Movie.web.srt</b> / <b>.vtt</b>) so Quantum and VLC pick them up automatically. Tap <b>&#9733;</b> on any track to make it default, or <b>Embed</b> to copy it losslessly inside the video.</div></div>`;
 let body='';
 if(sb.err)body=`<div class=card><span class="chip bad">Couldn't scan folder</span><div class=sub style="margin-top:8px">${E(sb.err)}</div></div>`;
 else if(sb.loading&&!sb.loaded)body='<div class=empty>Scanning videos and subtitles...</div>';
 else if(sb.loaded){
  const total=sb.items.length,noAr=sb.items.filter(x=>!x.has_ar).length,noEn=sb.items.filter(x=>!x.has_en).length,noAny=sb.items.filter(x=>!x.tracks||!x.tracks.length).length;
  const flt=sb.flt||'all';
  body=`<div class=card><div class=sec>Videos (${total})</div>
   <div class=filters style="margin-top:6px">
    <button class="fchip ${flt==='all'?'on':''}" data-act=subflt data-v=all>All (${total})</button>
    ${fixN?`<button class="fchip ${flt==='fix'?'on':''}" data-act=subflt data-v=fix>Needs fix (${fixN})</button>`:''}
    <button class="fchip ${flt==='no_ar'?'on':''}" data-act=subflt data-v=no_ar>Missing Arabic (${noAr})</button>
    <button class="fchip ${flt==='no_en'?'on':''}" data-act=subflt data-v=no_en>Missing English (${noEn})</button>
    <button class="fchip ${flt==='none'?'on':''}" data-act=subflt data-v=none>No subs (${noAny})</button>
   </div>
   <div class=search style="margin:6px 0 8px">${ic('search','s')}<input type=search data-subq value="${E(sb.q||'')}" placeholder="Filter movies..."></div>
   <div id=sublist>${subsListHtml()}</div></div>`;
 }else{
  body=`<div class=empty><div class=big>${ic('cc','l')}</div><b>Ready to fetch subtitles</b><div class=sub>Choose your movies folder and tap Scan folder.</div></div>`;
 }
 return subsQuantumCard()+subsCfgCard()+folder+body}
function subSearchModal(){
 const sr=S.subs.search;if(!sr)return '';
 const v=sr.video;
 const langBtns=SUB_QUICK_LANGS.map(([code,lbl])=>{const on=(sr.langs||[]).indexOf(code)>=0;return `<button type=button class="fchip ${on?'on':''}" data-act=submlang data-l="${code}">${E(lbl)}</button>`}).join('');
 const warns=(sr.warnings||[]).map(w=>`<div class="msg bad" style="margin:6px 0;padding:8px 11px;font-size:12.5px">${E(w)}</div>`).join('');
 const resHtml=sr.busy?'<div class=empty style="padding:20px 8px">Searching subtitle sources...</div>':
  (sr.results&&sr.results.length?sr.results.map((r,idx)=>{
   const dk=r.id||String(idx),dlB=sr.dlBusy&&sr.dlBusy[dk],done=sr.done&&sr.done[dk];
   const badges=`<span class="chip ${r.provider==='subdl'?'ac':''}">${r.provider==='subdl'?'SubDL':'OpenSubtitles'}</span>`
    +`<span class="chip ok">${E((r.lang||'??').toUpperCase())} &middot; ${E(r.lang_label||'')}</span>`
    +(r.hash_match?'<span class="chip ok">Hash match</span>':'')
    +(r.hi?'<span class=chip>HI</span>':'')
    +(r.ai?'<span class=chip warn">AI</span>':'')
    +(r.downloads?`<span class=sub style="margin:0">${r.downloads} dl</span>`:'');
   return `<div class=subres><div class=grow><div class=rtitle>${E(r.release||r.name)}</div>${r.release&&r.name&&r.release!==r.name?`<div class=sub style="margin:2px 0 0">${E(r.name)}</div>`:''}<div class=rmeta>${badges}</div></div>
    <button class="btn sm ${done?'g':''}" data-act=subdl data-i="${idx}" ${(dlB||done)?'disabled':''} style="flex:none">${done?ic('check','s')+' Saved':(dlB?'Saving...':'Download')}</button></div>`;
  }).join(''):(sr.searched?'<div class=empty style="padding:18px 8px"><b>No subtitles found</b><div class=sub>Try shortening the title, clearing the year, or switching language/source.</div></div>':''));
 return `<div class="modal wide" data-sub-bg=1><div class=card>
  <div class=row><div class=grow><h2>Find subtitles</h2><div class=sub style="margin:2px 0 0">${E(v.rel)}</div></div><button class=ibtn data-act=subclose aria-label="Close">${ic('x')}</button></div>
  <div style="margin-top:10px"><label>Title / search</label><input type=text data-subf=query value="${E(sr.query)}" placeholder="Movie or show title"></div>
  <div class=subgrid>
   <div><label>Year <span class=hint>(optional)</span></label><input type=text inputmode=numeric data-subf=year value="${E(sr.year||'')}" placeholder="2026"></div>
   <div style="display:flex;gap:8px">
    <div style="flex:1"><label>Season</label><input type=text inputmode=numeric data-subf=season value="${E(sr.season||'')}" placeholder="—"></div>
    <div style="flex:1"><label>Episode</label><input type=text inputmode=numeric data-subf=episode value="${E(sr.episode||'')}" placeholder="—"></div>
   </div>
  </div>
  <label>Languages</label>
  <div class=filters style="margin-top:4px;flex-wrap:wrap">${langBtns}</div>
  <div style="display:flex;gap:8px;align-items:center;margin-top:4px"><input type=text data-subf=customLang value="${E(sr.customLang||'')}" placeholder="Extra ISO code (e.g. nl, pl, ko)" style="margin:0;flex:1"></div>
  <label style="margin-top:10px">Source</label>
  <div class=seg style="display:flex;margin:4px 0 8px">${[['both','Both'],['subdl','SubDL'],['opensubtitles','OpenSubtitles']].map(([val,lbl])=>`<button type=button class="${sr.provider===val?'on':''}" data-act=submprov data-v="${val}">${lbl}</button>`).join('')}</div>
  <label class=chk><input type=checkbox data-subf-hash ${sr.use_hash?'checked':''}> Match file hash on OpenSubtitles (best sync)</label>
  <label class=chk><input type=checkbox data-subf-def ${sr.make_default?'checked':''}> Set as default auto-load (<code>Video.srt</code> + <code>Video.vtt</code>)</label>
  <button class="btn big" data-act=subgo ${sr.busy?'disabled':''}>${ic('search','s')} ${sr.busy?'Searching...':'Search subtitles'}</button>
  ${sr.err?`<div class="msg bad" style="margin-top:10px">${E(sr.err)}</div>`:''}
  ${warns}
  <div style="margin-top:12px">${resHtml}</div>
 </div></div>`}
function vMovies(){
 const m=S.mv,d=m.data,sb=S.subs;
 const subTabs=`<div class=seg style="display:flex;margin:0 0 12px"><button class="${sb.subtab==='convert'?'on':''}" data-act=mvsubtab data-v=convert>${ic('film','s')} Convert</button><button class="${sb.subtab==='subs'?'on':''}" data-act=mvsubtab data-v=subs>${ic('cc','s')} Subtitles</button></div>`;
 if(sb.subtab==='subs')return subTabs+vSubtitles();
 if(m.err&&!d)return subTabs+`<div class=card><span class="chip bad">Couldn't load the movie tools</span><div class=sub style="margin-top:8px">${E(m.err)}</div></div>`;
 if(!d)return subTabs+'<div class=empty>Loading...</div>';
 if(!d.tools)return subTabs+`<div class=card><div class=row><span class=ring style="background:var(--warnbg);color:var(--warn)">${ic('film','l')}</span><div class=grow><h2>One-time setup needed</h2>
  <div class=sub style="margin:0">Making movies playable in browsers uses a video tool called ffmpeg, which isn't installed yet.</div></div></div>
  <div class=note>Open the Terminal tab or Termux and run this once (it downloads ffmpeg, which is big, so use Wi-Fi):</div>${kv('Command','smb movies setup')}
  <div class=note>Then come back here and pull down to refresh. You can still use the <b>Subtitles</b> tab right now.</div></div>`;
 const sc=d.scan,cv=d.convert,run=!!(cv&&cv.state==='running'&&cv.alive),scanning=sc.state==='scanning',busy=run||scanning||!!m.busy,mq=mvQuality();
 const qCtrl=`<div style="margin-top:12px"><div class=sub style="margin:0 0 6px">Encoding quality (when re-encoding is needed; compatible H.264/AAC &amp; HLS streams copy losslessly)</div>
  <div class=seg style="display:flex"><button class="${mq==='highest'?'on':''}" data-act=mvqual data-v=highest ${busy?'disabled':''}>Highest (CRF 16 &middot; Full Res)</button><button class="${mq==='balanced'?'on':''}" data-act=mvqual data-v=balanced ${busy?'disabled':''}>Balanced (CRF 19 &middot; Faster)</button></div></div>`;
 const folder=`<div class=card><div class=row><span class=fi>${ic('folder','s')}</span><div class=grow><div class=sub style="margin:0">Folder with the movies</div><div class=fname>${m.folder?E(pretty(m.folder)):'No folder chosen yet'}</div></div></div>
  <div class=btns><button class="btn g sm" data-act=mvpick ${busy?'disabled':''}>${ic('folder','s')} Choose folder</button><button class="btn sm" data-act=mvcheck ${(!m.folder||busy)?'disabled':''}>${ic('search','s')} Check it</button></div>${qCtrl}
  <div class=note>Supports MKV, AVI, MP4, MOV, WebM, TS, and segmented HLS folders (<code>index.m3u8</code> + <code>init0.mp4</code> / <code>.m4s</code> / <code>.ts</code>). &quot;Check it&quot; changes nothing: it finds videos that won&#39;t play on every device.</div></div>`;
 const conv=cv?mvConvCard(cv):'';
 let body='';
 if(scanning){
  body=`<div class=card><div class=row><div class=grow><b>Looking at your movies...</b><div class=sub style="margin:0">${sc.scanned} of ${sc.total} checked</div></div></div>${meter(sc.scanned,sc.total||1,'')}<div class=note>Folder: ${E(pretty(sc.folder))}</div></div>`}
 else if(sc.state==='error'){body=`<div class=card><span class="chip bad">Couldn't check that folder</span><div class=sub style="margin-top:8px">${E(sc.error)}</div></div>`}
 else if(sc.state==='done'){
  const its=sc.items,todo=its.filter(i=>i.action!=='ok'&&!i.web_copy),doable=todo.filter(mvDo),broken=todo.filter(i=>i.action==='broken');
  const fine=its.filter(i=>i.action==='ok'&&!i.web_copy).length,hasw=its.filter(i=>i.web_copy).length;
  const stale=m.folder&&sc.folder&&m.folder!==sc.folder?`<div class="msg warn" style="margin:8px 0">Folder changed to <b>${E(pretty(m.folder))}</b> &mdash; tap <b>Check it</b> to scan the new folder.</div>`:'';
  const chips=`<span class="chip ok">${fine} play everywhere</span> `+(hasw?`<span class=chip>${hasw} already have a web copy</span> `:'')+(doable.length?`<span class="chip warn">${doable.length} need work</span> `:'')+(broken.length?`<span class="chip bad">${broken.length} unreadable</span>`:'');
  const row=i=>{const on=!!m.sel[i.path];const badges=(i.kind==='hls'?`<span class="chip ac">HLS${i.segments?' &middot; '+i.segments+' segs':''}</span> `:'')+(i.height?`<span class=chip>${i.height}p${i.hdr?' HDR':''}</span> `:'');
   return `<div class=frow><button class="tick ${on?'on':''}" data-act=mvtoggle data-p="${E(i.path)}" aria-label="Select">${on?ic('check','s'):''}</button><div class=grow><div class=fname>${E(i.rel)}</div>
   <div style="margin:3px 0">${badges}<span class=sub style="margin:0;display:inline">${E(i.why)} &middot; ${fmtB(i.size)}${i.duration?' &middot; '+fmtDur(i.duration):''}</span></div>
   ${i.out_name?`<div class=sub style="margin:0">&rarr; <b>${E(i.out_name)}</b></div>`:''}</div><span class="chip ${i.action==='convert'?'warn':'ac'}">${MVL[i.action]}</span></div>`};
  const brow=i=>`<div class=frow><span class=fi style="color:var(--bad)">${ic('alert','s')}</span><div class=grow><div class=fname>${E(i.rel)}</div><div class=sub style="margin:0">${E(i.why)}</div></div><span class="chip bad">${MVL.broken}</span></div>`;
  const sel=doable.filter(i=>m.sel[i.path]),nre=sel.filter(i=>i.action==='convert').length,secs=sel.filter(i=>i.action==='convert').reduce((a,i)=>a+(i.duration||0),0);
  body=`<div class=card><div class=sec>Results for ${E(pretty(sc.folder))}</div>${stale}<div style="margin:8px 0">${chips}</div>`+
   (todo.length?`<div class=sub style="margin:0 0 6px">These won&#39;t play on every device. Tick the ones to make universal MP4 copies of:</div>${doable.map(row).join('')}${broken.map(brow).join('')}`:
    `<div class=empty style="padding:14px 0"><div class=big>${ic('check','l')}</div><b>Nothing to do</b><div class=sub>Every movie here already plays on every device or has a web copy.</div></div>`)+
   (doable.length?`<div class=btns><button class="btn g sm" data-act=mvall>Select all</button><button class="btn g sm" data-act=mvnone>Select none</button></div>
   <button class="btn big" data-act=mvstart ${(sel.length&&!busy)?'':'disabled'}>${ic('film','s')} Make web copies of ${sel.length} selected</button>
   <div class=note>Each copy is saved next to its original (or inside an HLS folder as <b>FolderName.web.mp4</b>); originals and segments are never modified. Compatible video/audio (including H.264/AAC HLS) copies losslessly with zero quality loss. Re-encoding keeps the original resolution at ${mq==='highest'?'CRF 16 (highest quality) + 320k AAC':'CRF 19 (balanced) + 256k AAC'}. ${nre?`<b>${nre} need a full re-encode (${fmtDur(secs)||'0:00 h'} of video): slow, keep phone charging.</b>`:''}</div>`:'')+`</div>`}
 else if(!cv){body=`<div class=empty><div class=big>${ic('film','l')}</div><b>Ready when you are</b><div class=sub>Choose the folder with your movies (including segmented HLS folders) and tap Check it.</div></div>`}
 return subTabs+conv+folder+body}

/* ---------- log ---------- */
function dayLabel(t){
 const d=t.slice(0,10),n=new Date(),p=x=>String(x).padStart(2,'0');
 const today=n.getFullYear()+'-'+p(n.getMonth()+1)+'-'+p(n.getDate());
 const y=new Date(n.getTime()-864e5),yd=y.getFullYear()+'-'+p(y.getMonth()+1)+'-'+p(y.getDate());
 return d===today?'Today':d===yd?'Yesterday':d}
function entryIc(r){return r.lvl==='error'?'alert':(CATIC[r.cat]||'file')}
function logList(){
 const g=S.log;
 if(!g.loaded)return '<div class=empty>Loading...</div>';
 if(g.err)return `<div class=msg bad>${E(g.err)}</div>`;
 if(!g.entries.length)return `<div class=empty><div class=big>${ic('file','l')}</div><b>${g.q||g.cat!=='all'?'Nothing matches':'The log is empty'}</b><div class=sub>${g.q||g.cat!=='all'?'Try another filter or search.':'Sign-ins, changes and restarts will be listed here.'}</div></div>`;
 let last='',out='';
 g.entries.forEach(r=>{const dl=dayLabel(r.t);if(dl!==last){out+=`<div class=day>${E(dl)}</div>`;last=dl}
  const who=(r.ip&&['cli','server','watchdog'].indexOf(r.ip)<0)?' &middot; '+E(r.ip):(r.ip==='cli'?' &middot; Termux':'');
  out+=`<div class=entry><div class="eic ${r.lvl==='error'?'error':r.lvl==='warn'?'warn':''}">${ic(entryIc(r),'s')}</div>
  <div class=grow><div class=m>${E(r.msg)}</div><div class=t>${E(r.t.slice(11,16))}${who}</div></div></div>`});
 if(g.total>g.entries.length)out+=`<div class=btns style="justify-content:center"><button class="btn g sm" data-act=logmore>Show more (${g.total-g.entries.length} older)</button></div>`;
 return out}
function vLog(){
 const g=S.log,sm=g.summary;
 const tiles=sm?`<div class=tiles style="margin-bottom:12px">
  <div class=tile><div class=k>${ic('shield','s')} Wrong logins (24 h)</div><div class=v style="color:${sm.failed24h?'var(--bad)':'var(--ok)'}">${sm.failed24h}</div></div>
  <div class=tile><div class=k>${ic('in','s')} Last sign-in</div><div class=v style="font-size:15px;padding-top:4px">${sm.lastSignin?E(dayLabel(sm.lastSignin.t)+' '+sm.lastSignin.t.slice(11,16)):'none yet'}</div><div class=sub style="margin:0">${sm.lastSignin?E(sm.lastSignin.ip||''):''}</div></div></div>`:'';
 return tiles+`<div class=filters>${CATS.map(c=>`<button class="fchip ${g.cat===c[0]?'on':''}" data-act=logcat data-c="${c[0]}">${ic(c[2],'s')}${c[1]}</button>`).join('')}</div>
 <div class=search>${ic('search','s')}<input data-logq placeholder="Search the log" value="${E(g.q)}" autocomplete=off autocapitalize=off spellcheck=false></div>
 <div class=card style="margin-top:12px;padding-top:8px"><div id=loglist>${logList()}</div></div>
 <div class=btns style="margin-top:0"><a class="btn g sm" href="/api/log.txt" download>${ic('down','s')} Download</a>
 <button class="btn danger sm" data-act=logclear>${ic('trash','s')} Clear log</button></div>`}

/* ---------- terminal ---------- */
const clean=t=>String(t).replace(/\x1b\[[0-9;?]*[A-Za-z]/g,'');
const BIC={start:'zap',status:'activity',test:'check',doctor:'shield',who:'users',conf:'sliders',version:'info',restart:'refresh','restart-smb':'refresh','restart-web':'refresh','restart-admin':'refresh','smb-stop':'power','web-stop':'power','admin-stop':'power',stop:'power',users:'users',logs:'file','logs-web':'globe','logs-admin':'shield','logs-install':'down',autostart:'clock','autostart-on':'check','autostart-off':'moon',webupdate:'globe','movies-setup':'film','movies-check':'search','movies-convert':'zap','movies-status':'activity','movies-stop':'power','wake-on':'zap','wake-off':'moon','wake-check':'search',storage:'disk',ip:'wifi',battery:'battery',id:'key',ports:'server',procs:'chip',reboot:'refresh',poweroff:'power'};
async function loadTerm(bg){
 if(bg&&document.hidden)return;
 const t=S.term;
 try{const r=await api('/api/term-info');t.loaded=true;t.enabled=r.enabled;t.unlocked=r.unlocked;t.until=Date.now()+r.seconds_left*1000;t.wake=r.wake;t.buttons=r.buttons;t.err='';
  if(S.info.term)S.info.term.enabled=r.enabled;
  if(r.unlocked)loadJobs()}
 catch(e){if(e.message==='signin')return;t.loaded=true;t.err=e.message}
 if(S.tab==='term'&&!S.edit&&!S.pick&&!S.confirm&&!document.hidden)render()}
async function loadJobs(){
 try{S.term.jobs=(await api('/api/term-jobs')).jobs}catch(e){}
 if(S.tab==='term'&&!S.edit&&!S.pick&&!S.confirm&&!document.hidden)render()}
function termLeft(){return Math.max(0,Math.round((S.term.until-Date.now())/1000))}
function fmtLeft(n){return Math.floor(n/60)+':'+String(n%60).padStart(2,'0')}
function jobStatus(j){return !j.done?'<span class="chip ac">Running...</span>':(j.rc===0?'<span class="chip ok">Done</span>':j.rc===-9?'<span class="chip warn">Stopped / interrupted</span>':`<span class="chip bad">Exit code ${E(j.rc)}</span>`)}
async function termGo(body){
 const t=S.term;
 try{const r=await api('/api/term-run',body);
  const b=t.buttons.find(x=>x.id===body.button);
  t.job={id:r.id,cmd:body.cmd||(b?b.label:''),btn:body.button||'',root:!!body.root||!!(b&&b.root),out:'',pos:0,done:false,rc:null,err:0};render();pollJob()}
 catch(e){
  if(e.confirm){S.confirm={title:'Are you sure?',text:e.confirm,label:'Run anyway',danger:true,fn:'termconfirm',arg:body};render();return}
  if(/locked|switched off/.test(e.message)){t.unlocked=false;render()}
  toast(e.message,true)}}
async function pollJob(){
 const t=S.term,j=t.job;if(!j||j.done)return;
 try{const r=await api('/api/term-job?id='+j.id+'&from='+j.pos);
  j.err=0;j.out+=r.out;j.pos=r.pos;j.done=r.done;j.rc=r.rc;
  const el=$('#termout');
  if(el&&S.tab==='term'){const near=el.scrollHeight-el.scrollTop-el.clientHeight<60;el.textContent=clean(j.out);if(near)el.scrollTop=el.scrollHeight}
  if(j.done){render();loadJobs();loadTerm();if(/^wake/.test(j.btn||'')){setTimeout(loadTerm,2500)}}}
 catch(e){if(e.message==='signin')return;j.err=(j.err||0)+1;
  if(/locked|switched off/.test(e.message)){t.unlocked=false;render();return}}
 if(!j.done)t.poll=setTimeout(pollJob,j.err?1500:700)}
function vTerm(){
 const t=S.term;
 if(!t.loaded)return '<div class=empty>Loading...</div>';
 if(t.err)return `<div class=card><span class="chip bad">Couldn't read the terminal state</span><div class=sub style="margin-top:8px">${E(t.err)}</div></div>`;
 if(!t.enabled)return `<div class=card><div class=empty style="padding:10px"><div class=big>${ic('terminal','l')}</div><b>The terminal is switched off</b><div class=sub>Switch it on under About &rarr; Terminal.</div></div></div>`;
 if(!t.unlocked)return `<div class=card><div class=row><span class="ring" style="background:var(--warnbg);color:var(--warn)">${ic('shield','l')}</span><div class=grow><h2>Terminal is locked</h2>
  <div class=sub style="margin:0">Enter your password to run commands. It locks itself again after 10 idle minutes.</div></div></div>
  <div style="margin-top:14px"><label>Password</label><input data-term=pw type=password value="${E(t.pw)}" autocomplete=current-password></div>
  <button class="btn big" data-act=termunlock ${t.busy?'disabled':''}>${ic('key','s')} ${t.busy?'Unlocking...':'Unlock'}</button></div>`;
 const grp={};t.buttons.forEach(b=>{(grp[b.group]=grp[b.group]||[]).push(b)});
 const wk=t.wake===true?'<span class="chip ok">Wake lock: ON</span>':t.wake===false?'<span class="chip">Wake lock: off</span>':'<span class="chip">Wake lock: unknown</span>';
 const groups=Object.keys(grp).map(g=>`<div class=sec style="margin-top:14px">${E(g)}${g==='Phone'?' &nbsp;'+wk:''}</div><div class=qgrid>`+
  grp[g].map(b=>`<button class="btn g ${/wake-on/.test(b.id)?'hot':''} ${b.root&&b.confirm?'warnb':''}" data-act=termbtn data-b="${E(b.id)}">${ic(BIC[b.id]||'terminal','s')} ${E(b.label)}</button>`).join('')+'</div>').join('');
 const j=t.job;
 const out=j?`<div class=card><div class=row><div class=grow><div class=sec>Output</div><div class=sub style="margin:2px 0;font-family:ui-monospace,Menlo,monospace">$ ${E(j.cmd)}${j.root?' <span class="chip bad">root</span>':''}</div></div>${jobStatus(j)}</div>
  <pre id=termout class=termout>${E(clean(j.out))||(j.done?'(no output)':'')}</pre>
  ${j.err&&!j.done?'<div class=note>Reconnecting... (the admin page restarts when you restart everything - the command keeps running.)</div>':''}
  <div class=btns style="margin-top:10px">${j.done?'':`<button class="btn danger sm" data-act=termstop>${ic('power','s')} Stop</button>`}<button class="btn g sm" data-act=termcopy>Copy output</button><button class="btn g sm" data-act=termclear>Clear</button></div></div>`:'';
 const rec=t.jobs.length?`<div class=card><div class=sec>Recent commands</div>`+t.jobs.map(x=>`<div class=job><div class=grow><code>${E(x.cmd.length>90?x.cmd.slice(0,90)+'...':x.cmd)}</code><div class=sub style="margin:0">${E(new Date(x.started*1000).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'}))}${x.root?' &middot; root':''}</div></div>
  ${jobStatus(x)}<button class=mini data-act=termopen data-id="${x.id}">View</button></div>`).join('')+'</div>':'';
 return `<div class=card><div class=row><div class=grow><span class="chip ok">Unlocked</span> <span class=sub style="margin:0"><span id=tleft>${fmtLeft(termLeft())}</span> left</span></div>
  <button class="btn g sm" data-act=termlock>${ic('shield','s')} Lock now</button></div>
  <div class=sec style="margin-top:14px">Run commands as</div>
  <div class=seg style="display:flex;margin-top:6px"><button class="${t.root?'':'on'}" data-act=termroot data-v=0>Standard user</button><button class="${t.root?'on':''}" data-act=termroot data-v=1>Root</button></div>
  <div class=note>${t.root?'Root can do anything to the phone. Files it creates inside app or Termux folders belong to root and can break permissions - use it for system commands only.':'Runs without elevated root privileges so files stay owned by the regular user.'}</div>
  <div class=sec style="margin-top:14px">Quick buttons</div>${groups}</div>
  <div class=card><div class=sec>Command</div><div class=cmdrow style="margin-top:6px"><input data-term=cmd value="${E(t.cmd)}" placeholder="e.g. ls -la  or  pkg update -y" autocapitalize=off autocomplete=off spellcheck=false>
  <button class=btn data-act=termrun>Run</button></div>
  <div class=note>There is no keyboard input once a command runs, so add -y to commands that ask questions. Programs that take over the screen (nano, top) won&#39;t work. Every command is written to the Log tab.</div></div>`+out+rec}

/* ---------- screen remote ---------- */
function scrLeft(){return Math.max(0,Math.round((S.scr.until-Date.now())/1000))}
function hasWebCodecs(){const sc=window.isSecureContext!==false;return !!(sc&&window.VideoDecoder&&window.EncodedVideoChunk)}
function hasMSE(){return !!(window.MediaSource&&MediaSource.isTypeSupported&&MediaSource.isTypeSupported('video/mp4; codecs="avc1.42E01F"')&&window.ReadableStream)}
const SCR_PRESETS={
 smooth:{size:'720',fps:60,bitrate:8000000,codec:'auto',screenOff:false},
 crisp:{size:'1080',fps:60,bitrate:12000000,codec:'auto',screenOff:false},
 turbo:{size:'480',fps:60,bitrate:4000000,codec:'auto',screenOff:false},
 saver:{size:'720',fps:30,bitrate:2000000,codec:'auto',screenOff:true}
};
function effectiveStreamCodec(){
 const c=S.scr;
 if(c.mode==='mjpeg'||c.codec==='mjpeg'||c.runtimeFallback==='mjpeg')return 'mjpeg';
 if(c.runtimeFallback==='gpu'||c.codec==='gpu')return 'gpu';
 if(c.codec==='auto'||c.codec==='h264'){
  if(hasWebCodecs())return 'h264-wc';
  if(hasMSE())return 'h264-mse';
  return 'gpu';
 }
 return c.codec||'auto';
}
function fmtScrRate(kbps){
 if(!kbps||kbps<1)return '';
 return kbps>=1024?(kbps/1024).toFixed(1)+' MB/s':Math.round(kbps)+' KB/s';
}
function hasWS(){return typeof WebSocket==='function'}
function wsUrl(p){return (location.protocol==='https:'?'wss://':'ws://')+location.host+p}
function concatU8(arr){
 if(arr.length===1)return arr[0];
 let tot=0;for(const x of arr)tot+=x.length;
 const out=new Uint8Array(tot);let o=0;
 for(const x of arr){out.set(x,o);o+=x.length}
 return out;
}
function scrLabel(){
 const c=S.scr;
 if(!c.awake&&!c.screenOff)return 'Asleep (0% drain)';
 if(c.paused)return 'Stopped';
 const b=c.engine==='h264-mse'?'Live · H.264 MSE':c.engine==='h264-hw'?'Live · H.264 HW':c.engine==='gpu'?'Live · GPU':c.engine==='h264'?'Live · H.264':c.engine==='raw'?'Live · Raw':'Live';
 const parts=[b];
 if(c.vidTransport==='ws')parts.push('WS');
 if(c.fpsActual>0)parts.push(c.fpsActual+' fps');
 const rt=fmtScrRate(c.kbps);if(rt)parts.push(rt);
 return parts.join(' · ');
}
function closeCtrlWs(){
 const c=S.scr;
 clearInterval(c.ctrlWsTimer);c.ctrlWsTimer=null;
 clearTimeout(c.ctrlWsRetry);c.ctrlWsRetry=null;
 c.ctrlWsReady=false;
 if(c.ctrlWs){
  try{c.ctrlWs.onopen=c.ctrlWs.onmessage=c.ctrlWs.onerror=c.ctrlWs.onclose=null;c.ctrlWs.close()}catch(e){}
  c.ctrlWs=null;
 }
}
function openCtrlWs(){
 const c=S.scr;
 if(!hasWS()||!c.enabled||!c.unlocked||S.tab!=='screen'||S.login||document.hidden)return;
 if(c.ctrlWs&&(c.ctrlWs.readyState===0||c.ctrlWs.readyState===1))return;
 closeCtrlWs();
 try{
  const ws=new WebSocket(wsUrl('/api/screen/ctrl'));
  c.ctrlWs=ws;
  ws.onopen=()=>{
   if(c.ctrlWs!==ws)return;
   c.ctrlWsReady=true;
    const cc=$('#scrctrlchip');if(cc){cc.className='chip ok';cc.textContent='WS Touch'}
   if(c.liveInput===undefined)c.liveInput=true;
   clearInterval(c.ctrlWsTimer);
   c.ctrlWsTimer=setInterval(()=>{
    if(ws.readyState===1){try{ws.send('{"type":"ping"}')}catch(e){}}
   },15000);
  };
  ws.onmessage=ev=>{
   if(c.ctrlWs!==ws)return;
   let m=null;try{m=JSON.parse(ev.data)}catch(e){}
   if(!m)return;
   if(m.type==='locked'){
    stopScreenStream(true);toggleScreenFull(false);c.unlocked=false;S.term.unlocked=false;render();return;
   }
   if(m.live_drag!==undefined&&m.live_drag!==null)c.liveInput=!!m.live_drag;
   if(m.seconds_left!==undefined){
    c.until=Date.now()+m.seconds_left*1000;S.term.until=c.until;
    const tl=$('#scrtimer');if(tl)tl.textContent=fmtLeft(scrLeft());
   }
   if(m.awake!==undefined&&m.awake!==c.awake&&!c.screenOff&&!S.scr.paused){
    c.awake=m.awake;
    updateScreenOverlays();
    syncStreamSrc(false);
   }
  };
  ws.onerror=()=>{};
  ws.onclose=()=>{
   if(c.ctrlWs!==ws)return;
   c.ctrlWs=null;c.ctrlWsReady=false;
    const cc=$('#scrctrlchip');if(cc){cc.className='chip';cc.textContent='HTTP Touch'}
   clearInterval(c.ctrlWsTimer);c.ctrlWsTimer=null;
   if(S.tab==='screen'&&c.enabled&&c.unlocked&&!c.paused&&!S.login&&!document.hidden){
    clearTimeout(c.ctrlWsRetry);
    c.ctrlWsRetry=setTimeout(openCtrlWs,700);
   }
  };
 }catch(e){c.ctrlWs=null;c.ctrlWsReady=false}
}
function addScrBytes(n){
 const c=S.scr;if(!n||n<=0)return;
 const now=performance.now();
 if(!c.bytesT)c.bytesT=now;
 c.bytesWin+=n;
 const dt=now-c.bytesT;
 if(dt>=900){
  c.kbps=(c.bytesWin*1000)/(dt*1024);
  c.bytesWin=0;c.bytesT=now;
 }
}
function scrConfigPayload(restart){
 const c=S.scr;
 return {source:c.source,size:c.size,fps:c.fps,bitrate:c.bitrate,codec:c.codec,screen_off:!!c.screenOff,show_touches:!!c.showTouches,stay_awake:!!c.stayAwake,restart_stream:!!restart};
}
function scrStreamQuery(){
 const c=S.scr,eff=effectiveStreamCodec();
 const apiCodec=(eff==='h264-wc'||eff==='h264-mse')?'h264':eff;
 return 'source='+encodeURIComponent(c.source)+'&size='+encodeURIComponent(c.size)+'&fps='+encodeURIComponent(c.fps)+
  '&bitrate='+encodeURIComponent(c.bitrate)+'&codec='+encodeURIComponent(apiCodec)+'&screen_off='+(c.screenOff?'1':'0')+'&q='+encodeURIComponent(c.q);
}
function markScrFrame(w,h){
 const c=S.scr;c.hasFrame=true;c.errN=0;c.consecFails=0;c.binFails=0;c.mseFails=0;c.h264Errs=0;
 if(c.binWatchT){clearTimeout(c.binWatchT);c.binWatchT=null}
 const wh=$('#scrwaithost');if(wh&&wh.innerHTML)wh.innerHTML='';
 const bz=$('#scrbox');if(bz){bz.classList.remove('off');if(w>0&&h>0)bz.classList.toggle('land',w>h)}
 if(w>0&&h>0){c.w=w;c.h=h;const sr=$('#scrres');if(sr)sr.textContent=w+'\u00d7'+h;const fr=$('#scrfsres');if(fr)fr.textContent=w+'\u00d7'+h}
 const now=performance.now();if(!c.fpsT)c.fpsT=now;c.fpsN++;
 if(now-c.fpsT>=900){
  c.fpsActual=Math.round((c.fpsN*1000)/(now-c.fpsT));c.fpsN=0;c.fpsT=now;
  const lbl=scrLabel();
  const sc=$('#scrstat');if(sc&&c.softErr<2){sc.className='chip ok';sc.textContent=lbl}
  const fs=$('#scrfsstat');if(fs&&c.softErr<2){fs.className='chip ok';fs.textContent=lbl}
 }
}
function closeH264Decoder(){
 const c=S.scr;
 if(c.h264Dec){try{if(c.h264Dec.state!=='closed')c.h264Dec.close()}catch(e){}c.h264Dec=null}
 c.h264CfgKey='';c.h264GotKey=false;c.h264Errs=0;
}
function teardownMse(){
 const c=S.scr;
 clearInterval(c.mseVidTimer);c.mseVidTimer=null;
 clearInterval(c.msePlayT);c.msePlayT=null;
 const vid=$('#scrvid');
 if(vid){try{vid.onerror=null;vid.onloadedmetadata=null;vid.playbackRate=1.0;vid.pause();vid.removeAttribute('src');vid.load()}catch(e){}}
 if(c.mseObjUrl){try{URL.revokeObjectURL(c.mseObjUrl)}catch(e){}c.mseObjUrl=''}
}
function stopScreenStream(notify,sendStop){
 const c=S.scr;
 clearTimeout(c.poll);c.poll=null;
 clearTimeout(c.retryT);c.retryT=null;
 clearTimeout(c.binWatchT);c.binWatchT=null;
 clearTimeout(c.hideT);c.hideT=null;
 clearInterval(c.mjpegPoll);c.mjpegPoll=null;
 const im=$('#scrimg');
 const wasActive=!!(c.abortCtrl||c.vidWs||(im&&im.getAttribute('src'))||c.mseObjUrl);
 const prevGen=c.gen;
 c.gen++;
 c.streamSig='';
 c.streamMode='';
 c.boundEl=null;
 c.vidTransport='';
 c.pendingPkt=null;
 c.decoding=false;
 c.activeDecodes=0;
 c.decodeSeq=0;
 c.paintedSeq=0;
 c.painting=false;
 closeH264Decoder();
 teardownMse();
 if(c.readyPkt&&c.readyPkt.bmp){try{c.readyPkt.bmp.close()}catch(e){}c.readyPkt=null}
 c.fpsActual=0;c.fpsN=0;c.fpsT=0;c.kbps=0;c.bytesWin=0;c.bytesT=0;
 if(c.vidWs){try{c.vidWs.onopen=c.vidWs.onmessage=c.vidWs.onerror=c.vidWs.onclose=null;c.vidWs.close()}catch(e){}c.vidWs=null}
 if(c.abortCtrl){try{c.abortCtrl.abort()}catch(e){}c.abortCtrl=null}
 if(im&&im.hasAttribute('src'))im.removeAttribute('src');
 if(notify)closeCtrlWs();
 if(notify&&wasActive&&sendStop!==false){
  const body=JSON.stringify({cg:prevGen});
  try{
   if(navigator.sendBeacon)navigator.sendBeacon('/api/screen/stop',new Blob([body],{type:'application/json'}));
   else fetch('/api/screen/stop',{method:'POST',keepalive:true,headers:{'Content-Type':'application/json'},body}).catch(()=>{});
  }catch(e){}
 }
}
function drawToScreenCanvas(source,lw,lh){
 const c=S.scr,cv=$('#scrcanvas');
 if(!cv)return;
 const sw=source.displayWidth||source.codedWidth||source.width||lw||720;
 const sh=source.displayHeight||source.codedHeight||source.height||lh||1560;
 if(cv.width!==sw||cv.height!==sh){cv.width=sw;cv.height=sh;c.ctx=null}
 if(!c.ctx||c.ctxCv!==cv){
  c.ctx=cv.getContext('2d',{alpha:false})||cv.getContext('2d');
  c.ctxCv=cv;
 }
 if(c.ctx)c.ctx.drawImage(source,0,0,sw,sh);
 markScrFrame(lw||sw,lh||sh);
}
function paintBinaryFrame(gen){
 const c=S.scr;
 c.painting=false;
 const pkt=c.readyPkt;
 c.readyPkt=null;
 if(!pkt||!pkt.bmp)return;
 const bmp=pkt.bmp;
 if(c.gen!==gen){try{bmp.close()}catch(e){}return}
 c.engine='gpu';
 drawToScreenCanvas(bmp,pkt.lw||bmp.width,pkt.lh||bmp.height);
 try{bmp.close()}catch(e){}
}
async function drainBinaryDecode(gen){
 const c=S.scr;
 while(c.pendingPkt&&c.activeDecodes<2&&c.gen===gen){
  const pkt=c.pendingPkt;
  c.pendingPkt=null;
  const seq=pkt.seq||(++c.decodeSeq);
  c.activeDecodes++;
  const isPng=pkt.data.length>4&&pkt.data[0]===0x89&&pkt.data[1]===0x50;
  const blob=new Blob([pkt.data],{type:isPng?'image/png':'image/jpeg'});
  const decBmp=()=>createImageBitmap(blob,{premultiplyAlpha:'none',colorSpaceConversion:'none'}).catch(()=>createImageBitmap(blob));
  decBmp().then(bmp=>{
   if(c.gen!==gen||seq<c.paintedSeq){try{bmp.close()}catch(e){}return}
   c.paintedSeq=seq;
   if(c.readyPkt&&c.readyPkt.bmp){try{c.readyPkt.bmp.close()}catch(e){}}
   c.readyPkt={bmp,lw:pkt.lw,lh:pkt.lh};
   if(!c.painting){c.painting=true;requestAnimationFrame(()=>paintBinaryFrame(gen))}
  },e=>{
   c.binErr=(e&&e.message)||'decode failed';
   c.binFails++;
   if(c.gen===gen&&(c.binFails>=3||(!c.hasFrame&&c.binFails>=2))){
    c.runtimeFallback='mjpeg';
    syncStreamSrc(true);
   }
  }).finally(()=>{
   c.activeDecodes=Math.max(0,c.activeDecodes-1);
   if(c.pendingPkt&&c.gen===gen)drainBinaryDecode(gen);
  });
 }
}
function extractAvcCodec(bytes){
 for(let i=0;i+6<bytes.length;i++){
  if(bytes[i]===0&&bytes[i+1]===0&&bytes[i+2]===0&&bytes[i+3]===1&&(bytes[i+4]&0x1f)===7){
   const h=n=>n.toString(16).padStart(2,'0').toUpperCase();
   return 'avc1.'+h(bytes[i+5])+h(bytes[i+6])+h(bytes[i+7]);
  }
  if(bytes[i]===0&&bytes[i+1]===0&&bytes[i+2]===1&&(bytes[i+3]&0x1f)===7){
   const h=n=>n.toString(16).padStart(2,'0').toUpperCase();
   return 'avc1.'+h(bytes[i+4])+h(bytes[i+5])+h(bytes[i+6]);
  }
 }
 return 'avc1.42E01F';
}
function feedH264Packet(data,lw,lh,flags,gen){
 const c=S.scr;
 if(c.gen!==gen)return;
 if(!hasWebCodecs()){
  c.runtimeFallback='gpu';
  syncStreamSrc(true);
  return;
 }
 const isCfg=(flags&1)!==0,isKey=(flags&2)!==0;
 if(isCfg)c.h264SpsPps=data;
 let payload=data;
 if(isCfg&&!isKey){
  // Cache SPS/PPS config unit cleanly; ScreenAgent also prepends SPS/PPS on IDRs.
  const codecStr=extractAvcCodec(data);
  const key=codecStr+':'+lw+'x'+lh;
  if(c.h264CfgKey!==key||!c.h264Dec||c.h264Dec.state==='closed'){
   closeH264Decoder();
   c.h264CfgKey=key;
   try{
    c.h264Dec=new VideoDecoder({
     output:frame=>{
      try{if(c.gen===gen){c.engine='h264-hw';drawToScreenCanvas(frame,lw,lh)}}
      finally{try{frame.close()}catch(e){}}
     },
     error:err=>{
      c.binErr=(err&&err.message)||'H.264 decode error';
      c.h264Errs++;c.h264GotKey=false;
      if(c.gen===gen&&c.h264Errs>=2){c.runtimeFallback='gpu';syncStreamSrc(true)}
     }
    });
    c.h264Dec.configure({codec:codecStr,optimizeForLatency:true});
   }catch(err){
    c.runtimeFallback='gpu';syncStreamSrc(true);
   }
  }
  return;
 }
 if(!c.h264Dec||c.h264Dec.state==='closed'){
  const codecStr=extractAvcCodec(c.h264SpsPps||payload);
  c.h264CfgKey=codecStr+':'+lw+'x'+lh;
  try{
   c.h264Dec=new VideoDecoder({
    output:frame=>{
     try{if(c.gen===gen){c.engine='h264-hw';drawToScreenCanvas(frame,lw,lh)}}
     finally{try{frame.close()}catch(e){}}
    },
    error:err=>{
     c.binErr=(err&&err.message)||'H.264 decode error';
     c.h264Errs++;c.h264GotKey=false;
     if(c.gen===gen&&c.h264Errs>=2){c.runtimeFallback='gpu';syncStreamSrc(true)}
    }
   });
   c.h264Dec.configure({codec:codecStr,optimizeForLatency:true});
  }catch(err){
   c.runtimeFallback='gpu';syncStreamSrc(true);return;
  }
 }
 if(!isKey&&!c.h264GotKey)return;
 if(isKey){
  c.h264GotKey=true;
 }else if(c.h264Dec.decodeQueueSize>3){
  // Drop delta backlog cleanly and wait for next IDR so frames never smear
  c.h264GotKey=false;
  return;
 }
 try{
  const nowTs=Math.round(performance.now()*1000);
  c.h264Ts=Math.max(c.h264Ts+1000,nowTs);
  c.h264Dec.decode(new EncodedVideoChunk({type:isKey?'key':'delta',timestamp:c.h264Ts,data:payload}));
 }catch(err){
  c.h264Errs++;
  if(c.h264Errs>=2){c.runtimeFallback='gpu';syncStreamSrc(true)}
 }
}
function findRsm1(buf,from,len){
 for(let i=from;i+3<len;i++){
  if(buf[i]===0x52&&buf[i+1]===0x53&&buf[i+2]===0x4d&&buf[i+3]===0x31)return i;
 }
 return -1;
}
function findFrameMagic(buf,from,len){
 for(let i=from;i+3<len;i++){
  if(buf[i]===0x52&&buf[i+1]===0x53&&(buf[i+2]===0x4d||buf[i+2]===0x48)&&buf[i+3]===0x31){
   return {idx:i,kind:buf[i+2]===0x48?'H':'M'};
  }
 }
 return null;
}
function extractAvcCFromInit(bytes){
 for(let i=0;i+12<bytes.length;i++){
  if(bytes[i]===0x61&&bytes[i+1]===0x76&&bytes[i+2]===0x63&&bytes[i+3]===0x43){
   const h=n=>n.toString(16).padStart(2,'0').toUpperCase();
   return 'avc1.'+h(bytes[i+5])+h(bytes[i+6])+h(bytes[i+7]);
  }
 }
 return 'avc1.42E01F';
}
function parseFmp4InitEnd(buf,len){
 let off=0,sawFtyp=false,sawMoov=false;
 while(off+8<=len){
  const sz=((buf[off]<<24)|(buf[off+1]<<16)|(buf[off+2]<<8)|buf[off+3])>>>0;
  if(sz<8||sz>2097152)return -1;
  if(off+sz>len)return 0;
  const tp=String.fromCharCode(buf[off+4],buf[off+5],buf[off+6],buf[off+7]);
  if(tp==='ftyp')sawFtyp=true;
  if(tp==='moov'){sawMoov=true;return off+sz}
  off+=sz;
 }
 return sawFtyp||sawMoov?0:0;
}
function findFtypOffset(buf){
 for(let i=4;i+4<=buf.length;i++){
  if(buf[i]===0x66&&buf[i+1]===0x74&&buf[i+2]===0x79&&buf[i+3]===0x70){
   const sz=((buf[i-4]<<24)|(buf[i-3]<<16)|(buf[i-2]<<8)|buf[i-1])>>>0;
   if(sz>=16&&sz<=128)return i-4;
  }
 }
 return -1;
}
function hasMoofKeyframe(u8){
 for(let i=4;i+20<=u8.length;i++){
  if(u8[i]===0x74&&u8[i+1]===0x72&&u8[i+2]===0x75&&u8[i+3]===0x6e){
   const bsz=((u8[i-4]<<24)|(u8[i-3]<<16)|(u8[i-2]<<8)|u8[i-1])>>>0;
   if(bsz>=20&&i+16<=u8.length&&(u8[i+7]&4)!==0){
    const off=((u8[i+7]&1)!==0)?i+16:i+12;
    if(off+4<=u8.length){
     const fl=((u8[off]<<24)|(u8[off+1]<<16)|(u8[off+2]<<8)|u8[off+3])>>>0;
     if((fl&0x02000000)!==0)return true;
    }
   }
  }
 }
 return false;
}
function hasBoxMoof(u8){
 if(!u8||u8.length<8)return false;
 for(let i=4;i+4<=u8.length;i++){
  if(u8[i]===0x6d&&u8[i+1]===0x6f&&u8[i+2]===0x6f&&u8[i+3]===0x66)return true;
 }
 return false;
}
async function startMseStream(gen){
 const c=S.scr,vid=$('#scrvid'),ac=c.abortCtrl;
 if(!vid||!ac||!hasMSE()){c.runtimeFallback='gpu';syncStreamSrc(true);return}
 c.engine='h264-mse';
 clearTimeout(c.binWatchT);
 c.binWatchT=setTimeout(()=>{
  if(c.gen===gen&&!c.hasFrame&&S.tab==='screen'&&c.unlocked&&(c.awake||c.screenOff)&&!c.paused){
   c.binErr='H.264 MSE timed out; switching to Turbo GPU JPEG';
   c.runtimeFallback='gpu';
   updateScreenOverlays();
   syncStreamSrc(true);
  }
 },6500);
 let ms=null,sb=null,queue=[],initDone=false,lastVidFrames=0,rotated=false,initBuf=new Uint8Array(0),mediaBuf=new Uint8Array(0),syncedFirst=false;
 let sawMoof=false,mseBroken=false;
 const failMseNow=()=>{
  if(mseBroken||c.gen!==gen)return;
  mseBroken=true;
  c.mseFails++;
  c.runtimeFallback='gpu';
  syncStreamSrc(true);
 };
 const tuneMseSync=()=>{
  if(!initDone||!vid||!vid.buffered||!vid.buffered.length)return;
  const start=vid.buffered.start(0),end=vid.buffered.end(vid.buffered.length-1);
  const lag=end-vid.currentTime;
  if(!syncedFirst){
   syncedFirst=true;
   if(lag>0.04){try{vid.currentTime=Math.max(start,end-0.015)}catch(e){}}
   return;
  }
  if(lag>0.16){
   try{vid.currentTime=Math.max(start,end-0.015)}catch(e){}
   if(vid.playbackRate!==1.0)vid.playbackRate=1.0;
  }else if(lag>0.09){
   if(vid.playbackRate!==1.22)vid.playbackRate=1.22;
  }else if(lag>0.04){
   if(vid.playbackRate!==1.07)vid.playbackRate=1.07;
  }else if(vid.playbackRate!==1.0){
   vid.playbackRate=1.0;
  }
  if(vid.currentTime-start>2.2&&sb&&!sb.updating){
   try{sb.remove(0,vid.currentTime-0.8)}catch(e){}
  }
 };
 const flushQ=()=>{
  if(mseBroken||!sb||sb.updating||!ms||ms.readyState!=='open')return;
  if(queue.length>0){
   const next=queue.length===1?queue.shift():concatU8(queue.splice(0,queue.length));
   try{sb.appendBuffer(next)}catch(err){
    if(err&&err.name==='QuotaExceededError'){
     queue.unshift(next);
     try{if(vid.buffered.length>0&&vid.currentTime>vid.buffered.start(0)+0.5)sb.remove(0,vid.currentTime-0.3)}catch(e){}
    }else{
     failMseNow();
    }
   }
  }else{
   tuneMseSync();
  }
 };
 const EMPTY_U8=new Uint8Array(0);
 const pushMediaBytes=raw=>{
  if(!raw||!raw.length||mseBroken||rotated)return;
  if(mediaBuf.length===0){mediaBuf=raw}
  else{const nb=new Uint8Array(mediaBuf.length+raw.length);nb.set(mediaBuf,0);nb.set(raw,mediaBuf.length);mediaBuf=nb}
  let off=0;
  while(off+8<=mediaBuf.length){
   const sz1=((mediaBuf[off]<<24)|(mediaBuf[off+1]<<16)|(mediaBuf[off+2]<<8)|mediaBuf[off+3])>>>0;
   if(sz1<8||sz1>8388608){mediaBuf=EMPTY_U8;failMseNow();return}
   const tp1=String.fromCharCode(mediaBuf[off+4],mediaBuf[off+5],mediaBuf[off+6],mediaBuf[off+7]);
   if(tp1==='ftyp'||tp1==='moov'){
    rotated=true;
    mediaBuf=EMPTY_U8;
    clearTimeout(c.retryT);c.retryT=setTimeout(()=>syncStreamSrc(true),30);
    return;
   }
   if(tp1==='moof'){
    if(off+sz1+8>mediaBuf.length)break;
    const mdatOff=off+sz1;
    const sz2=((mediaBuf[mdatOff]<<24)|(mediaBuf[mdatOff+1]<<16)|(mediaBuf[mdatOff+2]<<8)|mediaBuf[mdatOff+3])>>>0;
    const tp2=String.fromCharCode(mediaBuf[mdatOff+4],mediaBuf[mdatOff+5],mediaBuf[mdatOff+6],mediaBuf[mdatOff+7]);
    if(tp2==='mdat'){
     if(sz2<8||sz2>16777216){mediaBuf=EMPTY_U8;failMseNow();return}
     if(mdatOff+sz2>mediaBuf.length)break;
     sawMoof=true;
     const seg=mediaBuf.subarray(off,mdatOff+sz2);
     if(queue.length>10){
      if(hasMoofKeyframe(seg)){queue.length=0}
      else{
       let kIdx=-1;
       for(let i=queue.length-1;i>=0;i--){if(hasMoofKeyframe(queue[i])){kIdx=i;break}}
       if(kIdx>0)queue.splice(0,kIdx);
      }
     }
     queue.push(seg);
     off=mdatOff+sz2;
     continue;
    }
   }
   if(off+sz1>mediaBuf.length)break;
   queue.push(mediaBuf.subarray(off,off+sz1));
   off+=sz1;
  }
  if(off>=mediaBuf.length)mediaBuf=EMPTY_U8;
  else if(off>0)mediaBuf=mediaBuf.slice(off);
 };
 const onMseChunk=value=>{
  if(!value||!value.length||c.gen!==gen||rotated||mseBroken)return;
  addScrBytes(value.length);
  if(hasBoxMoof(value))sawMoof=true;
  if(!initDone){
   const nb=new Uint8Array(initBuf.length+value.length);
   nb.set(initBuf,0);nb.set(value,initBuf.length);initBuf=nb;
   const endIdx=parseFmp4InitEnd(initBuf,initBuf.length);
   if(endIdx<0)throw new Error('Invalid fMP4 header');
   if(endIdx===0)return;
   const initSeg=initBuf.slice(0,endIdx);
   const rest=endIdx<initBuf.length?initBuf.slice(endIdx):null;
   initBuf=new Uint8Array(0);
   const codecStr=extractAvcCFromInit(initSeg);
   const mime='video/mp4; codecs="'+codecStr+'"';
   if(!MediaSource.isTypeSupported(mime))throw new Error('Unsupported MSE codec '+codecStr);
   sb=ms.addSourceBuffer(mime);
   sb.mode='segments';
   sb.addEventListener('updateend',flushQ);
   sb.addEventListener('error',failMseNow);
   initDone=true;
   queue.push(initSeg);
   if(rest&&rest.length){pushMediaBytes(rest)}
   flushQ();
   try{vid.play().catch(()=>{})}catch(e){}
  }else{
   pushMediaBytes(value);
   flushQ();
  }
 };
 const watchFrames=()=>{
  if(c.gen!==gen)return;
  if(vid.requestVideoFrameCallback){
   const step=()=>{
    if(c.gen!==gen)return;
    if(vid.videoWidth>0)markScrFrame(vid.videoWidth,vid.videoHeight);
    vid.requestVideoFrameCallback(step);
   };
   vid.requestVideoFrameCallback(step);
  }else{
   clearInterval(c.mseVidTimer);
   c.mseVidTimer=setInterval(()=>{
    if(c.gen!==gen){clearInterval(c.mseVidTimer);return}
    const q=vid.getVideoPlaybackQuality&&vid.getVideoPlaybackQuality();
    if(q&&q.totalVideoFrames>lastVidFrames){
     const d=q.totalVideoFrames-lastVidFrames;lastVidFrames=q.totalVideoFrames;
     for(let i=0;i<d;i++)markScrFrame(vid.videoWidth,vid.videoHeight);
    }else if(vid.videoWidth>0&&!vid.paused){markScrFrame(vid.videoWidth,vid.videoHeight)}
   },500);
  }
 };
 try{
  ms=new MediaSource();
  const objUrl=URL.createObjectURL(ms);
  c.mseObjUrl=objUrl;
  vid.onloadedmetadata=()=>{try{vid.play().catch(()=>{})}catch(e){}};
  vid.onerror=failMseNow;
  vid.src=objUrl;
  await new Promise((res,rej)=>{
   const to=setTimeout(()=>rej(new Error('MSE open timeout')),3000);
   ms.addEventListener('sourceopen',()=>{clearTimeout(to);res()},{once:true});
  });
  if(c.gen!==gen)return;
  c.errN=0;
  watchFrames();
  clearInterval(c.msePlayT);
  c.msePlayT=setInterval(()=>{
   if(c.gen!==gen){clearInterval(c.msePlayT);c.msePlayT=null;return}
   if(document.hidden||c.paused)return;
   if(vid.paused&&c.unlocked&&initDone){try{vid.play().catch(()=>{})}catch(e){}}
   tuneMseSync();
  },40);
  let usedWs=false;
  if(hasWS()){
   try{
    await new Promise((res,rej)=>{
     let opened=false,gotChunk=false,agentErr=null;
     const ws=new WebSocket(wsUrl('/api/screen/ws?'+scrStreamQuery()+'&mode=mse&cg='+gen));
     ws.binaryType='arraybuffer';
     c.vidWs=ws;
     ws.onopen=()=>{
      if(c.gen!==gen){try{ws.close()}catch(e){}res();return}
      opened=true;c.vidTransport='ws';
     };
     ws.onmessage=ev=>{
      if(c.gen!==gen)return;
      if(typeof ev.data==='string'){
       let m=null;try{m=JSON.parse(ev.data)}catch(e){}
       if(m&&m.type==='err'){
        c.binErr=m.msg||'H.264 MSE unavailable';
        agentErr=m.fallback||'gpu';
        try{ws.close()}catch(e){}
        rej(new Error('MSE_AGENT_ERR:'+agentErr));
       }
       return;
      }
      if(!(ev.data instanceof ArrayBuffer))return;
      gotChunk=true;
      try{onMseChunk(new Uint8Array(ev.data))}catch(err){rej(err)}
      if(rotated||mseBroken)res();
     };
     ws.onerror=()=>{
      if(!gotChunk&&!agentErr)rej(new Error('WS_FALLBACK'));
     };
     ws.onclose=()=>{
      if(c.vidWs===ws){c.vidWs=null;if(c.vidTransport==='ws')c.vidTransport='';}
      if(agentErr||mseBroken)return;
      if(!opened||!gotChunk)rej(new Error('WS_FALLBACK'));
      else if(!sawMoof&&!c.hasFrame&&!rotated)rej(new Error('MSE_AGENT_ERR:gpu'));
      else res();
     };
    });
    usedWs=true;
   }catch(wse){
    const wm=String(wse&&wse.message||'');
    if(wm.indexOf('MSE_AGENT_ERR:')===0){
     const fb=wm.slice(14);
     if(c.gen===gen&&fb!=='none'){c.runtimeFallback=fb||'gpu';syncStreamSrc(true);return}
     throw wse;
    }
    if(wm!=='WS_FALLBACK')throw wse;
    if(c.gen!==gen)return;
   }
  }
  if(!usedWs&&c.gen===gen&&!mseBroken){
   c.vidTransport='http';
   const resp=await fetch('/api/screen/mp4?'+scrStreamQuery()+'&cg='+gen,{signal:ac.signal,cache:'no-store'});
   if(c.gen!==gen)return;
   if(resp.status===401){stopScreenStream(false);S.login=true;render();return}
   if(resp.status===403){stopScreenStream(false);loadScreenInfo();return}
   if(!resp.ok||!resp.body)throw new Error('HTTP '+resp.status);
   const reader=resp.body.getReader();
   while(c.gen===gen&&!rotated&&!mseBroken){
    const {done,value}=await reader.read();
    if(done||c.gen!==gen)break;
    onMseChunk(value);
   }
   if(c.gen===gen&&!rotated&&!mseBroken&&!sawMoof&&!c.hasFrame)throw new Error('MSE_AGENT_ERR:gpu');
  }
 }catch(e){
  if(e&&e.name==='AbortError')return;
  c.mseFails++;
  if(c.gen===gen&&!mseBroken){
   c.runtimeFallback='gpu';
   syncStreamSrc(true);
   return;
  }
 }
 if(c.gen===gen&&!mseBroken){
  clearTimeout(c.binWatchT);c.binWatchT=null;
  clearInterval(c.msePlayT);c.msePlayT=null;
  clearInterval(c.mseVidTimer);c.mseVidTimer=null;
  c.abortCtrl=null;c.vidWs=null;c.vidTransport='';c.streamSig='';c.boundEl=null;
  if(!rotated&&S.tab==='screen'&&c.unlocked&&(c.awake||c.screenOff)&&!c.paused&&!document.hidden){
   if(!c.hasFrame)c.consecFails=Math.min(10,c.consecFails+1);else c.consecFails=0;
   updateScreenOverlays();
   clearTimeout(c.retryT);
   c.retryT=setTimeout(()=>syncStreamSrc(true),Math.min(5000,600*Math.max(1,c.consecFails)));
  }
 }
}
async function startBinaryStream(gen){
 const c=S.scr;
 const ac=c.abortCtrl;if(!ac)return;
 const url='/api/screen/vstream?'+scrStreamQuery()+'&cg='+gen;
 let retryDelay=600,gotAny=false;
 clearTimeout(c.binWatchT);
 c.binWatchT=setTimeout(()=>{
  if(c.gen===gen&&!c.hasFrame&&S.tab==='screen'&&c.unlocked&&(c.awake||c.screenOff)&&!c.paused){
   if(effectiveStreamCodec()==='h264-wc'){
    c.binErr='H.264 WebCodecs timed out; switching to Turbo GPU JPEG';
    c.runtimeFallback='gpu';
   }else{
    c.binErr='Stream slow to start; switching to MJPEG';
    c.runtimeFallback='mjpeg';
   }
   updateScreenOverlays();
   syncStreamSrc(true);
  }
 },7500);
 try{
  let usedWs=false;
  if(hasWS()){
   try{
    await new Promise((res,rej)=>{
     let opened=false,gotWs=false;
     const ws=new WebSocket(wsUrl('/api/screen/ws?'+scrStreamQuery()+'&mode=bin&cg='+gen));
     ws.binaryType='arraybuffer';
     c.vidWs=ws;
     ws.onopen=()=>{
      if(c.gen!==gen){try{ws.close()}catch(e){}res();return}
      opened=true;c.vidTransport='ws';c.errN=0;
     };
     ws.onmessage=ev=>{
      if(c.gen!==gen||!(ev.data instanceof ArrayBuffer))return;
      const u8=new Uint8Array(ev.data);
      addScrBytes(u8.length);
      if(u8.length>=16&&u8[0]===0x52&&u8[1]===0x53&&u8[2]===0x48&&u8[3]===0x31){
       const plen=((u8[4]<<24)|(u8[5]<<16)|(u8[6]<<8)|u8[7])>>>0;
       if(plen>0&&16+plen<=u8.length){
        const lw=(u8[8]<<8)|u8[9],lh=(u8[10]<<8)|u8[11],flags=u8[12];
        gotAny=true;gotWs=true;
        feedH264Packet(u8.subarray(16,16+plen),lw,lh,flags,gen);
       }
      }else if(u8.length>=12&&u8[0]===0x52&&u8[1]===0x53&&u8[2]===0x4d&&u8[3]===0x31){
       const plen=((u8[4]<<24)|(u8[5]<<16)|(u8[6]<<8)|u8[7])>>>0;
       if(plen>0&&12+plen<=u8.length){
        const lw=(u8[8]<<8)|u8[9],lh=(u8[10]<<8)|u8[11];
        gotAny=true;gotWs=true;
        c.pendingPkt={data:u8.subarray(12,12+plen),lw,lh,seq:++c.decodeSeq};
        drainBinaryDecode(gen);
       }
      }
     };
     ws.onerror=()=>{
      if(!gotWs)rej(new Error('WS_FALLBACK'));
     };
     ws.onclose=()=>{
      if(c.vidWs===ws){c.vidWs=null;if(c.vidTransport==='ws')c.vidTransport='';}
      if(!opened||!gotWs)rej(new Error('WS_FALLBACK'));else res();
     };
    });
    usedWs=true;
   }catch(wse){
    if(String(wse&&wse.message)!=='WS_FALLBACK')throw wse;
    if(c.gen!==gen)return;
   }
  }
  if(!usedWs&&c.gen===gen){
   c.vidTransport='http';
   const resp=await fetch(url,{signal:ac.signal,cache:'no-store'});
   if(c.gen!==gen)return;
   if(resp.status===401){stopScreenStream(false);S.login=true;render();return}
   if(resp.status===403){stopScreenStream(false);loadScreenInfo();return}
   if(!resp.ok||!resp.body)throw new Error('HTTP '+resp.status);
   const reader=resp.body.getReader();
   let buf=new Uint8Array(262144),len=0;
   c.errN=0;
   while(c.gen===gen){
    const {done,value}=await reader.read();
    if(done||c.gen!==gen)break;
    if(value&&value.length){
     addScrBytes(value.length);
     if(len+value.length>buf.length){
      const nb=new Uint8Array(Math.max(buf.length*2,len+value.length));
      nb.set(buf.subarray(0,len));
      buf=nb;
     }
     buf.set(value,len);
     len+=value.length;
     let off=0,bestRsm=null;
     while(off+12<=len){
      const m=findFrameMagic(buf,off,len);
      if(!m){off=Math.max(off,len-3);break}
      if(m.idx>off){off=m.idx}
      if(m.kind==='H'){
       if(off+16>len)break;
       const plen=((buf[off+4]<<24)|(buf[off+5]<<16)|(buf[off+6]<<8)|buf[off+7])>>>0;
       if(plen===0||plen>8388608){off+=4;continue}
       if(off+16+plen>len)break;
       const lw=(buf[off+8]<<8)|buf[off+9],lh=(buf[off+10]<<8)|buf[off+11],flags=buf[off+12];
       gotAny=true;
       feedH264Packet(buf.slice(off+16,off+16+plen),lw,lh,flags,gen);
       off+=16+plen;
      }else{
       if(off+12>len)break;
       const plen=((buf[off+4]<<24)|(buf[off+5]<<16)|(buf[off+6]<<8)|buf[off+7])>>>0;
       if(plen===0||plen>8388608){off+=4;continue}
       if(off+12+plen>len)break;
       const lw=(buf[off+8]<<8)|buf[off+9],lh=(buf[off+10]<<8)|buf[off+11];
       bestRsm={data:buf.slice(off+12,off+12+plen),lw,lh};
       off+=12+plen;
      }
     }
     if(bestRsm){
      gotAny=true;
      bestRsm.seq=++c.decodeSeq;
      c.pendingPkt=bestRsm;
      drainBinaryDecode(gen);
     }
     if(off>0){
      if(off<len)buf.copyWithin(0,off,len);
      len-=off;
     }
    }
   }
  }
  retryDelay=gotAny?350:1100;
 }catch(e){
  if(e&&e.name==='AbortError')return;
  c.errN=Math.min(10,c.errN+1);
  if(!c.hasFrame&&c.errN>=3){c.runtimeFallback=effectiveStreamCodec()==='h264-wc'?'gpu':'mjpeg';syncStreamSrc(true);return}
  retryDelay=Math.min(4000,700*c.errN);
 }
 if(c.gen===gen){
  clearTimeout(c.binWatchT);c.binWatchT=null;
  c.abortCtrl=null;c.vidWs=null;c.vidTransport='';c.streamSig='';c.boundEl=null;
  if(S.tab==='screen'&&c.unlocked&&(c.awake||c.screenOff)&&!c.paused&&!document.hidden){
   if(!gotAny&&!c.hasFrame)c.consecFails=Math.min(10,c.consecFails+1);else if(gotAny)c.consecFails=0;
   if(!c.hasFrame&&c.consecFails>=2){
    c.runtimeFallback=effectiveStreamCodec()==='h264-wc'?'gpu':'mjpeg';
    c.consecFails=0;
    syncStreamSrc(true);
    return;
   }
   updateScreenOverlays();
   clearTimeout(c.retryT);
   c.retryT=setTimeout(()=>syncStreamSrc(true),Math.max(retryDelay,Math.min(5000,700*c.consecFails)));
  }
 }
}
function syncStreamSrc(force){
 const c=S.scr,cv=$('#scrcanvas'),im=$('#scrimg'),vid=$('#scrvid');if(!cv&&!im&&!vid)return;
 const want=S.tab==='screen'&&c.enabled&&c.unlocked&&(c.awake||c.screenOff)&&!c.paused&&!document.hidden;
 if(!want){stopScreenStream(false);updateScreenOverlays();if(!c.unlocked||!c.enabled||S.tab!=='screen'||document.hidden)closeCtrlWs();return}
 openCtrlWs();
 const eff=effectiveStreamCodec();
 const useMse=eff==='h264-mse'&&hasMSE()&&vid;
 const canBin=!!(window.ReadableStream&&window.createImageBitmap&&typeof AbortController!=='undefined'&&cv);
 const useBin=!useMse&&eff!=='mjpeg'&&c.runtimeFallback!=='mjpeg'&&canBin;
 const activeEl=useMse?vid:useBin?cv:im;
 const sig=scrStreamQuery()+'|'+(useMse?'mse':useBin?'bin':'mjpeg');
 const mb=document.querySelector('[data-act=scrmode]');if(mb)mb.textContent=useMse?'H.264 MSE':eff==='h264-wc'?'H.264 HW':eff==='mjpeg'?'MJPEG':'GPU JPEG';
 if(useMse){
  if(cv)cv.style.display='none';
  if(im){im.style.display='none';if(im.hasAttribute('src'))im.removeAttribute('src')}
  clearInterval(c.mjpegPoll);c.mjpegPoll=null;
  vid.style.display='block';
  if(!force&&c.abortCtrl&&c.boundEl===activeEl&&c.streamSig===sig&&c.streamMode==='mse')return;
  stopScreenStream(false);
  c.streamSig=sig;c.streamMode='mse';c.boundEl=vid;
  c.abortCtrl=new AbortController();
  updateScreenOverlays();
  startMseStream(c.gen);
 }else if(useBin){
  if(vid)vid.style.display='none';
  if(im){im.style.display='none';if(im.hasAttribute('src'))im.removeAttribute('src')}
  clearInterval(c.mjpegPoll);c.mjpegPoll=null;
  cv.style.display='block';
  if(!force&&c.abortCtrl&&c.boundEl===activeEl&&c.streamSig===sig&&c.streamMode==='bin')return;
  stopScreenStream(false);
  c.streamSig=sig;c.streamMode='bin';c.boundEl=cv;
  c.abortCtrl=new AbortController();
  updateScreenOverlays();
  startBinaryStream(c.gen);
 }else if(im){
  if(vid)vid.style.display='none';
  if(cv)cv.style.display='none';
  im.style.display='block';
  if(!force&&c.streamMode==='mjpeg'&&c.boundEl===activeEl&&c.streamSig===sig)return;
  stopScreenStream(false);
  c.streamSig=sig;c.streamMode='mjpeg';c.boundEl=im;c.vidTransport='http';
  updateScreenOverlays();
  im.setAttribute('src','/api/screen/stream?'+scrStreamQuery()+'&g='+c.gen+'&cg='+c.gen);
  c.mjpegPoll=setInterval(()=>{
   if(im.naturalWidth>0&&im.naturalHeight>0){markScrFrame(im.naturalWidth,im.naturalHeight);clearInterval(c.mjpegPoll);c.mjpegPoll=null}
  },250);
 }
}
async function loadScreenLogs(){
 try{const r=await api('/api/log?cat=terminal&limit=40');S.scr.logs=r.entries||[]}catch(e){}
 if(S.tab==='screen'&&S.scr.subtab==='logs')render();
}
async function loadScreenRecordings(){
 try{const r=await api('/api/screen/recordings');S.scr.recs=r.items||[]}catch(e){}
 const recTab=document.querySelector('[data-act=scrsub][data-v=rec]');
 if(recTab)recTab.textContent='Captures ('+S.scr.recs.length+')';
 if(S.tab==='screen'&&S.scr.subtab==='rec')render();
}
function scrDiagHtml(d){
 if(!d)return '';
 return `<b>Diagnostics</b> &middot; ${d.ok?'<span style="color:var(--ok)">Agent OK</span>':'<span style="color:var(--bad)">Agent Error</span>'} &middot; ABI: ${E((d.agent&&d.agent.abi)||'?')} &middot; SC:${d.agent&&d.agent.sc_api?'yes':'no'} DM:${d.agent&&d.agent.dm_api?'yes':'no'} &middot; Pref bridge: ${E(d.pref_bridge||'auto')} &middot; Host exec: ${E(d.host_exec||'direct')}<br>Encoders: ${E(((d.agent&&d.agent.encoders)||[]).map(x=>x.name+(x.hw?'(HW)':'(SW)')).join(', ')||'none')}${d.last_err?'<br><span style="color:var(--warn)">Last note: '+E(d.last_err)+'</span>':''}`;
}
function scrOverHtml(){
 const c=S.scr;
 if(!c.awake&&!c.screenOff)return `<div class=scrover>${ic('moon','l')}<b>Phone display is asleep</b><div class=sub style="color:#94a3b8;margin:0">Capture is stopped (0% battery drain) unless Screen Off Mirror is enabled.</div><button class="btn sm" data-act=scrwake>${ic('power','s')} Wake display</button></div>`;
 if(c.paused)return `<div class=scrover>${ic('monitor','l')}<b>Stream stopped</b><div class=sub style="color:#94a3b8;margin:0">Press Start Stream whenever you are ready. Zero capture or battery drain while stopped.</div><button class="btn sm" data-act=scrpause>${ic('zap','s')} Start Stream</button></div>`;
 return '';
}
function scrWaitHtml(){
 const c=S.scr,isOff=(!c.awake&&!c.screenOff)||c.paused;
 if(isOff||c.hasFrame)return '';
 if(c.consecFails>=5)return `<div class=scrover>${ic('alert','l')}<b>Reconnecting to stream</b><div class=sub style="color:#94a3b8;margin:0">${E(c.binErr||c.note||'Video has not started yet. Automatic retries will continue.')}</div><div class=btns style="justify-content:center"><button class="btn sm" data-act=scrretry>${ic('refresh','s')} Retry Now</button><button class="btn g sm" data-act=scrmode>Switch Mode</button></div></div>`;
 return '<div id=scrwait class=scrwait>Starting live stream...</div>';
}
function updateScreenOverlays(){
 const c=S.scr,nowOk=c.enabled&&c.unlocked&&(c.awake||c.screenOff)&&!c.paused;
 const lbl=scrLabel();
 const sc=$('#scrstat');if(sc&&c.softErr<2){sc.className='chip '+(nowOk?'ok':'warn');sc.textContent=lbl}
 const fs=$('#scrfsstat');if(fs&&c.softErr<2){fs.className='chip '+(nowOk?'ok':'warn');fs.textContent=lbl}
 document.querySelectorAll('[data-act=scrpause]').forEach(pb=>{
  if(pb.dataset.lbl==='short'){pb.className='mini '+(c.paused?'on':'bad');pb.textContent=c.paused?'Start':'Stop'}
  else if(pb.closest('#scroverhost')){pb.className='btn sm';pb.innerHTML=ic('zap','s')+' Start Stream'}
  else{pb.className='btn '+(c.paused?'':'danger ')+'sm';pb.textContent=c.paused?'Start Stream':'Stop Stream'}
 });
 const oh=$('#scroverhost');if(oh){const nh=scrOverHtml();if(oh.innerHTML!==nh)oh.innerHTML=nh}
 const wh=$('#scrwaithost');if(wh){const nw=scrWaitHtml();if(wh.innerHTML!==nw)wh.innerHTML=nw}
 const nt=$('#scrnote');if(nt){const msg=c.note||c.binErr||'';nt.textContent=msg;nt.style.display=msg?'block':'none'}
 const bz=$('#scrbox');if(bz){const isOff=(!c.awake&&!c.screenOff)||c.paused;bz.classList.toggle('off',isOff&&!c.hasFrame);bz.classList.toggle('wait',!c.hasFrame)}
}
function syncScrUi(){
 const c=S.scr;
 const isPreset=k=>{const p=SCR_PRESETS[k];return c.size===p.size&&c.fps===p.fps&&c.bitrate===p.bitrate&&c.codec===p.codec&&!!c.screenOff===!!p.screenOff};
 document.querySelectorAll('[data-act=scrpreset]').forEach(el=>el.classList.toggle('on',isPreset(el.dataset.v)));
 document.querySelectorAll('[data-act=scrsrc]').forEach(el=>el.classList.toggle('on',c.source===el.dataset.v));
 document.querySelectorAll('[data-act=scrsz]').forEach(el=>el.classList.toggle('on',c.size===el.dataset.v));
 document.querySelectorAll('[data-act=scrfps]').forEach(el=>el.classList.toggle('on',c.fps===Number(el.dataset.v)));
 document.querySelectorAll('[data-act=scrbps]').forEach(el=>el.classList.toggle('on',c.bitrate===Number(el.dataset.v)));
 document.querySelectorAll('[data-act=scrcodec]').forEach(el=>el.classList.toggle('on',c.codec===el.dataset.v));
 document.querySelectorAll('[data-act=scrtog]').forEach(el=>{const on=!!c[el.dataset.k];el.classList.toggle('g',!on);el.textContent=on?'ON':'Off'});
 const sn=$('[data-act=scrsnap]');if(sn){sn.disabled=!!c.snapBusy;sn.textContent=c.snapBusy?'Saving...':'Snapshot'}
 const eff=effectiveStreamCodec();
 const mb=$('[data-act=scrmode]');if(mb)mb.textContent=eff==='h264-mse'?'H.264 MSE':eff==='h264-wc'?'H.264 HW':eff==='mjpeg'?'MJPEG':'GPU JPEG';
 const rh=$('[data-act=scrretryh264]');if(rh)rh.style.display=c.runtimeFallback?'inline-flex':'none';
 const adbChip=$('#scradbchip');if(adbChip){adbChip.className='chip '+(c.adb5555?'ok':'');adbChip.textContent=c.adb5555?'ADB :5555 active':'ADB :5555 off'}
 const adbBtn=$('[data-act=scradb]');if(adbBtn){adbBtn.disabled=!!c.adbBusy;adbBtn.className='mini '+(c.adb5555?'on':'');adbBtn.textContent=c.adbBusy?'Working...':(c.adb5555?'Disable :5555':'Enable :5555')}
 const negChip=$('#scrneg');if(negChip){const parts=[];if(c.negSize)parts.push(c.negSize);if(c.negFps>0)parts.push(c.negFps+'fps');if(c.negBps>0)parts.push((c.negBps/1000000).toFixed(c.negBps%1000000===0?0:1)+'M');const nTxt=parts.length?('Out: '+parts.join(' · ')):'';negChip.textContent=nTxt;negChip.style.display=nTxt?'inline-flex':'none'}
 const ctrlChip=$('#scrctrlchip');if(ctrlChip){const wsOn=!!(c.ctrlWs&&c.ctrlWs.readyState===1);ctrlChip.className='chip '+(wsOn?'ok':'');ctrlChip.textContent=wsOn?'WS Touch':'HTTP Touch'}
 const db=$('[data-act=scrdiag]');if(db){db.disabled=!!c.diagBusy;db.innerHTML=ic('activity','s')+' '+(c.diagBusy?'Probing encoders...':'Run Diagnostics')}
 const dbox=$('#scrdiagbox');if(dbox){dbox.style.display=c.diag?'block':'none';if(c.diag)dbox.innerHTML=scrDiagHtml(c.diag)}
 updateScreenOverlays();
}
async function saveScreenCfg(restart){
 const c=S.scr;
 const seq=++c.cfgSeq;
 c.cfgBusy=true;
 c.q=(c.size==='1080'||c.size==='auto')?'sharp':((c.size==='480'||c.size==='360')?'fast':'balanced');
 if(restart){
  c.runtimeFallback='';c.consecFails=0;c.binErr='';c.note='';c.hasFrame=false;c.negSize='';c.negFps=0;c.negBps=0;
  stopScreenStream(false,false);
  if($('#scrstage'))syncScrUi();
 }
 try{
  const r=await api('/api/screen/config',scrConfigPayload(restart),7000);
  if(seq!==c.cfgSeq)return;
  if(r&&r.config)applyCfgFromServer(r.config);
  if(r&&r.warnings&&r.warnings.length)toast(r.warnings.join(' · '),true);
  if($('#scrstage'))syncScrUi();
  if(restart&&!c.paused)syncStreamSrc(true);
 }catch(e){if(seq===c.cfgSeq)toast(e.message,true)}
 finally{if(seq===c.cfgSeq)c.cfgBusy=false}
}
function applyCfgFromServer(cf){
 if(!cf)return;const c=S.scr;
 if(cf.source)c.source=cf.source;
 if(cf.size)c.size=String(cf.size);
 if(cf.fps)c.fps=Number(cf.fps);
 if(cf.bitrate)c.bitrate=Number(cf.bitrate);
 if(cf.codec)c.codec=cf.codec;
 if(cf.screen_off!==undefined)c.screenOff=!!cf.screen_off;
 if(cf.show_touches!==undefined)c.showTouches=!!cf.show_touches;
 if(cf.stay_awake!==undefined)c.stayAwake=!!cf.stay_awake;
}
async function loadScreenDiag(){
 const c=S.scr;if(c.diagBusy)return;
 c.diagBusy=true;
 if($('#scrstage'))syncScrUi();else render();
 try{c.diag=await api('/api/screen/diag?force=1',null,12000);toast('Diagnostics updated')}
 catch(e){toast(e.message,true)}
 finally{c.diagBusy=false;if(S.tab==='screen'){if($('#scrstage'))syncScrUi();else render()}}
}
async function loadScreenInfo(soft){
 const c=S.scr;
 if(c.busy)return;
 c.busy=true;
 let needRender=true;
 try{
  const r=await api('/api/screen/info'+(soft?'?fast=1':''),null,10000);
  const wasUnlocked=c.unlocked;
  c.loaded=true;c.enabled=r.enabled;c.unlocked=r.unlocked;c.until=Date.now()+r.seconds_left*1000;
  if(!wasUnlocked&&r.unlocked){c.paused=true;c.hasFrame=false}
  c.awake=r.awake;c.w=r.w||720;c.h=r.h||1560;c.gpu=!!r.gpu;c.ffmpeg=r.ffmpeg;c.engine=r.engine||'gpu';c.bridge=r.bridge||'';c.prefBridge=r.pref_bridge||'';c.enc=r.enc||'';c.note=r.note||'';c.err='';c.softErr=0;
  if(r.live_drag!==undefined&&r.live_drag!==null)c.liveInput=!!r.live_drag;
  c.txFps=r.tx_fps||0;c.txKbps=r.tx_kbps||0;c.txDrops=r.tx_drops||0;c.adb5555=!!r.adb5555;
  c.negSize=r.neg_size||'';c.negFps=r.neg_fps||0;c.negBps=r.neg_bps||0;c.screenOffStatus=r.screen_off_status||'';c.virtualDisplayId=r.virtual_display_id||0;
  if(r.device)c.device=r.device;
  if(r.config&&!c.cfgBusy)applyCfgFromServer(r.config);
  if(S.info.term)S.info.term.enabled=r.enabled;
  S.term.enabled=r.enabled;S.term.unlocked=r.unlocked;S.term.until=c.until;
  const nowOk=c.enabled&&c.unlocked&&(c.awake||c.screenOff)&&!c.paused;
  if($('#scrstage')&&S.tab==='screen'&&!S.edit&&!S.pick&&c.enabled&&c.unlocked){
   const tl=$('#scrtimer');if(tl)tl.textContent=fmtLeft(scrLeft());
   const sr=$('#scrres');if(sr)sr.textContent=c.w+'\u00d7'+c.h;
   const fr=$('#scrfsres');if(fr)fr.textContent=c.w+'\u00d7'+c.h;
   const eg=$('#screng');if(eg){const diag=[c.bridge,c.enc].filter(Boolean).join(' · ');eg.textContent=diag;eg.style.display=diag?'inline-flex':'none'}
   const tx=$('#scrtx');if(tx){const txTxt=c.txKbps>0?('Server TX: '+c.txFps+' fps · '+fmtScrRate(c.txKbps)+(c.txDrops?' · '+c.txDrops+' drops':'')):'';tx.textContent=txTxt;tx.style.display=txTxt?'inline-flex':'none'}
   syncScrUi();
   if(nowOk){
    const im=$('#scrimg'),cv=$('#scrcanvas'),vid=$('#scrvid'),bz=$('#scrbox');
    if(bz){const aw=(vid&&vid.videoWidth>0&&vid.style.display!=='none')?vid.videoWidth:(cv&&cv.width>0&&cv.style.display!=='none')?cv.width:(im&&im.naturalWidth>0?im.naturalWidth:c.w),ah=(vid&&vid.videoHeight>0&&vid.style.display!=='none')?vid.videoHeight:(cv&&cv.height>0&&cv.style.display!=='none')?cv.height:(im&&im.naturalHeight>0?im.naturalHeight:c.h);bz.classList.toggle('land',aw>ah)}
   }
   syncStreamSrc(false);
   needRender=false;
  }
 }catch(e){
  if(e.message==='signin'){c.busy=false;return}
  if(c.loaded&&c.unlocked&&$('#scrstage')){
   c.softErr++;
   const sc=$('#scrstat');if(sc&&c.softErr>=2){sc.className='chip warn';sc.textContent='Reconnecting...'}
   needRender=false;
  }else{
   c.loaded=true;c.err=e.name==='AbortError'?'Timed out reaching the phone':e.message;
  }
 }finally{
  c.busy=false;
 }
 if(needRender&&S.tab==='screen'&&!S.edit&&!S.pick)render();
}
function toggleScreenFull(forceState){
 const c=S.scr;
 const next=forceState===undefined?!c.full:!!forceState;
 c.full=next;
 const st=$('#scrstage');
 if(st)st.classList.toggle('full',next);
 if(next){
  if(st&&!document.fullscreenElement&&!(document.webkitFullscreenElement)){
   try{
    if(st.requestFullscreen)st.requestFullscreen().catch(()=>{});
    else if(st.webkitRequestFullscreen)st.webkitRequestFullscreen();
   }catch(e){}
  }
 }else{
  if(document.fullscreenElement||document.webkitFullscreenElement){
   try{
    if(document.exitFullscreen)document.exitFullscreen().catch(()=>{});
    else if(document.webkitExitFullscreen)document.webkitExitFullscreen();
   }catch(e){}
  }
 }
}
function showTapDot(nx,ny,cx,cy){
 const bz=$('#scrbox');if(!bz)return;
 const d=document.createElement('div');d.className='tapdot';
 if(typeof cx==='number'&&typeof cy==='number'){
  const br=bz.getBoundingClientRect();
  d.style.left=Math.max(0,Math.min(br.width,cx-br.left))+'px';
  d.style.top=Math.max(0,Math.min(br.height,cy-br.top))+'px';
 }else{
  d.style.left=(nx*100)+'%';d.style.top=(ny*100)+'%';
 }
 bz.appendChild(d);setTimeout(()=>d.remove(),450);
}
async function sendScreenInput(body,quiet){
 const c=S.scr;
 if(c.ctrlWs&&c.ctrlWs.readyState===1){
  try{
   c.ctrlWs.send(JSON.stringify(body));
   return {ok:true,ws:true,live_drag:c.liveInput!==false};
  }catch(e){}
 }
 try{
  const r=await api('/api/screen/input',body,quiet?4000:7000);
  if(r&&r.live_drag!==undefined)S.scr.liveInput=!!r.live_drag;
  S.scr.until=Date.now()+r.seconds_left*1000;S.term.until=S.scr.until;
  const tl=$('#scrtimer');if(tl)tl.textContent=fmtLeft(scrLeft());
  if(!quiet&&r.awake!==undefined&&r.awake!==S.scr.awake&&!S.scr.screenOff){S.scr.awake=r.awake;updateScreenOverlays();syncStreamSrc(false)}
  return r;
 }catch(x){
  if(/locked|switched off/.test(x.message)){stopScreenStream(true);toggleScreenFull(false);S.scr.unlocked=false;S.term.unlocked=false;render()}
  else if(!quiet&&x.name!=='AbortError')toast(x.message,true);
  return null;
 }
}
function vScreen(){
 const c=S.scr;
 if(!c.loaded)return '<div class=empty>Loading...</div>';
 if(c.err)return `<div class=card><span class="chip bad">Couldn't read screen status</span><div class=sub style="margin-top:8px">${E(c.err)}</div><div class=btns><button class="btn sm" data-act=scrretry>${ic('refresh','s')} Retry</button></div></div>`;
 if(!c.enabled)return `<div class=card><div class=empty style="padding:12px"><div class=big>${ic('monitor','l')}</div><b>Remote Screen is switched off</b><div class=sub>It shares the Terminal security lock so nobody can see or tap your phone without unlocking.</div><div class=btns style="justify-content:center"><button class="btn sm" data-act=tab data-t=about>Open About tab</button></div></div></div>`;
 if(!c.unlocked)return `<div class=card><div class=row><span class="ring" style="background:var(--warnbg);color:var(--warn)">${ic('shield','l')}</span><div class=grow><h2>Remote Screen is locked</h2>
  <div class=sub style="margin:0">Enter your admin password to view and control the phone. Locks automatically after 10 idle minutes.</div></div></div>
  <div style="margin-top:14px"><label>Password</label><input data-scr=pw type=password value="${E(c.pw)}" autocomplete=current-password></div>
  <button class="btn big" data-act=scrunlock ${c.unlockBusy?'disabled':''}>${ic('key','s')} ${c.unlockBusy?'Unlocking...':'Unlock'}</button></div>`;
 const dev=c.device||{};
 const targetTxt=dev.model?`${E(dev.model)}${dev.release?' &bull; Android '+E(dev.release):''}${dev.sdk?' (API '+dev.sdk+')':''}`:'Target device';
 const camAllowed=!dev.sdk||dev.sdk>=31;
 const eff=effectiveStreamCodec();
 const liveLbl=scrLabel();
 const fsSizes=[['1080','1080p'],['720','720p'],['480','480p'],['360','360p'],['auto','Auto']].map(s=>`<button class="mini ${c.size===s[0]?'on':''}" data-act=scrsz data-v="${s[0]}">${s[1]}</button>`).join('');
 const isLand=c.w>c.h,isOff=(!c.awake&&!c.screenOff)||c.paused;
 const over=scrOverHtml();
 const waitOver=scrWaitHtml();
 const negTxt=(()=>{const p=[];if(c.negSize)p.push(c.negSize);if(c.negFps>0)p.push(c.negFps+'fps');if(c.negBps>0)p.push((c.negBps/1000000).toFixed(c.negBps%1000000===0?0:1)+'M');return p.length?('Out: '+p.join(' · ')):''})();
 const wsCtrlOn=!!(c.ctrlWs&&c.ctrlWs.readyState===1);
 const headerCard=`<div class=card style="padding:12px 14px"><div class=row style="flex-wrap:wrap;gap:8px">
  <span id=scrstat class="chip ${c.paused||(!c.awake&&!c.screenOff)?'warn':'ok'}">${liveLbl}</span>
  <span class=sub style="margin:0"><span id=scrres>${c.w}&times;${c.h}</span> &middot; <span id=scrtimer>${fmtLeft(scrLeft())}</span> left</span>
  <div class=grow></div>
  <button class="btn sm" data-act=scrfull>${ic('max','s')} Fullscreen</button>
  <button class="btn g sm" data-act=scrsnap ${c.snapBusy?'disabled':''}>${c.snapBusy?'Saving...':'Snapshot'}</button>
  <button class="btn g sm" data-act=scrmode title="Cycle transport mode">${eff==='h264-mse'?'H.264 MSE':eff==='h264-wc'?'H.264 HW':eff==='mjpeg'?'MJPEG':'GPU JPEG'}</button>
  <button class="btn sm" data-act=scrretryh264 style="${c.runtimeFallback?'':'display:none'}">${ic('refresh','s')} Retry H.264</button>
  <button class="btn ${c.paused?'':'danger '}sm" data-act=scrpause>${c.paused?'Start Stream':'Stop Stream'}</button>
  <button class="btn g sm" data-act=scrlock>${ic('shield','s')} Lock</button></div>
  <div class=row style="margin-top:6px;flex-wrap:wrap;gap:6px"><div class=sub style="margin:0">Target: <b>${targetTxt}</b></div>
   <span id=scrctrlchip class="chip ${wsCtrlOn?'ok':''}">${wsCtrlOn?'WS Touch':'HTTP Touch'}</span>
   <span id=scrneg class=chip style="${negTxt?'':'display:none'}">${E(negTxt)}</span>
   <span id=screng class=chip style="${(c.bridge||c.enc)?'':'display:none'}">${E([c.bridge,c.enc].filter(Boolean).join(' · '))}</span>
   <span id=scrtx class=chip style="${c.txKbps>0?'':'display:none'}">${c.txKbps>0?'Server TX: '+c.txFps+' fps · '+fmtScrRate(c.txKbps)+(c.txDrops?' · '+c.txDrops+' drops':''):''}</span>
   <span id=scradbchip class="chip ${c.adb5555?'ok':''}">${c.adb5555?'ADB :5555 active':'ADB :5555 off'}</span>
   <button class="mini ${c.adb5555?'on':''}" data-act=scradb ${c.adbBusy?'disabled':''}>${c.adbBusy?'Working...':(c.adb5555?'Disable :5555':'Enable :5555')}</button></div>
  <div id=scrnote class=note style="margin-top:4px;color:var(--warn);${(c.note||c.binErr)?'':'display:none'}">${E(c.note||c.binErr)}</div>
  <div class=scrtabs>
   <button class="${c.subtab==='cfg'?'on':''}" data-act=scrsub data-v=cfg>Configurator</button>
   <button class="${c.subtab==='logs'?'on':''}" data-act=scrsub data-v=logs>Logs</button>
   <button class="${c.subtab==='rec'?'on':''}" data-act=scrsub data-v=rec>Captures (${c.recs.length})</button>
  </div></div>`;
 if(c.subtab==='logs'){
  const rows=c.logs.length?c.logs.map(r=>`<div class=entry><div class=grow><div class=m>${E(r.msg)}</div><div class=t>${E(r.t)}</div></div></div>`).join(''):'<div class=empty>No screen mirror or terminal events logged yet.</div>';
  return headerCard+`<div class=card><div class=row style="margin-bottom:8px"><div class=sec style="margin:0">Mirror &amp; Stream Logs</div><div class=grow></div><button class=mini data-act=scrlogref>${ic('refresh','s')} Refresh</button></div>${rows}</div>`;
 }
 if(c.subtab==='rec'){
  const rows=c.recs.length?c.recs.map(r=>`<div class=scrrec><span class="chip ${r.kind==='video'?'ac':'ok'}">${r.kind==='video'?'MP4':'PNG'}</span>
   <div class=grow><div class=fname>${E(r.name)}</div><div class=sub style="margin:0">${fmtB(r.size)}</div></div>
   <a class=mini href="/api/screen/download?file=${encodeURIComponent(r.name)}" download="${E(r.name)}">${ic('down','s')} Save</a>
   <button class="mini bad" data-act=scrdel data-n="${E(r.name)}">${ic('trash','s')}</button></div>`).join(''):`<div class=empty><div class=big>${ic('film','l')}</div><b>No captures yet</b><div class=sub>Tap Snapshot above to capture a full-resolution frame to Pictures/RootSMB.</div></div>`;
  return headerCard+`<div class=card><div class=row style="margin-bottom:8px"><div class=sec style="margin:0">Snapshots &amp; Recordings</div><div class=grow></div><button class=mini data-act=scrsnap>Take Snapshot</button><button class=mini data-act=scrrecref>${ic('refresh','s')}</button></div>${rows}</div>`;
 }
 const isPreset=k=>{const p=SCR_PRESETS[k];return c.size===p.size&&c.fps===p.fps&&c.bitrate===p.bitrate&&c.codec===p.codec&&!!c.screenOff===!!p.screenOff};
 const presetBtns=[['smooth','Smooth 720p60'],['crisp','Crisp 1080p'],['turbo','Turbo 480p'],['saver','Battery Saver']].map(x=>`<button class="${isPreset(x[0])?'on':''}" data-act=scrpreset data-v="${x[0]}">${x[1]}</button>`).join('');
 const srcBtns=[['screen','Screen'],['camera','Camera'],['virtual','Virtual Screen']].map(x=>{
  const dis=x[0]==='camera'&&!camAllowed;
  return `<button class="${c.source===x[0]?'on':''}" data-act=scrsrc data-v="${x[0]}" ${dis?'disabled':''}>${x[1]}</button>`;
 }).join('');
 const szBtns=[['1080','1080p'],['720','720p'],['480','480p'],['360','360p'],['auto','Auto']].map(x=>`<button class="${c.size===x[0]?'on':''}" data-act=scrsz data-v="${x[0]}">${x[1]}</button>`).join('');
 const fpsBtns=[60,30,15].map(x=>`<button class="${c.fps===x?'on':''}" data-act=scrfps data-v="${x}">${x} FPS</button>`).join('');
 const bpsBtns=[[12000000,'12 Mbps'],[8000000,'8 Mbps'],[4000000,'4 Mbps'],[2000000,'2 Mbps']].map(x=>`<button class="${c.bitrate===x[0]?'on':''}" data-act=scrbps data-v="${x[0]}">${x[1]}</button>`).join('');
 const cdcBtns=[['auto','Auto'],['h264','H.264 HW'],['gpu','GPU JPEG'],['mjpeg','MJPEG']].map(x=>`<button class="${c.codec===x[0]?'on':''}" data-act=scrcodec data-v="${x[0]}">${x[1]}</button>`).join('');
 return headerCard+`<div class=scrwrap>
  <div id=scrstage class="scrstage ${c.full?'full':''}">
   <div id=scrbar class=scrbar>
    <span id=scrfsstat class="chip ${c.paused||(!c.awake&&!c.screenOff)?'warn':'ok'}">${liveLbl}</span>
    <span id=scrfsres class=chip style="background:rgba(255,255,255,.1);color:#cbd5e1">${c.w}&times;${c.h}</span>
    <div class=scrbar-acts>
     <button class=mini data-act=scrkey data-k=back title="Back">${ic('back','s')} Back</button>
     <button class=mini data-act=scrkey data-k=home title="Home">${ic('home','s')} Home</button>
     <button class=mini data-act=scrkey data-k=recents title="Apps">${ic('layers','s')} Apps</button>
     <button class=mini data-act=scrkey data-k=notif title="Notifications">Notifs</button>
     <button class=mini data-act=scrkey data-k=voldown title="Volume Down">${ic('voldown','s')}</button>
     <button class=mini data-act=scrkey data-k=volup title="Volume Up">${ic('volup','s')}</button>
     <button class="mini bad" data-act=scrkey data-k=power title="Power">${ic('power','s')}</button>
    </div>
    <div class=scrbar-q>${fsSizes}</div>
    <div class=scrbar-txt>
     <input data-scr=text value="${E(c.text)}" placeholder="Type text..." autocapitalize=off autocomplete=off spellcheck=false>
     <button class="mini on" data-act=scrsend>Send</button>
    </div>
    <button class="mini ${c.paused?'on':'bad'}" data-act=scrpause data-lbl=short>${c.paused?'Start':'Stop'}</button>
    <button class="btn sm" data-act=scrfull>${ic('min','s')} Exit</button>
   </div>
   <div id=scrbox class="scrbezel ${c.fit?'fit':''} ${isLand?'land':''} ${isOff&&!c.hasFrame?'off':''} ${!c.hasFrame?'wait':''}" tabindex=0>
    <video id=scrvid muted autoplay playsinline style="display:none"></video>
    <canvas id=scrcanvas width="${Math.max(180,Math.round(c.w/2))}" height="${Math.max(240,Math.round(c.h/2))}"></canvas>
    <img id=scrimg alt="Phone screen" draggable=false style="display:none">
    <div id=scrwaithost>${waitOver}</div><div id=scroverhost>${over}</div>
   </div>
   <div class="note scrhint" style="text-align:center">Tap/Drag/Wheel to control &middot; Type directly &middot; Ctrl+V paste &middot; Right-click / Esc = Back</div>
  </div>
  <div class=scrside>
   <div class=card>
    <div class=row style="margin-bottom:4px"><div class=sec style="margin:0">scrcpy Wireless Configurator</div><div class=grow></div><button class=mini data-act=scrreset>Reset</button></div>
    <div class=scrcfg-lbl>Quick Profiles</div>
    <div class=scropts>${presetBtns}</div>
    <div class=scrcfg-lbl>Video Source</div>
    <div class=scropts>${srcBtns}</div>
    ${camAllowed?'':`<div class=scrnotice>Camera requires Android 12+ (API 31). Device is API ${dev.sdk}.</div>`}
    <div class=scrcfg-lbl>Max Size</div>
    <div class=scropts>${szBtns}</div>
    <div class=scrcfg-lbl>Frame Rate</div>
    <div class=scropts>${fpsBtns}</div>
    <div class=scrcfg-lbl>Bitrate</div>
    <div class=scropts>${bpsBtns}</div>
    <div class=scrcfg-lbl>Codec / Transport</div>
    <div class=scropts>${cdcBtns}</div>
    <div class=note style="margin-top:6px">${hasWebCodecs()?'Using zero-latency WebCodecs hardware H.264 over WebSocket.':hasMSE()?'Using hardware H.264 fMP4 over WebSocket + MSE (30-60 FPS on LAN).':'Streaming Turbo GPU JPEG over WebSocket.'}</div>
    <div class="note scrtip"><span>Desktop scrcpy:</span><code>scrcpy --tcpip=${E(S.info.host||'phone-ip')}:5555</code><button class=mini data-copy="scrcpy --tcpip=${E(S.info.host||'phone-ip')}:5555">Copy</button></div>
    <div class=btns style="margin-top:8px"><button class="btn g sm" data-act=scrdiag ${c.diagBusy?'disabled':''}>${ic('activity','s')} ${c.diagBusy?'Probing encoders...':'Run Diagnostics'}</button></div>
    <div id=scrdiagbox class=note style="margin-top:8px;padding:8px;border:1px solid var(--ln);border-radius:8px;${c.diag?'':'display:none'}">${c.diag?scrDiagHtml(c.diag):''}</div>
    <div style="margin-top:10px">
     <div class=scrsw><span>Screen Off Mirror</span><button class="btn sm ${c.screenOff?'':'g'}" data-act=scrtog data-k=screenOff>${c.screenOff?'ON':'Off'}</button></div>
     <div class=scrsw><span>Show Touches</span><button class="btn sm ${c.showTouches?'':'g'}" data-act=scrtog data-k=showTouches>${c.showTouches?'ON':'Off'}</button></div>
     <div class=scrsw><span>Stay Awake (charging)</span><button class="btn sm ${c.stayAwake?'':'g'}" data-act=scrtog data-k=stayAwake>${c.stayAwake?'ON':'Off'}</button></div>
    </div>
   </div>
   <div class=card><div class=sec>Navigation &amp; hardware keys</div>
    <div class=hwgrid>
     <button class="btn g" data-act=scrkey data-k=back>${ic('back','s')} Back</button>
     <button class="btn g" data-act=scrkey data-k=home>${ic('home','s')} Home</button>
     <button class="btn g" data-act=scrkey data-k=recents>${ic('layers','s')} Apps</button>
     <button class="btn g" data-act=scrkey data-k=voldown>${ic('voldown','s')} Vol -</button>
     <button class="btn g" data-act=scrkey data-k=volup>${ic('volup','s')} Vol +</button>
     <button class="btn g" data-act=scrkey data-k=mute>Mute</button>
     <button class="btn g" data-act=scrkey data-k=notif>Notifs</button>
     <button class="btn g" data-act=scrkey data-k=media_play>Play/II</button>
     <button class="btn danger" data-act=scrkey data-k=power>${ic('power','s')} Power</button>
    </div>
   </div>
   <div class=card><div class=sec>Remote keyboard</div>
    <div class=cmdrow style="margin-top:8px">
     <input data-scr=text value="${E(c.text)}" placeholder="Type text to phone..." autocapitalize=off autocomplete=off spellcheck=false>
     <button class=btn data-act=scrsend>Send</button>
    </div>
    <div class=btns style="margin-top:8px">
     <button class="btn g sm" data-act=scrkey data-k=enter>Enter</button>
     <button class="btn g sm" data-act=scrkey data-k=del>Backspace</button>
     <button class="btn g sm" data-act=scrfit>${c.fit?'Full height':'Fit window'}</button>
     <button class="btn g sm" data-act=scrfull>${ic('max','s')} Fullscreen</button>
    </div>
   </div>
  </div>
 </div>`;
}

/* ---------- customization studio ---------- */
function customCardHtml(inModal){
 const seg=(k,cur,opts)=>`<div class=seg style="display:flex;margin-top:6px">${opts.map(o=>`<button class="${cur===o[0]?'on':''}" data-act=pref data-k="${k}" data-v="${o[0]}">${o[1]}</button>`).join('')}</div>`;
 const sw=[['green','linear-gradient(135deg,#10d98e,#2dd4f7)','Emerald'],['blue','linear-gradient(135deg,#3b82f6,#38bdf8)','Sapphire'],['purple','linear-gradient(135deg,#a855f7,#ec4899)','Amethyst'],['orange','linear-gradient(135deg,#f97316,#fbbf24)','Amber'],['pink','linear-gradient(135deg,#ec4899,#a855f7)','Rose'],['red','linear-gradient(135deg,#ef4444,#f97316)','Crimson']].map(c=>`<button class="${accent()===c[0]?'on':''}" style="background:${c[1]}" data-act=pref data-k=a30s_accent data-v="${c[0]}" title="${c[2]}" aria-label="${c[2]}">${accent()===c[0]?ic('check','s'):''}</button>`).join('');
 const headRow=`<div class=row style="margin-bottom:4px"><span class="ring ok" style="width:40px;height:40px;background:rgba(var(--acrgb),.14);color:var(--ac-tx);border-color:rgba(var(--acrgb),.32)">${ic('palette')}</span><div class=grow><h2 style="margin:0">Customization Studio</h2><div class=sub style="margin:0">Live preview &middot; saved in this browser</div></div>${inModal?`<button class=ibtn data-act=closecustom aria-label="Close">${ic('x')}</button>`:''}</div>`;
 const prev=`<div class=cprev><div class=row style="gap:8px"><span class="dot ok"></span><b style="font-size:14px">RootSMB ${E(S.info.version||'v64')}</b><span class="chip ac">${E(theme())} &middot; ${E(accent())}</span></div><button type=button class="btn sm" style="pointer-events:none">Button</button></div>`;
 return `<div class=card>${headRow}${prev}
 <div class=sec>Theme mode</div>${seg('a30s_theme',theme(),[['auto','Auto'],['light','Light'],['dark','Dark'],['amoled','AMOLED']])}
 <div class=sec style="margin-top:14px">Accent colour</div><div class=sw>${sw}</div>
 <div class=sec style="margin-top:14px">Backdrop</div>${seg('a30s_bg',bgMode(),[['mesh','Aurora + Grid'],['aurora','Aurora'],['flat','Minimal']])}
 <div class=sec style="margin-top:14px">Card style</div>${seg('a30s_card',cardMode(),[['elevated','Elevated'],['flat','Flat border']])}
 <div class=sec style="margin-top:14px">Corner radius</div>${seg('a30s_radius',radMode(),[['sharp','Sharp'],['standard','Rounded'],['soft','Plush']])}
 <div class=sec style="margin-top:14px">Layout density</div>${seg('a30s_density',densMode(),[['comfy','Comfy'],['compact','Compact']])}
 <div class=sec style="margin-top:14px">Text size</div>${seg('a30s_font',fontMode(),[['sm','Small'],['md','Medium'],['lg','Large']])}
 <div class=sec style="margin-top:14px">Animations</div>${seg('a30s_motion',motionMode(),[['on','Smooth'],['off','Reduced']])}
 <div class=sec style="margin-top:14px">Auto-refresh speed</div>${seg('a30s_poll',pollMode(),[['fast','Fast (2x)'],['normal','Normal'],['manual','Manual']])}
 <div class=sec style="margin-top:14px">Default start tab</div>${seg('a30s_start_tab',startTab(),[['users','Users'],['conn','Connected'],['status','Status'],['log','Log']])}
 <div class=btns style="margin-top:16px"><button class="btn g sm" data-act=prefreset>${ic('refresh','s')} Reset defaults</button>${inModal?`<button class="btn sm" style="margin-left:auto" data-act=closecustom>${ic('check','s')} Done</button>`:''}</div></div>`}
function customModal(){if(!S.customOpen)return '';return `<div class="modal wide" data-custom-bg=1>${customCardHtml(true)}</div>`}

/* ---------- about / account ---------- */
function vAbout(){
 const i=S.info,h=i.host,p=i.smb_port||445,ps=p===445?'':':'+p,a=S.acct;
 const T=a.show?'text':'password';
 return `<div class=card><div class=row><span class="ring ok" style="background:rgba(var(--acrgb),.13);color:var(--ac)">${ic('key','l')}</span><div class=grow><h2>Main login</h2>
 <div class=sub style="margin:0">One username and password for SMB, the web page and this page.</div></div></div>
 ${i.default_creds?`<div class="msg bad" style="margin-top:12px">You are still using the default login (admin / admin123). Change it below before sharing on a network.</div>`:''}
 <div style="margin-top:14px"><label>Username</label><input data-acct=u value="${E(a.u)}" autocapitalize=off autocomplete=username spellcheck=false>
 <label>Current password <span class=hint>(needed to save)</span></label><input data-acct=cur type="${T}" value="${E(a.cur)}" autocomplete=current-password>
 <label>New password <span class=hint>(leave empty to keep it)</span></label><input data-acct=nw type="${T}" value="${E(a.nw)}" autocomplete=new-password autocapitalize=off>
 <label>New password again</label><input data-acct=rep type="${T}" value="${E(a.rep)}" autocomplete=new-password autocapitalize=off></div>
 <div class=note style="margin:0 0 10px">Username: letters, numbers and _ . - &middot; Password: 6-64 characters, letters, numbers and _ . @ # + = : , - &middot; Everyone is signed out afterwards.</div>
 <div class=btns style="margin-top:4px"><button class=btn data-act=acctsave ${S.acctBusy?'disabled':''}>${ic('check','s')} ${S.acctBusy?'Saving...':'Save changes'}</button><button class="btn g" data-act=pweye>${a.show?'Hide':'Show'}</button></div></div>
 <div class=card><div class=row><span class="ring" style="background:var(--chip);color:var(--mut)">${ic('terminal','l')}</span><div class=grow><h2>Terminal &amp; Remote Screen (advanced)</h2>
 <div class=sub style="margin:0">Run shell commands or mirror &amp; control the phone screen. Off by default.</div></div></div>
 ${S.info.term&&S.info.term.enabled?`<div class=note>Terminal &amp; Remote Screen are ON. They ask for your password each time and lock after 10 idle minutes. Anyone who knows the admin password can control the phone - keep it private.</div>
 <div class=btns><button class="btn danger sm" data-act=termoff ${S.term.busy?'disabled':''}>${S.term.busy?'Working...':'Switch off'}</button></div>`:
 `<div class=note>Switching it on lets you unlock both shell commands and the scrcpy-style Remote Screen viewer using your admin password. Streaming stops completely when paused, closed, or when the phone sleeps.</div>
 <div style="margin-top:10px"><label>Your password</label><input data-term=epw type=password value="${E(S.term.epw)}" autocomplete=current-password></div>
 <div class=btns style="margin-top:4px"><button class=btn data-act=termon ${S.term.busy?'disabled':''}>${S.term.busy?'Working...':'Switch on'}</button></div>`}</div>
 ${customCardHtml(false)}
 <div class=card><div class=sec>Main login details (full access)</div>${kv('Host',h)}${kv('Port',String(p))}${kv('Username',i.main)}
 <div class=sub>Shares: ${E((i.shares||[]).join(', '))}</div></div>
 <div class=card><div class=sec>Connecting</div><ul>
 <li>Windows: Explorer address bar, type &nbsp;\\\\${E(h)}\\${E((i.shares||['storage'])[0])}&nbsp; ${p===445?'':'(needs port 445 - use an app instead)'}</li>
 <li>Mac / Linux: smb://${E(h+ps)}/${E((i.shares||['storage'])[0])}</li>
 <li>Android / iPhone: an app such as CX Explorer, Solid Explorer or Files, with the host, port and username above.</li>
 <li>Web page: http://${E(h)}:${E(i.web_port)} (also works for extra users)</li></ul></div>
 <div class=card><div class=sec>How extra users work</div><ul>
 <li>Each extra user only sees the folders you give them, on SMB and on the web page, with the same password.</li>
 <li>SMB read/write is per folder. The web page has one read/write setting per user.</li>
 <li>They can't open the main shares (${E((i.shares||[]).join(', ')||'storage')}) or each other's folders.</li>
 <li>Disable keeps a user but blocks the login. Delete removes it.</li>
 <li>Changes apply right away and survive restarts and reboots.</li></ul></div>
 <div class=card><div class=sec>Signed in</div><div class=sub>This device stays signed in until you sign out (or 12 hours / 30 days pass).</div>
 <div class=btns><button class="btn g sm" data-act=signout>${ic('out','s')} Sign out</button><button class="btn danger sm" data-act=signoutall>Sign out on every device</button></div></div>
 <div class=sub style="text-align:center">smb ${E(i.version||'v64')} &middot; every change is in the Log tab</div>`}

/* ---------- login ---------- */
function vLogin(){
 const lg=S.lg;
 return `<div class="wrap loginbg"><div class=logo>R</div>
 <form class=card data-login-form=1 autocomplete=on><div style="text-align:center;margin-bottom:18px"><span class="chip ac" style="margin-bottom:10px">Command Center</span><h1 style="font-size:24px;margin-top:4px">Sign in</h1><div class=sub>Control deck for your phone's file server &amp; screen</div></div>
 <label>Username</label><input data-lg=u value="${E(lg.u)}" autocapitalize=off autocomplete=username spellcheck=false>
 <label>Password</label><div class=pwrow><input data-lg=p type="${lg.show?'text':'password'}" value="${E(lg.p)}" autocomplete=current-password><button type=button class=pwtog data-act=lgtog aria-label="${lg.show?'Hide password':'Show password'}">${lg.show?'Hide':'Show'}</button></div>
 <label class=chk><input type=checkbox data-lg=r ${lg.r?'checked':''}> Keep me signed in on this device (30 days)</label>
 ${S.loginNote?`<div class="msg ok">${E(S.loginNote)}</div>`:''}${S.loginErr?`<div class="msg bad">${E(S.loginErr)}</div>`:''}
 <button type=submit class="btn big" data-act=dologin ${S.loginBusy?'disabled':''}>${S.loginBusy?'Signing in...':'Sign in'}</button></form></div>`}

function modal(){
 const c=S.confirm;if(!c)return '';
 return `<div class=modal><div class=card><h2>${E(c.title)}</h2><div class=sub>${E(c.text)}</div>
 <div class=btns><button class="btn ${c.danger?'danger':''}" data-act=yes>${E(c.label)}</button><button class="btn g" data-act=noask>Cancel</button></div></div></div>`}

function schedulePoll(){
 clearTimeout(S.timer);
 const pm=pollMode();
 if(pm==='manual'||S.login||S.edit||S.pick||S.customOpen||S.subs.search||(S.tab==='movies'&&S.subs.subtab==='subs')||S.tab==='about'||document.hidden)return;
 const base=S.tab==='conn'?8000:S.tab==='status'?12000:S.tab==='screen'?12000:S.tab==='movies'?(mvBusy()?3000:15000):S.tab==='log'?10000:S.tab==='term'?20000:30000;
 const wait=pm==='fast'?Math.max(2500,Math.round(base*0.5)):base;
 S.timer=setTimeout(()=>{
  if(document.hidden||pollMode()==='manual')return;
  S.tab==='conn'?loadConn(true):S.tab==='status'?loadStatus(true):S.tab==='movies'?loadMovies(true):S.tab==='log'?loadLog(true):S.tab==='screen'?loadScreenInfo(true):S.tab==='term'?loadTerm(true):loadAll(true)
 },wait)}
function render(){
 clearTimeout(S.timer);
 const appEl=$('#app');
 let fSel=null,fS=null,fE=null;
 const ae=document.activeElement;
 if(ae&&appEl&&appEl.contains(ae)&&ae.dataset){
  for(const k of ['bind','lg','acct','term','scr','subcfg','subf']){if(ae.dataset[k]){fSel='[data-'+k+'="'+ae.dataset[k]+'"]';break}}
  if(!fSel&&('logq' in ae.dataset))fSel='[data-logq]';
  if(!fSel&&('userq' in ae.dataset))fSel='[data-userq]';
  if(!fSel&&('subq' in ae.dataset))fSel='[data-subq]';
  if(fSel&&typeof ae.selectionStart==='number'){fS=ae.selectionStart;fE=ae.selectionEnd}
 }
 const sy=window.scrollY||0;
 appEl.className=(S._anim&&motionMode()!=='off')?'anim':'';S._anim=false;
 let b;
 if(S.login){document.body.classList.remove('has-nav');clearInterval(S.scr.tick);S.scr.tick=null;clearInterval(S.term.tick);S.term.tick=null;stopScreenStream(true);toggleScreenFull(false);appEl.innerHTML=vLogin();return}
 document.body.classList.toggle('has-nav',!S.pick&&!S.edit);
 if(S.tab!=='screen'||S.edit||S.pick){stopScreenStream(true);if(S.scr.full)toggleScreenFull(false)}
 if(S.pick)b=vPick();else if(S.edit)b=vEdit();
 else{const v=S.tab==='users'?vUsers():S.tab==='conn'?vConn():S.tab==='status'?vStatus():S.tab==='movies'?vMovies():S.tab==='log'?vLog():S.tab==='screen'?vScreen():S.tab==='term'?vTerm():vAbout();
  b=`<div class=wrap>${head()}${v}</div>`+nav()}
 appEl.innerHTML=b+subSearchModal()+customModal()+modal();
 if(sy>0)try{window.scrollTo(0,sy)}catch(e){}
 if(fSel){const nf=$(fSel);if(nf){try{nf.focus({preventScroll:true})}catch(e){try{nf.focus()}catch(e2){}}if(fS!==null&&nf.setSelectionRange)try{nf.setSelectionRange(fS,fE)}catch(e){}}}
 if(!S.edit&&!S.pick){
  if(S.tab==='log'&&!S.log.loaded)loadLog();
  if(S.tab==='movies'&&S.subs.subtab==='convert'&&!S.mv.data&&!S.mv.err)loadMovies();
  if(S.tab==='movies'&&S.subs.subtab==='subs'&&!S.subs.cfg&&!S.subs.cfgErr)loadSubsConfig();
  if(S.tab==='movies'&&S.subs.subtab==='subs'&&!S.subs.loaded&&!S.subs.loading&&!S.subs.err)loadSubsList();
  if(S.tab==='term'&&!S.term.loaded)loadTerm();
  if(S.tab==='screen'&&!S.scr.loaded)loadScreenInfo();
  if(S.tab==='screen'){bindScreenEvents();syncStreamSrc()}
  if(!document.hidden&&S.tab==='screen'&&S.scr.unlocked&&!S.scr.tick)S.scr.tick=setInterval(()=>{const e=$('#scrtimer');if(e){const n=scrLeft();e.textContent=fmtLeft(n);if(n<=0){clearInterval(S.scr.tick);S.scr.tick=null;stopScreenStream(true);toggleScreenFull(false);S.scr.unlocked=false;S.term.unlocked=false;render()}}},1000);
  if((S.tab!=='screen'||document.hidden)&&S.scr.tick){clearInterval(S.scr.tick);S.scr.tick=null}
  if(!document.hidden&&S.tab==='term'&&S.term.unlocked&&!S.term.tick)S.term.tick=setInterval(()=>{const e=$('#tleft');if(e){const n=termLeft();e.textContent=fmtLeft(n);if(n<=0){clearInterval(S.term.tick);S.term.tick=null;S.term.unlocked=false;S.scr.unlocked=false;render()}}},1000);
  if((S.tab!=='term'||document.hidden)&&S.term.tick){clearInterval(S.term.tick);S.term.tick=null}
  schedulePoll()}}

/* ---------- actions ---------- */
async function openPick(p,mode){
 S._anim=true;try{const r=await api('/api/ls?path='+encodeURIComponent(p));r.mode=mode||'';S.pick=r}catch(e){toast(e.message,true)}render()}
function addFolder(p){
 if(!S.edit.folders.some(f=>f.path===p)){S.edit.folders.push({path:p,rw:false});toast('Added: '+pretty(p))}render()}
function goLogin(note,user){document.body.classList.remove('has-nav');clearInterval(S.scr.tick);S.scr.tick=null;clearInterval(S.term.tick);S.term.tick=null;stopScreenStream(true);toggleScreenFull(false);S.login=true;S._anim=true;S._bootTab=false;S.customOpen=false;S.users=[];S.userQ='';S.conn=null;S.status=null;S.edit=null;S.pick=null;S.open=null;S.subs.search=null;S.subs.cfgForm.subdl_key='';S.subs.cfgForm.os_key='';S.subs.cfgForm.os_pass='';S.log.loaded=false;S._lastAll='';S._lastConn='';S._lastStatus='';S._lastMv='';
 S.lg={u:user||'',p:'',r:false,show:false};S.loginErr='';S.loginNote=note||'';S.acct={u:'',cur:'',nw:'',rep:'',show:false};
 clearTimeout(S.term.poll);S.term.loaded=false;S.term.unlocked=false;S.term.job=null;S.term.jobs=[];S.term.pw='';S.term.epw='';
 S.scr.loaded=false;S.scr.unlocked=false;S.scr.paused=true;S.scr.hasFrame=false;S.scr.pw='';S.scr.text='';render()}
let scrPtr=null,scrWheelT=null,scrWheelDy=0,scrMoveBusy=false;
function bindScreenEvents(){
 const bz=$('#scrbox'),cv=$('#scrcanvas'),im=$('#scrimg'),vid=$('#scrvid');if(!bz||(!cv&&!im&&!vid)||bz.dataset.bound)return;
 bz.dataset.bound='1';
 if(window._scrWinAc){try{window._scrWinAc.abort()}catch(e){}}
 const winAc=typeof AbortController!=='undefined'?new AbortController():null;
 window._scrWinAc=winAc;
 const wOpt=winAc?{passive:true,signal:winAc.signal}:{passive:true};
 const r4=v=>Math.round(v*10000)/10000;
 let cachedRects=null;
 const clearRectCache=()=>{cachedRects=null};
 window.addEventListener('resize',clearRectCache,wOpt);
 window.addEventListener('scroll',clearRectCache,wOpt);
 window.addEventListener('orientationchange',clearRectCache,wOpt);
 document.addEventListener('fullscreenchange',clearRectCache,wOpt);
 const targetEl=()=>{if(vid&&vid.style.display!=='none'&&vid.videoWidth>0)return vid;if(im&&im.style.display!=='none'&&im.naturalWidth>0&&im.width>0)return im;if(cv&&cv.style.display!=='none'&&cv.width>0)return cv;return bz};
 const contentRect=()=>{
  const el=targetEl(),r=el.getBoundingClientRect();
  let mw=0,mh=0;
  if(el===vid&&vid.videoWidth>0){mw=vid.videoWidth;mh=vid.videoHeight}
  else if(el===im&&im.naturalWidth>0){mw=im.naturalWidth;mh=im.naturalHeight}
  else if(el===cv&&cv.width>0){mw=cv.width;mh=cv.height}
  if(!mw||!mh||r.width<=0||r.height<=0)return r;
  const ma=mw/mh,ba=r.width/r.height;
  if(Math.abs(ma-ba)<0.015)return r;
  if(ba>ma){const w=r.height*ma;return{left:r.left+(r.width-w)/2,top:r.top,width:w,height:r.height}}
  const h=r.width/ma;return{left:r.left,top:r.top+(r.height-h)/2,width:r.width,height:h};
 };
 const measureRects=()=>({cr:contentRect(),br:bz.getBoundingClientRect()});
 const getRects=()=>cachedRects||measureRects();
 const norm=(e,useCache)=>{
  const cr=(useCache?getRects():measureRects()).cr;
  return{
   x:r4(Math.max(0,Math.min(1,(e.clientX-cr.left)/Math.max(1,cr.width)))),
   y:r4(Math.max(0,Math.min(1,(e.clientY-cr.top)/Math.max(1,cr.height)))),
   cx:e.clientX,cy:e.clientY
  };
 };
 bz.addEventListener('pointerenter',()=>{S.scr.hover=true});
 bz.addEventListener('pointerleave',()=>{S.scr.hover=false});
 bz.addEventListener('contextmenu',e=>{
  if(!S.scr.unlocked||S.scr.paused||(!S.scr.awake&&!S.scr.screenOff))return;
  e.preventDefault();
  sendScreenInput({type:'key',key:'back'},false);
 });
 let scrMoveRaf=0,scrPendingMove=null,scrHoldDot=null;
 const setHoldDot=(cx,cy,useCache)=>{
  const br=(useCache?getRects():measureRects()).br;
  if(!scrHoldDot){scrHoldDot=document.createElement('div');scrHoldDot.className='tapdot hold';bz.appendChild(scrHoldDot)}
  const dx=Math.max(0,Math.min(br.width,cx-br.left));
  const dy=Math.max(0,Math.min(br.height,cy-br.top));
  scrHoldDot.style.transform=`translate3d(${dx}px,${dy}px,0)`;
 };
 const clearHoldDot=()=>{if(scrHoldDot){scrHoldDot.remove();scrHoldDot=null}};
 const flushPendingMove=()=>{
  if(scrMoveRaf){cancelAnimationFrame(scrMoveRaf);scrMoveRaf=0}
  const mp=scrPendingMove;scrPendingMove=null;
  if(!mp||!scrPtr||!scrPtr.sentDown||S.scr.liveInput===false)return;
  scrPtr.lastMoveT=performance.now();
  scrPtr.lastNx=mp.x;scrPtr.lastNy=mp.y;
  if(S.scr.ctrlWs&&S.scr.ctrlWs.readyState===1){
   sendScreenInput({type:'move',x:mp.x,y:mp.y},true);
  }else if(!scrMoveBusy){
   scrMoveBusy=true;
   sendScreenInput({type:'move',x:mp.x,y:mp.y},true).finally(()=>{scrMoveBusy=false});
  }
 };
 bz.addEventListener('pointerdown',e=>{
  if(e.target&&e.target.closest&&e.target.closest('button'))return;
  if(e.button===2||!S.scr.unlocked||S.scr.paused||(!S.scr.awake&&!S.scr.screenOff))return;
  e.preventDefault();
  try{bz.focus({preventScroll:true})}catch(x){}
  try{bz.setPointerCapture(e.pointerId)}catch(x){}
  cachedRects=measureRects();
  const p=norm(e,true),canLive=S.scr.liveInput!==false;
  scrPendingMove=null;
  setHoldDot(p.cx,p.cy,true);
  scrPtr={x:p.x,y:p.y,lastNx:p.x,lastNy:p.y,cx:p.cx,cy:p.cy,t:Date.now(),id:e.pointerId,moved:false,lastMoveT:0,sentDown:canLive};
  if(canLive)sendScreenInput({type:'down',x:p.x,y:p.y},true).then(r=>{if(scrPtr&&scrPtr.id===e.pointerId&&r&&r.live_drag===false)scrPtr.sentDown=false});
 });
 bz.addEventListener('pointermove',e=>{
  if(!scrPtr||scrPtr.id!==e.pointerId)return;
  const p=norm(e,true),dist=Math.hypot(p.cx-scrPtr.cx,p.cy-scrPtr.cy);
  if(dist>=4)scrPtr.moved=true;
  setHoldDot(p.cx,p.cy,true);
  if(!scrPtr.sentDown||S.scr.liveInput===false)return;
  if(Math.abs(p.x-scrPtr.lastNx)<0.0015&&Math.abs(p.y-scrPtr.lastNy)<0.0015)return;
  scrPendingMove=p;
  const wsOn=!!(S.scr.ctrlWs&&S.scr.ctrlWs.readyState===1);
  const now=performance.now(),minGap=wsOn?5:16;
  if(now-scrPtr.lastMoveT>=minGap&&(!scrMoveBusy||wsOn)){
   flushPendingMove();
  }else if(!scrMoveRaf){
   scrMoveRaf=requestAnimationFrame(flushPendingMove);
  }
 });
 const finishPtr=e=>{
  if(!scrPtr||scrPtr.id!==e.pointerId)return;
  const end=norm(e,true),dt=Date.now()-scrPtr.t,dist=Math.hypot(end.cx-scrPtr.cx,end.cy-scrPtr.cy),st=scrPtr;
  cachedRects=null;
  if(st.sentDown&&S.scr.liveInput!==false&&scrPendingMove){
   const dEnd=Math.hypot(end.x-scrPendingMove.x,end.y-scrPendingMove.y);
   if(dEnd>=0.002)flushPendingMove();
   else{if(scrMoveRaf){cancelAnimationFrame(scrMoveRaf);scrMoveRaf=0}scrPendingMove=null}
  }else{if(scrMoveRaf){cancelAnimationFrame(scrMoveRaf);scrMoveRaf=0}scrPendingMove=null}
  clearHoldDot();
  scrPtr=null;
  if(st.sentDown&&S.scr.liveInput!==false){
   if(!st.moved)showTapDot(end.x,end.y,end.cx,end.cy);
   sendScreenInput({type:'up',x:end.x,y:end.y},false);
  }else if(dist<10){
   showTapDot(end.x,end.y,end.cx,end.cy);
   sendScreenInput({type:'tap',x:end.x,y:end.y},false);
  }else{
   showTapDot(end.x,end.y,end.cx,end.cy);
   sendScreenInput({type:'swipe',x1:st.x,y1:st.y,x2:end.x,y2:end.y,ms:Math.max(70,Math.min(900,dt))},false);
  }
 };
 bz.addEventListener('pointerup',finishPtr);
 bz.addEventListener('pointercancel',e=>{cachedRects=null;clearHoldDot();if(scrMoveRaf){cancelAnimationFrame(scrMoveRaf);scrMoveRaf=0}scrPendingMove=null;if(scrPtr&&scrPtr.id===e.pointerId&&scrPtr.sentDown&&S.scr.liveInput!==false){const end=norm(e,false);sendScreenInput({type:'up',x:end.x,y:end.y},true)}scrPtr=null});
 bz.addEventListener('wheel',e=>{if(!S.scr.unlocked||S.scr.paused||(!S.scr.awake&&!S.scr.screenOff))return;e.preventDefault();scrWheelDy+=e.deltaY;clearTimeout(scrWheelT);
  scrWheelT=setTimeout(()=>{const d=scrWheelDy;scrWheelDy=0;if(Math.abs(d)<4)return;const down=d>0,span=Math.max(0.14,Math.min(0.55,Math.abs(d)/420)),half=span/2,ms=Math.round(Math.max(110,Math.min(220,100+span*220)));sendScreenInput({type:'swipe',x1:.5,y1:r4(down?.5+half:.5-half),x2:.5,y2:r4(down?.5-half:.5+half),ms},false)},45)},{passive:false});
 if(im){
  im.addEventListener('load',()=>{if(S.scr.streamMode==='mjpeg')markScrFrame(im.naturalWidth,im.naturalHeight)});
  im.addEventListener('error',()=>{
   if(S.scr.streamMode!=='mjpeg'||!im.hasAttribute('src'))return;
   im.removeAttribute('src');
   S.scr.streamMode='';S.scr.boundEl=null;
   if(S.tab==='screen'&&S.scr.unlocked&&(S.scr.awake||S.scr.screenOff)&&!S.scr.paused&&!document.hidden){
    S.scr.errN=Math.min(10,S.scr.errN+1);S.scr.consecFails=Math.min(10,S.scr.consecFails+1);updateScreenOverlays();
    clearTimeout(S.scr.retryT);const d=Math.min(5000,900*S.scr.errN);S.scr.retryT=setTimeout(()=>syncStreamSrc(true),d)
   }
  });
 }
}
const acts={
 tab:d=>{if(d.t!=='screen'){stopScreenStream(true);toggleScreenFull(false)}if(d.t!=='movies')S.subs.search=null;S.tab=d.t;S._anim=true;S._lastAll='';S._lastConn='';S._lastStatus='';S._lastMv='';if(d.t==='users')loadAll(true);if(d.t==='conn')loadConn();if(d.t==='status')loadStatus();if(d.t==='movies')loadMovies();if(d.t==='log')loadLog();if(d.t==='term')loadTerm();if(d.t==='screen')loadScreenInfo(S.scr.loaded);render()},
 refresh:async()=>{if(S.refreshing)return;S.refreshing=true;S._lastAll='';S._lastConn='';S._lastStatus='';S._lastMv='';S.log.loaded=false;render();
  try{await loadAll(false);if(S.tab==='conn')await loadConn(false);else if(S.tab==='status')await loadStatus(false);else if(S.tab==='log')await loadLog();else if(S.tab==='movies'){if(S.subs.subtab==='subs'){await loadSubsConfig(true);await loadSubsList(S.subs.folder||S.mv.folder)}else await loadMovies()}else if(S.tab==='screen')await loadScreenInfo(false);else if(S.tab==='term')await loadTerm()}
  finally{S.refreshing=false;render()}},
 custom:()=>{S.customOpen=true;render()},
 closecustom:()=>{S.customOpen=false;render()},
 pref:d=>{if(!d.k)return;setPref(d.k,d.v);applyTheme();render()},
 prefreset:()=>{resetPrefs();applyTheme();render();toast('Appearance reset to defaults')},
 new:()=>{S._anim=true;S.edit={isNew:true,name:'',pw:'',show:false,web:'auto',folders:[],err:''};render()},
 edit:d=>{const u=S.users.find(x=>x.name===d.n);if(!u)return;S._anim=true;S.edit={isNew:false,name:u.name,pw:'',show:false,web:(u.web&&u.web.mode)||'auto',folders:JSON.parse(JSON.stringify(u.folders||[])),err:''};render()},
 cancel:()=>{S._anim=true;S.edit=null;S.pick=null;render()},
 eye:()=>{if(!S.edit)return;S.edit.show=!S.edit.show;render()},
 lgtog:()=>{S.lg.show=!S.lg.show;render()},
 web:d=>{if(!S.edit)return;S.edit.web=d.v;render()},
 gen:()=>{if(!S.edit)return;S.edit.pw=genPw();S.edit.show=true;S.edit.err='';render();toast('Password generated - copy or write it down before saving')},
 pick:()=>openPick(S.info.internal||'/storage/emulated/0').then(()=>{}),
 go:d=>openPick(d.p,S.pick&&S.pick.mode),
 addp:d=>addFolder(d.p),
 donepick:()=>{S._anim=true;S.pick=null;render()},
 rw:d=>{const idx=+d.i;if(!S.edit||!S.edit.folders[idx])return;S.edit.folders[idx].rw=d.v==='1';render()},
 rm:d=>{const idx=+d.i;if(!S.edit||!S.edit.folders[idx])return;S.edit.folders.splice(idx,1);render()},
 save:async()=>{
  const e=S.edit;if(!e||e.saving)return;
  const name=String(e.name||'').trim();
  if(e.isNew&&!name){e.err='Please enter a username.';render();return}
  if(e.isNew&&!/^[A-Za-z0-9_.-]+$/.test(name)){e.err='Username can only use letters, numbers, _ . and -.';render();return}
  if(e.isNew&&String(e.pw||'').length<4){e.err='Password must be at least 4 characters.';render();return}
  if(!e.isNew&&e.pw&&String(e.pw).length<4){e.err='New password must be at least 4 characters (or leave empty to keep it).';render();return}
  e.err='';e.saving=true;render();
  try{const r=await api('/api/save',{name,password:e.pw,folders:e.folders,web:e.web});
   S.edit=null;S._lastAll='';await loadUsers();render();toast(r.warning||'Saved',!!r.warning)}
  catch(x){e.saving=false;e.err=x.message;if(/took too long/i.test(x.message))setTimeout(()=>loadUsers().then(()=>{if(S.tab==='users'&&!S.edit&&!S.pick)render()}).catch(()=>{}),1500);render();toast(x.message,true)}},
 info:d=>{S.open=S.open===d.n?null:d.n;render()},
 connref:()=>{loadConn(false)},
 toggle:async d=>{if(S.userBusy[d.n])return;const u=S.users.find(x=>x.name===d.n);if(!u)return;S.userBusy[d.n]='tog';render();
  try{const r=await api('/api/toggle',{name:d.n,disabled:!u.disabled});S._lastAll='';await loadUsers();toast(r.warning||(u.disabled?'Enabled':'Disabled'),!!r.warning)}
  catch(x){if(/took too long/i.test(x.message))setTimeout(()=>loadUsers().then(()=>{if(S.tab==='users'&&!S.edit&&!S.pick)render()}).catch(()=>{}),1500);toast(x.message,true)}finally{delete S.userBusy[d.n];render()}},
 ask:d=>{S.confirm={title:'Delete '+d.n+'?',text:'Their login and access are removed and any open connection is dropped. Files are not touched.',label:'Delete',danger:true,fn:'del',arg:d.n};render()},
 logclear:()=>{S.confirm={title:'Clear the log?',text:'All recorded sign-ins, changes and restarts are erased. This cannot be undone.',label:'Clear log',danger:true,fn:'logwipe'};render()},
 noask:()=>{S.confirm=null;render()},
 yes:async()=>{const c=S.confirm;if(!c||S.yesBusy)return;S.yesBusy=true;S.confirm=null;
  try{
   if(c.fn==='del'){S.userBusy[c.arg]='del';render();try{const r=await api('/api/delete',{name:c.arg});if(S.open===c.arg)S.open=null;S._lastAll='';await loadUsers();toast(r.warning||'Deleted',!!r.warning)}catch(x){if(/took too long/i.test(x.message))setTimeout(()=>loadUsers().then(()=>{if(S.tab==='users'&&!S.edit&&!S.pick)render()}).catch(()=>{}),1500);toast(x.message,true)}finally{delete S.userBusy[c.arg];render()}}
   else if(c.fn==='termconfirm'){c.arg.confirm=true;termGo(c.arg)}
   else if(c.fn==='logwipe'){try{await api('/api/log-clear',{});S.log.loaded=false;await loadLog();toast('Log cleared')}catch(x){render();toast(x.message,true)}}
   else if(c.fn==='svcstop'){S.svcBusy[c.arg.id]=true;render();try{await api('/api/service',{id:c.arg.id,act:'stop'});toast((c.arg.id==='smb'?'SMB server':'Web page')+' stopped');S._lastStatus='';await Promise.all([loadInfo(),loadStatus()])}catch(x){toast(x.message,true)}finally{delete S.svcBusy[c.arg.id];render()}}
   else if(c.fn==='wsignout'){render();toast('Signing everyone out of the web page - a few seconds...');try{const r=await api('/api/web-signout',{});toast(r.msg||'Signed out');setTimeout(loadConn,500)}catch(x){render();toast(x.message,true)}}
   else if(c.fn==='mvgo'){S.mv.busy=true;render();try{const paths=Object.keys(S.mv.sel).filter(p=>S.mv.sel[p]);const r=await api('/api/movies-convert',{paths,quality:mvQuality()});toast('Started: '+r.n+' movie'+(r.n===1?'':'s')+' ('+(r.quality||'highest')+')');S._lastMv='';await loadMovies()}catch(x){toast(x.message,true)}finally{S.mv.busy=false;render()}}
   else if(c.fn==='scrdel'){try{await api('/api/screen/delete-capture',{name:c.arg});toast('Deleted '+c.arg);await loadScreenRecordings()}catch(x){render();toast(x.message,true)}}
   else if(c.fn==='subdel'){try{const r=await api('/api/subs/delete',{path:c.arg.path,video_path:c.arg.video});const it=S.subs.items.find(x=>x.path===c.arg.video);subsApplyItem(it,r);toast('Deleted '+c.arg.name);render()}catch(x){render();toast(x.message,true)}}
   else if(c.fn==='subembedgo'){const vp=c.arg.video;S.subs.embedBusy[vp]=true;render();try{const dl=(S.subs.cfg&&S.subs.cfg.default_langs&&S.subs.cfg.default_langs[0])||'';const r=await api('/api/subs/embed',{video_path:vp,default_lang:dl});const it=S.subs.items.find(x=>x.path===vp);subsApplyItem(it,r);toast('Embedded '+r.track_count+' track(s) into '+r.embedded_name);await loadSubsList(S.subs.folder||S.mv.folder)}catch(x){toast(x.message,true)}finally{delete S.subs.embedBusy[vp];render()}}
   else if(c.fn==='restartall'){S.svcBusy.smb=true;S.svcBusy.web=true;render();try{await api('/api/service',{id:'smb',act:'restart'});await api('/api/service',{id:'web',act:'restart'});toast('SMB and web page restarted');S._lastStatus='';await Promise.all([loadInfo(),loadStatus()])}catch(x){toast(x.message,true)}finally{delete S.svcBusy.smb;delete S.svcBusy.web;render()}}
  }finally{S.yesBusy=false}},
 mvpick:()=>openPick(S.mv.folder||S.info.internal||'/storage/emulated/0','movies'),
 usemv:d=>{S.mv.folder=d.p;if(!S.subs.folder)S.subs.folder=d.p;S.pick=null;render()},
 mvsubtab:d=>{S.subs.subtab=d.v==='subs'?'subs':'convert';if(S.subs.subtab==='subs'&&!S.subs.cfg)loadSubsConfig();if(S.subs.subtab==='subs'&&!S.subs.loaded)loadSubsList(S.subs.folder||S.mv.folder);render()},
 subpick:()=>openPick(S.subs.folder||S.mv.folder||S.info.internal||'/storage/emulated/0','subs'),
 usesubs:d=>{S.subs.folder=d.p;if(!S.mv.folder)S.mv.folder=d.p;S.pick=null;loadSubsList(d.p)},
 subscan:()=>loadSubsList(S.subs.folder||S.mv.folder),
 subcfg:()=>{S.subs.cfgOpen=!S.subs.cfgOpen;S.subs.cfgErr='';render()},
 subcfgprov:d=>{S.subs.cfgForm.provider=d.v;render()},
 subcfglang:d=>{const arr=S.subs.cfgForm.default_langs||[];const i=arr.indexOf(d.l);if(i>=0){if(arr.length>1)arr.splice(i,1)}else arr.push(d.l);S.subs.cfgForm.default_langs=arr;render()},
 subclr:d=>{if(d.k==='subdl')S.subs.cfgForm.clear_subdl=!S.subs.cfgForm.clear_subdl;else if(d.k==='os')S.subs.cfgForm.clear_os=!S.subs.cfgForm.clear_os;else if(d.k==='os_login')S.subs.cfgForm.clear_os_login=!S.subs.cfgForm.clear_os_login;render()},
 subsave:async()=>{const sb=S.subs;if(sb.cfgBusy)return;sb.cfgBusy=true;sb.cfgErr='';render();
  try{const r=await api('/api/subs/config',sb.cfgForm);sb.cfg=r.config;Object.assign(sb.cfgForm,{subdl_key:'',os_key:'',os_pass:'',os_user:r.config.os_user||'',provider:r.config.provider||'both',default_langs:(r.config.default_langs||['ar','en']).slice(),overwrite:r.config.overwrite!==false,make_default:r.config.make_default!==false,clear_subdl:false,clear_os:false,clear_os_login:false});sb.cfgOpen=false;toast('Subtitle settings saved')}
  catch(x){sb.cfgErr=x.message;toast(x.message,true)}finally{sb.cfgBusy=false;render()}},
 subflt:d=>{S.subs.flt=d.v;render()},
 subopen:d=>{const it=S.subs.items.find(x=>x.path===d.v);if(!it)return;const qi=it.query_info||{};const defL=(S.subs.cfg&&S.subs.cfg.default_langs&&S.subs.cfg.default_langs.length)?S.subs.cfg.default_langs.slice():['ar','en'];
  const mkDef=!(S.subs.cfg&&S.subs.cfg.make_default===false);
  S.subs.search={video:it,query:qi.query||it.name,year:qi.year?String(qi.year):'',season:qi.season!=null?String(qi.season):'',episode:qi.episode!=null?String(qi.episode):'',provider:(S.subs.cfg&&S.subs.cfg.provider)||'both',langs:defL,customLang:'',use_hash:true,make_default:mkDef,busy:false,searched:false,err:'',results:[],warnings:[],dlBusy:{},done:{}};render()},
 subclose:()=>{S.subs.search=null;render()},
 submlang:d=>{const sr=S.subs.search;if(!sr)return;const i=sr.langs.indexOf(d.l);if(i>=0){if(sr.langs.length>1)sr.langs.splice(i,1)}else sr.langs.push(d.l);render()},
 submprov:d=>{if(!S.subs.search)return;S.subs.search.provider=d.v;render()},
 subgo:async()=>{const sr=S.subs.search;if(!sr||sr.busy)return;sr.busy=true;sr.err='';sr.warnings=[];sr.results=[];sr.searched=false;sr.done={};
  const langs=sr.langs.slice();const cl=String(sr.customLang||'').trim().toLowerCase();if(cl)cl.split(/[,\s]+/).forEach(x=>{if(x&&langs.indexOf(x)<0)langs.push(x)});render();
  try{const r=await api('/api/subs/search',{video_path:sr.video.path,query:sr.query,year:sr.year,season:sr.season,episode:sr.episode,langs,provider:sr.provider,use_hash:sr.use_hash});sr.results=r.results||[];sr.warnings=r.warnings||[];sr.searched=true}
  catch(x){sr.err=x.message;toast(x.message,true)}finally{sr.busy=false;render()}},
 subdl:async d=>{const sr=S.subs.search;if(!sr)return;const r=sr.results[+d.i];if(!r)return;const dk=r.id||String(d.i);if(sr.dlBusy[dk])return;sr.dlBusy[dk]=true;render();
  try{const res=await api('/api/subs/download',{video_path:sr.video.path,provider:r.provider,url_path:r.url_path,file_id:r.file_id,lang:r.lang,release:r.release||r.name,season:sr.season,episode:sr.episode,make_default:sr.make_default});
   sr.done[dk]=true;const it=S.subs.items.find(x=>x.path===sr.video.path);subsApplyItem(it,res);
   toast('Saved '+res.saved.srt_name+(res.saved.is_default?' + default auto-load':'')+' (UTF-8)')}
  catch(x){toast(x.message,true)}finally{delete sr.dlBusy[dk];render()}},
 subdefault:async d=>{const sb=S.subs;if(sb.defBusy[d.p])return;sb.defBusy[d.p]=true;render();
  try{const r=await api('/api/subs/set-default',{video_path:d.v,path:d.p});const it=sb.items.find(x=>x.path===d.v);subsApplyItem(it,r);toast('Default set: '+r.srt_name+' & '+r.vtt_name)}
  catch(x){toast(x.message,true)}finally{delete sb.defBusy[d.p];render()}},
 subfix:async()=>{const sb=S.subs;const f=sb.folder||S.mv.folder;if(!f||sb.fixBusy)return;sb.fixBusy=true;render();
  try{const r=await api('/api/subs/fix-names',{folder:f});sb.items=r.items||sb.items;toast(r.fixed_videos?('Fixed '+r.fixed_videos+' movie(s), wrote '+r.written_files+' file(s)'):'All subtitle names already match Quantum & VLC')}
  catch(x){toast(x.message,true)}finally{sb.fixBusy=false;render()}},
 subembed:d=>{const it=S.subs.items.find(x=>x.path===d.v);if(!it)return;const ext=(it.ext==='.mp4'||it.ext==='.m4v'||it.ext==='.mov')?'.sub.mp4':'.sub.mkv';
  S.confirm={title:'Embed subtitles into video?',text:'Creates a new copy ending in '+ext+' with zero quality loss (video and audio are copied without re-encoding). Your original movie is never changed.',label:'Embed now',fn:'subembedgo',arg:{video:d.v}};render()},
 subqbrestart:async()=>{const sb=S.subs;if(sb.qbBusy)return;sb.qbBusy=true;render();
  try{const r=await api('/api/subs/quantum-restart',{});if(sb.cfg)sb.cfg.quantum=r.quantum;toast(r.quantum&&r.quantum.embedded_enabled?'Quantum restarted with subtitle support':'Quantum restarted (level '+(r.quantum?r.quantum.level:'?')+')')}
  catch(x){toast(x.message,true)}finally{sb.qbBusy=false;render()}},
 subdel:d=>{S.confirm={title:'Delete subtitle?',text:'Remove '+d.n+' from the movie folder?',label:'Delete',danger:true,fn:'subdel',arg:{path:d.p,video:d.v,name:d.n}};render()},
 mvqual:d=>{setPref('a30s_mv_quality',d.v==='balanced'?'balanced':'highest');render()},
 mvcheck:async()=>{if(S.mv.busy)return;S.mv.busy=true;render();try{await api('/api/movies-scan',{folder:S.mv.folder});S.mv.seen=0;S._lastMv='';await loadMovies()}catch(x){toast(x.message,true)}finally{S.mv.busy=false;render()}},
 mvtoggle:d=>{S.mv.sel[d.p]=!S.mv.sel[d.p];render()},
 mvall:()=>{S.mv.sel={};((S.mv.data&&S.mv.data.scan.items)||[]).forEach(i=>{if(mvDo(i))S.mv.sel[i.path]=true});render()},
 mvnone:()=>{S.mv.sel={};render()},
 mvstart:()=>{const its=((S.mv.data&&S.mv.data.scan.items)||[]).filter(i=>mvDo(i)&&S.mv.sel[i.path]),nre=its.filter(i=>i.action==='convert').length,mq=mvQuality();
  if(!its.length)return;
  S.confirm={title:'Make web copies of '+its.length+' movie'+(its.length===1?'':'s')+'?',text:'Each copy is saved as Name.web.mp4 (and HLS folders as FolderName.web.mp4); originals are never changed. Compatible streams copy losslessly; re-encodes use '+(mq==='highest'?'Highest Quality (CRF 16, original resolution, 320k audio)':'Balanced Quality (CRF 19, original resolution, 256k audio)')+'.'+(nre?' '+nre+' of them need a full re-encode, which is slow and makes the phone warm: keep it charging.':' This should be quick.')+' It keeps going in the background and you can stop it any time.',label:'Start',fn:'mvgo'};render()},
 mvstop:async()=>{if(S.mv.busy)return;S.mv.busy=true;render();try{const r=await api('/api/movies-stop',{});toast(r.msg);S._lastMv='';await loadMovies()}catch(x){toast(x.message,true)}finally{S.mv.busy=false;render()}},
 wask:d=>{S.confirm={title:'Sign out '+d.n+'?',text:'The web page can only sign everybody out at once, so this signs out every web page visitor, not just '+d.n+'. They can log in again straight away and uploads in progress are interrupted. To keep '+d.n+' out, switch them off on the Users tab.',label:'Sign everyone out',danger:true,fn:'wsignout'};render()},
 kick:async d=>{const pid=+d.pid;if(S.kickBusy[pid])return;S.kickBusy[pid]=true;render();try{await api('/api/kick',{pid});toast('Disconnected');setTimeout(()=>loadConn(false),800)}catch(x){toast(x.message,true)}finally{delete S.kickBusy[pid];render()}},
 svcact:async d=>{
  const id=d.id,act=d.sact,lbl=id==='smb'?'SMB server':'Web page';
  if(S.svcBusy[id])return;
  if(act==='stop'){S.confirm={title:'Stop '+lbl+'?',text:'Connections to '+lbl+' will close until you start it again. The other services stay running.',label:'Stop '+lbl,danger:true,fn:'svcstop',arg:{id}};render();return}
  S.svcBusy[id]=true;render();
  try{const r=await api('/api/service',{id,act});toast(lbl+' '+(act==='start'?'started':'restarted')+(r.detail?' ('+r.detail+')':''));S._lastStatus='';await Promise.all([loadInfo(),loadStatus()])}
  catch(x){toast(x.message,true)}finally{delete S.svcBusy[id];render()}},
 restartall:()=>{if(S.svcBusy.smb||S.svcBusy.web)return;S.confirm={title:'Restart SMB and Web?',text:'Active transfers and web sessions will pause briefly while both servers restart.',label:'Restart both',danger:false,fn:'restartall'};render()},
 websync:async()=>{if(S.wsyncBusy)return;S.wsyncBusy=true;render();try{const r=await api('/api/web-sync',{});S._lastAll='';toast(r.warning||('Synced '+r.count+' user'+(r.count===1?'':'s')+' to '+r.backend),!!r.warning);await loadAll(false)}catch(x){toast(x.message,true)}finally{S.wsyncBusy=false;render()}},
 webenable:async()=>{if(S.wsyncBusy)return;S.wsyncBusy=true;render();try{const r=await api('/api/web-sync',{enable:true});S._lastAll='';toast(r.warning||('Re-enabled & synced '+r.count+' user'+(r.count===1?'':'s')+' to '+r.backend),!!r.warning);await loadAll(false)}catch(x){toast(x.message,true)}finally{S.wsyncBusy=false;render()}},
 wakelock:async()=>{if(S.wkBusy)return;S.wkBusy=true;const next=!(S.status&&S.status.wakelock&&S.status.wakelock.held);render();
  try{const r=await api('/api/wakelock',{on:next});if(S.status)S.status.wakelock=r;if(S.info)S.info.wake=r;
   if(next&&!r.held)toast(r.kernel_writable===false?'Kernel wake lock unavailable on this ROM':'Could not acquire wake lock',true);
   else if(next&&!r.kernel)toast('App lock active (kernel sysfs unavailable)');
   else if(!next&&r.held)toast('Release requested — app/service lock may still be active');
   else toast(r.held?'Wake lock ON':'Wake lock released')}
  catch(x){toast(x.message,true)}finally{S.wkBusy=false;S._lastStatus='';await loadStatus()}},
 wd:async()=>{if(S.wdBusy||!S.status||!S.status.watchdog)return;S.wdBusy=true;render();try{const r=await api('/api/watchdog',{on:!S.status.watchdog.on});toast(r.on?'Watchdog is on':'Watchdog paused');S._lastStatus='';await loadStatus()}catch(x){toast(x.message,true)}finally{S.wdBusy=false;render()}},
 logcat:d=>{S.log.cat=d.c;S.log.limit=60;S.log.loaded=false;render()},
 logmore:()=>{S.log.limit+=60;loadLog(true)},
 theme:d=>{setPref('a30s_theme',d.v);applyTheme();render()},
 accent:d=>{setPref('a30s_accent',d.v);applyTheme();render()},
 pweye:()=>{S.acct.show=!S.acct.show;render()},
 acctsave:async()=>{if(S.acctBusy)return;const a=S.acct;
  const u=String(a.u||'').trim();
  if(!u||!/^[A-Za-z0-9_.-]+$/.test(u)){toast('Username can only use letters, numbers and _ . -',true);return}
  if(a.nw!==a.rep){toast('The new password and the repeat do not match',true);return}
  if(a.nw&&(a.nw.length<6||a.nw.length>64)){toast('New password must be 6-64 characters',true);return}
  if(!a.cur){toast('Enter your current password to save',true);return}
  S.acctBusy=true;render();
  try{const r=await api('/api/account',{current:a.cur,username:u,new:a.nw});
   goLogin('Login changed'+(r.warning?' (note: '+r.warning+')':'')+'. Sign in with the new details.',u)}
  catch(x){toast(x.message,true)}finally{S.acctBusy=false;if(!S.login)render()}},
 termon:async()=>{if(S.term.busy)return;if(!S.term.epw){toast('Enter your password first',true);return}S.term.busy=true;render();try{await api('/api/term-enable',{on:true,password:S.term.epw});S.term.epw='';S.info.term={enabled:true};S.term.loaded=false;S.scr.loaded=false;toast('Terminal & Remote Screen switched on');S.tab='term'}catch(x){toast(x.message,true)}finally{S.term.busy=false;render()}},
 termoff:async()=>{if(S.term.busy)return;S.term.busy=true;render();try{await api('/api/term-enable',{on:false});stopScreenStream(true);toggleScreenFull(false);S.info.term={enabled:false};S.term.enabled=false;S.term.unlocked=false;S.term.job=null;S.scr.enabled=false;S.scr.unlocked=false;S.scr.paused=true;S.scr.hasFrame=false;if(S.tab==='term'||S.tab==='screen')S.tab='about';toast('Switched off')}catch(x){toast(x.message,true)}finally{S.term.busy=false;render()}},
 termunlock:async()=>{if(S.term.busy)return;S.term.busy=true;render();try{await api('/api/term-unlock',{password:S.term.pw});S.term.pw='';S.term.loaded=false;S.scr.loaded=false;await loadTerm()}catch(x){S.term.pw='';toast(x.message,true)}finally{S.term.busy=false;render()}},
 termlock:async()=>{try{await api('/api/term-lock',{})}catch(x){}stopScreenStream(true);toggleScreenFull(false);S.term.unlocked=false;S.scr.unlocked=false;S.scr.paused=true;S.scr.hasFrame=false;S.term.job=null;clearTimeout(S.term.poll);render()},
 scrunlock:async()=>{if(S.scr.unlockBusy)return;S.scr.unlockBusy=true;render();try{await api('/api/term-unlock',{password:S.scr.pw});S.scr.pw='';S.scr.paused=true;S.scr.hasFrame=false;S.scr.loaded=false;S.term.loaded=false;await loadScreenInfo()}catch(x){S.scr.pw='';toast(x.message,true)}finally{S.scr.unlockBusy=false;render()}},
 scrlock:async()=>{try{await api('/api/term-lock',{})}catch(x){}stopScreenStream(true);toggleScreenFull(false);S.scr.unlocked=false;S.scr.paused=true;S.scr.hasFrame=false;S.term.unlocked=false;render()},
 scrretry:()=>{S.scr.err='';S.scr.paused=false;S.scr.consecFails=0;S.scr.errN=0;S.scr.binErr='';S.scr.hasFrame=false;if($('#scrstage')){updateScreenOverlays();loadScreenInfo(true);syncStreamSrc(true)}else{S.scr.loaded=false;loadScreenInfo();render()}},
 scrpause:()=>{
  const c=S.scr;
  c.paused=!c.paused;
  if(c.paused){
   stopScreenStream(true);
   c.hasFrame=false;
   const cv=$('#scrcanvas');if(cv&&c.ctx){try{c.ctx.clearRect(0,0,cv.width,cv.height)}catch(e){}}
  }else{
   c.consecFails=0;c.errN=0;c.binErr='';c.hasFrame=false;
  }
  if($('#scrstage')){syncScrUi();syncStreamSrc(true)}else render();
 },
 scrsub:d=>{if(d.v!=='cfg')stopScreenStream(true);S.scr.subtab=d.v;if(d.v==='logs')loadScreenLogs();if(d.v==='rec')loadScreenRecordings();render()},
 scrsrc:d=>{S.scr.source=d.v;S.scr.consecFails=0;saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render()},
 scrsz:d=>{S.scr.size=d.v;S.scr.consecFails=0;saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render()},
 scrfps:d=>{S.scr.fps=Number(d.v);S.scr.consecFails=0;saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render()},
 scrbps:d=>{S.scr.bitrate=Number(d.v);S.scr.consecFails=0;saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render()},
 scrcodec:d=>{S.scr.codec=d.v;S.scr.mode=d.v==='mjpeg'?'mjpeg':'auto';S.scr.runtimeFallback='';S.scr.binErr='';S.scr.consecFails=0;S.scr.wcWarned=false;saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render()},
 scrpreset:d=>{const p=SCR_PRESETS[d.v];if(!p)return;Object.assign(S.scr,p);S.scr.mode='auto';S.scr.runtimeFallback='';S.scr.binErr='';S.scr.consecFails=0;S.scr.wcWarned=false;saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render()},
 scrretryh264:()=>{S.scr.runtimeFallback='';S.scr.binErr='';S.scr.consecFails=0;S.scr.hasFrame=false;S.scr.codec='auto';S.scr.mode='auto';saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render()},
 scrdiag:()=>loadScreenDiag(),
 scradb:async()=>{if(S.scr.adbBusy)return;S.scr.adbBusy=true;const en=!S.scr.adb5555;syncScrUi();try{const r=await api('/api/screen/adb',{enable:en},6000);S.scr.adb5555=!!r.adb5555;toast(S.scr.adb5555?'ADB :5555 enabled':'ADB :5555 disabled')}catch(x){toast(x.message,true)}finally{S.scr.adbBusy=false;if($('#scrstage'))syncScrUi();else render()}},
 scrtog:d=>{const k=d.k;S.scr[k]=!S.scr[k];if(k==='screenOff')S.scr.consecFails=0;saveScreenCfg(k==='screenOff');if($('#scrstage'))syncScrUi();else render()},
 scrsnap:async()=>{if(S.scr.snapBusy)return;S.scr.snapBusy=true;if($('#scrstage'))syncScrUi();else render();try{const r=await api('/api/screen/snapshot',{});toast('Saved '+r.name);await loadScreenRecordings()}catch(x){toast(x.message,true)}finally{S.scr.snapBusy=false;if($('#scrstage'))syncScrUi();else render()}},
 scrdel:d=>{S.confirm={title:'Delete '+d.n+'?',text:'This screenshot or recording will be permanently removed from the phone.',label:'Delete',danger:true,fn:'scrdel',arg:d.n};render()},
 scrlogref:()=>loadScreenLogs(),
 scrrecref:()=>loadScreenRecordings(),
 scrreset:()=>{Object.assign(S.scr,{source:'screen',size:'720',fps:60,bitrate:4000000,codec:'auto',screenOff:false,showTouches:false,stayAwake:false,mode:'auto',runtimeFallback:'',binErr:'',note:'',consecFails:0,wcWarned:false});saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render();toast('Screen settings reset to defaults')},
 scrq:d=>{S.scr.q=d.v;S.scr.consecFails=0;try{localStorage.setItem('a30s_scr_q',d.v)}catch(e){}if($('#scrstage'))syncScrUi();else render();syncStreamSrc(true)},
 scrmode:()=>{const order=['auto','h264','gpu','mjpeg'];const cur=order.indexOf(S.scr.codec);const next=order[(cur+1)%order.length];S.scr.codec=next;S.scr.mode=next==='mjpeg'?'mjpeg':'auto';S.scr.runtimeFallback='';S.scr.binErr='';S.scr.note='';S.scr.consecFails=0;S.scr.errN=0;saveScreenCfg(true);if($('#scrstage'))syncScrUi();else render()},
 scrfull:()=>{toggleScreenFull()},
 scrfit:()=>{S.scr.fit=!S.scr.fit;const bz=$('#scrbox');if(bz){bz.classList.toggle('fit',S.scr.fit);const b=document.querySelector('[data-act=scrfit]');if(b)b.textContent=S.scr.fit?'Full height':'Fit window'}else render()},
 scrkey:d=>{sendScreenInput({type:'key',key:d.k})},
 scrwake:async()=>{await sendScreenInput({type:'key',key:'power'});setTimeout(()=>{if(S.tab==='screen'&&!document.hidden)loadScreenInfo(true)},450)},
 scrsend:()=>{const s=S.scr.text;if(!s)return;S.scr.text='';document.querySelectorAll('[data-scr=text]').forEach(el=>el.value='');sendScreenInput({type:'text',text:s})},
 termroot:d=>{S.term.root=d.v==='1';render()},
 termbtn:d=>{termGo({button:d.b})},
 termrun:()=>{const t=S.term;if(!t.cmd.trim()){toast('Type a command first',true);return}termGo({cmd:t.cmd,root:t.root})},
 termstop:async()=>{try{await api('/api/term-kill',{id:S.term.job.id});toast('Stopping...')}catch(x){toast(x.message,true)}},
 termcopy:()=>{if(S.term.job)copy(clean(S.term.job.out))},
 termclear:()=>{clearTimeout(S.term.poll);S.term.job=null;render()},
 termopen:async d=>{try{const r=await api('/api/term-job?id='+d.id+'&from=0');clearTimeout(S.term.poll);S.term.job={id:r.id,cmd:r.cmd,root:r.root,out:r.out,pos:r.pos,done:r.done,rc:r.rc,err:0};render();if(!r.done)pollJob()}catch(x){toast(x.message,true)}},
 dologin:async()=>{if(S.loginBusy)return;const g=S.lg;S.loginBusy=true;S.loginErr='';S.loginNote='';render();
  try{await api('/api/login',{username:g.u,password:g.p,remember:g.r});S.login=false;S._bootTab=false;S._lastAll='';S._lastConn='';S._lastStatus='';S._lastMv='';g.p='';await loadAll()}
  catch(e){S.loginErr=e.message;g.p=''}finally{S.loginBusy=false;if(S.login)render()}},
 signout:async()=>{try{await api('/api/logout',{})}catch(e){}goLogin('',S.lg.u)},
 signoutall:async()=>{try{await api('/api/logout-all',{})}catch(e){}goLogin('',S.lg.u)}
};
document.addEventListener('click',e=>{
 if(S.confirm&&e.target.classList&&e.target.classList.contains('modal')&&!e.target.dataset.customBg&&!e.target.dataset.subBg){S.confirm=null;render();return}
 if(S.customOpen&&e.target.dataset&&e.target.dataset.customBg){S.customOpen=false;render();return}
 if(S.subs.search&&e.target.dataset&&e.target.dataset.subBg){S.subs.search=null;render();return}
 const c=e.target.closest('[data-copy]');if(c){e.preventDefault();copy(c.dataset.copy,c);return}
 const b=e.target.closest('[data-act]');if(b&&acts[b.dataset.act]){if(b.tagName==='BUTTON'&&b.type==='submit')e.preventDefault();acts[b.dataset.act](b.dataset)}});
document.addEventListener('submit',e=>{if(e.target&&e.target.dataset&&e.target.dataset.loginForm){e.preventDefault();acts.dologin()}});
document.addEventListener('input',e=>{const d=e.target.dataset||{};
 if(d.bind&&S.edit){S.edit[d.bind]=e.target.value;if(d.bind==='pw'){const ps=$('#pwstr');if(ps)ps.innerHTML=pwStrHtml(e.target.value)}}
 if(d.lg&&d.lg!=='r')S.lg[d.lg]=e.target.value;
 if(d.acct)S.acct[d.acct]=e.target.value;
 if(d.term)S.term[d.term]=e.target.value;
 if(d.subcfg)S.subs.cfgForm[d.subcfg]=e.target.value;
 if(d.subf&&S.subs.search)S.subs.search[d.subf]=e.target.value;
 if(d.scr){S.scr[d.scr]=e.target.value;if(d.scr==='text')document.querySelectorAll('[data-scr=text]').forEach(el=>{if(el!==e.target)el.value=e.target.value})}
 if('userq' in d){S.userQ=e.target.value;const ul=$('#userlist');if(ul)ul.innerHTML=usersListHtml()}
 if('subq' in d){S.subs.q=e.target.value;const sl=$('#sublist');if(sl)sl.innerHTML=subsListHtml()}
 if('logq' in d){S.log.q=e.target.value;clearTimeout(S.log.qt);S.log.qt=setTimeout(()=>{S.log.limit=60;loadLog(true)},300)}});
document.addEventListener('change',e=>{const d=e.target.dataset||{};if(d.lg==='r')S.lg.r=e.target.checked;if('subcfgOw' in d)S.subs.cfgForm.overwrite=e.target.checked;if('subcfgDef' in d)S.subs.cfgForm.make_default=e.target.checked;if('subfHash' in d&&S.subs.search)S.subs.search.use_hash=e.target.checked;if('subfDef' in d&&S.subs.search)S.subs.search.make_default=e.target.checked});
document.addEventListener('fullscreenchange',()=>{const isFs=!!document.fullscreenElement;if(!isFs&&S.scr.full){S.scr.full=false;const st=$('#scrstage');if(st)st.classList.remove('full')}});
document.addEventListener('webkitfullscreenchange',()=>{const isFs=!!document.webkitFullscreenElement;if(!isFs&&S.scr.full){S.scr.full=false;const st=$('#scrstage');if(st)st.classList.remove('full')}});
document.addEventListener('keydown',e=>{
 if(e.key==='Escape'&&S.confirm){e.preventDefault();S.confirm=null;render();return}
 if(e.key==='Escape'&&S.customOpen){e.preventDefault();S.customOpen=false;render();return}
 if(e.key==='Escape'&&S.subs.search){e.preventDefault();S.subs.search=null;render();return}
 if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='s'&&S.edit&&!S.pick&&!S.confirm){e.preventDefault();acts.save();return}
 const tag=e.target&&e.target.tagName;
 if(e.key==='Escape'&&!S.confirm&&tag!=='INPUT'&&tag!=='TEXTAREA'&&(S.pick||S.edit)){e.preventDefault();if(S.pick)acts.donepick();else acts.cancel();return}
 if(e.key==='/'&&!e.ctrlKey&&!e.metaKey&&!e.altKey&&tag!=='INPUT'&&tag!=='TEXTAREA'&&!S.login&&!S.edit&&!S.pick&&!S.confirm&&!S.customOpen){const q=$('[data-userq]')||$('[data-logq]');if(q){e.preventDefault();q.focus();return}}
 if(!e.ctrlKey&&!e.metaKey&&!e.altKey&&tag!=='INPUT'&&tag!=='TEXTAREA'&&!S.login&&!S.edit&&!S.pick&&!S.confirm&&!S.customOpen&&/^[1-8]$/.test(e.key)&&!(S.tab==='screen'&&S.scr.unlocked&&(S.scr.hover||S.scr.full||document.activeElement===$('#scrbox')))){
  const order=['users','conn','status','movies','log','screen'].concat(S.info&&S.info.term&&S.info.term.enabled?['term']:[]).concat(['about']);
  const tgt=order[+e.key-1];if(tgt){e.preventDefault();acts.tab({t:tgt});return}
 }
 if(S.tab==='screen'&&S.scr.unlocked&&(S.scr.hover||S.scr.full||document.activeElement===$('#scrbox'))&&tag!=='INPUT'&&tag!=='TEXTAREA'&&!S.confirm){
  if(e.key==='Escape'){e.preventDefault();if(S.scr.full)toggleScreenFull(false);else sendScreenInput({type:'key',key:'back'},false);return}
  if(!e.ctrlKey&&!e.metaKey&&!e.altKey){
   const kmap={Home:'home',End:'end_key',PageUp:'pgup',PageDown:'pgdn',ArrowUp:'up',ArrowDown:'down',ArrowLeft:'left',ArrowRight:'right',Backspace:'del',Tab:'tab',Enter:'enter',' ':'space'};
   if(kmap[e.key]){e.preventDefault();sendScreenInput({type:'key',key:kmap[e.key]},true);return}
   if(e.key.length===1){e.preventDefault();sendScreenInput({type:'text',text:e.key},true);return}
  }
 }
 if(e.key!=='Enter')return;const d=(e.target&&e.target.dataset)||{};
 if(S.login){if(e.target&&e.target.closest&&e.target.closest('form'))return;e.preventDefault();acts.dologin()}
 else if(d.term==='cmd'){e.preventDefault();acts.termrun()}
 else if(d.term==='pw'){e.preventDefault();acts.termunlock()}
 else if(d.term==='epw'){e.preventDefault();acts.termon()}
 else if(d.scr==='pw'){e.preventDefault();acts.scrunlock()}
 else if(d.scr==='text'){e.preventDefault();acts.scrsend()}
 else if(d.subf&&S.subs.search){e.preventDefault();acts.subgo()}});
document.addEventListener('paste',e=>{
 const tag=e.target&&e.target.tagName;
 if(S.tab==='screen'&&S.scr.unlocked&&(S.scr.hover||S.scr.full||document.activeElement===$('#scrbox'))&&tag!=='INPUT'&&tag!=='TEXTAREA'&&!S.confirm){
  const t=(e.clipboardData||window.clipboardData)&&((e.clipboardData||window.clipboardData).getData('text')||'');
  if(t){e.preventDefault();sendScreenInput({type:'text',text:t.slice(0,300)},false);toast('Pasted to phone')}
 }});
document.addEventListener('visibilitychange',()=>{
 const c=S.scr;clearTimeout(c.hideT);
 if(document.hidden){
  clearTimeout(S.timer);S.timer=null;
  if(S.scr.tick){clearInterval(S.scr.tick);S.scr.tick=null}
  if(S.term.tick){clearInterval(S.term.tick);S.term.tick=null}
  c.hideT=setTimeout(()=>{if(document.hidden)stopScreenStream(true)},1500)
 }else if(!S.login){
  if(S.tab==='screen'){c.consecFails=0;c.errN=0;loadScreenInfo(true);syncStreamSrc(false)}
  else if(S.tab==='conn')loadConn(false);
  else if(S.tab==='status')loadStatus(false);
  else if(S.tab==='movies')loadMovies(false);
  else if(S.tab==='log')loadLog(true);
  else if(S.tab==='term')loadTerm(false);
  else if(S.tab==='users')loadAll(false);
  schedulePoll();
 }
});
window.addEventListener('pagehide',()=>stopScreenStream(true));
try{matchMedia('(prefers-color-scheme: dark)').addEventListener('change',applyTheme)}catch(e){}
loadAll();
</script></body></html>
"""


def _best_internal_dir():
    c = cfg()
    cands = [
        c.get("share_path") or "",
        STORAGE + "/emulated/0",
        "/mnt/pass_through/0/emulated/0",
        "/mnt/user/0/emulated/0",
        "/mnt/runtime/full/emulated/0",
        "/mnt/runtime/write/emulated/0",
        "/data/media/0",
    ]
    for cand in cands:
        if cand and _has_real_internal_entries(cand):
            return cand
    for cand in cands:
        if cand and _has_entries(cand):
            return cand
    return c.get("share_path") or (STORAGE + "/emulated/0")


def api_ls(q):
    p = clean_folder((q.get("path") or [STORAGE])[0] or STORAGE)
    if p == STORAGE + "/emulated/0" and not _has_real_internal_entries(p):
        alt = _best_internal_dir()
        if alt and os.path.isdir(alt):
            p = alt
    try:
        dirs = sorted((n for n in os.listdir(p)
                       if not n.startswith(".") and n != "self" and os.path.isdir(os.path.join(p, n))),
                      key=str.lower)
    except OSError:
        dirs = []
    if p == STORAGE and not dirs:
        dirs = ["emulated"] + [os.path.basename(sp) for sp in sd_paths() if os.path.basename(sp)]
    parent = os.path.dirname(p)
    if p == STORAGE or not _in_allowed_storage(parent):
        parent = None
    return {"path": p, "parent": parent, "dirs": dirs}


def smb_port():
    for port in (445, int(cfg().get("fallback_port") or 8445)):
        try:
            with socket.create_connection(("127.0.0.1", port), timeout=0.5):
                return port
        except OSError:
            pass
    return None


def api_info(host):
    c = cfg()
    try:
        sd = sd_paths()
    except OSError:
        sd = []
    shares = [c.get("share", "storage")] + ([c.get("sd_share", "sdcard")] if sd else [])
    return {"main": c.get("user", ""), "server": c.get("server_name", ""), "host": host, "smb_port": smb_port(),
            "web_port": c.get("web_port", 8080), "web_up": port_ok(c.get("web_port", 8080)),
            "shares": shares, "internal": _best_internal_dir(), "sd": sd, "version": c.get("version", ""), "rev": c.get("rev", ""),
            "lockdown": lockdown_reason(), "mode": get_mode(), "web": web_info(),
            "wake": wakelock_state(),
            "default_creds": is_default_creds(c),
            "term": {"enabled": term_enabled()}}


def api_users():
    users, have, out = load_db(), pdb_accounts(), []
    try:
        be = fb_backend()
        if be in ("quantum", "miniserve"):
            wl = {str(k).lower() for k in (load_json(QB_WEBPW, {}) or {})}
        elif be == "filebrowser":
            wl = {str(x.get("username", "")).lower() for x in fb_list()}
        else:
            wl = None
    except (FBError, OSError):
        wl = None
    for name in sorted(users, key=str.lower):
        u = users[name]
        out.append({"name": name, "folders": u.get("folders", []), "disabled": bool(u.get("disabled")),
                    "web": {"mode": u.get("web_rw") or "auto", "kind": web_kind(u),
                            "has": None if (wl is None or web_kind(u) == "none") else name.lower() in wl},
                    "has_pw": True if have is None else str(u.get("acct", "")).lower() in have,
                    "shares": [{"name": s, "path": f["path"], "rw": bool(f.get("rw"))}
                               for s, f in share_rows(name, u, set())]})
    return {"users": out}


def api_connected():
    out = {"web": web_sessions(), "web_window": WEB_ACTIVE_SECS}
    rows = sessions()
    if rows is None:
        out.update(rows=None, error="smbstatus isn't available (is Samba running?)")
        return out
    who = login_names(load_db())
    for r in rows:
        r["name"] = who.get(r["user"], r["user"])
    out["rows"] = rows
    return out


def api_kick(pid):
    rows = sessions() or []
    row = next((r for r in rows if r["pid"] == pid), None)
    if not row:
        raise ValueError("That connection is already gone")
    try:
        os.kill(pid, signal.SIGTERM)
    except ProcessLookupError:
        raise ValueError("That connection already closed")
    except PermissionError:
        raise ValueError("Not permitted to close that connection")
    audit("disconnected %s (%s)" % (login_names(load_db()).get(row["user"], row["user"]), row["machine"]), "users")
    return {"ok": True}


def tok_hash(tok):
    return hashlib.sha256((tok or "").encode()).hexdigest()


def sess_save():
    try:
        write_atomic(SESS_FILE, json.dumps(SESS), 0o600)
    except OSError:
        pass


def sess_load():
    now = time.time()
    for k, v in load_json(SESS_FILE, {}).items():
        if isinstance(v, list) and len(v) == 2 and v[0] > now:
            SESS[k] = v


def sess_new(ttl):
    tok = secrets.token_urlsafe(32)
    now = time.time()
    with SESS_LOCK:
        for k in [k for k, v in SESS.items() if v[0] < now]:
            del SESS[k]
        if len(SESS) >= 50:
            SESS.pop(min(SESS, key=lambda k: SESS[k][0]))
        SESS[tok_hash(tok)] = [now + ttl, ttl]
        sess_save()
    return tok


def sess_ok(tok):
    now, h = time.time(), tok_hash(tok)
    with SESS_LOCK:
        e = SESS.get(h) if tok else None
        if e and e[0] > now:
            e[0] = now + e[1]            # sliding: stays alive while you use it
            return True
        if tok and SESS.pop(h, None) is not None:
            sess_save()
        return False


def sess_drop(tok):
    with SESS_LOCK:
        SESS.pop(tok_hash(tok), None)
        sess_save()


def sess_clear():
    with SESS_LOCK:
        SESS.clear()
        sess_save()


def is_locked(ip):
    f = FAILS.get(ip)
    return bool(f and f[0] >= 8 and time.time() - f[2] < 60)


def note_fail(ip):
    now = time.time()
    f = FAILS.get(ip)
    if not f or now - f[1] > 300:
        FAILS[ip] = [1, now, now]
    else:
        f[0], f[2] = f[0] + 1, now
    n = FAILS[ip][0]
    audit("wrong login attempt (%d)" % n, "security", "warn")
    if n == 8:
        audit("too many wrong passwords from this device: blocked for a minute", "security", "error")


_DEF_CREDS_CACHE = (None, False)


def is_default_creds(c):
    global _DEF_CREDS_CACHE
    key = (str(c.get("user", "")), str(c.get("salt", "")), str(c.get("hash", "")))
    if _DEF_CREDS_CACHE[0] == key:
        return _DEF_CREDS_CACHE[1]
    res = (hmac.compare_digest(key[0].lower(), "admin")
           and bool(key[1]) and bool(key[2])
           and hmac.compare_digest(pw_hash("admin123", key[1]), key[2]))
    _DEF_CREDS_CACHE = (key, res)
    return res


def check_login(user, pw):
    c = cfg()
    return (hmac.compare_digest(str(user).lower(), c["user"].lower())
            and hmac.compare_digest(pw_hash(str(pw), c["salt"]), c["hash"]))


class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def send(self, code, body, ctype="application/json", extra=()):
        b = body if isinstance(body, bytes) else body.encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype + "; charset=utf-8")
        self.send_header("Content-Length", str(len(b)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("Content-Security-Policy",
                         "default-src 'self'; img-src 'self' blob: data:; media-src 'self' blob:; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self' ws: wss:; frame-ancestors 'none'")
        for k, v in extra:
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(b)

    def err(self, code, msg):
        if getattr(self, "command", "") == "POST":
            self.close_connection = True
        self.send(code, json.dumps({"error": msg}))

    def token(self):
        try:
            m = SimpleCookie(self.headers.get("Cookie", "")).get(COOKIE)
        except Exception:
            return ""
        return m.value if m else ""

    def auth(self):
        """True if signed in (cookie from the login page, or Basic for curl/scripts); else sends the error itself."""
        ip = self.client_address[0]
        CTX.ip = ip
        if is_locked(ip):
            self.err(429, "Too many wrong passwords - wait a minute and try again")
            return False
        if sess_ok(self.token()):
            return True
        h = self.headers.get("Authorization", "")
        if h.startswith("Basic "):
            try:
                u, p = base64.b64decode(h[6:]).decode().split(":", 1)
                if check_login(u, p):
                    FAILS.pop(ip, None)
                    return True
            except Exception:
                pass
            note_fail(ip)
        self.err(401, "Please sign in")      # no WWW-Authenticate header: the browser must not show its own password popup
        return False

    def do_GET(self):
        CTX.ip = self.client_address[0]
        u = urlparse(self.path)
        if u.path == "/":
            return self.send(200, PAGE, "text/html")
        if not self.auth():
            return
        host = (self.headers.get("Host") or "").split(":")[0] or "127.0.0.1"
        try:
            if u.path == "/api/info":
                return self.send(200, json.dumps(api_info(host)))
            if u.path == "/api/users":
                return self.send(200, json.dumps(api_users()))
            if u.path == "/api/connected":
                return self.send(200, json.dumps(api_connected()))
            if u.path == "/api/movies":
                return self.send(200, json.dumps(api_movies()))
            if u.path == "/api/subs/config":
                return self.send(200, json.dumps(api_subs_config_get()))
            if u.path == "/api/subs/list":
                q = parse_qs(u.query)
                return self.send(200, json.dumps(api_subs_list((q.get("folder") or [""])[0])))
            if u.path == "/api/status":
                return self.send(200, json.dumps(api_status()))
            if u.path == "/api/log":
                q = parse_qs(u.query)
                g = lambda k, d: (q.get(k) or [d])[0]
                ents, total = read_log(g("cat", "all"), g("q", ""), max(1, min(int(g("limit", "60")), 500)), max(0, int(g("offset", "0"))))
                return self.send(200, json.dumps({"entries": ents, "total": total, "summary": log_summary()}))
            if u.path == "/api/term-info":
                return self.send(200, json.dumps(api_term_info(unlock_key(self.token()))))
            if u.path == "/api/term-job":
                term_check(unlock_key(self.token()))
                q = parse_qs(u.query)
                info = job_info((q.get("id") or [""])[0], int((q.get("from") or ["0"])[0]))
                if not info["done"]:
                    term_touch(unlock_key(self.token()))
                return self.send(200, json.dumps(info))
            if u.path == "/api/term-jobs":
                term_check(unlock_key(self.token()))
                return self.send(200, json.dumps({"jobs": list_jobs()}))
            if u.path == "/api/log.txt":
                lines = ["%s  [%s]  %-9s %s" % (r["t"], r.get("ip", ""), r.get("cat", ""), r.get("msg", ""))
                         for r in reversed(read_log("all", "", 100000)[0])]
                return self.send(200, "\n".join(lines) + "\n", "text/plain",
                                 extra=[("Content-Disposition", 'attachment; filename="rootsmb-activity-log.txt"')])
            if u.path == "/api/ls":
                return self.send(200, json.dumps(api_ls(parse_qs(u.query))))
            if u.path == "/api/screen/info":
                q = parse_qs(u.query)
                fast = (q.get("fast") or ["0"])[0] == "1"
                return self.send(200, json.dumps(api_screen_info(unlock_key(self.token()), fast=fast)))
            if u.path == "/api/screen/diag":
                q = parse_qs(u.query)
                force = (q.get("force") or ["0"])[0] == "1"
                return self.send(200, json.dumps(api_screen_diag(unlock_key(self.token()), force=force)))
            if u.path == "/api/screen/recordings":
                term_check(unlock_key(self.token()))
                return self.send(200, json.dumps(api_screen_recordings()))
            if u.path == "/api/screen/download":
                term_check(unlock_key(self.token()))
                q = parse_qs(u.query)
                name = os.path.basename((q.get("file") or [""])[0])
                rec = next((it for it in api_screen_recordings()["items"] if it["name"] == name), None)
                if not rec or not os.path.isfile(rec["path"]):
                    return self.err(404, "Capture not found")
                ctype = "video/mp4" if name.lower().endswith(".mp4") else ("image/png" if name.lower().endswith(".png") else "image/jpeg")
                try:
                    fsize = os.path.getsize(rec["path"])
                    self.send_response(200)
                    self.send_header("Content-Type", ctype)
                    self.send_header("Content-Length", str(fsize))
                    self.send_header("Content-Disposition", 'attachment; filename="%s"' % name)
                    self.send_header("Cache-Control", "no-store")
                    self.send_header("Connection", "close")
                    self.end_headers()
                    with open(rec["path"], "rb") as rf:
                        while True:
                            chunk = rf.read(65536)
                            if not chunk:
                                break
                            self.wfile.write(chunk)
                    self.wfile.flush()
                    return
                except (BrokenPipeError, ConnectionResetError):
                    return
            if u.path == "/api/screen/frame":
                key = unlock_key(self.token())
                term_check(key)
                q = parse_qs(u.query)
                ctype, data = _capture_single_frame(screen_ffmpeg(), (q.get("q") or ["balanced"])[0])
                w, h, _ = screen_dims()
                return self.send(200, data, ctype, extra=[("X-Screen-W", str(w)), ("X-Screen-H", str(h))])
            if u.path in ("/api/screen/stream", "/api/screen/vstream", "/api/screen/mp4", "/api/screen/ws", "/api/screen/ctrl"):
                q = parse_qs(u.query)
                self.close_connection = True
                if u.path == "/api/screen/ctrl":
                    return ws_screen_ctrl(self, unlock_key(self.token()))
                ovr = {
                    "source": (q.get("source") or [None])[0],
                    "size": (q.get("size") or [None])[0],
                    "fps": (q.get("fps") or [None])[0],
                    "bitrate": (q.get("bitrate") or [None])[0],
                    "codec": (q.get("codec") or [None])[0],
                    "screen_off": ((q.get("screen_off") or [None])[0] == "1") if "screen_off" in q else None,
                }
                try:
                    if u.path == "/api/screen/ws":
                        return ws_screen_video(
                            self,
                            unlock_key(self.token()),
                            (q.get("q") or ["balanced"])[0],
                            cg=(q.get("cg") or ["0"])[0],
                            override=ovr,
                            mode=(q.get("mode") or ["bin"])[0],
                        )
                    if u.path == "/api/screen/mp4":
                        return stream_screen_mp4(
                            self,
                            unlock_key(self.token()),
                            (q.get("q") or ["balanced"])[0],
                            cg=(q.get("cg") or ["0"])[0],
                            override=ovr,
                        )
                    return stream_screen(
                        self,
                        unlock_key(self.token()),
                        (q.get("q") or ["balanced"])[0],
                        binary=(u.path == "/api/screen/vstream"),
                        cg=(q.get("cg") or ["0"])[0],
                        override=ovr,
                    )
                except (BrokenPipeError, ConnectionResetError):
                    return
        except PermissionError as e:
            return self.err(403, str(e))
        except ValueError as e:
            return self.err(400, str(e))
        except Exception as e:
            return self.err(500, "%s: %s" % (type(e).__name__, e))
        self.err(404, "not found")

    def do_POST(self):
        ip = self.client_address[0]
        CTX.ip = ip
        if not (self.headers.get("Content-Type") or "").lower().startswith("application/json"):
            return self.err(415, "JSON requests only")
        try:
            n = int(self.headers.get("Content-Length") or 0)
            if n < 0 or n > 100000:
                return self.err(413, "invalid request size")
            d = json.loads(self.rfile.read(n) or b"{}")
            if not isinstance(d, dict):
                return self.err(400, "A JSON object is expected")
            if self.path == "/api/login":
                if is_locked(ip):
                    return self.err(429, "Too many wrong passwords - wait a minute and try again")
                if not check_login(d.get("username", ""), d.get("password", "")):
                    note_fail(ip)
                    return self.err(401, "Wrong username or password")
                FAILS.pop(ip, None)
                remember = bool(d.get("remember"))
                ttl = 30 * 86400 if remember else 12 * 3600
                tok = sess_new(ttl)
                audit("signed in from %s%s" % (device_name(self.headers.get("User-Agent")), " (kept for 30 days)" if remember else ""), "signin")
                ck = "%s=%s; Path=/; HttpOnly; SameSite=Strict" % (COOKIE, tok) + ("; Max-Age=%d" % ttl if remember else "")
                return self.send(200, json.dumps({"ok": True}), extra=[("Set-Cookie", ck)])
            if self.path == "/api/logout":
                sess_drop(self.token())
                audit("signed out", "signin")
                return self.send(200, json.dumps({"ok": True}),
                                 extra=[("Set-Cookie", "%s=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0" % COOKIE)])
            if not self.auth():
                return
            if self.path == "/api/logout-all":
                sess_clear()
                audit("signed out on every device", "signin", "warn")
                return self.send(200, json.dumps({"ok": True}),
                                 extra=[("Set-Cookie", "%s=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0" % COOKIE)])
            if self.path.startswith("/api/term-"):
                key = unlock_key(self.token())
                if self.path == "/api/term-enable":
                    if d.get("on"):
                        if not check_login(cfg()["user"], d.get("password", "")):
                            note_fail(ip)
                            return self.err(400, "Wrong password")
                        write_atomic(TERM_ON_FILE, "on\n")
                        UNLOCK[key] = time.time() + UNLOCK_SECS
                        audit("the terminal was switched ON", "terminal", "warn")
                    else:
                        try:
                            os.remove(TERM_ON_FILE)
                        except OSError:
                            pass
                        UNLOCK.clear()
                        stop_screen_stream(stop_input=True)
                        audit("the terminal was switched off", "terminal", "info")
                    return self.send(200, json.dumps({"ok": True}))
                if self.path == "/api/term-unlock":
                    if not term_enabled():
                        return self.err(403, "The terminal is switched off (About tab)")
                    if not check_login(cfg()["user"], d.get("password", "")):
                        note_fail(ip)
                        return self.err(400, "Wrong password")
                    UNLOCK[key] = time.time() + UNLOCK_SECS
                    audit("the terminal was unlocked", "terminal", "info")
                    return self.send(200, json.dumps({"ok": True}))
                if self.path == "/api/term-lock":
                    UNLOCK.pop(key, None)
                    stop_screen_stream(stop_input=True)
                    return self.send(200, json.dumps({"ok": True}))
                if self.path == "/api/term-run":
                    try:
                        jid = term_run(key, str(d.get("cmd") or ""), bool(d.get("root")), bool(d.get("confirm")), str(d.get("button") or ""))
                    except NeedConfirm as e:
                        return self.send(409, json.dumps({"error": "Please confirm", "confirm": str(e)}))
                    return self.send(200, json.dumps({"id": jid}))
                if self.path == "/api/term-kill":
                    term_check(key)
                    return self.send(200, json.dumps({"ok": kill_job(str(d.get("id") or ""))}))
            if self.path == "/api/screen/config":
                term_check(unlock_key(self.token()))
                SCREEN_STATE["mse_failed_until"] = 0.0
                saved, warnings = save_screen_cfg(d, apply_sys=True)
                if d.get("restart_stream"):
                    SCREEN_STATE["note"] = ""
                    SCREEN_STATE["last_err"] = ""
                    SCREEN_STATE["neg_size"] = ""
                    SCREEN_STATE["neg_fps"] = 0
                    SCREEN_STATE["neg_bps"] = 0
                    stop_screen_stream(bump_gen=True)
                return self.send(200, json.dumps({"ok": True, "config": saved, "warnings": warnings}))
            if self.path == "/api/screen/snapshot":
                return self.send(200, json.dumps(api_screen_snapshot(unlock_key(self.token()))))
            if self.path == "/api/screen/delete-capture":
                term_check(unlock_key(self.token()))
                name = os.path.basename(str(d.get("name") or ""))
                rec = next((it for it in api_screen_recordings()["items"] if it["name"] == name), None)
                if not rec:
                    return self.err(404, "Capture not found")
                os.remove(rec["path"])
                return self.send(200, json.dumps({"ok": True}))
            if self.path == "/api/screen/stop":
                stop_screen_stream(bump_gen=True, target_cg=d.get("cg"))
                return self.send(200, json.dumps({"ok": True}))
            if self.path == "/api/screen/adb":
                term_check(unlock_key(self.token()))
                return self.send(200, json.dumps(_set_adb_tcp(bool(d.get("enable", True)), 5555)))
            if self.path == "/api/screen/input":
                return self.send(200, json.dumps(screen_input(unlock_key(self.token()), d)))
            if self.path == "/api/log-clear":
                try:
                    os.remove(ACT_FILE)
                except OSError:
                    pass
                audit("the log was cleared", "system", "warn")
                return self.send(200, json.dumps({"ok": True}))
            if self.path == "/api/service":
                det = control_service(str(d.get("id") or ""), str(d.get("act") or ""))
                return self.send(200, json.dumps({"ok": True, "detail": det, "services": services()}))
            if self.path == "/api/wakelock":
                res = set_wakelock(bool(d.get("on")))
                return self.send(200, json.dumps({"ok": True, **res}))
            if self.path == "/api/watchdog":
                if d.get("on"):
                    try:
                        os.remove(WD_OFF_FILE)
                    except OSError:
                        pass
                    event("watchdog turned on")
                else:
                    write_atomic(WD_OFF_FILE, "paused\n")
                    event("watchdog paused")
                return self.send(200, json.dumps({"ok": True, "on": not os.path.exists(WD_OFF_FILE)}))
            if self.path in ("/api/password", "/api/account"):
                if not check_login(cfg()["user"], d.get("current", "")):
                    note_fail(ip)
                    return self.err(400, "The current password is wrong")
                warns = set_main_account(str(d.get("current", "")), str(d.get("username") or "") or None,
                                         str(d.get("new") or "") or None)
                sess_clear()               # everyone has to sign in again with the new password
                return self.send(200, json.dumps({"ok": True, "warning": " ".join(warns)}),
                                 extra=[("Set-Cookie", "%s=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0" % COOKIE)])
            if self.path == "/api/save":
                warns, shares = set_user(d.get("name", ""), d.get("password", ""), d.get("folders", []),
                                         d.get("web", "auto"))
                return self.send(200, json.dumps({"ok": True, "shares": shares, "warning": " ".join(warns), "web_backend": fb_backend()}))
            if self.path == "/api/toggle":
                return self.send(200, json.dumps({"ok": True, "warning": " ".join(
                    toggle_user(d.get("name", ""), d.get("disabled")))}))
            if self.path == "/api/delete":
                return self.send(200, json.dumps({"ok": True, "warning": " ".join(del_user(d.get("name", "")))}))
            if self.path == "/api/kick":
                return self.send(200, json.dumps(api_kick(int(d.get("pid", 0)))))
            if self.path == "/api/web-signout":
                return self.send(200, json.dumps(web_signout()))
            if self.path == "/api/web-sync":
                be = fb_backend()
                if d.get("enable"):
                    try:
                        os.remove(WEBOFF_FILE)
                    except OSError:
                        pass
                notes = []
                if os.path.exists(WEBOFF_FILE):
                    notes.append("Extra web logins are currently switched off -- tap Re-enable & sync or run: smb web on.")
                users = load_db()
                if be == "quantum":
                    qb_reload(notes, force=bool(d.get("enable")))
                elif be == "miniserve":
                    ms_reload(notes, force=bool(d.get("enable")))
                elif be == "filebrowser":
                    for name in sorted(users, key=str.lower):
                        notes.extend(web_warn(fb_apply, name, users[name], None))
                else:
                    return self.err(400, "No supported web backend active")
                audit("synced %d extra user(s) to %s" % (len(users), be), "web")
                return self.send(200, json.dumps({"ok": True, "backend": be, "count": len(users), "warning": " ".join(notes)}))
            if self.path == "/api/movies-scan":
                return self.send(200, json.dumps(api_movies_scan(d.get("folder"))))
            if self.path == "/api/movies-convert":
                return self.send(200, json.dumps(api_movies_convert(d.get("paths"), d.get("quality", "highest"))))
            if self.path == "/api/movies-stop":
                return self.send(200, json.dumps(api_movies_stop()))
            if self.path == "/api/subs/config":
                return self.send(200, json.dumps(api_subs_config_save(d)))
            if self.path == "/api/subs/search":
                return self.send(200, json.dumps(api_subs_search(d)))
            if self.path == "/api/subs/download":
                return self.send(200, json.dumps(api_subs_download(d)))
            if self.path == "/api/subs/delete":
                return self.send(200, json.dumps(api_subs_delete(d)))
            if self.path == "/api/subs/set-default":
                return self.send(200, json.dumps(api_subs_set_default(d)))
            if self.path == "/api/subs/fix-names":
                return self.send(200, json.dumps(api_subs_fix_names(d)))
            if self.path == "/api/subs/embed":
                return self.send(200, json.dumps(api_subs_embed(d)))
            if self.path == "/api/subs/quantum-restart":
                return self.send(200, json.dumps(api_subs_quantum_restart()))
        except PermissionError as e:
            return self.err(403, str(e))
        except (ValueError, TypeError) as e:
            return self.err(400, str(e))
        except Exception as e:
            return self.err(500, "%s: %s" % (type(e).__name__, e))
        self.err(404, "not found")


# ---------------------------------------------------------------- command line (used by the smb script)

def opt(args, flag, default=""):
    return args[args.index(flag) + 1] if flag in args else default


def main():
    _unlimit_fsize()
    a = sys.argv[1:]
    cmd = a[0] if a else "serve"
    if cmd == "init":
        pw = sys.stdin.readline().rstrip("\n")
        fb_pass = sys.stdin.readline().rstrip("\n")
        saved_user = ""
        saved_pw = ""
        try:
            if os.path.isfile(MAIN_USER_FILE):
                saved_user = open(MAIN_USER_FILE, "r", encoding="utf-8", errors="ignore").readline().strip()
        except OSError:
            pass
        try:
            if os.path.isfile(MAIN_PASS_FILE):
                saved_pw = open(MAIN_PASS_FILE, "r", encoding="utf-8", errors="ignore").readline().rstrip("\r\n")
        except OSError:
            pass
        init_user = saved_user or opt(a, "--user")
        init_pw = saved_pw or pw
        salt = secrets.token_hex(8)
        c = {"user": init_user, "port": int(opt(a, "--port", "8081")), "conf": opt(a, "--conf"),
             "usermap": opt(a, "--usermap"), "prefix": opt(a, "--prefix"),
             "server_name": opt(a, "--server-name"), "share": opt(a, "--share", "storage"),
             "sd_share": opt(a, "--sd-share", "sdcard"), "fallback_port": int(opt(a, "--fallback-port", "8445")),
             "web_port": int(opt(a, "--web-port", "8080")), "version": opt(a, "--version"), "rev": opt(a, "--rev"),
             "share_path": opt(a, "--share-path", STORAGE + "/emulated/0"),
             "web_root": opt(a, "--web-root", STORAGE), "backend_file": opt(a, "--backend-file"),
             "home": opt(a, "--home"), "fb_bin": opt(a, "--fb-bin"), "fb_db": opt(a, "--fb-db"), "web_dir": opt(a, "--web-dir"),
             "web_log": opt(a, "--web-log"),
             "salt": salt, "hash": pw_hash(init_pw, salt)}
        old = load_json(CFG_FILE, {})
        c["fb_user"] = opt(a, "--fb-user") or old.get("fb_user", "")
        c["fb_pass"] = fb_pass or old.get("fb_pass", "")
        write_atomic(CFG_FILE, json.dumps(c, indent=1), 0o600)
    elif cmd == "render":
        for w in render():
            print(w)
        print("-> %d extra user(s) loaded." % len(load_db()))
    elif cmd == "health":
        print(health_text())
    elif cmd == "set-main-password":
        pw = sys.stdin.readline().rstrip("\n")
        try:
            for w in set_main_password(pw):
                print(w)
        except (ValueError, FBError) as e:
            print("ERROR: %s" % e)
            sys.exit(1)
        print("-> main password changed (SMB, web page, admin page).")
    elif cmd == "web-diag":
        web_diag()
    elif cmd == "movies":
        sys.exit(movies_cli(a[1:]))
    elif cmd == "qb-start":
        pw = sys.stdin.readline().rstrip("\n")
        try:
            for w in qb_boot(a, pw):
                print(w)
        except (FBError, ValueError, OSError) as e:
            print("ERROR: %s" % e)
            sys.exit(1)
    elif cmd == "ms-start":
        pw = sys.stdin.readline().rstrip("\n")
        try:
            for w in ms_boot(a, pw):
                print(w)
        except (FBError, ValueError, OSError) as e:
            print("ERROR: %s" % e)
            sys.exit(1)
    elif cmd == "web-sync" and fb_backend() == "quantum":
        notes = []
        try:
            qb_reload(notes)
        except FBError as e:
            notes.append("Web page: %s" % e)
        for w in notes:
            print(w)
        print("-> web page logins checked for %d extra user(s)." % len(load_db()))
    elif cmd == "web-sync" and fb_backend() == "miniserve":
        notes = []
        try:
            ms_reload(notes)
        except FBError as e:
            notes.append("Web page: %s" % e)
        for w in notes:
            print(w)
        print("-> web page logins synced for %d extra user(s)." % len(load_db()))
    elif cmd == "web-sync":
        users = load_db()
        for name in sorted(users, key=str.lower):
            for w in web_warn(fb_apply, name, users[name], None):
                print(w)
        print("-> web page logins checked for %d extra user(s)." % len(users))
    elif cmd == "web":
        if len(a) > 1 and a[1] == "off":
            write_atomic(WEBOFF_FILE, "web logins of the extra users are switched off\n")
            for name in sorted(load_db(), key=str.lower):
                for w in web_warn(fb_remove, name):
                    print(w)
            print("-> extra web logins are SWITCHED OFF")
        else:
            try:
                os.remove(WEBOFF_FILE)
            except OSError:
                pass
            be = fb_backend()
            if be == "quantum":
                notes = []
                try:
                    qb_reload(notes)
                except FBError as e:
                    notes.append("Web page: %s" % e)
                for w in notes:
                    print(w)
            elif be == "miniserve":
                notes = []
                try:
                    ms_reload(notes)
                except FBError as e:
                    notes.append("Web page: %s" % e)
                for w in notes:
                    print(w)
            else:
                users = load_db()
                for name in sorted(users, key=str.lower):
                    for w in web_warn(fb_apply, name, users[name], None):
                        print(w)
            print("-> extra web logins are on")
    elif cmd == "mode":
        try:
            set_mode(a[1])
        except (ValueError, IndexError) as e:
            print("ERROR: %s" % e)
            sys.exit(1)
        for w in apply_changes():
            print(w)
        print("-> protection method: %s" % get_mode())
    elif cmd == "lockdown":
        if len(a) > 1 and a[1] == "on":
            write_atomic(LOCK_FILE, "the safety check found that extra users could open the main shares\n")
        else:
            try:
                os.remove(LOCK_FILE)
            except OSError:
                pass
        for w in apply_changes():
            print(w)
        print("-> extra users are %s" % ("SWITCHED OFF" if lockdown_reason() else "on"))
    elif cmd == "list":
        users = load_db()
        if lockdown_reason():
            print("   !! EXTRA USERS ARE SWITCHED OFF: %s" % lockdown_reason())
        for name in sorted(users, key=str.lower):
            print("%s%s   (password slot: %s)   web page: %s" % (
                name, "  [DISABLED]" if users[name].get("disabled") else "", users[name]["acct"],
                {"none": "no access", "ro": "read only", "rw": "read & write"}[web_kind(users[name])]))
            for f in users[name].get("folders", []):
                print("     %s  [%s]" % (f["path"], "read/write" if f.get("rw") else "read-only"))
            if not users[name].get("folders"):
                print("     (no folders yet)")
        if not users:
            print("   (no extra users yet -- add them on the admin page)")
    elif cmd == "users-json":
        c = cfg()
        try:
            sd = sd_paths()
        except OSError:
            sd = []
        u = api_users()
        print(json.dumps({
            "main": c.get("user", ""),
            "smb_port": smb_port() or int(c.get("fallback_port", 8445)),
            "web_port": int(c.get("web_port", 8080)),
            "web_backend": fb_backend(),
            "web_off": os.path.exists(WEBOFF_FILE),
            "lockdown": lockdown_reason(),
            "internal": _best_internal_dir(),
            "sd": sd,
            "users": u["users"],
        }))
    elif cmd == "user-ls":
        target = a[1] if len(a) > 1 else STORAGE
        print(json.dumps(api_ls({"path": [target]})))
    elif cmd == "user-toggle":
        as_json = "--json" in a
        pos = [x for x in a[1:] if x != "--json"]
        if len(pos) < 2:
            if as_json:
                print(json.dumps({"ok": False, "error": "Usage: user-toggle NAME on|off"}))
            else:
                print("ERROR: Usage: user-toggle NAME on|off")
            sys.exit(1)
        disabled = pos[1].lower() in ("off", "disable", "disabled", "true", "1")
        try:
            warns = toggle_user(pos[0], disabled)
        except ValueError as e:
            if as_json:
                print(json.dumps({"ok": False, "error": str(e)}))
            else:
                print("ERROR: %s" % e)
            sys.exit(1)
        if as_json:
            print(json.dumps({"ok": True, "disabled": disabled, "warning": " ".join(warns)}))
        else:
            for w in warns:
                print(w)
    elif cmd == "user-set":
        as_json = "--json" in a
        folders = []
        for i, x in enumerate(a):
            if x == "--folder" and i + 1 < len(a):
                p = a[i + 1]
                rw = p.endswith(":rw")
                folders.append({"path": p[:-3] if rw else p, "rw": rw})
        pw = sys.stdin.readline().rstrip("\n")
        try:
            warns, shares = set_user(a[1], pw, folders, opt(a, "--web", "auto"))
        except ValueError as e:
            if as_json:
                print(json.dumps({"ok": False, "error": str(e)}))
            else:
                print("ERROR: %s" % e)
            sys.exit(1)
        if as_json:
            print(json.dumps({"ok": True, "shares": shares, "warning": " ".join(warns), "web_backend": fb_backend()}))
        else:
            for s in shares:
                print("share: " + s)
            for w in warns:
                print(w)
    elif cmd == "user-del":
        as_json = "--json" in a
        try:
            warns = del_user(a[1])
        except ValueError as e:
            if as_json:
                print(json.dumps({"ok": False, "error": str(e)}))
            else:
                print("ERROR: %s" % e)
            sys.exit(1)
        if as_json:
            print(json.dumps({"ok": True, "warning": " ".join(warns)}))
        else:
            for w in warns:
                print(w)
    elif cmd == "serve":
        c = cfg()
        with open(PID_FILE, "w") as f:
            f.write(str(os.getpid()))
        CTX.ip = "server"
        audit("user admin page started on port %d" % c["port"], "system")
        sess_load()
        threading.Thread(target=watchdog_loop, daemon=True).start()
        class ThreadedHTTP(ThreadingHTTPServer):
            daemon_threads = True
            allow_reuse_address = True
            request_queue_size = 32
        ThreadedHTTP(("0.0.0.0", c["port"]), H).serve_forever()
    else:
        sys.exit("unknown command: " + cmd)


if __name__ == "__main__":
    main()
PYEOF
    chmod 644 "$ADMIN_PY"
}

ensure_python() {
    local pybin
    pybin=$(tool_bin python3 2>/dev/null || true)
    [ -n "$pybin" ] && [ -x "$pybin" ] && ! is_host_shim "$pybin" && return 0
    log "-> Installing Python (needed for the user admin page)..."
    pkg_install python || return 1
    pybin=$(tool_bin python3 2>/dev/null || true)
    [ -n "$pybin" ] && [ -x "$pybin" ] && ! is_host_shim "$pybin" || { log "ERROR: Python didn't install."; return 1; }
}

# run the admin program as root
admin_cmd() {
    local pybin
    pybin=$(tool_bin python3)
    as_root "$LDP $ADMIN_ENV $(shq "$pybin") $(shq "$ADMIN_PY") $*"
}

admin_ready() {
    local pybin
    pybin=$(tool_bin python3 2>/dev/null || true)
    [ -n "$pybin" ] && [ -x "$pybin" ] && ! is_host_shim "$pybin" && [ -f "$ADMIN_PY" ] && as_root "test -f $ADMIN_DIR/admin.json"
}

# gives the admin page the same login as everything else (password goes in via stdin)
admin_init() {
    local out pybin
    pybin=$(tool_bin python3)
    out=$(as_root "printf '%s\n%s\n' $(shq "$SMB_PASS") $(shq "$FB_API_PASS") | $LDP $ADMIN_ENV $(shq "$pybin") $(shq "$ADMIN_PY") init --fb-user $(shq "$FB_API_USER") --web-root $(shq "$WEB_ROOT") --backend-file $(shq "$WEB_DIR/backend") --home $(shq "$HOME") --fb-bin $(shq "$PREFIX/bin/filebrowser") --fb-db $(shq "$FB_DB") --web-dir $(shq "$WEB_DIR") --web-log $(shq "$WEB_LOG") --user $(shq "$SMB_USER") --port $ADMIN_PORT --conf $(shq "$CONF") --usermap $(shq "$USERMAP") --prefix $(shq "$PREFIX") --server-name $(shq "$SERVER_NAME") --share $(shq "$SHARE_NAME") --sd-share $(shq "$SDCARD_SHARE") --fallback-port $FALLBACK_PORT --web-port $WEB_PORT --share-path $(shq "$SHARE_PATH") --version v64 --rev 6400" 2>&1)
    if [ $? -ne 0 ]; then
        log "ERROR: couldn't set up the admin page login:"
        echo "$out" | sed 's/^/     /'
        return 1
    fi
}

stop_admin() {
    local i apid qdir
    qdir=$(shq "$ADMIN_DIR")
    if [ -d "$ADMIN_DIR" ]; then
        apid=$(as_root "cat $qdir/admin.pid 2>/dev/null" 2>/dev/null | tr -dc '0-9')
        as_root "touch $qdir/stop" >/dev/null 2>&1
    fi
    as_root "pkill -f '[a]30s-adminloop'; pkill -f '[s]mbadmin.py serve'" >/dev/null 2>&1
    [ -n "$apid" ] && as_root "kill $apid 2>/dev/null" >/dev/null 2>&1
    for i in 1 2 3 4 5; do
        port_listening "$ADMIN_PORT" || break
        sleep 1
    done
    as_root "pkill -9 -f '[s]mbadmin.py serve'" >/dev/null 2>&1
    [ -n "$apid" ] && as_root "kill -9 $apid 2>/dev/null" >/dev/null 2>&1
    as_root "rm -f $qdir/admin.pid" >/dev/null 2>&1
    sleep 0.5
    ! port_listening "$ADMIN_PORT"
}

wait_admin() {
    local i
    for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
        port_listening "$ADMIN_PORT" && return 0
        sleep 1
    done
    log "ERROR: the user admin page didn't start. Its log says:"
    as_root "tail -n 15 $(shq "$ADMIN_LOG")" 2>&1 | sed 's/^/     /'
    stop_admin >/dev/null 2>&1
    return 1
}

start_admin() {
    local do_sync="${1:-no}" out qdir qlog qpy qpybin launcher
    mk "$WEB_DIR" "$ADMIN_DIR" "$PREFIX/tmp"
    echo "== Setting up the user admin page =="
    if ! ensure_python; then
        log "ERROR: Python isn't available, so the user admin page can't run (SMB and the web page are not affected)."
        return 1
    fi
    write_admin_app
    svc_clear_stopped admin
    if ! stop_admin; then
        log "ERROR: something else is using port $ADMIN_PORT. Change ADMIN_PORT at the top of the script."
        return 1
    fi
    admin_init || return 1
    out=$(admin_cmd render 2>&1)
    [ -n "$out" ] && echo "$out" | sed 's/^/   /'
    if [ "$do_sync" = "sync" ]; then
        out=$(admin_cmd web-sync 2>&1)
        [ -n "$out" ] && echo "$out" | sed 's/^/   /'
    fi
    log "-> Starting the user admin page..."
    local pybin_raw
    pybin_raw=$(tool_bin python3)
    qdir=$(shq "$ADMIN_DIR"); qlog=$(shq "$ADMIN_LOG"); qpy=$(shq "$ADMIN_PY"); qpybin=$(shq "$pybin_raw")
    if [ -n "$NOHUP" ] && [ -x "$NOHUP" ] && ! is_host_shim "$NOHUP"; then
        launcher="$(shq "$NOHUP")"
    else
        launcher=""
    fi
    # run it under a detached session loop so callers never hang on inherited stdout/stderr pipes
    as_root "rm -f $qdir/stop $qdir/admin.pid; : > $qlog"
    local setsid_bin=""
    setsid_bin=$(command -v setsid 2>/dev/null || true)
    if [ -n "$setsid_bin" ] && [ -x "$setsid_bin" ]; then
        as_root "ulimit -f unlimited 2>/dev/null || true; $LDP $ADMIN_ENV $(shq "$setsid_bin") sh -c 'trap \"\" HUP; ulimit -f unlimited 2>/dev/null || true; while [ ! -e $qdir/stop ]; do $qpybin $qpy serve >> $qlog 2>&1; sleep 3; done' a30s-adminloop > /dev/null 2>&1 < /dev/null &"
    elif [ -n "$launcher" ]; then
        as_root "ulimit -f unlimited 2>/dev/null || true; $LDP $ADMIN_ENV $launcher sh -c 'ulimit -f unlimited 2>/dev/null || true; while [ ! -e $qdir/stop ]; do $qpybin $qpy serve >> $qlog 2>&1; sleep 3; done' a30s-adminloop > /dev/null 2>&1 < /dev/null &"
    else
        as_root "ulimit -f unlimited 2>/dev/null || true; $LDP $ADMIN_ENV sh -c 'trap \"\" HUP; ulimit -f unlimited 2>/dev/null || true; while [ ! -e $qdir/stop ]; do $qpybin $qpy serve >> $qlog 2>&1; sleep 3; done' a30s-adminloop > /dev/null 2>&1 < /dev/null &"
    fi
    wait_admin || return 1
    log "-> User admin page is up on port $ADMIN_PORT (login: $SMB_USER)."
}

cmd_admin() {
    local sub="${1:-restart}" addr out
    case "$sub" in
        start|restart)
            check_login_text || return 1
            check_root || return 1
            start_admin no || return 1
            grep -q "^include = $ADMIN_INC" "$CONF" 2>/dev/null \
                || echo "NOTE: smb.conf is from an older version -- run: smb smb restart   (once) so the extra users' shares load."
            addr=$(get_ip)
            echo
            echo "User admin:  http://${addr:-<phone-ip>}:$ADMIN_PORT   (login: $SMB_USER, same password)"
            ;;
        stop)
            check_root || return 1
            svc_mark_stopped admin
            if stop_admin; then echo "User admin page stopped."; else echo "ERROR: something still answers on port $ADMIN_PORT."; return 1; fi
            ;;
        sync)
            check_root || return 1
            admin_ready || { echo "The user admin isn't set up yet -- run: smb admin start"; return 1; }
            out=$(admin_cmd render 2>&1); [ -n "$out" ] && echo "$out"
            out=$(admin_cmd web-sync 2>&1); [ -n "$out" ] && echo "$out"
            ;;
        status)
            echo "== User admin page =="
            if port_listening "$ADMIN_PORT"; then
                addr=$(get_ip)
                echo "   UP on port $ADMIN_PORT  (http://${addr:-127.0.0.1}:$ADMIN_PORT)"
            elif svc_is_stopped admin; then
                echo "   STOPPED intentionally (start with: smb admin start)"
            else
                echo "   DOWN (start with: smb admin start)"
                return 1
            fi
            ;;
        *)
            echo "Use: smb admin [start|stop|restart|status|sync]"
            return 1
            ;;
    esac
}

cmd_users() {
    admin_ready || { echo "The user admin isn't set up yet -- run: smb start"; return 1; }
    if [ "${1:-list}" = "json" ]; then
        admin_cmd users-json
    else
        admin_cmd list
    fi
}

test_admin_page() {
    local code
    port_listening "$ADMIN_PORT" || { echo "FAIL  the user admin page isn't running -- run: smb admin   (smb logs admin)"; return 1; }
    curl_works || { echo "??    curl isn't working -- can't test the admin page login"; return 1; }
    code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' -u "$SMB_USER:$SMB_PASS" "http://127.0.0.1:$ADMIN_PORT/api/users")
    if [ "$code" != 200 ]; then
        echo "FAIL  user admin page: login gave HTTP $code (expected 200) -- smb logs admin"
        return 1
    fi
    echo "PASS  user admin page: logging in as $SMB_USER works"
    code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' "http://127.0.0.1:$ADMIN_PORT/api/users")
    if [ "$code" = 401 ]; then
        echo "PASS  user admin page: anonymous access is refused"
    else
        echo "FAIL  user admin page: anonymous access gave HTTP $code (expected 401)"
        return 1
    fi
}

# smbc SHARE USER PASSWORD  -> output of "ls" on that share (exit status = smbclient's)
smbc() {
    local sc_bin
    sc_bin=$(tool_bin smbclient)
    as_root "$LDP $(shq "$sc_bin") -s /dev/null //127.0.0.1/$1 -p $PORT_UNDER_TEST -U '$2%$3' -c ls" 2>&1
}

# refused RC OUTPUT -> true if smbclient was turned away with an NT_STATUS error
refused() { [ "$1" -ne 0 ] && echo "$2" | grep -q NT_STATUS; }

# One round of isolation checks using the two throw-away users. Fills ISO_OUT with PASS/FAIL lines;
# returns 1 if anything failed.
iso_checks() {
    local out rc s ok=0
    ISO_OUT=""
    out=$(smbc "$T1SHARE" zz_test "$TP1"); rc=$?
    if [ $rc -eq 0 ] && echo "$out" | grep -q hello.txt; then
        ISO_OUT+="PASS  an extra user can open the folder it was given"$'\n'
    else
        ok=1; ISO_OUT+="FAIL  an extra user could NOT open its own folder: $(echo "$out" | tail -1)"$'\n'
    fi
    for s in "$SHARE_NAME" $(sdcard_in_conf && echo "$SDCARD_SHARE"); do
        out=$(smbc "$s" zz_test "$TP1"); rc=$?
        if refused $rc "$out"; then
            ISO_OUT+="PASS  an extra user is kept out of the $s share"$'\n'
        else
            ok=1; ISO_OUT+="FAIL  an extra user CAN open the $s share (it should be refused)"$'\n'
        fi
    done
    out=$(smbc "$T1SHARE" zz_test2 "$TP2"); rc=$?
    if refused $rc "$out"; then
        ISO_OUT+="PASS  an extra user is kept out of another extra user's folder"$'\n'
    else
        ok=1; ISO_OUT+="FAIL  an extra user CAN open another extra user's folder (it should be refused)"$'\n'
    fi
    out=$(smbc "$SHARE_NAME" zz_test "wrong$TP1"); rc=$?
    if refused $rc "$out"; then
        ISO_OUT+="PASS  an extra user with a wrong password is refused"$'\n'
    else
        ok=1; ISO_OUT+="FAIL  a wrong password was accepted for an extra user"$'\n'
    fi
    for s in "$SHARE_NAME" $(sdcard_in_conf && echo "$SDCARD_SHARE"); do
        out=$(smbc "$s" "$SMB_USER" "$SMB_PASS"); rc=$?
        if [ $rc -eq 0 ]; then
            ISO_OUT+="PASS  $SMB_USER still opens the $s share"$'\n'
        else
            ok=1; ISO_OUT+="FAIL  $SMB_USER can no longer open the $s share: $(echo "$out" | tail -1)"$'\n'
        fi
    done
    return $ok
}

# The web page (File Browser) side of the same checks, with the two throw-away users:
# zz_test has READ-ONLY web access to its one folder, zz_test2 has READ & WRITE. Prints PASS/FAIL lines.
# If anything is wrong the extra users' web logins are switched off (the main user's web login is not touched).
web_checks() {
    local base="http://127.0.0.1:$WEB_PORT" t1 t2 out code ok=0 sec_bad=0 j='Content-Type: application/json' be
    be=$(web_backend)
    [ "$be" = quantum ] && { echo "??    the web page is FileBrowser Quantum -- its extra logins are built by the admin page and not probed by this test"; return 0; }
    port_listening "$WEB_PORT" && curl_works || { echo "??    the web page isn't answering -- skipped the web login check"; return 0; }
    if [ "$be" = miniserve ]; then
        echo "??    miniserve shares one root folder across logins; checking extra user Basic Auth..."
        admin_cmd web-sync >/dev/null 2>&1 || true
        sleep 1
        code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' -u "zz_test:$TP1" "$base/")
        if [ "$code" = 200 ]; then
            echo "PASS  web page (miniserve): extra user logs in with its own password"
            return 0
        fi
        echo "FAIL  web page (miniserve): extra user login returned HTTP $code"
        return 1
    fi
    [ "$be" = filebrowser ] || { echo "??    the web page isn't File Browser, Quantum, or miniserve -- extra users have no web login"; return 0; }
    t1=$(curl -s -m 8 -X POST -H "$j" -d "{\"username\":\"zz_test\",\"password\":\"$TP1\"}" "$base/api/login" | tr -d '"\r\n ')
    t2=$(curl -s -m 8 -X POST -H "$j" -d "{\"username\":\"zz_test2\",\"password\":\"$TP2\"}" "$base/api/login" | tr -d '"\r\n ')
    case "$t1$t2" in
        eyJ*eyJ*) ;;
        *)
           # Re-run web-sync once and retry login in case File Browser reloaded slowly.
           admin_cmd web-sync >/dev/null 2>&1 || true
           sleep 1
           t1=$(curl -s -m 8 -X POST -H "$j" -d "{\"username\":\"zz_test\",\"password\":\"$TP1\"}" "$base/api/login" | tr -d '"\r\n ')
           t2=$(curl -s -m 8 -X POST -H "$j" -d "{\"username\":\"zz_test2\",\"password\":\"$TP2\"}" "$base/api/login" | tr -d '"\r\n ')
           case "$t1$t2" in
               eyJ*eyJ*) ;;
               *) echo "FAIL  web page: an extra user can't log in (the same password as SMB)"
                  printf '%s\n%s\n' "$W1" "$W2" | grep '^Web page:' | sed 's/^/        /'
                  echo "      what the web page answers:"
                  admin_cmd web-diag 2>&1 | sed 's/^/        /'
                  return 1 ;;
           esac ;;
    esac
    echo "PASS  web page: extra users log in with their own password"
    out=$(curl -s -m 8 -H "X-Auth: $t1" "$base/api/resources/")
    if echo "$out" | grep -q hello.txt && ! echo "$out" | grep -q '"Android"'; then
        echo "PASS  web page: an extra user sees only the folder it was given"
    else
        ok=1; echo "FAIL  web page: an extra user's view is wrong (it should show only its own folder)"
        echo "$out" | grep -q '"Android"' && sec_bad=1
    fi
    out=$(curl -s -m 8 -H "X-Auth: $t1" --path-as-is "$base/api/resources/../")
    if echo "$out" | grep -q '"Android"'; then ok=1; sec_bad=1; echo "FAIL  web page: an extra user can climb out of its folder"; fi
    code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' -X POST -H "X-Auth: $t1" -d x "$base/api/resources/zz_probe.txt")
    if [ "$code" = 403 ]; then
        echo "PASS  web page: read-only is enforced"
    else
        ok=1; sec_bad=1; echo "FAIL  web page: a read-only extra user could write (HTTP $code)"
        as_root "rm -f '$SHARE_PATH/.a30s-smbtest1/zz_probe.txt'" >/dev/null 2>&1
    fi
    code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' -X POST -H "X-Auth: $t2" -d x "$base/api/resources/zz_probe.txt")
    if [ "$code" = 200 ] || [ "$code" = 201 ] || [ "$code" = 204 ]; then
        echo "PASS  web page: read & write is enforced too"
        curl -s -m 8 -o /dev/null -X DELETE -H "X-Auth: $t2" "$base/api/resources/zz_probe.txt"
    else
        ok=1; echo "FAIL  web page: a read & write extra user couldn't write (HTTP $code)"
    fi
    if [ $ok -ne 0 ]; then
        echo "      what the web page answers:"
        admin_cmd web-diag 2>&1 | sed 's/^/        /'
        if [ $sec_bad -ne 0 ]; then
            admin_cmd web off >/dev/null 2>&1
            echo "      -> the extra users' web logins are SWITCHED OFF for safety (SMB is not affected). Send this output so it can be fixed."
        else
            echo "      -> extra web logins were kept ON (no isolation hole found). Run: smb logs web"
        fi
        return 1
    fi
    return 0
}

# Makes two throw-away extra users, each limited to its own hidden folder, and checks that each can open
# its folder but nothing else, and that the main user still opens everything. It tries the ways of protecting the main
# shares one by one and keeps the first that passes. If none passes, the extra users are SWITCHED OFF
# (nobody but the main user can log in) instead of leaving a hole open. Cleans up after itself.
test_users() {
    local port=$1 m out chosen="" first="" tdir1 tdir2 sc_bin pybin
    PORT_UNDER_TEST=$port
    sc_bin=$(tool_bin smbclient 2>/dev/null || true)
    [ -n "$sc_bin" ] && [ -x "$sc_bin" ] && ! is_host_shim "$sc_bin" || return 0
    if ! admin_ready; then
        echo "??    the user admin isn't set up (run: smb start) -- skipped the extra-user check"
        return 0
    fi
    pybin=$(tool_bin python3)
    admin_cmd lockdown off >/dev/null 2>&1       # judge the current setup afresh
    admin_cmd web on >/dev/null 2>&1
    TP1=$(tr -dc 'a-z0-9' </dev/urandom | head -c 14)
    TP2=$(tr -dc 'a-z0-9' </dev/urandom | head -c 14)
    tdir1="$SHARE_PATH/.a30s-smbtest1"
    tdir2="$SHARE_PATH/.a30s-smbtest2"
    admin_cmd user-del zz_test >/dev/null 2>&1
    admin_cmd user-del zz_test2 >/dev/null 2>&1
    as_root "rm -rf '$tdir1' '$tdir2'; mkdir -p '$tdir1' '$tdir2' && echo ok > '$tdir1/hello.txt' && echo ok > '$tdir2/hello.txt'" >/dev/null 2>&1
    out=$(as_root "printf '%s\n' '$TP1' | $LDP $ADMIN_ENV $(shq "$pybin") $(shq "$ADMIN_PY") user-set zz_test --folder '$tdir1' --web ro" 2>&1)
    T1SHARE=$(echo "$out" | sed -n 's/^share: //p' | head -n1)
    W1=$(echo "$out" | grep -v '^share: ')
    out=$(as_root "printf '%s\n' '$TP2' | $LDP $ADMIN_ENV $(shq "$pybin") $(shq "$ADMIN_PY") user-set zz_test2 --folder '$tdir2' --web rw" 2>&1)
    T2SHARE=$(echo "$out" | sed -n 's/^share: //p' | head -n1)
    W2=$(echo "$out" | grep -v '^share: ')
    if [ -z "$T1SHARE" ] || [ -z "$T2SHARE" ]; then
        echo "FAIL  couldn't create the test extra users:"
        echo "$out" | tail -4 | sed 's/^/        /'
        admin_cmd user-del zz_test >/dev/null 2>&1; admin_cmd user-del zz_test2 >/dev/null 2>&1
        as_root "rm -rf '$tdir1' '$tdir2'" >/dev/null 2>&1
        return 1
    fi

    for m in path lists denylist; do
        admin_cmd mode $m >/dev/null 2>&1
        sleep 2
        if iso_checks; then chosen=$m; break; fi
        [ -z "$first" ] && first=$ISO_OUT
        echo "-> protection method '$m' did not pass the check, trying the next one..."
    done

    if [ -n "$chosen" ]; then
        printf '%s' "$ISO_OUT"
        echo "      (protection method in use: $chosen)"
    else
        printf '%s' "$first"
        admin_cmd lockdown on >/dev/null 2>&1
        echo "FAIL  no protection method kept the extra users out, so the extra users are SWITCHED OFF."
        echo "      Only $SMB_USER can log in now. Nothing is exposed. Send this output so it can be fixed:"
        echo "      smb conf   (and: smb logs admin)"
    fi

    web_checks || { chosen=""; }

    admin_cmd user-del zz_test >/dev/null 2>&1
    admin_cmd user-del zz_test2 >/dev/null 2>&1
    as_root "rm -rf '$tdir1' '$tdir2'" >/dev/null 2>&1
    [ -n "$chosen" ]
}

# Change the main password from Termux (useful if you forgot it and can't sign in to the admin page).
cmd_passwd() {
    local p1 p2 out
    admin_ready || { echo "The user admin isn't set up yet -- run: smb start"; return 1; }
    printf 'New password for %s (6-64 characters: letters, numbers and _ . @ # + = : , -): ' "$SMB_USER"
    read -rs p1; echo
    printf 'Again: '
    read -rs p2; echo
    [ "$p1" = "$p2" ] || { echo "Those two don't match -- nothing changed."; return 1; }
    case "$p1" in
        ""|*[!A-Za-z0-9_.@#+=:,-]*) echo "Only letters, numbers and _ . @ # + = : , - are allowed -- nothing changed."; return 1 ;;
    esac
    if [ ${#p1} -lt 6 ] || [ ${#p1} -gt 64 ]; then echo "It must be 6 to 64 characters -- nothing changed."; return 1; fi
    local pybin
    pybin=$(tool_bin python3)
    out=$(as_root "printf '%s\n' '$p1' | $LDP $ADMIN_ENV $(shq "$pybin") $(shq "$ADMIN_PY") set-main-password" 2>&1)
    if [ $? -ne 0 ]; then echo "$out" | sed 's/^/   /'; return 1; fi
    echo "$out" | sed 's/^/   /'
    echo "Done. You don't need to run smb start. Sign in again on the web pages with the new password."
}

# ---------- starting by itself after a reboot (new in v11) ----------

# Called by the boot script or Android BootCompletedReceiver: waits until storage & network are ready, then starts everything once.
cmd_boot() {
    local i lockdir="$ADMIN_DIR/boot.lock" lockpid
    mk "$ADMIN_DIR" 2>/dev/null || true
    if ! mkdir "$lockdir" 2>/dev/null; then
        lockpid=$(cat "$lockdir/pid" 2>/dev/null | tr -dc '0-9')
        if [ -n "$lockpid" ] && kill -0 "$lockpid" 2>/dev/null; then
            echo "$(date): boot start already in progress (pid=$lockpid)"
            return 0
        fi
        rm -rf "$lockdir" 2>/dev/null || true
        mkdir "$lockdir" 2>/dev/null || true
    fi
    echo "$$" > "$lockdir/pid" 2>/dev/null || true
    trap 'rm -rf "$lockdir" 2>/dev/null || true' EXIT

    if ! is_alpine; then
        command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock 2>/dev/null || true
    fi
    echo "$(date): boot start requested ($(is_alpine && echo Standalone || echo Termux))"
    # Wait until storage is decrypted/mounted after device unlock.
    for i in $(seq 1 180); do
        as_root "test -d '$SHARE_PATH/Android'" && break
        sleep 5
    done
    for i in $(seq 1 24); do
        [ -n "$(get_ip)" ] && break
        sleep 5
    done
    sleep 3
    if active_port >/dev/null && port_listening "$WEB_PORT" && port_listening "$ADMIN_PORT"; then
        echo "$(date): already running -- nothing to do"
        return 0
    fi
    cmd_start
}

cmd_install() {
    local self dest="$PREFIX/bin/smb" tmp
    self=$(readlink -f "$0" 2>/dev/null)
    [ -n "$self" ] || self=$0
    if [ "$self" = "$(readlink -f "$dest" 2>/dev/null)" ]; then
        echo "This is already the installed smb command."
        return 0
    fi
    if [ -x "$PREFIX/bin/bash" ] || [ -x /bin/bash ]; then
        local bash_check="/bin/bash"
        [ -x "$bash_check" ] || bash_check="$PREFIX/bin/bash"
        if ! "$bash_check" -n "$self"; then
            echo "ERROR: script failed syntax check; refusing to install."
            return 1
        fi
    fi
    mkdir -p "$(dirname "$dest")" 2>/dev/null || true
    tmp="${dest}.new.$$"
    [ -f "$dest" ] && cp -f "$dest" "${dest}.bak" 2>/dev/null || true
    if cp "$self" "$tmp" && chmod 755 "$tmp" && mv -f "$tmp" "$dest"; then
        echo "Installed: the  smb  command is now this version (v64, rev 6400)."
    else
        rm -f "$tmp" 2>/dev/null || true
        echo "ERROR: couldn't copy the script to $dest"
        return 1
    fi
}

termux_boot_app() { as_root "pm list packages com.termux.boot 2>/dev/null" | grep -q 'com.termux.boot'; }

autostart_remove() {
    rm -f "$BOOT_TERMUX"
    as_root "rm -f $BOOT_MAGISK $BOOT_ROOTSMB" >/dev/null 2>&1
}

autostart_termux() {
    mkdir -p "$(dirname "$BOOT_TERMUX")"
    cat > "$BOOT_TERMUX" <<EOF
#!$PREFIX/bin/bash
# written by: smb autostart on   (remove it with: smb autostart off)
export PATH="$PREFIX/bin:\$PATH"
exec "$PREFIX/bin/bash" "$PREFIX/bin/smb" boot >> "$BOOT_LOG" 2>&1
EOF
    chmod 755 "$BOOT_TERMUX"
    echo "-> Autostart set up with the Termux:Boot app."
    termux_boot_app || echo "   NOTE: the Termux:Boot app isn't installed yet (free, from F-Droid). Install it and open it ONCE."
}

autostart_magisk() {
    local tmp="$PREFIX/tmp/a30s-boot.sh" dest="$BOOT_MAGISK" run_cmd="\"$PREFIX/bin/bash\" \"$PREFIX/bin/smb\" boot"
    mkdir -p "$PREFIX/tmp"
    if is_alpine; then
        dest="$BOOT_ROOTSMB"
        run_cmd="\"$PREFIX/bin/smb-chroot\" /bin/bash \"$PREFIX/bin/smb\" boot"
    fi
    cat > "$tmp" <<EOF
#!/system/bin/sh
# written by: smb autostart on   (remove it with: smb autostart off)
export PREFIX="$PREFIX" HOME="$HOME" TMPDIR="$PREFIX/tmp"
export PATH="$PREFIX/bin:/system/bin:/system/xbin:/vendor/bin"
(
  until [ "\$(getprop sys.boot_completed)" = "1" ] && [ -d /storage/emulated/0/Android ] && [ -x "$PREFIX/bin/smb" ]; do sleep 5; done
  sleep 3
  exec $run_cmd >> "$BOOT_LOG" 2>&1
) >/dev/null 2>&1 &
EOF
    if as_root "cp '$tmp' $dest && chmod 755 $dest"; then
        echo "-> Autostart set up with root boot script ($dest)."
    else
        echo "ERROR: couldn't write $dest"
        rm -f "$tmp"
        return 1
    fi
    rm -f "$tmp"
}

cmd_autostart() {
    local how=$2
    case "$1" in
        on)
            cmd_install || return 1
            if [ -z "$how" ]; then
                if is_alpine; then
                    how=magisk
                elif termux_boot_app; then
                    how=termux
                elif as_root "test -d /data/adb/service.d"; then
                    how=magisk
                else
                    echo "Autostart needs Magisk/KernelSU /data/adb/service.d or RootSMB App Receiver (already enabled in app)."
                    return 1
                fi
            fi
            autostart_remove
            case "$how" in
                termux) autostart_termux ;;
                magisk)
                    if is_alpine && ! as_root "test -d /data/adb/service.d"; then
                        echo "-> /data/adb/service.d not found; RootSMB's built-in Android Boot Receiver will handle boot auto-start."
                    else
                        autostart_magisk
                    fi
                    ;;
                *) echo "Use: smb autostart on [termux|magisk]"; return 1 ;;
            esac
            echo "   After a reboot, unlock the screen once and servers will start automatically (log: $BOOT_LOG)."
            ;;
        off)
            autostart_remove
            echo "Autostart removed."
            ;;
        *)
            echo "== Autostart =="
            if is_alpine; then
                echo "   RootSMB Boot Receiver: built-in"
            fi
            [ -f "$BOOT_TERMUX" ] && echo "   on, via the Termux:Boot app ($BOOT_TERMUX)"
            as_root "test -f $BOOT_ROOTSMB" && echo "   on, via root service.d script ($BOOT_ROOTSMB)"
            as_root "test -f $BOOT_MAGISK" && echo "   on, via legacy Magisk script ($BOOT_MAGISK)"
            [ -f "$BOOT_TERMUX" ] || as_root "test -f $BOOT_MAGISK || test -f $BOOT_ROOTSMB" || is_alpine || echo "   off -- turn on with: smb autostart on"
            return 0
            ;;
    esac
}

# ---------- commands ----------

ensure_samba_installed() {
    local smbd_bin
    echo "== Checking samba install =="
    smbd_bin=$(tool_bin smbd 2>/dev/null || true)
    if [ -n "$smbd_bin" ] && [ -x "$smbd_bin" ] && ! is_host_shim "$smbd_bin"; then
        echo "-> Samba is already installed."
        return 0
    fi
    echo "-> Installing Samba (the SMB file server -- needs internet, takes a minute)..."
    pkg_install samba
    smbd_bin=$(tool_bin smbd 2>/dev/null || true)
    [ -n "$smbd_bin" ] && [ -x "$smbd_bin" ] && ! is_host_shim "$smbd_bin" && return 0
    echo "ERROR: Samba didn't install, so there's nothing to share with. Check the internet connection and run this again."
    return 1
}

# Sets Active SMB port in ACTIVE_SMB_PORT on success.
start_smb_daemons() {
    local diag nmbd_bin
    ACTIVE_SMB_PORT=""
    echo "== Starting nmbd (LAN name broadcast, best-effort) =="
    nmbd_bin=$(tool_bin nmbd)
    as_root "ulimit -f unlimited 2>/dev/null || true; $LDP $(shq "$nmbd_bin") -D --configfile=$(shq "$CONF")" >/dev/null 2>&1

    echo "== Starting smbd =="
    start_smbd ""
    sleep 1
    if port_listening 445; then
        ACTIVE_SMB_PORT=445
        echo "-> Listening on 445 (default SMB port)."
        return 0
    fi
    echo "-> 445 is blocked on this phone -- using $FALLBACK_PORT instead."
    diag=$(as_root "logcat -b kernel -d 2>/dev/null | grep -iE 'denied.*(bind|capability)' | tail -3" 2>/dev/null)
    [ -n "$diag" ] && { echo "   Android's reason:"; echo "$diag" | sed 's/^/     /'; }
    kill_procs smbd
    sleep 2
    start_smbd "-p $FALLBACK_PORT"
    sleep 1
    if port_listening "$FALLBACK_PORT"; then
        ACTIVE_SMB_PORT=$FALLBACK_PORT
        echo "-> Listening on $FALLBACK_PORT."
        return 0
    fi
    echo "ERROR: smbd didn't start. Run: smb logs"
    return 1
}

# Manage ONLY the SMB server (smbd/nmbd), leaving the web page & admin page untouched.
cmd_smb() {
    local sub="${1:-restart}" out port addr
    case "$sub" in
        start|restart)
            check_login_text || return 1
            check_root || return 1
            mk "$WEB_DIR" "$ADMIN_DIR" "$PREFIX/tmp" 2>/dev/null
            fix_share_path || return 1
            ensure_samba_installed || return 1
            echo "== Writing config =="
            write_config
            svc_clear_stopped smb
            svc_hold smb
            echo "== Stopping any previous SMB server =="
            if ! stop_daemons; then
                svc_unhold smb
                echo "ERROR: something is still answering on 445/$FALLBACK_PORT and won't stop."
                return 1
            fi
            as_root "hostname $(shq "$SERVER_NAME")" >/dev/null 2>&1
            echo "== Setting login =="
            set_login
            if admin_ready; then
                out=$(admin_cmd render 2>&1)
                [ -n "$out" ] && echo "$out" | sed 's/^/   /'
            fi
            start_smb_daemons || { svc_unhold smb; return 1; }
            svc_unhold smb
            port=$ACTIVE_SMB_PORT
            addr=$(get_ip)
            echo
            echo "SMB server is UP on ${addr:-127.0.0.1}:$port  (share: $SHARE_NAME, login: $SMB_USER)"
            ;;
        stop)
            check_root || return 1
            svc_mark_stopped smb
            if stop_daemons; then echo "SMB server stopped."; else echo "ERROR: something still answers on 445/$FALLBACK_PORT."; return 1; fi
            ;;
        status)
            echo "== SMB server =="
            if port=$(active_port); then
                addr=$(get_ip)
                echo "   UP on port $port  (smb://${addr:-127.0.0.1}:$port/$SHARE_NAME)"
            elif svc_is_stopped smb; then
                echo "   STOPPED intentionally (start with: smb smb start)"
            else
                echo "   DOWN (start with: smb smb start)"
                return 1
            fi
            ;;
        *)
            echo "Use: smb smb [start|stop|restart|status]"
            return 1
            ;;
    esac
}

cmd_start() {
    local target="${1:-all}" port out
    case "$target" in
        smb)   cmd_smb start; return $? ;;
        web)   cmd_web start; return $? ;;
        admin) cmd_admin start; return $? ;;
        all|"") ;;
        *)     echo "Use: smb start [all|smb|web|admin]"; return 1 ;;
    esac

    preflight || return 1
    ensure_samba_installed || return 1

    echo "== Writing config =="
    write_config

    svc_clear_stopped all
    svc_hold smb
    svc_hold web

    # stop the admin page first so start_admin installs/reloads the newest smbadmin.py cleanly
    stop_admin >/dev/null 2>&1
    echo "== Stopping any previous server =="
    if ! stop_daemons; then
        svc_unhold smb; svc_unhold web
        echo "ERROR: something is still answering on 445/$FALLBACK_PORT and won't stop."
        echo "   Reboot the phone, then run: smb start"
        return 1
    fi

    as_root "hostname $(shq "$SERVER_NAME")" >/dev/null 2>&1

    echo "== Setting login =="
    set_login

    # the web page is separate from SMB: if it has a problem, SMB still starts
    start_web || echo "ERROR: web page problem (see above) -- SMB will still start."
    svc_unhold web

    # the user admin page is separate too (it also loads the extra users into Samba's files)
    case "$(web_backend)" in
        filebrowser|quantum|miniserve)
            start_admin sync || echo "ERROR: user admin page problem (see above) -- SMB will still start." ;;
        *)
            start_admin no || echo "ERROR: user admin page problem (see above) -- SMB will still start." ;;
    esac

    start_smb_daemons || { svc_unhold smb; return 1; }
    svc_unhold smb
    port=$ACTIVE_SMB_PORT

    echo
    print_connect_info "$port"
    echo
    if ! cmd_test; then
        echo
        echo "== Last log lines (this is where the reason shows up) =="
        cmd_logs 25
    fi
    echo
    finish_up
    echo
    echo "Handy: smb status | smb who | smb smb | smb web | smb admin | smb stop"
}

# ---------- movies that browsers can't play (new in v22): smb movies check|convert|status|stop ----------

ensure_ffmpeg() {
    if (command -v ffmpeg >/dev/null 2>&1 || [ -x /usr/bin/ffmpeg ] || [ -x "$PREFIX/bin/ffmpeg" ]) && \
       (command -v ffprobe >/dev/null 2>&1 || [ -x /usr/bin/ffprobe ] || [ -x "$PREFIX/bin/ffprobe" ]); then
        return 0
    fi
    log "-> Installing ffmpeg (the video tool -- a big download, can take several minutes)..."
    pkg_install ffmpeg || return 1
    (command -v ffprobe >/dev/null 2>&1 || [ -x /usr/bin/ffprobe ] || [ -x "$PREFIX/bin/ffprobe" ]) || { log "ERROR: ffmpeg didn't install."; return 1; }
}

cmd_movies() {
    local sub=${1:-} a qargs=""
    [ $# -gt 0 ] && shift
    case "$sub" in
        check|convert|status|stop|setup) ;;
        *)
            cat <<'MVUSAGE'
Movies that some browsers can't play or segmented HLS playlists (.m3u8 + init0.mp4 / .m4s / .ts). You can also do all of this on the admin page (Movies tab).
  smb movies setup               install the video tool (ffmpeg) once -- needed before check/convert or the Movies tab
  smb movies check [FOLDER]      which movies or HLS folders need conversion, and why (changes nothing)
  smb movies convert [FOLDER]    make a universal MP4 copy next to each one: Movie.mkv -> Movie.web.mp4 (HLS -> FolderName.web.mp4)
                                 (originals/segments untouched; compatible H.264/AAC copies losslessly, re-encodes preserve full resolution)
  smb movies status              how far the conversion is
  smb movies stop                stop it (finished copies are kept; run convert again to carry on)
Options for convert:  --quality highest|balanced  (highest = CRF 16 + 320k audio, default)  --only audio,remux,convert  --dry-run
FOLDER defaults to the Movies folder of the phone's storage; for the SD card use e.g. /storage/XXXX-XXXX/Movies
MVUSAGE
            return 1 ;;
    esac
    check_root || return 1
    if [ "$sub" = setup ]; then
        ensure_ffmpeg || return 1
        echo "-> The movie tools are ready. Open the Movies tab on the admin page, or use:  smb movies check"
        return 0
    fi
    ensure_python || return 1
    case "$sub" in check|convert) ensure_ffmpeg || return 1 ;; esac
    mk "$ADMIN_DIR" 2>/dev/null
    write_admin_app
    for a in "$@"; do qargs="$qargs $(shq "$a")"; done
    local pybin
    pybin=$(tool_bin python3)
    as_root "$LDP $ADMIN_ENV $(shq "$pybin") $(shq "$ADMIN_PY") movies $sub --prefix $(shq "$PREFIX") --default $(shq "$SHARE_PATH/Movies")$qargs"
}

# smb web: starts/stops/restarts ONLY the web page without killing the admin panel or SMB.
cmd_web() {
    local sub="${1:-restart}" rc addr
    case "$sub" in
        start|restart)
            check_login_text || return 1
            check_root || return 1
            mk "$WEB_DIR" "$ADMIN_DIR" "$PREFIX/tmp" 2>/dev/null
            fix_share_path || return 1
            svc_clear_stopped web
            svc_hold web
            start_web; rc=$?
            if [ $rc -eq 0 ] && admin_ready; then
                local wout
                wout=$(admin_init 2>&1) || [ -z "$wout" ] || echo "$wout" | sed 's/^/   /'
                wout=$(admin_cmd web-sync 2>&1)
                [ -n "$wout" ] && echo "$wout" | sed 's/^/   /'
            fi
            svc_unhold web
            if [ $rc -eq 0 ]; then
                addr=$(get_ip)
                echo "Web page:    http://${addr:-<phone-ip>}:$WEB_PORT   (login: $SMB_USER, same password)"
            fi
            return $rc
            ;;
        stop)
            check_root || return 1
            svc_mark_stopped web
            if stop_web; then echo "Web page stopped."; else echo "ERROR: something still answers on port $WEB_PORT."; return 1; fi
            ;;
        status)
            echo "== Web page =="
            if port_listening "$WEB_PORT"; then
                addr=$(get_ip)
                echo "   UP ($(web_backend || echo unknown)) on port $WEB_PORT  (http://${addr:-127.0.0.1}:$WEB_PORT)"
            elif svc_is_stopped web; then
                echo "   STOPPED intentionally (start with: smb web start)"
            else
                echo "   DOWN (start with: smb web start)"
                return 1
            fi
            ;;
        *)
            echo "Use: smb web [start|stop|restart|status]"
            return 1
            ;;
    esac
}

# smb webupdate: fetch the newest FileBrowser Quantum; if that fails keep the one that works (leaves SMB & Admin running)
cmd_webupdate() {
    local rc old_ver new_ver
    check_login_text || return 1
    check_root || return 1
    old_ver=""
    [ -x "$QB_BIN" ] && old_ver=$("$QB_BIN" version 2>/dev/null | head -n1)
    svc_clear_stopped web
    svc_hold web
    stop_web >/dev/null 2>&1
    [ -f "$QB_BIN" ] && mv -f "$QB_BIN" "$QB_BIN.old"
    start_web; rc=$?
    if { [ ! -x "$QB_BIN" ] || { [ "$WEB_SERVER" = quantum ] && [ "$(web_backend)" != quantum ]; }; } && [ -f "$QB_BIN.old" ]; then
        mv -f "$QB_BIN.old" "$QB_BIN"
        echo "-> The update didn't work out: keeping the version you had."
        start_web; rc=$?
    else
        rm -f "$QB_BIN.old"
        new_ver=""
        [ -x "$QB_BIN" ] && new_ver=$("$QB_BIN" version 2>/dev/null | head -n1)
        if [ -n "$new_ver" ]; then
            if [ -n "$old_ver" ] && [ "$old_ver" != "$new_ver" ]; then
                echo "-> FileBrowser Quantum updated: $old_ver -> $new_ver"
            else
                echo "-> FileBrowser Quantum version: $new_ver"
            fi
        fi
    fi
    svc_unhold web
    return $rc
}

cmd_restart() {
    local target="${1:-all}"
    case "$target" in
        smb)    cmd_smb restart ;;
        web)    cmd_web restart ;;
        admin)  cmd_admin restart ;;
        all|"") cmd_start ;;
        *)      echo "Use: smb restart [all|smb|web|admin]"; return 1 ;;
    esac
}

cmd_stop() {
    local target="${1:-all}" rc=0
    case "$target" in
        smb)   cmd_smb stop; return $? ;;
        web)   cmd_web stop; return $? ;;
        admin) cmd_admin stop; return $? ;;
        all|"") ;;
        *)     echo "Use: smb stop [all|smb|web|admin]"; return 1 ;;
    esac
    check_root || return 1
    svc_mark_stopped admin
    svc_mark_stopped web
    svc_mark_stopped smb
    stop_admin >/dev/null 2>&1      # first, so the watchdog can't restart what is being stopped
    if stop_web; then echo "Web page stopped."; else echo "ERROR: something still answers on port $WEB_PORT."; rc=1; fi
    if ! port_listening "$ADMIN_PORT"; then echo "User admin page stopped."; else echo "ERROR: something still answers on port $ADMIN_PORT."; rc=1; fi
    if stop_daemons; then echo "SMB server stopped."; else echo "ERROR: something still answers on 445/$FALLBACK_PORT."; rc=1; fi
    return $rc
}

cmd_status() {
    local port p sd
    echo "== Processes (smbd/nmbd = SMB, fbquantum/filebrowser/miniserve = web page, python3 = user admin page) =="
    as_root '(ps -A 2>/dev/null || ps -ef 2>/dev/null || ps) | grep -E " (smbd|nmbd|fbquantum|filebrowser|miniserve|python3)"' || echo "   none running"
    echo
    echo "== Ports (this phone, TCP) =="
    for p in 445 "$FALLBACK_PORT" "$WEB_PORT" "$ADMIN_PORT"; do
        if port_listening "$p"; then echo "   $p  open"; else echo "   $p  closed"; fi
    done
    echo "   web page program: $(web_backend || true)"
    echo
    echo "== Extra users (the user admin page) =="
    if admin_ready; then
        admin_cmd list 2>&1 | sed 's/^/   /'
    else
        echo "   not set up yet -- run: smb start"
    fi
    cmd_autostart status | sed 's/^/ /'
    echo
    echo "== Health (watchdog on the user admin page) =="
    if admin_ready; then
        admin_cmd health 2>&1
    else
        echo "   not set up yet -- run: smb start"
    fi
    echo
    echo "== SD card =="
    if sd=$(find_sdcard); then
        if sdcard_in_conf; then
            echo "   detected at $sd, shared as $SDCARD_SHARE"
        else
            echo "   detected at $sd, but the server was last started before it was inserted"
            echo "   -> run: smb smb restart   to share it"
        fi
    else
        if sdcard_in_conf; then
            echo "   not detected now (card removed?) -- a share for it still exists from before"
        else
            echo "   none detected"
        fi
    fi
    echo
    echo "== Login entry ($SMB_USER is stored on the root account) =="
    local pdb_bin
    pdb_bin=$(tool_bin pdbedit 2>/dev/null || true)
    if [ -n "$pdb_bin" ] && [ -x "$pdb_bin" ] && ! is_host_shim "$pdb_bin"; then
        as_root "$LDP $(shq "$pdb_bin") -L -s $(shq "$CONF")" 2>&1 | sed 's/^/   /'
    else
        echo "   pdbedit not found"
    fi
    echo
    if port=$(active_port); then
        echo "== Server is UP =="
        print_connect_info "$port"
    else
        echo "== SMB server is DOWN -- run: smb start (or: smb smb start) =="
        return 1
    fi
}

# returns 0 only if logins work AND anonymous is refused (SMB and web page)
cmd_test() {
    local port out ok=0 sc_bin
    port=$(active_port) || { echo "Server isn't running -- run: smb start"; return 1; }
    sc_bin=$(tool_bin smbclient 2>/dev/null || true)
    if [ -z "$sc_bin" ] || [ ! -x "$sc_bin" ] || is_host_shim "$sc_bin"; then
        echo "smbclient isn't installed, so the phone can't test SMB itself."
        echo "Test from another device instead (address: smb status)."
        return 1
    fi
    echo "== Self-test against 127.0.0.1:$port =="

    out=$(as_root "$LDP $(shq "$sc_bin") -s /dev/null //127.0.0.1/$SHARE_NAME -p $port -U '$SMB_USER%$SMB_PASS' -c ls" 2>&1)
    if [ $? -eq 0 ]; then
        echo "PASS  logging in as $SMB_USER works and the $SHARE_NAME share opens"
    else
        ok=1
        echo "FAIL  logging in as $SMB_USER did not work:"
        echo "$out" | tail -3 | sed 's/^/        /'
    fi

    if sdcard_in_conf; then
        out=$(as_root "$LDP $(shq "$sc_bin") -s /dev/null //127.0.0.1/$SDCARD_SHARE -p $port -U '$SMB_USER%$SMB_PASS' -c ls" 2>&1)
        if [ $? -eq 0 ]; then
            echo "PASS  the $SDCARD_SHARE share opens too"
        else
            ok=1
            echo "FAIL  the $SDCARD_SHARE share did not open:"
            echo "$out" | tail -3 | sed 's/^/        /'
        fi
    fi

    out=$(as_root "$LDP $(shq "$sc_bin") -s /dev/null //127.0.0.1/$SHARE_NAME -p $port -N -c ls" 2>&1)
    if [ $? -eq 0 ]; then
        ok=1
        echo "FAIL  anonymous access still works -- an old server is probably still up"
        echo "      -> run: smb stop   then   smb start"
    elif echo "$out" | grep -q NT_STATUS; then
        echo "PASS  anonymous access is refused"
    else
        ok=1
        echo "??    couldn't tell about anonymous access:"
        echo "$out" | tail -2 | sed 's/^/        /'
    fi

    test_users "$port" || ok=1
    test_admin_page || ok=1
    test_web || ok=1
    echo
    if [ $ok -eq 0 ]; then echo "All checks passed."; else echo "Some checks FAILED -- see the FAIL lines above."; fi
    return $ok
}

cmd_who() {
    local st_bin
    st_bin=$(tool_bin smbstatus 2>/dev/null || true)
    if [ -z "$st_bin" ] || [ ! -x "$st_bin" ] || is_host_shim "$st_bin"; then
        echo "smbstatus not found."
        return 1
    fi
    active_port >/dev/null || echo "(server isn't running -- run: smb start)"
    as_root "$LDP $(shq "$st_bin") -b -s $(shq "$CONF")"
}

# smb logs [web|install] [lines]   |   smb logs [lines]
cmd_logs() {
    local file=$LOGFILE n=40
    case "$1" in
        web)     file=$WEB_LOG;     n=${2:-40} ;;
        install) file=$INSTALL_LOG; n=${2:-200} ;;
        admin)   file=$ADMIN_LOG;   n=${2:-40} ;;
        *)       n=${1:-40} ;;
    esac
    if [ -z "$(as_root "ls $file 2>/dev/null")" ]; then
        echo "No log yet ($file) -- run: smb start"
        return 1
    fi
    as_root "tail -n $n $file"
}

cmd_follow() {
    local file=$LOGFILE
    [ "$1" = web ] && file=$WEB_LOG
    [ "$1" = admin ] && file=$ADMIN_LOG
    echo "Watching $file -- Ctrl+C to stop."
    as_root "tail -n 0 -f $file"
}

cmd_conf() {
    echo "--- SMB settings in use (only the non-default ones) ---"
    testparm -s "$CONF" 2>/dev/null
    echo "--- login name mapping ($USERMAP) ---"
    cat "$USERMAP" 2>/dev/null || echo "(missing -- run: smb start)"
    echo "--- web page ---"
    echo "program: $(web_backend || true), port $WEB_PORT, shows $(web_root), login $SMB_USER, log $WEB_LOG"
    echo "--- user admin page ---"
    echo "port $ADMIN_PORT, login $SMB_USER, saved users in $ADMIN_DIR, log $ADMIN_LOG"
    echo "--- extra users' shares ($ADMIN_INC) ---"
    cat "$ADMIN_INC" 2>/dev/null || echo "(none)"
    echo "--- rule inside the main shares ($ADMIN_MAIN_A, $ADMIN_MAIN_S) ---"
    cat "$ADMIN_MAIN_A" "$ADMIN_MAIN_S" 2>/dev/null || echo "(none)"
    echo "--- protection method: $(cat "$ADMIN_DIR/mode" 2>/dev/null || echo path)   switched off: $([ -f "$ADMIN_DIR/lockdown" ] && echo YES || echo no)"
}

cmd_doctor() {
    local uid ip adm_rev adm_pid smb_pid nmb_pid web_pid adb_port wl_state sc_agent
    local int_free sd_path sd_free py_bin py_ver bash_ok tp_bin
    echo "============================================================"
    echo " RootSMB Doctor  (v64 / rev 6400)"
    echo "============================================================"
    uid=$(as_root "id -u" 2>/dev/null | tr -dc '0-9')
    ip=$(get_ip 2>/dev/null || echo "unknown")
    echo "  Root UID       : ${uid:-unavailable}  $([ "$uid" = "0" ] && echo "[OK]" || echo "[WARN]")"
    echo "  Runtime Mode   : $(is_alpine && echo "Standalone Alpine" || echo "Legacy Termux")"
    echo "  LAN IP         : ${ip:-none}"
    echo "  Runtime PREFIX : $PREFIX"
    bash_ok=$( ([ -x /bin/bash ] || [ -x "$PREFIX/bin/bash" ]) && echo "OK" || echo "MISSING")
    py_bin=$(tool_bin python3 2>/dev/null || true)
    py_ver=$([ -n "$py_bin" ] && [ -x "$py_bin" ] && ! is_host_shim "$py_bin" && "$py_bin" --version 2>&1 | head -n 1 || echo "MISSING")
    echo "  bash / python3 : $bash_ok / ${py_ver:-MISSING}"
    echo "  Active config  : user=$SMB_USER  share=$SHARE_NAME  ports=SMB:445 Web:$WEB_PORT Admin:$ADMIN_PORT"
    echo
    echo "-- Services & Ports --"
    smb_pid=$(pgrep -x smbd 2>/dev/null | tr '\n' ' ' || true)
    nmb_pid=$(pgrep -x nmbd 2>/dev/null | tr '\n' ' ' || true)
    web_pid=$(as_root "pgrep -f '[f]bquantum|[f]ilebrowser|[m]iniserve'" 2>/dev/null | tr '\n' ' ' || true)
    adm_pid=$(as_root "cat $(shq "$ADMIN_DIR/admin.pid") 2>/dev/null" 2>/dev/null | tr -dc '0-9')
    echo "  SMB (:445)     : $(port_listening 445 && echo "LISTENING" || echo "DOWN")  smbd=[${smb_pid:-none}] nmbd=[${nmb_pid:-none}]"
    echo "  Web (:$WEB_PORT)    : $(port_listening "$WEB_PORT" && echo "LISTENING" || echo "DOWN")  pid=[${web_pid:-none}]"
    echo "  Admin (:$ADMIN_PORT)  : $(port_listening "$ADMIN_PORT" && echo "LISTENING" || echo "DOWN")  pid=[${adm_pid:-none}]"
    if as_root "test -f $(shq "$ADMIN_DIR/admin.json")" 2>/dev/null; then
        adm_rev=$(as_root "sed -n 's/.*\"rev\"[[:space:]]*:[[:space:]]*\\([0-9]*\\).*/\\1/p' $(shq "$ADMIN_DIR/admin.json") | head -n 1" 2>/dev/null || echo "?")
        echo "  admin.json rev : ${adm_rev:-unknown}  $([ "$adm_rev" = "6400" ] && echo "[SYNCED]" || echo "[OUTDATED]")"
        echo "  extra web      : $(as_root "test -f $(shq "$ADMIN_DIR/weboff")" 2>/dev/null && echo "PAUSED (run: smb web on)" || echo "ON")"
    else
        echo "  admin.json rev : missing"
    fi
    echo
    echo "-- Device & Mirror Readiness --"
    adb_port=$(getprop service.adb.tcp.port 2>/dev/null || echo "")
    echo "  ADB TCP :5555  : $(port_listening 5555 && echo "LISTENING (prop=${adb_port:-?})" || echo "OFF (prop=${adb_port:-unset})")"
    wl_state=$(as_root "grep -oE 'a30s_smb|rootsmb_server' /sys/power/wake_lock 2>/dev/null" 2>/dev/null || true)
    echo "  Wake Lock      : $([ -n "$wl_state" ] && echo "HELD (kernel: $wl_state)" || echo "NOT HELD (kernel)")"
    if [ -f "$ADMIN_DIR/ScreenAgent.apk" ]; then
        sc_agent="staged ($ADMIN_DIR/ScreenAgent.apk)"
    elif [ -f "$ADMIN_DIR/ScreenAgent.dex" ]; then
        sc_agent="cached ($ADMIN_DIR/ScreenAgent.dex)"
    else
        sc_agent="not cached yet"
    fi
    echo "  ScreenAgent    : $sc_agent"
    int_free=$(df -h "$SHARE_PATH" 2>/dev/null | awk 'NR==2 {print $4 " free of " $2}')
    echo "  Internal Free  : ${int_free:-unknown}"
    if sd_path=$(find_sdcard); then
        sd_free=$(df -h "$sd_path" 2>/dev/null | awk 'NR==2 {print $4 " free of " $2}')
        echo "  SD Card        : $sd_path (${sd_free:-unknown})"
    else
        echo "  SD Card        : none detected"
    fi
    echo
    if [ -f "$ADMIN_LOG" ]; then
        echo "-- Last 5 Admin Log Lines --"
        as_root "tail -n 5 $(shq "$ADMIN_LOG")" 2>/dev/null | sed 's/^/  /'
    fi
    echo "============================================================"
}

usage() {
    cat <<EOF
smb start    [all|smb|web|admin]         set up and start everything, or only one service
smb stop     [all|smb|web|admin]         stop everything, or only one service
smb restart  [all|smb|web|admin]         restart everything, or only one service
smb smb      [start|stop|restart|status] control ONLY the SMB server (smbd/nmbd)
smb web      [start|stop|restart|status] control ONLY the web page (keeps Admin & SMB up)
smb admin    [start|stop|restart|status|sync] control ONLY the user admin page (:8081)
smb wakelock [on|off|status]             hold or release kernel + app wake lock
smb doctor                               one-shot health check (ports, PIDs, storage, wake lock, agent)
smb webupdate get the newest FileBrowser Quantum (keeps the old one if the update fails)
smb movies    setup | check | convert | status | stop -- make movies playable in browsers (also: the Movies tab on the admin page)
smb status    what's running, ports, shares, addresses
smb test      log in from the phone itself (SMB and web)
smb who       devices connected to SMB now
smb logs      SMB log  (smb logs web = web page, smb logs install = download log)
smb follow    watch the SMB log live (smb follow web = web page log)
smb conf      the settings the servers are really using
smb users     list the extra users and their folders
smb autostart on|off|status    start everything by itself after a reboot
smb install   make this file the 'smb' command
smb passwd    change the main password (SMB, web page and admin page together)
smb logs admin / smb follow admin    the user admin page's log
EOF
}

case "${1:-start}" in
    start)          cmd_start "$2" ;;
    restart)        cmd_restart "$2" ;;
    stop)           cmd_stop "$2" ;;
    smb)            cmd_smb "$2" ;;
    web)            cmd_web "$2" ;;
    wakelock|wake)  cmd_wakelock "$2" ;;
    webupdate|update-web) cmd_webupdate ;;
    movies)         shift; cmd_movies "$@" ;;
    status)         cmd_status ;;
    doctor|diag)    cmd_doctor ;;
    test)           cmd_test ;;
    who)            cmd_who ;;
    logs|log)       cmd_logs "$2" "$3" ;;
    follow)         cmd_follow "$2" ;;
    conf|config)    cmd_conf ;;
    admin)          cmd_admin "$2" ;;
    users)          cmd_users "$2" ;;
    autostart)      cmd_autostart "$2" "$3" ;;
    boot)           cmd_boot ;;
    install)        cmd_install ;;
    passwd)         cmd_passwd ;;
    version|-v|--version) echo "smb v64" ;;
    *)              usage ;;
esac
