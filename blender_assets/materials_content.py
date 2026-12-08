import math
import os
import random
import struct
import zipfile
import zlib

import mcmodel as mc
from mcmodel import DIRS, Element, F, Model
from new_content import NS, TARGET
from pixelart import C, CLEAR, Canvas, mix
from unleashed_content import DEUTERIUM, disc, grid, raised, ring_of, sprite_outline, sunken

KEYS = []


def R(*hexes):
    return [C(h) for h in hexes]


def tex(A, res, frames, **kw):
    KEYS.append((TARGET, res))
    return A.tex(TARGET, res, frames, **kw)


def clamp(v, lo, hi):
    return lo if v < lo else hi if v > hi else v


def norm(v):
    n = math.sqrt(sum(a * a for a in v)) or 1.0
    return tuple(a / n for a in v)

LIGHT = norm((-0.55, -0.7, 0.55))

METAL = {
    "lead": R("#1d1c2c", "#302f48", "#464663", "#5d5f80", "#777b9c", "#979cb9", "#c6cade"),
    "tungsten": R("#141110", "#25201c", "#37312c", "#4c4640", "#665e56", "#887f74", "#b8ae9f"),
    "lithium": R("#4b3a45", "#76616e", "#9d8794", "#bca9b4", "#d7c8d0", "#ede2e8", "#fffafc"),
    "uranium": R("#151b11", "#283221", "#3b4a32", "#526447", "#6c815f", "#8fa47e", "#c2d4ab"),
    "steel": R("#22262b", "#394047", "#525a64", "#6e7883", "#8e98a3", "#b3bcc5", "#e3e9ee"),
    "iron": R("#3b3631", "#635c55", "#867f77", "#a69f97", "#c3bdb5", "#dcd7d0", "#f3f0eb"),
    "gold": R("#4a2f04", "#7b520b", "#a97b12", "#d5a521", "#eec63d", "#fbe375", "#fff8c6"),
    "copper": R("#3a1b0d", "#64301a", "#8c4a26", "#b56634", "#d98a50", "#f2b880", "#ffe2c4"),
    "tin": R("#363e4d", "#58647a", "#8191a6", "#a3b1c3", "#bfcbda", "#d9e2ec", "#f1f6fb"),
    "bronze": R("#2d1c0a", "#4d3112", "#714f1e", "#93692b", "#b3863b", "#cfa558", "#e8cd8c"),
}

GALENA = dict(k=C("#3a3b44"), d=C("#363c51"), m=C("#525b78"), l=C("#76819f"), h=C("#9ba6c4"), g=C("#cad2e8"))
WOLFRAMITE = dict(k=C("#1c1916"), d=C("#110d0b"), m=C("#221a15"), l=C("#362a21"), s=C("#857a6c"),
                  g=C("#cfc6b7"))
SPODUMENE = dict(k=C("#5b4b54"), d=C("#a3859a"), m=C("#cda9bc"), l=C("#e8cdd9"), h=C("#f8ebf1"),
                 g=C("#ffffff"))
CASSITERITE = dict(k=C("#2a2220"), d=C("#150b08"), m=C("#2c170f"), l=C("#4f2918"), s=C("#a4adb6"),
                   g=C("#f2f5f8"))
PITCHBLENDE = dict(k=C("#19191c"), d=C("#0d0e0f"), m=C("#1c1e21"), l=C("#2e3236"), h=C("#4e555a"),
                   z=C("#34501a"), Y=C("#8fcf1d"), y=C("#cdf545"), w=C("#f4ffb5"))

def read_png(data):
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    pos, idat, plte, trns = 8, b"", None, None
    w = h = bd = ct = il = None
    while pos + 8 <= len(data):
        ln = struct.unpack(">I", data[pos:pos + 4])[0]
        kind, body = data[pos + 4:pos + 8], data[pos + 8:pos + 8 + ln]
        pos += 12 + ln
        if kind == b"IHDR":
            w, h, bd, ct, _, _, il = struct.unpack(">IIBBBBB", body)
        elif kind == b"PLTE":
            plte = body
        elif kind == b"tRNS":
            trns = body
        elif kind == b"IDAT":
            idat += body
        elif kind == b"IEND":
            break
    if bd != 8 or il != 0 or ct not in (0, 2, 3, 4, 6):
        return None
    ch = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ct]
    raw = zlib.decompress(idat)
    stride = w * ch
    prev = bytearray(stride)
    cv = Canvas(w, h)
    i = 0
    for y in range(h):
        f = raw[i]
        line = bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - ch] if x >= ch else 0
            b = prev[x]
            c = prev[x - ch] if x >= ch else 0
            if f == 1:
                line[x] = (line[x] + a) & 255
            elif f == 2:
                line[x] = (line[x] + b) & 255
            elif f == 3:
                line[x] = (line[x] + (a + b) // 2) & 255
            elif f == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        prev = line
        for x in range(w):
            if ct == 6:
                px = tuple(line[x * 4:x * 4 + 4])
            elif ct == 2:
                px = tuple(line[x * 3:x * 3 + 3]) + (255,)
            elif ct == 0:
                px = (line[x], line[x], line[x], 255)
            elif ct == 4:
                px = (line[x * 2], line[x * 2], line[x * 2], line[x * 2 + 1])
            else:
                k = line[x]
                px = tuple(plte[k * 3:k * 3 + 3]) + ((trns[k] if trns and k < len(trns) else 255),)
            cv.set(x, y, px)
    return cv


def vanilla_jars():
    home = os.path.expanduser("~")
    return [p for p in (
        os.path.join(home, ".gradle", "caches", "fabric-loom", "1.20.1", "minecraft-client.jar"),
        os.path.join(os.environ.get("APPDATA", home), ".minecraft", "versions", "1.20.1", "1.20.1.jar"),
    ) if os.path.isfile(p)]


def vanilla_texture(name):
    for jar in vanilla_jars():
        try:
            with zipfile.ZipFile(jar) as z:
                data = z.read("assets/minecraft/textures/block/%s.png" % name)
        except (KeyError, OSError, zipfile.BadZipFile):
            continue
        cv = read_png(data)
        if cv is not None and cv.w == 16 and cv.h == 16:
            return cv
    return None


STANDIN = {"stone": (C("#7d7d7d"), 10, 901), "deepslate": (C("#4f4f52"), 12, 902),
           "deepslate_top": (C("#56565a"), 11, 903)}


def standin(name):
    base, amp, seed = STANDIN.get(name, (C("#6f6f6f"), 8, 909))
    c = Canvas(16, 16, base)
    c.noise(0, 0, 15, 15, amp, seed)
    if name == "deepslate":
        rng = random.Random(seed)
        for y in (2, 6, 10, 13):
            for x in range(16):
                if rng.random() < 0.7:
                    c.set(x, y, mix(c.get(x, y), C("#000000"), 0.3))
    return c


def preview_base(A, name):
    res = "preview/materials_" + name
    if res not in A.scratch_textures:
        A.scratch_tex(res, vanilla_texture(name) or standin(name))
    return NS + res

def stamp(c, rows, x0, y0, pal, occ=None):
    for dy, row in enumerate(rows):
        for dx, ch in enumerate(row):
            if ch != ".":
                c.set(x0 + dx, y0 + dy, pal[ch])
                if occ is not None:
                    occ.add((x0 + dx, y0 + dy))


def cast_shadow(c, occ, col):
    for y in range(16):
        for x in range(16):
            if (x, y) in occ:
                continue
            if (x - 1, y) in occ or (x, y - 1) in occ or (x - 1, y - 1) in occ:
                c.set(x, y, col)


def shade_at(dx, dy, nz, facets, turn=0.0):
    if not facets:
        n = norm((dx, dy, nz * 1.15))
    elif dx * dx + dy * dy < 0.22:
        n = (0.0, 0.0, 1.0)
    else:
        step = 2 * math.pi / facets
        a = round((math.atan2(dy, dx) - turn) / step) * step + turn
        n = norm((math.cos(a) * 0.8, math.sin(a) * 0.8, 0.6))
    return 0.5 + 0.5 * sum(a * b for a, b in zip(n, LIGHT))


def lumps(blobs, ramp, lo=1, hi=6, crease=0.45, outline=True, facets=0, turn=0.0):
    c = Canvas(16, 16)
    for y in range(16):
        for x in range(16):
            best = second = None
            for cx, cy, rx, ry, lift in blobs:
                dx = (x + 0.5 - cx) / rx
                dy = (y + 0.5 - cy) / ry
                r2 = dx * dx + dy * dy
                if r2 > 1.0:
                    continue
                nz = math.sqrt(1.0 - r2)
                cand = (nz * min(rx, ry) + lift, dx, dy, nz)
                if best is None or cand[0] > best[0]:
                    best, second = cand, best
                elif second is None or cand[0] > second[0]:
                    second = cand
            if best is None:
                continue
            _, dx, dy, nz = best
            t = shade_at(dx, dy, nz, facets, turn)
            if second is not None and best[0] - second[0] < crease:
                t -= 0.3
            c.set(x, y, ramp[clamp(lo + int(round(t * (hi - lo))), lo, hi)])
    despeckle(c)
    if outline:
        sprite_outline(c, ramp[0])
    return c


def despeckle(c):
    changed = True
    while changed:
        changed = False
        for y in range(c.h):
            for x in range(c.w):
                if not c.get(x, y)[3]:
                    continue
                n = sum(1 for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))
                        if c.inside(x + dx, y + dy) and c.get(x + dx, y + dy)[3])
                if n < 2:
                    c.set(x, y, CLEAR)
                    changed = True


def wrap(d):
    return (d + 8.0) % 16.0 - 8.0


def cells(seed, n, jitter=0.36):
    rng = random.Random(seed)
    g = int(math.ceil(math.sqrt(n)))
    slots = [(i, j) for j in range(g) for i in range(g)]
    rng.shuffle(slots)
    pts = []
    for i, j in slots[:n]:
        pts.append((((i + 0.5 + rng.uniform(-jitter, jitter)) * 16.0 / g) % 16.0,
                    ((j + 0.5 + rng.uniform(-jitter, jitter)) * 16.0 / g) % 16.0))
    return pts


def nearest2(x, y, pts):
    ds = []
    for i, (px, py) in enumerate(pts):
        dx, dy = wrap(x + 0.5 - px), wrap(y + 0.5 - py)
        ds.append((math.hypot(dx, dy), dx, dy, i))
    ds.sort()
    return ds[0], ds[1]


def glow_of(full, keep):
    g = Canvas(full.w, full.h)
    for y in range(full.h):
        for x in range(full.w):
            p = full.get(x, y)
            if p[3] and keep(x, y, p):
                g.set(x, y, p)
    return g

GALENA_T = {
    "c2": ["hl", "ld"],
    "c3": ["ghl", "hlm", "lmd"],
    "c4": ["ghhl", "hllm", "hlmd", "lmdd"],
}
WOLF_T = {
    "a": ["gsl", "lmd", "mdd"],
    "b": ["gssl", "lmmd", "mddd"],
    "c": ["gs", "lm", "md", "dd"],
    "e": ["gs..", "lms.", ".lmd", "..dd"],
}
SPOD_T = {
    "h5": ["ghhll", "lmmmd"],
    "h4": ["ghll", "lmmd"],
    "v5": ["gl", "hm", "lm", "lm", "md"],
    "v4": ["gl", "hm", "lm", "md"],
    "d4": ["gh..", "hlm.", ".lmd", "..md"],
    "w6": ["ghhhl", "hlllm", "lmmmd"],
    "s2": ["gl"],
}
PITCH_T = {
    "p3": [".h.", "hmd", ".d."],
    "p4": [".hl.", "hlmd", "lmdd", ".dd."],
    "p5": [".hlm.", "hlmmd", "lmmdd", "mmddd", ".ddd."],
}
CASS_T = {
    "a": [".g.", "slm", ".md"],
    "b": [".g..", "slld", ".lmd", "..d."],
    "c": ["gl", "md"],
    "e": ["..g..", ".sld.", "slmdd", ".lmd.", "..d.."],
}

ORE_ART = {
    "tin": (CASS_T, CASSITERITE,
            [("e", 1, 1), ("c", 6, 2), ("a", 5, 5), ("a", 12, 2), ("b", 10, 5), ("c", 13, 9), ("b", 2, 10),
             ("c", 6, 10), ("a", 10, 12)],
            [("b", 2, 2), ("a", 5, 4), ("c", 1, 7), ("e", 9, 1), ("a", 9, 8), ("c", 12, 9), ("b", 11, 11),
             ("a", 3, 11), ("c", 6, 13)]),
    "lead": (GALENA_T, GALENA,
             [("c4", 2, 2), ("c2", 6, 4), ("c3", 10, 1), ("c2", 13, 5), ("c3", 8, 8), ("c2", 11, 11),
              ("c3", 2, 10), ("c2", 5, 13)],
             [("c3", 3, 1), ("c2", 1, 4), ("c4", 9, 4), ("c2", 13, 2), ("c3", 4, 8), ("c2", 7, 12),
              ("c3", 11, 11), ("c2", 1, 12)]),
    "tungsten": (WOLF_T, WOLFRAMITE,
                 [("b", 2, 2), ("c", 8, 1), ("a", 11, 4), ("e", 3, 7), ("a", 9, 9), ("c", 13, 10),
                  ("b", 3, 12)],
                 [("a", 2, 1), ("b", 9, 2), ("c", 6, 5), ("e", 11, 7), ("b", 1, 9), ("a", 7, 11),
                  ("c", 13, 12)]),
    "lithium": (SPOD_T, SPODUMENE,
                [("w6", 2, 2), ("v5", 11, 1), ("d4", 5, 7), ("h4", 9, 10), ("v4", 2, 9), ("s2", 13, 8),
                 ("h5", 4, 13)],
                [("v5", 2, 1), ("v4", 4, 2), ("h5", 8, 3), ("d4", 10, 7), ("w6", 2, 9), ("s2", 9, 12),
                 ("h4", 11, 13)]),
    "uranium": (PITCH_T, PITCHBLENDE,
                [("p5", 2, 2), ("p3", 9, 2), ("p4", 10, 7), ("p3", 5, 9), ("p4", 2, 11), ("p3", 12, 12)],
                [("p4", 1, 1), ("p5", 8, 3), ("p3", 4, 7), ("p4", 11, 10), ("p3", 2, 12), ("p3", 7, 12)]),
}

SPECKS = {
    False: [(3, 3, "y"), (4, 5, "Y"), (6, 2, "w"), (10, 3, "y"), (11, 8, "Y"), (12, 9, "y"), (6, 10, "w"),
            (3, 12, "y"), (4, 14, "Y"), (13, 13, "y"), (8, 6, "Y"), (14, 6, "y")],
    True: [(2, 2, "y"), (3, 3, "w"), (9, 4, "y"), (10, 6, "Y"), (12, 4, "w"), (5, 8, "y"), (12, 11, "y"),
           (13, 12, "w"), (3, 13, "Y"), (8, 13, "y"), (14, 8, "Y"), (7, 1, "y")],
}


def ore_overlay(mineral, deep):
    templates, pal, stone_layout, deep_layout = ORE_ART[mineral]
    c = Canvas(16, 16)
    occ = set()
    for name, x, y in (deep_layout if deep else stone_layout):
        stamp(c, templates[name], x, y, pal, occ)
    cast_shadow(c, occ, pal["k"])
    glow = None
    if mineral == "uranium":
        glow = Canvas(16, 16)
        for x, y, ch in SPECKS[deep]:
            c.set(x, y, pal[ch])
            glow.set(x, y, pal[ch])
    return c, glow

RAW = {
    "tin": (R("#0b0605", "#160b08", "#22110c", "#2f1811", "#3f2118", "#552e21", "#7a5040"), 1409),
    "lead": (R("#14151c", "#232534", "#353a4f", "#4a536e", "#626d8c", "#8490b0", "#b4bfdc"), 1401),
    "tungsten": (R("#0b0907", "#140f0c", "#1e1712", "#2a2019", "#392c22", "#4c3c2e", "#6a5846"), 1403),
    "lithium": (R("#46363f", "#6c5462", "#927587", "#b495a7", "#d2b5c5", "#e9d6e0", "#fbf3f7"), 1405),
    "uranium": (R("#060708", "#0e0f11", "#16181b", "#1f2226", "#2b2f34", "#3d4348", "#5e676e"), 1407),
}
SHEEN = C("#d9cdb8")


def tiled_lumps(seed, ramp, n=7, facets=0):
    rng = random.Random(seed)
    blobs = []
    for cx, cy in cells(seed, n, jitter=0.4):
        r = rng.uniform(4.4, 5.6)
        blobs.append((cx, cy, r * rng.uniform(0.95, 1.12), r * rng.uniform(0.82, 0.97), rng.uniform(0.0, 1.6)))
    copies = [(i, cx + ox, cy + oy, rx, ry, lift) for i, (cx, cy, rx, ry, lift) in enumerate(blobs)
              for ox in (-16, 0, 16) for oy in (-16, 0, 16)]
    top = {}
    for y in range(16):
        for x in range(16):
            best = None
            for i, cx, cy, rx, ry, lift in copies:
                dx = (x + 0.5 - cx) / rx
                dy = (y + 0.5 - cy) / ry
                r2 = dx * dx + dy * dy
                if r2 > 1.0:
                    continue
                nz = math.sqrt(1.0 - r2)
                cand = (nz * min(rx, ry) + lift, i, dx, dy, nz)
                if best is None or cand[0] > best[0]:
                    best = cand
            top[(x, y)] = best
    c = Canvas(16, 16)
    for (x, y), best in top.items():
        if best is None:
            c.set(x, y, ramp[2])
            continue
        h, i, dx, dy, nz = best
        t = shade_at(dx, dy, nz, facets)
        idx = 6 if t > 0.86 else 5 if t > 0.7 else 4 if t > 0.42 else 3
        for ddx, ddy in ((-1, 0), (0, -1)):
            n = top[((x + ddx) % 16, (y + ddy) % 16)]
            if n is not None and n[1] != i and n[0] > h:
                idx = 2
                break
        c.set(x, y, ramp[idx])
    return c

FACETS = {"tin": (4, math.pi / 4), "lead": (4, 0.0), "tungsten": (5, 0.0), "lithium": (6, 0.0),
          "uranium": (0, 0.0)}


def mineral_marks(c, mineral, pts, lit_only=True):
    ramp = RAW[mineral][0]
    for x, y in pts:
        p = c.get(x, y)
        if lit_only and p[3] and p not in ramp[3:]:
            continue
        if mineral == "tin":
            c.set(x, y, CASSITERITE["g"])
            c.set(x + 1, y + 1, CASSITERITE["s"])
        elif mineral == "lead":
            c.set(x, y, ramp[6])
            c.set(x + 1, y, ramp[5])
            c.set(x, y + 1, ramp[5])
            c.set(x + 1, y + 1, ramp[3])
        elif mineral == "tungsten":
            c.set(x, y, SHEEN)
            c.set(x + 1, y, mix(SHEEN, ramp[4], 0.55))
        elif mineral == "uranium":
            c.set(x, y, PITCHBLENDE["Y"])
            c.set(x + 1, y, PITCHBLENDE["z"])
        elif mineral == "lithium":
            c.set(x, y, ramp[6])
            c.set(x + 1, y + 1, ramp[2])


RAW_MARKS = {
    "tin": [(3, 2), (10, 3), (6, 8), (13, 9), (2, 12), (9, 13)],
    "lead": [(3, 3), (11, 6), (6, 12)],
    "tungsten": [(3, 2), (11, 4), (6, 9), (13, 13)],
    "lithium": [],
    "uranium": [(2, 3), (7, 1), (12, 4), (5, 8), (10, 10), (14, 12), (3, 13), (8, 14), (13, 7)],
}


def raw_block(mineral):
    ramp, seed = RAW[mineral]
    c = tiled_lumps(seed, ramp)
    mineral_marks(c, mineral, RAW_MARKS[mineral], lit_only=mineral != "uranium")
    return c

def bevel_plate(r, seed, amp=2):
    c = Canvas(16, 16, r[3])
    c.noise(1, 1, 14, 14, amp, seed)
    c.hline(1, 14, 1, r[5])
    c.vline(1, 1, 14, r[5])
    c.hline(2, 14, 14, r[2])
    c.vline(14, 2, 14, r[2])
    c.hline(0, 15, 0, r[4])
    c.vline(0, 0, 15, r[4])
    c.hline(1, 15, 15, r[1])
    c.vline(15, 1, 15, r[1])
    return c


def lead_block():
    r = METAL["lead"]
    c = bevel_plate(r, 1501, 1)
    c.fill(4, 4, 11, 11, r[4])
    c.noise(5, 5, 10, 10, 1, 1503)
    c.hline(4, 11, 4, r[5])
    c.vline(4, 4, 11, r[5])
    c.hline(5, 11, 11, r[2])
    c.vline(11, 5, 11, r[2])
    c.set(5, 5, r[6])
    return c


def tungsten_block():
    r = METAL["tungsten"]
    c = bevel_plate(r, 1511, 1)
    for y in range(2, 14):
        if y % 2 == 0:
            for x in range(2, 14):
                c.set(x, y, mix(c.get(x, y), r[4], 0.35))
    c.hline(1, 14, 1, r[6])
    c.vline(1, 1, 14, r[5])
    for x, y in ((3, 3), (11, 3), (3, 11), (11, 11)):
        c.fill(x, y, x + 1, y + 1, r[1])
        c.set(x, y, r[5])
        c.set(x + 1, y + 1, r[0])
    return c


def lithium_block():
    r = METAL["lithium"]
    c = bevel_plate(r, 1521, 1)
    for y in range(2, 14):
        for x in range(2, 14):
            s = x + y
            if 8 <= s <= 11:
                c.set(x, y, mix(c.get(x, y), r[6], 0.5 if 9 <= s <= 10 else 0.25))
            elif s >= 21:
                c.set(x, y, mix(c.get(x, y), r[2], 0.35))
    return c


def steel_block():
    r = METAL["steel"]
    c = bevel_plate(r, 1531, 1)
    rng = random.Random(1532)
    for y in range(2, 14):
        if rng.random() < 0.45:
            x1 = rng.randint(2, 8)
            c.hline(x1, min(13, x1 + rng.randint(3, 6)), y, mix(r[3], r[4], 0.5))
    for x, y in ((2, 2), (7, 2), (12, 2), (2, 7), (12, 7), (2, 12), (7, 12), (12, 12)):
        c.set(x, y, r[6])
        c.set(x + 1, y, r[4])
        c.set(x, y + 1, r[4])
        c.set(x + 1, y + 1, r[1])
    return c


def tin_block():
    r = METAL["tin"]
    c = bevel_plate(r, 1551, 1)
    pts = [(4.0, 4.5), (10.5, 3.5), (7.5, 8.0), (3.5, 11.0), (11.5, 11.5), (13.0, 7.0)]
    tones = (r[4], mix(r[4], r[5], 0.3), mix(r[4], r[3], 0.18))
    for y in range(2, 14):
        for x in range(2, 14):
            d = sorted((math.hypot(x + 0.5 - px, y + 0.5 - py), i) for i, (px, py) in enumerate(pts))
            c.set(x, y, tones[d[0][1] % 3])
    return c


def bronze_block():
    r = METAL["bronze"]
    c = bevel_plate(r, 1561, 1)
    c.frame(3, 3, 12, 12, r[5])
    c.hline(4, 12, 12, r[2])
    c.vline(12, 4, 12, r[2])
    c.fill(4, 4, 11, 11, r[3])
    c.hline(4, 11, 4, r[2])
    c.vline(4, 4, 11, r[2])
    boss = disc(8, 8, 2.6, 4, 4, 11, 11)
    for p in boss:
        c.set(*p, r[4])
    lit, shade = ring_of(boss)
    for p in lit:
        c.set(*p, r[5])
    for p in shade:
        c.set(*p, r[2])
    c.set(6, 6, r[6])
    return c


URANIUM_DARK = R("#101410", "#1a2019", "#252d23", "#30392d", "#3d4839", "#556250", "#7b8a72")
SEAM = R("#1c4410", "#357a20", "#57b330", "#8fe05a")


def uranium_block():
    r = URANIUM_DARK
    c = bevel_plate(r, 1541, 1)
    c.fill(4, 4, 11, 11, r[4])
    c.noise(4, 4, 11, 11, 1, 1542)
    c.hline(4, 11, 4, r[5])
    c.vline(4, 4, 11, r[5])
    c.hline(5, 11, 11, r[2])
    c.vline(11, 5, 11, r[2])
    c.frame(3, 3, 12, 12, r[0])
    return c


def uranium_seam():
    c = Canvas(16, 16)
    for i in range(3, 13):
        for x, y in ((i, 3), (3, i), (i, 12), (12, i)):
            k = (x * 3 + y * 5) % 7
            c.set(x, y, SEAM[2] if k == 0 else SEAM[1])
    for x, y in ((3, 3), (12, 12)):
        c.set(x, y, SEAM[0])
    c.set(3, 7, SEAM[3])
    c.set(8, 3, SEAM[3])
    return c

GRAPHITE = R("#09090a", "#131416", "#1c1d20", "#25272a", "#303236", "#41444a", "#5f646b")


def graphite_side():
    g = GRAPHITE
    c = Canvas(16, 16, g[3])
    c.noise(0, 0, 15, 15, 1, 1601)
    for y0, joints in ((0, (0,)), (8, (8,))):
        c.hline(0, 15, y0, g[1])
        c.hline(0, 15, y0 + 1, g[5])
        c.hline(0, 15, y0 + 2, g[4])
        c.hline(0, 15, y0 + 7, g[2])
        for jx in joints:
            c.vline(jx, y0, y0 + 7, g[1])
            c.vline((jx + 1) % 16, y0 + 1, y0 + 7, g[4])
    return c


def graphite_top():
    g = GRAPHITE
    c = Canvas(16, 16, g[3])
    c.noise(0, 0, 15, 15, 1, 1603)
    for bx in (0, 8):
        for by in (0, 8):
            c.hline(bx, bx + 7, by, g[1])
            c.vline(bx, by, by + 7, g[1])
            c.hline(bx + 1, bx + 7, by + 1, g[5])
            c.vline(bx + 1, by + 1, by + 7, g[4])
            c.hline(bx + 2, bx + 7, by + 7, g[2])
            c.vline(bx + 7, by + 2, by + 7, g[2])
            for x, y in disc(bx + 4.5, by + 4.5, 1.6, bx, by, bx + 7, by + 7):
                c.set(x, y, g[0])
            c.set(bx + 5, by + 5, g[1])
            c.set(bx + 3, by + 3, g[4])
    return c

HEAT = R("#3a0905", "#6e1406", "#a8230a", "#d9410f", "#f86e19", "#ffa63a", "#ffd982", "#fff6d8")
SLAG = R("#0c0908", "#140f0d", "#1c1513", "#261c19", "#33261f", "#4a3a31")
CORIUM_FRAMES = 16


def corium_map():
    pts = cells(1701, 5, jitter=0.42)
    crack, near = {}, set()
    for y in range(16):
        for x in range(16):
            (d1, _, _, _), (d2, _, _, _) = nearest2(x, y, pts)
            if d2 - d1 < 0.62:
                crack[(x, y)] = d2 - d1
    for x, y in crack:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = ((x + dx) % 16, (y + dy) % 16)
            if q not in crack:
                near.add(q)
    return crack, near


def corium_base():
    c = Canvas(16, 16, SLAG[2])
    c.noise(0, 0, 15, 15, 3, 1702)
    rng = random.Random(1703)
    for _ in range(14):
        x, y = rng.randrange(16), rng.randrange(16)
        c.set(x, y, SLAG[4])
        c.set((x + 1) % 16, (y + 1) % 16, SLAG[0])
    for _ in range(5):
        x, y = rng.randrange(16), rng.randrange(16)
        c.set(x, y, SLAG[5])
    return c


def corium_frame(k, crack, near):
    c = Canvas(16, 16)
    t = k / float(CORIUM_FRAMES)
    for (x, y), e in crack.items():
        phase = (x * 0.13 + y * 0.07) % 1.0
        v = 0.42 + 0.3 * (1.0 - e / 0.62) + 0.2 * math.sin(2 * math.pi * (t + phase))
        c.set(x, y, HEAT[clamp(int(v * 7.0), 2, 6)])
    for x, y in near:
        phase = (x * 0.13 + y * 0.07) % 1.0
        v = 0.5 + 0.5 * math.sin(2 * math.pi * (t + phase))
        c.set(x, y, HEAT[0] if v < 0.6 else HEAT[1])
    return c

INGOT = [
    "................",
    "................",
    "................",
    "..........TT....",
    "........TTTTT...",
    "......TTTTTTTR..",
    "....TTTTTTTFFRR.",
    "..LTTTTTTFFFFFR.",
    ".LLTTTTFFFFFF...",
    ".LLLTFFFFFF.....",
    "..LLFFFFF.......",
    "..LLFFF.........",
    "...LF...........",
    "................",
    "................",
    "................",
]


def ingot(r):
    shape = {(x, y): ch for y, row in enumerate(INGOT) for x, ch in enumerate(row) if ch != "."}
    c = Canvas(16, 16)
    for (x, y), ch in shape.items():
        up, down, left = shape.get((x, y - 1)), shape.get((x, y + 1)), shape.get((x - 1, y))
        if ch == "T":
            col = r[6] if down == "F" and x <= 8 else r[5] if down == "F" or up is None else r[4]
        elif ch == "F":
            col = r[3] if up == "T" else r[1] if down is None else r[2]
        elif ch == "L":
            col = r[4] if up is None or left is None else r[3]
        else:
            col = r[2] if up is None else r[1]
        c.set(x, y, col)
    for x, y in ((5, 6), (4, 7)):
        c.set(x, y, r[6])
    return sprite_outline(c, r[0])


def nugget(r):
    return lumps([(6.8, 7.4, 3.4, 2.8, 0.4), (10.6, 9.9, 2.5, 2.2, 0.0), (5.4, 10.6, 2.3, 2.0, 0.1)], r)


RAW_CHUNK = [(7.0, 6.6, 4.6, 3.9, 0.6), (10.8, 9.6, 3.6, 3.4, 0.2), (5.4, 10.6, 3.4, 3.0, 0.0),
             (9.2, 12.0, 2.8, 2.2, -0.2)]
CHUNK_MARKS = {
    "tin": [(5, 4), (9, 3), (11, 8), (4, 10), (8, 11)],
    "lead": [(5, 4), (10, 8), (4, 9)],
    "tungsten": [(4, 4), (8, 3), (11, 8), (5, 9), (9, 12)],
    "lithium": [(5, 4), (9, 5), (11, 9), (4, 10)],
    "uranium": [(5, 5), (9, 4), (11, 9), (6, 10), (9, 12), (13, 10)],
}


def raw_chunk(mineral):
    ramp = RAW[mineral][0]
    facets, turn = FACETS[mineral]
    c = lumps(RAW_CHUNK, ramp, lo=1, hi=6, facets=facets, turn=turn)
    mineral_marks(c, mineral, CHUNK_MARKS[mineral], lit_only=mineral != "uranium")
    return c


DUST_ROWS = {5: (6, 9), 6: (5, 10), 7: (4, 11), 8: (3, 12), 9: (2, 13), 10: (2, 13), 11: (1, 14), 12: (1, 14)}


def dust(r, seed=1801):
    c = Canvas(16, 16)
    rng = random.Random(seed)
    for y, (x1, x2) in DUST_ROWS.items():
        for x in range(x1, x2 + 1):
            slope = (x + 0.5 - 7.5) / 6.0
            t = 0.62 - 0.55 * slope - 0.03 * (y - 5)
            t += rng.choice((-0.14, 0.0, 0.0, 0.12))
            c.set(x, y, r[clamp(1 + int(round(t * 5)), 1, 6)])
    for x, y in ((7, 5), (6, 6), (5, 7)):
        c.set(x, y, r[6])
    return sprite_outline(c, r[0])

PLATE = [
    "................",
    "................",
    "................",
    ".......es.......",
    ".....eettss.....",
    "...eettttttss...",
    ".eettttttttttss.",
    ".aattttttttttbb.",
    ".aaaattttttbbbb.",
    "...aaaattbbbb...",
    ".....aaabbb.....",
    ".......ab.......",
    "................",
    "................",
    "................",
    "................",
]


def plate(r):
    shape = {(x, y): ch for y, row in enumerate(PLATE) for x, ch in enumerate(row) if ch != "."}
    c = Canvas(16, 16)
    for (x, y), ch in shape.items():
        if ch == "e":
            col = r[6] if x <= 6 else r[5]
        elif ch == "s":
            col = r[5]
        elif ch == "t":
            col = r[5] if (x + 2 * y) % 6 == 0 else r[4]
            if x + 2 * y >= 24:
                col = r[3] if (x + 2 * y) % 6 else r[4]
        elif ch == "a":
            col = r[3]
        else:
            col = r[2]
        c.set(x, y, col)
    return sprite_outline(c, r[0])


def bar(r):
    c = Canvas(16, 16)
    for y in range(16):
        for x in range(16):
            a, b = x + y, x - y
            if not (13 <= a <= 17 and -8 <= b <= 8):
                continue
            if b >= 7:
                col = r[2]
            elif a == 13:
                col = r[5]
            elif a == 14:
                col = r[4]
            elif a == 15:
                col = r[6] if -5 <= b <= -1 else r[4]
            elif a == 16:
                col = r[3]
            else:
                col = r[2]
            c.set(x, y, col)
    return sprite_outline(c, r[0])

SILICON_PAL = {
    "A": C("#a3b5d3"), "B": C("#3d4860"), "C": C("#6b7ea0"), "D": C("#4e5c78"), "E": C("#2a3142"),
    "e": C("#e6eefb"), "f": C("#8ea2c5"), "k": C("#121620"),
}
SILICON = [
    "................",
    "................",
    "......kkkk......",
    ".....kAAAek.....",
    "....kAAAAAekk...",
    "...kfAAAAAeBBk..",
    "..kCfAAAAeBBBk..",
    "..kCCfffeDBBBBk.",
    ".kCCCCCeDDDBBBk.",
    ".kCCCCCeDDDDBEk.",
    "..kCCCeDDDDDEEk.",
    "..kkCCeDDDDEEk..",
    "....kkCDDDEEk...",
    "......kkkkkk....",
    "................",
    "................",
]


def wafer():
    c = Canvas(16, 16)
    top = set()
    for y in range(16):
        for x in range(16):
            dx, dy = (x + 0.5 - 7.5) / 6.9, (y + 0.5 - 7.5) / 3.9
            if dx * dx + dy * dy <= 1.0 and y + 0.5 < 10.6:
                top.add((x, y))
    for x, y in top:
        v = clamp((y - 3.5) / 6.5, 0.0, 1.0)
        col = mix(C("#7d8fb8"), C("#2a344e"), v)
        s = x + y
        if s in (11, 12):
            col = C("#e8efff") if s == 11 else C("#c7d4f4")
        elif s in (9, 10):
            col = mix(col, C("#b48cf0"), 0.55)
        elif s in (13, 14):
            col = mix(col, C("#5ccdd6"), 0.45)
        c.set(x, y, col)
    for x, y in list(top):
        if (x, y + 1) not in top:
            c.set(x, y + 1, C("#b4bfd2") if x < 8 else C("#7d889e"))
    return sprite_outline(c, C("#141a26"))


def copper_wire():
    cu = METAL["copper"]
    c = Canvas(16, 16)
    for y in range(16):
        for x in range(16):
            dx, dy = (x + 0.5 - 7.5) / 7.0, (y + 0.5 - 8.0) / 3.7
            r = math.hypot(dx, dy)
            if not 0.5 <= r <= 1.0:
                continue
            f = (r - 0.5) / 0.5 * 3.0 % 1.0
            if f > 0.72:
                c.set(x, y, cu[1])
                continue
            lit = math.cos(math.atan2(dy, dx) + 0.75 * math.pi)
            t = 0.55 + 0.32 * lit + (0.12 if f < 0.35 else 0.0)
            c.set(x, y, cu[clamp(1 + int(round(t * 5)), 2, 6)])
    for x, y, i in ((14, 7, 4), (14, 6, 5), (15, 5, 5)):
        c.set(x, y, cu[i])
    return sprite_outline(c, cu[0])


IRON = R("#2a2d31", "#4d5257", "#6f757b", "#8f959b", "#b0b5ba", "#cfd3d7", "#eef0f2")


def copper_coil():
    cu, fe = METAL["copper"], IRON
    c = Canvas(16, 16)
    for x in range(1, 15):
        c.set(x, 7, fe[4])
        c.set(x, 8, fe[2])
    for x0 in (3, 11):
        for y in range(3, 13):
            if y in (3, 12):
                c.set(x0 + 1 if x0 == 3 else x0, y, fe[3])
                continue
            c.set(x0, y, fe[5] if x0 == 3 else fe[4])
            c.set(x0 + 1, y, fe[3] if x0 == 3 else fe[2])
    shade = {4: 5, 5: 5, 6: 4, 7: 4, 8: 3, 9: 3, 10: 2, 11: 2}
    for y, s in shade.items():
        for x in range(5, 11):
            c.set(x, y, cu[s - 1] if x % 2 == 0 else cu[s])
    c.set(6, 4, cu[6])
    c.set(7, 5, cu[6])
    return sprite_outline(c, C("#1c1410"))


def filament():
    c = Canvas(16, 16)
    hot, mid, lo = C("#fff8e6"), C("#dcd0b8"), C("#aa9e8a")
    lead, lead_lo = C("#aeb2b7"), C("#82868b")
    tri = (0, -1, -2, -1, 0, 1, 2, 1)
    for x in range(2, 14):
        y = 8 + tri[(x - 2) % 8]
        c.set(x, y, hot if y < 8 else mid if y == 8 else lo)
    c.hline(0, 1, 8, lead)
    c.hline(14, 15, 8 + tri[12 % 8], lead_lo)
    return sprite_outline(c, C("#2b2723"))


LED_PAL = {"k": C("#3b0a0d"), "R": C("#ff7064"), "r": C("#e02a2c"), "w": C("#ffe0d8"), "d": C("#a3151d"),
           "F": C("#ec4a3f"), "f": C("#a91c22"), "a": C("#d2d6da"), "s": C("#5a5f65")}
LED = [
    "................",
    "......kkkk......",
    ".....kRRrrk.....",
    "....kRwRrrdk....",
    "....kRRrrrdk....",
    "....krrrrrdk....",
    "....krrrrddk....",
    "...kFFFFFFFdk...",
    "...kfffffffdk...",
    "....kkkkkkkk....",
    "......as.as.....",
    "......as.as.....",
    "......as.as.....",
    "......as.as.....",
    ".........as.....",
    "................",
]

CHIP_PAL = {"k": C("#08090a"), "H": C("#3a3d42"), "B": C("#202226"), "D": C("#141517"), "n": C("#0c0d0f"),
            "o": C("#9ea3a9"), "l": C("#3d4046"), "G": C("#fbe38a"), "g": C("#e0bf55"), "j": C("#a07d24")}
CHIP = [
    "................",
    "................",
    "................",
    "....G.G.G.G.G...",
    "....g.g.g.g.g...",
    "..kkkkkkkkkkkkk.",
    "..kHHHHHHHHHHHk.",
    "..knBBBBBBBBBDk.",
    "..knBBlllllBBDk.",
    "..koBBBBBBBBBDk.",
    "..kDDDDDDDDDDDk.",
    "..kkkkkkkkkkkkk.",
    "....g.g.g.g.g...",
    "....j.j.j.j.j...",
    "................",
    "................",
]


def turbine_blade():
    r = METAL["steel"]
    c = Canvas(16, 16)
    ax, ay, bx, by, cx, cy = 6.5, 10.6, 5.2, 5.8, 12.8, 1.4

    def at_t(t):
        return ((1 - t) ** 2 * ax + 2 * (1 - t) * t * bx + t * t * cx,
                (1 - t) ** 2 * ay + 2 * (1 - t) * t * by + t * t * cy)

    samples = [(i / 300.0,) + at_t(i / 300.0) for i in range(301)]
    for y in range(16):
        for x in range(16):
            best = None
            for t, px, py in samples:
                d = math.hypot(x + 0.5 - px, y + 0.5 - py)
                if best is None or d < best[0]:
                    best = (d, t, px, py)
            d, t, px, py = best
            half = (1.15 + 1.6 * math.sin(math.pi * min(t, 0.999))) * (1 - 0.62 * t)
            if d > half:
                continue
            (x1, y1), (x2, y2) = at_t(max(0.0, t - 0.01)), at_t(min(1.0, t + 0.01))
            ln = math.hypot(x2 - x1, y2 - y1) or 1.0
            nx, ny = (y2 - y1) / ln, -(x2 - x1) / ln
            s = ((x + 0.5 - px) * nx + (y + 0.5 - py) * ny) / max(half, 0.5)
            v = 1.0 if s > 1 - 0.42 / max(half, 0.5) else 0.5 + 0.28 * s
            c.set(x, y, r[clamp(2 + int(round(v * 4)), 2, 6)])
    for dy, row in enumerate(("3455543", ".23332.", "2344432", ".12221.")):
        for dx, ch in enumerate(row):
            if ch != ".":
                c.set(3 + dx, 11 + dy, r[int(ch)])
    despeckle(c)
    return sprite_outline(c, r[0])


PELLET = dict(k=C("#1b3407"), h=C("#f4ffb4"), l=C("#d6f65a"), m=C("#a9e02c"), d=C("#62a013"))
URANIUM_FLECK = C("#c6f27a")


PELLET_T = [
    "..kkk..",
    ".khhlk.",
    "khlllmk",
    "kmmmmdk",
    "kmmmddk",
    ".kkkkk.",
]


def enriched_uranium():
    c = Canvas(16, 16)
    for x, y in ((3, 3), (9, 4), (0, 8), (5, 9), (10, 9)):
        stamp(c, PELLET_T, x, y, PELLET)
    glow = glow_of(c, lambda x, y, p: p != PELLET["k"])
    return c, glow


def fuel_rod(spent):
    r = METAL["steel"] if not spent else R("#1c1b1a", "#302d2a", "#45403b", "#5a534c", "#706860",
                                             "#8a8178", "#a69c91")
    fuel = (R("#2f6b0c", "#62b81a", "#a6ec3a", "#e9ffa0") if not spent
            else R("#1a1c17", "#2a2d25", "#383c31", "#4a4f41"))
    c = Canvas(16, 16)
    windows = []
    for y in range(16):
        for x in range(16):
            a, b = x + y, x - y
            if not (14 <= a <= 17 and -10 <= b <= 10):
                continue
            if b >= 9 or b <= -9:
                col = r[4] if a <= 15 else r[2]
                if b in (9, -9):
                    col = r[5] if a == 14 else r[3]
            elif a == 14:
                col = r[5]
            elif a == 15:
                col = r[4]
            elif a == 16:
                col = r[3]
            else:
                col = r[2]
            if a in (15, 16) and any(lo <= b <= hi for lo, hi in ((-6, -4), (-1, 1), (4, 6))):
                col = fuel[3 if a == 15 and b % 2 == 0 else 2] if a == 15 else fuel[1]
                windows.append((x, y))
            c.set(x, y, col)
    sprite_outline(c, r[0])
    glow = None if spent else glow_of(c, lambda x, y, p: (x, y) in windows)
    return c, glow


def dt_cell():
    pal = {
        "k": C("#0f131a"), "A": C("#f2f5f8"), "M": C("#c9d0d7"), "m": C("#9aa2ab"), "n": C("#6c747c"),
        "N": C("#474e56"), "r": C("#7a46c4"), "R": C("#4f2a8a"), "g": C("#efe4ff"), "G": C("#7d63a3"),
        "e": C("#2a1250"), "w": C("#f3eaff"), "c": C("#d7bcff"), "b": C("#a776f2"), "B": C("#7f48d8"),
        "d": C("#5528aa"), "o": C("#ffffff"),
    }
    full = grid(DEUTERIUM, pal)
    glow = grid(DEUTERIUM, {k: (v if k in "wcbBdo" else CLEAR) for k, v in pal.items()})
    return full, glow

HAZARD = dict(y=C("#f2c419"), Y=C("#ffe066"), z=C("#c79a0c"), k=C("#1d1b17"), K=C("#34312b"))


def bolt(c, x, y, r, shadow=True):
    c.set(x, y, r[6])
    c.set(x + 1, y, r[5])
    c.set(x, y + 1, r[4])
    c.set(x + 1, y + 1, r[2])
    if shadow:
        for dx, dy in ((2, 1), (1, 2), (2, 2)):
            c.set(x + dx, y + dy, r[1])


def bevelled(c, pts, r, body=4, hi=5, lo=2):
    lit, shade = ring_of(pts)
    for p in pts:
        c.set(*p, r[body])
    for p in shade:
        c.set(*p, r[lo])
    for p in lit:
        c.set(*p, r[hi])


def basic_casing():
    b, fe = METAL["bronze"], IRON
    c = Canvas(16, 16)
    raised(c, 1, 3, 2, 12, b[4], b[5], b[2])
    raised(c, 13, 3, 14, 12, b[4], b[5], b[2])
    raised(c, 1, 1, 14, 2, b[4], b[5], b[2])
    raised(c, 1, 13, 14, 14, b[4], b[5], b[2])
    for x0, y0, sx, sy in ((1, 1, 1, 1), (14, 1, -1, 1), (1, 14, 1, -1), (14, 14, -1, -1)):
        pts = [(x0 + sx * i, y0 + sy * j) for i in range(3) for j in range(3) if i < 2 or j < 2]
        bevelled(c, pts, fe)
        c.set(x0 + sx, y0 + sy, fe[6])
    return sprite_outline(c, C("#1f1408"))


def advanced_casing():
    s, pb = METAL["steel"], METAL["lead"]
    c = Canvas(16, 16)
    sunken(c, 4, 4, 11, 11, pb[2], pb[1], pb[3])
    raised(c, 4, 7, 11, 8, s[3], s[4], s[2])
    c.hline(4, 11, 9, pb[1])
    raised(c, 1, 4, 3, 11, s[4], s[5], s[2])
    raised(c, 12, 4, 14, 11, s[4], s[5], s[2])
    raised(c, 1, 1, 14, 3, s[4], s[5], s[2])
    raised(c, 1, 12, 14, 14, s[4], s[5], s[2])
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        bolt(c, x, y, s)
    return sprite_outline(c, C("#14171b"))


def reinforced_casing():
    s, w, h = METAL["steel"], METAL["tungsten"], HAZARD
    c = Canvas(16, 16)
    sunken(c, 5, 5, 10, 10, s[2], s[1], s[3])
    raised(c, 1, 5, 4, 10, s[4], s[5], s[2])
    raised(c, 11, 5, 14, 10, s[4], s[5], s[2])
    raised(c, 1, 1, 14, 4, s[4], s[5], s[2])
    raised(c, 1, 11, 14, 14, s[4], s[5], s[2])
    for y in range(6, 10):
        for x in range(1, 15):
            yellow = (x + y) // 2 % 2 == 0
            if y == 6:
                col = h["Y"] if yellow else h["K"]
            elif y == 9:
                col = h["z"] if yellow else h["k"]
            else:
                col = h["y"] if yellow else h["k"]
            c.set(x, y, col)
    for x, y in ((1, 1), (11, 1), (1, 11), (11, 11)):
        raised(c, x, y, x + 3, y + 3, w[4], w[5], w[2])
        bolt(c, x + 1, y + 1, w)
    return sprite_outline(c, C("#121417"))


def radiation_icon():
    c = Canvas(18, 18)
    yellow, yellow_hi, yellow_lo = C("#f5cf1f"), C("#ffe66b"), C("#d8a40d")
    black, edge = C("#17140e"), C("#3d2c05")
    for y in range(18):
        for x in range(18):
            r = math.hypot(x + 0.5 - 9, y + 0.5 - 9)
            if r <= 7.7:
                lit = (x + 0.5 - 9) + (y + 0.5 - 9)
                col = yellow_hi if lit < -7 else yellow_lo if lit > 7 else yellow
                c.set(x, y, col)
            elif r <= 8.75:
                c.set(x, y, edge)
    for y in range(18):
        for x in range(18):
            hits = 0
            for sy in range(4):
                for sx in range(4):
                    px, py = x + (sx + 0.5) / 4 - 9, y + (sy + 0.5) / 4 - 9
                    r = math.hypot(px, py)
                    ang = math.degrees(math.atan2(py, px)) % 360
                    if r <= 1.45:
                        hits += 1
                    elif 2.25 <= r <= 6.6 and any(abs((ang - a + 180) % 360 - 180) <= 30 for a in (90, 210, 330)):
                        hits += 1
            if hits >= 8:
                c.set(x, y, black)
    return c

def block_model(A, path, els, textures, emissive=None, cutout=False):
    A.model(TARGET, Model("block/" + path, els, textures, parent="block/block", disp=mc.display(),
                          emissive=emissive, render_type="minecraft:cutout" if cutout else None))
    return NS + "block/" + path


def simple_block(A, block_id, els, textures, emissive=None, cutout=False):
    m = block_model(A, block_id, els, textures, emissive, cutout)
    A.blockstate(TARGET, block_id, {"variants": {"": {"model": m}}})
    A.model(TARGET, Model("item/" + block_id, parent=m))
    return m


def cube(name, faces, glow=False):
    side = faces.get("side")
    return Element([0, 0, 0], [16, 16, 16], {
        d: F(faces.get(d, side), cull=d, glow=glow) for d in DIRS}, name=name)


def ore_elements(deep, glow):
    base = {"up": "end", "down": "end", "side": "side"} if deep else {"side": "stone"}
    els = [cube("stone", base), cube("ore", {"side": "ore"})]
    if glow:
        els.append(cube("ore_glow", {"side": "glow"}, glow=True))
    return els


def flat_item(A, name, full, glow=None, preview=True):
    tex(A, "item/" + name, full)
    textures = {"layer0": NS + "item/" + name}
    if glow is not None:
        tex(A, "item/" + name + "_glow", glow)
        textures["layer1"] = NS + "item/" + name + "_glow"
    A.model(TARGET, Model("item/" + name, textures=textures, parent="minecraft:item/generated",
                          emissive="layer1" if glow is not None else None))
    if preview:
        keys = [(TARGET, "item/" + name)] + ([(TARGET, "item/" + name + "_glow")] if glow is not None else [])
        A.flat_preview("new_" + name, keys)


ORE_PREVIEW = {}


ORES = ("tin", "lead", "tungsten", "lithium", "uranium")


def build_ores(A):
    for mineral in ORES:
        for deep in (False, True):
            block_id = ("deepslate_" if deep else "") + mineral + "_ore"
            art, glow = ore_overlay(mineral, deep)
            ore = tex(A, "block/" + block_id, art)
            textures = {"ore": ore}
            if glow is not None:
                textures["glow"] = tex(A, "block/" + block_id + "_glow", glow)
            if deep:
                game = {"particle": "minecraft:block/deepslate", "side": "minecraft:block/deepslate",
                        "end": "minecraft:block/deepslate_top"}
                stand = {"particle": preview_base(A, "deepslate"), "side": preview_base(A, "deepslate"),
                         "end": preview_base(A, "deepslate_top")}
            else:
                game = {"particle": "minecraft:block/stone", "stone": "minecraft:block/stone"}
                stand = {"particle": preview_base(A, "stone"), "stone": preview_base(A, "stone")}
            emissive = "glow" if glow is not None else None
            els = lambda: ore_elements(deep, glow is not None)
            simple_block(A, block_id, els(), dict(game, **textures), emissive, cutout=True)
            ORE_PREVIEW[block_id] = A.scratch_model(Model("preview/materials_" + block_id, els(),
                                                          dict(stand, **textures), parent="block/block",
                                                          emissive=emissive))
            A.preview("new_" + block_id, [{"model": ORE_PREVIEW[block_id]}])


def build_blocks(A):
    plain = []
    for mineral in ORES:
        plain.append(("raw_%s_block" % mineral, raw_block(mineral)))
    plain += [("tin_block", tin_block()), ("bronze_block", bronze_block()), ("lead_block", lead_block()),
              ("tungsten_block", tungsten_block()), ("lithium_block", lithium_block()),
              ("steel_block", steel_block())]
    for block_id, art in plain:
        t = tex(A, "block/" + block_id, art)
        m = simple_block(A, block_id, [cube(block_id, {"side": "all"})], {"particle": t, "all": t})
        A.preview("new_" + block_id, [{"model": m}])

    t = tex(A, "block/uranium_block", uranium_block())
    g = tex(A, "block/uranium_block_glow", uranium_seam())
    m = simple_block(A, "uranium_block", [cube("block", {"side": "all"}), cube("seam", {"side": "seam"}, glow=True)],
                     {"particle": t, "all": t, "seam": g}, emissive="seam", cutout=True)
    A.preview("new_uranium_block", [{"model": m}])

    side = tex(A, "block/graphite_block", graphite_side())
    top = tex(A, "block/graphite_block_top", graphite_top())
    m = simple_block(A, "graphite_block", [cube("bricks", {"up": "end", "down": "end", "side": "side"})],
                     {"particle": side, "side": side, "end": top})
    A.preview("new_graphite_block", [{"model": m}])

    crack, near = corium_map()
    base = tex(A, "block/corium", corium_base())
    glow = tex(A, "block/corium_glow", [corium_frame(k, crack, near) for k in range(CORIUM_FRAMES)], frametime=4,
               interpolate=True, preview_frame=3)
    m = simple_block(A, "corium", [cube("slag", {"side": "slag"}), cube("cracks", {"side": "cracks"}, glow=True)],
                     {"particle": base, "slag": base, "cracks": glow}, emissive="cracks", cutout=True)
    A.preview("new_corium", [{"model": m}])


ITEMS = []


def item(A, name, full, glow=None):
    flat_item(A, name, full, glow)
    ITEMS.append(name)


def build_items(A):
    for mineral in ORES:
        item(A, "raw_" + mineral, raw_chunk(mineral))
    for metal in ("tin", "bronze", "lead", "tungsten", "lithium", "uranium", "steel"):
        full = ingot(METAL[metal])
        glow = None
        if metal == "uranium":
            for x, y in ((10, 4), (7, 5), (5, 8)):
                full.set(x, y, URANIUM_FLECK)
            glow = glow_of(full, lambda x, y, p: p == URANIUM_FLECK)
        item(A, metal + "_ingot", full, glow)
    for metal in ("tin", "bronze", "lead", "tungsten", "uranium", "steel"):
        item(A, metal + "_nugget", nugget(METAL[metal]))
    for metal in ("iron", "gold", "copper", "tin", "lead", "tungsten", "lithium", "uranium"):
        item(A, metal + "_dust", dust(METAL[metal]))
    item(A, "silicon", grid(SILICON, SILICON_PAL))
    item(A, "silicon_wafer", wafer())
    item(A, "graphite", bar(GRAPHITE))
    item(A, "steel_plate", plate(METAL["steel"]))
    item(A, "lead_plate", plate(METAL["lead"]))
    item(A, "copper_wire", copper_wire())
    item(A, "copper_coil", copper_coil())
    item(A, "tungsten_filament", filament())
    led = grid(LED, LED_PAL)
    item(A, "led", led, glow_of(led, lambda x, y, p: y <= 8 and p != LED_PAL["k"]))
    item(A, "microchip", grid(CHIP, CHIP_PAL))
    item(A, "turbine_blade", turbine_blade())
    item(A, "enriched_uranium", *enriched_uranium())
    full, glow = fuel_rod(False)
    item(A, "fuel_rod", full, glow)
    item(A, "depleted_fuel_rod", fuel_rod(True)[0])
    item(A, "dt_fuel_cell", *dt_cell())
    item(A, "basic_casing", basic_casing())
    item(A, "advanced_casing", advanced_casing())
    item(A, "reinforced_casing", reinforced_casing())
    tex(A, "mob_effect/radiation", radiation_icon())

def card(A, name):
    el = Element([0, 0, 8], [16, 18.5, 8], {"north": F("sprite", [0, 0, 16, 16])}, name="card",
                 rotation={"origin": [8, 9, 8], "axis": "y", "angle": -45}, shade=False)
    return A.scratch_model(Model("preview/materials_card_" + name, [el], {"sprite": NS + "item/" + name}))


def at(sx, sy):
    s = 0.7071
    return (-s * sx + s * sy, 0, -s * sx - s * sy)


def block_loc(block_id):
    return ORE_PREVIEW.get(block_id, NS + "block/" + block_id)


BLOCK_IDS = [("deepslate_" if deep else "") + m + "_ore" for m in ORES for deep in (False, True)] + [
    "raw_%s_block" % m for m in ORES] + [
    "tin_block", "bronze_block", "lead_block", "tungsten_block", "lithium_block", "steel_block", "uranium_block",
    "graphite_block", "corium"]


def lineup_parts(A):
    parts = []
    n = len(BLOCK_IDS)
    for i, block_id in enumerate(BLOCK_IDS):
        parts.append({"model": block_loc(block_id), "offset": at((i - (n - 1) / 2.0) * 1.16, -1.0)})
    per_row = 15
    for i, name in enumerate(ITEMS):
        row, col = divmod(i, per_row)
        k = min(per_row, len(ITEMS) - row * per_row)
        parts.append({"model": card(A, name), "offset": at((col - (k - 1) / 2.0) * 1.8, 1.7 + row * 2.4)})
    return parts


def ores_world_parts():
    stone = "preview/materials_stone_block"
    parts = []
    for deep, sx in ((False, -2.2), (True, 2.2)):
        ores = {(0, 2, 0): "lead", (2, 1, 0): "tungsten", (2, 2, 2): "lithium", (1, 0, 0): "uranium",
                (2, 0, 2): "tin"}
        for bx in range(3):
            for by in range(3):
                for bz in range(3):
                    if not (by == 2 or bz == 0 or bx == 2):
                        continue
                    m = ores.get((bx, by, bz))
                    if m:
                        loc = ORE_PREVIEW[("deepslate_" if deep else "") + m + "_ore"]
                    else:
                        loc = NS + stone + ("_deep" if deep else "")
                    o = at(sx, 0)
                    parts.append({"model": loc, "offset": (o[0] + bx - 1, by - 1, o[2] + bz - 1)})
    return parts


def compare_parts(A):
    parts = []
    row = []
    for deep in (False, True):
        pre = "deepslate_" if deep else ""
        for name in ("coal_ore", "iron_ore"):
            row.append(A.scratch_model(Model("preview/materials_vanilla_" + pre + name,
                                             [cube(name, {"side": "all"})],
                                             {"all": preview_base(A, pre + name)}, parent="block/block")))
        row += [ORE_PREVIEW[pre + "tin_ore"], ORE_PREVIEW[pre + "tungsten_ore"]]
    for i, loc in enumerate(row):
        parts.append({"model": loc, "offset": at((i - 3.5) * 1.25 + (0.6 if i >= 4 else -0.6), 0)})
    return parts


def build_previews(A):
    for deep in (False, True):
        tx = {"side": preview_base(A, "deepslate"), "end": preview_base(A, "deepslate_top")} if deep else \
            {"side": preview_base(A, "stone")}
        faces = {"up": "end", "down": "end", "side": "side"} if deep else {"side": "side"}
        A.scratch_model(Model("preview/materials_stone_block" + ("_deep" if deep else ""), [cube("stone", faces)],
                              tx, parent="block/block"))
    A.preview("new_materials_ores_world", ores_world_parts(), mode="world", width=1280, height=640, frame=3)
    A.preview("new_materials_tin_compare", compare_parts(A), mode="world", width=1600, height=420)
    A.preview("new_materials_lineup", lineup_parts(A), mode="world", width=3200, height=960, frame=3)
    A.sheet("sheet_materials_textures", TARGET, list(KEYS), zoom=6, cols=10)


def build(A):
    del KEYS[:]
    del ITEMS[:]
    ORE_PREVIEW.clear()
    build_ores(A)
    build_blocks(A)
    build_items(A)
    build_previews(A)
