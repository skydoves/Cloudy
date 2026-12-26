"""Transparent props: the globe's turned base and the paper lantern."""
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *

which = sys.argv[-1]
reset(3)


def lathe(profile, mat, seg=128):
    me = bpy.data.meshes.new("lathe")
    v = [(r * math.cos(2 * math.pi * j / seg), r * math.sin(2 * math.pi * j / seg), z) for r, z in profile for j in range(seg)]
    f = [(i * seg + j, i * seg + (j + 1) % seg, (i + 1) * seg + (j + 1) % seg, (i + 1) * seg + j)
         for i in range(len(profile) - 1) for j in range(seg)]
    me.from_pydata(v, [], f)
    me.materials.append(mat)
    me.shade_smooth()
    me.set_sharp_from_angle(angle=math.radians(35))
    o = bpy.data.objects.new("lathe", me)
    bpy.context.collection.objects.link(o)
    return o


if which == "base":
    wood = principled("wood", (0.085, 0.022, 0.014), 0.30, bump=0.12, scale=3, color2=(0.18, 0.055, 0.028), coat=0.8)
    brass = principled("brass", (0.92, 0.60, 0.24), 0.20, 1.0, bump=0.03, scale=30)
    lathe([(0, 0), (2.02, 0), (2.10, .05), (2.12, .16), (2.04, .26), (1.86, .32), (1.80, .40), (1.84, .50), (1.78, .60),
           (1.56, .74), (1.44, .92), (1.42, 1.02)], wood)
    lathe([(1.40, 1.0), (1.50, 1.0), (1.55, 1.05), (1.55, 1.13), (1.50, 1.18), (1.40, 1.20), (1.34, 1.12), (1.2, .95)], brass)
    lathe([(1.84, .34), (1.90, .36), (1.90, .42), (1.84, .44)], brass)
    n = 40
    for i in range(n):
        a = 2 * math.pi * i / n
        ball(math.cos(a) * 1.70, math.sin(a) * 1.70, .665, 0.045, brass, 3)
    sky([(0, (0.05, 0.05, 0.09)), (1, (0.12, 0.14, 0.24))])
    light("AREA", (-5, -5, 5), 520, (1.0, 0.82, 0.62), 2.2, (0, 0, .5))
    light("AREA", (5, -3, 3), 320, (0.55, 0.66, 1.0), 2.5, (0, 0, .5))
    light("AREA", (0, 0, 6), 200, (0.8, 0.88, 1.0), 2, (0, 0, .5))
    camera((0, -12, 2.6), (0, 0, .58), 78)
    render("globe_base", 1, 10, 256, (1080, 400), transparent=True, geometry=False)
else:
    paper = principled("paper", (1.0, 0.62, 0.30), 0.9, bump=0.25, scale=6)
    nt = paper.node_tree
    b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    geo = nt.nodes.new("ShaderNodeNewGeometry")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.inputs["From Max"].default_value = 2.5
    e = ramp.color_ramp.elements
    e[0].color, e[1].color = (1.0, 0.62, 0.20, 1), (0.70, 0.10, 0.02, 1)
    e.new(0.3).color = (1.0, 0.40, 0.07, 1)
    nt.links.new(geo.outputs["Position"], sep.inputs[0])
    nt.links.new(sep.outputs["Z"], mr.inputs[0])
    nt.links.new(mr.outputs[0], ramp.inputs[0])
    nt.links.new(ramp.outputs[0], b.inputs["Emission Color"])
    b.inputs["Emission Strength"].default_value = 1.5
    rib = principled("rib", (0.22, 0.05, 0.02), 0.7)
    flame = principled("flame", (1, .8, .4), emit=(1, .72, .30), strength=14)
    prof = [(.60, 0), (.66, .10), (.80, .55), (.92, 1.1), (.98, 1.6), (.94, 2.0), (.74, 2.32), (.40, 2.48), (0, 2.52)]
    lathe(prof, paper, 8)
    for i in range(8):
        a = 2 * math.pi * i / 8
        for (r0, z0), (r1, z1) in zip(prof, prof[1:]):
            p, q = Vector((r0 * math.cos(a), r0 * math.sin(a), z0)), Vector((r1 * math.cos(a), r1 * math.sin(a), z1))
            o = cyl(0, 0, 0, .014, (q - p).length, rib, None, 8)
            o.location, o.rotation_euler = (p + q) / 2, (q - p).to_track_quat("Z", "Y").to_euler()
    lathe([(.60, -.05), (.64, -.05), (.64, .05), (.60, .05)], rib, 8)
    ball(0, 0, .06, .17, flame, 3).scale = (.15, .15, .26)
    sky([(0, (0.04, 0.03, 0.08)), (1, (0.05, 0.05, 0.12))])
    light("POINT", (0, 0, .5), 30, (1, .6, .25), .1)
    camera((0, -13, .3), (0, 0, 1.2), 110)
    render("lantern", 1, 10, 256, (512, 640), transparent=True, geometry=False)
