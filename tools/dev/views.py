"""One Linux DevShot run for several repeatable eye-level and overhead views."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess

from shot_pairs import views

ROOT = Path(__file__).resolve().parents[2]


def plan(points):
    steps = ["hud off"]
    expected = {}
    last = None
    previous_map = None
    for point in points:
        fields = [int(x) for x in point.split(",")]
        if len(fields) not in (5, 6):
            raise ValueError("use MAP,X,Y,YAW,PITCH[,HEIGHT]")
        m, x, y, yaw, pitch = fields[:5]
        height = fields[5] if len(fields) == 6 else 0
        if not (1 <= m <= 410 and x >= 0 and y >= 0 and -90 <= pitch <= 90 and 0 <= height <= 256):
            raise ValueError(f"invalid view {point}")
        cell = f"{m} {x} {y}"
        # Re-entering the current cell can satisfy "cell" before the teleport packet,
        # resetting the camera after "look". Move vertically from the previous pose instead.
        new_cell = last is None or last[0] != cell
        if new_cell:
            steps += [f"cmd bs2 enter {cell}", f"cell {cell}"]
        steps.append(f"look {yaw} {pitch}")
        if new_cell:
            steps += ["wait 116" if previous_map != m else "wait 48", "terrain"]
        start_height = 0 if new_cell else last[1]
        if start_height != height:
            steps += [f"cmd tp @s ~ ~{height-start_height} ~ {yaw} {pitch}", "wait 40"]
        if not height and not new_cell:
            steps.append("terrain")
        previous_map = m
        last = (cell, height)
        steps += ["wait 16"]
        key = (m, x, y, yaw % 360, pitch, height)
        if key in expected.values():
            raise ValueError(f"duplicate view {point}")
        expected[len(steps)] = key
        steps.append("shot")
    return ";".join(steps + ["stop"]), expected


def capture(folder, points, maps, survey=False):
    import fcntl
    script, expected = plan(points)
    run = ROOT / "mod" / "run"
    run.mkdir(exist_ok=True)
    folder.mkdir(parents=True, exist_ok=False)
    (folder / "views.txt").write_text("\n".join(points) + "\n")
    with (run / ".views.lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        args = ["tools/dev/shot.sh", "new", "--max-workers=2", "-PshotSize=1152x648",
                "-PshotCmd=gamemode spectator", f"-PshotSideTick={600+550*len(points)}",
                f"-Pbs2MapsDir={maps}", f"-PshotPlay={script}"]
        if survey:
            args.append("-PshotSurvey=true")
        env = dict(os.environ, SHOT_LOG=str(folder / "run.log"))
        marker = folder / "start"
        marker.touch()
        subprocess.run(args, cwd=ROOT, env=env, check=True)
        for step in expected:
            path = run / "screenshots" / f"bs2mc_step_{step}.png"
            if path.stat().st_mtime_ns < marker.stat().st_mtime_ns:
                raise ValueError(f"stale frame {path}")
            shutil.copyfile(path, folder / path.name)
    actual = views(folder)
    if len(actual) != len(expected):
        raise ValueError("missing views")
    for (m, x, y, _, angles, _), path in actual.items():
        target = expected[int(path.stem.split("_")[-1])]
        if (m, x, y, *angles) != target[:5]:
            raise ValueError(f"{path}: wrong cell or angles for {target}")
    print(f"{len(actual)} views · {folder}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, fromfile_prefix_chars="@")
    parser.add_argument("folder", type=Path)
    parser.add_argument("points", nargs="+", metavar="MAP,X,Y,YAW,PITCH[,HEIGHT]")
    parser.add_argument("--maps", type=Path, default=ROOT / "out" / "maps")
    parser.add_argument("--survey", action="store_true", help="clear distance haze in vertical overhead views")
    args = parser.parse_args()
    try:
        capture(args.folder.resolve(), args.points, args.maps.resolve(), args.survey)
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"{error}\n")
