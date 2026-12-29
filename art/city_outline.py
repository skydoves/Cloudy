"""Draws the skyline of the lost city and tears it into seven ruins.

Writes out/city_outline.json for blender/city.py and the texture the shader casts shadows with. The
texture has one tile for each ruin. R is what still stands and G what stood once, both as distances to
the outline. B is the light of the windows.
"""
import json, math, os
import cv2
import numpy as np

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "out")
os.makedirs(OUT, exist_ok=True)
PX = 100
U0, U1, TOP = -7.2, 7.2, 8.2
W, H = round((U1 - U0) * PX), round(TOP * PX)

# Where the skyline tears, how far behind the first ruin each one stands, and how high it still is:
# the height at its middle and the slope of the break.
CUTS = [-5.40, -4.40, -2.10, 0.12, 2.10, 4.50]
BACK = [5.0, 0.4, 7.0, 1.6, 7.8, 0.0, 5.8]
STANDS = [(3.0, 0.9), (3.1, 0.7), (4.6, -0.5), (4.75, -0.55), (3.2, -0.45), (3.0, 0.5), (9.0, 0.0)]

DOMES = [(0, 3.65, 1.42), (-2.10, 2.95, .62), (2.10, 2.95, .62), (-4.40, 2.45, .82), (4.50, 2.15, .88)]
TOWERS = [(-3.15, .62, 5.1, .42), (3.15, .62, 5.7, .42), (-6.05, .55, 3.9, .38), (6.05, .55, 3.4, .38)]
PROFILE = [(.80, 0), (1.0, .28), (1.06, .55), (.98, .85), (.76, 1.15), (.46, 1.42), (.22, 1.64), (.10, 1.80)]

# The tiles of the shader's texture.
TILE_PX, TILE_W, TILE_LOW, TILE_H, SPREAD = 40, 4.0, -0.6, 8.8, 0.6


def at(u, z):
    return [round((u - U0) * PX), round((TOP - z) * PX)]


def poly(image, points, value=255):
    cv2.fillPoly(image, [np.array([at(*p) for p in points], np.int32)], value, cv2.LINE_AA)


def rect(image, u, z, w, h, value=255):
    poly(image, [(u - w / 2, z), (u + w / 2, z), (u + w / 2, z + h), (u - w / 2, z + h)], value)


def arch(image, u, z, w, h, value):
    points = [(u - w / 2, z), (u + w / 2, z)]
    for i in range(13):
        x = w / 2 * math.cos(i / 12 * math.pi)
        points.append((u + x, z + h * .55 + h * .45 * (1 - (abs(x) / (w / 2)) ** 1.6)))
    poly(image, points, value)


def walls(image):
    rect(image, 0, 0, 13.4, 1.7)
    for i in range(33):
        rect(image, -6.5 + i * .4, 1.7, .22, .20)
    rect(image, 0, 0, 5.5, 3.0)
    rect(image, -4.40, 0, 2.0, 2.5)
    rect(image, 4.50, 0, 2.1, 2.2)


def doors(image):
    arch(image, 0, 0, 1.25, 2.1, 0)
    for u in (-1.7, 1.7):
        arch(image, u, .2, .55, 1.25, 0)
    for u in (-4.40, 4.50):
        arch(image, u, 0, .7, 1.35, 0)


full = np.zeros((H, W), np.uint8)
walls(full)
rect(full, 0, 2.9, 3.2, .8)
for u, z, r in DOMES:
    poly(full, [(u + a * r, z + b * r) for a, b in PROFILE] + [(u - a * r, z + b * r) for a, b in reversed(PROFILE)])
    poly(full, [(u - .11, z + 1.75 * r), (u + .11, z + 1.75 * r), (u + .04, z + 2.6 * r), (u - .04, z + 2.6 * r)])
for u, w, h, r in TOWERS:
    rect(full, u, 0, w, h + .35)
    rect(full, u, h - .10, w * 1.35, .16)
    rect(full, u, h * .72, w * 1.45, .14)
    poly(full, [(u + a * r, h + .33 + b * r) for a, b in PROFILE] + [(u - a * r, h + .33 + b * r) for a, b in reversed(PROFILE)])
    poly(full, [(u - .08, h + .33 + 1.7 * r), (u + .08, h + .33 + 1.7 * r), (u + .04, h + .33 + 2.9 * r), (u - .04, h + .33 + 2.9 * r)])
doors(full)

windows = np.zeros((H, W), np.uint8)
for u in (-2.35, -1.75, -1.15, 1.15, 1.75, 2.35):
    arch(windows, u, 1.95, .26, .62, 255)
for u in (-.9, -.45, 0, .45, .9):
    arch(windows, u, 3.10, .20, .46, 255)
for u, w, h, r in TOWERS:
    for f in (.36, .60, .84):
        arch(windows, u, h * f, .20, .46, 255)
for u in (-4.9, -4.4, -3.9, 3.95, 4.5, 5.05):
    arch(windows, u, 1.55, .24, .55, 255)
for u, z, w, h in ((0, .06, 1.05, 1.9), (-1.7, .25, .45, 1.1), (1.7, .25, .45, 1.1), (-4.40, .05, .56, 1.2), (4.50, .05, .56, 1.2)):
    arch(windows, u, z, w, h, 200)

wall = np.zeros((H, W), np.uint8)
walls(wall)
doors(wall)
for u in (-2.35, -1.75, -1.15, 1.15, 1.75, 2.35):
    arch(wall, u, 1.95, .26, .62, 0)
for u in (-4.9, -4.4, -3.9, 3.95, 4.5, 5.05):
    arch(wall, u, 1.55, .24, .55, 0)

rng = np.random.default_rng(6)


def ragged(n):
    """A broken edge: steps the size of a block, with crumbs on them."""
    steps = np.repeat(rng.normal(0, .13, n // 34 + 2), 34)[:n]
    crumbs = cv2.GaussianBlur(rng.normal(0, 1, (n, 1)).astype(np.float32), (1, 9), 0)[:, 0] * .05
    return steps + crumbs


u = U0 + (np.arange(W) + .5) / PX
z = TOP - (np.arange(H) + .5) / PX
piece = np.zeros((H, W), int)
for cut in CUTS:
    piece += u[None] > (cut + ragged(H))[:, None]
edges = [U0 + .5] + CUTS + [U1 - .5]


def solid(image):
    """Drops slivers, and crumbs that would float."""
    image = cv2.morphologyEx(image, cv2.MORPH_OPEN, np.ones((9, 9), np.uint8))
    n, label, box, _ = cv2.connectedComponentsWithStats((image > 127).astype(np.uint8))
    for i in range(1, n):
        if box[i, 1] + box[i, 3] < H - 4:
            image[label == i] = 0
    return image


def distance(image):
    # Continued below the ground, so that the outline has no edge at the foot of the walls.
    image = cv2.copyMakeBorder(image, PX, 2 * PX, 2 * PX, 2 * PX, cv2.BORDER_CONSTANT)
    image[-2 * PX:] = image[-2 * PX - 3]
    inside = (image > 127).astype(np.uint8)
    d = cv2.distanceTransform(inside, cv2.DIST_L2, 5) - cv2.distanceTransform(1 - inside, cv2.DIST_L2, 5)
    return d / PX


def tile(image, left):
    """Cuts one tile out of a bordered [image] whose first column is at U0 - 2 and first row at TOP + 1."""
    x, y = round((left - U0 + 2) * PX), round((TOP + 1 - (TILE_LOW + TILE_H)) * PX)
    cut = image[y:y + round(TILE_H * PX), x:x + round(TILE_W * PX)]
    return cv2.resize(cut.astype(np.float32), (round(TILE_W * TILE_PX), round(TILE_H * TILE_PX)), interpolation=cv2.INTER_AREA)


ruins, tiles = [], []
for k, (back, (height, slope)) in enumerate(zip(BACK, STANDS)):
    middle, left = (edges[k] + edges[k + 1]) / 2, (edges[k] + edges[k + 1]) / 2 - TILE_W / 2
    top = height + slope * (u - middle) + ragged(W) * 1.3
    whole = solid(np.where(piece == k, full, 0).astype(np.uint8))
    stands = solid(np.where((piece == k) & (z[:, None] < top[None]), full, 0).astype(np.uint8))
    masonry = solid(np.where((piece == k) & (z[:, None] < top[None]), wall, 0).astype(np.uint8))
    contours, _ = cv2.findContours((masonry > 127).astype(np.uint8), cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    loops = [[(U0 + p[0][0] / PX, TOP - p[0][1] / PX) for p in cv2.approxPolyDP(c, 1.2, True)]
             for c in contours if cv2.contourArea(c) > 60]
    ruins.append(dict(low=edges[k] if k else -99, high=edges[k + 1] if k < 6 else 99, back=back, height=height,
                      slope=slope, middle=middle, loops=loops))
    # Neighbours overlap a little, or a thread of sunlight would show between two joined shadows.
    grow = np.ones((17, 17), np.uint8)
    joined = cv2.dilate(whole, grow) & full
    lit = cv2.copyMakeBorder(cv2.GaussianBlur(np.where(piece == k, windows, 0).astype(np.uint8), (0, 0), 3), PX, 2 * PX, 2 * PX, 2 * PX,
                             cv2.BORDER_CONSTANT)
    code = [np.clip(tile(distance(m), left) / (2 * SPREAD) + .5, 0, 1) * 255 for m in (stands, joined)]
    tiles.append(np.dstack([tile(lit, left), code[1], code[0]]).round().astype(np.uint8))

json.dump(dict(domes=DOMES, towers=TOWERS, profile=PROFILE, ruins=ruins), open(os.path.join(OUT, "city_outline.json"), "w"))
cv2.imwrite(os.path.join(OUT, "city_shadows.png"), np.hstack(tiles))
print("city_shadows", np.hstack(tiles).shape, "left", [round(r["middle"] - TILE_W / 2, 3) for r in ruins])
