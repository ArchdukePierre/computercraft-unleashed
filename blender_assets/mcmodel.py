import math

DIRS = ("down", "up", "north", "south", "west", "east")

NORMALS = {
    "down": (0, -1, 0), "up": (0, 1, 0),
    "north": (0, 0, -1), "south": (0, 0, 1),
    "west": (-1, 0, 0), "east": (1, 0, 0),
}

FACE_SHADE = {"up": 1.0, "down": 0.5, "north": 0.8, "south": 0.8, "west": 0.6, "east": 0.6}

GLOW = {"block_light": 15, "sky_light": 15}


def face_corners(d, frm, to):
    x1, y1, z1 = frm
    x2, y2, z2 = to
    return {
        "down": [(x1, y1, z2), (x1, y1, z1), (x2, y1, z1), (x2, y1, z2)],
        "up": [(x1, y2, z1), (x1, y2, z2), (x2, y2, z2), (x2, y2, z1)],
        "north": [(x2, y2, z1), (x2, y1, z1), (x1, y1, z1), (x1, y2, z1)],
        "south": [(x1, y2, z2), (x1, y1, z2), (x2, y1, z2), (x2, y2, z2)],
        "west": [(x1, y2, z1), (x1, y1, z1), (x1, y1, z2), (x1, y2, z2)],
        "east": [(x2, y2, z2), (x2, y1, z2), (x2, y1, z1), (x2, y2, z1)],
    }[d]


def auto_uv(d, frm, to):
    x1, y1, z1 = frm
    x2, y2, z2 = to
    return {
        "down": [x1, 16 - z2, x2, 16 - z1],
        "up": [x1, z1, x2, z2],
        "north": [16 - x2, 16 - y2, 16 - x1, 16 - y1],
        "south": [x1, 16 - y2, x2, 16 - y1],
        "west": [z1, 16 - y2, z2, 16 - y1],
        "east": [16 - z2, 16 - y2, 16 - z1, 16 - y1],
    }[d]


def corner_uvs(uv, rotation):
    u1, v1, u2, v2 = uv
    table = [(u1, v1), (u1, v2), (u2, v2), (u2, v1)]
    r = (rotation // 90) % 4
    return [table[(k + r) % 4] for k in range(4)]


def _close(a, b, eps=1e-6):
    return abs(a[0] - b[0]) < eps and abs(a[1] - b[1]) < eps


def solve_uv(corner_uv):
    for r in range(4):
        s = [(k + r) % 4 for k in range(4)]
        k0, k1, k2, k3 = s.index(0), s.index(1), s.index(2), s.index(3)
        u1, v1 = corner_uv[k0]
        u2, v2 = corner_uv[k2]
        if _close(corner_uv[k1], (u1, v2)) and _close(corner_uv[k3], (u2, v1)):
            return [u1, v1, u2, v2], r * 90
    raise ValueError("corner UVs are not an axis aligned rectangle: %r" % (corner_uv,))


class Face:

    def __init__(self, tex, uv=None, rot=0, cull=None, tint=None, glow=False, region=None, along=None):
        self.tex = tex
        self.uv = list(uv) if uv is not None else None
        self.rot = rot
        self.cull = cull
        self.tint = tint
        self.glow = glow
        self.region = region
        self.along = along

    def copy(self):
        f = Face(self.tex, self.uv, self.rot, self.cull, self.tint, self.glow)
        return f


def F(tex, uv=None, **kw):
    return Face(tex, uv, **kw)


class Element:
    def __init__(self, frm, to, faces, name=None, rotation=None, shade=True):
        self.frm = [float(v) for v in frm]
        self.to = [float(v) for v in to]
        for i in range(3):
            if self.frm[i] > self.to[i]:
                raise ValueError("element %s has from > to" % name)
        self.name = name
        self.rotation = rotation
        self.shade = shade
        self.faces = {}
        for d, f in faces.items():
            if d not in DIRS:
                raise ValueError("bad face %s" % d)
            if f is None:
                continue
            f = f if isinstance(f, Face) else Face(*f) if isinstance(f, tuple) else f
            self._resolve(d, f)
            self.faces[d] = f

    def _resolve(self, d, f):
        if f.along is not None:
            corners = face_corners(d, self.frm, self.to)
            f.uv, f.rot = solve_uv([f.along(c) for c in corners])
            f.along = None
        elif f.uv is None:
            uv = auto_uv(d, self.frm, self.to)
            if f.region is not None:
                du = f.region[0] - min(uv[0], uv[2])
                dv = f.region[1] - min(uv[1], uv[3])
                uv = [uv[0] + du, uv[1] + dv, uv[2] + du, uv[3] + dv]
            f.uv = uv

    def size(self):
        return [self.to[i] - self.frm[i] for i in range(3)]

    def to_json(self):
        out = {}
        if self.name:
            out["name"] = self.name
        out["from"] = [_num(v) for v in self.frm]
        out["to"] = [_num(v) for v in self.to]
        if self.rotation:
            r = dict(self.rotation)
            r["origin"] = [_num(v) for v in r["origin"]]
            out["rotation"] = r
        if not self.shade:
            out["shade"] = False
        faces = {}
        for d in DIRS:
            f = self.faces.get(d)
            if f is None:
                continue
            fd = {"uv": [_num(v) for v in f.uv], "texture": "#" + f.tex}
            if f.rot:
                fd["rotation"] = f.rot
            if f.cull:
                fd["cullface"] = f.cull
            if f.tint is not None:
                fd["tintindex"] = f.tint
            if f.glow:
                fd["forge_data"] = dict(GLOW)
            faces[d] = fd
        out["faces"] = faces
        return out


def box(frm, to, tex=None, faces=None, name=None, cull_outer=False, skip=(), **facekw):
    out = {}
    for d in DIRS:
        if d in skip:
            continue
        if faces and d in faces:
            out[d] = faces[d]
            continue
        if tex is None:
            continue
        f = Face(tex, **facekw)
        if cull_outer and on_boundary(d, frm, to):
            f.cull = d
        out[d] = f
    return Element(frm, to, out, name=name)


def on_boundary(d, frm, to):
    return {
        "down": frm[1] <= 0, "up": to[1] >= 16, "north": frm[2] <= 0,
        "south": to[2] >= 16, "west": frm[0] <= 0, "east": to[0] >= 16,
    }[d]

def _rot_point(p, axis, steps):
    x, y, z = p
    for _ in range(steps % 4):
        if axis == "y":
            x, z = 16 - z, x
        else:
            y, z = z, 16 - y
    return (x, y, z)


def _rot_dir(d, axis, steps):
    n = NORMALS[d]
    p = (8 + n[0], 8 + n[1], 8 + n[2])
    q = _rot_point(p, axis, steps)
    v = (round(q[0] - 8), round(q[1] - 8), round(q[2] - 8))
    for k, nn in NORMALS.items():
        if nn == v:
            return k
    raise ValueError


def rotate_element(el, axis, degrees):
    steps = (degrees // 90) % 4
    if steps == 0:
        return el
    if el.rotation:
        raise ValueError("rotating angled elements is not supported")
    a = _rot_point(el.frm, axis, steps)
    b = _rot_point(el.to, axis, steps)
    frm = [min(a[i], b[i]) for i in range(3)]
    to = [max(a[i], b[i]) for i in range(3)]
    faces = {}
    for d, f in el.faces.items():
        old = face_corners(d, el.frm, el.to)
        uvs = corner_uvs(f.uv, f.rot)
        moved = {tuple(round(c, 6) for c in _rot_point(p, axis, steps)): uv for p, uv in zip(old, uvs)}
        nd = _rot_dir(d, axis, steps)
        new = face_corners(nd, frm, to)
        cu = [moved[tuple(round(c, 6) for c in p)] for p in new]
        uv, rot = solve_uv(cu)
        g = f.copy()
        g.uv, g.rot = uv, rot
        if f.cull:
            g.cull = _rot_dir(f.cull, axis, steps)
        faces[nd] = g
    return Element(frm, to, faces, name=el.name)

BLOCK_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
}


def display(**over):
    d = {k: {kk: list(vv) for kk, vv in v.items()} for k, v in BLOCK_DISPLAY.items()}
    for k, v in over.items():
        d[k] = v
    return d


def _rx(v, a):
    c, s = math.cos(a), math.sin(a)
    return (v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c)


def _ry(v, a):
    c, s = math.cos(a), math.sin(a)
    return (v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c)


def _rz(v, a):
    c, s = math.cos(a), math.sin(a)
    return (v[0] * c - v[1] * s, v[0] * s + v[1] * c, v[2])


def apply_display(p, t):
    sc = t.get("scale", [1, 1, 1])
    rot = t.get("rotation", [0, 0, 0])
    tr = t.get("translation", [0, 0, 0])
    v = tuple((p[i] / 16.0 - 0.5) * sc[i] for i in range(3))
    v = _rz(v, math.radians(rot[2]))
    v = _ry(v, math.radians(rot[1]))
    v = _rx(v, math.radians(rot[0]))
    return tuple(v[i] + tr[i] / 16.0 for i in range(3))


def apply_element_rotation(p, r):
    if not r:
        return p
    o = r["origin"]
    a = math.radians(r["angle"])
    v = (p[0] - o[0], p[1] - o[1], p[2] - o[2])
    axis = r["axis"]
    v = {"x": _rx, "y": _ry, "z": _rz}[axis](v, a)
    if r.get("rescale"):
        k = 1.0 / math.cos(a)
        v = tuple(v[i] if "xyz"[i] == axis else v[i] * k for i in range(3))
    return (v[0] + o[0], v[1] + o[1], v[2] + o[2])

class Model:
    def __init__(self, path, elements=None, textures=None, parent=None, disp=None, extra=None,
                 overrides=None, emissive=None, render_type=None, gui_light=None, ao=None):
        self.path = path
        self.elements = elements or []
        self.textures = dict(textures or {})
        self.parent = parent
        self.display = disp
        self.extra = extra or {}
        self.overrides = overrides
        self.emissive = emissive
        self.render_type = render_type
        self.gui_light = gui_light
        self.ao = ao

    def to_json(self):
        out = {}
        if self.parent:
            out["parent"] = self.parent
        if self.render_type:
            out["render_type"] = self.render_type
        if self.emissive:
            out["computercraft:emissive_texture"] = self.emissive
        if self.ao is not None:
            out["ambientocclusion"] = self.ao
        if self.gui_light:
            out["gui_light"] = self.gui_light
        out.update(self.extra)
        if self.textures:
            out["textures"] = dict(self.textures)
        if self.elements:
            out["elements"] = [e.to_json() for e in self.elements]
        if self.display:
            out["display"] = self.display
        if self.overrides:
            out["overrides"] = self.overrides
        return out

    def check(self):
        problems = []
        known = set(self.textures)
        for e in self.elements:
            for i in range(3):
                if not (-16 <= e.frm[i] <= 32 and -16 <= e.to[i] <= 32):
                    problems.append("%s: element %s outside -16..32" % (self.path, e.name))
            if e.rotation and e.rotation["angle"] not in (-45, -22.5, 0, 22.5, 45):
                problems.append("%s: bad rotation angle" % self.path)
            for d, f in e.faces.items():
                if self.parent is None and f.tex not in known:
                    problems.append("%s: #%s not defined" % (self.path, f.tex))
                for v in f.uv:
                    if v < 0 or v > 16:
                        problems.append("%s: uv %r outside 0..16" % (self.path, f.uv))
                        break
        return problems

def _num(v):
    if isinstance(v, bool):
        return v
    if isinstance(v, int):
        return v
    if abs(v - round(v)) < 1e-9:
        return int(round(v))
    return float("%.4f" % v)


def _inline(o):
    if isinstance(o, dict):
        return "{" + ", ".join('"%s": %s' % (k, _inline(v)) for k, v in o.items()) + "}"
    if isinstance(o, (list, tuple)):
        return "[" + ", ".join(_inline(v) for v in o) + "]"
    if isinstance(o, bool):
        return "true" if o else "false"
    if isinstance(o, float):
        s = ("%.4f" % o).rstrip("0").rstrip(".")
        return s if s not in ("-0", "") else "0"
    if isinstance(o, int):
        return str(o)
    if isinstance(o, str):
        return '"%s"' % o.replace("\\", "\\\\").replace('"', '\\"')
    if o is None:
        return "null"
    raise TypeError(type(o))


def dumps(o, indent=0, width=120):
    pad = "    " * indent
    line = _inline(o)
    if not isinstance(o, (dict, list, tuple)) or len(pad) + len(line) <= width:
        return line
    inner = "    " * (indent + 1)
    if isinstance(o, dict):
        parts = ['%s"%s": %s' % (inner, k, dumps(v, indent + 1, width)) for k, v in o.items()]
        return "{\n" + ",\n".join(parts) + "\n" + pad + "}"
    parts = [inner + dumps(v, indent + 1, width) for v in o]
    return "[\n" + ",\n".join(parts) + "\n" + pad + "]"

def variants_blockstate(variants):
    out = {}
    for props, model, x, y in variants:
        key = ",".join("%s=%s" % (k, props[k]) for k in sorted(props))
        v = {"model": model}
        if x:
            v["x"] = x
        if y:
            v["y"] = y
        out[key] = v
    return {"variants": out}
