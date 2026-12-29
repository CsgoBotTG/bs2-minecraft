import { workshop } from '../../workshop.mjs';

// The moving handle and its socket belong to the event. Free switches turn
// towards the camera, so leave the entire swept cylinder open above the shoe.
// Five switches lie flat against masonry instead (247 faces east).
const wall = new Set([236,242,245,247,405]);

export function levers(id,grid,quads,picture,prepare) {
  if (!grid?.map?.events || id===280) return;
  for (const event of grid.map.events.values()) {
    if (event.name!=='レバー') continue;
    // The ship's cabin projects over the next cell. Map405_events places
    // e9 on its outer face at (115, 2, 168.05), south of the trigger.
    const x=2*event.x+1, z=2*event.y+1+(id===405 ? 2 : 0);
    const y=({227:12,228:-4,229:-4,282:6,283:-4,405:2})[id] ?? 0;
    // Match the local stone or wood, including rooms with animated water
    // under the pedestal. Never read an event or an animated atlas slot.
    let source, best=Infinity;
    for (const q of quads) {
      if (!q.solid || q.atlas!==0 || q.ramp) continue;
      const [a,b,c]=q.c;
      const distance=(x-a)**2+(z-c)**2+(y-b)**2;
      if (distance<best) { source=q; best=distance; }
    }
    if (!source) continue;
    const [u,v]=[0,1].map(k=>Math.round(Math.min(...source.uv.map(p=>p[k]))));
    const iron=[u+4,v+5,u+28,v+26], edge=[u+3,v+4,u+15,v+12];
    const light=[u+12,v+11,u+20,v+19];
    const {post,beam,turned}=workshop(quads,picture,q=>{
      const [a,b]=q.uv[0];
      if (a===light[0] && b===light[1]) { q.lit=true; q.lampGain=2.8; }
      else q.lampGain=a===iron[0] ? .28 : 1.12;
      return prepare(q);
    });
    if (wall.has(id)) {
      // Inset the backplate just behind the plane at 0.05 from the wall.
      const at=(dx,h,d)=>id===247 ? [x+1+d,y+h,z+dx] : [x+dx,y+h,z+1+d];
      function bar(a,b,h,k,w,d,mat) {
        const A=at(a,h,d), B=at(b,k,d);
        if (id===247) beam(A,B,.085,w,mat);
        else beam(A,B,w,.085,mat);
      }
      const [X,Y,Z]=at(0,0,.017);
      post(X,Z,Y,Y+2.55,id===247?.06:1.88,id===247?1.88:.06,iron);
      for (const s of [-1,1]) {
        bar(.89*s,.89*s,0,2.57,.14,.085,edge);
        bar(.89*s,0,2.53,3.16,.17,.09,iron);
        bar(.89*s,0,2.53,3.16,.055,.15,edge);
        for (const h of [.28,2.38]) bar(.89*s,.89*s,h,h+.12,.12,.17,light);
      }
      // Two pivot cheeks and their caps flank the animated wall plate.
      // Keep the entire 24-pixel switch frame in front of the backing.
      for (const s of [-1,1]) {
        bar(.79*s,.97*s,.92,.92,.17,.15,iron);
        bar(.81*s,.95*s,.92,.92,.11,.195,light);
        bar(.84*s,.94*s,1.81,1.81,.06,.17,edge);
        if (s<0) bar(-.94,-.84,1.96,1.96,.06,.17,edge);
      }
      bar(-.98,.98,.1,.1,.19,.12,edge);
      bar(0,0,2.57,2.98,.11,.1,light);
      continue;
    }
    // Stepped octagonal drum, four finials and two open bands. Each socket
    // fits in one event tile, even when the exit is in the adjacent cell.
    turned(x,z,y+.008,1,[
      [y+.14,1,iron],[y+.19,.95,edge],[y+.29,.86,iron],
      [y+.32,.86,edge],[y+.38,.78,iron],
    ],iron);
    // A fixed axle across the shoe. Only its end bearings rise out of
    // the socket. The live page still owns the handle and its movement.
    beam([x,y+.49,z-.93],[x,y+.49,z+.93],.23,.2,iron);
    for (const s of [-1,1]) {
      const Z=z+.87*s;
      post(x,Z,y+.16,y+.65,.38,.2,iron);
      post(x,Z,y+.61,y+.69,.44,.21,edge);
      post(x,z+.98*s,y+.43,y+.55,.12,.034,light);
    }
    for (const sx of [-1,1]) for (const sz of [-1,1]) {
      const X=x+.68*sx, Z=z+.68*sz;
      post(X,Z,y+.012,y+.24,.3,.3,iron);
      post(X,Z,y+.24,y+.32,.28,.28,edge);
      post(X,Z,y+.32,y+.75,.18,.18,iron);
      post(X,Z,y+.72,y+.79,.24,.24,edge);
      turned(X,Z,y+.79,.074,[[y+.97,.13,light],[y+1.21,.012,light]]);
      post(X,Z,y+.954,y+.99,.24,.24,iron);
    }
    for (const s of [-1,1]) {
      for (const h of [.36,.53]) {
        beam([x-.68,y+h,z+.69*s],[x+.68,y+h,z+.69*s],.048,.055,edge);
        beam([x+.69*s,y+h,z-.68],[x+.69*s,y+h,z+.68],.055,.048,edge);
      }
      post(x,z+.73*s,y+.31,y+.59,.16,.09,iron);
      post(x+.73*s,z,y+.31,y+.59,.09,.16,iron);
      // Single and double notches mark opposite ends of the throw.
      for (const dx of (s>0 ? [0] : [-.047,.047]))
        post(x+.78*s,z+dx,y+.39,y+.51,.03,.046,light);
    }
  }
}
