import { wardExit } from './ward.mjs';

// Both rooms use tileset 43. Sample the plaster and skirting in the twins' room,
// the fastened metal and edge strip in the approach to Edith.
function room(id, grid) {
  if (grid.w !== 25) return;
  if (id === 22 && grid.h === 25 && grid.tile(8,8,1) === 4324 && grid.tile(13,16,1) === 4304) {
    return {
      height: 6, panel: [14,3,17], edge: [14,1,17], ribs: [12,15],
      inside: (x,y) => grid.tile(x,y,1) >= 4304 && grid.tile(x,y,1) < 4352,
    };
  }
  if (id === 85 && grid.h === 119 && grid.tile(12,24,0) === 1612 && grid.tile(12,36,0) === 6846) {
    return {
      height: 8, panel: [27,1,72], edge: [9,8,39],
      ribs: [24,29,36,44,50,60,68,74,85,93,99,106,112],
      // Keep the water and open arena north of e9 visible. The void also
      // produces level surfaces, while the three narrow tunnels use wall art.
      inside: (x,y) => y >= 24 && grid.tile(x,y,0) !== 1536,
    };
  }
}

export function isolation(id, grid, quads, prepare) {
  const layout = room(id,grid);
  if (!layout) return;
  const { height, ribs, inside } = layout;
  const sample = point => quads.find(q => q.solid && q.atlas === 0
    && point.every((v,i) => q.c[i] === v))?.uv;
  const panel = sample(layout.panel), edge = sample(layout.edge);
  if (!panel || !edge) return;
  const [u,v] = edge[0];
  const trim = id === 22
    ? [[u+2,v+17],[u+2,v+25],[u+30,v+25],[u+30,v+17]]
    : [[u+3,v+30],[u+9,v+30],[u+9,v+2],[u+3,v+2]];
  const face = (p,n,uv) => quads.push(prepare({
    p, n, uv, atlas: 0, solid: false, both: false, detail: true, decal: true,
  }));
  // Cover even the low partitions near the southern entrance. The enclosing
  // walls are at least as tall as the ceiling and already close the rib ends.
  for (let i=0, count=quads.length; i<count; i++) {
    const q = quads[i];
    if (!q.solid || q.n[1] !== 1) continue;
    const [x,h,z] = q.c, row = (z-1)/2;
    if (h >= height || !inside((x-1)/2,row)) continue;
    const l=x-1, r=x+1, a=z-1, b=z+1, t=height;
    face([[l,t,b],[l,t,a],[r,t,a],[r,t,b]], [0,-1,0], panel);
    if (id === 85 && x === 25 && row === 118 && h === 0) wardExit(face,trim,panel,q.c,height);
    if (!ribs.includes(row)) continue;
    const back=a+0.06, front=a+0.55, bottom=t-0.36;
    face([[l,bottom,front],[l,bottom,back],[r,bottom,back],[r,bottom,front]], [0,-1,0], trim);
    face([[l,t,front],[l,bottom,front],[r,bottom,front],[r,t,front]], [0,0,1], trim);
    face([[r,t,back],[r,bottom,back],[l,bottom,back],[l,t,back]], [0,0,-1], trim);
  }
}
