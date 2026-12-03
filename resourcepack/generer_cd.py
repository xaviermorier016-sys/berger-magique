"""Texture du CD « GGEZ » (création originale). Usage : python3 generer_cd.py <resourcepack>"""
import sys, math, json, os, colorsys
from PIL import Image
r = sys.argv[1] if len(sys.argv) > 1 else "."
im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
c = 7.5
for y in range(16):
    for x in range(16):
        dx, dy = x - c, y - c
        d = math.hypot(dx, dy)
        if d > 7.6 or d < 1.4:
            continue
        ang = math.atan2(dy, dx)
        if d > 6.8:                                   # bord
            col = (150, 155, 165)
        elif d < 2.6:                                 # anneau central transparent-gris
            col = (200, 205, 215)
        elif d < 3.9:                                 # étiquette : violet / or
            col = (120, 40, 170) if (x + y) % 3 else (230, 190, 60)
        else:                                         # surface argentée avec reflets arc-en-ciel
            h = (ang / (2 * math.pi) + 0.15 * d / 7) % 1
            rr, gg, bb = colorsys.hsv_to_rgb(h, 0.35, 0.95)
            reflet = 0.75 + 0.25 * math.cos(2 * ang)
            col = tuple(int(255 * v * reflet) for v in (rr, gg, bb))
        if dx - dy > 4 and 4 < d < 6.6:               # trait de lumière
            col = (250, 250, 255)
        im.putpixel((x, y), col + (255,))
os.makedirs(f"{r}/assets/berger/textures/item", exist_ok=True)
im.save(f"{r}/assets/berger/textures/item/cd_ggez.png")
json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "berger:item/cd_ggez"}},
          open(f"{r}/assets/berger/models/item/cd_ggez.json", "w"), indent=1)
json.dump({"model": {"type": "minecraft:model", "model": "berger:item/cd_ggez"}},
          open(f"{r}/assets/berger/items/cd_ggez.json", "w"), indent=1)
im.resize((256, 256), Image.NEAREST).save(sys.argv[2] if len(sys.argv) > 2 else "/dev/null", "PNG")
print("ok")
