"""Match static DevShot views by camera pose, even if step numbers changed."""
import argparse
from pathlib import Path
import re
import shutil
import struct

from shot_check import inspect_logs


def views(folder):
    log = (folder / "run.log").read_text(encoding="utf-8", errors="replace")
    pose = dict(re.findall(r"devShot: step_(\d+) from \(([^)]+)\)", log))
    angles = {i: (float(yaw) % 360, float(pitch)) for i, yaw, pitch in
              re.findall(r"devShot: step_(\d+) yaw=(\S+) pitch=(\S+)", log)}
    saved = set(re.findall(r"devShot: step_(\d+) -> .*?bs2mc_step_\1\.png", log))
    found = {}
    for step, map_id, x, z in re.findall(
            r"devShot: action (\d+)/\d+ shot at tick \d+ map (\d+) cell (-?\d+),(-?\d+)", log):
        i = str(int(step) - 1)
        path = folder / f"bs2mc_step_{i}.png"
        if i not in saved or i not in pose or i not in angles:
            raise ValueError(f"{path}: missing camera or save record")
        with path.open("rb") as f:
            if f.read(16) != b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR":
                raise ValueError(f"{path}: invalid PNG")
            size = struct.unpack(">II", f.read(8))
            f.seek(-12, 2)
            if min(size) == 0 or f.read(12) != b"\0\0\0\0IEND\xaeB`\x82":
                raise ValueError(f"{path}: incomplete PNG")
        camera = tuple(float(n) for n in pose[i].split(","))
        key = (int(map_id), int(x), int(z), camera, angles[i], size)
        if key in found:
            raise ValueError(f"{path}: repeated view of {found[key]}")
        found[key] = path
    if not found:
        raise ValueError(f"{folder}: no static views")
    return found


def collect(before, after, out):
    if before.samefile(after) or (before / "run.log").samefile(after / "run.log"):
        raise ValueError("use two separate captures")
    left, right = views(before), views(after)
    if left.keys() != right.keys():
        for label, keys in [("before", left.keys() - right.keys()), ("after", right.keys() - left.keys())]:
            for key in sorted(keys):
                print(f"{label} only: {key}")
        raise ValueError("unmatched views, check camera positions and window size")
    if any(left[key].samefile(right[key]) for key in left):
        raise ValueError("the pair points to a single screenshot")
    out.mkdir(parents=True, exist_ok=False)
    for index, key in enumerate(left, 1):
        stem = f"{index:02}-Map{key[0]:03}-{key[1]}-{key[2]}"
        for label, files in [("before", left), ("after", right)]:
            shutil.copyfile(files[key], out / f"{stem}-{label}.png")
        print(f"{stem}: {left[key].stem} / {right[key].stem}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("before", "after", "out"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    try:
        if inspect_logs([args.before / "run.log", args.after / "run.log"]):
            parser.error("check both runs")
        collect(args.before, args.after, args.out)
    except (ValueError, OSError, struct.error) as error:
        parser.error(str(error))
