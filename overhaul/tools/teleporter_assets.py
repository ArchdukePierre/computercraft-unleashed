import json
import math
import os
import sys

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "projects", "common", "src", "main", "resources", "assets", "computercraft")
BLOCK_TEX = os.path.join(ASSETS, "textures", "block")

DARK = (46, 46, 52, 255)
DARK2 = (34, 34, 39, 255)
EDGE_HI = (84, 84, 94, 255)
EDGE_LO = (26, 26, 30, 255)
GOLD = (219, 205, 112, 255)
GOLD_HI = (243, 234, 165, 255)
GOLD_LO = (160, 144, 70, 255)
PURPLE = (112, 66, 196, 255)
PURPLE_HI = (176, 132, 255, 255)
PURPLE_LO = (62, 38, 112, 255)
TEAL = (43, 196, 178, 255)
TEAL_HI = (150, 255, 238, 255)
WHITE = (236, 250, 255, 255)

FRAMES = 8


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


def noise(x, y, seed=0):
    return ((x * 73856093) ^ (y * 19349663) ^ (seed * 83492791)) % 7


def steel(seed=0):
    img = Image.new("RGBA", (16, 16), DARK)
    for y in range(16):
        for x in range(16):
            n = noise(x, y, seed)
            if n == 0:
                img.putpixel((x, y), DARK2)
            elif n == 1:
                img.putpixel((x, y), mix(DARK, EDGE_HI, 0.25))
    for i in range(16):
        img.putpixel((i, 0), EDGE_HI)
        img.putpixel((0, i), EDGE_HI)
        img.putpixel((i, 15), EDGE_LO)
        img.putpixel((15, i), EDGE_LO)
    return img


def gold_band(img, row):
    for x in range(1, 15):
        img.putpixel((x, row), GOLD_HI)
        img.putpixel((x, row + 1), GOLD_LO if x % 3 == 1 else GOLD)


def teleporter_side(linked):
    img = steel(1)
    gold_band(img, 12)
    for row in (3, 5, 7, 9):
        for x in list(range(3, 6)) + list(range(10, 13)):
            img.putpixel((x, row), DARK2)
            img.putpixel((x, row + 1), mix(DARK, EDGE_HI, 0.4))
    for y in range(2, 11):
        glow = TEAL if linked else PURPLE_LO
        hi = TEAL_HI if linked else PURPLE
        img.putpixel((7, y), glow)
        img.putpixel((8, y), hi if y % 3 == 0 else glow)
    return img


def dish(img, rings, rim_lo=5.5):
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if 6.3 <= r < 7.4:
                lit = (x + y) < 15
                img.putpixel((x, y), GOLD_HI if lit else GOLD)
            elif rim_lo <= r < 6.3:
                img.putpixel((x, y), GOLD_LO)
            elif r < rim_lo:
                img.putpixel((x, y), DARK2)
                for (lo, hi), colour in rings:
                    if lo <= r < hi:
                        img.putpixel((x, y), colour)
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        img.putpixel((x, y), GOLD_LO)


def teleporter_top_frame(linked, frame):
    img = steel(2)
    if not linked:
        dish(img, [((3.6, 4.6), PURPLE_LO), ((1.8, 2.6), PURPLE_LO), ((0, 1.0), PURPLE)])
        return img
    pulse = frame / FRAMES
    rings = []
    for i, (lo, hi) in enumerate(((0, 1.0), (1.8, 2.6), (3.6, 4.6))):
        phase = (pulse - i / 3) % 1.0
        bright = max(0.0, 1.0 - phase * 2.2)
        base = WHITE if i == 0 else TEAL
        rings.append(((lo, hi), mix(base, TEAL_HI if i else WHITE, bright) if bright > 0 else mix(base, PURPLE, 0.35)))
    dish(img, rings)
    return img


def strip(frames):
    out = Image.new("RGBA", (16, 16 * len(frames)))
    for i, img in enumerate(frames):
        out.paste(img, (0, 16 * i))
    return out


def bottom():
    img = steel(3)
    for y in (5, 8, 11):
        for x in range(4, 12):
            img.putpixel((x, y), EDGE_LO)
    return img


def item_front(linked):
    img = steel(4)
    for i in range(2, 14):
        img.putpixel((i, 2), GOLD_HI)
        img.putpixel((i, 13), GOLD_LO)
        img.putpixel((2, i), GOLD_HI)
        img.putpixel((13, i), GOLD_LO)
    for y in range(4, 12):
        for x in range(4, 12):
            glass = PURPLE if linked else PURPLE_LO
            if (x + y) % 5 == 0:
                glass = PURPLE_HI if linked else PURPLE
            img.putpixel((x, y), glass)
    for i in range(4, 12):
        img.putpixel((i, 7), DARK2)
        img.putpixel((7, i), DARK2)
    return img


def item_back(linked):
    img = steel(5)
    gold_band(img, 12)
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 6.0)
            if 3.6 <= r < 4.6:
                img.putpixel((x, y), GOLD_HI if (x + y) < 13 else GOLD)
            elif 1.5 <= r < 2.5:
                img.putpixel((x, y), TEAL if linked else PURPLE_LO)
            elif r < 1.0:
                img.putpixel((x, y), WHITE if linked else PURPLE)
            elif r < 3.6:
                img.putpixel((x, y), DARK2)
    return img


def item_side(linked):
    img = steel(6)
    gold_band(img, 12)
    for x in range(2, 14):
        img.putpixel((x, 6), DARK2)
        img.putpixel((x, 7), (TEAL if x % 4 else TEAL_HI) if linked else PURPLE_LO)
        img.putpixel((x, 8), DARK2)
    for x in (3, 12):
        for y in range(3, 11):
            img.putpixel((x, y), mix(DARK, EDGE_HI, 0.35))
    return img


def item_top_frame(linked, frame):
    img = steel(7)
    if not linked:
        dish(img, [((1.6, 2.6), PURPLE_LO)], rim_lo=4.6)
        return img
    bright = 0.5 + 0.5 * math.sin(frame / FRAMES * math.pi * 2)
    dish(img, [((1.6, 2.6), mix(TEAL, TEAL_HI, bright)), ((0, 0.9), mix(PURPLE, WHITE, bright))], rim_lo=4.6)
    return img


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(data, indent=2) + "\n")


def save_animated(name, frames):
    strip(frames).save(os.path.join(BLOCK_TEX, name + ".png"))
    write_json(os.path.join(BLOCK_TEX, name + ".png.mcmeta"), {"animation": {"frametime": 3, "interpolate": True}})


def main():
    textures = {
        "quantum_teleporter_side": teleporter_side(False),
        "quantum_teleporter_side_linked": teleporter_side(True),
        "quantum_teleporter_top": teleporter_top_frame(False, 0),
        "quantum_teleporter_bottom": bottom(),
        "quantum_item_teleporter_front": item_front(False),
        "quantum_item_teleporter_front_linked": item_front(True),
        "quantum_item_teleporter_back": item_back(False),
        "quantum_item_teleporter_back_linked": item_back(True),
        "quantum_item_teleporter_side": item_side(False),
        "quantum_item_teleporter_side_linked": item_side(True),
        "quantum_item_teleporter_top": item_top_frame(False, 0),
    }
    for name, img in textures.items():
        img.save(os.path.join(BLOCK_TEX, name + ".png"))
    save_animated("quantum_teleporter_top_linked", [teleporter_top_frame(True, f) for f in range(FRAMES)])
    save_animated("quantum_item_teleporter_top_linked", [item_top_frame(True, f) for f in range(FRAMES)])

    for linked in (False, True):
        suffix = "_linked" if linked else ""
        write_json(os.path.join(ASSETS, "models", "block", "quantum_teleporter" + suffix + ".json"), {
            "parent": "minecraft:block/cube_bottom_top",
            "textures": {
                "side": "computercraft:block/quantum_teleporter_side" + suffix,
                "top": "computercraft:block/quantum_teleporter_top" + suffix,
                "bottom": "computercraft:block/quantum_teleporter_bottom",
            },
        })
        write_json(os.path.join(ASSETS, "models", "block", "quantum_item_teleporter" + suffix + ".json"), {
            "parent": "minecraft:block/cube",
            "textures": {
                "particle": "computercraft:block/quantum_item_teleporter_side" + suffix,
                "north": "computercraft:block/quantum_item_teleporter_front" + suffix,
                "south": "computercraft:block/quantum_item_teleporter_back" + suffix,
                "east": "computercraft:block/quantum_item_teleporter_side" + suffix,
                "west": "computercraft:block/quantum_item_teleporter_side" + suffix,
                "up": "computercraft:block/quantum_item_teleporter_top" + suffix,
                "down": "computercraft:block/quantum_teleporter_bottom",
            },
        })

    write_json(os.path.join(ASSETS, "blockstates", "quantum_teleporter.json"), {
        "variants": {
            "linked=false": {"model": "computercraft:block/quantum_teleporter"},
            "linked=true": {"model": "computercraft:block/quantum_teleporter_linked"},
        },
    })
    variants = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for linked in (False, True):
            model = {"model": "computercraft:block/quantum_item_teleporter" + ("_linked" if linked else "")}
            if y:
                model["y"] = y
            variants[f"facing={facing},linked={'true' if linked else 'false'}"] = model
    write_json(os.path.join(ASSETS, "blockstates", "quantum_item_teleporter.json"), {"variants": variants})
    write_json(os.path.join(ASSETS, "models", "item", "quantum_teleporter.json"), {"parent": "computercraft:block/quantum_teleporter_linked"})
    write_json(os.path.join(ASSETS, "models", "item", "quantum_item_teleporter.json"), {"parent": "computercraft:block/quantum_item_teleporter_linked"})

    if len(sys.argv) > 1:
        shown = list(textures.values()) + [teleporter_top_frame(True, 0), teleporter_top_frame(True, 3), item_top_frame(True, 0)]
        sheet = Image.new("RGBA", (len(shown) * 136, 136), (40, 40, 40, 255))
        for i, img in enumerate(shown):
            sheet.paste(img.resize((128, 128), Image.NEAREST), (i * 136 + 4, 4))
        sheet.save(sys.argv[1])
    print("teleporter assets written")


if __name__ == "__main__":
    main()
