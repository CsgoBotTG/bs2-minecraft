// The reception hall on map 12 is sunk two tiles below the exterior. The north
// wall ends at y=1. Use that lintel as the datum for the plaster ceiling.
export function reception(grid, quads, prepare) {
  if (grid.w !== 30 || grid.h !== 25 || grid.tile(4, 5, 0) !== 6835) return;
  const wall = (x, y, z) => quads.find(q => q.solid && q.atlas === 0 && q.c[0] === x && q.c[1] === y && q.c[2] === z);
  const plaster = wall(43, -1, 16), trim = wall(43, -3, 16);
  if (!plaster || !trim || !wall(29, -4, 45)) return;
  const face = (p, n, uv) => quads.push(prepare({ p, n, uv, atlas: 0, solid: false, both: false, detail: true, decal: true }));
  const underside = (l, r, a, b, y, uv) => face([[l,y,b],[l,y,a],[r,y,a],[r,y,b]], [0,-1,0], uv);
  const [u,v] = trim.uv[0];
  const wood = [[u+2,v+23],[u+2,v+30],[u+30,v+30],[u+30,v+23]];
  for (let x = 10; x < 48; x += 2) {
    for (let z = 16; z < 42; z += 2) underside(x,x+2,z,z+2,1,plaster.uv);
    // Shallow boxed ribs frame the entrance and the two side doors.
    for (const z of [16.25, 22, 32, 41.75]) {
      const l = x, r = x+2, a = z-0.24, b = z+0.24;
      underside(l,r,a,b,0.64,wood);
      face([[l,1,b],[l,0.64,b],[r,0.64,b],[r,1,b]], [0,0,1], wood);
      face([[r,1,a],[r,0.64,a],[l,0.64,a],[l,1,a]], [0,0,-1], wood);
    }
  }
  for (let z = 42; z < 50; z += 2) underside(28,30,z,z+2,1,plaster.uv);
}

// Replace only the uniform white ceramic in the ward. Keep blood, trim and event decals.
export function ceramic(data, size) {
  if (data.length !== size * size * 4) return;
  // The VR renderer composites the tile and its overlays into a single image.
  // Leave the coloured parts and dark contact shadows exactly as supplied.
  for (let y=0; y<size; y++) for (let x=0; x<size; x++) {
    const i = (y*size+x)*4;
    const min = Math.min(data[i], data[i+1], data[i+2]);
    const max = Math.max(data[i], data[i+1], data[i+2]);
    if (data[i+3] !== 255 || min < 228 || max-min > 4) continue;
    const grout = x % 16 === 0 || y % 16 === 0;
    const tone = grout ? 151 : 206 + (((x>>4)^(y>>4)) ? 5 : 0)
      + ((x*13+y*7+x*y*3)%7) + ((y+x)%16 < 4 ? 3 : 0);
    const v = data[i]*tone/255;
    data[i] = v*0.94;
    data[i+1] = v*0.975;
    data[i+2] = v;
  }
}

// The second ward uses one continuous depressed floor. Span only the roof
// above these corridors, including recesses, never the isolated upper levels.
export function wardCeiling(grid, quads, prepare) {
  if (grid.w !== 65 || grid.h !== 45) return;
  const tile = y => quads.find(q => q.atlas === 0 && q.solid && q.c[0] === 69 && q.c[1] === y && q.c[2] === 36);
  const panel = tile(-3), trim = tile(-5);
  if (!panel || !trim) return;
  const [u,v] = trim.uv[0];
  const wood = [[u+2,v+23],[u+2,v+30],[u+30,v+30],[u+30,v+23]];
  const add = (p, n, uv) => quads.push(prepare({ p,n,uv,atlas:0,solid:false,both:false,detail:true,decal:true }));
  const floor = quads.filter(q => q.solid && q.n[1] === 1 && (q.c[1] === -6 || q.c[1] === -5));
  for (const q of floor) {
    const [x,,z] = q.c;
    const l=x-1, r=x+1, a=z-1, b=z+1;
    add([[l,0,b],[l,0,a],[r,0,a],[r,0,b]], [0,-1,0], panel.uv);
    if (q.c[1] === -5) continue; // Also span the raised reception counter.
    if (z >= 36 && z < 44 && (x < 34 || x >= 52)) {
      if ((x-1)%12) continue;
      add([[l,-0.32,b],[l,-0.32,a],[l+0.38,-0.32,a],[l+0.38,-0.32,b]], [0,-1,0], wood);
      for (const s of [-1,1]) {
        const j=l+(s+1)*0.19;
        add([[j,0,z+s],[j,-0.32,z+s],[j,-0.32,z-s],[j,0,z-s]], [s,0,0],wood);
      }
    } else if (x >= 34 && x < 52 && [49,61,73].includes(z)) {
      add([[l,-0.32,a+0.38],[l,-0.32,a],[r,-0.32,a],[r,-0.32,a+0.38]], [0,-1,0], wood);
      for (const s of [-1,1]) {
        const j=a+(s+1)*0.19;
        add([[x-s,0,j],[x-s,-0.32,j],[x+s,-0.32,j],[x+s,0,j]], [0,0,s],wood);
      }
    }
  }
}
