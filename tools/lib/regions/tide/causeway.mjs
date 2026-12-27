import { wood } from './wood.mjs';

// The mechanism above the landing, the shrine's aureole, and the
// surviving hoists in the flooded galleries share a pierced bronze ring.
function wheel({limb},x,y,z,r,across,metal,rim,hub) {
  const p=(i,d,t,w)=>{
    const a=Math.PI*i/12, u=r*d*Math.sin(a), v=r*d*Math.cos(a);
    return across?[x+t*r,y+v,z+u,r*w]:[x+u,y+v,z+t*r,r*w];
  };
  for (let i=0;i<24;i+=3) {
    const arc=(d,t,w)=>[0,1,2,3].map(j=>p(i+j,d,t,w));
    limb(arc(1,0,.086),metal,6);
    limb(arc(.89,0,.044),rim);
    limb([p(i,.12,0,.067),p(i,.66,0,.044),p(i,1,0,.063)],rim);
    limb([p(i,1,0,.078),p(i,1.17,0,.065)],hub,6);
  }
  limb([p(0,0,-.21,.126),p(0,0,-.08,.21),p(0,0,.08,.21),p(0,0,.21,.126)],hub,8);
}

export function causeway(id,grid,quads,kit,prepare) {
  if (!grid?.tile || !quads.length) return;
  const tool={...kit,...wood(quads,prepare)};
  if (id===10) stations(grid,tool);
  if (id===124) galleries(grid,tool);
  if (id===125) basilica(grid,tool);
}

function stations(grid,kit) {
  if (grid.tile(31,8,1)!==3556 || grid.tile(13,92,2)!==152 || grid.tile(13,45,0)!==8000) return;
  const {beam,post,limb,paint,lamp,face}=kit;
  const brass=paint(9,8,175,14,14,18,18), steel=paint(27,0,159,14,2,18,6);
  const iron=paint(27,0,191,8,20,12,24), white=paint(69,146,17,20,2,24,6);
  const rope=paint(17,146,163,8,20,12,24);
  if (!brass || !steel || !iron || !white || !rope) return;

  // Inverted trusses of the upper gallery; each beam spans both
  // approach cells. Across the open platform the columns are confined
  // to the outer margins of the stonework.
  for (const x of [34,41,47,53,59,65]) {
    for (const s of [-1,1]) {
      const z=18+s*1.96;
      post(x,z,138,143.21,.41,.24,iron);
      for (const h of [138.2,139.3,141,142.81]) post(x,z,h,h+.16,.46,.31,brass);
      beam([x,140.93,z],[x,142.6,18+s*.38],.33,.23,steel);
      if (x!==65) beam([x,143,z],[x+(x===34?7:6),143,z],.26,.33,steel);
    }
    beam([x,142.71,16],[x,142.71,20],.38,.38,iron);
    post(x,18,141.87,142.78,.11,.11,brass);
    lamp(x,141.03,18,iron,white);
  }
  for (const z of [3,8.5,14]) {
    for (const x of [60.06,63.94]) {
      post(x,z,138,142.1,.25,.36,iron);
      beam([x,140.36,z],[62,142.09,z],.26,.28,steel);
      beam([x,139.14,z-2.7],[x,139.14,z+1.98],.19,.13,brass);
    }
    beam([60,142,z],[64,142,z],.19,.43,iron);
    face([62,141.83,z-.16],[1,0,0],[0,0,1],[0,-1,0],2.9,.32,white,true);
  }

  // A pair of sheaves and the countershaft. Cables follow the very
  // same diagonal as the lift, well outside all passenger seats.
  for (const x of [23.4,30.6]) {
    for (const z of [12.67,15.52]) {
      post(x,z,138,145.2,.45,.63,iron);
      post(x,z,138.14,138.59,.68,.92,steel);
      beam([x,139.16,z],[x,144.27,15.49],.19,.3,brass);
    }
    wheel(kit,x,143.21,15.62,2.34,true,steel,brass,iron);
    limb([[x,145.39,16.39,.111],[x,142.68,19.8,.11],[x,5.44,154,.11]],rope,6);
    post(x,154,.25,5.62,.41,.41,iron);
    wheel(kit,x,4.44,153.86,1.28,true,steel,brass,iron);
  }
  beam([22.47,143.21,15.62],[31.53,143.21,15.62],.34,.34,steel);
  beam([22.47,144.9,13],[31.53,144.9,13],.51,.61,iron);

  // Lower station, past the moving platform. Alternate glazed ceiling
  // panels and exposed service pipes along the narrow exit passage.
  for (const x of [26.04,27.96]) {
    for (const y of [.22,2.53,3.65])
      limb([[x,y,178,.092],[x,y,192,.092],[x,y+.88,194,.081]],y===2.53?brass:steel,6);
    for (const z of [179,183,187,191,193.6]) {
      post(x,z,0,4.05,.23,.29,iron);
      beam([x,2.63,z],[27,3.33,z],.18,.2,steel);
    }
  }
  for (const z of [180,184,188,192]) {
    face([27,3.8,z-1.94],[1,0,0],[0,0,1],[0,-1,0],1.92,3.93,iron);
    face([27,3.63,z-.91],[1,0,0],[0,0,1],[0,-1,0],.84,1.82,white,true);
    for (const s of [-1,1]) beam([27+.51*s,3.59,z-1],[27+.51*s,3.59,z+1],.15,.16,brass);
  }
  for (const z of [159,166,175]) {
    const half=z===159?.98:3;
    beam([27-half,5.36,z],[27+half,5.36,z],.32,.46,steel);
    for (const s of [-1,1]) {
      const x=27+half*s;
      post(x,z,2.54,5.42,.32,.46,iron);
      beam([x,3.66,z],[x-s*.83,5.17,z],.2,.27,brass);
    }
    lamp(27,4.31,z,iron,white);
  }
}

function basilica(grid,kit) {
  if (grid.tile(18,11,2)!==173 || grid.tile(3,16,0)!==1576 || grid.tile(14,22,0)!==1559) return;
  const {paint,limb,turned,post,beam,lamp}=kit;
  const marble=paint(29,0,17,1,4,30,27), dark=paint(9,0,29,24,18,30,25);
  const gilt=paint(27,1,18,26,2,30,6), glow=paint(27,1,18,19,7,23,12);
  const grey=paint(13,12,31,2,8,6,12);
  if (!marble || !dark || !gilt || !glow || !grey) return;
  // A raised semicircle following the white blocks behind the merchant.
  // The original reliefs and pearl lights on the low wall stay visible.
  const apse=[[18.3,20,3.91],[21.6,16.9,5.91],[25,15,5.91],
    [29,15,3.91],[33,15,5.91],[36.7,17.41,7.91],[38.42,21.24,9.91]];
  let last;
  for (const [i,[x,z,y]] of apse.entries()) {
    const h=15.8-Math.abs(i-3)*1.47;
    turned(x,z,y,.93,[[y+.35,.93,dark],[y+.49,.76,gilt],[y+.71,.54,marble],
      [h-.58,.39,marble],[h-.39,.62,gilt],[h,.81,grey]],grey);
    for (const d of [-1,1]) limb([[x+d*.45,y+.58,z+.37,.076],
      [x+d*.31,h-.53,z+.29,.056]],gilt,6);
    if (last) {
      const [u,v,t]=last;
      for (const offset of [0,-.78]) limb([[u,t+offset,v,.32],
        [(x+u)/2,1+(h+t)/2+offset,(z+v)/2,.28],[x,h+offset,z,.32]],offset?gilt:marble,8);
    }
    turned(x,z,h,.63,[[h+.43,.46,gilt],[h+1.65,.05,marble]],gilt);
    last=[x,z,h];
  }
  wheel(kit,29,9.14,17.54,3.57,false,dark,gilt,grey);
  beam([29,4.3,15.32],[29,14.93,15.32],.37,.42,grey);
  beam([29,9.14,14.52],[29,9.14,17.76],.66,.66,gilt);
  for (const s of [-1,1]) {
    const x=29+s*3.94;
    limb([[x,4,18,.47],[x,7.36,18,.41],[29+s*2.16,12.15,18,.32],
      [29,13.28,17.33,.16]],marble,8);
    lamp(x,6.44,18.52,gilt,glow);
    for (const z of [38.47,43.3]) {
      const u=29+s*2.9;
      beam([u,3.75,z],[u-s*1.31,4.35,z],.29,.24,marble);
      post(u-s*1.31,z,3.73,4.33,.086,.086,gilt);
      lamp(u-s*1.31,2.89,z,dark,glow);
    }
  }
  // Carry the paired brass edging round the corner into the lift lobby.
  for (const s of [-1,1]) {
    const z=23+s*.97;
    beam([10.2,1,z],[21.94,1,z],.12,.1,gilt);
    for (const x of [12,16,20]) {
      post(x,z,.03,3.54,.23,.24,dark);
      beam([x,2.64,z],[x,3.47,23],.16,.17,gilt);
    }
    const x=8+1.95*s;
    for (const z of [25,29,32]) {
      post(x,z,.06,4.19,.26,.36,grey);
      beam([x,2.66,z],[8,4.17,z],.25,.28,marble);
      lamp(x-s*.45,2.37,z,gilt,glow);
    }
  }
}

function galleries(grid,kit) {
  if (grid.tile(53,4,0)!==1555 || grid.tile(41,24,0)!==1563 || grid.tile(12,32,0)!==1561) return;
  const {limb,beam,post,paint,lamp}=kit;
  const stone=paint(103,12,73,14,26,18,30), brass=paint(63,1,78,14,20,18,24);
  const timber=paint(51,1,74,8,26,12,30), cord=paint(103,8,59,7,25,14,31);
  const blue=paint(11,8,49,14,20,18,24), light=paint(37,0,89,14,8,18,12);
  const copper=paint(63,10,71,20,2,24,6);
  if (!stone || !brass || !timber || !cord || !blue || !light || !copper) return;

  // Bent timbers mark the four turns in the approach from 118 and 123.
  // At the mouth of each cutting the lights face the next opening.
  const collar=(x,z,along,glass)=>{
    for (const s of [-1,1]) {
      const point=(u,h,v,w)=>along?[x+v,h,z+u*s,w]:[x+u*s,h,z+v,w];
      limb([point(1,.18,0,.16),point(1,2.46,0,.21),point(.81,3.21,0,.19),
        point(.34,3.66,0,.21),point(0,3.72,0,.21)],timber,6);
      limb([point(.94,1.5,0,.08),point(.91,2.49,.49,.09),
        point(.98,3.19,1.19,.043)],copper,6);
      for (const h of [.36,2.39]) limb([point(1,h,0,.23),point(1,h+.13,0,.23)],brass,6);
    }
    if (glass) lamp(x,2.56,z,stone,glass);
  };
  for (const x of [109.39,113.54]) collar(x,9,true,x<110?blue:null);
  for (const x of [107,105,83,71]) {
    const [from,to]=x===107?[11,20]:x===105?[27,39]:x===83?[45,57]:[63,75];
    for (let z=from;z<=to;z+=4) collar(x,z,false,(z-from)%8?null:blue);
    for (const s of [-1,1])
      limb([[x+s*.98,1.1,from-1,.07],[x+s*.98,1.1,to+1,.07]],brass,6);
  }
  for (const [x,z] of [[106.24,9],[104.32,23.46],[83,40.32],[71,58.26]]) {
    post(x,z,2.4,4.8,.16,.16,timber);
    lamp(x,2.26,z,stone,blue);
    lamp(x,3.43,z,stone,blue);
  }
  for (const [left,right,z] of [[78,112,42],[68,98,60]]) {
    for (let x=left+2;x<=right-2;x+=6) {
      for (const s of [-1,1]) {
        const w=z+s*2;
        beam([x,3.14,w],[x,5.16,z],.31,.36,timber);
        beam([x,4.11,w],[x,4.11,z+.86*s],.17,.17,brass);
      }
      if (x+6<right) {
        limb([[x,5.03,z,.1],[x+3,4.19,z,.08],[x+6,5.03,z,.1]],cord);
        lamp(x+3,3.26,z,stone,light);
      }
    }
  }

  // A timber loading bay straddles the fork between the two eastern
  // returns. Hang the pulley above the change of direction, with no
  // props on either row of the walk from 123.
  for (const x of [103.5,109.75,114.25]) {
    for (const z of [21.89,26.11]) {
      const s=z<24?1:-1;
      post(x,z,.23,5.13,.39,.44,timber);
      for (const y of [.54,2.28,4.66]) post(x,z,y,y+.16,.48,.51,brass);
      beam([x,2.62,z],[x,4.73,z+1.43*s],.24,.22,timber);
      lamp(x,2.43,z+s*.4,stone,blue);
    }
    beam([x,4.86,21.72],[x,4.86,26.28],.52,.49,timber);
  }
  for (const z of [23.39,24.61]) beam([102,5.18,z],[115.6,5.18,z],.33,.42,brass);
  wheel(kit,107,4.13,24,1.12,false,stone,copper,timber);

  // At the western end of the basin an exposed winding drum feeds
  // the two cranes. Its hanging ropes run along the face of the cliff,
  // high and clear of the chest recess and the crab patrol.
  for (const z of [80.42,91.52]) {
    post(6.17,z,2.24,11.41,.69,.73,timber);
    beam([6.34,3.39,z],[10.41,7.52,z],.54,.41,timber);
    beam([6.21,7.42,z],[11.71,7.42,z],.73,.52,brass);
    beam([6.22,11.33,z],[11.44,7.64,z],.22,.26,copper);
    lamp(11.3,6.44,z,stone,light);
  }
  beam([6.02,7.55,86],[10.17,7.55,86],.89,.97,timber);
  beam([9.44,7.55,80.35],[9.44,7.55,91.65],.62,.57,stone);
  wheel(kit,9.76,7.55,86,3.66,true,brass,copper,timber);
  for (const z of [81.51,90.49]) {
    const side=z<86?-1:1;
    limb([[6.56,3.21,z,.13],[6.85,7.45,z,.13],[7.1,11.16,z,.13],
      [9.51,11.4,86+side*.56,.13],[16.1,9.41,86+side*.65,.13],
      [25.47,8.65,86+side*.84,.13],[39,9.71,87+side,.13]],cord,6);
  }

  // A pair of derelict overhead travelling cranes anchors the long
  // north wall of the basin. Keep the hooks above the giant patrols.
  for (const x of [43,85]) {
    const wall=x===43?74:76;
    for (const u of [x-4,x+4]) {
      post(u,wall+.08,1.46,12.42,.65,.31,timber);
      limb([[u,5.13,wall+.31,.31],[u,7.78,77.46,.42],[u,9.28,83.26,.36],
        [u,9.59,89.01,.24]],timber,6);
      beam([u,9.41,wall+.16],[u,9.41,89.2],.39,.56,stone);
      limb([[u,12.11,wall,.096],[u,9.78,88,.096]],cord);
      for (const h of [4.44,6.71,8.19,11.62]) post(u,wall+.11,h,h+.16,.82,.51,brass);
      lamp(u,3.21,wall+.46,stone,light);
    }
    beam([x-4.52,9.5,87],[x+4.52,9.5,87],.47,.56,brass);
    wheel(kit,x,9.45,87,1.76,true,timber,brass,stone);
    for (const s of [-1,1]) post(x+s*.33,88.67,6.01,9.62,.08,.08,cord);
    limb([[x-.33,6.1,88.67,.15],[x,5.78,88.67,.16],
      [x+.42,6.11,88.67,.13],[x+.47,6.44,88.67,.035]],stone,6);
  }

  // The tall, four-cell-wide hall leads to the lift temple. A succession
  // of stepped arches grows lighter towards the doorway. No columns
  // touch the deck, which widens one cell at the north end.
  let last;
  for (const [i,z] of [72,65,58,51,44,37,32].entries()) {
    const mid=z<40?25:24, h=9.66-i*.45, apex=[mid,h,z,.61];
    if (last) limb([last,apex],stone,6);
    for (const s of [-1,1]) {
      const x=s<0?19.88:2*mid-19.88;
      post(x,z,.04,h-3.15,.56,.71,stone);
      for (const y of [.32,1.15,h-3.44]) post(x,z,y,y+.19,.72,.86,brass);
      limb([[x,h-3.23,z,.58],[x-s*.49,h-1.96,z,.49],
        [mid+s*2.33,h-1.19,z,.49],apex],copper,8);
      limb([[x,h-3.5,z,.14],[x-s*1.02,h-2.02,z,.17],
        [mid+s*1.9,h-1.54,z,.18],[mid,h-.59,z,.19]],brass,6);
      if (i%2===0) {
        const u=x-s*.64;
        beam([x,3.72,z],[u,3.72,z],.2,.25,brass);
        lamp(u,2.77,z,stone,light);
      }
    }
    last=apex;
  }
}
