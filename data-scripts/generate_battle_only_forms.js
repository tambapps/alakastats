#!/usr/bin/env node
// Generates the forms only taken in battle, under conditions (e.g. Morpeko-Hangry, Aegislash-Blade, Castform-Sunny):
// not forms a team can have, the Pokémon pickers leaving them out. Megas aside, being battle forms of their own (with a
// Mega Stone). From every Pokémon of Showdown, not a regulation's: the pickers propose Pokémon of every format.
// Read by LocalStaticPokemonDataRepository.
//
// Usage: node generate_battle_only_forms.js [path to pokemon-showdown]
//
// - pokemon-showdown: a built checkout (`node build`), ../../pokemon-showdown by default
//
// The file is an object, for its schema to evolve: its fields are documented in StaticPokemonDataEntity.
'use strict';
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const SCHEMA_VERSION = 1;
const showdownDir = path.resolve(process.argv[2] || path.join(__dirname, '..', '..', 'pokemon-showdown'));
const outputFile = path.join(__dirname, '..', 'composeApp', 'src', 'commonMain', 'composeResources', 'files', 'static', 'battle-only-forms.json');

const simPath = path.join(showdownDir, 'dist', 'sim');
if (!fs.existsSync(simPath)) {
  console.error(`${simPath} doesn't exist: run \`node build\` in ${showdownDir} first`);
  process.exit(1);
}
const { Dex } = require(simPath);

// as the app's names: Showdown's normalized like PokemonNormalizer.normalize does (e.g. castform-sunny)
const normalize = name => name.toLowerCase().replace(/ /g, '-');
const battleOnlyForms = Dex.species.all()
  .filter(s => s.exists && s.battleOnly && !s.isMega)
  .map(s => normalize(s.name))
  .sort();
if (!battleOnlyForms.length) {
  console.error('No form only taken in battle found: nothing written');
  process.exit(1);
}

let showdownCommit = null;
try {
  showdownCommit = execFileSync('git', ['-C', showdownDir, 'rev-parse', 'HEAD'], { encoding: 'utf8' }).trim();
} catch {
  // not a git checkout
}

fs.mkdirSync(path.dirname(outputFile), { recursive: true });
fs.writeFileSync(outputFile, `{
  "schemaVersion": ${SCHEMA_VERSION},
  "showdownCommit": ${JSON.stringify(showdownCommit)},
  "battleOnlyForms": [
${battleOnlyForms.map(n => `    ${JSON.stringify(n)}`).join(',\n')}
  ]
}
`);
console.log(`${battleOnlyForms.length} forms only taken in battle written to ${path.relative(process.cwd(), outputFile)}`);
