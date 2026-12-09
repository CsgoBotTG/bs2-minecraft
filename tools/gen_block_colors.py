"""Block palette for to_schem.py: the mean colour of each vanilla block's top and side textures.

Reads the textures from a Minecraft client jar (not shipped here) and writes block_colors.json (numbers only):
    python gen_block_colors.py path/to/minecraft_client.26.1.2.jar
In the cloud session the jar is at /root/.config/minecraft-dev-mcp/jars/ (downloaded by the minecraft-dev MCP server).
Only full, opaque, untinted cubes that look fine as terrain are listed (no ores, light sources, leaves, grass tops).
"""
import io, json, sys, zipfile
from pathlib import Path
from PIL import Image

COLOURS = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'light_gray', 'cyan',
           'purple', 'blue', 'brown', 'green', 'red', 'black']
WOODS = ['oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'mangrove', 'cherry', 'pale_oak']

# block id -> (top texture, side texture); a plain name means the same texture on every face
BLOCKS = {
    'stone': 'stone', 'cobblestone': 'cobblestone', 'mossy_cobblestone': 'mossy_cobblestone',
    'smooth_stone': ('smooth_stone', 'smooth_stone_slab_side'), 'stone_bricks': 'stone_bricks',
    'mossy_stone_bricks': 'mossy_stone_bricks', 'cracked_stone_bricks': 'cracked_stone_bricks',
    'chiseled_stone_bricks': 'chiseled_stone_bricks', 'andesite': 'andesite', 'polished_andesite': 'polished_andesite',
    'diorite': 'diorite', 'polished_diorite': 'polished_diorite', 'granite': 'granite', 'polished_granite': 'polished_granite',
    'deepslate': ('deepslate_top', 'deepslate'), 'cobbled_deepslate': 'cobbled_deepslate',
    'polished_deepslate': 'polished_deepslate', 'deepslate_bricks': 'deepslate_bricks', 'deepslate_tiles': 'deepslate_tiles',
    'cracked_deepslate_bricks': 'cracked_deepslate_bricks', 'tuff': 'tuff', 'polished_tuff': 'polished_tuff',
    'tuff_bricks': 'tuff_bricks', 'calcite': 'calcite', 'dripstone_block': 'dripstone_block',
    'dirt': 'dirt', 'coarse_dirt': 'coarse_dirt', 'rooted_dirt': 'rooted_dirt', 'podzol': ('podzol_top', 'podzol_side'),
    'mycelium': ('mycelium_top', 'mycelium_side'), 'mud': 'mud', 'packed_mud': 'packed_mud', 'mud_bricks': 'mud_bricks',
    'moss_block': 'moss_block', 'pale_moss_block': 'pale_moss_block', 'clay': 'clay', 'gravel': 'gravel',
    'sand': 'sand', 'red_sand': 'red_sand', 'sandstone': ('sandstone_top', 'sandstone'),
    'cut_sandstone': ('sandstone_top', 'cut_sandstone'), 'smooth_sandstone': 'sandstone_top',
    'red_sandstone': ('red_sandstone_top', 'red_sandstone'), 'cut_red_sandstone': ('red_sandstone_top', 'cut_red_sandstone'),
    'snow_block': 'snow', 'packed_ice': 'packed_ice', 'blue_ice': 'blue_ice',
    'bricks': 'bricks', 'nether_bricks': 'nether_bricks', 'red_nether_bricks': 'red_nether_bricks',
    'quartz_block': ('quartz_block_top', 'quartz_block_side'), 'smooth_quartz': 'quartz_block_bottom',
    'quartz_bricks': 'quartz_bricks', 'bone_block': ('bone_block_top', 'bone_block_side'),
    'blackstone': ('blackstone_top', 'blackstone'), 'polished_blackstone': 'polished_blackstone',
    'polished_blackstone_bricks': 'polished_blackstone_bricks', 'basalt': ('basalt_top', 'basalt_side'),
    'polished_basalt': ('polished_basalt_top', 'polished_basalt_side'), 'smooth_basalt': 'smooth_basalt',
    'netherrack': 'netherrack', 'soul_soil': 'soul_soil', 'end_stone': 'end_stone', 'end_stone_bricks': 'end_stone_bricks',
    'purpur_block': 'purpur_block', 'prismarine': 'prismarine', 'prismarine_bricks': 'prismarine_bricks',
    'dark_prismarine': 'dark_prismarine', 'obsidian': 'obsidian', 'crying_obsidian': 'crying_obsidian',
    'terracotta': 'terracotta', 'hay_block': ('hay_block_top', 'hay_block_side'),
    'bookshelf': ('oak_planks', 'bookshelf'), 'copper_block': 'copper_block', 'exposed_copper': 'exposed_copper',
    'weathered_copper': 'weathered_copper', 'oxidized_copper': 'oxidized_copper', 'amethyst_block': 'amethyst_block',
    'sculk': 'sculk', 'resin_bricks': 'resin_bricks', 'nether_wart_block': 'nether_wart_block',
    'warped_wart_block': 'warped_wart_block', 'crimson_nylium': ('crimson_nylium', 'crimson_nylium_side'),
    'warped_nylium': ('warped_nylium', 'warped_nylium_side'), 'honeycomb_block': 'honeycomb_block',
    'dried_kelp_block': ('dried_kelp_top', 'dried_kelp_side'), 'bamboo_planks': 'bamboo_planks',
    'crimson_planks': 'crimson_planks', 'warped_planks': 'warped_planks', 'crimson_stem': ('crimson_stem_top', 'crimson_stem'),
    'warped_stem': ('warped_stem_top', 'warped_stem'), 'mushroom_stem': 'mushroom_stem',
    'brown_mushroom_block': 'brown_mushroom_block', 'red_mushroom_block': 'red_mushroom_block',
}
for w in WOODS:
    BLOCKS[f'{w}_planks'] = f'{w}_planks'
    BLOCKS[f'{w}_log'] = (f'{w}_log_top', f'{w}_log')
    BLOCKS[f'stripped_{w}_log'] = (f'stripped_{w}_log_top', f'stripped_{w}_log')
for c in COLOURS:
    BLOCKS[f'{c}_concrete'] = f'{c}_concrete'
    BLOCKS[f'{c}_terracotta'] = f'{c}_terracotta'
    BLOCKS[f'{c}_wool'] = f'{c}_wool'


def mean_colour(jar, name):
    data = jar.read(f'assets/minecraft/textures/block/{name}.png')
    im = Image.open(io.BytesIO(data)).convert('RGBA')
    if im.height > im.width:                      # animated strip: first frame
        im = im.crop((0, 0, im.width, im.width))
    data = im.get_flattened_data() if hasattr(im, "get_flattened_data") else im.getdata()
    px = [p for p in data if p[3] >= 128]
    n = len(px)
    return [round(sum(p[k] for p in px) / n) for k in range(3)]


def main(jar_path, out='block_colors.json'):
    jar = zipfile.ZipFile(jar_path)
    out_data, skipped = {}, []
    for block, tex in sorted(BLOCKS.items()):
        top, side = (tex, tex) if isinstance(tex, str) else tex
        try:
            out_data[f'minecraft:{block}'] = {'top': mean_colour(jar, top), 'side': mean_colour(jar, side)}
        except KeyError:
            skipped.append(block)
    Path(out).write_text(json.dumps({'source': Path(jar_path).name, 'blocks': out_data}, indent=1) + '\n')
    print(f'{len(out_data)} blocks -> {out}' + (f'; skipped (no texture): {skipped}' if skipped else ''))


if __name__ == '__main__':
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    main(sys.argv[1], *(sys.argv[2:3]))
