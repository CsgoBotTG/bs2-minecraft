// The four maze states differ by the fungi and flowers in the original game.
// Preserve the symmetry of the exits, and leave the mushroom markers of
// duchess.mjs intact. Sample the blue bark and violet foliage from the walls.
const crossing=[30,30,49,[28,1,3,13,3,19,24],[27,4,1,21,0,31,30],[31,0,27]];
export const groveSamples={
  72:[20,20,38,[18,1,3,13,3,19,24],[17,4,1,21,0,31,30],[18,3,3,13,1,21,8]],
  87:crossing, 88:crossing, 89:crossing, 90:crossing,
};

export function grove({beam,turned},[bark,leaves,tip],id) {
  // Branches fork high enough for enemies and the camera. Stagger the
  // clusters above the tree line so that patches of sky show between them.
  function crown(x,z,h,r) {
    turned(x,z,h,.43,[
      [h+.48,.53*r,bark],[h+.95,r,leaves],[h+1.78,r*.86,leaves],
      [h+2.5,r*.41,tip],
    ],tip);
  }
  function bough(x,z,dx,dz,h,r) {
    const point=(t,y)=>[x+dx*t,y,z+dz*t];
    beam(point(0,2.6),point(.28,4.56),.67,.69,bark);
    beam(point(.25,4.39),point(1,h+.21),.47,.49,bark);
    beam(point(.25,4.34),point(-.32,h-.43),.35,.38,bark);
    beam(point(-.3,h-.54),point(-.57,h+.54),.23,.26,bark);
    crown(x+dx,z+dz,h,r);
  }
  if (id===72) {
    // Funnel into the blue-cap glade. The middle and the southern rim
    // remain open behind the existing giant mushroom and both enemies.
    for (const [x,z,s] of [[18,3,-1],[22,7,1],[10,11,-1],[30,11,1],
        [6,16,-1],[34,19,1],[4,25,-1],[36,29,1]]) {
      const h=5.3+(z%4)*.78;
      bough(x,z,-s*1.56,0,h,2.22);
      beam([x,.08,z],[x,3.69,z],.48,.85,bark);
      for (const side of [-1,1])
        beam([x,1.59,z],[x,.28,z+1.28*side],.24,.28,bark);
    }
    return;
  }
  // Each step of the maze has its own canopy silhouette. Continue the
  // existing cut branches around the centre, stopping short of the crossing.
  const [high,low,spread]=[[7.83,5.26,2.27],[5.1,7.71,2.01],
    [8.17,6.89,1.68],[5.52,5.16,2.54]][id-87];
  for (const s of [-1,1]) {
    const edge=31+3*s;
    for (const [t,h] of [[9,high],[22,low],[40,low],[52,high]]) {
      bough(edge,t,-1.34*s,0,h+.55*s,spread);
      bough(t,edge,0,-1.34*s,h-.55*s,spread);
    }
    for (const t of [6,17,44,55]) {
      // Thin twigs grow back from the sawn-looking ends of the old boughs.
      const X=edge-1.53*s;
      beam([X,4.06,t],[X,4.71,t+1.52],.23,.21,bark);
      beam([t,4.06,X],[t+1.52,4.71,X],.21,.23,bark);
    }
  }
}
