"""Check DevShot arguments before staging a world, or inspect completed Gradle logs."""
import hashlib
import os
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
MOVES = {"guard", "walk", "back", "left", "right"}
BARE = {"terrain", "reloadpack", "sneak", "stand", "strike", "evade", "hero", "skills", "close", "confirm", "talk", "prompt", "shot", "stop"}


def properties(options):
    result = {}
    args = iter(options)
    for arg in args:
        if arg in ("-P", "--project-prop"):
            arg = "-P" + next(args, "")
        if arg.startswith("--project-prop="):
            arg = "-P" + arg.split("=", 1)[1]
        if arg.startswith("-P"):
            name, _, value = arg[2:].partition("=")
            if name.startswith("shot") or name == "bs2MapsDir":
                if name in result or name == "shotMap":
                    raise ValueError(f"duplicate -P{name}")
                result[name] = value
    build = ROOT / "mod/build.gradle"
    if build.is_file():
        supported = set(re.findall(r"'(shot\w+)'", build.read_text(encoding="utf-8")))
        for key in result:
            if key.startswith("shot") and key not in supported:
                raise ValueError(f"unknown Gradle property -P{key}")
    return result


def number(text, minimum=1):
    if re.fullmatch(r"[+-]?[0-9]+", text) and minimum <= int(text) <= 2147483647:
        return int(text)
    raise ValueError(f"expected integer >= {minimum}, got {text!r}")


def check_command(command, maps):
    fields = command.split()
    if len(fields) < 2 or fields[0] != "bs2":
        return
    if fields[1] in {"enemy", "enemies", "anim", "tune", "build", "reload", "eventcheck", "rubycheck", "effect"}:
        raise ValueError(f"moved command: use bs2 dev {fields[1]}")
    if fields[1:3] == ["dev", "skill"]:
        raise ValueError("use bs2 skill instead of bs2 dev skill")
    if fields[1] == "enter":
        if len(fields) not in {3, 5}:
            raise ValueError("expected bs2 enter MAP [X Y]")
        map_id = number(fields[2])
        if map_id > 999 or any(number(field, 0) > 999 for field in fields[3:]):
            raise ValueError("expected bs2 enter MAP [X Y], MAP 1..999 and X Y 0..999")
        maps.add(map_id)


def check_step(step, maps):
    verb, _, value = step.partition(" ")
    value = value.lstrip(" ")
    if verb in BARE:
        if value:
            raise ValueError("unexpected argument")
    elif not value:
        raise ValueError("unknown or incomplete action")
    elif verb == "dash":
        return number(value, 1)
    elif verb in MOVES:
        return max(1, number(value, 0))  # The key is released on a later tick.
    elif verb == "wait":
        return number(value, 0)
    elif verb in {"walkprompt", "portrait", "windup", "duel", "count", "reply"}:
        number(value, -2147483648 if verb == "reply" else 1)
    elif verb in {"enemy", "enemies"}:
        ids = [number(token) for token in value.split(",")]
        if len(set(ids)) != len(ids):
            raise ValueError("duplicate enemy id")
    elif verb in {"map", "cell", "walkto"}:
        fields = value.split()
        if len(fields) != (1 if verb == "map" else 3):
            raise ValueError("expected map ID, cell ID X Y or walkto ID X Y")
        maps.add(number(fields[0]))
        for field in fields[1:]:
            number(field, 0 if verb == "walkto" else -2147483648)
    elif verb in {"drag", "bar"}:
        fields = value.split() if verb == "drag" else value.split(",")
        if len(fields) != (4 if verb == "drag" else 9):
            raise ValueError("expected four coordinates or nine hotbar bindings")
        for field in fields:
            number(field, 0)
    elif verb == "look":
        x, y = value.split()
        float(x), float(y)
    elif verb == "pick":
        number(re.sub(r"^(item|spirit) +", "", value), 0)
    elif verb == "camera":
        if value not in {"first", "back"}:
            raise ValueError("unknown camera")
    elif verb == "hud":
        if value not in {"on", "off"}:
            raise ValueError("unknown HUD action")
    elif verb == "ring":
        if value not in {"on", "off", "next", "prev"}:
            raise ValueError("unknown ring action")
    elif verb == "travel":
        if value not in {"up", "down", "go", "cancel"}:
            raise ValueError("unknown travel key")
    elif verb == "cmd":
        check_command(value, maps)
    elif verb not in {"menu", "key", "name"}:
        raise ValueError("unknown action")
    return 0


def preflight(start, *options):
    props = properties(options)
    maps = set()
    if start not in {"new", "-1", "0"}:
        if start.startswith("0"):
            raise ValueError("use a decimal map id without leading zeros")
        maps.add(number(start))
    if "shotAt" in props:
        at = props["shotAt"]
        if at.startswith("cell:"):
            x, y = at[5:].split(",")
            number(x, 0)
            number(y, 0)
        else:
            x, y, z = at.split(",")
            float(x), float(y), float(z)
    if "shotSize" in props and not re.fullmatch(r"[1-9][0-9]*x[1-9][0-9]*", props["shotSize"]):
        raise ValueError("expected -PshotSize=WIDTHxHEIGHT")
    for key in ("shotSideTick", "shotCmdTick"):
        if key in props and not re.fullmatch(r"[1-9][0-9]*", props[key]):
            raise ValueError(f"expected a positive decimal -P{key} without leading zeros")
    deadline = max(230, number(props.get("shotSideTick", "200")) + 30)
    if props.get("shotCmd") and number(props.get("shotCmdTick", "2")) > deadline:
        raise ValueError(f"shotCmdTick after closing tick {deadline}")
    for command in props.get("shotCmd", "").split(";"):
        check_command(command, maps)
    # DevShotClient.play runs once per tick. Conditional waits may take longer.
    if "shotPlay" in props:
        steps = props["shotPlay"].rstrip(";").split(";")
        tick = 170
        for index, raw in enumerate(steps, 1):
            step = raw.strip()
            try:
                if step == "stop" and index != len(steps):
                    raise ValueError("stop must be last")
                delay = check_step(step, maps)
            except ValueError as error:
                raise ValueError(f"action {index}/{len(steps)} ({step}): {error}") from error
            finish = tick + delay
            tick += max(1, delay)
        if finish > deadline:
            raise ValueError(f"earliest finish {finish} > {deadline}, need at least -PshotSideTick={finish-30}")
    # MapBuilder builds the meadows from story data. A resumed save may already contain other maps.
    directory = ROOT / "mod" / (props.get("bs2MapsDir") or "../out/maps")
    for ident in sorted(maps - {97, 98, 99, 110}):
        path = directory / f"Map{ident:03}.vox"
        if not path.exists():
            path = path.with_suffix(".json")
        if not path.is_file() or not path.stat().st_size:
            issue = f"missing or empty map {ident} in {directory}"
            if start == "-1" and os.getenv("SHOT_PREBUILT") == "1":
                print(f"shot: {issue}, assuming saved layout", file=sys.stderr)
            else:
                raise ValueError(issue)


def inspect_logs(paths):
    seen = set()
    failed = seconds = timed = 0
    for name in paths:
        data = Path(name).read_bytes()
        digest = hashlib.sha256(data).digest()
        if digest in seen:
            continue
        seen.add(digest)
        log = data.decode(errors="replace")
        builds = re.findall(r"^BUILD (SUCCESSFUL|FAILED)\b(.*)$", log, re.M)
        if len(builds) == 1 and " in " in builds[0][1]:
            units = re.findall(r"(\d+)([hms])\b", builds[0][1])
            if units:
                timed += 1
                seconds += sum(int(n) * {"h": 3600, "m": 60, "s": 1}[unit] for n, unit in units)
        actions = re.findall(r"devShot: action .*", log)
        error = re.search(r"devShot: .*? at action .*", log)
        if error or "devShot: done, closing" not in log or len(builds) != 1 or builds[0][0] != "SUCCESSFUL":
            failed += 1
            if not error:
                error = re.search(r"(?m)^(?!.*OpenAL).*(?:Exception:|Execution failed for task|> Process ').*", log)
            reason = error[0] if error else "missing devShot completion or unique successful build"
            print(f"{name}: {reason}")
            if actions:
                print("  last:", actions[-1])
        elif len(paths) == 1 and actions:
            print(actions[-1])
    print(f"DevShot logs: {len(seen)} unique, {failed} failed, Gradle {seconds}s ({timed} timed)")
    return int(bool(failed))


if __name__ == "__main__":
    try:
        if len(sys.argv) < 2 or sys.argv[1] in {"-h", "--help"}:
            print("usage: shot_check.py MAP [Gradle options] | --logs FILE ...")
            sys.exit(int(len(sys.argv) < 2))
        if sys.argv[1] == "--logs":
            if len(sys.argv) < 3:
                raise ValueError("expected log paths")
            sys.exit(inspect_logs(sys.argv[2:]))
        preflight(*sys.argv[1:])
    except (OSError, ValueError) as error:
        sys.exit(f"shot: {error}")
