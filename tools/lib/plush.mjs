// TileD 739..765, on the two blocked rows in the nursery. Project the drawing
// onto the front of the stuffing. Only use unmarked fabric around the back.
export function plush(grid, input, prepare) {
  if (grid.w !== 25 || grid.h !== 20) return input;
  for (let z=8; z<=11; z++) for (let x=16; x<=18; x++)
    if (grid.tile(x,z,2) !== 739+8*(z-8)+x-16 || grid.anyPassable(x,z) !== (z<10)) return input;
  const cross = input.filter(q => q.both && !q.solid && q.atlas===0 &&
    (q.c[0]===35 && Math.abs(q.c[2]-23)<=2 || q.c[2]===23 && Math.abs(q.c[0]-35)<=2));
  if (cross.length !== 24) return input;
  const out = input.filter(q=>!cross.includes(q));
  // The pendant at (34,21.8) ends at 5.06. The original 103-pixel
  // silhouette pierced both the shade and the 6.03 ceiling. Scale about
  // the paws, keeping the projection and the blocked rows unchanged.
  const scale = .75;
  const sin = Math.sin(-.48), cos = Math.cos(-.48);
  const turn = (x,y,z) => [cos*x+sin*z,y,cos*z-sin*x];
  function stuffing(x,y,z,rx,ry,rz,tilt=0) {
    const seam = (i,j) => {
      const a = i*Math.PI/8, b = (j/10-.5)*Math.PI;
      const r = Math.max(.02,Math.cos(b)), u = Math.sin(a)*r, v = Math.sin(b), w = Math.cos(a)*r;
      const px = x+rx*u+tilt*v, py = y+ry*v;
      const [dx,dy,dz] = turn((px-48)/16,(121-py)/16,z+rz*w);
      return {p:[35+scale*dx,scale*dy,22+scale*dz], uv:[px,py], n:turn(u/rx,-v/ry,w/(16*rz))};
    };
    for (let i=-8; i<8; i++) for (let j=0; j<10; j++) {
      const points=[seam(i,j),seam(i,j+1),seam(i+1,j+1),seam(i+1,j)];
      const front = i>=-4 && i<4;
      out.push(prepare({p:points.map(p=>p.p), n:seam(i+.5,j+.5).n, atlas:3, solid:false, both:false,
        detail:true, decal:true, uv:front ? points.map(p=>p.uv) : [[24,37],[24,46],[34,46],[34,37]]}));
    }
  }
  stuffing(48,85,-.35,25,26,1.15);
  for (const sign of [-1,1]) {
    stuffing(48+26*sign,30,-.46,12,12,.54);
    stuffing(48+25*sign,105,.48,13,16,1.04,-3*sign);
    stuffing(48+23*sign,87,.66,9,12,.57,-7*sign);
  }
  stuffing(48,53,0,36,28,1.72);
  stuffing(48,70,1.48,15,10,.53);
  return out;
}
