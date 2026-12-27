import { sample } from '../../workshop.mjs';

// The twelve pickaxes driven into the arena are solid obstacles on the
// original map. Their crossed sprites are very hard to see end-on. Give
// them metal heads and bases of their own, one inside each blocked tile.
export function quarry(grid,kit,{limb,crown},quads,sand,shale) {
  const {paint,post,face}=kit;
  const jade=paint(21,12,9,3,6,28,24), iron=paint(21,12,51,3,4,24,25);
  const brass=paint(15,12,59,4,4,26,8), stone=paint(13,12,11,1,12,21,30);
  if (!jade || !iron || !brass || !stone) return;
  const remove=new Set();
  for (const [x,z] of [[6,12],[7,9],[8,10],[8,13],[9,11],[10,9],[10,15],
    [15,10],[15,13],[16,11],[17,13],[18,11]]) {
    if (grid.tile(x,z,2)!==880 || grid.tile(x,z-1,2)!==872 || grid.anyPassable(x,z)) continue;
    const u=x*2+1,v=z*2+1;
    const pair=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
      q.c[0]===u && q.c[2]===v && (q.c[1]===-.0625 || q.c[1]===1.9375));
    if (pair.length!==4) continue;
    const complete=[-.0625,1.9375].every(y=>{
      const front=pair.find(q=>q.n[2]===1 && q.c[1]===y);
      const side=pair.find(q=>q.n[0]===1 && q.c[1]===y);
      return front && side && front.uv[0].every((a,i)=>a===side.uv[0][i]);
    });
    if (!complete) continue;
    for (const q of pair) remove.add(q);
    const handle=sample(pair.find(q=>q.c[1]>1),22,11,24,15);
    const a=x*1.6+z*2.25,c=Math.cos(a),s=Math.sin(a);
    const at=(d,h,r)=>[u+c*d,h,v+s*d,r];
    const height=2.25+.39*Math.sin(a*3);
    // Embed the foot to the original sprite depth. Its low point sets
    // the exporter's lower bound for every solid column in the map.
    crown(u,-.34,v,.78,.75,.64,shale,.12);
    crown(u-.24,.31,v+.31,.45,.32,.42,stone,-.07);
    limb([at(-.11,.16,.112),at(.03,.67,.14),at(.36,height,.097)],handle,8);
    limb([at(.31,height-.18,.146),at(.38,height+.03,.153)],brass,8);
    limb([at(-.91,1.14,.019),at(-.63,.79,.099),at(.07,.58,.22),
      at(.52,.39,.144),at(.88,.12,.031)],iron,8);
    limb([at(-.19,.68,.237),at(.15,.59,.224)],brass,6);
  }
  if (!remove.size) return;
  let write=0;
  for (const q of quads) if (!remove.has(q)) quads[write++]=q;
  quads.length=write;

  // The interrupted wall at the entrance looks out on the camp. Use a
  // pair of crossed picks, echoing the ones scattered around the arena.
  for (const s of [-1,1]) {
    const at=(d,y,r)=>[25+s*d,y,55.61+s*.15,r];
    limb([at(-2.43,5.88,.14),at(1.88,9.46,.16)],stone,8);
    limb([at(1.58,9.21,.21),at(1.94,9.51,.24)],brass,8);
    limb([at(.21,10.04,.03),at(1.22,9.72,.19),at(1.77,9.26,.28),
      at(2.44,8.33,.22),at(2.63,7.71,.054)],iron,8);
    limb([at(0,6,.24),at(.92,6.29,.19),at(2.26,5.82,.23),at(3.39,5.36,.47)],jade);
    // Blind niches are set high enough to clear the book, the fog
    // and the summon. The ornament stays on the wall side of the piers.
    const x=25+s*2.97;
    for (const z of [43.9,49.56,53.06]) {
      post(x,z,3.28,7.72,.16,2.32,jade);
      face([x-s*.093,3.54,z],[0,0,s],[0,1,0],[-s,0,0],1.44,3.68,stone);
      for (const d of [-1,1]) {
        const ray=(u,y,r)=>[x-s*.17,y,z+d*u,r];
        limb([ray(.88,3.31,.12),ray(.88,6.41,.09),ray(.58,6.94,.08),ray(0,7.42,.08)],iron,6);
        limb([ray(0,4.09,.055),ray(.41,5.09,.081),ray(0,6.57,.035)],brass,6);
      }
      face([x-s*.125,4.32,z],[0,0,s],[0,1,0],[-s,0,0],.115,1.77,sand,true);
    }
    // Carry the entrance piers into the end wall. Don't touch the two
    // treasure events in the camp nor the player's way to the fog.
    limb([[25+s*5.67,.24,55.46,.47],[25+s*5.67,2.16,55.51,.63],
      [25+s*5.67,3.43,57.49,.98]],jade,8);
    limb([[25+s*9.35,.37,57.21,.53],[25+s*9.35,2.43,57.31,.61],
      [25+s*9.35,3.61,60.08,.94]],jade,8);
  }
}

// The court bends to the right. Keep its centre open and put the main
// ornament on the tall, almost featureless wall opposite the arrival.
export function pearlCourt(kit,limb,pearl,marble,silver,nacre) {
  const {paint,turned,face,post}=kit;
  const teal=paint(27,12,5,7,17,23,23), blue=paint(25,12,9,11,9,29,22);
  const glass=paint(41,12,13,13,16,20,25), ink=paint(25,12,3,4,5,29,26);
  const bronze=paint(31,8,11,6,2,18,30);
  if (!teal || !blue || !glass || !ink || !bronze) return;

  // The black square in the source masonry is the centre of a porthole.
  // Eight concave petals fold back into its outer ring.
  const ray=(a,r,z,t)=>[19+Math.sin(a)*r,7.1+Math.cos(a)*r,z,t];
  for (const [r,z,t,mat] of [[3.53,16.2,.38,bronze],[3.37,16.58,.14,silver],
    [2.95,16.39,.17,marble],[1.33,16.71,.16,teal],[1.02,16.82,.09,blue]]) {
    limb(Array.from({length:25},(_,i)=>ray(i*Math.PI/12,r,z,t)),mat,6);
  }
  for (let i=0;i<8;i++) {
    const a=i*Math.PI/4;
    const p=(v,r,z,w)=>ray(a+v,r,z,w);
    const arc=[p(-.38,1.27,16.74,.089),p(-.23,2.34,17.02,.13),p(0,3.04,16.58,.098),
      p(.23,2.34,17.02,.13),p(.38,1.27,16.74,.089)];
    limb(arc,i%2===0?teal:blue,6);
    const [x,y,z]=p(0,2.29,16.84);
    pearl(x,y,z,.14,bronze,nacre);
    limb([p(0,1.21,16.74,.061),p(0,2.28,16.86,.092)],silver);
    const [u,v,w]=p(0,3.46,16.82);
    pearl(u,v,w,.19,bronze,glass);
  }
  face([19,6.12,16.07],[1,0,0],[0,1,0],[0,0,1],1.94,1.95,ink);
  pearl(19,7.24,16.89,.74,marble,glass);
  for (const s of [-1,1]) {
    const x=19+s*4.13;
    turned(x,15.48,.02,.72,[[.65,.77,ink],[.89,.65,bronze],[3.38,.53,marble],
      [3.65,.71,bronze],[3.85,.76,blue],[8.12,.54,ink],[8.35,.83,bronze],
      [8.65,.72,blue],[9.16,.39,teal],[10.23,.11,glass]],silver);
    for (const d of [-.22,.22]) post(x+d,16.57,3.87,8.27,.13,.2,silver);
    pearl(x,10.25,16.02,.26,bronze,nacre);
    limb([[x,7.74,16,.34],[19+s*3.65,9.61,16.1,.24],
      [19+s*2.28,10.86,16.26,.27],[19,11.41,16.34,.19]],bronze,8);
    // Cantilevers from the side wall carry the fan's upper columns.
    const u=33+s*4.84;
    limb([[u,1.03,15.59,.54],[u,3.37,15.72,.61],[u,4.21,16.11,.89]],bronze,8);
    limb([[u,3.83,16,.41],[u+s*.53,5.32,16.35,.24],
      [u+s*1.64,5.94,16.22,.27],[u+s*2.07,6.76,16.04,.11]],silver,6);
  }

  // Cold-water coral clings to the stepped edge of the court, with two
  // larger clusters marking the way back from the statues to the exit.
  for (const [u,v,s,h] of [[15,32,-1,7.26],[19,32,-1,5.71],[29,34,-1,7.94],
    [33,32,-1,6.32],[39,26,-1,8.25],[41,16,1,6.6],[9,16,1,8.47]]) {
    const at=(x,y,r)=>[u+x,h*y,v+s*(.03+.42*y*y),r];
    for (const dir of [-1,1]) {
      limb([at(0,.04,.22),at(dir*.15,.42,.17),at(dir*.45,.75,.11),
        at(dir*.63,.91,.061),at(dir*.58,1,.022)],blue,6);
      for (let i=0;i<4;i++) {
        const k=.31+.14*i,x=dir*(k-.21),t=.93+.19*Math.sin(h+i);
        limb([at(x,k,.105),at(x+dir*.41,k+.035,.089),
          at(x+dir*.56*t,k+.12,.061),at(x+dir*.51*t,k+.18,.024)],i%2?glass:teal,6);
        if (i===1 || i===3) {
          const [X,Y,Z]=at(x+dir*.51*t,k+.18);
          pearl(X,Y,Z,.12,teal,nacre);
        }
      }
    }
  }
}

// The event at (11,8) occupies the entire foreground of the throne.
// Keep the backdrop, curtain and canopy behind it, including when the
// boss changes form. The other four events need the side aisles too.
export function chessCourt(grid,kit,limb,pearl,rib,seam,light) {
  if (grid.tile(11,8,2)!==702 || grid.tile(11,12,0)!==1539 ||
      grid.tile(10,15,2)!==781 || grid.tile(12,15,2)!==782) return;
  const {paint,face,post,turned,beam}=kit;
  const wine=paint(21,4,15,2,12,11,27), gold=paint(23,4,17,6,1,24,18);
  const brass=paint(23,6,11,6,22,24,27), black=paint(17,0,15,3,2,14,14);
  const ivory=paint(17,0,15,17,2,30,14), glow=paint(17,6,11,11,17,21,25);
  const wave=paint(27,6,13,9,2,20,30), sea=paint(17,6,9,1,3,30,30);
  if (!wine || !gold || !brass || !black || !ivory || !glow || !wave || !sea) return;
  const roof=(x,z,w,d,y,colour)=>face([x,y,z],[1,0,0],[0,0,1],[0,-1,0],w,d,colour);
  // The client adds a gilt ceiling. Its inset is at 5.91, the lamp
  // housings at 5.82. Fit the blue panels in between, keeping the
  // original lights and beams exposed. The beam at z=14 drops to 5.58.
  for (let i=0;i<7;i++) {
    const x=17+2*i;
    roof(x,14,2,10,5.86,i%2?wave:sea);
    post(x,14.19,5.43,5.56,2,.36,brass);
    post(x,14.49,5.69,5.81,2,.31,seam);
  }
  roof(23,24,6,6,5.86,sea);
  roof(23,30,2,6,5.86,wave);
  for (const s of [-1,1]) {
    // The folded curtain edges are on the solid top, not beside the
    // tentacles in the passage. A brass bow carries the centre pearl.
    const x=23+2.66*s;
    for (let i=0;i<4;i++) {
      const z=14.6+i*.86;
      limb([[x,4,z,.16],[x+s*.11,4.63,z,.23],[x-s*.14,5.55,z,.28]],wine,8);
      limb([[x+s*.14,4.58,z-.32,.052],[x+s*.27,4.55,z,.058],
        [x+s*.14,4.58,z+.39,.052]],brass);
    }
    for (const z of [14.71,17.58]) {
      limb([[x,4.76,z,.17],[x-s*.94,5.18,z,.16],[23,5.63,z,.19]],gold,8);
      limb([[x,4.57,z,.08],[x-s*.94,5,z,.086],[23,5.41,z,.064]],brass,6);
    }
    roof(23+s*1.36,14.31,2.72,3.34,5.61,wine);
    for (let i=0;i<5;i++) {
      const u=23+s*(i+.5)*.48;
      const h=5.48-i*.117;
      post(u,17.66,h-.11,h+.07,.39,.19,gold);
      if (i%2) pearl(u,h-.21,17.68,.105,brass,glow);
    }
    // Narrow traceries on the walls mirror the chequered pavement.
    const edge=23+s*6.95;
    for (let i=0;i<3;i++) {
      const z=15.66+i*3.28;
      const pane=(d,y,width,height,mat,lit=false)=>
        face([edge-s*d,y,z],[0,0,s],[0,1,0],[-s,0,0],width,height,mat,lit);
      pane(.01,1,2.81,4.11,seam);
      pane(.036,1.14,2.63,3.81,wave,true);
      for (const t of [-1,1]) {
        const at=(u,y,r)=>[edge-s*.114,y,z+t*u,r];
        limb([at(1.35,.87,.089),at(1.35,3.86,.11),at(1,4.79,.094),
          at(.48,5.03,.089),at(0,5.41,.09)],rib,6);
        limb([at(0,1.24,.061),at(.81,2.81,.067),at(0,4.55,.071)],brass,6);
      }
      pane(.13,2.64,.19,.35,glow,true);
      for (let k=0;k<4;k++)
        post(edge,z+(.5*k-.75),.56,.92,.17,.5,k%2?ivory:black);
    }
    for (const z of [14.16,23.85]) {
      const u=23+s*6.89;
      post(u,z,4.47,5.91,.31,.31,brass);
      limb([[u,4.51,z,.14],[23+s*5.34,5.53,z,.12],[23+s*3.31,5.85,z,.14]],seam,6);
    }
    // A pair of rooks makes the change from the blue gallery to the
    // chess floor visible down the long passage back to the aquarium.
    for (const z of [30,36]) {
      const u=23+s*1.92,mat=(s===1)===(z===36)?ivory:black;
      turned(u,z,2.87,.22,[[3.19,.49,brass],[3.32,.55,gold],[3.51,.46,mat],
        [3.61,.41,brass],[4.37,.29,mat],[4.58,.57,mat],[4.69,.54,gold]],mat);
      for (let i=0;i<6;i++) {
        const a=i*Math.PI/3;
        post(u+.41*Math.cos(a),z+.41*Math.sin(a),4.68,4.91,.22,.22,mat);
      }
      limb([[u,3.13,z,.19],[23+s*.98,3.49,z,.18],[23+s*.52,3.86,z,.14],[23,4.04,z,.17]],brass,8);
    }
    const u=23+s*.96;
    for (const y of [.13,.67,2.88]) post(u,33,y,y+.069,.13,5.97,brass);
    for (const z of [31,33,35]) {
      face([u,1,z],[0,0,s],[0,1,0],[-s,0,0],1.5,1.62,black);
      for (const t of [-1,1]) {
        const p=(v,h)=>[u-s*.05,h,z+t*v];
        beam(p(0,1.01),p(.63,1.81),.048,.076,brass);
        beam(p(.63,1.81),p(0,2.61),.048,.076,brass);
      }
      face([u-s*.04,1.56,z],[0,0,s],[0,1,0],[-s,0,0],.22,.51,light,true);
    }
  }
  pearl(23,5.11,17.67,.25,brass,glow);
  pearl(23,3.76,30,.22,brass,glow);
  pearl(23,3.76,36,.22,brass,glow);
}
