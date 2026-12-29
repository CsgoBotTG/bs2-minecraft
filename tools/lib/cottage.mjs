import { takeCross } from './ward-props.mjs';

// Map 20. The VR wall generator borrows the cottage plaster for the surrounding trees.
// Use the four canopy tiles already present in the map's atlas, leaving all solids intact.
export function cottage(grid, quads, prepare) {
  if (grid.w !== 35 || grid.h !== 43 || grid.tile(17,12,2) !== 338 || grid.tile(20,15,2) !== 343
      || grid.tile(15,17,2) !== 376 || grid.tile(26,17,2) !== 359) return false;
  const leaves = new Set([54,55,62,63]);
  const crown = new Map();
  for (const q of quads) {
    if (!q.solid || q.n[1] !== 1 || q.atlas !== 0 || q.c[1] !== 12) continue;
    const [x,,z] = q.c;
    const tile = grid.tile(x>>1,z>>1,2);
    if (leaves.has(tile) && grid.tile(x>>1,z>>1,0) === 2816) crown.set(tile,q.uv);
  }
  if (crown.size !== 4) return false;
  // The cut edge of the forest uses the *upper* tree quarters as
  // well. Their transparent corners expose black wedges or house plaster.
  const border = new Set([...leaves,38,39,46,47]);
  for (const q of quads) {
    if (!q.solid || q.n[1] !== 0 || q.atlas !== 0) continue;
    const [x,y,z] = q.c;
    const i = (x-q.n[0])>>1, j = (z-q.n[2])>>1;
    if (!border.has(grid.tile(i,j,2))) continue;
    const column = q.n[2] ? i : j;
    q.uv = crown.get(54+(column&1)+8*((y>>1)&1));
  }

  // The two lower ends of the gable were also erected at ground level
  // in the back garden. Reuse those tiles only in the roof projection.
  const intact = quads.slice();
  const rear = [[15,352],[19,356]].every(([i,tile]) =>
    grid.tile(i,14,2)===tile && grid.tile(i,13,2)===tile-8 &&
    takeCross(intact,2*i+1,0,29,[1,3]));
  if (rear) quads.splice(0,quads.length,...intact);
  // Show the painted gable and tiled lean-to from the approach below the eaves.
  // The upper courses retain the original roof silhouette and weather vane.
  for (let x=15; x<27; x++) for (let z=x < 20 ? 12 : 15; z<18; z++) {
    if (z === 12 && (x === 15 || x === 19)) continue;
    const left = 2*x, right = left+2;
    const lift = x < 20 ? 1.6 : 1;
    const bottom = 12+(17-z)*lift, top = bottom+lift;
    const depth = x < 20 ? .52 : .6;
    const back = 50.03-(18-z)*depth, front = back+depth;
    if (rear && x<20) {
      // Mirror the same gable at the north end, sloping up from the
      // eave towards the ridge. Its lower edge is flush with the wall.
      const a=78-back, b=78-front;
      quads.push(prepare({p:[[right,top,a],[right,bottom,b],[left,bottom,b],[left,top,a]],
        n:[0,depth,-lift], uv:[[0,0],[0,32],[32,32],[32,0]], cell:[34-x,z],
        solid:false,both:true,atlas:0,detail:true,decal:true}));
    }
    quads.push(prepare({ p:[[left,top,back],[left,bottom,front],[right,bottom,front],[right,top,back]],
      n:[0,depth,lift], uv:[[0,0],[0,32],[32,32],[32,0]], cell:[x,z],
      solid:false, both:true, atlas:0, detail:true, decal:true }));
  }
  return true;
}

// The original ridge slopes one pixel per pixel. Exclude the grass and the clearing
// above it so that looking up at the gable reveals the sky around the tiles.
export function roofEdge(data, x, z, size) {
  if (z >= 15) return;
  for (let j = 0; j < size; j++) for (let i = 0; i < size; i++) {
    if ((z-12)*size+j < Math.abs((x-17.5)*size+i+.5)) data[(j*size+i)*4+3] = 0;
  }
}

// Both rooms share the four-block lintel at the entry. The hall is one tile wide.
export function cottageInside(grid, quads, prepare) {
  if (grid.w !== 31 || grid.h !== 35 || grid.tile(9,29,0) !== 1556 || grid.tile(9,20,1) !== 3552) return false;
  const wall = quads.find(q => q.solid && q.atlas === 0 && q.c[0] === 18 && q.c[1] === 3 && q.c[2] === 59 && q.n[0] === 1);
  if (!wall) return false;
  const [u,v] = wall.uv[0];
  const beam = [[u+2,v+2],[u+2,v+6],[u+30,v+6],[u+30,v+2]];
  const face = (p,n,uv) => quads.push(prepare({ p,n,uv,atlas:0,solid:false,both:false,detail:true,decal:true }));
  // At e6 the vestibule flares one tile to each side. The narrow hall
  // begins a row later. Continue its first beam across both recesses.
  for (const [l,r,a,b] of [[8,36,30,52],[40,58,30,44],[18,20,52,62],[16,18,52,54],[20,22,52,54]]) {
    for (let x=l; x<r; x+=2) for (let z=a; z<b; z+=2) {
      face([[x,4,z+2],[x,4,z],[x+2,4,z],[x+2,4,z+2]], [0,-1,0], wall.uv);
      if ((z-a)%6 !== 0) continue;
      const back = z+.1, front = z+.43;
      face([[x,3.7,front],[x,3.7,back],[x+2,3.7,back],[x+2,3.7,front]], [0,-1,0], beam);
      face([[x,4,front],[x,3.7,front],[x+2,3.7,front],[x+2,4,front]], [0,0,1], beam);
      face([[x+2,4,back],[x+2,3.7,back],[x,3.7,back],[x,4,back]], [0,0,-1], beam);
    }
  }
  return true;
}
