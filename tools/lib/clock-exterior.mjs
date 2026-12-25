import { workshop } from './workshop.mjs';

// The outside clock has its own painted hands at midnight. Mount the
// existing face in relief, without replacing the art or the panorama.
export function clockExterior(grid, quads, picture, prepare) {
  if (grid.map.tileset_id!==86 || grid.w!==70 || grid.h!==30 ||
      grid.tile(47,6,2)!==805 || grid.tile(47,12,2)!==853 ||
      grid.tile(41,13,0)!==1536 || grid.tile(52,13,0)!==1536 ||
      !grid.anyPassable(41,13) || !grid.anyPassable(52,13)) return;
  const shop = workshop(quads,picture,prepare);
  const {paint} = shop;
  const p = {
    granite:paint(25,28,1,1,10,31,31), iron:paint(79,28,3,12,0,20,7),
    brass:paint(25,28,9,13,13,30,15), bronze:paint(25,28,9,8,2,12,12),
    stone:paint(23,-9,32,8,12,26,17), pane:paint(73,28,11), arch:paint(73,28,9),
    copper:paint(21,28,1), glass:paint(93,28,11,1,6,28,31),
  };
  if (Object.values(p).some(v=>!v)) return;
  bezel(shop,p);
  entrances(shop,p);
  // Upper walls only. Leave both decks, the unmarked walk at x=36..66,
  // the falling regions and the dark space between the towers untouched.
  flank(shop,p,34,1);
  flank(shop,p,70,-1);
  flank(shop,p,118,1);
}

function bezel({beam,face},{iron,brass,bronze,stone}) {
  // The axis is slightly off the centre of its ten-by-ten tile rectangle.
  const at=(a,r,d)=>[94.28+9.94*r*Math.sin(a),13.41+10.21*r*Math.cos(a),28+d];
  for (let i=0; i<48; i++) {
    const a=i*Math.PI/24, b=(i+1)*Math.PI/24;
    beam(at(a,1.027,.19),at(b,1.027,.19),.73,.46,iron);
    beam(at(a,1.054,.44),at(b,1.054,.44),.113,.092,brass);
    beam(at(a,1.003,.43),at(b,1.003,.43),.19,.18,bronze);
    if (i%2===0) {
      const dx=Math.cos(a), dy=Math.sin(a);
      face(at(a,1.032,.51),[dx,-dy,0],[dy,dx,0],[0,0,1],.13,.14,stone);
      if (i%4===0) beam(at(a,1.06,.28),at(a,1.105,.28),.41,.4,bronze);
    }
  }
  beam(at(0,0,0),at(0,0,.62),.65,.65,iron);
  beam(at(0,0,.62),at(0,0,.81),.41,.41,brass);
}

function entrances({post,beam,turned,lamp},{iron,brass,bronze,stone,copper,glass,granite}) {
  for (const [x,s] of [[83,-1],[105,1]]) {
    for (const side of [-1,1]) {
      const edge=x+1.18*side;
      post(edge,28.09,.01,2.52,.31,.26,granite);
      for (const y of [.05,2.21]) post(edge,28.13,y,y+.24,.44,.36,stone);
      post(edge,28.23,.29,2.21,.17,.12,bronze);
      beam([edge,2.43,28.16],[x+side*.78,3.32,28.16],.28,.34,stone);
      beam([x+side*.78,3.32,28.16],[x,3.84,28.16],.28,.34,stone);
      beam([edge,2.54,28.37],[x+side*.8,3.43,28.37],.09,.1,iron);
      beam([x+side*.8,3.43,28.37],[x,3.95,28.37],.09,.1,iron);
    }
    post(x,28.22,3.52,4.01,.31,.46,bronze);
    const light=x+s*1.72;
    beam([light,3.38,28],[light,3.38,28.7],.15,.12,iron);
    beam([light,3.91,28],[light,3.38,28.68],.07,.06,brass);
    lamp(light,2.46,28.6,iron,glass);

    // Project the existing pair of painted shafts and give them a roof.
    const pier=x+s*4;
    post(pier,28.046,.01,28.2,1.06,.36,iron);
    for (const h of [.21,3.39,11.67,19.86,27.23]) {
      post(pier,28.05,h,h+.44,1.24,.58,bronze);
      post(pier,28.05,h+.38,h+.52,1.31,.61,stone);
    }
    for (const offset of [-.35,.35]) post(pier+offset,28.23,.41,28,.071,.11,stone);
    turned(pier,26.86,27.82,1.33,[[28.59,1.68,granite],[28.93,1.74,brass],
      [30.61,1.23,iron],[31.07,1.1,bronze],[34.81,.16,copper]],brass);
    post(pier,26.86,34.81,35.81,.079,.079,bronze);
  }
  for (const x of [70.32,117.68]) post(x,28.01,.04,28,.58,.4,granite);
  for (const y of [.13,1.44]) {
    beam([84.42,y,28.079],[103.57,y,28.079],.19,.2,iron);
    beam([84.42,y+.104,28.124],[103.57,y+.104,28.124],.048,.13,bronze);
  }
  for (const x of [85,88,91,94,97,100,103])
    post(x,28.064,.21,1.51,.19,.18,granite);
  beam([70,27.96,28.09],[118,27.96,28.09],.65,.74,granite);
  beam([70,27.59,28.25],[118,27.59,28.25],.104,.48,stone);
}

function flank({post,face,beam},{pane,arch,iron,granite,stone},x,s) {
  const edge=x+s*.07;
  for (const z of [.62,9.42,18.48,27.46]) {
    post(edge,z,2.83,28.3,.52,.78,granite);
    post(x+s*.36,z,3.39,27.84,.17,.35,iron);
    for (const h of [3.19,13.43,25.89,27.41])
      post(edge,z,h,h+.37,.85,1.12,stone);
  }
  for (const y of [13.64,26.12,27.92]) beam([edge,y,.18],[edge,y,27.91],.61,.3,granite);
  for (const z of [5.05,13.89,23.02]) for (const h of [5.43,16.33]) {
    for (const offset of [-1.34,1.34]) {
      const d=z+offset;
      for (let i=0; i<3; i++)
        face([x+s*.021,h+2.18*i,d],[0,0,-s],[0,1,0],[s,0,0],2.42,2.18,i===2?arch:pane);
      for (const k of [-1,1]) {
        post(edge,d+k*1.16,h,h+5.25,.25,.19,iron);
        beam([edge,h+5.19,d+k*1.16],[edge,h+6.57,d],.29,.17,iron);
      }
    }
    beam([edge,h-.19,z-2.94],[edge,h-.19,z+2.94],.67,.37,stone);
    for (const k of [-1,1])
      beam([x,h-.89,z+k*2.56],[x+s*.31,h-.19,z+k*2.56],.23,.35,iron);
  }
}
