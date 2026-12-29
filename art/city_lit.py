"""Paints the lost city at two hours: by night with the shadows joined, as the shelf shows it, and by
day for devices that run no shaders.

Runs the CityLight kernel of the app over the plates, so the shelf and the scene match. Needs
skia-python, and the pictures of city_outline.py and blender/city.py in out/.
"""
import os, re
import numpy as np
import skia
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SHADERS = os.path.join(HERE, "..", "app", "src", "commonMain", "kotlin", "demo", "shader")
W, H = 1440, 2160


def kernel(file, name):
    text = open(os.path.join(SHADERS, file)).read()
    return re.search(name + r'[^"]*?"""(.*?)"""', text, re.S).group(1)


def shader(name, size=None):
    image = Image.open(os.path.join(HERE, "out", name)).convert("RGBA")
    image = image.resize(size, Image.LANCZOS) if size else image
    return skia.Image.fromarray(np.asarray(image), colorType=skia.kRGBA_8888_ColorType).makeShader()


home = float(re.search(r"CITY_HOME = (-?[\d.]+)f", open(os.path.join(SHADERS, "CityShader.kt")).read()).group(1))
source = "uniform shader content; uniform shader geometry; uniform shader shadows; uniform float2 mirageResolution; uniform float2 tilt;" \
    + "".join(f"uniform float {n};" for n in ("mirageTime", "turn", "home", "night", "haze", "lamps")) \
    + kernel("NoiseKernel.kt", "NOISE_KERNEL") + kernel("PlateKernel.kt", r"NOISE_KERNEL \+ ") + kernel("CityShader.kt", r"PLATE_KERNEL \+ ")
# The app crops a plate for its parallax when it draws it.
source = source.replace("cameraShift(xy, 1.0)", "xy")
builder = skia.RuntimeShaderBuilder(skia.RuntimeEffect.MakeForShader(source))
builder.setChild("content", shader("city.png", (W, H)))
builder.setChild("geometry", shader("city_geometry.png", (720, 1080)))
builder.setChild("shadows", shader("city_shadows.png"))
builder.setUniform("mirageResolution", skia.V2(W, H))
builder.setUniform("tilt", skia.V2(0, 0))
for file, hour in (("city_night.png", dict(turn=home, home=1.0, night=1.0)), ("city_day.png", dict(turn=0.0, home=0.0, night=0.0))):
    for name, value in dict(mirageTime=0.0, haze=0.5, lamps=0.7, **hour).items():
        builder.setUniform(name, value)
    surface = skia.Surface(W, H)
    surface.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
    surface.makeImageSnapshot().save(os.path.join(HERE, "out", file), skia.kPNG)
