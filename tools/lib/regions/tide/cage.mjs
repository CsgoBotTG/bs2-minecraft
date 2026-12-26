// The rose-covered birdcage in the clearing on 162 occupies eight closed
// tiles. Its backing is a solid column of trees, the passage on the left
// leads to the pickup at (20,3). Leave the entire passage open.
export function cage(grid, quads, picture, prepare, {paint,limb,turned,crown,face}) {
  const tiles=[[23,8,915],[24,8,934],[23,9,923],[24,9,924],
    [25,9,927],[23,10,931],[24,10,932],[25,10,935]];
  const plots=new Set();
  for (const [x,z,id] of tiles) {
    if (grid.tile(x,z,2)!==id || grid.anyPassable(x,z)) return quads;
    plots.add(60*(2*z+1)+2*x+1);
  }
  const removed=new Set(quads.filter(q=>q.solid && q.atlas===0 && q.c[1]>0 &&
    plots.has(60*(q.c[2]-q.n[2])+q.c[0]-q.n[0])));
  const tops=[...removed].filter(q=>q.n[1]===1);
  if (tops.length!==8 || tops.some(q=>q.c[1]!== (q.c[0]===51?4:6))) return quads;
  const metal=paint(46,3,19,10,3,13,28), rim=paint(46,1,19,12,16,15,20);
  const door=paint(49,3,22), red=paint(49,5,22,17,11,21,15);
  const pink=paint(49,5,22,13,10,17,14), leaf=paint(51,1,22,21,19,27,25);
  const bark=paint(53,3,20), root=paint(53,1,20), grass=paint(45,0,21);
  if (![metal,rim,door,red,pink,leaf,bark,root,grass].every(Boolean)) return quads;
  const patch=(...args)=>quads.push(prepare({...picture(...args,0),solid:true}));
  for (const [x,z] of tiles)
    patch([x*2+1,0,z*2+2],[1,0,0],[0,0,-1],[0,1,0],2,2,grass);
  for (const [x,z,dx,dz,h] of [[47,16,0,1,6],[49,16,0,1,6],
      [50,17,-1,0,6],[51,18,0,1,4],[52,19,-1,0,4]])
    for (let y=0; y<h; y+=2)
      patch([x,y,z],[dz,0,-dx],[0,1,0],[dx,0,dz],2,2,y?bark:root);

  const x=48.58, z=19.39, r=2.39;
  const at=(i,h,d,w)=>[x+d*Math.sin(i*Math.PI/8),h,z+d*Math.cos(i*Math.PI/8),w];
  turned(x,z,.01,r+.04,[[.25,r+.04,metal],[.44,r-.04,rim]],metal);
  for (const [h,width] of [[.5,.075],[2.43,.055],[3.72,.094],[4.07,.06],[5.49,.067]]) {
    const radius=h>5?1.69:r;
    limb(Array.from({length:17},(_,i)=>at(i,h,radius,width)),rim,6);
  }
  for (let i=0; i<16; i++) {
    const size=i%4 ? .064 : .098;
    const start=i===0?2.45:.37;
    limb([at(i,start,r,size),at(i,3.98,r,size),at(i,4.76,2.2,size),
      at(i,5.49,1.69,size),at(i,6.01,1,size),at(i,6.24,.15,size)],metal,6);
  }
  turned(x,z,6.15,.42,[[6.36,.41,rim],[6.71,.16,metal]],rim);
  limb(Array.from({length:13},(_,i)=>[x+.34*Math.sin(i*Math.PI/6),
    6.99+.36*Math.cos(i*Math.PI/6),z,.072]),metal,6);
  face([x,.46,z+2.28],[1,0,0],[0,1,0],[0,0,1],1.81,1.95,door);
  // One old rose winds up from the base and another crosses the dome.
  const ivy=[[2,.39,r],[2.62,1.4,r],[2.43,2.4,r],[1.37,3.68,r],[.23,3.99,r],
    [-1.4,4.35,r-.03],[-2.36,5.31,1.88],[-3.5,6.13,1.04],[-5,6.23,.25]];
  limb(ivy.map(([i,h,d])=>at(i,h,d+.07,.084)),leaf);
  for (const [j,[i,h,d]] of ivy.entries()) {
    const [u,,v]=at(i,h,d+.16,0);
    crown(u,h,v,.48,.29,.41,leaf,.08);
    if (j%3===0) continue;
    const [a,,b]=at(i,h,d+.47,0);
    crown(a,h+.1,b,.25,.24,.21,red,-.04);
    crown(a-.09,h+.22,b+.07,.15,.13,.16,pink,.02);
  }
  return quads.filter(q=>!removed.has(q));
}
