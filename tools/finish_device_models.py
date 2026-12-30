#!/usr/bin/env python3
"""Finish the existing item meshes and generate their shared material atlas."""

import json
import math
import re
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/vaporworks"
CLIENT = ROOT / "src/client263/resources/assets/vaporworks"
ATLAS = "vaporworks:item/device_finish"
MATERIALS = (
    "alloy", "glass", "rubber", "bezel", "steel", "optic", "flash", "light",
    "gasket", "pearl", "vent", "display", "hardened", "matte", "fastener", "ceramic",
)
FACES = ("north", "south", "west", "east", "up", "down")
def make_atlas():
    """Each tile is 64px square with its edge color extended past the UV inset."""
    image = Image.new("RGB", (256, 256))
    for index, material in enumerate(MATERIALS):
        for row in range(64):
            for col in range(64):
                x = min(1, max(0, (col - 3) / 57))
                y = min(1, max(0, (row - 3) / 57))
                image.putpixel(((index % 4) * 64 + col, (index // 4) * 64 + row),
                               material_color(material, x, y))
    return image


def material_color(material, x, y):
    edge = min(x, 1 - x, y, 1 - y)
    rim = max(0, 1 - edge * 13)
    reflection = max(0, 1 - abs(x * .54 + y * .46 - .35) * 2.8)
    radial = math.hypot((x - .5) * 2, (y - .5) * 2)
    if material == "optic":
        glint = math.exp(-((x - .31) ** 2 + (y - .3) ** 2) * 74)
        ring = max(0, 1 - abs(radial - .7) * 15)
        value = 14 + 31 * ring + 48 * glint + 12 * (1 - y)
        return rgb(value * .73, value, value * 1.34)
    if material == "flash":
        value = 184 + 65 * max(0, 1 - radial)
        return rgb(value, value * .96, value * .79)
    if material == "light":
        value = 190 + 62 * max(0, 1 - radial)
        return rgb(value * .35, value, value * .89)
    if material == "display":
        value = 25 + 25 * reflection
        return rgb(value * .68, value, value * 1.22)
    if material == "fastener":
        value = 96 if abs(x - .5) + abs(y - .5) * .19 < .086 else 179 + 42 * reflection
        return rgb(value, value, value * 1.025)
    value = {
        "alloy": 177 + 49 * reflection + 19 * rim,
        "glass": 169 + 70 * reflection + 8 * (1 - y),
        "rubber": 129 + 36 * reflection + 14 * rim,
        "bezel": 26 + 24 * rim + 7 * reflection,
        "steel": 126 + 86 * reflection + 21 * rim,
        "gasket": 21 + 10 * reflection,
        "pearl": 184 + 49 * reflection + 10 * (1 - y),
        "vent": 11 + 12 * rim,
        "hardened": 67 + 63 * reflection + 21 * rim,
        "matte": 61 + 39 * reflection + 4 * math.sin(y * 41) * math.sin(x * 51),
        "ceramic": 190 + 43 * reflection + 9 * rim,
    }[material]
    return rgb(value, value, value)


def rgb(*channels):
    return tuple(round(max(0, min(255, channel))) for channel in channels)


def uv(material):
    i = MATERIALS.index(material)
    x, y = 4 * (i % 4), 4 * (i // 4)
    return [x + .1875, y + .1875, x + 3.8125, y + 3.8125]


def material_face(material, tint=None, coords=None):
    face = {"texture": "#finish", "uv": uv(material) if coords is None else coords}
    if tint is not None:
        face["tintindex"] = tint
    return face


def part(name, lower, upper, material, tint=None, faces=FACES):
    return {"name": name, "from": coords(lower), "to": coords(upper),
            "faces": {side: material_face(material, tint) for side in faces}}


def coords(values):
    return [round(v, 5) for v in values]


def project_uv(rect, u0, v0, u1, v1, bounds):
    a0, b0, a1, b1 = bounds
    u, v, uu, vv = rect
    return coords([u + (uu-u) * (u0-a0) / (a1-a0),
                   v + (vv-v) * (b1-v0) / (b1-b0),
                   u + (uu-u) * (u1-a0) / (a1-a0),
                   v + (vv-v) * (b1-v1) / (b1-b0)])


def rounded_sections(x0, y0, x1, y1, radius, steps):
    """Y slices of a rounded XY silhouette, tight enough for optics."""
    radius = min(radius, (x1 - x0) / 2, (y1 - y0) / 2)
    step = radius / steps
    for i in range(steps):
        inset = radius - math.sqrt(radius ** 2 - (radius - (i + .5) * step) ** 2)
        yield x0 + inset, y0 + i * step, x1 - inset, y0 + (i + 1) * step
    if y0 + radius < y1 - radius:
        yield x0, y0 + radius, x1, y1 - radius
    for i in range(steps):
        inset = radius - math.sqrt(radius ** 2 - ((i + .5) * step) ** 2)
        yield x0 + inset, y1 - radius + i * step, x1 - inset, y1 - radius + (i + 1) * step


def plate(name, lower, upper, radius, material, tint=None, outward="south", steps=5, trim=None):
    """Layered rounded plates share one UV projection across the whole face."""
    x0, y0, z0 = lower
    x1, y1, z1 = upper
    bounds = (x0, y0, x1, y1)
    slices = list(rounded_sections(*bounds, radius, steps))
    for i, (x, y, xx, yy) in enumerate(slices):
        exterior = [outward, "west", "east"]
        if i <= len(slices) // 2:
            exterior.append("down")
        if i >= len(slices) // 2:
            exterior.append("up")
        element = part(name, (x, y, z0), (xx, yy, z1), trim or material, tint, exterior)
        element["faces"][outward] = material_face(material, tint,
            project_uv(uv(material), x, yy, xx, y, bounds))
        yield element


def apply_material(element, material, directions=FACES, tint=None, bounds=None):
    for side in directions:
        original = element["faces"].get(side)
        if original is None:
            continue
        art = None
        if bounds is not None and side in ("south", "north"):
            x, y, _ = element["from"]
            xx, yy, _ = element["to"]
            art = project_uv(uv(material), x, yy, xx, y, bounds)
        element["faces"][side] = material_face(material, original.get("tintindex", tint), art)


def handheld(model, fraction, translation=None):
    for name in ("thirdperson_righthand", "thirdperson_lefthand"):
        pose = model.get("display", {}).get(name)
        if pose is not None:
            pose["scale"] = [fraction] * 3
            if translation is not None:
                pose["translation"] = translation


def bevel_slices(name, original, bevel, cap_material):
    """Round the XZ footprint while preserving the original face artwork."""
    x0, y0, z0 = original["from"]
    x1, y1, z1 = original["to"]
    bounds = x0, z0, x1, z1
    slices = list(rounded_sections(*bounds, bevel, 4))
    for i, (x, z, xx, zz) in enumerate(slices):
        faces = {}
        for direction in ("west", "east", "up", "down"):
            if direction in original["faces"]:
                faces[direction] = dict(original["faces"][direction])
                if direction in ("up", "down"):
                    full = faces[direction].get("uv", [0, 0, 16, 16])
                    faces[direction]["uv"] = project_uv(full, x, zz, xx, z, bounds)
        if i <= len(slices) // 2 and "north" in original["faces"]:
            faces["north"] = dict(original["faces"]["north"]) if i == 0 else material_face(cap_material)
        if i >= len(slices) // 2 and "south" in original["faces"]:
            faces["south"] = dict(original["faces"]["south"]) if i == len(slices)-1 else material_face(cap_material)
        if i in (0, len(slices)-1):
            for face in ("north", "south"):
                if face not in faces:
                    continue
                full = faces[face].get("uv", [0, 0, 16, 16])
                width = x1 - x0
                start = (x - x0) / width
                end = (xx - x0) / width
                if face == "north":
                    start, end = 1 - end, 1 - start
                faces[face]["uv"] = coords([
                    full[0] + (full[2]-full[0])*start, full[1],
                    full[0] + (full[2]-full[0])*end, full[3],
                ])
        yield dict(original, name=name, **{"from": coords((x, y0, z)), "to": coords((xx, y1, zz)), "faces": faces})


def emitter(model):
    body, *details = model["elements"]
    x0, y0, z0 = body["from"]
    x1, y1, z1 = body["to"]
    width, length, depth = x1 - x0, y1 - y0, z1 - z0
    handheld(model, .31)
    bevel = min(width * .085, depth * .18)
    chassis = list(bevel_slices("Radiused chassis", body, bevel, "hardened"))
    retained = []
    for element in details:
        name = element.get("name", "").lower()
        if re.search(r"logo|printed|brand|flavor|window|led|light|art|numeric|tank", name):
            retained.append(element)
        elif re.search(r"mouthpiece|slit|usb|socket|vent|\bblack\b.*display", name):
            apply_material(element, "vent" if re.search(r"slit|usb|socket|vent", name) else "bezel")
            retained.append(element)
        elif re.search(r"button|\bcap\b|rim|connector|shoulder|fine steel rib", name):
            apply_material(element, "steel")
            retained.append(element)
        else:
            retained.append(element)
    for edge in (y0 + length * .055, y1 - length * .055):
        trim = part("Inset chassis seam", (x0 + bevel * .4, edge, z0-.022),
                    (x1 - bevel * .4, edge + .075, z1+.022), "gasket")
        chassis.extend(bevel_slices("Satin gasket seam", trim, bevel * .8, "hardened"))
    # Flush end detailing leaves the animated pivot and grip at their original coordinates.
    for portion in (.23, .79):
        x = x0 + width * portion
        retained.append(part("Recessed end fastener", (x-.13, y0-.035, z0+depth*.46),
                             (x+.13, y0+.01, z0+depth*.54), "fastener", faces=("down",)))
    model["elements"] = chassis + retained


def power_bank(model, pro):
    body = model["elements"][0]
    x0, y0, z0 = body["from"]
    x1, y1, z1 = body["to"]
    mid = (x0 + x1) / 2
    handheld(model, .44, [0, 2, .5])
    elements = list(bevel_slices("Beveled battery enclosure", body, .50, "matte"))
    elements.extend(plate("Glass charge meter", (mid-1.42, y1-1.82, z0-.09),
                          (mid+1.42, y1-.81, z0+.04), .28, "display", outward="north"))
    for i in range(4):
        x = mid - .86 + i * .57
        elements.append(part("Recessed charge LED", (x-.095, y1-1.43, z0-.111),
                             (x+.095, y1-1.24, z0-.095), "light", faces=("north",)))
    for offset in ((-1.23, 1.23) if pro else (0,)):
        x = mid + offset
        z = (z0 + z1) / 2
        elements.extend([
            part("Polished socket rim", (x-.68, y1-.035, z-.29), (x+.68, y1+.02, z+.29), "steel"),
            part("Recessed socket", (x-.53, y1+.018, z-.17), (x+.53, y1+.039, z+.17), "vent"),
        ])
    model["elements"] = elements


def boombox(model):
    handheld(model, .58)
    # The original grille has independent controls and an inset cassette cavity.
    for x in (2.18, 13.82):
        for y in (3.42, 8.74):
            model["elements"].extend(plate("Recessed chassis screw", (x-.16, y-.16, 4.44),
                                            (x+.16, y+.16, 4.51), .16, "fastener", outward="north", steps=3))
    model["elements"].append(part("Cassette door satin bezel", (5.37, 3.38, 4.31),
                                  (10.63, 3.54, 4.49), "steel"))


def tube(model):
    handheld(model, .29)
    model["elements"] = [
        finished
        for element in model["elements"]
        for finished in bevel_slices("Radiused fitting", element, .22, "hardened")
    ]


def portable_pose(rotation, translation, scale):
    return {"rotation": rotation, "translation": translation, "scale": [scale] * 3}


def portable(model, path):
    laptop = "laptop" in path.stem
    antique = path.stem.startswith("old_")
    art = model.get("textures", {}).get("screen")
    if "parent" in model:
        del model["parent"]
    model["display"] = {
        "gui": portable_pose([32, 155, 0] if laptop else [12, 168, 0], [0, 0, 0], .81),
        "ground": portable_pose([0, 0, 0], [0, 3, 0], .49),
        "fixed": portable_pose([0, 180, 0], [0, 0, 0], .84),
    }
    for arm in ("righthand", "lefthand"):
        model["display"]["firstperson_" + arm] = portable_pose([10, 161, 11], [0, 2, 0], .67)
        model["display"]["thirdperson_" + arm] = portable_pose([5, 151, 12], [0, 3, 0], .43 if laptop else .40)
    if not laptop:
        bevel = .48 + int(path.stem[13]) * .072
        layers = [
            ("Tablet unibody", (1.18, 3.40, 7.30), (14.82, 12.60, 8.00), "alloy", 0, "south"),
            ("Rear panel", (1.29, 3.50, 7.99), (14.71, 12.50, 8.11), "pearl", 0, "south"),
            ("Laminated display bezel", (1.26, 3.48, 7.18), (14.74, 12.52, 7.33), "bezel", None, "north"),
            ("Recessed display", (1.63, 3.85, 7.14), (14.37, 12.07, 7.20), "display", None, "north"),
        ]
        model["elements"] = [element for name, lower, upper, material, tint, outward in layers
                             for element in plate(name, lower, upper, bevel, material, tint, outward)]
        if art:
            model["elements"].append({
                "name": "Author display artwork", "from": [1.73, 3.96, 7.125], "to": [14.27, 11.96, 7.15],
                "faces": {"north": {"texture": "#screen", "uv": [0, 0, 16, 16]}},
            })
        model["elements"].extend(plate("Rear camera ring", (2.02, 10.91, 8.10), (2.87, 11.76, 8.23), .425, "steel"))
        model["elements"].extend(plate("Rear camera glass", (2.17, 11.06, 8.225), (2.72, 11.61, 8.26), .275, "optic"))
        model["elements"].extend([
            part("Edge keys", (9.94, 12.58, 7.54), (11.48, 12.74, 7.83), "steel"),
            part("Charging port", (14.80, 7.39, 7.51), (14.85, 8.61, 7.82), "vent"),
            part("Microphone", (7.92, 12.18, 7.127), (8.08, 12.34, 7.19), "optic"),
        ])
    else:
        keyboard_top = 2.0 if antique else 1.49
        deck = part("Notebook lower chassis", (1.0, .54, 2.35), (15.0, keyboard_top, 12.95), "alloy", 0)
        model["elements"] = list(bevel_slices("Beveled notebook deck", deck, .56, "hardened"))
        model["elements"].extend([
            part("Hinge barrel", (1.46, keyboard_top-.17, 12.42), (14.54, keyboard_top+.45, 13.01), "hardened"),
            part("Keyboard well", (2.07, keyboard_top-.03, 6.36), (13.93, keyboard_top+.07, 11.67), "gasket"),
            part("Glass trackpad", (5.76, keyboard_top-.02, 2.88), (10.24, keyboard_top+.05, 5.63), "bezel"),
        ])
        for row in range(4):
            for col in range(12):
                x, z = 2.29 + col * .95, 6.61 + row * 1.19
                model["elements"].append(part("Keyboard key", (x, keyboard_top+.05, z),
                                              (x+.77, keyboard_top+.17, z+.94), "matte"))
        for end in (4.38, 6.01, 7.38):
            model["elements"].append(part("Side port", (.97, keyboard_top-.62, end),
                                          (1.01, keyboard_top-.26, end+.76), "vent"))
        base, lid = keyboard_top+.18, 11.64 if antique else 12.46
        panels = [
            ("Rear lid", (1.02, base, 12.84), (14.98, lid, 13.66 if antique else 13.43), "alloy", 0, "south"),
            ("Screen surround", (1.09, base, 12.68), (14.91, lid-.04, 12.88), "bezel", None, "north"),
            ("Notebook display", (1.61, base+.62, 12.64), (14.39, lid-.51, 12.72), "display", None, "north"),
        ]
        parts = [element for name, lower, upper, material, tint, outward in panels
                 for element in plate(name, lower, upper, .55, material, tint, outward)]
        if "0" in model.get("textures", {}):
            parts.append({
                "name": "Author display artwork", "from": [1.69, base+.73, 12.624], "to": [14.31, lid-.61, 12.67],
                "faces": {"north": {"texture": "#0", "uv": [0, 0, 7, 5]}},
            })
        parts.append(part("Webcam aperture", (7.88, lid-.35, 12.65), (8.12, lid-.15, 12.72), "optic"))
        for element in parts:
            element["rotation"] = {"angle": 22.5, "axis": "x", "origin": [8, base, 12.84]}
        model["elements"].extend(parts)
    model["textures"].pop("layer0", None)
    model["textures"].setdefault("particle", ATLAS)


def vessel(model):
    handheld(model, .32)
    base = model["elements"][0]
    x0, y0, z0 = base["from"]
    x1, y1, z1 = base["to"]
    model["elements"][0:1] = bevel_slices("Faceted glass body", base, .47, "glass")
    for y in (y0 + .09, y1 - .34):
        foot = part("Metal footing", (x0-.12, y, z0-.12), (x1+.12, y+.22, z1+.12), "steel")
        model["elements"].extend(bevel_slices("Beveled metal footing", foot, .52, "hardened"))
    for element in model["elements"]:
        if set(face["texture"] for face in element["faces"].values()) == {"#body"}:
            start, end = element["from"], element["to"]
            if end[1] - start[1] < .18 and start[1] > 3:
                apply_material(element, "steel")


def handheld_detail(model, name):
    source = model["elements"]
    if name.startswith(("visual_token_", "effect_stick_")):
        handheld(model, .30)
        model["elements"] = [
            detail for element in source for detail in bevel_slices(
                element.get("name", "Rounded body"), element,
                min(.65, (element["to"][2] - element["from"][2]) * .20), "hardened")
        ]
    elif name == "outlets":
        model["elements"][0:1] = bevel_slices("Rounded outlet housing", source[0], .62, "hardened")
        for element in source:
            label = element.get("name", "")
            if label.startswith("socket "):
                apply_material(element, "vent" if "hole" in label else "steel")
    elif name == "thelyphon":
        model["elements"][0:2] = [
            detail for element in source[:2] for detail in bevel_slices(
                element.get("name", "Carapace"), element, .65, "matte")
        ]
    elif name == "shashlik":
        model["elements"] = [part for element in source for part in bevel_slices(
            element.get("name", "Roasted piece"), element,
            min(.32, (element["to"][2] - element["from"][2]) * .19), "matte")
        ]


def finish_model(model, path):
    if "finish" in model.get("textures", {}):
        return False
    if path.parent.name == "portable":
        portable(model, path)
    elif not model.get("elements"):
        return False
    elif re.fullmatch(r"emitter_\d{3}", path.stem):
        emitter(model)
    elif path.stem in ("powerbank", "powerbank_pro"):
        power_bank(model, path.stem.endswith("_pro"))
    elif path.stem.startswith("boombox_"):
        boombox(model)
    elif path.stem == "tube_001":
        tube(model)
    elif path.parent.name == "block" and re.fullmatch(r"vessel_00[1-3]_(?:filled|empty)(?:_lit)?", path.stem):
        vessel(model)
    elif re.fullmatch(r"visual_token_\d{3}|effect_stick_\d{3}|outlets|thelyphon|shashlik", path.stem):
        handheld_detail(model, path.stem)
    else:
        return False
    model.setdefault("textures", {})["finish"] = ATLAS
    return True


def encode_model(model):
    entries = []
    for key, value in model.items():
        data = "\n".join("    " + json.dumps(element, ensure_ascii=False, separators=(",", ":"))
                         + ("," if i + 1 < len(value) else "")
                         for i, element in enumerate(value)) if key == "elements" else None
        if data is None:
            encoded = json.dumps(value, ensure_ascii=False, indent=2).replace("\n", "\n  ")
        else:
            encoded = "[\n" + data + "\n  ]"
        entries.append(f"  {json.dumps(key)}: {encoded}")
    return ("{\n" + ",\n".join(entries) + "\n}\n").encode()


def portable_tints():
    colors = [0x8197BB, 0xD18B66, 0x79A99C, 0xBC6576, 0xA194C1]
    for path in sorted((CLIENT / "items").glob("portable_*.json")):
        definition = json.loads(path.read_bytes())
        series = re.search(r"series([1-5])", path.stem)
        color = colors[int(series.group(1))-1] if series else 0xAAA9A8 if "old" in path.stem else 0x889CB3
        root = definition["model"]
        refs = [root] if root["type"] == "minecraft:model" else [entry["model"] for entry in root["cases"]] + [root["fallback"]]
        for ref in refs:
            ref["tints"] = [{"type": "minecraft:constant", "value": color}]
        path.write_text(json.dumps(definition, ensure_ascii=False, indent=2) + "\n")


def main():
    updated = 0
    paths = sorted(list((ASSETS / "models/item").glob("*.json"))
                   + list((ASSETS / "models/block").glob("vessel_*.json"))
                   + list((CLIENT / "models/item/portable").glob("*.json")))
    for path in paths:
        model = json.loads(path.read_bytes())
        if finish_model(model, path):
            path.write_bytes(encode_model(model))
            updated += 1
    portable_tints()
    image_path = ASSETS / "textures/item/device_finish.png"
    make_atlas().save(image_path, optimize=True)
    print(f"Finished {updated} meshes; wrote {image_path.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
