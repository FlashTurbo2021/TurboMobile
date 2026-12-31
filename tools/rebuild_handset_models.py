#!/usr/bin/env python3
"""Build the handset catalog, baked outlines and display registration from hardware dimensions."""

import json
import math
from dataclasses import dataclass

from PIL import Image, ImageDraw

from finish_device_models import ASSETS, CLIENT, FACES, coords, encode_model, project_uv, rgb, rounded_sections

MM = 16 / 156.7  # One model unit is the same physical length throughout the catalog.
ATLAS = "vaporworks:item/handset_materials"
MELON_TEXTURES = {
    "melon_side": "vaporworks:item/handset_melon_side",
    "melon_top": "vaporworks:item/handset_melon_top",
}
CUSTOM_TEXTURES = MELON_TEXTURES | {
    "nothing_back": "vaporworks:item/handset_nothing_back",
    "nothing_glyph": "vaporworks:item/handset_nothing_glyph",
}
TILES = (
    "satin", "polished", "frost", "camera_deck",
    "gasket", "dark_metal", "glass", "optic",
    "coated_ring", "flash", "port", "case",
    "ceramic", "periscope", "key", "speaker",
)

# Width, height, chassis depth and corner radius in millimetres. Keys and cameras are separate.
DIMENSIONS = {
    "001": (71.90, 150.00, 8.75, 9.0),     # iPhone 18 Pro
    "002": (72.50, 153.50, 8.40, 8.1),     # Original TurboMobile handset
    "003": (72.00, 152.80, 8.60, 9.1),     # Pixel 10
    "005": (77.98, 163.43, 8.75, 9.6),     # iPhone 18 Pro Max
    "006": (76.67, 161.42, 8.20, 8.4),     # OnePlus 15
    "007": (77.60, 162.90, 8.29, 8.1),     # Xiaomi 17 Ultra
    "008": (84.10, 117.80, 11.30, 8.4),    # iPhone Duo
    "008_open": (164.60, 117.80, 5.20, 8.4),
    "009": (71.90, 85.10, 14.90, 6.4),     # Galaxy Z Flip6
    "009_open": (71.90, 165.10, 6.90, 6.4),
    "010": (72.80, 158.40, 8.90, 5.5),     # Galaxy Z Fold7
    "010_open": (143.20, 158.40, 4.20, 5.5),
    "011": (76.80, 163.09, 8.78, 8.6),     # OPPO Find X8 Ultra
    "012": (77.10, 162.70, 8.80, 10.1),    # Honor Magic7 Pro
    "013": (71.50, 146.70, 7.65, 8.1),     # iPhone 13
    "015": (104.0, 114.0, 12.5, 3.8),      # Melon Phone
    "016": (76.4, 162.1, 8.6, 8.8),        # Nothing Phone (2)
}
LEGACY_BOXES = {
    "008": (8.28, 11.60858, 1.65165), "008_open": (15.8304, 11.5922, .91291),
    "009": (8.70, 8.65, 2.50), "009_open": (8.26, 15.56, 1.43),
    "010": (9.75, 16.4, 3.25), "010_open": (15.52, 15.56, 1.43),
}
LEGACY_REAR = {"008": 8.74, "008_open": 8.5292, "009": 8.85, "009_open": 9.05,
               "010": 10.15, "010_open": 9.05}
LEGACY_DISPLAYS = {
    "008": (3.9994, 2.35739, 12.0006, 13.64261),
    "008_open": (.2684, 2.37525, 15.7316, 13.62475),
    "009": (4.27, 5.35, 11.73, 11.22),
    "009_open": (4.10, .43, 11.90, 15.57),
    "010_open": (.42, .45, 15.58, 15.55),
}


def paint(material, x, y):
    light = math.exp(-((x - .27) ** 2 / .31 + (y - .18) ** 2 / .55))
    radius = math.hypot(x - .5, y - .5) * 2
    rim = math.exp(-((radius - .79) / .16) ** 2)
    if material == "optic":
        arc = math.exp(-(((x - .32) / .21) ** 2 + ((y - .30) / .11) ** 2))
        glint = math.exp(-(((x - .37) / .07) ** 2 + ((y - .26) / .028) ** 2))
        pupil = math.exp(-(radius / .36) ** 2)
        return rgb(10 + 16 * arc + 34 * glint + 20 * rim - 7 * pupil,
                   15 + 31 * arc + 68 * glint + 29 * rim - 9 * pupil,
                   23 + 58 * arc + 90 * glint + 39 * rim - 11 * pupil)
    if material == "periscope":
        rr = max(abs(x - .50) * 2, abs(y - .50) * 2.35)
        edge = math.exp(-((rr - .79) / .075) ** 2)
        glare = math.exp(-((x * .66 + y - .42) / .16) ** 2)
        return rgb(13 + 19 * edge + 25 * glare, 18 + 34 * edge + 43 * glare,
                   24 + 44 * edge + 64 * glare)
    if material == "flash":
        gauze = 4 * math.cos(x * 49) * math.cos(y * 49)
        return rgb(208 + 44 * light + gauze, 202 + 47 * light + gauze, 178 + 54 * light + gauze)
    if material == "glass":
        reflection = math.exp(-((x * .52 + y - .42) / .39) ** 2)
        return rgb(11 + 12 * reflection, 15 + 16 * reflection, 21 + 24 * reflection)
    if material == "coated_ring":
        shine = light * .57 + max(0, .66 - x * .49 - y * .44) * .52
        return rgb(112 + 111 * shine + 10 * rim, 116 + 114 * shine + 11 * rim,
                   128 + 105 * shine + 11 * rim)
    value = {
        "satin": 187 + 56 * light,
        "polished": 152 + 101 * light,
        "frost": 225 + 29 * light,
        "camera_deck": 200 + 50 * light,
        "gasket": 21 + 14 * light,
        "dark_metal": 38 + 33 * light,
        "port": 8 + 10 * light,
        "case": 164 + 55 * light,
        "ceramic": 208 + 46 * light,
        "key": 169 + 78 * light,
        "speaker": 26 + 19 * light,
    }[material]
    return rgb(value, value, value)


def atlas():
    tile = 128
    pad = 4
    image = Image.new("RGB", (4 * tile, 4 * tile))
    for index, material in enumerate(TILES):
        for row in range(tile):
            for col in range(tile):
                x = min(1, max(0, (col - pad) / (tile - 2 * pad - 1)))
                y = min(1, max(0, (row - pad) / (tile - 2 * pad - 1)))
                image.putpixel((index % 4 * tile + col, index // 4 * tile + row), paint(material, x, y))
    return image


def nothing_textures():
    """Lay out the Phone (2) rear plate and its eleven separate light guides."""
    # Rear proportions checked against LagzDesign's Phone 2 model (CC BY 4.0).
    # All geometry and textures are generated for TurboMobile.
    scale = 2
    width, height = 256 * scale, 544 * scale
    back = Image.new("RGB", (width, height))
    panel = ImageDraw.Draw(back)

    def coordinates(values):
        return tuple(round(value * scale) for value in values)

    def points(path):
        return [coordinates(point) for point in path]

    def curve(start, control_a, control_b, end):
        result = []
        for step in range(25):
            t = step / 24
            s = 1 - t
            result.append(tuple(s ** 3 * a + 3 * s ** 2 * t * b + 3 * s * t ** 2 * c + t ** 3 * d
                                for a, b, c, d in zip(start, control_a, control_b, end)))
        return result

    def trace(layer, path, thickness, color):
        layer.line(points(path), fill=color, width=thickness * scale, joint="curve")
        radius = thickness / 2
        for x, y in (path[0], path[-1]):
            layer.ellipse(coordinates((x - radius, y - radius, x + radius, y + radius)), fill=color)

    def capsule(bounds, radius, fill, outline=None, thickness=1):
        panel.rounded_rectangle(coordinates(bounds), radius=radius * scale, fill=fill,
                                outline=outline, width=thickness * scale)

    for y in range(height):
        sheen = 13 * math.exp(-((y / scale - 116) / 154) ** 2)
        panel.line((0, y, width, y), fill=rgb(187 + sheen, 188 + sheen, 191 + sheen))
    capsule((4, 4, 251, 539), 24, None, "#a2a3a6", 2)
    capsule((7, 7, 248, 536), 22, None, "#dedfe1")
    panel.polygon(points([(6, 14), (86, 8), (90, 124), (79, 132), (42, 140), (7, 140)]),
                  fill="#d2d3d5", outline="#999b9f", width=2 * scale)
    capsule((10, 7, 76, 128), 30, "#b8b9bc", "#888a8d")
    capsule((14, 11, 72, 124), 27, "#d5d6d8", "#eaebed")
    panel.polygon(points([(83, 8), (225, 7), (224, 24), (164, 87), (153, 99), (151, 116),
                          (100, 116), (96, 118), (84, 119)]),
                  fill="#cccdd0", outline="#939599", width=2 * scale)
    panel.arc(coordinates((135, 23, 186, 72)), 190, 130, fill="#d7d8da", width=3 * scale)
    panel.ellipse(coordinates((219, 40, 283, 116)), fill="#b9bbbe", outline="#95989b", width=scale)
    trace(panel, [(243, 76), (252, 76)], 3, "#a43c45")
    capsule((172, 87, 190, 110), 9, "#bfc0c2", "#a0a1a5")
    capsule((178, 92, 182, 104), 2, "#a4a6a9", "#777a7e")
    capsule((224, 127, 240, 142), 3, "#898d92", "#a1a4a8")

    upper = curve((13, 184), (67, 117), (183, 109), (244, 184))
    lower = curve((244, 360), (194, 431), (72, 433), (13, 360))
    coil_outline = points(upper + lower)
    coil_mask = Image.new("1", back.size)
    ImageDraw.Draw(coil_mask).polygon(coil_outline, fill=1)
    coil = Image.new("RGB", back.size, "#aeb0b4")
    winding = ImageDraw.Draw(coil)
    for radius in range(115, 32, -1):
        y_radius = radius * 1.18
        shade = 171 + radius % 3 * 5 + round((115 - radius) / 8)
        winding.ellipse(coordinates((128 - radius, 271 - y_radius, 128 + radius, 271 + y_radius)),
                        outline=rgb(shade, shade + 2, shade + 5), width=1)
    winding.ellipse(coordinates((93, 237, 163, 305)), fill="#a5a7ab", outline="#87898e", width=2 * scale)
    winding.arc(coordinates((94, 238, 162, 304)), 4, 92, fill="#c6c7ca", width=scale)
    back.paste(coil, mask=coil_mask)
    panel.line(coil_outline + coil_outline[:1], fill="#919296", width=scale, joint="curve")
    capsule((225, 274, 249, 282), 4, "#bfc1c4", "#8d9094")

    panel.polygon(points([(7, 371), (126, 419), (206, 419), (206, 411), (248, 411), (248, 536), (7, 536)]),
                  fill="#afb1b4", outline="#86898d", width=2 * scale)
    capsule((38, 421, 248, 514), 26, "#c8c9cc", "#a6a7ab")
    panel.polygon(points([(69, 478), (116, 478), (116, 526), (139, 529), (139, 514),
                          (155, 492), (248, 492), (248, 536), (70, 536)]),
                  fill="#bcbec2", outline="#8b8e92", width=2 * scale)
    capsule((171, 491, 216, 498), 3, "#a0a3a7")
    capsule((184, 518, 201, 546), 7, "#a8abae")
    ribbon = ([(49, 448), (49, 515)]
              + curve((49, 515), (48, 529), (40, 532), (23, 532)))
    trace(panel, ribbon, 32, "#bbbcc0")
    for offset in range(-10, 12, 3):
        trace(panel, [(x + offset, y - offset * .25) for x, y in ribbon], 1, "#c3c4c7")
    for x, y in ((88, 14), (239, 17), (7, 199), (103, 484), (111, 533), (235, 498), (16, 531), (239, 531)):
        panel.ellipse(coordinates((x - 3.9, y - 3.9, x + 3.9, y + 3.9)), fill="#a5a7aa", outline="#85888c")
        panel.ellipse(coordinates((x - 2.8, y - 2.8, x + 2.8, y + 2.8)), fill="#515459")
        panel.line(points([(x - 2, y + 1), (x + 2, y - 1)]), fill="#e1e2e4", width=scale)

    glyph = Image.new("RGBA", back.size)
    lights = ImageDraw.Draw(glyph)
    camera_top = ([(13, 75), (13, 41)]
                  + curve((13, 41), (13, 0), (70, 0), (70, 41)) + [(70, 55)])
    camera_bottom = ([(70, 70), (70, 94)]
                     + curve((70, 94), (70, 130), (13, 130), (13, 94)))
    guides = [
        (camera_top, 6), (camera_bottom, 6), ([(176, 82), (227, 25)], 7),
        (curve((12, 184), (26, 167), (41, 154), (66, 141)), 7),
        (curve((105, 131), (163, 124), (208, 143), (244, 184)), 7),
        ([(10, 208), (10, 268)], 7), ([(247, 277), (247, 324)], 7),
        (curve((12, 360), (47, 398), (90, 421), (148, 413)), 7),
        (curve((188, 402), (214, 391), (232, 377), (244, 360)), 7),
        ([(128, 450), (128, 509)], 8), ([(128, 525), (128, 530)], 8),
    ]
    for path, thickness in guides:
        trace(panel, path, thickness + 3, "#a6a8ad")
        trace(lights, path, thickness + 1, "#ddebebff")
        trace(lights, path, thickness - 1, "#f2fbffff")
    return back, glyph

def tile_uv(material):
    if material == "display" or material in CUSTOM_TEXTURES:
        return [.125, .125, 15.875, 15.875]
    index = TILES.index(material)
    x, y = 4 * (index % 4), 4 * (index // 4)
    return [x + .14, y + .14, x + 3.86, y + 3.86]


def face(material, tint=None, uv=None, rounded=False):
    key = f"rounded_{material}" if rounded else material
    entry = {"texture": f"#{key}", "uv": tile_uv(material) if uv is None else uv}
    if tint is not None:
        entry["tintindex"] = tint
    return entry


@dataclass(frozen=True)
class Rect:
    left: float
    bottom: float
    right: float
    top: float

    def inset(self, amount):
        return Rect(self.left + amount, self.bottom + amount, self.right - amount, self.top - amount)

    def xy(self):
        return self.left, self.bottom, self.right, self.top


def centered(x, y, width, height):
    return Rect(x - width / 2, y - height / 2, x + width / 2, y + height / 2)


def melon_edge_uv(edge, material, rect, low, high, row):
    if material not in MELON_TEXTURES:
        return None
    x, y, xx, yy = row
    left, top, right, bottom = tile_uv(material)
    if edge in ("west", "east"):
        scale = (bottom - top) / (rect.top - rect.bottom)
        width = (high - low) * scale
        if edge == "west":
            right = left + width
        else:
            left = right - width
        return coords((left, top + (rect.top - yy) * scale, right, top + (rect.top - y) * scale))
    scale = (right - left) / (rect.right - rect.left)
    half_depth = (high - low) * scale / 2
    return coords((left + (x - rect.left) * scale, 8 - half_depth,
                   left + (xx - rect.left) * scale, 8 + half_depth))


class Mesh:
    def __init__(self):
        self.parts = []

    def block(self, name, lower, upper, material, tint=None, sides=FACES, *, light=0):
        part = {"name": name, "from": coords(lower), "to": coords(upper),
                "faces": {side: face(material, tint) for side in sides}}
        if light:
            part["light_emission"] = light
        self.parts.append(part)

    def plate(self, name, rect, low, high, radius, sides, *, rear=None, front=None, ends=None):
        """Project one continuous texture over the rounded face represented by vanilla cuboids."""
        end = min((rect.right - rect.left) / 2, (rect.top - rect.bottom) / 2)
        radius = min(radius, end - .002)  # Keep a center strip, including in circular optics.
        slices = list(rounded_sections(*rect.xy(), radius, 4))
        for i, (x, y, xx, yy) in enumerate(slices):
            edges = ["east", "west"]
            if i == 0:
                edges.append("down")
            if i == len(slices) - 1:
                edges.append("up")
            faces = {}
            for edge in edges:
                material, tint = ends if ends and edge in ("up", "down") else sides
                uv = melon_edge_uv(edge, material, rect, low, high, (x, y, xx, yy))
                faces[edge] = face(material, tint, uv, rounded=True)
            for direction, material in (("north", front), ("south", rear)):
                if material is None:
                    continue
                a, b = (rect.left + rect.right - xx, rect.left + rect.right - x) if direction == "north" else (x, xx)
                texture = project_uv(tile_uv(material[0]), a, yy, b, y, rect.xy())
                faces[direction] = face(*material, texture, rounded=True)
            self.parts.append({"name": name, "from": coords((x, y, low)), "to": coords((xx, yy, high)), "faces": faces})

    def disk(self, name, x, y, radius, base, lift, material, *, side=None, north=False):
        rect = centered(x, y, radius * 2, radius * 2)
        low, high = (base - lift, base) if north else (base, base + lift)
        self.plate(name, rect, low, high, radius, side or material,
                   front=material if north else None, rear=None if north else material)

    def lens(self, name, x, y, radius, base, *, north=False, square=False):
        direction = -1 if north else 1
        self.disk(name + " machined rim", x, y, radius, base, .122, ("coated_ring", None),
                  side=("dark_metal", None), north=north)
        self.disk(name + " inner seal", x, y, radius * .87, base + .120 * direction, .041,
                  ("gasket", None), north=north)
        if square:
            box = centered(x, y, radius * 1.12, radius * .99)
            z0, z1 = sorted((base + .159 * direction, base + .189 * direction))
            self.plate(name + " prism", box, z0, z1, radius * .22, ("dark_metal", None),
                       front=("periscope", None) if north else None,
                       rear=None if north else ("periscope", None))
        else:
            self.disk(name + " optical glass", x, y, radius * .72, base + .158 * direction,
                      .031, ("optic", None), north=north)


def iphones(mesh, box, z, max_model):
    # The upper deck blends into the frame and leaves a frosted inset below the optics.
    module_bottom = box.top - (4.44 if max_model else 4.24)
    camera_box = Rect(box.left + .056, module_bottom, box.right - .056, box.top - .045)
    mesh.plate("Contoured aluminium plateau", camera_box, z - .012, z + .265,
               .89 if max_model else .82, ("satin", 0), rear=("camera_deck", 0))
    x, y = box.left + 1.49, box.top - 1.34
    mesh.lens("Wide camera", x, y, .846, z + .254)
    mesh.lens("Ultra wide camera", x, y - 2.07, .846, z + .254)
    mesh.lens("Telephoto camera", x + 1.78, y - 1.035, .846, z + .254, square=True)
    fx = box.right - 1.10
    mesh.disk("Flash surround", fx, y, .379, z + .264, .046, ("polished", 0))
    mesh.disk("True Tone flash", fx, y, .332, z + .307, .030, ("flash", None))
    mesh.disk("LiDAR glass", fx, y - 2.07, .348, z + .264, .063, ("optic", None))
    mesh.disk("Rear microphone", fx, y - 1.06, .062, z + .265, .017, ("port", None))
    return camera_box


def camera_bar(mesh, box, z, profile):
    center = (box.left + box.right) / 2
    if profile == "003":
        y = box.top - 1.79
        base = centered(center, y, box.right - box.left - .52, 2.00)
        metal = ("satin", 0)
        mesh.plate("Pixel camera bar shadowline", base, z - .015, z + .065, .997,
                   ("gasket", None), rear=("gasket", None))
        mesh.plate("Pixel raised aluminium camera bar", base.inset(.025), z + .048, z + .377, .97,
                   metal, rear=("polished", 0))
        window = Rect(base.left + .17, y - .788, base.right - 1.18, y + .788)
        mesh.plate("Camera glass seal", window, z + .370, z + .415, .784,
                   ("gasket", None), rear=("gasket", None))
        mesh.plate("Continuous camera cover glass", window.inset(.062), z + .409, z + .447, .72,
                   ("dark_metal", None), rear=("glass", None))
        for name, offset, radius in (("Main", 1.04, .56), ("Ultra-wide", 2.54, .38)):
            x = window.left + offset
            mesh.disk(name + " buried lens collar", x, y, radius, z + .442, .012, ("gasket", None))
            mesh.disk(name + " optics under glass", x, y, radius * .78, z + .452, .013, ("optic", None))
        prism = centered(window.right - .88, y, .91, .76)
        mesh.plate("Flush rectangular telephoto prism", prism, z + .443, z + .469, .13,
                   ("dark_metal", None), rear=("periscope", None))
        flash_x = base.right - .65
        mesh.disk("Pixel inset flash rim", flash_x, y + .22, .232, z + .376, .023, metal)
        mesh.disk("Pixel dual-tone flash", flash_x, y + .22, .162, z + .393, .022, ("flash", None))
        mesh.disk("Rear microphone", flash_x, y - .30, .047, z + .376, .012, ("port", None))
        return base

    if profile == "006":
        x, y = box.left + 2.05, box.top - 2.19
        base = centered(x, y, 3.47, 3.63)
        mesh.plate("OnePlus camera deck gasket", base, z - .012, z + .052, .70,
                   ("gasket", None), rear=("gasket", None))
        mesh.plate("OnePlus ceramic camera island", base.inset(.025), z + .046, z + .32, .67,
                   ("satin", 0), rear=("ceramic", 0))
        for name, cx, cy, radius, prism in (
                ("Main", x - .78, y + .82, .611, False),
                ("Ultra-wide", x + .78, y + .82, .552, False),
                ("Periscope", x - .78, y - .78, .611, True)):
            mesh.disk(name + " flush outer counterbore", cx, cy, radius + .072, z + .317, .043,
                      ("coated_ring", None), side=("satin", 0))
            mesh.disk(name + " dark lens well", cx, cy, radius * .93, z + .354, .031, ("gasket", None))
            if prism:
                mesh.plate("Inset periscope prism", centered(cx, cy, .67, .54), z + .382,
                           z + .416, .104, ("gasket", None), rear=("periscope", None))
            else:
                mesh.disk(name + " optical glass", cx, cy, radius * .71, z + .383, .036, ("optic", None))
        mesh.disk("OnePlus flash collar", x + .80, y - .72, .293, z + .318, .034, ("polished", 0))
        mesh.disk("OnePlus flash glass", x + .80, y - .72, .223, z + .347, .030, ("flash", None))
        mesh.disk("OnePlus rear microphone", x + .80, y - 1.22, .046, z + .319, .017, ("port", None))
        return base

    if profile in ("008", "008_open"):
        y = box.top - 1.50
        base = centered(box.left + 2.56, y, 4.32, 1.97)
        mesh.plate("Duo brushed camera bridge", base, z - .01, z + .237, .92,
                   ("polished", 0), rear=("camera_deck", 0))
        for i in range(2):
            mesh.lens(f"Duo camera {i + 1}", box.left + 1.34 + 1.55 * i, y, .665, z + .231)
        mesh.disk("Flash", base.right - .57, y, .255, z + .236, .055, ("flash", None))
        return base

    if profile.startswith("010"):
        x, y = box.left + 1.50, box.top - 3.11
        base = centered(x, y, 1.93, 5.34)
        mesh.plate("Fold vertical camera housing", base, z - .01, z + .269, .94,
                   ("polished", 0), rear=("dark_metal", None))
        for i in range(3):
            mesh.lens(f"Fold camera {i + 1}", x, y + (i - 1) * 1.60, .655, z + .264)
        mesh.disk("Flash", x + 1.52, y + 1.44, .237, z - .005, .050, ("flash", None))
        return Rect(base.left, base.bottom, x + 1.84, base.top)

    if profile == "013":
        x, y = box.left + 1.82, box.top - 1.81
        base = centered(x, y, 2.75, 2.64)
        mesh.plate("Gloss rear camera square", base, z - .01, z + .226, .67,
                   ("polished", 0), rear=("ceramic", 0))
        mesh.lens("Diagonal wide camera", x - .61, y + .57, .611, z + .221)
        mesh.lens("Diagonal ultra wide camera", x + .59, y - .58, .611, z + .221)
        mesh.disk("Flash", x + .62, y + .60, .229, z + .224, .055, ("flash", None))
        mesh.disk("Microphone", x - .63, y - .63, .075, z + .226, .009, ("port", None))
        return base

    x, y = box.left + 1.41, box.top - 2.32
    base = centered(x, y, 1.82, 3.42)
    mesh.plate("Raised camera island", base, z - .01, z + .217, .85,
               ("polished", 0), rear=("camera_deck", 0))
    mesh.lens("Wide camera", x, y + .80, .619, z + .212)
    mesh.lens("Ultrawide camera", x, y - .80, .619, z + .212)
    mesh.disk("Flash", x + 1.37, y + .76, .25, z + .005, .049, ("flash", None))
    return Rect(base.left, base.bottom, x + 1.70, base.top)


def round_camera(mesh, box, z, profile):
    diameter = {"007": 5.82, "011": 5.41, "012": 5.15}[profile]
    x, y, r = 8, box.top - diameter / 2 - .48, diameter / 2
    base = centered(x, y, diameter, diameter)
    mesh.disk("Sculpted camera plinth", x, y, r, z - .017, .253, ("satin", 0),
              side=("polished", 0))
    if profile == "012":
        mesh.plate("Rounded-square star wheel", base.inset(.12), z + .230, z + .372, r * .68,
                   ("polished", 0), rear=("dark_metal", None))
        lenses = [(-.98, .88, .75, False), (.98, .88, .75, False), (0, -1.02, .87, True)]
        mesh.disk("Central flash", x, y + 1.47, .24, z + .374, .057, ("flash", None))
    else:
        mesh.disk("Diamond-cut camera surround", x, y, r - .09, z + .233, .137,
                  ("coated_ring", None))
        mesh.disk("Camera module cover glass", x, y, r - .25, z + .368, .062,
                  ("glass", None), side=("dark_metal", None))
        lenses = ([(-.98, .96, .85, False), (1.01, .96, .77, False), (0, -1.08, .95, True)]
                  if profile == "007" else [(-.95, .88, .68, False), (.95, .88, .71, False),
                                             (-.95, -.91, .71, True), (.95, -.91, .71, True)])
        mesh.disk("Flash", x - (0 if profile == "007" else 2.68), y + (2.05 if profile == "007" else 2.38),
                  .253, z + (.429 if profile == "007" else .01), .050, ("flash", None))
    for i, (dx, dy, radius, square) in enumerate(lenses):
        mesh.lens(f"Rear optic {i + 1}", x + dx, y + dy, radius,
                  z + (.370 if profile == "012" else .427), square=square)
    return Rect(base.left - .20, base.bottom, base.right, base.top) if profile == "011" else base


def flip_lenses(mesh, box, z, north):
    y = box.bottom + .97 if north else box.top - .97
    for i in range(2):
        mesh.lens(f"Flip camera {i + 1}", box.left + 1.10 + i * 1.56, y, .616, z, north=north)
    mesh.disk("Flip flash", box.left + 3.96, y, .245, z, .065, ("flash", None), north=north)


def outer_display(mesh, frame, rear, profile):
    glass = frame.inset(.104)
    if profile == "009_open":
        glass = Rect(glass.left, glass.bottom, glass.right, frame.top - 1.31)
    mesh.plate("Ceramic cover screen frame", frame, rear - .045, rear + .039, .50,
               ("dark_metal", None), rear=("glass", None))
    mesh.plate("External OLED glass", glass, rear + .034, rear + .052, .42,
               ("gasket", None), rear=("display", None))
    if profile == "008_open":
        x = (glass.left + glass.right) / 2
        island = centered(x, glass.top - .35, 1.04, .27)
        mesh.plate("Outer TrueDepth window", island, rear + .050, rear + .068, .132,
                   ("gasket", None), rear=("port", None))
        mesh.disk("Outer TrueDepth lens", x - .284, glass.top - .35,
                  .074, rear + .067, .009, ("optic", None))
    if profile == "010_open":
        mesh.disk("Cover selfie camera", (glass.left + glass.right) / 2, glass.top - .35,
                  .153, rear + .050, .022, ("optic", None), side=("gasket", None))


def port_details(mesh, box, front, rear, profile, cased=False):
    depth = rear - front
    mid = (front + rear) / 2
    split = profile in ("008", "009", "010")
    key_depth = mid - depth * (.19 if split else 0)
    y = box.top - 3.2
    if profile in ("001", "005", "008", "008_open", "013"):
        keys = ((1, "Power key", y - 1.84, y - .48),
                (-1, "Upper volume key", y - .18, y + .84),
                (-1, "Lower volume key", y - 1.52, y - .49))
    elif profile == "003":
        keys = ((1, "Power key", y - .43, y + .47), (1, "Volume rocker", y - 2.93, y - .94))
    elif profile == "016":
        keys = ((-1, "Power key", y - 2.31, y - 1.06),
                (1, "Upper volume key", y - 2.08, y - .97),
                (1, "Lower volume key", y - 3.48, y - 2.38))
    else:
        keys = ((1, "Volume rocker", y - .65, y + 1.13), (1, "Power key", y - 2.11, y - 1.14))
    for side, name, start, end in keys:
        if start < box.bottom + .8:
            continue
        x = box.right if side == 1 else box.left
        a, b = sorted((x - side * .054, x + side * (.086 if cased else .107)))
        tint = 2 if profile == "015" and name == "Power key" else 1 if cased else 0
        mesh.block(name, (a, start, key_depth - .12), (b, end, key_depth + .12), "key", tint)
    if profile in ("001", "005", "006", "011", "013"):
        y = box.top - (5.70 if profile in ("001", "005") else 1.97)
        x = box.right if profile in ("001", "005") else box.left
        a, b = sorted((x + (.075 if x > 8 else -.075), x + (-.034 if x > 8 else .034)))
        mesh.block("Camera control" if x > 8 else "Mute switch" if profile == "013" else "Action key",
                   (a, y - .52, key_depth - .094), (b, y + .52, key_depth + .094),
                   "gasket" if x > 8 else "polished", None if x > 8 else (1 if cased else 0))
    if profile == "016" and not cased:
        for side, x in (("west", box.left), ("east", box.right)):
            for antenna_y in (box.top - 1.52, box.bottom + 1.62):
                mesh.block("Antenna break", (x - .003, antenna_y - .04, front + .05),
                           (x + .003, antenna_y + .04, rear - .151), "dark_metal", sides=(side,))
    x = 8 if not profile.endswith("_open") or profile.startswith("009") else box.right - 2.65
    port_depth = front + depth * .245 if split else mid
    bottom = box.bottom
    sides = ("down",)
    mesh.block("USB-C shell", (x - .54, bottom - .027, port_depth - .161), (x + .54, bottom + .033, port_depth + .161),
               "dark_metal", sides=sides)
    mesh.block("USB-C opening", (x - .448, bottom - .034, port_depth - .104), (x + .448, bottom - .022, port_depth + .105),
               "port", sides=sides)
    mesh.block("USB-C tongue", (x - .323, bottom - .039, port_depth - .024), (x + .323, bottom - .031, port_depth + .024),
               "coated_ring", sides=sides)
    for offset in (-1.84, -1.55, -1.26, 1.08, 1.36, 1.64, 1.92):
        if box.left + .46 < x + offset < box.right - .46:
            mesh.block("Speaker opening", (x + offset - .059, bottom - .028, port_depth - .061),
                       (x + offset + .059, bottom + .021, port_depth + .061), "speaker", sides=sides)


def front_details(mesh, glass, front, profile):
    y = glass.top - .38
    if profile == "009":
        return
    if profile == "013":
        width, depth = 2.15, .41
        top = glass.top + .004
        cutout = Rect(8 - width / 2, top - depth, 8 + width / 2, top)
        mesh.plate("Top notch", cutout, front - .017, front + .002, .14,
                   ("gasket", None), front=("port", None))
        mesh.block("Notch connection to the bezel",
                   (cutout.left, top - .142, front - .020), (cutout.right, top, front + .002),
                   "port", sides=("north",))
        mesh.disk("Notch camera glass", 8 - width * .27, top - .205, .081, front - .020, .010,
                  ("optic", None), north=True)
    elif profile in ("001", "005", "008", "008_open"):
        x = (glass.left + glass.right) / 2 if profile == "008" else 8
        if profile == "008_open":
            x = (glass.left + 8) / 2
        width, height = 1.04, .27
        island = centered(x, y, width, height)
        mesh.plate("TrueDepth window", island, front - .017, front + .002, height * .48,
                   ("gasket", None), front=("port", None))
        mesh.disk("Selfie optic", x - width * .273, y, .072, front - .017, .010,
                  ("optic", None), north=True)
    else:
        x = glass.right - 1.73 if profile == "010_open" else 8
        mesh.disk("Selfie camera surround", x, y, .162, front + .002, .022, ("port", None), north=True)
        mesh.disk("Selfie camera glass", x, y, .104, front - .017, .011, ("optic", None), north=True)
    if profile in ("001", "005", "013"):
        earpiece = centered(8, glass.top + .049, .71, .052)
        mesh.plate("Earpiece mesh", earpiece, front - .006, front + .003, .023,
                   ("gasket", None), front=("speaker", None))


def melon_hardware(mesh, box, glass, front, rear, radius):
    rind = ("melon_side", 0)
    ends = ("melon_top", 0)
    gasket = ("gasket", None)
    pulp = ("satin", 2)
    mesh.plate("Striped rind frame", box, front + .082, rear - .088, radius, rind,
               front=rind, rear=ends, ends=ends)
    mesh.plate("Recessed back cover seal", box.inset(.048), rear - .089, rear - .041,
               radius - .044, gasket, rear=gasket)
    mesh.plate("Rind back cover", box.inset(.115), rear - .050, rear,
               radius - .108, ends, rear=rind)
    mesh.plate("Front glass frame", box.inset(.09), front + .013, front + .085,
               radius - .087, ends, front=ends)
    mesh.plate("Inset black bezel", box.inset(.20), front + .011, front + .044,
               radius - .157, gasket, front=gasket)
    mesh.plate("Laminated display", glass, front, front + .033, radius - .193,
               gasket, front=("display", None))
    x, y = box.left + 2.12, box.top - 1.52
    camera = centered(x, y, 3.06, 1.94)
    mesh.plate("Watermelon red camera trim", camera, rear - .006, rear + .125,
               .25, pulp, rear=pulp)
    mesh.plate("Camera window", camera.inset(.083), rear + .120, rear + .195,
               .185, gasket, rear=("glass", None))
    mesh.lens("Main camera", x - .64, y, .64, rear + .191)
    mesh.lens("Wide camera", x + .32, y, .36, rear + .191)
    mesh.disk("Flash", x + .98, y + .25, .18, rear + .192, .032, ("flash", None))
    mesh.disk("Rear microphone", x + .99, y - .27, .070, rear + .192, .017, ("port", None))
    front_details(mesh, glass, front, "015")
    earpiece = centered(8, glass.top + .16, 1.12, .077)
    mesh.plate("Earpiece mesh", earpiece, front + .006, front + .018, .035,
               gasket, front=("speaker", None))
    port_details(mesh, box, front, rear, "015")


def nothing_back(mesh, box, rear, radius):
    glass = box.inset(.091)
    mesh.plate("Pillowed rear glass over internal components", glass, rear - .173, rear, radius - .092,
               ("satin", 0), rear=("nothing_back", 0))
    mesh.block("Emissive Glyph light guides", (glass.left, glass.bottom, rear + .006),
               (glass.right, glass.top, rear + .012), "nothing_glyph", sides=("south",), light=15)

    def at(u, v):
        return (glass.left + (glass.right - glass.left) * u / 256,
                glass.top - (glass.top - glass.bottom) * v / 544)

    for name, v in (("Main", 40), ("Ultra-wide", 94)):
        x, y = at(42, v)
        mesh.disk(name + " camera seat", x, y, .786, rear - .002, .116, ("ceramic", 0))
        mesh.lens(name + " camera", x, y, .672, rear + .110)
    flash = centered(*at(100, 74), .35, .76)
    gasket = ("gasket", None)
    mesh.plate("Dual flash surround", flash, rear - .001, rear + .024,
               .17, gasket, rear=gasket)
    mesh.plate("Dual flash glass", flash.inset(.058), rear + .018, rear + .035,
               .11, gasket, rear=("flash", None))
    x, y = at(100, 47)
    mesh.disk("Microphone collar", x, y, .151, rear - .001, .026, ("satin", 0))
    mesh.disk("Rear microphone", x, y, .052, rear + .022, .007, ("port", None))


def hardware(mesh, profile, box, glass, front, rear, radius):
    if profile == "015":
        melon_hardware(mesh, box, glass, front, rear, radius)
        return None
    d = rear - front
    optics = None
    opened = profile.endswith("_open")
    book = profile[:3] in ("008", "010")
    flip = profile.startswith("009")
    split = book and not opened or flip and not opened
    frame = ("satin", 0)
    if split:
        mid = (front + rear) / 2
        mesh.plate("Front aluminium leaf", box, front + .04, mid - .029, radius, frame, front=frame)
        mesh.plate("Rear aluminium leaf", box, mid + .018, rear - .018, radius, frame, rear=frame)
        mesh.plate("Fold gasket", box.inset(.092), mid - .045, mid + .045, radius - .092,
                   ("gasket", None), front=("gasket", None), rear=("gasket", None))
        hinge = (Rect(box.left + .28, box.top - .58, box.right - .28, box.top + .029) if flip
                 else Rect(box.right - .45, box.bottom + .30, box.right + .044, box.top - .30))
        mesh.plate("Closed hinge cap", hinge, front + .083, rear - .072, .22,
                   ("polished", 0), front=("satin", 0), rear=("satin", 0))
    else:
        back_inset = .151 if profile == "016" else .022
        mesh.plate("Brushed chassis", box, front + min(.048, d * .1), rear - back_inset, radius, frame,
                   rear=("satin", 0), front=("gasket", None))
    mesh.plate("Glass surround", box.inset(.055), front + .014, front + .081,
               radius - .056, ("gasket", None), front=("gasket", None))
    # Keep the actual front display sprite for placement rules and the active screen renderer.
    mesh.plate("Laminated display", glass, front, front + .033, radius - .115,
               ("gasket", None), front=("display", None))
    if book and opened or flip and opened:
        if flip:
            panels = (Rect(box.left + .078, box.bottom + .085, box.right - .078, 7.92),
                      Rect(box.left + .078, 8.04, box.right - .078, box.top - .085))
            hinge = Rect(box.left + .10, 7.89, box.right - .10, 8.11)
        else:
            panels = (Rect(box.left + .08, box.bottom + .08, 7.947, box.top - .08),
                      Rect(8.053, box.bottom + .08, box.right - .08, box.top - .08))
            hinge = Rect(7.86, box.bottom + .024, 8.14, box.top - .024)
        mesh.plate("Reinforced open hinge", hinge, rear - .026, rear + .039, .10,
                   ("polished", 0), rear=("polished", 0))
        for i, panel in enumerate(panels):
            mesh.plate(f"Rear glass leaf {i + 1}", panel, rear - .047, rear, radius * .52,
                       ("satin", 0), rear=("frost", 0))
        if book:
            cover = Rect(8.22, box.bottom + .18, box.right - .17, box.top - .163)
            outer_display(mesh, cover, rear, profile)
    elif profile == "016":
        nothing_back(mesh, box, rear, radius)
    elif profile not in ("001", "005"):
        mesh.plate("Frosted back glass", box.inset(.091), rear - .054, rear,
                   radius - .092, ("satin", 0), rear=({"003": "polished", "006": "ceramic",
                                                      "011": "ceramic", "013": "ceramic"}.get(profile, "frost"), 0))
    else:
        inset = Rect(box.left + .14, box.bottom + .125, box.right - .14, box.top - 4.11)
        mesh.plate("Inset frosted rear glass", inset, rear - .043, rear + .008, radius - .13,
                   ("satin", 0), rear=("frost", 0))

    if profile in ("001", "005"):
        optics = iphones(mesh, box, rear, profile == "005")
    elif profile in ("007", "011", "012"):
        optics = round_camera(mesh, box, rear, profile)
    elif flip:
        if opened:
            cover = Rect(box.left + .28, box.top - 5.38, box.right - .28, box.top - .35)
            outer_display(mesh, cover, rear, profile)
            flip_lenses(mesh, box, rear + .038, False)
            optics = cover
        else:
            cover = Rect(box.left + .18, box.bottom + .20, box.right - .18, box.top - .23)
            mesh.plate("Cover glass surround", cover, front + .005, front + .036, .55,
                       ("dark_metal", None), front=("glass", None))
            flip_lenses(mesh, box, front + .009, True)
    elif profile != "016":
        optics = camera_bar(mesh, box, rear, profile)
    front_details(mesh, glass, front, profile)
    port_details(mesh, box, front, rear, profile)
    return optics


def case_shell(mesh, box, front, rear, radius, aperture, tint):
    outer = box.inset(-.141)
    outer_z = rear + .112
    lining = ("case", tint)
    # The upper opening exposes the camera deck. The rim carries through to the front of the handset.
    mesh.plate("Wraparound case bumper", outer, front - .019, outer_z, radius + .14, lining)
    camera_floor = aperture.bottom - .13 if aperture is not None else outer.top
    back = Rect(outer.left + .012, outer.bottom + .013, outer.right - .012, camera_floor)
    mesh.plate("Case back plate", back, rear - .050, outer_z, radius + .123, lining, front=lining, rear=lining)
    if aperture is not None and aperture.left - outer.left > .28:
        mesh.block("Left camera aperture wall", (outer.left + .028, camera_floor - .026, rear - .041),
                   (aperture.left - .105, min(aperture.top + .08, outer.top - radius * .64), outer_z),
                   "case", tint)
    if aperture is not None and outer.right - aperture.right > .34:
        mesh.block("Right camera aperture wall", (aperture.right + .11, camera_floor - .026, rear - .041),
                   (outer.right - .028, min(aperture.top + .08, outer.top - radius * .64), outer_z),
                   "case", tint)


def display_rect(profile, ratios):
    left, bottom, right, top = LEGACY_DISPLAYS.get(profile, (3.72, .20, 12.28, 15.80))
    sx, sy, _ = ratios
    return Rect(8 + (left - 8) * sx, 8 + (bottom - 8) * sy,
                8 + (right - 8) * sx, 8 + (top - 8) * sy)


def hand_fit(width, height):
    return min(1, 16 / max(height, width * 1.14))


def emitter(parts, profile):
    direction = "north" if profile == "009" else "south"
    flash = [part for part in parts if
             part["faces"].get(direction, {}).get("texture") in ("#flash", "#rounded_flash")]
    low = [min(part["from"][axis] for part in flash) for axis in range(3)]
    high = [max(part["to"][axis] for part in flash) for axis in range(3)]
    return coords([(low[0] + high[0]) / 2, (low[1] + high[1]) / 2,
                   low[2] if direction == "north" else high[2],
                   (high[0] - low[0]) / 2, (high[1] - low[1]) / 2]) + [direction == "north"]


def hand_transforms(display, fit):
    for side in ("left", "right"):
        third = display[f"thirdperson_{side}hand"]
        third["rotation"] = [5, 68, 0]
        third["scale"] = [round(.45 * fit, 5)] * 3
        first = display[f"firstperson_{side}hand"]
        first["scale"] = [round(.52 * fit, 5)] * 3


def write_model(path, parts, fit, template=None, *, melon=False):
    old = json.loads((path if template is None else template).read_bytes())
    display = old["display"]
    hand_transforms(display, fit)
    names = {face["texture"][1:] for part in parts for face in part["faces"].values()}
    textures = {"particle": ATLAS}
    for name in sorted(names):
        material = name.removeprefix("rounded_")
        textures[name] = "vaporworks:item/call_screen" if material == "display" else CUSTOM_TEXTURES.get(material, ATLAS)
    if melon:
        display["gui"]["rotation"] = [19, -25, -6]
        textures["particle"] = MELON_TEXTURES["melon_side"]
    model = {"textures": textures, "display": display, "elements": parts}
    path.write_bytes(encode_model(model))


def main():
    directory = ASSETS / "models/item"
    calibrations = {}
    for profile, (w, h, d, r) in DIMENSIONS.items():
        w, h, d, r = (dimension * MM for dimension in (w, h, d, r))
        ratios = tuple(round(axis / old, 6) for axis, old in zip((w, h, d), LEGACY_BOXES.get(profile, (9, 16.4, 2.2))))
        rear = 8 + (LEGACY_REAR.get(profile, 9.10) - 8) * ratios[2]
        front = rear - d
        box, glass = centered(8, 8, w, h), display_rect(profile, ratios)
        melon = profile == "015"
        glass_radius = r - .115
        if melon:
            glass = Rect(box.left + .33, box.bottom + .34, box.right - .33, box.top - .51)
            glass_radius = r - .193
        fit = hand_fit(w, h)
        model = f"handset_{profile}"
        mesh = Mesh()
        aperture = hardware(mesh, profile, box, glass, front, rear, r)
        custom = profile in ("015", "016")
        template = "handset_002"
        write_model(directory / f"{model}.json", mesh.parts, fit,
                    directory / f"{template}.json" if custom else None, melon=melon)
        if not profile.endswith("_open"):
            for tint, suffix in enumerate(("_case", "_cased")):
                case = Mesh()
                if custom:
                    case.plate("Open-back case bumper", box.inset(-.141), front + .028, rear - .037,
                               r + .141, ("case", tint))
                else:
                    case_shell(case, box, front, rear, r, aperture, tint)
                if tint == 1:
                    port_details(case, box.inset(-.141), front, rear, profile, cased=True)
                parts = mesh.parts + case.parts if tint == 1 else case.parts
                case_fit = fit if tint == 1 else hand_fit(w + .282, h + .282)
                write_model(directory / f"{model}{suffix}.json", parts, case_fit,
                            directory / f"{template}{suffix}.json" if custom else None, melon=melon)
        calibrations[model] = [*ratios, *coords([rear, front, fit, *glass.xy(), glass_radius]),
                               *emitter(mesh.parts, profile)]

    phone = CLIENT / "models/item/handset_014.json"
    old = json.loads(phone.read_bytes())
    hand_transforms(old["display"], 1)
    phone.write_bytes(encode_model(old))
    calibrations["handset_004"] = calibrations["handset_005"]
    lines = [f"  {json.dumps(key)}: {json.dumps(value)}" for key, value in sorted(calibrations.items())]
    (CLIENT / "phone_mesh_sizes.json").write_text("{\n" + ",\n".join(lines) + "\n}\n")
    atlas().save(ASSETS / "textures/item/handset_materials.png", optimize=True)
    back, glyph = nothing_textures()
    back.save(ASSETS / "textures/item/handset_nothing_back.png", optimize=True)
    glyph.save(ASSETS / "textures/item/handset_nothing_glyph.png", optimize=True)


if __name__ == "__main__":
    main()
