import math, os
from PIL import Image, ImageDraw, ImageFont, ImageFilter

REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
FONT_R = "/tmp/DejaVuSans.ttf"
FONT_B = "/tmp/DejaVuSans-Bold.ttf"
import urllib.request
for _p in (FONT_R, FONT_B):
    if not os.path.exists(_p):
        urllib.request.urlretrieve("https://cdn.jsdelivr.net/npm/dejavu-fonts-ttf@2.37.3/ttf/" + os.path.basename(_p), _p)

def font(path, size):
    return ImageFont.truetype(path, size)

def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))

def hexc(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i+2], 16) for i in (0, 2, 4))

def diag_gradient(w, h, stops):
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            t = (x / max(1, w - 1) + y / max(1, h - 1)) / 2.0
            for i in range(len(stops) - 1):
                p0, c0 = stops[i]
                p1, c1 = stops[i + 1]
                if p0 <= t <= p1:
                    px[x, y] = lerp(c0, c1, (t - p0) / max(1e-6, p1 - p0))
                    break
            else:
                px[x, y] = stops[-1][1]
    return img

def hor_gradient(w, h, colors):
    img = Image.new("RGB", (w, h))
    px = img.load()
    n = len(colors) - 1
    for x in range(w):
        t = x / max(1, w - 1) * n
        i = min(n - 1, int(t)); f = t - i
        c = lerp(colors[i], colors[i + 1], f)
        for y in range(h):
            px[x, y] = c
    return img

def rounded_mask(w, h, r):
    m = Image.new("L", (w, h), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, w - 1, h - 1], radius=r, fill=255)
    return m

def rotated_rect(base, cx, cy, w, h, radius, angle, fill=None, outline=None, width=0):
    side = int(math.hypot(w, h)) + 20
    layer = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    box = [side/2 - w/2, side/2 - h/2, side/2 + w/2, side/2 + h/2]
    d.rounded_rectangle(box, radius=radius, fill=fill, outline=outline, width=width)
    layer = layer.rotate(-angle, resample=Image.BICUBIC, expand=False)
    base.alpha_composite(layer, (int(cx - side/2), int(cy - side/2)))

def grad_text(text, fnt, colors):
    bbox = fnt.getbbox(text)
    w = bbox[2] - bbox[0] + 8
    h = bbox[3] - bbox[1] + 8
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).text((4 - bbox[0], 4 - bbox[1]), text, font=fnt, fill=255)
    gr = hor_gradient(w, h, colors)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out.paste(gr, (0, 0), mask)
    return out

def draw_symbol(canvas, scale, ox, oy):
    W, H = canvas.size
    def p(x, y):
        return (ox + x * scale, oy + y * scale)
    cx, cy = p(270, 238)
    rotated_rect(canvas, cx, cy, 236 * scale, 236 * scale, 60 * scale, 8,
                 outline=(129, 140, 248, 100), width=max(2, int(10 * scale)))
    cx, cy = p(246, 266)
    s = 236 * scale
    side = int(s * 1.5) + 24
    layer = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    box = [side/2 - s/2, side/2 - s/2, side/2 + s/2, side/2 + s/2]
    d.rounded_rectangle(box, radius=60 * scale, fill=(12, 19, 38, 255), outline=(129, 140, 248, 255), width=max(2, int(12 * scale)))
    stroke = Image.new("L", (side, side), 0)
    ds = ImageDraw.Draw(stroke)
    ds.rounded_rectangle(box, radius=60 * scale, outline=255, width=max(2, int(12 * scale)))
    grad = hor_gradient(side, side, [hexc("22d3ee"), hexc("818cf8"), hexc("e879f9")]).convert("RGBA")
    stroke_grad = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    stroke_grad.paste(grad, (0, 0), stroke)
    layer.alpha_composite(stroke_grad)
    fs = max(8, int(104 * scale))
    tf = font(FONT_B, fs)
    txt = grad_text("MA", tf, [hexc("22d3ee"), hexc("818cf8"), hexc("e879f9")])
    layer.alpha_composite(txt, (int(side/2 - txt.size[0]/2), int(side/2 - txt.size[1]/2)))
    layer = layer.rotate(6, resample=Image.BICUBIC, expand=False)
    canvas.alpha_composite(layer, (int(cx - side/2), int(cy - side/2)))
    d2 = ImageDraw.Draw(canvas)
    for (x, y, r, col) in [(392, 132, 22, "22d3ee"), (420, 200, 14, "818cf8"), (394, 264, 14, "e879f9")]:
        px, py = p(x, y)
        rr = r * scale
        d2.ellipse([px - rr, py - rr, px + rr, py + rr], fill=hexc(col) + (255,))
    glow = canvas.filter(ImageFilter.GaussianBlur(max(1, int(3 * scale))))
    out = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    out.alpha_composite(glow)
    out.alpha_composite(canvas)
    return out

def render_icon(size=512, with_bg=True, content_frac=1.0):
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    if with_bg:
        bg = diag_gradient(size, size, [(0.0, hexc("070b18")), (0.6, hexc("121b38")), (1.0, hexc("241050"))])
        mask = rounded_mask(size, size, int(size * 112 / 512))
        canvas.paste(bg, (0, 0), mask)
    scale = size * content_frac / 512.0
    ox = (size - 512 * scale) / 2
    oy = (size - 512 * scale) / 2
    sym = draw_symbol(Image.new("RGBA", (size, size), (0, 0, 0, 0)), scale, ox, oy)
    canvas.alpha_composite(sym)
    return canvas

def save_icon(im, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path, "PNG", optimize=True)

# --- icons ---
full = render_icon(1024, True, 1.0)
save_icon(full.resize((512, 512), Image.LANCZOS), os.path.join(REPO, "docs/branding/icon.png"))
for d, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
    save_icon(full.resize((px, px), Image.LANCZOS), os.path.join(REPO, f"app/src/main/res/mipmap-{d}/icon.png"))
for d, px in [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]:
    fg = render_icon(px * 2, False, 0.66).resize((px, px), Image.LANCZOS)
    save_icon(fg, os.path.join(REPO, f"app/src/main/res/mipmap-{d}/ic_launcher_foreground.png"))

# --- banner ---
W, H = 1280, 420
b = Image.new("RGBA", (W, H), (0, 0, 0, 0))
bg = diag_gradient(W, H, [(0.0, hexc("070b18")), (0.55, hexc("101a33")), (1.0, hexc("1a1040"))])
b.paste(bg, (0, 0), rounded_mask(W, H, 28))
for (cx, cy, r, col, a) in [(1090, 70, 260, hexc("22d3ee"), 90), (190, 390, 280, hexc("e879f9"), 70)]:
    orb = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    od = ImageDraw.Draw(orb)
    od.ellipse([cx - r, cy - r, cx + r, cy + r], fill=col + (a,))
    orb = orb.filter(ImageFilter.GaussianBlur(120))
    b.alpha_composite(orb)
sym_small = Image.new("RGBA", (W, H), (0, 0, 0, 0))
scale = 180 / 512.0
ox, oy = 66, 96
sym_small = draw_symbol(sym_small, scale, ox, oy)
b.alpha_composite(sym_small)
d = ImageDraw.Draw(b)
d.text((300, 84), "MULTI-ANDROID", font=font(FONT_B, 72), fill=hexc("f8fafc"))
bar = hor_gradient(238, 6, [hexc("22d3ee"), hexc("818cf8"), hexc("e879f9")]).convert("RGBA")
b.alpha_composite(bar, (302, 172))
d = ImageDraw.Draw(b)
d.text((302, 194), "All your systems. One app on Android.", font=font(FONT_R, 25), fill=hexc("a5b4fc"))
pills = [("HarmonyOS 7", 176, "22d3ee"), ("iOS (iDroid)", 148, "818cf8"), ("Android (AEmulator)", 208, "e879f9"), ("Linux", 96, "4ade80"), ("Windows", 116, "fbbf24")]
x = 300; py = 268
f17 = font(FONT_B, 16)
for label, w, col in pills:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dl = ImageDraw.Draw(layer)
    dl.rounded_rectangle([x, py - 18, x + w, py + 18], radius=18, fill=hexc("0d1428"), outline=hexc(col) + (190,), width=2)
    dl.ellipse([x + 15, py - 5, x + 25, py + 5], fill=hexc(col))
    dl.text((x + 34, py - 9), label, font=f17, fill=hexc("e2e8f0"))
    b.alpha_composite(layer)
    x += w + 14
d = ImageDraw.Draw(b)
d.text((303, 366), "Firmware downloader · no root · open source · fork of Droidmony", font=font(FONT_R, 15), fill=hexc("64748b"))
os.makedirs(os.path.join(REPO, "docs/branding"), exist_ok=True)
b.save(os.path.join(REPO, "docs/branding/banner.png"), "PNG", optimize=True)

# --- UI mockup screenshots ---
BG = hexc("070b18"); CARD = hexc("121a30"); TEXT = hexc("e8eef9"); MUTED = hexc("9aa8c7"); ACC = hexc("818cf8"); BORDER = hexc("1e2a4a")
OK = hexc("4ade80"); MAY = hexc("fbbf24"); NO = hexc("f87171")

def badge(d, x, y, label, col, fnt):
    w = d.textlength(label, font=fnt) + 18
    d.rounded_rectangle([x, y, x + w, y + 26], radius=7, fill=hexc("232a5c"), outline=col, width=1)
    d.text((x + 9, y + 5), label, font=fnt, fill=col)
    return w

def wrap(d, text, fnt, width):
    words = text.split(); lines = []; cur = ""
    for w in words:
        t = (cur + " " + w).strip()
        if d.textlength(t, font=fnt) <= width: cur = t
        else:
            if cur: lines.append(cur)
            cur = w
    if cur: lines.append(cur)
    return lines

def screenshot_home(path):
    W, H = 720, 1420
    im = Image.new("RGBA", (W, H), BG + (255,))
    d = ImageDraw.Draw(im)
    P = 28
    d.text((P, 44), "Multi-Android", font=font(FONT_B, 46), fill=ACC)
    d.text((P, 102), "Every platform in one single app.", font=font(FONT_R, 22), fill=MUTED)
    d.text((P, 130), "Everything happens inside the app.", font=font(FONT_R, 22), fill=MUTED)
    for i in range(3):
        d.ellipse([W - P - 14, 52 + i * 14, W - P - 4, 62 + i * 14], fill=TEXT)
    y = 190
    d.rounded_rectangle([P, y, W - P, y + 108], radius=20, fill=CARD, outline=BORDER, width=2)
    d.text((P + 20, y + 16), "Your phone", font=font(FONT_B, 22), fill=TEXT)
    badge(d, P + 20, y + 54, "MediaTek", ACC, font(FONT_B, 16))
    badge(d, P + 130, y + 54, "Android 15 · SDK 35", ACC, font(FONT_B, 16))
    badge(d, P + 380, y + 54, "arm64", OK, font(FONT_B, 16))
    d.text((P + 20, y + 86), "Vivo X200 Pro · Immortalis-G925", font=font(FONT_R, 15), fill=MUTED)
    y += 132
    d.text((P, y), "Platforms", font=font(FONT_B, 32), fill=TEXT)
    y += 52
    rows = [
        ("H", "HarmonyOS", "Built-in engine, firmware from HUAWEI servers.", "Compatible", OK),
        ("i", "iOS", "Built-in iDroid engine: import an IPSW and start iOS.", "Compatible", OK),
        ("A", "Android", "AEmulator, custom ROMs, GSI and OEM firmware.", "Compatible", OK),
        (">_", "Linux", "proot module: Alpine, Debian, Ubuntu, Arch, Kali.", "Compatible", OK),
        ("W", "Windows", "Wine + Box64 apps and games. Full Windows: Incompatible.", "Peut fonctionner", MAY),
    ]
    for glyph, title, desc, status, col in rows:
        h = 152
        d.rounded_rectangle([P, y, W - P, y + h], radius=20, fill=CARD, outline=BORDER, width=2)
        d.rounded_rectangle([P + 20, y + 22, P + 84, y + 86], radius=16, fill=hexc("232a5c"))
        fg = font(FONT_B, 28 if len(glyph) == 1 else 20)
        tw = d.textlength(glyph, font=fg)
        d.text((P + 52 - tw / 2, y + 38 if len(glyph) == 1 else y + 42), glyph, font=fg, fill=ACC)
        d.text((P + 104, y + 20), title, font=font(FONT_B, 28), fill=TEXT)
        lines = wrap(d, desc, font(FONT_R, 18), W - P - (P + 104) - 20)
        for i, ln in enumerate(lines[:2]):
            d.text((P + 104, y + 58 + i * 24), ln, font=font(FONT_R, 18), fill=MUTED)
        badge(d, P + 104, y + 112, status, col, font(FONT_B, 16))
        d.text((W - P - 40, y + 106), "→", font=font(FONT_B, 30), fill=ACC)
        y += h + 16
    d.text((P, y + 6), "Catalogue: official sources for every platform.", font=font(FONT_R, 16), fill=hexc("66708c"))
    im.convert("RGB").save(path, "PNG", optimize=True)

def screenshot_about(path):
    W, H = 720, 1340
    im = Image.new("RGBA", (W, H), BG + (255,))
    d = ImageDraw.Draw(im)
    P = 28
    d.text((P, 44), "<  Home", font=font(FONT_B, 22), fill=ACC)
    d.text((P, 92), "About", font=font(FONT_B, 44), fill=TEXT)
    y = 168
    d.rounded_rectangle([P, y, W - P, y + 210], radius=20, fill=CARD, outline=BORDER, width=2)
    d.text((P + 24, y + 22), "Multi-Android", font=font(FONT_B, 36), fill=ACC)
    badge(d, P + 24, y + 74, "Version 0.6.0", ACC, font(FONT_B, 17))
    badge(d, P + 190, y + 74, "AGPL-3.0", hexc("e879f9"), font(FONT_B, 17))
    for i, ln in enumerate(wrap(d, "Every platform in one single Android app. HarmonyOS, iOS (iDroid), Android (AEmulator), Linux (proot) and Windows (Wine + Box64), integrated with no external APK.", font(FONT_R, 19), W - 2 * P - 48)):
        d.text((P + 24, y + 118 + i * 25), ln, font=font(FONT_R, 19), fill=MUTED)
    y += 234
    d.text((P, y), "Built-in engines", font=font(FONT_B, 30), fill=TEXT)
    y += 48
    engines = [
        ("HarmonyOS engine", "Built-in container and firmware downloader", "AGPL-3.0"),
        ("AEmulator", "Android emulator (patched QEMU)", "GPL-3.0"),
        ("iDroid", "iOS runtime", "GPL-3.0"),
        ("proot · Alpine", "Linux terminal and distributions", "GPL-2.0 · MIT"),
        ("Wine · Box64", "Windows applications and games", "LGPL-2.1 · MIT"),
    ]
    for name, role, lic in engines:
        d.rounded_rectangle([P, y, W - P, y + 88], radius=16, fill=CARD, outline=BORDER, width=2)
        d.ellipse([P + 20, y + 26, P + 56, y + 62], fill=hexc("232a5c"))
        d.ellipse([P + 34, y + 40, P + 42, y + 48], fill=ACC)
        d.text((P + 74, y + 16), name, font=font(FONT_B, 23), fill=TEXT)
        d.text((P + 74, y + 48), role, font=font(FONT_R, 17), fill=MUTED)
        lw = d.textlength(lic, font=font(FONT_B, 15)) + 18
        d.rounded_rectangle([W - P - 18 - lw, y + 30, W - P - 18, y + 58], radius=8, fill=hexc("232a5c"))
        d.text((W - P - 18 - lw + 9, y + 36), lic, font=font(FONT_B, 15), fill=ACC)
        y += 100
    y += 6
    d.rounded_rectangle([P, y, P + 320, y + 64], radius=18, fill=ACC)
    d.text((P + 28, y + 19), "GitHub repository >", font=font(FONT_B, 22), fill=hexc("0b1024"))
    d.rounded_rectangle([P + 336, y, W - P, y + 64], radius=18, fill=CARD, outline=ACC, width=2)
    d.text((P + 360, y + 19), "Review permissions", font=font(FONT_B, 22), fill=ACC)
    y += 100
    d.text((P, y), "Source code on github.com/cameleonnbss/Multi-Android", font=font(FONT_R, 16), fill=hexc("66708c"))
    im.convert("RGB").save(path, "PNG", optimize=True)

os.makedirs(os.path.join(REPO, "docs/screenshots"), exist_ok=True)
screenshot_home(os.path.join(REPO, "docs/screenshots/home.png"))
screenshot_about(os.path.join(REPO, "docs/screenshots/about.png"))
print("done")
