import { sample } from '../../workshop.mjs';

// Hanover. The two portals are painted on both sides of the cutting, with
// a black semicircle above each opening and nothing between the facades.
// Keep the original upper courses and carry the brickwork over the divider.
export function arches(grid, quads, prepare, {face,post,beam,paint,lamp}) {
  for (const [i,tile] of [69,70,68,69,70].entries())
    if (grid.tile(13+i,38,2)!==tile || grid.anyPassable(13+i,38)===(i===2)) return quads;
  const front=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[2]>76 && q.c[2]<78 && q.c[0]>26 && q.c[0]<36);
  const at=(x,y)=>front.find(q=>q.c[2]>77.9 && Math.abs(q.c[0]-x)<.02 && q.c[1]===y);
  if (front.length!==62 || ![1,3,5,7].every(h=>at(27,h)) || !at(31,1)) return quads;
  const brick=sample(at(31,1)), coping=sample(at(27,7),1,1,31,9);
  const trim=sample(at(27,3),6,14,10,19), light=sample(at(27,7),16,21,31,30);
  const removed=new Set(front.filter(q=>q.c[1]<4 && q.c[0]!==31));
  // Cap the stepped top of the median wall back to the north end.
  for (const [z,y,d] of [[68,2,4],[72,4,4],[75,2,2]])
    post(31,z,y-.04,y+.15,2,d,coping);
  face([31,2,74],[1,0,0],[0,1,0],[0,0,1],2,2,brick);
  for (const s of [-1,1]) {
    const z=77+s*.98;
    for (let h=2; h<12; h+=2)
      face([31,h,z],[s,0,0],[0,1,0],[0,0,s],2,2,h>=6 ? sample(at(27,7),0,1,32,32) : brick);
    for (const h of [5.89,11.92])
      beam([25.98,h,z],[36.02,h,z],.24,.39,coping);
    for (const x of [26.13,29.91,32.09,35.87]) {
      post(x,z,0,2.14,.28,.26,brick);
      post(x,z,1.99,2.15,.42,.42,coping);
    }
  }
  post(31,77,11.99,12.21,10,2.26,coping);
  const metal=paint(37,7,24,1,18,31,26), glass=paint(57,10,55,7,3,14,9);
  if (metal && glass) {
    beam([31,4.52,77.97],[31,4.52,78.85],.13,.13,metal);
    lamp(31,3.59,78.63,metal,glass);
  }

  // Stone lining of the jambs and intrados. The radius is measured from
  // the painted opening. The centre of each walkable tile has full height.
  const radius=1.79, spring=2.1, count=11;
  for (const x of [28,34]) {
    for (const s of [-1,1]) {
      face([x+s*radius,0,77],[0,0,s],[0,1,0],[-s,0,0],1.98,spring,brick);
      for (const end of [-1,1])
        face([x+s*(1+radius/2),spring,77+end*.98],[end,0,0],[0,1,0],[0,0,end],
          2-radius,4-spring,brick);
    }
    const point=i=>[x-radius*Math.cos(i*Math.PI/count),spring+radius*Math.sin(i*Math.PI/count)];
    for (let i=0; i<count; i++) {
      const [a,y]=point(i), [b,h]=point(i+1);
      const angle=Math.PI*(i+.5)/count;
      face([a,y,77],[0,0,-1],[Math.sin(angle),Math.cos(angle),0],
        [Math.cos(angle),-Math.sin(angle),0],1.97,Math.hypot(b-a,h-y),brick);
      for (const s of [-1,1]) {
        const z=77+s*.98;
        const p=[[a,4,z],[a,y,z],[b,h,z],[b,4,z]];
        const [l,t,r,d]=brick;
        quads.push(prepare({p:s>0?p:p.reverse(),n:[0,0,s],uv:[[l,t],[l,d],[r,d],[r,t]],
          atlas:0,solid:false,both:false,detail:true,decal:true,lampGain:1}));
        const key=i===5, dz=z+s*(key ? .13 : .06);
        beam([a,y,dz],[b,h,dz],key ? .44 : .26,.24,key?light:i%2?trim:coping);
      }
    }
  }
  return quads.filter(q=>!removed.has(q));
}
