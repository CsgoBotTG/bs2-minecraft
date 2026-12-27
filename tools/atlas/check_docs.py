"""Local links, explicit landmarks, tables and coverage of the hand-maintained cards."""
from collections import Counter
from functools import lru_cache
from pathlib import Path
import base64
import gzip
import json
import re
from urllib.parse import unquote, urlsplit

root = Path(__file__).resolve().parents[2]
atlas = root / 'docs/reference/bs2-atlas'
errors = []
links = 0
navigation = {}


@lru_cache(None)
def read(path):
    return path.read_text(encoding='utf-8')


@lru_cache(None)
def anchors(path):
    text = read(path)
    result = set(re.findall(r'<a (?:name|id)="([^"]+)"', text))
    for name in re.findall(r'^#+ (.+)$', text, re.M):
        result.add(re.sub(r'[^\w -]', '', name.lower()).replace(' ', '-'))
    return result


def check(path):
    global links
    code = False
    width = None
    for number, line in enumerate(read(path).splitlines(), 1):
        loc = f'{path.relative_to(root)}:{number}'
        if line.strip().startswith('```'):
            code = not code
        if code:
            continue
        if line.startswith('|') and line.endswith('|'):
            cols = len(re.findall(r'(?<!\\)\|', line)) - 1
            if width and width != cols:
                errors.append(f'{loc} table has {cols} columns instead of {width}')
            width = cols
        else:
            width = None
        for href in re.findall(r'\]\(([^)\n]+)\)', re.sub(r'`[^`]*`', '', line)):
            parts = urlsplit(href.strip('<>'))
            if parts.scheme or parts.netloc:
                continue
            target = (path.parent / unquote(parts.path)).resolve() if parts.path else path
            fragment = unquote(parts.fragment)
            links += 1
            if not target.is_relative_to(root) or not target.exists():
                errors.append(f'{loc} missing {href}')
            elif fragment and target.suffix == '.md' and fragment not in anchors(target):
                errors.append(f'{loc} unknown anchor {href}')
            elif target.suffix == '.md':
                navigation.setdefault(path, set()).add(target)
            elif fragment and target.suffix == '.java':
                match = re.fullmatch(r'L(\d+)(?:-L(\d+))?', fragment)
                if not match or not 1 <= int(match[1]) <= int(match[2] or match[1]) <= len(read(target).splitlines()):
                    errors.append(f'{loc} invalid lines {href}')
    if code:
        errors.append(f'{path} unclosed code block')


for path in [*root.glob('*.md'), *(root / 'docs').rglob('*.md'), *(root / 'tools/dev').glob('*.md'), root / 'tools/atlas/README.md']:
    check(path)

# A valid link cannot tell us about a report that was never linked anywhere.
for folder in ('reports', 'archive'):
    directory = root / 'docs' / folder
    pending = {directory / 'README.md'}
    seen = set()
    while pending:
        page = pending.pop()
        seen.add(page)
        pending.update(p for p in navigation.get(page, ()) if p.is_relative_to(directory) and p not in seen)
    for page in sorted(set(directory.rglob('*.md')) - seen):
        errors.append(f"{page.relative_to(root)} unreachable from docs/{folder}/README.md")

cards = Counter()
for path in atlas.glob('??.md'):
    cards.update(re.findall(r'<a id="m(\d+)">', read(path)))
ids = Counter(map(str, range(1,411)))
if cards != ids:
    errors.append('missing or duplicate map card')
pages = {}
for row in read(atlas/'pages.tsv').splitlines()[1:]:
    mid, event, *_ = row.split('\t')
    pages.setdefault(mid,set()).add(event)
transfers = Counter(row.split('/')[0] for row in read(atlas/'transfers.tsv').splitlines()[1:])
listed = Counter()
for line in read(atlas/'maps.md').splitlines():
    if not line.startswith('|['):
        continue
    _, link, name, chapter, count, exits, _ = line.split('|')
    mid = re.fullmatch(r'\[(\d+)\]\(\d\d.md#m\1\)', link)[1]
    listed[mid] += 1
    if len(pages.get(mid,())) != int(count) or transfers[mid] != int(exits):
        errors.append(f'map {mid}: review event/transfer counts')
if listed != ids:
    errors.append('missing or duplicate map listing')
# Compare the curated subset against the complete generated data, not against line counts.
html = read(root/'tools/atlas/index.html')
payload = re.search(r"atob\('([a-zA-Z0-9+/=]+)'", html)[1]
db = json.loads(gzip.decompress(base64.b64decode(payload, validate=True)))
pending = {}
for row in read(atlas/'transfers.tsv').splitlines()[1:]:
    src, x, y, cond, tr, i, branch, dest = row.split('\t')
    if not src.startswith('CE'):
        pending[src + '#' + i] = (x + ',' + y, tr, cond, branch or '—', dest)
scenes = set()
total = 0
for path in atlas.glob('??.md'):
    mid = None
    for number, line in enumerate(read(path).splitlines(), 1):
        loc = f'{path.name}:{number}'
        if line.startswith('<a id="m'):
            mid = re.search(r'm(\d+)', line)[1]
        if line.startswith('|e'):
            _, ref, xy, trigger, cond, branch, dest, _ = line.split('|')
            key = mid + '/' + ref.replace(' ', '')
            dest = re.sub(r'\[(\d+)\]\(.*?\)', r'\1', dest)
            if pending.pop(key, None) != (xy, trigger, cond, branch, dest):
                errors.append(f'{loc} review transfer {key}')
        if not line.startswith('- **e'):
            continue
        e, p, x, y, tr, cond = re.match(r'- \*\*e(\d+) p(\d+)\*\* \((\d+),(\d+)\) · (.+?) · `([^`]+)`', line).groups()
        ev = db[mid][3][e]
        pg = ev[3][int(p)]
        scenes.add((mid,e,p))
        if (int(x), int(y), tr, cond) != (ev[0], ev[1], pg[1], pg[0]):
            errors.append(f'{loc} page or coordinate mismatch')
        commands = {str(i): v for i, level, v in pg[3]}
        for i, text in re.findall(r'· #(\d+) ([^·]+)', line):
            total += 1
            full = commands.get(i, '')
            if 'исчезает' in text:
                if full.startswith(text.split()[0]+' ') and 'α(0)' in full and ('ждать конца' in full) == ('ждать' in text):
                    continue
            if full != text.strip():
                errors.append(f'{loc} review command #{i}')
if pending or len(scenes) != 1025 or total != 5437:
    errors.append(f'check card coverage: {len(pending)} transfers left, {len(scenes)} pages, {total} labels')

if errors:
    raise SystemExit('\n'.join(errors))
print(f'OK: {links} local links, Markdown tables and fences, 410 unique map cards, {len(scenes)} pages and {total} labels')
