// Map 56. Distances are in Minecraft blocks. Keep the original solid shell,
// waterfall faces and landings, including the two drops at z=18 and z=146.
import { fittings } from './sewer-fittings.mjs';
import { waterfall, upperSill } from './sewer-shaft.mjs';
import { portal, bore, outlet, cityStairs, fanlight, crossing } from './sewer-portals.mjs';

export function swatch(q, gain, l = 0, t = 0, r = 32, b = 32) {
  const [u,v] = q.uv[0].map(Math.round);
  return { atlas: q.atlas, lampGain: gain, uv: [[u+l,v+t],[u+l,v+b],[u+r,v+b],[u+r,v+t]] };
}

function materials(quads) {
  const source = (x,y,z) => quads.find(q => q.atlas === 0 && q.c[0] === x && q.c[1] === y && q.c[2] === z);
  const ashlar = source(71,23,37), moss = source(71,3,38), coping = source(59,25,12);
  const post = source(59,25,13), lamp = source(59,27,13), barrel = source(77,1,51);
  const timber = source(23,22,15), flagstone = source(35,22,15);
  const growth = source(65,23,12), stair = source(45,22,3) ?? flagstone;
  const stream = quads.find(q => q.atlas===1 && q.c[0]===49 && q.c[2]===146 && q.c[1]===-5);
  const copper = quads.find(q => q.atlas===0 && q.n[2]===1 && q.c[0]>27 && q.c[0]<28 && q.c[1]===9 && q.c[2]>45 && q.c[2]<46);
  if (![ashlar,moss,coping,post,lamp,barrel,timber,flagstone,stream,copper].every(Boolean)) return;
  return {
    tread: swatch(stair, .85,0,0,32,8), riser: swatch(stair, .46,0,7,32,15),
    market: swatch(source(49,-42,215) ?? flagstone, 0), deep: swatch(moss,.18),
    reflection: swatch(lamp, 1.18,12,17,20,22),
    seep: swatch(growth ?? moss, .72), masonry: swatch(moss, .87), vault: swatch(ashlar, .73), wet: swatch(ashlar, .95),
    stone: swatch(flagstone, 1), trim: swatch(coping, 1.08, 0,16,32,31),
    shadow: swatch(ashlar, .35), silt: swatch(ashlar, .19), iron: swatch(post, .88, 13,5,19,29),
    hoop: swatch(post, 1.45, 13,5,19,29), rust: swatch(copper, .68, 11,15,18,21),
    water: swatch(stream, 0, 1,4,31,26),
    stave: swatch(barrel, 1, 8,13,24,20), plank: swatch(timber, .88, 7,10,26,30),
    glass: { ...swatch(lamp, 3, 12,17,20,22), lit:true },
  };
}

// Wind the face towards the given axis. Derive the lighting normal from
// the actual corners so each facet of a curved surface gets its own slope.
export function mesh(result, prepare, palette) {
  function face(p, mat, axis, sign = 1, both = false) {
    const a = p[1].map((v,i) => v-p[0][i]), b = p[3].map((v,i) => v-p[0][i]);
    let n = a.map((_,i) => a[(i+1)%3]*b[(i+2)%3] - a[(i+2)%3]*b[(i+1)%3]);
    if (axis !== undefined && n[axis]*sign < 0) {
      p.reverse();
      n = n.map(v => -v);
    }
    result.push(prepare({ ...mat, p, n, solid:false, both, detail:true, decal:true }));
  }
  function box(x,y,z,w,h,d,mat,openAxis) {
    const l=x-w/2, r=x+w/2, t=y+h, a=z-d/2, b=z+d/2;
    for (const s of [-1,1]) {
      const X = s > 0 ? r : l, Y = s > 0 ? t : y, Z = s > 0 ? b : a;
      if (openAxis!==2) face([[l,t,Z],[l,y,Z],[r,y,Z],[r,t,Z]], mat, 2,s);
      if (openAxis!==0) face([[X,t,a],[X,y,a],[X,y,b],[X,t,b]], mat, 0,s);
      if (openAxis!==1) face([[l,Y,a],[l,Y,b],[r,Y,b],[r,Y,a]], mat, 1,s);
    }
  }
  // Surface of revolution about X, Y or Z. The two radii may taper or
  // form an annulus (same axial position, different radii).
  function turn(axis, centre, profile, sides = 8) {
    const u=(axis+1)%3, v=(axis+2)%3;
    function point(i, [at,r]) {
      const p = centre.slice(), angle = (i+.5)*2*Math.PI/sides;
      p[axis] += at;
      p[u] += Math.cos(angle)*r;
      p[v] += Math.sin(angle)*r;
      return p;
    }
    for (let j=1; j<profile.length; j++) {
      const prev=profile[j-1], next=profile[j];
      if (!next[2]) continue;
      for (let i=0; i<sides; i++) {
        // Tangent crossed with the profile points out on an ascending run.
        face([point(i,next),point(i,prev),point(i+1,prev),point(i+1,next)],next[2]);
      }
    }
  }
  function lantern(x,y,z,ceiling) {
    const { iron, hoop, glass } = palette;
    box(x,y+.92,z,.105,ceiling-y-.91,.105,iron,1);
    box(x,y,z,.65,.13,.65,hoop);
    box(x,y+.13,z,.50,.64,.50,glass,1);
    if (z<146) for (const a of [-.255,.255]) for (const b of [-.255,.255]) box(x+a,y+.13,z+b,.07,.64,.07,iron,1);
    box(x,y+.77,z,.73,.13,.73,iron);
    box(x,y+.90,z,.39,.09,.39,hoop);
  }
  return { face, box, turn, lantern, swatch, ...palette };
}

// One barrel vault with dark reveals on the ribs. The crown and the
// springing line meet at the same points on both sides of each bay.
export function vault(m, axis, from, to, left, right, spring, rise, ribs) {
  const mid = (left+right)/2, radius = (right-left)/2;
  const count = Math.ceil(radius/2)*2;
  const point = (s,i,depth=0) => {
    const angle = i*Math.PI/count;
    const u = mid-(radius-depth)*Math.cos(angle), y = spring+(rise-depth)*Math.sin(angle);
    return axis === 2 ? [u,y,s] : [s,y,u];
  };
  for (let i=0; i<count; i++) {
    function span(a,b,depth,mat) {
      m.face([point(a,i,depth),point(b,i,depth),point(b,i+1,depth),point(a,i+1,depth)],mat,1,-1);
    }
    for (let a=from; a<to; a+=3) span(a,Math.min(a+3,to),0,(i+a)%7 ? m.vault : m.wet);
    for (const s of ribs) {
      span(s-.4,s+.4,.48,m.trim);
      for (const sign of [-1,1]) {
        const k=s+.4*sign;
        m.face([point(k,i),point(k,i,.48),point(k,i+1,.48),point(k,i+1)],i%2 ? m.stone : m.wet,axis,sign);
      }
    }
  }
  for (const s of ribs) for (const sign of [-1,1]) {
    const side=mid+sign*(radius-.13);
    const [x,z] = axis===2 ? [side,s] : [s,side];
    const section = (base,height,width,mat) => m.box(x,spring+base,z,width,height,width,mat);
    section(-3.9,.49,1.04,m.wet);
    section(-3.41,2.82,.72,m.stone);
    section(-.59,.33,.95,m.wet);
    section(-.26,.27,1.16,m.trim);
  }
}

// Segmented pipe runs with a raised flange at each joint.
export function pipe(m,axis,centre,length,r,mat) {
  const segments = Math.ceil(length/7);
  const sides = r<.34 ? 6 : 8;
  for (let i=0; i<segments; i++) {
    const a=length*i/segments, b=length*(i+1)/segments;
    m.turn(axis,centre,[[a,r],[b,r,mat]],sides);
    if (!i) continue;
    m.turn(axis,centre,[[a-.18,r],[a,r+.10,m.hoop],[a+.18,r,m.iron]],sides);
  }
  if (axis!==1) m.turn(axis,centre,[[0,.01],[0,r,m.iron],[length,r],[length,.01,m.iron]],sides);
}

// An iron screen in a deep stone arch at the blind end of the east gallery.
function grate(m) {
  const arch = (angle,r,x) => [x,1.9+Math.sin(angle)*r,45+Math.cos(angle)*r];
  for (let i=0; i<12; i++) {
    const a=i*Math.PI/12, b=(i+1)*Math.PI/12;
    m.face([arch(a,3.5,85.53),arch(a,2.83,85.53),arch(b,2.83,85.53),arch(b,3.5,85.53)],i%2 ? m.stone : m.wet,0,-1);
    for (const r of [2.83,3.5]) {
      m.face([arch(a,r,85.53),arch(a,r,86),arch(b,r,86),arch(b,r,85.53)],m.trim,1,r>3 ? 1 : -1);
    }
  }
  for (const sign of [-1,1]) m.box(85.76,0,45+sign*3.165,.48,1.9,.67,m.wet);
  for (let i=-5; i<=5; i++) {
    const d=i*.52, h=1.9+Math.sqrt(2.83**2-d*d);
    m.box(85.946,0,45+d,.09,h,.525,m.shadow);
    m.box(85.8,0,45+d,.15,h+.09,.14,m.iron);
  }
  for (const y of [.48,1.75,3.06]) m.box(85.68,y,45,.11,.13,y>2 ? 5.4 : 5.68,m.hoop);
}

// A cross wall above a passage, or beyond the far end of a shaft.
function screen(m,z,left,right,bottom,top,sign) {
  for (let x=left; x<right; x+=2) for (let y=bottom; y<top; y+=2) {
    const t=Math.min(y+2,top);
    m.face([[x,t,z],[x,y,z],[x+2,y,z],[x+2,t,z]],m.masonry,2,sign);
  }
}

function headworks(m) {
  vault(m,2,0,12,38,54,25.9,4,[2,10]);
  cityStairs(m);
  upperSill(m);
  vault(m,0,22,88,12,36,25.9,5,[]);
  // Entry lintel. Keep the two stair heads through R7 open underneath.
  screen(m,12,38,54,25.9,30,-1);
  screen(m,36,38,86,23,27,-1);
  for (const x of [48,78]) screen(m,36.02,x,x+2,5,24,-1);
  for (let z=12; z<36; z+=2) {
    m.face([[22,31,z],[22,26,z],[22,26,z+2],[22,31,z+2]],m.masonry,0);
  }
  for (const x of [30,46,68,82]) {
    m.box(x,27.65,24,.56,.52,24,m.iron);
    m.lantern(x,25.25,15.5,27.65);
  }
  pipe(m,0,[22,25.27,12.47],66,.25,m.iron);
  for (const x of [26,34,39,45,53,62,72,80,86]) m.box(x,25.39,12.47,.16,2,.16,m.hoop);
  for (const x of [41,55,67,84]) {
    for (let y=-8; y<25; y+=4) m.box(x,y,35.59,.87,Math.min(26-y,4),.84,m.wet,1);
    m.box(x,24.84,35.47,1.24,.31,1.09,m.trim);
  }
  // Tie the distant wall back to its foundation. The emissive panes
  // show the far edge at the height of the original drop.
  for (const x of [42,62,74]) {
    m.box(x,23.34,35.7,.27,.25,.73,m.iron);
    m.lantern(x,22.3,35.48,23.45);
  }
}

// A quarter bend from the large riser into the wall. Match the eight
// vertices at the foot of the vertical run, not a painted end cap.
function returnBend(m,x) {
  function point(i,j) {
    const a=(i+.5)*Math.PI/4, b=j*Math.PI/8, r=.85-.68*Math.sin(a);
    return [x+.68*Math.cos(a),-35.9-r*Math.sin(b),192-r*Math.cos(b)];
  }
  for (let i=0; i<8; i++) for (let j=0; j<4; j++) {
    m.face([point(i,j),point(i+1,j),point(i+1,j+1),point(i,j+1)],m.iron);
  }
}

function drop(m) {
  // Full 42-block fall. No surface crosses a player trajectory from
  // z=146 to z=189. The side pipes descend into the shaft itself.
  screen(m,192,38,60,-38,10,-1);
  waterfall(m);
  for (const x of [38.35,59.65]) for (const z of [153,169,184]) {
    pipe(m,1,[x,-50,z],55,.3,m.rust);
    for (const y of [-31,-17,-3,3.4]) m.box(x,y,z,.75,.38,.93,m.iron);
  }
  for (const x of [40,46,52,58]) {
    m.box(x,-38,191.7,1.44,5,.62,m.wet);
    m.box(x,1.89,191.48,2,.41,1.16,m.trim);
    m.lantern(x,.48,191.13,2);
    for (const y of [-33,-23,-13,-3]) {
      if (y!==-13 || x===40 || x===58) m.box(x,y,191.25,1.84,.37,1.53,m.trim);
      m.box(x,y,191.8,1.46,10,.78,m.stone);
    }
  }
  for (const x of [43,49,55]) {
    pipe(m,1,[x,-35.9,191.15],41.36,.68,m.iron);
    returnBend(m,x);
    for (const y of [-34,-21,-8]) {
      m.box(x+1.25,y+1.41,191.72,.22,.18,.64,m.iron);
      m.lantern(x+1.25,y,191.43,y+1.5);
    }
  }
  m.box(49,3.49,191.31,22,.51,1.36,m.trim);
  m.box(49,-38.28,191.64,22,.62,1.15,m.trim);
  pipe(m,0,[38,5.46,191.37],22,.5,m.rust);
  for (const x of [38,60]) {
    side(m,x,186,192,-38,4,x===38 ? 1 : -1);
  }
  vault(m,2,192,206,38,60,-38.1,4.6,[197,204]);
  screen(m,206,38,60,-38,-33,-1);
  m.lantern(49,-38,197,-33.5);
  for (const x of [46.5,51.5]) m.lantern(x,-38,204,-33.5);
  // The last narrow drain to e43. Keep the transfer cell open.
  bore(m,49,-42,206,220,3,[207,211,215,219]);
  for (const z of [208,216]) m.lantern(49,-39.34,z,-38);
  portal(m,49,-42,206,-1,2.45,1,.54,.59);
  fanlight(m,49,-36.86,206);
  outlet(m,49,-42,220,3,m.market);
}

function channel(m) {
  // A shallow runnel fed by the existing animated outfall at (24,18).
  // Flush iron grids cross the stream at each branch of the collector.
  const run=(a,b,left,right,mat,h)=>m.face([[left,h,a],[left,h,b],[right,h,b],[right,h,a]],mat,1);
  for (let z=38; z<146; z+=2) {
    run(z,z+2,47.54,50.46,m.water,.014);
    for (const x of [47.37,50.63]) {
      m.box(x,.001,z+1,.34,.082,2,z%8 ? m.wet : m.trim,2);
    }
  }
  for (const z of [45,65,93,123,127,141]) {
    for (let i=-4; i<=4; i++) m.box(49,.053,z+i*.22,2.96,.05,.105,m.iron);
    for (const x of [48.55,49.45]) m.box(x,.028,z,.09,.05,2,m.hoop);
  }
}

function side(m,x,from,to,bottom,top,sign) {
  for (let z=from; z<to; z+=2) for (let y=bottom; y<top; y+=2) {
    const t=Math.min(y+2,top);
    m.face([[x,t,z],[x,y,z],[x,y,z+2],[x,t,z+2]],m.masonry,0,sign);
  }
}

// Short service passages share a low brick soffit. The existing stair
// from 4/e9 rises 22 blocks, so its soffit follows the exact slope.
function branches(m) {
  function ceiling(left,right,from,to,h) {
    for (let x=left; x<right; x+=2) for (let z=from; z<to; z+=2) {
      m.face([[x,h,z],[x,h,z+2],[x+2,h,z+2],[x+2,h,z]],m.vault,1,-1);
    }
  }
  ceiling(16,38,90,94,3.93);
  ceiling(30,38,64,68,3.93);
  ceiling(36,38,122,124,3.93);
  ceiling(60,80,126,128,3.93);
  for (let z=104; z<126; z+=2) {
    const y=131.4-z;
    m.face([[78,y,z],[78,y-2,z+2],[80,y-2,z+2],[80,y,z]],m.vault,1,-1);
    // At e41 the rendered ladder slopes continuously, but its side walls
    // start at whole treads and end in two-block courses. Line the exposed
    // edges (up to 1 block below, 1.4 above) just inside the original walls.
    const tread=126-z;
    for (const sign of [-1,1]) {
      const x=79-sign*.984;
      const lining=(bottom,top,stone)=>m.face([
        [x,top,z],[x,bottom,z],[x,bottom-2,z+2],[x,top-2,z+2],
      ],stone,0,sign);
      lining(tread,tread+1.08,m.wet);
      lining(y-1.48,y,m.vault);
    }
  }
  screen(m,126,78,80,3.93,5.4,-1);
  m.lantern(26,2.77,92,3.93);
  m.lantern(69,2.77,127,3.93);
  vault(m,0,6,36,118,128,3.9,2.75,[10,23,32]);
  side(m,6,118,128,4,7,1);
  side(m,36,118,128,4,7,-1);
  for (const x of [10,23,32]) m.lantern(x,3.72,123,6.65);
  // High side chamber with an uninterrupted jump from row 26 to 30 (R9).
  vault(m,2,44,66,10,30,11.9,3.2,[]);
  screen(m,65.976,10,30,4,16,-1);
  side(m,10.024,44,54,8,12,1);
  side(m,10.024,54,66,0,12,1);
  // Start each course at the lower end of the sloping tread. A face
  // centred below the stair is dropped by the voxelizer as buried.
  for (let z=52; z<62; z+=2) side(m,29.976,z,z+2,Math.max(0,58-z),12,-1);
  side(m,29.976,62,66,4,12,-1);
  // The first rung meets the landing at an angle. Line its exposed
  // cheeks without extending the landing across any of the R9 cells.
  for (const x of [24.024,25.976,28.024]) side(m,x,52,54,6,8,x===25.976 ? -1 : 1);
  // Follow the two distinct slopes. Leave the last strip as a coping
  // so a player's view from below reads a ramp, not the voxel staircase.
  for (const [x,sign,grade] of [[24,-1,7/6],[26,1,7/6],[28,-1,1]]) {
    const X=x+sign*.026;
    for (let z=54;z<60;z+=2) {
      const a=(60-z)*grade,b=(58-z)*grade;
      for (let y=-1;y<b-.03;y+=2) {
        const h=Math.min(y+2,b-.03);
        m.face([[X,h,z],[X,y,z],[X,y,z+2],[X,h,z+2]],m.masonry,0,sign);
      }
      m.face([[X,a,z],[X,b-.03,z],[X,b-.03,z+2],[X,b,z+2]],m.wet,0,sign);
      const u=X+sign*.035;
      m.face([[u,a,z],[u,a-.25,z],[u,b-.25,z+2],[u,b,z+2]],m.trim,0,sign);
      m.face([[x,a,z],[u,a,z],[u,b,z+2],[x,b,z+2]],m.trim,1);
    }
  }
  m.lantern(20,11.4,48,15.1);
  for (const x of [13,21,28]) {
    for (let y=0; y<16; y+=4) m.box(x,y,65.82,.76,4,.54,m.wet,1);
    for (const y of [3,7,11]) m.box(x,y,65.69,.98,.35,.66,m.trim);
    m.lantern(x,5.49,65.31,7.17);
  }
  pipe(m,0,[10,9.52,65.55],20,.32,m.rust);
  for (const [l,r] of [[18,38],[60,80]]) {
    ceiling(l,r,190,194,-38.06);
    m.lantern((l+r)/2,-39.38,192,-38.06);
  }
}

// Back the open bottoms at the bottom course of each retaining wall.
// These are visual only. A pit still has NO_TOP, with no landing added.
function sumps(m) {
  for (const [l,r,a,b,y] of [[38,86,18,36,-8],[10,28,54,60,-16],[38,60,146,186,-50]]) {
    for (let x=l; x<r; x+=4) for (let z=a; z<b; z+=4) {
      const right=Math.min(x+4,r), end=Math.min(z+4,b);
      m.face([[x,y,z],[x,y,end],[right,y,end],[right,y,z]],m.silt,1);
    }
  }
}

// On either side of the ladder the fall leaves an exposed wall 22 blocks
// high. Carry two supply lines down it without crossing the stair itself.
function supply(m) {
  for (const x of [76,82]) {
    pipe(m,1,[x,-8,35.55],33.55,.42,m.rust);
    for (const y of [-2,6,14,21]) m.box(x,y,35.71,1.21,.25,.62,m.iron);
  }
  pipe(m,0,[38,25.55,35.55],48,.39,m.rust);
  for (const x of [76,82]) m.box(x,25.08,35.55,.96,.95,.96,m.iron);
  for (const x of [77.52,80.48]) {
    for (let y=-8; y<4; y+=4) m.box(x,y,35.76,.76,4,.62,m.wet);
    m.box(x,4,35.76,.76,.85,.62,m.wet);
    m.box(x,4.85,35.7,.9,.45,.71,m.trim);
  }
  m.box(79,5.3,35.71,4.12,.58,.75,m.stone);
  for (const y of [11.4,19.5]) pipe(m,0,[76,y,35.66],6,.19,m.iron);
  m.box(79,7,35.73,.24,.18,.67,m.iron);
  m.lantern(79,5.93,35.48,7.06);
  for (const x of [43,51,61,71]) {
    m.box(x,.004,39.88,1.72,.018,.39,m.shadow,0);
    for (let i=-3; i<=3; i++) m.box(x+i*.218,.022,39.88,.07,.043,.38,m.hoop,2);
  }
  // Feed the two lines along the south wall into the collector.
  m.box(60.38,1.87,51.59,.69,1.48,.81,m.iron);
  for (const x of [69,80]) {
    m.box(x,2.04,51.86,.16,1.14,.28,m.hoop);
    m.box(x,2.8,51.64,.22,.26,.65,m.iron);
  }
  for (const x of [38.55,59.45]) {
    m.box(x,2.8,52,.81,.81,.81,m.iron);
    m.box(x,2.8,145.65,.81,.81,.8,m.iron);
  }
}

function galleries(m) {
  headworks(m);
  // Junction. The opening at x=78..80 leads to the stair through R7.
  vault(m,0,38,86,38,52,3.9,4.65,[40,55,65,75,83]);
  grate(m);
  portal(m,49,0,38,1,2.34,1,.46,.51);
  pipe(m,0,[60,2.91,51.53],26,.32,m.rust);
  pipe(m,0,[60,2.17,51.7],26,.17,m.iron);
  for (const x of [46,65,83]) m.lantern(x,4.15,45,8.55);
  screen(m,52,38,60,4,10,1);
  for (const z of [38,52]) m.box(49,3.48,z,22,.45,.62,m.trim);

  // The existing walls stop four blocks above the water. Continue the
  // high vault past the R8 lip, with no posts on the waterfall itself.
  vault(m,2,52,192,38,60,3.9,5.8,[56,68,80,86,100,112,118,130,142]);
  for (const x of [38.55,59.45]) {
    pipe(m,2,[x,3.09,52],94,.36,x<49 ? m.iron : m.rust);
    for (const z of [60,76,92,108,124,140]) {
      m.box(x,3.24,z,.18,2.67,.18,m.iron);
      m.lantern(x<49 ? x+1.1 : x-1.1,3.45,z,7.15);
    }
  }
  for (const z of [68,100,130]) m.lantern(49,5.4,z,9.7);
  crossing(m);
  channel(m);
  sumps(m);
  supply(m);
  drop(m);
  branches(m);
}

// The VR mesh stretches one 32-pixel brick over the full height of the
// R9 landing. Repeat it every two blocks on those vertical planes, keeping
// the exact top and bottom and the original stone sample.
function courses(quads,prepare) {
  const lined=[];
  for (const q of quads) {
    const [x,,z]=q.c;
    if (!q.solid || q.atlas || !q.n[2] || !q.p ||
        !(x>=10 && x<=28 && z===54 || x===53 && z===18)) {
      lined.push(q);
      continue;
    }
    const [a,b,c,d]=q.p, count=Math.floor(Math.min(a[1]-b[1],d[1]-c[1])/2);
    if (count<2) { lined.push(q); continue; }
    const lower=([x,y,z],i)=>[x,y-i*2,z];
    for (let i=0;i<count;i++) {
      const last=i===count-1;
      const p=[lower(a,i),last ? b : lower(a,i+1),last ? c : lower(d,i+1),lower(d,i)];
      lined.push(prepare({...q,p}));
    }
  }
  return lined;
}

export function sewer(grid,quads,prepare) {
  if (grid.w!==45 || grid.h!==110 || grid.tile(29,6,2)!==100 ||
      grid.tile(38,25,2)!==134 || grid.tile(35,22,1)!==3488) return quads;
  const palette=materials(quads);
  if (!palette) return quads;
  const result=[], m=mesh(result,prepare,palette);
  galleries(m);
  fittings(m,grid,courses(quads,prepare),result);
  return result;
}
