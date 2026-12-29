import { atmosphereC } from './atmosphere-c.mjs';
import { workshop } from '../../workshop.mjs';

// A narrow inlaid border on the floor. Keep it below even the base of
// the switch, which may be the only part visible past an open door.
function border(face,x,z,w,d,colour) {
  face([x,.012,z+d/2],[1,0,0],[0,0,-1],[0,1,0],w,d,colour);
}

function treasury(grid,{paint,beam,post,lamp,face}) {
  if (grid.w!==30 || grid.h!==30 || grid.tile(14,13,2)!==196 ||
      grid.tile(14,18,0)!==3324 || grid.tile(15,22,0)!==3200) return;
  const marble=paint(41,4,49,2,2,28,29), bronze=paint(41,4,49,1,10,6,15);
  const stone=paint(41,4,49,4,16,9,21);
  const gold=paint(39,0,45,1,18,23,30), green=paint(29,0,37,3,4,29,28);
  if (!stone || !marble || !bronze || !gold || !green) return;

  // e10 is free-standing. Span both it and e9 with one bay: a second
  // upright between them would mask the lever from the arrival at (14,20).
  for (const s of [-1,1]) {
    const x=29+3.25*s;
    post(x,45.72,0,.35,.68,.55,bronze);
    post(x,45.72,.35,3.77,.37,.36,marble);
    post(x,45.72,3.77,4.06,.64,.52,gold);
    // Raised shoulders keep the arch visible above the nearer door.
    // Step the depth at each mitre so the overlapping ends never flicker.
    const arc=[[3.25,3.98],[3.13,4.72],[2.61,5.39],[1.72,5.72]];
    for (let i=1;i<arc.length;i++) {
      const [a,b]=arc[i-1], [c,d]=arc[i], depth=.44+i*.025;
      const span=(z,width,thickness,mat) =>
        beam([29+s*a,b,z],[29+s*c,d,z],width,thickness,mat);
      span(45.72,.44,depth,stone);
      span(45.72,.085,depth+.045,gold);
    }
    lamp(x,2.01,45.31,bronze,gold);
    border(face,31+s*1.03,44.1,.12,3.72,green);
    border(face,31,44.1+s*1.93,2.18,.12,green);
  }
  post(29,45.72,5.50,5.94,3.5,.54,stone);
  post(29,45.72,5.6775,5.7625,3.5,.585,gold);
}

// The west rug holds the switch. Pick up its gold at the near end of
// the central rug so the side branch is visible while facing the door.
function guestRoom(grid,{paint,beam,post,lamp,face}) {
  if (grid.w!==25 || grid.h!==25 || grid.tile(12,7,0)!==1590 ||
      grid.tile(12,12,0)!==1591 || grid.tile(8,15,0)!==3344) return;
  const oak=paint(37,12,39,3,3,29,29), brass=paint(25,0,25,2,2,28,29);
  const ivory=paint(25,0,15,10,4,25,19), rose=paint(25,4,13,3,4,30,28);
  if (!oak || !brass || !ivory || !rose) return;
  // Raised centre and lower wings over the two pairs of beds.
  for (const s of [-1,1]) {
    const x=25+s*1.84;
    post(x,14.12,0,4.47,.42,.4,oak);
    post(x,14.12,4.03,4.38,.63,.54,brass);
    post(25+s*6.5,13.8,4,4.37,9,.66,oak);
    post(25+s*6.5,13.8,4.37,4.49,9,.8,brass);
    beam([25+s*2.47,4.57,14],[25,6,14],.29,.71,oak);
    beam([25+s*2.47,4.8,14],[25,6.23,14],.10,.81,brass);
    post(25+s*2.25,14.27,2.17,2.31,1.12,.54,oak);
    beam([25+s*1.84,1.74,14.23],[25+s*2.54,2.23,14.23],.13,.16,brass);
    lamp(25+s*2.54,2.36,14.32,oak,ivory);
    border(face,21,28.2+s*.25,7.4,.13,oak);
    border(face,17.3+s*.25,29.45,.13,2,oak);
  }
  post(25,13.69,4,4.54,5.3,.56,rose);
  post(25,14,4.45,4.61,5.42,.76,oak);
  post(25,14,4.61,5.92,.24,.36,brass);
  border(face,21,28.2,7.4,.34,brass);
  border(face,17.3,29.45,.34,2,brass);
}

// Each !Door2 vanishes independently on self A. Leave the entire two-block
// opening below the lintel free. The paired lights identify the lever wing.
function stockade(grid,{paint,post,beam,lamp}) {
  if (grid.w!==70 || grid.h!==35 || grid.tile(26,13,1)!==3095 ||
      grid.tile(57,5,0)!==1552 || grid.tile(27,19,0)!==3372) return;
  const wood=paint(53,6,27,2,2,28,29), iron=paint(53,6,27,22,16,27,21);
  const glow=paint(53,6,27,13,1,18,6);
  if (!wood || !iron || !glow) return;
  for (const x of [55,115]) for (const z of [27,39]) {
    post(x,z,2.82,3.17,2.28,2.41,wood);
    for (const s of [-1,1]) {
      post(x+s*.84,z,2.74,3.23,.16,2.48,iron);
      beam([x+s*.98,3.27,z],[x,3.84,z],.16,2.32,wood);
    }
    if (z===27) {
      for (const s of [-1,1]) {
        const width=s>0 && x===115 ? 1.74 : .62;
        post(x,z+s*1.33,3.07,3.21,width,.83,iron);
      }
      lamp(x,3.26,z-1.49,iron,glow);
      for (const dx of x===115 ? [-.57,.57] : [0]) lamp(x+dx,3.26,z+1.49,iron,glow);
    }
  }
}

// The dark east-west crossing is flanked by similar mine posts. Light
// the turn north at x=23 and repeat the bracket at the lever alcove.
function mine(grid,{paint,post,beam,lamp}) {
  if (grid.w!==34 || grid.h!==60 || grid.tile(24,42,2)!==120 ||
      grid.tile(23,35,0)!==2954 || grid.tile(23,49,0)!==2944) return;
  const oak=paint(47,0,99,7,22,12,27), light=paint(47,0,105,1,7,6,12);
  if (!oak || !light) return;
  for (const z of [86,80]) {
    post(47,z,3.63,3.95,2.94,.52,oak);
    for (const s of [-1,1])
      beam([47+s*1.2,2.94,z+.05],[47+s*.47,3.73,z+.05],.17,.26,oak);
    lamp(47,2.72,z+.08,oak,light);
  }
}

// The two fixed rail boxes each span 74 tiles. On the south side
// the artwork straddles two rows and starts one block below the deck.
// Scale both halves about deck level, including the returns at the ends.
// The opaque tops (2.19 south, 2 north) then clear a standing eye.
function bridgeRails(grid,quads,prepare) {
  if (grid.w!==100 || grid.h!==16 || grid.tile(31,5,2)!==988 ||
      grid.tile(31,8,2)!==996 || grid.tile(31,9,2)!==1004) return;
  for (let i=0;i<quads.length;i++) {
    const q=quads[i];
    if (q.solid || q.detail || q.atlas!==0 || !q.both) continue;
    const north=q.c[2]<15, z0=north?11:19;
    if (!q.p.every(([x,y,z])=>x>24 && x<172 && Math.abs(z-z0)<1 &&
        (north ? y===0 || y===2 : y===-1 || y===1 || y===3))) continue;
    const p=q.p.map(([x,y,z])=>[x,y*(north ? .66 : .58),z]);
    quads[i]=prepare({...q,p});
  }
}

// Break up the repeated tree panels beyond the bridge with projecting
// boughs. The last chest (96,9) sits on the south wall, facing north.
function grove(grid,{paint,turned,beam,post}) {
  if (grid.w!==100 || grid.h!==16 || grid.tile(85,7,0)!==1612 ||
      grid.tile(96,9,2)!==73 || grid.tile(97,8,2)!==80) return;
  const bark=paint(171,0,15,2,1,30,29), fir=paint(189,12,19,1,13,15,23);
  const shade=paint(189,12,19,4,2,21,10);
  if (!bark || !fir || !shade) return;
  // Close the missing middle course of the two short tree panels
  // on the west bank. Keep the recess between them and both flanks open.
  for (const z of [13,17]) post(5,z,1.96,3.04,1.98,1.98,shade);
  for (const [x,z,h] of [[194.5,16.55,8],[194.52,13,6.3],[191.1,18.04,7.3],[187.1,18.08,6.5],
      [186.9,9.93,7.3],[191.1,9.93,8]]) {
    turned(x,z,0,.42,[[.66,.29,bark],[h-.9,.11,bark]]);
    for (let tier=0;tier<3;tier++) {
      const r=1.42-tier*.3, y=3.06+tier*(h-4.7)/2;
      turned(x,z,y,.17,[[y+.2,r,shade],[y+.4,r*.97,fir],
        [tier===2?h:y+1.7,tier===2?.04:.37,fir]]);
    }
    if (z<10) {
      const sign=x<189?1:-1;
      beam([x,3.7,10.08],[x+1.97*sign,5.36,10.08],.23,.26,bark);
    }
  }
}

// From the long prison passage the exit is hidden around a right-angle
// turn. Continue the stone string course around that turn to the jamb.
function prison(grid,{paint,post,beam,lamp}) {
  if (grid.w!==60 || grid.h!==62 || grid.tile(42,18,1)!==3568 ||
      grid.tile(45,24,0)!==1632 || grid.tile(44,23,2)!==167) return;
  const iron=paint(85,0,37,10,10,15,15), stone=paint(91,0,49,2,3,28,29);
  const light=paint(85,0,21,16,1,21,6);
  if (!iron || !stone || !light) return;
  post(85.98,43,3.25,3.49,.24,10,stone);
  post(87.52,48.05,3.25,3.49,3.24,.24,stone);
  for (const z of [39,43,47]) {
    beam([85.99,3.41,z],[85.39,3.95,z],.14,.24,iron);
    post(85.65,z,3.88,4.02,.86,.24,iron);
    lamp(85.4,2.98,z,iron,light);
  }
  for (const x of [89.14,92.86]) {
    post(x,47.98,0,4.55,.46,.24,stone);
    post(x,48.15,4.1,4.42,.71,.4,iron);
    post(x,48.45,3.75,3.89,.17,1,iron);
    lamp(x,2.84,48.77,iron,light);
  }
  post(91,48.12,4.4,4.78,4.55,.48,stone);
  post(91,48.12,4.78,4.92,4.76,.56,iron);
}

export function roomsC(mapId, grid, quads, picture, prepare) {
  atmosphereC(mapId,grid,quads,picture,prepare);
  if (mapId===287) treasury(grid,workshop(quads,picture,prepare));
  if (mapId===295) stockade(grid,workshop(quads,picture,prepare));
  if (mapId===296) mine(grid,workshop(quads,picture,prepare));
  if (mapId===301) guestRoom(grid,workshop(quads,picture,prepare));
  if (mapId===403) {
    bridgeRails(grid,quads,prepare);
    grove(grid,workshop(quads,picture,prepare));
  }
  if (mapId===406) prison(grid,workshop(quads,picture,prepare));
  return quads;
}
