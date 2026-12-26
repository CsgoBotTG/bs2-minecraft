"""One session, four named worktrees. Check scope locally, publish only on explicit request."""
import argparse
from pathlib import Path
import re
import subprocess

# Older session branches can run this version from their ignored out/ directory.
HERE = Path(__file__).resolve().parent
ROOT = HERE.parent if HERE.name == "out" else HERE.parents[1]
ROLES = ("crown", "tide", "battle", "hero")
# Other client rendering, registration, translations and shared code belong to the integrator.
CLIENT = set("""
AnimRenderer AnimationCells Bs2EnemyRenderer Bs2EnemyRenderState CombatLight EnemyArt
PatrolBack PatrolProfile PatrolWalk SpellLight Telegraph ThreatHud
""".split())


def allowed(role, path):
    if role not in ROLES or any(p in {"", ".", ".."} for p in path.split("/")):
        return False
    if path == f"docs/dev/{role}.md":
        return True
    if (path.startswith(f"tools/lib/regions/{role}/") and path.endswith(".mjs")
            or re.fullmatch(rf"tools/inspect/{role}-[\w.-]+\.test\.mjs", path)):
        return True
    if role in {"crown", "tide"}:
        return False
    if role == "battle" and path.startswith("mod/src/main/resources/assets/bs2mc/shaders/core/"):
        return Path(path).stem.startswith(("combat_", "battle_")) and path.endswith((".fsh", ".vsh"))
    match = re.fullmatch(r"mod/src/(main|test)/java/dev/bs2mc/(\w+)/(\w+)\.java", path)
    if not match:
        return False
    tree, package, name = match.groups()
    if tree == "test":
        name = name.removesuffix("Test")
    if role == "hero":
        return package == "client" and (name.startswith(("Menu", "Held", "Avatar", "Hero"))
                or name in {"OffhandSwap", "ScaledMenu", "SkillGesture", "HudLayout", "StatesHud",
                            "Hotbar", "QuickSkillHud"})
    return (package in {"entity", "combat"} or package == "rpg" and name == "Skills"
            or package == "client" and (name in CLIENT or name.startswith("Battle")))


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True).rstrip("\n")


def names(*args):
    return set(git(*args, "-z").split("\0")) - {""}


def check(role, base, tip, local=False):
    if not re.fullmatch("[0-9a-f]{40}", base):
        raise ValueError("Нужен полный SHA общей базы")
    git("merge-base", "--is-ancestor", base, tip)
    history = f"{base}..{tip}"
    if git("rev-list", "--merges", history):
        raise ValueError("В рабочей ветке найден merge")
    # Check every commit, including files added and subsequently deleted.
    paths = names("log", "--format=", "--name-only", "--no-renames", history)
    if local:
        paths |= names("diff", "--name-only", "--no-renames", "HEAD")
        paths |= names("ls-files", "--others", "--exclude-standard")
    bad = sorted(p for p in paths if not allowed(role, p))
    if bad:
        raise ValueError(f"{role} · вне своей области: " + ", ".join(bad))
    git("diff", "--check", base, tip)
    print(f"{role} · {git('rev-parse', tip)} · {len(paths)} путей")
    return paths


def origin(push=False):
    remote = git("remote", "get-url", *(["--push"] if push else []), "--all", "origin")
    if remote.removesuffix(".git") not in {
        "https://github.com/CsgoBotTG/bs2-minecraft", "git@github.com:CsgoBotTG/bs2-minecraft",
        "ssh://git@github.com/CsgoBotTG/bs2-minecraft",
    }:
        raise ValueError("Проверь адрес origin")


def fetch(role):
    ref = f"refs/remotes/origin/codex/{role}"
    git("fetch", "--no-write-fetch-head", "--no-tags", "origin", f"refs/heads/codex/{role}:{ref}")
    return git("rev-parse", ref)


def worker(action, role, base):
    branch = f"codex/{role}"
    if git("branch", "--show-current") != branch:
        raise ValueError(f"Открой отдельный worktree {branch}")
    tip = git("rev-parse", "HEAD")
    paths = check(role, base, tip, local=True)
    git("diff", "--check", "HEAD")
    if action == "check":
        return
    if not paths or git("status", "--porcelain"):
        raise ValueError("Перед отправкой нужен готовый коммит и чистый worktree")
    origin()
    origin(push=True)
    prior = fetch(role)
    git("merge-base", "--is-ancestor", base, prior)
    git("merge-base", "--is-ancestor", prior, tip)
    dest = f"refs/heads/{branch}"
    git("push", "--no-follow-tags", "origin", f"{tip}:{dest}")
    if git("ls-remote", "--heads", "origin", dest) != f"{tip}\t{dest}":
        raise ValueError("SHA на origin изменился")


def review(base):
    origin()
    git("merge-base", "--is-ancestor", base, "HEAD")
    seen = names("diff", "--name-only", "--no-renames", base)
    seen |= names("ls-files", "--others", "--exclude-standard")
    for role in ROLES:
        tip = fetch(role)
        # A later worker may share the integrator's setup commit. Apply only its own diff.
        start = git("merge-base", "HEAD", tip)
        git("merge-base", "--is-ancestor", base, start)
        print(f"{role} · база {start}")
        paths = check(role, start, tip)
        if not paths:
            print(f"{role} · нет новых коммитов")
        if seen & paths:
            raise ValueError("Пересечение: " + ", ".join(sorted(seen & paths)))
        seen |= paths


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="action", required=True)
    for action in ("check", "publish", "review"):
        command = sub.add_parser(action)
        if action != "review":
            command.add_argument("role", choices=ROLES)
        command.add_argument("base", help="full starting SHA")
    args = parser.parse_args()
    try:
        if args.action == "review":
            if not re.fullmatch("[0-9a-f]{40}", args.base):
                raise ValueError("Нужен полный SHA общей базы")
            review(args.base)
        else:
            worker(args.action, args.role, args.base)
    except (ValueError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()
