// In ward 3 the player walks on the plaster, with the original floor to the south.
// Preserve the VR collision grid. Project the three rows of floor art onto its edge.
const full = [[0,0],[0,32],[32,32],[32,0]];

function surfaces(quads, prepare) {
  function face(p, n, uv, cell) {
    quads.push(prepare({ p, n, uv, cell, atlas: 0, solid: false, both: false, detail: true, decal: true }));
  }
  const ceiling = (l,r,a,b,h,uv) => face([[l,h,b],[l,h,a],[r,h,a],[r,h,b]], [0,-1,0], uv);
  function rib(l,r,a,b,h,d,uv) {
    const y = h-d;
    ceiling(l,r,a,b,y,uv);
    face([[l,h,b],[l,y,b],[r,y,b],[r,h,b]], [0,0,1], uv);
    face([[r,h,a],[r,y,a],[l,y,a],[l,h,a]], [0,0,-1], uv);
    face([[l,h,a],[l,y,a],[l,y,b],[l,h,b]], [-1,0,0], uv);
    face([[r,h,b],[r,y,b],[r,y,a],[r,h,a]], [1,0,0], uv);
  }
  return { face, ceiling, rib };
}

function materials(quads, x, y, z) {
  const panel = height => quads.find(q => q.solid && q.atlas === 0 && q.c[0] === x
    && q.c[1] === height && q.c[2] === z && q.n[2] === 1);
  const base = panel(y), plaster = panel(y+2);
  if (!base || !plaster) return;
  const [u,v] = base.uv[0];
  return { trim: [[u+2,v+23],[u+2,v+30],[u+30,v+30],[u+30,v+23]], plaster: plaster.uv };
}

// Keep the broken glass visible from both approaches. The VR solid spans
// the two source cells and had only plaster on its east and west faces.
function brokenPanes(grid, quads, face, trim) {
  for (const [x,y] of [[16,10],[25,10],[34,10],[11,29],[14,28],[19,30],[27,29],[32,30],[35,28],[40,30],[42,28]]) {
    const t = grid.tile(x,y,2);
    if ((t !== 803 && t !== 786) || grid.tile(x,y+1,2) !== t+8) continue;
    const top = quads.filter(q => q.solid && q.n[1] === 1 && q.c[1] === 4 && q.c[0] === 2*x+1
      && (q.c[2] === 2*y+1 || q.c[2] === 2*y+3)).sort((a,b) => a.c[2]-b.c[2]);
    if (top.length !== 2) continue;
    for (const side of [-1,1]) {
      const px=2*x+1+side*1.02, mid=2*y+2;
      if (!grid.anyPassable(x+side,y)) continue;
      const frame = (back,front,bottom,height,depth,uv) => {
        const a=mid+side*back, b=mid+side*front, u=px+side*depth;
        face([[u,bottom+height,b],[u,bottom,b],[u,bottom,a],[u,bottom+height,a]], [side,0,0], uv);
      };
      frame(-1.06,1.06,0.12,3.76,0,trim);
      frame(-1,1,1.98,1.84,0.014,top[0].uv);
      frame(-1,1,0.18,1.8,0.014,top[1].uv);
    }
  }
}

export function wallWalk(grid, quads, prepare) {
  if (grid.w !== 50 || grid.h !== 50 || grid.tile(10,9,0) !== 7234 || grid.tile(40,28,0) !== 7234
      || grid.tile(10,14,1) !== 4304 || grid.tile(40,32,1) !== 4324) return false;
  const palette = materials(quads, 21,1,18);
  if (!palette) return false;
  const { trim, plaster } = palette;
  const { face, ceiling, rib } = surfaces(quads, prepare);
  brokenPanes(grid,quads,face,trim);
  for (const row of [9,28]) {
    const a = 2*row, b = a+8, z = b-0.035;
    for (let x=8; x<=42; x++) {
      const l = 2*x, r = l+2;
      for (let k=0; k<3; k++) {
        const y = 2*k;
        face([[l,y,z],[l,y+2,z],[r,y+2,z],[r,y,z]], [0,0,-1], full, [x,row+4+k]);
      }
      // The north and end walls stop two blocks below the turned floor.
      face([[l,6,a],[l,4,a],[r,4,a],[r,6,a]], [0,0,1], plaster);
      for (let j=a; j<b; j+=2) ceiling(l,r,j,j+2,6,plaster);
      rib(l,r,a,a+0.3,4.2,0.22,trim);
      // e7 returns to 69 one tile west of the upper corridor's e3.
      if (x === (row === 9 ? 10 : 9) || x === 40) rib(l-0.3,r+0.3,a+0.02,a+0.54,6,0.44,trim);
    }
    for (let j=a; j<b; j+=2) {
      face([[16,6,j+2],[16,4,j+2],[16,4,j],[16,6,j]], [1,0,0], plaster);
      face([[86,6,j],[86,4,j],[86,4,j+2],[86,6,j+2]], [-1,0,0], plaster);
    }
  }
  return true;
}

// The fourth ward has independent sunken passages around the central room.
// Follow only their floor, leaving the tall solid core and upper void untouched.
export function isolationWard(grid, quads, prepare) {
  if (grid.w !== 50 || grid.h !== 50 || grid.tile(5,18,0) !== 1607 || grid.tile(10,44,1) !== 4324) return;
  const palette = materials(quads,11,-5,36);
  if (!palette) return;
  const { plaster, trim } = palette;
  const { ceiling, rib } = surfaces(quads, prepare);
  const floor = quads.filter(q => q.solid && q.n[1] === 1 && q.c[1] === -6);
  for (const { c: [x,,z] } of floor) {
    ceiling(x-1,x+1,z-1,z+1,0,plaster);
    // Door lintels and the return passage frame the two ends of the route.
    if ([37,89].includes(z) && [11,21].includes(x)) rib(x-1,x+1,z-0.97,z-0.42,0,0.38,trim);
    if (z >= 89 && z <= 93 && [33,57,79].includes(x)) rib(x-0.2,x+0.2,z-1,z+1,0,0.34,trim);
    if (x >= 55 && x <= 65 && [49,57].includes(z)) rib(x-1,x+1,z-0.2,z+0.2,0,0.4,trim);
  }
}

// A short recessed fitting marks turns and breaks up the long sight lines.
// Coordinates refer to the centre of a ceiling tile, never to a walking trigger.
export function wardFittings(id, grid, quads, prepare) {
  const layouts = {
    66: [[21,38],[20,33],[23,28],[19,24],[14,20],[7,20],[25,20],[32,20],[40,20],
      [48,20],[56,20],[57,14],[57,8],[52,26],[52,33],[45,35],[39,35],[19,13],[25,12]],
    67: [[11,15],[11,21],[29,20],[53,20],[55,15],[53,10],[77,21],[102,20],
      [102,12],[125,20],[148,19],[166,20],[182,20],[200,6],[212,6]],
    68: [[11,10],[20,10],[29,10],[38,10],[10,29],[17,29],[25,29],[34,29],[40,29]],
    69: [[5,19],[12,18],[12,11],[21,9],[21,17],[29,17],[37,17],[42,13],
      [42,6],[35,6],[28,6],[30,25],[30,32],[17,31],[24,31],[38,31],[42,35],
      [10,45],[18,45],[26,45],[33,45],[41,45],[41,41]],
  };
  if (!layouts[id]) return;
  const tile = quads.find(q => q.solid && q.n[1] === 1 && q.atlas === 0
    && grid.tile(q.c[0]>>1,q.c[2]>>1,1) === 4304 && !grid.tile(q.c[0]>>1,q.c[2]>>1,2));
  if (!tile) return;
  const [u,v] = tile.uv[0];
  const uv = [[u+8,v+8],[u+8,v+24],[u+24,v+24],[u+24,v+8]];
  const panels = new Map(quads.filter(q => q.detail && q.n[1] === -1
    && q.c[1] % 1 === 0 && q.c[0] % 2 === 1 && q.c[2] % 2 === 1)
    .map(q => [q.c[0]+','+q.c[2], q.c[1]]));
  for (const [i,j] of layouts[id]) {
    const x=2*i+1, z=2*j+1, y=panels.get(x+','+z);
    if (y === undefined) continue;
    const rect = (dx,dz,drop,gain,diffuser=false) => {
      const h=y-drop;
      const p=[[x-dx,h,z+dz],[x-dx,h,z-dz],[x+dx,h,z-dz],[x+dx,h,z+dz]];
      quads.push(prepare({ p,n:[0,-1,0],uv,atlas:0,solid:false,both:false,detail:true,decal:true,lampGain:gain,diffuser }));
    };
    rect(0.95,0.35,0.025,0.2);
    rect(0.89,0.29,0.048,0.48);
    rect(0.8,0.21,0.075,1,true);
  }
}
