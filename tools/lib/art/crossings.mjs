import { workshop, sample } from '../workshop.mjs';

// Late in the story the player crosses long uninterrupted spans. Break up
// the view above eye level while keeping the original vanishing point.
const sites = new Map([
  [48, [30,180,19,attic]],
  [96, [55,40,50,foundry]], [103, [100,30,50,foundry]],
  [31, [100,70,53,river]], [108, [60,45,53,river]],
  [109, [30,70,17,river]], [180, [30,70,18,river]],
]);
export const crossingMaps = [...sites.keys()];

export function crossings(id,grid,quads,picture,prepare) {
  const site = sites.get(id);
  if (site && grid.w===site[0] && grid.h===site[1] && grid.map.tileset_id===site[2])
    site[3](id,grid,workshop(quads,picture,prepare),quads);
  return quads;
}

// The attic stair has one playable column between two bookshelves. The
// passage grows darker and the roof timbers further apart on the ascent.
function attic(id,grid,{paint,beam,face}) {
  const oak = paint(29,0,1,3,8,30,20), black = paint(29,0,1,1,1,13,6);
  const leaf = paint(28,1,1,7,1,23,4);
  if (!oak || !black || !leaf) return;
  for (let z=0; z<360; z+=6)
    face([29,3.99,z],[1,0,0],[0,0,1],[0,-1,0],2,6,black);
  for (let z=354; z>0; z-=z>240?12:z>120?18:24) {
    beam([28,3.65,z],[30,3.65,z],.23,.29,oak);
    for (const s of [-1,1]) {
      const x = 29+s*.95;
      beam([x,2.68,z],[x,3.65,z],.13,.35,black);
      beam([x,2.91,z],[29+s*.35,3.58,z],.15,.19,oak);
      beam([x,2.8,z],[x,2.91,z],.21,.4,leaf);
    }
  }
}

// Hot return pipes along the grated catwalks. Over each stair the two
// lines turn down into the solid outside walls, clear of the landing.
function foundry(id,grid,{paint,beam,post,face}) {
  const long=id===103, x=long?97:9, z=long?42:30;
  const rust=paint(x,1,z,4,8,27,11), iron=paint(x,1,z,4,13,6,24);
  if (!rust || !iron || grid.tile(long?28:4,long?20:14,2)!==517) return;
  const start=long?48.5:.5, end=long?161.5:75.5;
  for (const [offset,r] of [[1.18,.44],[1.93,.23]]) {
    // Seat both ends in the masonry. The last clamp alone stops half a
    // block short of each wall (at the west transfer on 96, the map edge).
    // A free quad belongs to its centre block. Crossing a chunk boundary
    // would drop the whole pipe behind the camera, leaving bare clamps.
    for (let a=start-.5; a<end+.5; a+=16)
      beam([a,4.9,z+offset],[Math.min(a+16,end+.5),4.9,z+offset],r,r,rust);
    beam([end+.16,4.9,z+offset],[end+.48,4.9,z+offset],r+.17,r+.17,iron);
    for (let a=start; a<end; a+=8) {
      beam([a,4.9,z+offset],[a+.35,4.9,z+offset],r+.17,r+.17,iron);
    }
  }
  for (let a=start; a<end; a+=16) {
    post(a,z+.17,3.38,5.93,.28,.32,iron);
    beam([a,5.78,z],[a,5.78,z+3.4],.22,.27,rust);
    // The thin return was above the end of the diagonal brace. Drop a
    // strap from the transverse beam through its collar to the brace.
    beam([a,5.71,z+.28],[a,4.35,z+1.93],.14,.16,iron);
    post(a,z+1.93,4.31,5.73,.11,.14,iron);
    post(a,z+3,4.26,5.73,.07,.07,iron);
    post(a,z+3,3.96,4.3,.81,.81,iron);
    face([a,3.94,z+3],[1,0,0],[0,0,1],[0,-1,0],.62,.62,rust,true);
  }
  if (!long) return;
  for (const centre of [55,137]) {
    for (const side of [-1,1]) {
      const a=centre+side*2.88;
      post(a,53,0,5.54,.34,.36,iron);
      post(a,53,0,.24,.46,.48,iron);
      beam([a,3.3,53],[centre+side*1.29,5.2,53],.27,.27,rust);
      beam([a,4.9,43.18],[a,4.9,57],.3,.3,rust);
      // Both downpipes turn into the side walls, away from e26–31.
      post(a,57,1.4,5.1,.33,.33,rust);
      beam([a,1.56,57],[centre+side*3.1,1.56,57],.31,.31,rust);
      for (const h of [1.42,2.3,4.55]) post(a,57,h,h+.19,.51,.49,iron);
    }
    beam([centre-3,5.25,53],[centre+3,5.25,53],.46,.44,iron);
  }
}

// The same outer piers survive in both versions of the far bank. Their
// posts and stays sit at the edge of the deck, out of the path of the
// ambush on 108 or on the broken sections of its east side.
function river(id,grid,{beam,post},quads) {
  const bank=id===109 || id===180;
  let wood, dark;
  if (bank) {
    // The source railing picture has already been replaced by the coast
    // pass. Reuse the timber on its first upright, including its atlas crop.
    const rail=quads.find(q=>q.detail && q.atlas===0 && Math.abs(q.c[0]-27.67)<.01 &&
      Math.abs(q.c[2]-55.58)<.01 && q.n[2]===1);
    if (!rail) return;
    const [u,v]=rail.uv[0].map(Math.round);
    wood=[u,v,u+13,v+6];
    dark=[u,v+5,u+13,v+7];
  } else {
    const board=quads.find(q=>q.atlas===0 && q.solid && q.n[1]===1 &&
      q.c[0]===(id===31?33:81) && q.c[2]===(id===31?109:29));
    if (!board) return;
    wood=sample(board,0,1,32,6);
    dark=sample(board,0,5,32,8);
  }
  function span(east,mid,width,from,to,high) {
    const at=(u,h,d)=>east?[u,h,mid+d]:[mid+d,h,u];
    for (const side of [-1,1]) {
      const d=side*width;
      for (const u of [from,to]) {
        const [x,,z]=at(u,0,d);
        post(x,z,-.52,high+.81,.58,.58,wood);
        for (const h of [1.72,high-.56,high+.42]) post(x,z,h,h+.22,.61,.61,dark);
        beam(at(u,high-2.3,d),at(u,high,d*.39),.37,.34,wood);
      }
      const length=to-from;
      const cable=t=>at(from+t*length,high+.19-13*t*(1-t),d);
      for (let j=1;j<=8;j++) {
        const a=cable(j/8);
        beam(cable((j-1)/8),a,.16,.16,dark);
        if (j<8) beam(at(from+j*length/8,1.15,d),a,.087,.087,wood);
      }
    }
    for (const u of [from,to]) {
      beam(at(u,high,-width-.74),at(u,high,width+.74),.49,.52,wood);
      for (const s of [-1,1]) beam(at(u,high+.1,s*width),at(u,high+1.93,0),.32,.32,dark);
      beam(at(u,high,0),at(u,high+2.2,0),.26,.28,wood);
    }
  }
  // On 31 and 108 the outer rail is inside a 12-block invisible wall.
  // Keep all post faces inside the three-block half-width of the deck.
  if (bank) span(false,31,3.53,69,117,6.6);
  else if (id===108) {
    span(true,67,2.69,9,53,7.15);
    span(false,83,2.69,35,56,6.2);
  } else span(true,25,2.69,32,83,6.4);
}
