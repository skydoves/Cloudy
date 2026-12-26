"""Shared helpers for the showcase plates: materials, scattering, camera, and the color + geometry passes."""
import bmesh, bpy, math, os, random, sys, time
from mathutils import Vector

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "out")


def reset(seed=7):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    random.seed(seed)


def principled(name, color, rough=0.6, metal=0.0, emit=None, strength=0.0, bump=0.0, scale=8.0,
               transmission=0.0, color2=None, ior=1.45, coat=0.0, world=False):
    """`world` samples the grain in world space, so stretched unit meshes keep an even texture."""
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metal
    b.inputs["IOR"].default_value = ior
    b.inputs["Transmission Weight"].default_value = transmission
    b.inputs["Coat Weight"].default_value = coat
    if emit:
        b.inputs["Emission Color"].default_value = (*emit, 1)
        b.inputs["Emission Strength"].default_value = strength
    if bump or color2:
        tc = nt.nodes.new("ShaderNodeTexCoord")
        n = nt.nodes.new("ShaderNodeTexNoise")
        n.inputs["Scale"].default_value = scale
        n.inputs["Detail"].default_value = 8
        position = nt.nodes.new("ShaderNodeNewGeometry").outputs["Position"] if world else tc.outputs["Object"]
        nt.links.new(position, n.inputs["Vector"])
        if bump:
            bp = nt.nodes.new("ShaderNodeBump")
            bp.inputs["Strength"].default_value = bump
            bp.inputs["Distance"].default_value = 0.1
            nt.links.new(n.outputs["Fac"], bp.inputs["Height"])
            nt.links.new(bp.outputs["Normal"], b.inputs["Normal"])
        if color2:
            r = nt.nodes.new("ShaderNodeValToRGB")
            r.color_ramp.elements[0].position = 0.35
            r.color_ramp.elements[1].position = 0.65
            r.color_ramp.elements[0].color = (*color, 1)
            r.color_ramp.elements[1].color = (*color2, 1)
            nt.links.new(n.outputs["Fac"], r.inputs["Fac"])
            nt.links.new(r.outputs["Color"], b.inputs["Base Color"])
    return m


_meshes = {}


def _mesh(key, mat, build, smooth_angle=None):
    """Shares one mesh per shape; the ops equivalents re-evaluate the whole scene on every call."""
    key = (*key, mat.name)
    if key not in _meshes:
        me = bpy.data.meshes.new(str(key[0]))
        bm = bmesh.new()
        build(bm)
        bm.to_mesh(me)
        bm.free()
        me.materials.append(mat)
        if smooth_angle is not None:
            me.shade_smooth()
            me.set_sharp_from_angle(angle=smooth_angle)
        _meshes[key] = me
    return _meshes[key]


def _place(me, loc, rot=(0, 0, 0), scale=(1, 1, 1)):
    o = bpy.data.objects.new(me.name, me)
    o.location, o.rotation_euler, o.scale = loc, rot, scale
    bpy.context.collection.objects.link(o)
    return o


def cyl(x, y, z, r, h, mat, r2=None, verts=48, smooth=True, rot=(0, 0, 0)):
    ratio = 1.0 if r2 is None else r2 / r
    me = _mesh(("cyl", round(ratio, 4), verts, smooth), mat, lambda bm: bmesh.ops.create_cone(
        bm, cap_ends=True, segments=verts, radius1=1, radius2=ratio, depth=1), math.radians(40) if smooth else None)
    return _place(me, (x, y, z + h / 2), rot, (r, r, h))


def box(x, y, z, sx, sy, sz, mat, rot=0.0):
    me = _mesh(("box",), mat, lambda bm: bmesh.ops.create_cube(bm, size=1))
    return _place(me, (x, y, z + sz / 2), (0, 0, rot), (sx, sy, sz))


def ball(x, y, z, r, mat, sub=4):
    me = _mesh(("ball", sub), mat, lambda bm: bmesh.ops.create_icosphere(bm, subdivisions=sub, radius=1), math.pi)
    return _place(me, (x, y, z), (0, 0, 0), (r, r, r))


def instance(src, loc, scale=1.0, rot=(0, 0, 0)):
    o = src.copy()
    o.location = loc
    o.rotation_euler = rot
    o.scale = (scale,) * 3 if isinstance(scale, (int, float)) else scale
    bpy.context.collection.objects.link(o)
    return o


def join(objs, name):
    """Bakes object transforms into a single mesh and removes the parts."""
    bm = bmesh.new()
    mats = []
    for o in objs:
        me = o.data.copy()
        me.transform(o.matrix_basis)
        base = len(mats)
        mats.extend(me.materials)
        start = len(bm.faces)
        bm.from_mesh(me)
        bm.faces.ensure_lookup_table()
        for f in bm.faces[start:]:
            f.material_index += base
        bpy.data.objects.remove(o)
    out = bpy.data.meshes.new(name)
    bm.to_mesh(out)
    bm.free()
    for m in mats:
        out.materials.append(m)
    o = bpy.data.objects.new(name, out)
    bpy.context.collection.objects.link(o)
    return o


def grid(size, res, height, mat, loc=(0, 0, 0)):
    n = res + 1
    step = size / res
    verts = []
    for j in range(n):
        for i in range(n):
            x, y = -size / 2 + i * step, -size / 2 + j * step
            verts.append((x, y, height(x + loc[0], y + loc[1])))
    faces = [(j * n + i, j * n + i + 1, (j + 1) * n + i + 1, (j + 1) * n + i) for j in range(res) for i in range(res)]
    me = bpy.data.meshes.new("grid")
    me.from_pydata(verts, [], faces)
    me.materials.append(mat)
    me.shade_smooth()
    return _place(me, loc)


def light(kind, loc, energy, color, size=1.0, target=None, angle=None, glossy=True):
    bpy.ops.object.light_add(type=kind, location=loc)
    o = bpy.context.object
    o.data.energy = energy
    o.data.color = color
    if kind == "AREA":
        o.data.size = size
        o.visible_camera = False
        o.visible_glossy = glossy
    elif kind == "SUN":
        o.data.angle = angle or 0.02
    else:
        o.data.shadow_soft_size = size
    if target is not None:
        o.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
    return o


def sky(stops, stars=0.0, strength=1.0, star_scale=260.0):
    """Vertical gradient world. `stops` are (elevation 0..1, rgb)."""
    w = bpy.data.worlds.new("w")
    bpy.context.scene.world = w
    w.use_nodes = True
    nt = w.node_tree
    bg = next(n for n in nt.nodes if n.type == "BACKGROUND")
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(tc.outputs["Generated"], sep.inputs[0])
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    e = ramp.color_ramp.elements
    while len(e) > 1:
        e.remove(e[0])
    e[0].position, e[0].color = stops[0][0], (*stops[0][1], 1)
    for p, c in stops[1:]:
        e.new(p).color = (*c, 1)
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    out = ramp.outputs["Color"]
    if stars:
        v = nt.nodes.new("ShaderNodeTexVoronoi")
        v.inputs["Scale"].default_value = star_scale
        nt.links.new(tc.outputs["Generated"], v.inputs["Vector"])
        lt = nt.nodes.new("ShaderNodeMath")
        lt.operation = "LESS_THAN"
        lt.inputs[1].default_value = 0.07
        nt.links.new(v.outputs["Distance"], lt.inputs[0])
        sx = nt.nodes.new("ShaderNodeSeparateColor")
        nt.links.new(v.outputs["Color"], sx.inputs[0])
        pw = nt.nodes.new("ShaderNodeMath")
        pw.operation = "POWER"
        pw.inputs[1].default_value = 9
        nt.links.new(sx.outputs[0], pw.inputs[0])
        mu = nt.nodes.new("ShaderNodeMath")
        mu.operation = "MULTIPLY"
        nt.links.new(lt.outputs[0], mu.inputs[0])
        nt.links.new(pw.outputs[0], mu.inputs[1])
        mu2 = nt.nodes.new("ShaderNodeMath")
        mu2.operation = "MULTIPLY"
        mu2.inputs[1].default_value = stars
        nt.links.new(mu.outputs[0], mu2.inputs[0])
        add = nt.nodes.new("ShaderNodeVectorMath")
        add.operation = "ADD"
        nt.links.new(out, add.inputs[0])
        nt.links.new(mu2.outputs[0], add.inputs[1])
        out = add.outputs[0]
    nt.links.new(out, bg.inputs["Color"])
    bg.inputs["Strength"].default_value = strength


def fog(size, loc, density, color=(1, 1, 1), noise=0.0, falloff=None, aniso=0.3, emission=None):
    """Volume box. `falloff` fades density from the box floor upward in world units."""
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    o = bpy.context.object
    o.scale = size
    m = bpy.data.materials.new("fog")
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    v = nt.nodes.new("ShaderNodeVolumePrincipled")
    v.inputs["Color"].default_value = (*color, 1)
    v.inputs["Anisotropy"].default_value = aniso
    v.inputs["Density"].default_value = density
    if emission:
        v.inputs["Emission Color"].default_value = (*emission[0], 1)
        v.inputs["Emission Strength"].default_value = emission[1]
    geo = nt.nodes.new("ShaderNodeNewGeometry")
    val = None
    if falloff:
        sep = nt.nodes.new("ShaderNodeSeparateXYZ")
        nt.links.new(geo.outputs["Position"], sep.inputs[0])
        mr = nt.nodes.new("ShaderNodeMapRange")
        mr.interpolation_type = "SMOOTHSTEP"
        mr.inputs["From Min"].default_value = falloff[0]
        mr.inputs["From Max"].default_value = falloff[1]
        mr.inputs["To Min"].default_value = density
        mr.inputs["To Max"].default_value = 0
        nt.links.new(sep.outputs["Z"], mr.inputs["Value"])
        val = mr.outputs[0]
    if noise:
        n = nt.nodes.new("ShaderNodeTexNoise")
        n.inputs["Scale"].default_value = noise
        n.inputs["Detail"].default_value = 4
        nt.links.new(geo.outputs["Position"], n.inputs["Vector"])
        mr = nt.nodes.new("ShaderNodeMapRange")
        mr.inputs["From Min"].default_value = 0.4
        mr.inputs["From Max"].default_value = 0.65
        nt.links.new(n.outputs["Fac"], mr.inputs["Value"])
        mu = nt.nodes.new("ShaderNodeMath")
        mu.operation = "MULTIPLY"
        nt.links.new(mr.outputs[0], mu.inputs[0])
        if val:
            nt.links.new(val, mu.inputs[1])
        else:
            mu.inputs[1].default_value = density
        val = mu.outputs[0]
    if val:
        nt.links.new(val, v.inputs["Density"])
    nt.links.new(v.outputs[0], out.inputs["Volume"])
    o.data.materials.append(m)
    o["is_fog"] = True
    return o


def camera(loc, target, lens=35, focus=None, fstop=2.8):
    bpy.ops.object.camera_add(location=loc)
    c = bpy.context.object
    c.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
    c.data.lens = lens
    c.data.clip_end = 5000
    if focus:
        c.data.dof.use_dof = True
        c.data.dof.focus_distance = focus
        c.data.dof.aperture_fstop = fstop
    bpy.context.scene.camera = c
    return c


def geometry_material(near, far):
    """Emits R = nearness (1 near, 0 far), G/B = camera-space normal x/y."""
    m = bpy.data.materials.new("geometry")
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    em = nt.nodes.new("ShaderNodeEmission")
    cam = nt.nodes.new("ShaderNodeCameraData")
    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.inputs["From Min"].default_value = 1 / near
    mr.inputs["From Max"].default_value = 1 / far
    mr.inputs["To Min"].default_value = 1
    mr.inputs["To Max"].default_value = 0
    inv = nt.nodes.new("ShaderNodeMath")
    inv.operation = "DIVIDE"
    inv.inputs[0].default_value = 1
    nt.links.new(cam.outputs["View Z Depth"], inv.inputs[1])
    nt.links.new(inv.outputs[0], mr.inputs["Value"])
    geo = nt.nodes.new("ShaderNodeNewGeometry")
    vt = nt.nodes.new("ShaderNodeVectorTransform")
    vt.vector_type = "NORMAL"
    vt.convert_from = "WORLD"
    vt.convert_to = "CAMERA"
    nt.links.new(geo.outputs["Normal"], vt.inputs[0])
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(vt.outputs[0], sep.inputs[0])
    comb = nt.nodes.new("ShaderNodeCombineColor")
    nt.links.new(mr.outputs[0], comb.inputs[0])
    for i in (0, 1):
        ma = nt.nodes.new("ShaderNodeMath")
        ma.operation = "MULTIPLY_ADD"
        ma.inputs[1].default_value = 0.5
        ma.inputs[2].default_value = 0.5
        nt.links.new(sep.outputs[i], ma.inputs[0])
        nt.links.new(ma.outputs[0], comb.inputs[i + 1])
    nt.links.new(comb.outputs[0], em.inputs["Color"])
    nt.links.new(em.outputs[0], out.inputs["Surface"])
    return m


def render(name, near, far, samples=144, size=(1440, 2160), look="AgX - Medium High Contrast",
           exposure=0.0, bounces=6, transparent=False, geometry=True):
    args = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    scale = float(args[0]) if args else 0.25
    print("BUILT", round(time.process_time(), 1), len(bpy.data.objects), flush=True)
    s = bpy.context.scene
    s.render.engine = "CYCLES"
    if "cpu" not in args:
        p = bpy.context.preferences.addons["cycles"].preferences
        p.compute_device_type = "METAL"
        p.kernel_optimization_level = "OFF"
        p.get_devices()
        for d in p.devices:
            d.use = d.type == "METAL"
        s.cycles.device = "GPU"
    s.cycles.samples = samples if scale >= 1 else max(32, samples // 4)
    s.cycles.use_denoising = True
    s.cycles.max_bounces = bounces
    s.cycles.volume_step_rate = 1 if scale >= 1 else 3
    s.cycles.sample_clamp_indirect = 8
    s.render.resolution_x, s.render.resolution_y = size
    s.render.resolution_percentage = int(scale * 100)
    s.render.film_transparent = transparent
    s.view_settings.view_transform = "AgX"
    s.view_settings.look = look
    s.view_settings.exposure = exposure
    s.render.image_settings.file_format = "PNG"
    s.render.image_settings.color_mode = "RGBA" if transparent else "RGB"
    s.render.filepath = os.path.join(OUT, name + ".png")
    if "geometry" not in args:
        bpy.ops.render.render(write_still=True)
    if not geometry or scale < 1 and "geometry" not in args:
        return
    for o in list(s.objects):
        if o.get("is_fog"):
            o.hide_render = True
    s.view_layers[0].material_override = geometry_material(near, far)
    s.world = None
    if s.camera.data.dof:
        s.camera.data.dof.use_dof = False
    s.cycles.samples = 16
    s.cycles.use_denoising = False
    s.view_settings.view_transform = "Raw"
    s.view_settings.look = "None"
    s.view_settings.exposure = 0
    s.render.film_transparent = False
    s.render.resolution_percentage = int(scale * 50)
    s.render.filepath = os.path.join(OUT, name + "_geometry.png")
    bpy.ops.render.render(write_still=True)
