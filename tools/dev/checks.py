"""Suggest local checks from repository paths. Only Git reads run here."""
import argparse
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
TESTS = Path("mod/src/test/java")


def changed(commit=None):
    def names(*args):
        data = subprocess.check_output(["git", *args, "-z"], cwd=ROOT)
        return set(data.decode(errors="surrogateescape").split("\0")) - {""}

    diff = ["--name-only", "--no-renames"]
    if commit is not None:
        if not re.fullmatch(r"[a-fA-F0-9]{4,40}", commit):
            raise ValueError("Укажи SHA одного коммита")
        return names("diff-tree", "--root", "--first-parent", "-m", "-r", "--no-commit-id", *diff, commit)
    return (names("diff", *diff) | names("diff", "--cached", *diff)
            | names("ls-files", "--others", "--exclude-standard"))


def check_staged():
    """Catch forced additions and changes to previously tracked game resources."""
    def paths(*args):
        data = subprocess.check_output(["git", *args, "-z"], cwd=ROOT)
        return set(data.split(b"\0")) - {b""}

    staged = paths("diff", "--cached", "--no-renames", "--name-only", "--diff-filter=ACMT")
    if staged:
        ignored = paths("ls-files", "--cached", "--ignored", "--exclude-per-directory=.gitignore")
        blocked = staged & ignored
        if blocked:
            names = summary({repr(path.decode(errors="replace")) for path in blocked})
            raise ValueError(f"В индексе локальные файлы, проверь до коммита — {names}")


def junit(java):
    # Match references across packages, including shared classes without a namesake test.
    classes = {Path(p).stem for p in java}
    selected, covered = [], set()
    for path in sorted((ROOT / TESTS).rglob("*Test.java")):
        name = path.relative_to(ROOT / TESTS).with_suffix("").as_posix().replace("/", ".")
        if not re.fullmatch(r"[\w.]+", name):
            continue
        words = set(re.findall(r"\w+", path.read_text(encoding="utf-8")))
        hits = classes & (words | {path.stem.removesuffix("Test")})
        if hits:
            selected.append(name)
            covered.update(hits)
    command = "(cd mod && ./gradlew test"
    if 0 < len(selected) <= 5:
        command += "".join(f" --tests {name}" for name in selected)
    else:
        examples = summary({name.split(".")[-1] for name in selected})
        yield f"Весь JUnit, совпадений {len(selected)}" + (f" — {examples}" if examples else "")
    yield command + ")"
    if classes - covered:
        yield "Без прямого JUnit — " + summary({c if c.isidentifier() else repr(c) for c in classes - covered})


def summary(items):
    return ", ".join(sorted(items)[:6]) + (f" и ещё {len(items)-6}" if len(items) > 6 else "")


def suggest(paths):
    if not paths:
        yield "Изменений нет."
        return
    yield f"Подсказки по путям ({len(paths)}), включая правки комментариев. Команды для Bash из корня."
    commands, unknown = set(), set()
    mod = False
    java = set()
    for p in paths:
        if p.startswith("mod/"):
            mod = True
            if p.endswith(".java"):
                java.add(p)
        elif p in {"docs/design/interface.html", "docs/interface.html", "tools/dev/check-interface.py"}:
            commands.add("python3 tools/dev/check-interface.py")
        elif p.endswith(".md") or p in {".cursorrules", ".github/copilot-instructions.md"}:
            commands.update(["python3 tools/dev/context.py --check", "python3 tools/atlas/check_docs.py"])
        elif p == "tools/dev/check-tools.sh":
            commands.add("bash tools/dev/check-tools.sh")
        elif p.startswith("tools/dev/campaign_"):
            commands.update(["python3 -B tools/dev/campaign_test.py", "node --test tools/dev/campaign_data.test.mjs"])
        elif p == "tools/atlas/check_docs.py":
            commands.add("python3 tools/atlas/check_docs.py")
        elif p in {"tools/dev/context.py", "tools/dev/test_context.py"}:
            commands.update(["python3 tools/dev/context.py --check", "python3 -B tools/dev/test_context.py"])
        elif p in {".gitignore", "tools/dev/checks.py", "tools/dev/test_checks.py"}:
            commands.add("python3 -B tools/dev/test_checks.py")
        elif p in {"tools/dev/views.py", "tools/dev/test_views.py",
                   "tools/dev/shot_pairs.py", "tools/dev/test_shot_pairs.py",
                   "tools/dev/shot_gallery.py", "tools/dev/test_shot_gallery.py"}:
            commands.update(["python3 -B tools/dev/test_views.py", "python3 -B tools/dev/test_shot_pairs.py", "python3 -B tools/dev/test_shot_gallery.py",
                             "python3 tools/dev/context.py --locations"])
        elif p in {"tools/dev/start-session.sh", "tools/dev/team.py", "tools/dev/test_team.py", ".github/workflows/build.yml"}:
            commands.update(["bash tools/dev/start-session.sh", "python3 -B -m unittest discover -s tools/dev",
                             "Проверить выборочную копию без gamedata и vendor по docs/dev/CODEX-CLOUD.md."])
        elif p in {"tools/dev/check-shot.sh", "tools/dev/check-opening.sh", "tools/dev/check-park.sh", "tools/dev/check-ward.sh", "tools/dev/check-world.sh", "tools/dev/shot.sh", "tools/dev/shot_check.py"}:
            commands.add("bash tools/dev/check-shot.sh")
        elif p in {"tools/dev/Pair.java", "tools/dev/pair.py"}:
            commands.add("Сверить Pair.java и pair.py, сценарии двух клиентов в tools/dev/PAIR.md.")
        elif p.startswith("tools/atlas/"):
            commands.add("python3 tools/atlas/check_docs.py")
            if p.endswith(".mjs"):
                commands.add("node --test tools/atlas/*.test.mjs")
        elif p == "tools/setup-maps.bat":
            commands.add("Проверить setup-maps.bat с Data и с одним Game.rgss3a на Windows.")
        elif p == "tools/voxelize-map.mjs":
            commands.add("node --test tools/inspect/*.test.mjs")
            commands.add("Сверить новую выгрузку с прежней в отдельном BS2_OUT_DIR, включая высоты и проходы.")
        elif p.startswith(("tools/inspect/", "tools/lib/")) and p.endswith(".mjs"):
            commands.add("node --test tools/inspect/*.test.mjs")
        else:
            unknown.add(p)
    if set(paths) & {"tools/lib/start-maps.mjs", "tools/inspect/coverage.test.mjs", "tools/inspect/world.test.mjs",
                     "tools/inspect/transfer.mjs", "tools/inspect/transfer.test.mjs"}:
        commands.add("Проверить выборочную копию без gamedata и vendor по docs/dev/CODEX-CLOUD.md.")
    if set(paths) & {"tools/lib/ward.mjs", "tools/lib/ward-corridors.mjs", "tools/lib/cottage.mjs",
                "tools/dev/check-ward.sh"}:
        commands.add("На свежем start проверить tools/dev/check-ward.sh и tools/dev/check-ward.sh --cottage.")
    classes = {Path(p).stem for p in java}
    if classes & {"DevShot", "DevShotDuel", "DevShotClient", "Bs2Commands", "Catalog"} or "mod/build.gradle" in paths:
        commands.add("bash tools/dev/check-shot.sh")
    # Hints only. The roadmap owns all conditions and statuses.
    topics = set()
    for names, ids in (
        ({"StoryRunner", "Interpreter", "LiftRide"}, {"W53", "W63", "W69", "D07"}),
        ({"PartyDeath", "StoryBattle", "BattleCheckpoint"}, {"W61", "W64", "W27"}),
        ({"EnemyRoster", "PatrolGroup", "EnemyCombatGoal"}, {"W54", "W43"}),
        ({"DoorFrame", "EscapeDoor", "MapEventRenderer"}, {"W55", "D11"}),
        ({"EnemyAfflictions", "Skills", "AnimRenderer"}, {"W61", "W62", "W67"}),
        ({"Bs2EnemyRenderer", "SkillGesture"}, {"W43", "W62", "W68"}),
    ):
        if classes & names:
            topics.update(ids)
    if "tools/voxelize-map.mjs" in paths:
        topics.update({"W55", "W59", "W60"})
        commands.add("python3 tools/dev/context.py --locations")
    if topics:
        commands.add("python3 tools/dev/context.py --queue " + " ".join(sorted(topics)))
    if "bash tools/dev/check-tools.sh" in commands:
        commands.difference_update({"bash tools/dev/start-session.sh", "python3 -B -m unittest discover -s tools/dev",
                                    "python3 tools/atlas/check_docs.py", "python3 tools/dev/context.py --check",
                                    "python3 -B tools/dev/campaign_test.py", "node --test tools/dev/campaign_data.test.mjs"})
    if "python3 -B -m unittest discover -s tools/dev" in commands or "bash tools/dev/check-tools.sh" in commands:
        commands = {c for c in commands if not c.startswith("python3 -B tools/dev/test_")}
    yield from sorted(commands)
    if java:
        yield from junit(java)
        if classes & {"StoryState", "StoryRunner", "Interpreter", "StoryBattle", "PartyDeath",
                      "PartyPosition", "Hero", "EnemyRoster", "BattleCheckpoint", "PatrolGroup",
                      "MapPlacements", "Tune", "PrologueCheckpoint"}:
            yield ("Восстановление — story_battle_reload, party_return, party_wipe_reload "
                   "и перезаход на копии мира по docs/dev/CODEX-CLOUD.md.")
        if classes & {"EnemyCombatGoal", "AttackZone", "Moves"}:
            yield "W29/W36 — в клиенте сопоставить замах, попадание и отход без god."
        if any("/client/" in p for p in java):
            yield "Для визуальных изменений нужны свежие кадры Minecraft."
    if unknown:
        yield "Проверки подобрать вручную — " + summary(set(map(repr, unknown)))
    yield "Итог — git diff --check и git diff --cached --check"
    if mod:
        yield "Для мода обязательны compileJava, build с полным JUnit, runGameTestServer и python3 tools/dev/check-jar.py"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Подсказки по текущим тестам для индекса, правок и новых файлов.")
    parser.add_argument("--commit", help="вместо рабочих изменений взять пути из коммита по SHA")
    parser.add_argument("paths", nargs="*", help="вместо Git указать пути от корня")
    args = parser.parse_args()
    if args.commit is not None and args.paths:
        parser.error("Выбери либо SHA, либо пути")
    try:
        if not args.paths and not args.commit:
            check_staged()
        paths = {Path(p.replace("\\", "/")).as_posix() for p in args.paths} or changed(args.commit)
        for line in suggest(paths):
            print(line)
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        parser.error(str(error))
