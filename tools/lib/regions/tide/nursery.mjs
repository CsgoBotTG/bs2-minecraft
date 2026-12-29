import { sample } from '../../workshop.mjs';

// A pod is six painted tiles on two crossed panes. Fold the two halves
// around one core instead. A clipped or substituted tile keeps its panes.
export function nursery(grid, quads, prepare, kit, {limb}) {
  const arena=grid.w===26 && grid.h===22;
  const library=grid.w===44 && grid.h===50;
  const maze=grid.w===30 && grid.h===80;
  const heart=grid.w===35 && grid.h===36;
  if (!grid.tile || !grid.anyPassable || !(arena || library || maze || heart)) return quads;
  if (maze) foldMazeEdge(grid,quads,prepare);
  if (heart || maze) clusters(grid,quads,prepare,limb,heart?[[18,10],[8,13],[17,18]]:[[22,33]]);
  if (heart) return quads;
  const tile=library?698:696;
  const art=new Map(), drop=new Set();
  for (const q of quads) {
    if (q.detail || q.solid || q.atlas!==0) continue;
    const dir=q.n[2]===1?'front':q.n[0]===1?'side':null;
    if (dir) art.set(dir+q.c,q);
  }
  const dark=kit.paint(37,0,3);
  if (arena && !dark) return quads;
  const pods=[];
  for (let y=2;y<grid.h;y++) for (let x=0;x<grid.w-1;x++) {
    if (grid.tile(x,y,2)!==tile || grid.tile(x+1,y,2)!==tile+1 ||
      grid.anyPassable(x,y) || grid.anyPassable(x+1,y)) continue;
    const X=2*x+2,Z=y*2+1;
    const front=[],side=[];
    for (let row=0;row<3;row++) for (let col=0;col<2;col++) {
      const a=art.get('front'+[X-1+col*2,1+row*2,Z]);
      const b=art.get('side'+[X,1+row*2,Z+1-col*2]);
      if (!a || !b || a.uv[0].some((v,i)=>Math.abs(v-b.uv[0][i])>.01)) continue;
      front.push(a);
      side.push(b);
    }
    if (front.length!==6) continue;
    for (const q of [...front,...side]) drop.add(q);
    const rind=sample(front[1],8,6,13,11), red=sample(front[0],22,1,27,6);
    const tilt=.37*Math.sin(X+Z), height=1+.064*Math.sin(X*Z);
    const point=(j,row)=>{
      const a=j*Math.PI/4;
      return [X+Math.sin(a)*[1.19,1.84,1.88,1.22][row]+tilt*row*.25,
        row*2*height,Z+Math.cos(a)*[.66,.91,1.18,.86][row]];
    };
    for (let j=0;j<8;j++) for (let row=0;row<3;row++) {
      const a=(j+.5)*Math.PI/4;
      // Offset the seam by one panel so the middle of the source faces
      // the centre of the room on both banks.
      const src=front[2*row+((j+1)%2)];
      quads.push(prepare({...src,detail:true,decal:true,both:true,
        n:[Math.sin(a),0,Math.cos(a)],
        p:[point(j,row+1),point(j,row),point(j+1,row),point(j+1,row+1)]}));
    }
    limb([[X,.23,Z,.55],[X,2*height,Z,.82],[X+tilt*.5,3.78*height,Z,.94],
      [X+tilt*.75,5.3*height,Z,.42]],rind,8);
    for (const s of [-1,1]) {
      limb([[X+1.69*s,.32,Z-.16,.26],[X+1.47*s,1.27,Z+.47,.19],
        [X+.76*s,2.2,Z+.68,.13],[X+1.12*s,3.36,Z+.84,.034]],red,6);
    }
    pods.push({X,Z,red,rind,tip:[X+tilt*.75,5*height,Z]});
  }
  // Branches climb above the side clusters to a broken oval. Keep the
  // entire centre open over both spawn positions and the northern exit.
  if (arena && pods.length>=16) {
    const {red,rind}=pods[0];
    const rim=(a,r)=>[27+12*Math.sin(a),11.6+.83*Math.cos(3*a),22+13*Math.cos(a),r];
    for (let j=0;j<16;j++) {
      if (j===7 || j===8 || j===15) continue;
      const a=j*Math.PI/8,b=a+Math.PI/8;
      limb([rim(a,.37),rim((a+b)/2,.53),rim(b,.34)],rind,6);
      const [x,h,z]=rim(a);
      limb([[x,h,z,.22],[x-.63*Math.sin(a),h-1.14,z-.59*Math.cos(a),.14],
        [x-1.31*Math.sin(a),h-1.54,z-1.4*Math.cos(a),.028]],red,6);
    }
    for (const {X,Z,tip} of pods) {
      if (X>20 && X<34) continue;
      const a=Math.atan2(X-27,Z-22);
      const [u,v,w]=rim(a);
      const s=Math.sign(X-27);
      limb([[...tip,.29],[X+s*.66,6.11,Z+.27,.16],[X+s*.97,7.94,Z,.31],
        [(u+X)*.5,9.78,(w+Z)*.5,.52],[u,v,w,.22]],dark,6);
      limb([[X+s*.66,6.11,Z+.22,.086],[X+s*.71,7.9,Z-.13,.11],
        [(u+X)*.5-.4*s,9.91,(w+Z)*.5,.18],rim(a+.23,.075)],red);
    }
  }
  return drop.size ? quads.filter(q=>!drop.has(q)) : quads;
}

// Lift the pale flowers in the meadow tile into little drifts. The bare
// grass circle under the tree and the track to e6 stay empty.
export function flowers(grid,{paint,beam,cutout}) {
  if (grid.w!==30 || grid.h!==24 || !grid.anyPassable) return;
  const green=paint(31,0,27,5,6,14,23), white=paint(37,0,3,24,8,26,9);
  const gold=paint(37,0,3,27,25,28,26), blue=paint(37,0,3,12,23,13,24);
  if (!green || !white) return;
  for (const [x,z,count] of [[19,36,8],[24,33,6],[37,33,9],[42,37,8],
    [11,29,9],[17,26,5],[44,24,10],[48,29,7],[34,40,5],[26,41,6],
    [21,17,6],[35,13,7],[37,18,6],[25,11,8],[29,7,5],[11,23,4]]) {
    for (let i=0;i<count;i++) {
      const theta=x+2.39996*i, r=.87*Math.sqrt(i);
      const X=x+r*Math.cos(theta),Z=z+r*Math.sin(theta);
      if (!grid.anyPassable(Math.floor(X/2),Math.floor(Z/2))) continue;
      const height=.27+.19*Math.cos(theta*6)**2+.09*Math.sin(Z);
      const dx=.12*Math.cos(theta), dz=.12*Math.sin(theta);
      beam([X,-.015,Z],[X+dx,height,Z+dz],.035,.038,green);
      for (const sign of [-1,1]) {
        cutout([X+dx*.33,.08,Z+dz*.33],[0,0,1],[sign*.8,.6,0],
          [-sign*.6,.8,0],.087,.37,green);
      }
      const base=[X+dx,height,Z+dz];
      for (let j=0;j<5;j++) {
        const a=theta+j*Math.PI*.4, u=Math.cos(a),v=Math.sin(a);
        cutout(base,[-v,0,u],[u,.31,v],[-u*.31,1,-v*.31],.094,.135,i%3?white:blue);
      }
      cutout([base[0]-.043,height+.028,base[2]],[0,0,1],[1,0,0],[0,1,0],.09,.086,gold);
    }
  }
}

// Wrap the flat 4x2 growths around the one-tile-deep stone plinths.
// Both original pictures are preserved, including the transparent edges.
function clusters(grid,quads,prepare,limb,anchors) {
  for (const [x,y] of anchors) {
    const Z=2*y+1, X=2*x+4;
    const strips=[];
    for (let i=0;i<4;i++) {
      if (grid.anyPassable(x+i,y) || grid.tile(x+i,y,2)!==252+i ||
          grid.tile(x+i,y-1,2)!==244+i) continue;
      for (const s of [-1,1]) for (let j=0;j<2;j++) {
        const at=quads.findIndex(q=>!q.detail && !q.solid && q.atlas===0 &&
          q.c[0]===X+2*i-3 && q.c[1]===1.75+2*j &&
          Math.abs(q.c[2]-Z-.05*s)<.01 && q.n[2]===s);
        if (at>=0) strips.push({i,j,s,at});
      }
    }
    if (strips.length!==16) continue;
    const tile=(i,j)=>quads[strips.find(a=>a.i===i && a.j===j && a.s===1).at];
    const pink=sample(tile(1,1),11,25,16,30), ivory=sample(tile(0,0),14,6,19,11);
    const skin=sample(tile(2,1),15,1,20,6);
    const point=(i,j,s)=>{
      const k=(i-2)*.5;
      const r=[.74,.98,.71][j];
      return [X+k*4*r,.75+j*2,Z+s*(1-k*k)*[.91,1.08,.65][j]];
    };
    for (const {i,j,s,at} of strips) {
      const a=s===1?i:i+1, b=s===1?i+1:i;
      quads[at]=prepare({...quads[at],detail:true,decal:true,
        p:[point(a,j+1,s),point(a,j,s),point(b,j,s),point(b,j+1,s)],
        n:[(i-1.5)*.34,j===0?-.14:.18,s]});
    }
    for (let i=-1;i<=1;i++) {
      const u=X+i*1.87;
      limb([[u,.88,Z,.59],[u,2.39,Z,.81],[u-.3,3.4,Z,.68],[u-.35,3.92,Z,.23]],pink,8);
      for (const s of [-1,1]) {
        const side=(i===0?.95:.69)*s;
        limb([[u-.56,.92,Z+side,.11],[u+.29,1.72,Z+side,.14],
          [u+.61,2.46,Z+side,.071],[u+.36,3.05,Z+side,.026]],ivory,6);
        limb([[u+.24,1.67,Z+side,.09],[u-.34,2.41,Z+side,.16],
          [u-.26,2.91,Z+side,.035]],skin);
      }
    }
  }
}

// The eastern strip of the growth on 49 was crossed separately from its
// body. Both planes ran through the player's head at (9,69). Join the two
// exposed ends of the body instead, inside the blocked column at x=8.
function foldMazeEdge(grid,quads,prepare) {
  if (!grid.anyPassable(9,69) || grid.anyPassable(8,69) || grid.anyPassable(8,70) ||
      grid.tile(9,69,2)!==354 || grid.tile(9,68,2)!==346 || grid.tile(8,70,2)!==361) return;
  const source = quads.filter(q=>!q.detail && !q.solid && q.both && q.atlas===0);
  const at = (x,y,z,axis)=>source.find(q=>q.c[0]===x && q.c[1]===y && q.c[2]===z && q.n[axis]===1);
  const strips = [];
  for (const y of [1,3]) {
    const front=at(19,y,139,2), side=at(19,y,139,0);
    if (!front || !side || !at(17,y,141,2) || !at(16,y,140,0) ||
        front.uv.some((p,i)=>p.some((v,k)=>v!==side.uv[i][k]))) return;
    strips.push([front,side,y]);
  }
  for (const [front,side,y] of strips) {
    const fold = (q,x,z,u,v) => {
      const p=[[x,y+1,z],[x,y-1,z],[u,y-1,v],[u,y+1,v]];
      quads[quads.indexOf(q)]=prepare({...q,p,n:[z-v,0,u-x],detail:true,decal:true});
    };
    fold(front,18,141,17.74,139.26);
    fold(side,17.74,139.26,16,139);
  }
}
