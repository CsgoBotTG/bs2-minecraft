// Small branches off the cemetery, Spore Forest and Queensland routes.
// Coordinates are in local blocks, including the raised floor of the well.
const rooms = new Map([
  [16,[20,20,33,chamber]],
  [184,[24,40,31,well]],
  [18,[22,20,27,ruin]],
  [60,[25,20,97,aviary]],
  [116,[30,30,59,inn]],
  [169,[21,20,97,crimson]],
]);

export const sideMaps=[...rooms.keys()];

export function sideRoom(id,grid,shop,quads,prepare) {
  const room=rooms.get(id);
  if (!room) return;
  const [w,h,set,draw]=room;
  if (grid.w===w && grid.h===h && grid.map?.tileset_id===set)
    draw(grid,shop,quads,prepare);
}

// Bluebeard's room has the same flat fluorescent panels as the hospital.
// A low masonry soffit below them keeps the pool and both pickups in sight.
function chamber(grid,{paint,beam,post,face,turned}) {
  if (grid.tile(6,17,0)!==1589) return;
  const brick=paint(11,1,14), iron=paint(19,1,14,6,1,21,29);
  const oak=paint(13,1,14), stain=paint(17,1,14);
  if (!brick || !iron || !oak || !stain) return;
  for (let z=12;z<38;z+=2) for (let x=6;x<34;x+=4)
    face([x,3.67,z],[1,0,0],[0,0,1],[0,-1,0],4,2,brick);
  for (const [z,left,right] of [[14.3,10,26],[19,10,34],[25,4,34],[30.8,8,26],[33,12,14]]) {
    beam([left,3.52,z],[right,3.52,z],.33,.46,oak);
    for (const s of [-1,1]) {
      const x=s===1?left+.13:right-.13;
      post(x,z,0,3.52,.31,.43,iron);
      if (right-left>2) {
        beam([x,2.17,z],[x+s*1.86,3.45,z],.21,.36,oak);
        for (const y of [.34,2.05,3.21]) post(x,z,y,y+.22,.45,.5,iron);
      }
    }
  }
  // Two suspended weights over the pool.
  for (const x of [12.5,17.6]) {
    beam([x,3.31,14],[x,3.31,19.18],.24,.23,iron);
    post(x,18.28,2.72,3.31,.07,.07,stain);
    turned(x,18.28,2.5,.16,[[2.59,.2,iron],[2.77,.13,iron]],iron);
  }
}

// Open shaft. A faceted transition from the uneven rectangular chamber to
// the circular throat keeps the centre of the well open to the night sky.
function well(grid,{paint,post,beam},quads,prepare) {
  if (grid.tile(12,7,2)!==526) return;
  const stone=paint(14,3,51), ochre=paint(17,7,42), dark=paint(19,16,1);
  const bronze=paint(19,16,41,16,16,24,24);
  if (!stone || !ochre || !dark || !bronze) return;
  const point=(i,y,r)=>{
    const a=i*Math.PI/12, x=Math.sin(a), z=Math.cos(a);
    const edge=Math.max(Math.abs(x),Math.abs(z));
    return r?[25+r*x,y,51+r*z]:[25+13*x/edge,y,51+11*z/edge];
  };
  const rings=[[11.86,0],[14.6,6.4,stone],[14.94,5.67,dark],[15.28,5.58,bronze],
    [18,5.58,ochre],[18.36,5.35,dark],[21,5.35,stone],[21.35,5.14,dark],[24,5.14,ochre]];
  for (let i=0;i<24;i++) {
    const a=(i+.5)*Math.PI/12;
    for (let j=1;j<rings.length;j++) {
      const [y,r]=rings[j-1], [h,s,[l,t,b,v]]=rings[j];
      const p=[point(i+1,h,s),point(i+1,y,r),point(i,y,r),point(i,h,s)];
      const n=[-Math.sin(a),(s-(r||12))/(h-y),-Math.cos(a)];
      quads.push(prepare({p,n,uv:[[l,t],[l,v],[b,v],[b,t]],atlas:0,
        detail:true,decal:true,both:false,solid:false,lampGain:1}));
    }
  }
  // Timber cage at the foot of the ladder, clear of the climb and e3.
  for (const s of [-1,1]) {
    const x=25+s*2.98;
    post(x,44.12,0,11.97,.57,.54,dark);
    for (const y of [.47,3.4,7.85,11.1]) post(x,44.12,y,y+.29,.64,.65,bronze);
    beam([x,6.8,44.12],[25,9.77,44.12],.52,.62,stone);
    beam([x,9.92,44.12],[25+s*6,11.85,44.12],.33,.44,dark);
  }
  beam([21.84,10,44.12],[28.16,10,44.12],.49,.74,ochre);
}

// The two surviving pantry walls still carry the far end of the roof.
// Leave a ragged break over the plants and the approach from the village.
function ruin(grid,{paint,post,beam}) {
  if (grid.tile(8,18,0)!==1619) return;
  const wood=paint(24,1,13), ash=paint(23,4,7), moss=paint(19,0,27);
  if (!wood || !ash || !moss) return;
  for (const x of [24.16,29.42,35.84]) {
    for (const s of [-1,1]) {
      const z=17+s*4.9;
      post(x,z,0,4.37,.36,.35,wood);
      beam([x,3,z],[x,4.1,z-s*1.54],.21,.2,wood);
      const len=x===24.16 ? s===1?2.7:1.14 : 4.98;
      beam([x,4.12,z],[x,4.12+len*.47,z-s*len],.4,.35,wood);
    }
  }
  for (let i=0;i<9;i++) {
    const z=12.32+i*1.09, h=4.34+Math.min(i,8-i)*.5;
    const end=[26,25,28,29,29,28,31,27,24][i];
    beam([end,h,z],[36,h,z],.21,1.16,i%3?ash:wood);
  }
  for (const [x,z] of [[14.18,30],[19.87,24],[23.85,15]]) {
    post(x,z,0,4.46,.32,.37,wood);
    beam([x,4.34,z],[x,5.28,z+2.27],.47,.22,ash);
    for (let i=0;i<4;i++) {
      const y=3.85-i*.32;
      beam([x-.19,y,z],[x+.23,y-.25,z+.12],.15,.19,moss);
    }
  }
}

// A ribbed aviary over the fairy's cell. The centre bar is a live event.
// Keep its opening and both versions of Mary clear at all times.
function aviary(grid,{paint,beam,post,turned}) {
  if (grid.tile(7,12,1)!==3536) return;
  const steel=paint(39,0,25), gold=paint(41,11.5,1,25,23,29,28);
  const green=paint(19,0,15,8,24,16,32);
  if (!steel || !gold || !green) return;
  for (const z of [12.3,16.5,20.7,24.9,28.4,31.7]) {
    for (const s of [-1,1]) {
      const x=15+s*4.84;
      post(x,z,3.89,5.1,.26,.26,steel);
      post(x,z,4.14,4.43,.32,.32,gold);
      beam([x,5,z],[15+s*3.09,7.5,z],.25,.27,steel);
      beam([15+s*3.09,7.5,z],[15,8.47,z],.25,.27,steel);
      beam([x,4.41,z],[15+s*2.62,7.36,z],.071,.09,gold);
    }
    turned(15,z,8.35,.32,[[8.73,.28,gold],[9.12,.04,green]],green);
  }
  for (const [x,h] of [[10.15,4.91],[11.91,7.46],[15,8.37],[18.09,7.46],[19.85,4.91]])
    beam([x,h,12],[x,h,32],.15,.16,steel);
  for (const x of [10.17,19.83]) for (let z=13;z<32;z++)
    post(x,z,4,4.92,.072,.08,steel);
}

// Carry the pendant motif into the pumpkin house's upper dining room.
// Tie the existing four lower pendants to rails over the counter.
function inn(grid,{paint,beam,post,turned}) {
  if (grid.tile(12,22,2)!==89) return;
  const oak=paint(27,4,13,1,26,24,30), rind=paint(37,0,31,9,14,18,18);
  const glow=paint(49,4,39,0,24,8,32), leaf=paint(45,4,9,11,12,16,19);
  if (!oak || !rind || !glow || !leaf) return;
  for (const x of [21,27,35,43]) {
    beam([x,3.59,42],[x,3.59,54],.33,.29,oak);
    beam([x,3.41,42],[x,3.41,54],.16,.09,rind);
  }
  for (const x of [28.24,34,40.1,46.2,52.28]) {
    const end=x<42?27.92:23.95;
    beam([x,3.64,17.8],[x,3.64,end],.49,.29,oak);
    beam([x,3.44,17.8],[x,3.44,end],.24,.11,rind);
    if (x<42) {
      post(x,23,3.22,3.58,.14,.14,leaf);
      turned(x,23,2.65,.21,[[2.86,.65,glow],[3.11,.57,rind],[3.27,.26,leaf]],leaf);
      post(x,23,2.58,2.71,.34,.34,glow);
    }
  }
  for (const x of [34.14,39.86]) {
    for (const z of [28.23,34.54,39.53]) {
      post(x,z,0,3.92,.28,.34,oak);
      for (const h of [.35,2.71,3.4]) post(x,z,h,h+.16,.38,.41,rind);
      beam([x,2.88,z],[37,3.86,z],.19,.31,oak);
    }
    beam([x,1.32,28],[x,1.32,39.6],.19,.23,rind);
  }
}

// A suspended four-light fixture above Prickett's cake. The room floor
// is four blocks below the map datum. Keep the underside above eye level.
function crimson(grid,{paint,beam,post,turned,face}) {
  if (grid.tile(10,14,2)!==293) return;
  const red=paint(11,-4,23), gold=paint(13,-3,22,6,2,19,9);
  const white=paint(17,-3,22,8,0,16,8), wood=paint(10,-1,23);
  if (!red || !gold || !white || !wood) return;
  for (const z of [22.18,26.25,31.75,35.82]) {
    beam([10,0,z],[32,0,z],.68,.45,wood);
    beam([10,-.24,z],[32,-.24,z],.41,.09,gold);
  }
  for (const x of [10.21,31.79]) {
    beam([x,-.25,22],[x,-.25,36],.39,.29,red);
    for (const z of [22.18,26.25,31.75,35.82])
      beam([x,-1.27,z],[x<20?11.38:30.62,-.17,z],.24,.23,wood);
  }
  post(21,29,-.83,3.94,.14,.14,gold);
  for (const x of [14.16,27.84]) {
    beam([x,.24,22],[x,.24,36],.31,.31,red);
    for (const z of [22.18,26.25,31.75,35.82]) post(x,z,.34,3.94,.11,.11,gold);
  }
  turned(21,29,-1.12,.18,[[-.83,.53,gold],[-.63,.45,red],[-.4,.13,gold]],gold);
  for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
    const x=21+dx*1.64,z=29+dz*1.64;
    beam([21,-.81,29],[x,-.59,z],.13,.14,gold);
    post(x,z,-.64,-.52,.38,.38,red);
    for (const s of [-1,1]) {
      face([x,-.5,z+s*.1],[s,0,0],[0,1,0],[0,0,s],.2,.42,white,true);
      face([x+s*.1,-.5,z],[0,0,-s],[0,1,0],[s,0,0],.2,.42,white,true);
    }
    post(x,z,-.1,-.02,.26,.26,gold);
  }
}
