"""Cave of gold, kept dim: the visitor's finger is the lamp that relights it at run time."""
import math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
from mathutils import noise

reset(41)
gold = principled("gold", (1.0, 0.60, 0.17), 0.24, 1.0, bump=0.10, scale=7)
gold2 = principled("gold2", (0.98, 0.70, 0.30), 0.30, 1.0, bump=0.18, scale=5)
rock = principled("rock", (0.10, 0.055, 0.045), 0.9, bump=1.0, scale=1.3, color2=(0.20, 0.10, 0.07))
gems = [principled(f"gem{i}", c, 0.06, ior=1.9, coat=1.0) for i, c in enumerate((
    (0.50, 0.004, 0.02), (0.004, 0.26, 0.08), (0.008, 0.05, 0.50), (0.22, 0.01, 0.42), (0.01, 0.28, 0.36)))]
flame = principled("flame", (1, 0.6, 0.2), emit=(1.0, 0.45, 0.10), strength=16)
fabric = principled("fabric", (0.38, 0.015, 0.05), 0.8, bump=0.4, scale=20)


def lathe(profile, mat, seg=64):
    me = bpy.data.meshes.new("lathe")
    v = [(r * math.cos(2 * math.pi * j / seg), r * math.sin(2 * math.pi * j / seg), z) for r, z in profile for j in range(seg)]
    f = [(i * seg + j, i * seg + (j + 1) % seg, (i + 1) * seg + (j + 1) % seg, (i + 1) * seg + j)
         for i in range(len(profile) - 1) for j in range(seg)]
    me.from_pydata(v, [], f)
    me.materials.append(mat)
    me.shade_smooth()
    o = bpy.data.objects.new("lathe", me)
    bpy.context.collection.objects.link(o)
    return o


def heap(x, y):
    n = noise.fractal(Vector((x * 0.35, y * 0.35, 8.0)), 1.0, 2.0, 4)
    h = 2.9 * math.exp(-((x / 3.0) ** 2 + ((y - 5) / 3.0) ** 2))
    h += 3.6 * math.exp(-(((x + 5.6) / 2.7) ** 2 + ((y - 9) / 4) ** 2))
    h += 4.2 * math.exp(-(((x - 5.8) / 2.6) ** 2 + ((y - 10) / 4) ** 2))
    h += 1.1 * math.exp(-(((x + 3.0) / 1.7) ** 2 + ((y + 3) / 2) ** 2))
    h += 1.3 * math.exp(-(((x - 3.2) / 1.6) ** 2 + ((y + 3.4) / 2) ** 2))
    return h + n * 0.35


grid(34, 220, heap, gold2, (0, 8, 0))
coin = join([cyl(0, 0, 0, 0.17, 0.028, gold, None, 28), cyl(0, 0, 0.022, 0.145, 0.014, gold2, 0.135, 28),
             ball(0, 0, 0.026, 0.045, gold, 2)], "coin")
coin.location = (0, -300, -50)
for _ in range(15000):
    y = -6.5 + 22 * random.random() ** 1.7
    x = random.uniform(-1, 1) * (3.6 + (y + 7) * 0.45)
    e = 0.1
    z = heap(x, y)
    tilt = 0.45
    rx = math.atan2(heap(x, y + e) - z, e) + random.gauss(0, tilt)
    ry = -math.atan2(heap(x + e, y) - z, e) + random.gauss(0, tilt)
    instance(coin, (x, y, z + random.uniform(-0.01, 0.10)), random.uniform(0.85, 1.3), (rx, ry, random.random() * 6))

goblet = lathe([(0, 0), (.36, 0), (.38, .04), (.12, .12), (.07, .22), (.12, .36), (.07, .44), (.07, .6), (.22, .7), (.38, .92),
                (.42, 1.2), (.44, 1.36), (.40, 1.36), (.37, 1.1), (.2, .8), (0, .74)], gold)
vase = lathe([(0, 0), (.4, 0), (.42, .08), (.3, .2), (.62, .7), (.72, 1.1), (.6, 1.5), (.27, 1.8), (.23, 2.1), (.42, 2.3),
              (.38, 2.31), (.19, 2.1), (0, 2.0)], gold2)
plate = lathe([(0, 0), (.6, .02), (.9, .14), (.92, .18), (.6, .07), (0, .05)], gold)
for o in (goblet, vase, plate):
    o.location = (0, -300, -50)
for src, n, lo, hi in ((goblet, 26, .7, 1.1), (vase, 13, .7, 1.25), (plate, 16, .7, 1.1)):
    for _ in range(n):
        y = random.uniform(-3, 13)
        x = random.choice((-1, 1)) * random.uniform(1.6, 3.4 + (y + 5) * 0.38)
        lean = random.uniform(-1.5, 1.5) if random.random() < .6 else random.uniform(-.25, .25)
        instance(src, (x, y, heap(x, y) - 0.05), random.uniform(lo, hi), (lean, random.uniform(-.5, .5), random.random() * 6))


def gem(mat):
    o = join([cyl(0, 0, 0, 0.02, 0.17, mat, 0.2, 8, False), cyl(0, 0, 0.17, 0.2, 0.07, mat, 0.12, 8, False)], "gem")
    o.location = (0, -300, -50)
    return o


cuts = [gem(m) for m in gems]
for _ in range(95):
    y = -5.8 + 16 * random.random() ** 1.5
    x = random.uniform(-1, 1) * (3.2 + (y + 6) * 0.4)
    instance(random.choice(cuts), (x, y, heap(x, y) + 0.08), random.uniform(.5, 1.0),
             (random.uniform(-1.2, 1.2), random.uniform(-1.2, 1.2), random.random() * 6))

# The lamp on its cushion, crowning the center heap.
top = heap(0, 4.3)
ball(0, 4.3, top + 0.12, 0.85, fabric).scale = (1.5, 1.2, 0.30)
body = lathe([(0, 0), (.34, 0), (.36, .05), (.14, .14), (.12, .22), (.42, .36), (.58, .55), (.52, .74), (.26, .88), (.12, .93),
              (.16, .98), (.12, 1.08), (.03, 1.2), (.06, 1.27), (0, 1.33)], gold)
body.location = (0, 4.3, top + 0.28)
body.scale = (1.7,) * 3
for pts, r in (([(0.45, .5), (.85, .52), (1.12, .72), (1.28, .92)], (.17, .13, .09, .06)),
               ([(-.44, .68), (-.82, .84), (-1.02, .6), (-.78, .38), (-.48, .42)], (.045,) * 5)):
    cu = bpy.data.curves.new("c", "CURVE")
    cu.dimensions = "3D"
    cu.bevel_depth = 1
    cu.bevel_resolution = 6
    sp = cu.splines.new("NURBS")
    sp.points.add(len(pts) - 1)
    sp.use_endpoint_u = True
    sp.order_u = 3
    for p, (x, z), rr in zip(sp.points, pts, r):
        p.co = (x, 0, z, 1)
        p.radius = rr
    cu.materials.append(gold)
    o = bpy.data.objects.new("c", cu)
    o.location = (0, 4.3, top + 0.28)
    o.scale = (1.7,) * 3
    bpy.context.collection.objects.link(o)


def cave(s):
    def h(x, y):
        n = noise.fractal(Vector((x * 0.15, y * 0.15, 3.0 + s)), 1.0, 2.0, 7)
        return n * 2.2
    o = grid(44, 200, h, rock)
    o.location = (s * 9.5, 12, 6)
    o.rotation_euler = (0, -s * 1.35, 0)


cave(1)
cave(-1)
back = grid(60, 220, lambda x, y: 2.6 * noise.fractal(Vector((x * 0.12, y * 0.12, 9.0)), 1.0, 2.0, 7), rock)
back.location, back.rotation_euler = (0, 27, 6), (math.pi / 2, 0, 0)
for k in range(70):
    x, y = random.uniform(-9, 9), random.uniform(4, 25)
    cyl(x, y, 15.5 - (z := random.uniform(1.5, 6.5)), 0.02, z + 3, rock, random.uniform(.3, .9), 9, True)

sky([(0, (0.02, 0.012, 0.02)), (1, (0.02, 0.02, 0.04))], strength=1)
shaft = light("SPOT", (1.5, 9, 26), 60000, (0.62, 0.74, 1.0), 0.5, (0, 5, 2.5))
shaft.data.spot_size = 0.38
shaft.data.spot_blend = 0.7
light("AREA", (-7, 1, 9), 520, (1.0, 0.50, 0.20), 3, (0, 5, 1))
light("AREA", (6.5, 17, 1.2), 700, (1.0, 0.36, 0.14), 4, (4, 21, 8))
light("AREA", (0, -9, 6), 170, (0.55, 0.45, 1.0), 6, (0, 2, 0.5))
fog((40, 44, 26), (0, 10, 10), 0.012, (1.0, 0.86, 0.72), aniso=0.4)
camera((0, -11.5, 4.7), (0, 6, 3.6), 28)
render("treasure", 4, 45, 300, exposure=0.6)
