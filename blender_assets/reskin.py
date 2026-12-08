import os
import zlib

import mcmodel as mc
import output
from mcmodel import Element, F, Model
from pixelart import Canvas, C, CLEAR, grey

TARGET = "pack"

SCREEN = C("#111111")
SCREEN_GLINT = C("#1c1c1c")
LED_OFF = C("#2c372e")
LED_OFF_LO = C("#232a24")
LED_ON = C("#7dff8c")
LED_ON_LO = C("#41d455")
WHITE = C("#ffffff")

COMPUTER = {
    "normal": dict(
        edge_hi=C("#3b3b3b"), edge=C("#2f2f2f"), edge_lo=C("#242424"),
        up=C("#828282"), up_hi=C("#9c9c9c"), up_lo=C("#6b6b6b"),
        lo=C("#b1b1b1"), lo_hi=C("#cdcdcd"), lo_lo=C("#959595"),
        vent=C("#585858"), vent_lit=C("#a9a9a9"), lo_vent=C("#7c7c7c"), seam=None,
    ),
    "advanced": dict(
        edge_hi=C("#3b3b3b"), edge=C("#2f2f2f"), edge_lo=C("#242424"),
        up=C("#ddd77a"), up_hi=C("#efeca6"), up_lo=C("#c2bb58"),
        lo=C("#ebe991"), lo_hi=C("#f8f6c6"), lo_lo=C("#d0ca6c"),
        vent=C("#9c953e"), vent_lit=C("#f4f2b4"), lo_vent=C("#b8b157"), seam=None,
    ),
    "command": dict(
        edge_hi=C("#86573a"), edge=C("#6e4529"), edge_lo=C("#57361f"),
        up=C("#cfa58c"), up_hi=C("#e0bea9"), up_lo=C("#b38a71"),
        lo=C("#c87f4e"), lo_hi=C("#dc9767"), lo_lo=C("#a66740"),
        vent=C("#7b4d2f"), vent_lit=C("#e8c7b3"), lo_vent=C("#8f5534"), seam=C("#86573a"),
    ),
}

def _outline(c, p):
    c.hline(0, 15, 0, p["edge_hi"])
    c.vline(0, 0, 15, p["edge_hi"])
    c.hline(1, 15, 15, p["edge_lo"])
    c.vline(15, 1, 15, p["edge_lo"])
    c.set(15, 0, p["edge"])
    c.set(0, 15, p["edge"])


def perforate(c, x0, y0, cols, rows, hole, lip):
    for j in range(rows):
        for i in range(cols):
            x, y = x0 + 2 * i, y0 + 2 * j
            c.set(x, y, hole)
            c.set(x, y + 1, lip)


def computer_front(p, seed):
    c = Canvas(16, 16)
    c.fill(1, 1, 14, 11, p["up"])
    c.fill(1, 12, 14, 14, p["lo"])
    c.noise(1, 1, 14, 14, 2, seed)
    c.hline(1, 14, 1, p["up_hi"])
    c.vline(1, 1, 11, p["up_hi"])
    c.vline(14, 2, 11, p["up_lo"])
    c.hline(1, 14, 12, p["lo_hi"])
    c.vline(1, 12, 14, p["lo_hi"])
    c.hline(2, 14, 14, p["lo_lo"])
    c.vline(14, 13, 14, p["lo_lo"])
    c.fill(2, 2, 13, 11, SCREEN)
    c.points([(13, 2), (12, 2), (13, 3)], SCREEN_GLINT)
    for x in (3, 5, 7):
        c.set(x, 13, p["lo_vent"])
    c.set(12, 13, LED_OFF)
    c.set(13, 13, LED_OFF_LO)
    _outline(c, p)
    return c


def computer_side(p, seed):
    c = Canvas(16, 16)
    c.fill(1, 1, 14, 8, p["up"])
    c.fill(1, 9, 14, 14, p["lo"])
    c.noise(1, 1, 14, 14, 2, seed)
    c.hline(1, 14, 1, p["up_hi"])
    c.vline(1, 1, 8, p["up_hi"])
    c.vline(14, 2, 8, p["up_lo"])
    c.hline(2, 14, 8, p["up_lo"])
    c.hline(1, 14, 9, p["lo_hi"])
    c.vline(1, 9, 14, p["lo_hi"])
    c.hline(2, 14, 14, p["lo_lo"])
    c.vline(14, 10, 14, p["lo_lo"])
    if p["seam"] is not None:
        c.hline(1, 14, 8, p["seam"])
    perforate(c, 5, 3, 4, 2, p["vent"], p["up_hi"])
    _outline(c, p)
    return c


def computer_top(p, seed):
    c = Canvas(16, 16)
    c.fill(1, 1, 14, 14, p["up"])
    c.noise(1, 1, 14, 14, 2, seed)
    c.hline(1, 14, 1, p["up_hi"])
    c.vline(1, 1, 14, p["up_hi"])
    c.vline(14, 2, 14, p["up_lo"])
    c.hline(2, 14, 14, p["up_lo"])
    c.hline(2, 13, 4, p["up_lo"])
    c.hline(2, 13, 5, p["up_hi"])
    perforate(c, 5, 9, 4, 2, p["vent"], p["up_hi"])
    _outline(c, p)
    return c


def cursor_frames():
    def base():
        c = Canvas(16, 16)
        c.points([(3, 3), (4, 4), (3, 5)], WHITE)
        c.set(12, 13, LED_ON)
        c.set(13, 13, LED_ON_LO)
        return c
    on = base()
    blink0 = base()
    blink0.points([(6, 5), (7, 5)], WHITE)
    blink1 = base()
    return on, [blink0, blink1]

def computer_elements(cursor):
    n = "north"
    els = [
        Element([0, 0, 1], [16, 16, 16], {
            "down": F("top", cull="down"), "up": F("top", cull="up"),
            "south": F("side", cull="south"), "west": F("side", cull="west"), "east": F("side", cull="east"),
        }, name="case"),
        Element([0, 14, 0], [16, 16, 1], {
            "north": F("front", cull=n), "up": F("top", cull="up"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
            "down": F("front", [16, 1, 0, 2], cull=n),
        }, name="bezel_top"),
        Element([0, 0, 0], [16, 4, 1], {
            "north": F("front", cull=n), "down": F("top", cull="down"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
            "up": F("front", [16, 12, 0, 13], cull=n),
        }, name="bezel_bottom"),
        Element([0, 4, 0], [2, 14, 1], {
            "north": F("front", cull=n), "west": F("side", cull="west"),
            "east": F("front", [14, 2, 15, 12], cull=n),
        }, name="bezel_right"),
        Element([14, 4, 0], [16, 14, 1], {
            "north": F("front", cull=n), "east": F("side", cull="east"),
            "west": F("front", [1, 2, 2, 12], cull=n),
        }, name="bezel_left"),
        Element([2, 4, 1], [14, 14, 1], {"north": F("front", cull=n)}, name="screen"),
    ]
    if cursor:
        els.append(Element([2, 4, 1], [14, 14, 1], {"north": F("cursor", cull=n, glow=True)}, name="cursor"))
        els.append(Element([2, 2, 0], [4, 3, 0], {"north": F("cursor", cull=n, glow=True)}, name="power_led"))
    return els


def build_computers(A):
    for family, p in COMPUTER.items():
        seed = {"normal": 11, "advanced": 23, "command": 37}[family]
        A.tex(TARGET, "block/computer_%s_front" % family, computer_front(p, seed))
        A.tex(TARGET, "block/computer_%s_side" % family, computer_side(p, seed + 1))
        A.tex(TARGET, "block/computer_%s_top" % family, computer_top(p, seed + 2))
        textures = {
            "front": "computercraft:block/computer_%s_front" % family,
            "side": "computercraft:block/computer_%s_side" % family,
            "top": "computercraft:block/computer_%s_top" % family,
        }
        A.model(TARGET, Model("block/computer_%s_off" % family, computer_elements(False),
                              textures, parent="minecraft:block/orientable"))
    on, blink = cursor_frames()
    A.tex(TARGET, "block/computer_on", on)
    A.tex(TARGET, "block/computer_blink", blink, frametime=8, order=[0, 1])
    A.model(TARGET, Model("block/computer_on", computer_elements(True), parent="minecraft:block/orientable",
                          render_type="cutout", emissive="cursor"))
    for family in COMPUTER:
        for state in ("off", "on", "blinking"):
            A.preview("reskin_computer_%s_%s" % (family, state),
                      [{"model": "computercraft:block/computer_%s_%s" % (family, state)}], frame=0)

TURTLE = {
    "normal": dict(shell=C("#7f7f7f"), shell_hi=C("#989898"), shell_lo=C("#6a6a6a"),
                   body=C("#bdbdbd"), body_hi=C("#d4d4d4"), body_lo=C("#a1a1a1")),
    "advanced": dict(shell=C("#dad470"), shell_hi=C("#ece99a"), shell_lo=C("#c0b955"),
                     body=C("#ecea95"), body_hi=C("#f8f6c4"), body_lo=C("#d5d077")),
    "tint": dict(shell=C("#c6c6c6"), shell_hi=C("#d6d6d6"), shell_lo=C("#b3b3b3"),
                 body=C("#eaeaea"), body_hi=C("#f7f7f7"), body_lo=C("#d5d5d5")),
}
T_EDGE = C("#2e2e2e")
T_EDGE_HI = C("#393939")
T_EDGE_LO = C("#252525")
T_VISOR = C("#141414")
T_GLINT = C("#343434")
T_DARK = C("#2a2a2a")
T_PORT = C("#1e1e1e")
T_AMBER = C("#3d3322")


def _t_outline(d, w, h):
    d.hline(0, w - 1, 0, T_EDGE_HI)
    d.vline(0, 0, h - 1, T_EDGE_HI)
    d.hline(1, w - 1, h - 1, T_EDGE_LO)
    d.vline(w - 1, 1, h - 1, T_EDGE_LO)


def turtle_front(p):
    b, d = Canvas(12, 12), Canvas(12, 12)
    b.fill(1, 1, 10, 3, p["shell"])
    b.hline(1, 10, 1, p["shell_hi"])
    b.vline(1, 1, 3, p["shell_hi"])
    b.vline(10, 2, 3, p["shell_lo"])
    b.fill(1, 4, 10, 10, p["body"])
    b.hline(1, 10, 4, p["body_hi"])
    b.vline(1, 4, 10, p["body_hi"])
    b.vline(10, 5, 10, p["body_lo"])
    b.hline(2, 10, 10, p["body_lo"])
    d.hline(2, 9, 2, T_VISOR)
    d.set(2, 2, T_GLINT)
    _t_outline(d, 12, 12)
    return b, d


def turtle_back(p):
    b, d = Canvas(12, 12), Canvas(12, 12)
    b.fill(1, 1, 10, 4, p["shell"])
    b.hline(1, 10, 1, p["shell_hi"])
    b.vline(1, 1, 4, p["shell_hi"])
    b.vline(10, 2, 4, p["shell_lo"])
    b.fill(1, 5, 10, 10, p["body"])
    b.hline(1, 10, 5, p["body_hi"])
    b.vline(1, 5, 10, p["body_hi"])
    b.vline(10, 6, 10, p["body_lo"])
    b.hline(2, 10, 10, p["body_lo"])
    for x in (3, 5, 7):
        b.set(x, 3, p["shell_lo"])
    d.hline(7, 9, 8, T_PORT)
    d.set(9, 8, T_AMBER)
    _t_outline(d, 12, 12)
    return b, d


def turtle_side(p, front_left):
    b, d = Canvas(11, 12), Canvas(11, 12)
    tops = [3, 3, 3, 4, 5, 6, 6, 6, 6, 6, 6]
    if not front_left:
        tops = tops[::-1]
    for x in range(1, 10):
        t = tops[x]
        b.fill(x, 1, x, t, p["shell"])
        b.fill(x, t + 1, x, 10, p["body"])
        b.set(x, t + 1, p["body_hi"])
    b.hline(1, 9, 1, p["shell_hi"])
    b.vline(1, 1, tops[1], p["shell_hi"])
    b.vline(1, tops[1] + 1, 10, p["body_hi"])
    b.hline(2, 9, 10, p["body_lo"])
    b.vline(9, tops[9] + 2, 10, p["body_lo"])
    _t_outline(d, 11, 12)
    return b, d


def turtle_top(p):
    b, d = Canvas(12, 11), Canvas(12, 11)
    b.fill(1, 1, 10, 9, p["shell"])
    b.hline(1, 10, 1, p["shell_hi"])
    b.vline(1, 1, 9, p["shell_hi"])
    b.vline(10, 2, 9, p["shell_lo"])
    b.hline(2, 10, 9, p["shell_lo"])
    b.hline(3, 8, 3, p["shell_lo"])
    b.vline(3, 3, 7, p["shell_lo"])
    b.hline(4, 8, 7, p["shell_hi"])
    b.vline(8, 4, 7, p["shell_hi"])
    _t_outline(d, 12, 11)
    return b, d


def turtle_bottom(p):
    b, d = Canvas(12, 11), Canvas(12, 11)
    d.fill(0, 0, 11, 10, T_EDGE)
    for ox, oy in ((1, 1), (6, 1), (1, 6), (6, 6)):
        b.fill(ox, oy, ox + 3, oy + 2, p["body"])
        b.hline(ox, ox + 3, oy, p["body_hi"])
        b.hline(ox, ox + 3, oy + 2, p["body_lo"])
    for ox, oy in ((1, 1), (6, 1), (1, 6), (6, 6)):
        for y in range(oy, oy + 3):
            for x in range(ox, ox + 4):
                d.set(x, y, CLEAR)
        d.hline(ox + 1, ox + 2, oy + 1, T_DARK)
    return b, d


def turtle_backpack(p):
    b, d = Canvas(14, 11), Canvas(14, 11)
    b.fill(2, 0, 11, 1, p["shell"])
    b.hline(2, 11, 0, p["shell_lo"])
    b.hline(2, 11, 1, p["shell_hi"])
    b.fill(2, 9, 11, 10, p["shell_lo"])
    b.fill(0, 2, 1, 8, p["shell"])
    b.vline(0, 2, 8, p["shell_lo"])
    b.fill(12, 2, 13, 8, p["shell_lo"])
    b.fill(2, 2, 11, 8, p["body"])
    b.hline(2, 11, 2, p["body_hi"])
    b.vline(2, 2, 8, p["body_hi"])
    b.hline(3, 11, 8, p["body_lo"])
    b.vline(11, 3, 8, p["body_lo"])
    d.frame(4, 3, 9, 7, T_EDGE)
    d.hline(4, 9, 5, T_EDGE)
    d.fill(6, 5, 7, 6, T_DARK)
    d.set(6, 5, T_GLINT)
    return b, d


TURTLE_FACES = {
    "front": (turtle_front, (12, 12)),
    "back": (turtle_back, (12, 12)),
    "left": (lambda p: turtle_side(p, True), (11, 12)),
    "right": (lambda p: turtle_side(p, False), (11, 12)),
    "top": (turtle_top, (12, 11)),
    "bottom": (turtle_bottom, (12, 11)),
    "backpack": (turtle_backpack, (14, 11)),
}


def _place32(art):
    c = Canvas(32, 32)
    up = art.upscale(2)
    c.blit(up, 0, 0)
    return c


def _merge(b, d):
    out = b.copy()
    out.blit(d, 0, 0)
    return out


def build_turtles(A):
    for face, (fn, _) in TURTLE_FACES.items():
        for family in ("normal", "advanced"):
            b, d = fn(TURTLE[family])
            b.noise(0, 0, b.w - 1, b.h - 1, 2, zlib.crc32(("%s/%s" % (family, face)).encode()))
            A.tex(TARGET, "block/turtle_%s_%s" % (family, face), _place32(_merge(b, d)))
        b, d = fn(TURTLE["tint"])
        b.noise(0, 0, b.w - 1, b.h - 1, 1, zlib.crc32(("tint/%s" % face).encode()))
        A.tex(TARGET, "block/turtle_colour_body_%s" % face, _place32(b.map(lambda x, y, c: grey(c))))
        A.tex(TARGET, "block/turtle_colour_frame_%s" % face, _place32(d))
    A.preview("reskin_turtle_normal", [{"model": "computercraft:block/turtle_normal"}])
    A.preview("reskin_turtle_advanced", [{"model": "computercraft:block/turtle_advanced"}])
    A.preview("reskin_turtle_dyed", [{"model": "computercraft:block/turtle_colour", "tint": (80, 140, 220)}])

MODEM = {
    "normal": dict(base=C("#828282"), hi=C("#9d9d9d"), lo=C("#6a6a6a")),
    "advanced": dict(base=C("#ddd77a"), hi=C("#efeca6"), lo=C("#c2bb58")),
}
M_EDGE = C("#2b2b2b")
M_ARC = C("#2b2b2b")
M_RED = C("#a31212")
M_RED_LO = C("#7a0c0c")
M_DOT_OFF = C("#2b2b2b")
M_DOT_OFF_HI = C("#4d4d4d")
M_DOT_ON = C("#e02a2a")
M_DOT_ON_HI = C("#ff8080")
M_DOT_ON_LO = C("#a81616")


def modem_face(p, on, seed):
    c = Canvas(16, 16)
    ring = M_RED if on else M_EDGE
    c.frame(0, 0, 15, 15, ring)
    if on:
        for xy in ((0, 0), (15, 0), (0, 15), (15, 15)):
            c.set(xy[0], xy[1], M_RED_LO)
    c.hline(1, 14, 1, p["hi"])
    c.vline(1, 1, 14, p["base"])
    c.hline(1, 14, 14, p["lo"])
    c.vline(14, 1, 14, p["lo"])
    c.fill(2, 2, 13, 13, p["base"])
    c.noise(2, 2, 13, 13, 2, seed)
    c.hline(2, 13, 2, p["hi"])
    c.vline(2, 2, 13, p["hi"])
    c.hline(3, 13, 13, p["lo"])
    c.vline(13, 3, 13, p["lo"])
    for x0, curl in ((3, 4), (12, 11)):
        c.vline(x0, 5, 10, M_ARC)
        c.set(curl, 4, M_ARC)
        c.set(curl, 11, M_ARC)
    for x0, curl in ((5, 6), (10, 9)):
        c.vline(x0, 6, 9, M_ARC)
        c.set(curl, 5, M_ARC)
        c.set(curl, 10, M_ARC)
    if on:
        c.fill(7, 7, 8, 8, M_DOT_ON)
        c.set(7, 7, M_DOT_ON_HI)
        c.set(8, 8, M_DOT_ON_LO)
    else:
        c.fill(7, 7, 8, 8, M_DOT_OFF)
        c.set(7, 7, M_DOT_OFF_HI)
    return c


def modem_elements():
    return [
        Element([2, 2, 0], [14, 14, 2], {
            "north": F("back", [2, 2, 14, 14], cull="north"),
            "south": F("front", [2, 2, 14, 14]),
            "up": F("front", [2, 0, 14, 2]),
            "down": F("front", [2, 14, 14, 16]),
            "west": F("front", [0, 2, 2, 14]),
            "east": F("front", [14, 2, 16, 14]),
        }, name="plate"),
        Element([7, 7, 2], [9, 9, 3], {
            "south": F("front", [7, 7, 9, 9]),
            "up": F("front", [7, 7, 9, 8]),
            "down": F("front", [7, 8, 9, 9]),
            "west": F("front", [7, 7, 8, 9]),
            "east": F("front", [8, 7, 9, 9]),
        }, name="emitter"),
    ]


def build_modems(A):
    for family, p in MODEM.items():
        for on in (False, True):
            res = "block/wireless_modem_%s_face%s" % (family, "_on" if on else "")
            A.tex(TARGET, res, modem_face(p, on, 51 if family == "normal" else 53))
            name = "block/wireless_modem_%s_%s" % (family, "on" if on else "off")
            A.model(TARGET, Model(name, modem_elements(), {
                "back": "computercraft:block/modem_back",
                "front": "computercraft:" + res,
            }, parent="computercraft:block/modem"))
            A.preview("reskin_wireless_modem_%s_%s" % (family, "on" if on else "off"),
                      [{"model": "computercraft:" + name}])


def build(A):
    build_computers(A)
    build_turtles(A)
    build_modems(A)
    A.text_file(os.path.join(output.PACK, "pack.mcmeta"),
                '{\n  "pack": {\n    "pack_format": 15,\n    "description": "CC: Tweaked Next-Gen look"\n  }\n}\n')
    keys = [("pack", "block/computer_%s_%s" % (f, s)) for f in COMPUTER for s in ("front", "side", "top")]
    keys += [("pack", "block/computer_on"), ("pack", "block/computer_blink")]
    A.sheet("sheet_reskin_computers", TARGET, keys)
    tk = []
    for fam in ("normal", "advanced"):
        tk += [("pack", "block/turtle_%s_%s" % (fam, f)) for f in TURTLE_FACES]
    tk += [("pack", "block/turtle_colour_body_%s" % f) for f in TURTLE_FACES]
    tk += [("pack", "block/turtle_colour_frame_%s" % f) for f in TURTLE_FACES]
    A.sheet("sheet_reskin_turtles", TARGET, tk, zoom=4, cols=7)
    mk = [("pack", "block/wireless_modem_%s_face%s" % (f, s)) for f in MODEM for s in ("", "_on")]
    A.sheet("sheet_reskin_modems", TARGET, mk, zoom=10, cols=4)
