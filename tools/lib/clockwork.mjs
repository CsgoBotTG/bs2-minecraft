import { clockTreads } from './clock-treads.mjs';
import { clockStairs, flights } from './clock-tower.mjs';
import { workshop } from './workshop.mjs';
import { dial } from './clock-face.mjs';

export function clockwork(grid, quads, picture, prepare, rims = new Map()) {
  if (!clockStairs(157,grid) || grid.tile(36,7,2)!==139 || !grid.anyPassable(14,62)) return;
  const shop = workshop(quads,picture,prepare);
  const {paint} = shop;
  const p = {
    iron:paint(75,70,15,2,1,8,31), teal:paint(77,70,15),
    dark:paint(39,-15,2), stone:paint(82,69,23,22,0,29,14),
    gold:paint(85,69,23,1,1,31,7), ivory:paint(85,69,23,4,16,30,18),
    bronze:paint(83,69,23,0,9,21,17), filigree:paint(77,Math.fround(70.7),13),
  };
  if (Object.values(p).some(v=>!v)) return;
  clockTreads(quads, prepare, flights, 3);
  let y=0;
  for (const [left,first,last] of flights) {
    // Each row rises two blocks. Follow the established ramp exactly.
    const rise=(last+1-first)*2;
    flight(shop,p,left*2+3,y,(last+1)*2,rise);
    y+=rise;
  }
  landings(shop,p);
  drives(shop,p,rims);
}

function flight({post,face,beam,lamp},{iron,bronze,gold,ivory,filigree,stone},x,y,z,rise) {
  // The cut edge of the first tread has no tile of its own. Continue
  // the existing bronze trim across the three exposed risers.
  for (const dx of [-2,0,2]) {
    face([x+dx,y,z+.004],[1,0,0],[0,1,0],[0,0,1],2,1.005,bronze);
    face([x+dx,y+.881,z+.009],[1,0,0],[0,1,0],[0,0,1],2,.105,gold);
  }
  for (const s of [-1,1]) {
    const edge=x+s*3;
    // The thin A5 rail was stretched across its two-block curb with
    // black gaps between posts. Clad the curb from the outside of the lane.
    for (let d=1; d<rise; d+=2) {
      const cy=y+d, cz=z-d;
      post(edge+s*.057,cz,cy-1.11,cy+1.7,.16,2,iron);
      post(edge+s*.48,cz,cy+1.7,cy+1.81,1.08,2,stone);
      face([edge-s*.04,cy-.84,cz],[0,0,s],[0,1,0],[-s,0,0],1.66,1.64,filigree);
      face([edge+s,cy-.3,cz+1.009],[1,0,0],[0,1,0],[0,0,1],2,2,filigree);
      post(edge+s*.29,cz,cy+1.76,cy+2.72,.17,.17,bronze);
    }
    const rail=edge+s*.29;
    beam([rail,y+2.68,z],[rail,y+rise+2.68,z-rise],.19,.21,gold);
    beam([edge+s*2.08,y-1.3,z],[edge+s*2.08,y+rise-1.3,z-rise],.23,.77,iron);
    for (const d of [0,rise]) {
      // The lower landing's nearest row is a moving blade lane. Seat
      // the lower lamp on the very first stair curb, clear of the row.
      const bx=edge+s*.88, bz=z-d-.57, by=y+d+(d?0:1);
      post(bx,bz,by+(d ? .7 : 1.75),by+2.49,.51,.51,iron);
      post(bx,bz,by+2.29,by+2.57,.71,.71,bronze);
      post(bx,bz,by+2.57,by+2.68,.78,.78,gold);
      beam([bx,by+2.43,bz],[rail,by+2.43,bz],.15,.17,bronze);
      if (!d) lamp(bx,by+2.76,bz,iron,ivory);
    }
  }
}

function landings({post,beam,face},{iron,teal,stone,gold,bronze}) {
  // Outer spans only. Leave the switch recesses, ends and moving saw
  // lanes completely open. Narrow the bays around joins to the stairs.
  function span(x1,x2,z,y,s,bays) {
    const w=(x2-x1)/bays;
    for (let b=0; b<=bays; b++) {
      const x=x1+b*w;
      post(x,z+s*.17,y-8.73,y+.73,.43,.48,iron);
      for (const h of [y-6.49,y-.62]) {
        post(x,z+s*.18,h,h+.34,.68,.59,bronze);
        post(x,z+s*.18,h+.34,h+.42,.72,.61,gold);
      }
      post(x,z+s*.18,y+.56,y+.9,.62,.56,stone);
      // A low brass rail on the blocked coping. Keep it below eye height
      // so the blades can be seen across the adjoining landing.
      post(x,z-s*.26,y+.83,y+1.44,.24,.29,iron);
      post(x,z-s*.26,y+1.37,y+1.53,.32,.38,gold);
      if (b===bays) break;
      post(x+w/2,z-s*.26,y+.98,y+1.39,.14,.15,bronze);
      beam([x,y+1.38,z-s*.26],[x+w,y+1.38,z-s*.26],.107,.145,gold);
      face([x+w/2,y-6.28,z+s*.031],[s,0,0],[0,1,0],[0,0,s],w,5.91,teal);
      for (const h of [y-.43,y-6.28])
        beam([x,h,z+s*.14],[x+w,h,z+s*.14],.37,.32,iron);
      for (const side of [-1,1]) {
        const a=x+w/2;
        beam([a,y-1.25,z+s*.16],[a+side*w*.5,y-5.31,z+s*.16],.29,.34,bronze);
        beam([a,y-1.27,z+s*.34],[a+side*w*.5,y-5.33,z+s*.34],.05,.065,gold);
      }
      beam([x,y+.79,z-s*.21],[x+w,y+.79,z-s*.21],.12,.31,gold);
    }
  }
  for (const row of [
    [28,64,122,0,-1,4],[25,65,130,0,1,5],
    [64,98,108,6,-1,4],[108,120,108,6,-1,2],[74,118,116,6,1,5],
    [84,98,98,18,1,2],[108,112,98,18,1,1],[96,114,90,18,-1,2],
    [56,86,82,28,1,4],[96,130,82,28,1,4],[66,132,74,28,-1,7],
    [42,56,66,38,1,2],[54,72,58,38,-1,2],
    [24,44,46,52,1,2],[54,90,46,52,1,4],[22,80,38,52,-1,6],
    [76,80,22,70,1,1],[72,96,12,70,-1,3],
  ]) span(...row);
}

// An open dial: ribs between the hands and the far scenery, a dark band
// behind the hour marks. The view along the entry, toward e7, is due east.
function skeleton(shop,p,x,y,z,r,west=false) {
  const turn = ([u,v,w])=>[x-w,y+v,z+u];
  const normal = ([u,v,w])=>[-w,v,u];
  const frame = west ? {
    beam:(a,b,w,d,c)=>shop.beam(turn(a),turn(b),d,w,c),
    face:(o,i,j,k,...rest)=>shop.face(turn(o),normal(i),normal(j),normal(k),...rest),
  } : {
    beam:(a,b,w,d,c)=>shop.beam([x+a[0],y+a[1],z+a[2]],[x+b[0],y+b[1],z+b[2]],w,d,c),
    face:([u,v,w],...rest)=>shop.face([x+u,y+v,z+w],...rest),
  };
  const at=(i,d)=>[d*r*Math.sin(i*Math.PI/16),d*r*Math.cos(i*Math.PI/16),0];
  for (let i=0; i<32; i++) {
    frame.beam(at(i,.836),at(i+1,.836),r*.35,r*.063,p.iron);
    if (i%4===0) frame.beam(at(i,.01),at(i,.66),r*.077,r*.072,p.bronze);
  }
  dial(frame,p,0,0,0,r);
}

function drives(shop,p,rims) {
  const {post,beam,turned,lamp} = shop;
  const {iron,bronze,gold,ivory} = p;
  skeleton(shop,p,76.72,10.48,125.85,4.07,true);
  for (const z of [124.56,127.42]) {
    post(77,z,5.89,7.53,.61,.68,iron);
    beam([77,5.25,z],[77,8.14,z+(z>126?1.57:-1.55)],.5,.34,bronze);
    post(77,z,6.11,6.34,.83,.94,gold);
  }
  // The summit and its exit stay open in front of the upper clock.
  skeleton(shop,p,85,85,11.67,7.1);
  beam([76,77.57,11.61],[94,77.57,11.61],.72,.87,iron);
  for (const s of [-1,1]) {
    const x=85+8.37*s;
    post(x,11.9,68,79,.87,1.08,iron);
    post(x,11.9,79,91,.59,.79,iron);
    beam([x,72.4,11.9],[x-3.68*s,77.6,11.9],.41,.4,bronze);
    beam([x,90.68,11.9],[85+s*3,92.03,11.9],.29,.43,bronze);
    for (const y of [71,77,84,90.4]) post(x,11.9,y,y+.53,1.01,1.32,gold);
    post(x,11.9,90.93,91.43,.68,.71,iron);
    lamp(x,91.51,11.9,iron,ivory);
  }

  // The original moving wheels are billboard events: a shaft across
  // their face would cut through the sprite on every camera turn. Mount
  // them by the top of the rim, under gantries running across the shafts.
  function hang(a,b,z,y,ids) {
    for (const id of ids) {
      if (!rims.has(id)) continue;
      const [x,v,top]=rims.get(id);
      if (x<a || x>b || Math.abs(z-v)>10 || top>=y) continue;
      if (v!==z) beam([x,y,z],[x,y,v],.28,.25,iron);
      if (Math.abs(v-z)>4)
        beam([x,y+1.94,z],[x,y,v],.14,.14,bronze);
      post(x,v,top,y,.17,.17,bronze);
      post(x,v,top-.12,top+.44,.39,.39,iron);
      post(x,v,top+.33,top+.56,.29,.29,gold);
    }
  }
  function gantry(a,b,z,y,ids) {
    const n=Math.ceil((b-a)/9), dx=(b-a)/n;
    for (let i=0; i<n; i++) {
      const x=a+dx*i;
      beam([x,y,z],[x+dx,y,z],.41,.48,iron);
      beam([x,y+1.97,z],[x+dx,y+1.97,z],.23,.37,bronze);
      for (const s of [-1,1])
        beam([x+dx/2,y+2,z],[x+(s>0?dx:0),y,z],.12,.19,gold);
    }
    for (const x of [a,b]) {
      post(x,z,y-8.54,y+2.21,.69,.65,iron);
      beam([x,y-3.69,z],[x+(x===a?3.5:-3.5),y,z],.27,.28,bronze);
      post(x,z,y-1.11,y-.81,.94,.86,gold);
    }
    hang(a,b,z,y,ids);
  }
  // The entry bridge passes between two banks of wheels. The smaller
  // pair behind the switch is slung from the back of the clock.
  beam([77,5.72,124.56],[86,5.72,124.56],.46,.65,iron);
  beam([77,2.1,124.56],[84,5.72,124.56],.31,.45,bronze);
  hang(77,86,124.56,5.72,[9,10]);
  gantry(28,62,117,16.75,[4,13]);
  beam([28,9.3,117],[28,-.45,122],.64,.62,iron);
  beam([62,9.3,117],[62,5.3,115],.55,.61,iron);
  gantry(31,59,131,10.48,[12,16,17]);
  for (const x of [31,59]) beam([x,3,131],[x,-1,129.56],.54,.56,iron);

  gantry(65,120,107,27.76,[14,15,18,19,20,21]);
  for (const x of [65,120]) beam([x,20,107],[x,4.2,108.31],.68,.7,iron);
  post(113,93,18.43,27.92,.71,.65,iron);
  beam([113,27.45,93],[120,27.45,93],.43,.57,iron);
  beam([113,20,93],[119,27.45,93],.35,.48,bronze);
  hang(113,120,93,27.45,[52]);
  gantry(55,84,83,35.42,[39,40,41]);
  for (const x of [55,84]) beam([x,28.28,83],[x,25,81],.62,.63,iron);
  gantry(47,85,73,47.2,[38,42,43]);
  beam([47,42,73],[47,37,65.6],.64,.62,iron);
  beam([85,39,73],[85,27.6,74],.64,.62,iron);
  gantry(25,65,46.6,61.76,[53,54,55,56,58]);
  for (const x of [25,65]) beam([x,54,46.6],[x,50.5,45.55],.65,.66,iron);

  // Split the final span so the dial stays visible on the climb.
  gantry(40,51,37.5,76.32,[44,46]);
  for (const x of [40,51]) beam([x,68.33,37.5],[x,51,38.52],.73,.79,iron);
  gantry(93,104,34,76.32,[45,47,48,49]);
  beam([93,68.58,34],[93,68.58,21.5],.74,.81,iron);
  beam([93,68.58,34],[104,68.58,34],.74,.81,iron);
  beam([93,68.58,34],[93,61.45,21.5],.46,.59,bronze);
  beam([95,79.7,17],[104,79.7,17],.5,.57,iron);
  post(95,17,70.54,80.16,.71,.65,iron);
  beam([95,72,17],[103,79.7,17],.44,.39,bronze);
  hang(95,104,17,79.7,[57]);
  hang(78,92,11.67,84.27,[50,51]);
  for (const [x,z,top,end] of [[56,117,16.74,7.18],[60,83,35.42,27],[33,46.6,61.74,49]]) {
    post(x,z,end,top,.11,.11,bronze);
    turned(x,z,end-.45,.21,[[end,.54,gold],[end+1.85,.54,iron],[end+2,.5,gold]],bronze);
  }
}
