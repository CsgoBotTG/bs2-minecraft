import { workshop, sample } from './workshop.mjs';

// The four pillars of the old entrance hall, the gallows, a half-buried
// wheel in the centre and the stair painted on its far wall (e5).
export function clockHall(grid, quads, picture, prepare) {
  if (grid.map.tileset_id!==85 || grid.w!==25 || grid.h!==25 ||
      grid.tile(13,13,2)!==140 || grid.tile(12,24,2)!==118 ||
      !grid.anyPassable(12,23) || !grid.anyPassable(13,13)) return quads;
  const shop = workshop(quads,picture,prepare);
  const {paint,beam,post,face,lamp,turned} = shop;
  const p = {
    oak:paint(11,Math.fround(.3),29,1,1,31,18), frame:paint(6,7,27,21,3,29,30),
    iron:paint(4,11,1,1,13,25,24), gilt:paint(7,12,11,2,0,20,5),
    wall:paint(25,3,26), cornice:paint(4,11,1,0,0,32,12),
    glass:paint(25,0,49,12,29,20,32), board:paint(25,0,29),
  };
  if (Object.values(p).some(v=>!v)) return quads;
  const {iron,frame,gilt,wall,cornice,glass,board} = p;
  const remove = new Set();
  const free = quads.filter(q=>!q.solid && !q.detail && q.atlas===0);
  columns(grid,free,remove,shop,p);
  stores(grid,free,remove,shop,p);

  // The cutaway ceiling is visible only from inside. e12..19 are painted
  // on the back wall up to y=14, including one in front of the gallows.
  for (let x=7; x<44; x+=2) {
    for (let z=26; z<44; z+=2) face([x,14.4,z],[1,0,0],[0,0,1],[0,-1,0],2,2,board);
    face([x,12,26],[1,0,0],[0,1,0],[0,0,1],2,2.4,wall);
    for (let y=8; y<=14; y+=2)
      face([x,y,44],[-1,0,0],[0,1,0],[0,0,-1],2,2,wall);
    face([x,8,43.97],[-1,0,0],[0,1,0],[0,0,-1],2,.58,cornice);
  }
  for (const z of [44,46,48]) face([25,5.6,z],[1,0,0],[0,0,1],[0,-1,0],2,2,board);
  post(25,44,5.46,8.05,2.16,.33,frame);
  for (const s of [-1,1]) {
    const x=25+s*19;
    for (let z=27; z<44; z+=2) {
      for (let y=8; y<=14; y+=2)
        face([x,y,z],[0,0,s],[0,1,0],[-s,0,0],2,2,wall);
      face([x-s*.03,8,z],[0,0,s],[0,1,0],[-s,0,0],2,.58,cornice);
    }
    // A thick corbel and decorative brace above the player's route.
    for (const z of [30.61,37,41]) {
      post(x-s*.19,z,.11,14.12,.42,.55,frame);
      beam([x,6.35,z],[x-s*4.82,13.91,z],.41,.4,frame);
      beam([x,9.42,z],[x-s*2.52,10.38,z],.33,.29,gilt);
      beam([x,13.94,z],[25+s*8,13.94,z],.88,.61,frame);
      beam([x,13.64,z],[25+s*8,13.64,z],.09,.67,gilt);
    }
    for (const dx of [3.7,8,14]) beam([25+s*dx,14.09,26],[25+s*dx,14.09,44],.33,.42,iron);
    post(25+s*1.14,43.78,0,5.69,.29,.57,frame);
    beam([25+s*1.13,3.54,43.76],[25,4.76,43.76],.19,.25,gilt);
    lamp(25+s*1.47,2.35,43.41,iron,glass);
    beam([25+s*1.13,3.39,43.76],[25+s*1.47,3.26,43.76],.14,.86,frame);

    // Guide rails for the moving wheel. The sprite always turns to the
    // player, so only the rim of its blocked strip carries metalwork.
    const z=35+s*.89;
    beam([20,.097,z],[30,.097,z],.18,.18,iron);
    for (const x of [20.32,29.68]) {
      post(x,z,.02,.32,.5,.21,frame);
      post(x,z,.32,.39,.39,.18,gilt);
    }
  }
  for (const z of [30.61,37,41]) {
    beam([17,13.94,z],[33,13.94,z],.88,.61,frame);
    beam([17,13.64,z],[33,13.64,z],.09,.67,gilt);
    for (const x of [17,33]) {
      beam([x,8.78,z],[x,13.86,z],.52,.51,frame);
      for (const s of [-1,1]) beam([x,10.2,z],[x+s*3.2,13.72,z],.31,.31,iron);
    }
  }
  for (const x of [17,33]) beam([x,9.11,26.21],[x,9.11,43.98],.62,.62,frame);

  // Twin brass weights hanging off centre keep the wheel and e23 in view.
  for (const [x,y] of [[18.85,4.27],[31.15,5.85]]) {
    const z=30.61;
    for (const dx of [-.21,.21]) post(x+dx,z,y+1.93,13.91,.068,.074,iron);
    turned(x,z,y,.29,[[y+.27,.54,gilt],[y+1.77,.54,frame],[y+2,.49,gilt]],iron);
    for (const s of [-1,1]) post(x+s*.18,z+.46,y+.29,y+1.75,.057,.091,gilt);
  }

  // Pull the painted balustrade forward from the wall. Nothing crosses
  // the two floor cells below it that lead to the first high walkway.
  for (const y of [-.62,.97]) {
    const a=26+Math.max(0,-2*y);
    beam([a,y+(a-26)/2,26.1],[43.99,y+9,26.1],.17,.23,gilt);
  }
  for (let x=27.5; x<=43; x+=2) {
    const y=(x-26)/2;
    post(x,26.12,y-.59,y+.98,.135,.21,wall);
  }
  beam([25.39,3.93,26.22],[25.39,3.93,26.89],.092,.1,iron);
  lamp(25.39,2.97,26.83,iron,glass);
  return quads.filter(q=>!remove.has(q));
}

function columns(grid,free,remove,{turned,post,beam,lamp},{iron,gilt,glass,frame}) {
  for (const [x,z] of [[11,41],[17,37],[33,37],[39,41]]) {
    const i=(x-1)/2, j=(z-1)/2;
    if (grid.tile(i,j,2)!==250 || grid.tile(i,j-3,2)!==234 || grid.anyPassable(i,j)) continue;
    const stack=free.filter(q=>q.c[0]===x && q.c[2]===z);
    const shaft=stack.find(q=>q.c[1]===3);
    if (stack.length!==8 || !shaft) continue;
    for (const q of stack) remove.add(q);
    const basalt=sample(shaft,9,0,20,30), high=z===41?13.66:8.81;
    const metal=sample(shaft,12,16,19,19);
    post(x,z,0,.24,1.52,1.52,iron);
    turned(x,z,.24,.84,[[.65,.71,basalt],[.86,.55,metal],[3.18,.53,basalt],
      [3.36,.63,metal],[3.52,.53,iron],[high-.73,.53,basalt],
      [high-.51,.72,gilt],[high,.86,iron]],frame);
    for (const s of [-1,1]) {
      if (z===41) beam([x,high-3,z],[x+s*3,high+.11,z],.41,.4,frame);
      else beam([x,high-2.27,z],[x,high+.31,z+s*2.52],.38,.46,frame);
    }
    const sign=x<25?1:-1;
    beam([x,3.27,z],[x+sign*1.17,3.27,z],.16,.19,iron);
    beam([x+sign*.4,2.73,z],[x+sign*.86,3.26,z],.07,.08,gilt);
    lamp(x+sign*1.13,2.34,z,iron,glass);
  }
}

function stores(grid,free,remove,{post,beam,cutout,turned},{iron,gilt,oak,frame}) {
  // A pair of missing floorboards was being stood upright like two signs.
  for (const [x,z] of [[15,43],[31,39]]) {
    const i=(x-1)/2, j=(z-1)/2;
    if (grid.tile(i,j,2)!==117 || grid.tile(i,j-1,2)!==109 || grid.anyPassable(i,j)) continue;
    const pair = free.filter(q=>q.c[0]===x && q.c[2]===z);
    const front = pair.filter(q=>q.n[2]===1);
    if (pair.length!==4 || front.length!==2) continue;
    for (const q of pair) remove.add(q);
    for (const q of front) {
      const row=q.c[1]<1 ? z : z-2;
      cutout([x,.018,row+1],[1,0,0],[0,0,-1],[0,1,0],2,2,sample(q));
    }
    beam([x-.41,.03,z+.42],[x-.41,.139,z-.45],.17,.04,oak);
    beam([x+.25,.03,z+.21],[x+.25,.08,z-.3],.22,.04,frame);
  }
  // The wall stock sits behind e20..22. Their pages, pickups and glow stay live.
  const crates = [[35,27,97],[37,27,98],[39,27,103],[41,27,100],[43,27,96],
    [31,29,98],[33,29,99],[35,29,98],[41,29,99],[43,29,97]];
  if (crates.some(([x,z,id])=>grid.tile((x-1)/2,(z-1)/2,2)!==id)) return;
  const stock=free.filter(q=>crates.some(([x,z])=>q.c[0]===x && q.c[2]===z));
  const crate=stock.find(q=>q.c[0]===35 && q.c[2]===27);
  const sack=stock.find(q=>q.c[0]===37 && q.c[1]===1);
  if (!sack || !crate || stock.length!==22) return;
  for (const q of stock) remove.add(q);
  const canvas=sample(sack,9,16,22,25);
  for (const [x,row,id] of crates) {
    const z=row===29 ? 28.57 : 27.01;
    if (id===97 || id===99) {
      const h=row===29 ? .89 : 1.55;
      const d=row===29 ? .9 : 1.36;
      post(x,z,0,h,1.31,d,oak);
      for (const s of [-1,1]) {
        post(x+s*.61,z,0,h+.04,.105,d+.09,frame);
        beam([x-.63,h-.08,z+s*d/2],[x+.63,h-.08,z+s*d/2],.14,.095,gilt);
      }
      beam([x-.58,.12,z+d/2],[x+.58,h-.13,z+d/2],.089,.082,frame);
      if (id===97) cutout([x,h+.01,z+d/2],[1,0,0],[0,0,-1],[0,1,0],1.15,d,sample(crate,3,3,27,15));
    } else if (id===98 || id===103) {
      const h=row===29?1.09:1.62, r=row===29 ? .45 : .76;
      turned(x,z,.02,r*.74,[[h*.49,r,canvas],[h*.76,r*.81,canvas],
        [h*.89,r*.23,oak],[h,r*.39,canvas]],frame);
    } else {
      turned(x,z,.03,.55,[[.17,.65,iron],[.93,.74,oak],[1.08,.72,iron],
        [1.32,.61,oak],[1.4,.61,gilt]],frame);
    }
  }
}
