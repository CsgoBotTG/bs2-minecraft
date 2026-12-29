import { beamBuilder } from './city.mjs';

// Fixed scenery only. Sample the actual map's static atlas, never a slot number:
// changing the set of requested tiles can move every slot.
export function workshop(quads, picture, prepare) {
  const beam = beamBuilder(quads, picture, prepare);
  function paint(x,y,z, l=0,t=0,r=32,b=32) {
    const source = quads.find(q => q.solid && q.atlas === 0 &&
      q.c[0] === x && q.c[1] === y && q.c[2] === z);
    if (!source) return null;
    const u = Math.round(Math.min(...source.uv.map(p => p[0])));
    const v = Math.round(Math.min(...source.uv.map(p => p[1])));
    return [u+l,v+t,u+r,v+b];
  }
  function face(base, right, up, normal, width, height, colour, lit=false) {
    quads.push(prepare({
      ...picture(base,right,up,normal,width,height,colour,0),
      detail:true, decal:true, both:false, lit, lampGain:1,
    }));
  }
  function post(x,z,lo,hi,w,d,mat) {
    beam([x,lo,z],[x,hi,z],w,d,mat);
  }
  function lamp(x,y,z,metal,glass) {
    for (const sign of [-1,1]) {
      face([x,y,z+sign*.2],[sign,0,0],[0,1,0],[0,0,sign],.40,.64,glass,true);
      face([x+sign*.2,y,z],[0,0,-sign],[0,1,0],[sign,0,0],.4,.64,glass,true);
      for (const side of [-1,1]) post(x+side*.19,z+sign*.19,y,y+.64,.045,.045,metal);
      beam([x+sign*.28,y+.69,z],[x,y+.94,z],.085,.5,metal);
    }
    post(x,z,y-.08,y,.5,.5,metal);
    post(x,z,y+.64,y+.7,.56,.56,metal);
  }
  // Transparent parts of a source picture must remain cut out. Unlike face(),
  // avoid the opaque material resampling path.
  function cutout(base, right, up, normal, width, height, colour) {
    quads.push(prepare({
      ...picture(base,right,up,normal,width,height,colour,0),
      detail:true, decal:true, both:false,
    }));
  }
  // Eight-sided rims, crockery and pointed roofs. One swatch per band.
  // All points are local to the same map as the source, in block units.
  function turned(x,z,y,r,bands,cap) {
    const point = (i,h,d) => [x+d*Math.sin(i*Math.PI/4),h,z+d*Math.cos(i*Math.PI/4)];
    function panel(p,n,[l,t,right,b]) {
      quads.push(prepare({p,n,uv:[[l,t],[l,b],[right,b],[right,t]],atlas:0,
        solid:false, both:false, detail:true, decal:true, lampGain:1}));
    }
    for (const [h,d,colour] of bands) {
      for (let i=0; i<8; i++) {
        const a=(i+.5)*Math.PI/4;
        panel([point(i,h,d),point(i,y,r),point(i+1,y,r),point(i+1,h,d)],
          [Math.sin(a), (r-d)*Math.cos(Math.PI/8)/(h-y), Math.cos(a)],colour);
      }
      y=h;
      r=d;
    }
    if (cap) for (let i=0; i<8; i+=2)
      panel([point(i,y,r),point(i+1,y,r),point(i+2,y,r),[x,y,z]], [0,1,0],cap);
  }
  return { beam, paint, face, post, lamp, cutout, turned };
}

export function sample(q,l=0,t=0,r=32,b=32) {
  const [u,v] = q.uv[0].map(Math.round);
  return [u+l,v+t,u+r,v+b];
}

// A block face has one continuous UV rectangle per layer. Extend a repeating
// picture by the actual overhang so a tile can sample across either seam (or
// both) without stretching the last pixel or reading blank atlas padding.
export function repeatFloor(img, grid, quads, repeat, createCanvas) {
  const { width: w, height: h } = img;
  // Reproduce the original support mask before rounding the texture offset.
  // For example, 16 rows over a 96px picture yield 64.00000000000003.
  // The old exporter omitted even the apparently aligned rows 0 and 3.
  const repeats = grid.h * 32 / h;
  const offset = (Math.ceil(repeats) - repeats) * h;
  let width = w, height = h;
  for (let z = 0; z < grid.h; z++) for (let x = 0; x < grid.w; x++) {
    const u = x * 32 % w, raw = (z * 32 + offset) % h;
    const crossing = u + 32 > w || raw + 32 > h;
    const v = crossing ? Math.round(raw) : raw;
    if (crossing && !repeat) continue; // Authored backdrops with their own wall crops.
    width = Math.max(width, u + 32);
    height = Math.max(height, v + 32);
    // Keep the original collision mask. Previously missing tiles are a backing
    // layer only, never a new solid under a bridge or in a pit.
    quads.push({
      p: [[x*2,-.03,z*2],[x*2,-.03,z*2+2],[x*2+2,-.03,z*2+2],[x*2+2,-.03,z*2]],
      uv: [[u,v],[u,v+32],[u+32,v+32],[u+32,v]], n: [0,1,0],
      atlas: 3, solid: true, both: true, detail: crossing, backing: crossing,
    });
  }
  const canvas = createCanvas(Math.ceil(width / 16) * 16, Math.ceil(height / 16) * 16);
  const ctx = canvas.getContext('2d');
  for (let y = 0; y < height; y += h) for (let x = 0; x < width; x += w) ctx.drawImage(img, x, y);
  return canvas;
}

// A VX mass can span several houses, or end halfway through a roof at
// the edge of the map. Its last six map rows then put the *next* roof at
// street level. Recover only known, unbroken columns of the nearer house.
// start/end are the top row on layer 2, rows are offsets from it, top down.
const facades = [
  { start:258, end:263, depth:4, rows:[3,4,5,6,7,8] }, // City_TileC, timber over two stone courses
  { start:524, end:527, depth:3, rows:[0,1,2,3,4] }, // City_TileD gable, no false door below
  { start:653, end:655, depth:3, rows:[0,1,2,3,4,5] }, // City_TileD, turret, stop above its door
  { start:641, end:643, depth:4, rows:[0,1,2,3,4,5] }, // hipped roof, eave and windows
];
const displaced = id => (id >= 258 && id <= 279 && id % 8 >= 2)
  || (id >= 640 && id <= 663) || id === 395 || id === 403; // clear filler beside the pitch

// Do not consume a sign, parapet or other unrecognised art in a mixed strip.
const houseArt = id => (id >= 258 && id <= 327 && id % 8 >= 2)
  || id === 395 || id === 403 || (id >= 640 && id <= 715);

function cityHouse(grid) {
  const sheets = grid.tileset.tileset_names;
  return sheets[4] === 'TileA5_interior' && sheets[6] === 'City_TileC' && sheets[7] === 'City_TileD';
}

// A clipped gable can lack the wooden courses entirely. Request them before
// atlas packing, only when another roof occupies the foot of the same mass.
export function reserveGable({grid,stripOf,requestComposite}) {
  if (!cityHouse(grid)) return;
  for (let i=0; i<stripOf.length; i++) {
    const strip = stripOf[i];
    if (!strip || grid.tile(i%grid.w, Math.floor(i/grid.w), 2) !== 524) continue;
    if (!strip.slice(0,2).some(c => displaced(grid.tile(c.x,c.y,2)))) continue;
    for (let id=548; id<=559; id++) if (id%8>=4) requestComposite([1581,id],0,true);
    return;
  }
}

export function facadeMaterials({ grid, staticAtlas, stripOf, solidBase }, quads, slot, pad) {
  if (!cityHouse(grid)) return 0;
  const { w, h } = grid;
  const tile = (x,z) => x >= 0 && x < w && z >= 0 && z < h && stripOf[x+z*w]
    && grid.tile(x,z,0) === 1581 && !grid.tile(x,z,1) && grid.tile(x,z,2);
  const stacks = new Map();
  for (const q of quads) {
    if (!q.solid || q.detail || q.decal || q.used || q.atlas !== 0 || q.n[1] || q.n[2] > 0) continue;
    const [dx,,dz] = q.n;
    const x = (q.c[0]-dx-1)/2, z = (q.c[2]-dz-1)/2;
    if (!Number.isInteger(x) || !Number.isInteger(z) || !tile(x,z) || !grid.anyPassable(x+dx,z+dz)) continue;
    const key = (x+z*w)*3 + dx+1;
    if (!stacks.has(key)) stacks.set(key, { x,z, courses:[] });
    stacks.get(key).courses.push(q);
  }
  const { index, cols } = staticAtlas;
  const at = i => [i % cols * slot + pad, Math.floor(i / cols)*slot + pad];
  let changed = 0;
  for (const { x,z,courses } of stacks.values()) {
    const i = x+z*w, strip = stripOf[i], count = courses.length;
    if (count < 4 || count !== strip.length || count > 6 || strip.some(c => c.ext || !tile(c.x,c.y))) continue;
    const ids = strip.map(c => grid.tile(c.x,c.y,2));
    if (!ids.every(houseArt)) continue;
    // A three-column turret can be backed by the doorway of a second
    // building. Only take its intact jambs if the very same turret ends
    // in the two transparent filler tiles, exposing the false door.
    const cap = tile(x,z);
    const jamb = courses[0].n[2] === -1 && (cap === 653 || cap === 654)
      && ids[0] === cap+60 && ids[1] === cap+52 && tile(x+655-cap,z) === 655
      && stripOf[i+655-cap]?.slice(0,2).every((c,j) => tile(c.x,c.y) === 403-8*j);
    if (!jamb && !displaced(ids[0]) && !displaced(ids[1])) continue;
    courses.sort((a,b) => a.c[1]-b.c[1]);
    // Match the exact original opaque composite and UV winding after regional
    // edits. Reject partial faces, mixed layers, repaints and paired A3/A4 walls.
    if (!courses.every((q,r) => {
      const source = index.get('O1581,'+ids[r]+'|0');
      if (source == null || q.c[1] !== 2*solidBase[i]+1+2*r || q.ss !== 4 || q.tt !== 4) return false;
      const [u,v] = at(source);
      return q.uv.every(([s,t],j) => Math.abs(s-u-(j>=2?32:0)) < .01 && Math.abs(t-v-(j===1||j===2?32:0)) < .01);
    })) continue;
    // The local roof must run down the sheet and continue across at least
    // one neighbouring column. A lone gable, awning or corner is insufficient.
    for (let top=z; top>=Math.max(0,z-5); top--) {
      const base = tile(x,top);
      const model = facades.find(f => base>=f.start && base<=f.end);
      if (!model || (cap !== base+8*(z-top) && !model.rows.some(r => cap === base+8*r))) continue;
      const complete = d => {
        if (base+d < model.start || base+d > model.end) return false;
        for (let j=0; j<model.depth; j++) if (tile(x+d,top+j) !== base+d+8*j) return false;
        return true;
      };
      if (!complete(0) || !(complete(-1) || complete(1))) continue;
      const art = model.rows.map(r => base+8*r);
      // End on full stones, above the painted doors and below the windows.
      if (model.start === 524) art.push(base % 2 ? 327 : 322);
      if (base === 654) art[5] = 685;
      const targets = art.slice(-count).reverse().map(id => index.get('O1581,'+id+'|0'));
      if (targets.some(t => t == null)) break;
      for (const [j,q] of courses.entries()) {
        const [u,v] = at(targets[j]);
        const [a,b] = q.uv[0];
        // The north face runs east to west. Its tile columns already run
        // backwards, so reverse the pixels too to join windows and cornices.
        q.uv = q.uv.map(([s,t]) => [u+(q.n[2] === -1 ? 32-(s-a) : s-a), v+t-b]);
      }
      changed += count;
      break;
    }
  }
  return changed;
}
