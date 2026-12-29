#!/bin/sh
# fetch_engines.sh: fetch the Linux engine parts for the build (not kept in git):
# proot, Talloc and libandroid-shmem from the official Termux packages (aarch64), and the Alpine mini rootfs (aarch64).
# The binaries go to build/jni/arm64-v8a (loaded from nativeLibraryDir, which is executable on Android 10+).
set -e; cd "$(dirname "$0")/.."
J=build/jni/arm64-v8a; T=build/fetched; mkdir -p "$J" "$T" build/assets/engines

fetch() {
    url=$1; out=$2; sha=$3
    if [ ! -f "$out" ] || [ "$(sha256sum "$out" | cut -d' ' -f1)" != "$sha" ]; then
        curl -fsSL --retry 3 -o "$out" "$url"
        echo "$sha  $out" | sha256sum -c -
    fi
}

B=https://packages.termux.dev/apt/termux-main/pool/main
fetch "$B/p/proot/proot_5.1.107.106_aarch64.deb" "$T/proot.deb" 0ac16044ed235e085e9f18ad834ae96220ef46d60a81449b60a65aa18de7c5fa
fetch "$B/libt/libtalloc/libtalloc_2.6.0_aarch64.deb" "$T/talloc.deb" 9e1a28ccd53d96cf3f45ee51275f006f642cada4ee551dc38a1a96d4978d753d
fetch "$B/liba/libandroid-shmem/libandroid-shmem_0.7_aarch64.deb" "$T/shmem.deb" 0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6
fetch "https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/aarch64/alpine-minirootfs-3.25.1-aarch64.tar.gz" "$T/alpine.tar.gz" ec3045bc27d4fdb0a6f4405f7f8a71058477832225c03f853f062e949d442964

deb() { rm -rf "$T/x"; mkdir -p "$T/x"; ar p "$1" data.tar.xz | tar -xJ -C "$T/x"; }

deb "$T/talloc.deb"
cp "$T/x/data/data/com.termux/files/usr/lib/libtalloc.so.2" "$J/libtalloc.so"
deb "$T/shmem.deb"
cp "$T/x/data/data/com.termux/files/usr/lib/libandroid-shmem.so" "$J/libandroid-shmem.so"
deb "$T/proot.deb"
# proot asks for libtalloc.so.2 by name; the .so sits next to it as libtalloc.so. Same length, so the ELF table stays valid.
python3 - "$T/x/data/data/com.termux/files/usr/bin/proot" "$J/libproot.so" <<'PY'
import sys
d = open(sys.argv[1], 'rb').read()
d = d.replace(b'libtalloc.so.2\x00', b'libtalloc.so\x00\x00\x00')
_old = b'/data/data/com.termux/files/usr/lib\x00'
d = d.replace(_old, b'$ORIGIN\x00' + b'\x00' * (len(_old) - 8))
open(sys.argv[2], 'wb').write(d)
PY
chmod 755 "$J/libproot.so"
cp "$T/alpine.tar.gz" build/assets/engines/alpine.tar.gz
ls -l "$J/libproot.so" "$J/libtalloc.so" "$J/libandroid-shmem.so" build/assets/engines/alpine.tar.gz
