import { beamBuilder } from './city.mjs';

// Fixed scenery only. Sample the actual map's static atlas, never a slot number:
// changing the set of requested tiles can move every slot.
export function workshop(quads, picture, prepare) {
  const beam = beamBuilder(quads, picture, prepare);
  function paint(x,y,z, l=0,t=0,r=32,b=32) {
    const source = quads.find(q => q.solid && q.atlas === 0 &&
      q.c[0] === x && q.c[1] === y && q.c[2] === z);
    if (!source) return null;
    const u = Math.round(Math.min(...source.uv.map(p => p[0])));
    const v = Math.round(Math.min(...source.uv.map(p => p[1])));
    return [u+l,v+t,u+r,v+b];
  }
  function face(base, right, up, normal, width, height, colour, lit=false) {
    quads.push(prepare({
      ...picture(base,right,up,normal,width,height,colour,0),
      detail:true, decal:true, both:false, lit, lampGain:1,
    }));
  }
  function post(x,z,lo,hi,w,d,mat) {
    beam([x,lo,z],[x,hi,z],w,d,mat);
  }
  function lamp(x,y,z,metal,glass) {
    for (const sign of [-1,1]) {
      face([x,y,z+sign*.2],[sign,0,0],[0,1,0],[0,0,sign],.40,.64,glass,true);
      face([x+sign*.2,y,z],[0,0,-sign],[0,1,0],[sign,0,0],.4,.64,glass,true);
      for (const side of [-1,1]) post(x+side*.19,z+sign*.19,y,y+.64,.045,.045,metal);
      beam([x+sign*.28,y+.69,z],[x,y+.94,z],.085,.5,metal);
    }
    post(x,z,y-.08,y,.5,.5,metal);
    post(x,z,y+.64,y+.7,.56,.56,metal);
  }
  // Transparent parts of a source picture must remain cut out. Unlike face(),
  // avoid the opaque material resampling path.
  function cutout(base, right, up, normal, width, height, colour) {
    quads.push(prepare({
      ...picture(base,right,up,normal,width,height,colour,0),
      detail:true, decal:true, both:false,
    }));
  }
  // Eight-sided rims, crockery and pointed roofs. One swatch per band.
  // All points are local to the same map as the source, in block units.
  function turned(x,z,y,r,bands,cap) {
    const point = (i,h,d) => [x+d*Math.sin(i*Math.PI/4),h,z+d*Math.cos(i*Math.PI/4)];
    function panel(p,n,[l,t,right,b]) {
      quads.push(prepare({p,n,uv:[[l,t],[l,b],[right,b],[right,t]],atlas:0,
        solid:false, both:false, detail:true, decal:true, lampGain:1}));
    }
    for (const [h,d,colour] of bands) {
      for (let i=0; i<8; i++) {
        const a=(i+.5)*Math.PI/4;
        panel([point(i,h,d),point(i,y,r),point(i+1,y,r),point(i+1,h,d)],
          [Math.sin(a), (r-d)*Math.cos(Math.PI/8)/(h-y), Math.cos(a)],colour);
      }
      y=h;
      r=d;
    }
    if (cap) for (let i=0; i<8; i+=2)
      panel([point(i,y,r),point(i+1,y,r),point(i+2,y,r),[x,y,z]], [0,1,0],cap);
  }
  return { beam, paint, face, post, lamp, cutout, turned };
}

export function sample(q,l=0,t=0,r=32,b=32) {
  const [u,v] = q.uv[0].map(Math.round);
  return [u+l,v+t,u+r,v+b];
}
