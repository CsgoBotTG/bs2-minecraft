import { beamBuilder } from './city.mjs';

// The landing is open to the clockwork panorama. The two drives sit behind
// the parapet and leave the centre clear for e5's eight-step descent.
export function clockNest(grid, quads, picture, prepare) {
  if (grid.w !== 30 || grid.h !== 45 || grid.tile(15,14,2) !== 460 ||
      grid.tile(15,15,2) !== 446 || grid.anyPassable(15,14) || !grid.anyPassable(15,15)) return;
  const source = (x,y,z) => quads.find(q => q.solid && q.atlas === 0 &&
    q.c[0] === x && q.c[1] === y && q.c[2] === z);
  const post = source(20,3,37), rail = source(31,3,30), brass = source(31,0,33);
  if (!post || !rail || !brass) return;
  const sample = (q,l,t,r,b) => {
    const [u,v] = q.uv[0].map(Math.round);
    return [u+l,v+t,u+r,v+b];
  };
  const iron = sample(post,4,0,16,32), rim = sample(rail,3,8,29,25);
  const gold = sample(brass,9,10,21,24);
  const beam = beamBuilder(quads, picture, prepare);
  function wheel(x,y,z,r,phase) {
    const point = (angle, distance) => [x+distance*Math.cos(angle), y+distance*Math.sin(angle), z];
    for (let i=0; i<24; i++) {
      const a = i*Math.PI/12 + phase;
      beam(point(a,r), point(a+Math.PI/12,r), r*.14, .43, rim);
      if (i%2 === 0) beam(point(a,r*1.03), point(a,r*1.25), r*.15, .34, iron);
      if (i%4 === 0) beam(point(a,r*.1), point(a,r*.95), r*.12, .23, gold);
    }
    beam([x,y,z-.48], [x,y,z+.36], r*.46, r*.46, iron);
    beam([x,y,z+.36], [x,y,z+.44], r*.21, r*.21, gold);
  }
  for (const sign of [-1,1]) {
    const x = 31+sign*7.75;
    wheel(x,5.25,28.7,2.38, sign*.17);
    wheel(x+sign*1.16,9.43,28.7,1.4, sign*.31);
    beam([x,4,28.2], [x,11.4,28.2], .56,.52,iron);
    beam([x+sign*1.16,4,28.2], [x+sign*1.16,11.4,28.2], .42,.5,rim);
    // Two bands follow the long side walls, interrupted at the bearings.
    const edge = 31+sign*10.86;
    for (const y of [1.12,8.48]) beam([edge,y,30], [edge,y,46], .27,.24,rim);
    for (const z of [30.4,37.4,45.55]) {
      beam([edge,0,z], [edge,12,z], .32,.6,iron);
      for (const y of [1.12,8.48]) beam([edge,y-.27,z], [edge,y+.27,z], .48,.78,gold);
    }
  }
  for (const y of [.4,3.8]) beam([20,y,30.05], [42,y,30.05], .22,.16,iron);
  for (let x=21; x<=41; x+=2) {
    beam([x,.53,30.05], [x,3.69,30.05], .15,.15,iron);
    beam([x,1.85,30.13], [x,2.18,30.13], .33,.15,gold);
  }
}
