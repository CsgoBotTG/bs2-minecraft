import { takeCross } from './ward-props.mjs';

// Swing doors on the far lip of a touch exit. The whole approach and
// the arrival tile stay clear. Each ward supplies its own trim and plaster.
export function wardExit(face,trim,plaster,[x,y,z],height,nx=0,nz=-1) {
  const at = (u,h,d) => [x+u*nz-(1-d)*nx, y+h, z-u*nx-(1-d)*nz];
  const panel = (l,r,b,t,d,uv) =>
    face([at(l,t,d),at(l,b,d),at(r,b,d),at(r,t,d)],[nx,0,nz],uv);
  panel(-1,1,0,4,.02,trim);
  for (let h=4; h<height; h+=2) panel(-1,1,h,Math.min(height,h+2),.02,plaster);
  panel(-1,1,3.8,4.1,.07,trim);
  for (const s of [-1,1]) {
    const centre = .48*s;
    panel(centre-.42,centre+.42,.18,3.7,.05,plaster);
    panel(centre-.27,centre+.27,2.1,3.24,.08,trim);
    panel(centre-.42,centre+.42,1.1,1.38,.1,trim);
  }
}

// The reception hall on map 12 is sunk two tiles below the exterior. The north
// wall ends at y=1. Use that lintel as the datum for the plaster ceiling.
export function reception(grid, quads, prepare) {
  if (grid.w !== 30 || grid.h !== 25 || grid.tile(4, 5, 0) !== 6835) return;
  const wall = (x, y, z) => quads.find(q => q.solid && q.atlas === 0 && q.c[0] === x && q.c[1] === y && q.c[2] === z);
  const plaster = wall(43, -1, 16), trim = wall(43, -3, 16);
  if (!plaster || !trim || !wall(29, -4, 45)) return;
  const face = (p, n, uv) => quads.push(prepare({ p, n, uv, atlas: 0, solid: false, both: false, detail: true, decal: true }));
  medicineChair(grid, quads, face);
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
  if (grid.tile(14,24,1) === 4336) wardExit(face,wood,plaster.uv,[29,-4,49],5);
  for (let z = 42; z < 50; z += 2) underside(28,30,z,z+2,1,plaster.uv);
}

// The four planes of 68/76 intersect the moving billboard of 12/e7. Keep the
// empty chair after the saleswoman leaves and leave all collision to the event.
function medicineChair(grid, quads, face) {
  if (grid.tile(14,8,2) !== 68 || grid.tile(14,9,2) !== 76) return;
  const cross = quads.filter(q => q.both && !q.solid && q.atlas === 0 && q.c[0] === 29 && q.c[2] === 19
    && (q.c[1] === -1 || q.c[1] === -3));
  if (cross.length !== 4) return;
  const front = y => cross.find(q => q.c[1] === y && q.n[2] === 1);
  const top = front(-1), bottom = front(-3);
  if (!top || !bottom || ![-1,-3].every(y => cross.some(q => q.c[1] === y && q.n[0] === 1))) return;
  for (const q of cross) quads.splice(quads.indexOf(q), 1);

  const swatch = (q, x, y, w, h) => {
    const u = Math.round(q.uv[0][0])+x, v = Math.round(q.uv[0][1])+y;
    return [[u,v],[u,v+h],[u+w,v+h],[u+w,v]];
  };
  const timber = swatch(bottom, 1, 8, 3, 10), gold = swatch(top, 6, 19, 20, 3);
  const velvet = swatch(bottom, 6, 13, 20, 10), back = swatch(bottom, 7, 0, 18, 11);
  function box(l,r,y,h,a,b,uv) {
    face([[l,h,b],[l,y,b],[r,y,b],[r,h,b]], [0,0,1], uv);
    face([[r,h,a],[r,y,a],[l,y,a],[l,h,a]], [0,0,-1], uv);
    face([[l,h,a],[l,y,a],[l,y,b],[l,h,b]], [-1,0,0], uv);
    face([[r,h,b],[r,y,b],[r,y,a],[r,h,a]], [1,0,0], uv);
    face([[l,h,a],[l,h,b],[r,h,b],[r,h,a]], [0,1,0], uv);
    face([[l,y,b],[l,y,a],[r,y,a],[r,y,b]], [0,-1,0], uv);
  }
  // The floor is at -4. The fixed pose sinks 0.15 below its pivot at -3.
  box(28.24,29.76,-3.47,-3.32,18.19,19.81,timber);
  box(28.24,29.76,-3.32,-3.15,18.37,19.81,velvet);
  box(28.24,29.76,-3.32,-1.34,18.19,18.37,back);
  box(28.24,29.76,-1.34,-1.18,18.19,18.37,gold);
  for (const x of [28.15,29.85]) {
    box(x-.09,x+.09,-4,-1.12,18.18,18.38,timber);
    box(x-.09,x+.09,-4,-2.81,19.61,19.81,timber);
    box(x-.09,x+.09,-2.81,-2.68,18.38,19.81,timber);
    box(x-.11,x+.11,-1.12,-.98,18.16,18.4,gold);
  }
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
    if (x === 43 && z === 89 && q.c[1] === -6) wardExit(add,wood,panel.uv,q.c,6);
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

// Map 67 packs separate rooms at three floor heights into one strip. The
// switch room and its neighbour are above the other wards. The sunken end
// of the long room at x=148 shares a roof with its upper landing.
export function treatmentRooms(grid, quads, prepare) {
  if (grid.w !== 225 || grid.h !== 25 || grid.tile(53,8,1) !== 4324) return;
  const wall = (x,y,z) => quads.find(q => q.solid && q.atlas === 0 && q.c[0] === x && q.c[1] === y && q.c[2] === z);
  const plaster = wall(107,3,16), skirting = wall(98,1,21);
  if (!plaster || !skirting) return;
  const [u,v] = skirting.uv[0];
  const wood = [[u+2,v+23],[u+2,v+30],[u+30,v+30],[u+30,v+23]];
  const face = (p,n,uv = wood) => quads.push(prepare({ p,n,uv,atlas:0,solid:false,both:false,detail:true,decal:true }));
  const underside = (l,r,a,b,h,uv) => face([[l,h,b],[l,h,a],[r,h,a],[r,h,b]], [0,-1,0], uv);

  filingCabinets(grid,quads,face);

  // The VR mass behind the six screen tiles otherwise looks like a plaster wall.
  // Mirror the same cloth on the reverse and wrap the exposed end in its metal trim.
  if (grid.tile(49,14,2) === 355 && grid.tile(54,14,2) === 356) {
    for (let x=99; x<=109; x+=2) for (const y of [1,3]) {
      const front=wall(x,y,30), back=wall(x,y,28);
      if (front && back && front.n[2] === 1 && back.n[2] === -1) {
        back.uv = [...front.uv].reverse();
        if (x === 109) {
          const end=wall(110,y,29);
          const [a,b]=front.uv[0];
          if (end) end.uv=[[a+22,b],[a+22,b+32],[a+31,b+32],[a+31,b]];
        }
      }
    }
  }

  // Cross beams divide the beds, the privacy screen and the entrance into bays.
  // Tile columns inclusive, followed by the rows at which each beam starts.
  const bays = [
    [9,14,18], [26,34,19], [49,57,9,14,19], [74,83,18], [97,108,13,18],
    [142,151,12,16], [178,185,18], [196,205,8], [208,217,8],
  ];
  for (const q of quads.filter(q => q.solid && q.n[1] === 1)) {
    const [x,y,z] = q.c;
    const i = (x-1)/2, j = (z-1)/2;
    const raised = (i >= 26 && i <= 34 && j >= 16 && (j < 22 || i === 29))
      || (i >= 49 && i <= 57 && j >= 8 && (j < 22 || i === 53));
    const h = raised ? 6 : 0;
    if (y >= h) continue;
    // The deep stair at x=148 has its own full-height closure in art/ward.
    if (h-y === 6 && grid.tile(i,j,1) === (i === 0 ? 4324 : 4336)) {
      if (j === 24 && [11,29,53,77,102,125,166,182].includes(i)) wardExit(face,wood,plaster.uv,q.c,6);
      if (j === 0 && [147,200,212].includes(i)) wardExit(face,wood,plaster.uv,q.c,6,0,1);
      if (i === 0 && j === 14) wardExit(face,wood,plaster.uv,q.c,6,1,0);
    }
    const l=x-1, r=x+1, a=z-1, b=z+1;
    underside(l,r,a,b,h,plaster.uv);
    if (bays.some(row => i >= row[0] && i <= row[1] && row.includes(j,2))) {
      const bottom = h-0.32;
      underside(l,r,a,a+0.4,bottom);
      face([[l,h,a+0.4],[l,bottom,a+0.4],[r,bottom,a+0.4],[r,h,a+0.4]], [0,0,1]);
      face([[r,h,a],[r,bottom,a],[l,bottom,a],[l,h,a]], [0,0,-1]);
    }
    // A continuous cornice down both sides of the switch room, just below the beams.
    if ((i === 49 || i === 57) && j >= 8 && j < 22) {
      const s = i === 49 ? 1 : -1;
      const edge = x-s*0.68;
      underside(Math.min(edge,x-s),Math.max(edge,x-s),a,b,h-0.48);
      face([[edge,h,z+s],[edge,h-0.48,z+s],[edge,h-0.48,z-s],[edge,h,z-s]], [s,0,0]);
    }
  }
}


// 67, lower landing by Dorothy's case notes. The drawer fronts and top
// are painted in perspective on two tiles. Fold the top back and use the
// unpainted metal for the sides and rear, including the freestanding unit.
function filingCabinets(grid,quads,face) {
  for (const [i,j] of [[142,16],[144,16],[143,19]]) {
    if (grid.tile(i,j,2)!==827 || grid.tile(i,j-1,2)!==819) continue;
    const x=2*i+1, z=2*j+1;
    const fronts=takeCross(quads,x,-12,z,[-11,-9]);
    if (!fronts) continue;
    const [lower,upper]=fronts;
    const [u,v]=upper.uv[0];
    const crop=(l,t,r,b)=>[[u+l,v+t],[u+l,v+b],[u+r,v+b],[u+r,v+t]];
    const metal=crop(4,3,28,13);
    // Stand back from e81 at (142,16). e90 occupies the gap between
    // cabinets, so even the projecting lip stays in the source tile.
    const a=z-(j===16 ? .98 : .65), b=i===142?z-.23:z+.65;
    const l=x-.95, r=x+.95;
    face([[l,-10,b],[l,-12,b],[r,-12,b],[r,-10,b]], [0,0,1],lower.uv);
    face([[l,-9,b],[l,-10,b],[r,-10,b],[r,-9,b]], [0,0,1],crop(0,16,32,32));
    face([[l,-9,a],[l,-9,b],[r,-9,b],[r,-9,a]], [0,1,0],crop(0,0,32,16));
    face([[r,-9,a],[r,-12,a],[l,-12,a],[l,-9,a]], [0,0,-1],metal);
    face([[l,-9,a],[l,-12,a],[l,-12,b],[l,-9,b]], [-1,0,0],metal);
    face([[r,-9,b],[r,-12,b],[r,-12,a],[r,-9,a]], [1,0,0],metal);
  }
}
