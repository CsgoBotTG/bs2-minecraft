import { workshop } from '../../workshop.mjs';
import { wood } from './wood.mjs';

// The hull, gangplank, existing sails and cabins are already in place.
// Sample only the static faces that survived those passes.
export function erebusScenery(id,grid,quads,picture,prepare) {
  const kit=workshop(quads,picture,prepare);
  const {limb}=wood(quads,prepare);
  function line(a,b,dip,r,mat) {
    const points=Array.from({length:7},(_,i)=>{
      const t=i/6;
      return [a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t-4*t*(1-t)*dip,a[2]+(b[2]-a[2])*t,r];
    });
    limb(points,mat);
  }
  // Flexible fabric, double sided. Follow the grain down the curved
  // sail, keeping all four texture corners on each panel.
  function cloth(a,b,c,d,[l,t,r,v],gain=1) {
    const [x,y,z]=b.map((n,i)=>n-a[i]), [u,w,h]=d.map((n,i)=>n-a[i]);
    quads.push(prepare({p:[a,b,c,d],n:[y*h-z*w,z*u-x*h,x*w-y*u],
      uv:[[l,t],[l,v],[r,v],[r,t]],atlas:0,solid:false,both:true,detail:true,decal:true,lampGain:gain}));
  }
  const rig={...kit,limb,line,cloth};
  if (id===13 && grid.tile(21,27,2)===8 && grid.tile(43,25,1)===3172) roadstead(rig);
  if (id===14 && grid.tile(14,29,2)===303 && grid.tile(63,29,2)===614) betweenDecks(rig,quads);
  if (id===15 && grid.tile(16,10,2)===608 && grid.tile(15,30,0)===2958) bilge(rig);
  return quads;
}

function roadstead(rig) {
  const {paint,limb,post,turned,beam,line,cloth,lamp}=rig;
  const canvas=paint(31,0,19,5,3,27,31), gold=paint(33,0,25,2,4,30,24);
  const oak=paint(35,0,39,0,1,30,14), iron=paint(31,0,47,9,17,26,31);
  const boards=paint(43,0,55,4,4,27,27), stone=paint(77,0,23,0,0,32,32);
  const pitch=paint(57,12,5,0,2,13,29), rope=paint(31,0,53,12,0,24,32);
  if (!canvas || !gold || !oak || !iron || !boards || !stone || !pitch || !rope) return;

  dockyard(rig,{oak,pitch,wood:boards,iron,gold,glass:canvas});

  // Jib on the existing stay between the bowsprit and the mainmast.
  // Its belly catches the light broadside from the distant causeway.
  const sail=(u,v)=>{
    const z=5+25*u, height=1+16.1*u;
    return [38+.62+4.31*Math.sin(v*Math.PI)*Math.sin(u*2.51),
      4.55+17.7*u-height*v+1.63*v*Math.sin(u*Math.PI),z-1.21*v];
  };
  for (let i=0;i<10;i++) {
    const u=i/10,b=(i+1)/10;
    for (let j=0;j<5;j++) {
      const v=j/5,t=(j+1)/5;
      cloth(sail(u,v),sail(u,t),sail(b,t),sail(b,v),canvas,i%3===0?.83:1);
    }
    if (i%2===0) limb(Array.from({length:6},(_,j)=>[...sail(u,j/5),.043]),rope);
  }
  for (const v of [0,1]) limb(Array.from({length:11},(_,i)=>[...sail(i/10,v),.082]),iron);
  line(sail(0,0),[38,3.55,1.34],.07,.072,iron);
  line(sail(1,0),[38,33.51,42],.61,.11,iron);
  for (const s of [-1,1]) line(sail(1,1),[38+s*8,1,28],.44,.079,rope);

  // Mizzen and a split pennant, behind the working helm and hatch.
  limb([[38,.92,63,.76],[38,8.9,64,.56],[38,17.44,64.51,.31],[38,21.54,64.91,.13]],oak,8);
  for (const s of [-1,1]) {
    line([38,17.44,64.51],[38+s*9.62,1.49,62.53],.54,.108,iron);
    line([38,8.9,64],[38+s*8.7,2.63,61],.3,.077,rope);
    post(38+s*8.7,61,2.65,3.24,.23,.23,iron);
    lamp(38+s*8.7,3.22,61,iron,canvas);
  }
  line([38,19.25,64.7],[38,31.85,42],1.31,.09,iron);
  limb([[37.95,9.7,63.8,.24],[34.45,11,68.7,.19],[31.24,12.84,74,.13]],oak,6);
  line([31.24,12.84,74],[38,18.8,64.63],.22,.07,rope);
  const aft=(u,v)=>[38-6.76*u+1.83*Math.sin(u*Math.PI)*Math.sin(v*Math.PI),
    9.57+3.13*u-v*(5.43+1.1*u)+v*Math.sin(u*Math.PI),64+9.95*u];
  for (let i=0;i<6;i++) for (let j=0;j<4;j++) {
    const u=i/6,v=j/4,a=(i+1)/6,b=(j+1)/4;
    cloth(aft(u,v),aft(u,b),aft(a,b),aft(a,v),canvas,j===3?.68:.86);
  }
  line(aft(0,1),aft(1,1),.32,.09,rope);
  line(aft(1,1),[32.7,2.08,66],.22,.08,rope);
  for (const s of [-1,1]) {
    const flag=(u,v)=>[38-8.36*u+v*u*3.42,20.12+.57*Math.sin(6*u)+s*1.28*(1-v),
      64.92+1.09*Math.sin(8*u)+u*4];
    for (let i=0;i<8;i++) {
      const a=i/8,b=(i+1)/8;
      cloth(flag(a,0),flag(a,1),flag(b,1),flag(b,0),i===1?gold:pitch);
    }
  }

  // Mooring tower on the seaward side of the entry. The bridge of the
  // beast lies farther west. Nothing crosses its line of attack.
  turned(82.23,47.13,-.28,2.13,[[.36,2.07,pitch],[.71,1.9,stone],[2.44,1.48,pitch],
    [2.76,1.58,stone],[3.14,1.61,iron],[3.29,1.41,gold]],iron);
  for (const a of [-1,1]) for (const b of [-1,1]) {
    const foot=[82.23+a*.92,3.23,47.13+b*.92,.29];
    const top=[82.23+a*.53,8.95,47.13+b*.53,.19];
    limb([foot,top],boards,6);
    limb([foot,[82.23-a*.53,8.95,47.13+b*.53,.11]],oak);
  }
  turned(82.23,47.13,8.44,.69,[[8.76,1.48,iron],[8.97,1.51,gold],[9.28,.91,oak]],oak);
  for (const s of [-1,1]) {
    lamp(82.23+s*.34,9.36,47.13,iron,canvas);
    lamp(82.23+s*.34,10.06,47.13,iron,canvas);
    post(82.23+s*.82,47.13,9.1,11.21,.13,.41,boards);
  }
  turned(82.23,47.13,10.95,.86,[[11.14,1.28,gold],[12.13,.29,iron],[12.91,.11,oak]],gold);

  // The plain white landing is navigable over its full width. The dark
  // sill and inset boards lie flush. The timbers are outboard of it.
  for (const [x,z0,z1] of [[56,23,51],[80,23,49]]) {
    for (const a of [x===56?.16:-.16,x===56?3.82:-3.82])
      post(x+a,(z0+z1)/2,.012,.061,.28,z1-z0,oak);
    for (let z=z0+1;z<z1;z+=4) {
      post(x+(x===56?2:-2),z,.013,.027,3.47,.27,iron);
      const u=x+(x===56?-.47:.47);
      post(u,z,-.36,1.51,.62,.53,boards);
      post(u,z,1.14,1.29,.72,.64,gold);
      if (z>z0+1) line([u,1.06,z-4],[u,1.06,z],.36,.058,iron);
    }
  }
  for (const z of [50.19,53.8]) post(83,z,.015,.044,13.85,.22,iron);
  for (let x=80.7;x<90;x+=1.43) post(x,52,.017,.041,1.29,3.36,rope);

  // Loading davits over the north quay. Keep the middle unobstructed
  // for Dagon at rows 11 and 12. The two outer cranes carry iron hooks.
  for (const x of [59.37,76.84]) {
    post(x,21.84,.24,11.83,.76,.78,boards);
    for (const y of [2.71,7.53,10.97]) post(x,21.84,y,y+.22,.93,.97,iron);
    beam([x,4.13,21.72],[x,7.78,26.23],.44,.49,oak);
    beam([x,6.21,21.72],[x,8.52,29.94],.46,.46,boards);
    line([x,11.21,21.84],[x,8.44,29.87],.24,.079,iron);
    limb([[x-.38,8.41,29.74,.46],[x+.38,8.41,29.74,.46]],gold,8);
    post(x,30.16,4.92,8.4,.1,.1,iron);
    limb([[x,5.08,30.16,.14],[x,4.36,30.16,.137],[x+.29,4.16,30.16,.11],
      [x+.58,4.27,30.16,.083],[x+.63,4.59,30.16,.045]],iron,6);
  }
}

// Three connected compartments. The silhouette above each hatch tells
// the player which end of the hold they have just reached.
function betweenDecks(rig,quads) {
  const {paint,post,beam,line,cloth,limb,turned,lamp,face}=rig;
  const canvas=paint(17,10,27,3,1,29,11), yellow=paint(125,4,51,16,1,20,11);
  const dark=paint(117,12,35,1,1,13,21), white=paint(117,12,35,20,11,24,18);
  const rope=paint(119,8,43,3,10,27,16), red=paint(77,0,49,2,2,23,23);
  const stripe=paint(77,0,45,1,1,31,12), oak=paint(19,4,25,0,16,32,31);
  const iron=paint(17,12,43,18,15,29,30), pine=paint(119,4,61,18,2,30,9);
  const timber=paint(31,8,9,4,18,16,30);
  if (!canvas || !yellow || !dark || !white || !rope || !red || !stripe || !oak || !iron || !pine || !timber) return;

  doors(rig,quads,{oak,teak:timber,gold:yellow,red,dark,ivory:canvas,iron,pine});

  // Gun deck. Shaped gunports set into the two outer bulkheads behind
  // the four existing carriages. No braces cross the aisle at eye level.
  for (const s of [-1,1]) {
    const x=25+s*10.91;
    for (const z of [47,53]) {
      const side=(u,b,h,w,d,m)=>post(x-s*u,z,b,h,w,d,m);
      side(0,.11,4.57,.21,5.74,timber);
      face([x-s*.13,1.07,z],[0,0,s],[0,1,0],[-s,0,0],3.11,2.46,dark);
      for (const a of [-1,1]) {
        post(x-s*.21,z+a*1.7,.68,3.72,.31,.32,iron);
        beam([x-s*.21,3.65,z+a*1.7],[x-s*.21,4.17,z+a*.68],.31,.29,oak);
        line([x-s*.24,1.14,z+a*1.74],[x-s*3.05,.73,z+a*.92],.43,.068,rope);
        post(x-s*.44,z+a*2.67,.11,5.56,.39,.44,oak);
      }
      side(.21,.63,.94,.43,4.01,iron);
      side(.21,4.02,4.32,.36,1.52,oak);
      for (const h of [2.78,3.11,3.44])
        side(.29,h,h+.29,.29,3.16,timber);
      line([x-s*.36,3.74,z],[x-s*1.72,5.51,z+.32],.41,.07,iron);
    }
    // Lash spare shot and powder bags to a suspended tray above the guns.
    const u=25+s*6.62;
    for (const z of [44,54]) for (const d of [-1,1])
      line([u+d*1.33,5.52,z],[u+d*1.04,3.44,z],.06,.086,rope);
    post(u,49,3.28,3.49,2.25,10.7,oak);
    for (const d of [-1,1]) post(u+d*1.06,49,3.45,3.72,.11,10.8,iron);
    for (let j=0;j<4;j++) {
      const v=45.42+2.33*j;
      limb([[u-.88,4.09,v,.39],[u-.61,4.08,v,.59],[u+.65,4.08,v,.59],
        [u+.9,4.08,v,.39]],j%2 ? canvas : pine,8);
      for (const d of [-1,1]) limb([[u+d*.27,4.08,v,.61],[u+d*.4,4.08,v,.61]],dark,8);
    }
  }

  // The mess has a crimson valance echoing its carpet. Alternate the
  // depth of the swags to leave the lights and tabletop in view.
  for (const s of [-1,1]) {
    const x=77+s*4.7;
    for (let j=0;j<3;j++) {
      const edge=(u,v)=>[x+s*.23*Math.sin(u*Math.PI),5.38-v*(.69+1.02*Math.sin(u*Math.PI)),
        36+j*7.54+7.54*u];
      for (let i=0;i<8;i++) for (const [a,b,mat] of [[0,.81,red],[.81,1,stripe]]) {
        const l=i/8,r=(i+1)/8;
        cloth(edge(l,a),edge(l,b),edge(r,b),edge(r,a),mat,i%2?.79:1.12);
      }
      line(edge(0,0),edge(1,0),.26,.063,yellow);
      limb([[x,5.27,36+j*7.54,.19],[x,4.29,36+j*7.54,.09],
        [x,3.98,36+j*7.54,.19]],yellow,6);
    }
  }
  // Brass wheel hung over the centre of the mess, between the old lamps.
  const wheel=(i,r,h,w)=>[77+r*Math.cos(i*Math.PI/8),h,47+r*Math.sin(i*Math.PI/8),w];
  limb(Array.from({length:17},(_,i)=>wheel(i,2.18,3.99,.13)),oak,6);
  for (let i=0;i<16;i+=2) {
    const [x,,z]=wheel(i,2.18);
    limb([wheel(i,.11,4.19,.09),wheel(i,2.38,3.98,.084)],yellow,6);
    if (i%4===0) line([x,4,z],[77,5.57,47],.22,.056,iron);
    turned(x,z,3.86,.12,[[4.08,.19,yellow],[4.13,.17,dark],[4.44,.11,canvas]],white);
    for (const s of [-1,1]) face([x,4.43,z+.031*s],[s,0,0],[0,1,0],[0,0,s],.095,.19,canvas,true);
  }

  // Cargo and sleeping quarters. Stretch the canvas of three hammocks
  // between the beams above the bunks. Their ropes stay off the patrol.
  for (const [x,z] of [[121.29,22],[132.72,22],[120.42,51.77]]) {
    const sling=(u,v)=>[x+v*(.29+Math.sin(u*Math.PI)*.77),
      4.65-1.33*Math.sin(u*Math.PI)+v*v*.43,z+u*6.89];
    for (let i=0;i<8;i++) for (const s of [-1,1]) {
      const a=i/8,b=(i+1)/8;
      cloth(sling(a,0),sling(a,s),sling(b,s),sling(b,0),canvas,.75+.18*s);
    }
    for (const s of [-1,1]) {
      limb(Array.from({length:9},(_,i)=>[...sling(i/8,s),.074]),rope);
      for (const u of [0,1]) line(sling(u,s),[x,5.57,z-.58+8.04*u],.03,.061,dark);
    }
  }
  // A second skin over the cut-off baggage tiles along the patrol room.
  // Match the stock volumes, omitting the one-tile opening at x=66.
  for (let i=0;i<6;i++) {
    const x=121+i*2;
    for (const s of [-1,1]) {
      const z=50+s*2.024;
      face([x,.06,z],[s,0,0],[0,1,0],[0,0,s],1.99,3.81,oak);
      for (const h of [.19,1.93,3.64]) post(x,z,h,h+.12,2,.12,dark);
      for (const d of [-.86,.86]) post(x+d,z,.04,3.93,.15,.11,timber);
      beam([x-.79,.42,z],[x+.79,1.9,z],.14,.12,timber);
      beam([x+.79,2.13,z],[x-.79,3.59,z],.14,.12,timber);
      if (i%2===0) lamp(x,2.71,z+s*.27,iron,white);
    }
  }
  // Paired knees support the transverse bulkheads. Upper lamps sit
  // outside the original pickup sprites and the narrow hatch landings.
  for (const [x,z] of [[25,36.9],[77,36.9],[127,36.9],[133,52.42]]) {
    const span=x===133?1.26:3.06;
    for (const s of [-1,1]) {
      const u=x+s*span;
      post(u,z,2.64,5.46,.34,.43,oak);
      beam([u,2.87,z],[x+s*span*.42,4.67,z],.31,.43,timber);
      lamp(u,3.38,z+.4,iron,white);
    }
    post(x,z,4.51,4.91,span*2+.59,.45,oak);
    post(x,z,4.97,5.21,span*2+.64,.5,iron);
  }
}

// The original stern ends abruptly at z=58. The animated water sprites
// beyond it have a completely transparent base. Put an irregular lower
// surface beneath them, including a pale broken wake pointing to e4.
function bilge(rig) {
  const {paint,beam,post,limb,cloth,line,lamp,turned}=rig;
  const rust=paint(39,6,21,22,2,30,12), green=paint(37,6,19,18,2,30,9);
  const deep=paint(35,4,17,17,16,23,21), kelp=paint(41,6,25,16,1,22,11);
  const timber=paint(27,12,41,2,1,28,30), gold=paint(33,0,21,2,3,7,23);
  const cord=paint(31,0,47,9,15,14,22), oak=paint(29,12,11,2,14,24,27);
  const iron=paint(35,4,19,12,10,20,22);
  if (!rust || !green || !deep || !kelp || !timber || !gold || !cord || !oak || !iron) return;
  strait(rig,{oak,cord,timber,rust,green,iron});
  const wave=(x,z)=>[x,-.18+.059*Math.sin(2.52*x+.83*z)+.036*Math.sin(.81*x-3.6*z),z];
  for (let z=58;z<72;z++) for (let x=8;x<62;x+=2) {
    const w=Math.sin(5.3*x+z*1.61);
    cloth(wave(x,z),wave(x,z+1),wave(x+2,z+1),wave(x+2,z),w>.43?kelp:deep,.87);
    if (w>.28 && z>59) {
      const u=x+.79+Math.cos(x+z);
      limb([[u,-.024,z,.039],[u+.81,.017,z+.13,.054],[u+1.26,-.007,z+.08,.02]],
        Math.abs(x-31)<3?cord:green,4,.96);
    }
  }
  // The shattered transom and loose strakes stand beyond the transfer,
  // not across the last planks, loot or the sign at (15,28).
  for (const s of [-1,1]) {
    const edge=36+s*11;
    for (const [dx,z,h] of [[11.34,60.3,6.04],[10.1,63.95,5.12],[8.04,66.33,3.67]]) {
      const x=36+s*dx;
      limb([[x,-.44,z,.83],[x-s*.31,h*.54,z-.09,.62],
        [x-s*1.14,h-.43,z+.18,.31],[x-s*1.26,h,z+.42,.094]],timber,6);
      limb([[x-s*.63,h*.72,z,.66],[x-s*.73,h*.78,z+.06,.66]],rust,6);
    }
    for (let i=0;i<5;i++) {
      const y=.42+i*.71, gap=2.31+1.42*Math.sin(i*4.1+s);
      const end=36+s*(9.32-gap);
      limb([[edge,y,57,.45],[edge+s*.15,y+.13,60.57,.47],
        [36+s*9.92,y+.22,64.02,.39],[end,y-.27,66.36,.17]],i%2?oak:timber,4);
      if (i%2===0) limb([[end,y-.27,66.36,.15],[end-s*1.27,y-.41,66.5,.036]],gold);
    }
    // The broken lower deck above the breach retains a few ropes.
    line([edge,5.44,57],[36+s*7.4,4.59,60.69],.89,.067,cord);
    line([36+s*7.4,4.59,60.69],[36+s*9,2.31,64.07],.58,.063,cord);
    limb([[edge,5.42,57,.34],[36+s*7.44,4.58,60.64,.23],[36+s*6.09,4.38,61.25,.06]],oak,6);
    lamp(36+s*8.51,3.36,60.7,iron,green);
    beam([36+s*8.51,4.04,60.7],[36+s*8.51,4.97,60.7],.095,.11,iron);
    // Recessed upper portholes. The lower line of the hold is used by
    // the monster, pick-ups and two partial runs of the mast foot.
    for (const z of [29,35.5,42,49.34]) {
      const x=36+s*7.94;
      const ring=(i,r,w)=>[x-s*.11,3.1+r*Math.sin(i*Math.PI/8),z+r*Math.cos(i*Math.PI/8),w];
      limb(Array.from({length:17},(_,i)=>ring(i,.94,.127)),gold,6);
      limb([[x+s*.04,3.1,z,.89],[x-s*.057,3.1,z,.89]],deep,12);
      for (const d of [-.47,0,.47]) {
        const h=Math.sqrt(.75-d*d);
        post(x-s*.18,z+d,3.1-h,3.1+h,.089,.09,iron);
      }
      limb([ring(0,1.13,.09),ring(0,1.21,.086)],rust,6);
    }
    for (const z of [25,32,39,46,53]) {
      const x=36+s*7.95;
      post(x,z,2.61,5.56,.45,.49,timber);
      beam([x,2.91,z],[36+s*5.82,5.49,z],.37,.53,oak);
      post(x,z,2.99,3.17,.54,.64,iron);
    }
    // Slung rope and block on each side of the mast.
    const x=36+s*3.27;
    line([x,5.46,25],[x,4.73,38.73],1.51,.092,cord);
    line([x,4.73,38.73],[x,5.45,53],1.78,.12,cord);
    for (const z of [31,46]) {
      turned(x,z,3.03,.23,[[3.16,.39,iron],[3.47,.39,oak],[3.67,.16,iron]],iron);
      post(x,z,3.65,5.63,.1,.11,cord);
    }
  }
  // Link the wake to the last sound plank. Avoid the underside of the
  // sign and both transfer cells with these split, waterlogged battens.
  for (const s of [-1,1]) {
    const x=31+s*1.26;
    limb([[x,.09,57.91,.13],[x+s*.26,.07,59.27,.17],[x+s*.53,.036,60.61,.041]],green);
    for (let i=0;i<4;i++) {
      const u=31+s*(.67+.13*i);
      post(u,59.47+i*.57,.014,.048,.41,.13,cord);
    }
  }
}

// The warehouse spans the whole north end of the causeway. The gallery
// projects above the original row of lamps. Leave all six approach tiles
// clear of the davits, the gallery and the warehouse sign.
function dockyard({cloth,post,beam,limb,line,face,lamp,turned},{oak,pitch,wood,iron,gold,glass}) {
  const ridge=17.24;
  for (const s of [-1,1]) {
    // Slate and weatherboarding on the pitched roof.
    const slope=(x,u)=>[x,12.24+5*u,13+s*9.73*(1-u)];
    for (let i=0;i<10;i++) {
      const x=55.45+2.51*i;
      cloth(slope(x,1),slope(x,0),slope(x+2.51,0),slope(x+2.51,1),i%3===0?wood:pitch);
      beam(slope(x,0),slope(x,1),.13,.14,iron);
    }
    const x=68+s*12.12;
    for (let i=0;i<7;i++) {
      const y=12.09+(i+.86)*.71,d=(1-i/7)*19.5;
      post(x,13,y-.72,y,.28,d,wood);
    }
    for (const t of [-1,1]) beam([x,12.23,13+t*9.79],[x,ridge,13],.34,.42,oak);
    for (const h of [1.03,4.05,8.2,11.83]) post(x,13,h,h+.26,.36,19.12,iron);
    for (const z of [5.11,12.85,20.37]) {
      post(x,z,.1,12.06,.41,.46,oak);
      for (const y of [2.51,7.61,10.11]) post(x,z,y,y+.29,.51,.49,iron);
    }
  }
  post(68,13,ridge-.12,ridge+.14,25.33,.51,iron);
  for (const [h,z,d,mat] of [[3.91,21.94,.65,iron],[4.16,22,.88,wood],
    [4.41,22.13,1.11,gold],[11.77,22.14,.88,wood],[12.11,22.54,1.13,iron]])
    post(68,z,h,h+.21,24.56,d,mat);

  // Shuttered bays behind the rail. Keep their recesses shallow and leave
  // all the lamps on the original lower wall visible from below.
  for (const u of [60.68,65.62,70.38,75.32]) {
    post(u,22.05,4.23,11.74,4.25,.31,wood);
    const pane=(z,y,w,h,m,lit=false)=>face([u,y,z],[1,0,0],[0,1,0],[0,0,1],w,h,m,lit);
    pane(22.24,5.42,3.58,5.43,iron);
    pane(22.27,5.74,2.86,4.92,pitch);
    for (const s of [-1,1]) {
      const x=u+s*1.74;
      post(x,22.43,5.36,10.91,.27,.39,oak);
      for (let i=0;i<5;i++) {
        const h=5.81+i*.54;
        post(u+s*.76,22.41,h,h+.41,1.33,.27,wood);
      }
      beam([u+s*1.45,5.79,22.61],[u+s*.12,8.59,22.61],.19,.16,oak);
      face([u+s*.75,9.17,22.46],[1,0,0],[0,1,0],[0,0,1],1.18,1.31,gold,true);
      post(u+s*.76,22.57,9.11,10.62,.10,.12,iron);
    }
    for (const y of [5.42,8.84,10.79]) post(u,22.53,y,y+.14,3.86,.37,oak);
    post(u,22.69,9.76,9.88,3.27,.14,iron);
    post(u,22.72,5.48,10.87,.19,.22,iron);
    beam([u-2.11,10.78,22.58],[u,11.74,22.58],.23,.21,wood);
    beam([u+2.11,10.78,22.58],[u,11.74,22.58],.23,.21,wood);
  }
  post(68,22.91,4.31,4.58,21.74,2.14,pitch);
  for (let i=0;i<7;i++) {
    const x=58.1+i*3.3;
    post(x,23.43,4.31,5.78,.21,.22,wood);
    post(x,23.43,5.55,5.71,.28,.31,iron);
    if (i) line([x-3.3,5.61,23.43],[x,5.61,23.43],.46,.067,iron);
  }
  // A bent iron anchor is slung above the gap between the two cranes.
  const arc=i=>[68+1.2*Math.sin(i*Math.PI/8),10.12+1.2*Math.cos(i*Math.PI/8),23.29,.148];
  limb(Array.from({length:17},(_,i)=>arc(i)),iron,6);
  post(68,23.29,6.38,9.14,.36,.35,iron);
  post(68,23.29,8.11,8.38,3.87,.46,wood);
  for (const s of [-1,1]) {
    line([68+s*.97,10.81,23.29],[68+s*4.61,12.29,22.51],.37,.105,iron);
    limb([[68,6.37,23.29,.21],[68+s*1.56,6.73,23.29,.18],
      [68+s*2.45,7.56,23.29,.091]],iron,6);
    limb([[68+s*2.12,7.21,23.31,.32],[68+s*2.54,7.85,23.31,.049]],iron,6);
    post(68+s*1.76,23.29,8.04,8.44,.23,.56,gold);
    for (const x of [68+s*6.48,68+s*10.41]) {
      post(x,23.67,4.38,5.79,.39,.38,wood);
      lamp(x,5.77,23.67,iron,glass);
    }
  }
  // A broken chimney and a second stack rise above the roofline.
  for (const [x,h] of [[73.11,20.7],[76.03,19.32]]) {
    turned(x,7.93,12.16,1.13,[[16.93,.91,iron],[17.1,1.06,wood],
      [17.35,.89,iron],[h-.48,.76,pitch],[h-.31,.94,iron],[h,.93,wood]],iron);
  }
}

// Three near-identical landings. Hang the upward flight from the deck
// beams and mark each downward hatch with a brass rim and a lantern.
// A numbered shield over each passage is visible from the arrival.
function doors({post,limb,face,lamp,line,beam},quads,{oak,teak,gold,red,dark,ivory,iron,pine}) {
  for (const [x,z] of [[29,57],[73,15],[133,57]]) {
    const p=(s,t)=>[x+s*.88,2.93+2.71*t,z+.1-2.33*t];
    for (const s of [-1,1]) {
      beam(p(s,0),p(s,1),.17,.19,oak);
      const u=x+s*1.28;
      post(u,z,3.14,5.77,.11,.11,iron);
      lamp(u,3.07,z,iron,ivory);
      line([u,4.14,z],[x+s*.88,4.82,z-1.47],.24,.046,gold);
    }
    for (let i=0;i<=6;i++) {
      const y=2.97+2.63*i/6, v=z+.1-2.33*i/6;
      post(x,v,y,y+.13,1.83,.31,i%2?oak:pine);
      post(x,v+.11,y,y+.09,1.91,.16,gold);
    }
    post(x,z-2.26,5.53,5.72,2.37,.53,iron);
  }
  for (const [x,z] of [[21,17],[81,57],[123,17]]) {
    const ring=(i,r,y,w)=>[x+r*Math.cos(i*Math.PI/8),y,z+r*Math.sin(i*Math.PI/8),w];
    limb(Array.from({length:17},(_,i)=>ring(i,1.34,.086,.067)),gold,6);
    limb(Array.from({length:17},(_,i)=>ring(i,.82,4.49,.09)),teak,6);
    for (let i=0;i<16;i+=4) {
      const [a,,b]=ring(i,1.24);
      post(a,b,.021,.105,.19,.19,ivory);
      limb([ring(i,.04,4.16,.051),ring(i,.82,4.49,.059),ring(i,1.21,5.71,.052)],gold,6);
    }
    post(x,z,4.23,5.79,.09,.09,iron);
    lamp(x,3.18,z,iron,ivory);
  }
  const ends=quads.filter(q=>q.solid && !q.n[1] && q.c[1]===1 && (
    q.c[2]>=53 && q.c[2]<=62 || q.n[0] && q.c[2]>=11 && q.c[2]<=21));
  for (const [room,x,d] of [[1,25,1],[2,77,3],[3,127,1]]) {
    const felt=room===1?dark:room===2?red:teak;
    for (const s of [-1,1]) {
      const u=x+s*(d+.27);
      post(u,21.98,.16,4.88,.45,.37,teak);
      for (const h of [.14,.53,2.76,4.21])
        post(u,21.96,h,h+.15,.54,.51,iron);
      beam([u,3.17,21.83],[x+s*.72,4.36,21.83],.21,.27,oak);
      const v=x+s*(d+1.84);
      post(v,21.98,.1,.43,3.16,.27,oak);
      post(v,21.98,1.92,2.09,3.16,.27,teak);
      post(v,21.98,3.89,4.08,3.16,.27,teak);
      for (const t of [-1,1]) {
        post(v+t*1.36,21.93,2.08,3.91,.18,.22,teak);
        beam([v+t*1.28,2.16,21.84],[v,3.13,21.84],.12,.16,oak);
        beam([v,3.13,21.84],[v+t*1.28,3.84,21.84],.12,.16,oak);
      }
    }
    post(x,21.89,4.29,4.69,2*d+2.21,.47,oak);
    const mark=x-d-1.84;
    const plate=(i,r,w)=>[mark+r*Math.cos(i*Math.PI/8),3.69+r*Math.sin(i*Math.PI/8),21.39,w];
    limb([[mark,3.69,21.81,1.04],[mark,3.69,21.47,1.04]],felt,12);
    limb(Array.from({length:17},(_,i)=>plate(i,.98,.082)),gold,6);
    for (let i=0;i<room;i++) {
      const a=mark+(i-(room-1)/2)*.37;
      face([a,3.22,21.37],[-1,0,0],[0,1,0],[0,0,-1],.155,.94,ivory,true);
      for (const h of [3.2,4.12]) post(a,21.37,h,h+.07,.29,.09,gold);
    }
    // Wooden skirting covers only the dark cut ends of the old stock.
    // No panels bridge a missing face, particularly by the last crates.
    for (const q of ends) {
      const [u,,v]=q.c,[a,,b]=q.n;
      if (Math.abs(u-x)>10 || b>0 || !a && v!==62 && v!==58 && v!==54) continue;
      // In the bow, only the inner faces of the two sloping sides.
      if (v<22 && (u-x)*a>=0) continue;
      const panel=(h,t,mat)=>face([u+.036*a,h,v+.036*b],[b,0,-a],[0,1,0],[a,0,b],2,t,mat);
      panel(.02,1.77,oak);
      for (const h of [.08,.74,1.62])
        post(u+.073*a,v+.073*b,h,h+.113,a ? .15 : 2,b ? .15 : 2,h===.74?iron:teak);
    }
  }
}

// The stern opens on black water. Beyond the transfer, the after mast
// has gone over and its yard is trailing a ragged piece of sail. Its
// lantern and the wake mark the break in the last planks.
function strait({limb,cloth,line,post,beam,lamp},{oak,cord,timber,rust,green,iron}) {
  const mast=(h,r)=>[41-.57*h,h,69+.09*h,r];
  limb([mast(-.41,.86),mast(4.24,.57),mast(9.37,.43),mast(13.08,.27)],timber,8);
  for (const h of [1.71,3.27,7.19,7.78,11.43]) {
    const r=.86-.039*h;
    limb([mast(h,r),mast(h+.21,r)],iron,8);
  }
  const yard=(t,r)=>[36.69+8.34*t,7.46+4.33*t,69.18-.31*t,r];
  limb([yard(-1,.16),yard(-.26,.36),yard(.31,.4),yard(.78,.23),yard(.89,.11)],oak,8);
  for (const t of [-1,.87]) line(yard(t),mast(12.41),.32,.094,cord);
  for (const [t,v] of [[-.98,26.2],[.85,46.45]]) line(yard(t),[v,2.88,64.19],.63,.07,iron);
  const fall=[.11,1.12,.76,2.35,2.56,1.53,1.77,.32,1.31,1.52,.83,1.22,.77,.33,.03];
  const canvas=(i,h)=>{
    const t=i*.128-.96, [x,y,z]=yard(t);
    return [x+.54*h,y-fall[i]*h,z-.55*Math.sin(h*2.23)+.26*Math.cos(i*2.81)*h];
  };
  for (let i=0;i<fall.length-1;i++) {
    if (i===7 || i===12) continue;
    for (const h of [0,.5])
      cloth(canvas(i,h),canvas(i,h+.5),canvas(i+1,h+.5),canvas(i+1,h),green,i%2?.81:1);
  }
  // Loose strakes remain behind the final two cells.
  for (let i=0;i<5;i++) {
    const h=.1+i*.46,t=.85*Math.sin(i*2.47);
    limb([[37.52+t,h,68.1,.23],[42.54,h+.72,68.54,.28],
      [47.26,h+1.13,68.81,.29],[51.68,h+2.51,69.43,.17]],i%2?oak:timber);
  }
  for (let i=0;i<4;i++) {
    const x=41.46+2.82*i,h=3.82+i*.72;
    limb([[x,-.39,69.24,.53],[x-.91,h*.74,68.47,.28],
      [x-1.33,h,68.07,.063]],rust,6);
  }
  // The original boards beside the wake are paper-thin and stand above
  // the water. Seat both on the lower hull, keeping the transfer and its
  // approach entirely free. Their painted faces remain on the outside.
  post(28,59,-.29,1.77,3.84,1.84,timber);
  for (const x of [26.23,29.74]) {
    post(x,59,-.3,2.12,.32,1.93,oak);
    post(x,59,1.65,1.85,.41,1.96,iron);
  }
  for (const y of [.11,.73,1.39]) post(28,59,y,y+.19,3.99,1.97,oak);
  post(28,59,1.77,1.91,3.93,1.94,oak);
  for (const x of [34.23,37.77]) {
    post(x,61,-.36,3.36,.36,.72,timber);
    for (const y of [.85,2.58]) post(x,61,y,y+.18,.43,.84,iron);
    limb([[x,-.24,63.13,.19],[x,2.23,61.13,.15]],oak,6);
  }
  for (const y of [.12,.6,1.08,1.56,2.04,2.52,3.0]) {
    const w=y>1.2?3.97:7.81;
    post(36,61.23,y,y+.46,w,.39,y>1.2?oak:timber);
  }
  post(36,61,3.24,3.39,4.13,.68,oak);

  // Recessed lit brace above the gap, aligned with the wake on the floor.
  for (const s of [-1,1]) {
    beam([31+s*1.19,5.41,56.76],[31+s*.64,4.87,58.47],.16,.18,oak);
    line([31+s*.64,4.88,58.45],[31,4.17,58.69],.13,.045,iron);
  }
  lamp(31,3.21,58.69,iron,green);
  post(31,58.69,4.11,4.31,.1,.13,iron);
}
