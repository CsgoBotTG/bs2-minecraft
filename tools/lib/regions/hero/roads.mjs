import { sample, workshop } from '../../workshop.mjs';

export function roads(id, grid, quads, picture, prepare) {
  if (id === 333 && grid.map.tileset_id === 122 && grid.w === 45 && grid.h === 25)
    return crossroads(grid,quads,workshop(quads,picture,prepare));
  if (id === 334 && grid.map.tileset_id === 122 && grid.w === 25 && grid.h === 40)
    return camp(grid,quads,workshop(quads,picture,prepare));
  if (id === 335 && grid.map.tileset_id === 122 && grid.w === 35 && grid.h === 30)
    return village(grid,quads,workshop(quads,picture,prepare));
  if (id === 337 && grid.map.tileset_id === 125 && grid.w === 24 && grid.h === 20)
    return iceArch(grid,quads,workshop(quads,picture,prepare));
  if (id === 338 && grid.map.tileset_id === 125 && grid.w === 25 && grid.h === 20)
    return cavern(grid,quads,workshop(quads,picture,prepare));
  if (id === 336 && grid.map.tileset_id === 127 && grid.w === 100 && grid.h === 500)
    return snowfield(grid,quads,workshop(quads,picture,prepare),prepare);
  if (id === 340 && grid.map.tileset_id === 130 && grid.w === 120 && grid.h === 110)
    return ridge(grid,quads,workshop(quads,picture,prepare));
  if (id === 341 && grid.map.tileset_id === 1 && grid.w === 21 && grid.h === 19)
    return igloo(grid,quads,prepare);
  if (id === 343 && grid.map.tileset_id === 131 && grid.w === 45 && grid.h === 40)
    return chain(grid,quads,workshop(quads,picture,prepare));
  if (id === 344 && grid.map.tileset_id === 131 && grid.w === 30 && grid.h === 23)
    return battlefield(grid,quads,workshop(quads,picture,prepare));
  if (id === 342 && grid.map.tileset_id === 127 && grid.w === 40 && grid.h === 90)
    return bridge(grid, quads, workshop(quads, picture, prepare),prepare);
  if (id === 339 && grid.map.tileset_id === 129 && grid.w === 35 && grid.h === 20)
    return gate(grid, quads, workshop(quads, picture, prepare));
  return quads;
}

// The source board tiles include four pixels of moving water on each
// edge. A solid deck at water level baked that water into the walking
// surface. Lift the span by two one-block steps at each end and carry
// the water underneath a single course of timber.
function raiseDeck(qs,prepare) {
  const boards=qs.filter(q=>q.solid && q.atlas===1 && q.c[1]===0 &&
    q.c[0]>=41 && q.c[0]<=49 && q.c[2]>=29 && q.c[2]<=149 && q.n?.[1]===1);
  const water=qs.find(q=>q.solid && q.atlas===1 && q.c[0]===39 && q.c[2]===89 && q.c[1]===-.12);
  if (boards.length!==305 || !water) return 0;
  for (const q of boards) {
    const [x,,z]=q.c;
    const h=z===29 || z===149 ? 1 : 2;
    const [u,v]=q.uv[0];
    const plank=(p,n,t,b)=>prepare({p,n,solid:true,both:false,atlas:1,
      uv:[[u,v+t],[u,v+b],[u+32,v+b],[u+32,v+t]]});
    const top=q.p.map(([a,,b])=>[a,h,b]);
    Object.assign(q,plank(top,[0,1,0],4,28));
    if (h===2) {
      qs.push(plank(top.slice().reverse().map(([a,,b])=>[a,1,b]),[0,-1,0],6,25));
      qs.push(prepare({...water,p:top.map(([a,,b])=>[a,-.12,b])}));
    }
    if (x===41 || x===49) {
      const s=x===41 ? -1 : 1, a=x+s;
      qs.push(plank([[a,h,z+s],[a,h-1,z+s],[a,h-1,z-s],[a,h,z-s]],[s,0,0],23,28));
    }
    for (const s of [-1,1]) {
      // The abutment also faces inward below the suspended boards.
      if (h===2 && z+s!==30 && z+s!==148) continue;
      const b=z+s;
      qs.push(plank([[x-s,h,b],[x-s,h-1,b],[x+s,h-1,b],[x+s,h,b]],[0,0,s],23,28));
    }
  }
  return 2;
}

// The side tiles of the long span become rows of isolated, upright boards
// floating in pairs over the water. Keep both painted landings and the deck.
function bridge(grid, quads, {beam, post, paint},prepare) {
  const sides = new Map();
  for (const q of quads) {
    const [x,h,z] = q.c;
    if (!q.solid && !q.detail && q.atlas === 0 && h === 1 && q.n[0] &&
        z >= 29 && z <= 149 && [38.02,39.98,50.02,51.98].includes(x))
      sides.set(x+','+z,q);
  }
  for (let y=14; y<=74; y++) {
    for (let x=19; x<=25; x++)
      if (grid.tile(x,y,2) !== 57+x-19 || grid.anyPassable(x,y) !== (x>19 && x<25)) return quads;
    for (const x of [38.02,39.98,50.02,51.98])
      if (!sides.has(x+','+(2*y+1))) return quads;
  }
  const snow = paint(1,0,1,4,4,28,16);
  if (!snow) return quads;
  const wood = sample(sides.get('50.02,111'),13,0,19,32);
  const remove = new Set(sides.values());
  const lift=raiseDeck(quads,prepare);
  for (const x of [39.55,50.45]) {
    const anchors = [28,68,108,150];
    for (const z of anchors) {
      post(x,z,-.1,lift+5.8,.7,.7,wood);
      post(x,z,lift+5.8,lift+6,.8,.8,snow);
    }
    for (let i=1; i<anchors.length; i++) {
      const start = anchors[i-1], length = anchors[i]-start;
      const cable = t => [x,lift+2.1+13*(t-.5)**2,start+length*t];
      for (let j=0; j<8; j++) {
        const a = cable(j/8), b = cable((j+1)/8);
        beam(a,b,.22,.22,wood);
        beam([x,lift+1.26,a[2]],[x,lift+1.26,b[2]],.2,.2,wood);
        if (j) {
          post(x,a[2],lift*.5,a[1],.11,.11,wood);
          if (lift) beam([x,1.19,a[2]],[x+(x<45 ? .55 : -.55),1.19,a[2]],.23,.29,wood);
        }
      }
    }
  }
  return quads.filter(q => !remove.has(q));
}

// The two snow-covered towers lose their connecting arch in the 3D
// reconstruction. Keep the entire four-tile road clear below the springing.
function gate(grid, quads, {paint, beam, post}) {
  if (grid.tile(9,9,2) !== 850 || grid.tile(14,9,2) !== 855 ||
      grid.anyPassable(9,9) || grid.anyPassable(14,9)) return quads;
  for (let x=10; x<=13; x++) if (!grid.anyPassable(x,9)) return quads;
  const stone = paint(19,3,20), snow = paint(19,0,21);
  if (!stone || !snow) return quads;
  for (const side of [-1,1]) {
    const x = 24+side*4.45;
    post(x,20.03,0,9,.85,.64,stone);
    post(x,20.03,6.6,7.15,1.25,1,stone);
    post(x,20.03,7.15,7.32,1.3,1.05,snow);
    beam([x,7,20],[24+side*3,9,20],.95,1.5,stone);
    beam([24+side*3,9,20],[24,10.25,20],.95,1.5,stone);
  }
  post(24,20,9.5,11,.92,1.8,stone);
  beam([19,11,20],[29,11,20],1,1.6,stone);
  beam([19,11.64,20],[29,11.64,20],.28,1.8,snow);
  return quads;
}

// Give the two ways out of the clearing different silhouettes. Stone
// pinnacles above the northern stair, a red pennant above the southern tents.
function crossroads(grid,quads,{paint,post,beam,turned,lamp}) {
  if (grid.tile(21,4,0)!==6329 || grid.tile(26,23,2)!==67) return quads;
  const stone = paint(64,11,1), snow = paint(17,0,11), red = paint(49,0,35,6,6,26,26);
  if (!stone || !snow || !red) return quads;
  // The western approach sees both exits edge-on. A two-sided sign
  // behind the striped cane repeats the white stair and red camp colours.
  if (grid.tile(27,12,2)===784 && !grid.anyPassable(27,12)) {
    const x=55.65, z=25.55;
    post(x,z,0,7,.42,.42,stone);
    lamp(x,7.08,z,stone,snow);
    for (const s of [-1,1]) {
      const h=s<0 ? 6.1 : 4.65, colour=s<0 ? snow : red;
      beam([x,h,z],[x,h,z+s*3.12],.3,.66,colour);
      for (const dy of [-.6,.6])
        beam([x,h+dy,z+s*2.48],[x,h,z+s*3.36],.32,.32,colour);
    }
  }
  for (const s of [-1,1]) {
    const x = 47+s*4;
    post(x,9,10,13.7,1.78,1.78,stone);
    post(x,9,13.7,14.1,1.95,1.95,snow);
    turned(x,9,14.1,.88,[[15.9,.34,stone],[16.8,.04,snow]],snow);
    beam([x,11.4,9],[47,14.4,9],1.25,1.6,stone);
    beam([x,12.2,9],[47,15.2,9],.32,1.75,snow);
    post(50+s*3,47,8,10.3,.42,.42,stone);
    beam([50+s*3,10,47],[50,9.2,47],.24,.27,red);
  }
  for (let dx=-2; dx<=2; dx++)
    post(50+dx,47,7.2+Math.abs(dx)*.6,9.25+Math.abs(dx)*.27,.87,.15,red);
  return quads;
}

// Fold the painted front of the tents back over their blocked footprint.
// The three-tile spruces, campfire and the ally's approach are separate sprites.
function camp(grid,quads,{paint,beam,post,lamp}) {
  const canvas = paint(45,0,1), timber = paint(12,5,1), cord = paint(11,0,41);
  if (!canvas || !timber || !cord) return quads;
  // The entrance bends behind the fir trees before the tents come into
  // view. Sling the camp colours between two of the actual tree cells.
  if (grid.tile(4,7,2)===68 && grid.tile(16,7,2)===965 &&
      !grid.anyPassable(4,7) && !grid.anyPassable(16,7)) {
    const point = i => [9+2*i,5.95+.068*(i-6)**2,15];
    for (const i of [0,12]) post(point(i)[0],15,0,8.64,.24,.24,timber);
    for (let i=1; i<=12; i++) {
      beam(point(i-1),point(i),.12,.12,timber);
      if (i===12) continue;
      const [x,h,z]=point(i);
      if (i%3===0) lamp(x,h-.9,z,timber,canvas);
      else for (let k=0; k<3; k++)
        post(x,z,h-.38*(k+1),h-.38*k,1.08-.32*k,.1,i%2 ? cord : canvas);
    }
  }
  for (let y=1; y<grid.h; y++) for (let x=0; x<=grid.w-4; x++) {
    if (grid.tile(x,y,2)!==148 || ![0,1,2,3].every(k =>
      grid.tile(x+k,y,2)===148+k && grid.tile(x+k,y-1,2)===140+k &&
      !grid.anyPassable(x+k,y) && !grid.anyPassable(x+k,y-1))) continue;
    const peak=2*x+4, z=2*y;
    for (const s of [-1,1]) {
      const base=peak+s*3.68;
      beam([base,.35,z-.52],[peak,4.82,z-.52],.24,2.9,canvas);
      beam([base,.31,z-1.9],[peak,4.8,z-1.9],.32,.21,cord);
      post(base,z-1.85,0,.8,.23,.24,timber);
    }
    post(peak,z-1.8,0,4.9,.24,.24,timber);
    beam([peak,4.94,z-1.95],[peak,4.94,z+1.35],.24,.23,cord);
  }
  if (grid.tile(6,16,0)===4643 && grid.tile(8,16,0)===4646) {
    for (const x of [12.6,17.4]) {
      post(x,37,4,6.4,.4,.4,timber);
      lamp(x,6.48,37,timber,canvas);
    }
    for (const s of [-1,1]) {
      beam([15+s*3,4.05,35],[15,6.35,35],.34,5.9,timber);
      beam([15+s*3,4.35,35],[15,6.65,35],.17,6,canvas);
    }
  }
  return quads;
}

// Snow-capped gables over the toy shop, and a covered passage through
// the gap in the brick wall. No freestanding props in Leiden's courtyard.
function village(grid,quads,{paint,beam,post,lamp,face}) {
  if (grid.tile(10,12,2)!==510 || !grid.anyPassable(19,12) || !grid.anyPassable(20,12)) return quads;
  const trim = paint(15,3,14), roof = paint(2,3,41), snow = paint(15,0,11);
  const amber = paint(11,5,30,7,6,25,27);
  if (!trim || !roof || !snow || !amber) return quads;
  // The ramp drops eight blocks beneath the sides of the fort. Above
  // the stair surface the original wall stops short, exposing the sky.
  if (grid.tile(9,28,0)===6464 && grid.tile(13,28,0)===6464) {
    for (const s of [-1,1]) {
      const x = 23+s*2.98;
      for (let i=0; i<4; i++) for (let j=0; j<=i; j++)
        face([x,-2*(j+1),53+2*i],[0,0,s],[0,1,0],[-s,0,0],2,2,roof);
      post(23+s*3.68,52.7,1,3.18,.87,.87,roof);
      post(23+s*3.68,52.7,3.18,3.4,1,1,snow);
      lamp(23+s*3.68,3.48,52.7,trim,amber);
    }
  }
  // From the courtyard the crest hides every tread. Follow the actual
  // slope (y = 52 - z) down both walls and frame the transfer below it.
  // Keep the entire middle clear above the three final tread surfaces.
  if ([10,11,12].every(x=>grid.tile(x,29,2)===88+x-10 &&
      [26,27,28,29].every(y=>grid.anyPassable(x,y)))) {
    for (const s of [-1,1]) {
      const x=23+s*2.9;
      beam([x,1.2,52],[x,-6.2,59.4],.16,.19,trim);
      beam([x,1.34,52],[x,-6.06,59.4],.17,.06,snow);
      post(x,59.4,-7.5,-2.83,.21,.56,roof);
      beam([x,-2.92,59.4],[23,-1.34,59.4],.57,.82,roof);
      beam([x,-2.53,59.4],[23,-.95,59.4],.15,.88,snow);
    }
    lamp(23,-2.57,59.4,trim,amber);
  }
  for (const [x,z,y,w,d] of [[11,23,12,5,10],[26,27,8,6,6]]) {
    for (const s of [-1,1]) {
      const edge=x+s*w;
      beam([edge,y,z],[x,y+4,z],.54,d,roof);
      beam([edge,y+.39,z],[x,y+4.39,z],.28,d+.1,snow);
      beam([edge,y,z+d/2],[x,y+4,z+d/2],.64,.26,trim);
    }
    post(x,z+d/2,y,y+4,.4,.24,trim);
    beam([x-w,y,z+d/2],[x+w,y,z+d/2],.4,.42,trim);
  }
  for (const x of [37,43]) {
    post(x,25,8,10.5,1.5,1.5,roof);
    post(x,25,10.5,10.87,1.85,1.85,snow);
    lamp(x,10.95,25,trim,amber);
    beam([x,7.9,25],[40,9.42,25],1.05,2,roof);
    beam([x,8.65,25],[40,10.17,25],.3,2.15,snow);
  }
  return quads;
}

// Continue the painted ice tunnel over the first two rows of its jambs.
function iceArch(grid,quads,{paint,post,beam,turned}) {
  if (grid.tile(10,16,2)!==952 || grid.tile(14,16,2)!==956) return quads;
  const ice = paint(47,0,5), snow = paint(1,0,1), blue = paint(15,0,1);
  if (!ice || !snow || !blue) return quads;
  for (const s of [-1,1]) {
    const x=25+4*s;
    post(x,35,0,5.5,1.9,5.9,ice);
    beam([x,5,35],[25,8,35],1.45,5.9,blue);
    beam([x,6,35],[25,9,35],.59,5.96,snow);
    for (let j=0; j<4; j++)
      turned(25+s*(j+.5),32.4,5.9-.68*j-(j%2)*.63,.02,[[7.38-.68*j,.35,blue]]);
  }
  return quads;
}

function cavern(grid,quads,{paint,post,beam,turned}) {
  if (grid.tile(15,4,2)!==33 || grid.tile(17,4,2)!==33 || !grid.anyPassable(16,4)) return quads;
  const shale = paint(17,10,1), snow = paint(49,0,7), ice = paint(8,1,1);
  if (!shale || !snow || !ice) return quads;
  for (const s of [-1,1]) {
    const x = 33+2*s;
    post(x,10,0,5.5,1.75,1.2,shale);
    beam([x,5,10],[33,7,10],1.27,1.35,shale);
    beam([x,5.96,10],[33,7.96,10],.38,1.6,snow);
  }
  for (const dx of [-7,-5,-3,3,5,7])
    turned(33+dx,10.24,2.3+Math.abs(dx)%3,.05,[[6,.5,ice],[8,.74,snow]],snow);
  return quads;
}

// Sparse ruins across a 500-row plain. Use only surviving masonry for
// the high silhouettes; on open snow leave broken trails of shallow prints.
function snowfield(grid,quads,{paint,post,beam,face,lamp,turned},prepare) {
  if (grid.tile(34,199,2)!==324 || grid.tile(50,0,2)!==905) return quads;
  const ice = paint(1,0,1), snow = paint(1,0,7), stone = paint(43,5,310);
  const slate = paint(1,3,2);
  if (!ice || !snow || !stone || !slate) return quads;
  for (const [u,v,height] of [[30,400,12],[36,400,9],[69,381,13],[63,255,14],
    [72,255,14],[68,263,8],[21,155,15],[28,165,10],[17,168,8]]) {
    if (grid.anyPassable(u,v) || grid.tile(u,v,0)<4400) continue;
    const x=2*u+1, z=2*v+1;
    post(x,z,4,height,1.85,1.85,stone);
    post(x,z,height-.82,height,2.3,2.3,slate);
    post(x,z,height,height+.35,2.45,2.45,snow);
    for (const s of [-1,1]) {
      post(x+s*.79,z,height+.35,height+1.57,.6,1.66,stone);
      post(x+s*.79,z,height+1.57,height+1.8,.72,1.8,snow);
    }
    lamp(x,height+.43,z,slate,ice);
  }
  // The igloo is a side room, not a tunnel to the northern trail. The
  // back tile is blocked, but its flat picture left open sky through e32.
  // Leave the two centre snow tiles and the walkable NW corner untouched.
  if (!grid.anyPassable(33,199) && !grid.anyPassable(35,199)) {
    const back=grid.tile(34,197,2)===308 && !grid.anyPassable(34,197);
    if (back) {
      post(69,395,0,4.52,2,2,ice);
      post(69,395,4.52,5.25,2,2,snow);
    }
    for (const s of [-1,1]) {
      const x=69+s*2;
      post(x,398,0,3.8,2,4,ice);
      const shoulder=[69+s*1.41,5.06,398];
      beam([69+s*2.39,3.43,398],shoulder,1.16,4,snow);
      beam([69+s*1.73,4.81,398],[69,5.37,398],1.16,4,snow);
    }
  }
  // These are surface marks only. Do not lay them on the blood sign,
  // scripted cells or any non-snow tile in the settlements.
  const print = paint(1,0,1,9,17,23,24);
  const events = new Set([...grid.map.events.values()].map(e => e.x+e.y*grid.w));
  function tracks(x1,z1,x2,z2) {
    const d = Math.hypot(x2-x1,z2-z1);
    const dx=(x2-x1)/d, dz=(z2-z1)/d;
    // Let the next leg place the turning footprint. Rounding the last
    // partial stride otherwise stamps two pairs on the same patch of snow.
    for (let i=0; i+2<d; i+=5) {
      if (i%25===20) continue;
      const x=Math.round(x1+i*dx), z=Math.round(z1+i*dz);
      if (events.has(x+z*grid.w) || grid.tile(x,z,0)!==1537 ||
          grid.tile(x,z,2) || !grid.anyPassable(x,z)) continue;
      for (const s of [-1,1]) {
        const a=2*x+1+s*(.22*dz+.4*dx), b=2*z+1+s*(.4*dz-.22*dx);
        face([a,.018,b],[-dz,0,dx],[dx,0,dz],[0,1,0],.23,.32,print);
        face([a-.22*dx,.018,b-.22*dz],[-dz,0,dx],[dx,0,dz],[0,1,0],.17,.15,print);
      }
    }
  }
  tracks(48,497,34,405);
  // The gates are broken. Keep west of the two remaining courses
  // at (33,397) and (60,292), then go around the long wall at y=255.
  tracks(32,404,32,394);
  tracks(32,394,58,294);
  tracks(58,294,58,289);
  tracks(58,289,63,269);
  tracks(63,269,61,264);
  tracks(61,264,61,249);
  tracks(61,249,58,238);
  tracks(58,238,34,201);
  // The original straight run pointed through the igloo wall. Bend
  // around its east side and reconnect with the tracks behind the door.
  tracks(36,202,37,197);
  tracks(37,197,34,194);
  tracks(34,194,29,169);
  tracks(29,169,30,157);
  tracks(30,157,50,2);
  return iceHole(grid,quads,prepare,turned,ice,snow);
}

// The one dark opening on the southern trail is a complete 2x2
// overhead painting. The same picture had been repeated up all four
// sides of a cube. Recess it one block so the normal five-block collision
// of these four blocked cells reaches the same height as the old cube.
function iceHole(grid,qs,prepare,turned,ice,snow) {
  for (let x=60;x<=61;x++) for (let y=291;y<=292;y++)
    if (grid.tile(x,y,0)!==1619+x-60+8*(y-291) || grid.anyPassable(x,y)) return qs;
  const top=[], sides=new Set();
  for (const q of qs) {
    const [x,h,z]=q.c;
    if (!q.solid || x<120 || x>124 || z<582 || z>586 || h<=0 || h>4) continue;
    if (h===4 && q.n[1]===1) top.push(q);
    if (!q.n[1] && (x===120 || x===124 || z===582 || z===586)) sides.add(q);
  }
  if (top.length!==4 || sides.size!==16) return qs;
  for (const q of top) {
    q.p=q.p.map(([x,,z])=>[x,-1,z]);
    prepare(q);
  }
  const [u,v,r,b]=ice;
  for (const s of [-1,1]) for (const d of [-1,1]) {
    const x=122-2*s, z=584-2*s, a=122+d, c=584+d;
    const edge=(p,n)=>qs.push(prepare({solid:true,atlas:0,n,p,
      uv:[[u,v],[u,(v+b)/2],[r,(v+b)/2],[r,v]]}));
    edge([[x,0,c+s],[x,-1,c+s],[x,-1,c-s],[x,0,c-s]],[s,0,0]);
    edge([[a-s,0,z],[a-s,-1,z],[a+s,-1,z],[a+s,0,z]],[0,0,s]);
  }
  // Broken ice lips, entirely inside the original footprint.
  for (const [x,z,r,h] of [[120.6,585.35,.48,.28],[121.3,585.62,.31,.16],
    [120.42,584.74,.34,.43],[123.37,582.78,.53,.52],[123.61,583.43,.32,.3]])
    turned(x,z,-1,r,[[h*.8,r*.81,ice],[h,r*.62,snow]],snow);
  return qs.filter(q=>!sides.has(q));
}

// Two very different views of the ridge: a winding slot between dark
// cliffs, then a three-wide approach to the northern door.
function ridge(grid,quads,{beam,paint,turned,post}) {
  if (grid.tile(54,9,2)!==342 || grid.tile(7,101,0)!==2864) return quads;
  const rock=paint(175,3,34), edge=paint(112,7,21), frost=paint(109,0,19);
  if (!rock || !edge || !frost) return quads;
  // Put the first rib across the throat and the remainder across the
  // eastbound ledge. Seen end-on from spawn a longitudinal rib hid its feet.
  if (!grid.anyPassable(6,101) && !grid.anyPassable(8,101)) {
    for (const s of [-1,1]) {
      const x=15+s;
      post(x,202.45,0,3.64,.29,.74,rock);
      beam([x,3.5,202.45],[15,4.51,202.45],.41,.71,rock);
      beam([x,3.83,202.45],[15,4.84,202.45],.16,.78,frost);
    }
  }
  // Transverse braces over the long eastbound ledge at the entrance.
  for (const [column,north,south] of [[10,98,99],[16,98,99],[20,98,99],
    [24,99,100],[28,100,101],[33,101,101],[38,100,101],[47,95,99]]) {
    if (grid.anyPassable(column,north-1) || grid.anyPassable(column,south+1)) continue;
    const x=2*column+1, mid=north+south+1;
    for (const s of [-1,1]) {
      const z=mid+s*(south-north+1);
      // At the bend the southern cliff becomes a flat, blocked ledge.
      // Seat the springing on that ledge, clear of the last walkable row.
      if (column===47 && s===1 && grid.tile(column,south+1,2)===297) {
        turned(x,z+.86,0,.81,[[1.3,.73,rock],[4.67,.54,edge],
          [5.36,.77,rock],[5.61,.8,frost]],frost);
        beam([x,3.54,z+.82],[x,5.53,z-.38],1.07,.72,rock);
      }
      beam([x,5.1,z],[x,8.35,mid],1.55,.98,rock);
      beam([x,6,z],[x,9.25,mid],1.66,.35,edge);
      turned(x,z-s*.45,3.32+column%3*.32,.02,[[6,.36,frost]]);
    }
  }
  // Row 77 ends at the low shelf of e38. Spring from the full rock
  // on row 80 instead. At 61 the east cliff starts beyond the icy verge.
  for (const [row,l,r] of [[90,55,56],[85,58,59],[80,59,61],
    [70,56,59],[61,55,56],[34,57,57],[29,56,57],[17,53,55],[12,53,55]]) {
    if (grid.anyPassable(l-1,row) || grid.anyPassable(r+1,row)) continue;
    const mid=l+r+1, z=2*row+1;
    for (const s of [-1,1]) {
      const x=mid+s*(r-l+1);
      beam([x,5.8,z],[mid,9.3,z],1.3,1.95,rock);
      beam([x,6.7,z],[mid,10.2,z],.43,1.98,edge);
      turned(x-s*.37,z,3.68+(row%3)*.33,.025,[[6.8,.5,frost]]);
    }
  }
  return quads;
}

// The floor exporter packs this map's original 640x608 ice parallax in
// atlas 3. Sample its upper ice band for the vault and the room-facing wall
// courses, leaving the floor, the three-cell entrance and all collisions alone.
function igloo(grid,quads,prepare) {
  if (grid.map.parallax_name!=='yukaかまくら内装土台' || grid.tile(10,8,0)!==1543) return quads;
  const walls=quads.filter(q => q.solid && q.atlas===0 && !q.n[1] &&
    q.c[1]>0 && q.c[1]<10 && q.c[2]>=12 && q.c[2]<=36 &&
    q.n[0]*(21-q.c[0])+q.n[2]*(24-q.c[2])>0);
  if (!walls.length) return quads;
  function panel(p,n,i) {
    const u=198+48*(i%5), v=86+28*(i%3);
    quads.push(prepare({p,n,atlas:3,uv:[[u,v],[u,v+28],[u+48,v+28],[u+48,v]],
      solid:false,both:true,detail:true,decal:true}));
  }
  for (const [i,q] of walls.entries())
    panel(q.p.map(p => p.map((v,j) => v+.025*q.n[j])),q.n,i);
  const point = (a,r,y) => [21+18.5*r*Math.cos(a),y,24+13.8*r*Math.sin(a)];
  const rings=[[1,7.7],[.82,10],[.55,11.55],[.24,12.24],[.04,12.4]];
  for (let i=0; i<24; i++) {
    const a=i*Math.PI/12, b=(i+1)*Math.PI/12;
    for (let k=1; k<rings.length; k++) {
      const lo=rings[k-1],hi=rings[k];
      panel([point(a,...hi),point(a,...lo),point(b,...lo),point(b,...hi)],
        [-Math.cos((a+b)/2),-k,-Math.sin((a+b)/2)],i+k);
    }
  }
  return quads;
}

// The chain is a single walkable tile wide. Suspended links run along
// both walls of the slot, outside the span and the monster at (26,9).
function chain(grid,quads,{paint,beam,post}) {
  if (grid.tile(9,9,2)!==288 || grid.tile(42,9,2)!==295) return quads;
  const iron=paint(13,1,22), frost=paint(3,0,11);
  if (!iron || !frost) return quads;
  for (const s of [-1,1]) {
    const z=19+1.34*s;
    for (let x=19; x<=83; x+=16) {
      post(x,z,4,7.65,.65,.65,iron);
      post(x,z,7.65,8,.83,.83,frost);
      if (x===83) continue;
      for (let k=0; k<4; k++) {
        const u=x+k*4;
        const h=t=>7.4-2.48*Math.sin(t*Math.PI/4);
        for (const side of [-1,1]) {
          const y=(h(k)+h(k+1))/2+.48*side;
          beam([u,h(k),z],[u+2,y,z],.17,.24,iron);
          beam([u+2,y,z],[u+4,h(k+1),z],.17,.24,iron);
        }
      }
    }
  }
  return quads;
}

// Behind T544's three moving figures keep a broken line of frost-covered
// ramparts. No geometry in the foreground or on their approach from the east.
function battlefield(grid,quads,{paint,beam,post,turned}) {
  if (grid.tile(4,14,0)!==1537 || grid.tile(12,11,2)!==585) return quads;
  const ice=paint(1,1,32), snow=paint(9,0,25), stone=paint(9,1,22);
  if (!ice || !snow || !stone) return quads;
  for (const [x,h] of [[9,9],[17,11],[25,8],[33,7],[41,10],[49,12],[57,9]]) {
    if (grid.anyPassable((x-1)/2,10)) continue;
    post(x,21,4,h,1.8,1.8,ice);
    post(x,21,h-.54,h,2.22,1.97,stone);
    post(x,21,h,h+.36,2.34,2,snow);
    for (const s of [-1,1]) {
      if (x+s*3>59 || x+s*3<8) continue;
      beam([x,h-2,21],[x+s*2.58,h-.4,21],.86,1.38,ice);
      turned(x+s*2.42,21,h-2.2,.02,[[h-.49,.37,snow]]);
    }
  }
  return quads;
}
