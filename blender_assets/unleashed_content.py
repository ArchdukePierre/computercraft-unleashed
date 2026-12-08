import math

import mcmodel as mc
from mcmodel import DIRS, Element, F, Model
from new_content import ARM_ROT, CY, G, GOLD, GR, METAL, NS, TARGET, swatch
from pixelart import C, CLEAR, Canvas, mix

ST = dict(dk=C("#16181b"), lo=C("#1f2226"), base=C("#2a2e33"), mid=C("#363b41"), hi=C("#474d54"),
          hi2=C("#5d646c"))
SS = dict(dk=C("#4b5157"), lo=C("#6d747b"), base=C("#959ca3"), hi=C("#b9bfc5"), hi2=C("#dde1e5"))
CU = [C("#3a1b0d"), C("#64301a"), C("#8c4a26"), C("#b56634"), C("#d98a50"), C("#f2b880")]
SB = [C("#091127"), C("#0f1c42"), C("#172b62"), C("#203e86"), C("#3159ad"), C("#6a93d8"), C("#c3d8fb")]
VI = [C("#150926"), C("#2a1250"), C("#43207d"), C("#6634b0"), C("#915fe4"), C("#c29eff"), C("#efe4ff")]
AZ = [C("#06122a"), C("#0c2855"), C("#164a9a"), C("#2a78df"), C("#62aefc"), C("#bcdfff"), C("#f2f9ff")]
IB = [C("#08131d"), C("#0e2333"), C("#173a55"), C("#28618a"), C("#5b9fd1"), C("#aedbfa"), C("#ecf8ff")]
GN = [C("#06170b"), C("#0d3016"), C("#185a27"), C("#26903c"), C("#52cc68"), C("#a8f5b4"), C("#efffef")]
YOKE = [C("#4a1712"), C("#6f251c"), C("#93362a"), C("#b4503e")]
PALE = dict(lo=C("#9ba1a8"), base=C("#b8bdc3"), hi=C("#d3d7db"), hi2=C("#e8ebee"))
PLASMA = {
    1: [C("#3a1003"), C("#7a2406"), C("#b9460c"), C("#e87218"), C("#ffa443"), C("#ffd58e")],
    2: [C("#6a2006"), C("#c0520f"), C("#f5891f"), C("#ffc24e"), C("#ffe9a8"), C("#fffcee")],
    3: [C("#2a1258"), C("#5a2cb6"), C("#9160f2"), C("#c6a6ff"), C("#ece2ff"), C("#ffffff")],
}
HUD = [C("#04161a"), C("#0a2d33"), C("#12515a"), C("#1f8794"), C("#46c6d4"), C("#a8f2fa"), C("#eefdff")]

IDS = ("photovoltaic_panel", "capacitor_bank", "fusion_core", "field_coil", "quantum_processor",
       "quantum_link", "particle_collider", "beam_pipe", "field_generator", "ar_controller",
       "deuterium_cell", "entangled_crystal", "exotic_matter", "ar_lens")

FACINGS = (("north", 0), ("east", 90), ("south", 180), ("west", 270))

def raised(c, x1, y1, x2, y2, base, hi, lo, seed=None, amp=2):
    c.fill(x1, y1, x2, y2, base)
    if seed is not None:
        c.noise(x1, y1, x2, y2, amp, seed)
    c.hline(x1, x2, y1, hi)
    c.vline(x1, y1, y2, hi)
    c.hline(x1 + 1, x2, y2, lo)
    c.vline(x2, y1 + 1, y2, lo)


def sunken(c, x1, y1, x2, y2, floor, shadow, lit):
    c.fill(x1, y1, x2, y2, floor)
    c.hline(x1, x2, y1, shadow)
    c.vline(x1, y1, y2, shadow)
    c.hline(x1 + 1, x2, y2, lit)
    c.vline(x2, y1 + 1, y2, lit)


def outline(c, hi=None, lo=None):
    c.hline(0, 15, 0, hi or G["edge_hi"])
    c.vline(0, 0, 15, hi or G["edge_hi"])
    c.hline(1, 15, 15, lo or G["edge_lo"])
    c.vline(15, 1, 15, lo or G["edge_lo"])


def plate(base, hi, lo, seed, edge=True):
    c = Canvas(16, 16, base)
    c.noise(1, 1, 14, 14, 2, seed)
    c.hline(1, 14, 1, hi)
    c.vline(1, 1, 14, hi)
    c.hline(2, 14, 14, lo)
    c.vline(14, 2, 14, lo)
    if edge:
        outline(c)
    return c


def rivet(c, x, y, head, shade):
    c.set(x, y, head)
    c.set(x + 1, y + 1, shade)


def disc(cx, cy, r, x1=0, y1=0, x2=15, y2=15):
    return [(x, y) for y in range(y1, y2 + 1) for x in range(x1, x2 + 1)
            if (x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= r * r]


def ring_of(pts):
    s = set(pts)
    lit, shade = [], []
    for x, y in pts:
        if (x - 1, y) not in s or (x, y - 1) not in s:
            lit.append((x, y))
        elif (x + 1, y) not in s or (x, y + 1) not in s:
            shade.append((x, y))
    return lit, shade


def ramp_at(ramp, v):
    return ramp[max(0, min(len(ramp) - 1, int(v * len(ramp))))]


def glint(c, pts, k=0.35, to=C("#ffffff")):
    for x, y in pts:
        p = c.get(x, y)
        if p[3]:
            c.set(x, y, mix(p, to, k))


def grid(rows, pal, w=16, h=16):
    c = Canvas(w, h)
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                c.set(x, y, pal[ch])
    return c


def sprite_outline(c, col):
    src = c.copy()
    for y in range(c.h):
        for x in range(c.w):
            if src.get(x, y)[3]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if src.inside(x + dx, y + dy) and src.get(x + dx, y + dy)[3] == 255:
                    c.set(x, y, col)
                    break
    return c

SIDES = {
    "north": ("north", "south", "west", "east"),
    "south": ("south", "north", "east", "west"),
    "west": ("west", "east", "south", "north"),
    "east": ("east", "west", "north", "south"),
}


def sbox(side, u1, u2, y1, y2, d1, d2):
    if side == "north":
        return [16 - u2, y1, d1], [16 - u1, y2, d2]
    if side == "south":
        return [u1, y1, 16 - d2], [u2, y2, 16 - d1]
    if side == "west":
        return [d1, y1, u1], [d2, y2, u2]
    return [16 - d2, y1, 16 - u2], [16 - d1, y2, 16 - u1]


def holed_slab(side, hole, depth, tex, wall, ends=None, span=(0, 16), top="top", bottom="bottom", name="frame"):
    o, _, pu, mu = SIDES[side]
    u1, u2, y1, y2 = hole
    lo, hi = span
    end_lo, end_hi = ends if isinstance(ends, tuple) else (ends, ends)
    pieces = [(lo, u1, 0, 16, pu), (u2, hi, 0, 16, mu), (u1, u2, y2, 16, "down"), (u1, u2, 0, y1, "up")]
    els = []
    for a, b, c, d, wall_dir in pieces:
        if a >= b or c >= d:
            continue
        frm, to = sbox(side, a, b, c, d, 0, depth)
        faces = {o: F(tex, cull=o), wall_dir: F(wall[0], wall[1], cull=o)}
        if d >= 16 and wall_dir != "up":
            faces["up"] = F(top, cull="up")
        if c <= 0 and wall_dir != "down":
            faces["down"] = F(bottom, cull="down")
        if a <= 0 and end_lo is not None:
            faces[mu] = F(end_lo, cull=mu)
        if b >= 16 and end_hi is not None:
            faces[pu] = F(end_hi, cull=pu)
        els.append(Element(frm, to, faces, name=name))
    return els


def round_corners(side, hole, depth, tex, wall):
    o, _, pu, mu = SIDES[side]
    u1, u2, y1, y2 = hole
    els = []
    for left in (True, False):
        for top in (True, False):
            ua, ub = (u1, u1 + 3) if left else (u2 - 3, u2)
            uc, ud = (u1, u1 + 1) if left else (u2 - 1, u2)
            ya, yb = (y2 - 1, y2) if top else (y1, y1 + 1)
            yc, yd = (y2 - 3, y2 - 1) if top else (y1 + 1, y1 + 3)
            for (a, b, c, d) in ((ua, ub, ya, yb), (uc, ud, yc, yd)):
                frm, to = sbox(side, a, b, c, d, 0, depth)
                faces = {o: F(tex, cull=o),
                         (pu if left else mu): F(wall[0], wall[1], cull=o),
                         ("down" if top else "up"): F(wall[0], wall[1], cull=o)}
                els.append(Element(frm, to, faces, name="porthole_corner"))
    return els


def hole_plane(side, hole, depth, tex, glow=False, name="window"):
    u1, u2, y1, y2 = hole
    frm, to = sbox(side, u1, u2, y1, y2, depth, depth)
    o = SIDES[side][0]
    return Element(frm, to, {o: F(tex, cull=o, glow=glow)}, name=name)


def octagon(x1, x2, y1, y2, z1, z2, faces_fn, name, step=1):
    return [
        Element([x1, y1, z1 + step], [x2, y2, z2 - step], faces_fn(), name=name),
        Element([x1 + step, y1, z1], [x2 - step, y2, z2], faces_fn(), name=name),
    ]


def set_glow(els, tex):
    for e in els:
        for f in e.faces.values():
            if f.tex == tex:
                f.glow = True
    return els


def block_model(A, path, els, textures, emissive=None, disp=None):
    A.model(TARGET, Model("block/" + path, els, textures, parent="block/block",
                          disp=disp or mc.display(), emissive=emissive))
    return NS + "block/" + path


def item_from_block(A, name, model):
    A.model(TARGET, Model("item/" + name, parent=model))


def facing_variants(models_by_state):
    v = []
    for facing, y in FACINGS:
        for props, model in models_by_state:
            p = dict(props)
            p["facing"] = facing
            v.append((p, model, 0, y))
    return mc.variants_blockstate(v)


def on_off_variants(prop, off, on):
    return mc.variants_blockstate([({prop: "false"}, off, 0, 0), ({prop: "true"}, on, 0, 0)])


def tex_name(name):
    return NS + "block/" + name

PV_GUI = {"rotation": [30, 225, 0], "translation": [0, 2.5, 0], "scale": [0.625, 0.625, 0.625]}
PV_GAP = C("#6f80a3")
ALU = dict(top=C("#c4c9ce"), side=C("#b3b9bf"), mid=C("#9ca2a8"), lo=C("#80868c"), wall=C("#8d9399"))


def pv_top():
    c = Canvas(16, 16, ALU["lo"])
    c.fill(1, 1, 14, 14, PV_GAP)
    for y0 in (1, 6, 11):
        for x0 in (1, 6, 11):
            c.fill(x0, y0, x0 + 3, y0 + 3, SB[2])
            c.hline(x0, x0 + 3, y0, SB[3])
            c.vline(x0, y0 + 1, y0 + 3, C("#1b3373"))
            c.set(x0 + 3, y0 + 3, SB[1])
            c.set(x0 + 3, y0, mix(SB[3], PV_GAP, 0.45))
            c.set(x0, y0 + 3, mix(SB[2], PV_GAP, 0.45))
    for y in range(1, 15):
        for x in range(1, 15):
            d = x + y
            if d in (7, 8):
                glint(c, [(x, y)], 0.28, SB[6])
            elif d == 9:
                glint(c, [(x, y)], 0.12, SB[6])
            elif d == 12:
                glint(c, [(x, y)], 0.16, SB[6])
    return c


def pv_side():
    c = Canvas(16, 16, ST["base"])
    c.hline(0, 15, 0, ALU["side"])
    c.hline(0, 15, 1, ALU["mid"])
    c.hline(0, 15, 2, ALU["lo"])
    c.set(15, 1, ALU["lo"])
    c.set(15, 2, C("#686e74"))
    for y in range(4, 7):
        c.set(0, y, ST["hi"])
        c.set(1, y, ST["base"])
    c.set(0, 6, ST["mid"])
    c.set(1, 6, ST["lo"])
    c.hline(2, 7, 4, ST["hi"])
    c.hline(2, 7, 5, ST["mid"])
    c.set(7, 5, ST["base"])
    c.set(4, 5, CU[3])
    c.set(5, 5, CU[2])
    c.points([(0, 8)], ALU["top"])
    c.points([(1, 8)], ALU["wall"])
    c.points([(2, 8)], ST["dk"])
    return c


def pv_bottom():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 803)
    for y in (3, 12):
        c.hline(1, 14, y, ST["hi"])
        c.hline(1, 14, y + 1, ST["lo"])
    c.fill(6, 7, 9, 8, C("#c9ccd0"))
    c.hline(7, 9, 8, C("#a8acb1"))
    c.set(6, 7, C("#e2e4e6"))
    outline(c, ALU["lo"], C("#686e74"))
    return c


def pv_elements():
    S = "side"
    rim_top, rim_wall, foot = swatch(0, 8), swatch(1, 8), swatch(2, 8)
    els = [Element([0, 3, 0], [16, 5, 16], {
        "up": F("top"), "down": F("bottom"),
        "north": F(S, region=(0, 1), cull="north"), "south": F(S, region=(0, 1), cull="south"),
        "west": F(S, region=(0, 1), cull="west"), "east": F(S, region=(0, 1), cull="east"),
    }, name="panel")]
    for frm, to, inner in (([0, 5, 0], [16, 6, 1], "south"), ([0, 5, 15], [16, 6, 16], "north"),
                           ([0, 5, 1], [1, 6, 15], "east"), ([15, 5, 1], [16, 6, 15], "west")):
        faces = {"up": F(S, rim_top), inner: F(S, rim_wall)}
        for d in ("north", "south", "west", "east"):
            if d != inner and mc.on_boundary(d, frm, to):
                faces[d] = F(S, region=(0, 0), cull=d)
        els.append(Element(frm, to, faces, name="rim"))
    for x, z in ((1, 1), (13, 1), (1, 13), (13, 13)):
        faces = {d: F(S, region=(0, 4)) for d in ("north", "south", "west", "east")}
        faces["down"] = F(S, foot, cull="down")
        els.append(Element([x, 0, z], [x + 2, 3, z + 2], faces, name="leg"))
    faces = {d: F(S, region=(2, 4)) for d in ("north", "south", "west", "east")}
    faces["down"] = F(S, foot)
    els.append(Element([5, 1, 5], [11, 3, 11], faces, name="junction_box"))
    return els


def build_photovoltaic(A):
    A.tex(TARGET, "block/photovoltaic_panel", pv_top())
    A.tex(TARGET, "block/photovoltaic_panel_side", pv_side())
    A.tex(TARGET, "block/photovoltaic_panel_bottom", pv_bottom())
    tex = {"particle": tex_name("photovoltaic_panel"), "top": tex_name("photovoltaic_panel"),
           "side": tex_name("photovoltaic_panel_side"), "bottom": tex_name("photovoltaic_panel_bottom")}
    m = block_model(A, "photovoltaic_panel", pv_elements(), tex, disp=mc.display(gui=PV_GUI))
    A.blockstate(TARGET, "photovoltaic_panel", {"variants": {"": {"model": m}}})
    item_from_block(A, "photovoltaic_panel", m)
    A.preview("new_photovoltaic_panel", [{"model": m}])

def cap_front():
    c = plate(G["up"], G["up_hi"], G["up_lo"], 811)
    c.fill(4, 1, 11, 13, GR[1])
    c.hline(4, 11, 1, GR[0])
    c.vline(4, 1, 13, GR[0])
    c.hline(5, 11, 13, GR[3])
    c.vline(11, 2, 13, GR[3])
    c.fill(5, 2, 10, 12, GR[0])
    c.vline(2, 2, 13, G["up_lo"])
    c.vline(1, 2, 13, G["up_hi"])
    c.vline(13, 2, 13, G["up_lo"])
    c.vline(14, 2, 13, G["up_lo"])
    for x in (2, 13):
        rivet(c, x, 3, G["lo_hi"], G["edge"])
        rivet(c, x, 11, G["lo_hi"], G["edge"])
    for y in (3, 6, 9, 12):
        c.set(3, y, G["edge"])
        c.set(12, y, G["edge"])
    c.hline(6, 9, 14, G["lo"])
    c.set(7, 7, GR[2])
    outline(c)
    return c


def cap_side():
    c = plate(G["up"], G["up_hi"], G["up_lo"], 813, edge=False)
    sunken(c, 2, 2, 13, 13, GR[0], C("#0f1113"), G["up_hi"])
    for x0 in (3, 7, 11):
        for i, col in enumerate((SB[4], SB[3], SB[2])):
            c.vline(x0 + i, 4, 12, col)
        for y in range(5, 12, 2):
            c.set(x0 + 2, y, C("#7f8faa"))
        c.hline(x0, x0 + 2, 3, METAL["hi"])
        c.set(x0 + 2, 3, METAL["lo"])
        c.set(x0 + 1, 4, C("#3d5a8f"))
    c.hline(3, 13, 12, C("#0b1020"))
    outline(c)
    return c


CAP_TOP = [
    "................",
    "................",
    "................",
    "...rrrr...kkkk..",
    "..rBBbbr.kBBbbk.",
    "..rBhbbr.kBhbbk.",
    "..rbbnbR.kbbnbK.",
    "..rbbbcR.kbbbcK.",
    "...RRRR...KKKK..",
    "................",
    "................",
    "...vvvvvvvvvv...",
    "...wwwwwwwwww...",
    "................",
    "................",
    "................",
]


def cap_top():
    c = plate(G["up"], G["up_hi"], G["up_lo"], 815, edge=False)
    pal = {"r": C("#c0392f"), "R": C("#86221c"), "k": C("#3a3d40"), "K": C("#1f2123"),
           "B": C("#f3d98e"), "b": C("#d1a64a"), "h": C("#fff4cf"), "n": C("#5a4214"), "c": C("#a37a2a"),
           "v": G["edge"], "w": G["up_hi"]}
    c.blit(grid(CAP_TOP, pal), 0, 0)
    for x in range(3, 13, 2):
        c.set(x, 11, G["up_lo"])
    outline(c)
    return c


def cap_bottom():
    c = plate(G["up"], G["up_hi"], G["up_lo"], 817, edge=False)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        c.fill(x, y, x + 1, y + 1, G["edge"])
    outline(c)
    return c


def cap_cell(lit, k=0):
    c = Canvas(16, 16, CY[3] if lit else C("#141d1f"))
    if not lit:
        c.hline(0, 5, 0, C("#1d2a2d"))
        c.hline(0, 5, 1, C("#141d1f"))
        c.set(0, 0, C("#2a3b3f"))
        c.points([(0, 2)], C("#182325"))
        c.points([(1, 2)], C("#0f1517"))
        return c
    c.hline(0, 5, 0, CY[4])
    c.hline(0, 5, 1, CY[3])
    c.set(0, 0, CY[5])
    c.set(5, 1, CY[2])
    if k < 6:
        c.set(k, 0, C("#f4ffff"))
        c.set(k, 1, CY[4])
    c.points([(0, 2)], CY[3])
    c.points([(1, 2)], CY[2])
    return c


def cap_gauge():
    c = Canvas(16, 16, GR[0])
    for y in (4, 7, 10):
        c.hline(5, 10, y, C("#0b0d0f"))
    c.vline(5, 2, 12, C("#121416"))
    return c


def cap_elements(charge):
    n = "north"
    els = [Element([0, 0, 1], [16, 16, 16], {
        "up": F("top", cull="up"), "down": F("bottom", cull="down"),
        "south": F("side", cull="south"), "west": F("side", cull="west"), "east": F("side", cull="east"),
    }, name="case")]
    hole = (5, 11, 3, 14)
    els += holed_slab(n, hole, 1, "front", ("front", swatch(7, 7)), ends="side")
    els.append(hole_plane(n, hole, 1, "gauge", name="gauge"))
    for i in range(4):
        y0 = 3 + 3 * i
        t = "lit" if i < charge else "cell"
        g = i < charge
        els.append(Element([5, y0, 0.5], [11, y0 + 2, 1], {
            "north": F(t, [0, 0, 6, 2], cull=n, glow=g),
            "up": F(t, swatch(0, 2), cull=n, glow=g), "down": F(t, swatch(1, 2), cull=n, glow=g),
        }, name="cell_%d" % i))
    return els


def build_capacitor(A):
    A.tex(TARGET, "block/capacitor_bank_front", cap_front())
    A.tex(TARGET, "block/capacitor_bank_side", cap_side())
    A.tex(TARGET, "block/capacitor_bank_top", cap_top())
    A.tex(TARGET, "block/capacitor_bank_bottom", cap_bottom())
    A.tex(TARGET, "block/capacitor_bank_gauge", cap_gauge())
    A.tex(TARGET, "block/capacitor_bank_cell", cap_cell(False))
    A.tex(TARGET, "block/capacitor_bank_cell_lit", [cap_cell(True, k) for k in range(12)], frametime=2,
          preview_frame=8)
    tex = {"particle": tex_name("capacitor_bank_side"), "front": tex_name("capacitor_bank_front"),
           "side": tex_name("capacitor_bank_side"), "top": tex_name("capacitor_bank_top"),
           "bottom": tex_name("capacitor_bank_bottom"), "gauge": tex_name("capacitor_bank_gauge"),
           "cell": tex_name("capacitor_bank_cell"), "lit": tex_name("capacitor_bank_cell_lit")}
    models = []
    for charge in range(5):
        path = "capacitor_bank" if charge == 0 else "capacitor_bank_charge_%d" % charge
        m = block_model(A, path, cap_elements(charge), tex, emissive="lit" if charge else None)
        models.append(({"charge": str(charge)}, m))
    A.blockstate(TARGET, "capacitor_bank", facing_variants(models))
    item_from_block(A, "capacitor_bank", models[0][1])
    A.preview("new_capacitor_bank", [{"model": models[0][1]}])
    A.preview("new_capacitor_bank_charge_2", [{"model": models[2][1]}], frame=8)
    A.preview("new_capacitor_bank_charge_4", [{"model": models[4][1]}], frame=2)

FUSION_HOLE = (3, 13, 3, 13)
PORT = set(disc(8, 8, 5.05, 3, 3, 12, 12))


def fusion_side():
    c = plate(ST["base"], ST["hi"], ST["lo"], 821, edge=False)
    ring = [(x, y) for y in range(2, 14) for x in range(2, 14) if (x, y) not in PORT and any(
        (x + dx, y + dy) in PORT for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1), (1, -1), (-1, 1)))]
    for x, y in ring:
        lightside = (x + 0.5 - 8) + (y + 0.5 - 8) < 0
        c.set(x, y, CU[4] if lightside else CU[2])
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        c.set(x, y, CU[3])
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        rivet(c, x, y, ST["hi2"], ST["dk"])
    for p in PORT:
        c.set(*p, ST["dk"])
    c.set(7, 7, ST["mid"])
    outline(c)
    return c


def fusion_top():
    c = plate(ST["base"], ST["hi"], ST["lo"], 823, edge=False)
    ring = [p for p in disc(8, 8, 6.0) if p not in set(disc(8, 8, 4.3))]
    for x, y in ring:
        a = math.atan2(y + 0.5 - 8, x + 0.5 - 8)
        lit = math.cos(a + 3 * math.pi / 4)
        c.set(x, y, CU[5] if lit > 0.75 else CU[4] if lit > 0.1 else CU[3] if lit > -0.6 else CU[2])
    for p in disc(8, 8, 4.3):
        c.set(*p, ST["lo"])
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        c.set(x, y, ST["dk"])
    c.fill(7, 7, 8, 8, METAL["base"])
    c.set(7, 7, METAL["hi"])
    c.set(8, 8, METAL["lo"])
    for x, y in ((6, 6), (9, 6), (6, 9), (9, 9)):
        c.set(x, y, ST["mid"])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(c, x, y, ST["hi2"], ST["dk"])
    outline(c)
    return c


def fusion_bottom():
    c = plate(ST["base"], ST["hi"], ST["lo"], 825, edge=False)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        c.fill(x, y, x + 1, y + 1, ST["dk"])
    outline(c)
    return c


def fusion_window_cold():
    c = Canvas(16, 16, ST["dk"])
    for x, y in PORT:
        r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
        c.set(x, y, C("#0d1114") if r < 4.0 else C("#151b20"))
    for x, y in ((5, 5), (6, 4), (4, 6), (5, 6), (6, 5)):
        c.set(x, y, C("#29323a"))
    c.set(5, 4, C("#3c4852"))
    c.set(10, 10, C("#1e252b"))
    return c


def plasma_frame(level, k, n=8):
    ramp = PLASMA[level]
    c = Canvas(16, 16, ST["dk"])
    phase = 2 * math.pi * k / n
    for x, y in PORT:
        dx, dy = x + 0.5 - 8, y + 0.5 - 8
        r = math.hypot(dx, dy)
        th = math.atan2(dy, dx)
        arm = max(0.0, math.cos(2 * (th - phase) + r * 0.9)) ** 2
        v = 0.92 - r / 6.2 + 0.30 * arm * min(1.0, r / 2.5) + 0.06 * level
        if r < 1.3:
            v += 0.25
        if r > 4.2:
            v -= 0.22
        c.set(x, y, ramp_at(ramp, v))
    c.set(5, 4, mix(c.get(5, 4), C("#ffffff"), 0.55))
    c.set(4, 5, mix(c.get(4, 5), C("#ffffff"), 0.3))
    return c


def fusion_elements(plasma):
    els = [Element([2, 0, 2], [14, 16, 14], {"up": F("top", cull="up"), "down": F("bottom", cull="down")},
                   name="core")]
    for x, z in ((0, 0), (14, 0), (0, 14), (14, 14)):
        frm, to = [x, 0, z], [x + 2, 16, z + 2]
        faces = {"up": F("top", cull="up"), "down": F("bottom", cull="down")}
        for d in ("north", "south", "west", "east"):
            if mc.on_boundary(d, frm, to):
                faces[d] = F("side", cull=d)
        els.append(Element(frm, to, faces, name="post"))
    wall = ("side", swatch(7, 7))
    for side in ("north", "south", "west", "east"):
        els += holed_slab(side, FUSION_HOLE, 2, "side", wall, span=(2, 14))
        els += round_corners(side, FUSION_HOLE, 2, "side", wall)
        els.append(hole_plane(side, FUSION_HOLE, 2, "window", glow=plasma > 0))
    return els


def build_fusion(A):
    A.tex(TARGET, "block/fusion_core_side", fusion_side())
    A.tex(TARGET, "block/fusion_core_top", fusion_top())
    A.tex(TARGET, "block/fusion_core_bottom", fusion_bottom())
    A.tex(TARGET, "block/fusion_core_window", fusion_window_cold())
    for level in (1, 2, 3):
        A.tex(TARGET, "block/fusion_core_plasma_%d" % level, [plasma_frame(level, k) for k in range(8)],
              frametime=2)
    base = {"particle": tex_name("fusion_core_side"), "side": tex_name("fusion_core_side"),
            "top": tex_name("fusion_core_top"), "bottom": tex_name("fusion_core_bottom")}
    v = []
    for level in range(4):
        path = "fusion_core" if level == 0 else "fusion_core_plasma_%d" % level
        win = tex_name("fusion_core_window" if level == 0 else "fusion_core_plasma_%d" % level)
        m = block_model(A, path, fusion_elements(level), dict(base, window=win),
                        emissive="window" if level else None)
        v.append(({"plasma": str(level)}, m, 0, 0))
        A.preview("new_fusion_core" + ("" if level == 0 else "_plasma_%d" % level), [{"model": m}], frame=1)
    A.blockstate(TARGET, "fusion_core", mc.variants_blockstate(v))
    item_from_block(A, "fusion_core", v[0][1])

def coil_side():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 831)
    c.hline(0, 15, 1, ST["hi"])
    c.hline(0, 15, 2, ST["lo"])
    c.hline(0, 15, 13, ST["hi"])
    c.hline(0, 15, 14, ST["mid"])
    for y in range(3, 13):
        c.set(0, y, ST["mid"])
        c.set(1, y, ST["hi"])
        c.set(14, y, ST["hi"])
        c.set(15, y, ST["mid"])
    for x in (3, 7, 8, 12):
        c.set(x, 1, ST["hi2"])
        c.set(x, 14, ST["hi2"])
    outline(c)
    return c


def coil_top():
    c = plate(ST["base"], ST["hi"], ST["lo"], 833, edge=False)
    bore = set(disc(8, 8, 3.0))
    torus = [p for p in disc(8, 8, 6.2) if p not in bore]
    for x, y in torus:
        a = math.atan2(y + 0.5 - 8, x + 0.5 - 8)
        stripe = int((a + math.pi) / (2 * math.pi) * 24) % 2
        lit = math.cos(a + 3 * math.pi / 4)
        base = CU[4] if lit > 0.5 else CU[3] if lit > -0.4 else CU[2]
        c.set(x, y, base if stripe else mix(base, CU[1], 0.45))
    for p in bore:
        c.set(*p, ST["dk"])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(c, x, y, ST["hi2"], ST["dk"])
    outline(c)
    return c


def coil_bottom():
    return plate(ST["base"], ST["hi"], ST["lo"], 835)


WIRE = [C("#3e1607"), C("#6c2610"), C("#a4431b"), C("#cf6229"), C("#ee8c4d"), C("#ffc9a1")]


def windings(powered, k=0):
    across = {2: 3, 3: 4, 4: 5, 5: 5, 6: 4, 7: 4, 8: 4, 9: 4, 10: 3, 11: 3, 12: 3, 13: 2}
    c = Canvas(16, 16, WIRE[1])
    for y in range(3, 13):
        crest = (y - 3) % 2 == 0
        for x in range(16):
            i = across.get(x, 2)
            c.set(x, y, WIRE[i] if crest else WIRE[max(1, i - 2)])
    if powered:
        for n, y in enumerate(range(3, 13, 2)):
            for x in range(16):
                c.set(x, y + 1, mix(c.get(x, y + 1), C("#ff6a20"), 0.45))
            x0 = 3 + (k * 3 + n * 5) % 10
            c.set(x0, y + 1, C("#ffb46a"))
    c.points([(0, 0)], ST["dk"])
    c.points([(1, 0)], ST["lo"])
    return c


def coil_elements(powered):
    wall_dark, ledge = swatch(0, 0), swatch(1, 0)
    els = [
        Element([0, 13, 0], [16, 16, 16], {
            "up": F("top", cull="up"), "down": F("windings", ledge),
            "north": F("side", cull="north"), "south": F("side", cull="south"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
        }, name="top_plate"),
        Element([0, 0, 0], [16, 3, 16], {
            "down": F("bottom", cull="down"), "up": F("windings", ledge),
            "north": F("side", cull="north"), "south": F("side", cull="south"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
        }, name="bottom_plate"),
        Element([2, 3, 2], [14, 13, 14], {
            d: F("winding", glow=powered) for d in ("north", "south", "west", "east")
        }, name="windings"),
    ]
    for x, z in ((0, 0), (14, 0), (0, 14), (14, 14)):
        frm, to = [x, 3, z], [x + 2, 13, z + 2]
        faces = {}
        for d in ("north", "south", "west", "east"):
            faces[d] = F("side", cull=d) if mc.on_boundary(d, frm, to) else F("windings", wall_dark)
        els.append(Element(frm, to, faces, name="post"))
    return els


def build_coil(A):
    A.tex(TARGET, "block/field_coil_side", coil_side())
    A.tex(TARGET, "block/field_coil_top", coil_top())
    A.tex(TARGET, "block/field_coil_bottom", coil_bottom())
    A.tex(TARGET, "block/field_coil_windings", windings(False))
    A.tex(TARGET, "block/field_coil_windings_powered", [windings(True, k) for k in range(4)], frametime=3)
    base = {"particle": tex_name("field_coil_side"), "side": tex_name("field_coil_side"),
            "top": tex_name("field_coil_top"), "bottom": tex_name("field_coil_bottom"),
            "windings": tex_name("field_coil_windings")}
    off = block_model(A, "field_coil", coil_elements(False), dict(base, winding=tex_name("field_coil_windings")))
    on = block_model(A, "field_coil_powered", coil_elements(True),
                     dict(base, winding=tex_name("field_coil_windings_powered")), emissive="winding")
    A.blockstate(TARGET, "field_coil", on_off_variants("powered", off, on))
    item_from_block(A, "field_coil", off)
    A.preview("new_field_coil", [{"model": off}])
    A.preview("new_field_coil_powered", [{"model": on}], frame=1)

QP_C = 8


def qp_side():
    c = Canvas(16, 16, PALE["base"])
    c.noise(0, 0, 15, 15, 2, 841)
    c.hline(0, 15, 0, PALE["hi2"])
    c.hline(0, 15, 1, PALE["base"])
    c.hline(0, 15, 14, PALE["hi"])
    c.hline(0, 15, 15, PALE["lo"])
    for y in range(2, 14):
        c.set(0, y, PALE["hi2"])
        c.set(1, y, PALE["lo"])
        c.set(14, y, PALE["hi"])
        c.set(15, y, PALE["lo"])
    c.hline(2, 13, 1, GOLD["lo"])
    c.hline(2, 13, 14, GOLD["base"])
    c.fill(2, 2, 13, 13, GR[1])
    for i, col in enumerate((PALE["lo"], C("#d2ecf6"), C("#93b6c6"), GR[1])):
        c.set(4 + i, 4, col)
    outline(c)
    return c


def qp_top():
    c = plate(PALE["base"], PALE["hi2"], PALE["lo"], 843, edge=False)
    port = disc(8, 8, 3.6)
    for p in port:
        c.set(*p, GOLD["base"])
    lit, shade = ring_of(port)
    for p in lit:
        c.set(*p, GOLD["hi"])
    for p in shade:
        c.set(*p, GOLD["dk"])
    for p in disc(8, 8, 1.6):
        c.set(*p, GR[1])
    c.set(7, 7, GR[3])
    outline(c)
    return c


def qp_bottom():
    c = plate(PALE["lo"], PALE["base"], C("#868c93"), 849, edge=False)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        c.fill(x, y, x + 1, y + 1, ST["base"])
    outline(c)
    return c


def qp_floor(on, k=0):
    c = Canvas(16, 16, GR[1])
    for y in range(16):
        for x in range(16):
            r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if on:
                c.set(x, y, mix(IB[4], IB[1], min(1.0, r / 7.5) ** 0.8))
            else:
                c.set(x, y, mix(GR[2], GR[0], min(1.0, r / 8.0)))
    ring = disc(8, 8, 3.2)
    rim = [p for p in ring if p not in set(disc(8, 8, 2.2))]
    for p in rim:
        c.set(*p, IB[5] if on and (p[0] + p[1] + k) % 3 == 0 else (IB[4] if on else GR[3]))
    c.frame(0, 0, 15, 15, PALE["lo"])
    if on:
        c.fill(0, 0, 1, 1, IB[4])
        c.set(0, 0, IB[6] if k % 2 else IB[5])
        c.set(1, 1, IB[3])
    else:
        c.fill(0, 0, 1, 1, CU[2])
        c.set(0, 0, CU[3])
        c.set(1, 1, CU[1])
    return c


def qp_gold():
    c = Canvas(16, 16, GOLD["base"])
    for y in range(15):
        for x in range(16):
            r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            c.set(x, y, GOLD["hi"] if int(r) % 2 == 0 and r > 1.5 else GOLD["base"])
    for p in disc(8, 8, 1.2):
        c.set(*p, GOLD["lo"])
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10), (7, 7), (8, 8)):
        c.set(x, y, GOLD["dk"])
    for i, col in enumerate((GOLD["hi"], GOLD["base"], GOLD["lo"], GOLD["dk"], METAL["hi"], METAL["base"],
                             METAL["lo"], CU[3], CU[2])):
        c.set(i, 15, col)
    return c


def qp_can():
    c = Canvas(16, 16, PALE["hi"])
    for x in range(16):
        col = PALE["hi2"] if x in (6, 7) else PALE["hi"] if x < 9 else PALE["base"] if x < 11 else PALE["lo"]
        c.vline(x, 0, 15, col)
    c.hline(0, 15, 4, PALE["lo"])
    return c


def glints(side, depth=0.5):
    o = SIDES[side][0]
    axis = "z" if side in ("north", "south") else "x"
    angle = 45 if side in ("north", "west") else -45
    els = []
    for (u1, u2, y1, y2), sw in (((4.7, 5.3, 8.5, 13.5), swatch(5, 4)), ((3.3, 3.7, 10.5, 13.0), swatch(6, 4))):
        frm, to = sbox(side, u1, u2, y1, y2, depth, depth)
        centre = [(frm[i] + to[i]) / 2 for i in range(3)]
        els.append(Element(frm, to, {o: F("side", sw)}, name="glint",
                           rotation={"origin": centre, "axis": axis, "angle": angle}))
    return els


def qp_elements(on):
    els = [
        Element([0, 0, 0], [16, 2, 16], {
            "up": F("floor", glow=on), "down": F("bottom", cull="down"),
            "north": F("side", cull="north"), "south": F("side", cull="south"),
            "west": F("side", cull="west"), "east": F("side", cull="east")}, name="base"),
        Element([0, 14, 0], [16, 16, 16], {
            "up": F("top", cull="up"), "down": F("side", swatch(7, 4)),
            "north": F("side", cull="north"), "south": F("side", cull="south"),
            "west": F("side", cull="west"), "east": F("side", cull="east")}, name="cap"),
    ]
    for x, z in ((0, 0), (14, 0), (0, 14), (14, 14)):
        frm, to = [x, 2, z], [x + 2, 14, z + 2]
        faces = {}
        for d in ("north", "south", "west", "east"):
            faces[d] = F("side", cull=d) if mc.on_boundary(d, frm, to) else F("side", swatch(4, 4))
        els.append(Element(frm, to, faces, name="post"))
    g = {name: swatch(i, 15) for i, name in enumerate(("gold_hi", "gold", "gold_lo", "gold_dk", "steel_hi", "steel",
                                                       "steel_lo", "cu", "cu_lo"))}

    def stage():
        return {"up": F("gold"), "down": F("gold", g["gold_dk"]), "north": F("gold", g["gold_hi"]),
                "south": F("gold", g["gold_lo"]), "west": F("gold", g["gold"]), "east": F("gold", g["gold_lo"])}

    def can():
        return {"north": F("can"), "south": F("can"), "west": F("can"), "east": F("can"),
                "down": F("gold", g["steel_lo"])}

    c = QP_C
    els += octagon(5, 11, 11, 14, c - 3, c + 3, can, "can")
    els += octagon(3, 13, 10, 11, c - 5, c + 5, stage, "stage_1")
    els += octagon(4, 12, 7, 8, c - 4, c + 4, stage, "stage_2")
    els += octagon(5, 11, 4, 5, c - 3, c + 3, stage, "stage_3")

    def rod(x, z, y1, y2, tone):
        lo = g["steel_lo"] if tone == "steel" else g["cu_lo"]
        return Element([x, y1, z], [x + 1, y2, z + 1], {
            "north": F("gold", g[tone]), "west": F("gold", g[tone]), "east": F("gold", lo), "south": F("gold", lo)},
            name="rod")

    for x, z in ((5, 5), (10, 5), (5, 10), (10, 10)):
        els.append(rod(x, z, 8, 10, "steel"))
    for x, z in ((7, 7), (8, 8)):
        els.append(rod(x, z, 5, 7, "steel"))
    for x, z in ((8, 4), (7, 11)):
        els.append(rod(x, z, 8, 10, "cu"))
    els.append(Element([7, 2.5, 7], [9, 4, 9], {
        d: F("floor", [0, 0, 2, 2], glow=on) for d in ("north", "south", "west", "east", "down")}, name="qubits"))
    for side in ("north", "south", "west", "east"):
        els += glints(side)
    return els


def build_processor(A):
    A.tex(TARGET, "block/quantum_processor_side", qp_side())
    A.tex(TARGET, "block/quantum_processor_top", qp_top())
    A.tex(TARGET, "block/quantum_processor_bottom", qp_bottom())
    A.tex(TARGET, "block/quantum_processor_floor", qp_floor(False))
    A.tex(TARGET, "block/quantum_processor_floor_on", [qp_floor(True, k) for k in range(3)], frametime=6)
    A.tex(TARGET, "block/quantum_processor_stages", qp_gold())
    A.tex(TARGET, "block/quantum_processor_can", qp_can())
    base = {"particle": tex_name("quantum_processor_side"), "side": tex_name("quantum_processor_side"),
            "top": tex_name("quantum_processor_top"), "bottom": tex_name("quantum_processor_bottom"),
            "gold": tex_name("quantum_processor_stages"), "can": tex_name("quantum_processor_can")}
    off = block_model(A, "quantum_processor", qp_elements(False), dict(base, floor=tex_name("quantum_processor_floor")))
    on = block_model(A, "quantum_processor_on", qp_elements(True),
                     dict(base, floor=tex_name("quantum_processor_floor_on")), emissive="floor")
    A.blockstate(TARGET, "quantum_processor", on_off_variants("on", off, on))
    item_from_block(A, "quantum_processor", off)
    A.preview("new_quantum_processor", [{"model": off}])
    A.preview("new_quantum_processor_on", [{"model": on}], frame=1)

def ql_side():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 851)
    c.hline(0, 15, 13, ST["hi"])
    c.hline(0, 15, 15, ST["lo"])
    c.hline(0, 15, 11, GOLD["hi"])
    c.hline(0, 15, 12, GOLD["lo"])
    for x in range(1, 16, 3):
        c.set(x, 12, GOLD["dk"])
    c.hline(0, 15, 8, ST["hi"])
    c.hline(0, 15, 9, ST["mid"])
    c.hline(0, 15, 10, ST["base"])
    for x in (5, 10):
        c.set(x, 9, VI[3])
    for i, col in enumerate((GOLD["hi"], GOLD["base"], GOLD["lo"])):
        c.set(i, 0, col)
    return c


def ql_top():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 853)
    c.frame(0, 0, 15, 15, G["edge_hi"])
    c.hline(1, 15, 15, G["edge_lo"])
    c.vline(15, 1, 15, G["edge_lo"])
    c.hline(1, 14, 1, ST["hi"])
    c.vline(1, 1, 14, ST["hi"])
    c.frame(2, 2, 13, 13, GOLD["hi"])
    c.frame(3, 3, 12, 12, GOLD["base"])
    c.hline(3, 13, 13, GOLD["lo"])
    c.vline(13, 3, 13, GOLD["lo"])
    c.fill(4, 4, 11, 11, ST["mid"])
    for p in disc(8, 8, 2.3):
        c.set(*p, ST["dk"])
    for p in disc(8, 8, 1.1):
        c.set(*p, VI[2])
    c.set(7, 7, VI[3])
    return c


def ql_bottom():
    return plate(ST["base"], ST["hi"], ST["lo"], 855)


def ql_crystal(linked, k=0):
    ramp = VI[3:] if linked else [C("#2e1f45"), C("#3d2a5c"), C("#4f3875"), C("#6a5290")]
    c = Canvas(16, 16, ramp[1])
    for y in range(16):
        for x in range(16):
            c.set(x, y, ramp_at(ramp, 1 - (x * 0.5 + y) / 22.0))
    for y in range(16):
        x = (y * 2 + 3) % 16
        c.set(x, y, mix(c.get(x, y), ramp[-1], 0.45))
    if linked:
        for sp in ([(7, 4), (9, 9)], [(8, 6), (6, 11)], [(9, 8), (7, 3)], [(6, 10), (8, 5)])[k % 4]:
            c.set(*sp, C("#ffffff"))
    return c


def ql_elements(linked):
    gold_hi, gold, gold_lo = swatch(0, 0), swatch(1, 0), swatch(2, 0)
    els = [
        Element([0, 0, 0], [16, 3, 16], {
            "up": F("top"), "down": F("bottom", cull="down"),
            "north": F("side", cull="north"), "south": F("side", cull="south"),
            "west": F("side", cull="west"), "east": F("side", cull="east")}, name="plinth"),
        Element([2, 3, 2], [14, 5, 14], {
            "up": F("top"), "north": F("side"), "south": F("side"), "west": F("side"), "east": F("side")},
            name="step"),
        Element([4, 5, 4], [12, 8, 12], {
            "up": F("top"), "north": F("side"), "south": F("side"), "west": F("side"), "east": F("side")},
            name="column"),
    ]
    claw = lambda: {"up": F("side", gold_hi), "north": F("side", gold), "west": F("side", gold),
                    "south": F("side", gold_lo), "east": F("side", gold_lo), "down": F("side", gold_lo)}
    for x, z in ((4, 4), (11, 4), (4, 11), (11, 11)):
        dx = 1 if x == 4 else -1
        dz = 1 if z == 4 else -1
        els.append(Element([x, 8, z], [x + 1, 11, z + 1], claw(), name="claw"))
        els.append(Element([x + dx, 10, z + dz], [x + dx + 1, 11, z + dz + 1], claw(), name="claw_tip"))
    for frm, to, name in (([7, 8, 7], [9, 15, 9], "spine"), ([6, 10, 7], [10, 13, 9], "girdle_x"),
                          ([7, 10, 6], [9, 13, 10], "girdle_z")):
        els.append(Element(frm, to, {d: F("crystal", glow=linked) for d in DIRS}, name=name))
    return els


def build_link(A):
    A.tex(TARGET, "block/quantum_link_side", ql_side())
    A.tex(TARGET, "block/quantum_link_top", ql_top())
    A.tex(TARGET, "block/quantum_link_bottom", ql_bottom())
    A.tex(TARGET, "block/quantum_link_crystal", ql_crystal(False))
    A.tex(TARGET, "block/quantum_link_crystal_linked", [ql_crystal(True, k) for k in range(4)], frametime=5)
    base = {"particle": tex_name("quantum_link_side"), "side": tex_name("quantum_link_side"),
            "top": tex_name("quantum_link_top"), "bottom": tex_name("quantum_link_bottom")}
    off = block_model(A, "quantum_link", ql_elements(False), dict(base, crystal=tex_name("quantum_link_crystal")))
    on = block_model(A, "quantum_link_linked", ql_elements(True),
                     dict(base, crystal=tex_name("quantum_link_crystal_linked")), emissive="crystal")
    A.blockstate(TARGET, "quantum_link", on_off_variants("linked", off, on))
    item_from_block(A, "quantum_link", off)
    A.preview("new_quantum_link", [{"model": off}])
    A.preview("new_quantum_link_linked", [{"model": on}], frame=1)

PC_HOLE = (5, 11, 5, 11)


def pc_front():
    c = plate(ST["base"], ST["hi"], ST["lo"], 861, edge=False)
    for y in range(2, 14):
        for x in range(2, 14):
            dx, dy = x + 0.5 - 8, y + 0.5 - 8
            r = max(abs(dx), abs(dy), (abs(dx) + abs(dy)) * 0.75)
            light = dx + dy < 0
            if r <= 3.4:
                col = METAL["hi"] if light else METAL["lo"]
            elif r <= 4.4:
                col = GOLD["hi"] if light else GOLD["lo"]
            elif r <= 6.0:
                a = (math.degrees(math.atan2(dy, dx)) + 360 + 22.5) % 45
                if a < 7:
                    col = YOKE[0]
                elif r > 5.3:
                    col = YOKE[3] if light else YOKE[1]
                else:
                    col = YOKE[2]
            else:
                continue
            c.set(x, y, col)
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(c, x, y, ST["hi2"], ST["dk"])
    c.fill(5, 5, 10, 10, ST["dk"])
    outline(c)
    return c


def pc_side():
    c = plate(ST["base"], ST["hi"], ST["lo"], 863, edge=False)
    raised(c, 4, 4, 11, 11, SS["base"], SS["hi"], SS["lo"])
    for x, y in ((4, 4), (11, 4), (4, 11), (11, 11)):
        c.set(x, y, SS["dk"])
    c.fill(5, 5, 10, 10, ST["dk"])
    for y in (2, 13):
        c.hline(3, 12, y, ST["mid"])
    c.set(3, 2, YOKE[3])
    c.set(12, 13, YOKE[2])
    outline(c)
    return c


def pc_back():
    c = plate(ST["base"], ST["hi"], ST["lo"], 865, edge=False)
    sunken(c, 3, 3, 12, 12, ST["lo"], ST["dk"], ST["hi"])
    for y in (5, 8, 11):
        for x in range(4, 12, 2):
            c.set(x, y - 1, METAL["lo"])
            c.set(x, y, C("#3c8a4a") if (x + y) % 3 else C("#a33a2e"))
    outline(c)
    return c


def pc_top():
    c = plate(ST["base"], ST["hi"], ST["lo"], 867, edge=False)
    yoke = [p for p in disc(8, 8, 6.1) if p not in set(disc(8, 8, 4.2))]
    for x, y in yoke:
        a = (math.degrees(math.atan2(y + 0.5 - 8, x + 0.5 - 8)) + 360 + 22.5) % 45
        lit = (x + 0.5 - 8) + (y + 0.5 - 8) < 0
        c.set(x, y, YOKE[0] if a < 7 else YOKE[3] if lit else YOKE[1])
    hatch = disc(8, 8, 4.2)
    for p in hatch:
        c.set(*p, SS["base"])
    lit, shade = ring_of(hatch)
    for p in lit:
        c.set(*p, SS["hi2"])
    for p in shade:
        c.set(*p, SS["dk"])
    for x, y in ((6, 6), (9, 6), (6, 9), (9, 9)):
        rivet(c, x, y, SS["hi"], SS["lo"])
    c.fill(7, 7, 8, 8, SS["lo"])
    c.set(7, 7, SS["hi"])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        rivet(c, x, y, ST["hi2"], ST["dk"])
    outline(c)
    return c


def pc_bottom():
    c = plate(ST["base"], ST["hi"], ST["lo"], 869, edge=False)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        c.fill(x, y, x + 1, y + 1, ST["dk"])
    outline(c)
    return c


RING_6 = [
    ".rrrr.",
    "r....r",
    "r.cc.r",
    "r.cc.r",
    "r....r",
    ".rrrr.",
]


PORT_UV = [0, 10, 6, 16]


def pc_ring(active, k=0, n=4):
    c = Canvas(16, 16, ST["dk"])
    if active:
        ring = (AZ[4], AZ[5], AZ[6], AZ[5])[k % n]
        pal = {"r": ring, "c": AZ[6] if k % 2 == 0 else AZ[3]}
        c.fill(5, 5, 10, 10, AZ[1])
    else:
        pal = {"r": C("#1f2d40"), "c": ST["lo"]}
    c.blit(grid(RING_6, pal, 6, 6), 5, 5)
    if active:
        for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
            c.set(x, y, AZ[2])
        for x, y in disc(3, 13, 3.0, 0, 10, 5, 15):
            c.set(x, y, AZ[2])
        for x, y in disc(3, 13, 2.0, 0, 10, 5, 15):
            c.set(x, y, AZ[4])
        c.fill(2, 12, 3, 13, AZ[6] if k % 2 else AZ[5])
    else:
        for x, y in disc(3, 13, 2.6, 0, 10, 5, 15):
            c.set(x, y, C("#10161e"))
    return c


def pc_elements(active):
    els = [Element([1, 0, 1], [15, 16, 16], {
        "up": F("top", cull="up"), "down": F("bottom", cull="down"), "south": F("back", cull="south"),
    }, name="core")]
    els += holed_slab("north", PC_HOLE, 1, "front", ("front", swatch(5, 5)), ends="side")
    els.append(hole_plane("north", PC_HOLE, 1, "ring", glow=active, name="ring"))
    for side, ends, span in (("east", ("back", None), (0, 15)), ("west", (None, "back"), (1, 16))):
        els += holed_slab(side, PC_HOLE, 1, "side", ("side", swatch(5, 5)), ends=ends, span=span)
        frm, to = sbox(side, PC_HOLE[0], PC_HOLE[1], PC_HOLE[2], PC_HOLE[3], 1, 1)
        els.append(Element(frm, to, {side: F("ring", PORT_UV, cull=side, glow=active)}, name="port"))
    return els


def build_collider(A):
    A.tex(TARGET, "block/particle_collider_front", pc_front())
    A.tex(TARGET, "block/particle_collider_side", pc_side())
    A.tex(TARGET, "block/particle_collider_back", pc_back())
    A.tex(TARGET, "block/particle_collider_top", pc_top())
    A.tex(TARGET, "block/particle_collider_bottom", pc_bottom())
    A.tex(TARGET, "block/particle_collider_ring", pc_ring(False))
    A.tex(TARGET, "block/particle_collider_ring_active", [pc_ring(True, k) for k in range(4)], frametime=3)
    base = {"particle": tex_name("particle_collider_front"), "front": tex_name("particle_collider_front"),
            "side": tex_name("particle_collider_side"), "back": tex_name("particle_collider_back"),
            "top": tex_name("particle_collider_top"), "bottom": tex_name("particle_collider_bottom")}
    off = block_model(A, "particle_collider", pc_elements(False), dict(base, ring=tex_name("particle_collider_ring")))
    on = block_model(A, "particle_collider_active", pc_elements(True),
                     dict(base, ring=tex_name("particle_collider_ring_active")), emissive="ring")
    A.blockstate(TARGET, "particle_collider", facing_variants([({"active": "false"}, off), ({"active": "true"}, on)]))
    item_from_block(A, "particle_collider", off)
    A.preview("new_particle_collider", [{"model": off}])
    A.preview("new_particle_collider_active", [{"model": on}], frame=1)

def pipe_case():
    c = Canvas(16, 16, SS["base"])
    for i, col in enumerate((SS["hi"], SS["lo"], SS["hi2"], SS["lo"])):
        c.set(i, 0, col)
    raised(c, 5, 5, 10, 10, SS["base"], SS["hi"], SS["lo"])
    c.fill(7, 7, 8, 8, ST["dk"])
    c.set(6, 6, SS["hi2"])
    raised(c, 0, 8, 7, 15, SS["base"], SS["hi2"], SS["lo"])
    for x, y in ((1, 9), (6, 9), (1, 14), (6, 14)):
        c.set(x, y, SS["dk"])
    c.fill(1, 10, 6, 13, SS["base"])
    return c


def pipe_beam(active, k=0):
    c = Canvas(16, 16, ST["dk"])
    if not active:
        for r in range(4):
            c.set(0, r, C("#1d2733"))
            c.set(1, r, C("#141b24"))
        c.set(0, 1, C("#2b3a4c"))
        c.fill(4, 0, 5, 1, C("#18212c"))
        c.set(4, 0, C("#2b3a4c"))
        return c
    for r in range(4):
        c.set(0, r, AZ[6] if r == k else AZ[5])
        c.set(1, r, AZ[4] if r != k else AZ[5])
    c.fill(4, 0, 5, 1, AZ[4])
    c.set(4, 0, AZ[6])
    c.set(5, 1, AZ[3])
    return c


def pipe_core_elements():
    els = [Element([5, 5, 5], [11, 11, 11], {d: F("case", [5, 5, 11, 11]) for d in DIRS}, name="core")]
    port = lambda frm, to, face: Element(frm, to, {face: F("beam", [4, 0, 6, 2])}, name="viewport_" + face)
    els.append(port([7, 7, 4.9], [9, 9, 5], "north"))
    els.append(port([7, 7, 11], [9, 9, 11.1], "south"))
    els.append(port([4.9, 7, 7], [5, 9, 9], "west"))
    els.append(port([11, 7, 7], [11.1, 9, 9], "east"))
    els.append(port([7, 4.9, 7], [9, 5, 9], "down"))
    els.append(port([7, 11, 7], [9, 11.1, 9], "up"))
    return els


def pipe_arm_elements():
    rail, rail_lo, edge, edge_lo = swatch(0, 0), swatch(1, 0), swatch(2, 0), swatch(3, 0)
    along_v = lambda c: (c[0] - 7, 5 - c[2])
    along_h = lambda c: (c[1] - 7, 5 - c[2])
    return [
        Element([4, 4, 0], [12, 12, 1], {
            "north": F("case", [0, 8, 8, 16], cull="north"), "south": F("case", [0, 8, 8, 16]),
            "up": F("case", edge), "west": F("case", edge),
            "down": F("case", edge_lo), "east": F("case", edge_lo),
        }, name="flange"),
        Element([5, 5, 1], [7, 7, 5], {"down": F("case", rail_lo), "west": F("case", rail)}, name="rail_dw"),
        Element([9, 5, 1], [11, 7, 5], {"down": F("case", rail_lo), "east": F("case", rail_lo)}, name="rail_de"),
        Element([5, 9, 1], [7, 11, 5], {"up": F("case", rail), "west": F("case", rail)}, name="rail_uw"),
        Element([9, 9, 1], [11, 11, 5], {"up": F("case", rail), "east": F("case", rail_lo)}, name="rail_ue"),
        Element([7, 5, 1], [9, 11, 5], {"up": F("beam", along=along_v), "down": F("beam", along=along_v)},
                name="slot_v"),
        Element([5, 7, 1], [11, 9, 5], {"west": F("beam", along=along_h), "east": F("beam", along=along_h)},
                name="slot_h"),
    ]


def build_pipe(A):
    A.tex(TARGET, "block/beam_pipe", pipe_case())
    A.tex(TARGET, "block/beam_pipe_beam", pipe_beam(False))
    A.tex(TARGET, "block/beam_pipe_beam_active", [pipe_beam(True, k) for k in range(4)], frametime=1)
    idle = {"particle": tex_name("beam_pipe"), "case": tex_name("beam_pipe"), "beam": tex_name("beam_pipe_beam")}
    live = dict(idle, beam=tex_name("beam_pipe_beam_active"))
    core = block_model(A, "beam_pipe_core", pipe_core_elements(), idle)
    core_on = block_model(A, "beam_pipe_core_active", set_glow(pipe_core_elements(), "beam"), live, emissive="beam")
    arm = block_model(A, "beam_pipe_arm", pipe_arm_elements(), idle)
    arm_on = block_model(A, "beam_pipe_arm_active", set_glow(pipe_arm_elements(), "beam"), live, emissive="beam")
    item_els = pipe_core_elements() + pipe_arm_elements()
    item_els += [mc.rotate_element(e, "y", 180) for e in pipe_arm_elements()]
    A.model(TARGET, Model("item/beam_pipe", item_els, idle, parent="block/block", disp=mc.display()))
    mp = []
    for active in (False, True):
        mp.append({"when": {"active": str(active).lower()}, "apply": {"model": core_on if active else core}})
    for d, (x, y) in ARM_ROT.items():
        for active in (False, True):
            ap = {"model": arm_on if active else arm}
            if x:
                ap["x"] = x
            if y:
                ap["y"] = y
            mp.append({"when": {d: "true", "active": str(active).lower()}, "apply": ap})
    A.blockstate(TARGET, "beam_pipe", {"multipart": mp})
    A.preview("new_beam_pipe", [{"model": NS + "item/beam_pipe"}])
    A.preview("new_beam_pipe_active", [{"model": core_on}, {"model": arm_on}, {"model": arm_on, "y": 180}],
              disp=mc.BLOCK_DISPLAY["gui"], frame=1)
    A.preview("new_beam_pipe_line", pipe_line_parts(), mode="world", size=480, frame=1)


def pipe_line_parts():
    m = lambda p: NS + "block/" + p
    parts = [{"model": m("particle_collider_active"), "offset": (0, 0, 0)}]
    for bx in (-3, -2, -1, 1, 2, 3):
        parts.append({"model": m("beam_pipe_core_active"), "offset": (bx, 0, 0)})
        for d in ("east", "west"):
            if (bx == 3 and d == "east") or (bx == -3 and d == "west"):
                continue
            parts.append({"model": m("beam_pipe_arm_active"), "y": ARM_ROT[d][1], "offset": (bx, 0, 0)})
    return parts

FG_GUI = {"rotation": [30, 225, 0], "translation": [0, 0.5, 0], "scale": [0.625, 0.625, 0.625]}


def fg_side():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 871)
    c.hline(0, 15, 13, ST["hi"])
    c.hline(0, 15, 15, ST["lo"])
    for x in (4, 8, 12):
        c.set(x, 14, GN[2])
    c.hline(0, 15, 11, ST["mid"])
    c.hline(0, 15, 12, ST["lo"])
    c.hline(0, 15, 10, GOLD["base"])
    for i, col in enumerate((GOLD["hi"], GOLD["base"], GOLD["lo"], GOLD["dk"], ST["dk"])):
        c.set(i, 0, col)
    return c


def fg_top():
    c = Canvas(16, 16, ST["base"])
    c.noise(0, 0, 15, 15, 2, 873)
    c.frame(1, 1, 14, 14, ST["hi"])
    c.hline(2, 14, 14, ST["lo"])
    c.vline(14, 2, 14, ST["lo"])
    dish = {(x, y) for y in range(2, 14) for x in range(2, 14) if not ((x in (2, 13)) and (y in (2, 13)))}
    for x, y in dish:
        dx, dy = x + 0.5 - 8, y + 0.5 - 8
        edge = any((x + ex, y + ey) not in dish for ex, ey in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if edge:
            col = GOLD["hi"] if dx + dy < 0 else GOLD["lo"]
        else:
            r = math.hypot(dx, dy)
            t = max(0.0, min(1.0, 0.5 + (dx + dy) / 8.0 * min(1.0, r / 2.5)))
            col = mix(GOLD["dk"], GOLD["hi"], t)
        c.set(x, y, col)
    for p in disc(8, 8, 1.3):
        c.set(*p, ST["dk"])
    return c


def fg_bottom():
    c = Canvas(16, 16, ST["base"])
    c.noise(1, 1, 14, 14, 2, 875)
    c.frame(1, 1, 14, 14, ST["lo"])
    return c


def fg_orb(active, k=0):
    if active:
        t = 0.5 + 0.5 * math.sin(2 * math.pi * k / 6)
        rim, body, cap, glint_c = GN[3], mix(GN[4], GN[5], 0.35 * t), GN[5], GN[6]
        ring, ring_lo = mix(GN[5], GN[6], t * 0.5), GN[4]
    else:
        rim, body, cap, glint_c = C("#1b2320"), C("#2b3632"), C("#3c4a45"), C("#6d817a")
        ring, ring_lo = GOLD["base"], GOLD["lo"]
    c = Canvas(16, 16, body)
    c.set(0, 0, rim)
    c.set(1, 0, body)
    c.set(2, 0, ring)
    c.set(3, 0, ring_lo)
    c.fill(4, 4, 7, 7, cap)
    c.set(4, 4, glint_c)
    c.set(5, 4, mix(cap, glint_c, 0.5))
    c.set(4, 5, mix(cap, glint_c, 0.5))
    return c


def fg_elements(active):
    gold_hi, gold, gold_lo, gold_dk = swatch(0, 0), swatch(1, 0), swatch(2, 0), swatch(3, 0)
    els = [
        Element([1, 0, 1], [15, 3, 15], {
            "up": F("bottom"), "down": F("bottom", cull="down"),
            "north": F("side"), "south": F("side"), "west": F("side"), "east": F("side")}, name="base"),
        Element([5, 3, 5], [11, 5, 11], {
            "north": F("side"), "south": F("side"), "west": F("side"), "east": F("side")}, name="neck"),
    ]
    dish = lambda: {"up": F("top"), "down": F("side", gold_dk), "north": F("side", gold_hi),
                    "south": F("side", gold_lo), "west": F("side", gold_hi), "east": F("side", gold_lo)}
    els += octagon(2, 14, 5, 5.5, 2, 14, dish, "dish", step=1)
    rim, body = swatch(0, 0), swatch(1, 0)
    g = active
    els.append(Element([5, 8, 5], [11, 14, 11], {d: F("orb", rim, glow=g) for d in DIRS}, name="orb_core"))
    els.append(Element([6, 7, 6], [10, 15, 10], {
        "up": F("orb", [4, 4, 8, 8], glow=g), "down": F("orb", rim, glow=g),
        "north": F("orb", body, glow=g), "south": F("orb", body, glow=g),
        "west": F("orb", body, glow=g), "east": F("orb", body, glow=g)}, name="orb_y"))
    for frm, to, name in (([4, 9, 6], [12, 13, 10], "orb_x"), ([6, 9, 4], [10, 13, 12], "orb_z")):
        els.append(Element(frm, to, {d: F("orb", body if d != "down" else rim, glow=g) for d in DIRS}, name=name))
    ring, ring_lo = swatch(2, 0), swatch(3, 0)
    rf = lambda: {"up": F("orb", ring, glow=g), "down": F("orb", ring_lo, glow=g),
                  "north": F("orb", ring, glow=g), "south": F("orb", ring_lo, glow=g),
                  "west": F("orb", ring, glow=g), "east": F("orb", ring_lo, glow=g)}
    for frm, to in (([5, 10, 2], [11, 11, 3]), ([5, 10, 13], [11, 11, 14]), ([2, 10, 5], [3, 11, 11]),
                    ([13, 10, 5], [14, 11, 11]), ([3, 10, 3], [5, 11, 4]), ([3, 10, 4], [4, 11, 5]),
                    ([11, 10, 3], [13, 11, 4]), ([12, 10, 4], [13, 11, 5]), ([3, 10, 12], [5, 11, 13]),
                    ([3, 10, 11], [4, 11, 12]), ([11, 10, 12], [13, 11, 13]), ([12, 10, 11], [13, 11, 12])):
        els.append(Element(frm, to, rf(), name="field_ring"))
    return els


def build_field_generator(A):
    A.tex(TARGET, "block/field_generator_side", fg_side())
    A.tex(TARGET, "block/field_generator_top", fg_top())
    A.tex(TARGET, "block/field_generator_bottom", fg_bottom())
    A.tex(TARGET, "block/field_generator_orb", fg_orb(False))
    A.tex(TARGET, "block/field_generator_orb_active", [fg_orb(True, k) for k in range(6)], frametime=3)
    base = {"particle": tex_name("field_generator_side"), "side": tex_name("field_generator_side"),
            "top": tex_name("field_generator_top"), "bottom": tex_name("field_generator_bottom")}
    disp = mc.display(gui=FG_GUI)
    off = block_model(A, "field_generator", fg_elements(False), dict(base, orb=tex_name("field_generator_orb")),
                      disp=disp)
    on = block_model(A, "field_generator_active", fg_elements(True),
                     dict(base, orb=tex_name("field_generator_orb_active")), emissive="orb", disp=disp)
    A.blockstate(TARGET, "field_generator", on_off_variants("active", off, on))
    item_from_block(A, "field_generator", off)
    A.preview("new_field_generator", [{"model": off}])
    A.preview("new_field_generator_active", [{"model": on}], frame=1)

AR_HOLE = (2, 14, 5, 13)
SCREEN_DARK = C("#0c0f10")

AR_SCREEN = [
    "................",
    "................",
    "................",
    "..bb........bb..",
    "..b...oooo...b..",
    ".....ogiiio.....",
    "..t-.oippio.-t..",
    "..t-.oippio.-t..",
    ".....oiiiio.....",
    "..b...oooo...b..",
    "..bb........bb..",
    "................",
    "................",
    "................",
    "................",
    "................",
]


def ar_side():
    c = Canvas(16, 16, G["up"])
    c.fill(1, 12, 14, 14, G["lo"])
    c.noise(1, 1, 14, 14, 2, 881)
    c.hline(1, 14, 1, G["up_hi"])
    c.vline(1, 1, 11, G["up_hi"])
    c.vline(14, 2, 11, G["up_lo"])
    c.hline(1, 14, 12, G["lo_hi"])
    c.vline(1, 12, 14, G["lo_hi"])
    c.hline(2, 14, 14, G["lo_lo"])
    c.vline(14, 13, 14, G["lo_lo"])
    c.fill(2, 3, 13, 10, SCREEN_DARK)
    for x in (4, 6, 8):
        c.set(x, 13, G["lo_lo"])
    c.set(11, 13, C("#2a3a3d"))
    c.set(12, 13, C("#1d2729"))
    c.set(3, 4, G["up_lo"])
    outline(c)
    return c


def ar_top():
    c = plate(G["up"], G["up_hi"], G["up_lo"], 883, edge=False)
    ring = disc(8, 8, 4.6)
    for p in ring:
        c.set(*p, METAL["base"])
    lit, shade = ring_of(ring)
    for p in lit:
        c.set(*p, METAL["hi"])
    for p in shade:
        c.set(*p, METAL["lo"])
    for x, y in disc(8, 8, 3.4):
        t = ((x - 4) + (y - 4)) / 8.0
        c.set(x, y, mix(C("#123a44"), C("#2a1a4a"), max(0.0, min(1.0, t))))
    for x, y in ((6, 5), (5, 6), (6, 6)):
        c.set(x, y, C("#7fd9e6"))
    c.set(5, 5, C("#d8fbff"))
    outline(c)
    return c


def ar_bottom():
    return plate(G["up_lo"], G["up"], G["edge_hi"], 885)


def ar_screen(on, k=0):
    c = Canvas(16, 16, SCREEN_DARK)
    if not on:
        pal = {"b": C("#151a1c"), "o": C("#1a2124"), "g": C("#232c30"), "i": C("#101416"), "p": C("#0c0f10"),
               "t": C("#151a1c"), "-": C("#121618")}
        c.blit(grid(AR_SCREEN, pal), 0, 0)
        return c
    c.fill(2, 3, 13, 10, HUD[0])
    pal = {"b": HUD[4], "o": HUD[5], "g": HUD[6], "i": HUD[2], "p": HUD[4], "t": HUD[4], "-": HUD[3]}
    c.blit(grid(AR_SCREEN, pal), 0, 0)
    y = 3 + (k * 2) % 8
    for x in range(2, 14):
        if c.get(x, y) == HUD[0]:
            c.set(x, y, HUD[1])
    return c


def ar_elements(on):
    els = [Element([1, 0, 1], [15, 16, 15], {"up": F("top", cull="up"), "down": F("bottom", cull="down")},
                   name="core")]
    for x, z in ((0, 0), (15, 0), (0, 15), (15, 15)):
        frm, to = [x, 0, z], [x + 1, 16, z + 1]
        faces = {"up": F("top", cull="up"), "down": F("bottom", cull="down")}
        for d in ("north", "south", "west", "east"):
            if mc.on_boundary(d, frm, to):
                faces[d] = F("side", cull=d)
        els.append(Element(frm, to, faces, name="post"))
    for side in ("north", "south", "west", "east"):
        els += holed_slab(side, AR_HOLE, 1, "side", ("side", swatch(3, 4)), span=(1, 15))
        els.append(hole_plane(side, AR_HOLE, 1, "screen", glow=on, name="screen"))
    return els


def build_ar_controller(A):
    A.tex(TARGET, "block/ar_controller_side", ar_side())
    A.tex(TARGET, "block/ar_controller_top", ar_top())
    A.tex(TARGET, "block/ar_controller_bottom", ar_bottom())
    A.tex(TARGET, "block/ar_controller_screen", ar_screen(False))
    A.tex(TARGET, "block/ar_controller_screen_on", [ar_screen(True, k) for k in range(4)], frametime=4)
    base = {"particle": tex_name("ar_controller_side"), "side": tex_name("ar_controller_side"),
            "top": tex_name("ar_controller_top"), "bottom": tex_name("ar_controller_bottom")}
    off = block_model(A, "ar_controller", ar_elements(False), dict(base, screen=tex_name("ar_controller_screen")))
    on = block_model(A, "ar_controller_on", ar_elements(True),
                     dict(base, screen=tex_name("ar_controller_screen_on")), emissive="screen")
    A.blockstate(TARGET, "ar_controller", on_off_variants("on", off, on))
    item_from_block(A, "ar_controller", off)
    A.preview("new_ar_controller", [{"model": off}])
    A.preview("new_ar_controller_on", [{"model": on}], frame=1)

DEUTERIUM = [
    ".....kkkkkk.....",
    "....kAMMmmnk....",
    "...kAMMMmmnNk...",
    "...krrrrrrrRk...",
    "...kNnnnnnnNk...",
    "...kgeeeeeeGk...",
    "...kgwwwwwwGk...",
    "...kgcwbbbbGk...",
    "...kgcbbobBGk...",
    "...kgcbbbBBGk...",
    "...kgcobBBdGk...",
    "...kgcbBBddGk...",
    "...kNnnnnnnNk...",
    "...krrrrrrrRk...",
    "....kMMmmnNk....",
    ".....kkkkkk.....",
]
DEUTERIUM_PAL = {
    "k": C("#0f131a"), "A": C("#f2f5f8"), "M": C("#c9d0d7"), "m": C("#9aa2ab"), "n": C("#6c747c"),
    "N": C("#474e56"), "r": C("#3b6fae"), "R": C("#264d80"), "g": C("#d9f0ff"), "G": C("#5f8299"),
    "e": C("#1d3446"), "w": C("#e6f8ff"), "c": C("#93ddff"), "b": C("#4ab2f4"), "B": C("#2a84d6"),
    "d": C("#1c5aa8"), "o": C("#ffffff"),
}


def deuterium_sprites():
    full = grid(DEUTERIUM, DEUTERIUM_PAL)
    glow = grid(DEUTERIUM, {k: (v if k in "wcbBdo" else CLEAR) for k, v in DEUTERIUM_PAL.items()})
    return full, glow


def crystal_sprites():
    facet = {-3: VI[5], -2: VI[5], -1: VI[6], 0: VI[4], 1: VI[4], 2: VI[3], 3: VI[2]}
    tip = {-3: VI[6], -2: VI[6], -1: VI[6], 0: VI[5], 1: VI[3], 2: VI[2], 3: VI[2]}
    full = Canvas(16, 16)
    for y in range(16):
        for x in range(16):
            a, s = x - y, x + y - 15
            half = 3.5 if a <= 5 else 3.5 - (a - 5) * 0.55
            base = -9 + max(0, s) * 0.7
            if a < base or abs(s) > half or a > 12:
                continue
            ramp = tip if a + abs(s) * 0.6 > 6.5 else facet
            full.set(x, y, ramp[max(-3, min(3, s))])
    lit = [(x, y) for y in range(16) for x in range(16) if full.get(x, y) in (VI[5], VI[6])]
    sprite_outline(full, C("#1a0c2e"))
    glow = Canvas(16, 16)
    for p in lit:
        glow.set(*p, full.get(*p))
    for (x, y) in ((3, 3), (12, 12)):
        for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            col = C("#ffffff") if (dx, dy) == (0, 0) else C("#c9a8ff", 150)
            if full.get(x + dx, y + dy)[3] == 0:
                full.set(x + dx, y + dy, col)
                glow.set(x + dx, y + dy, col)
    return full, glow


def exotic_sprites(n=8):
    body = Canvas(16, 16)
    for x, y in disc(8, 8, 5.3):
        r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
        body.set(x, y, mix(C("#060310"), C("#22103c"), min(1.0, (r / 5.3) ** 1.6)))
    for x, y in ((9, 6), (10, 7), (10, 8), (6, 10), (5, 9)):
        body.set(x, y, C("#2c1650"))
    for x, y in ((5, 5), (6, 5), (5, 6)):
        body.set(x, y, C("#4a2f78"))
    body.set(5, 4, C("#cbb8f0"))
    sprite_outline(body, C("#05030a"))
    hues = [C("#52d8f0"), C("#7f8cf5"), C("#b665ef"), C("#e86ac0"), C("#f0ad66"), C("#9de08a")]
    rim = [p for p in disc(8, 8, 5.3) if p not in set(disc(8, 8, 4.3))]
    frames = []
    for k in range(n):
        c = Canvas(16, 16)
        for x, y in rim:
            a = (math.atan2(y + 0.5 - 8, x + 0.5 - 8) + math.pi) / (2 * math.pi)
            h = (a + k / n) % 1.0 * len(hues)
            col = mix(hues[int(h) % len(hues)], hues[(int(h) + 1) % len(hues)], h - int(h))
            lit = math.cos(math.atan2(y + 0.5 - 8, x + 0.5 - 8) + 3 * math.pi / 4)
            col = mix(col, C("#ffffff"), 0.3 * max(0.0, lit)) if lit > 0 else mix(col, C("#1a0d2e"), -0.45 * lit)
            c.set(x, y, col)
        for j in range(2):
            a = 2 * math.pi * (k / n + j / 2.0) + 0.6
            x = int(math.floor(8 + 6.7 * math.cos(a)))
            y = int(math.floor(8 + 6.7 * math.sin(a)))
            if 0 <= x < 16 and 0 <= y < 16 and body.get(x, y)[3] == 0:
                c.set(x, y, C("#efe4ff", 230))
        frames.append(c)
    return body, frames


AR_LENS = [
    "................",
    "................",
    "................",
    "................",
    "....kkkkkkkk....",
    "..kkFFFFFFFFkk..",
    ".kFFLLLLLLLLFFk.",
    "kfLLLLLLLLLLLLsk",
    "kfLLLLLLLLLLLLSk",
    "kfLLLLLkkLLLLLfk",
    ".kLLLLk..kLLLLk.",
    "..kkkk....kkkk..",
    "................",
    "................",
    "................",
    "................",
]


def lens_sprites():
    pal = {"k": C("#0e1013"), "F": C("#5b636b"), "f": C("#2f343a"), "s": C("#c3c7cc"), "S": C("#7dff8c")}
    full = Canvas(16, 16)
    glow = Canvas(16, 16)
    for y, row in enumerate(AR_LENS):
        for x, ch in enumerate(row):
            if ch == "L":
                col = mix(C("#3fd0e2"), C("#8a5cf0"), x / 15.0)
                if y == 6 or (y == 7 and x in (1, 2, 13, 14)):
                    col = mix(col, C("#ffffff"), 0.35)
                elif y >= 9:
                    col = mix(col, C("#000000"), 0.25)
                full.set(x, y, col)
                glow.set(x, y, col)
            elif ch != ".":
                full.set(x, y, pal[ch])
    for x, y in ((3, 7), (4, 7), (3, 8)):
        full.set(x, y, C("#effdff"))
        glow.set(x, y, C("#effdff"))
    full.set(5, 5, C("#8a939c"))
    glow.set(14, 8, pal["S"])
    return full, glow


def armor_layer():
    c = Canvas(64, 32)
    frame_hi, frame, frame_lo = C("#5b636b"), C("#2f343a"), C("#1c2024")
    for x in range(8, 16):
        t = (x - 8) / 7.0
        c.set(x, 11, frame)
        c.set(x, 12, mix(C("#4fe0ef"), C("#9466f2"), t))
        c.set(x, 13, mix(C("#2a9fb0"), C("#5d3cb0"), t))
    c.set(8, 11, frame_hi)
    c.set(9, 12, C("#e8fdff"))
    c.set(10, 12, mix(C("#4fe0ef"), C("#ffffff"), 0.5))
    c.set(11, 13, frame_lo)
    c.set(12, 13, frame_lo)
    for x in (5, 6, 7):
        c.set(x, 11, frame)
        c.set(x, 12, frame_lo)
    for x in (16, 17, 18):
        c.set(x, 11, frame)
        c.set(x, 12, frame_lo)
    c.set(7, 12, C("#7dff8c"))
    c.set(16, 12, frame_hi)
    return c


def item_model(A, name, emissive=True):
    tex = {"layer0": NS + "item/" + name, "layer1": NS + "item/" + name + "_glow"}
    A.model(TARGET, Model("item/" + name, textures=tex, parent="minecraft:item/generated",
                          emissive="layer1" if emissive else None))


def build_items(A):
    full, glow = deuterium_sprites()
    A.tex(TARGET, "item/deuterium_cell", full)
    A.tex(TARGET, "item/deuterium_cell_glow", glow)
    full, glow = crystal_sprites()
    A.tex(TARGET, "item/entangled_crystal", full)
    A.tex(TARGET, "item/entangled_crystal_glow", glow)
    body, rims = exotic_sprites()
    A.tex(TARGET, "item/exotic_matter", body)
    A.tex(TARGET, "item/exotic_matter_glow", rims, frametime=3)
    full, glow = lens_sprites()
    A.tex(TARGET, "item/ar_lens", full)
    A.tex(TARGET, "item/ar_lens_glow", glow)
    A.tex(TARGET, "models/armor/ar_lens_layer_1", armor_layer())
    for name in ("deuterium_cell", "entangled_crystal", "exotic_matter", "ar_lens"):
        item_model(A, name)
        A.flat_preview("new_" + name, [(TARGET, "item/" + name), (TARGET, "item/" + name + "_glow")])
    build_armor_preview(A)


def build_armor_preview(A):
    skin = Canvas(64, 32)
    for y in range(32):
        for x in range(64):
            skin.set(x, y, C("#b08c72"))
    for x in (9, 10, 13, 14):
        skin.set(x, 12, C("#f4f4f4") if x in (9, 14) else C("#2f5a8a"))
    skin.fill(8, 8, 15, 9, C("#5a3d2b"))
    skin.fill(0, 8, 7, 9, C("#5a3d2b"))
    skin.fill(16, 8, 31, 9, C("#5a3d2b"))
    skin.fill(8, 0, 15, 7, C("#5a3d2b"))
    head = A.scratch_tex("preview/mannequin", skin)
    uv = lambda x1, y1, x2, y2: [x1 / 4.0, y1 / 2.0, x2 / 4.0, y2 / 2.0]

    def cube(frm, to, tex):
        return Element(frm, to, {
            "up": F(tex, uv(8, 0, 16, 8)), "down": F(tex, uv(16, 0, 24, 8)),
            "north": F(tex, uv(8, 8, 16, 16)), "east": F(tex, uv(0, 8, 8, 16)),
            "west": F(tex, uv(16, 8, 24, 16)), "south": F(tex, uv(24, 8, 32, 16))})

    m = A.scratch_model(Model("preview/ar_lens_worn", [cube([4, 4, 4], [12, 12, 12], "skin"),
                                                       cube([3, 3, 3], [13, 13, 13], "visor")],
                              {"skin": head, "visor": NS + "models/armor/ar_lens_layer_1"}))
    A.preview("new_ar_lens_worn", [{"model": m}], mode="world", size=320)

def build(A):
    build_photovoltaic(A)
    build_capacitor(A)
    build_fusion(A)
    build_coil(A)
    build_processor(A)
    build_link(A)
    build_collider(A)
    build_pipe(A)
    build_field_generator(A)
    build_ar_controller(A)
    build_items(A)
    A.preview("new_unleashed_lineup", lineup_parts(), mode="world", width=1280, height=720)
    keys = [k for k in A.textures if k[0] == TARGET and k[1].split("/")[-1].startswith(IDS)]
    A.sheet("sheet_unleashed_textures", TARGET, sorted(k for k in keys if "armor" not in k[1]), zoom=6, cols=8)


def lineup_parts():
    m = lambda p: NS + "block/" + p
    s = 0.7071

    def at(sx, sy, dx=0.0, dz=0.0):
        return (-s * sx + s * sy + dx, 0, -s * sx - s * sy + dz)

    parts = []

    def put(model, sx, sy, dx=0.0, dz=0.0, y=0):
        p = {"model": m(model), "offset": at(sx, sy, dx, dz)}
        if y:
            p["y"] = y
        parts.append(p)

    put("field_coil_powered", -3.0, -1.8, dx=-1)
    put("fusion_core_plasma_2", -3.0, -1.8)
    put("field_coil_powered", -3.0, -1.8, dx=1)
    put("capacitor_bank_charge_3", 0, -1.6)
    put("particle_collider_active", 3.0, -1.8)
    for dx in (-1, 1):
        put("beam_pipe_core_active", 3.0, -1.8, dx=dx)
        for d in ("east", "west"):
            put("beam_pipe_arm_active", 3.0, -1.8, dx=dx, y=ARM_ROT[d][1])
    put("quantum_processor_on", -2.0, 0.4)
    put("quantum_link_linked", 0, 0.4)
    put("ar_controller_on", 2.0, 0.4)
    put("photovoltaic_panel", -1.2, 2.2, dx=-0.5)
    put("photovoltaic_panel", -1.2, 2.2, dx=0.5)
    put("field_generator_active", 1.4, 2.2)
    return parts
