import { sample, workshop } from '../../workshop.mjs';

export function descent(id, grid, quads, picture, prepare) {
  if (id === 325 && grid.map.tileset_id === 135 && grid.w === 130 && grid.h === 90)
    return galleries(grid,quads,workshop(quads,picture,prepare),prepare);
  if (id === 326 && grid.map.tileset_id === 123 && grid.w === 80 && grid.h === 21)
    return churchyard(grid,quads,workshop(quads,picture,prepare));
  if (id === 328 && grid.map.tileset_id === 123 && grid.w === 25 && grid.h === 90)
    return walkway(grid,quads,workshop(quads,picture,prepare));
  if (id === 331 && grid.map.tileset_id === 122 && grid.w === 30 && grid.h === 20)
    return ruins(grid,quads,workshop(quads,picture,prepare));
  if (id === 332 && grid.map.tileset_id === 122 && grid.w === 120 && grid.h === 25)
    return shore(grid,quads,workshop(quads,picture,prepare));
  if (id === 348 && grid.map.tileset_id === 5 && grid.w === 80 && grid.h === 20)
    return cells(grid,quads,workshop(quads,picture,prepare));
  if (id === 327 && grid.map.tileset_id === 128 && grid.w === 25 && grid.h === 25)
    return ossuary(grid,quads,workshop(quads,picture,prepare));
  if (id === 329 && grid.map.tileset_id === 19 && grid.w === 31 && grid.h === 30)
    return hall(grid,quads,workshop(quads,picture,prepare));
  if (id === 330 && grid.map.tileset_id === 14 && grid.w === 55 && grid.h === 100)
    return shaft(grid,quads,workshop(quads,picture,prepare));
  return quads;
}

// Break up the twelve-block wall of stacked headstones behind e2. The
// mouldings project from the blocked sides, never into the three-cell niche.
function ossuary(grid, quads, {paint, post, beam}) {
  if (grid.tile(10,6,2)!==57 || grid.tile(14,6,2)!==58 ||
      grid.anyPassable(10,6) || grid.anyPassable(14,6)) return quads;
  for (let x=11; x<=13; x++) if (!grid.anyPassable(x,6)) return quads;
  const stone = paint(21,1,14,6,5,25,27), trim = paint(25,11,12,3,3,29,18);
  if (!stone || !trim) return quads;
  for (const x of [21.44,28.56]) {
    post(x,14.03,0,.6,1.12,.82,stone);
    post(x,14.03,.6,6,.68,.48,stone);
    for (const y of [.6,3.9,5.8]) post(x,14.03,y,y+.22,1,.72,trim);
    beam([x,6,14.03],[25,8.1,14.03],.56,.62,stone);
    beam([x,6.4,14.03],[25,8.5,14.03],.18,.82,trim);
  }
  post(25,14.03,7.6,8.75,.78,.88,stone);
  return quads;
}

// On all four windows the left half of the arch is missing above
// the third row. Complete it with the opposite half of that same window.
function hall(grid, quads, shop) {
  for (const x of [1,10,18,27]) {
    if (grid.tile(x,9,2)!==603 || grid.tile(x+1,9,2)!==604) continue;
    const left = 2*x+1;
    const arch = shop.paint(left+2,7,20);
    if (!arch || !shop.paint(left,6,19) || shop.paint(left,7,20)) continue;
    const [l,t,r,b] = arch;
    shop.post(left,17,5.98,8,2,5.96,[l+24,t+1,r-1,t+8]);
    shop.face([left,6,20],[1,0,0],[0,1,0],[0,0,1],2,2,[r,t,l,b]);
  }
  return bed(grid,quads,shop);
}

// The foot of the bed used to stand as a two-block crossed billboard
// between Florence and the player. Leave e108's head tile undisturbed.
function bed(grid, quads, {post, face, paint}) {
  if (grid.tile(15,12,2)!==83 || grid.tile(15,13,2)!==91 ||
      grid.anyPassable(15,13) || !grid.anyPassable(15,12)) return quads;
  const foot = quads.filter(q => !q.detail && !q.solid && q.atlas===0 &&
    q.c[0]===31 && q.c[1]===1 && q.c[2]===27);
  const front = foot.find(q => q.n[2]===1);
  const wood = paint(31,0,25,9,12,23,19);
  if (foot.length!==2 || !front || !foot.some(q => q.n[0]===1) || !wood) return quads;
  for (const x of [30.18,31.82]) for (const z of [26.18,27.82])
    post(x,z,0,.38,.18,.18,wood);
  post(31,27,.38,.55,1.96,1.96,wood);
  post(31,27,.55,.82,1.9,1.9,sample(front,4,14,28,20));
  face([31,.83,27.95],[1,0,0],[0,0,-1],[0,1,0],1.9,1.9,sample(front,2,0,30,14));
  return quads.filter(q => !foot.includes(q));
}

// The original 68-step ascent is a slope in Minecraft. Segment the guides
// along that slope so they stay visible as the camera crosses chunk borders.
function shaft(grid, quads, {paint, beam, post}) {
  if (grid.tile(33,77,2)!==900 || !grid.anyPassable(33,77) ||
      grid.tile(33,76,0)!==8104 || grid.tile(33,9,0)!==8096) return quads;
  const iron = paint(66,1,155,10,10,22,26), steel = paint(67,0,159,4,4,28,28);
  if (!iron || !steel) return quads;
  for (const side of [-1,1]) {
    const x = 67+side*3.55;
    for (let z=154; z>18; z-=8) {
      const h = 154-z;
      beam([x,h+.32,z],[x,h+8.32,z-8],.3,.34,iron);
      beam([x,h+.6,z],[x,h+8.6,z-8],.4,.1,steel);
      post(x,z-.3,h+.16,h+1.17,.56,.52,iron);
    }
    const jamb = 67+side*1.28;
    post(jamb,162.03,0,4.5,.46,.46,iron);
    for (const y of [0,3.9]) post(jamb,162.03,y,y+.42,.56,.56,steel);
  }
  beam([65.42,4.5,162.03],[68.58,4.5,162.03],.34,.54,iron);
  return quads;
}

// The fifth floor is four parallel galleries and two long cross aisles.
// Double ribs and hanging lanterns mark the eight intersections.
// At each crossing the two barrels meet on their diagonals. Terminate
// each course at the corresponding offset from the centreline, so the
// lantern is visible along either aisle. No top faces in overhead views.
function groinVaults(quads,prepare,stone) {
  const [l,t,r,b]=stone;
  const section=[[-3,5.31],[-2,7.41],[0,8.41],[2,7.41],[3,5.31]];
  function aisle(axis,centre,stops) {
    const point=(v,h,u)=>axis==='x' ? [v,h,centre+u] : [centre+u,h,v];
    for (let k=1;k<stops.length;k++) {
      const start=stops[k-1],end=stops[k],count=Math.ceil((end-start)/4);
      function station(i,u) {
        const a=k===1 ? start : start+Math.abs(u);
        const d=k===stops.length-1 ? end : end-Math.abs(u);
        return a+(d-a)*i/count;
      }
      for (let j=1;j<section.length;j++) {
        const [u,y]=section[j-1], [v,h]=section[j];
        const len=Math.hypot(v-u,h-y),slope=(h-y)/len,down=(u-v)/len;
        const n=axis==='x' ? [0,down,slope] : [slope,down,0];
        for (let i=0;i<count;i++) {
          const a=axis==='x' ? i : i+1, d=axis==='x' ? i+1 : i;
          const p=[point(station(a,v),h,v),point(station(a,u),y,u),
            point(station(d,u),y,u),point(station(d,v),h,v)];
          quads.push(prepare({p,n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas:0,
            detail:true,decal:true,both:false,solid:false,lampGain:1}));
        }
      }
    }
  }
  for (const z of [23,65,111,153]) aisle('x',z,[0,59,189,260]);
  for (const x of [59,189]) aisle('z',x,[0,23,65,111,153,180]);
}

function galleries(grid, quads, {paint,beam,post,lamp},prepare) {
  if (grid.tile(29,11,0)!==1588 || grid.tile(112,53,2)!==378) return quads;
  const stone = paint(56,3,3), dark = paint(57,0,1), glass = paint(59,0,1,6,3,26,20);
  if (!stone || !dark || !glass) return quads;
  groinVaults(quads,prepare,stone);
  function rib(x,z,along) {
    const at = (u,h) => along ? [x+u,h,z] : [x,h,z+u];
    for (const s of [-1,1]) {
      beam(at(3*s,5.1),at(2*s,7.2),.54,.54,stone);
      beam(at(2*s,7.2),at(0,8.2),.54,.54,stone);
      const [a,,b] = at(2.9*s,5);
      post(a,b,4.92,5.24,.78,.78,dark);
    }
    post(x,z,7.75,8.53,.74,.74,dark);
  }
  for (const row of [11,32,55,76]) {
    const z = row*2+1;
    for (const x of [8,24,40,54,64,78,94,110,126,142,158,172,184,194,210,226,242,256])
      rib(x,z,false);
    for (const x of [59,189]) {
      for (const s of [-1,1]) rib(x,z+s*5,true);
      beam([x-5,8.2,z],[x+5,8.2,z],.28,.28,dark);
      beam([x,8.2,z-5],[x,8.2,z+5],.28,.28,dark);
      post(x,z,6,8.2,.11,.11,dark);
      lamp(x,5.1,z,dark,glass);
    }
  }
  for (const x of [59,189]) for (const z of [7,38,49,81,94,126,140,170])
    rib(x,z,true);
  return quads;
}

// Deliberately uneven silhouette beyond the ranks of event gravestones.
// The six small recesses are passable, so bridge their mouths above eye level.
function churchyard(grid, quads, {paint,post,beam}) {
  if (grid.tile(1,19,0)!==2816 || !grid.anyPassable(79,19)) return quads;
  const slate = paint(11,1,34), moss = paint(13,0,37);
  if (!slate || !moss) return quads;
  for (const [l,r] of [[4,11],[19,25],[26,30],[45,49],[59,62],[65,71]]) {
    if (grid.anyPassable(l,17) || grid.anyPassable(r,17)) continue;
    const center = l+r+1;
    for (const edge of [2*l+1,2*r+1]) {
      post(edge,35,4,8.4,1.55,1.65,slate);
      post(edge,35,7.3,7.65,1.85,1.85,moss);
      beam([edge,7.9,35],[center,10,35],.75,1.25,slate);
      beam([edge,8.4,35],[center,10.5,35],.26,1.45,moss);
    }
    post(center,35,9.4,12,.42,.42,slate);
    post(center,35,10.97,11.32,1.69,.44,slate);
  }
  return quads;
}

// Three planks across the black void, with the last single plank at e3.
// Brace from below and put the handrails outside the full width of the deck.
function walkway(grid, quads, {paint,beam,post,lamp}) {
  for (let y=37; y<=65; y++) for (let x=10; x<=12; x++)
    if (grid.tile(x,y,2)!==14+x || !grid.anyPassable(x,y)) return quads;
  const dark = paint(3,7,132), brass = paint(47,8,95), ivory = paint(9,11,20);
  if (!dark || !brass || !ivory) return quads;
  for (const x of [19.58,26.42]) {
    for (let z=75; z<=131; z+=8) {
      post(x,z,-3.5,1.42,.41,.41,dark);
      post(x,z,1.42,1.58,.58,.58,brass);
      if ((z-75)%24===0) lamp(x,1.66,z,brass,ivory);
      // The posts sit in the empty cells, .42 blocks beyond the plank
      // edges. Seat both ends of each upright in the solid deck fascia.
      const side = x<23 ? -1 : 1;
      if (!grid.anyPassable(11+2*side,(z-1)/2)) {
        const edge = 23+3*side;
        for (const y of [-.36,-3.22]) {
          beam([edge-.06*side,y,z],[x+.28*side,y,z],.38,.54,dark);
          post(x,z,y-.14,y+.14,.6,.62,brass);
        }
      }
      if (z===131) continue;
      beam([x,1.25,z],[x,1.25,z+8],.24,.24,brass);
      beam([x,-.36,z],[x,-.36,z+8],.62,.62,dark);
      beam([x,-3.3,z],[x,-.5,z+4],.32,.32,dark);
      beam([x,-.5,z+4],[x,-3.3,z+8],.32,.32,dark);
    }
  }
  return quads;
}

// Leave the six independently scripted cell doors open. The original
// blocked railing tiles are only one block tall in the voxel conversion.
function cells(grid, quads, {paint,beam,post,face}) {
  const iron = paint(35,.6,28), rust = paint(33,5,6);
  if (!iron || !rust || grid.tile(44,11,0)!==1589) return quads;
  for (const x of [17,23,29,35,44,51]) {
    if (!grid.anyPassable(x,11) || grid.tile(x-1,11,2)!==255 || grid.tile(x+1,11,2)!==253) continue;
    const center = 2*x+1;
    // Tie the barred frontage to the rear masonry with a shallow metal
    // roof. The two courses slope down to meet the lower gate lintel.
    const pitch=Math.hypot(11,1.3);
    for (let i=-2;i<=2;i++)
      face([center+2*i,6.06,12],[1,0,0],[0,-1.3/pitch,11/pitch],
        [0,-11/pitch,-1.3/pitch],2,pitch,rust);
    for (const side of [-1,1]) {
      const a=center+side*4.8;
      beam([a,5.88,12],[a,4.58,23],.31,.36,iron);
      post(a,23,4,4.7,.31,.36,iron);
    }
    for (const z of [16,20,23]) {
      const h=5.85-(z-12)*1.3/11;
      beam([center-5,h,z],[center+5,h,z],.26,.28,iron);
    }
    beam([center-2,4.52,23],[center+2,4.52,23],.43,.55,rust);
    for (const s of [-1,1]) {
      post(center+1.22*s,23,1,4.65,.36,.53,rust);
      for (let j=1; j<=2; j++) {
        const cell = x+j*s;
        if (grid.anyPassable(cell,11) || ![253,254,255].includes(grid.tile(cell,11,2))) break;
        const a = cell*2;
        beam([a,4.05,23],[a+2,4.05,23],.24,.37,iron);
        for (const dx of [.32,1,1.68]) post(a+dx,23,1,4,.12,.12,iron);
      }
    }
  }
  return quads;
}

// The broken walls on both sides of the first snowy street are the
// surviving piers of a pointed arcade. Leave two broken springers opposite.
function ruins(grid, quads, {paint,beam,post,lamp}) {
  if (grid.tile(5,7,0)!==7053 || grid.tile(11,14,0)!==7054) return quads;
  const masonry = paint(2,3,5), cap = paint(1,0,1), iron = paint(9,3,2);
  if (!masonry || !cap || !iron) return quads;
  for (const [x,z,h,s,whole] of [[11,15,6,1,true],[17,15,6,-1,true],
    [15,29,4,1,false],[23,29,4,-1,false]]) {
    if (grid.anyPassable((x-1)/2,(z-1)/2)) continue;
    post(x,z,h,h+2.5,1.46,1.61,masonry);
    post(x,z,h+2.5,h+2.82,1.9,1.9,iron);
    post(x,z,h+2.82,h+3,1.94,1.95,cap);
    const dx = whole ? 3 : s>0 ? 1.74 : .88;
    beam([x,h+3,z],[x+s*dx,h+3+dx*.83,z],1,1.37,masonry);
    beam([x,h+3.72,z],[x+s*dx,h+3.72+dx*.83,z],.22,1.45,cap);
    if (!whole) lamp(x,h+3,z-.65,iron,cap);
  }
  return quads;
}

// Follow the marked lip (868) of the shore. A discontinuous series of
// retaining walls and beacon towers leaves openings to the winter sky.
function shore(grid, quads, {paint,post,beam,lamp}) {
  if (grid.tile(1,21,0)!==3344 && grid.tile(1,21,1)!==3344) return quads;
  const rock = paint(3,1,34), dark = paint(29,9,44), light = paint(1,0,41);
  if (!rock || !dark || !light) return quads;
  for (const [row,left,right] of [[16,5,18],[17,22,26],[16,28,34],[14,37,43],
    [22,65,75],[19,90,104],[18,108,117]]) {
    const z = 2*row+1;
    for (let x=left; x<=right; x++) {
      if (grid.tile(x,row,2)!==868 || grid.anyPassable(x,row)) continue;
      const a = 2*x+1, h = 1.1+.33*((x*7)%4);
      post(a,z,-.12,h,2,1.26,rock);
      post(a,z,h,h+.22,2,1.34,light);
      if ((x-left)%5) continue;
      post(a,z,.4,4.8,1.42,1.69,dark);
      post(a,z,4.8,5.17,1.8,1.86,rock);
      lamp(a,5.25,z,dark,light);
      for (const s of [-1,1])
        beam([a+s*.8,5.98,z],[a,6.65,z],.24,1.4,dark);
    }
  }
  return quads;
}
