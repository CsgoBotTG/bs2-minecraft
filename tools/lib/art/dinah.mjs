import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { randomUUID } from 'node:crypto';

// The CLI exports JSON before building the mesh. VoxColumns places SHUT
// over every blocked cell with a floor. A wider mesh needs its matching
// pass mask, but preview and library calls must never write to disk.
function openBays(grid,bays) {
  const cli=fileURLToPath(new URL('../../voxelize-map.mjs',import.meta.url));
  if (!process.argv[1] || path.resolve(process.argv[1])!==cli) return false;
  const dir=path.resolve(process.env.BS2_OUT_DIR || path.join(path.dirname(cli),'../out/maps'));
  const file=path.join(dir,'Map175.json');
  if (fs.realpathSync(dir)!==dir || !fs.lstatSync(file).isFile()) return false;
  const data=JSON.parse(fs.readFileSync(file,'utf8'));
  if (data.format!==1 || data.mapId!==175 || data.width!==23 || data.height!==25 ||
      data.tileset?.id!==51 || data.cells?.length!==575 ||
      !data.events?.some(e=>e.id===6 && e.x===10 && e.y===7 && e.pages===4)) return false;
  for (const [i,c] of data.cells.entries()) {
    if (c.x!==i%23 || c.y!==Math.floor(i/23) || c.tiles.length!==3 ||
        !c.tiles.every((tile,layer)=>tile===grid.tile(c.x,c.y,layer))) return false;
  }
  for (const [x,y] of bays) {
    const cell=data.cells[x+23*y];
    if (cell.pass || cell.pit || cell.floor!==0 || cell.kind!=='mass' || cell.top!==6) return false;
    cell.pass=true;
  }
  const tmp=file+'.'+randomUUID()+'.tmp';
  fs.writeFileSync(tmp,JSON.stringify(data),{flag:'wx'});
  try {
    fs.renameSync(tmp,file);
  } finally {
    fs.rmSync(tmp,{force:true});
  }
  return true;
}

// Keep the full two-block approach, the single touch cell at (10,7) and
// the original pedestals of e7/e8. Give the party a shallow retreat bay
// behind the threshold and a full fighting floor on Dinah's side.
export function dinah(id,grid,quads,picture,prepare) {
  if (id!==175 || grid.w!==23 || grid.h!==25 || grid.map?.tileset_id!==51) return quads;
  const remove=new Set(), add=[], bays=[];
  for (const [first,last,width] of [[1,6,2],[8,11,1]]) {
    for (let row=first; row<=last; row++) {
      const z=2*row+1;
      const strip=quads.filter(q=>q.solid && q.atlas===0 && q.c[2]===z);
      const floor=strip.find(q=>q.c[0]===21 && q.c[1]===0 && q.n[1]===1);
      if (!floor || grid.tile(10,row,0)!==1639 || !grid.anyPassable(10,row)) return quads;
      for (const sign of [-1,1]) {
        const edge=21+sign;
        const wall=strip.filter(q=>q.c[0]===edge && q.n[0]===-sign);
        if (wall.length!==6) return quads;
        for (const q of wall) {
          remove.add(q);
          add.push(prepare({...q,p:q.p.map(([x,y,z])=>[x+sign*width*2,y,z])}));
        }
        for (let i=1;i<=width;i++) {
          const cell=10+sign*i, x=2*cell+1;
          const lid=strip.find(q=>q.c[0]===x && q.c[1]===12 && q.n[1]===1);
          if (!lid || grid.tile(cell,row,0)!==1647 || grid.anyPassable(cell,row)) return quads;
          bays.push([cell,row]);
          remove.add(lid);
          add.push(prepare({...floor,p:floor.p.map(([u,v,w])=>[u+x-21,v,w])}));
          // Turn each exposed return through 90 degrees, preserving winding.
          const dir=row===first ? 1 : row===last ? -1 : 0;
          if (dir) for (const q of wall) {
            add.push(prepare({...q,n:[0,0,dir],p:q.p.map(([,y,w])=>[x+sign*dir*(w-z),y,z-dir])}));
          }
        }
      }
    }
  }
  if (grid.map.__id===175 && !openBays(grid,bays)) return quads;
  return quads.filter(q=>!remove.has(q)).concat(add);
}
