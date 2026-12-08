import json
import os

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
ASSETS = os.path.join(ROOT, "projects", "common", "src", "main", "resources", "assets", "computercraft")
ICONS = os.path.join(HERE, "icons")
FIGURES = os.path.join(HERE, "figures")
RAW = os.path.join(HERE, "figures_raw")
_cache = {}


def logo():
    path = os.path.join(os.path.dirname(HERE), "curseforge", "01_logo.png")
    return path if os.path.exists(path) else None


def _texture(ref):
    if not ref or not ref.startswith("computercraft:"):
        return None
    path = os.path.join(ASSETS, "textures", ref.split(":")[1].replace("/", os.sep) + ".png")
    if not os.path.exists(path):
        return None
    img = Image.open(path).convert("RGBA")
    return img.crop((0, 0, img.width, img.width)).resize((16, 16), Image.NEAREST)


def _model(ref, depth=0):
    if not ref.startswith("computercraft:") or depth > 6:
        return {}, ref
    path = os.path.join(ASSETS, "models", ref.split(":")[1].replace("/", os.sep) + ".json")
    if not os.path.exists(path):
        return {}, ref
    j = json.load(open(path, encoding="utf-8"))
    parent = j.get("parent", "")
    if ":" not in parent and parent:
        parent = "minecraft:" + parent
    textures, base = _model(parent, depth + 1) if parent else ({}, "")
    textures.update(j.get("textures", {}))
    return textures, (base if parent else ref)


VANILLA_CUBES = {
    "minecraft:block/cube_all": {"up": "#all", "north": "#all", "west": "#all"},
    "minecraft:block/cube_bottom_top": {"up": "#top", "north": "#side", "west": "#side"},
    "minecraft:block/cube_column": {"up": "#end", "north": "#side", "west": "#side"},
    "minecraft:block/cube": {"up": "#up", "north": "#north", "west": "#west"},
    "minecraft:block/orientable": {"up": "#top", "north": "#front", "west": "#side"},
    "minecraft:block/orientable_with_bottom": {"up": "#top", "north": "#front", "west": "#side"},
}


def _elements(ref, depth=0):
    if depth > 6:
        return None
    if ref in VANILLA_CUBES:
        return [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {k: {"texture": v} for k, v in VANILLA_CUBES[ref].items()}}]
    if not ref.startswith("computercraft:"):
        return None
    path = os.path.join(ASSETS, "models", ref.split(":")[1].replace("/", os.sep) + ".json")
    if not os.path.exists(path):
        return None
    j = json.load(open(path, encoding="utf-8"))
    if "elements" in j:
        return j["elements"]
    parent = j.get("parent", "")
    if parent and ":" not in parent:
        parent = "minecraft:" + parent
    return _elements(parent, depth + 1) if parent else None


def _render(elements, textures, size=64):
    def tex(ref):
        seen = 0
        while ref and ref.startswith("#") and seen < 8:
            ref = textures.get(ref[1:])
            seen += 1
        if ref and ref.startswith("minecraft:"):
            grey = (78, 78, 82, 255) if "deepslate" in ref else (126, 126, 126, 255)
            return Image.new("RGBA", (16, 16), grey)
        return _texture(ref) if ref else None

    quads = []
    for e in elements:
        (x1, y1, z1), (x2, y2, z2) = e["from"], e["to"]
        faces = e.get("faces", {})
        shapes = {
            "up": (1.0, lambda a, b: (x1 + (x2 - x1) * a, y2, z1 + (z2 - z1) * b), (x1, z1, x2, z2), x2 - x1, z2 - z1),
            "north": (0.8, lambda a, b: (x2 - (x2 - x1) * a, y2 - (y2 - y1) * b, z1), (16 - x2, 16 - y2, 16 - x1, 16 - y1), x2 - x1, y2 - y1),
            "west": (0.62, lambda a, b: (x1, y2 - (y2 - y1) * b, z1 + (z2 - z1) * a), (z1, 16 - y2, z2, 16 - y1), z2 - z1, y2 - y1),
        }
        for name, (shade, at, default_uv, w, h) in shapes.items():
            face = faces.get(name)
            if not face or w <= 0 or h <= 0:
                continue
            image = tex(face.get("texture"))
            if image is None:
                continue
            u1, v1, u2, v2 = face.get("uv", default_uv)
            nu, nv = max(1, int(round(abs(u2 - u1)))), max(1, int(round(abs(v2 - v1))))
            for i in range(nu):
                for k in range(nv):
                    u = min(15.999, max(0, u1 + (u2 - u1) * (i + 0.5) / nu))
                    v = min(15.999, max(0, v1 + (v2 - v1) * (k + 0.5) / nv))
                    px = image.getpixel((int(u), int(v)))
                    if px[3] < 16:
                        continue
                    corners = [at(i / nu, k / nv), at((i + 1) / nu, k / nv), at((i + 1) / nu, (k + 1) / nv), at(i / nu, (k + 1) / nv)]
                    cx, cy, cz = at((i + 0.5) / nu, (k + 0.5) / nv)
                    colour = tuple(int(c * shade) for c in px[:3]) + (255,)
                    quads.append((cx + cz - cy, corners, colour))
    if not quads:
        return None
    scale = size / 32.0
    big = Image.new("RGBA", (size * 2, size * 2), (0, 0, 0, 0))
    draw = ImageDraw.Draw(big)
    for _, corners, colour in sorted(quads, key=lambda q: -q[0]):
        pts = [((size / 2 + (z - x) * 0.866 * scale) * 2, (size / 2 + ((32 - x - z) / 2.0 - y) * scale) * 2) for x, y, z in corners]
        draw.polygon(pts, fill=colour)
    return big.resize((size, size), Image.LANCZOS)


def icon(ident):
    if ident in _cache:
        return _cache[ident]
    out = None
    if ident and ident.startswith("computercraft:"):
        name = ident.split(":")[1]
        os.makedirs(ICONS, exist_ok=True)
        path = os.path.join(ICONS, name + ".png")
        textures, base = _model("computercraft:item/" + name)
        img = None
        if base == "minecraft:item/generated" and textures.get("layer0"):
            flat = _texture(textures["layer0"])
            if flat:
                img = flat.resize((64, 64), Image.NEAREST)
        else:
            elements = _elements("computercraft:item/" + name)
            if elements:
                img = _render(elements, textures)
        if img:
            img.save(path)
            out = path
    _cache[ident] = out
    return out


def figure(scene, step):
    name = "guide-%s-%d" % (scene.replace("/", "-"), step)
    raw = os.path.join(RAW, name + ".png")
    if not os.path.exists(raw):
        return None
    os.makedirs(FIGURES, exist_ok=True)
    path = os.path.join(FIGURES, name + ".jpg")
    if not os.path.exists(path) or os.path.getmtime(path) < os.path.getmtime(raw):
        img = Image.open(raw).convert("RGB")
        w, h = img.size
        img = img.crop((0, int(h * 0.1), w, int(h * 0.845)))
        img = img.resize((1180, int(1180 * img.height / img.width)), Image.LANCZOS)
        img.save(path, quality=84)
    return path
