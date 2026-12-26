"""Night castle above a misty lake: the opening plate, lit so fireworks can relight it at run time."""
import math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
from mathutils import noise

reset(11)
stone = principled("stone", (0.42, 0.45, 0.56), 0.75, bump=0.5, scale=5, color2=(0.56, 0.58, 0.68), world=True)
trim = principled("trim", (0.62, 0.62, 0.72), 0.5, bump=0.2, scale=9, world=True)
roof = principled("roof", (0.035, 0.075, 0.24), 0.34, bump=0.6, scale=24, coat=0.5, color2=(0.06, 0.12, 0.34))
gold = principled("gold", (0.95, 0.62, 0.22), 0.22, 1.0)
window = principled("window", (1, 0.6, 0.2), emit=(1.0, 0.56, 0.18), strength=7)
rock = principled("rock", (0.05, 0.065, 0.09), 0.9, bump=1.0, scale=2.5, color2=(0.10, 0.12, 0.15))
pine = principled("pine", (0.012, 0.035, 0.035), 0.9, bump=0.8, scale=12, color2=(0.02, 0.06, 0.055))


def arch_window(x, y, z, a, w=0.16, h=0.42):
    box(x, y, z, w, 0.07, h, window, rot=a)
    cyl(x, y, z + h - 0.035, w / 2, 0.07, window, verts=24, rot=(math.pi / 2, 0, a))


def tower(x, y, z, r, h, cone=2.6, rows=3, battlement=True):
    cyl(x, y, z, r * 1.12, h * 0.12, stone, r)
    cyl(x, y, z, r, h, stone)
    for t in (0.35, 0.68):
        cyl(x, y, z + h * t, r * 1.05, 0.09, trim)
    top = z + h
    cyl(x, y, top - r * 0.45, r, r * 0.5, stone, r * 1.32)
    cyl(x, y, top, r * 1.32, r * 0.38, stone)
    if battlement:
        n = 14
        for i in range(n):
            a = 2 * math.pi * i / n
            box(x + math.cos(a) * r * 1.27, y + math.sin(a) * r * 1.27, top + r * 0.38, r * 0.26, r * 0.12,
                r * 0.26, trim, rot=a + math.pi / 2)
    cyl(x, y, top + r * 0.38, r * 1.0, r * 0.9, stone)
    base = top + r * 1.25
    cyl(x, y, base, r * 1.26, r * 0.35, roof, r * 0.98)
    cyl(x, y, base + r * 0.35, r * 0.98, r * cone, roof, 0.015)
    tip = base + r * 0.35 + r * cone
    cyl(x, y, tip - 0.08, 0.022, r * 0.9, gold)
    ball(x, y, tip + 0.02, r * 0.1, gold, 3)
    for row in range(rows):
        zz = z + h * (0.2 + 0.7 * row / max(1, rows))
        for a in (-2.35, -1.57, -0.79):
            if random.random() < 0.8:
                arch_window(x + math.cos(a) * r, y + math.sin(a) * r, zz, a + math.pi / 2, r * 0.26, r * 0.55)
    for a in (-2.2, -1.57, -0.94):
        arch_window(x + math.cos(a) * r, y + math.sin(a) * r, top + r * 0.6, a + math.pi / 2, r * 0.2, r * 0.36)


def wall(x0, y0, x1, y1, z, h, t=0.5):
    dx, dy = x1 - x0, y1 - y0
    L = math.hypot(dx, dy)
    a = math.atan2(dy, dx)
    box((x0 + x1) / 2, (y0 + y1) / 2, z, L, t, h, stone, rot=a)
    n = int(L / 0.42)
    for i in range(n):
        f = (i + 0.5) / n
        box(x0 + dx * f, y0 + dy * f, z + h, 0.2, t * 1.1, 0.24, trim, rot=a)
    for i in range(max(1, int(L / 1.1))):
        f = (i + 0.5) / max(1, int(L / 1.1))
        arch_window(x0 + dx * f + math.sin(a) * t / 2, y0 + dy * f - math.cos(a) * t / 2, z + h * 0.45, a, 0.17, 0.42)


# Castle, rising toward a single central spire.
tower(0, 3.0, 3.2, 1.05, 9.6, 3.6, 5)
tower(-1.7, 2.2, 3.0, 0.72, 6.9, 3.2, 4)
tower(1.75, 2.5, 3.0, 0.66, 7.7, 3.3, 4)
tower(-3.2, 1.2, 2.7, 0.82, 4.5, 2.8, 3)
tower(3.3, 1.1, 2.7, 0.86, 5.0, 2.8, 3)
tower(-0.95, 0.4, 2.8, 0.42, 5.0, 3.6, 3)
tower(0.95, 0.3, 2.8, 0.42, 5.5, 3.6, 3)
tower(-4.9, 0.1, 2.0, 0.66, 3.1, 2.6, 2)
tower(5.0, 0.0, 2.0, 0.66, 3.3, 2.6, 2)
tower(2.55, 3.6, 3.0, 0.4, 7.2, 4.2, 3, False)
tower(-2.6, 3.4, 3.0, 0.4, 6.0, 4.2, 3, False)
wall(-3.2, 1.0, -0.9, 0.2, 2.4, 3.0)
wall(0.9, 0.2, 3.3, 1.0, 2.4, 3.0)
wall(-4.9, 0.0, -3.2, 1.0, 1.8, 2.3)
wall(3.3, 1.0, 5.0, 0.0, 1.8, 2.4)
box(0, 2.4, 2.6, 3.4, 2.6, 4.6, stone)
wall(-1.7, 1.1, 1.7, 1.1, 2.6, 4.7, 0.4)
# Gatehouse.
box(0, -0.1, 2.0, 1.9, 1.0, 2.9, stone)
wall(-0.95, -0.6, 0.95, -0.6, 4.6, 0.35, 0.3)
arch_window(0, -0.62, 2.3, 0, 0.72, 0.95)


def ground(x, y):
    d = math.hypot(x * 0.85, (y - 1.8) * 1.05)
    n = noise.fractal(Vector((x * 0.32, y * 0.32, 3.1)), 1.0, 2.0, 6)
    hill = 3.3 * max(0, 1 - (d / 8.6) ** 2.4)
    shore = -2.4
    return max(shore, hill + n * (0.35 + 0.07 * d) - 0.35 - max(0, d - 7.0) * 0.6)


grid(30, 260, ground, rock)
for side in (-1, 1):
    def ridge(x, y, side=side):
        d = max(0, side * x - 7 - 0.10 * max(0, 24 - y))
        n = noise.fractal(Vector((x * 0.10, y * 0.10, 9.0 + side)), 1.0, 2.0, 7)
        return -2.0 + d * 0.9 + n * min(4, d * 0.6)
    grid(90, 220, ridge, rock, (side * 48, 30, 0))


def mountains(x, y):
    n = abs(noise.fractal(Vector((x * 0.030, y * 0.030, 1.7)), 0.9, 2.1, 8))
    return -2 + 34 * (0.5 + 0.5 * math.cos(min(math.pi, abs(y - 78) / 26 * math.pi))) * (0.30 + n * 1.5)


snow = principled("snow", (0.10, 0.13, 0.24), 0.85, bump=0.9, scale=0.5, color2=(0.34, 0.40, 0.58))
grid(170, 300, mountains, snow, (0, 78, 0))


def make_pine(i):
    parts = [cyl(0, 0, 0, 0.05, 0.4, rock)]
    layers = 7
    for k in range(layers):
        f = k / layers
        parts.append(cyl(0, 0, 0.22 + f * 1.55, 0.52 * (1 - f) + 0.07, 0.5, pine, 0.02, 11, False))
        parts[-1].rotation_euler = (random.uniform(-.08, .08), random.uniform(-.08, .08), random.random() * 6)
    t = join(parts, f"pine{i}")
    dm = t.modifiers.new("d", "DISPLACE")
    tex = bpy.data.textures.new("t", "CLOUDS")
    tex.noise_scale = 0.12
    dm.texture = tex
    dm.strength = 0.14
    t.location = (0, -200, -50)
    return t


pines = [make_pine(i) for i in range(3)]
count = 0
while count < 520:
    x, y = random.uniform(-11, 11), random.uniform(-6.5, 9)
    z = ground(x, y)
    keep = abs(x) > 1.0 + max(0, (-y)) * 0.12 and not (abs(x) < 5.6 and -0.3 < y < 5)
    if z > -0.9 and keep and z < 2.9:
        instance(random.choice(pines), (x, y, z - 0.08), random.uniform(0.55, 1.15), (0, 0, random.random() * 6))
        count += 1
for _ in range(700):
    s = random.choice((-1, 1))
    y = random.uniform(-4, 50)
    x = s * random.uniform(7.5, 26)
    d = max(0, s * x - 7 - 0.10 * max(0, 24 - y))
    n = noise.fractal(Vector((x * 0.10, y * 0.10, 9.0 + s)), 1.0, 2.0, 7)
    instance(random.choice(pines), (x, y, -1.3 + d * 0.9 + n * min(4, d * 0.6)), random.uniform(0.8, 1.7),
             (0, 0, random.random() * 6))

# Foreground framing branches, the nearest multiplane layer.
for s in (-1, 1):
    for k in range(6):
        instance(random.choice(pines), (s * (3.6 + k * 0.75 + random.random() * .3), -17.5 + k * 0.6, -2.0),
                 2.0 + k * 0.42, (0, 0, k))

# Bridge: a causeway on arches with lamp posts, running toward the viewer.
for i in range(14):
    y = -1.4 - i * 0.8
    z = 1.9 - i * 0.16 - max(0, i - 5) * 0.15
    box(0, y, z, 0.95, 0.84, 0.16, stone)
    for s in (-0.46, 0.46):
        box(s, y, z + 0.16, 0.07, 0.84, 0.18, trim)
    if i % 2 == 0:
        box(0, y, -2.4, 0.8, 0.26, z + 2.4, stone)
        for s in (-0.46, 0.46):
            cyl(s, y, z + 0.3, 0.022, 0.42, rock)
            ball(s, y, z + 0.78, 0.07, window, 3)

water = principled("water", (0.004, 0.012, 0.035), 0.05, bump=0.06, scale=2.2, ior=1.33)
grid(400, 1, lambda x, y: 0, water, (0, 0, -1.25))

sky([(0.0, (0.55, 0.26, 0.30)), (0.05, (0.36, 0.22, 0.40)), (0.16, (0.10, 0.12, 0.36)), (0.42, (0.018, 0.034, 0.15)),
     (1.0, (0.005, 0.010, 0.05))], stars=26, strength=0.8)
moon = principled("moon", (1, 1, 1), emit=(0.80, 0.88, 1.0), strength=1.5)
nt = moon.node_tree
noise_node = nt.nodes.new("ShaderNodeTexNoise")
noise_node.inputs["Scale"].default_value = 2.2
noise_node.inputs["Detail"].default_value = 6
crater = nt.nodes.new("ShaderNodeMapRange")
crater.inputs["From Min"].default_value = 0.35
crater.inputs["From Max"].default_value = 0.65
crater.inputs["To Min"].default_value = 0.7
crater.inputs["To Max"].default_value = 2.6
coordinates = nt.nodes.new("ShaderNodeTexCoord")
nt.links.new(coordinates.outputs["Object"], noise_node.inputs["Vector"])
nt.links.new(noise_node.outputs["Fac"], crater.inputs["Value"])
nt.links.new(crater.outputs[0], next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED").inputs["Emission Strength"])
ball(-23, 120, 62, 3.0, moon, 5)
light("SUN", (-14, -20, 30), 1.3, (0.55, 0.68, 1.0), target=(0, 2, 5), angle=0.03)
light("AREA", (13, 16, 9), 1500, (1.0, 0.42, 0.36), 9, (0, 2, 7), glossy=False)
light("AREA", (-9, -9, 3), 260, (0.35, 0.5, 1.0), 6, (0, 1, 6), glossy=False)
for x, y, z, e in ((0, -2.4, 3.0, 60), (-3.4, -1.0, 2.9, 55), (3.4, -1.0, 2.9, 55), (0, 0.0, 7.2, 50)):
    light("POINT", (x, y, z), e, (1.0, 0.55, 0.22), 0.5)

fog((120, 70, 7), (0, 25, 2.0), 0.05, (0.75, 0.80, 1.0), 0.13, (-1.2, 4.6))
camera((0, -25.5, 1.1), (0, 1.0, 5.4), 33)
render("castle", 7, 110, 300, exposure=0.35)
