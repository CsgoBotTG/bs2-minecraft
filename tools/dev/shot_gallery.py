"""Build a portable, offline comparison gallery from the output of shot_pairs.py."""
import argparse
from pathlib import Path
import re
import shutil

# Only numeric fields from shot_pairs enter the page. Never include log contents or local paths.
FRAME = re.compile(r"([0-9]+)-Map([0-9]+)-(-?[0-9]+)-(-?[0-9]+)-(before|after)\.png")

PAGE = """<!doctype html>
<html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>BS2 Minecraft · Сравнение локаций</title>
<style>
*{box-sizing:border-box}
body{margin:auto;width:min(1280px,96vw);background:#121216;color:#efe9e1;font:16px/1.5 system-ui,sans-serif}
header,section,nav{display:flex;gap:8px;align-items:center}
header{margin:16px 0;justify-content:space-between;flex-wrap:wrap}
h1{font:normal clamp(20px,3vw,30px) Georgia,serif;margin:4px 0}
small,footer{color:#c3bcb3}
button,a{cursor:pointer;background:#232229;color:inherit;font:inherit;border:1px solid #59505c;
 padding:6px 12px;border-radius:4px;text-decoration:none}
button:hover,a:hover,[aria-pressed=true]{border-color:#e4bb82;color:#ffddad;background:#382e22}
#photo{display:block;width:100%;height:64vh;object-fit:contain;background:black;cursor:pointer}
nav{overflow-x:auto;padding:12px 0;scrollbar-color:#786653 transparent}
nav button{flex:0 0 156px;padding:4px;font-size:13px}
nav img{display:block;width:100%;aspect-ratio:16/9;object-fit:contain;margin-bottom:4px}
</style>
<header>
<div><small id="count"></small><h1 id="title" aria-live="polite"></h1></div>
<section>
<button id="prev" aria-label="Предыдущий ракурс">←</button>
<button id="before">До</button><button id="after">После</button>
<button id="next" aria-label="Следующий ракурс">→</button>
<a id="open" target="_blank" rel="noopener">PNG ↗</a>
</section>
</header>
<img id="photo" alt="">
<nav aria-label="Ракурсы">
<!--views-->
</nav>
<footer>← → сменить ракурс · Пробел или щелчок по снимку для сравнения</footer>
<script>
const by = id => document.getElementById(id);
const views = document.querySelectorAll('nav button');
let index = 0, side = 'after';
function show(i, mode = side) {
  views[index].setAttribute('aria-pressed', false);
  index = (i + views.length) % views.length;
  side = mode;
  const item = views[index];
  item.setAttribute('aria-pressed', true);
  item.scrollIntoView({block:'nearest', inline:'nearest'});
  by('count').textContent = 'BS2 Minecraft · Ракурс ' + (index + 1) + ' из ' + views.length;
  by('title').textContent = item.title;
  by('photo').alt = item.title + ' · ' + by(side).textContent;
  by('photo').src = by('open').href = item.dataset[side];
  for (const key of ['before','after']) by(key).setAttribute('aria-pressed', side === key);
}
views.forEach((v, i) => v.onclick = () => show(i));
by('prev').onclick = () => show(index - 1);
by('next').onclick = () => show(index + 1);
for (const key of ['before','after']) by(key).onclick = () => show(index, key);
by('photo').onclick = () => show(index, side === 'after' ? 'before' : 'after');
document.onkeydown = e => {
  if (e.altKey || e.ctrlKey || e.metaKey) return;
  if (e.key === 'ArrowLeft') show(index - 1);
  else if (e.key === 'ArrowRight') show(index + 1);
  else if (e.code === 'Space') { if (!e.repeat) by('photo').click(); }
  else return;
  e.preventDefault();
};
show(0);
</script></html>
"""


def build(pairs, out):
    views = {}
    for path in pairs.glob("*.png"):
        match = FRAME.fullmatch(path.name)
        if not match or path.is_symlink() or not path.is_file():
            raise ValueError(f"unexpected screenshot: {path}")
        number, map_id, x, y, side = match.groups()
        key = tuple(map(int, (number, map_id, x, y)))
        files = views.setdefault(key, {})
        if side in files:
            raise ValueError(f"duplicate screenshot: {path}")
        files[side] = path

    if not views:
        raise ValueError(f"no pairs in {pairs}")
    buttons = []
    for (number, map_id, x, y), files in sorted(views.items()):
        if len(files) != 2 or files['before'].samefile(files['after']):
            raise ValueError(f"expected a before and after screenshot for view {number}")
        before, after = (f"PNG/{files[key].name}" for key in ("before", "after"))
        buttons.append(f'<button title="Карта {map_id} · клетка ({x}, {y})" '
                       f'data-before="{before}" data-after="{after}">'
                       f'<img src="{after}" alt="" loading="lazy">{number} · Карта {map_id}</button>')

    out.mkdir(parents=True, exist_ok=False)
    images = out / "PNG"
    images.mkdir()
    for files in views.values():
        for path in files.values():
            shutil.copyfile(path, images / path.name)
    (out / "index.html").write_text(PAGE.replace("<!--views-->", "\n".join(buttons)), encoding="utf-8")
    return len(views)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pairs", type=Path, help="directory created by shot_pairs.py")
    parser.add_argument("out", type=Path, help="new gallery directory")
    args = parser.parse_args()
    try:
        count = build(args.pairs, args.out)
    except (OSError, ValueError) as error:
        parser.error(str(error))
    print(f"{count} pairs: {args.out / 'index.html'}")
