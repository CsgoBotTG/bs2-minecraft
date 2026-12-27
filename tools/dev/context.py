"""Read selected BS2 handoff sections from the repository. No Git, network or cache."""
import argparse
from functools import lru_cache
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]
TOPICS = "tools/dev/README.md"
PLAN = "docs/plan/ROADMAP.md"
QUEUE = "docs/plan/IMPROVEMENTS.md"
AUDIT = "docs/reports/AUDIT.md"
FIRST = "docs/reports/PLAYTEST-2026-12-13.md"
SECOND = "docs/reports/PLAYTEST-2026-12-14.md"
LUTWIDGE = "docs/reports/PLAYTEST-2026-12-14-LUTWIDGE.md"
FOURTH = "docs/reports/PLAYTEST-2026-12-17.md"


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


def followups():
    """One primary row per finding. Secondary links may repeat across rows."""
    block = excerpt(PLAN, r"### Возврат к задачам$", True)
    for row in block.splitlines():
        if not row.startswith("|") or row.startswith(("| ID ", "|---")):
            continue
        cells = [part.strip() for part in row.split("|")]
        if len(cells) != 6 or cells[0] or cells[-1]:
            raise ValueError(f"{PLAN}: нарушена строка {row}")
        _, keys, state, note, links, _ = cells
        if not keys or not note or state not in {"Очередь", "При условии", "Готово", "Снято"}:
            raise ValueError(f"{PLAN}: неверный статус, ID или пустой результат в {row}")
        if state in {"Готово", "Снято"} and not re.search(r"\]\(|\b[0-9a-f]{7,40}\b", note):
            raise ValueError(f"{PLAN}: для {keys} нужно основание закрытия, ссылка или SHA")
        if state == "При условии" and not links:
            raise ValueError(f"{PLAN}: для {keys} укажи связь для возврата")
        yield keys.split(), state, note, links.split()


def triggered(text, topics):
    for prefix, lo, hi in re.findall(r"\b([ADWPUV])(\d+)(?:–(\d+))?", text):
        if any(key.startswith(prefix) and int(lo) <= int(key[1:]) <= int(hi or lo)
               for key in topics if key != "WINDOWS"):
            return True
    return False


def improvements():
    for row in lines(QUEUE):
        if re.match(r"\| D\d+ \|", row):
            cells = [part.strip() for part in row[1:-1].split("|")]
            if not row.endswith("|") or len(cells) != 4 or not all(cells):
                raise ValueError(f"{QUEUE}: проверь строку {row}")
            yield cells


def reminders(topics, deferred=False):
    if "WINDOWS" in topics:
        topics = topics | {"W01", "W02", "W57", "V09", "W66"}
    for keys, state, note, links in followups():
        if deferred and state != "При условии":
            continue
        if topics and not topics.intersection(keys + links):
            continue
        if topics and state in {"Снято", "Готово"} and not topics.intersection(keys):
            continue
        yield f"{state} · {' '.join(keys)} — {note}"

    # Match the trigger column only, never incidental mentions in the history.
    if topics and not deferred:
        for key, _, trigger, action in improvements():
            if key not in topics and triggered(trigger, topics):
                yield f"{key} · {action}"


def playtest_index():
    """Each leaf of P5 and later has one entry. Resolve by heading, never by saved line number."""
    block = excerpt(PLAN, r"### Указатель повторных проверок$", True)
    reports = {}
    files = sorted((ROOT / "docs/reports").glob("PLAYTEST-*.md"), reverse=True)
    for date in ("2026-12-19", "2026-12-20"):
        if ROOT / f"docs/reports/PLAYTEST-{date}.md" not in files:
            raise ValueError(f"Нет отчёта за {date}")
    for path in files:
        if path.name <= Path(FOURTH).name:
            continue
        name = path.relative_to(ROOT).as_posix()
        headers = [(n, len(m[1]), m[2]) for n, line in enumerate(lines(name))
                   if (m := re.fullmatch(r"(##|###) (.+)", line))]
        if not headers:
            raise ValueError(f"{name}: нет разделов плейтеста")
        for i, (start, depth, title) in enumerate(headers):
            if i + 1 < len(headers) and headers[i+1][1] > depth:
                continue  # grouping heading
            if (name, title) in reports:
                raise ValueError(f"{name}: повторный заголовок {title}")
            reports[name, title] = start
    for row in block.splitlines():
        if not row.startswith("|") or row.startswith(("| Раздел ", "|---")):
            continue
        m = re.fullmatch(r"\| \[(.+?)\]\(\.\./(reports/PLAYTEST-[\w-]+\.md)#([^)]+)\) \| (.+?) \|", row)
        if not m:
            raise ValueError(f"{PLAN}: проверь указатель {row}")
        title, path, anchor, ids = m.groups()
        name = "docs/" + path
        start = reports.pop((name, title), None)
        if start is None or anchor != re.sub(r"[^\w -]", "", title.lower()).replace(" ", "-"):
            raise ValueError(f"{PLAN}: повтор или неверная ссылка {row}")
        yield name, start, title, ids.split()
    if reports:
        raise ValueError(f"{PLAN}: добавь в указатель {list(reports)}")


def evidence(topics, full=False):
    sections = sorted(playtest_index(), reverse=True)
    for path, start, title, ids in sections:
        if topics.intersection(ids):
            if full:
                yield excerpt(path, rf"^#{{2,3}} {re.escape(title)}$", True)
            else:
                yield f"[{path}:{start + 1}] {title}"


def locations():
    yield excerpt("docs/design/ART-DIRECTION.md", "## Обход локации с камерой$", True)
    yield excerpt("docs/dev/CODEX-CLOUD.md", "### Сравнение ракурсов$", True)


def check_queue():
    # Keep baseline IDs even if someone removes a finding and its queue row together.
    counts = dict(W=69, D=20, P=6, V=9, U=6, A=20)
    expected = {f"{prefix}{n}" if prefix == "A" else f"{prefix}{n:02d}"
                for prefix, total in counts.items() for n in range(1, total + 1)}
    # Also pick up newly added findings directly from the source reports.
    expected.update(key for key, *_ in improvements())
    for path in (FIRST, SECOND, LUTWIDGE, PLAN, AUDIT):
        for row in lines(path):
            found = re.match(r"(?:### |\| |\*\*)([WVPUD]\d{2,3}|A\d+)\b(?= ·|\.| \|)", row)
            if found and not (path == PLAN and row.startswith(f"| {found[1]} |")):
                expected.add(found[1])
    seen = set()
    for keys, _, _, links in followups():
        for key in keys:
            if key in seen or key.startswith("D"):
                raise ValueError(f"{PLAN}: повтор или неверная группа {key}")
            seen.add(key)
        for link in links:
            if link not in expected:
                raise ValueError(f"{PLAN}: неизвестная связь {link}")
    missing = seen ^ {key for key in expected if not key.startswith("D")}
    if missing:
        raise ValueError(f"{PLAN}: проверь очередь и источники {sorted(missing)}")
    for path, _, title, ids in playtest_index():
        if not ids or len(ids) != len(set(ids)) or set(ids) - expected:
            raise ValueError(f"{path}: проверь ID раздела {title} {ids}")
    guide = "\n".join(locations())
    for command in ("shot_pairs.py", "shot_gallery.py"):
        if command not in guide or not (ROOT / "tools/dev" / command).is_file():
            raise ValueError(f"Проверь методику локаций и {command}")
    for key in sorted(expected):
        list(select(key))
    cases = [part.splitlines()[0] for n in range(52, 58) for part in select(f"W{n}")
             if part.startswith(f"[{FOURTH}:")]
    if len(cases) != 21 or len(set(cases)) != 21:
        raise ValueError(f"{PLAN}: проверь привязки П4-01–21 к W52–57")
    return len(expected)


def open_tasks():
    """Summarize the live roadmap even when the last handoff omits a task."""
    sections = {"Очередь": [], "При условии": []}
    for keys, state, note, _ in followups():
        if state not in sections:
            continue
        title = re.match(r"\*\*([^*]+)\*\*", note)
        ids = " ".join(keys)
        if not title or not title[1].strip():
            raise ValueError(f"{PLAN}: начни описание {ids} с **названия задачи**")
        sections[state].append(f"{ids} — {title[1]}")
    for state, tasks in sections.items():
        if tasks:
            yield f"[{PLAN} · {state} · {len(tasks)} групп]\n" + "\n".join(tasks)


def startup(full=False):
    """Keep the normal handoff independent of the report index and backlog."""
    yield excerpt("PROGRESS.md", r"^# ", True)
    if full:
        yield from open_tasks()
        yield from owner_context()


def focus_index():
    """Use the live table as the only source of priorities and next steps."""
    rows = excerpt("PROGRESS.md", r"## Что осталось$", True).splitlines()
    table = [line for line in rows if line.startswith("|")]
    if len(table) < 3 or table[:2] != [
        "| Приоритет | Тема | Уже известно | Следующий результат |", "|---|---|---|---|"
    ]:
        raise ValueError("PROGRESS.md: проверь таблицу приоритетов")
    index = {}
    for row in table[2:]:
        cells = [v.strip() for v in row[1:-1].split("|")]
        if not row.endswith("|") or len(cells) != 4 or not all(cells) or not re.fullmatch(r"P[0-2]", cells[0]):
            raise ValueError(f"PROGRESS.md: проверь приоритет и поля строки {row}")
        priority, link, known, step = cells
        match = re.fullmatch(r"\[([a-z][a-z0-9-]*)\]\(tools/dev/README\.md#\1\)", link)
        if not match or match[1] in index:
            raise ValueError(f"PROGRESS.md: неверная или повторная тема {link}")
        key = match[1]
        index[key] = f"{priority} · {key}\nУже известно — {known}\nДальше — {step}"
    headings = [line[3:] for line in lines(TOPICS) if line.startswith("## ")]
    if len(headings) != len(index) or set(headings) != set(index):
        raise ValueError(f"Сверь темы PROGRESS.md и {TOPICS}: {headings} / {list(index)}")
    return index


def focus(key, index):
    if key not in index:
        raise ValueError("Выбери тему из PROGRESS.md — " + ", ".join(index))
    section = excerpt(TOPICS, rf"## {key}$", True)
    if len(section.splitlines()) < 3:
        raise ValueError(f"{TOPICS}: пустая тема {key}")
    return index[key] + "\n\n" + section


def owner_context():
    decisions = excerpt("CLAUDE.md", r"## 9\. ", True)
    for n in range(1, 19):
        if not re.search(rf"^{n}\. ", decisions, re.M):
            raise ValueError(f"CLAUDE.md: проверь решение §9.{n}")
    yield decisions
    yield excerpt(PLAN, r"### Выбор направления$", True)


def playtest_cases(row):
    """Expand only the cases named by this W row, in the same order as ROADMAP."""
    for first, last in re.findall(r"П4-(\d+)(?:–(\d+))?", row):
        for number in range(int(first), int(last or first) + 1):
            marker = rf"(?:### |\| |(?:- )?\*\*)П4-{number:02d}\b"
            yield excerpt(FOURTH, marker, section=number <= 8 or number == 21)


def select(key):
    if key == "WINDOWS":
        yield excerpt("docs/dev/PERFORMANCE.md", r"### Один замер Windows ", True)
        return
    if re.fullmatch(r"A\d{1,3}", key):
        yield excerpt(AUDIT, rf"(?:###|\|) {key}(?:\.| ·)", True)
        for i, row in enumerate(lines(AUDIT), 1):
            if row.startswith("**") and re.search(rf"\b{key}\b", row.split("**")[1]):
                yield f"[{AUDIT}:{i}]\n{row}"
            if row.startswith(f"### Проверка {key} "):
                yield excerpt(AUDIT, rf"### Проверка {key} ", True)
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
        yield excerpt(LUTWIDGE, rf"### {key} ·", True)
    else:
        row = excerpt(PLAN, rf"(?:###|\|) {key} ·", True)
        yield row
        if 52 <= number <= 57:
            yield from playtest_cases(row)
    if number <= 19:
        # Keep follow-ups such as "W06–08" and "W15, W19" with the original report.
        for i, row in enumerate(lines(SECOND), 1):
            label = re.match(r"(?:- |\*\*)(W[\d–, W]+)\.", row)
            if label and triggered(label[1], {key}):
                yield f"[{SECOND}:{i}]\n{row}"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("topics", nargs="*", help="W29 W36 D12, P06, V05, U04, A20, windows")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--queue", action="store_true", help="Show follow-ups, optionally by ID")
    mode.add_argument("--deferred", action="store_true", help="Only conditional follow-ups, optionally by ID")
    mode.add_argument("--brief", action="store_true", help="Handoff only (default)")
    mode.add_argument("--focus", metavar="TOPIC", help="One priority, next step and checks from PROGRESS.md")
    mode.add_argument("--full", action="store_true", help="Include open tasks, owner decisions and directions")
    mode.add_argument("--locations", action="store_true", help="Map review procedure and camera commands")
    mode.add_argument("--evidence", action="store_true", help="Full matching playtest sections since P5")
    mode.add_argument("--check", action="store_true", help="Check startup and known IDs")
    args = parser.parse_args()
    if args.topics and (args.check or args.brief or args.full or args.focus is not None or args.locations):
        parser.error("--check, --brief, --full, --focus и --locations запускаются отдельно")
    if args.evidence and not args.topics:
        parser.error("Укажи ID, например --evidence W63")
    try:
        if args.check:
            base = "\n\n".join(startup())
            list(startup(full=True))
            index = focus_index()
            for key in index:
                focus(key, index)
            total = check_queue()
            list(select("WINDOWS"))
            if not all(token in base for token in ("## Что проверено", "## Что осталось")):
                raise ValueError("Проверь передачу PROGRESS.md")
            size = len(base) + 1 + len((ROOT / "AGENTS.md").read_text(encoding="utf-8"))
            print(f"OK · {len(index)} тем · {total} ID + Windows · старт с AGENTS.md {size} знаков")
        elif args.focus is not None:
            print(focus(args.focus, focus_index()))
        elif args.locations:
            print("\n\n".join(locations()))
        elif args.topics or args.queue or args.deferred:
            topics = list(dict.fromkeys(topic.upper() for topic in args.topics))
            if args.evidence or args.queue or args.deferred:
                for key in topics:
                    next(select(key))  # Verify the ID without expanding historical follow-ups.
            if args.evidence:
                print("\n\n".join(evidence(set(topics), True)) or "Нет разделов с П5")
            elif args.queue or args.deferred:
                print("\n".join(reminders(set(topics), args.deferred)) or "Связанных проверок нет")
            else:
                parts = [part for key in topics for part in select(key)]
                refs = list(evidence(set(topics)))
                if refs:
                    parts.insert(0, "Технические проверки с П5, сначала поздние (полный текст через --evidence)\n" + "\n".join(refs))
                notes = list(reminders(set(topics)))
                if notes:
                    parts.append(f"[{PLAN} · возврат к задачам]\n" + "\n".join(notes))
                print("\n\n".join(dict.fromkeys(parts)))
        else:
            print("\n\n".join(startup(full=args.full)))
    except (OSError, ValueError) as err:
        parser.error(str(err))


if __name__ == "__main__":
    main()
