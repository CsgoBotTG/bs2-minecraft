import { mesh, swatch } from './sewer.mjs';
import { beamBuilder } from './city.mjs';

// 172. The two black bands in the pink carpet surround the bed on the
// north and east. Keep their entire footprint closed, including the corner.
const rails = [
  [5,11,3003], [6,11,2993], [7,11,2993], [8,11,2993], [9,11,2993], [10,11,2997],
  [10,12,2992], [10,13,2992], [10,14,2992], [10,15,2992], [10,16,3004],
];
const bed = [[7,13,768],[7,14,776],[7,15,784]];

function matches(grid) {
  return grid.w===25 && grid.h===20 && grid.map?.tileset_id===99 &&
    rails.every(([x,z,id])=>grid.tile(x,z,0)===id && !grid.tile(x,z,2) && !grid.anyPassable(x,z)) &&
    bed.every(([x,z,id])=>grid.tile(x,z,2)===id && grid.tile(x,z,0)===3200) &&
    grid.tile(6,10,2)===275 && grid.anyPassable(12,14);
}

export function nursery(grid, input, picture, prepare) {
  if (!matches(grid)) return input;
  const at=(x,y,z)=>input.find(q=>q.atlas===0 && q.c[0]===x && q.c[1]===y && q.c[2]===z);
  // VR merges the pillow with the carpet and crops the foot to nine pixels.
  const head=at(15,0,27), quilt=at(15,.9,29), end=at(15,.9,30.28125);
  const carpet=at(17,0,27), black=at(17,2,23);
  const walls=[];
  for (const y of [1,3,5]) {
    walls.push([at(10,y,25),.025,0,-2],[at(19,y,34),2,0,-.025]);
    if (y<4) walls.push([at(13,y,20),0,0,2.025]);
  }
  if (![head,quilt,end,carpet,black,...walls.map(([q])=>q)].every(Boolean)) return input;
  const cells=new Set([...rails,...bed].map(([x,z])=>x+grid.w*z));
  const result=input.filter(q=>{
    if (q.atlas!==0 || q.detail) return true;
    const x=Math.floor((q.c[0]-.1*q.n[0])/2), z=Math.floor((q.c[2]-.1*q.n[2])/2);
    return !cells.has(x+grid.w*z);
  });
  // Cover the shared faces that become visible between the bars.
  for (const [q,dx,dy,dz] of walls) {
    const p=q.p.map(([x,y,z])=>[x+dx,y+dy,z+dz]);
    result.push(prepare({...q,p,both:true,solid:false,detail:true,decal:true}));
  }
  for (const [x,z] of [...rails,...bed]) {
    const p=carpet.p.map(([u,y,v])=>[u+2*x-16,y,v+2*z-26]);
    result.push(prepare({...carpet,p}));
    // Replace only the exact floor faces culled under the collision cores.
    // The south half of (7,15) still draws its own carpet at floor level.
    if (x===7 && z===13) continue;
    const half=x===7 && z===15;
    const cover=half ? p.map(([u,y,v])=>[u,y,Math.min(v,31)]) : p;
    const uv=half ? carpet.uv.map(([u,v])=>[u,(v+carpet.uv[0][1])/2]) : carpet.uv;
    result.push(prepare({...carpet,p:cover,uv,solid:false,both:false,detail:true,decal:true}));
  }
  const m=mesh(result,prepare,{
    dark:swatch(black,1), iron:swatch(head,.77,9,18,16,20),
    silver:swatch(head,.93,10,16,22,18), pewter:swatch(end,1.08,6,4,25,7),
    red:swatch(head,1,1,16,4,21), white:swatch(head,1,13,25,25,32),
    cotton:swatch(quilt,1,12,1,29,8), skirt:swatch(end,1.1,3,0,14,4),
  });
  const strut=beamBuilder(result,picture,prepare);
  const bar=(a,b,w,mat)=>strut(a,b,w,w,[...mat.uv[0],...mat.uv[2]]);
  enclosure(m);
  frame(m,bar);
  bedding(m,quilt);
  toy(m,head,quilt);
  return result;
}

// Slender black rods, pencil collars and the same red finial as the bed.
// Leave sight lines to the mattress from (12,14) and (7,10).
function enclosure(m) {
  const post=(x,z)=>{
    m.box(x,0,z,.47,.29,.47,m.iron);
    m.box(x,.29,z,.36,.15,.36,m.pewter);
    m.box(x,.44,z,.24,2.45,.24,m.dark);
    m.box(x,2.89,z,.35,.15,.35,m.pewter);
    m.turn(1,[x,3.04,z],[[0,.11],[.08,.16,m.iron],[.21,.12,m.pewter],[.26,.01,m.silver]]);
  };
  const span=(a,b,side)=>{
    const at=(u,y)=>side ? [21,y,u] : [u,y,23];
    const beam=(y,h,d,mat)=>m.box(...at((a+b)/2,y),side?d:b-a,h,side?b-a:d,mat);
    beam(.015,.19,.59,m.dark);
    beam(.205,.09,.63,m.pewter);
    beam(.294,.14,.27,m.iron);
    beam(2.57,.12,.17,m.iron);
    beam(2.84,.13,.35,m.dark);
    beam(2.97,.05,.38,m.pewter);
    const count=Math.floor((b-a)/.68);
    for (let i=1;i<=count;i++) {
      const u=a+i*(b-a)/(count+1);
      m.box(...at(u,.43),.09,2.41,.09,m.dark,1);
      for (const y of [.57,2.38]) m.box(...at(u,y),.135,.098,.135,m.pewter);
    }
  };
  const north=[10.26,13.4,16.6,21], east=[23,26.65,31.35,33.74];
  post(21,23);
  for (let i=1;i<north.length;i++) {
    post(north[i-1],23);
    span(north[i-1],north[i],false);
  }
  for (let i=1;i<east.length;i++) {
    post(21,east[i]);
    span(east[i-1],east[i],true);
  }
}

// The footboard is lower than the arched headboard. Both stand on the
// silver feet of tile 784. Keep clear of the tile events at x=8.
function frame(m,bar) {
  for (const x of [14.13,15.87]) {
    for (const z of [27.13,30.42]) {
      const high=z<29 ? 2.19 : 1.17;
      m.turn(1,[x,0,z],[[0,.108],[.16,.108,m.pewter],[.21,.078,m.silver],
        [high-.09,.078,m.iron],[high-.04,.11,m.silver],[high,.11,m.pewter],
        [high+.04,.08,m.iron],[high+.09,.124,m.red],[high+.2,.112,m.red],[high+.24,.01,m.red]]);
    }
    m.box(x,.29,28.77,.16,.17,3.34,m.pewter);
    m.box(x,.46,28.77,.17,.045,3.34,m.silver);
  }
  for (const z of [27.13,30.42]) m.box(15,.29,z,1.72,.2,.17,m.pewter);
  const point=(i)=>[15-.875*Math.cos(i*Math.PI/12),1.85+.53*Math.sin(i*Math.PI/12),27.13];
  for (let i=0;i<12;i++) bar(point(i),point(i+1),.115,m.silver);
  for (const s of [-1,1]) {
    bar([15+s*.69,2.17,27.13],[15,1.62,27.13],.075,m.iron);
    bar([15+s*.64,1.35,27.13],[15,2.08,27.13],.067,m.iron);
    bar([15+s*.32,1.94,27.13],[15,2.27,27.13],.056,m.red);
  }
  for (const dx of [-.58,-.29,0,.29,.58]) m.box(15+dx,.51,27.13,.052,1.23,.055,m.iron,1);
  m.box(15,1.68,27.13,1.72,.082,.08,m.pewter);
}

function bedding(m,quilt) {
  m.box(15,.49,28.78,1.68,.37,3.16,m.white);
  // Piped pillow with chamfered corners and a shallow crown.
  const outline=[[-.48,-.41],[.48,-.41],[.59,-.3],[.59,.3],[.48,.41],[-.48,.41],[-.59,.3],[-.59,-.3]];
  const edge=(i,y,k)=>[15.16+k*outline[i][0],y,27.64+k*outline[i][1]];
  for (let i=0; i<8; i++) {
    const j=(i+1)%8;
    for (const [a,b,r,s,mat] of [[.85,1.02,.91,1,m.cotton],[1.02,1.07,1,1,m.white],
      [1.07,1.24,1,.75,m.white]]) {
      m.face([edge(i,a,r),edge(i,b,s),edge(j,b,s),edge(j,a,r)],mat);
    }
  }
  for (const part of [[0,1,2,7],[7,2,3,6],[6,3,4,5]]) m.face(part.map(i=>edge(i,1.24,.75)),m.white,1);
  // Carry the actual painted folds over the curved cover in narrow strips.
  const sections=[[14.06,.53,1],[14.09,.92,3],[14.23,1.09,6],[15,1.15,16],
    [15.77,1.09,26],[15.91,.92,29],[15.94,.53,31]];
  for (let i=1;i<sections.length;i++) {
    const [a,h,l]=sections[i-1],[b,k,r]=sections[i];
    for (const [z,w,v,u,dy] of [[27.91,28.14,7,10,.065],[28.14,30.29,10,28,0]]) {
      m.face([[a,h+dy,z],[a,h,w],[b,k,w],[b,k+dy,z]],swatch(quilt,1,l,v,r,u),1);
    }
    m.face([[a,h,30.29],[a,.45,30.37],[b,.45,30.37],[b,k,30.29]],m.skirt,2);
    m.face([[a,h+.065,27.91],[a,.47,27.91],[b,.47,27.91],[b,k+.065,27.91]],m.cotton,2,-1);
  }
  m.box(15,.85,27.98,1.75,.24,.14,m.cotton);
  for (const s of [-1,1]) {
    for (let i=0;i<12;i++) {
      const z=28.03+i*.186;
      m.box(15+s*.90,.42,z,.071,.165,.19,i%2 ? m.skirt : m.cotton);
    }
  }
}

// The little brown toy and red jacket are part of tiles 768/776, not a page of e27.
function toy(m,head,quilt) {
  const fur=swatch(head,1,5,23,9,28), red=swatch(quilt,1,6,0,10,3);
  const x=14.49, z=27.79;
  const ball=(x,y,z,r,mat)=>m.turn(1,[x,y,z],[[-r,.01],[-r*.67,r*.76,mat],
    [0,r,mat],[r*.67,r*.76,mat],[r,.01,mat]],8);
  ball(x,1.29,z,.19,red);
  ball(x,1.59,z,.215,fur);
  ball(x,1.55,z+.165,.083,m.cotton);
  for (const s of [-1,1]) {
    ball(x+s*.16,1.74,z,.082,fur);
    ball(x+s*.087,1.63,z+.185,.03,m.dark);
    ball(x+s*.19,1.35,z+.055,.087,fur);
    ball(x+s*.12,1.19,z+.16,.094,fur);
  }
}

export function nurseryCores(grid,fill,free,solid) {
  if (!matches(grid) || solid(20,3,26)) return;
  fill(10,22,12,2,0,3);
  fill(20,24,2,10,0,3);
  // Preserve the VR mattress collision and the passable foot of the bed.
  fill(14,28,2,3,0,1);
  for (const q of free) {
    const [x,y,z]=q.o;
    if (y<0 || y>=2 || !rails.some(([i,j])=>i===(x>>1) && j===(z>>1))) continue;
    if (solid(x-1,y,z) && solid(x+1,y,z) && solid(x,y,z-1) && solid(x,y,z+1)) {
      q.o=[x,2,z];
      q.p=q.p.map(([a,b,c])=>[a,b+y-2,c]);
    }
  }
}
