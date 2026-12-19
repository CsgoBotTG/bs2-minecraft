// 130/e7 drops the player under the bridge, facing the north headwall.
// The five T24 encounters need the whole basin. Only x=11 continues south
// to 131/e2: all additions are non-solid, including the end perspective.
import { mesh, swatch, vault, pipe } from './sewer.mjs';
import { portal, bore, outlet, fanlight } from './sewer-portals.mjs';

function materials(quads) {
  const at = (x,y,z) => quads.find(q => q.c[0]===x && q.c[1]===y && q.c[2]===z && !q.atlas);
  const brick=at(23,3,10), slab=at(23,1,10), edge=at(14,3,11), root=at(13,8,7);
  const water=quads.find(q => q.atlas===1 && q.c[0]===23 && q.c[2]===43);
  if (!brick || !slab || !edge || !root || !water) return;
  // Besides the stonework, sample the orange roots on the bank above
  // the left abutment for hot glass and oxidised metal.
  return {
    vault:swatch(brick,.73), stone:swatch(slab,1.18), wet:swatch(brick,.92),
    trim:swatch(edge,1.28,0,0,32,14), iron:swatch(edge,.52,0,4,16,14),
    hoop:swatch(edge,1.34,0,7,16,15), shadow:swatch(brick,.27),
    deep:swatch(brick,.14), rust:swatch(root,.57,26,18,27,23),
    reflection:swatch(root,1.03,9,7,10,9), glass:{...swatch(root,2.15,9,7,10,9),lit:true}, water:swatch(water,0),
  };
}

// The upper fan is welded to the grille. Leave the lower bars vertical
// so the central arch remains clearly sealed from across the basin.
function fan(m,r,y) {
  for (let i=1;i<12;i++) {
    const a=i*Math.PI/12, c=Math.cos(a), s=Math.sin(a);
    const p=(u,v,z)=>[23+c*u-s*v,y+s*u+c*v,z];
    const end=r+.04;
    for (const side of [-1,1]) {
      const z=10.26+side*.08, v=.05*side;
      m.face([p(.19,.05,z),p(.19,-.05,z),p(end,-.05,z),p(end,.05,z)],m.iron,2,side);
      m.face([p(.19,v,10.18),p(.19,v,10.34),p(end,v,10.34),p(end,v,10.18)],m.hoop,0,-side);
    }
  }
  m.turn(2,[23,y,10.35],[[0,.44],[.12,.44,m.iron],[.16,.33,m.hoop],
    [.16,.19,m.rust],[.23,.14,m.iron],[.23,.01,m.hoop]],12);
  for (let i=0;i<12;i++) {
    const a=i*Math.PI/12,b=(i+1)*Math.PI/12;
    const p=(v,R)=>[23+Math.cos(v)*R,y+Math.sin(v)*R,10.36];
    m.face([p(a,1.62),p(a,1.5),p(b,1.5),p(b,1.62)],m.rust,2);
  }
}

// Keep the black, irregular burrows painted in the original headwall.
// A split collar follows the sides and leaves their mouths uncovered.
function burrow(m,x) {
  const edge=(i,r,z)=>[x+r*Math.cos(i*Math.PI/7),.28+r*Math.sin(i*Math.PI/7),z];
  for (let i=0;i<7;i++) {
    const d=10.12+(i%3)*.035;
    m.face([edge(i,.7,d),edge(i,.46,d),edge(i+1,.46,d),edge(i+1,.7,d)],i===2?m.shadow:m.vault,2);
    for (const r of [.46,.7]) {
      m.face([edge(i,r,10),edge(i,r,d),edge(i+1,r,d),edge(i+1,r,10)],m.iron,1,r>.5 ? 1 : -1);
    }
  }
  for (const s of [-1,1]) m.box(x+s*.58,0,10.06,.24,.28,.18,m.vault);
  m.box(x,.01,10.3,1.24,.024,.57,m.shadow);
  for (let i=-3;i<=3;i++) m.box(x+.17*i,.034,10.3,.063,.029,.57,m.iron);
}

function sluice(m) {
  const r=2.4, h=2.1;
  portal(m,23,0,10.025,1,h,r,.6,.5,true);
  m.face([[23-r,h,10.04],[23-r,0,10.04],[23+r,0,10.04],[23+r,h,10.04]],m.shadow,2);
  for (let i=-5;i<=5;i++) {
    m.box(23+i*.425,0,10.24,.115,h,.19,m.iron,1);
  }
  fan(m,r,h);
  for (const x of [18.94,26.94]) burrow(m,x);
  for (const y of [.54,1.91]) {
    const count=5;
    m.box(23,y,10.37,count*2*.425+.25,.15,.1,m.iron);
    for (let i=-count;i<=count;i+=2) m.box(23+i*.425,y+.025,10.43,.095,.1,.065,m.hoop);
  }
  // A pair of feeder pipes with a recessed throat on either side.
  for (const x of [17.5,28.5]) {
    m.turn(2,[x,1.45,10],[[0,.92],[.2,.92,m.wet],[.29,.73,m.trim],[.46,.73,m.rust],
      [.47,.82,m.iron],[.61,.82,m.hoop],[.61,.59,m.iron],[.09,.59,m.shadow],[.09,.01,m.deep]],12);
    for (const s of [-1,0,1]) m.box(x+s*.33,.85,10.43,.072,1.2,.09,m.iron,1);
  }
}

function basin(m) {
  const ribs=[12,16,20];
  vault(m,2,10,22,14,32,3.9,3.9,ribs);
  sluice(m);
  for (const s of [-1,1]) {
    const x=23+s*6.9;
    pipe(m,2,[x,4.48,10],12,.34,m.rust);
    pipe(m,2,[x+s*.68,4.27,10],12,.18,m.iron);
    for (const z of ribs) {
      m.box(x+s*.23,4.04,z,1.43,.1,.2,m.iron);
      for (const dx of [-.38,.84]) m.box(x+s*dx,4.14,z,.09,2.5,.1,m.iron,1);
    }
    // The amber at the opening is flanked by colder vertical supports.
    m.box(23+s*3.68,2.13,21.79,.52,3.84,.48,m.vault,1);
    m.box(23+s*3.68,2.07,21.69,.75,.32,.65,m.wet);
    m.box(23+s*3.68,5.51,21.69,.75,.32,.65,m.trim);
    m.box(23+s*2.88,2.27,21.82,1.71,.19,.52,m.hoop);
    m.lantern(23+s*4.25,3.16,11.45,7.5);
    m.lantern(23+s*2.22,3.18,21.14,7.75);
    // Two return lines finish in the portal abutments. The fittings sit
    // behind the encounter and pickup cells of the last row (z=21).
    const end=s<0 ? 14 : 24.4;
    pipe(m,0,[end,1.78,21.72],7.6,.175,m.iron);
    pipe(m,0,[end,1.25,21.74],7.6,.115,m.rust);
    for (const u of [3.3,6.5]) {
      m.box(23+s*u,1.43,21.85,.12,.16,.32,m.iron,2);
      m.box(23+s*u,1.04,21.58,.17,1,.27,m.hoop);
      for (const y of [1.1,1.89]) m.box(23+s*u,y,21.42,.085,.09,.07,m.iron);
    }
    m.box(23+s*5,0,21.86,6,.38,.28,m.wet,0);
    m.box(23+s*5,.38,21.79,6,.11,.42,m.trim,0);
  }
  m.box(23,5.83,21.74,8.35,.33,.68,m.wet);
  m.box(23,6.16,21.66,8.68,.19,.76,m.trim);
  m.lantern(23,4.85,16,7.36);
}

// The tunnel is one RPG cell wide. Keep 2.3 blocks of headroom at the
// walls and sink the narrow arch bands into the walls below the spring.
function culvert(m) {
  const h=2.34, bands=[23,27,31,35,39,43];
  portal(m,23,0,22,-1,h,1,.46,.51);
  for (const y of [4,6])
    m.face([[22,y+2,22],[22,y,22],[24,y,22],[24,y+2,22]],m.wet,2,-1);
  fanlight(m,23,4.92,22);
  bore(m,23,0,22,44,h,bands);
  // Flush bronze lights instead of hanging lanterns in the narrow bore.
  for (const z of [25,33,41]) {
    m.box(23,3.02,z,.58,.31,.64,m.iron);
    m.box(23,2.94,z,.4,.09,.46,m.glass);
    for (const dx of [-.1,.1]) m.box(23+dx,2.91,z,.04,.1,.48,m.iron);
  }
}

export function underBridge(grid,quads,prepare) {
  if (grid.w!==23 || grid.h!==22 || grid.tile(11,7,1)!==3488 ||
      grid.tile(11,21,0)!==2656 || grid.tile(12,12,0)!==7776) return;
  const palette=materials(quads);
  if (!palette) return;
  const m=mesh(quads,prepare,palette);
  basin(m);
  culvert(m);
  outlet(m,23,0,44,2.34,m.water);
}
