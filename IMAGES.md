# Pokémon images: where they come from

The Pokémon images live in `composeApp/src/wasmJsMain/resources/images/pokemons/`, one PNG per Pokémon or form, named
after its image name (`PokemonName.imageName`, e.g. `rotom-wash`, `charizard-mega-y`):

- `sprite/`: the small image shown in lists, teams and replays.
- `artwork/`: the big official artwork.

Every platform loads them from the web app (alakastats.com), which serves these files: they are versioned and deployed
by the GitHub Action.

These files are the reference: they were picked one source at a time, by hand or by one-off scripts, and the mapping
`data-scripts/pokemon-sprites.yaml` doesn't follow them anymore (its sprite URLs are the old pokemondb ones).
**Don't run `download_pokemon_images.mcl` to update the sprites**: it would download every image again and replace the
high-resolution sprites by the old ones.

## Sprites

All the sprites share the same style, the official one of The Pokémon Company (flat colors, few details, thick
outlines). Other styles were tried and rejected: the HOME renders (PokeAPI, pokemondb) and the Scarlet/Violet sprites
of pokemondb.

| Source                                                                                         | Pokémon                                                                        |
|------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------|
| RK9 broadcast renders, hosted by pokeos                                                        | most Pokémon, in high resolution (805 sprites, commit dbaa453e), but no Mega   |
| pokeos' HOME sprites                                                                           | the other Pokémon (e.g. Abra, Celebi, Mega Mewtwo X and Y), only 128 px        |
| [Pokémon Championships](https://championships.pokemon.com) team lists                          | 15 Megas in high resolution, see below                                         |
| pokemondb                                                                                      | the other Megas, the old low-resolution sprites (about 136 px)                 |
| Pokémon Champions screenshots (Switch 2), cut out by hand                                      | Mega Heatran, Mega Tatsugiri (one sprite for its 4 forms)                      |
| their artwork, reduced                                                                         | Mega Darkrai, Magearna, Zeraora and Zygarde: no sprite found yet               |

### RK9 broadcast renders (most Pokémon)

The sprites of RK9, the site of the Pokémon tournaments, are good quality: they come from there. pokeos hosts them:

```text
https://s3.pokeos.com/pokeos-uploads/assets/pokemon/home/rk9/broadcast/<dex>[-<form>].png
```

- Only the Pokémon relevant to VGC, and **no Mega**.
- Forms: `-regional-a`, `-regional-g`, `-regional-h`, `-regional-p` for Alola, Galar, Hisui and Paldea
  (e.g. `128-regional-p-combat`), else the form itself (`479-wash`, `492-sky`, `741-pom-pom`, `916-female`,
  `1017-wellspring-mask`).

### pokeos' HOME sprites (the others)

```text
https://s3.pokeos.com/pokeos-uploads/assets/pokemon/home/<dex>[-<form>].png?v=3
https://s3.pokeos.com/pokeos-uploads/assets/pokemon/fallback/<dex>-mega.png?v=3
```

- The same style and naming as the RK9 renders, almost every Pokémon, but small: 128×128.
- WebP files served as `.png`: convert them to PNG.
- An unknown form can answer the image of its base form (e.g. `774-core` gives Minior-Meteor, `982-three-segment`
  gives Dudunsparce-Two-Segment): compare with `<dex>.png`.
- Not there: the Legends Z-A Megas (Darkrai, Heatran, Magearna, Zeraora, Zygarde, Tatsugiri).

### Pokémon Championships (Megas)

The RK9 renders have no Mega, so the high-resolution Megas come from the team lists of the official Pokémon
Championships site (e.g. a team of the 2026 Worlds), which draws them in the same style:

```text
https://championships.pokemon.com/static-assets/images/team-list/characters/<dex>[_<form>].webp
```

- `<dex>` without its leading zeros, `_<form>` (3 digits) only for a form other than `000`: `530.webp`,
  `479_002.webp` (Rotom-Wash), `254_001.webp` (Mega Sceptile).
- The ids are listed in `https://championships.pokemon.com/static-assets/deck-and-team/team-list-types.json`
  (`0254_001`), but only the Pokémon playable at the 2026 Worlds have an image (240 of its 1,446 ids, December 2026).
  The Pokémon added by regulation M-D, e.g. Heatran and Latios, have none yet, nor their Megas: worth checking again
  later.
- The list doesn't say which form is a Mega (`254_001` is only named "Sceptile"): look at the image. `678_001` is
  the female Meowstic, not its Mega.
- WebP images up to 3,000 px, without padding.

Taken from there (December 2026): Mega Raichu X (`26_002`) and Y (`26_003`), Mega Sceptile, Blaziken, Swampert,
Mawile, Metagross, Scolipede, Scrafty, Eelektross, Pyroar, Malamar, Barbaracle, Dragalge and Falinks. They were
converted to PNG, reduced to 1,024 px at most, and padded with `normalize_sprites.py`.

Mega Staraptor and Mega Floette were already in high resolution. The other Megas, e.g. Mega Charizard X and Y or Mega
Tyranitar, have no image on this site: they stay the old pokemondb ones.

### Adding or replacing a sprite

1. Take it from the first source of the table that has it, in the same style.
2. Convert it to PNG, named after the image name of the Pokémon.
3. Give it the same padding as the others:

   ```bash
   python3 normalize_sprites.py [folder]
   ```

   It needs Pillow and numpy (a virtualenv works). The folder defaults to the sprites folder; the sprites already
   normalized are left as they are.

## Sprites of Pokémon Champions (video recorder)

`recorder/champions-sprites/` holds the images the game draws on its team preview, one by species, named after its id
(e.g. `rotom-wash.png`, `mr.-mime.png`). The apps neither show nor ship them: `recorder_sprite_templates.py` makes
`sprites.bin` out of them, which the video recorder recognizes the Pokémon of the videos with.

They come from [pokeos' Champions assets](https://www.pokeos.com/fr/archive/assets/champions) (266 of the 290):

```text
https://s3.pokeos.com/pokeos-uploads/assets/pokemon/games/champions/<dex>[-<form>].png?v=3
```

- 128×128, same naming as the RK9 renders. **Keep their transparent margins**: the game always draws the whole image at
  the same place, so they tell where the Pokémon is. Never crop them nor run `normalize_sprites.py` on them.
- The list of those that exist: `https://api.pokeos.com/api/poke/game/assets?versionGroupCode=champions`.
- The 24 Pokémon it doesn't have (e.g. Heatran, Regidrago, Latios, Tatsugiri; December 2026) are pokeos' HOME sprites,
  see above, converted to PNG: they have the same size and margins.
- `shiny/<dex>[-<form>].png` are the shiny ones: not needed, the recorder tells the Pokémon by its types and shape.
- pokeos' terms (December 2026): personal, non-commercial use, no disruptive scraping.

For a new regulation: add the images of the new Pokémon, then run the script, which lists the Pokémon without one (it
needs Pillow):

```bash
python3 recorder_sprite_templates.py
```

## Artworks

The official artworks of the games, taken from [Poképédia](https://www.pokepedia.fr), by their French name:

```text
<Nom>[_(<Forme>)]-<JEU>.png
```

- `<JEU>` is the code of a game: `RB`, `RFVF`, `RS`, `E`, `DP`, `Pt`, `HGSS`, `NB`, `N2B2`, `XY`, `ROSA`, `SL`,
  `USUL`, `EB`, `LPA`, `EV`, `LPZA`.
- Not the other images of Poképédia: `-CA`, `-CM` (Café Mix), `-PMS` (manga), SSBU, HOME.
- Forms: `_d'Alola`, `_de_Galar`, `_de_Hisui`, `_de_Paldea`, `Méga-<Nom>`, `Primo-<Nom>`.
- PokeAPI's `official-artwork` folder was rejected: it mixes in HOME renders.
