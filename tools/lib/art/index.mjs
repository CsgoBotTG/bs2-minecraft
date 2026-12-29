// This is a finishing pass, not a replacement for regionFor(). Run it while
// static atlas coordinates are available and before event pictures are added.
import { city, cityMaps } from './city.mjs';
import { ward, wardMaps } from './ward.mjs';
import { late, lateMaps } from './late.mjs';
import { crossings, crossingMaps } from './crossings.mjs';
import { embers, emberMaps } from './embers.mjs';
import { harbour, harbourMaps } from './harbour.mjs';
import { dinah } from './dinah.mjs';
import { escapeSpurs } from './escape-389.mjs';

export function registerArt(groups) {
  const artists = new Map();
  for (const [ids, draw] of groups) {
    for (const id of ids) {
      if (artists.has(id)) throw new Error(`Two art passes for map ${id}`);
      artists.set(id, draw);
    }
  }
  return (id, grid, quads, picture, prepare) => {
    const draw = artists.get(id);
    return draw ? draw(id, grid, quads, picture, prepare) : quads;
  };
}

export const finishArt = registerArt([
  [cityMaps, city],
  [wardMaps, ward],
  [lateMaps, late],
  [crossingMaps, crossings],
  [emberMaps, embers],
  [harbourMaps, harbour],
  [[175], dinah],
  [[389], escapeSpurs],
]);
