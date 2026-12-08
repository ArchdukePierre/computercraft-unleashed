import math

import mcmodel as mc
from mcmodel import DIRS, Element, F, Model
from new_content import ARM_ROT, G, GOLD, GR, METAL, NS, TARGET, swatch
from pixelart import C, Canvas, mix
from unleashed_content import (AZ, CU, PALE, SS, ST, disc, facing_variants, glint, on_off_variants, outline, plate,
                               raised, ramp_at, ring_of, rivet, sunken)

IDS = ("copper_cable", "superconductor_cable", "grid_interface", "boiler", "steam_turbine", "wind_turbine",
       "hydro_turbine", "fission_reactor", "rtg", "battery_bank", "electric_furnace", "crusher", "arc_furnace",
       "centrifuge", "light_bulb", "table_lamp", "floor_lamp", "ceiling_lamp", "chandelier", "wall_lamp",
       "light_panel")

CUTOUT = "minecraft:cutout"
WARM = (255, 226, 178)

RUB = [C("#0b0b0d"), C("#131316"), C("#1b1b1f"), C("#25252a"), C("#313138"), C("#45454e")]
FROST = [C("#8d98a2"), C("#a9b4bd"), C("#c3cdd4"), C("#d9e1e6"), C("#ebf0f3"), C("#f9fbfc")]
SC = [C("#062a31"), C("#0b5661"), C("#11909f"), C("#2ccfdd"), C("#8af4fb"), C("#e6ffff")]
BRASS = [C("#3a2709"), C("#664611"), C("#936b1f"), C("#bd9234"), C("#dbb658"), C("#f2db96")]
FIRE = [C("#2b0b03"), C("#5c1805"), C("#9c300a"), C("#d65410"), C("#f5841c"), C("#ffbd4f"), C("#fff1b8")]
CHER = [C("#020814"), C("#061a3c"), C("#0a3474"), C("#1460c4"), C("#3d92f0"), C("#94ccff"), C("#eaf6ff")]
WATER = [C("#071a2b"), C("#0d2f4d"), C("#164c78"), C("#2470a8"), C("#4596d0"), C("#8cc4ec"), C("#d9f0ff")]
LEADC = [C("#262b33"), C("#353c46"), C("#46505b"), C("#5c6773"), C("#7a8692"), C("#a3adb7")]
HYD = [C("#10171e"), C("#18232d"), C("#21313e"), C("#2c4252"), C("#3b5769"), C("#557488")]
GRN = [C("#0a2410"), C("#11401c"), C("#1c6e2e"), C("#2fa646"), C("#5fdc72"), C("#b9ffc3"), C("#f0fff2")]
LI = [C("#0b2a33"), C("#124454"), C("#1b6478"), C("#2a8aa0"), C("#55b8cc"), C("#a6e3ee")]
HAZ_Y, HAZ_YL, HAZ_K = C("#e3b01e"), C("#b8860f"), C("#1a1a1c")
GRAPH = [C("#0d0d0e"), C("#18181a"), C("#232326"), C("#303034"), C("#45454b"), C("#62626a")]
REFR = [C("#2a1712"), C("#45261c"), C("#61372a"), C("#7e4a39"), C("#9d6450")]
WHITE = C("#ffffff")

LOCAL = {
    "north": ("east", "west", "up", "down"),
    "south": ("west", "east", "up", "down"),
    "west": ("north", "south", "up", "down"),
    "east": ("south", "north", "up", "down"),
    "up": ("west", "east", "north", "south"),
    "down": ("west", "east", "south", "north"),
}
OPP = {"north": "south", "south": "north", "west": "east", "east": "west", "up": "down", "down": "up"}


def to3d(d, u, v, t):
    return {
        "north": (16 - u, 16 - v, t), "south": (u, 16 - v, 16 - t),
        "west": (t, 16 - v, u), "east": (16 - t, 16 - v, 16 - u),
        "up": (u, 16 - t, v), "down": (u, t, 16 - v),
    }[d]


def to_face(d, p):
    x, y, z = p
    return {
        "north": (16 - x, 16 - y, z), "south": (x, 16 - y, 16 - z),
        "west": (z, 16 - y, x), "east": (16 - z, 16 - y, 16 - x),
        "up": (x, z, 16 - y), "down": (x, 16 - z, y),
    }[d]


def _span(a, b):
    return [min(a[i], b[i]) for i in range(3)], [max(a[i], b[i]) for i in range(3)]


def lbox(d, u1, u2, v1, v2, t1, t2):
    return _span(to3d(d, u1, v1, t1), to3d(d, u2, v2, t2))


def face_range(d, frm, to):
    return _span(to_face(d, frm), to_face(d, to))


def round_hole(hole, r):
    h1, h2, k1, k2 = hole
    out = []
    for v in range(int(k1), int(k2)):
        for u in range(int(h1), int(h2)):
            cx = min(max(u + 0.5, h1 + r), h2 - r)
            cy = min(max(v + 0.5, k1 + r), k2 - r)
            if math.hypot(u + 0.5 - cx, v + 0.5 - cy) > r + 0.02:
                out.append((u, v))
    return out


def recess(frm, to, side, hole, depth, tex, wall, floor=None, glow=False, corners=(), name="body"):
    (U1, V1, T1), (U2, V2, T2) = face_range(side, frm, to)
    um, up_, vm, vp = LOCAL[side]
    h1, h2, k1, k2 = hole
    td = T1 + depth
    wcull = side if mc.on_boundary(side, frm, to) else None
    els = []

    def outer(d, f, t):
        var = tex.get(d)
        return None if var is None else F(var, cull=d if mc.on_boundary(d, f, t) else None)

    if td < T2:
        f, t = lbox(side, U1, U2, V1, V2, td, T2)
        faces = {}
        for d in DIRS:
            if d != side and outer(d, f, t):
                faces[d] = outer(d, f, t)
        els.append(Element(f, t, faces, name=name))
    for a, b, c, e in ((U1, h1, V1, V2), (h2, U2, V1, V2), (h1, h2, V1, k1), (h1, h2, k2, V2)):
        if a >= b or c >= e:
            continue
        f, t = lbox(side, a, b, c, e, T1, td)
        faces = {side: F(tex[side], cull=wcull)}
        for edge, d, inner in ((a == U1, um, a == h2), (b == U2, up_, b == h1),
                               (c == V1, vm, c == k2), (e == V2, vp, e == k1)):
            if edge:
                if outer(d, f, t):
                    faces[d] = outer(d, f, t)
            elif inner:
                faces[d] = F(wall[0], wall[1], cull=wcull)
        els.append(Element(f, t, faces, name=name + "_rim"))
    solid = set(corners)
    for cu, cv in corners:
        f, t = lbox(side, cu, cu + 1, cv, cv + 1, T1, td)
        faces = {side: F(tex[side], cull=wcull)}
        for (du, dv), d in (((-1, 0), um), ((1, 0), up_), ((0, -1), vm), ((0, 1), vp)):
            nu, nv = cu + du, cv + dv
            if h1 <= nu < h2 and k1 <= nv < k2 and (nu, nv) not in solid:
                faces[d] = F(wall[0], wall[1], cull=wcull)
        els.append(Element(f, t, faces, name=name + "_round"))
    if floor is not None:
        f, t = lbox(side, h1, h2, k1, k2, td, td)
        els.append(Element(f, t, {side: F(floor[0], floor[1], cull=wcull, glow=glow)}, name=name + "_floor"))
    return els


def shell(spec, depth=1, name="case"):
    els = []
    for side in DIRS:
        s = spec[side]
        U = (0, 16) if side in ("north", "south") else (depth, 16 - depth)
        V = (0, 16) if side not in ("up", "down") else (depth, 16 - depth)
        f, t = lbox(side, U[0], U[1], V[0], V[1], 0, depth)
        tex = {side: s["tex"]}
        for d in LOCAL[side]:
            if mc.on_boundary(d, f, t):
                tex[d] = spec[d]["tex"]
        if s.get("hole") is None:
            faces = {d: F(var, cull=d) for d, var in tex.items()}
            els.append(Element(f, t, faces, name=name))
        else:
            els += recess(f, t, side, s["hole"], depth, tex, s["wall"], s.get("floor"), s.get("glow", False),
                          s.get("corners", ()), name=name)
    return els


def octa(axis, a1, a2, b1, b2, l1, l2, cut, faces_fn, name):
    def mk(p1, p2, q1, q2):
        if axis == "y":
            return [p1, l1, q1], [p2, l2, q2]
        if axis == "z":
            return [p1, q1, l1], [p2, q2, l2]
        return [l1, p1, q1], [l2, p2, q2]

    out = []
    for p1, p2, q1, q2 in ((a1, a2, b1 + cut, b2 - cut), (a1 + cut, a2 - cut, b1, b2)):
        f, t = mk(p1, p2, q1, q2)
        out.append(Element(f, t, faces_fn(), name=name))
    return out


def ring_oct(cx, cz, R, y1, y2, t, c, outer, inner, up=None, down=None, name="ring"):
    els = []
    walls = ((cx - R + c, cx + R - c, cz - R, cz - R + t, "north"),
             (cx - R + c, cx + R - c, cz + R - t, cz + R, "south"),
             (cx - R, cx - R + t, cz - R + c, cz + R - c, "west"),
             (cx + R - t, cx + R, cz - R + c, cz + R - c, "east"))
    for x1, x2, z1, z2, o in walls:
        faces = {o: outer(o), OPP[o]: inner(OPP[o])}
        for d in (("west", "east") if o in ("north", "south") else ("north", "south")):
            faces[d] = outer(d)
        if up:
            faces["up"] = up()
        if down:
            faces["down"] = down()
        els.append(Element([x1, y1, z1], [x2, y2, z2], faces, name=name))
    if t < c:
        for sx in (-1, 1):
            for sz in (-1, 1):
                xa, xb = sorted((cx + sx * (R - t), cx + sx * (R - c)))
                za, zb = sorted((cz + sz * (R - t), cz + sz * (R - c)))
                xo, zo = ("west" if sx < 0 else "east"), ("north" if sz < 0 else "south")
                faces = {xo: outer(xo), zo: outer(zo), OPP[xo]: inner(OPP[xo]), OPP[zo]: inner(OPP[zo])}
                if up:
                    faces["up"] = up()
                if down:
                    faces["down"] = down()
                els.append(Element([xa, y1, za], [xb, y2, zb], faces, name=name + "_corner"))
    return els


def cube_faces(var, uv=None, skip=(), **kw):
    return {d: F(var, uv, **kw) for d in DIRS if d not in skip}


def shaded(var, hi, mid, lo, top=None, bottom=None):
    return {"up": F(var, top or hi), "down": F(var, bottom or lo), "north": F(var, mid), "west": F(var, hi),
            "south": F(var, mid), "east": F(var, lo)}


def moved(els, dx=0.0, dy=0.0, dz=0.0):
    out = []
    for e in els:
        rot = None
        if e.rotation:
            rot = dict(e.rotation)
            o = rot["origin"]
            rot["origin"] = [o[0] + dx, o[1] + dy, o[2] + dz]
        n = Element([e.frm[0] + dx, e.frm[1] + dy, e.frm[2] + dz], [e.to[0] + dx, e.to[1] + dy, e.to[2] + dz],
                    {}, name=e.name, rotation=rot, shade=e.shade)
        n.faces = {d: f for d, f in e.faces.items()}
        for d, f in n.faces.items():
            if f.cull and not mc.on_boundary(d, n.frm, n.to):
                g = f.copy()
                g.uv, g.rot, g.cull = f.uv, f.rot, None
                n.faces[d] = g
        out.append(n)
    return out


def lit(els, var, tint=False):
    for e in els:
        for f in e.faces.values():
            if f.tex == var:
                f.glow = True
                if tint:
                    f.tint = 0
    return els

def tx(A, name, frames, **kw):
    A.tex(TARGET, "block/" + name, frames, **kw)
    return NS + "block/" + name


def bmodel(A, path, els, tex, emissive=None, gui=None, cutout=False, disp=None):
    if disp is None:
        disp = mc.display(gui=gui) if gui else mc.display()
    A.model(TARGET, Model("block/" + path, els, tex, parent="block/block", disp=disp, emissive=emissive,
                          render_type=CUTOUT if cutout else None))
    return NS + "block/" + path


def item(A, name, model):
    A.model(TARGET, Model("item/" + name, parent=model))


def gui_at(scale, dy=0.0, rot=(30, 225, 0), dx=0.0):
    return {"rotation": list(rot), "translation": [dx, dy, 0], "scale": [scale, scale, scale]}

def hazard(c, x1, y1, x2, y2, w=2, phase=0):
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            c.set(x, y, HAZ_Y if ((x + y + phase) // w) % 2 == 0 else HAZ_K)


def bolts(c, pts, head=None, shade=None):
    for x, y in pts:
        rivet(c, x, y, head or ST["hi2"], shade or ST["dk"])


def shade_ring(c, pts, cx, cy, hi, mid, lo, k=0.35):
    for x, y in pts:
        a = math.atan2(y + 0.5 - cy, x + 0.5 - cx)
        v = math.cos(a + 3 * math.pi / 4)
        c.set(x, y, hi if v > k else lo if v < -k else mid)


def annulus(cx, cy, r_out, r_in, x1=0, y1=0, x2=15, y2=15):
    inner = set(disc(cx, cy, r_in, x1, y1, x2, y2))
    return [p for p in disc(cx, cy, r_out, x1, y1, x2, y2) if p not in inner]


def polar(c, cx, cy, r, fn, x1=0, y1=0, x2=15, y2=15):
    for x, y in disc(cx, cy, r, x1, y1, x2, y2):
        dx, dy = x + 0.5 - cx, y + 0.5 - cy
        col = fn(math.hypot(dx, dy), math.atan2(dy, dx))
        if col is not None:
            c.set(x, y, col)


def louvres(c, x1, x2, y1, y2, dark, lit_):
    for y in range(y1, y2 + 1, 2):
        c.hline(x1, x2, y, dark)
        c.hline(x1, x2, y + 1, lit_)


def swatches(c, row, cols):
    for i, col in enumerate(cols):
        c.set(i, row, col)


def pal_canvas(fill=None):
    return Canvas(16, 16, fill or ST["base"])

def cable_multipart(core, arm):
    mp = [{"apply": {"model": core}}]
    for d, (x, y) in ARM_ROT.items():
        ap = {"model": arm}
        if x:
            ap["x"] = x
        if y:
            ap["y"] = y
        mp.append({"when": {d: "true"}, "apply": ap})
    return {"multipart": mp}


def copper_cable_tex():
    c = Canvas(16, 16, RUB[2])
    for v, col in enumerate((RUB[3], RUB[5], RUB[3], RUB[1])):
        c.hline(0, 5, v, col)
    c.noise(0, 0, 4, 3, 1, 901)
    c.vline(5, 0, 3, RUB[1])
    c.set(5, 1, RUB[3])
    end = ["aaab", "aCcd", "acCd", "bddd"]
    pal = {"a": RUB[3], "b": RUB[2], "d": RUB[1], "C": CU[4], "c": CU[2]}
    for y, row in enumerate(end):
        for x, ch in enumerate(row):
            c.set(6 + x, y, pal[ch])
    splice = ["5443", "4432", "4332", "3221"]
    for y, row in enumerate(splice):
        for x, ch in enumerate(row):
            c.set(10 + x, y, CU[int(ch)])
    return c


def copper_core():
    return [Element([6, 6, 6], [10, 10, 10], cube_faces("cable", [10, 0, 14, 4]), name="splice")]


def copper_arm():
    side = lambda p: (p[2], 10 - p[1])
    flat = lambda p: (p[2], p[0] - 6)
    return [Element([6, 6, 0], [10, 10, 6], {
        "up": F("cable", along=flat), "down": F("cable", along=flat),
        "west": F("cable", along=side), "east": F("cable", along=side),
        "north": F("cable", [6, 0, 10, 4], cull="north"),
    }, name="jacket")]


def sc_jacket_tex():
    c = Canvas(16, 16, FROST[3])
    c.hline(0, 5, 0, FROST[5])
    c.hline(0, 5, 1, FROST[2])
    c.noise(0, 0, 5, 1, 2, 903)
    c.set(5, 0, FROST[3])
    c.set(5, 1, FROST[1])
    swatches(c, 3, (FROST[5], FROST[4], FROST[3], FROST[2], FROST[1]))
    return c


def sc_core_tex():
    c = Canvas(16, 16, SC[4])
    c.hline(0, 5, 0, SC[4])
    for u in (1, 4):
        c.set(u, 0, SC[5])
    c.hline(0, 5, 1, SC[3])
    c.fill(8, 0, 11, 3, SC[4])
    return c


SC_FACE = {"up": swatch(0, 3), "west": swatch(1, 3), "north": swatch(2, 3), "south": swatch(2, 3),
           "east": swatch(3, 3), "down": swatch(4, 3)}


def sc_arm():
    els = []
    for x1, x2 in ((6, 7.5), (8.5, 10)):
        for y1, y2 in ((6, 7.5), (8.5, 10)):
            faces = {"north": F("jacket", swatch(2, 3), cull="north")}
            if x1 == 6:
                faces["west"] = F("jacket", along=lambda p, y2=y2: (p[2], y2 - p[1]))
            if x2 == 10:
                faces["east"] = F("jacket", along=lambda p, y2=y2: (p[2], y2 - p[1]))
            if y2 == 10:
                faces["up"] = F("jacket", along=lambda p, x1=x1: (p[2], p[0] - x1))
            if y1 == 6:
                faces["down"] = F("jacket", along=lambda p, x1=x1: (p[2], p[0] - x1))
            els.append(Element([x1, y1, 0], [x2, y2, 6], faces, name="jacket"))
    flat = lambda p: (p[2], p[0] - 7.5)
    side = lambda p: (p[2], 8.5 - p[1])
    els.append(Element([7.5, 6, 0], [8.5, 10, 6], {
        "up": F("core", along=flat), "down": F("core", along=flat),
        "north": F("core", swatch(9, 1), cull="north")}, name="line_v"))
    els.append(Element([6, 7.5, 0], [10, 8.5, 6], {
        "west": F("core", along=side), "east": F("core", along=side),
        "north": F("core", swatch(9, 1), cull="north")}, name="line_h"))
    return lit(els, "core")


def sc_core():
    els = []
    for x1, x2 in ((6, 7.5), (8.5, 10)):
        for y1, y2 in ((6, 7.5), (8.5, 10)):
            for z1, z2 in ((6, 7.5), (8.5, 10)):
                faces = {}
                for d, on in (("west", x1 == 6), ("east", x2 == 10), ("down", y1 == 6), ("up", y2 == 10),
                              ("north", z1 == 6), ("south", z2 == 10)):
                    if on:
                        faces[d] = F("jacket", SC_FACE[d])
                els.append(Element([x1, y1, z1], [x2, y2, z2], faces, name="jacket"))
    line = swatch(9, 1)
    for frm, to, ds in (([7.5, 6, 6], [8.5, 10, 10], ("up", "down", "north", "south")),
                        ([6, 7.5, 6], [10, 8.5, 10], ("west", "east", "north", "south")),
                        ([6, 6, 7.5], [10, 10, 8.5], ("west", "east", "up", "down"))):
        els.append(Element(frm, to, {d: F("core", line, glow=True) for d in ds}, name="line"))
    return els


def build_cables(A):
    t = tx(A, "copper_cable", copper_cable_tex())
    tex = {"particle": t, "cable": t}
    core = bmodel(A, "copper_cable_core", copper_core(), tex)
    arm = bmodel(A, "copper_cable_arm", copper_arm(), tex)
    A.blockstate(TARGET, "copper_cable", cable_multipart(core, arm))
    els = copper_core() + copper_arm() + [mc.rotate_element(e, "y", 180) for e in copper_arm()]
    A.model(TARGET, Model("item/copper_cable", els, tex, parent="block/block", disp=mc.display()))
    A.preview("new_copper_cable", [{"model": NS + "item/copper_cable"}])

    j = tx(A, "superconductor_cable", sc_jacket_tex())
    g = tx(A, "superconductor_cable_core", sc_core_tex())
    tex = {"particle": j, "jacket": j, "core": g}
    core = bmodel(A, "superconductor_cable_core", sc_core(), tex, emissive="core")
    arm = bmodel(A, "superconductor_cable_arm", sc_arm(), tex, emissive="core")
    A.blockstate(TARGET, "superconductor_cable", cable_multipart(core, arm))
    els = sc_core() + sc_arm() + [mc.rotate_element(e, "y", 180) for e in sc_arm()]
    A.model(TARGET, Model("item/superconductor_cable", els, tex, parent="block/block", disp=mc.display(),
                          emissive="core"))
    A.preview("new_superconductor_cable", [{"model": NS + "item/superconductor_cable"}])

def gi_front():
    c = plate(G["up"], G["up_hi"], G["up_lo"], 905)
    c.fill(3, 1, 12, 3, GR[2])
    c.hline(3, 12, 1, GR[1])
    c.hline(5, 10, 2, GOLD["dk"])
    for x in (4, 8, 11):
        c.set(x, 2, GOLD["hi"])
    raised(c, 3, 4, 12, 11, G["lo"], G["lo_hi"], G["lo_lo"])
    c.fill(4, 5, 11, 10, GR[0])
    for x in range(5, 11, 2):
        c.set(x, 13, G["edge"])
        c.set(x, 14, G["up_hi"])
    bolts(c, ((1, 12), (13, 12)), G["lo_hi"], G["edge"])
    outline(c)
    return c


def gi_side():
    c = plate(G["up"], G["up_hi"], G["up_lo"], 907)
    raised(c, 2, 2, 13, 13, G["lo"], G["lo_hi"], G["lo_lo"], seed=909, amp=1)
    bolts(c, ((3, 3), (11, 3), (3, 11), (11, 11)), G["up_hi"], G["edge"])
    ring = annulus(8, 8, 4.3, 2.4, 2, 2, 13, 13)
    shade_ring(c, ring, 8, 8, BRASS[5], BRASS[3], BRASS[2])
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        c.set(x, y, BRASS[4] if x + y < 15 else BRASS[2])
    outline(c)
    return c


JACK = [
    "hlhlhlhl",
    "lhlhlhlh",
    "kkkkkkkk",
    "kkkkkkkk",
    "kkmeemkk",
    "kkmeemkk",
]


def gi_port():
    c = Canvas(16, 16, GR[0])
    pal = {"h": GOLD["hi"], "l": GOLD["lo"], "k": C("#0e1012"), "m": GR[3], "e": GR[2]}
    for y, row in enumerate(JACK):
        for x, ch in enumerate(row):
            c.set(x, y, pal[ch])
    c.fill(8, 0, 13, 5, C("#0b0c0e"))
    for x, y in annulus(11, 3, 3.0, 2.2, 8, 0, 13, 5):
        c.set(x, y, GR[2] if x + y < 14 else GR[1])
    c.fill(10, 2, 11, 3, CU[2])
    c.set(10, 2, CU[4])
    c.set(11, 3, CU[1])
    c.set(0, 8, GR[2])
    return c


def gi_led(on):
    c = Canvas(16, 16, GR[1])
    if on:
        swatches(c, 0, (C("#8dff9a"), C("#ffc246"), C("#46d45a"), C("#d9901c")))
    else:
        swatches(c, 0, (C("#1f3a24"), C("#3d2e12"), C("#18281b"), C("#2b210d")))
    return c


def gi_elements(on):
    wall = ("port", swatch(0, 8))
    hole = (5, 11, 5, 11)
    sock = {"tex": "side", "hole": hole, "wall": wall, "floor": ("port", [8, 0, 14, 6]),
            "corners": round_hole(hole, 3)}
    spec = {d: sock for d in DIRS}
    spec["north"] = {"tex": "front", "hole": (4, 12, 5, 11), "wall": wall, "floor": ("port", [0, 0, 8, 6])}
    els = shell(spec)
    for x1, k in ((10.5, 0), (4, 1)):
        face, side = swatch(k, 0), swatch(k + 2, 0)
        els.append(Element([x1, 5, 0.5], [x1 + 1.5, 6.5, 1], {
            "north": F("led", face, cull="north", glow=on), "up": F("led", side, cull="north", glow=on),
            "west": F("led", side, cull="north", glow=on), "east": F("led", side, cull="north", glow=on),
        }, name="led"))
    return els


def build_grid_interface(A):
    base = {"particle": tx(A, "grid_interface_side", gi_side()), "side": NS + "block/grid_interface_side",
            "front": tx(A, "grid_interface_front", gi_front()), "port": tx(A, "grid_interface_port", gi_port())}
    off = bmodel(A, "grid_interface", gi_elements(False), dict(base, led=tx(A, "grid_interface_led", gi_led(False))))
    on = bmodel(A, "grid_interface_active", gi_elements(True),
                dict(base, led=tx(A, "grid_interface_led_on", gi_led(True))), emissive="led")
    A.blockstate(TARGET, "grid_interface", facing_variants([({"active": "false"}, off), ({"active": "true"}, on)]))
    item(A, "grid_interface", off)
    A.preview("new_grid_interface", [{"model": off}])
    A.preview("new_grid_interface_active", [{"model": on}])

PARTS_SW = {}


def parts_tex():
    c = Canvas(16, 16, ST["dk"])
    dial = ["abbbc", "bWWrd", "bWkWd", "btWtd", "cdddd"]
    pal = {"a": BRASS[5], "b": BRASS[4], "c": BRASS[3], "d": BRASS[2], "W": C("#efe9da"), "r": C("#c8322a"),
           "k": C("#2a2a2a"), "t": C("#8a8578")}
    for y, row in enumerate(dial):
        for x, ch in enumerate(row):
            c.set(x, y, pal[ch])
    for y, col in enumerate((C("#dcebf0"), C("#b9d3dc"), C("#7fb7dc"), C("#3c86c4"))):
        c.set(6, y, col)
    c.set(6, 2, C("#a9d6f2"))
    rows = {6: ("st_hi2", ST["hi2"]), 7: ("st_hi", ST["hi"]), 8: ("st_mid", ST["mid"]), 9: ("st", ST["base"]),
            10: ("st_lo", ST["lo"]), 11: ("st_dk", ST["dk"])}
    for x, (name, col) in rows.items():
        c.set(x, 6, col)
        PARTS_SW[name] = swatch(x, 6)
    for i, col in enumerate(BRASS):
        c.set(i, 7, col)
        PARTS_SW["brass%d" % i] = swatch(i, 7)
    for i, col in enumerate(CU):
        c.set(i, 8, col)
        PARTS_SW["cu%d" % i] = swatch(i, 8)
    for i, col in enumerate(SS.values()):
        c.set(8 + i, 7, col)
    PARTS_SW.update(ss_dk=swatch(8, 7), ss_lo=swatch(9, 7), ss=swatch(10, 7), ss_hi=swatch(11, 7),
                    ss_hi2=swatch(12, 7))
    return c


def sw(name):
    return PARTS_SW[name]


def brass_faces(var="parts"):
    return shaded(var, sw("brass4"), sw("brass3"), sw("brass2"), top=sw("brass5"), bottom=sw("brass1"))


def steel_faces(var="parts"):
    return shaded(var, sw("st_hi"), sw("st_mid"), sw("st_lo"), top=sw("st_hi2"), bottom=sw("st_dk"))


def boiler_face(front):
    c = Canvas(16, 16, ST["dk"])
    c.hline(0, 15, 0, ST["hi2"])
    c.hline(0, 15, 1, ST["mid"])
    for x in (2, 7, 8, 13):
        c.set(x, 1, ST["hi"])
    for x0 in (0, 14):
        c.vline(x0, 2, 8, ST["hi"] if x0 == 0 else ST["mid"])
        c.vline(x0 + 1, 2, 8, ST["mid"] if x0 == 0 else ST["lo"])
        for y in (3, 7):
            c.set(x0 + (0 if x0 == 0 else 1), y, ST["hi2"])
    c.fill(0, 9, 15, 15, ST["base"])
    c.noise(0, 10, 15, 14, 2, 911 if front else 913)
    c.hline(0, 15, 9, ST["hi2"])
    c.hline(0, 15, 15, ST["dk"])
    c.vline(0, 9, 15, ST["hi"])
    c.vline(15, 10, 15, ST["lo"])
    bolts(c, ((1, 10), (13, 10), (1, 13), (13, 13)))
    if front:
        c.hline(3, 12, 9, ST["hi2"])
        c.vline(3, 10, 14, ST["hi"])
        c.vline(12, 10, 14, ST["lo"])
        c.set(3, 10, BRASS[4])
        c.set(3, 14, BRASS[3])
        c.set(12, 12, BRASS[4])
    else:
        louvres(c, 4, 11, 11, 13, ST["dk"], ST["mid"])
    return c


def boiler_drum():
    c = Canvas(16, 16, SS["base"])
    ramp = (SS["hi2"], SS["hi2"], SS["hi"], SS["hi"], SS["base"], SS["base"], SS["base"], SS["lo"], SS["lo"],
            SS["lo"], SS["dk"], SS["dk"])
    for x in range(2, 14):
        c.vline(x, 2, 9, ramp[x - 2])
    c.noise(2, 2, 13, 9, 3, 915)
    for x in range(2, 14):
        c.set(x, 2, mix(c.get(x, 2), WHITE, 0.25))
    for y in (3, 8):
        for x in range(16):
            t = (x - 2) / 11.0
            c.set(x, y, BRASS[5] if t < 0.2 else BRASS[4] if t < 0.5 else BRASS[3] if t < 0.8 else BRASS[2])
    for x in range(3, 14, 2):
        c.set(x, 4, SS["lo"])
        c.set(x, 7, SS["lo"])
        c.set(x, 2, SS["dk"] if x > 9 else SS["lo"])
    for y in (5, 6):
        c.set(8, y, SS["dk"])
    c.hline(0, 15, 9, SS["dk"])
    return c


def boiler_top():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 917)
    for i in (0, 1, 14, 15):
        c.hline(0, 15, i, ST["mid"] if i in (1, 14) else ST["hi"])
        c.vline(i, 0, 15, ST["mid"] if i in (1, 14) else ST["hi"])
    c.hline(1, 15, 15, ST["lo"])
    c.vline(15, 1, 15, ST["lo"])
    bolts(c, ((0, 0), (14, 0), (0, 14), (14, 14)))
    for x, y in disc(8, 8, 6.2, 2, 2, 13, 13):
        r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
        lightv = -((x + 0.5 - 8) + (y + 0.5 - 8)) / 12.0
        c.set(x, y, mix(SS["base"], SS["hi2"] if lightv > 0 else SS["dk"], min(1.0, abs(lightv) * (r / 6.0) * 1.8)))
    for x, y in annulus(8, 8, 5.6, 4.6, 2, 2, 13, 13):
        if (x + y) % 2 == 0:
            c.set(x, y, SS["lo"])
    raised(c, 5, 5, 10, 10, ST["mid"], ST["hi2"], ST["dk"])
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        c.set(x, y, BRASS[4])
    c.fill(6, 6, 9, 9, ST["lo"])
    c.fill(7, 7, 8, 8, C("#0a0b0c"))
    c.set(6, 6, ST["hi"])
    return c


def boiler_bottom():
    c = plate(ST["base"], ST["hi"], ST["lo"], 919)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12), (7, 2), (7, 12), (2, 7), (12, 7)):
        rivet(c, x, y, ST["hi2"], ST["dk"])
    return c


def boiler_fire(lit_, k=0):
    import random
    rng = random.Random(921 + k)
    c = Canvas(16, 16, C("#1a1714"))
    c.fill(4, 10, 11, 14, C("#2b2622"))
    c.hline(4, 11, 10, C("#3d3631"))
    c.hline(4, 11, 14, C("#151210"))
    for x in (5, 7, 9):
        for y in (11, 12, 13):
            if lit_:
                c.set(x, y, FIRE[rng.choice((4, 5, 5, 6))] if y < 13 else FIRE[rng.choice((3, 4))])
            else:
                c.set(x, y, C("#3a1208") if y == 13 else C("#140806"))
        if lit_:
            c.set(x + 1, 11, mix(C("#2b2622"), FIRE[3], 0.35))
    c.set(10, 12, C("#5a524b"))
    return c


def boiler_elements(on):
    st_in = sw("st_dk")
    tex = {"north": "front", "south": "side", "west": "side", "east": "side", "down": "bottom", "up": "deck"}
    els = recess([0, 0, 0], [16, 7, 16], "north", (4, 12, 10, 15), 1, tex, ("parts", st_in),
                 floor=("fire", None), glow=on, name="firebox")
    els += octa("y", 2, 14, 2, 14, 7, 14, 2, lambda: {"north": F("drum"), "south": F("drum"), "west": F("drum"),
                                                        "east": F("drum"), "up": F("top")}, "drum")
    for x, z in ((0, 0), (14, 0), (0, 14), (14, 14)):
        frm, to = [x, 7, z], [x + 2, 14, z + 2]
        faces = {}
        for d in ("north", "south", "west", "east"):
            faces[d] = F("front" if d == "north" else "side", cull=d) if mc.on_boundary(d, frm, to) \
                else F("parts", st_in)
        els.append(Element(frm, to, faces, name="post"))
    under = sw("st_lo")
    for frm, to in (([0, 14, 0], [16, 16, 2]), ([0, 14, 14], [16, 16, 16]), ([0, 14, 2], [2, 16, 14]),
                    ([14, 14, 2], [16, 16, 14])):
        faces = {"up": F("top", cull="up"), "down": F("parts", under)}
        for d in ("north", "south", "west", "east"):
            if mc.on_boundary(d, frm, to):
                faces[d] = F("front" if d == "north" else "side", cull=d)
            elif (d in ("north", "south")) == (to[0] - frm[0] == 16):
                faces[d] = F("parts", st_in)
        els.append(Element(frm, to, faces, name="beam"))
    pipe = steel_faces()
    els.append(Element([6, 14, 6], [10, 15, 10], {d: pipe[d] for d in ("north", "south", "west", "east")},
                       name="outlet"))
    fl = steel_faces()
    fl["up"] = F("top")
    els.append(Element([5, 15, 5], [11, 16, 11], fl, name="outlet_flange"))
    els.append(Element([11, 14, 3], [12, 15, 4], brass_faces(), name="safety_valve"))
    els.append(Element([10.5, 15, 2.5], [12.5, 15.5, 4.5], brass_faces(), name="safety_valve_cap"))
    g = brass_faces()
    g["north"] = F("parts", [0, 0, 5, 5])
    els.append(Element([5.5, 8.5, 1], [10.5, 13.5, 2], g, name="gauge"))
    glass = {"east": F("parts", [6, 0, 7, 4]), "north": F("parts", sw("ss_hi")), "south": F("parts", sw("ss_lo"))}
    els.append(Element([14, 8.5, 7.5], [14.75, 11.5, 8.5], glass, name="sight_glass"))
    for y in (7.5, 11.5):
        els.append(Element([14, y, 7.25], [15, y + 1, 8.75], brass_faces(), name="sight_fitting"))
    return els


def build_boiler(A):
    base = {"particle": tx(A, "boiler_side", boiler_face(False)), "side": NS + "block/boiler_side",
            "front": tx(A, "boiler_front", boiler_face(True)), "drum": tx(A, "boiler_drum", boiler_drum()),
            "top": tx(A, "boiler_top", boiler_top()), "bottom": tx(A, "boiler_bottom", boiler_bottom()),
            "deck": NS + "block/boiler_bottom", "parts": tx(A, "boiler_parts", parts_tex())}
    off = bmodel(A, "boiler", boiler_elements(False), dict(base, fire=tx(A, "boiler_fire", boiler_fire(False))))
    on = bmodel(A, "boiler_lit", boiler_elements(True),
                dict(base, fire=tx(A, "boiler_fire_lit", [boiler_fire(True, k) for k in range(4)], frametime=3)),
                emissive="fire")
    A.blockstate(TARGET, "boiler", facing_variants([({"lit": "false"}, off), ({"lit": "true"}, on)]))
    item(A, "boiler", off)
    A.preview("new_boiler", [{"model": off}])
    A.preview("new_boiler_lit", [{"model": on}], frame=1)

def st_side_east():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 931)
    for x in (0, 7, 8, 13, 14, 15):
        c.vline(x, 0, 15, ST["mid"] if x in (8, 15) else ST["hi"])
    for x, ys in ((15, (2, 7, 12)), (7, (3, 11)), (0, (4, 11))):
        for y in ys:
            c.set(x, y, ST["hi2"])
            c.set(x, y + 1, ST["dk"])
    for y in range(1, 15):
        c.hline(9, 12, y, ST["hi"] if y % 3 == 1 else ST["lo"] if y % 3 == 0 else ST["base"])
    for y in range(1, 15):
        for x in range(1, 7):
            col = (CU[4], CU[3], CU[3], CU[2], CU[3], CU[2])[x - 1]
            c.set(x, y, col if y % 2 else mix(col, CU[1], 0.4))
    for y in (1, 7, 14):
        c.hline(1, 6, y, ST["mid"] if y != 1 else ST["hi"])
    c.hline(0, 15, 0, ST["hi2"])
    c.hline(0, 15, 15, ST["dk"])
    return c


def st_top(bottom=False):
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 933 if bottom else 935)
    for y in (0, 1, 2, 7, 8, 15):
        c.hline(0, 15, y, ST["hi"] if y in (0, 7, 15) else ST["mid"])
    for x in (2, 13):
        c.set(x, 1, ST["hi2"])
        c.set(x, 7, ST["hi2"])
    for x in range(1, 15):
        for y in range(9, 15):
            col = CU[4] if x < 5 else CU[3] if x < 11 else CU[2]
            c.set(x, y, col if y % 2 else mix(col, CU[1], 0.4))
    c.vline(1, 9, 14, ST["hi"])
    c.vline(14, 9, 14, ST["lo"])
    c.vline(8, 9, 14, ST["mid"])
    ring = annulus(8, 4.5, 2.4 if bottom else 1.9, 1.0, 1, 3, 14, 6)
    shade_ring(c, ring, 8, 4.5, SS["hi2"], SS["base"], SS["lo"])
    for p in disc(8, 4.5, 1.0, 1, 3, 14, 6):
        c.set(*p, ST["dk"])
    c.vline(0, 0, 15, ST["hi"])
    c.vline(15, 0, 15, ST["lo"])
    if bottom:
        c = Canvas(16, 16).map(lambda x, y, p: c.get(x, 15 - y))
    return c


def st_front():
    c = plate(ST["base"], ST["hi"], ST["lo"], 937, edge=False)
    ring = annulus(8, 8, 6.4, 5.0)
    shade_ring(c, ring, 8, 8, ST["hi2"], ST["hi"], ST["dk"])
    for i in range(8):
        a = i * math.pi / 4 + math.pi / 8
        c.set(int(8 + 5.7 * math.cos(a)), int(8 + 5.7 * math.sin(a)), SS["base"])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(c, x, y, ST["hi2"], ST["dk"])
    c.set(7, 0, HAZ_Y)
    c.set(8, 0, HAZ_Y)
    outline(c)
    return c


def st_back():
    c = plate(ST["base"], ST["hi"], ST["lo"], 939)
    for x, y in disc(8, 6.5, 4.6, 2, 1, 13, 12):
        r = math.hypot(x + 0.5 - 8, y + 0.5 - 6.5)
        c.set(x, y, ST["dk"] if int(r * 1.3) % 2 == 0 else ST["mid"])
    c.fill(7, 5, 8, 7, ST["hi"])
    raised(c, 3, 11, 12, 14, ST["mid"], ST["hi"], ST["dk"])
    for x in (5, 7, 9):
        c.fill(x, 12, x + 1, 13, CU[3])
        c.set(x, 12, CU[5])
    return c


def st_ring():
    c = Canvas(16, 16, ST["dk"])
    c.frame(0, 0, 15, 15, ST["mid"])
    for i in (3, 8, 12):
        for x, y in ((i, 0), (0, i), (i, 15), (15, i)):
            c.set(x, y, ST["hi"])
    return c


def st_rotor(phase=0.0, blur=0.0, n=3, duty=0.3):
    c = Canvas(16, 16, ST["dk"])
    for x, y in disc(8, 8, 5.2, 3, 3, 12, 12):
        dx, dy = x + 0.5 - 8, y + 0.5 - 8
        r, a = math.hypot(dx, dy), math.atan2(dy, dx)
        if r < 1.5:
            c.set(x, y, SS["hi2"] if dx + dy < 0 else SS["base"])
            continue
        if r > 4.5:
            c.set(x, y, ST["mid"] if dx + dy < 0 else ST["lo"])
            continue
        f = ((a - phase) * n / (2 * math.pi)) % 1.0
        if f < duty:
            t = f / duty
            col = SS["hi2"] if t < 0.3 else SS["hi"] if t < 0.7 else SS["base"]
            if blur:
                col = mix(col, SS["lo"], blur)
        else:
            col = C("#0f1113")
        c.set(x, y, col)
    return c


def glass_tex(glints, col=C("#e8f1f4"), col2=C("#b7ccd5")):
    c = Canvas(16, 16)
    for i, (x, y) in enumerate(glints):
        c.set(x, y, col if i < 2 else col2)
    return c


def st_elements(spinning):
    hole = (3, 13, 3, 13)
    els = recess([0, 0, 0], [16, 16, 2.5], "north", hole, 2,
                 {"north": "front", "south": "ring", "up": "top", "down": "bottom", "west": "west", "east": "east"},
                 ("parts", sw("st_dk")), floor=("rotor", None), corners=round_hole(hole, 5), name="front_flange")
    els.append(Element([3, 3, 0.75], [13, 13, 0.75], {"north": F("glass", cull="north")}, name="glass"))
    for frm, to, full in (([1, 1, 2.5], [15, 15, 7], False), ([0, 0, 7], [16, 16, 9], True),
                          ([1, 1, 9], [15, 15, 15], False), ([0, 0, 15], [16, 16, 16], True)):
        faces = {}
        for d, var in (("up", "top"), ("down", "bottom"), ("west", "west"), ("east", "east")):
            faces[d] = F(var, cull=d if mc.on_boundary(d, frm, to) else None)
        if full:
            faces["north"] = F("ring")
            faces["south"] = F("back", cull="south") if to[2] == 16 else F("ring")
        els.append(Element(frm, to, faces, name="flange" if full else "section"))
    return els


def build_steam_turbine(A):
    east = st_side_east()
    base = {"particle": tx(A, "steam_turbine_front", st_front()), "front": NS + "block/steam_turbine_front",
            "east": tx(A, "steam_turbine_east", east), "west": tx(A, "steam_turbine_west", east.flip_x()),
            "top": tx(A, "steam_turbine_top", st_top()), "bottom": tx(A, "steam_turbine_bottom", st_top(True)),
            "back": tx(A, "steam_turbine_back", st_back()), "ring": tx(A, "steam_turbine_ring", st_ring()),
            "glass": tx(A, "steam_turbine_glass", glass_tex(((5, 6), (6, 5)))),
            "parts": NS + "block/boiler_parts"}
    off = bmodel(A, "steam_turbine", st_elements(False), dict(base, rotor=tx(A, "steam_turbine_rotor", st_rotor())),
                 cutout=True)
    spin = [st_rotor(2 * math.pi / 3 * k / 4, 0.2) for k in range(4)]
    on = bmodel(A, "steam_turbine_spinning", st_elements(True),
                dict(base, rotor=tx(A, "steam_turbine_rotor_spin", spin, frametime=1)), cutout=True)
    A.blockstate(TARGET, "steam_turbine", facing_variants([({"spinning": "false"}, off), ({"spinning": "true"}, on)]))
    item(A, "steam_turbine", off)
    A.preview("new_steam_turbine", [{"model": off}])
    A.preview("new_steam_turbine_spinning", [{"model": on}], frame=1)

NAC = dict(dk=C("#7d848b"), lo=C("#a2a8ae"), base=C("#c4c9ce"), hi=C("#dde1e4"), hi2=C("#f1f3f5"))
BLADE = tuple((3.0 - 0.2 * i, 3 * i, 3 * i + 3) for i in range(8))
TOWER = dict(dk=C("#a9b0b6"), lo=C("#c3c9ce"), base=C("#d6dbdf"), hi=C("#e3e7ea"), hi2=C("#eef1f3"))


def nacelle_side():
    c = Canvas(16, 16, NAC["base"])
    c.noise(0, 0, 15, 15, 2, 941)
    c.hline(0, 15, 4, NAC["hi2"])
    c.hline(0, 15, 5, NAC["hi"])
    c.hline(0, 15, 10, NAC["lo"])
    c.hline(0, 15, 11, NAC["dk"])
    c.hline(0, 15, 7, GOLD["base"])
    for x in (6, 11):
        c.vline(x, 5, 10, NAC["lo"])
    for y in (8, 9):
        for x in range(12, 15):
            c.set(x, y, NAC["dk"] if y == 8 else NAC["hi2"])
    return c


def nacelle_top():
    c = Canvas(16, 16, NAC["hi"])
    c.noise(0, 0, 15, 15, 2, 943)
    c.vline(4, 0, 15, NAC["hi2"])
    c.vline(11, 0, 15, NAC["lo"])
    raised(c, 6, 6, 9, 10, NAC["hi"], NAC["hi2"], NAC["lo"])
    c.set(9, 8, NAC["dk"])
    for z in (4, 12):
        c.hline(4, 11, z, NAC["base"])
    c.set(7, 14, C("#d8322a"))
    c.set(8, 14, C("#8f1d18"))
    return c


def nacelle_front():
    c = Canvas(16, 16, NAC["base"])
    c.noise(4, 4, 11, 11, 2, 945)
    c.hline(4, 11, 4, NAC["hi2"])
    c.vline(4, 4, 11, NAC["hi"])
    c.hline(4, 11, 11, NAC["dk"])
    c.vline(11, 4, 11, NAC["lo"])
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        c.set(x, y, NAC["lo"])
    return c


def nacelle_rear():
    c = Canvas(16, 16, NAC["base"])
    c.noise(4, 4, 11, 11, 2, 947)
    louvres(c, 6, 9, 6, 9, NAC["dk"], NAC["hi"])
    c.frame(5, 5, 10, 10, NAC["lo"])
    return c


def mast_tex():
    c = Canvas(16, 16, TOWER["base"])
    c.noise(0, 0, 15, 15, 1, 949)
    c.hline(0, 15, 12, TOWER["lo"])
    c.hline(0, 15, 13, TOWER["hi"])
    return c


def tower_tex(weld=False):
    c = Canvas(16, 16, TOWER["base"])
    c.noise(0, 0, 15, 15, 1, 1121)
    if weld:
        for y in range(3, 16):
            c.set(8, y, TOWER["lo"] if y % 3 else TOWER["dk"])
        c.set(8, 0, TOWER["lo"])
    return c


def tower_tube():
    c = Canvas(16, 16, TOWER["base"])
    for band, k in enumerate((1.10, 1.0, 0.95, 0.90)):
        col = tuple(min(255, int(round(TOWER["base"][i] * k))) for i in range(3)) + (255,)
        c.fill(4 * band, 0, 4 * band + 3, 15, col)
    c.noise(0, 0, 15, 15, 1, 1125)
    return c


def tower_end():
    c = Canvas(16, 16, TOWER["base"])
    c.noise(0, 0, 15, 15, 1, 1123)
    for i in range(12):
        a = i * math.pi / 6
        c.set(int(8 + 4.6 * math.cos(a)), int(8 + 4.6 * math.sin(a)), TOWER["dk"])
    hole = disc(8, 8, 1.6)
    for p in hole:
        c.set(*p, C("#3a3f44"))
    lit_, shade = ring_of(hole)
    c.points(lit_, C("#2a2e32"))
    return c


def rotor_tex():
    c = Canvas(16, 16, NAC["hi"])
    for y in range(16):
        tip = y == 0
        red, red_lo = C("#d0362c"), C("#9b241d")
        front = (NAC["hi2"], NAC["hi"], NAC["base"])
        if tip:
            front = (C("#e0473b"), red, red_lo)
        for i, col in enumerate(front):
            c.set(i, y, col)
            c.set(4 + i, y, mix(col, NAC["dk"], 0.25))
        c.set(8, y, red if tip else NAC["hi2"])
        c.set(9, y, red_lo if tip else NAC["lo"])
    swatches(c, 15, (NAC["hi2"], NAC["hi"], NAC["base"], NAC["lo"], NAC["dk"], C("#d0362c"), GR[2], GR[3]))
    return c


R_SW = {k: swatch(i, 15) for i, k in enumerate(("hi2", "hi", "base", "lo", "dk", "red", "gr", "gr2"))}


def white_faces(var="rotor", sw_=None):
    s = sw_ or R_SW
    return {"up": F(var, s["hi2"]), "down": F(var, s["lo"]), "north": F(var, s["hi"]), "south": F(var, s["base"]),
            "west": F(var, s["hi"]), "east": F(var, s["base"])}


def nacelle_elements():
    els = octa("z", 4, 12, 4, 12, 2, 15, 1, lambda: {
        "north": F("front"), "south": F("rear"), "west": F("side"), "east": F("side"), "up": F("top"),
        "down": F("front")}, "nacelle")
    els += octa("z", 5, 11, 5, 11, 15, 16, 1, lambda: {
        "south": F("rear", cull="south"), "west": F("side"), "east": F("side"), "up": F("top"),
        "down": F("front")}, "tail")
    els += octa("z", 6, 10, 6, 10, 0, 2, 1, lambda: {
        "north": F("rotor", R_SW["lo"]), "west": F("rotor", R_SW["base"]), "east": F("rotor", R_SW["lo"]),
        "up": F("rotor", R_SW["base"]), "down": F("rotor", R_SW["dk"])}, "main_bearing")
    els += octa("y", 6, 10, 6, 10, 0, 3, 1, lambda: {
        "north": F("mast"), "south": F("mast"), "west": F("mast"), "east": F("mast"), "down": F("mast", cull="down")},
        "mast")
    els += octa("y", 5, 11, 5, 11, 3, 4, 1.5, lambda: {
        "north": F("rotor", R_SW["lo"]), "south": F("rotor", R_SW["lo"]), "west": F("rotor", R_SW["base"]),
        "east": F("rotor", R_SW["lo"]), "down": F("rotor", R_SW["dk"])}, "yaw_ring")
    return els


def hub_elements():
    els = octa("z", 4, 12, 4, 12, -1, 0, 2, lambda: white_faces(), "hub")
    els += octa("z", 5, 11, 5, 11, -3, -1, 1.5, lambda: white_faces(), "spinner")
    els += octa("z", 6.5, 9.5, 6.5, 9.5, -4, -3, 0.75, lambda: white_faces(), "nose")
    return els


def blade_elements(direction="up", angle=0.0):
    els = []
    for i, (w, d1, d2) in enumerate(BLADE):
        h = w / 2.0
        if direction == "up":
            frm, to = [8 - h, 8 + d1, -2], [8 + h, 8 + d2, -1]
            along_l, across = (lambda p: p[1] - 8), (lambda p: 8 - p[0])
            out, inn, edges = "up", "down", ("west", "east")
        elif direction == "east":
            frm, to = [8 + d1, 8 - h, -2], [8 + d2, 8 + h, -1]
            along_l, across = (lambda p: p[0] - 8), (lambda p: p[1] - 8)
            out, inn, edges = "east", "west", ("down", "up")
        else:
            frm, to = [8 - d2, 8 - h, -2], [8 - d1, 8 + h, -1]
            along_l, across = (lambda p: 8 - p[0]), (lambda p: 8 - p[1])
            out, inn, edges = "west", "east", ("up", "down")
        v = lambda p, al=along_l: 16 - al(p) * 2.0 / 3.0
        faces = {
            "north": F("rotor", along=lambda p, ac=across, v=v: (1.5 + ac(p), v(p))),
            "south": F("rotor", along=lambda p, ac=across, v=v: (5.5 + ac(p), v(p))),
            edges[0]: F("rotor", along=lambda p, v=v: (8 + (p[2] + 2), v(p))),
            edges[1]: F("rotor", along=lambda p, v=v: (9 + (p[2] + 2), v(p))),
            out: F("rotor", R_SW["base"] if i < len(BLADE) - 1 else R_SW["red"]),
        }
        rot = {"origin": [8, 8, -1.5], "axis": "z", "angle": angle} if angle else None
        els.append(Element(frm, to, faces, name="blade", rotation=rot))
    return els


def build_wind_turbine(A):
    base = {"particle": tx(A, "wind_turbine_side", nacelle_side()), "side": NS + "block/wind_turbine_side",
            "top": tx(A, "wind_turbine_top", nacelle_top()), "front": tx(A, "wind_turbine_front", nacelle_front()),
            "rear": tx(A, "wind_turbine_rear", nacelle_rear()), "mast": tx(A, "wind_turbine_mast", mast_tex()),
            "rotor": tx(A, "wind_turbine_rotor", rotor_tex())}
    gui = gui_at(0.62, 1.2)
    m = bmodel(A, "wind_turbine", nacelle_elements(), base, gui=gui)
    rtex = {"particle": NS + "block/wind_turbine_rotor", "rotor": NS + "block/wind_turbine_rotor"}
    hub = bmodel(A, "wind_turbine_hub", hub_elements(), rtex)
    blade = bmodel(A, "wind_turbine_blade", blade_elements(), rtex)
    A.blockstate(TARGET, "wind_turbine", facing_variants([({}, m)]))
    els = nacelle_elements() + hub_elements() + blade_elements()
    els += blade_elements("east", -22.5) + blade_elements("west", 22.5)
    disp = mc.display(gui=gui_at(0.3, -0.5, (15, 205, 0)),
                      ground={"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.12, 0.12, 0.12]},
                      fixed={"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.3, 0.3, 0.3]},
                      thirdperson_righthand={"rotation": [75, 45, 0], "translation": [0, 2.5, 0],
                                             "scale": [0.18, 0.18, 0.18]},
                      firstperson_righthand={"rotation": [0, 45, 0], "translation": [0, 0, 0],
                                             "scale": [0.2, 0.2, 0.2]},
                      firstperson_lefthand={"rotation": [0, 225, 0], "translation": [0, 0, 0],
                                            "scale": [0.2, 0.2, 0.2]})
    A.model(TARGET, Model("item/wind_turbine", els, dict(base), parent="block/block", disp=disp))
    A.preview("new_wind_turbine", [{"model": NS + "item/wind_turbine"}])
    A.preview("new_wind_turbine_nacelle", [{"model": m}])
    full = nacelle_elements() + hub_elements()
    for k in range(3):
        for e in blade_elements():
            e.rotation = {"origin": [8, 8, -1.5], "axis": "z", "angle": 120.0 * k + 20}
            full.append(e)
    A.scratch_model(Model("preview/wind_turbine_full", full, dict(base)))
    A.preview("new_wind_turbine_full", [{"model": NS + "preview/wind_turbine_full"}],
              disp={"rotation": [20, 205, 0], "translation": [0, 0, 0], "scale": [0.3, 0.3, 0.3]})
    build_wind_tower(A, base)

def tower_elements():
    els = octa("y", 2, 14, 2, 14, 0, 16, 3, lambda: {
        "north": F("tower"), "south": F("tower"), "west": F("tower"), "east": F("tower"),
        "up": F("tower_end", cull="up"), "down": F("tower_end", cull="down")}, "tower")
    els[0].faces["west"] = F("tower_weld", [5, 0, 11, 16])
    return els

TUBE_HALF = 22.0 * math.tan(math.radians(11.25))
TUBE_SPLIT = (8 - 22.0 * math.sin(math.radians(22.5))) / math.cos(math.radians(22.5))
TUBE_PIECES = {
    "edge": ([(0.0, -TUBE_HALF, TUBE_HALF), (22.5, -TUBE_HALF, TUBE_SPLIT), (-22.5, -TUBE_SPLIT, TUBE_HALF)],
             (0, -16)),
    "corner": ([(-22.5, -TUBE_HALF, -TUBE_SPLIT), (-45.0, -TUBE_HALF, TUBE_HALF), (-67.5, TUBE_SPLIT, TUBE_HALF)],
               (-16, -16)),
}


def tube_facet(phi, s1, s2, off):
    a = math.radians(phi)
    ox, oz = 8 - off[0] + 22 * math.sin(a), 8 - off[1] - 22 * math.cos(a)
    base = int(round(phi / 90.0)) * 90
    r = phi - base
    w = 3.0
    side = base % 360
    if side == 0:
        frm, to, out, inn = [ox + s1, 0, oz], [ox + s2, 16, oz + w], "north", "south"
    elif side == 90:
        frm, to, out, inn = [ox - w, 0, oz + s1], [ox, 16, oz + s2], "east", "west"
    elif side == 180:
        frm, to, out, inn = [ox - s2, 0, oz - w], [ox - s1, 16, oz], "south", "north"
    else:
        frm, to, out, inn = [ox, 0, oz - s2], [ox + w, 16, oz - s1], "west", "east"
    if r == 0:
        band = 1
    elif abs(r) == 45:
        band = 3
    else:
        band = 2 if side in (0, 180) else 0
    uv = [4 * band, 0, 4 * band + 4, 16]
    ring = swatch(0, 0)
    faces = {out: F("tube", uv), inn: F("tube", uv), "up": F("tower_end", ring, cull="up"),
             "down": F("tower_end", ring, cull="down")}
    rot = {"origin": [ox, 8, oz], "axis": "y", "angle": -r} if r else None
    return Element(frm, to, faces, name="tube", rotation=rot)


def turn_off(off, R):
    x, z = off
    for _ in range((R // 90) % 4):
        x, z = -z, x
    return x, z


def tube_piece(kind, R=0):
    facets, off = TUBE_PIECES[kind]
    off = turn_off(off, R)
    return [tube_facet(phi + R, s1, s2, off) for phi, s1, s2 in facets], off


def tube_layer():
    els = tower_elements()
    for kind in ("edge", "corner"):
        for R in (0, 90, 180, 270):
            piece, off = tube_piece(kind, R)
            els += moved(piece, off[0], 0, off[1])
    return els


def scaled(els, k=1.0, pivot=(8, 0, 8), ka=None):
    s = ka or (k, k, k)
    sc = lambda p: [pivot[i] + (p[i] - pivot[i]) * s[i] for i in range(3)]
    out = []
    for e in els:
        rot = None
        if e.rotation:
            rot = dict(e.rotation)
            rot["origin"] = sc(rot["origin"])
        n = Element(sc(e.frm), sc(e.to), {}, name=e.name, rotation=rot, shade=e.shade)
        n.faces = dict(e.faces)
        out.append(n)
    return out


def giant_turbine(sections, phase=0.0, layer=None, k=None):
    H = sections + 1
    k = k or max(1.5, 0.08 * H)
    L = 0.55 * H * 16
    els = []
    for i in range(sections):
        els += moved((layer or tower_elements)(), 0, 16 * i, 0)
    top = 16 * sections
    els += moved(scaled(nacelle_elements(), k), 0, top, 0)
    els += moved(scaled(hub_elements(), k), 0, top, 0)
    hub_y, hub_z = 8 * k + top, 8 + (-1.5 - 8) * k
    for j in range(3):
        bl = scaled(blade_elements(), pivot=(8, 8, -1.5), ka=(0.075 * L / 3.0, L / 24.0, k))
        bl = moved(bl, 0, hub_y - 8, hub_z + 1.5)
        for e in bl:
            e.rotation = {"origin": [8, hub_y, hub_z], "axis": "z", "angle": 120.0 * j + phase}
        els += bl
    centre = (8, (hub_y + L) / 2.0, (8 - 12 * k + 8 + 8 * k) / 2.0)
    return moved(els, 0, 8 - centre[1], 8 - centre[2]), (hub_y + L) / 16.0


def build_wind_tower(A, base):
    tex = {"particle": tx(A, "wind_turbine_tower", tower_tex()), "tower": NS + "block/wind_turbine_tower",
           "tower_weld": tx(A, "wind_turbine_tower_weld", tower_tex(True)),
           "tower_end": tx(A, "wind_turbine_tower_end", tower_end())}
    m = bmodel(A, "wind_turbine_tower", tower_elements(), tex)
    tube_tex = {"particle": tex["tower"], "tube": tx(A, "wind_turbine_tower_tube", tower_tube()),
                "tower_end": tex["tower_end"]}
    edge = bmodel(A, "wind_turbine_tower_edge", tube_piece("edge")[0], tube_tex)
    corner = bmodel(A, "wind_turbine_tower_corner", tube_piece("corner")[0], tube_tex)
    v = []
    sides = ("north", "east", "south", "west")
    pair_y = {frozenset(("north", "west")): 0, frozenset(("north", "east")): 90,
              frozenset(("east", "south")): 180, frozenset(("south", "west")): 270}
    for bits in range(16):
        has = {d: bool(bits >> i & 1) for i, d in enumerate(sides)}
        missing = frozenset(d for d in sides if not has[d])
        if len(missing) == 1:
            model, y = edge, {"north": 0, "east": 90, "south": 180, "west": 270}[next(iter(missing))]
        elif missing in pair_y:
            model, y = corner, pair_y[missing]
        else:
            model, y = m, 0
        v.append(({d: str(has[d]).lower() for d in sides}, model, 0, y))
    A.blockstate(TARGET, "wind_turbine_tower", mc.variants_blockstate(v))
    item(A, "wind_turbine_tower", m)
    A.preview("new_wind_turbine_tower", [{"model": m}])
    alltex = dict(base, tower=tex["tower"], tower_weld=tex["tower_weld"], tower_end=tex["tower_end"],
                  tube=tube_tex["tube"])
    els, height = giant_turbine(24)
    A.scratch_model(Model("preview/wind_turbine_giant", els, alltex))
    sc = 0.93 / height
    A.preview("new_wind_turbine_giant", [{"model": NS + "preview/wind_turbine_giant"}], width=1000, height=1300,
              disp={"rotation": [-8, 238, 0], "translation": [0, 0, 0], "scale": [sc, sc, sc]})
    els, height = giant_turbine(40, layer=tube_layer, k=6.5)
    A.scratch_model(Model("preview/wind_turbine_giant_3x3", els, alltex))
    sc = 0.93 / height
    A.preview("new_wind_turbine_giant_3x3", [{"model": NS + "preview/wind_turbine_giant_3x3"}], width=1000,
              height=1300, disp={"rotation": [-8, 238, 0], "translation": [0, 0, 0], "scale": [sc, sc, sc]})
    stretch = []
    for i in range(3):
        stretch += moved(tube_layer(), 0, 16 * i - 16, 0)
    A.scratch_model(Model("preview/wind_turbine_tower_3x3", stretch, alltex))
    for name, rot in (("new_wind_turbine_tower_3x3", [22, 225, 0]), ("new_wind_turbine_tower_3x3_side", [4, 270, 0])):
        A.preview(name, [{"model": NS + "preview/wind_turbine_tower_3x3"}], size=640,
                  disp={"rotation": rot, "translation": [0, 0, 0], "scale": [0.2, 0.2, 0.2]})
    k = 4.0
    els = moved(tower_elements(), 0, -16, 0) + moved(tower_elements(), 0, -32, 0)
    els += scaled(nacelle_elements(), k) + scaled(hub_elements(), k)
    for j in range(3):
        bl = scaled(blade_elements(), pivot=(8, 8, -1.5), ka=(0.075 * 27 * 16 / 3.0, 27 * 16 / 24.0, k))
        bl = moved(bl, 0, 8 * k - 8, 8 + (-1.5 - 8) * k + 1.5)
        for e in bl:
            e.rotation = {"origin": [8, 8 * k, 8 + (-1.5 - 8) * k], "axis": "z", "angle": 120.0 * j}
        els += bl
    A.scratch_model(Model("preview/wind_turbine_nacelle_x4", moved(els, 0, -24, -8), alltex))
    A.preview("new_wind_turbine_nacelle_x4", [{"model": NS + "preview/wind_turbine_nacelle_x4"}], size=800,
              disp={"rotation": [8, 240, 0], "translation": [0, 0, 0], "scale": [0.11, 0.11, 0.11]})

def hy_front():
    c = plate(HYD[2], HYD[4], HYD[1], 951, edge=False)
    ring = [p for p in disc(8, 8, 7.4) if p not in set(disc(8, 8, 5.6))]
    shade_ring(c, ring, 8, 8, HYD[5], HYD[3], HYD[1])
    for i in range(8):
        a = i * math.pi / 4 + math.pi / 8
        rivet(c, int(8 + 6.5 * math.cos(a)), int(8 + 6.5 * math.sin(a)), SS["hi"], HYD[0])
    outline(c, HYD[3], HYD[0])
    return c


def hy_side():
    c = Canvas(16, 16, HYD[2])
    c.noise(1, 1, 14, 14, 1, 953)
    c.hline(1, 14, 1, HYD[3])
    c.vline(1, 1, 14, HYD[3])
    case = disc(8, 8, 6.6)
    for x, y in case:
        dx, dy = x + 0.5 - 8, y + 0.5 - 8
        r, a = math.hypot(dx, dy), math.atan2(dy, dx)
        light = math.cos(a + 3 * math.pi / 4)
        col = HYD[4] if light > 0.45 else HYD[3] if light > -0.45 else HYD[2]
        if r < 4.4:
            col = HYD[3] if light > 0.2 else HYD[2]
        c.set(x, y, col)
    lit_, shade = ring_of(case)
    c.points(lit_, HYD[5])
    c.points(shade, HYD[0])
    for i in range(40):
        a = i / 40.0 * 2 * math.pi
        r = 2.6 + 3.4 * i / 40.0
        x, y = int(8 + r * math.cos(a - 2.2)), int(8 + r * math.sin(a - 2.2))
        if c.inside(x, y) and math.hypot(x + 0.5 - 8, y + 0.5 - 8) < 6.0:
            c.set(x, y, HYD[1])
    hub = disc(8, 8, 2.2)
    for p in hub:
        c.set(*p, SS["base"])
    hl, hs = ring_of(hub)
    c.points(hl, SS["hi2"])
    c.points(hs, SS["lo"])
    c.set(7, 7, SS["dk"])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(c, x, y, HYD[5], HYD[0])
    outline(c, HYD[3], HYD[0])
    return c


def hy_top():
    c = plate(HYD[2], HYD[4], HYD[1], 955, edge=False)
    gen = disc(8, 8, 6.2)
    for x, y in gen:
        c.set(x, y, SS["lo"])
    lit_, shade = ring_of(gen)
    c.points(lit_, SS["hi"])
    c.points(shade, SS["dk"])
    for x, y in disc(8, 8, 5.0):
        a = math.atan2(y + 0.5 - 8, x + 0.5 - 8)
        if int((a + math.pi) / (2 * math.pi) * 12) % 2 == 0 and math.hypot(x + 0.5 - 8, y + 0.5 - 8) > 2.2:
            c.set(x, y, CU[3] if x + y < 16 else CU[2])
        elif math.hypot(x + 0.5 - 8, y + 0.5 - 8) > 2.2:
            c.set(x, y, SS["dk"])
    raised(c, 6, 6, 9, 9, SS["base"], SS["hi2"], SS["lo"])
    outline(c, HYD[3], HYD[0])
    return c


def hy_back():
    c = plate(HYD[2], HYD[4], HYD[1], 957, edge=False)
    mouth = disc(8, 8, 4.6)
    for x, y in mouth:
        c.set(x, y, C("#091521") if y < 9 else WATER[2] if y < 11 else WATER[1])
    lit_, shade = ring_of(mouth)
    c.points(lit_, HYD[0])
    c.points(shade, HYD[4])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(c, x, y, HYD[5], HYD[0])
    outline(c, HYD[3], HYD[0])
    return c


def hy_water(spin, k=0, n=8):
    c = Canvas(16, 16, WATER[1])
    phase = 2 * math.pi * k / n
    for y in range(3, 13):
        for x in range(3, 13):
            dx, dy = x + 0.5 - 8, y + 0.5 - 8
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            if spin:
                s = math.sin(3 * (a + phase) + r * 1.15)
                v = 0.45 + 0.3 * s + 0.04 * r
                if s > 0.8 and r > 1.5:
                    v = 0.97
                if r < 1.3:
                    v = 0.08
            else:
                s = math.sin(r * 1.6)
                v = 0.22 + 0.08 * s - 0.02 * (y - 3)
            c.set(x, y, ramp_at(WATER, v))
    return c


def hy_elements(spin):
    hole = (3, 13, 3, 13)
    tex = {"north": "front", "south": "back", "west": "side", "east": "side", "up": "top", "down": "bottom"}
    els = recess([0, 0, 0], [16, 16, 16], "north", hole, 3, tex, ("parts", sw("st_dk")), floor=("water", None),
                 corners=round_hole(hole, 3), name="casing")
    bar = steel_faces()
    for x in (5.75, 9.75):
        els.append(Element([x, 3, 0.5], [x + 0.5, 13, 1.5], {d: bar[d] for d in ("north", "west", "east")},
                           name="grille"))
    els.append(Element([3, 7.75, 0.5], [13, 8.25, 1.5], {d: bar[d] for d in ("north", "up", "down")},
                       name="grille"))
    return els


def build_hydro(A):
    base = {"particle": tx(A, "hydro_turbine_front", hy_front()), "front": NS + "block/hydro_turbine_front",
            "side": tx(A, "hydro_turbine_side", hy_side()), "top": tx(A, "hydro_turbine_top", hy_top()),
            "bottom": NS + "block/boiler_bottom", "back": tx(A, "hydro_turbine_back", hy_back()),
            "parts": NS + "block/boiler_parts"}
    off = bmodel(A, "hydro_turbine", hy_elements(False), dict(base, water=tx(A, "hydro_turbine_water",
                                                                               hy_water(False))))
    on = bmodel(A, "hydro_turbine_spinning", hy_elements(True),
                dict(base, water=tx(A, "hydro_turbine_water_spin", [hy_water(True, k) for k in range(8)],
                                    frametime=2)))
    A.blockstate(TARGET, "hydro_turbine", facing_variants([({"spinning": "false"}, off), ({"spinning": "true"}, on)]))
    item(A, "hydro_turbine", off)
    A.preview("new_hydro_turbine", [{"model": off}])
    A.preview("new_hydro_turbine_spinning", [{"model": on}], frame=1)

def trefoil(c, cx, cy, R=4.3, dot=0.9, gap=1.6, box=(3, 3, 12, 12), bezel=True):
    x1, y1, x2, y2 = box
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            r = math.hypot(dx, dy)
            if bezel and R < r <= R + 0.8:
                c.set(x, y, SS["hi"] if dx + dy < 0 else SS["lo"])
            if r > R:
                continue
            a = math.degrees(math.atan2(dy, dx))
            blade = any(abs(((a - b + 180) % 360) - 180) < 31 for b in (-150, -30, 90))
            c.set(x, y, HAZ_K if r < dot or (blade and r > gap) else HAZ_Y)


def fr_face(front):
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 961 if front else 963)
    c.hline(0, 15, 0, ST["hi2"])
    c.hline(0, 15, 1, ST["mid"])
    c.hline(0, 15, 2, ST["lo"])
    for x in (1, 5, 10, 14):
        c.set(x, 1, ST["hi2"])
        c.set(x, 2, ST["dk"])
    for y in range(3, 13):
        c.hline(1, 14, y, ST["base"] if y not in (3, 4, 11, 12) else LEADC[3] if y in (3, 11) else LEADC[2])
    c.noise(1, 5, 14, 10, 2, 965)
    for x in range(2, 14, 3):
        c.set(x, 4, LEADC[5])
        c.set(x, 12, LEADC[4])
    c.vline(1, 3, 12, ST["hi"])
    c.vline(14, 3, 12, ST["lo"])
    if front:
        hole = (4, 12, 4, 12)
        open_ = {(u, v) for v in range(4, 12) for u in range(4, 12)} - set(round_hole(hole, 4))
        ring = [p for p in disc(8, 8, 5.5) if p not in open_]
        shade_ring(c, ring, 8, 8, SS["hi2"], SS["base"], SS["lo"], k=0.2)
        for i in range(6):
            a = i * math.pi / 3 + math.pi / 6
            c.set(int(8 + 5.0 * math.cos(a)), int(8 + 5.0 * math.sin(a)), SS["dk"])
    else:
        trefoil(c, 8, 8)
    c.hline(0, 15, 13, ST["hi"])
    hazard(c, 0, 14, 15, 15, w=2)
    c.vline(0, 0, 13, ST["hi"])
    return c


def fr_top():
    c = plate(ST["base"], ST["hi"], ST["lo"], 967)
    c.frame(2, 2, 13, 13, ST["dk"])
    for cy in (3, 7, 11):
        for cx in (3, 7, 11):
            cap = disc(cx + 1, cy + 1, 1.45, cx - 1, cy - 1, cx + 2, cy + 2)
            for p in cap:
                c.set(*p, LEADC[3])
            lit_, shade = ring_of(cap)
            c.points(lit_, LEADC[5])
            c.points(shade, LEADC[1])
            c.set(cx + 1, cy + 1, HAZ_Y if (cx, cy) == (7, 7) else LEADC[2])
    return c


def fr_ledge():
    c = Canvas(16, 16, ST["dk"])
    c.frame(0, 0, 15, 15, ST["hi"])
    c.hline(1, 15, 15, ST["mid"])
    c.vline(15, 1, 15, ST["mid"])
    return c


def fr_core(level, k=0):
    c = Canvas(16, 16, CHER[0])
    rods = (5, 7, 9, 11)
    for y in range(4, 12):
        for x in range(4, 12):
            if level == 0:
                col = C("#04070d") if y < 6 else C("#060c16")
            else:
                d = min(abs(x - r) for r in rods)
                wave = 0.5 + 0.5 * math.sin((y + k) * 1.7 + x * 0.9)
                v = 0.18 + 0.2 * level - 0.12 * d + 0.08 * wave
                col = ramp_at(CHER, v)
            c.set(x, y, col)
    for r in rods:
        for y in range(6, 12):
            if level == 0:
                c.set(r, y, C("#1d2a2a") if y > 6 else C("#2b3838"))
            else:
                c.set(r, y, ramp_at(CHER, 0.55 + 0.15 * level) if (y + k) % 3 else CHER[6])
    c.hline(4, 11, 5, C("#1b2228") if level == 0 else ramp_at(CHER, 0.35 + 0.15 * level))
    return c


def fr_elements(level):
    hole = (4, 12, 4, 12)
    els = [Element([0, 0, 0], [16, 3, 16], {
        "north": F("front", cull="north"), "south": F("side", cull="south"), "west": F("side", cull="west"),
        "east": F("side", cull="east"), "down": F("bottom", cull="down"), "up": F("ledge")}, name="plinth"),
        Element([0, 13, 0], [16, 16, 16], {
            "north": F("front", cull="north"), "south": F("side", cull="south"), "west": F("side", cull="west"),
            "east": F("side", cull="east"), "up": F("top", cull="up"), "down": F("ledge")}, name="head")]
    els += recess([1, 3, 1], [15, 13, 15], "north", hole, 2,
                  {"north": "front", "south": "side", "west": "side", "east": "side"}, ("parts", sw("st_dk")),
                  floor=("core", None), glow=level > 0, corners=round_hole(hole, 4), name="vessel")
    els.append(Element([4, 4, 1.5], [12, 12, 1.5], {"north": F("glass")}, name="glass"))
    return els


def build_fission(A):
    base = {"particle": tx(A, "fission_reactor_side", fr_face(False)), "side": NS + "block/fission_reactor_side",
            "front": tx(A, "fission_reactor_front", fr_face(True)), "top": tx(A, "fission_reactor_top", fr_top()),
            "ledge": tx(A, "fission_reactor_ledge", fr_ledge()), "bottom": NS + "block/boiler_bottom",
            "parts": NS + "block/boiler_parts",
            "glass": tx(A, "fission_reactor_glass", glass_tex(((5, 6), (6, 5), (5, 7))))}
    v = []
    for level in range(4):
        if level == 0:
            core = tx(A, "fission_reactor_core", fr_core(0))
        else:
            core = tx(A, "fission_reactor_glow_%d" % level, [fr_core(level, k) for k in range(4)], frametime=4)
        path = "fission_reactor" if level == 0 else "fission_reactor_glow_%d" % level
        m = bmodel(A, path, fr_elements(level), dict(base, core=core), emissive="core" if level else None,
                   cutout=True)
        v.append(({"glow": str(level)}, m))
        A.preview("new_" + path, [{"model": m}], frame=1)
    A.blockstate(TARGET, "fission_reactor", facing_variants(v))
    item(A, "fission_reactor", v[0][1])

def rtg_body():
    c = Canvas(16, 16, ST["base"])
    for x in range(16):
        c.vline(x, 0, 15, (ST["hi"], ST["mid"], ST["base"], ST["base"], ST["lo"])[x % 5])
    c.noise(0, 0, 15, 15, 2, 971)
    for y in (3, 14):
        c.hline(0, 15, y, SS["base"])
        c.hline(0, 15, y + 1 if y == 3 else y - 1, SS["lo"])
    return c


def rtg_top():
    c = Canvas(16, 16, ST["mid"])
    trefoil(c, 8, 8)
    return c


def rtg_fin():
    c = Canvas(16, 16, SS["lo"])
    for x in range(16):
        t = abs(x + 0.5 - 8) / 8.0
        c.vline(x, 1, 15, mix(ST["mid"], SS["base"], t))
    c.hline(0, 15, 3, SS["hi"])
    for x in range(16):
        c.set(x, 4, mix(c.get(x, 4), SS["hi"], 0.3))
    c.noise(0, 5, 15, 15, 2, 975)
    swatches(c, 0, (SS["hi"], SS["base"], SS["lo"], SS["dk"], ST["mid"], HAZ_Y, HAZ_K))
    return c


def rtg_slit(on, k=0):
    c = Canvas(16, 16, C("#2a0d06"))
    if on:
        for y in range(16):
            c.hline(0, 15, y, FIRE[4] if (y + k) % 4 else FIRE[5])
        c.set(0, 0, FIRE[5])
    else:
        for y in range(16):
            c.hline(0, 15, y, C("#2a0d06") if y % 3 else C("#3a140a"))
    return c


def rtg_elements(on):
    F_SW = {k: swatch(i, 0) for i, k in enumerate(("hi2", "hi", "base", "lo", "dk", "y", "k"))}
    els = octa("y", 2, 14, 2, 14, 0, 1, 2, lambda: {
        "north": F("fin", F_SW["base"]), "south": F("fin", F_SW["lo"]), "west": F("fin", F_SW["hi"]),
        "east": F("fin", F_SW["lo"]), "up": F("fin", F_SW["lo"]), "down": F("fin", F_SW["dk"], cull="down")},
        "base")
    els += octa("y", 4, 12, 4, 12, 1, 14, 2, lambda: {
        "north": F("body"), "south": F("body"), "west": F("body"), "east": F("body")}, "body")
    els += octa("y", 3, 13, 3, 13, 14, 15, 3, lambda: {
        "north": F("fin", F_SW["hi"]), "south": F("fin", F_SW["base"]), "west": F("fin", F_SW["hi"]),
        "east": F("fin", F_SW["lo"]), "down": F("fin", F_SW["dk"]), "up": F("top")}, "end_cap")
    for frm, to, broad in (([7.5, 1, 2], [8.5, 13, 14], ("west", "east")),
                           ([2, 1, 7.5], [14, 13, 8.5], ("north", "south"))):
        for ang in (22.5, -22.5):
            faces = {broad[0]: F("fin"), broad[1]: F("fin"), "up": F("fin", F_SW["hi2"])}
            for d in DIRS:
                if d not in faces and d != "down":
                    faces[d] = F("fin", F_SW["hi"])
            els.append(Element(frm, to, faces, name="fin",
                               rotation={"origin": [8, 8, 8], "axis": "y", "angle": ang}))
    els.append(Element([7, 6, 3.6], [9, 10, 4], {
        "north": F("tag"), "west": F("fin", F_SW["y"]), "east": F("fin", F_SW["y"]),
        "up": F("fin", F_SW["y"]), "down": F("fin", F_SW["k"])}, name="tag"))
    for side in ("south", "west", "east"):
        for u in (7, 8.5):
            if side == "south":
                frm, to = [u, 3, 12], [u + 0.5, 11, 12.05]
            elif side == "west":
                frm, to = [3.95, 3, u], [4, 11, u + 0.5]
            else:
                frm, to = [12, 3, u], [12.05, 11, u + 0.5]
            els.append(Element(frm, to, {side: F("slit", [0, 0, 1, 8], glow=on)}, name="slit"))
    return els


def rtg_tag():
    c = Canvas(16, 16, HAZ_Y)
    hazard(c, 0, 0, 15, 15, w=2)
    return c


def build_rtg(A):
    base = {"particle": tx(A, "rtg_body", rtg_body()), "body": NS + "block/rtg_body",
            "top": tx(A, "rtg_top", rtg_top()), "fin": tx(A, "rtg_fin", rtg_fin()), "tag": tx(A, "rtg_tag", rtg_tag())}
    off = bmodel(A, "rtg", rtg_elements(False), dict(base, slit=tx(A, "rtg_slit", rtg_slit(False))))
    on = bmodel(A, "rtg_active", rtg_elements(True),
                dict(base, slit=tx(A, "rtg_slit_active", [rtg_slit(True, k) for k in range(4)], frametime=5)),
                emissive="slit")
    A.blockstate(TARGET, "rtg", on_off_variants("active", off, on))
    item(A, "rtg", off)
    A.preview("new_rtg", [{"model": off}])
    A.preview("new_rtg_active", [{"model": on}], frame=1)

BAR_LIT = (0, 2, 3, 4, 5)


def bb_front():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 981)
    for x0 in (0, 14):
        c.vline(x0, 0, 15, ST["hi"] if x0 == 0 else ST["mid"])
        c.vline(x0 + 1, 0, 15, ST["mid"] if x0 == 0 else ST["lo"])
    c.hline(0, 15, 0, ST["hi2"])
    c.hline(0, 15, 15, ST["dk"])
    c.frame(4, 3, 11, 14, SS["base"])
    c.hline(4, 11, 3, SS["hi2"])
    c.vline(4, 3, 14, SS["hi"])
    c.hline(5, 11, 14, SS["lo"])
    c.vline(11, 4, 14, SS["lo"])
    c.fill(6, 2, 9, 2, SS["hi"])
    c.set(9, 2, SS["lo"])
    bolts(c, ((2, 2), (12, 2), (2, 12), (12, 12)))
    return c


def bb_side():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 983)
    c.hline(0, 15, 0, ST["hi2"])
    c.vline(0, 0, 15, ST["hi"])
    c.hline(0, 15, 15, ST["dk"])
    c.vline(15, 0, 15, ST["lo"])
    sunken(c, 1, 2, 14, 13, ST["mid"], ST["dk"], ST["hi"])
    for x in range(3, 13, 2):
        c.set(x, 1, ST["dk"])
        c.set(x, 14, ST["dk"])
    return c


def bb_cells():
    c = Canvas(16, 16, C("#0c0e10"))
    for row, y0 in enumerate((3, 8)):
        c.hline(2, 13, y0, SS["base"])
        for i in range(4):
            x0 = 2 + i * 3
            for y in range(y0 + 1, y0 + 5):
                c.set(x0, y, LI[4])
                c.set(x0 + 1, y, LI[3] if y < y0 + 4 else LI[2])
            c.set(x0, y0, SS["hi2"])
            c.set(x0 + 1, y0, SS["base"])
            c.set(x0 + 2, y0, SS["lo"])
            c.set(x0, y0 + 2, LI[5])
            c.set(x0 + 1, y0 + 4, LI[1])
    return c


def bb_top():
    c = plate(ST["base"], ST["hi"], ST["lo"], 985)
    louvres(c, 3, 12, 7, 10, ST["dk"], ST["mid"])
    for x0, col, lo in ((3, C("#c8322a"), C("#7c1f1c")), (11, C("#2a2a2c"), C("#111113"))):
        c.fill(x0, 3, x0 + 1, 4, col)
        c.set(x0, 3, mix(col, WHITE, 0.4))
        c.set(x0 + 1, 4, lo)
    c.set(6, 4, C("#c8322a"))
    c.hline(5, 7, 4, C("#c8322a"))
    c.set(6, 3, C("#c8322a"))
    c.set(6, 5, C("#c8322a"))
    c.hline(8, 10, 4, C("#d8d8d8"))
    return c


def bb_back():
    c = plate(ST["base"], ST["hi"], ST["lo"], 987)
    for x, y in disc(8, 8, 4.6):
        r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
        c.set(x, y, ST["dk"] if int(r * 1.4) % 2 == 0 else ST["mid"])
    c.fill(7, 7, 8, 8, ST["hi"])
    c.fill(4, 13, 11, 14, SS["base"])
    c.hline(5, 9, 13, SS["lo"])
    return c


def bb_gauge():
    c = Canvas(16, 16, C("#0a0d0b"))
    for i in range(5):
        y = 13 - 2 * i
        c.hline(5, 10, y, C("#0f1611"))
    return c


def bb_bar(lit_):
    c = Canvas(16, 16, GRN[3] if lit_ else GRN[0])
    if lit_:
        c.hline(0, 4, 0, GRN[5])
        c.hline(0, 4, 1, GRN[4])
        c.set(0, 0, GRN[6])
        swatches(c, 3, (GRN[5], GRN[4], GRN[3]))
    else:
        c.hline(0, 4, 0, GRN[1])
        c.hline(0, 4, 1, C("#0c1c10"))
        swatches(c, 3, (GRN[1], GRN[0], C("#081209")))
    return c


def bb_elements(charge):
    spec = {
        "north": {"tex": "front", "hole": (5, 11, 4, 14), "wall": ("parts", sw("st_dk")), "floor": ("gauge", None)},
        "south": {"tex": "back"}, "up": {"tex": "top"}, "down": {"tex": "bottom"},
    }
    for d in ("west", "east"):
        spec[d] = {"tex": "side", "hole": (2, 14, 3, 13), "wall": ("parts", sw("st_dk")), "floor": ("cells", None)}
    els = shell(spec)
    for i in range(5):
        y0 = 2.2 + 2 * i
        t = "lit" if i < BAR_LIT[charge] else "bar"
        g = i < BAR_LIT[charge]
        els.append(Element([5.5, y0, 0.5], [10.5, y0 + 1.6, 1], {
            "north": F(t, [0, 0, 5, 1.6], cull="north", glow=g), "up": F(t, swatch(0, 3), cull="north", glow=g),
            "down": F(t, swatch(2, 3), cull="north", glow=g), "west": F(t, swatch(1, 3), cull="north", glow=g),
            "east": F(t, swatch(1, 3), cull="north", glow=g)}, name="bar_%d" % i))
    return els


def build_battery(A):
    base = {"particle": tx(A, "battery_bank_side", bb_side()), "side": NS + "block/battery_bank_side",
            "front": tx(A, "battery_bank_front", bb_front()), "back": tx(A, "battery_bank_back", bb_back()),
            "top": tx(A, "battery_bank_top", bb_top()), "bottom": NS + "block/boiler_bottom",
            "cells": tx(A, "battery_bank_cells", bb_cells()), "gauge": tx(A, "battery_bank_gauge", bb_gauge()),
            "parts": NS + "block/boiler_parts", "bar": tx(A, "battery_bank_bar", bb_bar(False)),
            "lit": tx(A, "battery_bank_bar_lit", bb_bar(True))}
    models = []
    for charge in range(5):
        path = "battery_bank" if charge == 0 else "battery_bank_charge_%d" % charge
        m = bmodel(A, path, bb_elements(charge), base, emissive="lit" if charge else None)
        models.append(({"charge": str(charge)}, m))
    A.blockstate(TARGET, "battery_bank", facing_variants(models))
    item(A, "battery_bank", models[0][1])
    A.preview("new_battery_bank", [{"model": models[0][1]}])
    A.preview("new_battery_bank_charge_2", [{"model": models[2][1]}])
    A.preview("new_battery_bank_charge_4", [{"model": models[4][1]}])

def ef_front():
    c = Canvas(16, 16, SS["base"])
    c.noise(1, 1, 14, 14, 2, 991)
    c.fill(0, 0, 15, 3, GR[2])
    c.hline(0, 15, 0, GR[3])
    c.fill(3, 0, 12, 3, GR[1])
    for x0 in (1, 13):
        c.set(x0, 1, SS["hi2"])
        c.set(x0 + 1, 1, SS["base"])
        c.set(x0, 2, SS["lo"])
        c.set(x0 + 1, 2, SS["dk"])
    c.hline(0, 15, 4, GR[1])
    c.hline(1, 14, 5, SS["hi2"])
    c.vline(1, 5, 14, SS["hi"])
    c.vline(14, 6, 14, SS["lo"])
    c.hline(3, 12, 5, C("#f4f6f8"))
    c.hline(3, 12, 6, SS["dk"])
    c.set(2, 5, SS["lo"])
    c.set(13, 5, SS["lo"])
    c.frame(2, 6, 13, 13, GR[2])
    c.hline(2, 13, 13, SS["hi"])
    c.hline(1, 14, 14, SS["lo"])
    c.hline(0, 15, 15, GR[1])
    for x in range(4, 12, 2):
        c.set(x, 15, GR[0])
    c.vline(0, 4, 15, SS["hi"])
    c.vline(15, 4, 15, SS["dk"])
    return c


def ef_side():
    c = plate(SS["base"], SS["hi2"], SS["lo"], 993, edge=False)
    c.hline(0, 15, 0, GR[3])
    c.hline(0, 15, 1, GR[2])
    c.hline(0, 15, 2, GR[2])
    c.hline(0, 15, 3, GR[3])
    for x in range(3, 13, 2):
        c.set(x, 6, SS["dk"])
        c.set(x, 7, SS["hi2"])
    c.hline(0, 15, 15, GR[1])
    c.vline(0, 0, 15, SS["hi"])
    c.vline(15, 0, 15, SS["dk"])
    return c


def ef_top():
    c = plate(SS["base"], SS["hi2"], SS["lo"], 995)
    for y in range(4, 12, 2):
        c.hline(4, 11, y, SS["dk"])
        c.hline(4, 11, y + 1, SS["hi"])
    c.frame(3, 3, 12, 12, SS["lo"])
    return c


def ef_back():
    c = plate(SS["base"], SS["hi2"], SS["lo"], 997)
    raised(c, 5, 9, 10, 13, GR[2], GR[3], GR[0])
    c.fill(6, 10, 7, 11, GR[0])
    c.fill(8, 10, 9, 11, GR[0])
    louvres(c, 3, 12, 3, 6, SS["dk"], SS["hi"])
    return c


def ef_heat(on, k=0):
    c = Canvas(16, 16, C("#1d1e20"))
    back = FIRE[1] if on else C("#17181a")
    c.fill(3, 7, 12, 12, back)
    if on:
        for y in range(7, 13):
            for x in range(3, 13):
                c.set(x, y, mix(FIRE[1], FIRE[2], 0.5 + 0.5 * math.sin(x * 0.7 + y + k)))
    for y0 in (8, 10):
        for x in range(4, 12):
            y = y0 + (x % 2)
            if on:
                c.set(x, y, FIRE[6] if (x + k) % 4 == 0 else FIRE[5])
            else:
                c.set(x, y, C("#5a3f33") if x % 2 == 0 else C("#3f2b23"))
        for x in (3, 12):
            c.set(x, y0, GR[4])
            c.set(x, y0 + 1, GR[3])
    c.set(0, 0, FIRE[2] if on else C("#232427"))
    c.set(1, 0, FIRE[1] if on else C("#1a1b1d"))
    c.fill(4, 1, 11, 2, C("#0e0f10"))
    if on:
        for x in range(4, 12):
            c.set(x, 1, C("#ffb547") if x in (4, 5, 7, 9, 10) else C("#5a3a12"))
            c.set(x, 2, C("#ffb547") if x in (4, 6, 7, 8, 10) else C("#5a3a12"))
        if k % 2:
            c.set(11, 1, C("#ff5a3a"))
    else:
        c.hline(4, 11, 2, C("#1a1c1e"))
    return c


def ef_elements(on):
    tex = {"north": "front", "south": "back", "west": "side", "east": "side", "up": "top"}
    els = recess([0, 12, 0], [16, 16, 16], "north", (4, 12, 1, 3), 0.5, tex, ("heat", swatch(1, 0)),
                 floor=("heat", None), name="panel")
    tex = {"north": "front", "south": "back", "west": "side", "east": "side", "down": "bottom"}
    els += recess([0, 0, 0], [16, 12, 16], "north", (3, 13, 7, 13), 3, tex, ("heat", swatch(0, 0)),
                  floor=("heat", None), name="oven")
    els.append(Element([3, 3, 0.5], [13, 9, 0.5], {"north": F("glass", cull="north")}, name="glass"))
    return lit(els, "heat") if on else els


def build_electric_furnace(A):
    base = {"particle": tx(A, "electric_furnace_front", ef_front()), "front": NS + "block/electric_furnace_front",
            "side": tx(A, "electric_furnace_side", ef_side()), "top": tx(A, "electric_furnace_top", ef_top()),
            "back": tx(A, "electric_furnace_back", ef_back()), "bottom": NS + "block/boiler_bottom",
            "glass": tx(A, "electric_furnace_glass", glass_tex(((4, 8), (5, 7), (4, 9))))}
    off = bmodel(A, "electric_furnace", ef_elements(False),
                 dict(base, heat=tx(A, "electric_furnace_heat", ef_heat(False))), cutout=True)
    on = bmodel(A, "electric_furnace_lit", ef_elements(True),
                dict(base, heat=tx(A, "electric_furnace_heat_lit", [ef_heat(True, k) for k in range(4)],
                                   frametime=4)), emissive="heat", cutout=True)
    A.blockstate(TARGET, "electric_furnace", facing_variants([({"lit": "false"}, off), ({"lit": "true"}, on)]))
    item(A, "electric_furnace", off)
    A.preview("new_electric_furnace", [{"model": off}])
    A.preview("new_electric_furnace_lit", [{"model": on}], frame=1)

def cr_front():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 1001)
    c.hline(0, 15, 0, ST["hi2"])
    hazard(c, 0, 1, 15, 3, w=2)
    c.hline(0, 15, 4, ST["hi"])
    c.hline(0, 15, 5, ST["mid"])
    bolts(c, ((1, 4), (13, 4)))
    c.vline(0, 4, 15, ST["hi"])
    c.vline(15, 4, 15, ST["lo"])
    c.hline(0, 15, 13, ST["hi"])
    c.fill(5, 14, 10, 14, C("#0b0c0d"))
    c.hline(5, 10, 15, ST["lo"])
    c.hline(0, 15, 15, ST["dk"])
    return c


def cr_side():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 1003)
    c.hline(0, 15, 0, ST["hi2"])
    hazard(c, 0, 1, 15, 3, w=2)
    c.hline(0, 15, 4, ST["hi"])
    for x, y in disc(8, 10, 5.1, 1, 5, 14, 15):
        dx, dy = x + 0.5 - 8, y + 0.5 - 10
        r, a = math.hypot(dx, dy), math.atan2(dy, dx)
        light = math.cos(a + 3 * math.pi / 4)
        if r > 3.9:
            col = SS["hi2"] if light > 0.35 else SS["base"] if light > -0.35 else SS["dk"]
        elif r < 1.5:
            col = SS["hi"] if dx + dy < 0 else SS["lo"]
        elif min(abs(dx), abs(dy)) < 0.6:
            col = ST["hi"] if light > 0 else ST["mid"]
        else:
            col = C("#0d0e10")
        c.set(x, y, col)
    c.set(7, 9, SS["dk"])
    c.hline(0, 15, 15, ST["dk"])
    c.vline(0, 4, 15, ST["hi"])
    c.vline(15, 4, 15, ST["lo"])
    return c


def cr_top():
    c = Canvas(16, 16, ST["base"])
    hazard(c, 0, 0, 15, 15, w=2)
    c.frame(0, 0, 15, 15, ST["hi"])
    c.hline(1, 15, 15, ST["lo"])
    c.vline(15, 1, 15, ST["lo"])
    c.frame(2, 2, 13, 13, ST["dk"])
    return c


def cr_hopper():
    c = Canvas(16, 16, C("#0c0d0e"))
    for y in range(3, 13):
        for x in range(3, 13):
            roller = 0 if x < 8 else 1
            cx = 5.5 if roller == 0 else 10.5
            t = 1 - abs(x + 0.5 - cx) / 2.6
            col = mix(ST["dk"], ST["hi"], max(0.0, t))
            if y % 2 == 0:
                col = mix(col, ST["dk"], 0.5)
            c.set(x, y, col)
    c.vline(7, 3, 12, C("#060707"))
    c.vline(8, 3, 12, C("#060707"))
    return c


def cr_rollers(active, k=0):
    c = Canvas(16, 16, ST["dk"])
    for i in range(6):
        on = (i + k) % 2 == 0
        c.hline(0, 5, i, ST["hi"] if on else ST["lo"])
        c.vline(8 + i, 0, 5, ST["hi"] if on else ST["lo"])
    for cx, sense in ((4.5, 1), (11.5, -1)):
        for x, y in disc(cx, 9.5, 3.0, 0, 6, 15, 13):
            dx, dy = x + 0.5 - cx, y + 0.5 - 9.5
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            light = math.cos(a + 3 * math.pi / 4)
            if r > 2.1:
                tooth = int(((a * sense + k * math.pi / 8) / (2 * math.pi) * 8) % 2) == 0
                col = (SS["hi"] if light > 0 else SS["lo"]) if tooth else ST["mid"]
            elif r > 1.0:
                col = SS["base"] if light > 0 else SS["dk"]
            else:
                col = GR[0]
            c.set(x, y, col)
    return c


def cr_elements():
    tex = {"north": "front", "south": "side", "west": "side", "east": "side", "down": "bottom"}
    els = recess([0, 0, 0], [16, 12, 16], "north", (1, 15, 6, 13), 7, tex, ("parts", sw("st_dk")),
                 floor=("parts", sw("st_dk")), name="body")
    tex = {"north": "front", "south": "side", "west": "side", "east": "side", "up": "top"}
    els += recess([0, 12, 0], [16, 16, 16], "up", (3, 13, 3, 13), 3, tex, ("parts", sw("st_lo")),
                  floor=("hopper", None), name="hopper")
    for x1 in (1.5, 8.5):
        els += octa("z", x1, x1 + 6, 3.5, 9.5, 1, 7, 1.75, lambda: {
            "north": F("rollers"),
            "west": F("rollers", region=(0, 0)), "east": F("rollers", region=(0, 0)),
            "up": F("rollers", region=(8, 0)), "down": F("rollers", region=(8, 0))}, "roller")
    return els


def build_crusher(A):
    base = {"particle": tx(A, "crusher_front", cr_front()), "front": NS + "block/crusher_front",
            "side": tx(A, "crusher_side", cr_side()), "top": tx(A, "crusher_top", cr_top()),
            "hopper": tx(A, "crusher_hopper", cr_hopper()), "bottom": NS + "block/boiler_bottom",
            "parts": NS + "block/boiler_parts"}
    off = bmodel(A, "crusher", cr_elements(), dict(base, rollers=tx(A, "crusher_rollers", cr_rollers(False))))
    on = bmodel(A, "crusher_active", cr_elements(),
                dict(base, rollers=tx(A, "crusher_rollers_active", [cr_rollers(True, k) for k in range(4)],
                                      frametime=2)))
    A.blockstate(TARGET, "crusher", facing_variants([({"active": "false"}, off), ({"active": "true"}, on)]))
    item(A, "crusher", off)
    A.preview("new_crusher", [{"model": off}])
    A.preview("new_crusher_active", [{"model": on}], frame=1)

def af_shell():
    c = Canvas(16, 16, ST["base"])
    for y in range(7, 14):
        c.hline(0, 15, y, ST["hi"] if y % 2 else ST["lo"])
    c.noise(0, 7, 15, 13, 2, 1011)
    c.hline(0, 15, 7, ST["hi2"])
    c.hline(0, 15, 13, ST["dk"])
    for x in (3, 12):
        c.vline(x, 7, 13, CU[2])
        c.set(x, 7, CU[4])
    c.frame(5, 7, 10, 11, ST["dk"])
    c.hline(5, 10, 7, ST["mid"])
    return c


def af_lid():
    c = Canvas(16, 16, REFR[2])
    for x, y in disc(8, 8, 7.4):
        r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
        light = -((x + 0.5 - 8) + (y + 0.5 - 8)) / 10.0
        col = ramp_at(REFR, 0.5 + light * 0.6)
        if 5.0 < r < 5.8:
            col = ST["mid"]
        c.set(x, y, col)
    c.noise(0, 0, 15, 15, 2, 1013)
    for x, y in annulus(8, 8, 7.5, 6.6):
        c.set(x, y, ST["hi"] if x + y < 15 else ST["lo"])
    return c


def af_lidside():
    c = Canvas(16, 16, ST["mid"])
    c.hline(0, 15, 4, ST["hi2"])
    c.hline(0, 15, 5, ST["hi"])
    c.hline(0, 15, 6, ST["lo"])
    for y in range(0, 4):
        c.hline(0, 15, y, REFR[3] if y < 2 else REFR[2])
    for x in range(1, 16, 3):
        c.set(x, 5, ST["hi2"])
    return c


def af_base(front):
    c = plate(ST["base"], ST["hi"], ST["lo"], 1015 if front else 1017, edge=False)
    c.hline(0, 15, 13, ST["hi2"])
    hazard(c, 0, 14, 15, 15, w=2)
    c.vline(0, 0, 15, ST["hi"])
    return c


def af_arc(on, k=0):
    c = Canvas(16, 16, C("#140c0a"))
    if on:
        lv = (0.6, 1.0, 0.75, 0.9)[k % 4]
        core, mid_, rim = mix(AZ[5], WHITE, lv), mix(AZ[4], AZ[6], lv), AZ[3]
        c.fill(6, 8, 9, 10, mid_)
        c.fill(7, 8, 8, 9, core)
        c.set(6, 10, rim)
        c.set(9, 10, rim)
        swatches(c, 0, (core, mid_, rim, AZ[2]))
    else:
        c.fill(6, 8, 9, 10, C("#2a120c"))
        c.hline(6, 9, 10, C("#4a1c10"))
        c.set(7, 9, C("#5a2412"))
        swatches(c, 0, (C("#3a1a12"), C("#2a120c"), C("#1c0c08"), C("#140a07")))
    return c


def graphite_faces():
    return {"north": F("parts2", swatch(2, 0)), "south": F("parts2", swatch(3, 0)),
            "west": F("parts2", swatch(1, 0)), "east": F("parts2", swatch(3, 0)),
            "up": F("parts2", swatch(0, 0), cull="up")}


def af_parts():
    c = Canvas(16, 16, GRAPH[2])
    swatches(c, 0, (GRAPH[5], GRAPH[4], GRAPH[3], GRAPH[1]))
    for x in range(16):
        c.set(x, 1, GRAPH[3] if x % 2 else GRAPH[2])
    return c


def af_elements(on):
    els = [Element([0, 0, 0], [16, 2, 16], {
        "north": F("base", cull="north"), "south": F("baseside", cull="south"), "west": F("baseside", cull="west"),
        "east": F("baseside", cull="east"), "down": F("bottom", cull="down"), "up": F("bottom")}, name="plinth")]
    shell_tex = {"north": "shell", "south": "shell", "west": "shell", "east": "shell", "up": "lid"}
    els += recess([4, 2, 1], [12, 9, 15], "north", (6, 10, 8, 11), 1, shell_tex, ("arc", swatch(2, 0)),
                  floor=("arc", None), name="vessel")
    els.append(Element([1, 2, 4], [15, 9, 12], {d: F(v) for d, v in shell_tex.items()}, name="vessel"))
    els += octa("y", 1.5, 14.5, 1.5, 14.5, 9, 9.5, 3, lambda: {
        d: F("arc", swatch(1, 0)) for d in ("north", "south", "west", "east")}, "seam")
    els += octa("y", 1, 15, 1, 15, 9.5, 11, 3, lambda: {
        "north": F("lidside"), "south": F("lidside"), "west": F("lidside"), "east": F("lidside"),
        "up": F("lid"), "down": F("lid")}, "lid")
    els += octa("y", 3, 13, 3, 13, 11, 12, 2.5, lambda: {
        "north": F("lidside", [0, 0, 10, 1]), "south": F("lidside", [0, 0, 10, 1]),
        "west": F("lidside", [0, 1, 10, 2]), "east": F("lidside", [0, 1, 10, 2]), "up": F("lid")}, "dome")
    for x, z in ((8, 5), (5.4, 9.5), (10.6, 9.5)):
        els.append(Element([x - 1.5, 12, z - 1.5], [x + 1.5, 12.5, z + 1.5], {
            d: F("arc", swatch(0 if d == "up" else 2, 0)) for d in ("up", "north", "south", "west", "east")},
            name="port"))
        els.append(Element([x - 1, 12, z - 1], [x + 1, 16, z + 1], graphite_faces(), name="electrode"))
        els.append(Element([x - 1.25, 14.25, z - 1.25], [x + 1.25, 15.25, z + 1.25], {
            "north": F("parts", sw("cu3")), "south": F("parts", sw("cu2")), "west": F("parts", sw("cu4")),
            "east": F("parts", sw("cu2")), "up": F("parts", sw("cu5")), "down": F("parts", sw("cu1"))},
            name="clamp"))
    return lit(els, "arc") if on else els


def build_arc_furnace(A):
    base = {"particle": tx(A, "arc_furnace_shell", af_shell()), "shell": NS + "block/arc_furnace_shell",
            "lid": tx(A, "arc_furnace_lid", af_lid()), "lidside": tx(A, "arc_furnace_lid_side", af_lidside()),
            "base": tx(A, "arc_furnace_base", af_base(True)), "baseside": tx(A, "arc_furnace_base_side", af_base(False)),
            "bottom": NS + "block/boiler_bottom", "parts": NS + "block/boiler_parts",
            "parts2": tx(A, "arc_furnace_graphite", af_parts())}
    off = bmodel(A, "arc_furnace", af_elements(False), dict(base, arc=tx(A, "arc_furnace_arc", af_arc(False))))
    on = bmodel(A, "arc_furnace_lit", af_elements(True),
                dict(base, arc=tx(A, "arc_furnace_arc_lit", [af_arc(True, k) for k in range(4)], frametime=1,
                                  order=[0, 1, 3, 1, 2, 0, 1, 3, 3, 2])), emissive="arc")
    A.blockstate(TARGET, "arc_furnace", facing_variants([({"lit": "false"}, off), ({"lit": "true"}, on)]))
    item(A, "arc_furnace", off)
    A.preview("new_arc_furnace", [{"model": off}])
    A.preview("new_arc_furnace_lit", [{"model": on}], frame=1)

def cf_vessel():
    c = Canvas(16, 16, SS["base"])
    for x in range(16):
        c.vline(x, 4, 13, (SS["hi2"], SS["hi"], SS["base"], SS["lo"])[(x // 2) % 4] if False else SS["base"])
    c.noise(0, 4, 15, 13, 2, 1021)
    c.hline(0, 15, 4, SS["hi2"])
    c.hline(0, 15, 5, SS["lo"])
    c.hline(0, 15, 12, SS["hi"])
    c.hline(0, 15, 13, SS["dk"])
    for x in range(0, 16, 4):
        c.set(x + 1, 8, HAZ_Y)
        c.set(x + 2, 8, HAZ_K)
        c.set(x + 1, 9, HAZ_K)
        c.set(x + 2, 9, HAZ_Y)
    for y in (1, 2, 3):
        c.hline(0, 15, y, ST["hi"] if y == 1 else ST["mid"] if y == 2 else ST["lo"])
    for x in range(1, 16, 4):
        c.set(x, 2, SS["hi2"])
    c.hline(0, 15, 14, ST["mid"])
    c.hline(0, 15, 15, ST["lo"])
    return c


def cf_top():
    c = Canvas(16, 16, ST["mid"])
    c.noise(0, 0, 15, 15, 2, 1023)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13), (8, 1), (1, 8), (14, 8), (8, 14)):
        rivet(c, x, y, ST["hi2"], ST["dk"])
    c.frame(3, 3, 12, 12, ST["dk"])
    return c


def cf_rotor(phase=0.0, blur=0.0):
    c = Canvas(16, 16, ST["dk"])
    for x, y in disc(8, 8, 4.3, 4, 4, 11, 11):
        dx, dy = x + 0.5 - 8, y + 0.5 - 8
        r, a = math.hypot(dx, dy), math.atan2(dy, dx)
        f = ((a - phase) * 4 / (2 * math.pi)) % 1.0
        arm = f < 0.25 or f > 0.85
        if r < 1.3:
            col = SS["hi2"] if dx + dy < 0 else SS["base"]
        elif arm and r > 2.4:
            col = LI[4] if f < 0.12 or f > 0.95 else LI[3]
        elif arm:
            col = SS["hi"]
        else:
            col = mix(ST["dk"], ST["lo"], 0.5)
        if blur and r >= 1.3:
            col = mix(col, mix(SS["lo"], LI[2], 0.5), blur)
        c.set(x, y, col)
    for x in range(4, 12):
        for y in (4, 11):
            if c.get(x, y) == ST["dk"]:
                c.set(x, y, ST["lo"])
    return c


def cf_elements():
    els = [Element([1, 0, 1], [15, 2, 15], {
        "north": F("vessel"), "south": F("vessel"), "west": F("vessel"), "east": F("vessel"),
        "down": F("bottom", cull="down"), "up": F("top")}, name="plinth")]
    els += octa("y", 1, 15, 1, 15, 2, 12, 3, lambda: {
        "north": F("vessel"), "south": F("vessel"), "west": F("vessel"), "east": F("vessel"), "up": F("rotor")},
        "vessel")
    inner = lambda d: F("parts", sw("st_dk"))
    els += ring_oct(8, 8, 7, 12, 15, 3, 3, lambda d: F("vessel"), inner, up=lambda: F("top"), name="lid_ring")
    els.append(Element([4, 14.5, 4], [12, 14.5, 12], {"up": F("glass")}, name="glass"))
    return els


def build_centrifuge(A):
    base = {"particle": tx(A, "centrifuge_side", cf_vessel()), "vessel": NS + "block/centrifuge_side",
            "top": tx(A, "centrifuge_top", cf_top()), "bottom": NS + "block/boiler_bottom",
            "parts": NS + "block/boiler_parts",
            "glass": tx(A, "centrifuge_glass", glass_tex(((5, 6), (6, 5), (5, 7))))}
    off = bmodel(A, "centrifuge", cf_elements(), dict(base, rotor=tx(A, "centrifuge_rotor", cf_rotor())),
                 cutout=True)
    spin = [cf_rotor(math.pi / 2 * k / 4, 0.35) for k in range(4)]
    on = bmodel(A, "centrifuge_spinning", cf_elements(),
                dict(base, rotor=tx(A, "centrifuge_rotor_spin", spin, frametime=1)), cutout=True)
    A.blockstate(TARGET, "centrifuge", on_off_variants("spinning", off, on))
    item(A, "centrifuge", off)
    A.preview("new_centrifuge", [{"model": off}])
    A.preview("new_centrifuge_spinning", [{"model": on}], frame=1)

GOLDS = [C("#5a3c0e"), C("#8a6018"), C("#b8862a"), C("#d9ab45"), C("#efcf74"), C("#fbecb4")]


def lamp_parts():
    c = Canvas(16, 16, BRASS[2])
    for i, col in enumerate(BRASS):
        c.set(i, 0, col)
    for i, col in enumerate(GOLDS):
        c.set(i, 1, col)
    swatches(c, 2, (C("#2a211b"), C("#1a1410"), C("#3a2e26")))
    swatches(c, 3, (C("#f6f1e4"), C("#e3dccb"), C("#c9c0ac")))
    swatches(c, 4, (C("#f4fbff"), C("#cfeaf6"), C("#9fd2ea"), C("#e9dcff"), C("#ffffff")))
    for y in range(4):
        for x in range(6, 10):
            c.set(x, y, (BRASS[4], BRASS[3], BRASS[2], BRASS[1])[(y + (x == 9)) % 4] if y < 3 else C("#1d1813"))
    return c


LP = {"brass5": swatch(5, 0), "brass4": swatch(4, 0), "brass3": swatch(3, 0), "brass2": swatch(2, 0),
      "brass1": swatch(1, 0), "gold5": swatch(5, 1), "gold4": swatch(4, 1), "gold3": swatch(3, 1),
      "gold2": swatch(2, 1), "gold1": swatch(1, 1), "bake": swatch(0, 2), "bake_lo": swatch(1, 2),
      "bake_hi": swatch(2, 2), "wax": swatch(0, 3), "wax2": swatch(1, 3), "wax3": swatch(2, 3),
      "cr1": swatch(0, 4), "cr2": swatch(1, 4), "cr3": swatch(2, 4), "cr4": swatch(3, 4), "cr5": swatch(4, 4)}


def metal(kind="brass", var="parts"):
    s = (lambda n: LP["%s%d" % (kind, n)])
    return {"up": F(var, s(5)), "north": F(var, s(4)), "west": F(var, s(4)), "south": F(var, s(3)),
            "east": F(var, s(2)), "down": F(var, s(1))}


def lamp_model(A, path, els, tex, glow_var, on, gui=None, cutout=False, disp=None):
    if on:
        lit(els, glow_var, tint=True)
    return bmodel(A, path, els, tex, emissive=glow_var if on else None, gui=gui, cutout=cutout, disp=disp)


def lamp_previews(A, name, off, on, parts=None):
    A.preview("new_" + name, [{"model": off}])
    A.preview("new_" + name + "_lit", [{"model": on, "tint": WARM}])

BULB_ROT = {"down": (0, 0), "up": (180, 0), "north": (270, 0), "south": (90, 0), "east": (270, 90),
            "west": (270, 270)}


def bulb_glass(on):
    if on:
        g = dict(glass=C("#dadada"), hi=C("#ffffff"), lo=C("#bcbcbc"), stem=C("#efefef"), wire=C("#f2f2f2"),
                 fil=C("#ffffff"), fil2=C("#f6f6f6"))
    else:
        g = dict(glass=C("#c8d8e0"), hi=C("#f2f8fb"), lo=C("#97abb6"), stem=C("#e0eaef"), wire=C("#6b6763"),
                 fil=C("#4e3f33"), fil2=C("#76614e"))
    c = Canvas(16, 16, g["glass"])
    for y in range(4, 12):
        c.set(5, y, g["hi"] if 5 <= y <= 9 else g["glass"])
        c.set(10, y, g["lo"])
    c.set(6, 5, g["hi"])
    c.set(6, 9, g["hi"])
    for x in range(5, 11):
        c.set(x, 10, mix(c.get(x, 10), g["lo"], 0.3))
        c.set(x, 11, mix(c.get(x, 11), g["lo"], 0.45))
    c.vline(7, 4, 5, g["stem"])
    c.vline(8, 4, 5, g["stem"])
    for x in (6, 9):
        c.vline(x, 6, 7, g["wire"])
    c.set(7, 7, g["fil"])
    c.set(8, 7, g["fil2"])
    c.set(7, 6, g["fil2"] if on else g["stem"])
    c.set(8, 6, g["fil"] if on else g["stem"])
    swatches(c, 14, (g["glass"], g["hi"], g["lo"]))
    return c


def bulb_elements():
    gl = {"up": F("glass", swatch(0, 14)), "down": F("glass", swatch(2, 14))}
    side = lambda: {"north": F("glass"), "south": F("glass"), "west": F("glass"), "east": F("glass")}
    thread = [6, 0, 10, 4]
    els = octa("y", 6, 10, 6, 10, 12, 16, 0.5, lambda: {
        "north": F("parts", thread), "south": F("parts", thread), "west": F("parts", thread),
        "east": F("parts", thread), "up": F("parts", LP["brass4"], cull="up"), "down": F("parts", LP["bake"])},
        "socket")
    els += octa("y", 6, 10, 6, 10, 11, 12, 1, side, "neck")
    els += octa("y", 5.5, 10.5, 5.5, 10.5, 10, 11, 1.5, lambda: dict(side(), up=gl["up"]), "shoulder")
    els += octa("y", 5, 11, 5, 11, 7, 10, 1.75, lambda: dict(side(), **gl), "globe")
    els += octa("y", 5.5, 10.5, 5.5, 10.5, 5, 7, 1.5, lambda: dict(side(), down=gl["down"]), "globe_low")
    els += octa("y", 6, 10, 6, 10, 4, 5, 1.25, lambda: dict(side(), down=gl["down"]), "tip")
    return els


def build_light_bulb(A):
    parts = tx(A, "light_bulb_parts", lamp_parts())
    gui = gui_at(0.85, -1.7)
    v = []
    models = {}
    for on in (False, True):
        g = tx(A, "light_bulb_glass" + ("_lit" if on else ""), bulb_glass(on))
        tex = {"particle": NS + "block/light_bulb_glass", "glass": g, "parts": parts}
        models[on] = lamp_model(A, "light_bulb" + ("_lit" if on else ""), bulb_elements(), tex, "glass", on, gui=gui)
        for facing, (x, y) in BULB_ROT.items():
            v.append(({"facing": facing, "lit": str(on).lower()}, models[on], x, y))
    A.blockstate(TARGET, "light_bulb", mc.variants_blockstate(v))
    item(A, "light_bulb", models[False])
    lamp_previews(A, "light_bulb", models[False], models[True])

def fabric(on, trims=(2, 8)):
    if on:
        outer, outer2, inner, inner2 = C("#d8d4cc"), C("#cfcac1"), C("#f6f3ee"), C("#ece8e1")
        trim = C("#c7c1b6")
    else:
        outer, outer2, inner, inner2 = C("#d9cdb1"), C("#cbbd9f"), C("#b3a58a"), C("#a6987d")
        trim = C("#b8a888")
    c = Canvas(16, 16, outer)
    for y in range(0, 11):
        for x in range(16):
            c.set(x, y, outer if (x + (y // 2)) % 3 else outer2)
    for y in trims:
        c.hline(0, 15, y, trim)
    for y in range(9, 16):
        for x in range(13):
            c.set(x, y, inner if (x + y) % 4 else inner2)
    if on:
        for i, col in enumerate((C("#ffffff"), C("#f2f2f2"), C("#e6e6e6"))):
            c.set(13 + i, 15, col)
    else:
        for i, col in enumerate((C("#eef4f6"), C("#cfdde2"), C("#aebfc6"))):
            c.set(13 + i, 15, col)
    return c


def bulb_faces(var="shade"):
    return {d: F(var, swatch(13 if d in ("up", "west") else 14, 15)) for d in ("up", "north", "south", "west", "east")}


def lamp_shade(cx, cz, R, y1, y2, t, c, var="shade", rim=None, name="shade"):
    outer = lambda d: F(var)
    inner = lambda d: F(var, region=(0, 9))
    rimf = (lambda: F("parts", rim)) if rim else None
    return ring_oct(cx, cz, R, y1, y2, t, c, outer, inner, up=rimf, down=rimf, name=name)


def table_lamp_elements():
    els = octa("y", 4, 12, 4, 12, 0, 1, 1.5, lambda: dict(metal(), down=F("parts", LP["brass1"], cull="down")),
               "base")
    els += octa("y", 5.5, 10.5, 5.5, 10.5, 1, 1.5, 1, lambda: metal(), "base_step")
    els.append(Element([7.5, 1.5, 7.5], [8.5, 7.5, 8.5], metal(), name="stem"))
    els.append(Element([7, 4, 7], [9, 5, 9], metal(), name="knop"))
    els.append(Element([7, 7.5, 7], [9, 8.5, 9], {
        "north": F("parts", LP["bake"]), "south": F("parts", LP["bake"]), "west": F("parts", LP["bake_hi"]),
        "east": F("parts", LP["bake_lo"]), "down": F("parts", LP["bake_lo"])}, name="socket"))
    els.append(Element([9, 7.75, 7.75], [9.75, 8.25, 8.25], metal(), name="switch"))
    els.append(Element([7, 8.5, 7], [9, 10.5, 9], bulb_faces(), name="bulb"))
    els.append(Element([7.75, 10.5, 7.75], [8.25, 13, 8.25], metal(), name="harp"))
    els.append(Element([3.5, 13, 7.75], [12.5, 13.25, 8.25], metal(), name="spider"))
    els.append(Element([7.75, 13, 3.5], [8.25, 13.25, 12.5], metal(), name="spider"))
    els.append(Element([7.5, 13.25, 7.5], [8.5, 14, 8.5], metal("gold"), name="finial"))
    els += lamp_shade(8, 8, 5, 7, 14, 0.5, 1.5, rim=LP["gold3"])
    return els


def build_table_lamp(A):
    parts = NS + "block/light_bulb_parts"
    models = {}
    for on in (False, True):
        s = tx(A, "table_lamp_shade" + ("_lit" if on else ""), fabric(on))
        tex = {"particle": NS + "block/table_lamp_shade", "shade": s, "parts": parts}
        models[on] = lamp_model(A, "table_lamp" + ("_lit" if on else ""), table_lamp_elements(), tex, "shade", on,
                                gui=gui_at(0.7, -0.6))
    A.blockstate(TARGET, "table_lamp", on_off_variants("lit", models[False], models[True]))
    item(A, "table_lamp", models[False])
    lamp_previews(A, "table_lamp", models[False], models[True])

def floor_lower_elements():
    els = octa("y", 3, 13, 3, 13, 0, 1.5, 2.5, lambda: dict(metal(), down=F("parts", LP["brass1"], cull="down")),
               "base")
    els += octa("y", 5, 11, 5, 11, 1.5, 2, 1.5, lambda: metal(), "base_dome")
    els.append(Element([7, 2, 7], [9, 16, 9], {d: f for d, f in metal().items() if d not in ("up", "down")},
                       name="pole"))
    els.append(Element([6.5, 8, 6.5], [9.5, 9, 9.5], metal("gold"), name="collar"))
    return els


def floor_upper_elements():
    els = [Element([7, 0, 7], [9, 7, 9], {d: f for d, f in metal().items() if d not in ("up", "down")},
                   name="pole")]
    els.append(Element([6.5, 6, 6.5], [9.5, 7, 9.5], metal("gold"), name="collar"))
    els.append(Element([7, 7, 7], [9, 8.5, 9], {
        "north": F("parts", LP["bake"]), "south": F("parts", LP["bake"]), "west": F("parts", LP["bake_hi"]),
        "east": F("parts", LP["bake_lo"])}, name="socket"))
    els.append(Element([7, 8.5, 7], [9, 11, 9], bulb_faces(), name="bulb"))
    els.append(Element([7.75, 11, 7.75], [8.25, 15, 8.25], metal(), name="harp"))
    els.append(Element([3.5, 15, 7.75], [12.5, 15.25, 8.25], metal(), name="spider"))
    els.append(Element([7.75, 15, 3.5], [8.25, 15.25, 12.5], metal(), name="spider"))
    els.append(Element([7.5, 15.25, 7.5], [8.5, 16, 8.5], metal("gold"), name="finial"))
    els += lamp_shade(8, 8, 6, 6, 10, 1, 2.5, rim=LP["gold3"], name="shade_low")
    els += lamp_shade(8, 8, 5, 10, 16, 0.5, 2, rim=LP["gold3"], name="shade_high")
    return els


def build_floor_lamp(A):
    parts = NS + "block/light_bulb_parts"
    lower = bmodel(A, "floor_lamp_lower", floor_lower_elements(), {"particle": parts, "parts": parts})
    models = {}
    for on in (False, True):
        s = tx(A, "floor_lamp_shade" + ("_lit" if on else ""), fabric(on, trims=(0, 6, 9)))
        tex = {"particle": NS + "block/floor_lamp_shade", "shade": s, "parts": parts}
        models[on] = lamp_model(A, "floor_lamp_upper" + ("_lit" if on else ""), floor_upper_elements(), tex, "shade",
                                on)
    v = []
    for on in (False, True):
        v.append(({"half": "lower", "lit": str(on).lower()}, lower, 0, 0))
        v.append(({"half": "upper", "lit": str(on).lower()}, models[on], 0, 0))
    A.blockstate(TARGET, "floor_lamp", mc.variants_blockstate(v))
    els = floor_lower_elements() + moved(floor_upper_elements(), dy=16)
    tex = {"particle": NS + "block/floor_lamp_shade", "shade": NS + "block/floor_lamp_shade", "parts": parts}
    disp = mc.display(gui=gui_at(0.34, -2.6), ground={"rotation": [0, 0, 0], "translation": [0, 2, 0],
                                                       "scale": [0.18, 0.18, 0.18]},
                      fixed={"rotation": [0, 180, 0], "translation": [0, -3, 0], "scale": [0.32, 0.32, 0.32]},
                      thirdperson_righthand={"rotation": [75, 45, 0], "translation": [0, 0, 0],
                                             "scale": [0.25, 0.25, 0.25]},
                      firstperson_righthand={"rotation": [0, 45, 0], "translation": [0, -2, 0],
                                             "scale": [0.25, 0.25, 0.25]},
                      firstperson_lefthand={"rotation": [0, 225, 0], "translation": [0, -2, 0],
                                            "scale": [0.25, 0.25, 0.25]})
    A.model(TARGET, Model("item/floor_lamp", els, tex, parent="block/block", disp=disp))
    A.preview("new_floor_lamp", [{"model": NS + "item/floor_lamp"}])
    A.preview("new_floor_lamp_lit", [{"model": lower, "offset": (0, 0, 0)},
                                     {"model": models[True], "offset": (0, 1, 0), "tint": WARM}], mode="world")

def ceiling_glass(on):
    if on:
        base, lo, hi = C("#ebebeb"), C("#d6d6d6"), C("#ffffff")
    else:
        base, lo, hi = C("#e4e7e9"), C("#c5cacd"), C("#f7f9fa")
    c = Canvas(16, 16, base)
    c.noise(0, 0, 15, 15, 3, 1031)
    for x in range(16):
        c.set(x, 1, hi)
        c.set(x, 4, lo)
    for x, y in disc(8, 11, 5.0, 3, 6, 13, 15):
        r = math.hypot(x + 0.5 - 8, y + 0.5 - 11)
        c.set(x, y, hi if r < 1.8 else base if r < 3.6 else lo)
    return c


def ceiling_elements():
    g = lambda: {"north": F("glass"), "south": F("glass"), "west": F("glass"), "east": F("glass")}
    els = octa("y", 2, 14, 2, 14, 15, 16, 3, lambda: dict(metal(), up=F("parts", LP["brass2"], cull="up")),
               "canopy")
    els += octa("y", 2.5, 13.5, 2.5, 13.5, 14.5, 15, 3, lambda: metal("gold"), "ring")
    for x1, y1, y2, cut, off in ((3, 13, 14.5, 2.5, 3), (4, 12, 13, 2, 3), (5, 11.5, 12, 1.5, 3)):
        els += octa("y", x1, 16 - x1, x1, 16 - x1, y1, y2, cut,
                    lambda: dict(g(), down=F("glass", along=lambda p: (p[0], 19 - p[2]))), "glass")
    els.append(Element([7.25, 11, 7.25], [8.75, 11.5, 8.75], metal("gold"), name="finial"))
    return els


def build_ceiling_lamp(A):
    parts = NS + "block/light_bulb_parts"
    models = {}
    for on in (False, True):
        gt = tx(A, "ceiling_lamp_glass" + ("_lit" if on else ""), ceiling_glass(on))
        tex = {"particle": NS + "block/ceiling_lamp_glass", "glass": gt, "parts": parts}
        models[on] = lamp_model(A, "ceiling_lamp" + ("_lit" if on else ""), ceiling_elements(), tex, "glass", on,
                                gui=gui_at(0.8, -3.8, (-25, 225, 0)))
    A.blockstate(TARGET, "ceiling_lamp", on_off_variants("lit", models[False], models[True]))
    item(A, "ceiling_lamp", models[False])
    lamp_previews(A, "ceiling_lamp", models[False], models[True])

ARM_ANGLES = (0.0, 67.5, 112.5, 180.0, 247.5, 292.5)


def chain_tex():
    c = Canvas(16, 16)
    hi, mid, lo = GOLDS[4], GOLDS[3], GOLDS[1]
    for y0 in range(0, 16, 4):
        for x0, face_on in ((0, True), (3, False)):
            on = face_on if (y0 // 4) % 2 == 0 else not face_on
            if on:
                c.set(x0 + 1, y0, hi)
                c.set(x0, y0 + 1, hi)
                c.set(x0 + 2, y0 + 1, mid)
                c.set(x0 + 1, y0 + 2, lo)
            else:
                c.set(x0 + 1, y0 + 1, mid)
                c.set(x0 + 1, y0 + 2, lo)
            c.set(x0 + 1, y0 + 3, mid)
    return c


def flame_tex(on):
    if on:
        cols = (C("#ffffff"), C("#f4f4f4"), C("#e2e2e2"))
    else:
        cols = (C("#f7f4ee"), C("#e4ddd0"), C("#c9c0b0"))
    c = Canvas(16, 16, cols[1])
    c.vline(0, 0, 2, cols[0])
    c.vline(1, 0, 2, cols[1])
    c.set(1, 2, cols[2])
    c.set(2, 0, cols[0])
    return c


def chandelier_elements():
    gold = lambda: metal("gold")
    els = octa("y", 5.5, 10.5, 5.5, 10.5, 15, 16, 1.5, lambda: dict(gold(), up=F("parts", LP["gold3"], cull="up")),
               "rose")
    rot = {"origin": [8, 13, 8], "axis": "y", "angle": 45}
    els.append(Element([6.5, 11, 8], [9.5, 15, 8], {"north": F("chain", [0, 0, 3, 4]),
                                                     "south": F("chain", [0, 0, 3, 4])}, name="chain", rotation=rot))
    els.append(Element([8, 11, 6.5], [8, 15, 9.5], {"west": F("chain", [3, 0, 6, 4]),
                                                     "east": F("chain", [3, 0, 6, 4])}, name="chain", rotation=rot))
    els.append(Element([7.25, 10.5, 7.25], [8.75, 11, 8.75], gold(), name="loop"))
    els.append(Element([7.5, 8.5, 7.5], [8.5, 10.5, 8.5], gold(), name="stem"))
    els += octa("y", 6.5, 9.5, 6.5, 9.5, 9, 10, 1, gold, "urn")
    els += octa("y", 6, 10, 6, 10, 6.5, 8.5, 1, gold, "body")
    els += octa("y", 7, 9, 7, 9, 5.5, 6.5, 0.5, gold, "finial")
    els.append(Element([7.5, 4.5, 7.5], [8.5, 5.5, 8.5], gold(), name="finial_tip"))
    crystal = lambda: {"north": F("parts", LP["cr1"]), "west": F("parts", LP["cr2"]),
                       "south": F("parts", LP["cr3"]), "east": F("parts", LP["cr4"]), "down": F("parts", LP["cr5"]),
                       "up": F("parts", LP["cr2"])}
    els.append(Element([7.6, 2, 7.6], [8.4, 4.5, 8.4], crystal(), name="crystal"))
    gf = lambda d: F("parts", LP["gold4"] if d in ("north", "west") else LP["gold3"])
    els += ring_oct(8, 8, 4.5, 7, 7.5, 0.5, 1.5, gf, gf, up=lambda: F("parts", LP["gold5"]),
                    down=lambda: F("parts", LP["gold2"]), name="ring")
    for ang in ARM_ANGLES:
        t = math.radians(ang)
        cx, cz = 8 + 6 * math.cos(t), 8 + 6 * math.sin(t)
        if ang in (0.0, 180.0):
            frm, to = ([8, 7, 7.75], [14, 7.5, 8.25]) if ang == 0 else ([2, 7, 7.75], [8, 7.5, 8.25])
            rot = None
        else:
            plus_z = ang < 180
            frm, to = ([7.75, 7, 8], [8.25, 7.5, 14]) if plus_z else ([7.75, 7, 2], [8.25, 7.5, 8])
            a = 22.5 if ang in (67.5, 247.5) else -22.5
            rot = {"origin": [8, 7.25, 8], "axis": "y", "angle": a}
        els.append(Element(frm, to, gold(), name="arm", rotation=rot))
        bx, bz = 8 + 3 * math.cos(t), 8 + 3 * math.sin(t)
        els.append(Element([bx - 0.4, 6.85, bz - 0.4], [bx + 0.4, 7.65, bz + 0.4], gold(), name="bead"))
        els.append(Element([cx - 1, 7.5, cz - 1], [cx + 1, 8, cz + 1], gold(), name="cup"))
        els.append(Element([cx - 0.5, 8, cz - 0.5], [cx + 0.5, 10, cz + 0.5], {
            "north": F("parts", LP["wax"]), "west": F("parts", LP["wax"]), "south": F("parts", LP["wax2"]),
            "east": F("parts", LP["wax3"])}, name="candle"))
        els.append(Element([cx - 0.5, 10, cz - 0.5], [cx + 0.5, 11.5, cz + 0.5], {
            "north": F("flame", [0, 0, 1, 1.5]), "west": F("flame", [0, 0, 1, 1.5]),
            "south": F("flame", [1, 0, 2, 1.5]), "east": F("flame", [1, 0, 2, 1.5]),
            "up": F("flame", swatch(1, 0))}, name="flame"))
        els.append(Element([cx - 0.25, 11.5, cz - 0.25], [cx + 0.25, 12, cz + 0.25], {
            d: F("flame", swatch(2, 0)) for d in ("north", "south", "west", "east", "up")}, name="flame_tip"))
        dx, dz = 8 + 6.6 * math.cos(t), 8 + 6.6 * math.sin(t)
        els.append(Element([dx - 0.15, 6.5, dz - 0.15], [dx + 0.15, 7.75, dz + 0.15], gold(), name="drop_wire"))
        els.append(Element([dx - 0.4, 5, dz - 0.4], [dx + 0.4, 6.5, dz + 0.4], crystal(), name="drop"))
    return els


def build_chandelier(A):
    parts = NS + "block/light_bulb_parts"
    chain = tx(A, "chandelier_chain", chain_tex())
    models = {}
    for on in (False, True):
        fl = tx(A, "chandelier_flame" + ("_lit" if on else ""), flame_tex(on))
        tex = {"particle": parts, "parts": parts, "chain": chain, "flame": fl}
        models[on] = lamp_model(A, "chandelier" + ("_lit" if on else ""), chandelier_elements(), tex, "flame", on,
                                gui=gui_at(0.62, -0.6), cutout=True)
    A.blockstate(TARGET, "chandelier", on_off_variants("lit", models[False], models[True]))
    item(A, "chandelier", models[False])
    lamp_previews(A, "chandelier", models[False], models[True])

def wall_plate():
    c = Canvas(16, 16, BRASS[3])
    for y in range(3, 13):
        for x in range(5, 11):
            c.set(x, y, BRASS[4] if x < 7 and y < 8 else BRASS[3] if x + y < 18 else BRASS[2])
    for y in range(5, 11):
        c.set(6, y, BRASS[2])
        c.set(9, y, BRASS[4])
    c.hline(7, 8, 4, BRASS[2])
    c.hline(7, 8, 11, BRASS[4])
    c.hline(6, 9, 3, BRASS[5])
    c.vline(5, 4, 11, BRASS[5])
    c.hline(6, 9, 12, BRASS[1])
    c.vline(10, 4, 11, BRASS[1])
    return c


def wall_glass(on):
    if on:
        base, lo, hi, bulb = C("#ececec"), C("#dadada"), C("#ffffff"), C("#ffffff")
    else:
        base, lo, hi, bulb = C("#e2e8eb"), C("#c9d1d5"), C("#f6f9fa"), C("#eef4f6")
    c = Canvas(16, 16, base)
    for y in range(16):
        if y in (3, 6, 12):
            c.hline(0, 15, y, lo)
        elif y in (2, 9):
            c.hline(0, 15, y, hi)
    for i, col in enumerate((bulb, mix(bulb, lo, 0.4))):
        c.set(13 + i, 15, col)
    return c


def wall_lamp_elements():
    plate_f = lambda: {"north": F("plate"), "south": F("parts", LP["brass2"], cull="south"),
                       "up": F("parts", LP["brass5"]), "down": F("parts", LP["brass1"]),
                       "west": F("parts", LP["brass4"]), "east": F("parts", LP["brass2"])}
    els = [Element([5, 4, 15], [11, 12, 16], plate_f(), name="backplate"),
           Element([6, 3, 15], [10, 13, 16], plate_f(), name="backplate")]
    els.append(Element([6.5, 6.5, 14.5], [9.5, 9.5, 15], metal(), name="boss"))
    els.append(Element([7.5, 6, 9], [8.5, 7, 14.5], metal(), name="arm"))
    els.append(Element([7.5, 5, 8], [8.5, 7, 9], metal(), name="drop"))
    els += octa("y", 6, 10, 6.5, 10.5, 7, 8, 1, lambda: metal(), "cup")
    els.append(Element([7, 8, 7.5], [9, 10.5, 9.5], {d: F("glass", swatch(13 if d in ("up", "west") else 14, 15))
                                                     for d in ("up", "north", "south", "west", "east")},
                       name="bulb"))
    outer = lambda d: F("glass")
    inner = lambda d: F("glass", region=(0, 9))
    els += ring_oct(8, 8.5, 3, 8, 14, 0.5, 1, outer, inner, up=lambda: F("parts", LP["brass4"]), name="shade")
    return els


def build_wall_lamp(A):
    parts = NS + "block/light_bulb_parts"
    plate_t = tx(A, "wall_lamp_plate", wall_plate())
    models = {}
    for on in (False, True):
        g = tx(A, "wall_lamp_glass" + ("_lit" if on else ""), wall_glass(on))
        tex = {"particle": plate_t, "plate": plate_t, "parts": parts, "glass": g}
        models[on] = lamp_model(A, "wall_lamp" + ("_lit" if on else ""), wall_lamp_elements(), tex, "glass", on,
                                gui=gui_at(0.75, 0, (30, 225, 0)))
    A.blockstate(TARGET, "wall_lamp", facing_variants([({"lit": "false"}, models[False]),
                                                       ({"lit": "true"}, models[True])]))
    item(A, "wall_lamp", models[False])
    lamp_previews(A, "wall_lamp", models[False], models[True])

def panel_frame():
    c = Canvas(16, 16, SS["lo"])
    c.hline(0, 15, 0, SS["hi2"])
    c.vline(0, 0, 15, SS["hi"])
    c.hline(1, 15, 15, SS["dk"])
    c.vline(15, 1, 15, SS["lo"])
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        c.set(x, y, SS["base"])
    c.set(8, 8, SS["dk"])
    return c


def panel_diffuser(on):
    if on:
        base, dot, edge = C("#efefef"), C("#ffffff"), C("#e0e0e0")
    else:
        base, dot, edge = C("#e3e7ea"), C("#eef1f3"), C("#c9cfd3")
    c = Canvas(16, 16, base)
    for y in range(1, 15):
        for x in range(1, 15):
            if (x + y) % 2 == 0 and x % 2 == 0:
                c.set(x, y, dot)
    c.frame(1, 1, 14, 14, edge)
    return c


def panel_elements(on):
    hole = (1, 15, 1, 15)
    spec = {d: {"tex": "frame", "hole": hole, "wall": ("frame", swatch(8, 8)), "floor": ("diffuser", None)}
            for d in DIRS}
    els = shell(spec, depth=0.5, name="panel")
    return lit(els, "diffuser", tint=True) if on else els


def build_light_panel(A):
    frame = tx(A, "light_panel_frame", panel_frame())
    models = {}
    for on in (False, True):
        d = tx(A, "light_panel_diffuser" + ("_lit" if on else ""), panel_diffuser(on))
        tex = {"particle": NS + "block/light_panel_diffuser", "frame": frame, "diffuser": d}
        models[on] = bmodel(A, "light_panel" + ("_lit" if on else ""), panel_elements(on), tex,
                            emissive="diffuser" if on else None)
    A.blockstate(TARGET, "light_panel", on_off_variants("lit", models[False], models[True]))
    item(A, "light_panel", models[False])
    lamp_previews(A, "light_panel", models[False], models[True])

def scratch_textures(A):
    planks = Canvas(16, 16)
    tones = (C("#a77a4c"), C("#97693f"), C("#ad8152"), C("#9b6d43"))
    for y in range(16):
        for x in range(16):
            planks.set(x, y, tones[y // 4])
    planks.noise(0, 0, 15, 15, 4, 1101)
    for y in (3, 7, 11, 15):
        planks.hline(0, 15, y, C("#6e4a2a"))
    for y0, x in ((0, 5), (4, 12), (8, 2), (12, 9)):
        planks.vline(x, y0, y0 + 2, C("#6e4a2a"))
    plaster = Canvas(16, 16, C("#e6ddcb"))
    plaster.noise(0, 0, 15, 15, 3, 1103)
    wains = Canvas(16, 16, C("#7a5233"))
    wains.noise(0, 0, 15, 15, 3, 1105)
    wains.hline(0, 15, 0, C("#a87a50"))
    wains.hline(0, 15, 1, C("#5c3c24"))
    for x0 in (2, 10):
        wains.frame(x0, 4, x0 + 4, 13, C("#5c3c24"))
        wains.hline(x0 + 1, x0 + 4, 13, C("#9a6c45"))
    wains.hline(0, 15, 15, C("#3e2817"))
    top = Canvas(16, 16, C("#3c3631"))
    top.noise(0, 0, 15, 15, 2, 1107)
    walnut = Canvas(16, 16, C("#6b4528"))
    walnut.noise(0, 0, 15, 15, 3, 1109)
    walnut.hline(0, 15, 0, C("#8a5c36"))
    beam = Canvas(16, 16, C("#5a3a22"))
    beam.noise(0, 0, 15, 15, 3, 1113)
    for y, col in ((0, C("#7a5232")), (1, C("#4a2f1b")), (12, C("#8a6040")), (13, C("#6b4528")),
                   (14, C("#c9a24e")), (15, C("#3a2516"))):
        beam.hline(0, 15, y, col)
    tower = Canvas(16, 16, PALE["base"])
    for x in range(16):
        tower.vline(x, 0, 15, (PALE["hi2"], PALE["hi"], PALE["base"], PALE["lo"])[min(3, abs(x - 8) // 1 % 4)])
    tower.noise(0, 0, 15, 15, 2, 1111)
    return {k: A.scratch_tex("preview/power_" + k, v) for k, v in (
        ("planks", planks), ("plaster", plaster), ("wainscot", wains), ("walltop", top), ("walnut", walnut),
        ("tower", tower), ("beam", beam))}


def placed(els, bx, by, bz, yrot=0, shift=(0, 0, 0)):
    out = [mc.rotate_element(e, "y", yrot) for e in els] if yrot else els
    return moved(out, 16 * bx + shift[0], 16 * by + shift[1], 16 * bz + shift[2])


def lineup_parts(A, T):
    m = lambda p: NS + "block/" + p
    s = 0.7071
    parts = []

    def put(model, sx, sy, dy=0, dx=0.0, dz=0.0, y=0, x=0):
        p = {"model": model if ":" in model else m(model),
             "offset": (-s * sx + s * sy + dx, dy, -s * sx - s * sy + dz)}
        if y:
            p["y"] = y
        if x:
            p["x"] = x
        parts.append(p)

    put("wind_turbine_tower", -5.4, -1.8)
    put("wind_turbine_tower", -5.4, -1.8, dy=1)
    put(NS + "preview/wind_turbine_full", -5.4, -1.8, dy=2)
    put("boiler_lit", -3.2, -1.8)
    put("steam_turbine_spinning", -3.2, -1.8, dy=1)
    put("fission_reactor_glow_2", -1.4, -1.8)
    put("steam_turbine_spinning", -1.4, -1.8, dy=1)
    put("hydro_turbine_spinning", 0.4, -1.8)
    put("rtg_active", 2.0, -1.8)
    put("battery_bank_charge_3", 3.6, -1.8)
    put("copper_cable_core", 3.6, -1.8, dx=-1)
    put("copper_cable_arm", 3.6, -1.8, dx=-1, y=90)
    put("copper_cable_arm", 3.6, -1.8, dx=-1, y=270)
    put("grid_interface_active", 3.6, -1.8, dx=-2)
    put("electric_furnace_lit", -2.6, 0.6)
    put("crusher_active", -0.9, 0.6)
    put("arc_furnace_lit", 0.8, 0.6)
    put("centrifuge_spinning", 2.5, 0.6)
    for d in (-1, 0, 1):
        put("superconductor_cable_core", 0.8, 2.0, dx=d)
        for arm in ("east", "west"):
            if (d == -1 and arm == "west") or (d == 1 and arm == "east"):
                continue
            put("superconductor_cable_arm", 0.8, 2.0, dx=d, y=ARM_ROT[arm][1])
    return parts


def room_parts(A, T):
    get = lambda p: A.models[(TARGET, "block/" + p)]
    wall = []
    full = [0, 0, 16, 16]

    def block(bx, by, bz, faces):
        faces = {d: F(v, full) for d, v in faces.items()}
        wall.append(Element([16 * bx, 16 * by, 16 * bz], [16 * bx + 16, 16 * by + 16, 16 * bz + 16], faces,
                            name="room"))

    for bx in range(-1, 4):
        for bz in range(0, 4):
            block(bx, -1, bz, {"up": "planks", "north": "walltop", "east": "walltop"})
    panels = {(1, 0): (255, 226, 178), (2, 0): (150, 215, 255), (1, 1): (255, 150, 200), (2, 1): (255, 196, 92)}
    for by in range(0, 4):
        for bz in range(0, 4):
            if (by, bz) not in panels:
                block(-1, by, bz, {"east": "wainscot" if by == 0 else "plaster", "up": "walltop",
                                   "north": "walltop"})
        for bx in range(-1, 4):
            block(bx, by, 4, {"north": "wainscot" if by == 0 else "plaster", "up": "walltop", "east": "walltop"})
    for bx in range(0, 4):
        block(bx, 3, 3, {"down": "beam", "north": "beam", "up": "walltop", "east": "beam"})
    table = [Element([1, 13, 1], [15, 15, 15], {d: F("walnut") for d in ("up", "down", "north", "south", "west",
                                                                       "east")}, name="table_top")]
    for x, z in ((2, 2), (12, 2), (2, 12), (12, 12)):
        table.append(Element([x, 0, z], [x + 2, 13, z + 2], {d: F("walnut") for d in ("north", "south", "west",
                                                                                   "east")}, name="leg"))
    shell_tex = {k: T[k] for k in ("planks", "plaster", "wainscot", "walltop", "walnut", "beam")}
    items = [("room_shell", wall + placed(table, 2, 0, 3), shell_tex, None)]
    lamp = lambda name, pos, yrot=0, dy=0.0: (name, placed(get(name).elements, *pos, yrot=yrot,
                                                           shift=(0, dy, 0)), get(name).textures, WARM)
    items += [lamp("light_bulb_lit", (0, 2, 3)), lamp("chandelier_lit", (1, 2, 3)),
              lamp("ceiling_lamp_lit", (2, 2, 3)), lamp("table_lamp_lit", (2, 0, 3), 0, 15),
              lamp("wall_lamp_lit", (3, 1, 3)), lamp("wall_lamp_lit", (0, 1, 3), 90),
              lamp("floor_lamp_lower", (0, 0, 1.6)), lamp("floor_lamp_upper_lit", (0, 1, 1.6))]
    for (by, bz), tint in panels.items():
        items.append(("light_panel_lit", placed(get("light_panel_lit").elements, -1, by, bz),
                      get("light_panel_lit").textures, tint))
    allv = [e for _, els, _, _ in items for e in els]
    lo = [min(e.frm[i] for e in allv) for i in range(3)]
    hi = [max(e.to[i] for e in allv) for i in range(3)]
    shift = [8 - (lo[i] + hi[i]) / 2.0 for i in range(3)]
    parts = []
    for i, (name, els, tex, tint) in enumerate(items):
        sm = A.scratch_model(Model("preview/power_room_%d" % i, moved(els, *shift), dict(tex)))
        p = {"model": sm}
        if tint:
            p["tint"] = tint
        parts.append(p)
    return parts


def build_previews(A):
    T = scratch_textures(A)
    A.preview("new_power_lineup", lineup_parts(A, T), mode="world", width=1280, height=720, frame=1)
    A.preview("new_power_room", room_parts(A, T), size=1100, frame=1,
              disp={"rotation": [13, 225, 0], "translation": [0, 0, 0], "scale": [0.135, 0.135, 0.135]})


def build(A):
    build_cables(A)
    build_grid_interface(A)
    build_boiler(A)
    build_steam_turbine(A)
    build_wind_turbine(A)
    build_hydro(A)
    build_fission(A)
    build_rtg(A)
    build_battery(A)
    build_electric_furnace(A)
    build_crusher(A)
    build_arc_furnace(A)
    build_centrifuge(A)
    build_light_bulb(A)
    build_table_lamp(A)
    build_floor_lamp(A)
    build_ceiling_lamp(A)
    build_chandelier(A)
    build_wall_lamp(A)
    build_light_panel(A)
    build_previews(A)
    keys = [k for k in A.textures if k[0] == TARGET and k[1].split("/")[-1].startswith(IDS)]
    A.sheet("sheet_power_textures", TARGET, sorted(keys), zoom=6, cols=8)
