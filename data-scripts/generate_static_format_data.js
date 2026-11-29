#!/usr/bin/env node
// Generates the static data of a regulation: what doesn't change while the regulation is played, unlike the format
// data of formats/<regulation>.json (e.g. its popular teams). Read by LocalStaticFormatDataRepository.
//
// Usage: node generate_static_format_data.js <regulation> [path to pokemon-showdown] [format id]
//
// - regulation: the name of the app's Format, e.g. REGULATION_MC, the file being formats/static/<regulation>.json
// - pokemon-showdown: a built checkout (`node build`), ../../pokemon-showdown by default. For a regulation Showdown
//   removed, a checkout of a commit still having it (see SCRIPTS.md)
// - format id: Showdown's id of the regulation's format, the Format's showdownId by default for the Champions
//   regulations (e.g. gen9championsvgc2026regmc)
//
// For a regulation without data from Showdown (the ones outside Pokémon Champions), --empty writes its file without
// legal Pokémon: no Pokémon is then left out.
//
// The file is an object, for its schema to evolve: its fields are documented in StaticFormatDataEntity.
'use strict';
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const SCHEMA_VERSION = 1;
// the Format's showdownId of each Champions regulation, as in the app's Format enum
const SHOWDOWN_IDS = {
  REGULATION_MC: 'gen9championsvgc2026regmc',
  REGULATION_MB: 'gen9championsvgc2026regmb',
  REGULATION_MA: 'gen9championsvgc2026regma',
};

const regulation = process.argv[2];
if (!regulation) {
  console.error('Usage: node generate_static_format_data.js <regulation> [path to pokemon-showdown | --empty] [format id]');
  process.exit(1);
}
const outputFile = path.join(__dirname, '..', 'composeApp', 'src', 'commonMain', 'composeResources', 'files', 'formats', 'static', `${regulation}.json`);

function write(data) {
  fs.mkdirSync(path.dirname(outputFile), { recursive: true });
  // one line per legal Pokémon, for readable diffs
  const { legalPokemons, ...rest } = data;
  const head = Object.entries(rest).map(([key, value]) => `  ${JSON.stringify(key)}: ${JSON.stringify(value)}`);
  const pokemons = legalPokemons.length ? `[\n${legalPokemons.map(n => `    ${JSON.stringify(n)}`).join(',\n')}\n  ]` : '[]';
  fs.writeFileSync(outputFile, `{\n${[...head, `  "legalPokemons": ${pokemons}`].join(',\n')}\n}\n`);
  console.log(`${legalPokemons.length} legal Pokémon of ${regulation} written to ${path.relative(process.cwd(), outputFile)}`);
}

if (process.argv[3] === '--empty') {
  write({ schemaVersion: SCHEMA_VERSION, format: regulation, showdownFormatId: null, showdownCommit: null, legalPokemons: [] });
  process.exit(0);
}

const showdownDir = path.resolve(process.argv[3] || path.join(__dirname, '..', '..', 'pokemon-showdown'));
const formatId = process.argv[4] || SHOWDOWN_IDS[regulation];
if (!formatId) {
  console.error(`No Showdown format id for ${regulation}: pass it, or --empty`);
  process.exit(1);
}
const simPath = path.join(showdownDir, 'dist', 'sim');
if (!fs.existsSync(simPath)) {
  console.error(`${simPath} doesn't exist: run \`node build\` in ${showdownDir} first`);
  process.exit(1);
}
const { Dex } = require(simPath);
const format = Dex.formats.get(formatId);
if (!format.exists) {
  console.error(`Unknown format ${formatId} in ${showdownDir}`);
  process.exit(1);
}
const dex = Dex.forFormat(format);
const ruleTable = dex.formats.getRuleTable(format);

// like the Pokédex: a species of the format not banned by its rules, and not a form only taken in battle (but a Mega),
// as the app's name (Showdown's normalized like PokemonNormalizer.normalize does, e.g. charizard-mega-y)
const isLegal = s => s.exists && !s.isNonstandard && s.tier !== 'Illegal' && !ruleTable.isBannedSpecies(s);
const normalize = name => name.toLowerCase().replace(/ /g, '-');
const legalPokemons = dex.species.all()
  .filter(s => isLegal(s) && (!s.battleOnly || s.isMega))
  .map(s => normalize(s.name))
  .sort();
if (!legalPokemons.length) {
  console.error(`No Pokémon is legal in ${format.name}: nothing written`);
  process.exit(1);
}

let showdownCommit = null;
try {
  showdownCommit = execFileSync('git', ['-C', showdownDir, 'rev-parse', 'HEAD'], { encoding: 'utf8' }).trim();
} catch {
  // not a git checkout
}
write({ schemaVersion: SCHEMA_VERSION, format: regulation, showdownFormatId: format.id, showdownCommit, legalPokemons });
