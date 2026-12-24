#!/data/data/com.termux/files/usr/bin/bash
# ============================================================
# A30s file server manager (v23) -- run from Termux
# SMB share + FileBrowser Quantum web page (classic File Browser as the fallback) + a user admin page, one main login (Tony / Tony_2009)
#
#   smb start     set everything up and (re)start SMB + web page
#   smb stop      stop both
#   smb web       (re)start only the web page (shows the install log)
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

SMB_USER="Tony"
SMB_PASS="Tony_2009"      # SMB and web page use this; keep ' and % out of it
SERVER_NAME="Tony"        # max 15 characters, no spaces
SHARE_NAME="a30s"
SHARE_PATH="/storage/emulated/0"
SDCARD_SHARE="sdcard"     # name of the SD card share/folder, if a card is inserted
FALLBACK_PORT=8445        # SMB port used when Android blocks 445
MIN_PROTOCOL="SMB2_10"    # SMB1 is off either way

WEB_PORT=8080
WEB_TITLE="A30s-NAS"      # shown at the top of the web page (no spaces)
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

[ -n "$PREFIX" ] || { echo "Run this inside Termux."; exit 1; }
CONF="$PREFIX/etc/samba/smb.conf"
USERMAP="$PREFIX/etc/samba/smbusers"
LOGDIR="$PREFIX/var/log/samba"
LOGFILE="$LOGDIR/samba.log"
LDP="LD_LIBRARY_PATH=$PREFIX/lib"   # Termux programs need this under su

WEB_DIR="$PREFIX/var/lib/a30s-web"
WEB_LOG="$WEB_DIR/web.log"
INSTALL_LOG="$WEB_DIR/install.log"
FB_DB="$WEB_DIR/filebrowser.db"
WEB_ENV="HOME=$WEB_DIR TMPDIR=$PREFIX/tmp"
NOHUP="$PREFIX/bin/nohup"

ADMIN_DIR="$PREFIX/var/lib/a30s-admin"   # extra users live here (survives restarts)
ADMIN_PY="$ADMIN_DIR/smbadmin.py"
ADMIN_LOG="$ADMIN_DIR/admin.log"
ADMIN_INC="$ADMIN_DIR/shares.conf"       # the extra users' shares (smb.conf includes this)
ADMIN_MAIN_A="$ADMIN_DIR/main-$SHARE_NAME.conf"    # protection rule inside the main share (set by the admin page)
ADMIN_MAIN_S="$ADMIN_DIR/main-$SDCARD_SHARE.conf"  # same, inside the SD card share
ADMIN_ENV="HOME=$ADMIN_DIR TMPDIR=$PREFIX/tmp PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1"
BOOT_TERMUX="$HOME/.termux/boot/a30s-smb"     # used by the Termux:Boot app
BOOT_MAGISK="/data/adb/service.d/a30s-smb.sh" # used by Magisk (no extra app needed)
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

# Normally runs through su. When the script itself already runs as root
# (the Magisk boot script does this) it runs the command directly.
as_root() {
    if [ "$(id -u)" = 0 ]; then
        env -u LD_LIBRARY_PATH -u LD_PRELOAD PATH=/system/bin:/system/xbin:/vendor/bin /system/bin/sh -c "$1"
    else
        su -c "$1"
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

# print AND keep in the install log
log() { echo "$*"; { echo "$*" >> "$INSTALL_LOG"; } 2>/dev/null; }

port_listening() { (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null; }

active_port() {
    local p
    for p in 445 "$FALLBACK_PORT"; do
        if port_listening "$p"; then echo "$p"; return 0; fi
    done
    return 1
}

get_ip() {
    local addr dq='\([0-9]\{1,3\}\(\.[0-9]\{1,3\}\)\{3\}\)'
    addr=$(ip -4 addr show wlan0 2>/dev/null | awk '/inet /{print $2}' | cut -d/ -f1 | head -n1)
    [ -z "$addr" ] && addr=$(ip -4 addr show scope global 2>/dev/null | awk '/inet /{print $2}' | cut -d/ -f1 | head -n1)
    [ -z "$addr" ] && addr=$(ifconfig wlan0 2>/dev/null | sed -n "s/.*inet[ addr:]*$dq.*/\1/p" | grep -v '^127\.' | head -n1)
    [ -z "$addr" ] && addr=$(ifconfig 2>/dev/null | sed -n "s/.*inet[ addr:]*$dq.*/\1/p" | grep -v '^127\.' | head -n1)
    if [ -z "$addr" ] && command -v su >/dev/null 2>&1; then     # some Android versions hide addresses from apps; root can read them
        addr=$(as_root "ip -4 addr show wlan0 2>/dev/null; ip -4 addr show scope global 2>/dev/null" 2>/dev/null \
            | awk '/inet /{print $2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
    fi
    echo "$addr"
}

# ---------- works on any rooted phone with Termux (new in v21) ----------
NEW_STUFF=""        # what this run had to install (listed at the end of smb start)
ROOT_OK=""

# CPU type of the programs Termux runs, in uname's words (a 64-bit phone can run a 32-bit Termux)
cpu_arch() {
    case "$(dpkg --print-architecture 2>/dev/null)" in
        aarch64) echo aarch64 ;;
        arm)     echo armv7l ;;
        x86_64)  echo x86_64 ;;
        i686)    echo i686 ;;
        *)       uname -m ;;
    esac
}

phone_info() {
    local brand model rel sdk
    command -v getprop >/dev/null 2>&1 || return 0
    brand=$(getprop ro.product.manufacturer 2>/dev/null); model=$(getprop ro.product.model 2>/dev/null)
    rel=$(getprop ro.build.version.release 2>/dev/null); sdk=$(getprop ro.build.version.sdk 2>/dev/null)
    echo "-> Phone: ${brand:-?} ${model:-?}, Android ${rel:-?} (API ${sdk:-?}), $(cpu_arch)"
}

# Is root available to Termux? If not, say exactly what to do instead of failing in confusing ways later.
check_root() {
    local out
    [ -n "$ROOT_OK" ] && return 0
    if [ "$(id -u)" = 0 ]; then ROOT_OK=1; return 0; fi        # already root (the boot script)
    if ! command -v su >/dev/null 2>&1; then
        echo "ERROR: this phone has no 'su' command, so Termux can't get root."
        echo "   The script needs root to share the phone's storage. Root the phone (Magisk, KernelSU or APatch),"
        echo "   open Termux again, then run this script again."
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
    echo "ERROR: Termux was not given root access."
    echo "   Magisk:            open the Magisk app > Superuser > switch Termux ON."
    echo "   KernelSU / APatch: open its app > Superuser > allow Termux."
    echo "   If a pop-up appeared and you missed it, just run the script again."
    echo "   To test by hand run:  su -c id   (it should print uid=0)"
    [ -n "$out" ] && echo "   su said: $(echo "$out" | head -n1)"
    return 1
}

# Make sure SHARE_PATH (the phone's main storage) exists; try the other usual names if not.
fix_share_path() {
    local p
    as_root "test -d '$SHARE_PATH'" >/dev/null 2>&1 && return 0
    for p in /storage/emulated/0 /storage/self/primary /sdcard /data/media/0; do
        if as_root "test -d '$p'" >/dev/null 2>&1; then
            echo "-> $SHARE_PATH wasn't found -- using $p as the phone's main storage."
            SHARE_PATH=$p
            case "$SHARE_PATH" in "$WEB_ROOT"/*) ;; *) WEB_ROOT=$SHARE_PATH ;; esac   # the web page must be able to show it
            return 0
        fi
    done
    echo "ERROR: couldn't find the phone's internal storage (tried $SHARE_PATH, /sdcard and the usual others)."
    return 1
}

# Best effort: ask Android not to put Termux (and what runs from it) to sleep. Needs root; harmless if it can't.
android_tune() {
    local pk
    pk=$(basename "$(dirname "$(dirname "$PREFIX")")")
    case "$pk" in ""|*[!A-Za-z0-9._]*) pk=com.termux ;; esac
    as_root "dumpsys deviceidle whitelist +$pk; cmd appops set $pk RUN_IN_BACKGROUND allow; cmd appops set $pk RUN_ANY_IN_BACKGROUND allow" >/dev/null 2>&1
    echo "-> Asked Android to leave Termux running in the background (battery optimization off, best effort)."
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
    if [ ! -f "$BOOT_TERMUX" ] && ! as_root "test -f $BOOT_MAGISK" >/dev/null 2>&1; then
        echo "Tip: to bring everything back by itself after a reboot, run:  smb autostart on"
    fi
}

# Removable SD card / USB drive under /storage, if any (root sees the real mount list).
find_sdcard() {
    local sd
    sd=$(as_root "grep -oE ' /storage/[A-Za-z0-9-]+ ' /proc/mounts 2>/dev/null" \
        | tr -d ' ' | grep -vx '/storage/emulated' | sort -u | head -n1)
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

    # Termux has no real "Tony" Unix account, so the SMB login is mapped onto root.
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

    if command -v testparm >/dev/null 2>&1 && ! testparm -s "$CONF" >/dev/null 2>&1; then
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
    kill_procs filebrowser miniserve
    as_root "pkill -x fbquantum" >/dev/null 2>&1
    for i in 1 2 3 4 5; do
        port_listening "$WEB_PORT" || break
        sleep 1
    done
    kill_procs -9 filebrowser miniserve
    as_root "pkill -9 -x fbquantum" >/dev/null 2>&1
    sleep 1
    ! port_listening "$WEB_PORT"
}

set_login() {
    local out
    out=$(as_root "printf '%s\n%s\n' '$SMB_PASS' '$SMB_PASS' | $LDP $PREFIX/bin/smbpasswd -s -a -c $CONF root" 2>&1)
    if [ $? -ne 0 ]; then
        echo "ERROR: couldn't set the login password. smbpasswd said:"
        echo "$out" | sed 's/^/     /'
        return 1
    fi
    echo "-> SMB login set for $SMB_USER."
}

start_smbd() { as_root "$LDP $PREFIX/bin/smbd -D --configfile=$CONF $1"; }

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

# Termux's curl breaks when its packages are half-updated ("CANNOT LINK
# EXECUTABLE curl ... SSL_set_quic_tls_early_data_enabled"). Fix it by
# updating every Termux package, which is what Termux itself recommends.
ensure_curl() {
    curl_works && return 0
    [ -n "$CURL_REPAIR_TRIED" ] && return 1      # already tried this run
    CURL_REPAIR_TRIED=1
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

start_filebrowser() {
    local out out2 root
    install_filebrowser || return 1
    root=$(web_root)

    if [ ! -f "$FB_DB" ]; then
        out=$(fb config init 2>&1) || {
            log "ERROR: File Browser couldn't create its settings:"; echo "$out" | sed 's/^/     /'; return 1; }
    fi
    out=$(fb config set --address 0.0.0.0 --port "$WEB_PORT" --root "$root" 2>&1) || {
        log "ERROR: File Browser rejected its settings:"; echo "$out" | sed 's/^/     /'; return 1; }
    # optional extras (newer versions refuse passwords under 12 characters;
    # older ones don't know this setting and just ignore it)
    fb config set --minimum-password-length 4 >/dev/null 2>&1
    fb config set --branding.name "$WEB_TITLE" >/dev/null 2>&1

    # same login as SMB: create it, or reset its password if it exists
    out=$(fb users add "$SMB_USER" "$SMB_PASS" --perm.admin 2>&1)
    if [ $? -eq 0 ]; then
        fb users update "$SMB_USER" --viewMode mosaic >/dev/null 2>&1
        log "-> Web login created for $SMB_USER."
    else
        out2=$(fb users update "$SMB_USER" --password "$SMB_PASS" 2>&1)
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
    out=$(fb users add "$FB_API_USER" "$FB_API_PASS" --perm.admin 2>&1)
    if [ $? -ne 0 ]; then
        out=$(fb users update "$FB_API_USER" --password "$FB_API_PASS" 2>&1) || {
            log "-> (couldn't set up the web page's helper account, so extra web logins won't work: $out)"
            FB_API_PASS=""
        }
    fi

    log "-> Starting File Browser..."
    as_root "$LDP $WEB_ENV $NOHUP $PREFIX/bin/filebrowser --database $FB_DB > $WEB_LOG 2>&1 < /dev/null &"
    wait_web
}

start_miniserve() {
    local root
    if [ ! -x "$PREFIX/bin/miniserve" ]; then
        log "-> Installing miniserve (from Termux's own package list)..."
        pkg_install miniserve || return 1
        [ -x "$PREFIX/bin/miniserve" ] || { log "ERROR: miniserve didn't install."; return 1; }
    fi
    root=$(web_root)
    log "-> Starting miniserve..."
    as_root "$LDP $WEB_ENV $NOHUP $PREFIX/bin/miniserve --interfaces 0.0.0.0 --port $WEB_PORT --auth '$SMB_USER:$SMB_PASS' --title '$WEB_TITLE' --upload-files --dirs-first -- '$root' > $WEB_LOG 2>&1 < /dev/null &"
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
    local out rc
    ensure_python || return 1
    install_quantum || return 1
    mk "$WEB_DIR" "$ADMIN_DIR" "$PREFIX/tmp"
    write_admin_app
    log "-> Starting FileBrowser Quantum (the first start can take up to a minute on this phone)..."
    out=$(as_root "printf '%s\n' '$SMB_PASS' | $LDP $ADMIN_ENV $PREFIX/bin/python3 $ADMIN_PY qb-start --user '$SMB_USER' --port $WEB_PORT --root '$WEB_ROOT' --share-path '$SHARE_PATH' --prefix '$PREFIX' --web-dir '$WEB_DIR' --log '$WEB_LOG' --title '$WEB_TITLE' --bin '$QB_BIN'" 2>&1)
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
    local b tok code anon lp ok=0 base="http://127.0.0.1:$WEB_PORT"
    port_listening "$WEB_PORT" || { echo "FAIL  the web page isn't running -- run: smb start"; return 1; }
    curl_works || { echo "??    curl isn't working (run: smb web to repair it) -- can't test the web login"; return 1; }
    b=$(web_backend)
    lp=${SHARE_PATH#"$WEB_ROOT"}; lp=${lp#/}          # e.g. emulated/0/
    [ -n "$lp" ] && lp="$lp/"

    if [ "$b" = quantum ]; then
        tok=$(curl -s -m 8 -X POST -H "X-Password: $SMB_PASS" "$base/api/auth/login?username=$SMB_USER")
        case "$tok" in
            eyJ*) code=$(curl -s -m 8 -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $tok" "$base/api/users") ;;
            *)    code="login refused" ;;
        esac
        anon="$base/api/users"
    elif [ "$b" = filebrowser ]; then
        tok=$(curl -s -m 8 -X POST -H 'Content-Type: application/json' \
            -d "{\"username\":\"$SMB_USER\",\"password\":\"$SMB_PASS\"}" "$base/api/login")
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
import base64, calendar, fcntl, hashlib, hmac, http.client, json, os, re, secrets, shutil, signal, socket, subprocess, sys, threading, time
import urllib.error, urllib.parse, urllib.request
from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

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
STORAGE = os.environ.get("A30S_STORAGE", "/storage")
LOCK = threading.RLock()
CTX = threading.local()
FAILS = {}          # client ip -> [wrong-password count, first time, last time]
NAME_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9_.-]{0,31}$")
SD_RE = re.compile(r"^[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}$")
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


def tool(name):
    return os.path.join(cfg()["prefix"], "bin", name)


def run(cmd, inp=None, env=None):
    try:
        r = subprocess.run(cmd, input=inp, capture_output=True, text=True, timeout=30, env=env)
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
        m = open(MODE_FILE).read().strip()
    except OSError:
        m = ""
    return m if m in MODES else "path"


def set_mode(m):
    if m not in MODES:
        raise ValueError("mode must be one of: " + ", ".join(MODES))
    write_atomic(MODE_FILE, m + "\n")


def lockdown_reason():
    try:
        return open(LOCK_FILE).read().strip() or "safety check failed"
    except OSError:
        return ""


def sd_path():
    try:
        for n in sorted(os.listdir(STORAGE)):
            if SD_RE.fullmatch(n) and os.path.isdir(os.path.join(STORAGE, n)):
                return os.path.join(STORAGE, n)
    except OSError:
        pass
    return ""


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
    if path == STORAGE + "/emulated/0":
        return "Internal"
    base = os.path.basename(path)
    if os.path.dirname(path) == STORAGE and SD_RE.fullmatch(base):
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
    mains = {c.get("share", "a30s"): c.get("share_path") or STORAGE + "/emulated/0"}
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
                    shares.append("[%s]\n   path = %s\n   force user = root\n   read only = %s\n"
                                  "   browseable = yes\n   guest ok = no\n\n"
                                  % (share, os.path.join(LINKS, "ux", "%U", share), ro))
                else:
                    shares.append("[%s]\n   path = %s\n   valid users = %s %s\n   force user = root\n"
                                  "   read only = %s\n   browseable = yes\n   guest ok = no\n\n"
                                  % (share, f["path"], acct, name, ro))
    write_atomic(c["usermap"], "\n".join(umap) + "\n")
    write_atomic(INC_FILE, "".join(shares))
    # the rule put inside each main share while extra users exist
    everyone = []
    for n in names:
        everyone += [users[n]["acct"], n]
    for share in dict.fromkeys([c.get("share", "a30s"), c.get("sd_share", "sdcard")]):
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

def clean_folder(p):
    p = os.path.normpath(str(p or ""))
    if p != STORAGE and not p.startswith(STORAGE + "/"):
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
        warns = apply_changes()
        warns += web_warn(fb_apply, key, users[key], pw or None)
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
        warns += web_warn(fb_apply, key, users[key], None)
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
                    if open("/proc/%s/comm" % pid).read().strip() == name:
                        stat = open("/proc/%s/stat" % pid).read()
                        if stat[stat.rindex(")") + 2:][:1] != "Z":      # a dead process nobody collected yet doesn't count
                            return True
                except (OSError, ValueError):
                    pass
    except OSError:
        pass
    return False


def port_ok(p):
    try:
        with socket.create_connection(("127.0.0.1", int(p)), timeout=0.5):
            return True
    except OSError:
        return False


def services():
    c = cfg()
    port = smb_port()
    be = fb_backend()
    return [
        {"id": "smb", "name": "SMB file sharing", "ok": bool(port) and proc_running("smbd"),
         "detail": ("port %s" % port) if port else "not answering"},
        {"id": "nmbd", "name": "Network name (so the phone shows up by name)", "ok": proc_running("nmbd"),
         "detail": "optional", "optional": True},
        {"id": "web", "name": "Web page", "ok": port_ok(c.get("web_port", 8080)),
         "detail": "%s, port %s" % (be or "?", c.get("web_port", 8080))},
        {"id": "admin", "name": "User admin page (this page)", "ok": True, "detail": "port %s" % c.get("port", 8081)},
    ]


def read_num(path, scale=1.0):
    try:
        return float(open(path).read().split()[0]) / scale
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
        charging = open(bat + "/status").read().strip().lower() in ("charging", "full")
    except OSError:
        charging = None
    mem = {}
    try:
        for line in open("/proc/meminfo"):
            k, v = line.split(":", 1)
            if k in ("MemTotal", "MemAvailable"):
                mem[k] = int(v.split()[0]) * 1024
    except (OSError, ValueError):
        pass
    sd = sd_path()
    rows = sessions()
    return {
        "services": services(),
        "watchdog": {"on": not os.path.exists(WD_OFF_FILE), "events": recent_events(),
                     "restarts": {k: len([t for t in v["restarts"] if time.time() - t < 1800]) for k, v in WD.items()}},
        "phone": {"battery": None if level is None else {"level": int(level), "charging": charging,
                                                         "temp": read_num(bat + "/temp", 10.0)},
                  "internal": disk(c.get("share_path") or STORAGE + "/emulated/0"),
                  "sd": disk(sd) if sd else None,
                  "mem": {"free": mem.get("MemAvailable"), "total": mem.get("MemTotal")} if mem else None,
                  "uptime": read_num("/proc/uptime")},
        "connected": None if rows is None else len(rows),
    }


def restart_smb():
    c = cfg()
    env = fb_env()
    smbd, fb = os.path.join(c["prefix"], "bin", "smbd"), int(c.get("fallback_port") or 8445)
    kill_name("smbd", signal.SIGKILL)
    time.sleep(1)
    for args, port in (([], 445), (["-p", str(fb)], fb)):
        spawn([smbd, "-D", "--configfile=" + c["conf"]] + args, env=env)
        time.sleep(1.5)
        if port_ok(port):
            return "port %d" % port
        kill_name("smbd", signal.SIGKILL)
        time.sleep(1)
    raise OSError("smbd would not start (smb logs)")


def restart_nmbd():
    c = cfg()
    spawn([os.path.join(c["prefix"], "bin", "nmbd"), "-D", "--configfile=" + c["conf"]], env=fb_env())
    time.sleep(1)
    return ""


def restart_web():
    if fb_backend() == "quantum":
        qb_reload([], force=True)
        return ""
    kill_name("filebrowser", signal.SIGKILL)
    time.sleep(0.5)
    fb_start()
    return ""


def wd_try(name, ok, restart_fn, label):
    """Restart a stopped service, but only after two bad checks in a row and at most 3 times in 30 minutes."""
    st = WD.setdefault(name, {"fails": 0, "restarts": []})
    if ok:
        st["fails"], st["quiet"] = 0, False
        return
    st["fails"] += 1
    if st["fails"] < 2:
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
    wd_try("smb", sv["smb"]["ok"], restart_smb, "SMB server")
    if sv["smb"]["ok"]:
        wd_try("nmbd", sv["nmbd"]["ok"], restart_nmbd, "Network name service")
    if fb_backend() in ("filebrowser", "quantum"):
        wd_try("web", sv["web"]["ok"], restart_web, "Web page")
    if fb_backend() == "quantum":
        qb_trim_log()


def watchdog_loop():
    CTX.ip = "watchdog"
    time.sleep(float(os.environ.get("A30S_WD_DELAY", "90")))     # let `smb start` finish before judging anything
    while True:
        try:
            if not os.path.exists(WD_OFF_FILE):
                watchdog_tick()
            jobs_janitor()
        except Exception as e:
            audit("watchdog error: %s: %s" % (type(e).__name__, e), "watchdog", "error")
        time.sleep(float(os.environ.get("A30S_WD_TICK", "30")))


def health_text():
    st = api_status()
    out = []
    for s in st["services"]:
        out.append("   %-8s %s  (%s)" % ("OK" if s["ok"] else ("off" if s.get("optional") else "DOWN"), s["name"], s["detail"]))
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
    if fb_backend() == "quantum":
        return qb_set_main(name, new_name, pw)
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
        if fb_backend() in ("filebrowser", "quantum"):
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


WAKE_HELD = r"""held() { /system/bin/dumpsys power 2>/dev/null | grep -i "WAKE_LOCK" | grep -iE "termux|uid=__TUID__[ )]" >/dev/null; }
show() { echo "What the phone reports as held:"; /system/bin/dumpsys power 2>/dev/null | grep -i "WAKE_LOCK" | head -8; }
"""
WAKE_ON = WAKE_HELD + r"""if held; then echo "RESULT: the wake lock is already ON."; exit 0; fi
echo "Asking Termux to hold a wake lock..."
/system/bin/am startservice --user 0 -n com.termux/com.termux.app.TermuxService -a com.termux.service_wake_lock 2>&1
sleep 2
if held; then echo "RESULT: the wake lock is now ON."; exit 0; fi
echo "That did not take effect. Trying termux-wake-lock..."
termux-wake-lock 2>&1
sleep 2
if held; then echo "RESULT: the wake lock is now ON."; exit 0; fi
echo "RESULT: the wake lock is still OFF."
echo "Check that the Termux app is installed as com.termux and has not been swiped away or battery-restricted."
show
exit 1
"""
WAKE_OFF = WAKE_HELD + r"""if ! held; then echo "RESULT: the wake lock is already OFF."; exit 0; fi
echo "Asking Termux to release its wake lock..."
/system/bin/am startservice --user 0 -n com.termux/com.termux.app.TermuxService -a com.termux.service_wake_unlock 2>&1
sleep 2
if ! held; then echo "RESULT: the wake lock is now OFF."; exit 0; fi
echo "That did not take effect. Trying termux-wake-unlock..."
termux-wake-unlock 2>&1
sleep 2
if ! held; then echo "RESULT: the wake lock is now OFF."; exit 0; fi
echo "RESULT: the wake lock is still ON (something else may be holding it)."
show
exit 1
"""
WAKE_CHECK = WAKE_HELD + r"""if held; then echo "RESULT: the wake lock is ON (held by Termux)."; else echo "RESULT: the wake lock is OFF."; fi
show
"""
BUTTONS = [
    {"id": "status", "group": "Server", "label": "Status", "cmd": "smb status"},
    {"id": "test", "group": "Server", "label": "Self-test", "cmd": "smb test"},
    {"id": "restart", "group": "Server", "label": "Restart everything", "cmd": "smb start",
     "confirm": "This restarts SMB, the web page and this admin page. The page reconnects by itself after about a minute."},
    {"id": "stop", "group": "Server", "label": "Stop everything", "cmd": "smb stop",
     "confirm": "This stops SMB, the web page and this admin page. To use them again run  smb start  in Termux."},
    {"id": "users", "group": "Server", "label": "List users", "cmd": "smb users"},
    {"id": "logs", "group": "Server", "label": "Show logs", "cmd": "smb logs"},
    {"id": "autostart", "group": "Server", "label": "Autostart status", "cmd": "smb autostart status"},
    {"id": "wake-on", "group": "Phone", "label": "Wake lock ON", "cmd": WAKE_ON, "root": True},
    {"id": "wake-off", "group": "Phone", "label": "Wake lock OFF", "cmd": WAKE_OFF, "root": True},
    {"id": "wake-check", "group": "Phone", "label": "Check wake lock", "cmd": WAKE_CHECK, "root": True},
    {"id": "storage", "group": "Phone", "label": "Free space", "cmd": "df -h /storage/emulated/0"},
    {"id": "ip", "group": "Phone", "label": "IP address", "cmd": "ip -4 addr show | grep inet"},
    {"id": "battery", "group": "Phone", "label": "Battery",
     "cmd": 'for d in /sys/class/power_supply/*; do [ "$(cat $d/type 2>/dev/null)" = Battery ] && { echo "$(cat $d/capacity)%  $(cat $d/status)"; break; }; done'},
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
    return e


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
    return {"PREFIX": p, "HOME": c.get("home") or os.path.join(os.path.dirname(p), "home"),
            "TMPDIR": os.path.join(p, "tmp"), "LANG": "en_US.UTF-8", "TERM": "dumb", "SHELL": os.path.join(p, "bin", "bash"),
            "PATH": "%s/bin:%s/bin/applets:/system/bin:/system/xbin" % (p, p), "DEBIAN_FRONTEND": "noninteractive",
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
    uid, gid = term_ids()
    for p in (op, rp):
        open(p, "wb").close()
        os.chmod(p, 0o666 if not as_root else 0o644)
        if not as_root:
            os.chown(p, uid, gid)
    env = term_env()
    wrapper = 'ulimit -f 16384 2>/dev/null; "$1" -c "$2" > "$3" 2>&1 < /dev/null; echo $? > "$4"'
    argv = ["/system/bin/sh", "-c", wrapper, "term", os.path.join(c["prefix"], "bin", "bash"), cmd, op, rp]
    kw = {}
    if not as_root:
        kw = {"user": uid, "group": gid, "extra_groups": uid_groups(uid)}
    try:
        p = subprocess.Popen(argv, env=env, cwd=env["HOME"] if os.path.isdir(env["HOME"]) else "/", stdin=subprocess.DEVNULL,
                             stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True, **kw)
    except (OSError, ValueError) as e:
        raise ValueError("Couldn't start it%s: %s" % ("" if as_root else " as the Termux user (try the Root switch)", e))
    threading.Thread(target=p.wait, daemon=True).start()          # collect the exit status
    meta = {"id": jid, "cmd": cmd, "root": bool(as_root), "started": time.time(), "pid": p.pid, "button": button,
            "boot": boot_id(), "pstart": proc_start(p.pid)}
    write_atomic(mp, json.dumps(meta), 0o644)
    audit("terminal (%s): %s" % ("root" if as_root else "Termux user", cmd[:300]), "terminal", "warn" if as_root else "info")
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
        if job_alive(m) and age > 1800:
            kill_job(m["id"])
        elif not job_alive(m) and (age > 86400 or i >= 30):
            for p in job_paths(m["id"]):
                try:
                    os.remove(p)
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
    """True / False if the Termux wake lock is held, None if it can't be told."""
    ok, out = run(["/system/bin/dumpsys", "power"], env=sys_env())
    if not ok:
        return None
    try:
        uid = term_ids()[0]
    except OSError:
        uid = -1
    for line in out.splitlines():
        l = line.lower()
        if "wake_lock" in l and ("termux" in l or re.search(r"uid=%d[ )]" % uid, l)):
            return True
    return False


def api_term_info(key):
    return {"enabled": term_enabled(), "unlocked": term_enabled() and term_left(key) > 0, "seconds_left": term_left(key) if term_enabled() else 0,
            "wake": wake_state() if term_enabled() and term_left(key) > 0 else None,
            "buttons": [{k: v for k, v in b.items() if k != "cmd"} for b in BUTTONS]}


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
    if not c.get("fb_user") or not c.get("fb_pass"):
        raise FBError("the web page's helper account isn't set up -- run: smb start")
    st, data = _fb_raw("POST", "/api/login", {"username": c["fb_user"], "password": c["fb_pass"]})
    if st != 200:
        raise FBError("the web page refused the helper account (HTTP %d) -- run: smb start" % st)
    FBTOK[0] = data.strip()


def fb_call(method, path, body=None, retry=True):
    if not FBTOK[0]:
        fb_login()
    st, data = _fb_raw(method, path, body, FBTOK[0])
    if st == 401 and retry:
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
    if u.get("disabled") or not u.get("folders"):
        return "none"
    m = u.get("web_rw") or "auto"
    if m in ("ro", "rw"):
        return m
    return "rw" if all(f.get("rw") for f in u["folders"]) else "ro"


def web_target(name, u, notes):
    """The folder (inside the web page's root) this login is confined to: its one folder, or a folder of links."""
    c = cfg()
    root = os.path.normpath(c.get("web_root") or STORAGE)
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
        os.makedirs(target, exist_ok=True)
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
        return ["Extra web logins need File Browser (the web page is using %s)." % (fb_backend() or "something else")]
    if os.path.exists(WEBOFF_FILE):
        fb_remove(name)
        return ["Extra web logins are switched off (the safety check failed)."]
    scope = web_target(name, u, notes)
    perm = fb_perm(web_kind(u))
    ex = fb_find(fb_list(), name)
    if ex is None:
        if not password:
            return notes + ["%s has no web login yet -- set a password to create it." % name]
        data = {"username": name, "password": password, "scope": scope, "locale": "en", "lockPassword": True,
                "viewMode": "mosaic", "hideDotfiles": True, "singleClick": False, "commands": [], "rules": [],
                "perm": perm, "sorting": {"by": "name", "asc": True}}
        st, body = fb_call("POST", "/api/users", {"what": "user", "which": [], "data": data})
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
        raise FBError("the web page wouldn't set the folder/permissions of %s: %s" % (name, body.strip()[:150] or "HTTP %d" % st))
    now = fb_find(fb_list(), name) or {}
    got = {k: bool((now.get("perm") or {}).get(k)) for k in PERM_KEYS}
    if not _same_scope(now.get("scope"), scope) or got != perm:
        raise FBError("the web page didn't keep the folder/permissions of %s (wanted %s, it has %s)"
                      % (name, scope, now.get("scope")))
    return notes


def fb_remove_rest(name):
    if fb_backend() != "filebrowser":
        return
    ex = fb_find(fb_list(), name)
    if ex is not None:
        st, body = fb_call("DELETE", "/api/users/%s" % ex["id"])
        if st not in (200, 204):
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
    e.update(LD_LIBRARY_PATH=os.path.join(c["prefix"], "lib"), HOME=c.get("web_dir") or DIR,
             TMPDIR=os.path.join(c["prefix"], "tmp"))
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
        raise FBError("could