"""Desert ruins at sunset, painted without the sun: the shader adds it, and the shadows it throws.

The scene is laid out so that for one direction of the sun, HOME, the shadows of all the ruins join into
one skyline. Run city_outline.py first.
"""
import json, math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
from mathutils import Matrix, noise

# Known to CityLight in the app's CityShader.kt as well: the sun, the front of the city, the camera and the sand.
HOME, HEIGHT, FRONT = math.radians(-15), math.radians(27), 3.0
EYE, TARGET, LENS = (0.9, -26.5, 12.2), (0.9, 6, 2.4), 25


def sand_height(x, y):
    """The ground in front of the ruins. The shader repeats this formula, so that shadows bend with it."""
    warp = .60 * math.sin(x * .31 + 1.3) + .75 * math.sin(x * .13 + y * .21) + .35 * math.sin(x * .57 - y * .33)
    ripple = .022 * math.sin((y + x * .18 + warp * .55) * 9.5)
    return ripple + .07 * math.sin(x * .35 + .6) * math.sin(y * .29 + 1.1)


def dune(x, y):
    calm = math.exp(-((x / 15) ** 8)) * (1 if y < 14 else math.exp(-((y - 14) / 9) ** 2))
    n = noise.fractal(Vector((x * .05, y * .035, 2.0)), 1.0, 2.0, 3)
    big = 2.6 * (1 - abs(math.sin(x * .085 + y * .05 + n * 1.5))) + 1.2
    return sand_height(x, y) * (1 if y < 26 else .3) + big * (1 - calm)


reset(31)
city = json.load(open(os.path.join(OUT, "city_outline.json")))
sand = principled("sand", (0.74, 0.43, 0.22), 0.9, bump=0.25, scale=30, color2=(0.82, 0.52, 0.28), world=True)
rock = principled("rock", (0.78, 0.47, 0.28), 0.9, bump=1.0, scale=2.4, color2=(0.96, 0.64, 0.40), world=True)
dark = principled("dark", (0.05, 0.025, 0.02), 1.0)

# Courses of worn blocks.
nt = rock.node_tree
b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
geo = nt.nodes.new("ShaderNodeNewGeometry")
sep = nt.nodes.new("ShaderNodeSeparateXYZ")
along = nt.nodes.new("ShaderNodeMath")
flat = nt.nodes.new("ShaderNodeCombineXYZ")
brick = nt.nodes.new("ShaderNodeTexBrick")
nt.links.new(geo.outputs["Position"], sep.inputs[0])
nt.links.new(sep.outputs["X"], along.inputs[0])
nt.links.new(sep.outputs["Y"], along.inputs[1])
nt.links.new(along.outputs[0], flat.inputs["X"])
nt.links.new(sep.outputs["Z"], flat.inputs["Y"])
nt.links.new(flat.outputs[0], brick.inputs["Vector"])
for name, value in (("Scale", 1.0), ("Brick Width", .46), ("Row Height", .21), ("Mortar Size", .012), ("Mortar Smooth", .8),
                    ("Color1", (.86, .85, .84, 1)), ("Color2", (1.08, 1.05, 1.02, 1)), ("Mortar", (.72, .68, .66, 1))):
    brick.inputs[name].default_value = value
tint = nt.nodes.new("ShaderNodeMix")
tint.data_type, tint.blend_type = "RGBA", "MULTIPLY"
tint.inputs[0].default_value = 1
nt.links.new(b.inputs["Base Color"].links[0].from_socket, tint.inputs[6])
nt.links.new(brick.outputs["Color"], tint.inputs[7])
nt.links.new(tint.outputs[2], b.inputs["Base Color"])
joint = nt.nodes.new("ShaderNodeBump")
joint.invert = True
joint.inputs["Strength"].default_value, joint.inputs["Distance"].default_value = .55, .05
nt.links.new(brick.outputs["Fac"], joint.inputs["Height"])
nt.links.new(b.inputs["Normal"].links[0].from_socket, joint.inputs["Normal"])
nt.links.new(joint.outputs[0], b.inputs["Normal"])


def patch(x0, x1, y0, y1, step):
    nx, ny = int((x1 - x0) / step) + 1, int((y1 - y0) / step) + 1
    v = [(x0 + i * step, y0 + j * step, dune(x0 + i * step, y0 + j * step)) for j in range(ny) for i in range(nx)]
    f = [(j * nx + i, j * nx + i + 1, (j + 1) * nx + i + 1, (j + 1) * nx + i) for j in range(ny - 1) for i in range(nx - 1)]
    me = bpy.data.meshes.new("dune")
    me.from_pydata(v, [], f)
    me.materials.append(sand)
    me.shade_smooth()
    place(me, (0, 0, 0))


def place(me, loc):
    o = bpy.data.objects.new(me.name, me)
    o.location = loc
    bpy.context.collection.objects.link(o)
    return o


def worn(o, voxel, grains):
    """Turns a clean block into weathered stone."""
    r = o.modifiers.new("remesh", "REMESH")
    r.mode, r.voxel_size, r.use_smooth_shade = "VOXEL", voxel, True
    for size, strength in grains:
        t = bpy.data.textures.new("worn", "CLOUDS")
        t.noise_scale, t.noise_depth = size, 3
        d = o.modifiers.new("displace", "DISPLACE")
        d.texture, d.strength, d.mid_level, d.texture_coords = t, strength, .55, "GLOBAL"


patch(-22, 22, -20, 26, .09)
patch(-130, 130, 25, 170, .8)
patch(-90, -21, -20, 26, .5)
patch(21, 90, -20, 26, .5)

for ruin in city["ruins"]:
    # Everything moves back along the ray of the sun, so its shadow stays where the front one's would be.
    back = ruin["back"]
    dx, dz = back * math.tan(HOME), back * math.tan(HEIGHT) / math.cos(HOME)
    y, low, high = FRONT + back + .25, ruin["low"], ruin["high"]

    def turned(u, profile, shell=.13):
        """A hollow shape on a lathe around u, torn where the ruin ends and broken where it has fallen."""
        bm, n = bmesh.new(), 72
        rings = [[bm.verts.new((u + r * math.cos(math.tau * j / n), r * math.sin(math.tau * j / n), z)) for j in range(n)] for r, z in profile]
        for a, c in zip(rings, rings[1:]):
            for j in range(n):
                bm.faces.new((a[j], a[(j + 1) % n], c[(j + 1) % n], c[j]))
        lean = random.uniform(-.25, .25)
        for co, no in (((low, 0, 3), (-1, 0, .12)), ((high, 0, 3), (1, 0, .10)),
                       ((ruin["middle"], 0, ruin["height"]), (-ruin["slope"], lean, 1))):
            bmesh.ops.bisect_plane(bm, geom=bm.verts[:] + bm.edges[:] + bm.faces[:], plane_co=co, plane_no=no, clear_outer=True)
        me = bpy.data.meshes.new("turned")
        bm.to_mesh(me)
        bm.free()
        if len(me.polygons) < 12:
            return
        me.materials.append(rock)
        o = place(me, (dx, y, dz))
        s = o.modifiers.new("shell", "SOLIDIFY")
        s.thickness, s.offset = shell, -1
        worn(o, .035, ((.40, .08), (.10, .05)))

    def hole(u, r, z, w, h):
        if low < u < high and z + h < ruin["height"] + ruin["slope"] * (u - ruin["middle"]):
            box(u + dx, y - r, z + dz, w, .10, h, dark)

    for u, z, r in city["domes"]:
        if low < u + r and high > u - r:
            if r > 1:
                turned(u, [(1.60, 2.9), (1.60, 3.55), (1.45, 3.75)])
                for k in range(14):
                    a = -math.pi * (k + .5) / 14
                    x, top = u + 1.6 * math.cos(a), ruin["height"] + ruin["slope"] * (u - ruin["middle"])
                    if low < x < high and top > 3.6:
                        box(x + dx, y + 1.6 * math.sin(a), 3.08 + dz, .20, .10, .42, dark, a + math.pi / 2)
            else:
                turned(u, [(r * .84, z - .5), (r * .84, z + .05)])
            turned(u, [(q * r, z + h * r) for q, h in city["profile"]] + [(.04, z + 2.6 * r)])
    for u, w, h, r in city["towers"]:
        if low < u < high:
            turned(u, [(w / 2, -1.2 - dz), (w / 2, h * .72), (w * .72, h * .72), (w * .72, h * .72 + .14), (w / 2, h * .72 + .14), (w / 2, h - .1),
                       (w * .67, h - .1), (w * .67, h + .06), (w * .43, h + .06), (w * .43, h + .35)]
                   + [(q * r, h + .33 + p * r) for q, p in city["profile"]] + [(.04, h + .33 + 2.9 * r)], .10)
            for f in (.42, .62, .86):
                hole(u, w / 2, h * f, .14, .34)

    if ruin["loops"]:
        cu = bpy.data.curves.new("wall", "CURVE")
        cu.dimensions, cu.fill_mode, cu.extrude, cu.bevel_depth, cu.bevel_resolution = "2D", "BOTH", .30, .05, 2
        for points in ruin["loops"]:
            sp = cu.splines.new("POLY")
            sp.points.add(len(points) - 1)
            for p, (u, z) in zip(sp.points, points):
                p.co = (u + dx, z + dz if z > .06 else -1, 0, 1)
            sp.use_cyclic_u = True
        cu.materials.append(rock)
        o = place(cu, (0, 0, 0))
        o.matrix_world = Matrix.Translation((0, y, 0)) @ Matrix.Rotation(math.pi / 2, 4, "X")
        bpy.context.view_layer.update()
        solid = place(bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get())), (0, 0, 0))
        solid.matrix_world = o.matrix_world
        bpy.data.objects.remove(o)
        worn(solid, .055, ((.55, .20), (.14, .07)))
        span = [u + dx for points in ruin["loops"] for u, z in points]
        for x in (min(span) + .28, max(span) - .28):  # side walls, stepping down toward the back
            tall = random.uniform(1.2, 2.4) + dz * .5
            for k in range(4):
                w = box(x, y + .5 + k * .5, -1, .42, .54, tall * (1 - k / 4.4) * random.uniform(.85, 1.05) + 1, rock)
                v = w.modifiers.new("bevel", "BEVEL")
                v.width, v.segments = .05, 2
        for _ in range(46):  # what has fallen, too low to throw a shadow of its own
            s = random.uniform(.10, .44)
            x, q = random.uniform(min(span) - .7, max(span) + .7), y + random.choice((random.uniform(-1.1, -.35), random.uniform(1.6, 3.2)))
            w = box(x, q, dune(x, q) - s * .3, s * random.uniform(.8, 1.7), s, s * .8, rock)
            w.rotation_euler = (random.uniform(-.4, .4), random.uniform(-.4, .4), random.random() * 3)
            w.modifiers.new("bevel", "BEVEL").width = .12

sky([(0.0, (1.0, 0.50, 0.18)), (0.04, (1.0, 0.42, 0.20)), (0.09, (0.78, 0.34, 0.30)), (0.17, (0.40, 0.24, 0.36)), (0.27, (0.16, 0.16, 0.35)),
     (0.42, (0.06, 0.10, 0.27)), (1.0, (0.02, 0.06, 0.18))], strength=0.8)
light("SUN", (0, 60, 40), .5, (1.0, .62, .40), target=(0, 0, 0), angle=1.2)
light("AREA", (-10, -26, 16), 9000, (1.0, 0.80, 0.70), 16, (0, 4, 3), glossy=False)
fog((320, 230, 34), (0, 138, 13), .0085, (1.0, .64, .46), falloff=(0, 22), aniso=.5)
camera(EYE, TARGET, LENS)
render("city", 11, 260, 300, exposure=-0.1)
