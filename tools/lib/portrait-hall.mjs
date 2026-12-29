import { clockTreads } from './clock-treads.mjs';
import { clockStairs } from './clock-tower.mjs';
import { workshop } from './workshop.mjs';

// The portrait opens a shortcut onto the west passage. The eastern one
// comes from the troll. Both passages meet at the two signs under the nest.
export function portraitHall(grid, quads, picture, prepare) {
  if (!clockStairs(160,grid) || grid.tile(14,19,2)!==719 || grid.tile(13,20,2)!==55 ||
      !grid.anyPassable(14,21) || !grid.anyPassable(32,22) || !grid.anyPassable(41,15)) return;
  const shop = workshop(quads,picture,prepare);
  const {paint} = shop;
  const p = {
    oak:paint(71,3,28,5,4,27,8), dark:paint(73,0,31),
    copper:paint(71,31,2,2,4,21,21), gold:paint(31,5,42,12,13,17,15),
    glass:paint(31,5,42,16,24,19,27), slate:paint(29,0,45),
    ivory:paint(71,32,1,1,2,7,9), brick:paint(29,5,42),
  };
  if (Object.values(p).some(v=>!v)) return;
  clockTreads(quads, prepare, [[36,0,13]], 1);
  gallery(shop,p);
  passages(shop,p);
  stair(shop,p);
}

function gallery({beam,post,face,lamp},{oak,copper,gold,glass,slate,ivory,brick}) {
  // The door of e14 is drawn on the bottom two blocks after S408.
  // Leave the actual portrait, its switch and the door in their original places.
  const at = i=>[28.99+.68*Math.cos(i*Math.PI/12),2.95+.86*Math.sin(i*Math.PI/12),42.091];
  for (let i=0; i<24; i++) beam(at(i),at(i+1),.093,.16,i%6===0?ivory:gold);
  for (const s of [-1,1]) {
    const x=29+s*1.08;
    post(x,42.085,.03,4.14,.132,.18,copper);
    post(x,42.13,3.98,4.16,.29,.26,gold);
    beam([x,4.12,42.12],[29,4.91,42.12],.16,.18,oak);
    beam([x,4.27,42.12],[29,5.06,42.12],.046,.18,gold);
    post(31+s*.53,42.082,3.07,5.16,.076,.157,oak);
    post(27+s*.68,42.083,.13,1.81,.068,.14,oak);
  }
  for (const h of [3.05,5.14]) beam([30.38,h,42.1],[31.62,h,42.1],.106,.215,gold);
  for (const h of [.19,1.84]) beam([26.32,h,42.095],[27.68,h,42.095],.082,.17,gold);
  post(29,42.18,4.76,5.14,.23,.21,gold);

  // The ceiling pitches down to the height of the four-block side walls.
  const k=Math.SQRT1_2;
  for (let z=42; z<54; z+=2) {
    face([29,5.82,z],[1,0,0],[0,0,1],[0,-1,0],2.4,2,slate);
    for (const s of [-1,1])
      face([29+s*2.1,4.92,z],[k,-s*k,0],[0,0,1],[-s*k,-k,0],1.8/k,2,slate);
  }
  for (const x of [27,29,31]) face([x,4,54],[-1,0,0],[0,1,0],[0,0,-1],2,2,brick);
  for (const z of [54,56,58]) face([29,3.94,z],[1,0,0],[0,0,1],[0,-1,0],2,2,slate);
  for (const s of [-1,1]) {
    const edge=29+s*2.93;
    for (const y of [.82,3.71]) beam([edge,y,42],[edge,y,54],.19,.13,oak);
    beam([29+s*1.25,5.69,42],[29+s*1.25,5.69,54],.19,.16,gold);
    for (const z of [42.44,46.25,50,53.79]) {
      post(edge,z,0,4,.33,.32,copper);
      post(edge,z,3.59,3.82,.48,.51,ivory);
      beam([edge,3.87,z],[29+s*1.15,5.67,z],.22,.25,copper);
      beam([29+s*1.24,5.6,z],[29,5.6,z],.22,.25,oak);
    }
    const jamb=29+s*1.13;
    post(jamb,53.86,0,3.73,.26,.27,copper);
    beam([jamb,2.52,53.83],[29,3.67,53.83],.16,.2,oak);
    post(jamb,53.83,2.46,2.65,.33,.36,gold);
  }
  for (const z of [46.25,50]) {
    post(29,z,4.77,5.69,.06,.06,copper);
    lamp(29,3.84,z,copper,glass);
  }
}

function passages({face,beam,post,lamp},{slate,copper,oak,dark,gold,glass,brick}) {
  // L-shaped west passage including the step sideways at 32,22. No
  // crossbars, feet or posts in that gap or the four occupied troll cells.
  for (const [x,first,end] of [[63,32,46],[65,44,60],[83,32,60]]) {
    for (let z=first; z<end; z+=2)
      face([x,3.96,z],[1,0,0],[0,0,1],[0,-1,0],2,2,slate);
    for (const s of [-1,1]) for (let z=first; z<end; z+=8)
      beam([x+s*.91,3.74,z],[x+s*.91,3.74,Math.min(end-.02,z+8)],.15,.2,copper);
    for (let z=first+2; z<end; z+=6) {
      beam([x-1,3.77,z],[x+1,3.77,z],.17,.23,oak);
      for (const s of [-1,1]) {
        const a=x+s*.965;
        post(a,z,0,3.69,.114,.19,copper);
        beam([a,2.85,z],[x+s*.35,3.7,z],.106,.18,oak);
        post(a,z,2.73,2.91,.182,.218,gold);
      }
    }
  }
  for (const x of [63,65,67,69,77,79,81,83])
    face([x,3.96,30],[1,0,0],[0,0,1],[0,-1,0],2,2,slate);
  for (const x of [63,67,79,83]) {
    beam([x,3.78,30],[x,3.78,32],.28,.19,copper);
    for (const s of [-1,1]) beam([x,3.79,31+s],[x,3.09,31+s*.94],.14,.18,oak);
  }
  for (const [x,z] of [[63,34],[63,40],[65,46],[65,58],[83,34],[83,46],[83,58],[67,31],[79,31]])
    lamp(x,2.84,z,copper,glass);

  // Open the ceiling into a taller bay at the foot of the stairs.
  for (const x of [71,73,75]) {
    for (const z of [28,30]) face([x,6.36,z],[1,0,0],[0,0,1],[0,-1,0],2,2,dark);
    face([x,4,32],[-1,0,0],[0,1,0],[0,0,-1],2,2.36,brick);
  }
  for (const s of [-1,1]) {
    for (const z of [29,31]) face([73+s*3,4,z],[0,0,s],[0,1,0],[-s,0,0],2,2.36,brick);
    for (const x of [73+s*1.12,73+s*2.86]) {
      post(x,28.114,0,5.42,.206,.238,copper);
      for (const y of [.55,3.66,5.25]) post(x,28.122,y,y+.16,.31,.29,gold);
    }
    beam([73+s*2.9,5.45,28.17],[73,6.17,28.17],.19,.21,oak);
    beam([73+s*1.12,3.8,28.17],[73,5.23,28.17],.22,.26,gold);
    lamp(73+s*2.53,3.02,28.45,copper,glass);
  }
}

function stair({beam,post,lamp,face},{copper,oak,gold,glass,ivory}) {
  // The first step has an exposed vertical face below the original
  // slope. Give the approach a wooden riser with a brass nosing.
  face([73,0,28.014],[1,0,0],[0,1,0],[0,0,1],2,1.014,copper);
  for (const y of [.05,.92]) face([73,y,28.026],[1,0,0],[0,1,0],[0,0,1],2,.062,gold);
  for (const s of [-1,1]) {
    const x=73+s*.975;
    // Place a panel against each tread, anchored in the air above it.
    // The middle of a single long beam can fall inside the solid riser
    // and be culled, opening a blue gap along the full flight.
    for (let z=1; z<28; z+=2)
      face([73+s*.928,28-z,z],[0,-s,s],[0,1,0],[-s,0,0],2,1.22,oak);
    // The inclined end caps must stay above ground and inside this map.
    for (let z=.54; z<27.46; z+=7) {
      const end=Math.min(z+7,27.46);
      beam([x-s*.049,29.23-z,z],[x-s*.049,29.23-end,end],.113,.088,gold);
      beam([x,32.32-z,z],[x,32.32-end,end],.11,.22,ivory);
    }
    for (let z=2; z<28; z+=4) post(x,z,28-z+.53,28-z+1.24,.146,.11,copper);
  }
  for (const z of [27,22,17,11,5]) {
    const h=28-z;
    for (const s of [-1,1]) {
      const x=73+s*.953;
      post(x,z,h+1.31,h+3.46,.133,.16,copper);
      post(x,z,h+3.36,h+3.61,.3,.3,gold);
      beam([x,h+3.53,z],[73,h+4.62,z],.161,.181,oak);
    }
    if (z===22 || z===11) lamp(73,h+3.56,z,copper,glass);
  }
}
