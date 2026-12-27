import { workshop, sample } from '../../workshop.mjs';
import { wood } from './wood.mjs';
import { erebusScenery } from './erebus.mjs';
import { sunkenCity } from './sunken-city.mjs';
import { quarry, pearlCourt, chessCourt } from './courts.mjs';

export function depths(mapId, grid, quads, picture, prepare) {
  if (mapId===13 || mapId===14 || mapId===15) return erebusScenery(mapId, grid, quads, picture, prepare);
  if (mapId === 139) return sinkhole(grid, quads, picture, prepare);
  if (mapId === 141) return arena(grid, quads, picture, prepare);
  if (mapId === 196) return vestibule(grid, quads, picture, prepare);
  if (mapId === 197) return gallery(grid, quads, picture, prepare);
  return quads;
}

// An octagonal shell with a luminous heart. The lit material belongs to
// the pearl only, leaving the rim and the surrounding rock in the dark.
function pearl({turned}, x, y, z, r, shell, light, quads) {
  turned(x,z,y-r*1.3,r*.44,[[y-r*.6,r*1.15,shell],[y-r*.4,r*.96,shell]]);
  const first = quads.length;
  turned(x,z,y-r*.4,r*.85,[[y+r*.22,r,light],[y+r*.79,r*.62,light],
    [y+r,r*.21,light]],light);
  for (let i=first; i<quads.length; i++) quads[i].lit = true;
}

// e10 is an action against the south wall. The six pieces of the hole
// were visible only on the roof, twelve blocks above the approach.
function sinkhole(grid, quads, picture, prepare) {
  if (!grid.anyPassable(38,125) || grid.tile(38,125,0)!==2864) return quads;
  const kit = workshop(quads,picture,prepare);
  const ice = kit.paint(77,0,251,7,21,25,30);
  const tiles = [];
  for (let j=0; j<2; j++) for (let i=0; i<3; i++) {
    if (grid.tile(37+i,126+j,2)!==691+i+8*j || grid.anyPassable(37+i,126+j)) return quads;
    tiles.push(kit.paint(75+2*i,12,253+2*j));
  }
  if (!ice || tiles.some(t=>!t)) return quads;
  for (let j=0; j<2; j++) for (let i=0; i<3; i++) {
    kit.cutout([77+(1-i)*.65,1.23-j*.94,251.973],[-1,0,0],[0,1,0],[0,0,-1],
      .65,.94,tiles[i+3*j]);
  }
  const {limb} = wood(quads,prepare);
  // A shell lip and pairs of smaller lights lead to the last dry cell.
  const curve = a => [77+.90*Math.cos(a),1.24+.68*Math.sin(a),251.91,.068];
  limb(Array.from({length:25},(_,i)=>curve(i*Math.PI/12)),ice,6,.72);
  for (const sign of [-1,1]) {
    const x=77+sign*.92;
    limb([[x,.06,247,.05],[x,.18,250,.09],[x,.46,251.7,.11],[x,.98,251.88,.047]],ice,6);
    for (const [y,z,r] of [[.15,247,.055],[.23,249.5,.07],[.54,251.6,.112]])
      pearl(kit,x,y,z,r,tiles[1],ice,quads);
    limb([[x,1.65,251.88,.05],[x,2.26,251.76,.085],[77+sign*.59,2.74,251.62,.10],
      [77,3.03,251.58,.068]],ice,6,.77);
  }
  pearl(kit,77,2.88,251.51,.147,tiles[4],ice,quads);
  boneTrench(kit,wood(quads,prepare),ice,quads);
  sunkenCity(grid,quads,picture,prepare);
  return quads;
}

// Project the compass onto the floor, away from the fog and the ledge.
// Flat strips avoid bumps in the knight's jump and the player's retreat.
function arena(grid, quads, picture, prepare) {
  if (grid.tile(12,20,1)!==3050 || grid.tile(12,11,0)!==2816 ||
      grid.tile(12,4,2)!==976 || !grid.anyPassable(12,19)) return quads;
  const kit = workshop(quads,picture,prepare);
  const sand = kit.paint(25,0,23,2,8,28,29);
  const shale = kit.paint(25,0,43,1,2,30,29);
  if (!sand || !shale) return quads;
  const point = (i,r) => [25+r*Math.sin(i*Math.PI/24),.015,24+r*Math.cos(i*Math.PI/24)];
  for (let i=0; i<48; i++) {
    const r = i%6===0 ? 6.05 : 6.67;
    const a = point(i-.5,7.02), b = point(i+.5,7.02);
    const [l,t,u,v] = shale;
    quads.push(prepare({p:[point(i-.5,r),a,b,point(i+.5,r)],n:[0,1,0],
      uv:[[l,t],[l,v],[u,v],[u,t]],atlas:0,solid:false,detail:true,decal:true,both:false,lampGain:.75}));
  }
  const {limb} = wood(quads,prepare);
  // Pick out the lintel of the far exit above e11. Keep the scripted
  // jump lane and the full width of the central passage free.
  for (const sign of [-1,1]) {
    limb([[25+sign*2.5,3.1,12.16,.24],[25+sign*2.13,4.04,12.27,.21],
      [25+sign*1.18,4.87,12.39,.17],[25,5.22,12.44,.15]],shale,6);
    for (let i=0; i<3; i++) {
      const x=25+sign*(1.16+i*.43);
      limb([[x,4.68-i*.43,12.39,.1],[x+sign*.23,5.55-i*.36,12.35,.04]],sand,6);
    }
  }
  pearl(kit,25,4.96,12.68,.27,shale,sand,quads);
  quarry(grid,kit,wood(quads,prepare),quads,sand,shale);
  drownedCitadel(kit,limb,quads,sand,shale);
  return quads;
}

// The entrance to the narrow passage is east of the arrival axis. A
// shell vault joins the two statues. The second, smaller arch frames the
// moving door without adding a static copy of the open or closed sprite.
function vestibule(grid, quads, picture, prepare) {
  if (grid.tile(15,8,2)!==110 || grid.tile(17,8,2)!==111 ||
      grid.tile(16,2,0)!==6520 || !grid.anyPassable(16,3)) return quads;
  const kit = workshop(quads,picture,prepare);
  const marble = kit.paint(33,0,7,4,1,27,28);
  const silver = kit.paint(33,0,13,26,4,31,26);
  const nacre = kit.paint(25,0,21,9,19,22,30);
  if (!marble || !silver || !nacre) return quads;
  const {limb} = wood(quads,prepare);
  for (const [z,span,base] of [[17,2.0,3.93],[7,1.45,2.68]]) {
    for (const s of [-1,1]) {
      const x = 33+s*span;
      kit.turned(x,z,base-.12,.31,[[base+.12,.43,marble],[base+.24,.46,silver]],marble);
      for (const dz of [-.28,.28]) {
        limb([[x,base+.22,z+dz,.16],[33+s*span*.78,base+.85,z+dz,.145],
          [33+s*span*.42,base+1.22,z+dz,.11],[33,base+1.39,z+dz,.085]],silver,6);
      }
      for (let i=0; i<4; i++) {
        const u = (i+.45)/4;
        kit.beam([33+s*u*span,base+1.28-u*u,z],[33+s*u*span*1.21,base+2.6-1.76*u*u,z],
          span*.2,.36,marble);
      }
      if (z===17) pearl(kit,x,base+.43,z+.37,.185,marble,nacre,quads);
    }
    pearl(kit,33,base+1.37,z+.38,.29,marble,nacre,quads);
  }
  conchPalace(kit,limb,quads,marble,silver,nacre);
  pearlCourt(kit,limb,(...p)=>pearl(kit,...p,quads),marble,silver,nacre);
  return quads;
}

// These two runs use the same five tiles for each rib. The generic
// standee stacks the star tiles into three upright boxes at the south
// end of each run (up to 24 blocks of repeated ribs in one place).
function gallery(grid, input, picture, prepare) {
  const runs = [[18,28],[42,44]];
  const remove = new Set();
  let joint;
  for (const [first,last] of runs) {
    for (let y=first; y<=last+2; y++) for (let x=9; x<=13; x++) {
      if (x===11 && y>last) continue;
      const row = y===last+2 || y===last && x===11 ? 2 : y%2;
      if (grid.tile(x,y,2)!==792+row*8+x-9 || !grid.anyPassable(x,y)) return input;
    }
    for (const [x,half] of [[20,2],[23,1],[26,2]]) {
      const z = 2*last+(half===1 ? 3 : 5);
      const rows = last-first+half;
      const box = input.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
        Math.abs(q.c[0]-x)<half && Math.abs(q.c[2]-z)<1 &&
        q.c[1]>=3 && q.c[1]<=2*rows+1 && !q.n[1]);
      if (box.length!==rows*(2*half+2)) return input;
      for (const q of box) remove.add(q);
      if (x===23 && first===18) joint = box.find(q=>q.c[1]===7 && q.n[2]===1);
    }
  }
  if (!joint) return input;
  const quads = input.filter(q=>!remove.has(q));
  const kit = workshop(quads,picture,prepare);
  const {limb} = wood(quads,prepare);
  const rib = sample(joint,13,10,17,27), seam = sample(joint,19,10,23,24);
  const light = sample(joint,10,1,21,5);
  // The original star layer goes over the player. Lift the spine along
  // the lane, opening the sides over the landing and the chessboard.
  for (const [first,last] of runs) {
    kit.beam([23,5.04,2*first+.24],[23,5.04,2*last+3.31],.39,.45,rib);
    for (let y=first; y<=last; y+=2) {
      const z=2*y+1;
      for (const s of [-1,1]) {
        const x=23+s*4.89;
        limb([[23,5.03,z,.2],[23+s*3.5,4.31,z+1.11,.17],[x,2.89,z+2.15,.14]],rib,6);
        kit.post(x,z+2.15,2.53,3.18,.24,.51,seam);
      }
      kit.post(23,z,4.63,5.38,.81,.85,seam);
      kit.post(23,z,4.76,4.93,.87,.9,rib);
      if (y===first || y===last) pearl(kit,23,4.39,z,.25,seam,light,quads);
    }
  }
  glassHall(kit,limb,quads,rib,seam,light);
  chessCourt(grid,kit,limb,(...p)=>pearl(kit,...p,quads),rib,seam,light);
  return quads;
}

// Two broken processional arches before the fog. The ribs begin against
// the flanks of the six-block lane, above both the summon and the signs.
// Behind them the same green stone rises into the knight's watchtowers.
function drownedCitadel(kit,limb,quads,sand,shale) {
  const {paint,turned,post,face}=kit;
  const jade=paint(13,12,11,1,12,21,30), basalt=paint(17,12,9,12,2,28,17);
  const silver=paint(25,0,71,0,22,8,31);
  if (!jade || !basalt || !silver) return;
  for (const s of [-1,1]) {
    for (const [z,h] of [[55.33,5.6],[47.4,4.71]]) {
      const x=25+s*3.19;
      turned(x,z,.02,.37,[[.54,.38,basalt],[.72,.32,silver],[3,.31,jade],
        [3.29,.55,shale],[3.54,.58,silver],[3.9,.39,basalt],[h+.35,.33,jade]],jade);
      limb([[x,3.41,z,.38],[25+s*2.31,h-.7,z,.32],[25+s*1.06,h-.03,z,.28],
        [25,h+.35,z,.18]],jade,8);
      limb([[x,3.21,z+.17,.1],[25+s*2.31,h-.94,z+.17,.1],
        [25+s*1.06,h-.28,z+.17,.1],[25,h+.11,z+.17,.08]],silver,6);
      limb([[25+s*2.92,3.53,z,.16],[25+s*2.36,3.31,z+.47,.14]],shale,6);
      pearl(kit,25+s*2.36,3.46,z+.47,.17,basalt,sand,quads);
    }
    // The outer piers carry the arcade while the low centre stays open
    // for e11, including the whole of its jump out of the northern cleft.
    for (const [dx,z,h,r] of [[5.4,14.41,15.7,1.5],[s<0?13.26:11.4,18.33,12.73,1.19],
      [13.29,24.5,10.3,1.07],[s<0?8.9:9.41,30.19,13.3,1.21],[3.19,36.9,12,1.03],
      [5.67,57.7,14.32,1.32],[9.35,60.11,11.18,1.19]]) {
      const x=25+s*dx;
      if (z<40) {
        // These smaller feet tuck inside the stepped outline of the wall.
        const v=z===14.41?13.39:z===30.19?31.22:z;
        const u=z===24.5 && s<0?11.05:s<0?x-.49:x+.49;
        limb([[u,.18,v,.58],[u,2.11,v,.62],[x,3.27,z,r*.85]],basalt,8);
      }
      turned(x,z,2.79,r*.88,[[4.93,r*.9,basalt],[5.18,r*1.08,shale],
        [5.51,r*1.05,silver],[5.65,r*.82,basalt],[h-2.66,r*.78,jade],
        [h-2.39,r,shale],[h-2.11,r,silver],[h-1.86,r*.94,basalt],
        [h-.27,r*.51,jade],[h+.31,r*.14,shale]],silver);
      for (let i=0;i<4;i++) {
        const a=Math.PI*i/2, sin=Math.sin(a), cos=Math.cos(a);
        const u=x+sin*r*.8, v=z+cos*r*.8;
        post(u,v,5.39,h-2.31,.24,.24,shale);
        face([x+sin*r*1.01,h-2.02,z+cos*r*1.01],[cos,0,-sin],[0,1,0],
          [sin,0,cos],.18,.61,sand,true);
      }
      limb([[x,h,z,.23],[x,h+.87,z,.19],[x+s*.21,h+1.64,z,.04]],silver,6);
    }
    // Flying buttresses carry the weight of the rose over the north gate.
    limb([[25+s*(s<0?13.15:10.95),5.94,18.41,.52],[25+s*8.37,8.95,16.25,.41],
      [25+s*5.47,10.45,14.33,.56],[25+s*3.19,11.13,12.83,.36],
      [25,12.67,12.8,.24]],jade,8);
    limb([[25+s*5.43,5.64,14.34,.57],[25+s*3.64,8.26,14.07,.45],
      [25+s*2.29,9.41,12.83,.35]],shale,8);
  }
  for (const [r,w,mat] of [[2.68,.19,jade],[2.39,.09,silver],[.8,.11,sand]]) {
    limb(Array.from({length:25},(_,i)=>[25+r*Math.sin(i*Math.PI/12),
      9.54+r*Math.cos(i*Math.PI/12),12.75,w]),mat,6);
  }
  for (let i=0;i<8;i++) {
    const a=i*Math.PI/4, ray=(r,t,w)=>[25+r*Math.sin(a+t),9.54+r*Math.cos(a+t),12.74,w];
    limb([ray(.71,0,.11),ray(1.56,.17,.15),ray(2.43,.39,.11)],silver,6);
    limb([ray(1.54,.17,.11),ray(2.39,-.39,.08)],jade);
  }
  pearl(kit,25,9.57,12.81,.55,shale,sand,quads);
}

// A scallop fan just beyond the two statues in the princess's court.
// The pleats spread towards the viewer, shading the recess behind them.
function conchPalace(kit,limb,quads,marble,silver,nacre) {
  const {paint,post,turned,beam,face}=kit;
  const black=paint(33,0,13,1,1,7,30), opal=paint(25,0,33,11,9,26,25);
  if (!black || !opal) return;
  const fan=(i,t,r)=>{
    const a=i*.133, d=t*(6.67-1.74*Math.abs(Math.sin(a)));
    return [33+Math.sin(a)*d,5.76+Math.cos(a)*d,16.27+1.27*Math.sin(t*2.64)+.15*Math.cos(i*Math.PI),r];
  };
  for (let i=-9;i<=9;i++) {
    const a=fan(i,.43,.23), b=fan(i,1,.12);
    limb([fan(i,.08,.11),a,fan(i,.79,.34),b],i%2?marble:opal,8);
    if (i<9) limb([b,fan(i+.5,1.038,.15),fan(i+1,1,.12)],silver,6);
  }
  pearl(kit,33,6.39,17.96,.59,marble,nacre,quads);
  for (const s of [-1,1]) {
    const x=33+s*4.84;
    turned(x,16.13,3.91,.83,[[4.31,.92,marble],[4.52,.93,silver],
      [4.79,.76,black],[8.33,.66,marble],[8.54,.83,silver],
      [8.74,.89,black],[9.1,.6,opal],[10.53,.12,marble]],silver);
    pearl(kit,x,10.51,16.13,.26,marble,nacre,quads);
    for (const d of [-.33,0,.33]) post(x+d,16.83,4.68,8.38,.16,.17,silver);
    // The aisle is a single tile. Dado, cornice and wall inlays are
    // shallow reliefs. Keep the door sprite and its turning arc bare.
    const u=33+s*.974;
    for (const y of [.17,.77,2.99]) post(u,12,y,y+.095,.12,7.9,silver);
    for (const z of [9,11,13,15]) {
      face([u,1,z],[0,0,s],[0,1,0],[-s,0,0],1.22,1.64,black);
      for (const t of [-1,1]) {
        beam([u-s*.04,1,z],[u-s*.04,1.82,z+t*.63],.053,.09,silver);
        beam([u-s*.04,1.82,z+t*.63],[u-s*.04,2.64,z],.053,.09,silver);
      }
      face([u-s*.025,1.55,z],[0,0,s],[0,1,0],[-s,0,0],.16,.54,nacre,true);
      limb([[u,3.01,z,.13],[33+s*.55,3.55,z,.14],[33,3.74,z,.11]],marble,6);
    }
  }
  // A broken tide line on the floor bends from the entrance towards the
  // offset portal. Leave the sand and small starfish visible between ribs.
  for (let i=0;i<8;i++) {
    const t=i/7, x=25+8*t*t*(3-2*t), z=32-t*12.5;
    for (const s of [-1,1]) {
      const u=x+s*1.36;
      post(u,z,.011,.026,.47,.47,opal);
      post(u,z,.027,.034,.23,.23,silver);
    }
  }
}

// Vault the two stretches of exposed gallery and the crossing in between.
// No glazing over the chessboard or the event figures at the north end.
function glassHall(kit,limb,quads,rib,seam,light) {
  const {paint,face,post,beam}=kit;
  const blue=paint(23,0,45,2,2,30,30), ink=paint(23,0,19,20,1,31,14);
  const ice=paint(23,0,19,1,2,10,13), slate=paint(23,0,79,7,8,26,30);
  if (!blue || !ink || !ice || !slate) return;
  // A dark soffit makes the luminous panes read even against the sunset.
  for (const [start,end,width] of [[36,62,5],[62,74,3],[74,84,13],[84,94,5]]) {
    for (let x=23-width;x<23+width;x+=2) {
      const mat=Math.abs(x-22)%6===0?blue:slate;
      face([x+1,5.86,start],[1,0,0],[0,0,1],[0,-1,0],2,end-start,mat);
    }
  }
  for (const s of [-1,1]) {
    const x=23+s*4.976;
    for (const [first,last] of [[36,62],[84,94]]) {
      for (const h of [.13,.65,3.32]) post(x,(first+last)/2,h,h+.12,.25,last-first,rib);
      // Each lancet is slightly recessed between the wall shafts.
      for (let z=first+3;z<last-1;z+=4) {
        post(x,z,.12,3.44,.4,.46,seam);
        post(x,z,2.67,2.86,.51,.62,rib);
        if (z+3.9>last) continue;
        const pane=(offset,height,dz,w,h,mat,lit=false)=>face([x-s*offset,height,z+dz],
          [0,0,s],[0,1,0],[-s,0,0],w,h,mat,lit);
        pane(0,.8,2,3.66,2.51,ink);
        for (const t of [-1,1]) {
          const a=z+2+t*.69;
          pane(.02,1.02,2+t*.69,.98,1.62,blue,true);
          pane(.05,1.08,2+t*.69,.09,1.54,ice,true);
          beam([x-s*.1,1.03,a],[x-s*.1,1.79,a+t*.48],.07,.1,seam);
          beam([x-s*.1,1.79,a+t*.48],[x-s*.1,2.64,a],.07,.1,seam);
          limb([[x-s*.09,.78,z+2+t*1.31,.11],[x-s*.09,2.31,z+2+t*1.31,.116],
            [x-s*.09,2.85,z+2+t*.77,.095],[x-s*.09,3.24,z+2,.06]],rib,6);
        }
      }
    }
    // Link the two small raised galleries with a lit coffer over the
    // centre tile of the mosaic. Keep the lateral openings unobstructed.
    for (const z of [74.31,83.69]) {
      limb([[23+s*3.13,3.21,z,.34],[23+s*2.48,4.16,z,.23],
        [23+s*.79,5.02,z,.18],[23,5.1,z,.21]],rib,8);
      beam([23+s*3.01,4.91,z],[23+s*12.92,4.91,z],.39,.61,seam);
      for (const off of [4.51,8.57,12.63]) {
        const u=23+s*off;
        post(u,z,3.55,4.97,.19,.21,rib);
        pearl(kit,u,3.57,z,.23,seam,light,quads);
      }
    }
    // A pale border breaks into alternating squares towards the chess room.
    for (let z=39;z<=61;z+=2) {
      post(23+s*3.27,z,.009,.024,.59,1.96,ink);
      post(23+s*3.27,z,.025,.036,.36,.4,z%4===1?ice:rib);
    }
  }
  for (const [r,y,w,mat] of [[3.29,5.19,.19,seam],[2.83,4.88,.13,rib],[1.46,4.29,.12,ice]]) {
    limb(Array.from({length:25},(_,i)=>[23+r*Math.sin(i*Math.PI/12),y,79+r*Math.cos(i*Math.PI/12),w]),mat,6);
  }
  for (let i=0;i<8;i++) {
    const a=i*Math.PI/4;
    const ray=(r,h,w)=>[23+Math.sin(a)*r,h,79+Math.cos(a)*r,w];
    limb([ray(3.83,5.84,.17),ray(2.83,4.89,.13),ray(1.46,4.27,.09),ray(.25,4.11,.1)],rib,6);
    const [x,,z]=ray(2.83);
    post(x,z,4.56,4.89,.09,.09,seam);
    pearl(kit,x,4.44,z,.19,seam,i%2?ice:light,quads);
  }
  pearl(kit,23,3.78,79,.53,seam,ice,quads);
}

// The last 55 tiles of 139 form a narrow trench whose near-black walls
// disappear against the void. A skeleton follows each bend. The flared
// jaws mark the entrance. Broken ribs narrow into vertebrae further on.
function boneTrench({paint},{limb,crown},ice,quads) {
  const bone=paint(77,0,199,11,13,26,23), rock=paint(75,12,167,25,6,32,27);
  const skin=paint(79,12,199,8,8,21,18);
  if (!bone || !rock || !skin) return;
  for (const s of [-1,1]) {
    const at=(d,y,z,r)=>[78+s*d,y,z,r];
    limb([at(8.38,3.79,142.72,1.38),at(5.4,3.9,143.5,1.11),at(4.6,6.37,145,.75),
      at(2.72,7.04,145.6,.58),at(.23,7.45,147,.48)],bone,8,.87);
    limb([at(7.31,3.51,142.75,1.07),at(5.42,7.77,143,.76),at(3.12,9,144,.67),
      at(.11,7.51,147,.71)],rock,8);
    limb([at(5.97,3.68,143,.47),at(3.77,4.46,143.4,.29),
      at(1.94,6.07,144,.19),at(.12,6.57,146,.13)],bone,6);
    for (let k=0;k<5;k++) {
      const d=4.68-.83*k, y=4.01+.56*k;
      limb([at(d,y,143.25+k*.54,.24),at(d-.29,y-.78,143.54+k*.54,.06)],ice,6);
    }
    crown(77+s*7.92,4.36,145.93,1.86,3.31,1.66,skin,-s*.73);
    crown(77+s*8.49,2.38,144.52,1.41,1.94,1.31,rock,-s*.48);
  }
  // Block-space cross sections between the original opposing wall faces.
  // Interrupt the spine where the track jogs west; never cut the corner
  // into the tile of the next turn. All ribs taper against the wall.
  for (const [x,z0,z1,w,h] of [[78,148,154,2,6.81],[76,154,160,2,5.79],
    [78,160,168,2,5.13],[77,168,174,1,4.76],[78,174,186,2,4.9],
    [79,186,196,1,4.56],[77,198,210,1,4.29],[79,212,218,1,4.1],
    [77,220,230,1,3.91],[77,242,246,1,3.75]]) {
    limb([[x,h+.22,z0,.36],[x,h-.05,(z0+z1)/2,.29],[x,h+.09,z1,.38]],rock,6);
    for (let z=z0+1;z<z1;z+=3) {
      const bend=Math.sin(z*1.76), scale=.13+w*.09;
      limb([[x,h+.11,z-.51,scale],[x,h+.09,z-.37,scale*1.51],
        [x,h+.07,z+.23,scale*1.34],[x,h+.03,z+.54,scale]],bone,6,.77);
      for (const s of [-1,1]) {
        const y=2.32+.49*s*bend;
        const ribs=[[x,h,z,.16],[x+s*w*.69,h-.43,z+.29,.149],
          [x+s*w*.91,h-.92,z+.51,.1],[x+s*(w-.036),y,z+.69,.042]];
        if (s*bend>.8) ribs.pop();
        limb(ribs,bone,6,.81);
      }
    }
    // Asymmetric pockets of stone and tiny colonies of luminous tube
    // worms at the foot of the ribs. A dim opposite bank remains visible.
    for (const s of [-1,1]) {
      const a=x+s*w,z=z0+(s===1?1.36:z1-z0-1.4);
      const k=Math.sin(z);
      crown(a+s*.23,.22,z,.48,.29,1.28,skin,-s*.07);
      crown(a+s*.11,.44,z+.24,.29,.29,.67,rock,-s*.04);
      for (let i=-1;i<=1;i++) {
        const b=a-s*.14, v=z+i*.23, y=1.01+.22*Math.cos(z+i*1.91);
        limb([[b,.36,v,.078],[b-s*.043,.57,v+.08*k,.049],[b,y,v+.21*k,.031]],rock,4);
        const start=b-s*.024, first=quads.length;
        limb([[start,y-.07,v+.21*k,.044],[start,y+.03,v+.21*k,.065],
          [b,y+.09,v+.21*k,.025]],ice,4,1.23);
        for (let j=first;j<quads.length;j++) quads[j].lit=true;
      }
    }
  }
}
