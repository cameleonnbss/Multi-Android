#!/usr/bin/env python3
"""Build the :aemu Gradle module from the pinned AEmulator sources.

The AEmulator checkout is about 530 MB (guest engines, kernels, prebuilt
libraries). It is not stored in this repository: the source archive is fetched
at build time, checked against its SHA-256, and transformed into
build/aemu-module. The generated module is compiled into Multi-Android, so
AEmulator is a library inside the same APK and no external app is needed."""
import hashlib, os, re, shutil, sys, tarfile, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
COMMIT = "3b97ed585e484395c455aca7338d7ddcbf955d9f"
URL = "https://github.com/uxazu/AEmulator/archive/%s.tar.gz" % COMMIT
SHA256 = "482b022d51e3a2d727b375d5272d825cff82e44dae2b668483cee4325d83aed6"
OLD = "app.aemu"
NEW = "com.cameleonnbss.multiandroid.aemu"
CACHE = os.path.join(ROOT, "build", "aemu", "aemu-src.tar.gz")
OUT = os.path.join(ROOT, "build", "aemu-module", "src", "main")
MARK = os.path.join(ROOT, "build", "aemu", "synced")


def script_hash():
    return hashlib.sha256(open(__file__, "rb").read()).hexdigest()


def download():
    os.makedirs(os.path.dirname(CACHE), exist_ok=True)
    if os.path.isfile(CACHE):
        h = hashlib.sha256(open(CACHE, "rb").read()).hexdigest()
        if h == SHA256:
            return
    print("aemu: downloading pinned AEmulator sources (%s)" % COMMIT[:12], flush=True)
    tmp = CACHE + ".part"
    for attempt in range(4):
        try:
            with urllib.request.urlopen(URL, timeout=120) as r, open(tmp, "wb") as f:
                shutil.copyfileobj(r, f, 1024 * 1024)
            break
        except Exception:
            if attempt == 3:
                raise
    h = hashlib.sha256(open(tmp, "rb").read()).hexdigest()
    if h != SHA256:
        os.remove(tmp)
        sys.exit("aemu: SHA-256 mismatch for %s: %s" % (URL, h))
    os.replace(tmp, CACHE)


def members(tar, prefix):
    for m in tar.getmembers():
        if m.isfile() and m.name.startswith(prefix):
            yield m, m.name[len(prefix):]


def prefixed(name):
    return name if name.startswith("aemu_") else "aemu_" + name


def transform_res(text):
    # Resource definitions in values*: string, color, style, ... -> aemu_<name>
    text = re.sub(r'(<(?:string|color|style|bool|integer|dimen|array|plurals)\b[^>]*\bname=")([^"]+)(")',
                  lambda m: m.group(1) + prefixed(m.group(2)) + m.group(3), text)
    # References to resources in XML and styles.
    text = re.sub(r'(@(?:string|color|drawable|mipmap|style|xml|array|bool|integer|dimen|font|raw|anim|menu|layout|plurals)/)([A-Za-z0-9_.]+)',
                  lambda m: m.group(1) + prefixed(m.group(2)), text)
    return text


def copy_res(src, dst):
    for base, _, files in os.walk(src):
        rel_dir = os.path.relpath(base, src)
        out_dir = os.path.join(dst, rel_dir) if rel_dir != "." else dst
        os.makedirs(out_dir, exist_ok=True)
        top = rel_dir.split(os.sep)[0]
        for name in files:
            src_file = os.path.join(base, name)
            out_name = name
            if top.startswith("drawable") or top.startswith("mipmap") or top == "xml":
                out_name = prefixed(name)
            data = open(src_file, "rb").read()
            if out_name.endswith(".xml"):
                data = transform_res(data.decode("utf-8")).encode("utf-8")
            open(os.path.join(out_dir, out_name), "wb").write(data)


UPDATE_STUB = '''package __NEW__.update

import android.content.Context
import java.io.File
import java.util.Locale

data class ReleaseInfo(
    val versionName: String = "",
    val tagName: String = "",
    val title: String = "",
    val body: String = "",
    val downloadUrl: String = "",
    val fileName: String = "",
    val sizeBytes: Long = 0
)

sealed interface UpdateState {
    object Idle : UpdateState
    object Checking : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class UpToDate(val currentVersion: String, val latestTag: String) : UpdateState
    data class Downloading(val release: ReleaseInfo, val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : UpdateState
    data class ReadyToInstall(val release: ReleaseInfo, val file: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

/** Updates are handled by Multi-Android's own release channel; AEmulator never downloads or installs an APK here. */
object AppUpdateManager {
    suspend fun checkLatestRelease(): Result<ReleaseInfo?> = Result.success(null)
    fun isNewerVersion(remote: String, current: String): Boolean = false
    suspend fun downloadApk(ctx: Context, rel: ReleaseInfo, onProgress: (Float, Long, Long) -> Unit): File =
        throw IllegalStateException("APK updates are disabled in Multi-Android")
    fun installApk(ctx: Context, file: File) = Unit
    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
'''.replace("__NEW__", NEW)

MANIFEST = '''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" />
    <uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" />
    <uses-permission android:name="android.permission.VIBRATE" />
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.CAMERA" />
    <uses-feature android:name="android.hardware.camera" android:required="false" />

    <application>
        <activity
            android:name=".ui.MainActivity"
            android:exported="false"
            android:launchMode="singleTop"
            android:theme="@style/aemu_Theme.AEmulator"
            android:windowSoftInputMode="adjustResize" />
        <activity
            android:name=".ui.AppSettingsActivity"
            android:exported="false"
            android:parentActivityName=".ui.MainActivity"
            android:theme="@style/aemu_Theme.AEmulator" />
        <activity
            android:name=".ui.VmActivity"
            android:configChanges="keyboard|keyboardHidden|orientation|screenSize|screenLayout|smallestScreenSize|density|uiMode|navigation"
            android:exported="false"
            android:launchMode="singleTask"
            android:process=":vm"
            android:resizeableActivity="true"
            android:screenOrientation="unspecified"
            android:windowSoftInputMode="adjustResize"
            android:theme="@style/aemu_Theme.AEmulator.Vm" />
        <service
            android:name=".core.Keeper"
            android:exported="false"
            android:foregroundServiceType="specialUse"
            android:process=":vm">
            <property
                android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="Keeps the emulated Android system running" />
        </service>
        <service
            android:name="dev.lk.dhd.BinderSlot"
            android:exported="false"
            android:process=":binder" />
        <service
            android:name="dev.lk.dhd.GlSlot"
            android:exported="false"
            android:process=":gl" />
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.aemu.provider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/aemu_file_paths" />
        </provider>
    </application>
</manifest>
'''


def generate():
    if os.path.isfile(MARK):
        try:
            if open(MARK).read().strip() == COMMIT + " " + script_hash():
                return
        except OSError:
            pass
    download()
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    os.makedirs(OUT)
    base = "AEmulator-%s/app/src/main/" % COMMIT
    with tarfile.open(CACHE, "r:gz") as tar:
        # Kotlin/Java sources, package renamed. GlHost and HostNative keep their original
        # package because libaemugl.so and libaemuhost.so export JNI symbols for it.
        src_out = os.path.join(OUT, "java")
        for m, rel in members(tar, base + "java/"):
            data = tar.extractfile(m).read()
            if rel in ("app/aemu/core/GlHost.kt", "app/aemu/core/HostNative.kt"):
                dst = os.path.join(src_out, rel)
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                open(dst, "wb").write(data)
                kind = "GlHost" if rel.endswith("GlHost.kt") else "HostNative"
                alias = os.path.join(src_out, NEW.replace(".", "/"), "core", kind + ".kt")
                os.makedirs(os.path.dirname(alias), exist_ok=True)
                if kind == "GlHost":
                    wrapper = '''package %s.core

/** Forwards to the JNI holder in app.aemu.core, whose symbol names libaemugl.so exports. */
object GlHost {
    fun start(socket: String): String = %s.core.GlHost.start(socket)
    fun stop() = %s.core.GlHost.stop()
    fun surface(s: android.view.Surface?) = %s.core.GlHost.surface(s)
    fun presented(): Long = %s.core.GlHost.presented()
}
''' % (NEW, OLD, OLD, OLD, OLD)
                else:
                    wrapper = '''package %s.core

/** Forwards to the JNI holder in app.aemu.core, whose symbol names libaemuhost.so exports. */
object HostNative {
    fun limitStackSafe() = %s.core.HostNative.limitStackSafe()
    fun relaxFdsanSafe() = %s.core.HostNative.relaxFdsanSafe()
}
''' % (NEW, OLD, OLD)
                open(alias, "w").write(wrapper)
                continue
            text = data.decode("utf-8").replace(OLD, NEW)
            text = text.replace("R.string.", "R.string.aemu_").replace("R.drawable.", "R.drawable.aemu_")
            if rel.startswith("app/aemu/"):
                rel = NEW.replace(".", "/") + rel[len("app/aemu"):]
            if rel == "app/aemu/update/AppUpdateManager.kt":
                continue
            dst = os.path.join(src_out, rel)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            open(dst, "w", encoding="utf-8").write(text)
        # AEmulator's own update manager would download and install an APK: replace it with a no-op.
        stub = os.path.join(src_out, NEW.replace(".", "/"), "update", "AppUpdateManager.kt")
        os.makedirs(os.path.dirname(stub), exist_ok=True)
        open(stub, "w", encoding="utf-8").write(UPDATE_STUB)

        # Resources: every name gets the aemu_ prefix so nothing collides with Multi-Android's resources.
        res_dir = os.path.join(OUT, "res")
        os.makedirs(res_dir)
        for m, rel in members(tar, base + "res/"):
            if rel.startswith("values/") or rel.startswith("values-") or rel.startswith("drawable") or rel.startswith("mipmap") or rel.startswith("xml/"):
                dst = os.path.join(res_dir, rel)
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                data = tar.extractfile(m).read()
                top = rel.split("/")[0]
                name = os.path.basename(rel)
                if top.startswith("drawable") or top.startswith("mipmap") or top == "xml":
                    name = prefixed(name)
                dst = os.path.join(os.path.dirname(dst), name)
                if name.endswith(".xml"):
                    data = transform_res(data.decode("utf-8")).encode("utf-8")
                open(dst, "wb").write(data)

        # Prebuilt native libraries (arm64-v8a) and guest engine assets stay as they are.
        for part in ("jniLibs/", "assets/"):
            for m, rel in members(tar, base + part):
                dst = os.path.join(OUT, part, rel)
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                with open(dst, "wb") as f:
                    shutil.copyfileobj(tar.extractfile(m), f, 1024 * 1024)

    open(os.path.join(OUT, "AndroidManifest.xml"), "w").write(MANIFEST)
    os.makedirs(os.path.dirname(MARK), exist_ok=True)
    open(MARK, "w").write(COMMIT + " " + script_hash())
    print("aemu: module generated in", OUT, flush=True)


if __name__ == "__main__":
    generate()
