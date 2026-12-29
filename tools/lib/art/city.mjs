import { wallLanterns } from '../lutwidge.mjs';
import { gardenTrees, jarRacks } from './warren-trees.mjs';
import { grove, groveSamples } from './spores.mjs';
import { workshop } from '../workshop.mjs';

function architecture(quads, prepare, beam) {
  const box = (x,y,z,w,h,d,mat) => beam([x,y,z],[x,y+h,z],w,d,mat);
  const panel = (p,n,[u,v,r,b]) => quads.push(prepare({
    p, n, uv:[[u,v],[u,b],[r,b],[r,v]], atlas:0, detail:true, decal:true, both:false, solid:false,
  }));
  // Four outward faces of a pitched roof or tapered tower. Split the eaves
  // along the ridge to keep the shingles on long terraces in scale.
  function taper(x,y,z,w,d,h,W,D,roof,end=roof) {
    for (const sign of [-1,1]) {
      const side = (i,j,a,b,material,point,normal) => {
        const parts = Math.ceil(i/2.5);
        for (let s=0; s<parts; s++) {
          const l = 2*s/parts-1, r = 2*(s+1)/parts-1;
          panel([point(l*j,h,b),point(l*i,0,a),point(r*i,0,a),point(r*j,h,b)],normal,material);
        }
      };
      side(w,W,d,D,end,(u,v,t)=>[x+sign*u,y+v,z+sign*t],[0,d-D,sign*h]);
      side(d,D,w,W,roof,(u,v,t)=>[x+sign*t,y+v,z-sign*u],[sign*h,w-W,0]);
    }
  }
  return {beam,box,panel,taper};
}
// Half-timbered rows, separate at each change in the existing skyline.
// x,z,w,d use original cells. Base and rise use half-tiles (Minecraft blocks).
function terrace({beam,box,taper}, [tile,wood,stone], rows) {
  for (const [x,z,w,d,base,rise,stack=0] of rows) {
    const X=2*x+w, Z=2*z+d, eave=base+.18;
    const W=w-.065, D=d+.31;
    taper(X,eave,Z,W,D,rise,.14,D,tile,wood);
    box(X,base-.07,Z,2*W,.28,2*D,wood);
    box(X,eave+rise-.08,Z,.37,.29,2*D+.2,wood);
    for (const sign of [-1,1]) {
      const edge=Z+sign*D;
      box(X,eave,edge,.26,rise,.24,wood);
      for (const side of [-1,1])
        beam([X,eave+rise,edge],[X+side*W,eave,edge],.26,.32,wood);
    }
    if (stack) {
      const cx=X+Math.sign(stack)*w*.58, cz=Z-d*.36;
      const top=eave+rise+Math.abs(stack)-1;
      box(cx,base,cz,1.02,top-base,1.32,stone);
      box(cx,top-.35,cz,1.28,.36,1.52,stone);
      box(cx,top,cz,.82,.04,1.09,wood);
    }
  }
}

// The corridors in the warren change height and width. Run the ribs into
// the masonry at either end of each span. No uprights inside the door cells.
function warren({beam,box,panel}, [stone,trim], id, events) {
  const rib = (x,z,r,h,side=false) => {
    const p = (u,v) => side ? [x,v,z+u] : [x+u,v,z];
    const spring = h-Math.min(r*.42, 1.5);
    for (const sign of [-1,1]) {
      beam(p(sign*r,spring),p(sign*r*.48,h-.19),.26,.33,stone);
      beam(p(sign*r*.5,h-.2),p(0,h),.26,.33,stone);
      box(...p(sign*r,spring-.22),.47,.32,.48,trim);
    }
    box(x,h-.27,z,.43,.46,.47,trim);
  };
  if (id===51) {
    // Talking doors and Cheshire's gallery. Follow the recessed brick bays,
    // leaving the windows, the cat and the moving mouths exposed.
    for (const [a,b,z,h] of [[38,54,118.07,5.86],[54,62,120.07,7.86],[62,72,116.06,3.86],
        [72,84,118.07,5.86],[84,98,120.07,7.86],[98,116,118.07,5.86]]) {
      box((a+b)/2,h-.27,z,b-a,.28,.42,trim);
      for (const x of [a+.16,b-.16]) {
        box(x,.02,z,.23,h-.29,.27,stone);
        box(x,h-.69,z,.45,.39,.45,trim);
      }
    }
    // A continuous entablature catches the ribs even over the four-block
    // south wall. The soffit is broken into bays so each piece culls locally.
    for (let x=38;x<116;x+=6) {
      box(x+3,3.94,124.1,6,.92,.46,stone);
      box(x+3,4.58,123.83,6,.19,.34,trim);
      box(x+3,5.97,121,6,.16,6.1,stone);
      panel([[x+6,6,124],[x+6,4.7,124],[x,4.7,124],[x,6,124]],[0,0,-1],stone);
    }
    // At the rabbit recess the north wall steps back a tile. The other
    // bays already have full-height brickwork, including the two curtains.
    box(67,3.97,116.1,10,2.12,.34,stone);
    box(67,5.97,117,10,.16,2,stone);
    box(67,4.49,118,10,.27,.37,trim);
    panel([[115.97,6,118],[115.97,4,118],[115.97,4,124],[115.97,6,124]],[-1,0,0],stone);
    for (const x of [41,51,58,65,73,81,91,101,111]) rib(x,121,3,5.85,true);
    // Carpet to the side hall (e20), then the long straight into the melee.
    for (const z of [61,65,68]) rib(36,z,2,3.96);
    box(36,4.03,64,4.1,.17,8,stone);
    for (const z of [61.3,65,68.1]) rib(77,z,3,3.96);
    for (const z of [42,46,49.7,77,82,87,105,110,115]) rib(37,z,1,3.96);
    for (const [x,z,w,d] of [[77,64,6,8],[37,45,2,10],[37,82,2,12],[37,111,2,14]])
      box(x,4.03,z,w+.1,.17,d+.1,stone);
    for (const x of [74,80]) box(x,3.26,64,.26,.24,8,trim);
    box(109,4.03,126,6.1,.17,4.1,stone);
    rib(109,124.1,3,3.97);
  } else if (id===53) {
    // Small brick porch above the door to the Rabbit Kingdom.
    box(97,3.69,48,3.91,.42,.68,stone);
    for (const s of [-1,1]) {
      box(97+s*1.24,0,48.07,.31,3.83,.29,trim);
      box(97+s*1.24,3.15,48.12,.51,.43,.51,stone);
      beam([97+s*1.96,4.04,48],[97,5.49,48],.28,1.14,trim);
      box(101+s*.773,1.21,48.04,.16,1.84,.17,trim);
    }
    box(101,1.01,48.17,2.02,.22,.43,stone);
    box(101,3.02,48.08,2.01,.24,.32,stone);
    // Dark clinker, with a different rhythm across the transverse garden.
    for (const z of [134,139,144,154,158]) rib(47,z,1,3.96);
    box(47,4.02,139,2.05,.18,14,stone);
    box(47,4.02,156,2.05,.18,8,stone);
    // The path flares around the flower beds. Follow each wall step and
    // leave a gap at the crossing instead of running a rib into midair.
    rib(23,146,4,3.96,true);
    rib(31,148,2,3.96,true);
    // e65 appears only at low SEN. Keep the two springers on masonry
    // even while the door is hidden. The middle of its frame is X=61.
    const door=events?.get(65);
    const bays=door?.x===30 && door.y===73 ? [59,63] : [61];
    for (const x of [39,45,53,...bays,69,77]) rib(x,149,3,3.96,true);
    rib(83,148,4,3.96,true);
    box(54,3.74,146,52,.24,.3,trim);
    box(62,3.74,152,52,.24,.3,trim);
  } else {
    // Two vestibules frame the bloody central cross. Keep both wings open.
    for (const z of [21,26,31,58,63,67]) rib(37,z,1,6.4);
    box(37,6.5,26,2.1,.24,16,stone);
    box(37,6.5,62,2.1,.24,12,stone);
    // Beyond the narrow passages the landing opens out again around
    // the eye, with a shorter antechamber on the way back to town.
    box(37,6.49,15,6.1,.24,6,stone);
    box(37,6.49,72,10.1,.24,8,stone);
    box(37,6.5,78,2.1,.24,4,stone);
    for (const z of [13.5,17.5]) rib(37,z,3,6.4);
    for (const z of [68.58,72,75.41]) rib(37,z,5,6.4);
    rib(37,77,1,6.4);
    for (const sign of [-1,1]) {
      const X=37+sign*11;
      for (let z=34; z<56; z+=5.5) {
        const l=z+2.75-sign*2.75, r=z+2.75+sign*2.75;
        const slope=(a,h,b,k) => panel([[a,h,l],[b,k,l],[b,k,r],[a,h,r]],
          [-sign*(h-k),-Math.abs(b-a),0],stone);
        slope(37,12.69,37+sign*6,10.84);
        slope(37+sign*6,10.84,X,8);
      }
      // Tympana at the two ends, above the exit and the veil.
      const z=45+sign*11;
      for (const side of [-1,1]) {
        const p=(x,y) => [37+x*side,y,z];
        const face=(a,b,c,d) => panel(sign===side?[d,c,b,a]:[a,b,c,d],[0,0,-sign],stone);
        face(p(0,12.69),p(0,8),p(6,8),p(6,10.84));
        face(p(6,10.84),p(6,8),p(11,8),p(10.99,8.006));
      }
    }
    for (const z of [34.2,39.96,48.05,55.8]) {
      for (const sign of [-1,1]) {
        const x=37+sign*10.91;
        box(x,4.7,z,.65,3.63,.62,stone);
        box(x,7.36,z,1.03,.37,.94,trim);
        beam([x,7.74,z],[37+sign*6,10.66,z],.61,.59,stone);
        beam([37+sign*6.14,10.58,z],[37,12.55,z],.61,.59,stone);
      }
      box(37,12,z,1,.88,.83,trim);
    }
    for (const x of [26,48]) box(x,7.71,45,.86,.42,22,trim);
    box(37,12.48,45,.44,.44,22,trim);
    for (const x of [10,14,18,22,52,56,60,64]) rib(x,44,4,7.91,true);
    for (const x of [18,56]) box(x,8.03,44,16,.17,8,stone);
  }
}

function stacks({box,beam,panel}, [books,wood,edge], door) {
  // The door opens into a one-cell recess. Keep the inner two blocks
  // free for the turning leaf and handle. SpriteScale stretches !door
  // to three blocks above the Y=4 landing.
  if (door?.x===21 && door.y===11) {
    for (const side of [-1,1]) {
      const x=43+side*1.14;
      box(x,4,24.07,.24,3.1,.34,wood);
      box(x,4,24.11,.27,.25,.42,edge);
      box(x,6.91,24.09,.27,.18,.4,edge);
      beam([x,7.1,24.09],[43,7.57,24.09],.18,.32,wood);
    }
    box(43,7.05,24.06,2.66,.15,.46,edge);
    box(43,7.34,24.11,.31,.34,.39,edge);
  }
  // Second tier of the six lateral stacks, 10 blocks below the clerestory.
  for (const x of [28,60]) for (const z of [43,55,67]) {
    for (const sign of [-1,1]) {
      for (let i=-5;i<=5;i+=2) {
        const X=x+i,Z=z+sign*3;
        panel([[X-sign,6,Z],[X-sign,4,Z],[X+sign,4,Z],[X+sign,6,Z]],[0,0,sign],books);
      }
      for (let i=-2;i<=2;i+=2) {
        const X=x+sign*6,Z=z+i;
        panel([[X,6,Z+sign],[X,4,Z+sign],[X,4,Z-sign],[X,6,Z-sign]],[sign,0,0],books);
      }
    }
    box(x,5.97,z,12.44,.32,6.4,wood);
    box(x,3.91,z,12.24,.19,6.21,edge);
    const end=x+(x<44?6:-6);
    for (const Z of [z-2.9,z+2.9]) {
      box(end,0,Z,.4,6.1,.37,wood);
      for (const y of [.09,3.75,5.7]) box(end,y,Z,.55,.24,.52,edge);
    }
  }
  // A low reading-room arch opens out to the high vault.
  for (const z of [76.25,80.1,83.6]) {
    for (const sign of [-1,1]) {
      box(31+sign*.97,.01,z,.19,3.26,.24,wood);
      beam([31+sign*.97,3,z],[31,3.81,z],.23,.27,edge);
    }
    box(31,3.71,z,2.23,.27,.32,wood);
  }
}

// A row of shallow bottle racks over the bare panelling, clear of the
// NPC side of the counter. Inset into the east wall facing the carpet.
function tavern({box,beam},[oak,plank,glass]) {
  for (const [x,z] of [[28,28.4],[28,32.4],[38,26]]) {
    for (const y of [1.24,2.19,3.22]) box(x-.18,y,z,.36,.12,3.88,oak);
    for (const dz of [-1.86,1.86]) box(x-.2,1.2,z+dz,.39,2.23,.15,plank);
    for (let i=0;i<5;i++) {
      const Z=z-1.28+i*.62;
      const y=(i+Math.round((z-26)/4))%3 ? 1.36 : 2.31;
      const h=.39+.07*((z+i)%3);
      box(x-.21,y,Z,.22,h,.26,glass);
      box(x-.21,y+h,Z,.11,.21,.11,glass);
    }
  }
  for (const x of [21.9,26.1]) {
    box(x,0,23.9,.34,3.85,.37,oak);
    beam([x,2.65,23.9],[x+(x<24?1:-1),3.72,23.9],.19,.22,plank);
  }
  box(24,3.53,23.9,4.84,.3,.46,oak);
}

function park({box,taper},[stone,trim]) {
  for (const x of [73,77]) {
    box(x,5.94,141,1.93,.48,2.3,trim);
    taper(x,6.42,141,.96,.98,1.79,.23,.23,stone);
    box(x,8.15,141,.53,.53,.53,trim);
    box(x,4.17,144.1,2.14,.44,.36,trim);
  }
  box(75,3.92,141.64,2.4,1.83,1.04,stone);
  box(75,5.72,141.5,2.53,.37,1.33,trim);
  box(75,3.79,142,.61,1.44,.46,trim);
}

// The built-in street meshes leave long, identical strips of painted doors
// and roof tiles on the side walls. Break them up from street level with
// brackets, projecting galleries, cornices and the two gatehouse turrets.
function frontages({box,beam,taper}, [tile,wood,stone], id) {
  const pier = (x,z,h) => {
    box(x,.03,z,.29,h,.59,stone);
    box(x,.04,z,.43,.48,.84,stone);
    box(x,h-.37,z,.49,.41,.83,stone);
  };
  const bracket = (x,z,s,y) => {
    box(x+s*.71,y,z,1.55,.27,.23,wood);
    beam([x,y-1.32,z],[x+s*1.28,y,z],.2,.21,wood);
  };
  if (id===2) {
    // Mirror road and the south viaduct.
    for (const z of [111,116,121,126]) pier(112.06,z,6.22);
    box(112.25,6.1,119,.71,.45,18,stone);
    for (const z of [110,114,118,122]) bracket(124,z,-1,5.1);
    box(123.25,5.23,116,1.62,.3,15,wood);
    for (const z of [109,111,113,115,117,119,121,123]) box(122.52,5.53,z,.18,1.1,.18,wood);
    box(122.52,6.55,116,.25,.16,14.4,wood);
    for (const x of [71,82,93,104,115,126]) {
      box(x,4.43,51.45,8,.29,1.33,wood);
      for (const dx of [-3,3]) beam([x+dx,3.25,52],[x+dx,4.45,50.89],.24,.2,wood);
    }
  }
  if (id===4) {
    // Five stone corbels separate the painted doorways on the walk
    // from the brothel. Continue the gallery only over the middle pair.
    for (const x of [135,141,147,153,159]) {
      box(x,0,26.06,.44,4.02,.37,stone);
      box(x,3.52,26.12,.77,.41,.61,stone);
      beam([x,3.12,26.24],[x,4.24,27.46],.23,.28,wood);
      box(x,4.07,26.77,.33,.36,1.78,wood);
    }
    box(147,4.26,26.58,25.87,.23,1.32,wood);
    box(147,4.23,27.48,12.42,.26,.83,wood);
    for (let x=141; x<=153; x++) box(x,4.46,27.78,.11,1.01,.11,wood);
    box(147,5.45,27.78,12.15,.18,.19,wood);
    for (const [x,s] of [[96,1],[102,-1]]) {
      const h=s>0?4.56:6.12;
      box(x+s*.79,h,9,1.67,.27,17.95,wood);
      for (const z of [1,5,9,13,17]) {
        bracket(x,z,s,h-.12);
        if (s<0) pier(x-.06,z,4.9);
      }
      for (const z of [1,5,9,13,17])
        beam([x+s*1.6,h+.25,z],[x,h+1.45,z],.23,.22,wood);
      for (const z of [2,6,10,14,17]) box(x+s*1.48,h+.18,z,.16,1.08,.15,wood);
      box(x+s*1.48,h+1.18,9,.2,.19,17.8,wood);
    }
  }
  if (id===5) {
    // The lamps at the hospital exit stand in front of two bare gables.
    for (const [x,z,w,h] of [[33,28,6,12],[49,26,2,8]]) {
      for (const sign of [-1,1]) {
        box(x+sign*(w/2-.12),.01,z+.03,.24,h,.22,wood);
        if (w>2) {
          beam([x,4.3,z+.09],[x+sign*2.9,7.84,z+.09],.19,.19,wood);
          beam([x,11.82,z+.09],[x+sign*2.9,8.23,z+.09],.19,.19,wood);
        }
      }
      for (let y=4; y<=h; y+=4) box(x,y-.15,z+.15,w+.22,.28,.54,wood);
    }
    for (const y of [4,8]) {
      box(150,y-.36,126.77,12.2,.37,1.73,wood);
      box(150,y+1,127.52,12.3,.17,.21,wood);
      for (let x=144;x<=156;x+=1.5) box(x,y,127.52,.16,1,.16,wood);
      for (const x of [144,148,152,156]) {
        beam([x,y-1.55,126],[x,y-.28,127.43],.18,.24,wood);
        box(x,y+1,126.75,.18,.17,1.55,wood);
      }
    }
  }
  if (id===8) {
    // A low, overhanging row opposite the wrought-iron alley lamps.
    for (const z of [7,11,15,19]) {
      pier(16.02,z,3.94);
      bracket(16,z,1,3.88);
      box(16.93,4,z,.18,1.08,.18,wood);
    }
    box(16.61,3.98,13,1.41,.24,13.94,wood);
    box(16.93,5.04,13,.21,.18,12.29,wood);
    for (const z of [7.68,10,16]) box(19.99,.01,z,.23,4,.27,wood);
    box(20,3.82,11,.57,.24,12.21,wood);
  }
  if (id===153) {
    // Notice-board outside Jack's fog. Retain the two original posters.
    box(34,3.79,28.28,8.13,.33,.84,wood);
    for (const x of [30.25,37.76]) {
      box(x,.01,28.04,.21,3.89,.22,stone);
      beam([x,3.23,28.1],[x,3.92,28.61],.15,.15,wood);
    }
    box(34,1.31,28.06,7.42,.14,.27,wood);
  }
  if (id===8 || id===153) {
    const [X,Z,r,d] = id===8 ? [73,132,3,14] : [24,84,2,16];
    for (const s of [-1,1]) {
      const x=X+s*r;
      for (let i=0;i<d;i+=4) pier(x-s*.04,Z+i+.53,3.98);
      box(x,3.91,Z+d/2,.78,.39,d,stone);
      for (let i=1;i<d;i+=2) box(x,4.27,Z+i,.59,.67,1.12,stone);
      const cx=x+s*1.55;
      box(cx,3.92,Z+1.6,3.1,2.92,3.1,stone);
      box(cx,6.69,Z+1.6,3.49,.38,3.5,wood);
      taper(cx,7.04,Z+1.6,1.88,1.88,3.74,.13,.13,tile);
      box(cx,10.73,Z+1.6,.24,1.14,.24,wood);
    }
  }
}

// Project the windows onto the blank north-facing elevation opposite the
// ambush in 3. Only the lintels project further than the framing.
function windows({beam,box,panel},[,wood,stone,glass]) {
  for (const x of [8.2,14,20,26,32,38]) {
    box(x,.01,39.97,.28,10,.25,wood);
    box(x,.02,39.95,.48,.63,.39,stone);
    beam([x,3.01,40],[x,4.29,38.84],.21,.24,wood);
  }
  for (const x of [11,17,23,29,35]) {
    for (const y of [4.11,8.43]) {
      box(x,y,39.38,5.96,.26,1.38,wood);
      for (const s of [-1,1]) {
        const X=x+s*.94;
        panel([[X+.91,y+2.96,39.97],[X+.91,y+.37,39.97],
          [X-.91,y+.37,39.97],[X-.91,y+2.96,39.97]],[0,0,-1],glass);
        box(x+s*1.88,y+.25,39.89,.18,2.9,.22,wood);
      }
      box(x,y+2.94,39.85,4.1,.22,.38,wood);
    }
    for (const s of [-1,1]) beam([x,1.1,39.88],[x+s*2.95,3.97,39.88],.18,.14,wood);
  }
}

// The little violet hall, the lift pit, the shack and the ruined house
// share the same carpentry but different surviving sections.
function carpentry({beam,box}, [frame,deck], id) {
  const bent = (x,z,r,h) => {
    box(x,h-.24,z,2*r+.12,.24,.33,frame);
    for (const s of [-1,1]) {
      box(x+s*r,0,z,.22,h-.2,.33,frame);
      const inset=Math.min(r*.72,1.32);
      beam([x+s*r,h-1.45,z],[x+s*(r-inset),h-.19,z],.18,.21,frame);
      box(x+s*r,h-1.57,z,.33,.21,.43,deck);
    }
  };
  if (id===54) {
    for (const z of [17,23,29,35]) {
      for (const x of [11.5,18,24,30.5]) box(x,6.01,z,6.5,.17,6,deck);
      bent(21,z+1,13,6);
      for (const s of [-1,1])
        beam([21+s*12.9,3.35,z+1],[21+s*8,5.84,z+1],.37,.38,frame);
    }
    for (const x of [14,21,28]) box(x,5.49,25,.31,.36,22,frame);
    for (const z of [36,39,41.5]) bent(21,z,1,5.4);
    box(21,5.43,39,2,.23,6,deck);
  }
  if (id===55) {
    for (const z of [178.5,182,185.5,189,192.5,195.5]) bent(27,z,1,3.96);
    for (const z of [181,187,193]) box(27,4.02,z,2.12,.22,6,deck);
    for (const x of [26,28]) box(x,3.44,187,.21,.22,18,frame);
    // The large wheel frame straddles the tunnel, clear of the actual lift.
    for (const x of [25,29]) box(x,4,178.4,.61,2.87,.66,frame);
    box(27,6.8,178.4,5,.43,.63,frame);
    for (let i=0;i<12;i++) {
      const at = j => [27+1.49*Math.sin(j*Math.PI/6),5.26+1.48*Math.cos(j*Math.PI/6),178.14];
      beam(at(i),at(i+1),.2,.37,frame);
      if (i%2===0) beam([27,5.26,178.14],at(i),.13,.18,deck);
    }
  }
  if (id===59) {
    for (const z of [20.2,24,27.8]) bent(31,z,5,3.93);
    for (const x of [26,36]) box(x,1.07,24,.22,.19,8,frame);
    for (const x of [26.2,28.95,32.1,35.8]) box(x,.1,20.05,.23,3.55,.21,frame);
  }
  if (id===151) {
    // Ruined attic above the stairs. A few boards have fallen away at
    // the east end; the intact ceiling stops just above the mantelpiece.
    for (const x of [35,38,41,44]) box(x,23.97,12,3,.19,8,deck);
    for (const z of [8.14,11.9,15.85]) {
      box(40,23.67,z,12.1,.34,.34,frame);
      beam([34,22.6,z],[35.3,23.75,z],.24,.26,frame);
    }
    for (const z of [80.3,85,89.6]) bent(29,z,1,3.9);
    for (const x of [28,30]) box(x,3.19,85,.23,.79,10,frame);
    for (const [z,r] of [[81,.9],[82,.52],[84,.91],[85,.95],[86,.37],[89,.58]]) {
      const s=z%2===0?-1:1;
      beam([29+s,3.95,z],[29+s*(1-r*2),3.67,z],.16,.85,deck);
    }
    for (const x of [18,39]) {
      box(x,3.87,79.8,11,.28,.71,frame);
      for (const dx of [-4.45,4.45]) beam([x+dx,2.6,80],[x+dx,3.92,79.49],.29,.26,frame);
    }
  }
}

function maze({box,taper},[leaf,stone]) {
  for (const s of [-1,1]) {
    const x=61+4.15*s;
    for (const z of [63.3,68.9,74.2]) {
      box(x,4,z,2.23,.52,2.25,stone);
      taper(x,4.5,z,1.14,1.14,z===63.3?4:2.4,.16,.16,leaf);
    }
    for (const z of [63.3,68.9]) {
      box(x-s*1.75,4,z,1.62,.84,1.55,leaf);
      box(x-s*2.9,4.75,z,2.52,.85,1.45,leaf);
    }
  }
  for (const x of [49,73]) box(x,3.92,56,1.84,1.26,11.99,leaf);
}

function archive({beam,box,panel},[oak,books]) {
  for (const s of [-1,1]) {
    const z=42-s*1.96;
    for (const x of [35,37,39,41,43,45,47,49]) {
      for (const y of [.41,2.38]) panel([[x-s,y+1.94,z],[x-s,y,z],
        [x+s,y,z],[x+s,y+1.94,z]],[0,0,s],books);
    }
    for (const y of [.14,2.28,4.22]) box(42,y,z,16,.17,.31,oak);
  }
  for (const x of [34.1,38,42,46,49.74]) {
    box(x,5.72,42,.42,.31,4,oak);
    for (const s of [-1,1]) {
      box(x,0,42+s*1.93,.29,5.77,.31,oak);
      beam([x,4.13,42+s*1.97],[x,5.84,42+s*.66],.18,.26,oak);
    }
  }
  for (const x of [36,40,44,48]) box(x,6.03,42,4,.27,4,oak);
}

function memory({beam,box},[oak,books]) {
  // Keep the field of white and both pairs of side portals. Lift the long
  // shelves in repeated bays with the centre parting towards the horizon.
  for (const x of [16,66]) {
    for (let z=18;z<122;z+=8) {
      box(x,6,z+4,.63,3.67,7.97,books);
      box(x,9.57,z+4,.91,.3,8,oak);
      box(x,.05,z,.65,9.77,.51,oak);
    }
  }
  for (const z of [26,50,74,98,122]) {
    for (const s of [-1,1]) {
      beam([41+s*25,6,z],[41+s*17,11,z],.62,.72,oak);
      beam([41+s*17.1,10.97,z],[41+s*6,13,z],.59,.71,oak);
      box(41+s*6,10.37,z,.33,3.36,.41,oak);
      box(41+s*6,10.13,z,.78,.65,.72,books);
    }
  }
}


// Map 1 begins in the lower room at z=121. Build only inside the shaft to
// the north, behind the second door. The walkable planks are two blocks wide.
// Their open sides must stay open for the original ledge falls.
function shaft({box,beam},[timber,iron]) {
  for (const [z,y] of [[47,62],[69,40],[87,20]]) {
    for (const Z of [z-.8,z+.8]) {
      box(41,y-.61,Z,22.08,.52,.27,timber);
      for (const s of [-1,1]) {
        const x=41+s*10.86;
        beam([x,y-5.57,Z],[41+s*5.6,y-.53,Z],.41,.31,timber);
        box(x,y-5.86,Z,.61,.76,.55,iron);
      }
    }
    for (const x of [31,34,37,40,43,46,49,51])
      box(x,y-.44,z,.35,.31,2.34,timber);
  }

  // Stacked trusses across the closed south end. A pair of braces frames
  // the void on each level, well away from the staircase to the east.
  for (const z of [94,104]) {
    for (const x of [30.18,51.82]) {
      for (let y=6;y<66;y+=10) {
        box(x,y,z,.81,10,.96,timber);
        box(x,y-.42,z,1.08,.72,1.22,iron);
      }
    }
    for (const y of [16,36,56]) {
      box(41,y-.52,z,21.7,.86,.88,timber);
      box(41,y-.66,z,1.36,1.14,1.12,iron);
      for (const s of [-1,1]) {
        beam([41+s*10.66,y-8,z],[41+s*4.21,y-.28,z],.65,.73,timber);
        beam([41+s*10.66,y+.18,z],[41+s*5.62,y+5.39,z],.44,.55,timber);
        beam([41+s*5.76,y+5.33,z],[41,y+7.58,z],.44,.55,timber);
      }
      box(41,y+.31,z,.33,7.4,.42,iron);
    }
  }
  for (const x of [30.33,51.67]) for (const y of [16,36,56])
    box(x,y-.29,99,.75,.69,10.42,timber);
}


// Each street borrows timber, shingles and chimney stone from its own tileset.
// Per-map width, height, tileset ID, then block centres with optional pixel crops.
// The three prison landings share nearly identical stairs. The lintels descend
// from close-set masonry to exposed joists and a pair of iron-coloured rails.
function prison({beam,box,panel},[brick,tie,band],id) {
  const top=id===152, bottom=id===215;
  const east=top ? 116 : bottom ? 74 : 82;
  const south=top ? 82 : bottom ? 32 : 44;
  // Inward facing soffits keep the overhead view of the cell blocks readable.
  for (let x=top ? 0 : 6; x<east; x+=5) for (let z=top ? 10 : 4; z<south; z+=5) {
    if (top && ((x<10 && z>35) || (x>105 && z>60))) continue;
    const r=Math.min(x+5,east), b=Math.min(z+5,south);
    panel([[x,3.99,z],[r,3.99,z],[r,3.99,b],[x,3.99,b]],[0,-1,0],brick);
  }
  for (const z of top ? [14,18,22,26] : bottom ? [8,16,24] : [9,14,19,24,32,37,42]) {
    box(13,3.67,z,2.06,.34,.39,tie);
    for (const side of [-1,1]) {
      const edge=13+side;
      if (top) beam([edge,2.72,z],[13,3.83,z],.24,.34,brick);
      else box(edge,3.29,z,.41,.4,.55,brick);
    }
    if (top) box(13,3.36,z,.41,.36,.46,band);
  }
  if (bottom) for (const x of [12.33,13.67]) box(x,3.56,16,.16,.18,20,band);
  const arch=(x,z,r) => {
    box(x,3.74,z,.45,.27,2*r+.06,tie);
    for (const s of [-1,1]) {
      beam([x,2.83,z+s*r],[x,3.84,z+s*.34],.36,.3,brick);
      box(x,2.59,z+s*r,.51,.34,.41,band);
    }
    box(x,3.47,z,.52,.32,.88,tie);
  };
  if (top) {
    for (const x of [5,11]) arch(x,30,2);
    for (const x of [22,34,46,58,70,82,94,106]) {
      arch(x,31,3);
      arch(x,55,3);
    }
    for (const x of [32,46,58,70,82,94]) arch(x,79,3);
    // The upper frames stop above the moving bars of the cell doors.
    for (const [z,doors] of [[28,[27,39,51,75,87]],[52,[27,39,51,75,87,99]],[76,[25,51,63,75,99]]]) {
      for (const x of doors) {
        box(x,3.39,z,3.04,.32,.39,tie);
        for (const s of [-1,1]) box(x+s*1.29,2.81,z,.28,.63,.33,brick);
      }
    }
  } else {
    for (const x of bottom ? [17,23,34,48,62,69] : [18,33,49,55,61,67,78]) arch(x,28,2);
    const cells=bottom ? [29,43,57] : [28,42,74];
    for (const x of cells) {
      const r=bottom ? 5 : 6;
      for (const z of [17,21,24]) box(x,3.69,z,2*r,.31,.31,tie);
      for (const s of [-1,1]) box(x+s*(r-.62),3.56,20,.19,.19,10,band);
    }
  }
}

// Dodgson Bridge runs between the two fog banks. Existing south piers
// continue out over the void; only the outer abutments carry full arches.
function bridge({beam,box,taper},[ashlar,cap,iron]) {
  const piers=[14,46,82,120,152];
  for (const x of piers) {
    box(x,7.84,61,4.24,.32,2.36,cap);
    box(x,8.13,61.47,3.61,4.04,1.07,ashlar);
    box(x,11.91,62.5,4.47,.42,3.55,cap);
    taper(x,12.29,62.5,2.23,1.76,x===82 ? 6 : 3,.17,.25,iron);
    for (const s of [-1,1]) {
      box(x+s*1.71,.04,59.96,.48,8,.43,ashlar);
      box(x+s*1.71,3.81,59.89,.67,.46,.66,cap);
      box(x+s*.82,8.92,60.91,.38,2.11,.12,iron);
    }
    box(x,4,51.1,1.89,2.88,1.86,ashlar);
    box(x,6.77,51.1,2.31,.38,2.15,cap);
    taper(x,7.15,51.1,1.15,1.06,1.9,.12,.12,iron);
    if (x===14 || x===152) {
      for (const s of [-1,1]) {
        beam([x,5.01,56+s*4.16],[x,7.53,56+s*2.21],1.24,.72,ashlar);
        beam([x,7.42,56+s*2.35],[x,8.19,56],1.24,.72,ashlar);
        box(x,4.57,56+s*4.3,1.67,.54,1.35,cap);
      }
      box(x,7.61,56,1.46,1.04,.9,cap);
    }
  }
  // Segmented lengths of sagging cable above the river parapet. Suspenders
  // end on the coping, well above the encounter and the procession of dogs.
  for (let i=1; i<piers.length; i++) {
    const a=piers[i-1], b=piers[i];
    const at=t=>[a+t*(b-a),4.49+2.02*(2*t-1)**2,51.49];
    for (let j=0; j<8; j++) {
      const [x,y,z]=at(j/8);
      beam([x,y,z],at((j+1)/8),.14,.14,iron);
      if (j) box(x,3.98,z,.1,y-3.94,.1,iron);
    }
    for (const x of [a+(b-a)*.25,a+(b-a)*.75]) {
      box(x,.01,51.96,.61,4.07,.45,ashlar);
      box(x,3.71,51.91,.98,.42,.69,cap);
      box(x,.02,59.93,.86,4.03,.54,ashlar);
      box(x,3.82,59.94,1.29,.49,.68,cap);
    }
  }
}

// A door scaled for a giant is the only reference in the green hall.
// Spring the roof from the two long outer walls, leaving all of the lawn
// and the isolated central door visible from every approach.
function greatHall({box,panel,beam},[wall,plinth,gilt,velvet]) {
  const outline=[[4,8],[12,16],[26,22],[46,25],[64,26],[84,25],[104,22],[120,16],[128,8]];
  for (let i=1; i<outline.length; i++) {
    const [a,h]=outline[i-1], [b,k]=outline[i], n=Math.ceil((b-a)/8);
    for (let j=0; j<n; j++) {
      const p=(t,z)=>[a+(b-a)*t/n,h+(k-h)*t/n,z];
      for (let z=30; z<174; z+=8) {
        panel([p(j,z),p(j+1,z),p(j+1,z+8),p(j,z+8)],[k-h,a-b,0],plinth);
      }
      for (const z of [30,174]) {
        const l=p(j,z), r=p(j+1,z), sign=z===30 ? 1 : -1;
        const pieces=[l,[l[0],7.98,z],[r[0],7.98,z],r];
        panel(sign===1 ? pieces : pieces.reverse(),[0,0,sign],wall);
      }
    }
    for (const z of [37,56,76,102,123,144,166])
      beam([a,h-.53,z],[b,k-.53,z],1.22,1.54,wall);
  }
  for (const x of [12,64,120]) for (let z=30; z<174; z+=24)
    box(x,x===64 ? 24.92 : 14.91,z+12,1.55,1.13,24,wall);
  for (const z of [37,56,76,102,123,144,166]) {
    box(64,24.31,z,2.54,.69,2.53,gilt);
    box(64,23.07,z,1.72,1.29,1.71,velvet);
    box(64,22.67,z,1.07,.42,1.07,gilt);
    for (const x of [4,128]) {
      box(x,6.88,z,2.57,1.33,2.96,wall);
      box(x,7.72,z,2.87,.34,3.23,gilt);
    }
  }
  // Gold and red echo the enormous door panels on either side of the room.
  for (const x of [59,69]) {
    box(x,12,91,1.36,13.2,1.36,wall);
    box(x,12,91,1.91,1.38,1.91,gilt);
    box(x,23.39,91,2.26,1.94,2.26,velvet);
  }
  box(64,21.33,91,10,.66,.91,gilt);
  box(64,17.15,91,8.57,4.23,.39,velvet);
  box(64,17,91,8.67,.23,.58,gilt);
}

const samples = {
  ...groveSamples,
  136:[66,90,24,[5,12,3],[4,7,37,0,1,6,30],[65,5,30,4,16,17,28],[12,11,81]],
  58:[80,45,25,[3,1,60],[1,0,53,1,3,31,11],[13,1,60,1,1,4,31]],
  152:[80,65,3,[12,1,15],[13,0,13,1,2,30,12],[13,4,11,1,2,30,9]],
  198:[50,22,3,[12,3,9],[12,1,9,1,23,30,31],[13,4,5,1,2,30,9]],
  215:[50,22,5,[12,1,9],[12,3,9,1,0,30,7],[13,4,5,2,2,30,9]],
  1:[40,75,21,[31,62,47,0,3,32,9],[51,15,38,0,2,5,28]],
  3:[40,30,26,[17,12,3,1,5,31,31],[13,6,3,15,0,18,32],[49,3,34],[16,9,1]],
  54:[20,25,22,[9,6,9],[9,3,14]],
  55:[40,100,14,[33,138,15],[26,3,189]],
  59:[30,30,7,[31,0,31],[27,1,20]],
  100:[41,70,6,[15,6,13,1,0,8,32],[16,5,27]],
  132:[60,38,25,[20,3,3],[81,6,17]],
  151:[30,45,79,[28,1,83],[41,20,9]],
  153:[25,50,79,[13,4,7],[22,1,85],[22,3,87]],
  181:[25,25,20,[5,8,31,0,2,32,10],[23,1,10]],
  2:[75,65,25,[135,4,55],[45,7,84,1,1,5,27],[146,1,45]],
  4:[80,30,26,[133,12,1],[57,12,1,5,25,25,31],[96,3,1]],
  5:[102,72,25,[82,7,1],[179,3,22],[120,7,1]],
  6:[75,75,8,[72,3,145],[72,5,145,1,0,30,11]],
  8:[50,73,79,[31,4,1],[2,3,21],[20,1,11],[41,4,13]],
  51:[60,80,21,[75,4,57],[38,1,113,0,1,32,8]],
  52:[42,45,21,[13,8,35,8,17,14,31],[35,7,18,0,7,32,13]],
  53:[60,80,21,[7,0,53],[7,0,67]],
  101:[44,50,19,[22,7,27],[23,14,17],[23,14,15,0,12,32,19]],
  166:[25,20,27,[9,1,10,1,22,30,30],[13,0,13],[31,1,12,10,10,14,20]],
};

const rows = {
  3:[[1,6,5,7,12,4,1],[8,5,6,6,12,5],[14,6,6,7,12,6,-2],
    [25,7,5,8,12,5,1],[30,7,5,9,12,4],[4,20,6,8,12,6,-2],
    [10,20,5,8,12,4],[15,20,5,8,12,6,2],[20,21,5,7,12,3]],
  153:[[3,33,6,5,4,5,-2],[13,41,4,4,4,4,1],[16,30,5,4,4,3]],
  2:[[62,15,4,7,12,5,2],[66,15,4,7,12,3,-1],[53,15,6,6,12,4],
    [47,14,5,8,12,5,-2],[42,16,3,6,12,4],[31,15,4,6,12,6,3],
    [61,26,5,7,12,4,1],[50,26,6,7,12,5,-2],[56,26,5,7,12,4],
    [49,49,6,6,12,5,3],[62,48,5,7,12,6,-2],[57,40,5,5,12,7],
    [37,49,5,5,12,5,-1],[23,49,7,6,12,5,3],[21,33,5,6,12,6,2]],
  4:[[42,3,5,8,12,5,2],[51,2,5,9,12,4,-2],[56,4,6,7,12,6],
    [44,24,4,5,12,5,1],[52,19,6,8,12,7,-3],[62,20,6,7,12,4,2],
    [14,4,6,9,12,5],[25,5,5,8,12,4,2],[69,4,5,9,12,5,-3]],
  5:[[15,14,3,6,12,4,1],[6,33,4,6,12,5,-2],[11,33,6,6,12,7,3],[13,20,5,3,12,4],
    [22,20,4,7,12,5,3],[30,21,3,5,12,4],[35,22,7,5,12,5,-2],
    [26,11,5,5,12,6],[36,9,6,7,12,3,2],[50,10,6,4,12,6,1],
    [58,10,5,6,12,4,-2],[64,10,6,7,12,5,3],[50,29,6,8,12,6],
    [76,33,4,4,12,5,-1],[81,30,5,7,12,6],[71,46,4,8,12,5,2],
    [63,51,4,7,12,4,-3],[28,48,5,6,12,5,2],[21,51,4,5,12,3]],
  8:[[10,3,4,7,4,4,2],[10,10,4,4,4,3],[23,11,4,7,12,5,-1],[18,13,3,7,12,5],[17,28,4,6,12,4,3],
    [33,17,6,5,8,5,-2],[29,17,4,4,6,4],[39,51,7,3,6,5,2]],
};

export const cityMaps = Object.keys(samples).map(Number);

export function city(id, grid, quads, picture, prepare) {
  if (!samples[id]) return quads;
  const [width,height,tileset,...materials]=samples[id];
  if (grid.w!==width || grid.h!==height || grid.map.tileset_id!==tileset) return quads;
  const shop=workshop(quads,picture,prepare);
  const {beam,paint}=shop;
  const art=materials.map(args=>paint(...args));
  if (!art.every(Boolean)) return quads;
  const build=architecture(quads,prepare,beam);
  if (groveSamples[id]) grove(shop,art,id);
  if ([152,198,215].includes(id)) prison(build,art,id);
  if (id===58) bridge(build,art);
  if (id===136) greatHall(build,art);
  if (id===1) shaft(build,art);
  if (rows[id]) terrace(build,art,rows[id]);
  if (rows[id]) frontages(build,art,id);
  if (id===3) windows(build,art);
  if ([54,55,59,151].includes(id)) carpentry(build,art,id);
  if (id===100) memory(build,art);
  if (id===132) maze(build,art);
  if (id===181) archive(build,art);
  if (id===6) park(build,art);
  if (id===8) terrace(build,[art[3],art[1],art[2]],[
    [30,56,3,4,4,4,1],[33,56,3,4,6,3],[39,56,5,6,4,4,-2],
  ]);
  if (id===51) jarRacks(quads,shop,art[1]);
  if (id===51 || id===52 || id===53) warren(build,art,id,grid.map.events);
  if (id===53) return gardenTrees(quads,shop);
  if (id===101) stacks(build,art,grid.map.events?.get(6));
  if (id===166) tavern(build,art);
  if (id===8) return wallLanterns(grid,quads,shop);
  return quads;
}
