import { workshop, sample } from '../../workshop.mjs';
import { court } from './court.mjs';

export function castle(mapId, grid, quads, picture, prepare) {
  const shop = workshop(quads, picture, prepare);
  switch (mapId) {
    case 35: return garden(grid, quads, shop);
    case 36: return drawbridge(grid, quads, shop);
    case 134: return croquet(grid, quads, shop);
    case 135: return staircase(grid, quads, shop);
    case 137: return throneRoom(grid, quads, shop);
    case 142: return atrium(grid, quads, shop);
    case 143: return gallery(grid, quads, shop);
    case 144:
    case 145:
    case 148: return court(mapId, grid, quads, shop);
    default: return quads;
  }
}

// VR stands the two middle sprays of these arbours on a different row
// from their feet. Two other complete boxed arbours already line up.
function garden(grid, quads, {paint, beam, post, cutout}) {
  if (grid.map.tileset_id !== 68 || grid.w !== 60 || grid.h !== 70 ||
      grid.tile(11,68,0) !== 3216 || !grid.anyPassable(11,63) || !grid.anyPassable(12,63)) return quads;
  const leaf = paint(22,3,129), iron = paint(23,5,68,4,8,28,24);
  if (!leaf || !iron) return quads;
  const free = quads.filter(q => !q.solid && !q.detail && q.atlas === 0);
  const remove = new Set();
  for (const [i,j,tile] of [[11,59,393], [9,6,313], [9,10,269], [54,11,293],
    [13,12,489], [37,17,441], [28,31,465], [31,36,465], [50,36,493], [57,56,313]]) {
    if (grid.tile(i,j,2) !== tile || grid.tile(i+1,j,2) !== tile+1 ||
        grid.anyPassable(i-1,j+2) || grid.anyPassable(i+2,j+2) ||
        !grid.anyPassable(i,j+2) || !grid.anyPassable(i+1,j+2)) continue;
    const x=2*i+2, z=2*j+5;
    const crown=free.filter(q => Math.abs(q.c[0]-x) === 1 && q.n[2] &&
      Math.abs(q.c[2]-(z-5+q.c[1])) < .06 && (q.c[1] === 1 || q.c[1] === 3));
    const sprays=crown.filter(q=>q.n[2]===1).sort((a,b)=>a.c[0]-b.c[0]);
    if (crown.length!==4 || sprays.length!==2 || sprays[0].c[0]===sprays[1].c[0]) continue;
    const legs=free.filter(q=>Math.abs(q.c[0]-x)===3 && q.c[2]===z);
    const standsAlone=j===59 || (i===9 && (j===6 || j===10));
    if (legs.length!==(standsAlone ? 12 : 0)) continue;
    if (standsAlone && ![-3,3].every(dx=>
      legs.filter(q=>q.c[0]===x+dx && q.n[2]===1).length===3)) continue;
    for (const q of [...crown,...legs]) remove.add(q);
    const mat=tile===489 || tile===465 ? iron : leaf;
    for (const s of [-1,1]) {
      const foot=x+s*2.7;
      const side=legs.filter(q=>q.c[0]===x+3*s && q.n[2]===1).sort((a,b)=>a.c[1]-b.c[1]);
      if (legs.length) {
        post(foot,z,0,3.98,.5,.75,leaf);
        for (const [r,q] of side.entries()) {
          for (const d of [-1,1])
            cutout([x+s*3,r*2,z+d*.52],[d,0,0],[0,1,0],[0,0,d],2,2,sample(q));
          cutout([foot-s*.29,r*1.73,z],[0,0,s],[0,1,0],[-s,0,0],1.16,1.8,sample(q));
        }
      }
      for (const d of [-1,1]) {
        const a=z+d*.37;
        post(foot,a,legs.length ? .03 : 3.9,4.14,.135,.14,iron);
        beam([foot,4.05,a],[x+s*1.61,5,a],.24,.15,mat);
        beam([x+s*1.69,4.97,a],[x,5.37,a],.24,.15,mat);
        cutout([x+s,4,z+d*.54],[d,0,0],[0,1,0],[0,0,d],2,2,sample(sprays[(d*s+1)/2]));
      }
      beam([foot,4.05,z-.48],[foot,4.05,z+.48],.3,.3,mat);
      beam([x+s*1.61,5,z-.48],[x+s*1.61,5,z+.48],.28,.21,mat);
      // The sentries start one tile north of these feet and move inwards.
      // Keep the entire threshold free. Let the roses trail along the hedge.
      if (j===59) {
        // The foot of a spray has transparent sides and a trailing tip.
        // Fold its upper course back over the four-block hedge.
        for (const [a,h,w] of [[125.3,1.94,2],[127.53,1.42,1.76],[131.3+s,1.81,2.21],[135.8,1.55,1.8]]) {
          const edge=x+s*1.95;
          cutout([edge,4.03-h,a],[0,0,s],[0,1,0],[-s,0,0],w,h,sample(side[0]));
          cutout([edge,4.03,a],[0,0,s],[s,0,0],[0,1,0],w,1.54,sample(side[1]));
        }
      }
    }
    beam([x,5.35,z-.48],[x,5.35,z+.48],.3,.3,mat);
  }
  return quads.filter(q=>!remove.has(q));
}

// Carry the red roofs and round towers of tiles 782–895 up past the
// cropped parapet. The door and the figure in the window stay live.
function drawbridge(grid, quads, {paint, beam, post, lamp, turned}) {
  if (grid.map.tileset_id!==70 || grid.w!==25 || grid.h!==35 ||
      grid.tile(11,14,2)!==894 || grid.tile(11,19,2)!==41 ||
      !grid.anyPassable(11,15) || !grid.anyPassable(20,9)) return quads;
  const stone=paint(5,12,1), rim=paint(1,12,1,1,4,30,22);
  const slate=paint(23,10,5,4,2,28,30), ridge=paint(15,0,17,5,3,28,11);
  const dark=paint(23,0,13,1,2,19,20), glass=paint(1,4,67,16,20,20,24);
  if (!stone || !rim || !slate || !ridge || !dark || !glass) return quads;
  // VR made four disconnected vertical stacks from the two chains.
  // Keep the entire three-cell deck between them clear, including e16.
  const stacks=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[0]>18 && q.c[0]<28 && q.c[2]>32 && q.c[2]<44);
  const link=stacks.find(q=>q.c[0]===19 && q.c[1]===3 && q.n[2]===1);
  if (!link || stacks.length!==56) return quads;
  const iron=sample(link,13,3,19,28);
  for (const [x,z,r,h,spire] of [[23,23,4.2,17.1,10], [14,26.8,2.77,14.4,6.6],
    [32,26.8,2.77,14.4,6.6], [19,26,1.27,16.3,4], [27,26,1.27,16.3,4]]) {
    const top=h+spire;
    turned(x,z,11.8,r,[[h-.67,r,stone],[h-.52,r+.16,dark],[h-.14,r+.24,rim],
      [h,r+.24,stone],[h+.25,r+.37,ridge],[h+spire*.28,r*.75,slate],
      [h+spire*.31,r*.76,ridge],[top,.13,slate]],dark);
    post(x,z,top-.12,top+.87,.145,.145,dark);
    if (r<2) continue;
    for (const s of [-1,1]) {
      const px=x+s*r*.275, pz=z+r*.88;
      post(px,pz,h-2.27,h-.96,.44,.28,dark);
      beam([px-s*.22,h-.95,pz],[px,h-.61,pz],.15,.28,stone);
      beam([px+s*.22,h-.95,pz],[px,h-.61,pz],.15,.28,stone);
    }
  }

  for (const s of [-1,1]) {
    const x=23+s*3.53;
    post(x,38,-.08,.24,.89,12,iron);
    post(x,33.85,0,7.37,.91,.9,stone);
    post(x,31.18,6.48,7.37,.91,6.38,stone);
    post(x,32,7.36,7.65,1.2,4.99,rim);
    for (const z of [35.34,43.32]) {
      post(x,z,0,2.34,.73,.75,iron);
      post(x,z,2.32,2.5,.87,.9,rim);
      lamp(x,2.58,z,dark,glass);
    }
    beam([x,1.04,33.85],[x,1.04,43.32],.21,.17,iron);
    for (let i=0;i<14;i++) {
      const point=j=>[x,6.82-j*.35,34.21+j*.65];
      beam(point(i),point(i+1),i%2?.28:.16,i%2?.16:.33,iron);
    }
  }
  return quads.filter(q=>!stacks.includes(q));
}

// e5–10 are through events. Give every wicket the same profile and
// leave the gap in the hedge at e11 a secret until the game reveals it.
function croquet(grid, quads, shop) {
  const {paint, beam, post} = shop;
  if (grid.map.tileset_id!==76 || grid.w!==40 || grid.h!==40 ||
      grid.tile(32,39,0)!==3328 || !grid.anyPassable(19,22)) return quads;
  const free=quads.filter(q=>!q.solid && !q.detail && q.atlas===0);
  const remove=new Set();
  for (const [i,j] of [[23,17],[15,14],[12,10],[22,8],[16,6],[12,3]]) {
    if (grid.tile(i,j,2)!==912 || !grid.anyPassable(i,j)) continue;
    const x=i*2+1, z=j*2+1;
    const pair=free.filter(q=>q.c[0]===x && q.c[1]===1 && q.c[2]===z);
    const front=pair.find(q=>q.n[2]===1);
    if (!front || pair.length!==2 || !pair.some(q=>q.n[2]===-1)) continue;
    for (const q of pair) remove.add(q);
    const oak=sample(front,0,5,5,32), rim=sample(front,0,0,5,3);
    for (const s of [-1,1]) {
      const px=x+s*.89;
      post(px,z,0,.24,.31,.32,oak);
      post(px,z,.23,.32,.32,.33,rim);
      post(px,z,.32,2.52,.21,.23,oak);
      post(px,z,2.29,2.43,.27,.29,rim);
      beam([px,2.49,z],[x+s*.62,2.78,z],.21,.23,oak);
    }
    beam([x-.7,2.77,z],[x+.7,2.77,z],.22,.23,sample(front,5,0,27,5));
  }

  // The garden bridge is a single tile wide, flanked by two broken
  // stacks of parapet pictures. Keep all nine animated water/road tiles.
  const sides=free.filter(({c:[x,,z]})=>x>62 && x<68 && z>56 && z<66);
  const rail=sides.find(q=>q.c[0]===63 && q.c[1]===1 && q.n[2]===1);
  const stone=paint(57,3,44,6,0,25,32), base=paint(57,1,44);
  if (!stone || !base) return quads.filter(q=>!remove.has(q));
  if (sides.length===42 && rail && grid.tile(31,28,2)===84 && grid.tile(33,32,2)===102 &&
      [28,29,30,31,32].every(j=>grid.anyPassable(32,j) &&
        !grid.anyPassable(31,j) && !grid.anyPassable(33,j))) {
    for (const q of sides) remove.add(q);
    const metal=sample(rail,24,0,31,32);
    for (const x of [63.63,66.37]) {
      post(x,61,-.14,.28,.65,9.95,metal);
      beam([x,1.31,56.42],[x,1.31,65.58],.38,.22,metal);
      for (const z of [56.42,61,65.58]) {
        post(x,z,.25,1.62,.52,.52,metal);
        post(x,z,1.62,1.81,.61,.61,stone);
        post(x,z,1.81,1.96,.4,.4,metal);
      }
      for (const z of [57.56,58.71,59.86,62.14,63.29,64.44])
        post(x,z,.28,1.22,.17,.17,metal);
    }
  }

  const stacks=free.filter(({c:[x,,z]})=>x>56 && x<74 && z>26 && z<50);
  const rose=stacks.find(q=>q.n[2]===1 && q.c[0]===61 && q.c[1]===2.75);
  const scroll=stacks.find(q=>q.n[2]===1 && q.c[0]===67 && q.c[1]===21);
  const feet=[[61,48],[69,48],[73,42],[69,36],[61,36],[57,42]];
  // The full export can also stand tiles 353/361 up as two separate
  // pictures on the eastern pier (the rose and its marble plinth).
  const east=stacks.filter(q=>q.n[2]===1 && q.c[0]===73 && q.c[2]===43);
  const pier=east.length===2 && [1,3].every(y=>east.some(q=>q.c[1]===y)) &&
    grid.tile(36,20,2)===353 && grid.tile(36,21,2)===361;
  if (stacks.length===(pier ? 213 : 211) && rose && scroll && grid.tile(28,13,2)===256 &&
      grid.tile(34,24,2)===350 && feet.every(([x,z])=>
        !grid.anyPassable((x-1)/2,z/2) && !grid.anyPassable((x-1)/2,z/2-1))) {
    for (const q of stacks) remove.add(q);
    pavilion(shop, feet, stone, base, sample(rose), sample(scroll));
  }
  return quads.filter(q=>!remove.has(q));
}

// Rejoin the original six-sided bower. The west pillar is already
// part of the solid fence. The central aisle stays open end to end.
function pavilion({turned,face,cutout,beam}, feet, stone, base, rose, scroll) {
  for (const [i,[x,z]] of feet.entries()) {
    if (x!==57) {
      turned(x,z,0,.94,[[.85,.94,base],[1,.81,stone],[1.16,.68,base],
        [3.3,.6,stone],[5.41,.63,stone],[7.54,.59,stone],[8.46,.65,stone],
        [8.78,.88,base],[9.54,.94,stone]],base);
      for (const s of [-1,1]) {
        cutout([x,1.21,z+s*.67],[s,0,0],[0,1,0],[0,0,s],1.84,1.81,rose);
        cutout([x+s*.67,1.21,z],[0,0,-s],[0,1,0],[s,0,0],1.84,1.81,rose);
      }
    }
    turned(x,z,9.46,.88,[[10.43,1,base],[10.61,.91,stone],[10.83,.5,stone]],base);
    const [u,v]=feet[(i+1)%feet.length], w=Math.hypot(u-x,v-z);
    const dx=(u-x)/w, dz=(v-z)/w, cx=(x+u)/2, cz=(z+v)/2;
    for (const s of [-1,1]) {
      const right=[s*dx,0,s*dz], n=[-s*dz,0,s*dx];
      face([cx-dz*s*.42,9.18,cz+dx*s*.42],right,[0,1,0],n,w,1.16,stone);
      face([cx,9.76+s*.58,cz],[dx,0,dz],[s*dz,0,-s*dx],[0,s,0],w,.84,stone);
      for (const t of [-1,0,1]) {
        const a=cx+t*w*dx/3, b=cz+t*w*dz/3;
        cutout([a-dz*s*.44,8.07,b+dx*s*.44],right,[0,1,0],n,w/3,2.24,scroll);
      }
    }
  }
  for (const x of [61,63,65,67,69])
    beam([x,10.41,36],[x,10.41,48],.25,.25,stone);
  for (const z of [38,40,42,44,46]) {
    const w=8-Math.abs(42-z)*2/3;
    beam([65-w,10.59,z],[65+w,10.59,z],.21,.21,base);
  }
}

// An open lancet with a separate archivolt facing the entrance.
function arch({beam,post}, x,z,y, span,rise, depth,stone,trim) {
  for (const s of [-1,1]) {
    const point=(u,v,d)=>[x+s*u*span,y+v*rise,z+d];
    for (const [d,width,thick,colour] of [[0,.58,depth,stone],[depth/2,.14,.12,trim]]) {
      beam(point(1,-.04,d),point(.8,.43,d),width,thick,colour);
      beam(point(.82,.4,d),point(.5,.71,d),width,thick,colour);
      beam(point(.53,.69,d),point(0,1,d),width,thick,colour);
    }
  }
  post(x,z,y+rise-.47,y+rise+.37,.67,depth+.2,trim);
}

// Lower palace entrance. The two treads are a single twelve-block rise.
// Behind the occupied chairs the centre of the north wall changes with S53.
function staircase(grid, quads, shop) {
  const {paint,beam,post,lamp,turned,face}=shop;
  if (grid.map.tileset_id!==71 || grid.w!==30 || grid.h!==35 ||
      grid.tile(14,19,2)!==960 || grid.tile(14,24,2)!==976 ||
      !grid.anyPassable(14,25) || !grid.anyPassable(15,19)) return quads;
  const stone=paint(25,8,11,5,8,27,25), wood=paint(1,1,36), gold=paint(3,12,11,16,23,20,32);
  const iron=paint(1,-4,59), glass=paint(11,12,5,24,0,28,4);
  const pennant=paint(3,12,11), tip=paint(3,12,13);
  if (!stone || !wood || !gold || !iron || !glass || !pennant || !tip) return quads;
  const pillars=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    Math.abs(q.c[0]-30)===3 && q.c[2]===51 && [-11,-9,-7].includes(q.c[1]));
  if (pillars.length!==12 || ![13,16].every(i=>
    grid.tile(i,25,2)===251 && !grid.anyPassable(i,25))) return quads;
  for (const s of [-1,1]) {
    const x=30+s*3;
    turned(x,51,-12,.94,[[-11.41,.94,wood],[-11.25,.84,gold],[-10.86,.68,stone],
      [-6.78,.6,stone],[-6.58,.74,gold],[-6.21,.96,stone],[-5.86,.96,wood]],gold);
    beam([x,-8.41,51.47],[x,-8.2,52.13],.19,.18,iron);
    lamp(x,-8.06,52.13,iron,glass);
    beam([30+s*1.77,-10.65,50],[30+s*1.77,1.35,38],.23,.19,wood);
    for (const z of [39,42,45,48]) {
      const px=30+s*1.77;
      beam([30+s*2,39-z,z],[px,39.32-z,z],.12,.13,gold);
    }
    for (const z of [61,67]) {
      const px=30+s*3.46;
      beam([30+s*4,-9.6,z],[px,-9.3,z],.17,.16,iron);
      lamp(px,-9.17,z,iron,glass);
    }

    // Shallow woodwork on the blind bays flanking the shortcut.
    const cx=31+s*12;
    for (const px of [cx-5,cx+5]) {
      post(px,17.92,0,6.53,.81,.82,wood);
      post(px,18,6.46,6.75,1.03,1.02,gold);
      post(px,18,6.75,7.1,1.18,1.1,stone);
    }
    arch(shop,cx,18.16,7,5,3.98,.65,wood,gold);
    post(cx,18.24,8.94,9.12,3.15,.2,gold);
    for (const [h,mat] of [[6.55,pennant],[4.14,tip]])
      face([cx,h,18.3],[1,0,0],[0,1,0],[0,0,1],2.42,2.41,mat);
  }
  arch(shop,30,51,-5.88,3,3.74,1.13,stone,gold);
  return quads.filter(q=>!pillars.includes(q));
}

function throneRoom(grid, quads, shop) {
  const {paint,beam,post,turned,lamp}=shop;
  if (grid.map.tileset_id!==73 || grid.w!==21 || grid.h!==33 ||
      grid.tile(10,12,2)!==217 || grid.tile(10,17,2)!==984 ||
      !grid.anyPassable(10,13) || !grid.anyPassable(10,22)) return quads;
  const stone=paint(18,3,31,4,0,21,32), cap=paint(17,4,29), oak=paint(11,1,28,0,1,32,14);
  const gilt=paint(21,12,21,27,23,32,28), red=paint(11,0,37), glass=paint(17,4,29,28,0,32,4);
  if (!stone || !cap || !oak || !gilt || !red || !glass) return quads;
  for (const s of [-1,1]) {
    for (const offset of [4,6,8,10,12]) {
      const x=21+s*offset;
      turned(x,35.65,0,.72,[[.5,.72,oak],[.67,.66,gilt],[.87,.6,cap],
        [5.53,.57,stone],[5.7,.76,gilt],[6.02,.91,cap]],oak);
    }
    const cx=21+s*8;
    post(cx,35.84,5.98,6.47,10.08,1.89,oak);
    post(cx,35.84,6.47,6.61,10.15,2,gilt);
    for (const x of [cx-4,cx+4]) {
      beam([x,2.58,36],[x,2.84,36.98],.16,.22,gilt);
      lamp(x,2.97,36.98,oak,glass);
    }

    // The dais is a four-block solid. Set the canopy back from Lorina
    // (e7) and below the family portrait on the back wall.
    const x=21+s*2.65;
    post(x,25.61,4,6.53,.26,.26,gilt);
    post(x,25.61,4,4.29,.49,.49,oak);
    post(x,23.91,6.24,6.58,.33,4.02,gilt);
    beam([x,6.48,25.74],[21,7.58,25.74],.22,.25,gilt);
  }
  post(21,23.92,6.5,6.66,5.46,3.92,red);
  post(21,25.74,5.97,6.57,5.8,.33,red);
  post(21,25.74,5.89,6.01,5.9,.37,gilt);
  arch(shop,21,35.86,6.59,4,4.44,1.36,stone,gilt);
  return quads;
}

// e5–31 and e33 swing from x=13 to x=37. Leave another three blocks
// on each side for the blades and a clear eight blocks over the deck.
function atrium(grid, quads, shop) {
  const {paint,beam,post,lamp}=shop;
  if (grid.map.tileset_id!==77 || grid.w!==25 || grid.h!==55 ||
      grid.tile(11,8,2)!==491 || grid.tile(13,50,2)!==509 ||
      !grid.anyPassable(12,27) || grid.anyPassable(9,27)) return quads;
  const brick=paint(6,-9,17), ledge=paint(7,-3,16), stone=paint(25,0,17);
  const gold=paint(13,0,11,8,5,25,26), iron=paint(25,0,1), glass=paint(25,0,101,24,4,28,8);
  if (!brick || !ledge || !stone || !gold || !iron || !glass) return quads;
  for (const z of [20,38,56,74,92]) {
    for (const s of [-1,1]) {
      const px=25+s*17.96;
      post(px,z,-12,4.48,2.1,3.05,brick);
      post(px,z,4.48,5,2.76,3.49,ledge);
      post(px,z,5,8.98,1.71,2.29,brick);
      post(px,z,8.98,9.37,2.36,2.67,stone);
      beam([px,1.34,z],[25+s*16.75,4.83,z],.87,1.47,ledge);
      beam([px,4.83,z],[25+s*16.32,4.83,z],.38,1.68,stone);
      lamp(25+s*16.74,5.08,z,iron,glass);
      // A paired rib with a smaller inner tie, clear of the moving heads.
      for (const a of [z-.82,z+.82]) {
        beam([px,9.24,a],[25+s*11,14.18,a],.85,.61,ledge);
        beam([25+s*11.37,14.03,a],[25,17.92,a],.94,.61,stone);
        beam([px,9.24,a],[25+s*10,12.12,a],.42,.45,iron);
        beam([25+s*10.08,12.08,a],[25,13.71,a],.41,.4,iron);
        beam([25+s*11,11.86,a],[25+s*11,14.31,a],.41,.42,gold);
      }
      post(25+s*11,z,13.58,14.78,1.24,2.48,ledge);
      const edge=25+s*3;
      beam([edge,-5.54,z],[edge+s*2,-.68,z],.84,1.47,brick);
      beam([edge,-.61,z],[edge+s*2.35,-.61,z],.84,1.85,ledge);
    }
    post(25,z,13.67,17.85,.68,1.97,iron);
    post(25,z,17.29,18.48,1.53,2.67,ledge);
    post(25,z,13.23,14.23,1.05,2.44,gold);
  }
  return quads;
}

// The runner bends west between two galleries. The second opening is
// controlled by three flame events on row 7, with vines on either jamb.
function gallery(grid, quads, shop) {
  const {paint,post,beam,face,lamp}=shop;
  if (grid.map.tileset_id!==73 || grid.w!==40 || grid.h!==25 ||
      grid.tile(32,20,2)!==986 || grid.tile(12,6,0)!==1622 ||
      !grid.anyPassable(32,23) || !grid.anyPassable(12,7)) return quads;
  const stone=paint(1,8,1), wood=paint(2,1,17), rim=paint(21,8,29);
  const gold=paint(21,12,5,12,20,16,24), glass=paint(23,0,27,8,4,12,8);
  const badge=paint(21,12,3), crest=paint(21,12,5);
  if (!stone || !wood || !rim || !gold || !glass || !badge || !crest) return quads;
  for (const z of [27,40.86]) {
    arch(shop,65,z,4.95,5,3.6,.89,stone,gold);
    for (const s of [-1,1]) {
      const px=65+s*5;
      post(px,z,0,4.42,.72,.94,wood);
      post(px,z,4.42,4.67,1.14,1.22,gold);
      post(px,z,4.67,4.99,1.37,1.31,rim);
      beam([px,2.52,z],[px-s*.79,2.84,z],.15,.22,gold);
      lamp(px-s*.79,2.96,z,wood,glass);
    }
  }
  for (const s of [-1,1]) {
    // Suspended brackets keep both concealed edge events clear.
    const x=25+s*3.51;
    beam([x,3.51,13.94],[x,4.48,14.72],.68,.68,stone);
    post(x,14.39,4.36,6.41,.77,.94,rim);
    post(x,14.39,6.4,6.78,1.19,1.14,gold);
    lamp(x,4.71,15.09,wood,glass);
    const px=65+s*2.97;
    post(px,42.13,5.25,5.46,2.72,.38,gold);
    face([px,3.18,42.15],[1,0,0],[0,1,0],[0,0,1],2.08,2.08,badge);
    face([px,1.1,42.15],[1,0,0],[0,1,0],[0,0,1],2.08,2.08,crest);
  }
  arch(shop,25,14.39,6.74,3.51,4.38,.99,stone,gold);
  return quads;
}
