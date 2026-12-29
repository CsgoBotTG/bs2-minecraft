import { sample, workshop } from '../../workshop.mjs';
import { sewerMarket } from './sewer-market.mjs';

// Keep the VR floors, including the animated tiles under the sleepers. The
// folds use the very same A1 animation as the pool.
function falls({ grid, quads, prepare }, x, z, width, height, setback = 0) {
  const strips = [];
  for (let i = x; i < x + width; i++) {
    const tile = grid.tile(i,z,0);
    if (tile < 2672 || tile > 2675 || grid.anyPassable(i,z)) return;
    const source = quads.find(q => q.solid && q.atlas === 1 && q.n[1] === 1 &&
      q.c[0] === 2*i+1 && q.c[2] === 2*z+1);
    if (!source) return;
    strips.push(source.uv);
  }
  const back = 2*z + setback;
  for (const [i,uv] of strips.entries()) {
    const left = 2*(x+i), right = left+2;
    const lip = .31 + .12*((i+x)%3);
    // The top curls towards the viewer. Several shorter panels down the
    // chute preserve the scale of the falling streaks.
    const profile = [[height,.03], [height-.21,lip]];
    if (height>2) {
      profile.push([height-1,lip+.16]);
      for (let h=height-3; h>1; h-=2) profile.push([h,lip+.19]);
      profile.push([.63,lip+.25]);
    }
    profile.push([.18,lip+.58],[.012,lip+1.18]);
    const panel = (p,n) => quads.push(prepare({
      p, n, uv, atlas:1, solid:false, detail:true, decal:true, lit:true, both:true,
    }));
    for (let j=1; j<profile.length; j++) {
      const [y,a] = profile[j-1], [h,b] = profile[j];
      panel([[left,y,back+a],[left,h,back+b],[right,h,back+b],[right,y,back+a]], [0,b-a,y-h]);
      for (const edge of [left,right]) {
        if (edge===0 || edge===2*grid.w) continue;
        const side = edge === left ? -1 : 1;
        if (i+side >= 0 && i+side < width && (i+x)%3 < (i+x+side)%3) continue;
        panel([[edge,y,back],[edge,h,back],[edge,h,back+b],[edge,y,back+a]], [side,0,0]);
      }
    }
  }
}

function tracks({ grid, paint, beam, post }) {
  // Sample the detached horizontal rail on the west bank. The bridge tiles
  // are animated composites, so sampling them as opaque metal would flicker.
  if (grid.tile(15,14,2) !== 646) return;
  const steel = paint(31,0,29,1,2,31,6), iron = paint(31,0,29,2,6,30,8);
  const timber = paint(31,0,29,2,9,30,20);
  if (!steel) return;
  for (const [x,z] of [[3,16],[18,15],[30,16]]) {
    if (![637,638,638,638,639].every((t,i) => grid.tile(x+i,z,2) === t && grid.anyPassable(x+i,z))) continue;
    const X = 2*x+1, Z = 2*z+1;
    for (let i=0; i<8; i++) {
      const u = X + .53 + i;
      beam([u,.052,Z-.97],[u,.052,Z+.97],.49,.1,timber);
      for (const v of [Z-.32,Z+.23]) post(u,v,.10,.155,.1,.1,iron);
    }
    for (const v of [Z-.68,Z+.49]) {
      beam([X,.13,v],[X+8,.13,v],.056,.29,iron);
      beam([X,.184,v],[X+8,.184,v],.06,.22,steel);
    }
  }
}

// VR stands the bevels of the cliff up as crossed boards. Fold them back
// against the edge of the crossing and the low lip below the den.
function outcrops({ grid, quads, remove, turned }, sites) {
  for (const [x,z] of sites) {
    if (![312,314].includes(grid.tile(x,z,2)) || grid.anyPassable(x,z)) continue;
    const X=2*x+1, Z=2*z+1;
    const pair = quads.filter(q => !q.solid && !q.detail && q.atlas===0 && q.c[0]===X &&
      q.c[2]===Z && q.c[1]>0 && q.c[1]<1);
    if (pair.length !== 2) continue;
    const rock = sample(pair[0],10,1,22,10);
    pair.forEach(q => remove.add(q));
    turned(X,Z,0,.92,[[.27,.8,rock],[.45,.49,rock]],rock);
  }
}

function bank(scene) {
  outcrops(scene,[[16,19],[17,18],[18,17],[22,17],[23,18],[34,19]]);
  const { grid, quads, remove, post }=scene;
  for (let x=24; x<=30; x++)
    if (grid.tile(x,19,2)!==(x===24 ? 312 : x===30 ? 314 : 313) || grid.anyPassable(x,19)) return;
  const strip = quads.filter(q => !q.solid && !q.detail && q.atlas===0 && q.c[1]===1 &&
    q.c[0]>48 && q.c[0]<62 && q.c[2]>38 && q.c[2]<40);
  if (strip.length!==16) return;
  const rock = sample(strip.find(q => q.c[0]===55) ?? strip[0],1,1,31,26);
  strip.forEach(q => remove.add(q));
  // e22 leaps across this ledge from (26,22) to (28,15).
  for (let x=49; x<=61; x+=2) post(x,38.42,0,.1,1.98,.83,rock);
}

// The imported three-column trees have their side leaves one cell south
// and one storey up. Rejoin the painted crown around a tapered trunk.
function autumn({ grid, quads, remove, turned, beam, cutout }, sites) {
  for (const [x,z,pickup] of sites) {
    const tile = grid.tile(x,z,2);
    if (![187,211,443,467].includes(tile) || grid.anyPassable(x,z)) continue;
    const X=2*x+1, Z=2*z+1;
    const tree = quads.filter(q => !q.solid && !q.detail && q.atlas===0 &&
      ((q.c[0]===X && q.c[2]===Z) || (Math.abs(q.c[0]-X)===2 && q.c[2]===Z+2 && q.c[1]>2)));
    const columns = [-2,0,2].map(dx => tree.filter(q => q.c[0]===X+dx && q.n[2]===1)
      .sort((a,b) => a.c[1]-b.c[1]));
    if (tree.length!==18 || !columns.every(c => c.length===3)) continue;
    tree.forEach(q => remove.add(q));
    const [foot,low,high] = columns[1];
    const bark = sample(foot,9,10,19,24), shade = sample(low,4,6,26,25), leaves = sample(high,5,6,26,26);
    // Keep the sparkle at the middle of the cell visible, including 127/e10–11.
    const y = 3.55 + ((x+z)%4)*.26, footZ=pickup ? Z+.54 : Z;
    const footX=X+(pickup ? Math.sign(grid.w/2-x)*.55 : 0);
    turned(footX,footZ,0,pickup ? .39 : .81,[[.54,.37,bark],[y+.1,.33,bark]]);
    turned(X,Z,y-.2,.33,[[y+.5,1.96,shade],[y+2,2.38,shade],[y+3.55,1.12,leaves]],leaves);
    for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      beam([footX,y-.95,footZ],[footX+1.57*dx,y+.62,footZ+1.57*dz],.26,.27,bark);
      // The angled sides meet the dark core at the shoulder.
      for (const [i,col] of columns.entries()) {
        const side = i-1;
        const depth = side ? 1.65 : 2.25;
        const base = [X+depth*dx+side*1.8*dz,y,Z+depth*dz-side*1.8*dx];
        const right = side ? [.8*dz-.6*side*dx,0,-.8*dx-.6*side*dz] : [dz,0,-dx];
        for (let j=1; j<=2; j++) {
          cutout(base,right,[0,1,0],[dx,0,dz],2,2,sample(col[j]));
          base[1]+=2;
        }
      }
    }
  }
}

// Tile 134 is the root fringe in front of the twelve-block lava bank.
// Lean the trunks into the rock. Keep the four falling streams separate,
// including the short return on the west where the bank steps back.
function lavaRoots({grid, quads, remove, turned, beam}) {
  for (const [x,z,h] of [[1,31,5.7],[2,31,4.2],[5,31,5.1],[6,31,7.3],[7,31,3.8],
    [13,30,4.3],[14,30,7.9],[15,30,5.4],[18,30,6.1],[19,30,4.9],[20,30,7.2],[22,30,4.1]]) {
    if (grid.tile(x,z,2)!==134 || grid.tile(x,z-1,2)!==153 || grid.anyPassable(x,z)) continue;
    const X=x*2+1, Z=z*2+1;
    const old=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 && q.c[0]===X &&
      q.c[2]===Z && (q.c[1]===1 || (x===1 && q.c[1]===3)));
    const foot=old.find(q=>q.n[2]===1 && q.c[1]===1);
    if (!foot || old.length!==(x===1 ? 4 : 2)) continue;
    const bark=sample(foot,7,8,24,24);
    old.forEach(q=>remove.add(q));
    const r=h/13;
    turned(X,Z,0,.94,[[1.42,r,bark]]);
    beam([X,1.04,Z],[X,h,Z-(x===1 ? 3.2 : 1.24)],1.43*r,1.42*r,bark);
    if (x===1) {
      const leaf=old.find(q=>q.c[1]===3);
      const russet=sample(leaf,2,2,28,29);
      turned(X,Z-2.8,h-.8,.17,[[h,.97,russet],[h+1.1,.82,russet]],russet);
    }
    const sign=x%2 ? 1 : -1;
    beam([X,.93,Z],[X+sign*.81,.16,Z],.29,.31,bark);
  }
}

// The two isolated clumps in the lava, the pair at the eastern edge and
// the truncated crowns at the south border are vertical strips in VR.
function islands({ grid, quads, remove, turned, beam }) {
  for (const [x,t] of [[8,56],[12,58]]) {
    if (grid.tile(x,31,2)!==t || grid.anyPassable(x,31)) continue;
    const X=x*2+1;
    const old=quads.filter(q => !q.solid && !q.detail && q.atlas===0 && q.c[0]===X && q.c[2]===63);
    if (old.length!==2) continue;
    old.forEach(q => remove.add(q));
    const rock=sample(old[0],9,4,22,17);
    turned(X,63,0,.98,[[.59,.89,rock],[1.14,.55,rock]],rock);
  }
  const trunk = quads.find(q => !q.solid && q.c[0]===31 && q.c[2]>78 && q.c[2]<80 && q.c[1]===3);
  const crown = quads.find(q => !q.solid && q.c[0]===31 && q.c[2]>78 && q.c[2]<80 && q.c[1]===5);
  if (!trunk || !crown) return;
  const bark = sample(trunk,7,3,20,28), leaves = sample(crown,3,3,29,25);
  const shadow = sample(crown,0,15,21,30);
  for (const [x,z,w,d,treeX,treeZ,h,r] of [
    [14,34,3,6,31,76,8,3.8], [3,38,4,7,10,84,9.3,4.8], [20,37,3,6,42,81,6.8,3.85],
    [1,46,3,4,5,96,6,3.8], [8,48,3,2,19,97,5,2.8],
  ]) {
    if (grid.tile(x,z,2)!==128 || grid.anyPassable(x+1,z+d-1)) continue;
    const pieces = quads.filter(q => !q.solid && !q.detail && q.atlas===0 &&
      q.c[0]>2*x && q.c[0]<2*(x+w) && q.c[2]>2*z && q.c[2]<2*(z+d));
    if (!pieces.length) continue;
    pieces.forEach(q => remove.add(q));
    for (const side of w===4 || x===20 ? [-1,1] : [0]) {
      const u=treeX+side*1.25, v=treeZ+.62*side;
      turned(u,v,0,1.18,[[1,.81,bark],[h,.49,bark]]);
      for (const sign of [-1,1]) {
        beam([u,h*.45,v],[u+sign*r*.58,h-.34,v],.51,.47,bark);
        beam([u,h*.63,v],[u,h-.35,v+sign*r*.52],.44,.42,bark);
        beam([u,1.62,v],[u+sign*1.48,.21,v],.5,.51,bark);
      }
    }
    // Rust-coloured rim around the dark heart of the crown.
    turned(treeX,treeZ,h-1.81,.08,[[h-1.6,.6*r,shadow],[h-1,r,shadow],[h+.25,r*.96,leaves],
      [h+1.55,.68*r,leaves],[h+1.78,r*.32,shadow]],bark);
    for (const side of [-1,1]) {
      const u=treeX+.54*r*side, v=treeZ+.27*r*side;
      turned(u,v,h-2.58,.08,[[h-2.37,.42*r,shadow],[h-.81,.49*r,shadow],[h+.27,.35*r,leaves]],leaves);
    }
  }
}

// The golden tree to the right of the lift straddles the wall and the item
// at (25,6). Only the crossed planes in front of the wall are replaceable.
function goldenTree({ grid, quads, remove, turned, beam }) {
  if (grid.tile(25,6,2)!==454 || grid.tile(25,3,2)!==430 || grid.anyPassable(25,6)) return;
  const tree=quads.filter(q => !q.solid && !q.detail && q.atlas===0 && q.c[2]===13 &&
    [49,51,53].includes(q.c[0]));
  const trunk=tree.filter(q => q.c[0]===51 && q.n[2]===1).sort((a,b) => a.c[1]-b.c[1]);
  if (tree.length!==12 || trunk.length!==4) return;
  const bark=sample(trunk[0],13,6,19,24), shade=sample(trunk[1],3,1,29,25);
  const ochre=sample(trunk[2],3,1,29,22), gold=sample(trunk[3],8,10,23,27);
  tree.forEach(q => remove.add(q));
  turned(51.56,12.49,0,.42,[[.68,.37,bark],[4.07,.26,bark]]);
  for (const [x,z] of [[1,0],[-1,0],[0,1],[0,-1]])
    beam([51.56,2.7,12.49],[51.56+x*1.39,3.98,12.49+z*1.39],.21,.2,bark);
  turned(51.3,12.76,2.69,.06,[[3.47,2.56,shade],[4.56,2.62,ochre],
    [6.36,1.77,ochre],[7.54,.8,gold],[7.81,.33,gold]],gold);
}

// The R plate is directly above the door to 129. Brackets start above the
// player's head, leaving the nearby item and the whole recessed doorway open.
function liftDoor({ grid, paint, beam, lamp, post }) {
  if (grid.tile(22,2,2)!==869 || grid.tile(22,4,2)!==846) return;
  const metal = paint(45,3,10,1,1,3,26), cap = paint(45,3,10,6,6,10,28);
  const light = paint(45,5,10,5,10,9,15), stone = paint(41,5,10,2,1,30,30);
  if (!metal || !light || !stone) return;
  beam([42,4,10.26],[48,4,10.26],.21,.55,stone);
  beam([42,6.17,10.26],[48,6.17,10.26],.22,.55,stone);
  for (const x of [42.52,47.48]) {
    post(x,10.13,3,6.2,.35,.27,metal);
    beam([x,4.14,10.12],[x,4.14,11.86],.14,.16,cap);
    beam([x,3.19,10.12],[x,4.12,11.33],.12,.13,metal);
    lamp(x,3.16,11.58,metal,light);
  }
  // The repeated, flat forest wall over the last bend.
  const bark = paint(5,3,8,7,1,23,30), foliage = paint(5,5,8,3,4,28,21);
  if (!bark || !foliage) return;
  for (const [x,y,d] of [[4,4.1,1.8],[11,4.6,2.4],[15,3.7,1.2],[24,4.9,1.7],[29,4.3,2.4]]) {
    beam([x,y-1,8],[x,y,8+d],.31,.24,bark);
    for (const side of [-1,1])
      beam([x,y,8+d],[x+side*1.41,y+.47,8+d],.86,1.23,foliage);
  }
}

// The flower room is 69 tiles above the lower landing. Its trusses rest
// on the green brick, stopping before the lift platform at x=49.
function loft({ grid, paint, beam, post, lamp }) {
  if (grid.tile(40,8,2)!==15 || grid.tile(32,6,2)!==994) return;
  const oak = paint(65,138,17,1,2,31,14), iron = paint(65,141,12,8,8,22,20);
  const brass = paint(81,138,17,8,1,18,30);
  if (!oak || !iron || !brass) return;
  for (const z of [11.61,22.26]) beam([49,142.23,z],[79,142.23,z],.41,.7,oak);
  for (const x of [50,57,62,69,76]) {
    beam([x,142.35,11.25],[x,142.35,22.74],.43,.46,oak);
    for (const z of [11.61,22.26]) {
      beam([x,142.5,z],[x,145.21,17],.34,.4,oak);
      beam([x,142.41,z<17?14.1:19.9],[x,144.63,17],.18,.2,iron);
      post(x,z,142,142.88,.59,.56,iron);
    }
    post(x,17,142.28,145.29,.21,.21,iron);
    if (x===57 || x===69 || x===76) {
      post(x,17,141.85,142.39,.068,.07,iron);
      lamp(x,140.95,17,iron,brass);
    }
  }
  beam([49,145.12,17],[77,145.12,17],.3,.46,oak);

  // The upper walls end flush with the bridge deck. Mark the blocked
  // courses on either side, leaving the lift and its moving gates alone.
  if (grid.tile(47,8,2)!==31 || grid.tile(49,8,2)!==18) return;
  for (const [row,z] of [[6,13.76],[10,20.24]]) {
    if (Array.from({length:8},(_,i)=>40+i).some(x=>
      grid.anyPassable(x,row) || grid.tile(x,row,1)!==(x===47 ? 3101 : 3089))) continue;
    // The last south cell already drops three blocks into the shaft.
    // Carry the short overhang off the last flat course instead.
    if (row===10) beam([93.75,138.16,z],[95.8,139.26,z],.13,.14,iron);
    for (const x of [80.22,84,88,91.4,row===10 ? 93.75 : 95.78]) {
      post(x,z,138,139.43,.23,.25,iron);
      post(x,z,138,138.16,.38,.38,oak);
      post(x,z,139.36,139.51,.31,.31,brass);
    }
    beam([80,139.29,z],[95.91,139.29,z],.16,.19,oak);
    beam([80,138.66,z],[95.91,138.66,z],.085,.1,iron);
  }
}

function forest(id, scene) {
  if (id===47) {
    islands(scene);
    lavaRoots(scene);
    autumn(scene,[[14,5],[11,12],[3,15],[13,17],[6,19],[7,23,true]]);
    for (const [x,z,w] of [[0,29,1],[3,29,2],[16,28,2],[21,28,1]])
      falls(scene,x,z,w,12,.06);
  }
  if (id===126) {
    falls(scene,39,2,6,6,.1);
    outcrops(scene,[[35,6],[17,7],[26,16],[10,14],[11,15],[12,16],[13,17],[14,18],
      [15,19],[16,20],[17,21],[18,22]]);
    autumn(scene,[[23,9],[30,13,true],[35,19,true],[37,14],[43,19],[45,13],[49,16],[53,13],
      [76,6],[82,8,true],[83,15],[92,15]]);
  }
  if (id===127) {
    autumn(scene,[[12,15,true],[36,15,true]]);
    falls(scene,4,11,3,12,.1);
    // e18 and e20 fall through the *middle* column of their respective
    // channels. Leave both columns open all the way from row 8 to row 19.
    for (const x of [19,21,31,33]) falls(scene,x,11,1,12,.1);
    tracks(scene);
    bank(scene);
  }
  if (id===128) {
    autumn(scene,[[16,10]]);
    goldenTree(scene);
    liftDoor(scene);
  }
  if (id===129) loft(scene);
}

// Small dock lights repeat all along the warehouses. Four folded corner
// strips and a pyramidal cap avoid building a box for every thin upright.
function dockLantern({ face, prepare, quads }) {
  return (x,y,z,metal,glass) => {
    const [l,t,r,b]=metal;
    for (const [dx,dz] of [[1,0],[0,1],[-1,0],[0,-1]]) {
      const at=(d,h,u=0) => [x+dx*d+dz*u,y+h,z+dz*d-dx*u];
      const right=[dz,0,-dx], normal=[dx,0,dz];
      face(at(.2,0),right,[0,1,0],normal,.4,.64,glass,true);
      face(at(.235,-.07),right,[0,1,0],normal,.47,.12,metal);
      face(at(.205,0,.205),right,[0,1,0],normal,.06,.65,metal);
      quads.push(prepare({
        p:[at(.06,.94,-.06),at(.28,.64,-.28),at(.28,.64,.28),at(.06,.94,.06)],
        n:[dx,.73,dz],uv:[[l,t],[l,b],[r,b],[r,t]],atlas:0,detail:true,decal:true,solid:false,both:true,
      }));
    }
    face([x,y-.07,z],[1,0,0],[0,0,1],[0,-1,0],.47,.47,metal);
    face([x,y+.94,z],[1,0,0],[0,0,-1],[0,1,0],.12,.12,metal);
  };
}

// The back and front of a VR stall are copies of the same vertical picture.
// Spread 454 and 462 over rafters, with the scalloped ends of 486 at the drip edge.
function awning({grid, quads, remove, post, beam, face, cutout, lamp, paint}, x, z, count) {
  const left=2*x, right=left+2*count, front=2*z+2;
  for (let i=0; i<count; i++) {
    if (grid.tile(x+i,z-3,2)!==454 || grid.tile(x+i,z-2,2)!==462 ||
      grid.tile(x+i,z-1,2)!==(i===0 || i===count-1 ? 470 : 486)) return;
    if (i && i<count-1 && grid.tile(x+i,z,2)!==(z===54 ? 153 : 0)) return;
    if (z===54 && grid.anyPassable(x+i,z)) return;
  }
  if ([x,x+count-1].some(u => grid.tile(u,z,2)!==478 || grid.anyPassable(u,z))) return;
  const old = quads.filter(q => !q.solid && !q.detail && q.atlas===0 &&
    q.c[0]>left && q.c[0]<right && q.c[2]>front-2 && q.c[2]<front);
  const panel = (u,h) => old.find(q => q.n[2]===1 && Math.abs(q.c[0]-u)<.03 && q.c[1]===h);
  const foot=panel(left+1,1), cloth=panel(left+1,5), trim=panel(left+3,3);
  const fish=z===54 && panel(left+3,1);
  if (!foot || !cloth || !trim || (z===54 && !fish)) return;
  const wood=sample(foot,13,1,19,15), steel=sample(foot,10,26,22,30);
  const white=sample(cloth,22,8,26,25), canvas=sample(cloth,0,1,32,31);
  const boards=paint(115,1,26);
  old.forEach(q => remove.add(q));
  for (let u=left+1; u<right; u+=2) {
    // Both sides use the same stripe order. The underside is visible from
    // the walkable northern stall, between the two corner posts.
    for (const [v,y,d,rise] of [[front+.34,3.8,2.1,1.12],[front-1.76,4.92,2.24,1.7]]) {
      face([u,y,v],[1,0,0],[0,rise,-d],[0,d,rise],2,1,canvas);
      face([u,y-.022,v],[-1,0,0],[0,rise,-d],[0,-d,-rise],2,1,canvas);
    }
    cutout([u,2.94,front+.34],[1,0,0],[0,1,0],[0,0,1],2,.86,sample(trim,0,0,32,15));
    if (z===14 && boards) face([u,0,front-3.96],[1,0,0],[0,1,0],[0,0,1],2,4,boards);
    if (!fish || u===left+1 || u===right-1) continue;
    // Set the trays back from e76/e77 instead of standing the fish across the pickups.
    const [depth,h]=u===107 || u===111 ? [.57,.76] : u<111 ? [.92,1.08] : [.8,1.23];
    const back=front-1.96, lip=back+depth;
    post(u,back+depth/2,0,h,1.97,depth,wood);
    face([u,0,lip+.015],[1,0,0],[0,1,0],[0,0,1],1.96,h+.01,sample(fish));
    face([u,h+.02,lip],[1,0,0],[0,0,-1],[0,1,0],1.93,depth,sample(fish,2,1,30,15));
  }
  beam([left,3.64,front-.3],[right,3.64,front-.3],.22,.25,wood);
  for (const [u,dir] of [[left+1,1],[right-1,-1]]) {
    post(u,front-.45,0,4.07,.33,.33,wood);
    for (const y of [0,.45,2.59,3.31]) post(u,front-.45,y,y+.12,.42,.42,steel);
    beam([u,2.65,front-.45],[u+dir,3.6,front-.45],.17,.16,wood);
    // Seat the brace at the ridge. Follow both pitches of the cloth
    // instead of cutting through the fold with one straight beam.
    const ridge=[u,6.5,front-3.97], fold=[u,4.82,front-1.76];
    beam([u,2.65,front-.45],ridge,.16,.19,wood);
    beam([u,3.72,front+.29],fold,.16,.16,wood);
    beam(fold,ridge,.16,.16,wood);
    lamp(u+dir*1.78,2.64,front-.33,steel,white);
  }
}

// Tie the dockside warehouses to the walk with corbelled eaves. The
// southern cornice stays behind the entire 86/e86 escape (rows 69–78).
function wharf({ grid, paint, beam, post, lamp }) {
  if (grid.tile(9,22,0)!==4402 || grid.tile(60,81,0)!==5458) return;
  const oak=paint(103,1,106,2,1,29,18), tin=paint(121,7,162,2,2,30,25);
  const glass=paint(115,1,26,10,2,21,30);
  if (!oak || !tin || !glass) return;
  for (const [left,right,z] of [[1,29,44],[101,139,162]]) {
    beam([left,4.68,z-2.27],[right,4.68,z-2.27],.3,.33,oak);
    for (let x=left; x<right; x+=2)
      beam([x+1,4.92,z-2.53],[x+1,5.86,z],1.99,.19,tin);
    for (let x=left+1; x<right; x+=6) {
      post(x,z-.13,2.61,5.72,.44,.28,oak);
      beam([x,2.91,z-.16],[x,4.66,z-2.25],.21,.23,oak);
      if (x+3<right) {
        post(x+3,z-2.25,4.02,4.64,.07,.07,tin);
        lamp(x+3,3.14,z-2.25,oak,glass);
      }
    }
  }
}

// The sail over the western lane ends halfway across it. Sling the four
// panels from the existing log walls, leaving the full lane open to e5.
function sail({ grid, paint, quads, remove, beam, post, lamp, cutout }) {
  for (let i=0; i<4; i++) {
    if (grid.tile(27+i,20,2)!==700+i || grid.tile(27+i,21,2)!==708+i) return;
  }
  const oak=paint(54,3,45,3,3,30,17), iron=paint(121,7,162,2,2,30,25);
  const glass=paint(115,1,26,10,2,21,30);
  if (!oak || !iron || !glass || !paint(70,3,45)) return;
  const cloth=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 && q.c[0]>54 && q.c[0]<62 &&
    (q.c[1]===3 || q.c[1]===5) && Math.abs(q.c[2]-45)<.06);
  if (cloth.length!==16) return;
  for (const q of cloth) {
    remove.add(q);
    const [x,y]=q.c, d=q.n[2];
    const lower=y===3, slope=lower ? -.21 : -.06;
    const z=(lower ? 45.54 : 45.12)+d*.012;
    const [l,t,r,b]=sample(q);
    cutout([x,y-.38,z],[d,0,0],[0,1,slope],[0,-slope*d,d],2,2,
      d>0 ? [l,t,r,b] : [r,t,l,b]);
  }
  beam([54,6.11,45],[70,6.11,45],.36,.33,oak);
  for (const [x,dir] of [[54,1],[70,-1]]) {
    post(x+.19*dir,44.86,3.54,6.57,.38,.54,oak);
    beam([x+.14*dir,3.78,44.78],[x+2.35*dir,6.08,44.78],.23,.24,oak);
  }
  for (const x of [62.14,64.37,67.1]) post(x,45,5.83,6.4,.15,.46,iron);
  for (const x of [64.37,67.1]) {
    post(x,45,5.1,5.89,.06,.06,iron);
    lamp(x,4.2,45,iron,glass);
  }
}

// Mark the eastern quay on the approach to 93. Keep the hanging sign at
// (66,43) inside the gate and the entire five-tile transfer strip clear.
function pierGate({ grid, paint, beam, post, lamp }) {
  if (grid.tile(65,42,0)!==5801 || grid.tile(65,48,0)!==4403 || grid.tile(66,43,2)!==815) return;
  const oak=paint(133,3,86,3,3,30,17), tin=paint(121,7,162,2,2,30,25);
  const glass=paint(115,1,26,10,2,21,30);
  if (!oak || !tin || !glass) return;
  beam([130.55,5.91,86],[130.55,5.91,96],.39,.4,oak);
  for (const [z,d] of [[86,1],[96,-1]]) {
    post(130.55,z+.21*d,2.69,6.33,.53,.42,oak);
    beam([130.55,3.18,z+.19*d],[130.55,5.82,z+2.76*d],.27,.28,oak);
    for (const y of [2.83,5.46]) post(130.55,z+.24*d,y,y+.16,.59,.48,tin);
    beam([129.31,5.81,z+.93*d],[130.7,5.81,z+.93*d],.17,.23,oak);
    post(129.43,z+.93*d,4.59,5.81,.08,.08,tin);
    lamp(129.43,3.67,z+.93*d,tin,glass);
  }
}

// The prow behind e25 is encoded as four disconnected rows of upright
// panels. Follow the narrowing footprint of the rails down to the stem.
function prow({ grid, quads, remove, face, post }) {
  for (const [x,z,id] of [[45,36,636],[43,37,642],[42,38,649],[41,39,656],[48,39,663]]) {
    if (grid.tile(x,z,2)!==id || grid.anyPassable(x,z)) return;
  }
  const ship=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[0]>82 && q.c[0]<98 && q.c[2]>74 && q.c[2]<80);
  const front=x=>ship.find(q=>q.n[2]===-1 && q.c[1]===1 && Math.abs(q.c[0]-x)<.02);
  const stem=front(87), side=front(83), deck=front(89);
  if (ship.length!==56 || !stem || !side || !deck) return;
  const brown=sample(stem,0,14,24,21), rail=sample(side,16,2,22,30);
  const oak=sample(deck,1,22,24,30), rim=sample(stem,1,16,6,26);
  ship.forEach(q=>remove.add(q));
  const outline=[[0,72.58],[1.8,73.24],[3.77,74.29],[5.7,76.26],[7.25,78.45],[7.25,79.98]];
  for (const d of [-1,1]) {
    for (let i=1; i<outline.length; i++) {
      const [a,b]=outline[i-1], [c,f]=outline[i];
      const x=90+d*(a+c)/2, z=(b+f)/2;
      const dx=c-a, dz=f-b, len=Math.hypot(dx,dz);
      const right=[-dx,0,-d*dz], normal=[d*dz/len,0,-dx/len];
      const at=(y,s)=>[x+normal[0]*s,y,z+normal[2]*s];
      face(at(0,0),right,[0,1,0],normal,1,3.2,brown);
      face(at(0,-.16),right.map(v=>-v),[0,1,0],normal.map(v=>-v),1,3.2,oak);
      face(at(3.2,.12),right,normal.map(v=>-v),[0,1,0],1,.44,rail);
      for (const [y,h,mat] of [[.31,.19,rim],[2.67,.13,oak],[3.02,.18,rail]]) {
        face(at(y,.07),right,[0,1,0],normal,1,h,mat);
      }
      if (i<outline.length-1) post(90+d*c,f,0,3.24,.34,.34,rim);
    }
  }
  post(90,72.58,0,3.54,.48,.47,rim);
  post(90,72.58,3.54,3.7,.58,.55,rail);
}

// The produce stall is drawn as six upright tiles on both sides. The
// mirrored fruit boxes behind the front panel hide the vendor (e21).
// Use a single low display and pitch both painted cloths over the counter.
function produce({ grid, quads, remove, post, beam, cutout, face }) {
  for (let x=45; x<=48; x++) {
    if (grid.tile(x,53,2)!==200+x-45 || grid.tile(x,50,2)!==180+x-45 ||
        grid.anyPassable(x,53) || !grid.anyPassable(x,54)) return;
  }
  const stall=quads.filter(q => !q.solid && !q.detail && q.atlas===0 &&
    q.c[0]>90 && q.c[0]<98 && q.c[2]>106 && q.c[2]<108);
  const columns=[91,93,95,97].map(x => stall.filter(q => q.n[2]===1 && Math.abs(q.c[0]-x)<.02)
    .sort((a,b)=>a.c[1]-b.c[1]));
  if (stall.length!==60 || !columns.every(c=>c.length===6)) return;
  const oak=sample(columns[0][1],4,1,7,28), plank=sample(columns[1][0],1,12,30,15);
  const light=sample(columns[1][4],2,5,28,30), shade=sample(columns[2][4],4,6,30,28);
  stall.forEach(q=>remove.add(q));
  for (const [i,c] of columns.entries()) {
    const x=91+2*i;
    post(x,107.2,0,.81,2,1.51,plank);
    // Keep the facing pages and the hanging vegetables at the top. Only
    // the shelves at either side extend down to the counter.
    cutout([x,0,107.97],[1,0,0],[0,1,0],[0,0,1],2,1.19,sample(c[0]));
    cutout([x,1.19,107.97],[1,0,0],[0,1,0],[0,0,1],2,i===0 || i===3 ? 1.53 : .42,sample(c[1]));
    cutout([x,2.72,107.97],[1,0,0],[0,1,0],[0,0,1],2,1.46,sample(c[2]));
    if (i===0 || i===3) post(x,107.21,.8,4.19,1.8,1.42,oak);
    else {
      // The vendor looks at the reverse of the garland and the open
      // boxes. Keep the hanging bunches in place when viewed from behind.
      const [l,t,r,b]=sample(c[2]);
      cutout([x,2.72,107.97],[-1,0,0],[0,1,0],[0,0,-1],2,1.46,[r,t,l,b]);
      post(x,107.25,.81,1.17,1.98,1.4,plank);
      face([x,1.18,107.95],[1,0,0],[0,0,-1],[0,1,0],1.97,1.39,sample(c[0],0,0,32,12));
    }
  }
  for (const z of [102.39,107.72]) {
    beam([90,4.19,z],[98,4.19,z],.2,.27,oak);
    post(94,z,4.21,6.83,.21,.23,oak);
    for (const dir of [-1,1]) {
      beam([94+dir*1.89,4.23,z],[94,6.02,z],.15,.17,oak);
      beam([94+dir*3.77,4.29,z],[94,6.74,z],.16,.22,oak);
    }
  }
  for (const dir of [-1,1]) {
    const canvas=dir===1 ? shade : light;
    const x=94+dir*4.22;
    beam([x,4.37,105.15],[94+dir*1.92,5.49,105.15],.11,6.44,canvas);
    beam([94+dir*1.92,5.49,105.15],[94,7.04,105.15],.11,6.44,canvas);
    const eave=94+dir*3.77;
    post(eave,107.85,0,4.41,.2,.26,oak);
    // The rear truss stands on the blocked side cells, outside e21's bay.
    if (!grid.anyPassable(dir<0 ? 45 : 48,51)) {
      post(eave,102.39,0,4.41,.2,.26,oak);
      beam([eave,4.2,102.39],[eave,4.2,107.85],.17,.23,oak);
      for (const [z,d] of [[102.39,1],[107.85,-1]])
        beam([eave,3.21,z],[eave,4.2,z+d*1.1],.15,.17,oak);
    }
  }
  beam([94,7.02,101.89],[94,7.02,108.44],.17,.18,light);
}

// Six tiles form each skiff on 25, 86 and 93. Leave partial boats and
// unrelated stacked art alone.
function skiff({grid, quads, remove, prepare, beam, post}, left, top) {
  for (let z=0;z<2;z++) for (let x=0;x<3;x++)
    if (grid.tile(left+x,top+z,2)!==897+x+8*z || grid.anyPassable(left+x,top+z)) return;
  const X=2*left+3, Z=2*top+2;
  const old=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    Math.abs(q.c[0]-X)<3 && Math.abs(q.c[2]-Z-1)<.06 && Math.abs(q.c[1]-1.81)<.02);
  const plank=old.find(q=>q.c[0]===X && q.n[2]===1);
  if (!plank || old.length!==6 || ![-2,0,2].every(dx=>[-1,1].every(d=>
    old.some(q=>q.c[0]===X+dx && q.n[2]===d)))) return;
  old.forEach(q=>remove.add(q));
  const oak=sample(plank,2,9,13,22), rail=sample(plank,1,1,26,5), keel=sample(plank,5,24,16,28);
  const stations=[[-2.9,.07],[-2,.95],[-1,1.31],[1,1.31],[2.42,1.03],[2.85,.78]];
  const outline=stations.concat(stations.map(([x,d])=>[x,-d]).reverse());
  function band(y0,r0,y1,r1,[l,t,r,b]) {
    const point=([x,d],y,s)=>[X+s*x,y,Z+s*d];
    for (const [i,a] of outline.entries()) {
      const c=outline[(i+1)%outline.length];
      quads.push(prepare({p:[point(a,y1,r1),point(a,y0,r0),point(c,y0,r0),point(c,y1,r1)],
        uv:[[l,t],[l,b],[r,b],[r,t]],n:y0===y1 ? [0,1,0] : [a[1]-c[1],0,c[0]-a[0]],atlas:0,
        solid:false,detail:true,decal:true,both:true,lampGain:1}));
    }
  }
  band(0,.71,.18,.79,keel);
  band(.18,.79,.86,1,oak);
  band(.86,1,1.03,1,rail);
  band(1.03,1,1.03,.94,rail);
  band(1.03,.94,.18,.77,keel);
  for (const [dx,w] of [[-1.5,1.24],[-.5,1.96],[.5,1.96],[1.5,1.64]])
    post(X+dx,Z,.14,.23,.99,w,oak);
  for (const dx of [-1.06,1.06]) beam([X+dx,.72,Z-1.14],[X+dx,.72,Z+1.14],.48,.13,rail);
}

// The crates at the southwest corner mix open barrels with barrels of
// fish. Preserve the three sparkle pictures at e67, e68 and e69.
function barrels(scene) {
  for (let z=78;z<=83;z++) for (let x=0;x<=3;x++) {
    if ((x===3 && z===80) || (x===2 && z===82)) continue;
    const id=scene.grid.tile(x,z,2);
    if (id===926 || id===935) fishTub(scene,x,z,id);
  }
}

// Lay the catch on one octagonal surface, including where two baskets
// stand side by side. Split the UVs at the centre, without repeating them.
function fishTub({grid, quads, remove, prepare, turned}, x, z, id=782) {
  if (grid.tile(x,z,2)!==id || grid.anyPassable(x,z)) return;
  const X=x*2+1, Z=z*2+1;
  const pair=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[0]===X && q.c[1]===1 && Math.abs(q.c[2]-Z)<.06);
  const front=pair.find(q=>q.n[2]===1);
  if (pair.length!==2 || !front || !pair.some(q=>q.n[0]===1 || q.n[2]===-1)) return;
  pair.forEach(q=>remove.add(q));
  const basket=id===782, full=id===935;
  const h=basket ? ((x+z)%2 ? 1.03 : .85) : 1.34+.14*((3*x+z)%3);
  if (basket) {
    const wicker=sample(front,6,23,26,28), rim=sample(front,8,28,21,30);
    turned(X,Z,0,.62,[[h-.15,.83,wicker],[h,.85,rim],[h+.05,.74,wicker]]);
  } else {
    // Include the lower hoop in the stave texture on the packed bank.
    const oak=sample(front,6,17,17,27), hoop=sample(front,11,15,20,17);
    turned(X,Z,0,.7,[[h-.15,.83,oak],[h+.05,.74,hoop]]);
  }
  catchTop(quads,prepare,front,X,h+.05,Z,basket ? 14 : 9,10,basket || full ? 7 : 5);
}

function catchTop(quads,prepare,front,X,y,Z,centre,w,d) {
  const [u,v]=sample(front,16,centre);
  const point=i=>[Math.sin(i*Math.PI/4),Math.cos(i*Math.PI/4)];
  for (let i=0;i<8;i+=2) {
    // Keep the four shared UVs. A lamp crop remaps each wedge to a full rectangle.
    const sector=[point(i),point(i+1),point(i+2),[0,0]];
    quads.push(prepare({p:sector.map(([a,b])=>[X+.74*a,y,Z+.74*b]),
      uv:sector.map(([a,b])=>[u+w*a,v+d*b]),n:[0,1,0],atlas:0,
      solid:false,detail:true,decal:true,both:false}));
  }
}

// Facing e21, the plate and its neighbour are cropped at different
// heights. Restore the crate lid and set the platter on a lower box.
function shellfish({grid, quads, remove, post, face, turned, prepare}) {
  if (grid.tile(46,56,2)!==821 || grid.tile(47,56,2)!==822 ||
      grid.anyPassable(46,56) || grid.anyPassable(47,56)) return;
  const old=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 && q.c[2]===113 &&
    ((q.c[0]===93 && q.c[1]===.4375) || (q.c[0]===95 && q.c[1]===.9375)));
  const crate=old.find(q=>q.n[2]===1 && q.c[0]===93);
  const plate=old.find(q=>q.n[2]===1 && q.c[0]===95);
  if (!crate || !plate || old.length!==4 || ![93,95].every(x=>old.some(q=>q.c[0]===x && q.n[0]===1))) return;
  old.forEach(q=>remove.add(q));
  const wood=sample(crate,3,14,29,23), china=sample(plate,11,8,21,10);
  post(93,113,0,.98,1.88,1.42,wood);
  face([93,.99,113.71],[1,0,0],[0,0,-1],[0,1,0],1.88,1.42,sample(crate,3,1,29,15));
  post(95,113,0,.65,1.83,1.81,wood);
  turned(95,113,.65,.6,[[.8,.89,china],[.84,.74,china]]);
  catchTop(quads,prepare,plate,95,.84,113,18,14,8);
}

function marketRows(scene) {
  skiff(scene,31,16);
  // e81 and the joined escape-route props retain their original art.
  for (const [x,z] of [[5,15],[5,16],[10,18],[40,54],[60,53],[60,54],[64,56]]) fishTub(scene,x,z);
  barrels(scene);
  shellfish(scene);
  for (const [x,z] of [[3,14],[27,13],[32,13],[38,75],[5,81],[10,84]])
    dryingLine(scene,x,z,0);
  awning(scene,50,14,7);
  awning(scene,51,54,9);
  produce(scene);
  wharf(scene);
  sail(scene);
  pierGate(scene);
  prow(scene);
}

// Shared by the street and the sunken freezer aisles. Exclude the
// fourth indoor line at (21,7), which belongs to a solid counter.
function dryingLine({ grid, quads, remove, post, beam, cutout }, x, z, floor) {
  for (let i=0; i<3; i++)
    if (grid.tile(x+i,z,2)!==779+i || grid.tile(x+i,z-1,2)!==771+i || grid.anyPassable(x+i,z)) return;
  const u=x*2+3, v=z*2+1;
  const line=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    Math.abs(q.c[0]-u)<3 && q.c[2]===v && (q.c[1]===floor+3 || q.c[1]===floor+1));
  const art=(dx,y)=>line.find(q=>q.n[2]===1 && q.c[1]===y && q.c[0]===u+dx);
  const fish=[-2,0,2].map(dx=>art(dx,floor+1)), knot=art(-2,floor+3);
  if (line.length!==12 || !fish.every(Boolean) || !knot) return;
  const oak=sample(fish[0],3,1,8,31), cord=sample(knot,3,20,8,24);
  line.forEach(q=>remove.add(q));
  for (const d of [-1,1]) {
    const side=u+d*2.7;
    post(side,v,floor,floor+2.97,.22,.24,oak);
    for (const y of [floor+.12,floor+2.51]) post(side,v,y,y+.15,.29,.31,cord);
    beam([side,floor+2.6,v],[u,floor+2.26,v],.09,.09,cord);
  }
  // Split TileD's seven fish at the transparent columns, then turn the
  // individual sprites on the line so they read along the eastward walk.
  for (const [i,l,r] of [[0,9,21],[0,21,32],[1,1,11],[1,11,21],[1,21,31],[2,0,11],[2,11,23]]) {
    const dx=(i-1)*2+(l+r)/32-1, y=floor+2.26+Math.abs(dx)*.34/2.7;
    const angle=Math.sin((u+v+dx)*3)*.84, a=Math.cos(angle), b=Math.sin(angle);
    const [left,t,right,bottom]=sample(fish[i],l,0,r,21);
    for (const d of [-1,1]) {
      cutout([u+dx,y-1.31,v],[a*d,0,b*d],[0,1,0],[-b*d,0,a*d],(r-l)/16,1.31,
        d>0 ? [left,t,right,bottom] : [right,t,left,bottom]);
    }
  }
}

// The freezer threshold is a real slope. VR drapes the lower half of
// the doorway over it and crosses the lintel on the next cell. Restore
// the picture at the first riser, keeping both original collision planes.
function freezerEntrance({ grid, quads, remove, prepare, beam, post, face }) {
  if (grid.tile(11,5,2)!==375 || grid.tile(11,6,2)!==383 ||
      grid.anyPassable(11,5) || !grid.anyPassable(11,6)) return;
  const at=(y,z)=>quads.filter(q=>q.atlas===0 && q.c[0]===23 && q.c[1]===y && q.c[2]===z);
  const lintel=at(0,11).filter(q=>!q.solid && !q.detail);
  const front=lintel.find(q=>q.n[2]===1);
  const lower=at(-3,13).find(q=>q.ramp);
  const stair=at(-1,11).find(q=>q.ramp);
  if (!lower || !stair || !front || lintel.length!==2 || !lintel.some(q=>q.n[0]===1)) return;
  lintel.forEach(q=>remove.add(q));
  remove.add(lower);
  quads.push(prepare({...lower,uv:stair.uv}));
  for (const [source,y] of [[lower,-3],[front,-1]]) {
    quads.push(prepare({p:[[22,y+2,13],[22,y,13],[24,y,13],[24,y+2,13]],
      n:[0,0,1],uv:source.uv,atlas:0,solid:false,detail:true,decal:true,both:false}));
  }
  const oak=sample(front,1,7,30,11);
  for (const x of [22.05,23.95]) post(x,13.09,-3,.68,.13,.2,oak);
  beam([22,.65,13.1],[24,.65,13.1],.17,.23,oak);

  // The ten low courses stop at y=1, three blocks below Billingsgate's
  // north wall and truss feet. Close the slit behind the doorway and
  // over the drying racks without bringing the wall into the aisle.
  for (let x=11;x<=20;x++) {
    if (grid.tile(x,4,0)!==6257 || grid.tile(x,6,0)!==6616) return;
  }
  const brick=sample(stair);
  for (let x=23;x<42;x+=2) {
    for (const y of [.96,2.5])
      face([x,y,12.76],[1,0,0],[0,1,0],[0,0,1],2,1.54,brick);
  }
  // At the west end the neighbouring course steps back to Z=12
  // above Y=2. Return the brick skin to that face, visible from e4.
  face([22,2,12.38],[0,0,1],[0,1,0],[-1,0,0],.76,2,brick);
  beam([22,3.94,12.52],[42,3.94,12.52],.22,.62,oak);
  beam([22,.88,12.89],[24,.88,12.89],.36,.3,oak);
}

// Behind the market the ice lies two stories below the landing. The five
// roofs of TileD line the north wall. Keep the signs and counters underneath
// and span only the repeated upper courses of the stalls.
function iceRow({ grid, paint, beam, post, lamp, quads, prepare }) {
  const oak=paint(59,-1,20,11,22,18,31), iron=paint(61,-3,20,11,1,17,5);
  const frosted=paint(69,1,20,1,1,14,27);
  if (!oak || !iron || !frosted) return;
  for (const [x,tile,cloth] of [
    [25,940,paint(53,-1,18,2,1,31,16)], [29,964,paint(61,5,18,3,1,26,26)],
    [33,960,frosted], [37,992,paint(77,1,20,1,1,24,24)], [41,936,paint(85,-1,18,2,1,30,17)],
  ]) {
    if (!cloth || grid.tile(x,6,2)!==tile) continue;
    const low=x===25 || x===41;
    const z=low ? 20 : 22, y=low ? -.47 : -.14;
    // The upper wall ends at z-4, leaving daylight behind the roof.
    // Seat each run on a ledger and carry its exposed edges down to the eave.
    const ridge=low ? 4.12 : 6.12;
    beam([2*x,ridge-.16,z-3.8],[2*x+8,ridge-.16,z-3.8],.4,.74,oak);
    if (low) {
      const edge=2*x+(x===25 ? .08 : 7.92);
      beam([edge,y,z],[edge,ridge,z-3.54],.16,.19,oak);
    }
    for (let u=2*x+1; u<2*x+8; u+=2) {
      beam([u,y,z],[u,ridge,z-3.54],2,.12,cloth);
      beam([u,y-.46,z-.04],[u,y,z],2,.09,cloth);
    }
    beam([2*x,y-.08,z-.19],[2*x+8,y-.08,z-.19],.22,.25,oak);
    for (const u of [2*x+.23,2*x+7.77]) {
      beam([u,y-.05,z-.21],[u,.68,z-2.06],.14,.16,oak);
      post(u,z-.18,y-.47,y+.27,.31,.32,iron);
    }
    // Cover the duplicated fish and sacks on the exposed gable ends.
    if (x===29 || x===37) {
      const sign=x===29 ? -1 : 1, u=2*x+4+sign*4.04;
      const [l,t,r,b]=cloth;
      quads.push(prepare({p:[[u,6.12,z-3.54],[u,-.28,z-3.54],[u,-.28,z],[u,y,z]],
        n:[sign,0,0],uv:[[l,t],[l,b],[r,b],[r,b-1]],atlas:0,detail:true,decal:true,solid:false,both:true}));
      beam([u,y,z],[u,6.12,z-3.54],.15,.16,oak);
    }
    // The full length of row 10 must stay clear for e21.
    // The lantern cap is behind the lip. Hang it from the sloping roof.
    post(2*x+5,z-.44,y+.07,y+(ridge-y)*.44/3.54,.085,.085,iron);
    lamp(2*x+5,y-.83,z-.44,iron,frosted);
  }
}

// The north brickwork stops at Y=1. Billingsgate.freezer starts its
// bulkhead at Y=4, leaving sky visible above the hooks from the ice.
// Carry the same brick courses up at Z=18, behind the recessed return.
function freezerWall({grid, quads, face}) {
  for (let x=7;x<=33;x++)
    if (grid.tile(x,8,0)!==(x<18 ? 6616 : x===18 ? 6611 : 6610) || grid.anyPassable(x,8)) return;
  const brick=quads.find(q=>q.solid && q.atlas===0 && q.n[2]===1 &&
    q.c[0]===21 && q.c[2]===18 && q.c[1]===-1);
  if (!brick) return;
  for (let x=15;x<68;x+=2) {
    face([x,1,18],[1,0,0],[0,1,0],[0,0,1],2,1,sample(brick,0,0,32,16));
    face([x,2,18],[1,0,0],[0,1,0],[0,0,1],2,2,sample(brick));
  }
}

function coldStore(scene) {
  const { grid, quads, remove, post, beam, cutout, paint, lamp }=scene;
  if (grid.tile(8,15,2)!==799 || grid.tile(16,9,2)!==814) return;
  freezerWall(scene);
  const ice=paint(17,-4,29,2,4,19,20);
  const rack=quads.find(q => !q.solid && !q.detail && q.c[0]===17 && q.c[2]===31 && q.c[1]<-2);
  if (!ice || !rack) return;
  const timber=sample(rack,4,1,12,22), steel=sample(rack,3,24,13,28);
  for (const z of [9,12,15]) for (const x of [8,10,12,14,16]) {
    const t=grid.tile(x,z,2);
    if (![798,799,814,815].includes(t) || grid.tile(x,z-1,2)!==t-8 || grid.anyPassable(x,z)) continue;
    const X=x*2+1, Z=z*2+1;
    const old=quads.filter(q => !q.solid && !q.detail && q.atlas===0 && q.c[0]===X && q.c[2]===Z);
    const [foot,arm]=old.filter(q => q.n[2]===1).sort((a,b) => a.c[1]-b.c[1]);
    if (!foot || !arm || old.length!==4) continue;
    old.forEach(q => remove.add(q));
    // Sink each timber foot as far into the ice as its original quad.
    // This also preserves the minimum Y used to build the foundation.
    post(X-.52,Z,foot.c[1]-1,-.48,.53,.49,timber);
    for (const y of [-3.96,-1.23]) post(X-.52,Z,y,y+.17,.61,.58,steel);
    beam([X-.93,-.53,Z],[X+.98,-.53,Z],.38,.55,timber);
    beam([X-.57,-1.85,Z],[X+.27,-.55,Z],.19,.25,timber);
    // Retain the painted hook and its contents on both sides, down to
    // the join between the two tiles. Leave the unladen hooks bare.
    const yaw=z===15 ? .58 : z===9 ? -.47 : .2;
    for (const sign of [-1,1]) {
      const u=Math.cos(yaw)*sign, v=Math.sin(yaw)*sign;
      const base=[X+.46+v*.025,-2,Z+u*.025];
      cutout(base,[u,0,-v],[0,1,0],[v,0,u],1.07,1.3,sample(arm,15,11,32,32));
      if (t!==815) cutout([base[0],-4,base[2]],[u,0,-v],[0,1,0],[v,0,u],1.07,2,
        sample(foot,15,0,32,32));
    }
  }
  // Cold pipes follow the brick wall from the stairs, then cross the
  // back aisle. Neither path intrudes into the moving event at (12,11).
  for (const x of [14.2,15.8]) beam([x,-.74,30],[x,-.74,39.88],.24,.24,steel);
  for (const z of [38.5,35,31]) {
    beam([14,-.76,z],[16,-.76,z],.17,.23,steel);
    post(15,z,-.92,-.65,.86,.61,ice);
  }
  for (const z of [20.4,23.3]) beam([35,.47,z],[68,.47,z],.29,.29,steel);
  for (const x of [15,22,30,37,44,51,58,65]) {
    beam([x,.44,18],[x,.44,24],.28,.27,steel);
    post(x,21.8,-.25,.55,.09,.09,steel);
    lamp(x,-1.15,21.8,steel,ice);
  }
}

// The converter stands the entire column of cannons on end, then copies
// that 18-block stack along the hull. Read the five gunports from the map.
function gunwale({ grid, quads, remove, beam, post, lamp, paint, face }) {
  const guns=[];
  for (let z=3; z<=19; z++) {
    if (grid.anyPassable(16,z)) return;
    if (grid.tile(16,z,2)===695) guns.push(z*2+1);
  }
  if (guns.length!==5 || grid.tile(16,19,2)!==733) return;
  const stacked=quads.filter(q => !q.solid && !q.detail && q.atlas===0 &&
    q.c[0]>32 && q.c[0]<34 && q.c[2]>6 && q.c[2]<40);
  const hull=stacked.find(q => q.c[1]===1 && q.c[2]===39);
  const port=stacked.find(q => q.c[1]===3 && q.c[2]===19);
  const deck=paint(31,0,19,1,1,28,30), light=paint(31,0,19,4,2,8,23);
  if (!hull || !port || !deck || !stacked.some(q => q.c[1]===17)) return;
  const oak=sample(port,1,1,7,9), rim=sample(hull,1,5,6,13);
  const steel=sample(port,4,13,16,19), iron=sample(port,3,17,16,20);
  stacked.forEach(q => remove.add(q));
  for (let z=7; z<=39; z+=2) {
    const gun=guns.includes(z);
    const h=z<11 ? (11-z)*.49 : z===39 ? .88 : 0;
    post(32.8,z,0,1.3+h,1.48,2,oak);
    if (!gun) post(32.8,z,1.3+h,2.1+h,1.42,2,deck);
    post(32.8,z,2.1+h,2.38+h,1.59,2,rim);
    if (!gun) continue;
    for (const side of [-1,1]) {
      post(32.8,z+side*.78,1.3,2.1,1.42,.44,deck);
      post(33.58,z+side*.86,.11,2.29,.21,.23,oak);
    }
    beam([32.1,1.72,z],[33.97,1.72,z],.46,.51,steel);
    for (const x of [33.37,33.85]) post(x,z,1.43,2.01,.14,.6,iron);
    post(33.97,z,1.55,1.89,.044,.33,iron);
  }
  for (const y of [.24,1.19,2.2]) beam([33.6,y,10],[33.6,y,38],.16,.16,rim);
  for (const z of [7,15,25,35,39]) {
    const h=z===7 ? 5.2 : z===39 ? 4.12 : 3.25;
    post(32.9,z,2.26,h,.24,.25,oak);
    if (z===7 || z===39) lamp(32.9,h,z,iron,light);
  }
  for (const [a,b,y,u] of [[7,15,5.07,3.15],[15,35,3.15,3.15],[35,39,3.15,4.02]])
    beam([32.9,y,a],[32.9,u,b],.12,.12,deck);

  // The revealed cabin flank otherwise shows the same bow nine times.
  // Keep the solid wall, including the low doors into the deck.
  const planks=paint(37,10,1), shutter=paint(71,10,3,1,1,31,16);
  if (!planks || !shutter || grid.tile(13,9,2)!==546) return;
  for (let z=17; z<34; z+=2) {
    face([28.1,3.98,z],[0,0,-1],[0,1,0],[1,0,0],2,4.02,planks);
    if (z%4===1) face([28.25,4.6,z],[0,0,-1],[0,1,0],[1,0,0],1.89,1.83,shutter);
    else post(28.22,z,3.88,8.35,.24,.31,oak);
  }
  for (const y of [4,6.51,8]) beam([28.21,y,16],[28.21,y,34],.56,.18,rim);
}

// The two sets of nailed planks lie along the quay. The stacked
// projection showed six-block crosses at their ends and empty blocked
// space behind them. Keep the shadow at (17,26) on the open path.
function gangplank({grid, quads, remove, post, face}, x, z, height) {
  for (let i=0;i<3;i++)
    if (grid.tile(x,z-i,2)!==575-8*i || grid.anyPassable(x,z-i)) return;
  const X=2*x+1, Z=2*z+1;
  const old=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 && q.c[0]===X &&
    q.c[2]===Z && [1,3,5].includes(q.c[1]));
  const art=[1,3,5].map(y=>old.find(q=>q.n[2]===1 && q.c[1]===y));
  if (old.length!==6 || !art.every(Boolean)) return;
  old.forEach(q=>remove.add(q));
  const edge=sample(art[1],1,2,6,30);
  for (const v of [Z+.48,Z-4.48]) post(X,v,0,height-.15,1.56,.35,edge);
  post(X,Z-2,height-.16,height,1.95,5.98,edge);
  for (const [i,q] of art.entries())
    face([X,height+.01,Z+1-2*i],[1,0,0],[0,0,-1],[0,1,0],1.96,2,sample(q));
}

function quay(scene) {
  const { grid, paint, beam, post, lamp }=scene;
  gunwale(scene);
  gangplank(scene,17,25,.89);
  gangplank(scene,18,26,.57);
  for (const [x,z] of [[19,23],[31,10],[33,8]]) skiff(scene,x,z);
  if (grid.tile(26,27,0)!==4406 || !grid.anyPassable(27,27)) return;
  const beamWood=paint(31,0,19,4,5,21,23), iron=paint(54,1,61,1,1,28,6);
  const glass=paint(31,0,19,6,3,9,30);
  if (!beamWood || !iron) return;
  // Keep the entire view north from e19 clear, including the camera pan.
  for (const z of [54.24,59,64,69.75]) {
    beam([54,3.85,z],[56,3.85,z],.27,.32,beamWood);
    for (const side of [-1,1]) {
      const x=55+side*.92;
      post(x,z,2.67,4,.15,.29,beamWood);
      beam([x,2.79,z],[x-side*.7,3.8,z],.19,.18,beamWood);
      post(x,z,2.83,2.94,.18,.33,iron);
    }
  }
  for (const x of [53.2,56.8]) {
    post(x,54,3.25,4.05,.32,.61,beamWood);
    beam([x,4.05,52.53],[x,4.05,54.32],.21,.17,beamWood);
    lamp(x,3.13,52.86,iron,glass);
  }
}

function storehouse(scene) {
  const { grid, quads, remove, turned, beam, paint }=scene;
  if (grid.tile(8,9,2)!==858 || grid.tile(9,9,2)!==859 || grid.tile(12,9,2)!==875 ||
    [8,9,12].some(x => grid.anyPassable(x,9))) return;
  const stacks=quads.filter(q => !q.solid && !q.detail && q.atlas===0 &&
    q.c[2]>18 && q.c[2]<20 && ((q.c[0]>16 && q.c[0]<20) || (q.c[0]>24 && q.c[0]<26)));
  const stave=stacks.find(q => Math.abs(q.c[0]-17)<.02 && q.c[1]===-3 && q.n[2]===1);
  const wall=paint(21,-3,18,2,1,29,30);
  if (!stave || !wall || stacks.length!==18) return;
  const oak=sample(stave,6,16,19,21), hoop=sample(stave,5,21,24,24);
  const top=sample(stave,10,6,18,11);
  stacks.forEach(q => remove.add(q));
  // The upper cask rests on the other two. Preserve e6 and the original
  // open box immediately beside it on the right.
  for (const [x,y,z] of [[17.1,-4,19],[18.9,-4,19],[18,-2.36,18.94],[25,-4,18.98]]) {
    turned(x,z,y,.71,[[y+.14,.77,hoop],[y+.74,.88,oak],[y+.89,.88,hoop],
      [y+1.53,.76,oak],[y+1.64,.77,hoop]],top);
  }
  const lantern=dockLantern(scene);
  for (const x of [15.43,26.57]) {
    beam([x,.32,18],[x,.32,32],.36,.42,wall);
    for (const z of [21.72,29.3]) lantern(x,-.77,z,hoop,top);
  }
  for (const z of [18.3,25.5,31.7]) {
    beam([12,.51,z],[30,.51,z],.41,.4,oak);
    for (const [x,d] of [[12,1],[30,-1]]) {
      beam([x,-1.23,z],[x+2*d,.44,z],.27,.28,wall);
      beam([x,-1.21,z],[x,.55,z],.48,.37,oak);
    }
  }
}

// At 96/e15 the VR stack turns the last floor grate upright, blocking
// the view of the pickup and leaving nothing to stand on after self A.
// Lay that same tile flat against the neighbouring run of 533.
function galleryFloor({ grid, quads, remove, prepare }) {
  if (grid.tile(42,32,2)!==517 || grid.tile(42,33,2)!==525 || grid.tile(42,34,2)!==533 ||
      !grid.anyPassable(42,33)) return;
  const floorAt=z=>quads.some(q=>q.solid && q.n[1]===1 && q.c[0]===85 && q.c[1]===0 && q.c[2]===z);
  if (!floorAt(69) || floorAt(67)) return;
  const grate=quads.find(q=>!q.solid && !q.detail && q.atlas===0 && q.n[2]===1 &&
    q.c[0]===85 && q.c[1]===1 && q.c[2]===68);
  if (!grate) return;
  remove.add(grate);
  quads.push(prepare({ p:grate.p.map(([x,y,z])=>[x,0,z-y]), n:[0,1,0],
    uv:grate.uv, atlas:0, solid:true, both:false }));
}

// The two open galleries share tile 517. VR repeats its upper half as a
// second handrail, leaving a gap below every bar. Extend the bars, add
// a projecting rail and brace the span at the original wall piers.
function gallery(id,{ grid, paint, beam, post, face }) {
  const long=id===103;
  const [x,z,count]=long ? [24,20,57] : [0,14,38];
  if (grid.tile(x+4,z,2)!==517 || grid.tile(x+4,z+1,2)!==525) return;
  const sampleX=long ? 97 : 9, wall=2*z+2;
  const rail=paint(sampleX,1,wall,3,8,27,11), bars=paint(sampleX,1,wall,0,13,32,31);
  const iron=paint(sampleX,1,wall,4,13,6,24);
  if (!rail || !bars || !iron) return;
  const start=2*x+.07, end=2*(x+count)-.07;
  for (let i=x; i<x+count; i++)
    if (grid.tile(i,z,2)===517) face([2*i+1,1.35,wall+.017],[1,0,0],[0,1,0],[0,0,1],2,1.62,bars);
  // Keep the handrails and the lintel in the chunk of each span too.
  for (let a=2*x; a<end; a+=16) {
    const l=Math.max(a,start), r=Math.min(a+16,end);
    for (const y of [.15,1.38,3.39]) beam([l,y,wall],[r,y,wall],.135,.19,rail);
    if (long) beam([l,4.14,wall+5.88],[r,4.14,wall+5.88],.37,.46,iron);
  }
  for (let u=start+.4; u<end; u+=8) {
    post(u,wall,.01,4.22,.39,.2,iron);
    for (const h of [1.32,3.31]) post(u,wall,h,h+.21,.47,.21,rail);
    const depth=long ? 5.94 : 6.1;
    beam([u,4,wall],[u,4.42,wall+depth],.26,.31,rail);
    beam([u,2.77,wall],[u,4.13,wall+1.7],.2,.23,iron);
    // At both stair mouths on 103 the south wall stops. A diagonal
    // hanging from the lintel there has no pier to bear against.
    if (!long || [549,558].includes(grid.tile(Math.floor(u/2),z+4,2)))
      beam([u,2.77,wall+(long ? 6.08 : depth)],[u,4.27,wall+depth-1.6],.2,.23,iron);
    if (long) continue;
    post(u,wall+depth,3.91,7,.38,.38,iron);
  }
  // The second entrance of 96 is an isolated one-tile-wide return to 102.
  if (!long && grid.tile(42,38,2)===533) {
    for (const u of [84.07,85.93]) beam([u,3.46,66],[u,3.46,79.8],.14,.19,rail);
    for (const d of [66.21,70,74,78.6]) {
      beam([84,3.63,d],[86,3.63,d],.17,.23,iron);
      for (const dx of [-1,1]) beam([85+dx,2.66,d],[85+dx*.32,3.6,d],.16,.19,rail);
    }
  }
}

// Continue the rusted pipes painted into the slaughterhouse walls. A large
// supply, a thin return and a sequence of bolted hangers below the ceiling.
// The third (slimmer) rail carries S hooks above the lifting bays.
function pipework({ beam, post, face }, [copper,iron,valve,glass], axis, from, to, wall, span, hoist=false) {
  const across=axis==='x';
  const at=(s,y,d) => across ? [s,y,wall+d] : [wall+d,y,s];
  const box=(s,y,d,w,h,b,m) => {
    const [x,,z]=at(s,y,d);
    post(x,z,y-h/2,y+h/2,across ? w : b,across ? b : w,m);
  };
  const rod=(a,b,r,m) => beam(at(...a),at(...b),r,r,m);
  const supply=.31, small=span-.27, middle=span/2;
  for (const [d,r] of [[supply,.39],[small,.21]])
    rod([from,3.3,d],[to,3.3,d],r,copper);
  if (hoist) rod([from,3.25,middle],[to,3.25,middle],.15,iron);
  const n=Math.max(2,Math.round((to-from)/6.7));
  for (let i=0; i<=n; i++) {
    const s=from+.33+i*(to-from-.66)/n;
    rod([s,3.59,0],[s,3.59,span],.14,iron);
    box(s,3.3,supply,.24,.53,.52,iron);
    box(s,3.3,small,.14,.33,.32,iron);
    if (i%3===0) {
      box(s,2.96,supply,.12,.32,.12,iron);
      box(s,2.8,supply,.49,.09,.49,valve);
      box(s,2.77,supply,.12,.18,.12,iron);
    }
    if (hoist && i>0 && i<n) {
      box(s,3.32,middle,.26,.54,.27,copper);
      rod([s,3.15,middle],[s,2.69,middle],.068,iron);
      rod([s,2.69,middle],[s+.13,2.56,middle],.075,iron);
      rod([s+.13,2.56,middle],[s+.31,2.61,middle],.07,iron);
      rod([s+.31,2.61,middle],[s+.35,2.79,middle],.067,iron);
    } else if (i%2===1 || n===2) {
      box(s,3.4,middle,1.34,.14,.5,iron);
      const length=sign => across ? [sign,0,0] : [0,0,-sign];
      face(at(s,3.21,middle-.19),length(1),across?[0,0,1]:[1,0,0],[0,-1,0],1.22,.38,glass,true);
      for (const sign of [-1,1]) {
        face(at(s,3.21,middle+sign*.19),length(sign),[0,1,0],across?[0,0,sign]:[sign,0,0],1.22,.125,glass,true);
        box(s+sign*.6,3.29,middle,.11,.24,.48,iron);
      }
      for (const a of [-.35,0,.35]) box(s+a,3.2,middle,.047,.05,.42,iron);
    }
  }
}

// The three transfers to 103 end against a plain rust wall. Set a
// lit steel portal against that wall, behind the centres of e7–9.
function galleryExit({grid,post,beam,face},[copper,iron,valve,glass]) {
  for (let x=26;x<=28;x++)
    if (grid.tile(x,16,0)!==6161 || grid.tile(x,17,0)!==1609+x-26 ||
        !grid.anyPassable(x,17)) return;
  for (const side of [-1,1]) {
    const x=55+side*2.83;
    post(x,34.17,0,3.8,.33,.32,iron);
    post(x,34.21,0,.35,.34,.39,copper);
    beam([x,2.52,34.22],[55+side*1.94,3.58,34.22],.22,.28,copper);
    for (const y of [.65,2.42]) post(x,34.2,y,y+.15,.34,.39,valve);
  }
  beam([52,3.71,34.19],[58,3.71,34.19],.41,.36,iron);
  // A pair of narrow, recessed leaves with a centre seam and kick plates.
  for (const side of [-1,1]) {
    const x=55+side*1.33;
    face([x,0,34.025],[1,0,0],[0,1,0],[0,0,1],2.63,3.52,iron);
    beam([x-1.29,.29,34.06],[x+1.29,.29,34.06],.34,.06,copper);
    post(55+side*.19,34.1,1.3,1.97,.1,.14,valve);
  }
  post(55,34.39,3.34,3.78,1.87,.26,copper);
  face([55,3.42,34.53],[1,0,0],[0,1,0],[0,0,1],1.61,.26,glass,true);
}

function works(id, scene) {
  const { grid, paint, beam, turned }=scene;
  const parts=id===30 ? [
    paint(19,3,32,13,1,19,14),paint(33,3,32,9,8,21,14),
    paint(31,3,32,11,6,21,16),paint(61,4,13,10,25,15,29),
  ] : id===95 ? [
    paint(15,3,50,12,6,21,13),paint(11,3,50,12,7,23,14),
    paint(13,3,50,11,6,21,16),paint(31,3,20,10,21,15,29),
  ] : id===102 ? [
    paint(31,3,20,18,6,29,12),paint(35,3,20,6,7,17,14),
    paint(33,3,20,11,6,21,16),paint(63,3,64,10,21,15,29),
  ] : [
    paint(47,3,54,13,1,19,12),paint(35,3,54,13,7,22,14),
    paint(47,3,54,11,12,21,23),paint(33,4,29,25,17,30,25),
  ];
  if (parts.some(m => !m)) return;
  const run=(...args) => pipework(scene,parts,...args);
  if (id===30 && grid.tile(5,8,0)===1620) {
    run('z',12.22,32,10,4);
    run('x',10,55.8,32,4);
    run('x',62,86,33.02,4.27,true);
    // The black kiln occupies (37..41,14), sunk into the north wall.
    // Add a riveted dome and a return around its original painted front.
    const soot=paint(79,1,30,4,6,21,25);
    if (!soot || [37,38,39,40,41].some(x => grid.anyPassable(x,14))) return;
    const [copper,iron]=parts;
    turned(79,28.25,2.49,1.39,[[2.52,4.39,iron],[2.89,4.56,copper],
      [3.19,4.55,iron],[4.63,3.69,soot]],soot);
    for (const x of [74.31,83.69]) {
      beam([x,3.1,29],[x,3.1,33.3],.38,.38,copper);
      beam([x,3.1,33.3],[x+(x<79?1:-1),3.1,33.3],.39,.38,iron);
    }
  }
  if (id===95 && grid.tile(3,3,0)===1538) {
    galleryExit(scene,parts);
    run('z',.61,14.4,6,4);
    run('x',8.25,41.96,22,4,true);
    run('x',11,76.68,50,4);
  }
  if (id===102 && grid.tile(6,11,0)===1538) {
    run('x',10.3,57.7,20,4);
    run('z',24.25,52.4,52,6,true);
    run('z',42.33,55.64,32,6);
  }
  if (id===105 && grid.tile(29,22,0)===1540) {
    // e14 walks out behind e17. No pendant is below the lintel here.
    run('x',30.54,57.88,54,2);
    run('z',42.1,55.79,58,2);
    run('x',42.1,64,34,4,true);
  }
}

// Shared footprint, different entrances and back walls. 133 is enclosed
// by trunks. The middle of 311 opens onto the horizon behind the boss.
function dens(id,scene) {
  const { paint, beam, turned }=scene;
  outcrops(scene,[[9,14],[19,14],[10,17],[18,17]]);
  if (id===311) {
    falls(scene,7,4,3,11,.14);
    falls(scene,19,4,3,11,.14);
    falls(scene,10,1,9,1.14,.11);
    return;
  }
  for (const x of [7,20]) falls(scene,x,9,2,12,.06);
  const bark=paint(23,1,20,5,4,21,28), leaves=paint(23,5,20,1,9,28,30);
  const shade=paint(23,3,20,1,2,30,18);
  if (!bark || !leaves || !shade) return;
  for (const [x,y,r] of [[19,6,2.38],[23.1,5,2.73],[28.5,6.6,3.54],[34,5.5,2.59],[38.1,6.21,2.47]]) {
    // The snowman on row 10 and the creature at x=14 both stand clear.
    beam([x,2.7,19.77],[x,y+.2,21.42],.61,.58,bark);
    for (const side of [-1,1])
      beam([x,y-1.6,20.61],[x+side*1.73,y+.55,20.61],.36,.41,bark);
    turned(x,20.52,y-1.07,.08,[[y-.75,.65*r,shade],[y+.49,r,shade],[y+1.84,.85*r,leaves],
      [y+2.7,.43*r,leaves]],shade);
  }
}

function lavaGap(scene) {
  const { grid, quads, remove, paint, beam, turned }=scene;
  if (grid.tile(18,11,2)!==314 || grid.tile(25,11,2)!==312) return;
  // The six lava cells below the crossing are not the route to e2. Keep
  // even the crest below eye level and leave the chest's whole row free.
  falls(scene,19,11,6,.83,.03);
  for (const x of [14,25]) {
    const old=quads.filter(q => !q.solid && !q.detail && q.atlas===0 &&
      q.c[2]>22 && q.c[2]<24 && q.c[0]>2*x && q.c[0]<2*x+10);
    if (old.length!==12 || Array.from({length:5},(_,i) => grid.anyPassable(x+i,11)).some(Boolean)) continue;
    const rock=sample(old.find(q => q.c[0]===2*x+5) ?? old[0],3,1,29,25);
    old.forEach(q => remove.add(q));
    for (let i=x; i<x+5; i++) {
      const h=.71+(i%3)*.14;
      turned(2*i+1,23,0,.99,[[h-.26,.91,rock],[h,.65,rock]],rock);
    }
  }
  const bark=paint(35,3,20,7,3,20,24), leaves=paint(35,5,20,1,4,26,20);
  if (!bark || !leaves) return;
  for (const [x,d] of [[35,1],[52.4,-1]]) {
    beam([x,2.81,19.7],[x,4.14,21.33],.46,.39,bark);
    beam([x,4.14,21.33],[x+d*2.6,4.98,21.33],.39,.4,bark);
    turned(x+1.47*d,21.1,3.83,.08,[[4.81,2.57,leaves],[6.5,1.82,leaves]],leaves);
  }
}

// Match the seven wall hooks to their common rail. The centre is left
// open for e11, including its whole approach between the wandering events.
function washroom({ grid, paint, beam, post, turned, face }) {
  if (grid.tile(12,15,2)!==369 || grid.tile(12,18,0)!==3248) return;
  const tile=paint(21,3,32,1,2,28,21), steel=paint(17,1,32,4,9,13,14);
  const enamel=paint(17,3,32,9,23,23,30);
  if (!tile || !steel || !enamel) return;
  beam([18.2,3.07,32.13],[33.84,3.07,32.13],.17,.22,steel);
  for (const x of [19,21,23,27,29,31,33]) {
    post(x,32.14,2.53,3.15,.095,.134,steel);
    post(x,32.14,2.87,3.2,.27,.25,tile);
  }
  // From the doorway a lamp directly above the central hook would
  // silhouette against e11. Frame it with two lamps over the side aisles.
  for (const x of [20,30]) {
    beam([x,3.68,32],[x,3.68,39.75],.32,.26,tile);
    turned(x,35,3.06,.53,[[3.47,.24,steel],[3.77,.16,tile]],tile);
    face([x,3.065,34.64],[1,0,0],[0,0,1],[0,-1,0],.72,.72,enamel,true);
  }
}

const sizes = new Map([[47,[23,50]],[126,[110,26]],[127,[42,29]],[128,[28,20]],
  [129,[80,100]],[86,[70,88]],[91,[55,20]],[92,[40,20]],[93,[45,55]],
  [30,[70,30]],[95,[50,32]],[105,[40,34]],[133,[30,25]],[182,[30,25]],[311,[30,25]],
  [94,[20,20]],[96,[55,40]],[102,[35,40]],[103,[100,30]],[106,[25,23]]]);

export function market(mapId, grid, quads, picture, prepare) {
  if (mapId===25) {
    quads=sewerMarket(mapId,grid,quads,picture,prepare);
    if (grid.w!==30 || grid.h!==30 || grid.tile(13,13,2)!==303 || grid.tile(13,14,2)!==889) return quads;
    const remove=new Set();
    const scene={grid,quads,prepare,remove,...workshop(quads,picture,prepare)};
    skiff(scene,19,20);
    skiff(scene,21,3);
    // Keep the sparkle at e25 (24,23) untouched.
    for (const [x,z] of [[19,28],[20,22],[21,22],[21,23],[21,19],[26,10],[27,10]]) fishTub(scene,x,z);
    return quads.filter(q=>!remove.has(q));
  }
  const size = sizes.get(mapId);
  if (!size || grid.w!==size[0] || grid.h!==size[1]) return quads;
  const remove = new Set();
  const scene = { grid, quads, prepare, remove, ...workshop(quads,picture,prepare) };
  if ([86,91,92,93].includes(mapId)) scene.lamp=dockLantern(scene);
  if (mapId===86) marketRows(scene);
  else if (mapId===91) {
    freezerEntrance(scene);
    iceRow(scene);
    for (const [x,z] of [[17,7],[17,9],[21,9]]) dryingLine(scene,x,z,-4);
  }
  else if (mapId===92) coldStore(scene);
  else if (mapId===93) quay(scene);
  else if (mapId===94) storehouse(scene);
  else if (mapId===96 || mapId===103) {
    if (mapId===96) galleryFloor(scene);
    gallery(mapId,scene);
  }
  else if (mapId===106) washroom(scene);
  else if ([30,95,102,105].includes(mapId)) works(mapId,scene);
  else if (mapId===133 || mapId===311) dens(mapId,scene);
  else if (mapId===182) lavaGap(scene);
  else forest(mapId,scene);
  return remove.size ? quads.filter(q => !remove.has(q)) : quads;
}
