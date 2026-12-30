#!/usr/bin/env python3
"""Build the :idroid Gradle module from the pinned iDroid sources.

iDroid (https://github.com/tiann/iDroid, GPL-3.0) is not stored in this
repository. Its source archive for the pinned release tag (v0.14.1) is fetched
at build time, checked against its SHA-256, and transformed into
build/idroid-module: the Java app is renamed to the Multi-Android package,
every resource gets an idroid_ prefix, and the manifest is reduced to a
library manifest with no launcher and no exported entry points. The native
programs and the guest/Metal assets of the same release (the parts that need
Xcode/macOS to build) are taken from the official v0.14.1 APK, also checked
against its SHA-256. The result is compiled into Multi-Android as the :idroid
module, so iOS runs inside the same APK and no external app is needed."""

import hashlib, os, re, shutil, sys, tarfile, urllib.request, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TAG = "v0.14.1"
COMMIT = "98d6e2f2e02f0b9f2dd439477de68e1fd08344b9"
SRC_URL = "https://github.com/tiann/iDroid/archive/%s.tar.gz" % COMMIT
SRC_SHA256 = "a8df4828c6dd3f998c6400dfdaa562a19a81cd6ce1f646e5dd694186d8ba0e58"
APK_URL = "https://github.com/tiann/iDroid/releases/download/%s/iDroid-%s.apk" % (TAG, TAG)
APK_SHA256 = "9ba070c3219b84fbe05c4b816082b4c075cf97fd69239fcdcf19f40a0f522732"
OLD = "dev.idroid.panel"
NEW = "com.cameleonnbss.multiandroid.idroid"
CACHE_SRC = os.path.join(ROOT, "build", "idroid", "idroid-src.tar.gz")
CACHE_APK = os.path.join(ROOT, "build", "idroid", "idroid.apk")
OUT = os.path.join(ROOT, "build", "idroid-module", "src", "main")
HIDDEN = os.path.join(ROOT, "build", "idroid-module", "hidden-api")
MARK = os.path.join(ROOT, "build", "idroid", "synced")
PREFIX = "idroid_"


def script_hash():
    return hashlib.sha256(open(__file__, "rb").read()).hexdigest()


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()


def download(url, cache, want, what):
    os.makedirs(os.path.dirname(cache), exist_ok=True)
    if os.path.isfile(cache) and sha256_file(cache) == want:
        return
    print("idroid: downloading pinned %s (%s)" % (what, url), flush=True)
    tmp = cache + ".part"
    for attempt in range(4):
        try:
            with urllib.request.urlopen(url, timeout=180) as r, open(tmp, "wb") as f:
                shutil.copyfileobj(r, f, 1024 * 1024)
            break
        except Exception:
            if attempt == 3:
                raise
    got = sha256_file(tmp)
    if got != want:
        os.remove(tmp)
        sys.exit("idroid: SHA-256 mismatch for %s: %s (wanted %s)" % (url, got, want))
    os.replace(tmp, cache)


def prefixed(name):
    return name if name.startswith(PREFIX) else PREFIX + name


REF_TYPES = "string|drawable|color|style|array|bool|integer|dimen|font|raw|anim|xml|menu|layout|plurals|attr|mipmap|fraction|id"
REF_RE = re.compile(r"(@\+?(?:" + REF_TYPES + r")/)([A-Za-z0-9_.]+)")
DEF_TAGS = "string|plurals|color|dimen|bool|integer|array|string-array|integer-array|attr|declare-styleable|style|fraction"
DEF_RE = re.compile(r"(<(?:" + DEF_TAGS + r")\b[^>]*?\bname=\")([^\"]+)(\")")


def fix_text_terms(text):
    for a, b in (("Non testé", "Non vérifié"), ("non testé", "non vérifié"),
                 ("Not tested", "Not checked"), ("not tested", "not checked"),
                 ("Untested", "Unchecked"), ("untested", "unchecked")):
        text = text.replace(a, b)
    return text


def transform_res(text):
    text = REF_RE.sub(lambda m: m.group(0) if m.group(2).startswith(PREFIX) else m.group(1) + prefixed(m.group(2)), text)
    text = DEF_RE.sub(lambda m: m.group(0) if m.group(2).startswith(PREFIX) else m.group(1) + prefixed(m.group(2)) + m.group(3), text)
    # <item name="..." type="id"/> defines an id; style <item name="android:..."> is an attribute.
    def id_item(m):
        tag = m.group(0)
        if 'type="id"' not in tag:
            return tag
        return re.sub(r'\bname="([^"]+)"', lambda n: 'name="' + prefixed(n.group(1)) + '"', tag, count=1)
    text = re.sub(r"<item\b[^>]*>", id_item, text)
    return fix_text_terms(text)


def collect_res_sets(tar, base):
    """Return {R type: {field name}} for every resource the sources define."""
    sets = {}
    def add(kind, name):
        sets.setdefault(kind, set()).add(name)

    tag_type = {
        "string": "string", "plurals": "plurals", "color": "color", "dimen": "dimen",
        "bool": "bool", "integer": "integer", "array": "array", "string-array": "array",
        "integer-array": "array", "attr": "attr", "declare-styleable": "styleable",
        "style": "style", "fraction": "fraction",
    }
    for m in tar.getmembers():
        if not m.isfile() or not m.name.startswith(base + "app/res/"):
            continue
        rel = m.name[len(base + "app/res/"):]
        if not rel.endswith(".xml"):
            continue
        text = tar.extractfile(m).read().decode("utf-8", "replace")
        if rel.startswith("values") and "/" in rel:
            for t in re.finditer(r"<(" + "|".join(sorted(tag_type, key=len, reverse=True)) + r")\b[^>]*?\bname=\"([^\"]+)\"", text):
                kind = tag_type[t.group(1)]
                name = t.group(2).replace(".", "_") if kind == "style" else t.group(2)
                add(kind, name)
            for t in re.finditer(r"<item\b[^>]*>", text):
                tag = t.group(0)
                if 'type="id"' in tag:
                    n = re.search(r'\bname="([^"]+)"', tag)
                    if n:
                        add("id", n.group(1))
        elif rel.startswith("drawable") or rel.startswith("mipmap") or rel.startswith("anim") or rel.startswith("xml") or rel.startswith("raw") or rel.startswith("layout") or rel.startswith("menu") or rel.startswith("font"):
            top = rel.split("/")[0]
            kind = top.split("-")[0]
            name = os.path.basename(rel).rsplit(".", 1)[0]
            add(kind, name)
    return sets


R_REF_RE = re.compile(r"(?<![\w.])R\.(string|plurals|color|dimen|bool|integer|array|attr|styleable|style|id|drawable|mipmap|anim|xml)\.([A-Za-z0-9_]+)")


def transform_java(text, sets):
    text = fix_text_terms(text)
    # iDroid's own updater: no GitHub release check, no APK download, no external links.
    text = text.replace("    static void onLaunch(Activity a) {\n",
                        "    static void onLaunch(Activity a) {\n        if (multiAndroidUpdatesDisabled()) return;\n", 1)
    text = text.replace("    static void check(Context c, Result result) {\n",
                        "    static void check(Context c, Result result) {\n        if (multiAndroidUpdatesDisabled()) { result.done(null, null); return; }\n", 1)
    text = text.replace("    static void offer(Activity a, Release r, boolean atLaunch) {\n",
                        "    static void offer(Activity a, Release r, boolean atLaunch) {\n        if (multiAndroidUpdatesDisabled()) return;\n", 1)
    text = text.replace("    static void open(Context c, String url) {\n",
                        "    static void open(Context c, String url) {\n        if (multiAndroidUpdatesDisabled()) return;\n", 1)
    if "multiAndroidUpdatesDisabled()" in text and "private static boolean multiAndroidUpdatesDisabled" not in text:
        text = text.replace("    private UpdateCheck() {}\n",
                            "    private UpdateCheck() {}\n\n    private static boolean multiAndroidUpdatesDisabled() { return true; }\n", 1)
    # Do not show GitHub links on the About page.
    text = re.sub(r"\n\s*row\(g, getString\(R\.string\.about_(?:site|source|releases)\)[^\n]*;", "", text)
    # Own package and authorities.
    text = text.replace(
        'Uri.parse("content://" + c.getPackageName() + ".watchsettings")',
        'Uri.parse("content://" + "%s.watchsettings")' % NEW,
    )
    text = text.replace(OLD, NEW)
    # Resource names get the idroid_ prefix.
    def rr(m):
        kind, field = m.group(1), m.group(2)
        if field in sets.get(kind, ()):
            return "R.%s.%s%s" % (kind, PREFIX, field)
        return m.group(0)
    text = R_REF_RE.sub(rr, text)
    # Private data of iDroid under files/idroid, apart from Multi-Android's own.
    text = re.sub(r"\b([A-Za-z_][A-Za-z0-9_]*)\.getFilesDir\(\)", r"IdroidPaths.files(\1)", text)
    text = re.sub(r"(?<![\w.])getFilesDir\(\)", "IdroidPaths.files(this)", text)
    return text


def inject_local_ipsw(text):
    """MainActivity accepts an IPSW from Multi-Android's FileProvider and starts iDroid's local install."""
    if "handleMultiAndroidLocalIpsw" in text:
        return text
    text = text.replace(
        "    protected void onCreate(Bundle savedInstanceState) {\n        super.onCreate(savedInstanceState);\n",
        "    protected void onCreate(Bundle savedInstanceState) {\n        super.onCreate(savedInstanceState);\n"
        "        if (handleMultiAndroidLocalIpsw(getIntent())) return;\n", 1)
    text = text.replace(
        "    protected void onNewIntent(android.content.Intent intent) {\n        super.onNewIntent(intent);\n",
        "    protected void onNewIntent(android.content.Intent intent) {\n        super.onNewIntent(intent);\n"
        "        if (handleMultiAndroidLocalIpsw(intent)) return;\n", 1)
    method = '''
    private boolean handleMultiAndroidLocalIpsw(android.content.Intent intent) {
        if (intent == null || !intent.getBooleanExtra("com.cameleonnbss.multiandroid.idroid.LOCAL_IPSW", false)) return false;
        intent.removeExtra("com.cameleonnbss.multiandroid.idroid.LOCAL_IPSW");
        android.net.Uri uri = intent.getData();
        if (uri == null) return false;
        try {
            DownloadService.startLocal(getApplicationContext(), uri);
            android.content.Intent setup = new android.content.Intent(this, SetupActivity.class);
            setup.putExtra(SetupActivity.FIRMWARE_STEP, true);
            startActivity(setup);
        } catch (RuntimeException e) {
            android.util.Log.w("iDroid", "Cannot start local IPSW install", e);
        }
        finish();
        return true;
    }
'''
    idx = text.rfind("\n}")
    if idx < 0:
        raise SystemExit("idroid: cannot find MainActivity end")
    return text[:idx] + "\n" + method + text[idx:]


def transform_manifest(text):
    text = text.replace(OLD, NEW)
    text = re.sub(r"\s*package=\"[^\"]*\"", "", text)
    text = re.sub(r"\s*<uses-sdk\b[^>]*/>", "", text)
    text = re.sub(r"<intent-filter>.*?</intent-filter>\s*", "", text, flags=re.S)
    text = re.sub(r"<application\b[^>]*>", "<application>", text, count=1)
    text = text.replace('android:exported="true"', 'android:exported="false"')
    text = transform_res(text)
    return text


IDROID_PATHS = '''package %s;

import android.content.Context;
import java.io.File;

/** iDroid's private data inside Multi-Android, kept apart from Multi-Android's own files. */
final class IdroidPaths {
    private IdroidPaths() { }

    static File files(Context c) {
        File d = new File(c.getFilesDir(), "idroid");
        d.mkdirs();
        return d;
    }
}
''' % NEW


def generate():
    if os.path.isfile(MARK):
        try:
            if open(MARK).read().strip() == "%s %s %s" % (COMMIT, APK_SHA256, script_hash()):
                return
        except OSError:
            pass
    download(SRC_URL, CACHE_SRC, SRC_SHA256, "iDroid sources %s" % TAG)
    download(APK_URL, CACHE_APK, APK_SHA256, "iDroid %s APK (native runtime and guest assets)" % TAG)

    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    if os.path.isdir(HIDDEN):
        shutil.rmtree(HIDDEN)
    os.makedirs(OUT)
    os.makedirs(HIDDEN)
    base = "iDroid-%s/" % COMMIT

    with tarfile.open(CACHE_SRC, "r:gz") as tar:
        sets = collect_res_sets(tar, base)
        java_dir = os.path.join(OUT, "java", *NEW.split("."))
        os.makedirs(java_dir)
        libs_dir = os.path.join(OUT, "libs")
        os.makedirs(libs_dir)
        res_dir = os.path.join(OUT, "res")
        os.makedirs(res_dir)

        for m in tar.getmembers():
            if not m.isfile():
                continue
            name = m.name
            if not name.startswith(base):
                continue
            rel = name[len(base):]
            data = tar.extractfile(m).read()
            if rel.startswith("app/src/") and rel.endswith(".java"):
                src = rel[len("app/src/dev/idroid/panel/"):] if rel.startswith("app/src/dev/idroid/panel/") else None
                if src is None:
                    continue
                text = transform_java(data.decode("utf-8"), sets)
                if src == "MainActivity.java":
                    text = inject_local_ipsw(text)
                open(os.path.join(java_dir, src), "w", encoding="utf-8", newline="").write(text)
            elif rel.startswith("app/hidden-api/") and rel.endswith(".java"):
                dst = os.path.join(HIDDEN, rel[len("app/hidden-api/"):])
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                open(dst, "wb").write(data)
            elif rel.startswith("app/libs/runtime/") and rel.endswith(".jar"):
                fn = os.path.basename(rel)
                if fn.startswith("androidx-annotation-"):
                    continue
                open(os.path.join(libs_dir, fn), "wb").write(data)
            elif rel.startswith("app/res/"):
                r = rel[len("app/res/"):]
                top = r.split("/")[0]
                fn = os.path.basename(r)
                if top.startswith("values"):
                    out_rel = r
                    if fn.endswith(".xml"):
                        data = transform_res(data.decode("utf-8")).encode("utf-8")
                elif top.startswith("drawable") or top.startswith("mipmap") or top in ("anim", "xml", "raw", "layout", "menu", "font"):
                    out_rel = os.path.join(top, prefixed(fn))
                    if fn.endswith(".xml"):
                        data = transform_res(data.decode("utf-8")).encode("utf-8")
                else:
                    out_rel = r
                dst = os.path.join(res_dir, out_rel)
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                open(dst, "wb").write(data)
            elif rel == "app/AndroidManifest.xml":
                open(os.path.join(OUT, "AndroidManifest.xml"), "w", encoding="utf-8").write(
                    transform_manifest(data.decode("utf-8")))

    open(os.path.join(java_dir, "IdroidPaths.java"), "w", encoding="utf-8").write(IDROID_PATHS)

    # Native programs and guest/Metal assets of the official release APK.
    jni_dir = os.path.join(OUT, "jniLibs", "arm64-v8a")
    assets_dir = os.path.join(OUT, "assets")
    os.makedirs(jni_dir)
    os.makedirs(assets_dir)
    with zipfile.ZipFile(CACHE_APK) as z:
        for zname in z.namelist():
            if zname.startswith("lib/arm64-v8a/") and zname.endswith(".so"):
                fn = os.path.basename(zname)
                with open(os.path.join(jni_dir, fn), "wb") as f:
                    shutil.copyfileobj(z.open(zname), f, 1024 * 1024)
            elif zname.startswith("assets/") and not zname.endswith("/"):
                rel = zname[len("assets/"):]
                if rel.startswith("/") or ".." in rel.split("/"):
                    continue
                dst = os.path.join(assets_dir, rel)
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                with open(dst, "wb") as f:
                    shutil.copyfileobj(z.open(zname), f, 1024 * 1024)

    os.makedirs(os.path.dirname(MARK), exist_ok=True)
    open(MARK, "w").write("%s %s %s" % (COMMIT, APK_SHA256, script_hash()))
    print("idroid: module generated in", OUT, flush=True)


if __name__ == "__main__":
    generate()
