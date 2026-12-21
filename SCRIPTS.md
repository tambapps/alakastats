# Data scripts

The data files bundled with the app, in `composeApp/src/commonMain/composeResources/files/`, are generated or completed
by scripts living in `data-scripts/`: [Marcel](https://github.com/tambapps/marcel) scripts run with `marcl`, and the
Node.js generator of the Pokédex. They are meant to be run from that folder:

```bash
cd data-scripts
```

The scripts and their sources are kept out of `composeResources`, as everything in it is bundled in the apps: only the
JSON files the app reads go there.

The YAML files the scripts read (`pokemon-sprites.yaml`, `items-mapping.yaml`, `moves.yaml`) are ignored by git: they
only exist on the machine maintaining the data, in `data-scripts/`. The app only reads the JSON files generated from
them, which are versioned.

## `yaml_to_json.mcl`: a YAML mapping to its JSON

```bash
marcl yaml_to_json.mcl <file.yaml>
```

Writes the JSON of a YAML file to the app's resources, with the same name (`pokemon-sprites.yaml` gives
`composeResources/files/pokemon-sprites.json`).
Used after editing one of the YAML mappings:

| YAML (source, not versioned) | JSON (read by the app)  | Content                                                |
|------------------------------|-------------------------|--------------------------------------------------------|
| `pokemon-sprites.yaml`       | `pokemon-sprites.json`  | the name, sprite and artwork URLs of each Pokémon/form |
| `items-mapping.yaml`         | `items-mapping.json`    | the name and sprite URL of each item                   |
| `moves.yaml`                 | `moves.json`            | the name, category and type of each move               |

The key of an entry is the image name of the Pokémon (e.g. `lucario-mega-z`), the one the app builds from its name.

## `download_pokemon_images.mcl`: the Pokémon images of the web app

```bash
marcl download_pokemon_images.mcl pokemon-sprites.yaml
```

Downloads the sprite and the artwork of every Pokémon of the mapping, to
`composeApp/src/wasmJsMain/resources/images/pokemons/sprite/<key>.png` and `.../artwork/<key>.png`: the web app serves
these images, and every platform loads them from it (alakastats.com), not from the URLs of the mapping.

- Every image is downloaded again, overwriting the existing ones.
- **Don't use it for the sprites anymore**: the mapping still has the old pokemondb URLs, while the sprites were
  replaced by high-resolution ones from other sources. See [IMAGES.md](./IMAGES.md).
- A URL answering an error is printed and skipped, any other failure stops the script.
- The output folder is an absolute path of the script, to update if the repository is cloned elsewhere.
- The images are versioned, for the GitHub Action deploying the web app: commit the new and changed ones.

## `download_pokemon_items.mcl`: the item images of the web app

```bash
marcl download_pokemon_items.mcl items-mapping.yaml
```

The same for items: downloads the `spriteUrl` of every item of the mapping to
`composeApp/src/wasmJsMain/resources/images/items/<key>.png`, with the same behaviors as the Pokémon images (its
progress says "pokemons", but counts items).

## `ncp_sets_to_json.mcl`: the damage calc's preset sets

```bash
marcl ncp_sets_to_json.mcl <path to NCP-VGC-Damage-Calculator>/script_res/setdex_ncp-g10.js [output file]
```

Converts the Pokémon Champions sets of the [Nerd of Now damage calculator](https://github.com/nerd-of-now/NCP-VGC-Damage-Calculator)
into `composeResources/files/sets/champions.json` (or the given output file), the sets the damage calc proposes for a Pokémon.

- The source is a JS file (`var SETDEX_GEN10 = {...}`), with comments and trailing commas: the script cleans it up into
  JSON before reading it.
- The output has, for each species, its sets in the source's order: the first one is applied when the species is picked.
- A set without ability in the source gets an empty one, the app then using the species' default ability (like the
  source).
- The sets picked by hand in `data-scripts/curated-sets.json` (already in the output's format) are added after NCP's:
  the Pokémon NCP has no set for (e.g. Greninja-Bond), and more sets of the meta Pokémon. Edit that file, never the
  output, which the script rewrites.
- `PokedexFileTest.everyLegalPokemonHasAPresetSet` checks that every Pokémon of the regulation has at least one set:
  add the missing ones to `curated-sets.json`.
- `PresetSetsFileTest` checks the result: every species can be picked in the damage calc, and every ability, item and
  move is known to Champions. A failure lists every problem.
- The sets are MIT licensed: `sets/NCP-LICENSE` must stay next to them.

### Updating the sets

When Nerd of Now publishes new sets (e.g. for a new regulation):

```bash
git -C <path to NCP-VGC-Damage-Calculator> pull
cd data-scripts
marcl ncp_sets_to_json.mcl <path to NCP-VGC-Damage-Calculator>/script_res/setdex_ncp-g10.js
cd -
./gradlew :composeApp:wasmJsBrowserTest --tests "*PresetSetsFileTest*"
```

Then commit and push `sets/champions.json` to `main`, and run the "Deploy the web app" workflow: the apps fetch it from
alakastats.com, so the new sets are used without releasing a new version (the bundled file being the fallback when
offline).

## `generate_pokedex.js`: the Pokédex of the current Champions format

```bash
node generate_pokedex.js [path to pokemon-showdown] [path to pokeapi]/data/v2/csv [format id]
```

Generates `composeResources/files/pokedex/champions.json`, read by `LocalPokedexRepository`: every Pokémon legal in the
format (by default the Showdown id of the `current` regulation of `formats/index.json`), its types, base stats, abilities (the hidden one apart) and movepool,
and the moves, abilities, items and types, with their English and French names and descriptions. The app keeps it in
memory, with indexes for its queries (`Pokedex`).

It needs [Node.js](https://nodejs.org) and two checkouts, siblings of the alakastats one by default:

- [Pokémon Showdown](https://github.com/smogon/pokemon-showdown), the source of the game data, built (`node build` in
  its folder). The script uses Showdown's own `Dex` on the format (which applies its mod, e.g. `data/mods/champions`)
  and team validator (which decides what a Pokémon learns): Showdown's rules aren't reimplemented.
- [PokéAPI](https://github.com/PokeAPI/pokeapi), for its CSVs (`data/v2/csv`, a sparse checkout is enough): the French
  names and descriptions. Showdown's French translations come next, then `pokedex-fr-overrides.json`.

What it does with the data:

- A Mega is an entry of its own (its stats, types and ability), learning the moves of the form it mega evolves from,
  with its Mega Stone.
- Forms only taken in battle (e.g. Morpeko-Hangry, Aegislash-Blade) are entries of their own, flagged `isBattleOnly`:
  shown among the forms of their Pokémon's sheet, not in the lists, as no team can have them. Every form has the
  `baseSpecies` it is a form of, even when that species isn't legal (e.g. Floette for Floette-Eternal), the forms of a
  Pokémon being the ones of its species. Cosmetic forms (e.g. Vivillon-Polar, or any form playing exactly like its base
  form) are listed in the `cosmeticForms` of their base form.
- A move's PP are its PP in battle, computed like the format's mod does (Champions: 5 gives 8, 10 gives 12, 15 gives
  16), and its `classifications` the families some abilities and items act on: Showdown's flags (punching, sound,
  dance, slicing, wind, powder, ball & bomb, pulse, biting, healing), the moves Damp prevents (explosive) and the ones
  Aroma Veil protects from (mental), read from these abilities.
- `championsModified` tells a move, ability or item Champions changed (its legality and the PP cap left aside). The
  English descriptions are Showdown's Champions ones; the French description of a modified entry is left out (null)
  unless PokéAPI has the one of Champions, the others describing the main games' version.
- The ids (and the references between entries) are the names of the app: Showdown's English names normalized like
  `PokemonNormalizer.normalize` does, e.g. `charizard-mega-y`, `trick-room`, `king's-rock`. `Pokedex` finds an entry
  by its normalized name, else by its name without case, accents and punctuation (`King’s Shield`, `Kings Shield`).
- The JSON has one line per entry, for a regulation's changes to be read in its diff, and its `meta` gives the format
  and the commits of Showdown and PokéAPI it was generated from.

The script fails without writing anything when something is missing, listing every problem: a Pokémon, move, ability,
item or type without French name, which `pokedex-fr-overrides.json` completes (`species`, `moves`, `abilities`,
`items`, `types`, by Showdown id, e.g. `charizardmegay`), along with the PokéAPI identifiers of the forms Showdown names otherwise
(`pokeApiIds`, e.g. `tauros-paldea-combat-breed`). `PokedexFileTest` checks the result: every entry has its names, a
Mega learns its base form's moves, the stats and types agree with the damage calc's data, and the preset sets only use
moves their Pokémon learn.

### Updating the Pokédex for a new regulation

```bash
git -C <path to pokemon-showdown> pull
(cd <path to pokemon-showdown> && node build)
git -C <path to pokeapi> pull
cd data-scripts
node generate_pokedex.js
cd -
./gradlew :composeApp:wasmJsBrowserTest --tests "*Pokedex*"
```

First declare the new regulation as the `current` one of `formats/index.json` (see below): the script generates the
Pokédex of its Showdown id, and `PokedexFileTest` expects the Pokédex to be the current regulation's. Review the diff of
`pokedex/champions.json`, then commit: unlike the preset sets, the Pokédex only changes with a new version of the app.

## `generate_static_format_data.js`: the static data of a regulation

```bash
node generate_static_format_data.js <regulation> [path to pokemon-showdown] [format id]
```

Generates `composeResources/files/formats/static/<regulation>.json` (e.g. `REGULATION_MC.json`), read by
`LocalStaticFormatDataRepository`: what doesn't change while the regulation is played, unlike its format data
(`formats/<regulation>.json`, e.g. its popular teams, fetched from alakastats.com each time for its updates). A
regulation's file is read the first time it's needed.

The file is an object, for its schema to evolve (`schemaVersion`, the regulation, the Showdown format id and commit it
was generated from). It has the regulation's `legalPokemons`: the Pokémon a team can have, Megas, forms and cosmetic
forms included, but the forms only taken in battle, as the app's names (e.g. `charizard-mega-y`). The pickers of
Teamlytics' filters only propose them.

- The regulation is the id of the app's `Format`; its Showdown id is the one declared for it in `formats/index.json`,
  or the third argument.
- `StaticFormatDataFileTest` checks the result: every regulation has its file, the current regulation's legal Pokémon
  are the Pokédex's, and a Champions regulation has the legal Pokémon of the previous one.

For a regulation Showdown no longer has (e.g. Reg M-A, removed by its commit `812501e`, "Add Champions Regulation
M-C"), generate it from a checkout of the commit before its removal:

```bash
git -C <path to pokemon-showdown> fetch --shallow-since=2026-01-01 origin
git -C <path to pokemon-showdown> worktree add --detach <folder> 812501e^
ln -s <path to pokemon-showdown>/node_modules <folder>/node_modules
(cd <folder> && node build)
node generate_static_format_data.js REGULATION_MA <folder>
```

For a new regulation: declare it in `formats/index.json` (below), then generate its file.

## `formats/index.json`: the regulations the app knows

Written by hand, read by `LocalFormatIndexRepository` at start, before any screen: the app has no regulation in its
code. It has a `schemaVersion`, the `current` regulation (proposed by default, the Pokédex's) and the `formats`, in the
order they're proposed (the newest first), each one with:

- `id`: the app's id of the regulation (e.g. `REGULATION_MC`), the one teams are saved with: never to change;
- `name`: the name shown (e.g. `Regulation M-C`);
- `mechanics`: the names of the `Mechanic`s allowed (e.g. `MEGA_EVOLUTION`). A regulation with a mechanic the app
  doesn't know is left out by it, handled like an unknown format: it needs a new version of the app;
- `pokemonLevel`: the level of the Pokémon (50 in VGC);
- `showdownId`: the regulation's id on Showdown in best of 1 (best of 3 adds `bo3`), the Showdown replays being saved
  by it: never to change.

`FormatIndexFileTest` checks it: every regulation is read, the current one is declared, and the ids are unique. The
tests on the formats that don't read it declare the same regulations (`TEST_FORMAT_INDEX`), which it checks too.

For a new regulation: add it first of `formats`, make it `current` if it's played now, then generate its static data
and the Pokédex (above).

## `generate_battle_only_forms.js`: the forms only taken in battle

```bash
node generate_battle_only_forms.js [path to pokemon-showdown]
```

Generates `composeResources/files/static/battle-only-forms.json`, read by `LocalStaticPokemonDataRepository`: the forms
only taken in battle, under conditions (e.g. `morpeko-hangry`, `aegislash-blade`, `castform-sunny`), from every Pokémon
of Showdown, as the app's names. A team can't have them: the Pokémon pickers leave them out. The Megas aren't among
them, being battle forms of their own.

- Like the static data of the regulations, the file is an object for its schema to evolve (`schemaVersion`, the
  Showdown commit it was generated from, `battleOnlyForms`), in a `static` folder: it doesn't change over time.
- `BattleOnlyFormsFileTest` checks the result: the file is read, has no Mega, and has the Pokédex's forms only taken in
  battle.
- Run it again when Showdown adds Pokémon (e.g. a new game).

## `generate_data_manifest.js`: the data files the mobile apps download

```bash
node generate_data_manifest.js [resources directory]
```

Run by the "Deploy the web app" workflow, not by hand: it writes `files/data-manifest.json` in the deployed resources
(ignored by git), the revision (SHA-256) of each data file the mobile apps download from alakastats.com: the format
index, the static data of the regulations and the Pokédex.

At start, then when coming back to the app after 12 hours, a mobile app reads the manifest and downloads the files
whose revision changed (`CachedDataFiles`). It uses them from its next start, and only once they're all downloaded and
it can read them (same schemas): else it keeps the files it has, the bundled ones at first. A new version of the app
isn't needed for a new regulation, as long as the app can handle it (see below). The web app reads the deployed files.

The format data (`formats/<regulation>.json`) and the preset sets (`sets/champions.json`) are fetched from alakastats.com
too, each time they're needed: they're not in the manifest.

The workflow runs the tests (`wasmJsTest`) before deploying: the mobile apps get the data files without any review.

## A new regulation

Without a new version of the apps, when it only changes the rules (its legal Pokémon, its mechanics among the known
ones, its level):

1. Declare it in `formats/index.json`, first of `formats`, and make it `current` if it's played now.
2. Generate its static data (`generate_static_format_data.js`) and, if it's `current`, the Pokédex
   (`generate_pokedex.js`).
3. Write its format data, `formats/<regulation>.json` (popular Pokémon, common filters, popular teams), and update the
   preset sets (`ncp_sets_to_json.mcl`) once they're published.
4. Run the tests (`./gradlew :composeApp:wasmJsTest`), commit and push to `main`.
5. Run the "Deploy the web app" workflow: the web app has it at once, the mobile apps from their start after the next
   one (the server caching the manifest up to 10 minutes).

A new version of the apps is still needed when the regulation brings what's in the code rather than in the data files:

- new Pokémon, Megas, moves, abilities or items: the damage calc's data (`ChampionsDex`) and `MegaUtils` are compiled in
  the pokemon libraries, as well as the new mechanics of the damage calc (see the libraries' README);
- a mechanic the app doesn't know (a new `Mechanic`): the apps without it leave the regulation out;
- a new schema of a data file: the apps reading the previous one keep their files;
- new entries in the other bundled files, only read from the app: `pokemon-stats.json` (base stats), `moves.json`,
  `pokemon-sprites.json`.

The images of new Pokémon or items (`download_pokemon_images.mcl`, `download_pokemon_items.mcl`) don't need one: all
the apps load them from alakastats.com, the workflow deploying them.
