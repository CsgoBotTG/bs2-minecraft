import { atmosphereA } from './atmosphere-a.mjs';
import { workshop, sample } from '../../workshop.mjs';

// The north half of this stair hits y=3.4999999999999996 after plane
// normalisation. Bias the half-block tie upwards before voxelisation so
// the lower landing has six consecutive steps, like the flight at (27,8).
function lowerFlight(grid, quads, prepare) {
  if (grid.tile(9,15,0)!==6272 || grid.tile(9,15,2)!==14) return;
  for (const q of quads) {
    if (!q.ramp || q.c[0]!==19 || q.c[2]!==31 || q.c[1]!==3) continue;
    q.p = q.p.map(([x,y,z]) => [x,y+1e-7,z]);
    prepare(q);
  }
}

// The same narrow slot in the gallery wall leads to very different places.
// Frame the long sight line from (16,19) to the red door. At the garden
// lever use a flat lintel, at the west entrance a single hanging light.
function gallery(grid, {beam,post,paint,face}) {
  if (grid.tile(16,8,0)!==1604 || grid.tile(33,32,0)!==1592) return;
  const stone = paint(33,0,39,4,4,27,27);
  const shadow = paint(33,0,31,3,4,12,28);
  const gold = paint(33,0,25,18,6,28,24);
  if (!stone || !shadow || !gold) return;
  function pendant(x,y,z,side) {
    for (const s of [-1,1]) {
      beam([x+s*.38,y,z],[x,y+.53,z],.095,.2,shadow);
      beam([x+s*.38,y,z],[x,y-.53,z],.095,.2,shadow);
    }
    face([x+.163*side,y-.163,z+side*.07],[side*.707,.707,0],[-side*.707,.707,0],
      [0,0,side],.46,.46,gold,true);
  }
  for (const s of [-1,1]) {
    const x = 33+s*1.42;
    post(x,32.16,.01,3.2,.48,.36,stone);
    post(x,32.36,.36,2.88,.16,.09,shadow);
    for (const y of [.02,2.91]) post(x,32.22,y,y+.31,.81,.54,shadow);
    post(x,32.23,2.99,3.08,.84,.55,gold);
    const knee = [33+s*.97,4.14,32.18];
    beam([x,3.14,32.18],knee,.34,.4,stone);
    beam(knee,[33,5.12,32.18],.35,.4,stone);
    beam([x+s*.36,3.2,32.1],[33+s*1.25,4.33,32.1],.13,.21,gold);
    beam([33+s*1.25,4.33,32.1],[33,5.57,32.1],.13,.21,gold);
    beam([69+s*1.59,3.12,78.12],[69+s*.65,4.1,78.12],.24,.28,shadow);
    post(69+s*1.59,78.12,.01,4.17,.35,.29,stone);
    pendant(69+s*1.59,3,78.38,1);
  }
  post(33,32.18,4.42,5.3,.1,.16,shadow);
  pendant(33,3.98,32.18,1);
  beam([66.9,4.16,78.12],[71.1,4.16,78.12],.34,.47,stone);
  beam([11.52,4.15,23.86],[14.48,4.15,23.86],.22,.27,shadow);
  post(13,23.86,3.67,4.14,.08,.1,shadow);
  pendant(13,3.21,23.86,-1);
}

// The void walls hide the approaching pendulums on the long bridge. Pair
// the cuts in the two walls on the actual swept rows. Keep all the braces
// in gaps between the routes, clear of both the deck and the moving events.
function bridge(grid, {paint,face,post,beam}) {
  if (grid.tile(12,28,2)!==492 || grid.tile(12,52,0)!==2864) return;
  const iron = paint(25,0,105,2,14,30,18);
  const brass = paint(25,0,57,6,4,26,29);
  const fire = paint(25,0,105,8,6,22,12);
  if (!iron || !brass || !fire) return;
  for (const s of [-1,1]) {
    const x = 25+s*2.97;
    for (const y of [9,10,11,12,13,14,15,16,17,18,19,20,21,23,25,26,27,29,31,32,33,36,37,39,40,41,43,45,46,47,48,49]) {
      const z = 2*y+1;
      face([x,.32,z],[0,0,s],[0,1,0],[-s,0,0],.43,3.8,iron);
      face([x-s*.01,.44,z],[0,0,s],[0,1,0],[-s,0,0],.09,3.53,fire,true);
      face([x-s*.49,.014,z+.1],[1,0,0],[0,0,-1],[0,1,0],1,.2,fire,true);
    }
    for (const y of [8,22,28,34,38,44,50]) {
      const z = 2*y+1;
      post(x-s*.07,z,.02,5.52,.22,.48,iron);
      beam([x-s*.1,3.64,z],[25+s*1.46,5.27,z],.22,.36,brass);
      post(x-s*.13,z,2.22,2.89,.32,.34,brass);
      face([x-s*.3,2.3,z],[0,0,s],[0,1,0],[-s,0,0],.28,.51,brass,true);
      if (s===1) beam([22,5.34,z],[28,5.34,z],.31,.42,iron);
    }
  }
}

// The door between the two banks of bears is seen edge-on from either
// approach. Give it a deep jamb behind the sprite and carry the same brass
// inlay to each side. Nothing crosses the side approaches at eye level.
function toys(grid, {paint,post,beam,face}) {
  if (grid.tile(19,11,2)!==369 || grid.tile(19,13,2)!==369 ||
      grid.tile(19,12,1)!==3521 || grid.tile(3,27,1)!==3529) return;
  const brass = paint(39,0,25,5,5,26,26);
  const oak = paint(35,0,33,0,2,8,30);
  if (!brass || !oak) return;
  const inlay = (x,z,w,d) => face([x,.016,z+d/2],[1,0,0],[0,0,-1],[0,1,0],w,d,brass,true);
  for (const s of [-1,1]) {
    const x = 39+s*1.18;
    post(x,23.83,.02,3.24,.28,.36,oak);
    for (const h of [.12,1.94,2.94]) post(x,23.83,h,h+.14,.35,.39,brass);
    beam([x,3.22,23.83],[39,3.87,23.83],.2,.35,oak);
    face([x+s*.19,.39,23.83],[0,0,-s],[0,1,0],[s,0,0],.22,1.42,brass,true);
    inlay(39,25+s*.76,9.7,.09);
    for (const d of [1.12,1.38]) inlay(39+s*d,25,.11,1.41);
  }
  beam([37.51,3.17,23.83],[40.49,3.17,23.83],.24,.4,brass);
}

// Two of the beds carry events at their feet. Use the uncut middle
// blankets for a peaked tester over the switch and a flat one at the door.
function beds(grid, quads, {beam,post,face}) {
  if (grid.tile(4,12,2)!==675 || grid.tile(20,22,2)!==672) return;
  const blanket = (x,z) => quads.find(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.n[1]===1 && q.c[0]===x && q.c[2]===z && Math.abs(q.c[1]-.9)<.01);
  const a=blanket(9,23), b=blanket(41,43);
  if (!a || !b) return;
  const edge=sample(a,1,2,5,28);
  for (const [x,z,cloth,rise,h,span] of [
    [9,23,sample(a,6,3,25,28),0,5.05,1.26],
    [41,42.6,sample(b,5,3,27,28),.93,3.8,.87],
  ]) {
    for (const s of [-1,1]) {
      const X=x+s*.87, eave=x+s*span;
      for (const Z of [z-1.58,z+.74]) {
        post(X,Z,1,h+.09,.13,.13,edge);
        post(X,Z,h+.08,h+.29,.21,.21,cloth);
        beam([eave,h-.07,Z],[x,h-.07+rise,Z],.14,.15,edge);
      }
      beam([X,h-.15,z-1.71],[X,h-.15,z+.86],.18,.17,edge);
      beam([eave,h,z-.42],[x,h+rise,z-.42],.1,2.43,cloth);
      face([X,h+.1,z+.852],[1,0,0],[0,1,0],[0,0,1],.19,.18,cloth,true);
      // Only the valance overhangs the bed. The jambs stay inside it,
      // behind the moving leaves. Keep the tassels above the door sprite.
      if (x===9) {
        beam([eave,h-.15,z+.87],[x,h-.49,z+.87],.22,.09,cloth);
        post(eave,z+.79,h-.69,h+.04,.11,.15,edge);
        post(eave,z+.79,h-.76,h-.58,.18,.18,cloth);
      }
    }
  }
}

// Both starting corridors face a blank red wall before the first bend.
// Wall brackets pick out the return turns without occupying the narrow
// passage behind e42, who stays in place even after S789.
function halls(grid, {paint,beam,post,lamp}) {
  if (grid.tile(4,11,0)!==8104 || grid.tile(31,8,0)!==8104) return;
  const metal = paint(61,0,21,1,0,12,24);
  const glass = paint(63,0,21,5,6,26,25);
  if (!metal || !glass) return;
  for (const [x,z] of [[9,36],[61,30],[63,30]]) {
    post(x,z-.08,2.21,3.8,.3,.16,metal);
    beam([x,2.24,z-.1],[x,2.85,z-.78],.16,.16,metal);
    beam([x,2.82,z-.08],[x,2.82,z-.95],.36,.11,metal);
    lamp(x,2.95,z-.68,metal,glass);
  }
}

export function roomsA(mapId, grid, quads, picture, prepare) {
  if (mapId===227) lowerFlight(grid,quads,prepare);
  const tools = gain => workshop(quads,picture,q=>{
    if (q.lit) q.lampGain=gain;
    return prepare(q);
  });
  if (mapId===203) beds(grid,quads,tools(1.1));
  if (mapId===208) halls(grid,tools(1.32));
  if (mapId===214) bridge(grid,tools(2.4));
  if (mapId===218) toys(grid,tools(1.88));
  if (mapId===226) gallery(grid,tools(1.92));
  atmosphereA(mapId,grid,quads,picture,prepare);
  return quads;
}
