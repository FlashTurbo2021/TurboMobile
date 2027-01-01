"""Verify that a release JAR contains the prepared Fox Mobile client for its target."""

import argparse
import io
import json
from pathlib import Path
from zipfile import ZipFile


def check(path: Path, target: str) -> None:
    nested = "META-INF/jars/svc-fox-mobile.jar"
    expected_minecraft = "~26.3" if target == "26.3" else ">=26.4 <=26.4.1"
    with ZipFile(path) as mod:
        metadata = json.loads(mod.read("fabric.mod.json"))
        if [entry for entry in metadata["jars"] if entry["file"] == nested] != [{"file": nested}]:
            raise SystemExit(f"{path.name} must declare exactly one embedded Fox Mobile")
        with ZipFile(io.BytesIO(mod.read(nested))) as fox:
            metadata = json.loads(fox.read("fabric.mod.json"))
            if (
                fox.testzip() is not None
                or "LICENSE_svc-fox-mobile" not in fox.namelist()
                or metadata["id"] != "svc-fox-mobile"
                or metadata["version"] != "1.7.9"
                or metadata["depends"]["minecraft"] != expected_minecraft
                or "voicechat" in metadata["depends"]
                or "voicechat" not in metadata["suggests"]
            ):
                raise SystemExit(f"{path.name} has an incompatible Fox Mobile bundle for {target}")
    print(f"PASS {path.name}: embedded Fox Mobile 1.7.9 for Minecraft {target}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=("26.3", "26.4", "26.4.1"))
    parser.add_argument("jars", type=Path, nargs="+")
    args = parser.parse_args()
    for jar in args.jars:
        check(jar, args.target)
