"""Read selected BS2 handoff sections from the repository. No Git, network or cache."""
import argparse
from functools import lru_cache
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]
PLAN = "docs/ROADMAP.md"
QUEUE = "docs/IMPROVEMENTS.md"
FIRST = "docs/PLAYTEST-2026-12-13.md"
SECOND = "docs/PLAYTEST-2026-12-14.md"
LAST = "docs/PLAYTEST-2026-12-14-LUTWIDGE.md"


@lru_cache(None)
def lines(path):
    return (ROOT / path).read_text(encoding="utf-8").splitlines()


def excerpt(path, pattern, section=False):
    rows = lines(path)
    matches = [i for i, row in enumerate(rows) if re.match(pattern, row)]
    if len(matches) != 1:
        raise ValueError(f"{path}: {pattern!r} — найдено {len(matches)}, ожидалось 1")
    start = matches[0]
    end = start + 1
    if section and not rows[start].startswith("|"):
        level = len(rows[start]) - len(rows[start].lstrip("#")) or 6
        while end < len(rows) and not re.match(rf"#{{1,{level}}} ", rows[end]):
            end += 1
    return f"[{path}:{start + 1}]\n" + "\n".join(rows[start:end]).rstrip()


def startup():
    yield excerpt("PROGRESS.md", r"^# ", True)
    decisions = excerpt("CLAUDE.md", r"## 9\. ", True)
    for n in range(1, 18):
        if not re.search(rf"^{n}\. ", decisions, re.M):
            raise ValueError(f"CLAUDE.md: проверь решение §9.{n}")
    yield decisions
    yield excerpt(PLAN, r"### Выбор направления$", True)
    active = excerpt(QUEUE, r"\*\*Активный опыт")
    ids = re.findall(r"\bD\d+\b", active)
    if len(ids) != 2:
        raise ValueError(f"{QUEUE}: проверь активный опыт и очередной разбор")
    yield active
    for key in dict.fromkeys(ids):
        yield from select(key)


def select(key):
    if key == "WINDOWS":
        yield excerpt("docs/PERFORMANCE.md", r"### Один замер Windows ", True)
        return
    if not re.fullmatch(r"[WDPVU]\d{2,3}", key):
        raise ValueError(f"Неизвестный запрос {key}. Пример: W29 W36 D12 или windows")
    if not key.startswith("W"):
        yield excerpt(QUEUE if key.startswith("D") else FIRST, rf"\| {key}\b")
        return
    number = int(key[1:])
    if number <= 18:
        yield excerpt(SECOND, rf"\| {key}\b")
    elif number == 19:
        yield excerpt(SECOND, rf"\*\*{key} ·", True)
    elif number <= 44:
        yield excerpt(LAST, rf"### {key} ·", True)
    else:
        yield excerpt(PLAN, rf"(?:###|\|) {key} ·", True)
    if number <= 19:
        # Keep follow-ups such as "W06–08" and "W15, W19" with the original report.
        for i, row in enumerate(lines(SECOND), 1):
            label = re.match(r"(?:- |\*\*)(W[\d–, W]+)\.", row)
            if label and any(int(lo) <= number <= int(hi or lo)
                             for lo, hi in re.findall(r"W(\d+)(?:–(\d+))?", label[1])):
                yield f"[{SECOND}:{i}]\n{row}"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("topics", nargs="*", help="W29 W36 D12, P06, V05, U04, windows")
    parser.add_argument("--check", action="store_true", help="Check startup and known IDs")
    args = parser.parse_args()
    try:
        if args.check:
            if args.topics:
                parser.error("--check запускается отдельно")
            base = "\n\n".join(startup())
            counts = dict(W=51, D=16, P=6, V=9, U=6)
            for prefix, total in counts.items():
                for n in range(1, total + 1):
                    list(select(f"{prefix}{n:02d}"))
            list(select("WINDOWS"))
            if not all(token in base for token in ("## Что проверено", "## Что осталось")):
                raise ValueError("Проверь передачу PROGRESS.md")
            size = len(base) + 1 + len((ROOT / "AGENTS.md").read_text(encoding="utf-8"))
            print(f"OK · {sum(counts.values())} ID + Windows · старт с AGENTS.md {size} знаков")
        elif args.topics:
            parts = (part for topic in args.topics for part in select(topic.upper()))
            print("\n\n".join(dict.fromkeys(parts)))
        else:
            print("\n\n".join(startup()))
    except (OSError, ValueError) as err:
        parser.error(str(err))


if __name__ == "__main__":
    main()
