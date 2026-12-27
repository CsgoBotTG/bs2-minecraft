import { horizon } from './horizon.mjs';
import { portals } from './portals.mjs';
import { levers } from './lever.mjs';
import { roomsA } from './rooms-a.mjs';
import { roomsB } from './rooms-b.mjs';
import { roomsC } from './rooms-c.mjs';
import { run } from './run.mjs';

export function extra(mapId, grid, quads, picture, prepare) {
  let rooms;
  if (mapId === 203 || (mapId >= 207 && mapId <= 214) || (mapId >= 216 && mapId <= 229))
    rooms = roomsA;
  if ((mapId >= 230 && mapId <= 236) || (mapId >= 238 && mapId <= 247) ||
      (mapId >= 249 && mapId <= 251) || (mapId >= 253 && mapId <= 259) || mapId === 278 || mapId === 282)
    rooms = roomsB;
  if ((mapId >= 283 && mapId <= 290) || (mapId >= 294 && mapId <= 303) ||
      mapId === 305 || (mapId >= 307 && mapId <= 309) || mapId === 315 ||
      mapId === 397 || (mapId >= 403 && mapId <= 406))
    rooms = roomsC;
  if (!rooms) return run(mapId, grid, quads, picture, prepare);
  levers(mapId, grid, quads, picture, prepare);
  portals(mapId, grid, quads, picture, prepare);
  horizon(mapId, grid, quads, picture, prepare);
  return rooms(mapId, grid, quads, picture, prepare);
}
