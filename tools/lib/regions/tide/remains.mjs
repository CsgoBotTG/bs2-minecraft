// Map 162. The moss-covered skeleton is a single eight-column tile drawing.
// The wall solver extrudes it into a stepped tower and repeats the skull on
// its sides. Retain the painted tiles as the bed under the ribs, except for
// the two skull tiles which are folded up on the front of the head.
export function remains(grid, quads, prepare, {limb,crown}, {paint,face}) {
  const footprint = new Set();
  for (const [row,end] of [[13,22],[14,23],[15,24],[16,24],[17,24],[18,19]]) {
    for (let x=17; x<=end; x++) {
      if (row===17 && x===22) continue; // the notch by the sword
      if (grid.tile(x,row,2)!==848+(row-13)*8+x-17 || grid.anyPassable(x,row)) return quads;
      footprint.add(row*grid.w+x);
    }
  }
  const inBody = q => {
    if (!q.solid || q.atlas!==0 || q.c[1]<=0) return false;
    const x=Math.floor((q.c[0]-q.n[0]*.1)/2), z=Math.floor((q.c[2]-q.n[2]*.1)/2);
    return footprint.has(z*grid.w+x);
  };
  const tops = quads.filter(q => inBody(q) && q.n[1]===1);
  if (tops.length!==footprint.size || !tops.every(q => [8,10,12].includes(q.c[1]))) return quads;
  const grass = quads.find(q => q.solid && q.atlas===0 && q.c[0]===33 && q.c[1]===0 && q.c[2]===37);
  const brow = paint(39,12,35,3,7,23,32), jaw = paint(39,12,37,3,0,24,28);
  const bone = paint(34,5,31,15,3,19,7), pale = paint(39,12,37,4,0,8,7);
  const moss = paint(39,12,35,10,13,18,26), ivy = paint(39,12,31,4,5,15,19);
  const petal = paint(34,3,31,20,17,26,21);
  if (!grass || !brow || !jaw || !bone || !pale || !moss || !ivy || !petal) return quads;
  const removed = new Set(quads.filter(inBody));
  // At (22,17) the VR renderer also hangs part of the drawing above a
  // second, walkable layer. Keep its actual ground and remove the hanging
  // strip, otherwise it stands on its own a block behind the sword.
  const notch=quads.filter(q=>q.atlas===0 && !q.detail && q.c[0]===45 && (
    (q.solid && q.c[2]===35 && q.c[1]===2) ||
    (q.c[2]===36 && [1,3,5,7,9].includes(q.c[1]))));
  if (grid.tile(22,17,2)!==885 || !grid.anyPassable(22,17) || notch.length!==6) return quads;
  for (const q of notch) removed.add(q);
  for (const q of tops) {
    const skull = q.c[0]===39 && q.c[2]>=35;
    quads.push(prepare({...q, uv:skull?grass.uv:q.uv, p:q.p.map(([x,,z])=>[x,0,z])}));
  }

  // Spine, ribs and the collapsed forelegs follow the diagonal in the art.
  const back = [[39,1.81,35.65,.42],[39.9,3.55,33.96,.37],[40.6,4.27,31.9,.34],
    [41.44,4.12,29.3,.28],[42.41,2.4,27.28,.19]];
  limb(back,moss,8);
  for (const [i,width] of [2.26,2.81,3.12,3,2.67,2.34,1.97].entries()) {
    const z=28.27+i*.88, x=41.87-.34*i, y=4.34-.115*(i-3)**2;
    for (const s of [-1,1]) {
      const rib=[[x,y,z,.19],[x+s*width*.61,y-.32,z+s*.36,.195],
        [x+s*width,y*.68,z+s*.57,.155],[x+s*width*.9,.56,z+s*.56,.13],
        [x+s*width*.68,.18,z+s*.31,.07]];
      limb(rib,i%3 ? bone : moss,6);
      if ((i+s)%3===0) {
        const [u,h,v]=rib[1];
        crown(u,h+.11,v,.65,.25,.49,ivy,s*.12);
        limb([[u,h,v,.046],[u-.12,h-.72,v+.28,.048],[u+.09,h-1.6,v+.24,.025]],ivy);
      }
    }
  }
  for (const s of [-1,1]) {
    const joint=[41.1+5.73*s,1.08,30.03+s*.53,.34];
    limb([[40.88+2.18*s,3.2,31.6,.37],joint],bone,6);
    limb([joint,[41+5.8*s,.32,33.42,.24],[41+5.36*s,.25,34.65,.11]],pale,6);
    crown(41.1+5.73*s,1.25,30.03+s*.53,.68,.38,.77,ivy,.16);
  }

  // The actual painted face is seen both from the southern approach and
  // from above. Its two panels meet along the brow over a tapered cranium.
  limb([[39,1.56,35.14,.91],[39,1.44,36.03,1.14],[39,.57,37.28,.5]],moss,8);
  face([39,.11,38],[1,0,0],[0,.8,-.6],[0,.6,.8],2.08,1.9,jaw);
  face([39,1.63,36.86],[1,0,0],[0,.6,-.8],[0,.8,.6],2.08,1.66,brow);
  for (const s of [-1,1]) {
    const fork=[39+s*2.15,3.65,35.27,.18];
    limb([[39+s*.61,1.82,36.09,.32],[39+s*1.41,2.46,35.92,.26],
      fork,[39+s*3.1,4.2,34.83,.08]],pale,6);
    limb([fork,[39+s*2.26,4.42,35.52,.11],[39+s*1.91,4.89,35.59,.04]],bone);
    limb([[39+s*1.39,2.43,35.9,.14],[39+s*2.2,2.9,36.29,.1],
      [39+s*2.63,3.3,36.19,.035]],moss);
  }
  // White blossoms between the bones leave the pickup at (23,18) visible.
  for (const [x,z] of [[34.98,33.5],[35.72,28.27],[43.86,27.12],[48.87,32.7],[42.37,35.45]]) {
    crown(x,.31,z,.67,.3,.5,ivy,.07);
    for (const s of [-1,1]) {
      limb([[x,.44,z,.055],[x+s*.2,.93,z,.036]],ivy);
      crown(x+s*.2,.96,z,.17,.1,.15,petal,.04);
    }
  }
  return quads.filter(q => !removed.has(q));
}
