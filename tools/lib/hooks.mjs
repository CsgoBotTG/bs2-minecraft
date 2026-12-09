// Node module hooks: let the VR mod's browser code (vendor/bs2vr, read-only) run in Node unchanged.
//  - 'three' and 'three/addons/...' -> the npm package (the mod's import map points at a vendor copy we don't have)
//  - the mod's assets.js (fetch + <img>) -> assets-node.mjs (reads files from the game folder on disk)
//  - the mod's .js files are ES modules (no package.json there says so)
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const nm = path.resolve(here, '../node_modules');
const THREE = pathToFileURL(path.join(nm, 'three/build/three.module.js')).href;
const ADDONS = pathToFileURL(path.join(nm, 'three/examples/jsm')).href + '/';
const ASSETS = pathToFileURL(path.join(here, 'assets-node.mjs')).href;
const VENDOR_SRC = '/vendor/bs2vr/BLACKSOULS_VR/app/src/';

export async function resolve(specifier, context, next) {
  if (specifier === 'three') return { url: THREE, shortCircuit: true };
  if (specifier.startsWith('three/addons/')) return { url: ADDONS + specifier.slice('three/addons/'.length), shortCircuit: true };
  const r = await next(specifier, context);
  if (r.url.endsWith(VENDOR_SRC + 'assets.js')) return { url: ASSETS, shortCircuit: true };
  return r;
}

export async function load(url, context, next) {
  if (url.includes(VENDOR_SRC) && url.endsWith('.js')) return next(url, { ...context, format: 'module' });
  return next(url, context);
}
