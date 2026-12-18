// The same forest tiles change meaning in other tilesets. Match the original
// maps, then use their own leaf fringe and trunk instead of fixed atlas slots.
const sizes = new Map([[44,[30,25]], [161,[140,170]], [162,[30,30]], [220,[36,44]]]);
const directions = [[1,0],[-1,0],[0,1],[0,-1]];

function crop(q, left, top, right, bottom) {
  const [u,v] = q.uv[0];
  return [[u+left,v+top],[u+left,v+bottom],[u+right,v+bottom],[u+right,v+top]];
}

function branch(quads, prepare, x, z, dx, dz, base, reach, seed, bark, leaves) {
  // Local right and outward axes. The wall closes the back of each limb.
  const point = (r,y,d) => [x+dz*r+dx*d, y, z-dx*r+dz*d];
  function block(l,r,b,t,a,d,uv) {
    const face = (p,n) => quads.push(prepare({
      p, n, uv, atlas:0, solid:false, both:false, detail:true, decal:true,
    }));
    const A=point(l,t,d), B=point(l,b,d), C=point(r,b,d), D=point(r,t,d);
    const E=point(l,t,a), F=point(l,b,a), G=point(r,b,a), H=point(r,t,a);
    face([A,B,C,D], [dx,0,dz]);
    face([E,F,B,A], [-dz,0,dx]);
    face([D,C,G,H], [dz,0,-dx]);
    face([E,A,D,H], [0,1,0]);
    face([B,F,G,C], [0,-1,0]);
  }
  const shift = seed & 16 ? 0.21 : -0.21;
  const height = 0.8 + ((seed>>>5)&3)*0.16;
  const width = 0.63 + ((seed>>>7)&3)*0.1;
  block(-0.15,0.15,base,base+0.36,0,reach*0.83,bark);
  block(-width,width,base+0.34,base+height+0.34,0,reach,leaves);
  if (seed & 512) {
    block(shift-0.39,shift+0.39,base+0.45,base+height+0.21,reach,reach*1.25,leaves);
  }
}

export function canopy(id, grid, quads, prepare) {
  const size = sizes.get(id);
  if (!size || grid.w !== size[0] || grid.h !== size[1]) return;
  const tops = new Map(), trees = [];
  let bark, leaves;
  for (const q of quads) {
    if (!q.solid || q.ramp || q.n[1] !== 1) continue;
    const [x,h,z] = q.c, i=(x-1)/2, j=(z-1)/2;
    if (!Number.isInteger(i) || !Number.isInteger(j)) continue;
    tops.set(j*grid.w+i,h);
    if (q.atlas !== 0) continue;
    const tile = grid.tile(i,j,0), art = grid.tile(i,j,2);
    if (id === 44) {
      if (tile === 1585 && art === 38) bark ??= crop(q,12,5,21,24);
      if (tile === 3680 && h === 12 && (art === 13 || art === 15)) {
        leaves ??= art === 13 ? crop(q,1,2,18,30) : crop(q,14,2,31,30);
        trees.push(q);
      }
    } else {
      if (tile === 6004) leaves ??= crop(q,1,1,31,11);
      if (tile === 6376 || (tile === 3680 && art === 38)) bark ??= crop(q,12,4,20,23);
      if ((tile >= 5984 && tile < 6032) || (tile >= 6368 && tile < 6416)
          || (id === 161 && tile >= 3680 && tile < 3728 && (art === 30 || art === 38))) trees.push(q);
    }
  }
  if (!leaves || !bark) return;
  const occupied = new Set();
  for (const { c:[x,h,z] } of trees) {
    for (const [dx,dz] of directions) {
      const i=(x-1)/2+dx, j=(z-1)/2+dz;
      if (i<0 || j<0 || i>=grid.w || j>=grid.h) continue;
      const key=j*grid.w+i, floor=tops.get(key);
      if (floor === undefined || h-floor<6 || occupied.has(key) || !grid.anyPassable(i,j)) continue;
      // Stable variation independent of atlas order. Thin out the large forest.
      const hash = Math.imul(key+id,0x9e3779b1);
      const seed = hash ^ (hash>>>16);
      if ((seed&15) >= (id===161 ? 3 : 7)) continue;
      const gap = Math.min(h-floor-4,2+((seed>>>10)&7)*0.48);
      const reach = 0.85 + ((seed>>>13)&3)*0.22;
      branch(quads,prepare,x+dx,z+dz,dx,dz,h-gap,reach,seed,bark,leaves);
      occupied.add(key);
    }
  }
}
