import { finale } from './finale.mjs';
import { city } from './city.mjs';
import { palace } from './palace.mjs';

export function extra(id, grid, quads, picture, prepare) {
  if ((id>=363 && id<=374) || (id>=392 && id<=396) || (id>=398 && id<=402))
    return finale(id,grid,quads,picture,prepare);
  if ((id>=345 && id<=347) || (id>=349 && id<=352) || id===357 || id===359 || id===409 || id===410)
    return city(id,grid,quads,picture,prepare);
  if ((id>=353 && id<=356) || (id>=360 && id<=362) || (id>=375 && id<=377))
    return palace(id,grid,quads,picture,prepare);
  return quads;
}
