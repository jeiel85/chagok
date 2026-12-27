"""Turns the pictures in art/ into the game's resources.

python tools/art.py
The three court pictures (jack, queen, king: a squirrel, a rabbit, a bear on a plain cream ground) are made small as they are: on a card they sit in a rounded panel of that cream.
The pattern for the cards' backs is cut to a card's shape (5 by 7) from its middle.
"""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art"; RES = ROOT / "app/src/main/res/drawable-nodpi"
RES.mkdir(parents=True, exist_ok=True)
for name in ("jack", "queen", "king"):
    im = Image.open(ART / f"{name}.png").convert("RGB"); ground = im.getpixel((8, 8))
    out = RES / f"{name}.webp"; im.resize((288, 288), Image.LANCZOS).save(out, "WEBP", quality=88, method=6)
    print(f"{name}: ground #{ground[0]:02X}{ground[1]:02X}{ground[2]:02X}, {out.stat().st_size // 1024} KB")
im = Image.open(ART / "back.png").convert("RGB"); w, h = im.size; wide = int(h * 5 / 7)
out = RES / "back.webp"; im.crop(((w - wide) // 2, 0, (w - wide) // 2 + wide, h)).resize((300, 420), Image.LANCZOS).save(out, "WEBP", quality=88, method=6)
print(f"back: {out.stat().st_size // 1024} KB")
