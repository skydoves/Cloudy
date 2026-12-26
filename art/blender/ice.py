"""Crystal palace grown out of a frozen peak, seen through the frosted window."""
import math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
from mathutils import noise

reset(23)
ice = principled("ice", (0.55, 0.82, 1.0), 0.10, bump=0.25, scale=3, transmission=0.75, ior=1.31, coat=0.6)
deep = principled("deep", (0.10, 0.36, 0.72), 0.16, bump=0.4, scale=3, transmission=0.4, ior=1.31, coat=0.5,
                  color2=(0.35, 0.66, 0.95))
core = principled("core", (0.5, 0.9, 1), emit=(0.25, 0.72, 1.0), strength=5)
warm = principled("warm", (1, 0.7, 0.8), emit=(1.0, 0.50, 0.72), strength=5)
snow = principled("snow", (0.30, 0.42, 0.68), 0.55, bump=0.8, scale=4, color2=(0.46, 0.60, 0.86), coat=0.25)
rock = principled("rock", (0.10, 0.15, 0.27), 0.7, bump=1, scale=1.4, color2=(0.35, 0.47, 0.70))


def shard(x, y, z, r, h, mat, tilt=0.0, lean=0.0, sides=6):
    rot = (tilt, lean, random.random() * 6)
    body = h * 0.72
    a = cyl(0, 0, 0, r, body, mat, r * 0.8, sides, False)
    b = cyl(0, 0, body, r * 0.8, h - body, mat, 0.01, sides, False)
    o = join([a, b], "shard")
    o.location, o.rotation_euler = (x, y, z), rot
    return o


def spire(x, y, z, r, h):
    shard(x, y, z, r, h, ice)
    shard(x, y, z, r * 0.42, h * 0.82, core)
    for k in range(9):
        a = k / 9 * 2 * math.pi + random.random() * 0.3
        s = random.uniform(0.35, 0.68)
        d = r * random.uniform(0.85, 1.25)
        shard(x + math.cos(a) * d, y + math.sin(a) * d, z, r * random.uniform(0.22, 0.40), h * s,
              random.choice((ice, deep)), -math.sin(a) * 0.10, math.cos(a) * 0.10)
    for t in (0.30, 0.52):
        cyl(x, y, z + h * t, r * 1.16, r * 0.16, deep, r * 1.3, 6, False)


spire(0, 3, 3.0, 0.95, 11.5)
spire(-1.9, 2.4, 2.8, 0.62, 7.6)
spire(2.0, 2.2, 2.8, 0.66, 8.6)
spire(-3.5, 1.4, 2.3, 0.52, 5.0)
spire(3.7, 1.2, 2.2, 0.52, 5.6)
spire(-5.0, 1.0, 1.5, 0.4, 3.4)
spire(5.2, 0.6, 1.4, 0.4, 3.0)
# Portal.
for k in range(9):
    a = math.pi * k / 8
    shard(math.cos(a) * 0.95, 0.4, 2.9 + math.sin(a) * 1.35, 0.17, 1.0, deep, 0, math.pi / 2 - a)
box(0, 0.75, 2.6, 1.3, 0.1, 1.6, warm)
for i in range(30):
    box(0, 0.2 - i * 0.24, 2.55 - i * 0.115, 1.7 + i * 0.07, 0.26, 0.11, ice)
    if i % 3 == 0:
        for s in (-1, 1):
            shard(s * (0.98 + i * 0.037), 0.2 - i * 0.24, 2.55 - i * 0.115, 0.08, 0.75, ice)


def ground(x, y):
    d = math.hypot(x * 0.8, y - 2)
    n = noise.fractal(Vector((x * 0.28, y * 0.28, 5.0)), 0.9, 2.1, 7)
    path = max(0, 1 - abs(x) / 2.4) if y < 1 else 0
    h = 3.0 - d * 0.42 + n * (0.5 + d * 0.05)
    return h * (1 - path) + min(h, 2.5 + (y - 0.2) * 0.48 - 0.12) * path


grid(34, 240, ground, snow, (0, 2, 0))


def peaks(x, y):
    n = noise.ridged_multi_fractal(Vector((x * 0.030, y * 0.030, 4.4)), 0.9, 2.1, 7, 1.0, 2.0)
    valley = min(1, abs(x) / 34)
    return -6 + 10.5 * n * (0.35 + 0.65 * valley) * min(1, max(0, (y - 18) / 24))


grid(190, 300, peaks, rock, (0, 90, 0))
for s in (-1, 1):
    for k in range(16):
        shard(s * random.uniform(3.0, 5.6), random.uniform(-15, -10), -4.6, random.uniform(.16, .42),
              random.uniform(1.6, 4.4), random.choice((ice, deep)), random.uniform(-.2, .2), s * random.uniform(0, .35))

sky([(0.0, (0.10, 0.26, 0.50)), (0.10, (0.04, 0.12, 0.34)), (0.35, (0.010, 0.032, 0.14)), (1.0, (0.005, 0.015, 0.08))],
    stars=30, strength=0.7)
# Aurora curtains are emissive ribbons so the ice picks up their color.
for c, (color, x0, z0, amp) in enumerate((((0.10, 1.0, 0.55), -10, 24, 9), ((0.25, 0.55, 1.0), 6, 31, 7),
                                          ((0.75, 0.25, 0.95), 0, 38, 8))):
    m = bpy.data.materials.new("aurora")
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    mix = nt.nodes.new("ShaderNodeAddShader")
    em = nt.nodes.new("ShaderNodeEmission")
    tr = nt.nodes.new("ShaderNodeBsdfTransparent")
    em.inputs["Color"].default_value = (*color, 1)
    uv = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(uv.outputs["UV"], sep.inputs[0])
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.interpolation = "EASE"
    ramp.color_ramp.elements[0].color = (0, 0, 0, 1)
    ramp.color_ramp.elements[1].color = (0, 0, 0, 1)
    ramp.color_ramp.elements.new(0.16).color = (1, 1, 1, 1)
    ramp.color_ramp.elements.new(0.45).color = (0.25, 0.25, 0.25, 1)
    nt.links.new(sep.outputs["Y"], ramp.inputs["Fac"])
    n = nt.nodes.new("ShaderNodeTexNoise")
    n.inputs["Scale"].default_value = 1
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = (42, 0.7, 1)
    nt.links.new(uv.outputs["UV"], mp.inputs[0])
    nt.links.new(mp.outputs[0], n.inputs["Vector"])
    mu = nt.nodes.new("ShaderNodeMath")
    mu.operation = "MULTIPLY"
    nt.links.new(ramp.outputs["Color"], mu.inputs[0])
    nt.links.new(n.outputs["Fac"], mu.inputs[1])
    mu2 = nt.nodes.new("ShaderNodeMath")
    mu2.operation = "MULTIPLY"
    mu2.inputs[1].default_value = 2.1
    nt.links.new(mu.outputs[0], mu2.inputs[0])
    nt.links.new(mu2.outputs[0], em.inputs["Strength"])
    nt.links.new(em.outputs[0], mix.inputs[0])
    nt.links.new(tr.outputs[0], mix.inputs[1])
    nt.links.new(mix.outputs[0], out.inputs["Surface"])
    pts, faces, uvs = [], [], []
    N = 160
    for i in range(N + 1):
        t = i / N
        x = -62 + 124 * t + x0
        y = 85 + c * 6 + amp * math.sin(t * 9 + c * 2) + 4 * math.sin(t * 23 + c)
        z = z0 + 6 * math.sin(t * 5 + c * 1.3)
        pts += [(x, y, z), (x + 3, y, z + 30)]
        uvs.append(t)
    for i in range(N):
        faces.append((2 * i, 2 * i + 2, 2 * i + 3, 2 * i + 1))
    me = bpy.data.meshes.new("aurora")
    me.from_pydata(pts, [], faces)
    layer = me.uv_layers.new()
    for f in me.polygons:
        for li, vi in zip(f.loop_indices, f.vertices):
            layer.data[li].uv = (uvs[vi // 2], vi % 2)
    me.materials.append(m)
    bpy.context.collection.objects.link(bpy.data.objects.new("aurora", me))

light("SUN", (12, -16, 22), 0.75, (0.62, 0.78, 1.0), target=(0, 2, 5), angle=0.04)
light("AREA", (-12, 10, 12), 1500, (0.85, 0.35, 1.0), 9, (0, 2, 7))
light("AREA", (12, 8, 8), 900, (0.2, 1.0, 0.75), 8, (0, 2, 7))
light("POINT", (0, -1.0, 3.8), 90, (1.0, 0.5, 0.72), 0.5)
fog((90, 60, 9), (0, 26, 1.5), 0.03, (0.8, 0.9, 1.0), 0.12, (-3, 5))
camera((0, -22, 1.0), (0, 1.0, 6.2), 32)
render("ice", 6, 120, 300, exposure=0.1, bounces=8)
