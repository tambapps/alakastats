#!/usr/bin/env python3
"""
Write the sprites the video recorder recognizes the opponent's team preview with (recorder's SpriteMatcher).

They are made from recorder/champions-sprites: the images Pokémon Champions draws on the team preview, one by species,
named after its id. They are only used here, the apps ship the file written (see IMAGES.md for where they come from).

The game always draws the whole 128 x 128 image at the same place, transparent margins included: they're kept as the
place of the sprite. For each Pokémon of the Champions Pokédex but the Megas (the team preview shows the base forms), the
image is shrunk to the size the recorder compares at, then cut to its visible pixels. They are written one after the
other: the length of the species id, the id in UTF-8, the left and the top of the cut in the image, its width and height,
then its RGBA bytes, the colors not multiplied by the alpha.

Run it again when the images change, e.g. for a new regulation. Needs Pillow.

Usage:
  python3 recorder_sprite_templates.py
"""

import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).parent
POKEDEX = ROOT / "composeApp/src/commonMain/composeResources/files/pokedex/champions.json"
SPRITES = ROOT / "recorder/champions-sprites"
OUTPUT = ROOT / "composeApp/src/videoRecorderMain/composeResources/files/recorder/sprites.bin"
# of the images of the game: any other size would mean other margins, so another place
IMAGE_SIZE = (128, 128)
# SpriteMatcher.IMAGE_SIZE
SIZE = 52
# the sizes of Gourgeist: the same sprite, only bigger or smaller, recognized as Gourgeist
SAME_AS_BASE = {"gourgeist-small", "gourgeist-large", "gourgeist-super"}


def template(path: Path) -> tuple[Image.Image, int, int]:
    """the image shrunk and cut to its visible pixels, and where they are in it"""
    image = Image.open(path).convert("RGBA")
    if image.size != IMAGE_SIZE:
        raise SystemExit(f"{path.relative_to(ROOT)} is {image.width} x {image.height}: not an image of the game")
    # shrunk with the colors multiplied by the alpha, for the transparent pixels not to darken the edges
    image = image.convert("RGBa").resize((SIZE, SIZE), Image.Resampling.BOX).convert("RGBA")
    # some images have a halo that can't be seen
    left, top, right, bottom = image.getchannel("A").point(lambda a: 255 if a > 25 else 0).getbbox()
    return image.crop((left, top, right, bottom)), left, top


def main():
    species = [s for s in json.loads(POKEDEX.read_text())["species"] if not s.get("isMega")]
    out = bytearray()
    count = 0
    missing = []
    for s in species:
        if s["id"] in SAME_AS_BASE:
            continue
        path = SPRITES / f"{s['id'].replace('’', chr(39))}.png"
        if not path.exists():
            missing.append(s["id"])
            continue
        image, left, top = template(path)
        species_id = s["id"].encode()
        out += bytes([len(species_id)]) + species_id + bytes([left, top, image.width, image.height]) + image.tobytes()
        count += 1
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_bytes(out)
    print(f"{count} sprites, {len(out)} bytes, in {OUTPUT.relative_to(ROOT)}")
    if missing:
        print(f"no sprite for {', '.join(missing)}")


if __name__ == "__main__":
    main()
