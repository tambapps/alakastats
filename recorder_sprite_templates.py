#!/usr/bin/env python3
"""
Write the sprites the video recorder recognizes the opponent's team preview with (recorder's SpriteMatcher).

For each Pokémon of the Champions Pokédex but the Megas (the team preview shows the base forms), its sprite is cut to
its opaque pixels and shrunk to the height the recorder compares at. They are written one after the other: the length
of the species id, the id in UTF-8, the width and the height, then the RGBA bytes, the colors not multiplied by the
alpha.

Run it again when sprites change. Needs Pillow.

Usage:
  python3 recorder_sprite_templates.py
"""

import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).parent
POKEDEX = ROOT / "composeApp/src/commonMain/composeResources/files/pokedex/champions.json"
SPRITES = ROOT / "composeApp/src/wasmJsMain/resources/images/pokemons/sprite"
OUTPUT = ROOT / "composeApp/src/videoRecorderMain/composeResources/files/recorder/sprites.bin"
# SpriteMatcher.CELL_HEIGHT
HEIGHT = 40
# the sprites named otherwise than the species (PokemonImageNames.kt)
IMAGE_NAMES = {"sirfetch’d": "sirfetch-d"}
# the sizes of Gourgeist: the same sprite, only bigger or smaller, recognized as Gourgeist
SAME_AS_BASE = {"gourgeist-small", "gourgeist-large", "gourgeist-super"}


def template(path: Path) -> Image.Image:
    image = Image.open(path).convert("RGBA")
    # the opaque pixels only
    box = image.getchannel("A").point(lambda a: 255 if a > 128 else 0).getbbox()
    image = image.crop(box)
    width = max(1, round(HEIGHT * image.width / image.height))
    # shrunk with the colors multiplied by the alpha, for the transparent pixels not to darken the edges
    return image.convert("RGBa").resize((width, HEIGHT), Image.Resampling.BOX).convert("RGBA")


def main():
    species = [s for s in json.loads(POKEDEX.read_text())["species"] if not s.get("isMega")]
    out = bytearray()
    missing = []
    for s in species:
        if s["id"] in SAME_AS_BASE:
            continue
        path = SPRITES / f"{IMAGE_NAMES.get(s['id'], s['id'].replace('’', chr(39)))}.png"
        if not path.exists():
            missing.append(s["id"])
            continue
        image = template(path)
        species_id = s["id"].encode()
        out += bytes([len(species_id)]) + species_id + bytes([image.width, image.height]) + image.tobytes()
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_bytes(out)
    count = len(species) - len(missing) - len(SAME_AS_BASE)
    print(f"{count} sprites, {len(out)} bytes, in {OUTPUT.relative_to(ROOT)}")
    if missing:
        print(f"no sprite for {', '.join(missing)}")


if __name__ == "__main__":
    main()
