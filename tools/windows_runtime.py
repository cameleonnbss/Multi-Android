#!/usr/bin/env python3
"""Build the Windows runtime assets of the Windows module.

Everything is downloaded at build time from pinned sources and checked with
SHA-256; nothing binary is stored in this repository.

- The Winlator 11.3 APK (LGPL-2.1) carries the aarch64 glibc rootfs with Wine
  10.10 (x86_64) and Box64 0.4.4. Its assets/rootfs.tzst and its Box64 archive
  are copied to build/assets/windows for the app to extract on the phone.
- Xvfb, xkbcomp, xdotool and their libraries come from pinned Debian bookworm
  arm64 packages. They are packed into build/assets/windows/xserver.tar.gz,
  an overlay extracted over the Winlator rootfs. Xvfb is the real X11 display
  of Wine; the app shows its framebuffer and sends clicks with xdotool.
"""
import hashlib, io, lzma, os, shutil, sys, tarfile, urllib.request, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "build", "assets", "windows")
CACHE = os.path.join(ROOT, "build", "fetched", "windows")

WINLATOR_URL = "https://github.com/brunodev85/winlator/releases/download/v11.3.0/Winlator_11.3.apk"
WINLATOR_SHA = "5593adf02d807874fed7a734bdc90b9bbbdd85aae1f4403c38369f17799630dc"

DEB_BASE = "https://deb.debian.org/debian/pool/main/"
# name -> deb path relative to DEB_BASE, SHA-256
DEBS = {
    "xvfb_21.1.7-3+deb12u12_arm64.deb": ("x/xorg-server/", "3ce959c2bbd0c0d00a325df76acad3b05fd28d688875ad1e44609da2111fde7b"),
    "x11-xkb-utils_7.7+7_arm64.deb": ("x/x11-xkb-utils/", "0eb537d8d9087b4763b8adce541991e7f7fb7e225c4b574dcb17476410393055"),
    "xkb-data_2.35.1-1_all.deb": ("x/xkeyboard-config/", "28a79c61b785f403da93af58c39aed13c022032935e3e54362c6707169cfe982"),
    "libxfont2_2.0.6-1_arm64.deb": ("libx/libxfont/", "9721780b98ccdd0a15262095e94e6cb1ca1ef60ec2778d36bd23afe888aa463a"),
    "libfontenc1_1.1.4-1_arm64.deb": ("libf/libfontenc/", "0ec21487b4e9b23043353fe51be8576d70a8860aef40104ca52df14bf1dc476c"),
    "libpixman-1-0_0.42.2-1_arm64.deb": ("p/pixman/", "a18db1a3bdbad168c7168b528bbb07b47316ff9fe977206a780dcc21b376e501"),
    "libbsd0_0.11.7-2_arm64.deb": ("libb/libbsd/", "ef00f132ddd268ee67d756998723ee18543db27ab34930c0a9f1cff75cf55382"),
    "libmd0_1.0.4-2_arm64.deb": ("libm/libmd/", "99a8c7dd591fae9fb37d8bf8dfdffa850e207fa405b3198c5b24711a5f972381"),
    "libgcrypt20_1.10.1-3+deb12u1_arm64.deb": ("libg/libgcrypt20/", "140af58350c9b15bfa611000d9e0205528bbed2cba39271bf12bd36de2678f2e"),
    "libgpg-error0_1.46-1_arm64.deb": ("libg/libgpg-error/", "aff6ce011ae9abf7090e906f0cf6bc2b447bbc4cc7e03ff117f9d73528857352"),
    "libselinux1_3.4-1+b6_arm64.deb": ("libs/libselinux/", "29201edf23ebae40844d6c289afdb9bba52f927d55096ed1b1cd37e040135edc"),
    "libpcre2-8-0_10.42-1_arm64.deb": ("p/pcre2/", "b2448d0a8a3db7fbeac231e7ef93811346c1fb5f96ccf6f631701d8a4eb39206"),
    "libsystemd0_252.39-1~deb12u2_arm64.deb": ("s/systemd/", "293ab474b90276dae9ebc03ed01e622e0c1f2578e83ed3aa926ae1eaf84dda9c"),
    "libcap2_2.66-4+deb12u3+b1_arm64.deb": ("libc/libcap2/", "b3a21ae1cef9c2f3fa340007100fb0aa934ab6a4d8aed131660de9713db2bb6e"),
    "liblzma5_5.4.1-1+deb12u1_arm64.deb": ("x/xz-utils/", "647ce9d81e41c30071ce6ac0d3324579216a33aaa1d28971d6952315f6a95a75"),
    "liblz4-1_1.9.4-1_arm64.deb": ("l/lz4/", "f061216ce11aabba8f032dfd6c75c181e782fef7493033b9621a8c3b2953b87e"),
    "libaudit1_3.0.9-1_arm64.deb": ("a/audit/", "619606427a334cba955e0afb18bf4a636df4141d32ea474a79cc512b5ca358e7"),
    "libcap-ng0_0.8.3-1+b3_arm64.deb": ("libc/libcap-ng/", "24e74ad29a37d2a3940b8977d11298a7afc77379ef414b561d79c64147d740e0"),
    "libunwind8_1.6.2-3_arm64.deb": ("libu/libunwind/", "f83ce7c58caaf15cfb0b6ced538751ea11ded920443aecfe617049ae184b715e"),
    "libxkbfile1_1.1.0-1_arm64.deb": ("libx/libxkbfile/", "d5fa175e392561675075232697a52030eedbf18a2e910fae87d5a2095fa7fc99"),
    "libgl1_1.6.0-1_arm64.deb": ("libg/libglvnd/", "f4043ab47f52325973d2b608514b3469b055b65c744861c7f378755a32e799d6"),
    "libglvnd0_1.6.0-1_arm64.deb": ("libg/libglvnd/", "d5063205fab5322ee686f33f87c6315b3fcd1335ea4e7bc8202b48ed4f9c9e83"),
    "libglx0_1.6.0-1_arm64.deb": ("libg/libglvnd/", "523f9b71f75e48ae605d8ef298a4b03ade26ade9a808a85329a3bd82a54b9b0d"),
    "xdotool_3.20160805.1-5_arm64.deb": ("x/xdotool/", "7c7ba0b27f05947c9f9aa61f633696719ba578a53d54e90c9b8f7992610c917a"),
    "libxdo3_3.20160805.1-5_arm64.deb": ("x/xdotool/", "490466f8ce45b2426442061140ea8f521c14468c05d4dcfcda5840c912cc21a1"),
    "libxtst6_1.2.3-1.1_arm64.deb": ("libx/libxtst/", "ef2a1b9ac3f2620d96e17744e41c4eefb7f491eee3bcc5bc1e592180b2d94128"),
    "libxinerama1_1.1.4-3_arm64.deb": ("libx/libxinerama/", "1dc5f458f6b3245b1b128897f905717d3cf7777a5697577b246042e25311d0df"),
    "libxkbcommon0_1.5.0-1_arm64.deb": ("libx/libxkbcommon/", "ec518d8a19796a399ab95e7bc4dfbb6bd2ed8e151f77b222df26208db412d852"),
}

BINARIES = {
    "usr/bin/Xvfb": "xvfb_21.1.7-3+deb12u12_arm64.deb",
    "usr/bin/xkbcomp": "x11-xkb-utils_7.7+7_arm64.deb",
    "usr/bin/xdotool": "xdotool_3.20160805.1-5_arm64.deb",
}
XKB_FROM = "xkb-data_2.35.1-1_all.deb"


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1024 * 1024), b""):
            h.update(b)
    return h.hexdigest()


def fetch(url, name, sha):
    os.makedirs(CACHE, exist_ok=True)
    out = os.path.join(CACHE, name)
    if not os.path.isfile(out) or sha256(out) != sha:
        print("windows: downloading", name, flush=True)
        tmp = out + ".part"
        last = None
        for attempt in range(4):
            try:
                with urllib.request.urlopen(url, timeout=120) as r, open(tmp, "wb") as f:
                    shutil.copyfileobj(r, f, 1024 * 1024)
                break
            except Exception as e:  # retry transient network errors
                last = e
                if attempt == 3:
                    raise
        got = sha256(tmp)
        if got != sha:
            os.remove(tmp)
            sys.exit("windows: SHA-256 mismatch for %s: %s (wanted %s)" % (url, got, sha))
        os.replace(tmp, out)
    return out


def read_ar_member(data, wanted):
    if not data.startswith(b"!<arch>\n"):
        raise ValueError("not an ar archive")
    pos = 8
    while pos + 60 <= len(data):
        header = data[pos:pos + 60]
        name = header[0:16].decode("ascii", "replace").strip().rstrip("/")
        size = int(header[48:58].decode("ascii").strip() or 0)
        pos += 60
        body = data[pos:pos + size]
        if name == wanted:
            return body
        pos += size + (size & 1)
    raise ValueError("member %s not found" % wanted)


def extract_deb(deb_path, stage, prefixes):
    data = open(deb_path, "rb").read()
    raw = read_ar_member(data, "data.tar.xz")
    with tarfile.open(fileobj=io.BytesIO(lzma.decompress(raw)), mode="r:") as tar:
        for m in tar.getmembers():
            name = m.name.lstrip("./")
            if not any(name == p or name.startswith(p + "/") for p in prefixes):
                continue
            dst = os.path.join(stage, name)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            if m.isdir():
                os.makedirs(dst, exist_ok=True)
            elif m.issym():
                if os.path.lexists(dst):
                    os.remove(dst)
                os.symlink(m.linkname, dst)
            elif m.isfile():
                src = tar.extractfile(m)
                with open(dst, "wb") as f:
                    shutil.copyfileobj(src, f)
                os.chmod(dst, m.mode & 0o777)
            elif m.islnk():
                if os.path.lexists(dst):
                    os.remove(dst)
                os.link(os.path.join(stage, m.linkname.lstrip("./")), dst)


def main():
    os.makedirs(OUT, exist_ok=True)
    apk = fetch(WINLATOR_URL, "Winlator_11.3.apk", WINLATOR_SHA)
    with zipfile.ZipFile(apk) as z:
        for src, dst in (
            ("assets/rootfs.tzst", "rootfs.tar.zst"),
            ("assets/box64/box64-0.4.4.tzst", "box64.tzst"),
            ("assets/box64/default.box64rc", "box64rc"),
        ):
            with z.open(src) as i, open(os.path.join(OUT, dst), "wb") as o:
                shutil.copyfileobj(i, o, 1024 * 1024)

    stage = os.path.join(ROOT, "build", "windows-xserver")
    if os.path.isdir(stage):
        shutil.rmtree(stage)
    os.makedirs(stage)
    for deb, (rel, sha) in DEBS.items():
        path = fetch(DEB_BASE + rel + deb, deb, sha)
        if deb in BINARIES.values():
            extract_deb(path, stage, [p for p, d in BINARIES.items() if d == deb])
        elif deb == XKB_FROM:
            extract_deb(path, stage, ["usr/share/X11/xkb"])
        elif deb.startswith("lib"):
            # Debian bookworm keeps some libraries in /lib/aarch64-linux-gnu and others in
            # /usr/lib/aarch64-linux-gnu (with /lib a symlink to /usr/lib on usrmerge systems).
            # Both have to be collected: Xvfb needs libselinux, libaudit and libcap.
            extract_deb(path, stage, ["usr/lib/aarch64-linux-gnu", "lib/aarch64-linux-gnu"])
        else:
            sys.exit("windows: no rule for " + deb)
    # Flatten the arm64 libraries into lib/ where the Winlator rootfs loader looks for them.
    lib_dst = os.path.join(stage, "lib")
    os.makedirs(lib_dst, exist_ok=True)
    for lib_src in (os.path.join(stage, "usr/lib/aarch64-linux-gnu"), os.path.join(stage, "lib/aarch64-linux-gnu")):
        if not os.path.isdir(lib_src):
            continue
        for n in os.listdir(lib_src):
            src = os.path.join(lib_src, n)
            dst = os.path.join(lib_dst, n)
            if os.path.lexists(dst):
                os.remove(dst)
            if os.path.islink(src):
                os.symlink(os.readlink(src), dst)
            else:
                shutil.copy2(src, dst)
        shutil.rmtree(lib_src)
    usr_lib = os.path.join(stage, "usr/lib")
    if os.path.isdir(usr_lib) and not os.listdir(usr_lib):
        os.rmdir(usr_lib)

    overlay = os.path.join(OUT, "xserver.tar.gz")
    with tarfile.open(overlay, "w:gz") as tar:
        for n in sorted(os.listdir(stage)):
            tar.add(os.path.join(stage, n), arcname=n, recursive=True)
    for n in ("rootfs.tar.zst", "box64.tzst", "box64rc", "xserver.tar.gz"):
        p = os.path.join(OUT, n)
        print("windows: %-16s %10d bytes" % (n, os.path.getsize(p)), flush=True)


if __name__ == "__main__":
    main()
