// The exporter samples the diagonal at half-block centres and rounds up.
// Keep that exact collision source, but fold its picture over the resulting
// treads and risers. A flat ramp otherwise meets the bottom trim one block
// below its lip, and the player's feet float above it on every step.
export function clockTreads(quads, prepare, flights, width) {
  const ramps = new Map();
  for (const q of quads) {
    if (!q.ramp || q.atlas !== 0 || !q.solid || q.used) continue;
    const [x,y,z] = q.c.map(Math.round);
    const corners = [[x-1,y+1,z-1],[x-1,y-1,z+1],[x+1,y-1,z+1],[x+1,y+1,z-1]];
    if (q.p.every((p,i) => p.every((v,k) => Math.abs(v-corners[i][k])<1e-5)))
      ramps.set(`${x},${y},${z}`, q);
  }
  // Reject a partial match before hiding any of the original faces.
  let base = 0;
  const rows = [];
  for (const [left,first,last] of flights) {
    for (let row=last; row>=first; row--) {
      for (let lane=0; lane<width; lane++) {
        const x=2*(left+lane), z=2*row;
        const q=ramps.get(`${x+1},${base+1},${z+1}`);
        if (!q) return;
        rows.push({q,x,z,base,foot:row===last});
      }
      base+=2;
    }
  }
  for (const {q,x,z,base,foot} of rows) {
    q.used=true;
    const edge=(a,b,t)=>q.uv[a].map((v,i)=>v+(q.uv[b][i]-v)*t);
    function panel(y,d,vertical,t) {
      const h=vertical?y-1:y, end=vertical?d:d+1;
      quads.push(prepare({
        p:[[x,y,d],[x,h,end],[x+2,h,end],[x+2,y,d]],
        uv:[edge(0,1,t),edge(0,1,t+.25),edge(3,2,t+.25),edge(3,2,t)],
        n:vertical?[0,0,1]:[0,1,0], atlas:q.atlas,
        detail:true, decal:true, solid:false, both:false,
      }));
    }
    panel(base+2,z,false,0);
    panel(base+2,z+1,true,.25);
    panel(base+1,z+1,false,.5);
    // Each flight already has a separate bronze or timber starter board.
    if (!foot) panel(base+1,z+2,true,.75);
  }
}
