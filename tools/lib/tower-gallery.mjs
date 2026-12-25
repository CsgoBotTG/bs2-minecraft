import { workshop } from './workshop.mjs';

// The gallery of the skeleton, between the gear stairs and the outside clock.
// All surfaces are cutaways. Leave the two high drops, e9's fog and the
// bonfire alone, including the space occupied by their alternative pages.
export function towerGallery(grid, quads, picture, prepare) {
  if (grid.w!==38 || grid.h!==45 || grid.map.tileset_id!==85 ||
      grid.tile(33,38,2)!==130 || grid.tile(9,27,2)!==826 || grid.tile(21,25,2)!==859 ||
      !grid.anyPassable(23,32) || !grid.anyPassable(9,44) || !grid.anyPassable(23,16)) return;
  const shop = workshop(quads,picture,prepare);
  const {paint} = shop;
  const p = {
    oak:paint(43,47,6,6,1,24,31), iron:paint(46,45,1,5,23,29,30),
    stone:paint(52,13,7), chalk:paint(69,2,81,1,1,13,7), slate:paint(47,44,1),
    brass:paint(43,11,52,2,5,6,14), glass:paint(43,11,52,2,0,6,2),
    pane:paint(19,1,56), head:paint(19,3,56), blue:paint(45,7,52,0,17,7,30),
  };
  if (Object.values(p).some(v=>!v)) return;
  barrel(shop,p,38,64,79,3,[38.5,43.8,49.94,53.42,58.56,63.63]);
  barrel(shop,p,56,84,19,3,[58.63,63.43,68.22,73.21,78.56,83.47],true);
  passages(shop,p);
  sanctuary(shop,p);
  shaft(shop,p);
}

// A shallow, four-panel vault between the existing wall tops. The western
// hall turns at the windows; rotate the whole section, including its ribs.
function barrel({face,beam,post},p,first,end,axis,r,spans,north=false) {
  const {iron,stone,oak,slate,chalk,brass}=p;
  const point=(u,y,v)=>north ? [axis-v,y,u] : [u,y,axis+v];
  const depth=north ? [0,0,1] : [1,0,0];
  const profile=[[-r,3.98],[-r*.67,5.22],[0,6.11],[r*.67,5.22],[r,3.98]];
  for (let i=1; i<profile.length; i++) {
    const [a,y]=profile[i-1], [b,h]=profile[i];
    const len=Math.hypot(b-a,h-y), dz=(b-a)/len, dy=(h-y)/len;
    const up=north ? [-dz,dy,0] : [0,dy,dz];
    const normal=north ? [-dy,-dz,0] : [0,-dz,dy];
    for (let u=first+1; u<end; u+=2)
      face(point(u,y,a),depth,up,normal,2,len,slate);
    for (const u of spans) {
      beam(point(u,y-.11,a),point(u,h-.11,b),.21,.23,oak);
      beam(point(u,y-.24,a),point(u,h-.24,b),.052,.051,chalk);
    }
  }
  for (const s of [-1,1]) {
    const u=s>0 ? end : first;
    const right=north ? [-s,0,0] : [0,0,s];
    for (let v=1-r; v<r; v+=2)
      face(point(u,4,v),right,[0,1,0],depth.map(n=>-n*s),2,2.14,stone);
    beam(point(first,3.91,s*2.9),point(end,3.91,s*2.9),.24,.26,iron);
    beam(point(first,5.13,s*1.94),point(end,5.13,s*1.94),.107,.11,brass);
    for (const at of spans) {
      const [x,,z]=point(at,0,s*2.97);
      post(x,z,0,4,.28,.28,oak);
      for (const h of [.12,3.4,3.76]) post(x,z,h,h+.16,.39,.39,iron);
      post(x,z,3.32,3.41,.4,.4,brass);
    }
  }
  beam(point(first,6,0),point(end,6,0),.24,.24,iron);
}

function passages({face,post,beam,lamp},{iron,oak,brass,glass,slate,chalk}) {
  for (const [x,z] of [[41.81,79],[51.67,79],[60.12,79],[19,60.9],[19,70.59],[19,80.43]]) {
    post(x,z,4.35,6.05,.066,.066,iron);
    post(x,z,4.16,4.41,.17,.17,brass);
    lamp(x,3.24,z,iron,glass);
  }
  // The foreshortened north passage frames the fog and the encounter.
  // Stop the ceiling at the high room so the blue windows are visible.
  for (const [x,z,count,east] of [[47,62,7,false],[22,57,10,true],[19,84,3,false],[64,77,2,true]]) {
    for (let i=0; i<count; i++) {
      const a=east ? x+1+i*2 : x, b=east ? z : z+1+i*2;
      face([a,3.96,b-1],[1,0,0],[0,0,1],[0,-1,0],2,2,slate);
      if (i%2===0) {
        if (east) beam([a-1,3.85,b-1],[a-1,3.85,b+1],.17,.16,oak);
        else beam([a-1,3.85,b-1],[a+1,3.85,b-1],.17,.16,oak);
      }
    }
  }
  for (const [x,z] of [[47,72],[28,57],[36,57],[19,86]]) lamp(x,2.89,z,iron,glass);
  for (const [x,z] of [[47,76],[19,84]]) {
    const s=x===19?-1:1;
    for (const side of [-1,1]) {
      post(x+side*1.09,z+s*.082,.01,4.07,.21,.23,oak);
      beam([x+side*1.11,4.01,z+s*.09],[x,5.26,z+s*.09],.23,.29,iron);
      beam([x+side*1.11,4.17,z+s*.25],[x,5.42,z+s*.25],.065,.063,brass);
      post(x+side*1.09,z+s*.082,3.83,4.08,.38,.36,chalk);
    }
  }
}

function sanctuary({face,post,beam,lamp},{stone,chalk,iron,oak,brass,blue,head,pane,glass}) {
  for (let y=4; y<18; y+=2) for (let x=43; x<52; x+=2)
    face([x,y,62],[-1,0,0],[0,1,0],[0,0,-1],2,2,stone);
  for (const s of [-1,1]) {
    const x=47+5*s, right=[0,0,s], normal=[-s,0,0];
    for (let z=53; z<62; z+=2) for (let y=4; y<18; y+=2)
      face([x,y,z],right,[0,1,0],normal,2,2,stone);
    for (const y of [4.23,11.23,16.9])
      beam([x-s*.085,y,52],[x-s*.085,y,62],.22,.25,oak);
    // Two pairs of blue lancets, using the original western window.
    for (const z of [54,60]) {
      const edge=x-s*.031;
      face([edge,6,z],right,[0,1,0],normal,2,2,pane);
      face([edge,8,z],right,[0,1,0],normal,2,2,head);
      beam([edge,5.84,z-1.11],[edge,5.84,z+1.11],.39,.18,chalk);
      for (const k of [-1,1]) {
        post(edge,z+k,5.9,8.52,.23,.17,oak);
        beam([edge,8.43,z+k],[edge,9.98,z],.24,.17,oak);
      }
    }
    for (const z of [52.29,55.55,58.45,61.73]) {
      post(x-s*.06,z,4.04,17.73,.46,.39,oak);
      for (const y of [4.34,11.48,14.18]) {
        post(x-s*.12,z,y,y+.26,.57,.53,chalk);
        post(x-s*.12,z,y+.26,y+.34,.61,.59,brass);
      }
      beam([x-s*.11,12.67,z],[x-s*1.76,15.92,z],.33,.4,oak);
      beam([x-s*1.75,15.9,z],[47,17.57,z],.33,.4,oak);
      beam([x-s*1.72,15.67,z],[47,17.34,z],.098,.21,brass);
    }
    for (const z of [55.55,58.45]) {
      beam([x,6.28,z],[x-s*.63,6.28,z],.16,.22,iron);
      lamp(x-s*.63,5.36,z,iron,glass);
    }
    // A small stepped dais on the wall under the suspended figure,
    // kept well behind e11 and above the floor.
    for (const [h,d,mat] of [[.28,.56,iron],[.51,.79,chalk],[.72,.92,brass]])
      post(47+s*d/2,52.132,h,h+.17,d,.23,mat);
  }
  // The high shaft opens directly over the north windows. No ceiling
  // over the first two rows, where fall events land.
  for (const x of [43,45,47,49,51]) for (const z of [56,58,60])
    face([x,17.85,z],[1,0,0],[0,0,1],[0,-1,0],2,2,blue);
}

function shaft({beam,post,lamp},{oak,chalk,iron,brass,glass}) {
  // Put the hoist entirely against the masonry, with no crossbeams or
  // floor surfaces over the two drops. The shaft narrows at its top.
  for (const [left,first,end,y,high] of [[44,6,32,18,47.82],[42,34,52,0,21.82]]) {
    for (const s of [-1,1]) {
      const x=s>0 ? 51.98 : left+.02;
      for (const h of [y+2,(y+high)/2,high-1]) {
        beam([x,h,first],[x,h,end],.22,.29,iron);
        beam([x,h+.16,first],[x,h+.16,end],.25,.076,brass);
      }
      const n=first===6?4:3;
      for (let i=0; i<n; i++) {
        const z=first+.29+i*(end-first-.58)/(n-1);
        post(x,z,y,high,.28,.32,oak);
        for (const h of [y+1.67,(y+high)/2-.25,high-1.24])
          post(x,z,h,h+.46,.41,.42,chalk);
        if (i===0 || i===n-1) continue;
        const h=i===1 ? high-6.64 : y+7.86;
        beam([x,h,z],[x-s*.43,h,z],.13,.14,iron);
        lamp(x-s*.43,h-.94,z,iron,glass);
      }
    }
  }
}
