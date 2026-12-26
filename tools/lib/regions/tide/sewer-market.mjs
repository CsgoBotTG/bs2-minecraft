import { sample, workshop } from '../../workshop.mjs';
import { wood } from './wood.mjs';

// Billingsgate, before the stalls. The two roofs face the market, the
// long blue roof runs along the canal. Keep both transfer cells clear.
export function sewerMarket(mapId, grid, quads, picture, prepare) {
  if (mapId!==25 || grid.w!==30 || grid.h!==30 || grid.tile(13,13,2)!==303 ||
      grid.tile(13,14,2)!==889) return quads;
  const shop = workshop(quads,picture,prepare);
  const {paint} = shop;
  const materials = {
    oak:paint(1,0,47,2,1,29,30),
    hull:paint(7,6,13,1,0,31,32),
    iron:paint(23,8,7,3,12,24,17),
    rope:paint(7,0,29,1,1,6,29),
    roof:paint(23,8,17),
    slate:paint(45,12,29),
    wall:paint(44,5,35),
    brick:paint(23,3,28),
    shutter:paint(31,3,28,5,1,13,10),
    sail:paint(7,5,34,10,14,22,21),
    brass:paint(7,1,34,8,20,15,27),
  };
  if (!Object.values(materials).every(Boolean)) return quads;
  const scene = {...shop,...wood(quads,prepare),...materials};
  storehouses(scene);
  barge(scene);
  nets(scene);
  return broadside(grid,quads,scene);
}

function storehouses({beam,post,face,lamp,roof,slate,wall,oak,hull,iron,brick,shutter,brass}) {
  // Tile the two pitched surfaces in the direction of their fall. The last
  // course covers the old right-angle joint at the lip of the building.
  const span = 3.99, length = Math.hypot(span,3.8);
  for (const x of [48,56]) {
    for (const s of [-1,1]) {
      const up=[-s*span/length,3.8/length,0];
      const n=[s*3.8/length,span/length,0];
      for (let z=28.6; z<46; z+=2) for (let i=0; i<3; i++)
        face([x+s*span*(1-i/3),12.04+3.8*i/3,z],[0,0,-s],up,n,2,length/3,slate);
      beam([x+s*3.86,12.04,46.6],[x,15.84,46.6],.25,.25,oak);
    }
    beam([x,15.88,27.54],[x,15.88,46.71],.29,.21,iron);
    for (let i=0; i<9; i++)
      face([x,12+.42*i,46.07],[1,0,0],[0,1,0],[0,0,1],7.93-i*.88,.42,wall);
    post(x,46.16,12,15.68,.22,.21,hull);
    beam([x-3.98,11.9,46.14],[x+3.93,11.9,46.14],.37,.32,hull);
  }
  // Timber frame and shuttered loft windows on the bare west wall.
  for (const z of [28.2,33.2,38.2,42.2,45.84]) {
    post(43.93,z,.12,12.04,.36,.33,hull);
    beam([43.78,8.48,z],[43.78,10.06,z+1.6*(z<38?1:-1)],.17,.23,oak);
  }
  for (const y of [2.03,6.12,10.09,12])
    beam([43.92,y,28],[43.92,y,46.18],.29,.26,hull);
  for (const z of [30.7,35.7,40.2]) {
    for (const sign of [-1,1])
      face([43.89,6.74,z+.5*sign],[0,0,1],[0,1,0],[-1,0,0],.99,2.2,shutter);
    for (const h of [6.69,8.94]) beam([43.77,h,z-1.22],[43.77,h,z+1.22],.32,.16,oak);
    for (const s of [-1,0,1]) post(43.82,z+s,6.7,9.04,.17,.13,hull);
  }

  // The door in the brick building is the route back to the sewer. The
  // initial view of it is from across the yard between two fish baskets.
  for (let i=0; i<8; i++) {
    for (let k=0; k<7; k++) for (const s of [-1,1]) {
      const y=8.04+k*.68, z=14.1+s*(14.1-2*k);
      const slope=Math.hypot(2,.68);
      face([21+2*i,y,z],[s,0,0],[0,.68/slope,-s*2/slope],
        [0,2/slope,s*.68/slope],2,slope,roof);
    }
  }
  for (const [x,s] of [[20,-1],[36,1]]) {
    for (let k=0; k<7; k++) for (let j=k; j<14-k; j++)
      face([x+s*.02,8+.68*k,1.1+2*j],[0,0,-s],[0,1,0],[s,0,0],2,.68,brick);
    for (const end of [0.19,28.1])
      beam([x+s*.09,8.04,end],[x+s*.09,12.8,14.1],.21,.28,hull);
  }
  beam([20,12.82,14.1],[36,12.82,14.1],.36,.41,iron);
  for (const x of [20.2,35.8]) post(x,28.06,.04,8,.35,.32,hull);
  beam([19.81,8,28.29],[36.19,8,28.29],.37,.43,hull);
  for (const x of [25.71,28.29]) {
    post(x,28.08,.04,3.44,.37,.31,hull);
    beam([x,3.08,28.17],[x,3.9,29.24],.16,.19,oak);
  }
  for (let i=0; i<5; i++)
    beam([25.1,4.29-i*.1,28.18+i*.34],[28.9,4.29-i*.1,28.18+i*.34],.14,.36,roof);
  beam([24.98,3.8,29.73],[29.02,3.8,29.73],.16,.18,hull);
  beam([24.28,3.69,28],[24.28,3.69,29.06],.08,.13,iron);
  lamp(24.28,2.76,28.94,iron,brass);
}

function barge({beam,post,limb,turned,hull,oak,iron,rope,sail}) {
  // The hull is several cells deep. The mast steps into the existing
  // raised deck. The monkey's landing at x=7 and the y=7 trigger strip
  // stay entirely outside the shrouds.
  limb([[3.02,11.93,31,.49],[3.02,16,31,.38],[3.02,22.2,31,.24]],oak,8);
  for (const h of [12.4,16,19.1,21.8])
    turned(3.02,31,h,.43,[[h+.15,.43,iron]],iron);
  for (const [h,span] of [[16.1,7.8],[19.25,5.3]]) {
    beam([3.44,h,31-span],[3.44,h,31+span],.31,.27,hull);
    for (let i=-3; i<=3; i++) {
      const z=31+span*i/4;
      // Short lengths of furled canvas gathered below each yard.
      beam([3.44,h-.28,z-span/8],[3.44,h-.28,z+span/8],.44,.39,sail);
      post(3.44,z,h-.55,h+.14,.51,.092,rope);
    }
    for (const s of [-1,1])
      limb([[3.05,h+2.35,31,.047],[3.4,h+.65,31+s*span*.62,.05],
        [3.44,h,31+s*span,.046]],rope);
  }
  for (const [x,z,h] of [[1,22.4,12],[2.5,43,12],[7.87,40.56,8],[6.9,32.62,6]])
    limb([[x,h,z,.064],[(x+3)/2,10.22+h/2,(z+31)/2,.057],[3.02,21.83,31,.05]],rope);
  for (const z of [40.31,42.55,45.88,47.73]) post(7.84,z,7.97,9.21,.27,.25,oak);
  for (const y of [8.44,9.11]) beam([7.84,y,40.14],[7.84,y,47.97],.22,.13,hull);
  // Raised rubbing strakes and stout ribs wrap the stern.
  for (const y of [1.01,5.98,7.97]) {
    beam([8.08,y,40],[8.08,y,48.1],.22,.26,hull);
    beam([6.13,y,48],[8.13,y,48],.22,.26,hull);
  }
  for (const z of [40.3,42.49,45.79,47.67]) post(8.09,z,.08,8.09,.24,.31,oak);
}

// The two drying nets hang high enough for the chase through the alley.
// Use diagonal cords, a weighted hem and knots at the mounting points.
function nets({limb,beam,post,face,lamp,hull,rope,oak,iron,brass,shutter}) {
  for (const z of [11,18,25]) {
    post(19.96,z,2.7,7.99,.23,.26,hull);
    beam([19.88,4.35,z],[18.58,5.63,z],.18,.19,oak);
    beam([20,5.6,z],[18.19,5.6,z],.18,.16,hull);
    post(18.47,z,5.34,5.76,.25,.23,rope);
  }
  for (const y of [2.74,5.68,7.97]) beam([19.92,y,9.99],[19.92,y,28.13],.19,.25,hull);
  for (const z of [14.5,21.5]) {
    for (const s of [-1,1]) {
      face([19.89,2.84,z+s*.64],[0,0,1],[0,1,0],[-1,0,0],1.27,2.13,shutter);
      post(19.82,z+s*1.35,2.71,5.11,.16,.17,oak);
      beam([19.83,3.91+s*1.15,z-1.53],[19.83,3.91+s*1.15,z+1.53],.29,.21,oak);
    }
    const knot=(i,j,r)=>[18.5+j*.29,5.55-j*1.94-.64*(1-((i-6)/6)**2),z+(i-6)*.56,r];
    for (const j of [0,1]) limb([0,3,6,9,12].map(i=>knot(i,j,.055)),rope);
    for (let i=0; i<=12; i++) {
      for (const s of [-1,1]) {
        const a=i+s*2;
        if (a>=0 && a<=12) limb([knot(i,0,.026),knot(a,1,.026)],rope);
      }
      if (i%2===0) {
        const [x,y,v]=knot(i,1,0);
        post(x,v,y-.17,y+.02,.13,.14,iron);
      }
    }
  }
  beam([18.48,5.56,11],[18.48,4.07,11],.06,.08,iron);
  lamp(18.48,3.14,11,iron,brass);

  // The wooden facade opposite the cart is very long at eye level.
  // Repeat the upper shutter detail and add a sheltered loading bay.
  for (const x of [44.34,48,51.83,56.09,59.7]) {
    post(x,46.01,.12,11.98,.34,.18,hull);
    beam([x,3.37,46.04],[x,4.23,47.48],.17,.23,oak);
    beam([x,4.76,46.08],[x,4.16,47.96],.18,.27,hull);
  }
  for (let i=0; i<10; i++) {
    const x=45.01+i*1.55;
    beam([x,4.93,46.04],[x,4.33,47.93],1.55,.14,i%2 ? oak : hull);
  }
  for (const h of [2.1,4.14,6.53,9.16])
    beam([44.24,h,h===4.14?47.94:46.05],[59.84,h,h===4.14?47.94:46.05],.19,.17,hull);
  for (const x of [46.1,50.02,54.1,58.17]) {
    face([x,6.6,46.09],[1,0,0],[0,1,0],[0,0,1],2.22,2.43,shutter);
    post(x,46.15,6.61,9.11,.12,.13,oak);
    beam([x-1.03,6.69,46.16],[x+1.03,8.94,46.16],.16,.17,hull);
  }
  lamp(56.09,3.1,47.9,iron,brass);
}

// Tile 695 is the side view of a blue gun. The VR renderer wraps it around
// several wall segments. Retain the three painted gun positions and turn
// them outwards, with a deck behind the row of ports.
function broadside(grid,quads,{beam,post,limb,face,oak,hull,rope,iron,brass}) {
  if (![16,20,25].every(z=>grid.tile(4,z,2)===695)) return quads;
  const panels=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[0]>=8 && q.c[0]<=10 && q.c[2]>20 && q.c[2]<54);
  const cannon=panels.find(q=>q.c[0]>9.9 && q.c[1]===3 && q.c[2]===33);
  if (!cannon || panels.length!==80) return quads;
  const barrel=sample(cannon,2,12,16,19), bore=sample(cannon,25,25,30,31);
  for (let i=0; i<16; i++) {
    const z=21+i*2;
    face([9.84,.01,z],[0,0,-1],[0,1,0],[1,0,0],2,2,hull);
    face([9.83,2.01,z],[0,0,-1],[0,1,0],[1,0,0],2,1.87,oak);
    beam([4,3.84,z],[9.86,3.84,z],.17,2,oak);
  }
  for (const h of [.48,1.94,3.83,4.98]) beam([9.83,h,20],[9.83,h,52],.26,.19,hull);
  for (const z of [20.11,23.76,27.78,31,34.99,38.99,43,47.15,51.89]) {
    post(9.78,z,.04,5.14,.36,.33,hull);
    for (const y of [1.71,4.67]) post(9.78,z,y,y+.15,.41,.38,rope);
  }
  for (const z of [33,41,51]) {
    face([9.88,2.21,z],[0,0,-1],[0,1,0],[1,0,0],1.48,1.45,bore);
    for (const s of [-1,1]) post(9.86,z+s*.8,2.18,3.78,.26,.17,iron);
    limb([[9.31,2.96,z,.42],[10.23,3.12,z,.36],[11.68,3.2,z,.33]],barrel,8);
    for (const x of [10.26,11.47])
      limb([[x-.07,3.15,z,.398],[x+.07,3.15,z,.398]],brass,8);
    limb([[11.67,3.2,z,.24],[11.7,3.2,z,.24]],bore,8);
  }
  for (const z of [23,27,35,39]) {
    const ring=i=>[9.98,2.05+.71*Math.sin(i*Math.PI/6),z+.75*Math.cos(i*Math.PI/6),.115];
    limb(Array.from({length:13},(_,i)=>ring(i)),rope,6);
    limb([[9.96,4.95,z+.3,.07],[9.99,3.45,z+.3,.068],ring(2)],rope);
  }
  for (const [z,s] of [[20,-1],[52,1]]) {
    for (let i=0; i<3; i++)
      face([4.99+1.94*i,.02,z],[s,0,0],[0,1,0],[0,0,s],1.94,3.82,hull);
    for (const y of [3.83,4.98]) beam([4.01,y,z],[9.95,y,z],.19,.21,hull);
    post(4.14,z,.07,5.11,.28,.26,hull);
  }
  return quads.filter(q=>!panels.includes(q));
}
