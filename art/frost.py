"""Grows window-frost ferns into a tileless texture: R = ice density, G/B = surface slope."""
import math, os, random
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

W, H, SS = 720, 1080, 2
random.seed(9)
img = Image.new("F", (W * SS, H * SS), 0)
acc = np.zeros((H * SS, W * SS), np.float32)
layer = Image.new("L", (W * SS, H * SS), 0)
draw = ImageDraw.Draw(layer)


def fern(x, y, a, length, width, depth, curl):
    steps = max(3, int(length / (15, 10, 9)[2 - depth] / SS))
    seg = length / steps
    for i in range(steps):
        t = i / steps
        nx, ny = x + math.cos(a) * seg, y + math.sin(a) * seg
        v = int(255 * (0.45 + 0.55 * (1 - t)) * (0.72 ** (3 - depth)))
        draw.line((x, y, nx, ny), fill=max(v, layer.getpixel((min(W * SS - 1, max(0, int(x))), min(H * SS - 1, max(0, int(y)))))),
                  width=max(1, int(width * (1 - t * 0.75))))
        x, y = nx, ny
        a += curl + random.gauss(0, 0.045)
        if depth > 0 and i > 0:
            env = math.sin(math.pi * min(1, 0.12 + t * 0.95)) ** 0.8
            for s in (-1, 1):
                if random.random() < 0.93:
                    fern(x, y, a + s * (0.95 + random.gauss(0, .05)), length * (0.42 if depth > 1 else 0.36) * env * random.uniform(.7, 1.1),
                         width * 0.5, depth - 1, -s * 0.018)


seeds = []
for _ in range(24):
    e = random.random()
    if e < .3: seeds.append((random.random() * W, -10, math.pi / 2))
    elif e < .6: seeds.append((random.random() * W, H + 10, -math.pi / 2))
    elif e < .8: seeds.append((-10, random.random() * H, 0))
    else: seeds.append((W + 10, random.random() * H, math.pi))
for _ in range(18):
    seeds.append((random.random() * W, random.random() * H, random.random() * 6.28))
for x, y, a in seeds:
    fern(x * SS, y * SS, a + random.uniform(-.6, .6), random.uniform(170, 420) * SS, 2.6 * SS, 2, random.uniform(-.03, .03))
fine = np.asarray(layer.resize((W, H), Image.LANCZOS), np.float32) / 255
rng = np.random.default_rng(4)
noise = np.zeros((H, W), np.float32)
for o in range(5):
    n = 2 ** o * 4
    g = Image.fromarray(rng.random((n * 3 // 2 + 1, n + 1), np.float32) if False else rng.random((n * 3 // 2 + 1, n + 1)).astype(np.float32))
    noise += np.asarray(g.resize((W, H), Image.BICUBIC)) * 0.5 ** o
noise = (noise - noise.min()) / (noise.max() - noise.min())
soft = np.asarray(Image.fromarray((fine * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(9)), np.float32) / 255
density = np.clip(fine * 0.55 + soft * 0.62 + noise * 0.30 - 0.04, 0, 1)
gy, gx = np.gradient(np.asarray(Image.fromarray((np.clip(fine * .7 + soft, 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.1)), np.float32) / 255)
out = np.stack([density, np.clip(gx * 2.6 + .5, 0, 1), np.clip(gy * 2.6 + .5, 0, 1)], -1)
Image.fromarray((out * 255).astype(np.uint8)).save(os.path.join(os.path.dirname(os.path.abspath(__file__)), "out", "frost.png"))
print("frost ok", density.mean())
