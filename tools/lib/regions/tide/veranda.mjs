// The walkway to I25 on 162 makes a right turn below the round windows.
// The left set of piles is baked into the terrain. The right set is a
// row of cutouts interspersed with turned billboards. Give the two sides
// the same profile without changing the walkway or either stair edge.
export function veranda(grid, quads, picture, prepare, parts) {
  const {paint}=parts;
  const plots=new Set();
  for (const x of [10,11,12,16,17,18,19,20]) for (const z of [8,9,10]) {
    const tile=z===8 ? x===20 ? 818 : 817 : 825;
    if (grid.tile(x,z,2)!==tile || grid.anyPassable(x,z)) return quads;
    if (x<=12) plots.add(60*(z*2+1)+x*2+1);
  }
  if (![12,13,14,15].every(x=>grid.tile(x,5,2)===773) ||
      grid.tile(20,6,2)!==810 || grid.tile(19,5,2)!==774) return quads;
  const cut=new Set(quads.filter(q=>{
    if (q.atlas!==0 || q.detail) return false;
    const [x,y,z]=q.c;
    if (q.solid) return y>0 && plots.has(60*(z-q.n[2])+x-q.n[0]);
    return x>32 && x<42 && z>16 && z<22 && (y===1 || y===3);
  }));
  const pillars=[...cut].filter(q=>q.solid && q.n[1]===1);
  if (pillars.length!==9 || [...cut].filter(q=>!q.solid).length!==39) return quads;
  const materials={
    plank:paint(41,0,11,1,1,31,31), bark:paint(35,3,14),
    timber:paint(25,1,22,12,0,20,20), edge:paint(25,5,22,0,0,31,5),
    dark:paint(25,1,22,0,1,8,31), ground:paint(23,0,23),
    window:paint(27,3,14), trim:paint(27,0,15,7,9,14,15),
    shade:paint(27,3,14,9,9,13,14), roof:paint(21,4,7),
    trunk:paint(19,3,22), roots:paint(19,1,22),
  };
  if (!Object.values(materials).every(Boolean)) return quads;
  const patch=(...args)=>quads.push(prepare({...picture(...args,0),solid:true}));
  // Close the west and north returns after removing the left pile faces.
  for (const q of pillars) {
    const [x,,z]=q.c;
    patch([x,0,z+1],[1,0,0],[0,0,-1],[0,1,0],2,2,materials.ground);
    if (x===21) for (let h=0; h<q.c[1]; h+=2)
      patch([20,h,z],[0,0,-1],[0,1,0],[1,0,0],2,2,h?materials.trunk:materials.roots);
    if (z===17) for (let h=0; h<q.c[1]; h+=2)
      patch([x,h,16],[1,0,0],[0,1,0],[0,0,1],2,2,materials.bark);
  }
  build({...parts,...materials});
  gable(quads,prepare,{...parts,...materials});
  return quads.filter(q=>!cut.has(q));
}

function build({face,limb,beam,post,plank,edge,timber,bark,window,trim,shade,dark,roof}) {
  for (const [left,right] of [[20,26],[32,42]]) {
    for (let x=left+1; x<right; x+=2) {
      post(x,20.86,.02,3.54,.51,.58,timber);
      post(x,20.86,.02,.4,.72,.74,edge);
      post(x,20.86,3.06,3.42,.65,.68,plank);
      beam([x,2.1,20.84],[x,3.36,19.42],.24,.23,timber);
      beam([x,3.53,16.18],[x,3.53,21.5],.34,.32,timber);
      beam([x,3.78,16.09],[x,3.78,21.47],1.998,.19,plank);
      if (x<right-1) beam([x,.72,20.52],[x+2,2.98,20.52],.28,.25,timber);
    }
    for (const z of [16.44,20.92]) {
      beam([left+.03,3.35,z],[right-.03,3.35,z],.41,.4,edge);
      beam([left+.03,3.9,z],[right-.03,3.9,z],.11,.25,trim);
    }
    for (const x of [left+.33,right-.33]) {
      post(x,16.39,.02,3.48,.46,.54,timber);
      beam([x,.56,16.48],[x,2.96,20.78],.21,.21,timber);
      beam([x,1.26,16.21],[x,1.26,21],.14,.2,edge);
    }
    // Deep green backing keeps the space between the piles in shadow.
    for (let x=left+1; x<right; x+=2)
      face([x,.01,16.1],[1,0,0],[0,1,0],[0,0,1],2,3.51,dark);
  }
  // The wall turns in front of the side passage. Recess each of the
  // original windows into a wooden surround and follow its painted cross.
  for (const x of [27,29,31,33]) {
    face([x,1.98,14.04],[1,0,0],[0,1,0],[0,0,1],2,2,window);
    const rim=i=>[x+.82*Math.cos(i*Math.PI/8),2.96+.83*Math.sin(i*Math.PI/8),14.14,.115];
    limb(Array.from({length:17},(_,i)=>rim(i)),timber,6);
    beam([x-.78,2.96,14.1],[x+.78,2.96,14.1],.09,.12,trim);
    post(x,14.1,2.18,3.74,.083,.11,trim);
    face([x,1.91,14.08],[1,0,0],[0,1,0],[0,0,1],1.87,.09,shade);
  }
  for (const x of [26.11,34.07,36.98,39.76])
    post(x,14.06,.02,4.27,.23,.26,timber);
  for (const h of [.14,1.88,4.07])
    beam([26,h,14.11],[40,h,14.11],.2,.23,edge);

  // A low sweeping roof from the high left side to the four round lights.
  // Leave the narrow way behind the corner completely clear.
  for (let k=0; k<7; k++) {
    const x=27+2*k;
    for (let i=0; i<3; i++)
      beam([x,4.21+1.6*i,14.78-2.52*i],[x,5.81+1.6*i,12.26-2.52*i],2,.28,roof);
    if (k%3===0) beam([x,4.16,14.8],[x,8.96,7.24],.21,.44,timber);
    for (let i=0; i<2; i++)
      face([x,6.52+1.23*i,7.18],[1,0,0],[0,1,0],[0,0,1],2,1.23,bark);
  }
  beam([25.9,4.19,14.79],[40,4.19,14.79],.33,.35,timber);
  beam([20,9.06,7.21],[40,9.06,7.21],.34,.37,timber);
  for (const z of [8,10,12,14,16])
    beam([20,9.02,z],[26,8.01,z],.26,2,roof);
}

// From the turn to e7 the four-block wall ended well below the roof.
// Cut the top of each board to the pitch of the eastern eave. The open
// strip between this corner and the trees (x=40..42) leads to the pickup.
function gable(quads,prepare,{face,beam,post,plank,edge,timber,dark}) {
  const peak=z=>4.21+(14.78-z)*1.6/2.52;
  const [l,t,r,b]=plank;
  for (let i=0;i<7;i++) {
    const z=7.21+i, end=z+1;
    const p=[[39.92,peak(end),end],[39.92,3.98,end],[39.92,3.98,z],[39.92,peak(z),z]];
    quads.push(prepare({p,n:[1,0,0],uv:[[l,t],[l,b],[r,b],[r,t]],atlas:0,
      solid:false,both:false,detail:true,decal:true,lampGain:1}));
  }
  beam([39.96,4.05,7.21],[39.96,4.05,14.23],.2,.25,edge);
  beam([39.96,8.94,7.21],[39.96,4.13,14.78],.21,.26,timber);
  for (const z of [7.28,9.86,12.44]) post(39.96,z,3.97,peak(z),.18,.18,timber);
  // Return the lining across the rear and up to the higher western roof.
  for (let x=27;x<40;x+=2)
    face([x,3.98,7.22],[-1,0,0],[0,1,0],[0,0,-1],2,5.03,dark);
  for (let x=21;x<26;x+=2)
    face([x,3.98,7.22],[-1,0,0],[0,1,0],[0,0,-1],2,4.04,dark);
  beam([20,8.52,7.22],[26,8.52,7.22],1.02,.16,timber);
  for (const z of [8,10,12,14])
    face([25.98,3.98,z],[0,0,-1],[0,1,0],[1,0,0],2,4.04,dark);
}
