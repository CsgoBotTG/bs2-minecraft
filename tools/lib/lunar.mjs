// The impassable row north of e6 is the rim of the same crater as the sky.
// The open area (including both patrols) stays entirely level.
export function lunarSurface(grid, image) {
  if (grid.w !== 20 || grid.h !== 20 || image?.width !== 700 || image.height !== 550) return null;
  for (let x=0; x<20; x++) {
    if (grid.tile(x,5,2) !== 264 || grid.anyPassable(x,5)) return null;
    for (let z=6; z<20; z++) if (!grid.anyPassable(x,z)) return null;
  }
  const quads = [];
  function height(x,z) {
    if (z >= 6 || z < 0 || x < 0 || x >= 20) return 0;
    const d = Math.abs(x-10);
    return 3 + Math.round(.48*d + (5-z)*(.45 + .22*Math.cos(x)) +
      Math.sin(2.6*x + z)**2 * (d > 2 ? 3 : 1));
  }
  // Use the same world projection for all shared vertices. Above the floor
  // a shear gives vertical faces texture area too, including east/west cuts.
  function uv([x,y,z]) {
    const run=Math.max(0,12-z);
    return [30+16*x+2.25*run-2.25*y,550-12*Math.abs(z-12)-10*y];
  }
  function rock(p,n) {
    quads.push({solid:true, atlas:3, n, p, uv:p.map(uv), both:false});
  }
  for (let z=0; z<20; z++) for (let x=0; x<20; x++) {
    const h = height(x,z), a = x*2, b = z*2;
    rock([[a,h,b],[a,h,b+2],[a+2,h,b+2],[a+2,h,b]],[0,1,0]);
    if (h === 0) continue;
    for (const [dx,dz] of [[0,1],[0,-1],[1,0],[-1,0]]) {
      const bottom = height(x+dx,z+dz);
      if (bottom >= h) continue;
      const edge=(side,y)=>[a+1+dx+side*dz,y,b+1+dz-side*dx];
      rock([edge(-1,h),edge(-1,bottom),edge(1,bottom),edge(1,h)],[dx,0,dz]);
    }
  }
  basin(quads);
  return quads;
}

// The playable basin reaches the map boundary. A broken lip fits within
// the outer 0.6 blocks, below the camera and outside every cell centre.
// Two taller horns at the south end frame the landing on the way back.
function basin(quads) {
  function bank(x,z,dx,dz,profile) {
    const point=(d,h,inset)=>[x+d*dx+inset*dz,h,z+d*dz-inset*dx];
    let last;
    for (const [d,h,depth] of profile) {
      const row=[point(d,0,depth),point(d,h,depth*.28),point(d,0,.01)];
      if (last) for (let k=0;k<2;k++) {
        const p=[last[k],last[k+1],row[k+1],row[k]];
        // The diagonal cross product averages the two triangular slopes.
        const [a,b,c,e]=p;
        const [i,j,l]=c.map((v,n)=>v-a[n]), [u,v,w]=e.map((v,n)=>v-b[n]);
        const n=[j*w-l*v,l*u-i*w,i*v-j*u];
        const uv=p.map(([X,Y,Z])=>[30+16*X-18*Y*dz,550-12*(Z-12)-18*Y*dx]);
        quads.push({p,n,uv,atlas:3,detail:true,decal:true,solid:false,both:false});
      }
      last=row;
    }
  }
  bank(0,14,0,1,[[0,0,.2],[2,.45,.48],[4,1.22,.55],[7,.37,.31],[10,0,.4]]);
  bank(40,29,0,-1,[[0,0,.25],[2,.38,.54],[4,.23,.38],[8,1.13,.58],[12,.51,.39],[14,0,.22]]);
  bank(4,40,1,0,[[0,0,.41],[5,.32,.6],[10,.48,.41],[13,1.38,.58],
    [15,.28,.32],[17,.07,.29],[19,.49,.48],[20,1.01,.57],[24,.36,.53],[31,0,.36]]);
}
