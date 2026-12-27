import { nightmare } from './nightmare.mjs';

export function extra(mapId, grid, quads, picture, prepare) {
  if (![49, 178, 179, 193, 194, 273].includes(mapId)) return quads;
  return nightmare(mapId, grid, quads, picture, prepare);
}
