import { workshop, sample } from '../../workshop.mjs';
import { wood } from './wood.mjs';
import { shoals } from './shoals.mjs';
import { soundings } from './soundings.mjs';
import { breakwater } from './breakwater.mjs';
import { causeway } from './causeway.mjs';

export function sea(mapId, grid, quads, picture, prepare) {
  if (![10,11,28,117,118,119,120,122,123,124,125,140].includes(mapId) || !grid?.tile) return quads;
  const kit = workshop(quads,picture,prepare);
  if (mapId===11 || mapId===28) {
    breakwater(mapId,grid,quads,{...kit,...wood(quads,prepare)},prepare);
    return quads;
  }
  if (mapId===10 || mapId===124 || mapId===125) causeway(mapId,grid,quads,kit,prepare);
  else if (mapId===117 || mapId===118 || mapId===119) soundings(mapId,grid,quads,kit,prepare);
  else shoals(mapId,grid,quads,kit,prepare);
  if (mapId===117) return quads;
  const {limb} = wood(quads,prepare);
  if (mapId===10) railway(grid,kit);
  else if (mapId===125) terrace(grid,kit,limb);
  else if (mapId===124) {
    const hall=landing(grid,quads,kit,prepare);
    return coralBed(grid,hall,workshop(hall,picture,prepare));
  }
  else passages(mapId,grid,quads,kit,limb);
  return quads;
}

// Each span follows the actual grade, 69 storeys between the insides
// of the two landings. Rails and sheaves stop short of both touch cells.
function railway(grid,{paint,beam,post,lamp}) {
  if (grid.tile(13,8,2)!==255 || grid.tile(13,77,2)!==255 ||
      grid.tile(13,48,0)!==8000 || grid.anyPassable(13,48)) return;
  const iron=paint(72,141,17,2,4,30,26), dark=paint(70,145,17,3,6,29,24);
  const gold=paint(23,8,161,11,7,21,23), glass=paint(31,138,17,4,3,28,11);
  if (!iron || !dark || !gold || !glass) return;
  const level = z => (154-z)*138/136;
  for (let i=0;i<17;i++) {
    const z=18+8*i, y=level(z);
    for (const s of [-1,1]) {
      const x=27+s*2.32;
      const rail = (a,h,w,d,mat) =>
        beam([a,y+h,z],[a,level(z+8)+h,z+8],w,d,mat);
      rail(x,.14,.31,.36,dark);
      rail(x,.44,.19,.11,iron);
      rail(27+s*4.74,.4,.38,.64,iron);
      rail(27+s*4.63,1.06,.12,.11,gold);
      const at=z+4, h=level(at);
      beam([x,h+.19,at],[27+s*4.94,h+.19,at],.24,.38,dark);
      beam([27+s*4.91,h+2.2,at],[27+s*3.04,h+.22,at],.26,.28,iron);
      if (i%2===0) {
        const u=27+s*4.54;
        post(u,at,h+.45,h+2.62,.21,.25,dark);
        post(u,at,h+2.26,h+2.46,.34,.34,gold);
        lamp(u,h+2.62,at,iron,glass);
      }
    }
    const tie=level(z+.7)-.34;
    beam([24.55,tie,z+.7],[29.45,tie,z+.7],.19,.3,iron);
  }
}

// A hanging pearl in a fluted socket. The facets are lit, the stonework
// is not. Keep the source tile alongside it for the rest of the wall.
function pearl({turned,face},x,y,z,metal,light) {
  turned(x,z,y-.2,.09,[[y-.1,.22,metal],[y,.18,metal]],metal);
  for (let i=0;i<8;i++) {
    const a=i*Math.PI/4, u=Math.sin(a), v=Math.cos(a);
    face([x+.174*u,y,z+.174*v],[v,0,-u],[0,1,0],[u,0,v],.146,.29,light,true);
  }
  turned(x,z,y+.29,.18,[[y+.37,.22,metal],[y+.46,.1,metal]],metal);
}

// Ribs across a narrow cut. Tangents run either north/south or east/west.
// Feet sit in the two wall faces. The vault starts above the player's head.
function rib(kit,limb,x,y,z,across,stone,edge,light) {
  const point=(u,h,v,r)=>across?[x+v,y+h,z+u,r]:[x+u,y+h,z+v,r];
  for (const s of [-1,1]) {
    const [a,,b]=point(s,0,0);
    kit.post(a,b,y,y+2.28,.22,.22,stone);
    for (const h of [.12,2.1]) kit.post(a,b,y+h,y+h+.14,.32,.32,edge);
    limb([point(s,2.21,0,.21),point(.9*s,2.63,0,.21),
      point(.59*s,3.03,0,.22),point(0,3.24,0,.23)],stone,8);
    limb([point(s,1.36,0,.05),point(.91*s,1.93,.23,.07),
      point(.9*s,2.43,.29,.06),point(s,2.64,.48,.034)],edge,6);
  }
  pearl(kit,x,y+2.74,z,edge,light);
}

function passages(id,grid,quads,kit,limb) {
  const {paint}=kit;
  const shell=(x,z)=>paint(x,4,z,11,15,21,23);
  if (id===118) {
    if (grid.tile(17,4,2)!==322 || grid.tile(5,4,0)!==2847 || grid.tile(29,3,2)!==173) return;
    const stone=paint(34,1,9,3,4,29,26), rim=paint(34,3,9,4,23,28,29);
    const light=shell(59,7), rose=paint(19,4,41,8,11,24,23);
    const blue=paint(39,4,57,11,11,21,23), violet=paint(7,4,63,11,11,21,23);
    if (!stone || !rim || !light || !rose || !blue || !violet) return;
    // The walk from 124 is four blocks above the other channels. Mark
    // its blind turn to e91 on both sides, not the dead end at e86.
    rib(kit,limb,11,4,7.94,false,stone,rim,light);
    rib(kit,limb,35,0,9.76,false,stone,rim,light);
    for (const s of [-1,1]) {
      const x=11+s*1.57;
      kit.post(x,8.23,5.68,7.18,.13,.14,stone);
      pearl(kit,x,5.83,8.23,rim,light);
    }
    // Repeated colours identify the same reef on both routes into 123.
    for (const [row,accent] of [[9,rose],[14,blue],[19,violet],[29,violet]])
      if (grid.tile(11,row,0)===2849) rib(kit,limb,23,0,2*row+1,true,stone,rim,accent);
    return;
  }

  if (id===119) {
    if (grid.tile(25,47,1)!==2192) return;
    const marble=quads.find(q=>!q.solid && q.atlas===0 && q.c[0]===49 &&
      q.c[1]===3 && Math.abs(q.c[2]-61.98)<.01);
    const rock=paint(50,1,95,4,4,28,26);
    if (marble && rock)
      rib(kit,limb,51,0,94.56,false,rock,sample(marble,4,3,28,11),sample(marble,9,18,23,25));
    return;
  }
  if (id===140) {
    if (grid.tile(11,17,2)!==588 || grid.tile(20,4,2)!==173) return;
    const dark=paint(7,4,5,3,2,29,23), stone=paint(15,4,1,5,16,27,22), light=shell(41,9);
    if (dark && stone && light) rib(kit,limb,23,0,34.4,false,dark,stone,light);
    return;
  }

  // Distinctive pink and blue crystals in the two cul-de-sacs and a
  // forked violet growth on the through route.
  const [x,z,tile,stone,edge,light] = id===120 ?
    [51,27,2897,paint(61,4,17,6,9,24,22),shell(27,13),paint(13,4,17,11,11,21,22)] : id===122 ?
    [53,25,2897,paint(1,4,13,8,14,25,24),paint(27,4,17,10,7,22,15),paint(17,4,13,10,8,22,17)] :
    [49,25,2849,paint(13,4,7,6,5,26,27),shell(17,5),paint(21,4,7,8,13,24,21)];
  if (grid.tile((x-1)/2,(z-1)/2,0)!==tile || !stone || !edge || !light) return;
  for (const row of id===123?[25,45]:[z]) {
    rib(kit,limb,x,0,row,true,stone,edge,light);
    for (const s of [-1,1]) {
      const a=x+2.45+s*.72, b=row+s*.95;
      for (const k of [-1,0,1]) {
        const tip=a+.54*k, h=(k===0?2.86:2.31)+s*.16;
        limb([[a,.16,b,.084],[tip, h-.24,b,.126],[tip+.08*k,h,b,.018]],light,6);
      }
    }
  }
}

// Eight low, pearly coral discs form one impassable bed south of the
// cache at e79. Keep the narrow lane along row 37 clear from either end.
function coralBed(grid,quads,{turned}) {
  const sources=new Set();
  for (let z=77; z<=79; z+=2) for (let x=51; x<=57; x+=2) {
    const i=(x-1)/2, j=(z-1)/2;
    if (grid.tile(i,j,2)!==139 || grid.anyPassable(i,j)) return quads;
    const pair=quads.filter(q=>!q.solid && !q.detail && q.both && q.atlas===0 &&
      q.c[0]===x && q.c[1]===.9375 && q.c[2]===z);
    if (pair.length!==2 || !pair.some(q=>q.n[0]===1) || !pair.some(q=>q.n[2]===1) ||
        !pair[0].uv.every(([u,v],k)=>u===pair[1].uv[k][0] && v===pair[1].uv[k][1])) return quads;
    pair.forEach(q=>sources.add(q));
  }
  for (const q of sources) {
    if (q.n[2]!==1) continue;
    const [x,,z]=q.c;
    const foot=sample(q,9,24,13,28), rim=sample(q,12,19,20,21);
    const lip=sample(q,10,14,13,17), centre=sample(q,14,14,19,17);
    const h=1.2+.22*Math.sin(x*2+z);
    turned(x,z,-.08,.94,[[h-.44,.53,foot],[h-.21,.9,rim],[h,.78,lip]],centre);
  }
  return quads.filter(q=>!sources.has(q));
}

// The black, painted doorway was flush with the return camera. Set it
// against the back face of the existing two-block recess instead.
function landing(grid,quads,kit,prepare) {
  const {paint,post,beam}=kit;
  if (grid.tile(12,14,2)!==108 || grid.tile(12,13,2)!==100 || !grid.anyPassable(12,14)) return quads;
  const door=quads.find(q=>!q.solid && !q.detail && q.atlas===0 && q.n[2]===1 &&
    q.c[0]===25 && q.c[1]===1 && q.c[2]===30);
  const stone=paint(24,3,29,3,3,29,28), dark=paint(24,1,29,5,24,27,29);
  const brass=paint(113,8,17,10,1,22,5), light=paint(113,8,17,11,15,21,23);
  if (!door || !stone || !dark || !light || !paint(25,2,29)) return quads;
  // The original lintel texture is also on the soffit, turned sideways.
  // Its black lower portion leaves a one-sided notch above the setback.
  // Line both faces from the same unbroken stone as the inner jambs.
  kit.face([25,1.985,28],[1,0,0],[0,0,1],[0,-1,0],2,2.015,stone);
  kit.face([25,1.985,30.015],[1,0,0],[0,1,0],[0,0,1],2,1.4,stone);
  beam([23.8,2.09,30.08],[26.2,2.09,30.08],.17,.16,brass);
  for (const x of [23.64,26.36]) {
    post(x,30.13,0,2.76,.47,.41,stone);
    for (const y of [.03,.32,2.34,2.56]) post(x,30.13,y,y+.13,.62,.53,brass);
    pearl(kit,x,1.48,30.48,brass,light);
    pearl(kit,x===23.64?24.12:25.88,1.2,29.06,brass,light);
    beam([x,2.51,30.21],[25,3.26,30.21],.31,.41,dark);
  }
  return quads.map(q=>q===door ? prepare({...q, decal:true, detail:true,
    p:q.p.map(([x,y])=>[x,y,28.04])}) : q);
}

function terrace(grid,kit,limb) {
  if (grid.tile(13,8,2)!==173 || grid.tile(3,13,0)!==1576 || grid.tile(14,22,0)!==1559) return;
  const {paint,beam,post,turned}=kit;
  const stone=paint(27,0,19,2,2,30,28), dark=paint(11,1,24,3,5,29,24);
  const bronze=paint(27,1,18,9,3,23,9), gold=paint(27,1,18,10,1,22,4);
  const light=paint(27,1,18,11,15,21,23);
  if (!stone || !dark || !light) return;

  // A fan of ribs behind e10, above the pearl relief and clear of all
  // the walrus's forms. The landing narrows to six blocks at the south.
  for (const s of [-1,1]) {
    const x=29+s*2.75;
    turned(x,20.2,0,.37,[[.31,.37,dark],[.44,.26,gold],[3.7,.21,stone],
      [3.82,.34,bronze],[4.06,.36,gold]],bronze);
    for (let i=0;i<3;i++)
      limb([[x,3.81,20.2,.17],[x-.58*s,4.54+i*.32,20.2-i*.48,.14],
        [29,5.04+i*.48,20.2-i*.98,.1]],i===1?gold:stone,8);

    const u=29+s*2.95;
    for (const z of [36.44,41.4]) {
      post(u,z,0,3.15,.26,.48,dark);
      for (const h of [.18,1.01,2.79]) post(u,z,h,h+.13,.39,.57,bronze);
      limb([[u,2.84,z,.31],[u-s*.64,3.8,z,.29],[29+s*1.39,4.34,z,.24],
        [29,4.65,z,.19]],stone,8);
      beam([u,2.73,z],[u-s*.48,2.73,z],.15,.14,bronze);
      pearl(kit,u-s*.45,2.27,z,gold,light);
    }
    for (const y of [.22,1.06]) beam([u,y,36.4],[u,y,45.87],.18,.1,bronze);
  }

  // The left turn is hidden until the last step of the narrow walk.
  // A double hanging light picks it out from either side of the corner.
  for (const x of [6.25,9.75]) {
    post(x,22.13,0,3.73,.24,.21,dark);
    beam([x,3.03,22.13],[x,3.03,22.66],.12,.12,bronze);
    pearl(kit,x,2.58,22.59,gold,light);
    beam([x,2.44,22.13],[x,3.66,23.47],.19,.19,stone);
    beam([x,3.66,23.47],[x,3.66,31.99],.23,.24,dark);
  }
  for (const z of [23.47,27.66,31.82]) beam([6.05,3.73,z],[9.95,3.73,z],.21,.28,bronze);
}
