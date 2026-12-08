import math
import os

import bpy
from mathutils import Vector

import mcmodel as mc
from assets import Texture

BG_SRGB = (0.30, 0.33, 0.37)


def _lin(c):
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def mc_to_bl(p):
    return Vector((p[0], -p[2], p[1]))


class Renderer:
    def __init__(self, assets):
        self.assets = assets
        self.images = {}
        self.materials = {}
        self.scene = bpy.context.scene
        self._clear_all()
        self._setup()

    def _clear_all(self):
        for coll in (bpy.data.objects, bpy.data.meshes, bpy.data.materials, bpy.data.cameras, bpy.data.lights):
            for item in list(coll):
                coll.remove(item)

    def _setup(self):
        sc = self.scene
        engines = [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties["engine"].enum_items]
        sc.render.engine = "BLENDER_EEVEE" if "BLENDER_EEVEE" in engines else engines[0]
        try:
            sc.eevee.taa_render_samples = 16
        except AttributeError:
            pass
        sc.render.film_transparent = False
        sc.render.filter_size = 1.0
        sc.render.resolution_percentage = 100
        sc.render.image_settings.file_format = "PNG"
        sc.render.image_settings.color_mode = "RGB"
        sc.render.image_settings.compression = 90
        try:
            sc.view_settings.view_transform = "Standard"
            sc.view_settings.look = "None"
        except TypeError:
            pass
        sc.view_settings.exposure = 0.0
        sc.view_settings.gamma = 1.0
        world = bpy.data.worlds.get("preview") or bpy.data.worlds.new("preview")
        world.use_nodes = True
        bgn = world.node_tree.nodes.get("Background")
        bgn.inputs[0].default_value = tuple(_lin(c) for c in BG_SRGB) + (1.0,)
        bgn.inputs[1].default_value = 1.0
        sc.world = world
        cam_data = bpy.data.cameras.new("preview_cam")
        cam_data.type = "ORTHO"
        cam_data.clip_start = 0.01
        cam_data.clip_end = 200.0
        self.cam = bpy.data.objects.new("preview_cam", cam_data)
        sc.collection.objects.link(self.cam)
        sc.camera = self.cam

    def _image(self, res_loc, frame=None, use_pack=True):
        key = (res_loc, frame, use_pack)
        if key in self.images:
            return self.images[key]
        src = self.assets.find_texture(res_loc, use_pack)
        if isinstance(src, Texture):
            idx = src.preview_frame if frame is None else frame
            cv = src.frames[min(idx, len(src.frames) - 1)]
            img = bpy.data.images.new("prev_%d" % len(self.images), cv.w, cv.h, alpha=True)
            img.alpha_mode = "STRAIGHT"
            flat = []
            for y in range(cv.h - 1, -1, -1):
                for x in range(cv.w):
                    r, g, b, a = cv.px[y][x]
                    flat.extend((r / 255.0, g / 255.0, b / 255.0, a / 255.0))
            img.pixels.foreach_set(flat)
            frames = 1
            clear = any(p[3] < 255 for row in cv.px for p in row)
        else:
            img = bpy.data.images.load(src, check_existing=False)
            frames = max(1, img.size[1] // max(1, img.size[0]))
            clear = min(img.pixels[3::4]) < 1.0
        self.images[key] = (img, frames, clear)
        return self.images[key]

    def _material(self, res_loc, frame, use_pack):
        key = (res_loc, frame, use_pack)
        if key in self.materials:
            return self.materials[key]
        img, frames, clear = self._image(res_loc, frame, use_pack)
        mat = bpy.data.materials.new("m_%d" % len(self.materials))
        mat.use_nodes = True
        mat.use_backface_culling = True
        if hasattr(mat, "surface_render_method"):
            mat.surface_render_method = "BLENDED" if clear else "DITHERED"
        elif hasattr(mat, "blend_method"):
            mat.blend_method = "BLEND" if clear else "OPAQUE"
        nt = mat.node_tree
        for n in list(nt.nodes):
            nt.nodes.remove(n)
        tex = nt.nodes.new("ShaderNodeTexImage")
        tex.image = img
        tex.interpolation = "Closest"
        tex.extension = "EXTEND"
        attr = nt.nodes.new("ShaderNodeAttribute")
        attr.attribute_name = "mcshade"
        mul = nt.nodes.new("ShaderNodeVectorMath")
        mul.operation = "MULTIPLY"
        emit = nt.nodes.new("ShaderNodeEmission")
        emit.inputs["Strength"].default_value = 1.0
        clear = nt.nodes.new("ShaderNodeBsdfTransparent")
        mixs = nt.nodes.new("ShaderNodeMixShader")
        outn = nt.nodes.new("ShaderNodeOutputMaterial")
        nt.links.new(tex.outputs["Color"], mul.inputs[0])
        nt.links.new(attr.outputs["Color"], mul.inputs[1])
        nt.links.new(mul.outputs["Vector"], emit.inputs["Color"])
        nt.links.new(tex.outputs["Alpha"], mixs.inputs["Fac"])
        nt.links.new(clear.outputs[0], mixs.inputs[1])
        nt.links.new(emit.outputs[0], mixs.inputs[2])
        nt.links.new(mixs.outputs[0], outn.inputs["Surface"])
        self.materials[key] = (mat, frames)
        return self.materials[key]

    def build(self, parts, mode, disp, frame=None):
        verts, polys, uvs, shades, mats = [], [], [], [], []
        mat_index = {}
        for part in parts:
            use_pack = part.get("pack", True)
            els, textures, mdisp, emissive = self.assets.resolve_model(part["model"], use_pack)
            xr, yr = part.get("x", 0), part.get("y", 0)
            off = part.get("offset", (0, 0, 0))
            tint = part.get("tint")
            for el in els:
                for d, f in el.faces.items():
                    tex_loc = textures.get(f.tex)
                    if tex_loc is None:
                        raise KeyError("%s: #%s unresolved" % (part["model"], f.tex))
                    if ":" not in tex_loc:
                        tex_loc = "minecraft:" + tex_loc
                    mkey = (tex_loc, frame, use_pack)
                    if mkey not in mat_index:
                        mat, frames = self._material(tex_loc, frame, use_pack)
                        mat_index[mkey] = (len(mats), frames)
                        mats.append(mat)
                    mi, frames = mat_index[mkey]
                    corners = mc.face_corners(d, el.frm, el.to)
                    cuv = mc.corner_uvs(f.uv, f.rot)
                    glow = f.glow or (emissive is not None and f.tex == emissive)
                    s = 1.0 if (glow or not el.shade) else mc.FACE_SHADE[_rotated_dir(d, xr, yr)]
                    s = s ** 2.2
                    col = (s, s, s, 1.0)
                    if tint is not None and f.tint is not None:
                        col = tuple(_lin(tint[i] / 255.0) * s for i in range(3)) + (1.0,)
                    base = len(verts)
                    for p, (u, v) in zip(corners, cuv):
                        q = mc.apply_element_rotation(p, el.rotation)
                        q = _block_rotate(q, xr, yr)
                        if mode == "gui":
                            w = mc.apply_display(q, disp)
                        else:
                            w = tuple(q[i] / 16.0 - 0.5 + off[i] for i in range(3))
                        verts.append(mc_to_bl(w))
                        uvs.append((u / 16.0, 1.0 - (v / 16.0) / frames))
                        shades.append(col)
                    polys.append(((base, base + 1, base + 2, base + 3), mi))
        mesh = bpy.data.meshes.new("preview_mesh")
        mesh.from_pydata([tuple(v) for v in verts], [], [p for p, _ in polys])
        mesh.update()
        uvl = mesh.uv_layers.new(name="UVMap")
        shl = mesh.color_attributes.new(name="mcshade", type="FLOAT_COLOR", domain="CORNER")
        for i, poly in enumerate(mesh.polygons):
            poly.material_index = polys[i][1]
            for li in poly.loop_indices:
                vi = mesh.loops[li].vertex_index
                uvl.data[li].uv = uvs[vi]
                shl.data[li].color = shades[vi]
        for m in mats:
            mesh.materials.append(m)
        obj = bpy.data.objects.new("preview_obj", mesh)
        self.scene.collection.objects.link(obj)
        return obj, verts

    def clear_objects(self):
        for o in list(self.scene.collection.objects):
            if o is not self.cam:
                bpy.data.objects.remove(o, do_unlink=True)
        for m in list(bpy.data.meshes):
            if m.users == 0:
                bpy.data.meshes.remove(m)

    def camera_gui(self, scale=1.0):
        self.cam.data.ortho_scale = scale
        self.cam.location = (0.0, -10.0, 0.0)
        self.cam.rotation_euler = (math.radians(90), 0.0, 0.0)

    def camera_world(self, verts, direction=(0.612, 0.612, 0.5), margin=1.12, aspect=1.0):
        d = Vector(direction).normalized()
        lo = Vector((min(v.x for v in verts), min(v.y for v in verts), min(v.z for v in verts)))
        hi = Vector((max(v.x for v in verts), max(v.y for v in verts), max(v.z for v in verts)))
        center = (lo + hi) / 2
        self.cam.location = center + d * 50.0
        rot = (-d).to_track_quat("-Z", "Y")
        self.cam.rotation_euler = rot.to_euler()
        right = rot @ Vector((1, 0, 0))
        up = rot @ Vector((0, 1, 0))
        xs = [(v - center).dot(right) for v in verts]
        ys = [(v - center).dot(up) for v in verts]
        xr, yr = max(xs) - min(xs), max(ys) - min(ys)
        span = (max(xr, yr * aspect) if aspect >= 1 else max(xr / aspect, yr)) * margin
        mid = (max(xs) + min(xs)) / 2, (max(ys) + min(ys)) / 2
        self.cam.location = center + d * 50.0 + right * mid[0] + up * mid[1]
        self.cam.data.ortho_scale = span

    def render(self, spec, path):
        self.clear_objects()
        sc = self.scene
        w = spec.get("width") or spec["size"]
        h = spec.get("height") or spec["size"]
        sc.render.resolution_x = w
        sc.render.resolution_y = h
        mode = spec["mode"]
        disp = spec["disp"]
        if mode == "gui" and disp is None:
            _, _, mdisp, _ = self.assets.resolve_model(spec["parts"][0]["model"], spec["parts"][0].get("pack", True))
            disp = mdisp.get("gui", mc.BLOCK_DISPLAY["gui"])
        obj, verts = self.build(spec["parts"], mode, disp, spec.get("frame"))
        if mode == "gui":
            self.camera_gui()
        else:
            self.camera_world(verts, aspect=w / float(h))
        sc.render.filepath = path
        bpy.ops.render.render(write_still=True)


def _rotated_dir(d, xr, yr):
    if not xr and not yr:
        return d
    n = mc.NORMALS[d]
    p = (8 + n[0], 8 + n[1], 8 + n[2])
    q = _block_rotate(p, xr, yr)
    v = (round(q[0] - 8), round(q[1] - 8), round(q[2] - 8))
    for k, nn in mc.NORMALS.items():
        if nn == v:
            return k
    return d


def _block_rotate(p, xr, yr):
    x, y, z = p
    for _ in range((xr // 90) % 4):
        y, z = z, 16 - y
    for _ in range((yr // 90) % 4):
        x, z = 16 - z, x
    return (x, y, z)
