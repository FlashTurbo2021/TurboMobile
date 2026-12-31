"""Keep the authored vessel materials in a single atlas for Minecraft 26.3."""

import json


def fix_vessel_materials(assets, finish_texture):
    if finish_texture is None:
        return
    root = "assets/vaporworks/"
    changed = False
    for number in range(1, 4):
        for state in ("empty", "empty_lit", "filled", "filled_lit"):
            path = root + f"models/block/vessel_{number:03}_{state}.json"
            if path not in assets:
                continue
            model = json.loads(assets[path])
            textures = model.get("textures", {})
            body = textures.get("body")
            if (textures.get("finish") != "vaporworks:item/device_finish"
                    or not isinstance(body, str) or not body.startswith("vaporworks:block/")):
                continue
            textures["finish"] = "vaporworks:block/device_finish"
            assets[path] = (json.dumps(model, ensure_ascii=False, indent=2) + "\n").encode()
            changed = True
    if changed:
        assets[root + "textures/block/device_finish.png"] = finish_texture
