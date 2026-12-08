import json
import os
import sys

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "projects", "common", "src", "main", "resources", "assets", "computercraft")
BLOCK_TEX = os.path.join(ASSETS, "textures", "block")
ITEM_TEX = os.path.join(ASSETS, "textures", "item")

DARK = (59, 59, 59, 255)
DRAWER = (138, 144, 150, 255)
DRAWER_HI = (182, 187, 192, 255)
DRAWER_LO = (107, 107, 107, 255)
SLOT = (40, 42, 46, 255)
TEAL = (43, 181, 165, 255)
TEAL_HI = (120, 232, 214, 255)
TEAL_DIM = (36, 70, 66, 255)
GREY = (156, 156, 156, 255)
GREY_LO = (127, 127, 127, 255)


def frame():
    base = Image.open(os.path.join(BLOCK_TEX, "capacitor_bank_side.png")).convert("RGBA")
    out = Image.new("RGBA", (16, 16), GREY)
    for y in range(16):
        for x in range(16):
            if x < 2 or x > 13 or y < 2 or y > 13:
                out.putpixel((x, y), base.getpixel((x, y)))
    return out


def side(on):
    img = frame()
    for top in (2, 6, 10):
        for x in range(2, 14):
            img.putpixel((x, top), DRAWER_HI)
            img.putpixel((x, top + 1), DRAWER)
            img.putpixel((x, top + 2), DRAWER_LO)
        if top + 3 <= 13:
            for x in range(2, 14):
                img.putpixel((x, top + 3), DARK)
        for x in range(6, 10):
            img.putpixel((x, top + 1), SLOT)
    img.putpixel((12, 3), TEAL_HI if on else TEAL_DIM)
    img.putpixel((11, 3), TEAL if on else TEAL_DIM)
    return img


def top():
    img = frame()
    for y in range(3, 13):
        for x in range(3, 13):
            img.putpixel((x, y), SLOT)
    ring = [(6, 4), (7, 4), (8, 4), (9, 4), (5, 5), (10, 5), (4, 6), (11, 6), (4, 7), (11, 7), (4, 8), (11, 8),
            (4, 9), (11, 9), (5, 10), (10, 10), (6, 11), (7, 11), (8, 11), (9, 11)]
    for x, y in ring:
        img.putpixel((x, y), TEAL)
    for x, y in [(6, 4), (5, 5), (4, 6)]:
        img.putpixel((x, y), TEAL_HI)
    for x, y in [(7, 7), (8, 7), (7, 8), (8, 8)]:
        img.putpixel((x, y), TEAL_DIM)
    return img


def bottom():
    img = frame()
    for y in (5, 7, 9):
        for x in range(4, 12):
            img.putpixel((x, y), GREY_LO)
    return img


def link_item():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(3, 13):
        for x in range(3, 13):
            img.putpixel((x, y), (52, 56, 62, 255))
    for x in range(3, 13):
        img.putpixel((x, 3), (92, 98, 106, 255))
        img.putpixel((x, 12), (30, 32, 36, 255))
    for y in range(3, 13):
        img.putpixel((3, y), (92, 98, 106, 255))
        img.putpixel((12, y), (30, 32, 36, 255))
    for x, y in [(6, 5), (7, 5), (8, 5), (9, 5), (5, 6), (10, 6), (5, 7), (10, 7), (5, 8), (10, 8), (6, 9), (7, 9), (8, 9), (9, 9)]:
        img.putpixel((x, y), TEAL)
    for x, y in [(7, 7), (8, 7), (7, 6)]:
        img.putpixel((x, y), TEAL_HI)
    for x in (5, 7, 9):
        img.putpixel((x, 11), (226, 180, 64, 255))
        img.putpixel((x + 1, 11), (164, 120, 32, 255))
    return img


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(data, indent=2) + "\n")


def main():
    textures = {
        os.path.join(BLOCK_TEX, "vault_core_side.png"): side(False),
        os.path.join(BLOCK_TEX, "vault_core_side_on.png"): side(True),
        os.path.join(BLOCK_TEX, "vault_core_top.png"): top(),
        os.path.join(BLOCK_TEX, "vault_core_bottom.png"): bottom(),
        os.path.join(ITEM_TEX, "vault_link.png"): link_item(),
    }
    for path, img in textures.items():
        img.save(path)

    for name, side_tex in (("vault_core", "vault_core_side"), ("vault_core_on", "vault_core_side_on")):
        write_json(os.path.join(ASSETS, "models", "block", name + ".json"), {
            "parent": "minecraft:block/cube_bottom_top",
            "textures": {
                "side": "computercraft:block/" + side_tex,
                "top": "computercraft:block/vault_core_top",
                "bottom": "computercraft:block/vault_core_bottom",
            },
        })
    write_json(os.path.join(ASSETS, "blockstates", "vault_core.json"), {
        "variants": {
            "on=false": {"model": "computercraft:block/vault_core"},
            "on=true": {"model": "computercraft:block/vault_core_on"},
        },
    })
    write_json(os.path.join(ASSETS, "models", "item", "vault_core.json"), {"parent": "computercraft:block/vault_core_on"})
    write_json(os.path.join(ASSETS, "models", "item", "vault_link.json"), {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "computercraft:item/vault_link"},
    })

    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (5 * 136, 128), (40, 40, 40, 255))
        for i, img in enumerate(textures.values()):
            sheet.paste(img.resize((128, 128), Image.NEAREST), (i * 136, 0))
        sheet.save(sys.argv[1])
    print("Vault assets written")


if __name__ == "__main__":
    main()
