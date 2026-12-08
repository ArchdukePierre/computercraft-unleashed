import json
import os
import sys

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "projects", "common", "src", "main", "resources", "assets", "computercraft")
BLOCK_TEX = os.path.join(ASSETS, "textures", "block")

DARK = (59, 59, 59, 255)
SLOT = (40, 42, 46, 255)
SLOT_HI = (72, 76, 82, 255)
GREY = (156, 156, 156, 255)
GREY_LO = (127, 127, 127, 255)
GOLD = (219, 205, 112, 255)
GOLD_LO = (160, 144, 70, 255)
TABS = [((214, 76, 64, 255), (120, 40, 34, 255)), ((96, 196, 88, 255), (46, 100, 42, 255)), ((86, 150, 230, 255), (40, 70, 120, 255))]
LIGHT_ON = (255, 214, 92, 255)
LIGHT_OFF = (96, 84, 40, 255)


def frame():
    base = Image.open(os.path.join(BLOCK_TEX, "capacitor_bank_side.png")).convert("RGBA")
    out = Image.new("RGBA", (16, 16), GREY)
    for y in range(16):
        for x in range(16):
            if x < 2 or x > 13 or y < 2 or y > 13:
                out.putpixel((x, y), base.getpixel((x, y)))
    return out


def side(active):
    img = frame()
    for i, (tab, tab_lo) in enumerate(TABS):
        left = 3 + i * 4
        for x in range(left, left + 3):
            img.putpixel((x, 4), tab)
            img.putpixel((x, 5), tab_lo)
            for y in range(6, 12):
                img.putpixel((x, y), SLOT if y < 11 else SLOT_HI)
        img.putpixel((left + 1, 10), tab_lo)
    img.putpixel((3, 2), LIGHT_ON if active else LIGHT_OFF)
    img.putpixel((4, 2), LIGHT_ON if active else LIGHT_OFF)
    for x in range(2, 14):
        img.putpixel((x, 13), DARK)
    return img


def top():
    img = frame()
    for y in range(2, 14):
        for x in range(2, 14):
            ring = min(x - 2, y - 2, 13 - x, 13 - y)
            if ring == 0:
                img.putpixel((x, y), GOLD if (x + y) % 2 else GOLD_LO)
            elif ring == 1:
                img.putpixel((x, y), GREY_LO)
            elif ring == 2:
                img.putpixel((x, y), SLOT_HI)
            else:
                img.putpixel((x, y), SLOT)
    return img


def bottom():
    img = frame()
    for y in (5, 7, 9):
        for x in range(4, 12):
            img.putpixel((x, y), GREY_LO)
    return img


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(data, indent=2) + "\n")


def main():
    textures = {
        "auto_sorter_side": side(False),
        "auto_sorter_side_active": side(True),
        "auto_sorter_top": top(),
        "auto_sorter_bottom": bottom(),
    }
    for name, img in textures.items():
        img.save(os.path.join(BLOCK_TEX, name + ".png"))

    for name, side_tex in (("auto_sorter", "auto_sorter_side"), ("auto_sorter_active", "auto_sorter_side_active")):
        write_json(os.path.join(ASSETS, "models", "block", name + ".json"), {
            "parent": "minecraft:block/cube_bottom_top",
            "textures": {
                "side": "computercraft:block/" + side_tex,
                "top": "computercraft:block/auto_sorter_top",
                "bottom": "computercraft:block/auto_sorter_bottom",
            },
        })
    write_json(os.path.join(ASSETS, "blockstates", "auto_sorter.json"), {
        "variants": {
            "active=false": {"model": "computercraft:block/auto_sorter"},
            "active=true": {"model": "computercraft:block/auto_sorter_active"},
        },
    })
    write_json(os.path.join(ASSETS, "models", "item", "auto_sorter.json"), {"parent": "computercraft:block/auto_sorter_active"})

    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (len(textures) * 136, 136), (40, 40, 40, 255))
        for i, img in enumerate(textures.values()):
            sheet.paste(img.resize((128, 128), Image.NEAREST), (i * 136 + 4, 4))
        sheet.save(sys.argv[1])
    print("sorter assets written")


if __name__ == "__main__":
    main()
