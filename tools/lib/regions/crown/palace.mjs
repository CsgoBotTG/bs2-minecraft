import { vault } from './city.mjs';
import { workshop } from '../../workshop.mjs';

// The centre wall carries only the bottom two courses of the rose.
// Its complete 3x3 image survives on the roof. Use those nine swatches
// and the two upper lancets to restore the high windows above the throne.
export function palace(id,grid,quads,picture,prepare) {
  if ([354,355,375,376,377].includes(id)) return rooms(id,grid,quads,workshop(quads,picture,prepare),prepare);
  if (id===353 || id===356) return terraces(id,grid,quads,workshop(quads,picture,prepare),prepare);
  if (id===362) {
    if (grid.w!==35 || grid.h!==90 || grid.map.tileset_id!==97) return quads;
    stair(grid,workshop(quads,picture,prepare),19,0,18);
    return quads;
  }
  if (id===360) return forecourt(grid,quads,workshop(quads,picture,prepare));
  if (id!==361 || grid.map.tileset_id!==97 || grid.w!==41 || grid.h!==30 ||
      grid.tile(20,14,2)!==177 || !grid.anyPassable(20,15) ||
      !grid.anyPassable(7,11) || !grid.anyPassable(5,13)) return quads;
  const shop=workshop(quads,picture,prepare);
  const {paint,face,post,beam}=shop;
  const marble=paint(41,5,30), trim=paint(37,1,30), dark=paint(41,1,30,4,15,28,26);
  if (!marble || !trim || !dark) return quads;
  const glass=[];
  for (const dx of [-6,-2,0,2,6]) for (let row=0;row<3;row++) {
    const side=Math.abs(dx)===6, y=(side ? 3 : 8)+row;
    const tile=(side ? 896 : 974+dx/2)+8*row;
    if (grid.tile(20+dx/2,y,2)!==tile) return quads;
    const pane=paint(41+dx,12,2*y+1);
    if (!pane) return quads;
    glass.push([41+dx,10-row*2,pane]);
  }
  // Keep even the deepest moulding off both sentries' row. The first
  // two blocks in front of the throne, the side passages and e7 stay clear.
  for (const [x,y,pane] of glass)
    face([x,y,30.04],[1,0,0],[0,1,0],[0,0,1],2,2,pane,Math.abs(x-41)===6);
  for (const s of [-1,1]) {
    const x=41+s*4.35;
    post(x,30.19,2.5,10.2,.66,.34,trim);
    post(x,30.38,2.66,9.91,.35,.16,marble);
    post(x,30.29,9.89,10.26,.98,.52,dark);
    beam([x,10.23,30.22],[41+s*2.8,12.04,30.22],.41,.4,trim);
    beam([41+s*2.9,11.98,30.22],[41,12.83,30.22],.4,.4,trim);
    const window=41+s*6;
    post(window,30.19,5.77,6,2.42,.34,dark);
    for (const side of [-1,1])
      post(window+side*1.08,30.13,2.48,11.98,.16,.23,trim);
  }
  stair(grid,shop,5,13,1);
  const blue=paint(41,0,51,6,6,26,26);
  if (blue && grid.tile(20,28,0)===2960 && grid.anyPassable(20,28)) {
    // Carry the carpet blue up the portal, framing the rose from the
    // first step without crossing the sight line to either guard.
    for (const s of [-1,1]) {
      const x=41+s*3;
      post(x,54.9,2.62,2.94,.31,9.76,trim);
      post(x,54.9,2.98,3.51,.27,9.76,blue);
      post(x,54.9,3.55,3.81,.38,9.76,marble);
      for (const z of [50.45,54.8,59.21]) {
        const a=x+s*.18;
        post(a,z,0,5.18,.61,.57,marble);
        post(a,z,4.17,4.46,1.01,.88,dark);
        post(a,z,4.46,4.78,1.1,.95,trim);
        beam([a,4.75,z],[41+s*1.97,6.36,z],.37,.55,marble);
        beam([41+s*2.04,6.32,z],[41,7.14,z],.36,.55,marble);
        beam([a,4.54,z+.23],[41+s*1.96,6.11,z+.23],.14,.17,blue);
        beam([41+s*2,6.08,z+.23],[41,6.89,z+.23],.14,.17,blue);
      }
    }
  }
  return quads;
}

// A single ten-block bay leads into the vertically looping map. Use
// the same metal bands from tread 1609 on both sides of the transfer.
// The rail and the bracket faces stay within 0.15 blocks of each wall.
// No crossbeam over the party: the clockwork is visible between the ribs.
function stair(grid,{paint,post,beam,face},column,row,count) {
  if (grid.tile(column,row+1,0)!==1609 || !grid.anyPassable(column,row)) return;
  const centre=2*column+1;
  const silver=paint(centre,0,2*row+3,4,8,28,12);
  const steel=paint(centre,0,2*row+3,4,5,28,8);
  if (!silver || !steel) return;
  for (const s of [-1,1]) {
    const x=centre+s*.94;
    for (let i=0;i<count;i++) {
      const z=2*row+10*i;
      post(x,z+5,.87,1.04,.14,10,steel);
      post(x,z+5,1.04,1.08,.16,10,silver);
      post(x,z+5,2.93,3.06,.13,10,steel);
      for (const j of [1,5,9])
        post(x,z+j,.55,.88,.11,.17,steel);
      post(x,z+5,1.08,3.35,.1,.22,steel);
      for (const d of [-1,1]) {
        beam([x,2.64,z+5],[x,3.54,z+5+d*1.21],.11,.17,steel);
        beam([x,3.54,z+5+d*1.21],[x,3.85,z+5+d*2.25],.11,.15,silver);
      }
      face([centre+s*.862,2.21,z+5],[0,0,s],[0,1,0],[-s,0,0],.16,.34,silver,true);
    }
  }
}

// A steep silhouette over the flat upper storey. The centre recess at
// (14,20) is the only passage into the throne hall, three cells below it
// are used for the approach. Keep the full width of that lane clear.
function forecourt(g,qs,{paint,turned,post,beam,lamp}) {
  if (g.w!==30 || g.h!==38 || g.map.tileset_id!==133 ||
      g.tile(14,20,2)!==505 || !g.anyPassable(14,20)) return qs;
  const chalk=paint(1,8,3), edge=paint(3,1,10), lead=paint(41,7,70,5,6,24,25);
  const light=paint(31,0,45), grey=paint(22,9,1);
  if (!chalk || !edge || !lead || !light || !grey) return qs;
  // Five towers in three planes. Narrow lancets between the cornices.
  for (const [x,z,r,h,peak] of [[29,24,6,22,34],[16,31,4,17,25],[42,31,4,17,25],
    [5,23,3,15,21],[54,23,3,15,21]]) {
    turned(x,z,11.9,r,[[h-1,r,chalk],[h-.8,r+.25,lead],[h-.25,r+.36,edge],
      [h,r+.49,light],[h+.48,r+.14,grey],[peak-2,r*.21,lead],[peak,.1,edge]],edge);
    post(x,z,peak-.1,peak+1.15,.16,.16,lead);
    for (const s of [-1,1]) {
      const wx=x+s*r*.37, wz=z+.855*r;
      post(wx,wz,12.25,h-1.95,.69,.22,lead);
      beam([wx-.35,h-1.96,wz],[wx,h-1.52,wz],.15,.24,grey);
      beam([wx+.35,h-1.96,wz],[wx,h-1.52,wz],.15,.24,grey);
    }
  }
  for (const s of [-1,1]) {
    const x=29+s*5;
    turned(x,41.5,2.25,.73,[[3,.79,edge],[3.32,.56,light],[10.6,.56,chalk],
      [11,.8,grey],[11.4,.83,edge],[14,.12,lead]],lead);
    lamp(x,4,42.47,lead,light);
    beam([x,10.94,41.56],[29,14.7,41.56],.56,.8,grey);
    beam([x,10.46,41.92],[29,14.2,41.92],.18,.22,lead);
    const a=29+s*7, b=29+s*27;
    beam([a,11.96,36],[b,11.96,36],.6,.89,light);
    beam([a,11.41,36],[b,11.41,36],.26,.65,lead);
    for (let i=0;i<4;i++) {
      const foot=a+s*(2.5+5*i);
      post(foot,36.14,2.3,10.8,.72,.54,edge);
      post(foot,36.22,10.67,11.29,1.14,.8,chalk);
      for (const side of [-1,1])
        beam([foot,8.5,36.12],[foot+side*2.5,10.64,36.12],.36,.51,grey);
    }
  }
  return qs;
}

// Some painted stairs drop as much as 5.5 blocks in one tile. Use
// the clear apron on either side to fit one-block rises. Match the
// existing level at each end, including the return from 378 on 356.
function winterFlight(g,qs,prepare,marble,left,width,row,levels) {
  const first=levels.findIndex(h=>h!==levels[0]);
  const floors=[];
  for (let x=left;x<left+width;x++) {
    const lane=[];
    for (let i=0;i<levels.length;i++) {
      const y=row+i;
      if (!g.anyPassable(x,y)) return;
      const tile=g.tile(x,y,0);
      if (i>=first && i<levels.length-1 && (tile<1544 || tile>1554)) return;
      const q=qs.find(q=>q.solid && q.atlas===0 && q.c[0]===2*x+1 &&
        q.c[2]===2*y+1 && q.c[1]===levels[i] && q.n[1]===1);
      if (!q) return;
      lane.push(q);
    }
    floors.push(lane);
  }
  const bottom=Math.round(levels.at(-1)), top=Math.round(levels[0]);
  for (const lane of floors) for (const [j,q] of lane.entries()) {
    const x=q.c[0];
    // Continue the upper and lower stair swatches onto the apron.
    const src=lane[Math.max(first,Math.min(j,lane.length-2))];
    const [u,v]=src.uv[0];
    const surface=(p,n,t)=>prepare({p,n,solid:true,atlas:0,both:true,
      uv:[[u,t],[u,t+8],[u+32,t+8],[u+32,t]]});
    for (let i=0;i<2;i++) {
      const a=2*(row+j)+i, h=Math.max(bottom,top-2*j-i), t=v+i*16;
      const tread=surface([[x-1,h,a],[x-1,h,a+1],[x+1,h,a+1],[x+1,h,a]],[0,1,0],t);
      if (i===0) Object.assign(q,tread);
      else qs.push(tread);
      if (h>bottom) qs.push(surface([[x-1,h,a+1],[x-1,h-1,a+1],
        [x+1,h-1,a+1],[x+1,h,a+1]],[0,0,1],t+8));
    }
  }
  // Only the newly exposed cut faces and the open east parapet on
  // the upper terrace need extra material. All share the wall marble.
  const [u,v]=marble;
  function side(x,z,y,s) {
    qs.push(prepare({solid:true,atlas:0,n:[s,0,0],
      p:[[x,y+1,z+s],[x,y,z+s],[x,y,z],[x,y+1,z]],
      uv:[[u,v],[u,v+16],[u+16,v+16],[u+16,v]]}));
  }
  for (const s of [1,-1]) {
    const x=2*(s===1 ? left : left+width);
    const edge=(z,h)=>side(x,z+(s===1 ? 0 : 1),h,s);
    edge(2*row+1,top-1);
    if (left===19) {
      edge(20,13);
      edge(21,13);
      edge(21,12);
    }
  }
  if (left===19) side(46,26,6,1);
  if (left===42) side(90,86,22,1);
  if (left===45) {
    for (const z of [59,60]) for (const h of [32,33]) side(96,z,h,-1);
    side(96,60,31,-1);
    side(96,62,29,-1);
  }
  return true;
}

// The beach, middle galleries and high town are on separate terraces.
// The low arcade follows the actual landing heights, not a common floor.
function terraces(id,g,qs,{paint,post,beam,face,turned,lamp},prepare) {
  const town=id===353;
  if (g.map.tileset_id!==133 || g.w!==(town ? 60 : 80) || g.h!==(town ? 110 : 25)) return qs;
  if (town ? (g.tile(23,108,2)!==801 || !g.anyPassable(23,108))
           : (g.tile(20,7,0)!==6472 || !g.anyPassable(20,8))) return qs;
  const marble=town ? paint(90,41,27) : paint(37,15,6);
  const stone=town ? paint(95,34,33) : paint(67,12,3);
  const blue=town ? paint(77,38,85,9,8,23,24) : paint(139,6,19,9,8,23,24);
  const pearl=town ? paint(99,8,13) : paint(51,4,15);
  const trim=town ? paint(95,4,15) : paint(57,7,23,9,8,23,24);
  if (!marble || !stone || !blue || !pearl || !trim) return qs;
  const remove=new Set();
  // Only tile 390 is the straight iron grille. Match the bottom pair
  // against the actual floor and the swatch at (2,27), never the foliage
  // stacked above the rail or a corner panel on the adjoining street.
  if (town && g.tile(2,27,2)===390) {
    const grille=qs.find(q=>q.standee && q.c[0]===5 && q.c[1]===39 && q.c[2]===55);
    if (grille) {
      const pairs=new Map();
      for (const q of qs) {
        if (!q.standee || !q.uv.every(([u,v],i)=>u===grille.uv[i][0] && v===grille.uv[i][1])) continue;
        const key=q.c.join(',');
        if (!pairs.has(key)) pairs.set(key,[]);
        pairs.get(key).push(q);
      }
      const [u,v]=grille.uv[0];
      for (const pair of pairs.values()) {
        const panel=pair.find(q=>q.n[2]===1), cross=pair.find(q=>q.n[0]===1);
        if (!panel || !cross || pair.length!==2) continue;
        const [x,y,z]=panel.c;
        // The west boundary also uses its cross for the outside wall.
        if (x===1 || g.tile((x-1)/2,(z-1)/2,2)!==390 ||
            !qs.some(q=>q.solid && q.n[1]===1 && q.c[0]===x && q.c[1]===y-1 && q.c[2]===z)) continue;
        remove.add(cross);
        const h=Math.round(y-1);
        panel.decal=panel.detail=true;
        panel.p=panel.p.map(([a,b,c])=>[a,b+h-y+1,c]);
        prepare(panel);
        beam([x-1,h+1.11,z],[x+1,h+1.11,z],.13,.14,[u,v+14,u+32,v+16]);
      }
    }
  }
  function cupola(x,z,base,r,h) {
    const y=base+h;
    turned(x,z,base-.2,r,[[y-.66,r,marble],[y-.45,r+.18,stone],[y,r+.29,pearl],
      [y+.28,r+.21,trim],[y+.68*r,r*.89,blue],[y+1.13*r,r*.54,blue],
      [y+1.3*r,r*.24,blue],[y+1.58*r,r*.12,pearl]],trim);
    post(x,z,y+1.56*r,y+1.58*r+1.23,.14,.14,trim);
    for (const s of [-1,1]) {
      const a=x+s*r*.36, b=z+r*.86;
      post(a,b,base+.56,y-1.52,.64,.22,stone);
      face([a,base+.72,b+.12],[1,0,0],[0,1,0],[0,0,1],.32,h-2.49,pearl,true);
      for (const k of [-1,1])
        beam([a+k*.35,y-1.55,b],[a,y-1.07,b],.13,.24,trim);
    }
  }
  function arch(x,z,y,r,h) {
    for (const s of [-1,1]) {
      const a=x+s*r;
      post(a,z,y,y+h,.55,.48,marble);
      post(a,z,y+h-.43,y+h,.91,.77,stone);
      beam([a,y+h,z],[x,y+h+r*.7,z],.42,.52,marble);
      beam([a,y+h+.23,z+.21],[x,y+h+r*.7+.23,z+.21],.13,.16,blue);
      post(a,z+.32,y+h-1.64,y+h-1.53,.62,.61,trim);
      lamp(a,y+h-1.52,z+.54,trim,pearl);
    }
  }
  if (town) {
    winterFlight(g,qs,prepare,marble,45,3,28,[34,32.25,28.75,27]);
    winterFlight(g,qs,prepare,marble,25,1,32,[34,32.5,29.5,26.5,25]);
    winterFlight(g,qs,prepare,marble,42,3,41,[27,24.25,21.5]);
    winterFlight(g,qs,prepare,marble,33,2,55,[23,21,19]);
    // Staggered skyline, visible from the long arrival at (23,108).
    for (const tower of [[46,177,26,3.48,7.5],[36,178,16,1.97,6],
      [61,153,26,2.83,7],[89,151,31,3,5],[57,109,42,2.7,6],
      [41,80,44,1.54,4.5],[8,86,40,2.21,5],[113,34,46,.95,4.7]])
      cupola(...tower);
    // Each of the five doors is framed outside the transfer cell.
    // The lintels are above e64's landing at (18,51).
    // The two southern facades end at z=104 and 114. Embed only the
    // rear half of each jamb, leaving the glass outside the masonry.
    for (const a of [[37,103.98,21,2,3.9],[37,85.72,25,2,4.4],
      [13,89.84,25,2.15,5],[87,65.7,27,2,4.2],[81,113.98,19,2,4.7]])
      arch(...a);
    // The parasol on the next terrace used to show through the open
    // gable of e55. Stop the soffit at the door sprite (z=111, top=23).
    if (g.tile(40,56,2)===508 && g.tile(40,55,2)===500) {
      post(81,112.51,23.06,24.02,2.04,2.94,marble);
      post(81,113.86,23.05,23.24,2.22,.42,stone);
      post(81,114.09,23.22,23.31,2.29,.1,blue);
      for (let i=0;i<4;i++)
        post(81,113.7,24+.24*i,24.24+.24*i,2.66-.67*i,.54,marble);
    }
    for (const x of [39,43,47]) {
      post(x,137.76,14,25.7,.76,.82,marble);
      post(x,137.77,19.6,19.93,1.3,1.08,stone);
      post(x,137.77,25.62,26.05,1.37,1.16,pearl);
      if (x<47) {
        beam([x,19.9,137.87],[x+2,22.74,137.87],.41,.58,stone);
        beam([x+2,22.74,137.87],[x+4,19.9,137.87],.41,.58,stone);
      }
    }
  } else {
    // Keep the paired doors and both wake-up positions clear. The two
    // stair cheeks are on blocked tiles to either side of the ascent.
    const stepped=winterFlight(g,qs,prepare,marble,19,4,9,[14.5,14.5,12.375,8.125,6]);
    // Tile 388 is a corner at the foot of the stairs. Neither axis
    // of its billboard should be sampled as a solid riser or a cheek.
    if (stepped && g.tile(22,13,2)===388) {
      const pair=qs.filter(q=>q.standee && q.c[0]===45 && q.c[1]===7 && q.c[2]===27);
      if (pair.length===2 && pair.some(q=>q.n[0]) && pair.some(q=>q.n[2])) {
        for (const q of pair) remove.add(q);
        post(45.89,27.15,6,7.36,.18,.18,blue);
        post(45.89,27.15,7.36,7.51,.22,.22,pearl);
        beam([45.89,7.16,27.15],[45.89,7.16,28],.12,.14,blue);
      }
    }
    arch(42,15.81,14.5,4.58,7.1);
    for (const s of [-1,1]) {
      const x=42+s*5.2;
      cupola(x,10,26.5,2.13,4.4);
      post(x,16.08,22.23,26.57,.63,.61,trim);
      // The stair mesh falls from 14.5 to 6 over four blocks. The
      // voxel wall misses wedges at each step. Line both sides down
      // to the lower landing, slightly inside the original wall face.
      const wall=42+s*3.98;
      // Each panel centre must be in air or the exporter culls it.
      if (!stepped) for (const [z,lo,hi] of [[23,10.2,15.45],[25,5.95,10.7],[25,10.7,15.45]])
        face([wall,lo,z],[0,0,s],[0,1,0],[-s,0,0],2,hi-lo,marble);
      // Both parapets top out at 16 in the voxel map. The 14.5-block
      // landing belongs to the centre aisle, below the rail foundations.
      for (const z of [21,23,25]) {
        post(x,z,15.94,17.18,.48,.5,marble);
        if (z!==23) lamp(x,17.26,z,stone,pearl);
      }
      beam([x,16.98,20.63],[x,16.98,25.37],.28,.2,stone);
      beam([42+s*5.63,26.41,16.17],[42,31.02,16.17],.47,.63,blue);
      beam([42+s*5.63,26.04,16.46],[42,30.65,16.46],.15,.2,trim);
    }
    for (let i=0;i<8;i++)
      post(42,11.15,26.42+.56*i,26.98+.56*i,10.88-i*1.34,9.74,marble);
    turned(42,16.23,25.81,.86,[[26.16,.86,stone],[26.89,.46,blue],[27.35,.1,trim]],trim);
  }
  return remove.size ? qs.filter(q=>!remove.has(q)) : qs;
}

// The side rooms share the southern threshold but have different ceiling
// spans. Everything added to them is above the furniture and pickups.
function rooms(id,g,qs,{paint,post,beam,lamp,turned,face},prepare) {
  const [back,colour,light]={
    354:[155,[38,7,9],[7,0,9]],
    355:[77,[17,3,18],[33,0,9]],
    375:[821,[33,6,5],[19,0,27]],
    376:[0,[29,6,7],[29,0,11]],
    377:[0,[5,0,9],[15,6,3]],
  }[id];
  if (g.w!==20 || g.h!==15 || g.map.tileset_id!==(id===375 ? 136 : 133) ||
      g.tile(9,3,2)!==back || g.tile(9,14,0)!==(id===375 ? 2912 : 3328) ||
      !g.anyPassable(9,13)) return qs;
  const trim=paint(...colour,6,6,26,26), enamel=paint(...light,7,7,25,25);
  const frame=paint(...(id===377 ? [1,6,27] : [1,6,3]));
  if (!trim || !enamel || !frame) return qs;
  // All five rooms narrow to the same doorway in the south wall.
  face([19,5.96,26],[1,0,0],[0,0,1],[0,-1,0],6,4,frame);
  if (id===375) {
    vault(qs,prepare,[[2,5.98],[5,8.31],[10,8.76],[15,9.21],[20,9.66],
      [25,9.21],[30,8.76],[35,8.31],[38,5.98]],8,26,5.91,enamel);
    post(20,17,9.27,9.66,.52,18,trim);
    // A reading gallery over the bookcases, clear of Mabel at (9,5).
    for (const s of [-1,1]) {
      const x=20+16*s;
      post(x,17,5.47,5.95,4.45,18.3,trim);
      post(x-s*2,17,6.97,7.12,.18,18,frame);
      for (let z=9;z<26;z+=2) post(x-s*2,z,5.94,7,.12,.12,trim);
      for (const z of [10,17,24]) {
        beam([x+s*2,3.13,z],[x-s*1.8,5.53,z],.32,.32,trim);
        lamp(x-s*1.83,7.13,z,frame,enamel);
      }
    }
    for (const z of [12,22]) {
      beam([5,8.05,z],[20,9.32,z],.47,.44,trim);
      beam([20,9.32,z],[35,8.05,z],.47,.44,trim);
      post(20,z,5.32,9.32,.12,.12,frame);
      for (const s of [-1,1]) {
        beam([20,5.43,z],[20+s*2.4,5.43,z],.17,.22,frame);
        lamp(20+s*2.14,5.52,z,trim,enamel);
      }
    }
    return qs;
  }
  // Fit the plaster just below the six-block wall caps. Keep the
  // exposed, damaged timbers against a darker backing in the ruin.
  // Split at the edges of tall partitions so culling a panel whose
  // centre is inside masonry cannot open a hole over the adjacent floor.
  for (let x=3;x<38;x+=2) for (const [z,depth] of [[8,6],[14,4],[18,4],[22,4]])
    face([x,5.98,z],[1,0,0],[0,0,1],[0,-1,0],2,depth,id===377 ? trim : enamel);
  if (id===377) {
    // Broken joists over the rubble, with the surviving lintel carried
    // by the tall block in the north-east corner.
    for (const [z,left,right,drop] of [[10,12,17,.91],[14,16,23,1.26],
      [18,9,26,.83],[22,6,19,1.54],[25,15,17,.52]]) {
      beam([1.9,5.83,z],[left,5.83-drop,z],.33,.56,frame);
      beam([right,5.83-drop*.43,z],[38.1,5.83,z],.33,.56,frame);
      beam([left-1,5.93-drop,z],[left+.37,5.48-drop,z],.16,.35,trim);
    }
    post(5,17,5.94,6.19,.48,18,trim);
    post(35,17,5.94,6.19,.48,18,trim);
    return qs;
  }
  // Kitchen, bedroom and dining room. Different partitions determine
  // where the pendant shades are centred, independently of the exit.
  const bays=id===354 ? [7,19,31] : id===355 ? [6,22,33] : [9,29];
  for (const z of [10,19,25]) {
    beam([1.9,5.69,z],[38.1,5.69,z],.45,.48,frame);
    for (const [x,s] of [[2,1],[38,-1]])
      beam([x,3.23,z],[x+s*2.89,5.61,z],.27,.27,trim);
  }
  for (const x of bays) {
    post(x,17,5.91,6.23,.4,18.72,trim);
    const z=id===376 ? 18.45 : 16;
    post(x,z,4.7,6.11,.09,.09,frame);
    turned(x,z,4.02,.76,[[4.13,.79,trim],[4.64,.38,enamel],[4.78,.23,frame]],trim);
    lamp(x,3.49,z,frame,enamel);
  }
  return qs;
}
