"""Hillside harbor at dusk with an open sky, left empty for the lanterns drawn at run time."""
import math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
from mathutils import noise

reset(5)
walls = [principled(f"wall{i}", c, 0.85, bump=0.3, scale=10) for i, c in enumerate(
    ((0.62, 0.50, 0.42), (0.55, 0.40, 0.36), (0.66, 0.58, 0.48), (0.46, 0.40, 0.44)))]
roofs = [principled(f"roof{i}", c, 0.7, bump=0.8, scale=22) for i, c in enumerate(
    ((0.20, 0.07, 0.08), (0.12, 0.08, 0.14), (0.26, 0.11, 0.08)))]
timber = principled("timber", (0.06, 0.035, 0.03), 0.8)
window = principled("window", (1, 0.6, 0.2), emit=(1.0, 0.50, 0.14), strength=9)
rock = principled("rock", (0.05, 0.04, 0.07), 0.95, bump=1.0, scale=2.0, color2=(0.10, 0.09, 0.12))
leaf = principled("leaf", (0.02, 0.035, 0.04), 0.9, bump=1, scale=9, color2=(0.05, 0.07, 0.07))
stone = principled("stone", (0.42, 0.38, 0.42), 0.8, bump=0.5, scale=9, color2=(0.52, 0.47, 0.50))
gold = principled("gold", (0.95, 0.62, 0.22), 0.25, 1.0)


def prism(w, d, h, mat):
    me = bpy.data.meshes.new("roof")
    o = 0.16
    x, y = w / 2 + o, d / 2 + o
    me.from_pydata([(-x, -y, 0), (x, -y, 0), (x, y, 0), (-x, y, 0), (0, -y, h), (0, y, h)], [],
                   [(0, 1, 4), (2, 3, 5), (1, 2, 5, 4), (3, 0, 4, 5), (0, 3, 2, 1)])
    me.materials.append(mat)
    ob = bpy.data.objects.new("roof", me)
    bpy.context.collection.objects.link(ob)
    return ob


def house(x, y, z, rot, s):
    w, d, h = random.uniform(1.2, 1.7), random.uniform(1.3, 2.0), random.uniform(1.5, 2.8)
    wm, rm = random.choice(walls), random.choice(roofs)
    parts = [box(0, 0, -1.5, w, d, h + 1.5, wm)]
    r = prism(w, d, w * random.uniform(0.75, 1.05), rm)
    r.location.z = h
    parts.append(r)
    for i in (-1, 1):
        parts.append(box(i * w / 2, -d / 2, 0, 0.09, 0.09, h, timber))
    for t in (0.0, 0.5, 0.97):
        parts.append(box(0, -d / 2 - 0.02, h * t, w, 0.08, 0.08, timber))
    for row in range(2):
        for i in (-0.28, 0.28):
            zz = h * (0.16 + 0.48 * row)
            if random.random() < 0.72:
                parts.append(box(i * w, -d / 2 - 0.03, zz, 0.28, 0.05, 0.42, window))
            for side in (-1, 1):
                if random.random() < 0.5:
                    parts.append(box(side * w / 2, i * d, zz, 0.05, 0.26, 0.40, window))
    parts.append(box(0, -d / 2 - 0.03, h + 0.16, 0.22, 0.05, 0.28, window))
    parts.append(box(w * 0.28, d * 0.2, h + 0.2, 0.22, 0.22, w * 0.9, stone))
    o = join(parts, "house")
    o.location, o.rotation_euler, o.scale = (x, y, z), (0, 0, rot), (s, s, s)


def bank(x, y):
    side = abs(x)
    n = noise.fractal(Vector((x * 0.12, y * 0.12, 2.0)), 1.0, 2.0, 6)
    inlet = 4.6 + 2.2 * math.sin(y * 0.11) + max(0, (12 - y)) * 0.05
    d = side - inlet
    back = max(0, y - 34) * 0.55
    return max(-2.0, d * 0.62 + n * min(2.2, max(0, d) * 0.4)) if y < 34 else max(-2, d * 0.62 + back * 0.6 + n * 1.5)


grid(110, 300, bank, rock, (0, 42, 0))
placed = []
tries = 0
while len(placed) < 105 and tries < 9000:
    tries += 1
    s = random.choice((-1, 1))
    y = random.uniform(-3, 50)
    x = s * random.uniform(4, 20)
    z = bank(x, y)
    if z < 0.12 or z > 8.5:
        continue
    if any((x - a) ** 2 + (y - b) ** 2 < 4.4 for a, b in placed):
        continue
    placed.append((x, y))
    house(x, y, z, -s * random.uniform(0.35, 0.9), random.uniform(0.9, 1.2))


def tree(i):
    parts = [cyl(0, 0, 0, 0.09, 1.0, timber)]
    for _ in range(9):
        parts.append(ball(random.uniform(-.45, .45), random.uniform(-.45, .45), random.uniform(.9, 1.9),
                          random.uniform(.3, .55), leaf, 3))
    o = join(parts, "tree")
    o.location = (0, -200, -40)
    return o


trees = [tree(i) for i in range(3)]
for _ in range(620):
    s = random.choice((-1, 1))
    x, y = s * random.uniform(4, 36), random.uniform(-5, 75)
    z = bank(x, y)
    if z > 0.2 and not any((x - a) ** 2 + (y - b) ** 2 < 1.7 for a, b in placed):
        instance(random.choice(trees), (x, y, z - 0.1), random.uniform(0.7, 1.5), (0, 0, random.random() * 6))

# The tower on its island, closing the vista.
cyl(0, 40, -2, 5.0, 4.4, rock, 2.6, 40)
cyl(0, 40, 1.5, 1.25, 13, stone, 1.0)
cyl(0, 40, 14.2, 1.0, 1.0, stone, 1.85)
cyl(0, 40, 15.2, 1.85, 1.9, walls[2])
cyl(0, 40, 17.1, 2.2, 5.2, roofs[1], 0.02)
cyl(0, 40, 22.1, 0.05, 1.1, gold)
for k in range(12):
    a = k / 12 * 2 * math.pi
    box(math.cos(a) * 1.84, 40 + math.sin(a) * 1.84, 15.7, 0.10, 0.42, 0.9, window, a)
for k, zz in enumerate((4, 7, 10)):
    box(0.3 * (-1) ** k, 38.95, zz, 0.32, 0.2, 0.62, window)

# Rowing boat with a hanging lamp.
hull = bpy.data.meshes.new("hull")
v, f = [], []
N = 18
for i in range(N + 1):
    t = i / N * 2 - 1
    half = 0.62 * (1 - abs(t) ** 2.6) + 0.02
    rise = 0.34 * abs(t) ** 2.4
    for w, h in ((-1.0, 0.42 + rise), (-0.72, 0.05), (0, -0.12 + rise * 0.6), (0.72, 0.05), (1.0, 0.42 + rise)):
        v.append((w * half, t * 1.9, h))
for i in range(N):
    for j in range(4):
        a = i * 5 + j
        f.append((a, a + 1, a + 6, a + 5))
hull.from_pydata(v, [], f)
hull.materials.append(principled("hull", (0.16, 0.07, 0.04), 0.5, bump=0.3, scale=14, coat=0.3))
boat = bpy.data.objects.new("boat", hull)
bpy.context.collection.objects.link(boat)
sol = boat.modifiers.new("s", "SOLIDIFY")
sol.thickness = 0.07
boat.location, boat.rotation_euler = (0.75, -7.6, 0.06), (0, 0, 0.45)
cyl(0.15, -6.2, 0.3, 0.03, 1.5, timber)
ball(0.15, -6.2, 1.72, 0.14, window, 3)
light("POINT", (0.15, -6.3, 1.7), 26, (1, 0.55, 0.2), 0.15)

water = principled("water", (0.012, 0.014, 0.035), 0.04, bump=0.09, scale=1.6, ior=1.33)
grid(420, 1, lambda x, y: 0, water, (0, 0, 0))
sky([(0.0, (1.0, 0.42, 0.24)), (0.09, (0.95, 0.34, 0.30)), (0.22, (0.46, 0.18, 0.44)), (0.36, (0.09, 0.07, 0.28)),
     (1.0, (0.012, 0.014, 0.08))], stars=18, strength=0.8)
light("SUN", (-6, 40, 5), 2.2, (1.0, 0.45, 0.30), target=(0, 0, 0), angle=0.06)
light("AREA", (0, -14, 13), 520, (0.45, 0.48, 1.0), 10, (0, 12, 2))
fog((130, 100, 9), (0, 40, 2.5), 0.022, (1.0, 0.72, 0.68), 0.10, (0, 7))
camera((0, -16.5, 2.1), (0, 10, 6.6), 28)
render("harbor", 6, 90, 300, exposure=0.55)
