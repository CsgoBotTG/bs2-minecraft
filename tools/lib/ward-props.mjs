import { sample } from './workshop.mjs';

// Remove only a complete static stack on its original level floor.
// A single missing pane, changed texture or unsupported foot keeps the source.
export function takeCross(quads,x,y,z,levels) {
  const local=quads.filter(q=>q.c[0]===x && q.c[2]===z && q.atlas===0);
  if (!local.some(q=>q.solid && q.n[1]===1 && q.c[1]===y)) return;
  const panes=local.filter(q=>q.standee && !q.solid && q.both && !q.detail);
  if (panes.length!==2*levels.length) return;
  const fronts=[];
  for (const height of levels) {
    const a=panes.find(q=>q.c[1]===height && q.n[2]===1);
    const b=panes.find(q=>q.c[1]===height && q.n[0]===1);
    if (!a || !b || !a.uv.every(([u,v],k)=>u===b.uv[k][0] && v===b.uv[k][1])) return;
    fronts.push(a);
  }
  for (const q of panes) quads.splice(quads.indexOf(q),1);
  return fronts;
}

// 70. Broken stone on the runner and in the two side lanes. Each chip
// rests on the floor, within the original obstructed cell. Use the blue
// facets of VXTileE 943, avoiding the transparent gaps between stones.
export function rubble(grid,quads,prepare) {
  if (grid.w!==30 || grid.h!==30 || grid.tile(11,24,2)!==349) return;
  for (const [i,j] of [[11,20],[16,23],[20,24],[9,27]]) {
    if (grid.tile(i,j,2)!==943 || grid.anyPassable(i,j)) continue;
    const x=2*i+1, z=2*j+1;
    const panes=takeCross(quads,x,0,z,[.8125]);
    if (!panes) continue;
    const top=sample(panes[0],8,10,16,14), side=sample(panes[0],18,19,22,27);
    const face=surface(quads,prepare);
    const flip=i%2 ? 1 : -1;
    for (const [dx,dz,w,d,h,angle] of [
      [-.26,-.21,.48,.33,.79,.32],[.41,.2,.34,.31,.52,-.54],[-.38,.49,.28,.19,.3,.16],
    ]) {
      const c=Math.cos(angle), s=Math.sin(angle);
      const point=(u,v)=>[x+flip*dx+c*u-s*v,0,z+dz+s*u+c*v];
      const base=[point(-w,-d),point(-w,d),point(w,d),point(w,-d)];
      const lid=base.map(([a,,b],k)=>[a,h*(k<2 ? .72 : 1),b]);
      face(lid,[-c*.28*h/(2*w),1,-s*.28*h/(2*w)],top);
      for (let k=0;k<4;k++) {
        const next=(k+1)%4;
        const [a,,b]=base[k], [u,,v]=base[next];
        face([lid[k],base[k],base[next],lid[next]],[b-v,0,u-a],side);
      }
    }
  }
}

function surface(quads,prepare) {
  return (p,n,[u,v,r,b])=>quads.push(prepare({
    p,n,uv:[[u,v],[u,b],[r,b],[r,v]],atlas:0,solid:false,both:false,detail:true,decal:true,
  }));
}
