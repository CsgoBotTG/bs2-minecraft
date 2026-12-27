import { garden, snowGate, foundry, refuge } from './garden.mjs';
import { ward, interiors } from './ward.mjs';
import { descent } from './descent.mjs';
import { roads } from './roads.mjs';

export function extra(id, grid, quads, picture, prepare) {
  if (id === 304) return snowGate(grid,quads,picture,prepare);
  if (id === 312) return garden(id,grid,quads,picture,prepare);
  if (id === 313) return foundry(grid,quads,picture,prepare);
  if (id === 314) return refuge(grid,quads,picture,prepare);
  if (id === 319 || id === 321) ward(id,grid,quads,picture,prepare);
  if (id === 310 || (id >= 316 && id <= 324) || id === 358)
    return interiors(id,grid,quads,picture,prepare);
  if (id >= 325 && id <= 332 || id === 348) return descent(id,grid,quads,picture,prepare);
  if (id >= 333 && id <= 344) return roads(id,grid,quads,picture,prepare);
  return quads;
}
