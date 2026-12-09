"""Phase 2: a map exported by export-map.mjs (out/maps/MapNNN.json) -> MapNNN.schem for WorldEdit, in vanilla blocks.

    pip install -r requirements.txt
    python to_schem.py ../out/maps/Map044.json [more.json ...] [--scale 2] [--out ../schematics]
    python to_schem.py --verify ../schematics/Map044.schem
    --preview: also write MapNNN_preview.png - the blocks seen from above, shaded by height (a check without the game)

Scale: 1 tile = SCALE x SCALE blocks, heights (in tiles) x SCALE too. Map x -> Minecraft +X, map y (down) -> +Z.
Height 0 (the map's usual floor) is y = 0: one stands at y 0, the floor's top block is y -1.

What each cell becomes (cell fields: CLAUDE.md 4.1):
  floor          a column whose top block is the cell's colour (what the game draws there beneath the characters)
  solid          a column from its base to its top (the VR mod's heights); body by the side colour, top block by the top
  pit            nothing down to the pit's floor, one block of black there
  empty          nothing (the void around a map)
  water (A1)     a water block at the surface
  prop           a passable-looking cell the original blocks (a barrel, a trunk): one tile high column of its colour
  region 50      BLACK SOULS II's invisible wall: barrier blocks, 3 high
  markers        carpets on the floor: magenta = exit (Transfer Player), red = battle event, lime = arrival point;
                 a campfire where a bonfire event stands
Colours -> blocks: nearest vanilla block by CIE Lab distance (block_colors.json, from gen_block_colors.py).
This is the preview look (CLAUDE.md 9.2); the mod itself will use the original tiles as textures.
"""
import argparse, json, math, sys, time
from pathlib import Path

HERE = Path(__file__).resolve().parent
A1, A2 = 2048, 2816
BLOCK_REGIONS = {50}
FALLBACK = {'floor': 'minecraft:coarse_dirt', 'solid': 'minecraft:stone', 'prop': 'minecraft:spruce_planks'}
MARK = {'exit': 'minecraft:magenta_carpet', 'battle': 'minecraft:red_carpet', 'seed': 'minecraft:lime_carpet',
        'bonfire': 'minecraft:campfire'}


def is_water(t):
    return A1 <= t < A2 and not (A1 + 96 <= t < A1 + 192)


# --- colour -> block ---------------------------------------------------------------------------------------------
def _lab(rgb):
    def lin(c):
        c /= 255
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = (lin(v) for v in rgb)
    x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    f = lambda t: t ** (1 / 3) if t > 216 / 24389 else (24389 / 27 * t + 16) / 116
    fx, fy, fz = f(x), f(y), f(z)
    return 116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)


class Palette:
    def __init__(self, path=HERE / 'block_colors.json'):
        blocks = json.loads(Path(path).read_text())['blocks']
        self.faces = {face: [(b, _lab(c[face])) for b, c in blocks.items()] for face in ('top', 'side')}
        self.cache = {}

    def pick(self, rgb, face='top'):
        key = (tuple(rgb), face)
        if key not in self.cache:
            l0 = _lab(rgb)
            self.cache[key] = min(self.faces[face], key=lambda bc: sum((a - b) ** 2 for a, b in zip(l0, bc[1])))[0]
        return self.cache[key]


# --- map -> blocks -----------------------------------------------------------------------------------------------
def build(m, scale=2, palette=None):
    """-> (blocks: dict (x, y, z) -> block id, stats)"""
    pal = palette or Palette()
    w, h, cells = m['width'], m['height'], m['cells']
    at = lambda x, y: cells[y * w + x] if 0 <= x < w and 0 <= y < h else None
    hb = lambda v: math.floor(v * scale + 0.5)          # tiles -> blocks
    tile_col = m.get('tileColors', {})
    stats = {'fallback': 0}

    def top_of(c):
        """y of the highest block of the cell's own column (None: nothing there)"""
        if c is None or c.get('empty'):
            return None
        if c['pit']:
            return hb(c['floor'] if c['floor'] is not None else -4) - 1
        if c['solid']:
            return max(hb(c.get('top') or 0), hb(c.get('base') or 0) + 1) - 1
        return hb(c['floor'] or 0) - 1

    blocks = {}

    def column(cx, cy, y0, y1, block, top_block=None):
        for yy in range(y0, y1 + 1):
            b = top_block if (top_block and yy == y1) else block
            for dx in range(scale):
                for dz in range(scale):
                    blocks[(cx * scale + dx, yy, cy * scale + dz)] = b

    for c in cells:
        if c.get('empty'):
            continue
        x, y = c['x'], c['y']
        own_top = top_of(c)
        # down to the lowest neighbouring surface, so no gap shows from the side
        neigh = [top_of(at(x + dx, y + dy)) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))]
        lowest = min([v for v in neigh if v is not None] + [own_top])
        rgb = c.get('rgb')
        if c['pit']:
            column(x, y, own_top, own_top, 'minecraft:black_concrete')
            continue
        if c['solid']:
            base = hb(c.get('base') or 0) - 1                   # (the ground under the wall's foot)
            if rgb:
                body, top_block = pal.pick(rgb, 'side'), pal.pick(rgb, 'top')
            else:
                body = top_block = FALLBACK['solid']; stats['fallback'] += 1
            column(x, y, min(lowest, base), own_top, body, top_block)
            continue
        # floor
        if rgb:
            ground = pal.pick(rgb, 'top')
        else:
            ground = FALLBACK['floor']; stats['fallback'] += 1
        water = is_water(c['tiles'][0]) and not c['pass']
        column(x, y, min(lowest, own_top - 1), own_top, ground, 'minecraft:water' if water else None)
        stand = own_top + 1
        if c['region'] in BLOCK_REGIONS:
            column(x, y, stand, stand + 2, 'minecraft:barrier')
        elif not c['pass'] and not water:
            deco = next((t for t in (c['tiles'][2], c['tiles'][1]) if t and 0 < t < 1536 and tile_col.get(str(t))), None)
            col = tile_col[str(deco)][:3] if deco else rgb
            column(x, y, stand, stand + scale - 1, pal.pick(col, 'side') if col else FALLBACK['prop'])
            stats['props'] = stats.get('props', 0) + 1

    # markers on the floor (only where nothing stands)
    def mark(x, y, block, one=False):
        c = at(x, y)
        if c is None or c['solid'] or c['pit'] or c.get('empty'):
            return
        stand = top_of(c) + 1
        for dx in range(1 if one else scale):
            for dz in range(1 if one else scale):
                k = (x * scale + dx, stand, y * scale + dz)
                if k not in blocks:
                    blocks[k] = block
    for ev in m['events']:
        if 'bonfire' in ev['kinds']:
            mark(ev['x'], ev['y'], MARK['bonfire'], one=True)
        elif 'exit' in ev['kinds']:
            mark(ev['x'], ev['y'], MARK['exit'])
        elif 'battle' in ev['kinds']:
            mark(ev['x'], ev['y'], MARK['battle'])
    for sx, sy in m.get('seeds', []):
        mark(sx, sy, MARK['seed'])
    stats['blocks'] = len(blocks)
    return blocks, stats


def save(blocks, out_dir, name):
    import mcschematic
    schem = mcschematic.MCSchematic()
    for pos, b in blocks.items():
        schem.setBlock(pos, b)
    out_dir.mkdir(parents=True, exist_ok=True)
    schem.save(str(out_dir), name, mcschematic.Version.JE_1_21_5)
    return out_dir / f'{name}.schem'


# --- check a written file --------------------------------------------------------------------------------------
def verify(path):
    """Read the .schem back: size, palette, how many blocks are not air. -> dict"""
    import nbtlib
    root = nbtlib.load(str(path))
    s = root.get('Schematic', root)                      # Sponge v3 nests everything under "Schematic"
    w, h, l = int(s['Width']), int(s['Height']), int(s['Length'])
    blk = s.get('Blocks', s)
    pal = {int(v): str(k) for k, v in blk['Palette'].items()}
    data = bytes(b & 0xff for b in blk.get('Data', blk.get('BlockData')))
    vals, i = [], 0
    while i < len(data):                                 # varints
        v = shift = 0
        while True:
            b = data[i]; i += 1
            v |= (b & 0x7f) << shift; shift += 7
            if not b & 0x80:
                break
        vals.append(v)
    assert len(vals) == w * h * l, f'{len(vals)} block entries for a {w}x{h}x{l} volume'
    air = [k for k, n in pal.items() if n.startswith('minecraft:air')]
    solid = sum(1 for v in vals if v not in air)
    return {'file': str(path), 'size': [w, h, l], 'palette': len(pal), 'blocks': solid, 'version': int(s['Version'])}


def preview(blocks, path, palette_file=HERE / 'block_colors.json', px=3):
    """Top-down picture of the built blocks: each column's highest block in its top colour, lit from the north-west."""
    from PIL import Image
    cols = {b: tuple(c['top']) for b, c in json.loads(Path(palette_file).read_text())['blocks'].items()}
    cols.update({'minecraft:water': (48, 82, 200), 'minecraft:magenta_carpet': (199, 78, 189),
                 'minecraft:red_carpet': (160, 39, 34), 'minecraft:lime_carpet': (112, 185, 25)})
    top = {}
    for (x, y, z), b in blocks.items():
        if b == 'minecraft:barrier':
            continue
        if (x, z) not in top or y > top[(x, z)][0]:
            top[(x, z)] = (y, b)
    xs = [k[0] for k in top]; zs = [k[1] for k in top]
    W, L = max(xs) + 1, max(zs) + 1
    ys = [v[0] for v in top.values()]; lo, hi = min(ys), max(ys)
    im = Image.new('RGB', (W * px, L * px), (20, 12, 24))
    for (x, z), (y, b) in top.items():
        c = cols.get(b, (255, 0, 255))
        n = top.get((x - 1, z - 1), (y, None))[0]                 # light from the north-west: brighter where higher
        k = 1.0 + max(-0.35, min(0.35, (y - n) * 0.12)) + 0.25 * ((y - lo) / max(1, hi - lo) - 0.5)
        im.paste(tuple(max(0, min(255, int(v * k))) for v in c), (x * px, z * px, x * px + px, z * px + px))
    im.save(path)
    return path


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('inputs', nargs='+', help='MapNNN.json from export-map.mjs (or .schem files with --verify)')
    ap.add_argument('--scale', type=int, default=2, help='blocks per tile (default 2)')
    ap.add_argument('--out', type=Path, default=HERE.parent / 'schematics', help='output folder (git-ignored)')
    ap.add_argument('--verify', action='store_true', help='only check .schem files')
    ap.add_argument('--preview', action='store_true', help='also write MapNNN_preview.png (top-down view of the blocks)')
    a = ap.parse_args()
    if a.verify:
        for p in a.inputs:
            print(verify(Path(p)))
        return
    pal = Palette()
    for p in a.inputs:
        t0 = time.time()
        m = json.loads(Path(p).read_text())
        blocks, stats = build(m, a.scale, pal)
        out = save(blocks, a.out, Path(p).stem)
        if a.preview:
            preview(blocks, a.out / f'{Path(p).stem}_preview.png')
        v = verify(out)
        assert v['blocks'] == stats['blocks'], (v, stats)
        print(f"{out.name}: {v['size'][0]}x{v['size'][1]}x{v['size'][2]} (WxHxL), {v['blocks']} blocks, "
              f"{v['palette']} block types, {stats['fallback']} cells without colour, {stats.get('props', 0)} props, "
              f"{out.stat().st_size // 1024} KB, {time.time() - t0:.1f} s  [{m['name']}]")


if __name__ == '__main__':
    sys.exit(main())
