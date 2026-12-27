// Shape the negative space above the original walkable surface. No part of
// the vault depends on a live event or replaces a position in the tile grid.
export function dreamscape(id, grid, kit, wood, shell, vein, light) {
  const size = {49:[30,80],178:[44,50],273:[35,36],194:[30,40]}[id];
  if (!size || grid.w!==size[0] || grid.h!==size[1]) return;
  const {beam,face,turned,paint} = kit;
  const {limb,crown} = wood;
  const dark = paint(...({49:[9,0,11],178:[67,0,39]}[id] ?? [1,12,1]));
  if (!dark) return;

  // Glass seen from either end of a passage, inside a split husk.
  function seed(x,y,z,r,across=false) {
    const pos=(u,h,d)=>across?[x+r*d,y+r*h,z+r*u]:[x+r*u,y+r*h,z+r*d];
    for (const s of [-1,1]) {
      const n=across?[s,0,0]:[0,0,s];
      face(pos(0,-.58,.28*s),across?[0,0,-s]:[s,0,0],[0,1,0],n,.4*r,1.16*r,light,true);
      limb([[...pos(0,-1,0),.065*r],[...pos(.29*s,-.23,0),.18*r],
        [...pos(.28*s,.48,0),.14*r],[...pos(0,1,0),.06*r]],vein,6);
    }
  }

  // Horizontal ribs follow successive stretches of the winding artery.
  // Root only into the wall above the lowest tier. Keep the tips high
  // enough that a player looking down the lane sees the next turn.
  if (id===49) {
    // Each station records the two actual faces at y=3. Near a recess
    // the attachment can lie one tile further along the passage. A
    // constant width leaves the foot of the arch hanging over the door.
    const reaches = [
      // exchange x/z, then [station, left, right, left offset, right offset]
      [true,  [[17,134,150],[25,134,150],[33,134,150]]],
      [false, [[125,8,14,0],[117,8,14],[109,8,14]]],
      [true,  [[17,96,106,2,0],[25,98,106],[31,98,106,2,0]]],
      [false, [[93,42,48],[85,42,48],[77,42,48,0,0]]],
      [true,  [[37,56,72,2,0],[29,58,70,2,0],[21,56,70]]],
      [false, [[49,10,14],[41,8,14],[33,8,14]]],
      [true,  [[17,18,26],[25,18,26],[31,18,26,2,0]]],
    ];
    for (const [index,[across,stations]] of reaches.entries()) {
      for (const [k,[t,a,b,left=2,right=2]] of stations.entries()) {
        const mid=(a+b)/2, span=(b-a)/2;
        const z=4.6+span*.48+.4*Math.sin(t);
        const point=(u,h,d,r)=>across?[t+d,h,mid+u,r]:[mid+u,h,t+d,r];
        const side=(index+k)%2 ? 1 : -1;
        for (const s of [-1,1]) {
          const edge=s*span, foot=s<0?left:right;
          // Fan the two strands apart over the opening and hook them
          // back together just above the lantern.
          limb([point(edge+s*.16,3.08,foot,.51),point(edge*.92,4.1,.42,.47),
            point(edge*.74,z-.89,-.34,.41),point(edge*.49,z-.14,-.38,.32),
            point(edge*.23,z,.1,.26),point(-edge*.21,z+.31*s,.4,.035)],shell,6);
          limb([point(edge,3.22,foot+.17,.16),point(edge*.82,4.16,.12,.12),
            point(edge*.69,z-1.05,-.47,.11),point(edge*.45,z-.38,-.36,.1),
            point(edge*.21,z-.22,.1,.035)],vein);
          limb([point(edge*.87,4.27,.17,.2),point(edge*.76,4.43,-.92,.14),
            point(edge*.63,4.23,-1.32,.1),point(edge*.46,3.59,-1.93,.024)],vein,6);
        }
        const off=span*.32*side;
        limb([point(off,z,-.09,.14),point(off+.12,z-.7,.2,.12),
          point(off,z-1.23,.28,.08)],vein,6);
        seed(...point(off,z-1.62,.28,.5),across);
      }
    }
    return;
  }

  if (id===178) {
    orrery(kit,limb,dark,light);
    // The library's three pairs of bays have long sightlines between
    // the pods. Suspended cross-vaults echo their shape, hanging reading
    // lights distinguish each side of the rest area from the exit.
    const brass=paint(25,10,43,1,3,14,10);
    alcoves(grid,kit,limb,dark,brass,light);
    for (const z of [65,54,43,32]) {
      for (const s of [-1,1]) {
        const p=(u,h,d,r)=>[44+s*u,h,z+d,r];
        limb([p(13,7.3,0,.88),p(9,6.4,0,.6),p(7.1,7.4,0,.48),
          p(4.7,9.3,0,.37),p(0,10.4,0,.44)],dark,8);
        limb([p(12,6.52,.17,.21),p(8.9,5.84,.17,.24),p(7,6.9,.17,.18),
          p(4.46,8.9,.17,.12),p(0,10,.17,.14)],brass,6);
        for (const d of [-1,1]) {
          limb([p(9,6.22,0,.32),p(7.8,7.1,d*2.36,.22),p(7.8,10,d*4.56,.13)],shell);
          beam([44+s*8.1,6.61,z+d*.82],[44+s*8.1,4.93,z],.07,.07,brass);
        }
        kit.lamp(44+s*8.1,4.03,z,brass,light);
      }
      turned(44,z,8.44,.12,[[8.91,.71,brass],[9.04,.8,dark],[9.33,.48,vein],[10.55,.36,brass]]);
      for (const d of [-1,1]) {
        limb([[44,9.84,z,.25],[44,8.88,z+d*2.8,.17],[44,8.71,z+d*5.5,.14]],brass);
      }
    }
    return;
  }

  if (id===273) {
    // A suspended heart above the arena. The arteries climb from both
    // flanks and curl back above the exit. The narrow approach gets a
    // smaller spine to lead the eye around its right angle.
    for (const s of [-1,1]) {
      limb([[49+s*3,3.71,69,.61],[49+s*2.55,4.36,62,.4],
        [49+s*2.7,4.55,55,.6],[47+s*2,5,51,.3],[42,4.38,50+s*2,.08]],shell,8);
      for (const z of [56,61,66]) {
        limb([[49+s*2.8,4.14,z,.31],[49+s*1.56,4.85,z-.6,.19],[49-s*.21,5.2,z-1.2,.045]],vein);
      }
      for (const [z,h,reach] of [[18,8,12],[25,10,10],[32,8,12],[39,6.5,8]]) {
        const p=(u,v,d,r)=>[31+s*u,v,z+d,r];
        limb([p(reach+2,4,0,.81),p(reach,h-1,-1,.68),p(7,h+.53,0,.52),
          p(4.6,10.82,(26-z)*.7,.3),p(.88,10,26-z,.18)],shell,8);
        limb([p(reach+2,3.56,.48,.16),p(reach,h-1.51,-.5,.18),p(7,h+.09,.27,.13),
          p(4.52,10.62,(26-z)*.7,.12),p(.88,9.83,26-z,.08)],vein,6);
        limb([p(7,h+.3,0,.36),p(6.11,h-1,.4,.21),p(5.98,h-2.26,.65,.035)],light,6);
      }
      crown(31+s*1.26,9.47,26,1.83,1.7,1.87,shell,s*.37);
      for (const d of [-1,1]) {
        limb([[31+s*2,10.68,26+d,.36],[31+s*2.48,9.53,26+d*1.4,.29],
          [31+s*1.37,7.81,26+d*1.13,.41],[31,6.03,26,.11]],vein,6);
      }
    }
    turned(31,26,6.14,.09,[[7.48,1.47,shell],[9.41,2.41,vein],[10.4,1.46,dark]],dark);
    seed(31,8.91,28.42,1.21);
    seed(31,7.55,24.56,.81);
    return;
  }

  // 194 narrows to one tile. A fan on each side of the fork folds over
  // the meeting place, with contrasting pale and red vanes above e8.
  for (const s of [-1,1]) {
    const colour=s>0 ? light : vein;
    for (const [k,z] of [19,24,29,34,39,54,59,64,69].entries()) {
      const w=k===0?5:k===1||k===4||k===5||k===8?2.72:1.04;
      const h=5.2+.52*Math.cos(z);
      limb([[27+s*w,3,z,.21],[27+s*w*.7,4.33,z-.67,.28],
        [27,h,z-1.14,.19],[27-s*.58,h+.43,z-1.59,.04]],shell,6);
      limb([[27+s*w,3.16,z+.23,.11],[27+s*w*.62,4.27,z-.4,.09],
        [27,h-.16,z-1.1,.056]],colour);
    }
    for (let i=0;i<6;i++) {
      const z=42+1.68*i, h=11.8-i*.78;
      limb([[27+s*9.3,3.33,z,.45],[27+s*8.64,h-3.87,z,.64],
        [27+s*6.08,h-1.24,z-1.76,.66],[27+s*2.94,h,z-3.11,.11]],shell,8);
      limb([[27+s*8.2,h-4,z+.33,.24],[27+s*5.73,h-1.77,z-1.51,.25],
        [27+s*2.7,h-.08,z-2.9,.039]],colour,6);
    }
  }
  for (const z of [29,39,54,64]) seed(27,4.23,z-1.06,.63);
}

// The bends of the long maze are indistinguishable from eye height.
// A relief at each turn looks towards the next part of the passage.
// Attach only to the original, continuous vertical face above the path.
export function sentinels(grid,quads,{paint,face},{limb}) {
  if (grid.w!==30 || grid.h!==80) return;
  const iris=paint(29,1,26,26,14,30,18), lid=paint(45,0,11,23,17,31,25);
  const dark=paint(9,0,11), shell=paint(45,0,11);
  if (!iris || !lid || !dark) return;
  // x,z, wall normal and gaze along its tangent. No contact triggers
  // or moving enemy positions are used as anchors.
  for (const [x,z,nx,nz,look] of [
    [51,132,0,1,0],[56,141,-1,0,-1],[10,137,1,0,1],[11,98,0,1,1],
    [48,97,-1,0,-1],[45,58,0,1,-1],[10,55,1,0,1],[11,18,0,1,1],[48,21,-1,0,-1],
  ]) {
    if (![1,3,5].every(h=>quads.some(q=>q.solid && q.c[0]===x && q.c[1]===h &&
      q.c[2]===z && q.n[0]===nx && q.n[2]===nz))) continue;
    const h=look?3.26:1.92, scale=look?1:.63;
    const p=(u,v,d)=>[x+scale*(nz*u+nx*d),h+scale*v,z+scale*(nz*d-nx*u)];
    const finger=(u,v,d,r)=>[...p(u,v,d),scale*r];
    for (const sign of [-1,1]) {
      limb([finger(-1.61,0,.05,.16),finger(-.71,.69*sign,.11,.31),
        finger(.12,.76*sign,.14,.29),finger(.82,.54*sign,.18,.26),
        finger(1.62,0,.05,.09)],shell,6);
      limb([finger(-1.47,0,.09,.06),finger(-.48,.48*sign,.24,.1),
        finger(.38,.47*sign,.25,.086),finger(1.47,0,.11,.06)],lid);
      for (const u of [-.83,0,.83]) {
        limb([finger(u,.64*sign,.17,.11),finger(u*1.35,1.16*sign,.19,.072),
          finger(u*1.15+.24*look,1.68*sign,.03,.024)],lid);
      }
    }
    const u=look*.31;
    limb([finger(u,-.48,.06,.18),finger(u,0,.08,.41),finger(u,.49,.06,.18)],dark,8);
    face(p(u,-.36,.47),[nz,0,-nx],[0,1,0],[nx,0,nz],.17*scale,.72*scale,iris,true);
    face(p(u-.17,.11,.44),[nz,0,-nx],[0,1,0],[nx,0,nz],.09*scale,.1*scale,iris,true);
  }
}

// Centred above the actual bonfire (21,25). The lower rim can be seen
// over the pods from either entrance. The spokes do not cover Nod or
// the player, including at the respawn point immediately to the south.
function orrery({paint,beam,face,turned},limb,dark,light) {
  const bronze=paint(25,10,43,3,5,11,9);
  const at=(a,r,y,w)=>[43+r*Math.cos(a),y,51+r*Math.sin(a),w];
  for (const [r,h,d,mat] of [[3.84,5.5,.12,bronze],[3.84,5.86,.17,dark],
    [3.47,5.34,.08,dark],[2.16,6.84,.09,bronze]]) {
    const arc=Array.from({length:25},(_,j)=>at(Math.PI*j/12,r,h,d));
    limb(arc,mat,6);
  }
  for (let i=0;i<12;i++) {
    const a=i*Math.PI/6;
    const [x,,z]=at(a,3.84);
    const dx=Math.cos(a),dz=Math.sin(a);
    const cardinal=i%3===0;
    beam([x,5.27,z],[x,6.08,z],.13,.13,bronze);
    face([x+dx*.19,5.53,z+dz*.19],[dz,0,-dx],[0,1,0],[dx,0,dz],cardinal?.31:.11,.24,light,true);
    if (!cardinal) continue;
    limb([at(a,3.84,5.9,.12),at(a,2.16,6.84,.17),at(a,.41,7.91,.14)],bronze,6);
    limb([at(a,3.84,5.5,.14),at(a,3.23,5.21,.11),at(a,2.18,5.54,.044)],dark);
    // Chains run to the two existing transverse vaults, not into the sky.
    beam([x,6,z],[44+dx*4.7,Math.abs(dx)>.5?9.24:10.31,i===9?43:54],.08,.08,dark);
  }
  turned(43,51,4.54,.04,[[5.17,.38,bronze],[5.49,.61,dark],[5.56,.63,bronze],
    [5.86,.29,bronze],[7.83,.12,dark],[8.1,.54,bronze],[8.76,.11,dark]],bronze);
  for (const a of [.45,3.6]) {
    const [x,,z]=at(a,2.93);
    beam([43,5.77,51],[x,5.77,z],.15,.13,bronze);
  }
}

// The two side aisles end at interactable tiles. Keep the existing picture
// and all of the space at hand height, including the side approach to e9.
function alcoves(grid,{paint,post,beam,face},limb,dark,brass,light) {
  if (!grid.tile || !grid.anyPassable) return;
  function frame(x,z,w) {
    for (const s of [-1,1]) {
      const edge=x+s*w;
      post(edge,z,2.94,5.82,.18,.24,dark);
      post(edge,z,3.21,3.39,.26,.29,brass);
      beam([edge,3.75,z],[edge,5.67,z+1.14],.16,.16,brass);
      beam([edge,5.72,z+1.14],[x,6.16,z+1.14],.18,.23,brass);
      beam([edge,5.82,z-.23],[x,6.23,z-.23],.21,2.87,dark);
    }
    beam([x-w,5.67,z+1.07],[x+w,5.67,z+1.07],.23,.21,dark);
  }
  if (grid.tile(12,23,2)===917 && !grid.anyPassable(12,23)) {
    frame(25,48.06,1.48);
    // The only approach is along row 24. Hang the sign perpendicular
    // to the counter so it can be read from the far end of this aisle.
    beam([26.48,5.72,48.03],[26.48,5.72,49.91],.12,.12,brass);
    for (const s of [-1,1]) {
      post(26.48,49+s*.67,4.65,5.72,.064,.064,brass);
      post(26.48,49+s*.84,3.19,4.69,.15,.15,brass);
      face([26.48+s*.06,3.19,49],[0,0,-s],[0,1,0],[s,0,0],1.68,1.5,dark);
    }
    for (const y of [3.19,4.69]) beam([26.48,y,48.11],[26.48,y,49.89],.16,.16,brass);
    beam([26.59,3.44,49.54],[26.59,4.21,48.84],.13,.11,brass);
    beam([26.62,4.52,49.13],[26.62,3.93,48.49],.24,.25,light);
    for (const z of [48.34,49.66]) for (const y of [3.43,4.34])
      face([26.57,y,z],[0,0,-1],[0,1,0],[1,0,0],.09,.11,light,true);
  }
  if (grid.tile(32,17,2)===188 && !grid.anyPassable(32,17)) {
    frame(65,35.98,1.09);
    // Ten divisions correspond to the ten NG+ difficulty levels. The
    // dial has no pointer as the selected value belongs to the save.
    const ring=(a,r,d,w)=>[64-d,4.56+r*Math.cos(a),35+r*Math.sin(a),w];
    for (const r of [.72,1.04]) {
      limb(Array.from({length:21},(_,j)=>ring(j*Math.PI/10,r,.16,.064)),brass,6);
    }
    for (let i=0;i<10;i++) {
      const a=i*Math.PI/5;
      limb([ring(a,.63,.16,.086),ring(a,1.1,.16,.059)],i%2?brass:light);
      const [x,y,z]=ring(a,.87,.26);
      face([x,y-.068,z],[0,0,1],[0,1,0],[-1,0,0],.094,.136,light,true);
    }
    post(64,35,3.86,5.57,.19,.19,dark);
    beam([63.9,5.54,35],[64.99,6.04,35],.12,.12,brass);
    beam([63.9,4.58,35],[64.99,4.58,35],.23,.21,brass);
  }
}
