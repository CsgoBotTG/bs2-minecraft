import { existsSync } from 'node:fs';
import { cathedral } from './crown/cathedral.mjs';
import { castle } from './crown/castle.mjs';
import { duchess } from './crown/duchess.mjs';
import { market } from './tide/market.mjs';
import { coast } from './tide/coast.mjs';
import { queensland } from './tide/queensland.mjs';

// Each map has at most one regional pass, after static geometry and before event sprites.
const passes = new Map();
function register(pass, ids) {
  for (const id of ids) {
    if (passes.has(id)) throw new Error(`Map ${id} has two regional passes`);
    passes.set(id, pass);
  }
}

register(cathedral, [16,33,34,37,61,62,63,64,65,184]);
register(castle, [35,36,104,134,135,137,138,142,143,144,145,147,148,183]);
register(duchess, [18,19,38,39,40,41,42,71,72,73,74,75,76,77,78,79,80,81,82,83,84,87,88,89,90,115,116,200]);
register(market, [25,30,47,86,91,92,93,94,95,96,102,103,105,106,126,127,128,129,133,182,311]);
register(coast, [
  26,27,31,32,107,108,109,111,113,146,180,201,252,261,
  10,11,13,14,15,28,112,114,117,118,119,120,122,123,124,125,139,140,141,196,197,199,
]);
register(queensland, [44,45,46,57,60,161,162,163,164,165,167,168,169,170,173,174,177,260,274,275,276,277,279]);

export function regionFor(mapId) {
  return passes.get(mapId);
}

// Optional second assignments. A missing file means work has not started yet.
// A broken import inside an existing pass must fail the export.
const extras = new Map();
function reserve(role, ids) {
  for (const id of ids) {
    if (passes.has(id) || extras.has(id)) throw new Error(`Overlapping map ${id}`);
    extras.set(id, role);
  }
}
function range(from, to) {
  return Array.from({ length: to - from + 1 }, (_, i) => from + i);
}

reserve('tide', [49,178,179,193,194,273]);
reserve('battle', [...range(202,214), ...range(216,251), ...range(253,259), ...range(262,272),
  278, ...range(280,303), ...range(305,309), 315,397, ...range(403,408)]);
reserve('hero', [304,310,312,313,314, ...range(316,344), 348,358]);
reserve('crown', [345,346,347, ...range(349,357), ...range(359,387), ...range(392,396),
  ...range(398,402), 409,410]);

export function extraRole(id) {
  return extras.get(id);
}

for (const role of new Set(extras.values())) {
  const file = new URL(`./${role}/extra.mjs`, import.meta.url);
  if (!existsSync(file)) continue;
  const { extra } = await import(file);
  if (typeof extra !== 'function') throw new TypeError(`Missing extra() in ${file.pathname}`);
  register(extra, [...extras.keys()].filter(id => extras.get(id) === role));
}
