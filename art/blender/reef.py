"""Sunken temple with god rays; bubbles, caustics and ripples are added at run time."""
import math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
from mathutils import noise

reset(31)
marble = principled("marble", (0.52, 0.60, 0.58), 0.7, bump=0.9, scale=5, color2=(0.28, 0.42, 0.40))
sand = principled("sand", (0.62, 0.55, 0.40), 0.95, bump=0.7, scale=1.4, color2=(0.42, 0.42, 0.34))
rock = principled("rock", (0.08, 0.12, 0.15), 0.9, bump=1, scale=1.8, color2=(0.16, 0.20, 0.19))
coral = [principled(f"coral{i}", c, 0.55, bump=0.7, scale=12, color2=d, coat=0.2) for i, (c, d) in enumerate((
    ((0.90, 0.16, 0.14), (1.0, 0.42, 0.26)), ((0.95, 0.42, 0.10), (1.0, 0.70, 0.26)),
    ((0.75, 0.12, 0.50), (0.98, 0.42, 0.68)), ((0.38, 0.16, 0.72), (0.66, 0.42, 0.95)),
    ((0.10, 0.60, 0.52), (0.42, 0.90, 0.62))))]
glow = principled("glow", (0.4, 1, 0.9), emit=(0.25, 1.0, 0.85), strength=4)
gold = principled("gold", (0.95, 0.62, 0.22), 0.25, 1.0, bump=0.2)


def ground(x, y):
    n = noise.fractal(Vector((x * 0.16, y * 0.16, 1.0)), 1.0, 2.0, 6)
    return n * 0.7 + max(0, abs(x) - 3.4) * 0.42 + 0.05 * math.sin(y * 5 + n * 5 + x) - 0.2


grid(70, 320, ground, sand, (0, 20, 0))


def column(x, y, h, broken=False, tilt=0.0):
    parts = [cyl(0, 0, -0.6, 0.82, 0.9, marble), cyl(0, 0, 0.3, 0.66, 0.2, marble, 0.56)]
    parts.append(cyl(0, 0, 0.5, 0.5, h, marble, 0.43))
    for k in range(16):
        a = k / 16 * 2 * math.pi
        parts.append(cyl(math.cos(a) * 0.46, math.sin(a) * 0.46, 0.5, 0.075, h, marble, 0.06, 10))
    if not broken:
        parts.append(cyl(0, 0, h + 0.5, 0.46, 0.34, marble, 0.78))
        parts.append(box(0, 0, h + 0.84, 1.6, 1.6, 0.3, marble))
    o = join(parts, "column")
    o.location, o.rotation_euler = (x, y, ground(x, y)), (tilt, tilt * 0.6, 0)


for i in range(6):
    y = 1.5 + i * 4.4
    column(-3.0, y, 6.2, i == 1, 0.05 if i == 1 else 0)
    column(3.0, y, 6.2 if i != 0 else 3.6, i == 0)
for i in range(2, 6):
    y = 1.5 + i * 4.4
    N = 15
    for k in range(N):
        a = math.pi * (k + 0.5) / N
        o = box(0, 0, 0, 0.72, 0.9, 0.62, marble)
        o.location = (math.cos(a) * 3.0, y, 7.3 + math.sin(a) * 2.6)
        o.rotation_euler = (0, math.pi / 2 - a, 0)
# Domed shrine at the end of the nave.
for k in range(10):
    a = k / 10 * 2 * math.pi
    column(math.cos(a) * 3.1, 31 + math.sin(a) * 3.1, 5.2)
cyl(0, 31, 6.2, 4.1, 0.7, marble)
ball(0, 31, 6.8, 3.5, marble, 5)
cyl(0, 31, 10.0, 0.3, 1.3, gold, 0.03)
ball(0, 31, 2.6, 0.85, glow, 4)
cyl(0, 31, -0.4, 1.3, 2.4, marble, 0.8)
light("POINT", (0, 28.5, 3.4), 700, (0.3, 1.0, 0.86), 0.8)


def branching(mat, depth=5):
    parts = []

    def grow(p, d, r, n):
        q = p + d * random.uniform(0.24, 0.40) * (0.75 + n * 0.12)
        mid = (p + q) / 2
        o = cyl(0, 0, 0, r, (q - p).length * 1.15, mat, r * 0.74, 10)
        o.location = mid
        o.rotation_euler = d.to_track_quat("Z", "Y").to_euler()
        parts.append(o)
        if n == 0:
            parts.append(ball(*q, r * 0.95, mat, 2))
            return
        for _ in range(random.choice((2, 2, 3))):
            nd = (d + Vector((random.uniform(-.75, .75), random.uniform(-.75, .75), random.uniform(0, .45)))).normalized()
            grow(q, nd, r * 0.76, n - 1)

    grow(Vector((0, 0, -0.1)), Vector((0, 0, 1)), 0.11, depth)
    o = join(parts, "branching")
    o.location = (0, -300, -50)
    return o


def brain(mat):
    o = ball(0, 0, 0, 0.5, mat, 5)
    o.data = o.data.copy()
    for v in o.data.vertices:
        n = noise.noise(v.co * 9) * 0.06 + noise.noise(v.co * 3) * 0.12
        v.co *= 1 + n
    o.location = (0, -300, -50)
    return o


def tubes(mat):
    parts = []
    for _ in range(9):
        x, y = random.uniform(-.35, .35), random.uniform(-.35, .35)
        h = random.uniform(.4, 1.3)
        parts.append(cyl(x, y, 0, 0.09, h, mat, 0.14, 18))
        parts.append(cyl(x, y, h - 0.01, 0.105, 0.03, rock, 0.10, 18))
    o = join(parts, "tubes")
    o.location = (0, -300, -50)
    return o


kinds = [branching(m) for m in coral for _ in range(2)] + [brain(m) for m in coral] + [tubes(m) for m in coral]
stones = [brain(rock) for _ in range(2)]
for _ in range(520):
    s = random.choice((-1, 1))
    y = random.uniform(-9, 26)
    x = s * (random.uniform(1.9, 4.6) if y < 0 else random.uniform(2.0, 9))
    c = random.uniform(0.45, 1.25) * (1.25 if y < -2 else 1)
    instance(random.choice(kinds), (x, y, ground(x, y) - 0.05), c, (random.uniform(-.15, .15), 0, random.random() * 6))
for _ in range(130):
    s = random.choice((-1, 1))
    y = random.uniform(-10, 28)
    x = s * random.uniform(2.2, 10)
    instance(random.choice(stones), (x, y, ground(x, y) - 0.15), random.uniform(0.7, 2.8), (0, 0, random.random() * 6))
for s in (-1, 1):
    for k in range(22):
        z = k * 0.55 - 1
        instance(random.choice(stones), (s * (5.5 + 0.5 * math.sin(z) - 0.03 * z * z + random.random() * .5), -7.4 + random.random(), z),
                 random.uniform(1.8, 2.7), (random.random() * 3, 0, random.random() * 6))
        if k % 2 == 0 and z < 6.5:
            instance(random.choice(kinds), (s * (4.7 + 0.5 * math.sin(z) - 0.03 * z * z), -7.9, z), random.uniform(.5, .95),
                     (random.random(), -s * 0.9, random.random() * 6))

sky([(0.0, (0.004, 0.07, 0.13)), (0.4, (0.01, 0.20, 0.30)), (0.75, (0.05, 0.48, 0.56)), (1.0, (0.35, 0.92, 0.90))], strength=0.9)
sun = light("SPOT", (5, 16, 46), 420000, (0.60, 1.0, 0.92), 0.25, (-0.5, 11, 0))
sun.data.spot_size = 0.75
sun.data.spot_blend = 0.5
# Gobo that breaks the sun into shafts.
gobo = principled("gobo", (0, 0, 0), 1)
for i in range(46):
    a = random.random() * 6.28
    r = 5.6 * math.sqrt(random.random())
    o = cyl(0, 0, 0, random.uniform(0.35, 0.95), 0.02, gobo, None, 7, False)
    o.location = (3.3 + math.cos(a) * r, 14.5 + math.sin(a) * r, 30)
    o.visible_camera = False
light("AREA", (0, -9, 9), 300, (0.65, 1.0, 1.0), 7, (0, 2, 1))
light("AREA", (0, 8, 15), 900, (0.35, 0.95, 0.95), 9, (0, 10, 0))
fog((60, 60, 32), (0, 18, 15), 0.024, (0.45, 0.95, 1.0), aniso=0.55)
camera((0, -14.5, 2.5), (0, 8, 5.2), 27)
render("reef", 5, 60, 300, exposure=0.55)
