import json
import os

import mcmodel as mc
import output as out
from pixelart import stack


class Texture:
    def __init__(self, target, res, frames, frametime=None, order=None, preview_frame=0, interpolate=False):
        self.target = target
        self.res = res
        self.frames = frames if isinstance(frames, list) else [frames]
        self.frametime = frametime
        self.order = order
        self.preview_frame = preview_frame
        self.interpolate = interpolate


class Assets:
    def __init__(self):
        self.textures = {}
        self.models = {}
        self.blockstates = {}
        self.extra_files = []
        self.previews = []
        self.sheets = []
        self.flat_previews = []
        self.scratch_textures = {}
        self.scratch_models = {}

    def tex(self, target, res, frames, **kw):
        key = (target, res)
        if key in self.textures:
            raise ValueError("texture registered twice: %s %s" % key)
        t = Texture(target, res, frames, **kw)
        self.textures[key] = t
        return "computercraft:" + res

    def model(self, target, m):
        key = (target, m.path)
        if key in self.models:
            raise ValueError("model registered twice: %s %s" % key)
        self.models[key] = m
        return "computercraft:" + m.path

    def blockstate(self, target, name, obj):
        self.blockstates[(target, name)] = obj

    def text_file(self, path, text):
        self.extra_files.append((path, text))

    def preview(self, name, parts, mode="gui", disp=None, size=320, frame=None, width=None, height=None):
        self.previews.append({"name": name, "parts": parts, "mode": mode, "disp": disp,
                              "size": size, "frame": frame, "width": width, "height": height})

    def sheet(self, name, target, keys, zoom=8, cols=6):
        self.sheets.append((name, target, keys, zoom, cols))

    def flat_preview(self, name, keys, zoom=16, size=320):
        self.flat_previews.append({"name": name, "keys": keys, "zoom": zoom, "size": size})

    def scratch_tex(self, res, frames, **kw):
        self.scratch_textures[res] = Texture("scratch", res, frames, **kw)
        return "computercraft:" + res

    def scratch_model(self, m):
        self.scratch_models[m.path] = m
        return "computercraft:" + m.path

    def write_all(self):
        for (target, res), t in sorted(self.textures.items()):
            path = out.texture_path(target, res)
            out.write_png(path, stack(t.frames) if len(t.frames) > 1 else t.frames[0])
            if len(t.frames) > 1:
                out.write_mcmeta(path, t.frametime or 1, t.order, t.interpolate)
        for (target, path), m in sorted(self.models.items()):
            problems = m.check()
            if problems:
                raise RuntimeError("\n".join(problems))
            out.write_json(out.model_path(target, path), m.to_json())
        for (target, name), obj in sorted(self.blockstates.items()):
            out.write_json(out.blockstate_path(target, name), obj)
        for path, text in self.extra_files:
            out.write_text(path, text)

    def find_texture(self, res_loc, use_pack=True):
        ns, _, res = res_loc.partition(":")
        if not res:
            ns, res = "minecraft", ns
        if ns == "computercraft":
            if res in self.scratch_textures:
                return self.scratch_textures[res]
            if use_pack and ("pack", res) in self.textures:
                return self.textures[("pack", res)]
            if ("mod", res) in self.textures:
                return self.textures[("mod", res)]
            path = os.path.join(out.MOD, "textures", *res.split("/")) + ".png"
            if os.path.isfile(path):
                return path
        raise KeyError("texture not found: %s" % res_loc)

    def _load_model_json(self, loc, use_pack):
        ns, _, path = loc.partition(":")
        if not path:
            ns, path = "minecraft", ns
        if ns != "computercraft":
            return None
        if path in self.scratch_models:
            return self.scratch_models[path].to_json()
        if use_pack and ("pack", path) in self.models:
            return self.models[("pack", path)].to_json()
        if ("mod", path) in self.models:
            return self.models[("mod", path)].to_json()
        for root in (out.MOD, out.GENERATED):
            p = os.path.join(root, "models", *path.split("/")) + ".json"
            if os.path.isfile(p):
                with open(p) as fh:
                    return json.load(fh)
        raise KeyError("model not found: %s" % loc)

    def resolve_model(self, loc, use_pack=True):
        textures, elements, disp, emissive = {}, None, None, None
        chain = []
        cur = loc
        while cur:
            j = self._load_model_json(cur, use_pack)
            if j is None:
                if disp is None:
                    disp = mc.BLOCK_DISPLAY
                break
            chain.append(j)
            cur = j.get("parent")
        for j in reversed(chain):
            textures.update(j.get("textures", {}))
            if "elements" in j:
                elements = j["elements"]
            if "display" in j:
                disp = dict(disp or {})
                disp.update(j["display"])
            if "computercraft:emissive_texture" in j:
                emissive = j["computercraft:emissive_texture"]
        def res(v, depth=0):
            while v.startswith("#") and depth < 10:
                v = textures.get(v[1:], v)
                depth += 1
            return v
        textures = {k: res(v) for k, v in textures.items()}
        els = [element_from_json(e) for e in (elements or [])]
        return els, textures, disp or mc.BLOCK_DISPLAY, emissive


def element_from_json(d):
    faces = {}
    for k, f in d.get("faces", {}).items():
        faces[k] = mc.Face(f["texture"].lstrip("#"), f.get("uv"), rot=f.get("rotation", 0),
                           cull=f.get("cullface"), tint=f.get("tintindex"),
                           glow=bool(f.get("forge_data", {}).get("block_light")))
    return mc.Element(d["from"], d["to"], faces, name=d.get("name"), rotation=d.get("rotation"),
                      shade=d.get("shade", True))
