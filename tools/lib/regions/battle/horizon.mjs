import { workshop } from '../../workshop.mjs';

// Rooms with a low perimeter and a black horizon. Use a clear swatch of
// stained glass, ice, lava or vegetation from the local atlas. Last fields
// are the moon's wall (north/east/south/west), fraction along it and radius.
// No changes to the client's sky, fog or event pictures.
const views = new Map([
  [217, [[62,5,35],23,23,1,.44,3.4]],
  [219, [[59,10,43],13,3,0,.42,3.7]],
  [222, [[25,4,39],13,23,0,.55,3.1]],
  [231, [[3,4,3],18,8,0,.69,3.4]],
  [238, [[53,0,45],18,13,3,.38,2.9]],
  [245, [[37,4,53],8,23,0,.72,3.2]],
  [250, [[57,0,89],18,23,0,.75,4.6]],
  [254, [[55,0,31],18,13,0,.69,2.4]],
  [259, [[77,0,39],23,8,0,.36,4.7]],
  [284, [[87,4,59],8,13,0,.59,4.3]],
  [307, [[13,4,11],13,18,1,.64,3]],
  [403, [[178,11,1],23,13,1,.42,5]],
  [404, [[63,6,141],3,3,2,.31,5.8]],
  [405, [[137,8,183],8,8,1,.71,6.4]],
]);

export function horizon(id,grid,quads,picture,prepare) {
  if (!views.has(id) || !grid?.map) return;
  const [source,u,v,side,offset,radius]=views.get(id);
  const colour=workshop(quads,picture,prepare).paint(...source,u,v,u+4,v+4);
  if (!colour) return;
  const W=2*grid.w, D=2*grid.h, high=radius*1.9+5.5;
  // Tangent and inward normal for each side. All faces stay just inside
  // the map, above the paths, with no back face across the overhead view.
  const edges=[[0,0,1,0,W],[W,0,0,1,D],[W,D,-1,0,W],[0,D,0,-1,D]];
  for (const [edge,[x,z,dx,dz,len]] of edges.entries()) {
    const normal=[-dz,0,dx];
    function patch(s,h,w,t,inset,gain) {
      const foot=[x+dx*s-dz*inset,h,z+dz*s+dx*inset];
      quads.push(prepare({...picture(foot,[dx,0,dz],[0,1,0],normal,w,t,colour,0),
        detail:true,decal:true,both:false,lit:true,lampGain:gain}));
    }
    // Dusk bands are split between render sections, so turning toward
    // one end of a long shore cannot cull the entire horizon at once.
    const pieces=Math.ceil(len/12);
    for (let i=0;i<pieces;i++) {
      const size=len/pieces, centre=size*(i+.5);
      for (let j=0;j<12;j++) {
        const h=1.58+j*.125, base=j*1.58+j*(j-1)*.0625;
        patch(centre,base,size,h,.04,.012+.19*(1-j/12)**2);
      }
      // Small groups of sparks over the caldera, sparse stars on the coast.
      for (let k=0;k<6;k++) {
        const n=(17*i+37*edge+11*k+id);
        const a=centre+size*.43*Math.sin(n*12.23);
        const y=high+7*Math.sin(n*2.61)+3*Math.cos(n*1.713);
        if (edge===side && Math.hypot(a-offset*len,y-high)<radius*1.14) continue;
        const w=[.063,.094,.125,.156][n%4];
        patch(a,y,w,w,.09,n%3===0?1.42:.72);
        if (n%13===0) {
          patch(a,y-w,w*.48,3*w,.115,1.32);
          patch(a,y+w*.25,w*2.4,w*.48,.13,1.32);
        }
      }
    }
    if (side!==edge) continue;
    // Thin stepped crescent in the upper sky. The shadow is an absence
    // of lit strips, so the opening shows the actual horizon behind it.
    const full=id===259 || id===404 || id===284;
    const cx=len*offset;
    for (let i=0;i<32;i++) {
      const y=(i+.5)/16-1;
      const right=Math.sqrt(1-y*y);
      const cut=.43-Math.sqrt(Math.max(0,.96**2-(y-.19)**2));
      const end=full || y<-.77 ? right : Math.min(right,cut);
      if (right+end<.01) continue;
      patch(cx+radius*(end-right)/2,high+radius*(y-1/32),radius*(right+end),
        radius/16,.18,full ? .82+.15*Math.floor(i/8) : 1.45);
    }
    for (const [s,level,span] of [[-.53,-.51,2.3],[.39,-.66,2.05],[-.92,-.78,1.61]]) {
      const w=Math.min(span*radius,len*.32);
      patch(cx+s*radius,high+level*radius,w,.13,.26,.16);
    }
  }
}
