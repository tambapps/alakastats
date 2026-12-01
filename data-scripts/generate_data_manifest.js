#!/usr/bin/env node
// Generates the manifest of the data files the mobile apps download from alakastats.com (see CachedDataFiles): the
// format index, the static data of the regulations and the Pokédex, each with its revision, the SHA-256 of its content.
// A mobile app downloads the files whose revision changed, and uses them from its next start.
//
// Usage: node generate_data_manifest.js [resources directory]
//
// - resources directory: the one with files/ in it, the web app's deployed resources in the "Deploy the web app"
//   workflow (composeResources/alakastats.composeapp.generated.resources), the app's composeResources by default
//
// The manifest is written to files/data-manifest.json in it. It isn't committed: it's generated at each deployment.
'use strict';
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');

// the version of the schema, the one of DATA_MANIFEST_SCHEMA_VERSION in the app
const SCHEMA_VERSION = 1;

const resourcesDir = path.resolve(process.argv[2] || path.join(__dirname, '..', 'composeApp', 'src', 'commonMain', 'composeResources'));

/** The paths of the JSON files of a directory of files/, as the app names them (e.g. files/formats/static/REGULATION_MC.json) */
function jsonFiles(dir) {
  const fullDir = path.join(resourcesDir, 'files', dir);
  if (!fs.existsSync(fullDir)) {
    console.error(`${fullDir} doesn't exist`);
    process.exit(1);
  }
  return fs.readdirSync(fullDir)
    .filter(name => name.endsWith('.json'))
    .map(name => `files/${dir}/${name}`);
}

const paths = ['files/formats/index.json', ...jsonFiles('formats/static'), ...jsonFiles('pokedex')].sort();
const files = {};
for (const file of paths) {
  const fullPath = path.join(resourcesDir, file);
  if (!fs.existsSync(fullPath)) {
    console.error(`${fullPath} doesn't exist`);
    process.exit(1);
  }
  files[file] = crypto.createHash('sha256').update(fs.readFileSync(fullPath)).digest('hex');
}

const outputFile = path.join(resourcesDir, 'files', 'data-manifest.json');
fs.writeFileSync(outputFile, JSON.stringify({ schemaVersion: SCHEMA_VERSION, files }, null, 2) + '\n');
console.log(`${paths.length} data files listed in ${outputFile}`);
