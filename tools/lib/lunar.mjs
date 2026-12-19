// The impassable row north of e6 is the rim of the same crater as the sky.
// The open area (including both patrols) stays entirely level.
export function lunarSurface(grid, image, picture) {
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
  for (let z=0; z<20; z++) for (let x=0; x<20; x++) {
    const h = height(x,z), a = x*2, b = z*2;
    const l = 30 + x*32, t = 214 + (19-Math.max(z,6))*24;
    quads.push({solid:true, atlas:3, n:[0,1,0],
      p:[[a,h,b],[a,h,b+2],[a+2,h,b+2],[a+2,h,b]],
      uv:[[l,t+24],[l,t],[l+32,t],[l+32,t+24]]});
    if (h === 0) continue;
    for (const [dx,dz] of [[0,1],[0,-1],[1,0],[-1,0]]) {
      const bottom = height(x+dx,z+dz);
      if (bottom >= h) continue;
      const v = 350 + ((x*13 + z*51)%90);
      const q = picture([a+1+dx,bottom,b+1+dz], [dz,0,-dx], [0,1,0], [dx,0,dz],
        2, h-bottom, [l,v,l+32,v+8*(h-bottom)], 3);
      quads.push({...q, solid:true, both:false});
    }
  }
  return quads;
}
