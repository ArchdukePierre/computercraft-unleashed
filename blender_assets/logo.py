import math
import os
import random

import bpy
import numpy as np
from mathutils import Vector

import assets
import mcmodel as mc
import output
import reskin
from assets import Texture

SIZE = 1024
U = 1.0 / 8.0

FONTS_HEAVY = [r"C:\Windows\Fonts\seguibl.ttf", r"C:\Windows\Fonts\segoeuib.ttf"]
FONTS_BOLD = [r"C:\Windows\Fonts\segoeuib.ttf", r"C:\Windows\Fonts\seguisb.ttf"]
CYAN = (0.20, 0.86, 1.00)
VIOLET = (0.60, 0.32, 1.00)


def _lin(c):
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def _hex(h, a=1.0):
    h = h.lstrip("#")
    return tuple(_lin(int(h[i:i + 2], 16) / 255.0) for i in (0, 2, 4)) + (a,)

def _reset():
    for coll in (bpy.data.objects, bpy.data.meshes, bpy.data.materials, bpy.data.cameras, bpy.data.lights,
                 bpy.data.curves):
        for item in list(coll):
            coll.remove(item)
    sc = bpy.context.scene
    sc.render.engine = "BLENDER_EEVEE"
    sc.render.resolution_x = SIZE
    sc.render.resolution_y = SIZE
    sc.render.resolution_percentage = 100
    sc.render.film_transparent = False
    sc.render.filter_size = 1.2
    sc.render.image_settings.file_format = "PNG"
    sc.render.image_settings.color_mode = "RGB"
    sc.render.image_settings.compression = 90
    try:
        sc.eevee.taa_render_samples = 64
        sc.eevee.use_shadows = True
        sc.eevee.use_raytracing = True
    except AttributeError:
        pass
    try:
        sc.view_settings.view_transform = "Standard"
        sc.view_settings.look = "None"
    except TypeError:
        pass
    sc.view_settings.exposure = 0.0
    sc.view_settings.gamma = 1.0
    world = bpy.data.worlds.get("logo") or bpy.data.worlds.new("logo")
    world.use_nodes = True
    bg = world.node_tree.nodes.get("Background")
    bg.inputs[0].default_value = _hex("#06070c")
    bg.inputs[1].default_value = 1.0
    sc.world = world
    return sc


def _image(name, cv):
    img = bpy.data.images.new(name, cv.w, cv.h, alpha=True)
    img.alpha_mode = "STRAIGHT"
    flat = []
    for y in range(cv.h - 1, -1, -1):
        for x in range(cv.w):
            r, g, b, a = cv.px[y][x]
            flat.extend((r / 255.0, g / 255.0, b / 255.0, a / 255.0))
    img.pixels.foreach_set(flat)
    return img


def _nodes(mat):
    mat.use_nodes = True
    nt = mat.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    return nt, nt.nodes.new("ShaderNodeOutputMaterial")


def _mat_lit(name, img):
    mat = bpy.data.materials.new(name)
    nt, outn = _nodes(mat)
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = img
    tex.interpolation = "Closest"
    tex.extension = "EXTEND"
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Roughness"].default_value = 0.48
    if "Specular IOR Level" in bsdf.inputs:
        bsdf.inputs["Specular IOR Level"].default_value = 0.35
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(bsdf.outputs[0], outn.inputs["Surface"])
    return mat


def _mat_emit(name, img=None, color=None, strength=1.0):
    mat = bpy.data.materials.new(name)
    nt, outn = _nodes(mat)
    emit = nt.nodes.new("ShaderNodeEmission")
    emit.inputs["Strength"].default_value = strength
    if img is not None:
        tex = nt.nodes.new("ShaderNodeTexImage")
        tex.image = img
        tex.interpolation = "Closest"
        tex.extension = "EXTEND"
        nt.links.new(tex.outputs["Color"], emit.inputs["Color"])
    else:
        emit.inputs["Color"].default_value = tuple(color[:3]) + (1.0,)
    nt.links.new(emit.outputs[0], outn.inputs["Surface"])
    return mat


def _mat_gradient(name, c1, c2, strength, axis=0, lo=-1.0, hi=1.0):
    mat = bpy.data.materials.new(name)
    nt, outn = _nodes(mat)
    coord = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    rng = nt.nodes.new("ShaderNodeMapRange")
    rng.inputs["From Min"].default_value = lo
    rng.inputs["From Max"].default_value = hi
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].color = tuple(c1[:3]) + (1.0,)
    ramp.color_ramp.elements[1].color = tuple(c2[:3]) + (1.0,)
    emit = nt.nodes.new("ShaderNodeEmission")
    emit.inputs["Strength"].default_value = strength
    nt.links.new(coord.outputs["Object"], sep.inputs[0])
    nt.links.new(sep.outputs["XYZ"[axis]], rng.inputs["Value"])
    nt.links.new(rng.outputs["Result"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], emit.inputs["Color"])
    nt.links.new(emit.outputs[0], outn.inputs["Surface"])
    return mat

def _screen_canvas():
    from pixelart import C, Canvas, mix
    c = Canvas(16, 16, C("#000000"))
    top, bottom = C("#5fe6ff"), C("#5a2be0")
    for y in range(2, 12):
        t = (y - 2) / 9.0
        for x in range(2, 14):
            col = mix(top, bottom, t)
            if (x + y) % 2 == 0:
                col = mix(col, C("#ffffff"), 0.06)
            c.set(x, y, col)
    for x, y in ((3, 3), (4, 4), (3, 5), (6, 5), (7, 5)):
        c.set(x, y, C("#ffffff"))
    for x in range(9, 13):
        c.set(x, 3, mix(top, C("#ffffff"), 0.35))
    for x in range(3, 11):
        c.set(x, 7, mix(mix(top, bottom, 0.55), C("#ffffff"), 0.3))
    for x in range(3, 8):
        c.set(x, 9, mix(mix(top, bottom, 0.8), C("#ffffff"), 0.3))
    return c


def _computer(A):
    els, textures, _, _ = A.resolve_model("computercraft:block/computer_advanced_on")
    mats, cache = [], {}

    def mat_for(key, factory):
        if key not in cache:
            cache[key] = len(mats)
            mats.append(factory())
        return cache[key]

    verts, polys = [], []
    for el in els:
        if el.name == "cursor":
            continue
        for d, f in el.faces.items():
            loc = textures[f.tex]
            if el.name == "screen":
                mi = mat_for("screen", lambda: _mat_emit("logo_screen", _image("logo_screen", _screen_canvas()),
                                                         strength=1.35))
            elif el.name == "power_led":
                cv = A.find_texture(loc).frames[0]
                mi = mat_for("led", lambda: _mat_emit("logo_led", _image("logo_led", cv), strength=2.0))
            else:
                cv = A.find_texture(loc)
                cv = cv.frames[0] if isinstance(cv, Texture) else None
                mi = mat_for(loc, lambda: _mat_lit("logo_" + loc.split("/")[-1], _image(loc, cv)))
            corners = mc.face_corners(d, el.frm, el.to)
            cuv = mc.corner_uvs(f.uv, f.rot)
            n = mc.NORMALS[d]
            push = 0.02 if el.name == "power_led" else 0.0
            base = len(verts)
            for p, (u, v) in zip(corners, cuv):
                q = (p[0] + n[0] * push - 8, p[1] + n[1] * push - 8, p[2] + n[2] * push - 8)
                verts.append(((q[0] * U, -q[2] * U, q[1] * U), (u / 16.0, 1.0 - v / 16.0)))
            polys.append(((base, base + 1, base + 2, base + 3), mi))
    mesh = bpy.data.meshes.new("logo_computer")
    mesh.from_pydata([v[0] for v in verts], [], [p for p, _ in polys])
    mesh.update()
    uvl = mesh.uv_layers.new(name="UVMap")
    for i, poly in enumerate(mesh.polygons):
        poly.material_index = polys[i][1]
        for li in poly.loop_indices:
            uvl.data[li].uv = verts[mesh.loops[li].vertex_index][1]
    for m in mats:
        mesh.materials.append(m)
    obj = bpy.data.objects.new("logo_computer", mesh)
    bpy.context.scene.collection.objects.link(obj)
    return obj

def _camera():
    cam_data = bpy.data.cameras.new("logo_cam")
    cam_data.lens = 58
    cam_data.sensor_width = 36
    cam_data.clip_start = 0.1
    cam_data.clip_end = 200
    cam = bpy.data.objects.new("logo_cam", cam_data)
    bpy.context.scene.collection.objects.link(cam)
    bpy.context.scene.camera = cam
    az, el, dist = math.radians(30), math.radians(20), 10.0
    cam.location = Vector((math.sin(az) * math.cos(el) * dist, math.cos(az) * math.cos(el) * dist,
                           math.sin(el) * dist))
    target = Vector((0.0, 0.0, -0.95))
    cam.rotation_euler = (target - cam.location).to_track_quat("-Z", "Y").to_euler()
    return cam, dist


def _light(name, kind, loc, target, energy, color, size=1.0):
    ld = bpy.data.lights.new(name, kind)
    ld.energy = energy
    ld.color = color
    if kind == "AREA":
        ld.size = size
    ob = bpy.data.objects.new(name, ld)
    ob.location = loc
    ob.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
    bpy.context.scene.collection.objects.link(ob)
    return ob


def _lights():
    _light("key", "AREA", (6.0, 2.0, 6.5), (0, 0, 0), 520, (1.0, 0.95, 0.86), size=4.0)
    _light("fill", "AREA", (-3.0, 7.0, 1.0), (0, 0, 0), 110, (0.75, 0.85, 1.0), size=5.0)
    _light("rim_cyan", "AREA", (2.2, -6.5, 0.6), (0, 0, 0.0), 700, CYAN, size=2.5)
    _light("rim_violet", "AREA", (-3.5, -6.0, 0.8), (0, 0, 0.0), 800, VIOLET, size=2.5)
    _light("screen_spill", "AREA", (0.0, 1.3, 0.1), (0, 6, 0.1), 220, (0.55, 0.6, 1.0), size=1.6)


def _arc(name, pts, radii, mat, bevel=0.022):
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions = "3D"
    cu.bevel_depth = bevel
    cu.bevel_resolution = 3
    cu.use_fill_caps = True
    sp = cu.splines.new("POLY")
    sp.points.add(len(pts) - 1)
    for p, co, r in zip(sp.points, pts, radii):
        p.co = (co[0], co[1], co[2], 1.0)
        p.radius = r
    ob = bpy.data.objects.new(name, cu)
    ob.data.materials.append(mat)
    bpy.context.scene.collection.objects.link(ob)
    return ob


def _orbit_points(rx, ry, normal, major, start, sweep, n=160):
    nrm = Vector(normal).normalized()
    u = Vector(major)
    u = (u - nrm * u.dot(nrm)).normalized()
    v = nrm.cross(u)
    pts = []
    for i in range(n + 1):
        a = start + sweep * i / n
        pts.append(u * (rx * math.cos(a)) + v * (ry * math.sin(a)))
    return pts


def _orbit(name, mat, pts, bevel=0.024):
    n = len(pts) - 1
    radii = [math.sin(math.pi * i / n) ** 0.8 for i in range(n + 1)]
    return _arc(name, pts, radii, mat, bevel)


def _sparks(trails, mats):
    rng = random.Random(1129)
    verts, faces, idx = [], [], []
    for mi, pts in trails:
        n = len(pts) - 1
        for i in range(12, n - 8, 11):
            t = i / n
            strength = math.sin(math.pi * t)
            c = pts[i] + Vector((rng.uniform(-0.22, 0.22), rng.uniform(-0.22, 0.22), rng.uniform(-0.22, 0.22)))
            s = 0.016 + 0.032 * strength * rng.uniform(0.6, 1.0)
            b = len(verts)
            for dx in (-s, s):
                for dy in (-s, s):
                    for dz in (-s, s):
                        verts.append((c.x + dx, c.y + dy, c.z + dz))
            for f in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)):
                faces.append(tuple(b + k for k in f))
                idx.append(mi if rng.random() < 0.9 else 2)
    mesh = bpy.data.meshes.new("logo_sparks")
    mesh.from_pydata(verts, [], faces)
    mesh.update()
    for i, p in enumerate(mesh.polygons):
        p.material_index = idx[i]
    for m in mats:
        mesh.materials.append(m)
    ob = bpy.data.objects.new("logo_sparks", mesh)
    bpy.context.scene.collection.objects.link(ob)
    return ob


def _energy():
    cyan = _mat_emit("logo_cyan", color=(0.10, 0.80, 1.0), strength=1.6)
    violet = _mat_emit("logo_violet", color=(0.27, 0.07, 1.0), strength=1.7)
    white = _mat_emit("logo_white", color=(0.8, 0.88, 1.0), strength=1.4)
    pv = _orbit_points(2.3, 1.38, (0.37, 0.82, 0.44), (1.0, -0.4, -0.2), math.radians(-25), math.radians(255))
    pc = _orbit_points(2.0, 1.25, (-0.62, 0.52, 0.58), (0.25, 0.25, 1.0), math.radians(290), math.radians(245))
    _orbit("orbit_violet", violet, pv, bevel=0.032)
    _orbit("orbit_cyan", cyan, pc, bevel=0.032)
    _sparks([(0, pc), (1, pv)], [cyan, violet, white])


def _backdrop(cam, dist):
    d = dist + 9.0
    w = d * cam.data.sensor_width / cam.data.lens * 1.25
    mesh = bpy.data.meshes.new("logo_backdrop")
    mesh.from_pydata([(-w / 2, -w / 2, 0), (w / 2, -w / 2, 0), (w / 2, w / 2, 0), (-w / 2, w / 2, 0)], [],
                     [(0, 1, 2, 3)])
    ob = bpy.data.objects.new("logo_backdrop", mesh)
    bpy.context.scene.collection.objects.link(ob)
    ob.parent = cam
    ob.location = (0.0, w * 0.14, -d)
    mat = bpy.data.materials.new("logo_backdrop")
    nt, outn = _nodes(mat)
    coord = nt.nodes.new("ShaderNodeTexCoord")
    grad = nt.nodes.new("ShaderNodeTexGradient")
    grad.gradient_type = "SPHERICAL"
    mapping = nt.nodes.new("ShaderNodeMapping")
    mapping.inputs["Scale"].default_value = (1.0 / (w * 0.42), 1.0 / (w * 0.42), 1.0)
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = _hex("#05060b")
    ramp.color_ramp.elements[1].position = 1.0
    ramp.color_ramp.elements[1].color = _hex("#3b2180")
    mid = ramp.color_ramp.elements.new(0.5)
    mid.color = _hex("#100e2a")
    mid2 = ramp.color_ramp.elements.new(0.8)
    mid2.color = _hex("#22175a")
    emit = nt.nodes.new("ShaderNodeEmission")
    emit.inputs["Strength"].default_value = 1.0
    nt.links.new(coord.outputs["Object"], mapping.inputs["Vector"])
    nt.links.new(mapping.outputs["Vector"], grad.inputs["Vector"])
    nt.links.new(grad.outputs["Fac"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], emit.inputs["Color"])
    nt.links.new(emit.outputs[0], outn.inputs["Surface"])
    mesh.materials.append(mat)
    return ob


def _font(paths):
    for p in paths:
        if os.path.isfile(p):
            return bpy.data.fonts.load(p, check_existing=True), False
    inter = os.path.join(os.path.dirname(bpy.app.binary_path), "%d.%d" % bpy.app.version[:2], "datafiles", "fonts",
                         "Inter.woff2")
    return bpy.data.fonts.load(inter, check_existing=True), True


def _words(cam, dist):
    d = 4.0
    vis = d * cam.data.sensor_width / cam.data.lens

    def place(body, fonts, mat_fn, width_frac, y_px, tracking):
        font, fallback = _font(fonts)
        cu = bpy.data.curves.new("logo_" + body, "FONT")
        cu.body = body
        cu.font = font
        cu.size = 1.0
        cu.align_x = "CENTER"
        cu.align_y = "CENTER"
        cu.space_character = tracking
        cu.offset = 0.02 if fallback else 0.0
        cu.resolution_u = 24
        ob = bpy.data.objects.new("logo_" + body, cu)
        bpy.context.scene.collection.objects.link(ob)
        ob.parent = cam
        bpy.context.view_layer.update()
        width = max(1e-6, ob.dimensions.x)
        ob.data.materials.append(mat_fn(width))
        k = vis * width_frac / width
        ob.scale = (k, k, k)
        ob.location = (0.0, (0.5 - y_px / SIZE) * vis, -d)
        return ob

    place("ComputerCraft", FONTS_BOLD, lambda w: _mat_emit("logo_text_white", color=_hex("#f4f6fa"), strength=0.97),
          0.70, 790, 1.0)
    place("UNLEASHED", FONTS_HEAVY,
          lambda w: _mat_gradient("logo_text_grad", _hex("#45e0ff"), _hex("#a36bff"), 0.97, 0, -w / 2, w / 2),
          0.88, 905, 1.16)


def _compositor():
    sc = bpy.context.scene
    ng = bpy.data.node_groups.get("logo_comp") or bpy.data.node_groups.new("logo_comp", "CompositorNodeTree")
    for n in list(ng.nodes):
        ng.nodes.remove(n)
    if not ng.interface.items_tree:
        ng.interface.new_socket("Image", in_out="OUTPUT", socket_type="NodeSocketColor")
    rl = ng.nodes.new("CompositorNodeRLayers")
    glare = ng.nodes.new("CompositorNodeGlare")
    glare.inputs["Type"].default_value = "Bloom"
    for k, v in (("Threshold", 1.0), ("Strength", 0.55), ("Size", 0.62), ("Quality", None)):
        if v is not None and k in glare.inputs:
            try:
                glare.inputs[k].default_value = v
            except (TypeError, ValueError):
                pass
    out = ng.nodes.new("NodeGroupOutput")
    ng.links.new(rl.outputs["Image"], glare.inputs["Image"])
    ng.links.new(glare.outputs[0], out.inputs[0])
    sc.compositing_node_group = ng
    sc.render.use_compositing = True

def _read(path):
    img = bpy.data.images.load(path, check_existing=False)
    w, h = img.size
    a = np.empty(w * h * 4, dtype=np.float32)
    img.pixels.foreach_get(a)
    bpy.data.images.remove(img)
    return a.reshape(h, w, 4)


def _write(path, a):
    output._record(path)
    h, w = a.shape[:2]
    img = bpy.data.images.new("logo_out", w, h, alpha=False)
    img.pixels.foreach_set(np.ascontiguousarray(a, dtype=np.float32).ravel())
    img.filepath_raw = path
    img.file_format = "PNG"
    img.save()
    bpy.data.images.remove(img)


def _box(a, k):
    h, w = a.shape[:2]
    return a.reshape(h // k, k, w // k, k, 4).mean(axis=(1, 3))


def _sizes_sheet(a512):
    bg = np.array([0.13, 0.14, 0.16, 1.0], dtype=np.float32)
    sheet = np.tile(bg, (512, 512 + 16 + 128 + 16 + 64 + 16 + 32 + 16, 1)).astype(np.float32)
    x = 0
    for k in (1, 4, 8, 16):
        img = a512 if k == 1 else _box(a512, k)
        h, w = img.shape[:2]
        sheet[512 - h:512, x:x + w] = img
        x += w + 16
    return sheet


def render():
    A = assets.Assets()
    reskin.build(A)
    sc = _reset()
    _computer(A)
    cam, dist = _camera()
    _lights()
    _energy()
    _backdrop(cam, dist)
    _words(cam, dist)
    _compositor()
    big = os.path.join(output.PREVIEWS, "logo.png")
    output._record(big)
    sc.render.filepath = big
    bpy.ops.render.render(write_still=True)
    a = _read(big)
    a512 = _box(a, SIZE // 512)
    _write(output.LOGO, a512)
    _write(output.ICON, _box(a512, 4))
    sheet = os.path.join(output.PREVIEWS, "logo_sizes.png")
    _write(sheet, _sizes_sheet(a512))
    return [big, output.LOGO, output.ICON, sheet]
