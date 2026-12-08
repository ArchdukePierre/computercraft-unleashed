import mcmodel as mc
from mcmodel import DIRS, Element, F, Model
from pixelart import Canvas, C

TARGET = "mod"
NS = "computercraft:"

G = dict(edge_hi=C("#3b3b3b"), edge=C("#2f2f2f"), edge_lo=C("#242424"),
         up=C("#828282"), up_hi=C("#9c9c9c"), up_lo=C("#6b6b6b"),
         lo=C("#b1b1b1"), lo_hi=C("#cdcdcd"), lo_lo=C("#959595"))
GOLD = dict(base=C("#ddd77a"), hi=C("#efeca6"), lo=C("#c2bb58"), dk=C("#9c953e"))
GR = [C("#17191b"), C("#212427"), C("#2c3034"), C("#3a3f44"), C("#4d535a")]
CY = [C("#0d2327"), C("#16454b"), C("#26737b"), C("#46bfcb"), C("#8eeef8"), C("#e4ffff")]
TE = [C("#0a201c"), C("#113f37"), C("#1b6f5f"), C("#2eae90"), C("#6be6c4"), C("#d4fff3")]
LED = dict(off=C("#2c372e"), off_lo=C("#232a24"), on=C("#7dff8c"), on_lo=C("#41d455"), on_hi=C("#d6ffdb"))
RED = dict(base=C("#b3302c"), hi=C("#d95a50"), lo=C("#7c1f1c"))
METAL = dict(base=C("#c3c7cc"), hi=C("#eef1f4"), lo=C("#8a9096"))
CONTACT = dict(base=C("#e0bf55"), hi=C("#f8e59c"), lo=C("#b08c2c"))
SCREEN_BG = C("#0c0d0e")
WHITE = C("#f4f4f4")


def swatch(x, y):
    return [x, y, x + 1, y + 1]


def _outline(c, w=16, h=16, edge_hi=None, edge_lo=None):
    c.hline(0, w - 1, 0, edge_hi or G["edge_hi"])
    c.vline(0, 0, h - 1, edge_hi or G["edge_hi"])
    c.hline(1, w - 1, h - 1, edge_lo or G["edge_lo"])
    c.vline(w - 1, 1, h - 1, edge_lo or G["edge_lo"])

TABLET_DISPLAY = {
    "gui": {"rotation": [12, -24, 0], "translation": [0, 0, 0], "scale": [0.95, 0.95, 0.95]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [-15, -20, 0], "translation": [1.13, 3.2, 1.13], "scale": [0.6, 0.6, 0.6]},
}


def tablet_front():
    c = Canvas(16, 16, GR[1])
    c.points([(0, 0)], G["up_hi"])
    c.points([(1, 0)], G["up"])
    c.points([(2, 0)], G["up_lo"])
    c.points([(0, 1)], GR[0])
    c.fill(3, 1, 12, 14, GR[1])
    c.hline(3, 12, 1, G["up_hi"])
    c.vline(3, 1, 14, G["up_hi"])
    c.hline(4, 12, 14, G["up_lo"])
    c.vline(12, 2, 14, G["up_lo"])
    c.set(3, 1, G["lo_hi"])
    c.set(7, 2, GR[0])
    c.set(8, 2, GR[2])
    c.hline(6, 9, 13, GR[3])
    c.fill(4, 3, 11, 12, SCREEN_BG)
    return c


def tablet_back():
    c = Canvas(16, 16, G["up"])
    c.points([(0, 0)], G["up_hi"])
    c.points([(1, 0)], G["up"])
    c.points([(2, 0)], G["up_lo"])
    c.fill(3, 1, 12, 14, G["up"])
    c.noise(3, 1, 12, 14, 2, 301)
    c.hline(3, 12, 1, G["up_hi"])
    c.vline(3, 1, 14, G["up_hi"])
    c.hline(4, 12, 14, G["up_lo"])
    c.vline(12, 2, 14, G["up_lo"])
    c.fill(6, 5, 9, 8, G["up_lo"])
    c.hline(6, 9, 8, G["up_hi"])
    c.vline(9, 5, 8, G["up_hi"])
    c.points([(7, 6), (8, 7)], G["lo_hi"])
    for x in (5, 7, 9):
        c.set(x, 12, G["edge"])
        c.set(x + 1, 12, G["up_hi"])
    return c


def tablet_screen(linked, blink=True):
    c = Canvas(16, 16, SCREEN_BG)
    if not linked:
        c.points([(0, 0)], LED["off"])
        c.points([(1, 0)], LED["off_lo"])
        for x, y in ((11, 3), (10, 4), (9, 5), (8, 6)):
            c.set(x, y, C("#16191c"))
        for x, y in ((11, 4), (10, 5), (9, 6), (11, 5), (10, 3)):
            c.set(x, y, C("#121417"))
        return c
    c.fill(4, 3, 11, 12, C("#0a1012"))
    c.points([(0, 0)], LED["on"])
    c.points([(1, 0)], LED["on_lo"])
    c.hline(4, 11, 3, C("#14363b"))
    c.set(11, 3, LED["on"])
    c.set(10, 3, C("#1f5a61"))
    c.hline(5, 9, 5, C("#5c6b6e"))
    c.hline(5, 7, 7, C("#3f4b4d"))
    c.points([(5, 9), (6, 10), (5, 11)], WHITE)
    if blink:
        c.hline(8, 9, 11, WHITE)
    return c


def tablet_elements(linked):
    g = linked
    sw_top, sw_side, sw_bot, sw_wall = swatch(0, 0), swatch(1, 0), swatch(2, 0), swatch(0, 1)
    return [
        Element([3, 1, 7.5], [13, 15, 8.5], {
            "north": F("back"),
            "up": F("back", sw_top), "down": F("back", sw_bot),
            "west": F("back", sw_side), "east": F("back", sw_side),
        }, name="shell"),
        Element([3, 13, 8.5], [13, 15, 9], {
            "south": F("front"), "up": F("front", sw_top),
            "west": F("front", sw_side), "east": F("front", sw_side), "down": F("front", sw_wall),
        }, name="bezel_top"),
        Element([3, 1, 8.5], [13, 3, 9], {
            "south": F("front"), "down": F("front", sw_bot),
            "west": F("front", sw_side), "east": F("front", sw_side), "up": F("front", sw_wall),
        }, name="bezel_bottom"),
        Element([3, 3, 8.5], [4, 13, 9], {
            "south": F("front"), "west": F("front", sw_side), "east": F("front", sw_wall),
        }, name="bezel_left"),
        Element([12, 3, 8.5], [13, 13, 9], {
            "south": F("front"), "east": F("front", sw_side), "west": F("front", sw_wall),
        }, name="bezel_right"),
        Element([4, 3, 8.5], [12, 13, 8.5], {"south": F("screen", glow=g)}, name="screen"),
        Element([10, 13.5, 9], [11, 14.5, 9.25], {
            "south": F("screen", swatch(0, 0), glow=g),
            "up": F("screen", swatch(1, 0), glow=g), "down": F("screen", swatch(1, 0), glow=g),
            "west": F("screen", swatch(1, 0), glow=g), "east": F("screen", swatch(1, 0), glow=g),
        }, name="status_led"),
    ]


def build_tablet(A):
    A.tex(TARGET, "item/code_tablet_front", tablet_front())
    A.tex(TARGET, "item/code_tablet_back", tablet_back())
    A.tex(TARGET, "item/code_tablet_screen", tablet_screen(False))
    A.tex(TARGET, "item/code_tablet_screen_linked", [tablet_screen(True, True), tablet_screen(True, False)],
          frametime=8, order=[0, 1])
    tex = {"particle": NS + "item/code_tablet_back", "front": NS + "item/code_tablet_front",
           "back": NS + "item/code_tablet_back"}
    A.model(TARGET, Model("item/code_tablet", tablet_elements(False),
                          dict(tex, screen=NS + "item/code_tablet_screen"),
                          disp=TABLET_DISPLAY, gui_light="front",
                          overrides=[{"predicate": {"computercraft:linked": 1},
                                      "model": "computercraft:item/code_tablet_linked"}]))
    A.model(TARGET, Model("item/code_tablet_linked", tablet_elements(True),
                          dict(tex, screen=NS + "item/code_tablet_screen_linked"),
                          disp=TABLET_DISPLAY, gui_light="front", emissive="screen"))
    A.preview("new_code_tablet", [{"model": NS + "item/code_tablet"}])
    A.preview("new_code_tablet_linked", [{"model": NS + "item/code_tablet_linked"}], frame=0)

ANALYZER_DISPLAY = {
    "gui": {"rotation": [10, -20, -30], "translation": [0.5, -0.5, 0], "scale": [0.95, 0.95, 0.95]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [-10, -15, 10], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
}


def analyzer_front():
    c = Canvas(16, 16, GR[1])
    c.points([(0, 0)], GOLD["hi"])
    c.points([(1, 0)], GOLD["base"])
    c.points([(2, 0)], GOLD["lo"])
    c.points([(3, 0)], GR[0])
    c.points([(0, 1)], RED["hi"])
    c.points([(1, 1)], RED["base"])
    c.points([(2, 1)], RED["lo"])
    c.points([(0, 2)], METAL["hi"])
    c.points([(1, 2)], METAL["base"])
    c.points([(2, 2)], METAL["lo"])
    c.points([(0, 3)], C("#2a2a2a"))
    c.points([(1, 3)], C("#202020"))
    c.points([(2, 3)], C("#3c3c3c"))
    c.fill(4, 6, 11, 14, GOLD["base"])
    c.hline(4, 11, 6, GOLD["hi"])
    c.vline(4, 6, 14, GOLD["hi"])
    c.hline(5, 11, 14, GOLD["lo"])
    c.vline(11, 7, 14, GOLD["lo"])
    c.fill(5, 11, 10, 13, GR[1])
    c.points([(5, 12), (7, 12)], C("#a9adb2"))
    c.points([(5, 13), (7, 13)], GR[0])
    c.fill(9, 12, 10, 13, METAL["base"])
    c.set(9, 12, METAL["hi"])
    c.set(10, 13, METAL["lo"])
    c.fill(5, 7, 10, 10, SCREEN_BG)
    return c


def analyzer_back():
    c = Canvas(16, 16, GOLD["base"])
    c.points([(0, 0)], GOLD["hi"])
    c.points([(1, 0)], GOLD["base"])
    c.points([(2, 0)], GOLD["lo"])
    c.fill(4, 6, 11, 14, GOLD["base"])
    c.noise(4, 6, 11, 14, 2, 411)
    c.hline(4, 11, 6, GOLD["hi"])
    c.vline(4, 6, 14, GOLD["hi"])
    c.hline(5, 11, 14, GOLD["lo"])
    c.vline(11, 7, 14, GOLD["lo"])
    c.fill(5, 8, 10, 12, GR[2])
    c.hline(5, 10, 8, GR[3])
    c.points([(6, 10), (9, 10)], C("#8a9096"))
    return c


def analyzer_screen_frames(n=4):
    wave = [1, 1, 0, 0]
    trace, grid, bg = C("#6dff7f"), C("#123a1c"), C("#06100a")
    frames = []
    for k in range(n):
        c = Canvas(16, 16, bg)
        for col in range(6):
            x = 5 + col
            if col % 2 == 0:
                c.set(x, 9, grid)
            v = wave[(col + k) % 4]
            prev = wave[(col + k - 1) % 4]
            c.set(x, 8 if v else 10, trace)
            if v != prev:
                c.fill(x, 8, x, 10, trace)
        c.set(10, 7, C("#ffcb4a"))
        frames.append(c)
    return frames


def analyzer_elements():
    sw_gold_top, sw_gold, sw_gold_bot, sw_wall = swatch(0, 0), swatch(1, 0), swatch(2, 0), swatch(3, 0)
    red_hi, red, red_lo = swatch(0, 1), swatch(1, 1), swatch(2, 1)
    m_hi, m, m_lo = swatch(0, 2), swatch(1, 2), swatch(2, 2)
    rub, rub_lo, rub_hi = swatch(0, 3), swatch(1, 3), swatch(2, 3)
    return [
        Element([4, 1, 7], [12, 10, 8.5], {
            "north": F("back"),
            "up": F("front", sw_gold_top), "down": F("front", sw_gold_bot),
            "west": F("front", sw_gold), "east": F("front", sw_gold),
        }, name="holster"),
        Element([4, 9, 8.5], [12, 10, 9], {
            "south": F("front"), "up": F("front", sw_gold_top), "down": F("front", sw_wall),
            "west": F("front", sw_gold), "east": F("front", sw_gold),
        }, name="lip_top"),
        Element([4, 1, 8.5], [12, 5, 9], {
            "south": F("front"), "down": F("front", sw_gold_bot), "up": F("front", sw_wall),
            "west": F("front", sw_gold), "east": F("front", sw_gold),
        }, name="face_plate"),
        Element([4, 5, 8.5], [5, 9, 9], {
            "south": F("front"), "west": F("front", sw_gold), "east": F("front", sw_wall),
        }, name="lip_left"),
        Element([11, 5, 8.5], [12, 9, 9], {
            "south": F("front"), "east": F("front", sw_gold), "west": F("front", sw_wall),
        }, name="lip_right"),
        Element([5, 5, 8.5], [11, 9, 8.5], {"south": F("screen", glow=True)}, name="screen"),
        Element([6, 10, 7.25], [10, 11, 8.75], {
            "up": F("front", rub_hi), "north": F("front", rub), "south": F("front", rub),
            "west": F("front", rub_lo), "east": F("front", rub_lo),
        }, name="probe_socket"),
        Element([7.5, 11, 7.5], [8.5, 14, 8.5], {
            "up": F("front", red_hi), "north": F("front", red), "south": F("front", red),
            "west": F("front", red_lo), "east": F("front", red_lo),
        }, name="probe"),
        Element([7.75, 14, 7.75], [8.25, 16, 8.25], {
            "up": F("front", m_hi), "north": F("front", m), "south": F("front", m),
            "west": F("front", m_lo), "east": F("front", m_lo),
        }, name="probe_tip"),
        Element([7.5, 0, 7.5], [8.5, 1, 8.5], {
            "down": F("front", rub_lo), "north": F("front", rub), "south": F("front", rub),
            "west": F("front", rub_lo), "east": F("front", rub_lo),
        }, name="lead"),
    ]


def build_analyzer(A):
    A.tex(TARGET, "item/logic_analyzer", analyzer_front())
    A.tex(TARGET, "item/logic_analyzer_back", analyzer_back())
    A.tex(TARGET, "item/logic_analyzer_screen", analyzer_screen_frames(), frametime=3)
    A.model(TARGET, Model("item/logic_analyzer", analyzer_elements(), {
        "particle": NS + "item/logic_analyzer",
        "front": NS + "item/logic_analyzer",
        "back": NS + "item/logic_analyzer_back",
        "screen": NS + "item/logic_analyzer_screen",
    }, disp=ANALYZER_DISPLAY, gui_light="front", emissive="screen"))
    A.preview("new_logic_analyzer", [{"model": NS + "item/logic_analyzer"}])

def fiber_case():
    c = Canvas(16, 16, GR[2])
    c.points([(0, 0)], C("#a3a3a3"))
    c.points([(1, 0)], C("#2a2e33"))
    c.points([(2, 0)], C("#8a8a8a"))
    c.fill(5, 5, 10, 10, G["up"])
    c.hline(5, 10, 5, G["up_hi"])
    c.vline(5, 5, 10, G["up_hi"])
    c.hline(6, 10, 10, G["up_lo"])
    c.vline(10, 6, 10, G["up_lo"])
    c.fill(7, 7, 8, 8, GR[1])
    c.points([(6, 6), (9, 6), (6, 9), (9, 9)], G["lo_hi"])
    c.fill(0, 10, 5, 15, G["lo"])
    c.hline(0, 5, 10, G["lo_hi"])
    c.vline(0, 10, 15, G["lo_hi"])
    c.hline(1, 5, 15, G["lo_lo"])
    c.vline(5, 11, 15, G["lo_lo"])
    c.fill(1, 11, 4, 14, G["up_lo"])
    c.fill(2, 12, 3, 13, CY[2])
    return c


def fiber_strand(active, k=0):
    c = Canvas(16, 16, CY[1])
    if not active:
        for r in range(4):
            c.set(0, r, CY[2])
            c.set(1, r, C("#1f626a"))
        c.fill(4, 0, 5, 1, CY[2])
        c.set(4, 0, C("#3a99a3"))
        c.set(6, 0, C("#1f626a"))
        return c
    for r in range(4):
        c.set(0, r, C("#72e4ef"))
        c.set(1, r, C("#4cc5d2"))
    c.set(0, k, CY[5])
    c.set(1, k, C("#b8f6fd"))
    nub = CY[5] if k == 0 else CY[4]
    c.fill(4, 0, 5, 1, nub)
    c.set(5, 1, CY[3])
    c.set(6, 0, CY[3])
    return c


def fiber_core_elements():
    els = [Element([5, 5, 5], [11, 11, 11], {d: F("case") for d in DIRS}, name="core")]
    nub = lambda frm, to, face: Element(frm, to, dict(
        {d: F("strand", swatch(6, 0)) for d in DIRS if d not in (face, mc_opposite(face))},
        **{face: F("strand", [4, 0, 6, 2])}), name="led_" + face)
    els.append(nub([7, 7, 4.8], [9, 9, 5], "north"))
    els.append(nub([7, 7, 11], [9, 9, 11.2], "south"))
    els.append(nub([4.8, 7, 7], [5, 9, 9], "west"))
    els.append(nub([11, 7, 7], [11.2, 9, 9], "east"))
    els.append(nub([7, 4.8, 7], [9, 5, 9], "down"))
    els.append(nub([7, 11, 7], [9, 11.2, 9], "up"))
    return els


def mc_opposite(d):
    return {"north": "south", "south": "north", "west": "east", "east": "west", "up": "down", "down": "up"}[d]


def fiber_arm_elements():
    rail = swatch(1, 0)
    edge, edge_lo = swatch(0, 0), swatch(2, 0)
    along_v = lambda c: (c[0] - 7, 5 - c[2])
    along_h = lambda c: (c[1] - 7, 5 - c[2])
    return [
        Element([5, 5, 0], [11, 11, 1], {
            "north": F("case", region=(0, 10), cull="north"), "south": F("case", region=(0, 10)),
            "up": F("case", edge), "west": F("case", edge),
            "down": F("case", edge_lo), "east": F("case", edge_lo),
        }, name="flange"),
        Element([6, 6, 1], [7, 7, 5], {"down": F("case", rail), "west": F("case", rail)}, name="rail_dw"),
        Element([9, 6, 1], [10, 7, 5], {"down": F("case", rail), "east": F("case", rail)}, name="rail_de"),
        Element([6, 9, 1], [7, 10, 5], {"up": F("case", rail), "west": F("case", rail)}, name="rail_uw"),
        Element([9, 9, 1], [10, 10, 5], {"up": F("case", rail), "east": F("case", rail)}, name="rail_ue"),
        Element([7, 6, 1], [9, 10, 5], {"up": F("strand", along=along_v), "down": F("strand", along=along_v)},
                name="strands_v"),
        Element([6, 7, 1], [10, 9, 5], {"west": F("strand", along=along_h), "east": F("strand", along=along_h)},
                name="strands_h"),
    ]


def _glow(els):
    for e in els:
        for f in e.faces.values():
            if f.tex == "strand":
                f.glow = True
    return els


def build_fiber(A):
    A.tex(TARGET, "block/fiber_cable", fiber_case())
    A.tex(TARGET, "block/fiber_cable_strand", fiber_strand(False))
    A.tex(TARGET, "block/fiber_cable_strand_active", [fiber_strand(True, k) for k in range(4)],
          frametime=3, preview_frame=1)
    idle = {"particle": NS + "block/fiber_cable", "case": NS + "block/fiber_cable",
            "strand": NS + "block/fiber_cable_strand"}
    live = dict(idle, strand=NS + "block/fiber_cable_strand_active")
    A.model(TARGET, Model("block/fiber_cable_core", fiber_core_elements(), idle, parent="block/block"))
    A.model(TARGET, Model("block/fiber_cable_core_active", _glow(fiber_core_elements()), live,
                          parent="block/block", emissive="strand"))
    A.model(TARGET, Model("block/fiber_cable_arm", fiber_arm_elements(), idle, parent="block/block"))
    A.model(TARGET, Model("block/fiber_cable_arm_active", _glow(fiber_arm_elements()), live,
                          parent="block/block", emissive="strand"))
    item_els = fiber_core_elements()
    item_els += fiber_arm_elements()
    item_els += [mc.rotate_element(e, "y", 180) for e in fiber_arm_elements()]
    A.model(TARGET, Model("item/fiber_cable", item_els, idle, parent="block/block", disp=mc.display()))

    parts = []
    for active in (False, True):
        parts.append(({"active": str(active).lower()},
                      NS + "block/fiber_cable_core" + ("_active" if active else ""), 0, 0))
    mp = [{"when": w, "apply": dict({"model": m})} for w, m, _, _ in parts]
    for d, x, y in (("north", 0, 0), ("east", 0, 90), ("south", 0, 180), ("west", 0, 270),
                    ("up", 270, 0), ("down", 90, 0)):
        for active in (False, True):
            ap = {"model": NS + "block/fiber_cable_arm" + ("_active" if active else "")}
            if x:
                ap["x"] = x
            if y:
                ap["y"] = y
            mp.append({"when": {d: "true", "active": str(active).lower()}, "apply": ap})
    A.blockstate(TARGET, "fiber_cable", {"multipart": mp})

    A.preview("new_fiber_cable_item", [{"model": NS + "item/fiber_cable"}])
    A.preview("new_fiber_cable_core", [{"model": NS + "block/fiber_cable_core"}],
              disp=mc.BLOCK_DISPLAY["gui"])
    A.preview("new_fiber_cable_core_active", [{"model": NS + "block/fiber_cable_core_active"}],
              disp=mc.BLOCK_DISPLAY["gui"])
    A.preview("new_fiber_cable_arm", [{"model": NS + "block/fiber_cable_arm"},
                                      {"model": NS + "block/fiber_cable_core"}], disp=mc.BLOCK_DISPLAY["gui"])
    A.preview("new_fiber_cable_arm_active", [{"model": NS + "block/fiber_cable_arm_active"},
                                             {"model": NS + "block/fiber_cable_core_active"}],
              disp=mc.BLOCK_DISPLAY["gui"])
    A.preview("new_fiber_cable_network", fiber_network_parts(), mode="world", size=480)


ARM_ROT = {"north": (0, 0), "east": (0, 90), "south": (0, 180), "west": (0, 270), "up": (270, 0), "down": (90, 0)}


def fiber_network_parts():
    layout = [
        ((0, 0, 0), ("east", "south"), False),
        ((1, 0, 0), ("west", "east"), False),
        ((2, 0, 0), ("west", "east", "up"), True),
        ((3, 0, 0), ("west", "north"), True),
        ((3, 0, -1), ("south",), True),
        ((2, 1, 0), ("down", "up"), True),
        ((0, 0, 1), ("north",), False),
    ]
    parts = []
    for (bx, by, bz), arms, active in layout:
        suffix = "_active" if active else ""
        parts.append({"model": NS + "block/fiber_cable_core" + suffix, "offset": (bx, by, bz)})
        for a in arms:
            x, y = ARM_ROT[a]
            parts.append({"model": NS + "block/fiber_cable_arm" + suffix, "x": x, "y": y, "offset": (bx, by, bz)})
    return parts

def relay_side():
    c = Canvas(16, 16, GOLD["base"])
    c.noise(0, 0, 15, 15, 2, 501)
    c.hline(0, 15, 0, G["edge_hi"])
    c.hline(1, 14, 1, GOLD["hi"])
    c.hline(1, 14, 2, GOLD["lo"])
    c.hline(1, 14, 13, GOLD["hi"])
    for x in range(3, 13, 2):
        c.set(x, 14, GOLD["dk"])
    c.hline(0, 15, 15, G["edge_lo"])
    for y in (0, 1, 2, 13, 14, 15):
        c.set(0, y, G["edge_hi"])
        c.set(15, y, G["edge_lo"])
    c.vline(0, 3, 12, GOLD["hi"])
    c.vline(15, 3, 12, GOLD["lo"])
    c.fill(1, 3, 14, 12, GOLD["base"])
    c.points([(4, 6)], GOLD["hi"])
    c.points([(5, 6)], GOLD["base"])
    c.points([(6, 6)], GOLD["lo"])
    c.points([(7, 6)], GR[2])
    return c


def relay_top():
    c = Canvas(16, 16, GOLD["base"])
    c.noise(1, 1, 14, 14, 2, 503)
    c.hline(1, 14, 1, GOLD["hi"])
    c.vline(1, 1, 14, GOLD["hi"])
    c.hline(2, 14, 14, GOLD["lo"])
    c.vline(14, 2, 14, GOLD["lo"])
    disc = [(x, y) for y in range(4, 12) for x in range(4, 12)
            if (x - 7.5) ** 2 + (y - 7.5) ** 2 <= 14.5]
    for x, y in disc:
        c.set(x, y, GR[1])
    for x, y in disc:
        if (x - 1, y) not in disc or (x, y - 1) not in disc:
            c.set(x, y, GR[0])
        if (x + 1, y) not in disc or (x, y + 1) not in disc:
            c.set(x, y, GR[3])
    c.fill(7, 7, 8, 8, TE[3])
    c.set(7, 7, TE[4])
    c.set(8, 8, TE[2])
    _outline(c)
    return c


def relay_inner(on):
    c = Canvas(16, 16, GR[2])
    c.noise(0, 0, 15, 15, 2, 505)
    ring = TE[4] if on else TE[2]
    ring_lo = TE[3] if on else TE[1]
    for i in range(3, 13):
        for x, y in ((i, 3), (i, 12), (3, i), (12, i)):
            c.set(x, y, ring_lo if i in (3, 12) or i % 3 == 0 else ring)
    c.frame(2, 2, 13, 13, GR[1])
    c.fill(6, 6, 9, 9, GR[1])
    c.fill(7, 7, 8, 8, GOLD["lo"])
    return c


def relay_core(on, k=0):
    c = Canvas(16, 16, TE[0])
    ramp = [TE[5], TE[4], TE[3], TE[2]] if on else [TE[2], TE[2], TE[1], TE[0]]
    for y in range(4, 12):
        for x in range(4, 12):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            c.set(x, y, ramp[0] if d < 1.6 else ramp[1] if d < 2.7 else ramp[2] if d < 3.6 else ramp[3])
    if on:
        spots = [(5, 6), (6, 5), (9, 5), (10, 6), (10, 9), (6, 10)]
        c.set(*spots[k % len(spots)], TE[5])
    else:
        c.set(6, 6, TE[3])
    return c


def relay_elements(on):
    gold_hi, gold, gold_lo = swatch(4, 6), swatch(5, 6), swatch(6, 6)
    els = [
        Element([0, 0, 0], [16, 3, 16], {
            "down": F("top", cull="down"), "up": F("inner"),
            "north": F("side", cull="north"), "south": F("side", cull="south"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
        }, name="base"),
        Element([0, 13, 0], [16, 16, 16], {
            "up": F("top", cull="up"), "down": F("inner"),
            "north": F("side", cull="north"), "south": F("side", cull="south"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
        }, name="cap"),
    ]
    for (x, z) in ((0, 0), (15, 0), (0, 15), (15, 15)):
        faces = {}
        for d in ("north", "south", "west", "east"):
            outer = mc.on_boundary(d, (x, 3, z), (x + 1, 13, z + 1))
            faces[d] = F("side", cull=d) if outer else F("side", gold_lo if d in ("east", "south") else gold)
        els.append(Element([x, 3, z], [x + 1, 13, z + 1], faces, name="pillar"))
    for frm, to, name in (([5, 4, 5], [11, 12, 11], "orb_y"), ([4, 5, 5], [12, 11, 11], "orb_x"),
                          ([5, 5, 4], [11, 11, 12], "orb_z")):
        els.append(Element(frm, to, {d: F("core", glow=on) for d in DIRS}, name=name))
    for y0, name in ((3, "pin_low"), (12, "pin_high")):
        els.append(Element([7, y0, 7], [9, y0 + 1, 9], {
            "north": F("side", gold), "south": F("side", gold),
            "west": F("side", gold_lo), "east": F("side", gold_lo),
        }, name=name))
    return els


def build_relay(A):
    A.tex(TARGET, "block/quantum_relay_side", relay_side())
    A.tex(TARGET, "block/quantum_relay_top", relay_top())
    A.tex(TARGET, "block/quantum_relay_inner", relay_inner(False))
    A.tex(TARGET, "block/quantum_relay_inner_on", relay_inner(True))
    A.tex(TARGET, "block/quantum_relay_core", relay_core(False))
    A.tex(TARGET, "block/quantum_relay_core_on", [relay_core(True, k) for k in range(6)], frametime=4)
    base = {"particle": NS + "block/quantum_relay_side", "side": NS + "block/quantum_relay_side",
            "top": NS + "block/quantum_relay_top"}
    A.model(TARGET, Model("block/quantum_relay", relay_elements(False),
                          dict(base, inner=NS + "block/quantum_relay_inner", core=NS + "block/quantum_relay_core"),
                          parent="block/block", disp=mc.display()))
    A.model(TARGET, Model("block/quantum_relay_on", relay_elements(True),
                          dict(base, inner=NS + "block/quantum_relay_inner_on",
                               core=NS + "block/quantum_relay_core_on"),
                          parent="block/block", disp=mc.display(), emissive="core"))
    A.blockstate(TARGET, "quantum_relay", mc.variants_blockstate([
        ({"on": "false"}, NS + "block/quantum_relay", 0, 0),
        ({"on": "true"}, NS + "block/quantum_relay_on", 0, 0),
    ]))
    A.model(TARGET, Model("item/quantum_relay", parent=NS + "block/quantum_relay"))
    A.preview("new_quantum_relay", [{"model": NS + "block/quantum_relay"}])
    A.preview("new_quantum_relay_on", [{"model": NS + "block/quantum_relay_on"}])

def dock_front():
    c = Canvas(16, 16, G["up"])
    c.fill(1, 1, 14, 12, G["up"])
    c.fill(1, 13, 14, 14, G["lo"])
    c.noise(1, 1, 14, 14, 2, 601)
    c.hline(1, 14, 1, G["up_hi"])
    c.vline(1, 1, 12, G["up_hi"])
    c.vline(14, 2, 12, G["up_lo"])
    c.hline(1, 14, 13, G["lo_hi"])
    c.vline(1, 13, 14, G["lo_hi"])
    c.hline(2, 14, 14, G["lo_lo"])
    c.vline(14, 14, 14, G["lo_lo"])
    for x in (4, 7, 10):
        c.hline(x, x + 1, 3, G["edge"])
        c.hline(x, x + 1, 4, G["up_hi"])
    c.hline(3, 12, 5, G["up_lo"])
    c.fill(3, 6, 12, 12, C("#3c3f42"))
    c.hline(3, 12, 6, C("#2a2c2e"))
    c.vline(3, 6, 12, C("#2a2c2e"))
    for x0 in (4, 10):
        c.fill(x0, 9, x0 + 1, 10, CONTACT["base"])
        c.set(x0, 9, CONTACT["hi"])
        c.set(x0 + 1, 10, CONTACT["lo"])
    c.hline(6, 9, 11, C("#46494d"))
    _outline(c)
    return c


def dock_side():
    c = Canvas(16, 16, G["up"])
    c.fill(1, 1, 14, 8, G["up"])
    c.fill(1, 9, 14, 14, G["lo"])
    c.noise(1, 1, 14, 14, 2, 603)
    c.hline(1, 14, 1, G["up_hi"])
    c.vline(1, 1, 8, G["up_hi"])
    c.vline(14, 2, 8, G["up_lo"])
    c.hline(2, 14, 8, G["up_lo"])
    c.hline(1, 14, 9, G["lo_hi"])
    c.vline(1, 9, 14, G["lo_hi"])
    c.hline(2, 14, 14, G["lo_lo"])
    c.vline(14, 10, 14, G["lo_lo"])
    for j in range(2):
        for i in range(4):
            c.set(5 + 2 * i, 3 + 2 * j, C("#585858"))
            c.set(5 + 2 * i, 4 + 2 * j, G["up_hi"])
    c.fill(7, 11, 8, 12, G["edge"])
    c.set(7, 11, C("#e0782f"))
    _outline(c)
    return c


def dock_top():
    c = Canvas(16, 16, G["lo"])
    c.noise(1, 1, 14, 14, 2, 605)
    c.hline(1, 14, 1, G["lo_hi"])
    c.vline(1, 1, 14, G["lo_hi"])
    c.hline(2, 14, 14, G["lo_lo"])
    c.vline(14, 2, 14, G["lo_lo"])
    for i in (2, 6, 10):
        for j in (2, 6, 10):
            c.fill(i, j, i + 2, j + 2, G["up"])
            c.hline(i, i + 2, j, G["up_lo"])
            c.vline(i, j, j + 2, G["up_lo"])
    _outline(c)
    return c


def dock_bottom():
    c = Canvas(16, 16, G["up_lo"])
    c.noise(1, 1, 14, 14, 2, 607)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        c.fill(x, y, x + 1, y + 1, G["edge"])
    _outline(c)
    return c


def dock_light(on, k=0):
    c = Canvas(16, 16, LED["off"])
    if not on:
        c.points([(0, 0)], LED["off_lo"])
        c.hline(5, 10, 7, LED["off"])
        c.set(5, 7, C("#37443a"))
        return c
    c.fill(0, 0, 15, 15, LED["on_lo"])
    c.hline(5, 10, 7, LED["on"])
    c.set(5 + k % 6, 7, LED["on_hi"])
    return c


def dock_elements(lit):
    n = "north"
    els = [
        Element([0, 0, 1], [16, 16, 16], {
            "up": F("top", cull="up"), "down": F("bottom", cull="down"),
            "south": F("side", cull="south"), "west": F("side", cull="west"), "east": F("side", cull="east"),
        }, name="case"),
        Element([0, 10, 0], [16, 16, 1], {
            "north": F("front", cull=n), "up": F("top", cull="up"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
            "down": F("front", [16, 5, 0, 6], cull=n),
        }, name="front_top"),
        Element([0, 0, 0], [16, 3, 1], {
            "north": F("front", cull=n), "down": F("bottom", cull="down"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
            "up": F("front", [16, 13, 0, 14], cull=n),
        }, name="front_bottom"),
        Element([0, 3, 0], [3, 10, 1], {
            "north": F("front", cull=n), "west": F("side", cull="west"),
            "east": F("front", [13, 6, 14, 13], cull=n),
        }, name="front_right"),
        Element([13, 3, 0], [16, 10, 1], {
            "north": F("front", cull=n), "east": F("side", cull="east"),
            "west": F("front", [2, 6, 3, 13], cull=n),
        }, name="front_left"),
        Element([3, 3, 1], [13, 10, 1], {"north": F("front", cull=n)}, name="bay"),
    ]
    for x0, name in ((4, "contact_right"), (10, "contact_left")):
        u = 16 - (x0 + 2)
        els.append(Element([x0, 5, 0], [x0 + 2, 7, 1], {
            "north": F("front", cull=n),
            "up": F("front", [u, 9, u + 2, 10], cull=n), "down": F("front", [u, 10, u + 2, 11], cull=n),
            "west": F("front", [u + 1, 9, u + 2, 11], cull=n), "east": F("front", [u, 9, u + 1, 11], cull=n),
        }, name=name))
    els.append(Element([5, 8, 0.8], [11, 9, 1], {
        "north": F("light", cull=n, glow=lit),
        "up": F("light", swatch(0, 0), cull=n, glow=lit), "down": F("light", swatch(0, 0), cull=n, glow=lit),
        "west": F("light", swatch(0, 0), cull=n, glow=lit), "east": F("light", swatch(0, 0), cull=n, glow=lit),
    }, name="status_light"))
    return els


def build_dock(A):
    A.tex(TARGET, "block/turtle_dock_front", dock_front())
    A.tex(TARGET, "block/turtle_dock_side", dock_side())
    A.tex(TARGET, "block/turtle_dock_top", dock_top())
    A.tex(TARGET, "block/turtle_dock_bottom", dock_bottom())
    A.tex(TARGET, "block/turtle_dock_light", dock_light(False))
    A.tex(TARGET, "block/turtle_dock_light_on", [dock_light(True, k) for k in range(6)], frametime=3)
    base = {"particle": NS + "block/turtle_dock_front", "front": NS + "block/turtle_dock_front",
            "side": NS + "block/turtle_dock_side", "top": NS + "block/turtle_dock_top",
            "bottom": NS + "block/turtle_dock_bottom"}
    A.model(TARGET, Model("block/turtle_dock", dock_elements(False),
                          dict(base, light=NS + "block/turtle_dock_light"), parent="block/block", disp=mc.display()))
    A.model(TARGET, Model("block/turtle_dock_docked", dock_elements(True),
                          dict(base, light=NS + "block/turtle_dock_light_on"), parent="block/block",
                          disp=mc.display(), emissive="light"))
    v = []
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        v.append(({"docked": "false", "facing": facing}, NS + "block/turtle_dock", 0, y))
        v.append(({"docked": "true", "facing": facing}, NS + "block/turtle_dock_docked", 0, y))
    A.blockstate(TARGET, "turtle_dock", mc.variants_blockstate(v))
    A.model(TARGET, Model("item/turtle_dock", parent=NS + "block/turtle_dock"))
    A.preview("new_turtle_dock", [{"model": NS + "block/turtle_dock"}])
    A.preview("new_turtle_dock_docked", [{"model": NS + "block/turtle_dock_docked"}], frame=2)

HOLO_GUI = {"rotation": [30, 225, 0], "translation": [0, 2, 0], "scale": [0.625, 0.625, 0.625]}


def holo_front(front):
    c = Canvas(16, 16, GR[2])
    c.fill(1, 11, 14, 13, G["up"])
    c.hline(1, 14, 11, G["up_hi"])
    c.hline(1, 14, 13, G["up_lo"])
    c.vline(1, 11, 13, G["up_hi"])
    c.vline(14, 11, 13, G["up_lo"])
    if front:
        c.hline(3, 12, 12, GR[1])
        c.set(2, 12, G["edge"])
        c.set(13, 12, G["edge"])
    else:
        for x in (4, 6, 8, 10):
            c.set(x, 12, G["edge"])
            c.set(x + 1, 12, G["up_hi"])
    c.fill(0, 14, 15, 15, GR[2])
    c.hline(0, 15, 14, GR[3])
    c.hline(0, 15, 15, GR[1])
    c.vline(0, 14, 15, GR[3])
    c.vline(15, 14, 15, GR[1])
    return c


def holo_top():
    c = Canvas(16, 16, GR[2])
    c.frame(0, 0, 15, 15, GR[3])
    c.hline(1, 15, 15, GR[1])
    c.vline(15, 1, 15, GR[1])
    c.fill(1, 1, 14, 14, G["up"])
    c.hline(1, 14, 1, G["up_hi"])
    c.vline(1, 1, 14, G["up_hi"])
    c.hline(2, 14, 14, G["up_lo"])
    c.vline(14, 2, 14, G["up_lo"])
    c.fill(2, 2, 13, 13, C("#1b1f23"))
    for i in (4, 7, 10):
        c.hline(2, 13, i, C("#232b31"))
        c.vline(i, 2, 13, C("#232b31"))
    c.hline(2, 13, 2, C("#141619"))
    c.vline(2, 2, 13, C("#141619"))
    return c


def holo_bottom():
    c = Canvas(16, 16, GR[2])
    c.noise(0, 0, 15, 15, 2, 701)
    c.frame(0, 0, 15, 15, GR[1])
    return c


def holo_emitter(on, k=0):
    c = Canvas(16, 16, C("#263236"))
    c.points([(0, 0)], C("#263236"))
    c.frame(5, 5, 10, 10, G["lo"])
    c.hline(5, 10, 5, G["lo_hi"])
    c.vline(5, 5, 10, G["lo_hi"])
    c.hline(6, 10, 10, G["lo_lo"])
    c.vline(10, 6, 10, G["lo_lo"])
    if not on:
        c.fill(6, 6, 9, 9, C("#123238"))
        c.set(6, 6, C("#2a5961"))
        c.set(7, 6, C("#1b434a"))
        c.hline(4, 11, 12, C("#1c2a2d"))
        for x in (5, 8, 11):
            c.set(x, 12, C("#2a3d41"))
        return c
    c.fill(6, 6, 9, 9, CY[3])
    c.fill(7, 7, 8, 8, CY[5])
    spin = [(6, 6), (9, 6), (9, 9), (6, 9)]
    c.set(*spin[k % 4], CY[4])
    c.hline(4, 11, 12, CY[2])
    for x in (5, 8, 11):
        c.set(x, 12, CY[3])
    c.set(4 + (k * 2) % 8, 12, CY[5])
    c.points([(0, 0)], CY[2])
    return c


def holo_elements(on):
    n = "north"
    strip = swatch(0, 0)
    return [
        Element([0, 0, 0], [16, 2, 16], {
            "down": F("bottom", cull="down"), "up": F("top"),
            "north": F("front", cull="north"), "south": F("side", cull="south"),
            "west": F("side", cull="west"), "east": F("side", cull="east"),
        }, name="plinth"),
        Element([1, 2, 1], [15, 5, 15], {
            "up": F("top"), "north": F("front"), "south": F("side"), "west": F("side"), "east": F("side"),
        }, name="body"),
        Element([5, 5, 5], [11, 6, 11], {
            "up": F("emitter", glow=on), "north": F("emitter", glow=on), "south": F("emitter", glow=on),
            "west": F("emitter", glow=on), "east": F("emitter", glow=on),
        }, name="collar"),
        Element([6, 6, 6], [10, 7, 10], {
            "up": F("emitter", glow=on), "north": F("emitter", glow=on), "south": F("emitter", glow=on),
            "west": F("emitter", glow=on), "east": F("emitter", glow=on),
        }, name="lens"),
        Element([4, 3, 0.8], [12, 4, 1], {
            "north": F("emitter", glow=on),
            "up": F("emitter", strip, glow=on), "down": F("emitter", strip, glow=on),
            "west": F("emitter", strip, glow=on), "east": F("emitter", strip, glow=on),
        }, name="status_strip"),
    ]


def build_holo(A):
    A.tex(TARGET, "block/holoprojector_front", holo_front(True))
    A.tex(TARGET, "block/holoprojector_side", holo_front(False))
    A.tex(TARGET, "block/holoprojector_top", holo_top())
    A.tex(TARGET, "block/holoprojector_bottom", holo_bottom())
    A.tex(TARGET, "block/holoprojector_emitter", holo_emitter(False))
    A.tex(TARGET, "block/holoprojector_emitter_on", [holo_emitter(True, k) for k in range(4)], frametime=4)
    base = {"particle": NS + "block/holoprojector_top", "front": NS + "block/holoprojector_front",
            "side": NS + "block/holoprojector_side", "top": NS + "block/holoprojector_top",
            "bottom": NS + "block/holoprojector_bottom"}
    disp = mc.display(gui=HOLO_GUI)
    A.model(TARGET, Model("block/holoprojector", holo_elements(False),
                          dict(base, emitter=NS + "block/holoprojector_emitter"), parent="block/block", disp=disp))
    A.model(TARGET, Model("block/holoprojector_on", holo_elements(True),
                          dict(base, emitter=NS + "block/holoprojector_emitter_on"), parent="block/block",
                          disp=disp, emissive="emitter"))
    v = []
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        v.append(({"facing": facing, "on": "false"}, NS + "block/holoprojector", 0, y))
        v.append(({"facing": facing, "on": "true"}, NS + "block/holoprojector_on", 0, y))
    A.blockstate(TARGET, "holoprojector", mc.variants_blockstate(v))
    A.model(TARGET, Model("item/holoprojector", parent=NS + "block/holoprojector"))
    A.preview("new_holoprojector", [{"model": NS + "block/holoprojector"}])
    A.preview("new_holoprojector_on", [{"model": NS + "block/holoprojector_on"}], frame=1)

def build(A):
    build_tablet(A)
    build_analyzer(A)
    build_fiber(A)
    build_relay(A)
    build_dock(A)
    build_holo(A)
    A.preview("new_lineup", lineup_parts(), mode="world", size=560)
    keys = [k for k in A.textures if k[0] == TARGET]
    A.sheet("sheet_new_textures", TARGET, sorted(keys), zoom=6, cols=7)


def lineup_parts():
    return [
        {"model": NS + "block/quantum_relay_on", "offset": (0, 0, 0)},
        {"model": NS + "block/turtle_dock_docked", "offset": (1.5, 0, 0)},
        {"model": NS + "block/holoprojector_on", "offset": (3, 0, 0)},
        {"model": NS + "block/fiber_cable_core_active", "offset": (0, 0, 1.5)},
        {"model": NS + "block/fiber_cable_arm_active", "y": 90, "offset": (0, 0, 1.5)},
        {"model": NS + "block/fiber_cable_arm_active", "y": 270, "offset": (0, 0, 1.5)},
    ]
