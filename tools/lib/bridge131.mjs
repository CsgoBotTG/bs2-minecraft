// 130/e7 drops the player under the bridge, facing the north headwall.
// The five T24 encounters need the whole basin. Only x=11 continues south
// to 131/e2: all additions are non-solid, including the end perspective.
import { mesh, swatch, vault, pipe } from './sewer.mjs';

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
    glass:{...swatch(root,2.15,9,7,10,9),lit:true}, water:swatch(water,0),
  };
}

// Stone collar on the outside of a semicircular opening in a wall.
// The jambs and radial blocks use the same radii at the spring line.
function arch(m,z,sign,h,r,w,depth,grated=false) {
  const front=z+sign*depth, back=grated ? 10 : z;
  const point = (i,R,Z) => [23-R*Math.cos(i*Math.PI/12),h+R*Math.sin(i*Math.PI/12),Z];
  for (let i=0;i<12;i++) {
    m.face([point(i,r+w,front),point(i,r,front),point(i+1,r,front),point(i+1,r+w,front)],
      i%2 ? m.stone : m.wet,2,sign);
    for (const R of [r,r+w]) {
      m.face([point(i,R,back),point(i,R,front),point(i+1,R,front),point(i+1,R,back)],m.trim,1,R===r?-1:1);
    }
    // Cover the gap above the south portal, or shade the recess of the north grate.
    const a=point(i,r,z), b=point(i+1,r,z), y=grated ? h-.03 : 4;
    m.face([a,[a[0],y,z],[b[0],y,z],b],grated ? m.deep : m.wet,2,sign);
  }
  for (const s of [-1,1]) {
    const x=23+s*(r+w/2), Z=(back+front)/2;
    m.box(x,0,Z,w,h,Math.abs(front-back),m.stone,1);
    m.box(x,h-.22,Z,w+.14,.22,depth+.13,m.trim);
    m.box(x,0,Z,w+.12,.33,depth+.11,m.wet);
  }
  m.box(23,h+r-.09,(z+front)/2,w+.06,w+.21,depth+.16,m.trim);
}

function sluice(m) {
  const r=2.4, h=2.1;
  arch(m,10.025,1,h,r,.6,.5,true);
  m.face([[23-r,h,10.04],[23-r,0,10.04],[23+r,0,10.04],[23+r,h,10.04]],m.shadow,2);
  for (let i=-5;i<=5;i++) {
    const d=i*.425, top=h+Math.sqrt(r*r-d*d);
    m.box(23+d,0,10.24,.115,top+.07,.19,m.iron,1);
  }
  for (const y of [.54,1.91,3.1]) {
    const count=y>h ? 4 : 5;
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
  m.lantern(23,4.85,16,7.36);
}

// The tunnel is one RPG cell wide. Keep 2.3 blocks of headroom at the
// walls and sink the narrow arch bands into the walls below the spring.
function culvert(m) {
  const h=2.34, bands=[23,27,31,35,39,43];
  arch(m,22,-1,h,1,.46,.51);
  for (const y of [4,6])
    m.face([[22,y+2,22],[22,y,22],[24,y,22],[24,y+2,22]],m.wet,2,-1);
  const point=(i,z,r=1) => [23-r*Math.cos(i*Math.PI/6),h+r*Math.sin(i*Math.PI/6),z];
  for (let i=0;i<6;i++) {
    const span=(a,b,r,mat) =>
      m.face([point(i,a,r),point(i,b,r),point(i+1,b,r),point(i+1,a,r)],mat,1,-1);
    for (let a=22;a<43.56;a+=2) span(a,Math.min(a+2,43.56),1,m.vault);
    for (const z of bands) {
      span(z-.14,z+.14,.88,m.trim);
      for (const s of [-1,1]) {
        const k=z+.14*s;
        m.face([point(i,k),point(i,k,.88),point(i+1,k,.88),point(i+1,k)],m.stone,2,s);
      }
    }
  }
  for (const s of [-1,1]) {
    for (const z of bands)
      m.box(23+s*.95,0,z,.14,h,.28,m.wet,1);
    for (let z=22;z<44;z+=2)
      m.box(23+s*.93,0,z+1,.15,.19,2,m.trim,2);
  }
  // Flush bronze lights instead of hanging lanterns in the narrow bore.
  for (const z of [25,33,41]) {
    m.box(23,3.02,z,.58,.31,.64,m.iron);
    m.box(23,2.94,z,.4,.09,.46,m.glass);
    for (const dx of [-.1,.1]) m.box(23+dx,2.91,z,.04,.1,.48,m.iron);
  }
}

// e2 transfers on contact at z=43. Use the last 0.44 blocks beyond its
// centre for a receding continuation of the channel. All face origins stay
// inside the map, with no standee or fake floor under the exit itself.
function outlet(m) {
  const p=(x,y,s) => [23+s*x,1.55+s*(y-1.55),44-.44*s];
  const scales=[1,.68,.42,.27,.15];
  const stones=[m.wet,m.vault,m.shadow,m.deep];
  // A single stretched trapezoid would shear the mortar and water line
  // along its diagonal. Break each receding face into narrow strips.
  for (let i=0;i<4;i++) {
    const a=scales[i], b=scales[i+1];
    for (let j=0;j<8;j++) {
      const u=a+(b-a)*j/8, v=a+(b-a)*(j+1)/8;
      const [x,y]=m.water.uv[0], t=y+j*4;
      const water={...m.water,uv:[[x,t],[x,t+4],[x+32,t+4],[x+32,t]]};
      for (const s of [-1,1]) {
        m.face([p(s,2,u),p(s,0,u),p(s,0,v),p(s,2,v)],stones[i],0,-s);
        m.face([p(s,2.34,u),p(s,2,u),p(s,2,v),p(s,2.34,v)],stones[i],0,-s);
      }
      m.face([p(-1,0,u),p(-1,0,v),p(1,0,v),p(1,0,u)],water,1);
    }
    const crown=(j,s)=>p(-Math.cos(j*Math.PI/6),2.34+Math.sin(j*Math.PI/6),s);
    for (let j=0;j<6;j++) {
      m.face([crown(j,a),crown(j,b),crown(j+1,b),crown(j+1,a)],stones[i],1,-1);
    }
  }
  const k=scales.at(-1);
  m.face([p(-1,3.35,k),p(-1,0,k),p(1,0,k),p(1,3.35,k)],m.deep,2,-1);
}

export function underBridge(grid,quads,prepare) {
  if (grid.w!==23 || grid.h!==22 || grid.tile(11,7,1)!==3488 ||
      grid.tile(11,21,0)!==2656 || grid.tile(12,12,0)!==7776) return;
  const palette=materials(quads);
  if (!palette) return;
  const m=mesh(quads,prepare,palette);
  basin(m);
  culvert(m);
  outlet(m);
}
