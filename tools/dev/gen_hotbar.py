"""Draws the mod's own hotbar (dark iron and blood red, in the spirit of BLACK SOULS II - no art of the game's).

    python tools/dev/gen_hotbar.py   ->  mod/src/main/resources/assets/minecraft/textures/gui/sprites/hud/hotbar*.png

Sizes as Minecraft 26.1's: hotbar 182x22 (9 slots of 20 px from x=1), selection 24x23, off-hand 29x24.
"""
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "mod/src/main/resources/assets/minecraft/textures/gui/sprites/hud"
IRON_DARK = (28, 24, 26, 255)
IRON = (62, 54, 52, 255)
IRON_LIGHT = (104, 90, 80, 255)
SLOT = (10, 8, 10, 205)
SLOT_EDGE = (36, 22, 24, 225)
BLOOD = (138, 22, 26, 255)
BLOOD_LIGHT = (200, 48, 44, 255)
BONE = (214, 196, 164, 255)


def frame(im, x0, y0, x1, y1, outer, inner):
    for x in range(x0, x1 + 1):
        im.putpixel((x, y0), outer); im.putpixel((x, y1), outer)
    for y in range(y0, y1 + 1):
        im.putpixel((x0, y), outer); im.putpixel((x1, y), outer)
    for x in range(x0 + 1, x1):
        im.putpixel((x, y0 + 1), inner)
    for y in range(y0 + 1, y1):
        im.putpixel((x0 + 1, y), inner)


def slot(im, x, y, w=20, h=20):
    for i in range(x, x + w):
        for j in range(y, y + h):
            im.putpixel((i, j), SLOT)
    for i in range(x, x + w):
        im.putpixel((i, y), SLOT_EDGE); im.putpixel((i, y + h - 1), SLOT_EDGE)
    for j in range(y, y + h):
        im.putpixel((x, j), SLOT_EDGE); im.putpixel((x + w - 1, j), SLOT_EDGE)


def hotbar():
    im = Image.new("RGBA", (182, 22), (0, 0, 0, 0))
    for x in range(1, 181):                     # (the iron between the slots)
        for y in range(1, 21):
            im.putpixel((x, y), IRON)
    frame(im, 0, 0, 181, 21, IRON_DARK, IRON_LIGHT)
    for x in range(2, 180):
        im.putpixel((x, 20), IRON)
    for y in range(2, 20):
        im.putpixel((180, y), IRON)
    for k in range(9):
        slot(im, 1 + k * 20 + 1, 2, 18, 18)
        if k:                                   # a rivet between slots, in blood red
            x = 1 + k * 20
            for y in range(2, 20):
                im.putpixel((x, y), IRON)
            im.putpixel((x, 10), BLOOD); im.putpixel((x, 11), BLOOD)
    return im


def selection():
    im = Image.new("RGBA", (24, 23), (0, 0, 0, 0))
    frame(im, 0, 0, 23, 22, (20, 4, 6, 255), BLOOD_LIGHT)
    for x in range(2, 22):
        im.putpixel((x, 21), BLOOD)
    for y in range(2, 21):
        im.putpixel((22, y), BLOOD)
    for p in [(1, 1), (22, 1), (1, 21), (22, 21)]:       # bone corners
        im.putpixel(p, BONE)
    return im


def offhand(left):
    im = Image.new("RGBA", (29, 24), (0, 0, 0, 0))
    x0 = 0 if left else 7
    frame(im, x0, 1, x0 + 21, 22, IRON_DARK, IRON_LIGHT)
    slot(im, x0 + 2, 3, 18, 18)
    return im


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    hotbar().save(OUT / "hotbar.png")
    selection().save(OUT / "hotbar_selection.png")
    offhand(True).save(OUT / "hotbar_offhand_left.png")
    offhand(False).save(OUT / "hotbar_offhand_right.png")
    print("->", OUT)
