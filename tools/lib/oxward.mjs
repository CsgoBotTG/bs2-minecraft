import { sample, workshop } from './workshop.mjs';

// Behind the transfer at e11, a second, purely decorative grille used to
// cover the entire path out. Raise the original ironwork on both sides.
function gate(grid, quads, picture, prepare) {
  if (grid.w !== 55 || grid.h !== 90 || grid.tile(19,82,2) !== 996 ||
      grid.tile(19,79,2) !== 252 || !grid.anyPassable(19,75)) return;
  const {paint, beam, post, lamp, face} = workshop(quads,picture,prepare);
  const chalk = paint(21,3,120,4,0,14,32), brick = paint(13,10,177);
  const dark = paint(43,8,177,1,2,18,14), gold = paint(35,12,159,1,4,10,11);
  const grille = quads.filter(q => !q.solid && q.atlas === 0 &&
    Math.abs(q.c[2]-151) < 1.01 && Math.abs(q.c[0]-39) < 7.01 &&
    [1,3,5,7].includes(q.c[1]) && !q.n[1]);
  if (!chalk || !brick || !dark || !gold || grille.length !== 64) return;
  for (const q of grille) {
    q.p = q.p.map(([x,y,z]) => [x,y+3.4,z]);
    prepare(q);
  }
  // The facade's original void tiles sit between the hedge and the windows.
  // Leave the fence tips and the lit windows exposed.
  const blanks = [[7,5,164],[7,7,164],[21,5,164],[21,7,164],[23,5,164],
    [57,5,164],[55,9,166],[55,11,166],[31,9,168]].map(a => paint(...a)).filter(Boolean);
  for (const q of quads.slice()) {
    const [x,y,z] = q.c, [dx,dy,dz] = q.n;
    if (!q.solid || q.atlas !== 0 || dy || z < 164 || z > 168 || y < 5 || y > 11 ||
        x < 7 || x > 93 || (x > 36 && x < 42)) continue;
    const u = Math.round(Math.min(...q.uv.map(p => p[0])));
    const v = Math.round(Math.min(...q.uv.map(p => p[1])));
    if (blanks.some(([a,b]) => a === u && b === v)) {
      face([x+dx*.016,y-1,z+dz*.016],[dz,0,-dx],[0,1,0],q.n,2,2,brick);
    }
  }
  for (const x of [28,36,42,52]) {
    post(x,168,4,8,.35,.36,chalk);
    for (const y of [4,7.66]) post(x,168,y,y+.34,.55,.49,dark);
  }
  // The posts sit in the two blocked cells beside the arch.
  for (const s of [-1,1]) {
    const x = 39+s*6;
    post(x,151,0,3.4,1.94,1.94,brick);
    for (const y of [0,2.95]) post(x,151,y,y+.43,2,2,chalk);
    // Outline the original outer gate at the real blocking plane, z=164.
    const pier = 39+s*2.72;
    post(pier,164.07,0,9,.5,.5,chalk);
    for (const y of [0,2.5,8.4]) post(pier,164.12,y,y+.31,.75,.73,dark);
    beam([pier,8.9,164.07],[39,11.56,164.07],.42,.51,chalk);
    beam([pier,2.72,164.2],[pier,2.72,165.09],.1,.12,dark);
    lamp(pier,2.78,164.91,dark,gold);
    for (let i=0;i<5;i++) post(39+s*(.25+i*.49),164.06,.08,3.9,.075,.09,dark);
  }
  for (const y of [.35,2.38,3.92]) beam([36.4,y,164.1],[41.6,y,164.1],.13,.14,dark);
  // An unequipped player can walk right up to e11. At that distance the
  // blank tiles behind the grille filled the entire view. Inset the doors
  // behind the bars and put a brass ring at eye height, opposite the path.
  for (const sign of [-1,1]) {
    for (let i=0;i<5;i++)
      face([39+sign*(.25+i*.49),0,164.036],[1,0,0],[0,1,0],[0,0,1],.48,3.98,dark);
    for (const y of [.35,2.38])
      beam([39+sign*2.35,y,164.05],[39+sign*1.72,y+.42,164.05],.09,.075,dark);
  }
  post(39,164.065,1.35,2.22,.4,.044,brick);
  const point = i => [39+.108*Math.sin(i*Math.PI/6),1.79+.108*Math.cos(i*Math.PI/6),164.121];
  for (let i=0;i<12;i++) beam(point(i),point(i+1),.025,.025,gold);
  post(39,164.112,1.88,1.945,.061,.071,chalk);
  gatehouse(workshop(quads,picture,prepare),chalk,brick,dark,gold);
}

// Two bays on the 12-block curtain wall of the old college. Follow the
// stepped footprint (z=164,166,168). All masonry below the cornice is
// flush with the façade. Leave the bars and the e11 approach in place.
function gatehouse({paint,post,beam,face,turned},stone,brick,iron,glass) {
  const slate = paint(35,12,159,12,20,20,29);
  const ledge = (x,y,z,w,h,d,m) => post(x,z,y,y+h,w,d,m);
  const trim = (x,y,z,w) => {
    ledge(x,y,z,w,.27,.54,iron);
    ledge(x,y+.27,z,w+.14,.12,.66,stone);
  };
  function pinnacle(x,z,y,h) {
    turned(x,z,y,.48,[
      [y+.23,.52,iron], [y+.49,.36,stone], [y+h*.72,.25,stone],
      [y+h*.73,.32,iron], [y+h,.025,slate],
    ],iron);
  }
  function lancet(x,y,z) {
    // The light sits behind a central mullion, two side jambs and a pointed hood.
    face([x,y,z],[1,0,0],[0,1,0],[0,0,1],1.22,2.4,glass,true);
    for (const sign of [-1,1]) {
      const jamb = x+sign*.66;
      post(jamb,z+.09,y-.12,y+2.42,.15,.22,stone);
      beam([jamb,y+2.36,z+.09],[x,y+3.32,z+.09],.16,.22,stone);
      beam([x+sign*.32,y+2.4,z+.08],[x,y+2.93,z+.08],.08,.12,slate);
    }
    post(x,z+.075,y,y+2.99,.09,.13,slate);
    for (const offset of [.72,1.56,2.34])
      ledge(x,y+offset,z+.07,1.23,.085,.12,slate);
    ledge(x,y-.22,z,1.7,.22,.52,iron);
  }
  for (const sign of [-1,1]) {
    const centre = 39+sign*7;
    trim(centre,3.98,168.12,8.24);
    trim(centre,11.74,168.12,8.28);
    trim(39+sign*13,11.74,166.1,4.14);
    trim(39+sign*17,11.74,164.1,4.14);
    // The black courses of the source walls become recessed windows.
    for (const x of [centre,centre+sign*1.72]) {
      lancet(x,6.52,168.1);
    }
    for (const dx of [-3.78,3.78]) {
      const x = centre+dx;
      post(x,168.19,7.88,12.41,.4,.42,stone);
      ledge(x,8.24,168.2,.53,.2,.57,iron);
      ledge(x,12.24,168.18,.74,.28,.7,iron);
      pinnacle(x,168.16,12.52,2.65);
    }
    // A projecting octagonal lantern above each inner pier. Keep the two
    // roof peaks clear of the arch when looking along the centre line.
    const x = 39+sign*4.68, z = 165.84;
    turned(x,z,11.97,1.84,[
      [12.26,1.94,iron], [12.5,1.72,stone], [12.61,1.62,slate],
      [14.75,1.62,brick], [14.9,1.78,stone], [15.15,1.89,iron],
      [15.59,1.36,slate], [18.75,.12,slate],
    ],iron);
    for (let i=0;i<8;i++) {
      const theta = (i+.5)*Math.PI/4;
      const dx = Math.sin(theta), dz = Math.cos(theta);
      // Narrow panes, with the rim deep enough to cast a dark sill.
      face([x+dx*1.52,12.89,z+dz*1.52],[dz,0,-dx],[0,1,0],[dx,0,dz],.55,1.46,glass,true);
      post(x+dx*1.56,z+dz*1.56,12.86,14.4,.08,.08,slate);
    }
    post(x,z,18.64,19.65,.11,.11,iron);
    turned(x,z,19.2,.09,[[19.43,.25,glass],[19.79,.018,stone]],iron);
    for (const dx of [-1,1]) pinnacle(39+sign*12+dx*1.6,165.48,12.08,2.72);
    // Deepen the moulding around the iron gate and return it to the tower.
    beam([39+sign*2.88,9.12,164.35],[39,11.98,164.35],.24,.44,iron);
    for (const y of [8.14,11.76])
      beam([39+sign*3.01,y,164],[39+sign*3.01,y,168.14],.37,.32,iron);
  }
  ledge(39,11.98,163.91,6.18,.41,1.22,iron);
  for (const x of [36.4,41.6]) pinnacle(x,164.1,12.39,1.94);
  // A gilded quatrefoil over the centre. Reuse lantern glass without
  // treating the ornament as an extra light.
  for (let i=0;i<8;i++) {
    const t = i*Math.PI/4;
    beam([39+Math.cos(t)*.77,9.91+Math.sin(t)*.77,164.46],
         [39+Math.cos(t+Math.PI/4)*.77,9.91+Math.sin(t+Math.PI/4)*.77,164.46],.12,.14,stone);
    beam([39,9.91,164.42],[39+Math.cos(t)*.68,9.91+Math.sin(t)*.68,164.42],.105,.09,glass);
  }
}

// Fixed TileD_exterior1 props on the telescope approach and in the court.
// Only consume complete crossed pictures above a matching flat foundation.
function court(grid,quads,picture,prepare) {
  if (grid.w!==55 || grid.h!==90 || grid.map?.tileset_id!==82) return;
  const {turned}=workshop(quads,picture,prepare);
  const props = new Map(), floors = new Set();
  for (const q of quads) {
    if (q.atlas!==0 || q.detail || q.used) continue;
    const [x,y,z]=q.c;
    if (q.solid && y===0 && q.n[1]===1 && q.p.every(v=>v[1]===0))
      floors.add([x,z].join());
    if (!q.standee || !q.both || q.ss!==4 || q.tt!==4) continue;
    const key=[x,z].join();
    if (!props.has(key)) props.set(key,[]);
    props.get(key).push(q);
  }
  for (const [key,parts] of props) {
    const [x,,z]=parts[0].c, i=(x-1)/2, j=(z-1)/2;
    if (!Number.isInteger(i) || !Number.isInteger(j) || !floors.has(key) || grid.anyPassable(i,j)) continue;
    const id=grid.tile(i,j,2);
    const pillar=id===931 && j>=51 && j<=54 && grid.tile(i,j-1,2)===923;
    if (!pillar && !((id===894 || id===895) && (j===69 || j===71))) continue;
    const rows=pillar ? [1,3] : [1];
    if (parts.length!==2*rows.length) continue;
    const front=rows.map(y=>parts.find(q=>q.n[2]===1 && q.c[1]===y));
    if (front.some(q=>!q || !parts.some(r=>r.n[0]===1 && r.c[1]===q.c[1] &&
        r.uv.every(([u,v],k)=>u===q.uv[k][0] && v===q.uv[k][1])))) continue;
    for (const q of parts) q.used=q.decal=true;
    const base=front[0];
    if (pillar) {
      const shaft=sample(front[1],7,8,25,31), cap=sample(front[1],8,3,23,8);
      turned(x,z,0,.78,[[.82,.78,sample(base,6,16,24,24)],
        [1.01,.66,sample(base,7,10,23,16)],[3.62,.59,shaft],[3.75,.71,cap],[3.96,.52,cap]],cap);
    } else {
      const pot=sample(base,8,26,23,30), rim=sample(base,9,23,21,26);
      const leaves=sample(base,7,12,24,20), flowers=sample(base,9,8,22,17);
      const h=id===894 ? 1.83 : 1.48;
      turned(x,z,0,.51,[[.59,.88,pot],[.73,.91,rim],[1.13,.77,leaves],
        [h,.42,flowers]],flowers);
    }
  }
}

export function oxward(id, grid, quads, picture, prepare) {
  if (id === 9) {
    gate(grid,quads,picture,prepare);
    court(grid,quads,picture,prepare);
  }
  if (id === 23) shaft(grid,quads,picture,prepare);
  if (id === 153) upperStreet(grid,quads,picture,prepare);
  if (id === 154) library(grid,quads,picture,prepare);
  if (id === 155) hall(grid,quads,picture,prepare);
}

// A narrow approach opens out at Jack's encounter. Carry the half-timbering
// up the two flat roof rows, without anything between the camera and e35.
function upperStreet(grid, quads, picture, prepare) {
  if (grid.w !== 25 || grid.h !== 50 || grid.tile(14,2,2) !== 1006 ||
      grid.tile(14,12,0) !== 3712 || !grid.anyPassable(14,12)) return;
  const {paint, beam, post, lamp, face} = workshop(quads,picture,prepare);
  const wood = paint(47,7,28,2,1,7,30), stone = paint(25,8,1);
  const plaster = paint(9,4,1,6,6,24,24), shutter = paint(1,4,65,3,2,28,30);
  const slate = paint(13,4,17), red = paint(15,4,17), iron = paint(13,4,17,5,4,15,12);
  const glass = paint(19,0,57,17,4,27,6);
  if (![wood,stone,plaster,shutter,slate,red,iron,glass].every(Boolean)) return;

  for (const sign of [-1,1]) {
    const x = 29 + sign*5, out = x+sign*5, h = sign > 0 ? 8.6 : 8;
    const roof = sign > 0 ? red : slate;
    const along = [0,0,sign], inward = [-sign,0,0], up = [0,1,0];
    for (let z=10;z<20;z+=2) {
      face([x,4,z+1],along,up,inward,2,h-4,plaster);
      face([out,4,z+1],[0,0,-sign],up,[sign,0,0],2,h-4,stone);
      if (z%4 === 2) {
        face([x-sign*.035,4.87,z+1],along,up,inward,1.34,2,shutter);
        post(x-sign*.08,z+1,4.72,7.02,.16,.12,wood);
        beam([x-sign*.12,5.86,z+.29],[x-sign*.12,5.86,z+1.71],.14,.11,wood);
      } else {
        beam([x-sign*.07,4,z+.08],[x-sign*.07,h,z+1.92],.14,.16,wood);
      }
    }
    for (let z=10;z<=20;z+=2) post(x,z,3.8,h,.26,.23,wood);
    for (const y of [4.1,7.15,h]) beam([x,y,9.92],[x,y,20.06],.34,.19,wood);
    const mid = (x+out)/2;
    for (const z of [10,20]) {
      const n = z===20 ? 1 : -1;
      face([mid,4,z],[n,0,0],up,[0,0,n],5,h-4,plaster);
      for (let i=0;i<5;i++) {
        const a = x+sign*(i+.5);
        post(a,z,4,h+.8*(2.5-Math.abs(i-2)),1,.15,wood);
      }
      face([mid,4,z+.09*n],[n,0,0],up,[0,0,n],4.64,h-4,stone);
      beam([x,h,z],[out,h,z],.18,.31,wood);
    }
    for (const side of [-1,1]) {
      const start = mid+side*2.83;
      for (let z=10;z<20;z+=2) {
        beam([start,h-.17,z+1],[mid,h+2.42,z+1],.26,2,roof);
      }
    }
    beam([mid,h+2.46,9.96],[mid,h+2.46,20.04],.32,.22,wood);
    post(out-sign*1.1,sign>0 ? 17 : 12,h+1,h+3.45,.95,.89,stone);
    post(out-sign*1.1,sign>0 ? 17 : 12,h+3.45,h+3.7,1.14,1.07,iron);
    // Frame the bend at z=20, leaving the two-block approach clear.
    const edge = 29+sign*1.04;
    beam([edge,3.85,20],[edge,3.85,19.05],.14,.12,iron);
    post(edge,19.2,3.24,3.83,.08,.08,iron);
    lamp(edge,2.38,19.2,iron,glass);
    beam([edge,4.07,19.96],[edge,4.07,28],.26,.21,wood);
    for (const z of [20.24,24,27.8]) post(edge,z,0,4,.13,.21,wood);
  }
}

// The library and the entrance hall both have rooms above or next to them.
// Keep the vault below the upper floor and leave all ground-level exits open.
function library(grid,quads,picture,prepare) {
  if (grid.w !== 44 || grid.h !== 50 || grid.tile(21,23,1) !== 3516 ||
      grid.tile(21,12,1) !== 3508 || !grid.anyPassable(19,23)) return;
  const {paint, beam, face, post, lamp} = workshop(quads,picture,prepare);
  const wood = paint(23,14,17,1,1,31,30), trim = paint(21,4,15,2,2,10,30);
  const gold = paint(65,1,73,4,2,26,26), glass = paint(25,1,60,15,8,19,15);
  const night = paint(25,14,19);
  if (![wood,trim,gold,glass,night].every(Boolean)) return;

  // Recessed gallery with diamond leaded panes from the north windows.
  for (const s of [-1,1]) {
    const x=44+s*22;
    const wall = (z,y,w,h,tile) =>
      face([x,y,z],[0,0,s],[0,1,0],[-s,0,0],w,h,tile);
    for (let z=24;z<76;z+=4) {
      wall(z+2,4,4,4,wood);
      wall(z+2,8,4,5.9,night);
    }
    for (const y of [4,7.88,13.64]) beam([x,y,24],[x,y,76],.47,.34,trim);
    for (let z=26;z<76;z+=4) post(x-s*.04,z,8,13.6,.18,.16,trim);
  }
  for (let x=22;x<66;x+=4) {
    face([x+2,4,76],[-1,0,0],[0,1,0],[0,0,-1],4,9.95,wood);
    for (let z=24;z<76;z+=4)
      face([x+2,13.9,z],[1,0,0],[0,0,1],[0,-1,0],4,4,wood);
  }
  for (const x of [30,39,49,58]) beam([x,13.81,24],[x,13.81,76],.27,.33,trim);
  for (const z of [24.4,34,44,54,64,75.6]) {
    beam([22,13.59,z],[66,13.59,z],.58,.59,trim);
    for (const s of [-1,1]) {
      const x=44+s*22;
      post(x,z,3.8,13.85,.78,.85,trim);
      for (const y of [4,7.72,12.95]) post(x,z,y,y+.22,.86,.92,gold);
      beam([x,7.98,z],[x-s*2.7,11.38,z],.52,.46,trim);
      beam([x-s*2.7,11.38,z],[x-s*8,13.6,z],.52,.46,trim);
      if (z===34 || z===54 || z===64) {
        const hook=44+s*5;
        post(hook,z,9.6,13.45,.09,.09,trim);
        post(hook,z,10.05,10.38,.22,.22,gold);
        lamp(hook,8.74,z,trim,glass);
      }
    }
  }
}

function hall(grid,quads,picture,prepare) {
  if (grid.w !== 110 || grid.h !== 38 || grid.tile(40,36,0) !== 3344 ||
      !grid.anyPassable(40,32) || !grid.anyPassable(40,36)) return;
  const {paint, beam, face, post, lamp} = workshop(quads,picture,prepare);
  const bronze = paint(61,11,4), oak = paint(111,13,41), stone = paint(60,5,39);
  const ivory = paint(18,17,31,6,6,21,24), glass = paint(31,9,58,8,24,17,29);
  if (![bronze,oak,stone,ivory,glass].every(Boolean)) return;
  // From the second flight the visitor sees above the low ceiling. The
  // upper gallery has its own roof and a row of leaded windows facing north.
  const panes=paint(15,0,61), teal=paint(129,15,37,5,4,26,27);
  if (panes && teal) {
    // Sloping soffit over the stairs. The first tread is at y=27.
    for (let z=10;z<24;z+=2) {
      const y=25.9+(24-z)*.85;
      beam([63,y,z],[63,y-1.7,z+2],6.1,.19,oak);
      if (z%4===2) beam([60,y-.18,z],[66,y-.18,z],.28,.25,bronze);
    }
    for (let x=46;x<114;x+=4) {
      for (let z=24;z<44;z+=4)
        face([x+2,25.9,z],[1,0,0],[0,0,1],[0,-1,0],4,4,oak);
      if (x>=54 && x<106) for (const y of [12.78,19.36])
        face([x+2,y,44],[-1,0,0],[0,1,0],[0,0,-1],4,6.6,stone);
    }
    for (const y of [12.91,15.46,23.65,25.64])
      beam([54,y,43.85],[106,y,43.85],.4,.37,bronze);
    for (const x of [55,63,71,79,87,95,103]) {
      face([x,15.5,43.91],[-1,0,0],[0,1,0],[0,0,-1],3.75,7.9,teal);
      for (const s of [-1,1]) {
        for (const y of [15.62,18.64])
          face([x+.83*s,y,43.88],[-1,0,0],[0,1,0],[0,0,-1],1.6,3,panes);
        post(x+s*1.82,43.72,15.52,21.82,.33,.32,bronze);
        beam([x+s*1.82,21.72,43.72],[x,23.43,43.72],.37,.32,bronze);
      }
      post(x,43.77,15.56,23.42,.12,.32,ivory);
      for (const y of [18.64,21.66])
        beam([x-1.7,y,43.73],[x+1.7,y,43.73],.14,.28,bronze);
    }
    for (let x=46;x<=114;x+=8)
      beam([x,25.63,24],[x,25.63,44],.71,.56,bronze);
    for (const z of [24,30,36,43.75])
      beam([46,25.48,z],[114,25.48,z],.33,.43,bronze);
  }
  // The main stairs continue behind the north wall. Stop at its upper edge.
  for (let x=54;x<106;x+=4) {
    for (let z=44;z<70;z+=2) {
      face([x+2,12.78,z],[1,0,0],[0,0,1],[0,-1,0],4,2,oak);
    }
    if (x<74 || x>=86)
      face([x+2,6,70],[-1,0,0],[0,1,0],[0,0,-1],4,6.8,stone);
    else
      face([x+2,12.78,70],[1,0,0],[0,0,1],[0,-1,0],4,6,oak);
  }
  for (const x of [54,62,70,78,86,94,102,106])
    beam([x,12.67,44],[x,12.67,70],.32,.42,bronze);
  // The last bay is two blocks longer. Span the actual wall edges,
  // independent of the inset end posts, so neither corner sees the sky.
  const bays = [44,50,56,62,70];
  for (let i=0;i<bays.length;i++) {
    const z = i===0 ? 44.3 : i===bays.length-1 ? 69.75 : bays[i];
    beam([54,12.4,z],[106,12.4,z],.7,.54,bronze);
    beam([54,12.01,z],[106,12.01,z],.08,.32,ivory);
    for (const s of [-1,1]) {
      const x=80+s*26;
      if (i>0) {
        const a=bays[i-1], b=bays[i];
        face([x,6,(a+b)/2],[0,0,s],[0,1,0],[-s,0,0],b-a,6.8,stone);
      }
      post(x,z,5.9,12.5,.87,.82,bronze);
      beam([x,8.5,z],[x-s*4,12.41,z],.45,.51,bronze);
    }
    if (z===50 || z===62) for (const x of [62,78,94]) {
      post(x,z,8.25,12.1,.10,.10,bronze);
      beam([x-1.6,8.24,z],[x+1.6,8.24,z],.15,.17,bronze);
      for (const s of [-1,1]) {
        beam([x,9.35,z],[x+s*1.52,8.25,z],.09,.11,bronze);
        lamp(x+s*1.51,8.31,z,bronze,glass);
      }
    }
  }
}

// The lift moves down a 136-block slope. Give the eye a fixed reference on
// each wall. Keep the centre dark for the long stop at row 57.
function shaft(grid,quads,picture,prepare) {
  if (grid.w !== 55 || grid.h !== 100 || grid.tile(33,9,2) !== 18 ||
      grid.tile(33,77,2) !== 900 || grid.tile(33,57,0) !== 8000 ||
      !grid.anyPassable(33,9) || !grid.anyPassable(33,77) || grid.anyPassable(33,57)) return;
  const {paint,beam,post,lamp}=workshop(quads,picture,prepare);
  const wood=paint(31,136,17,1,1,31,9), iron=paint(51,136,15,2,2,8,27);
  const copper=paint(65,3,154,9,2,25,30);
  const light=paint(53,0,177,6,6,13,12);
  if (!wood || !iron || !copper || !light) return;
  // Use one continuous grade for the hanging frame and rails. Snapping
  // posts separately left the longitudinal beams short at z=58 and 122.
  const level = z => (154-z)*136/134;
  for (const z of [26,42,58,74,90,106,122,138,150]) {
    const floor = level(z);
    const y = floor+9;
    for (const s of [-1,1]) {
      const x=67+s*4.74;
      post(x,z,floor-1,y,.58,.68,wood);
      for (const h of [0,2.1,5.25,8.52]) post(x,z,floor+h,floor+h+.32,.72,.81,iron);
      beam([x,floor+5.88,z],[x-s*2.9,y,z],.41,.4,wood);
      // The unlit gap spans the scripted blackout.
      if ((z===42 || z===74 || z===138) && s===(z===74?-1:1)) {
        beam([x,floor+3,z],[x-s*1.1,floor+3,z],.19,.24,iron);
        lamp(x-s*.92,floor+3.1,z,iron,light);
      }
      if (z<150) {
        const end=Math.min(z+16,150);
        beam([x,y,z],[x,level(end)+9,end],.42,.38,wood);
      }
    }
    beam([62.15,y,z],[71.85,y,z],.62,.68,wood);
    for (const x of [62.9,64.9,69.1,71.1]) post(x,z,y-.4,y+.4,.38,.84,iron);
    beam([62.15,y+.36,z],[71.85,y+.36,z],.11,.61,copper);
  }
  // Twin rails run back into the stone at both ends.
  for (const x of [62.62,71.38]) for (let z=22;z<150;z+=8) {
    const y=1.6+level(z);
    beam([x,y,z],[x,1.6+level(z+8),z+8],.20,.23,iron);
    post(x,z,y-.28,y+.28,.27,.39,copper);
  }
}
