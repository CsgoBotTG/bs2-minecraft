import { test } from 'node:test';
import assert from 'node:assert/strict';
import { coast } from '../lib/regions/tide/coast.mjs';

function picture(base, along, up, n, w, h, [l,t,r,b], atlas) {
  const corner = (s,v) => base.map((x,i) => x + s*w*along[i] + v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)], n, atlas,
    uv:[[l,t],[l,b],[r,b],[r,t]],solid:false};
}
function prepare(q) {
  q.c = [0,1,2].map(i => q.p.reduce((s,p) => s + p[i]/4,0));
  return q;
}
function source(c,n=[0,1,0],solid=true) {
  return {c,n,atlas:0,solid,uv:[[104,8],[104,40],[136,40],[136,8]]};
}
function details(quads) {
  const added = quads.filter(q => q.detail);
  assert.ok(added.length);
  for (const q of added) {
    assert.ok(q.decal && !q.solid && q.p.flat().every(Number.isFinite));
    assert.ok(Number.isFinite(Math.hypot(...q.n)) && Math.hypot(...q.n) > 0);
    for (const [u,v] of q.uv) assert.ok(u>=104 && u<=136 && v>=8 && v<=40);
  }
  return added;
}

function beach(id) {
  const quads = [], left = id === 26 ? 11 : 9;
  for (let i=0; i<3; i++) for (let j=0; j<2; j++) for (const s of [-1,1])
    quads.push(source([2*(left+i)+1,2.8125-2*j,117+s*.05],[0,0,s],false));
  const grid = {
    tile(x,y,z) {
      if (z===2 && x>=left && x<left+3 && y>=57 && y<=58) return 808+x-left+8*(y-57);
      if (id===201 && z===0 && x===15 && y>=57 && y<=65 && y!==62) return 1556;
      return 0;
    },
    anyPassable(x,y) { return y===38 && x>=7 || x===15 && y>=57; },
  };
  return {grid,quads,left};
}

for (const id of [26,201]) test(`${id} keeps the dive, loot and the pier jump line free`, () => {
  const {grid,quads,left} = beach(id);
  const floor = source([2*left+1,0,117]);
  const out = coast(id,grid,[floor,...quads],picture,prepare);
  assert.deepEqual(out.filter(q => !q.detail),[floor]);
  const points = details(out).flatMap(q=>q.p);
  const hull = points.filter(p=>p[2]>100 && p[0]<28);
  assert.ok(hull.some(([x,y,z])=>z<115 && y>.8) && hull.some(([x,y,z])=>z>117 && y>.8));
  for (const [x,y,z] of points) {
    assert.ok(z<76 || z>78 || x<12, 'dive and approach');
    if (id===26 && Math.abs(x-25)<.6 && Math.abs(z-115)<.5) assert.ok(y<.3, 'e18');
    if (id===201 && z>=114 && z<=132) assert.ok(x<30 || x>32, 'pier');
  }
  assert.ok(points.some(([x,y,z])=>x<14 && z<76 && y>2));
  assert.ok(points.some(([x,y,z])=>x<14 && z>78 && y>1));
});

test('missing boat face or a changed passage keeps the original art', () => {
  const {grid,quads} = beach(26);
  const partial = quads.slice(1);
  assert.deepEqual(coast(26,grid,[...partial],picture,prepare),partial);
  assert.deepEqual(coast(26,{...grid,anyPassable:()=>true},[...quads],picture,prepare),quads);
});

function floor(x,y,z) {
  return {...source([x,y,z]),p:[[x-1,y,z-1],[x-1,y,z+1],[x+1,y,z+1],[x+1,y,z-1]]};
}

function river(id) {
  const jump = id===108;
  const grid = {
    w:jump ? 60 : 100, h:jump ? 45 : 70,
    tile(x,z,layer) {
      if (!layer) return !jump && z===50 ? 6562 : 1544;
      if (layer===2) {
        if (jump && z>=32 && z<=34 && x<=36) return x===8 && z===32 ? 876 : 875;
        if (!jump && x===15 && z===50) return 869;
        if (!jump && x===30 && z===23) return 84;
        if (!jump && x===30 && z===25) return 100;
      }
      return 0;
    },
    anyPassable(x,z) {
      return jump ? x>=40 && x<=42 && z<=28 || this.tile(x,z,2)===875 :
        x===16 && z>=50 && z<65 || x===30 && z===24;
    },
  };
  return grid;
}

test('108 preserves invisible barriers for riverEdges without filling holes, moving the deck or fencing in the jump', () => {
  const grid=river(108);
  const deck=floor(81,0,29), water=floor(1,12,1), hole=floor(17,12,65);
  const out=coast(108,grid,[water,deck,hole],picture,prepare);
  assert.ok(out.includes(deck));
  assert.deepEqual(out.filter(q=>q.solid && q!==deck).map(q=>q.c),[[1,12,1],[17,12,65]]);
  const art=details(out);
  assert.ok(art.some(q=>q.c[0]>16 && q.c[0]<18 && q.c[2]>64 && q.c[2]<66 && q.c[1]>.1));
  assert.ok(art.some(q=>q.c[0]>86 && q.c[2]<22 && q.c[1]>1));
  for (const q of art) {
    if (q.p.every(p=>p[1]<.1)) continue;
    const min=k=>Math.min(...q.p.map(p=>p[k])), max=k=>Math.max(...q.p.map(p=>p[k]));
    assert.ok(max(0)<80 || min(0)>92 || max(2)<25 || min(2)>30, 'e14');
    assert.ok(max(0)<80 || min(0)>86 || min(2)>56, 'long bridge');
  }
});

test('31 shortens only the stone approach and keeps the lantern gap open', () => {
  const deck=floor(33,-2.4,109), wall=floor(31,4,101), water=floor(1,12,1);
  const front=source([61,1,48],[0,0,1]), lamp=floor(61,12,47), post=floor(61,4,51);
  const out=coast(31,river(31),[deck,wall,water,front,lamp,post],picture,prepare);
  assert.ok(out.includes(deck));
  const top=out.find(q=>q.solid && q.c[0]===31);
  assert.ok(top.c[1]>1 && top.c[1]<1.4);
  const art=details(out);
  assert.ok(art.some(q=>q.c[0]>60 && q.c[0]<62 && q.c[2]>50 && q.c[1]>4));
  for (const q of art) {
    assert.ok(q.c[2]>=0);
    if (q.c[0]>60 && q.c[0]<62 && q.c[2]>48 && q.c[2]<50)
      assert.ok(q.c[1]>2.45 || q.c[1]<.1);
  }
});

test('107 leaves raised passable tops intact, no low branches in the lane or beyond the map', () => {
  const grid={
    w:60,h:45,tile:(x,z,l)=>l===2 ? 642 : l===0 ? 5936 : 0,
    anyPassable:(x,z)=>z===29 || x===24 && z===27,
  };
  const raised=floor(49,8,55), lane=floor(55,0,59);
  const quads=[raised,lane,floor(55,8,31),floor(57,8,31),source([54,3,31],[-1,0,0]),
    floor(53,8,57),floor(55,8,61),floor(45,8,89)];
  const out=coast(107,grid,quads,picture,prepare);
  assert.ok(out.includes(raised) && out.includes(lane));
  const art=details(out);
  assert.ok(art.some(q=>q.c[1]>10));
  for (const q of art) {
    assert.ok(q.c[2]<90 && q.c[2]>=0);
    if (Math.max(...q.p.map(p=>p[2]))>58.11 && Math.min(...q.p.map(p=>p[2]))<59.89)
      assert.ok(q.p.every(p=>p[1]>=2.45) || q.p.every(p=>p[1]<=.23));
  }
});

test('109 and 180 share roots and the approach to the encounter, only 109 has foliage', () => {
  const grid={
    w:30,h:70,
    tile(x,z,l) {
      if (!l && x===5 && z===13) return 3718;
      if (l===2 && x>=12 && x<20 && z>=2 && z<=12) return 256+8*(z-2)+x-12;
      return 0;
    },
    anyPassable(x,z) { return x>=14 && x<=16 && z>=13; },
  };
  const leaves=[109,180].map(id=>{
    const deck=source([27.98,1,97],[1,0,0],false), trench=floor(11,4,27), road=floor(31,0,47);
    const tree=[3,5,11,13,15].map(h=>source([31,h,25.98],[0,0,1],false));
    const out=coast(id,grid,[deck,trench,road,...tree],picture,prepare);
    assert.ok(out.includes(road) && !out.includes(trench) && tree.every(t=>!out.includes(t)));
    assert.ok(out.some(q=>q.solid && q.c[1]<-.9));
    const art=details(out);
    const roots=art.filter(q=>q.c[2]<26 && q.c[0]>20 && q.c[1]<2.45);
    assert.ok(roots.length);
    assert.ok(roots.flatMap(q=>q.p).every(([x,y,z])=>x>=28 && x<=34 && z>=22 && z<=26));
    assert.ok(art.flatMap(q=>q.p).every(([x,y,z])=>x<28 || x>34 || z<26 || y>=2.45));
    return art.filter(q=>q.c[1]>=9).length;
  });
  assert.ok(leaves[0]>leaves[1]+100);
});

test('13 crosses the open causeway to the hatch, leaving the attack along x=33 free', () => {
  const tiles = new Map([['21,27',8],['24,26',885],['19,19',6]]);
  const grid={
    tile(x,z,l) { return l===2 ? tiles.get(x+','+z) || 0 : !l && x===19 && z===19 ? 3584 : 0; },
    anyPassable:(x,z)=>z===26 && x>=22 && x<=28 || x===21 && z===27,
  };
  const hatch=floor(43,0,55), board=floor(49,0,53), mast=floor(39,12,39), falseWall=floor(67,8,65);
  const fragments=[[35,1,51.98],[47,11,43.98],[45,7,25.98],[3,67,67.98],[77.01,1,23.98]]
    .map(c=>source(c,[0,0,1],false));
  const barrel=source([41,.813,53],[0,0,1],false);
  const input=[hatch,board,mast,falseWall,barrel,...fragments,floor(45,0,43),floor(33,0,57),floor(31,0,47)];
  assert.deepEqual(coast(13,grid,input.filter(q=>q!==hatch),picture,prepare),input.filter(q=>q!==hatch));
  const out=coast(13,grid,input,picture,prepare);
  for (const q of [hatch,board,barrel]) assert.ok(out.includes(q));
  for (const q of [falseWall,mast,...fragments.slice(0,4)]) assert.ok(!out.includes(q));
  const art=details(out);
  const sails=art.filter(q=>q.both && q.c[1]>5);
  assert.ok(sails.some(q=>q.c[1]>22 && q.c[0]<30));
  assert.ok(sails.some(q=>q.c[1]<15 && q.c[0]>48));
  for (const q of art) {
    const min=k=>Math.min(...q.p.map(p=>p[k])), max=k=>Math.max(...q.p.map(p=>p[k]));
    if (max(1)<.23 || min(1)>2.45) continue;
    assert.ok(max(0)<=44 || min(0)>=58 || max(2)<=52 || min(2)>=54, 'boarding');
    assert.ok(max(0)<=42 || min(0)>=44 || max(2)<=54 || min(2)>=56, 'hatch');
    assert.ok(max(0)<=66 || min(0)>=68 || max(2)<=50, 'e13');
  }
});

function wreck() {
  const tiles=new Map([['9,27',886],['39,27',888],['60,40',416]]);
  const grid={
    w:70,h:50,tile:(x,z,l)=>l===2 ? tiles.get(x+','+z) || 0 : 0,
    anyPassable(x,z) {
      return (x===9 || x===10 || x===39 || x===40) && z===27 || x===61 && z>=39;
    },
  };
  const walk=[floor(19,0,55),floor(79,0,55),floor(123,0,79)];
  const walls=[floor(17,6,55),floor(77,6,55),source([123,7,81.98],[0,0,1],false)];
  const paint=[[19,0,87],[15,4,53],[93,6,49],[75,6,53],[25,12,49],[29,12,49],[11,12,51]]
    .map(p=>floor(...p));
  return {grid,walk,walls,input:[...walk,...walls,...paint]};
}

test('11 opens both gangways and keeps the lift, attack and transfer lanes clear', () => {
  const {grid,walk,walls,input}=wreck();
  const out=coast(11,grid,input,picture,prepare);
  for (const q of walk) assert.ok(out.includes(q));
  for (const q of walls) assert.ok(!out.includes(q));
  const art=details(out);
  assert.ok(art.some(q=>q.c[0]<14 && q.c[1]>10));
  assert.ok(art.some(q=>q.c[0]===123 && q.c[1]>5));
  for (const q of art) {
    const min=k=>Math.min(...q.p.map(p=>p[k])), max=k=>Math.max(...q.p.map(p=>p[k]));
    if (max(1)<.23 || min(1)>2.45) continue;
    assert.ok(max(0)<=122 || min(0)>=124 || max(2)<=78.11 || min(2)>=82, 'lift');
    assert.ok(max(0)<=18 || min(0)>=22 || max(2)<=38 || min(2)>=86, 'long bridge');
    assert.ok(max(0)<=78 || min(0)>=82 || max(2)<=42 || min(2)>=64, 'e32–37');
    assert.ok(max(0)<=90 || min(0)>=124 || max(2)<=56 || min(2)>=58, 'e18');
  }
});

test('11 supplies a deck just under the two open ladders when their tops are absent', () => {
  const {grid,input}=wreck();
  const ladders=[[6,42],[51,31]];
  const cells=new Map();
  for (const [x,z] of ladders) {
    cells.set(x+','+z,[0,0,673]);
    cells.set(x+','+(z+1),[1556,0,681]);
    input.push(source([2*x+1,2,2*z+1],[0,-1,0]),floor(2*x+1,0,2*z+3));
  }
  const stairs={
    ...grid,
    region:()=>0,
    tile:(x,z,l)=>cells.get(x+','+z)?.[l] ?? grid.tile(x,z,l),
    anyPassable:(x,z)=>cells.has(x+','+z) || grid.anyPassable(x,z),
  };
  const repaired=()=>coast(11,stairs,input,picture,prepare).filter(q=>q.solid && q.n[1]===1 &&
    ladders.some(([x,z])=>q.c[0]===2*x+1 && q.c[2]===2*z+1));
  const tops=repaired();
  assert.equal(tops.length,2);
  for (const [i,[x,z]] of ladders.entries()) {
    assert.deepEqual(tops[i].p,floor(2*x+1,0,2*z+1).p);
  }
  input.push(tops[0]);
  cells.set('51,32',[1556,0,0]);
  assert.deepEqual(repaired(),[tops[0]]);
  input.pop();
  cells.set('6,42',[0,0,672]);
  assert.deepEqual(repaired(),[]);
});

for (const id of [14,15]) test(`${id} retains hatch and stair tops, leaves clearance through the hold`, () => {
  const lower=id===15;
  const tiles=new Map(lower ? [['16,10',608],['18,20',454]] : [['14,29',303],['39,22',436]]);
  const grid={
    w:lower ? 36 : 76,
    tile:(x,z,l)=>l===2 ? tiles.get(x+','+z) || 0 : 0,
    anyPassable:(x,z)=>lower ? x===20 || x===15 && z===30 : x===38 || x===40 && z===28,
  };
  const landing=lower ? floor(33,0,21) : floor(29,0,59);
  const stair=source([landing.c[0]+1,.6,landing.c[2]],[1,0,0]);
  const aisle=lower ? floor(41,0,29) : floor(77,0,49);
  const hatch=lower ? floor(31,0,61) : floor(81,0,57);
  const block=lower ? floor(37,12,41) : floor(69,12,43);
  const paint=(lower ? [[37,12,33],[35,12,35]] :
    [[23,0,45],[17,12,47],[73,6,49],[79,8,45],[81,8,45],[119,4,55],[121,4,55]]).map(p=>floor(...p));
  const input=[aisle,hatch,landing,stair,block,...paint];
  if (!lower) {
    const recesses=[[35,16,259],[41,16,361],[66,16,361],[60,21,259],[43,23,406]];
    for (const [x,z,id] of recesses) {
      input.push(source([2*x+1,2,2*z+1],[0,-1,0]),floor(2*x+1,0,2*z+3));
      tiles.set(x+','+z,id);
      tiles.set(x+','+(z+1),id+8);
    }
    const cabin={...grid,region:()=>0,anyPassable:(x,z)=>tiles.has(x+','+z) || grid.anyPassable(x,z)};
    const patched=region=>coast(14,{...cabin,region},input,picture,prepare).filter(q=>q.solid && q.n[1]===1 &&
      recesses.some(([x,z])=>q.c[0]===2*x+1 && q.c[2]===2*z+1));
    assert.deepEqual(patched(()=>0).map(q=>q.c),recesses.map(([x,z])=>[2*x+1,0,2*z+1]));
    assert.deepEqual(patched(()=>1),[]);
  }
  assert.equal(coast(id,{...grid,tile:()=>0},input,picture,prepare),input);
  const out=coast(id,grid,input,picture,prepare);
  for (const q of [landing,aisle,hatch]) assert.ok(out.includes(q));
  assert.ok(!out.includes(stair) && !out.includes(block));
  const art=details(out);
  assert.ok(art.some(q=>q.n[1]===-1 && q.c[1]===5.78));
  if (lower) assert.ok(art.some(q=>q.c[0]>34 && q.c[0]<38 && q.c[1]>6));
  else assert.ok(art.some(q=>q.c[0]>78 && q.c[2]>45 && q.c[2]<50 && q.c[1]>1.8 && q.c[1]<2.2));
  for (const q of art) {
    const min=k=>Math.min(...q.p.map(p=>p[k])), max=k=>Math.max(...q.p.map(p=>p[k]));
    if (max(1)<.23 || min(1)>2.45) continue;
    for (const {c:[x,,z]} of [landing,hatch])
      assert.ok(max(0)<=x-1 || min(0)>=x+1 || max(2)<=z-1 || min(2)>=z+1, 'transfer');
    const x=lower ? 41 : 77;
    assert.ok(max(0)<=x-1 || min(0)>=x+1 || max(2)<=36 || min(2)>=52, 'aisle');
  }
});

test('139 gives the wreck a curved hull and retains the trigger and the e31 rock', () => {
  const tiles=new Map([['72,4',357],['72,5',365],['66,4',7],['73,3',350],['71,0',324],['53,19',725]]);
  const grid={
    w:75,h:135,
    tile:(x,z,l)=>l===2 ? tiles.get(x+','+z) || 0 : l===1 ? (x<67 ? 3392 : 3440) : 2864,
    anyPassable:(x,z)=>x===72 && (z===4 || z===5),
  };
  const entry=floor(145,0,11), trigger=floor(145,0,9), tentacle=floor(147,12,25);
  const ceiling=source([145,2,9],[0,-1,0]), panel=source([145,1,10],[0,0,1],false);
  const hull=floor(147,10,7), hole=floor(107,4,39), plant=floor(133,10,9);
  const paint=[[143,10,1],[145,8,5],[117,12,7],[113,12,15],[133,10,1]].map(p=>floor(...p));
  const input=[entry,trigger,tentacle,ceiling,panel,hull,hole,plant,...paint];
  assert.equal(coast(139,{...grid,tile:()=>0},input,picture,prepare),input);
  const out=coast(139,grid,input,picture,prepare);
  for (const q of [entry,trigger,ceiling,tentacle]) assert.ok(out.includes(q));
  for (const q of [panel,hull,hole,plant]) assert.ok(!out.includes(q));
  const art=details(out);
  assert.ok(art.some(q=>q.both && q.c[2]<16 && q.c[0]>139 && q.c[1]>10));
  for (const q of art) {
    const min=k=>Math.min(...q.p.map(p=>p[k])), max=k=>Math.max(...q.p.map(p=>p[k]));
    if (max(1)<.23 || min(1)>2.45) continue;
    assert.ok(max(0)<=144.1 || min(0)>=145.9 || max(2)<=8.1 || min(2)>=12, 'return');
    assert.ok(max(0)<=140 || min(0)>=142 || max(2)<=14 || min(2)>=16, 'e6');
  }
});

test('28 shapes the pearl shells and keeps both ends of the sandy lane open', () => {
  const tiles=new Map([['22,12',607],['12,13',574],['7,12',165],['23,18',545],['14,17',173]]);
  const grid={tile:(x,z,l)=>l===2 ? tiles.get(x+','+z) || 0 : 0,anyPassable:(x,z)=>z===14 || z===15};
  const art=[[19,1,27.98],[25,3,27.98],[27,3,27.98],[27,1,27.98],[45,2.75,25],
    [47,2.875,37],[37,1,21.98],[29,1,35]].map(p=>source(p,[0,0,1],false));
  const lane=[floor(45,0,27),floor(1,0,29),source([9,3,24],[0,0,1]),source([15,1,25],[0,0,1],false)];
  const input=[...art,...lane];
  const out=coast(28,grid,input,picture,prepare);
  for (const q of lane) assert.ok(out.includes(q));
  assert.ok(art.every(q=>!out.includes(q)));
  for (const q of details(out)) {
    const min=k=>Math.min(...q.p.map(p=>p[k])), max=k=>Math.max(...q.p.map(p=>p[k]));
    if (max(1)<.23 || min(1)>2.45) continue;
    assert.ok(max(2)<=28 || min(2)>=32, 'middle lane');
    assert.ok(min(0)>=2 || max(2)<=26 || min(2)>=34, 'e76–79');
    assert.ok(max(0)<=44 || min(0)>=46 || max(2)<=26 || min(2)>=28, 'e5');
    assert.ok(max(0)<=24 || min(0)>=26 || max(2)<=26 || min(2)>=28, 'e83');
  }
});

test('32 frames the door without sealing the quay, aisle or market counters', () => {
  const tiles=new Map([['17,3',303],['8,18',1017],['28,18',892],['4,12',642],['3,12',643]]);
  for (const [x,z,id] of [[11,12,936],[17,13,938]]) for (const i of [0,1]) for (const j of [0,1])
    tiles.set((x+i)+','+(z-j),id+i-8*j);
  const grid={
    w:35,h:35,
    tile:(x,z,l)=>l===2 ? tiles.get(x+','+z) || 0 : l===0 && x===18 && z===26 ? 1599 : 0,
    anyPassable:(x,z)=>z>=24 && z<27 && x===18 || x===17 && z>=3 && z<12,
  };
  const walk=[floor(37,0,53),floor(35,0,7),floor(35,0,9),floor(41,0,23)];
  const pine=floor(9,12,25), fir=source([23,2.4375,25],[0,0,1],false);
  const candle=source([35,2.4375,27],[0,0,1],false), water=source([35,.5,54],[0,0,1]);
  const eaves=source([52.02,7,37],[-1,0,0],false), vendor=source([57,3,37.98],[0,0,1],false);
  const paint=[floor(7,12,25),floor(33,0,11),floor(35,4,1),source([27,3,8],[0,0,1]),
    source([21,1,47.98],[0,0,1],false),source([43,1,33],[0,0,1],false)];
  const input=[...walk,pine,fir,candle,water,eaves,vendor,...paint];
  assert.equal(coast(32,{...grid,tile:()=>0},input,picture,prepare),input);
  const out=coast(32,grid,input,picture,prepare);
  for (const q of [...walk,water,vendor]) assert.ok(out.includes(q));
  for (const q of [pine,fir,candle,eaves]) assert.ok(!out.includes(q));
  const art=details(out);
  assert.ok(art.some(q=>q.lit && q.c[2]>30));
  assert.ok(!art.some(q=>q.c[2]>54 && q.decal && q.lampGain && q.c[1]<0),
    'static water must not cover the animated river');
  for (const q of art) {
    const min=k=>Math.min(...q.p.map(p=>p[k])), max=k=>Math.max(...q.p.map(p=>p[k]));
    if (max(1)<.23 || min(1)>2.45) continue;
    assert.ok(max(0)<=34 || min(0)>=36 || max(2)<=6 || min(2)>=24, 'e10');
    assert.ok(max(0)<=36 || min(0)>=38 || max(2)<=48 || min(2)>=56, 'e6');
    assert.ok(max(0)<=40 || min(0)>=42 || max(2)<=22 || min(2)>=24, 'e8');
    assert.ok(max(0)<=22 || min(0)>=24 || max(2)<=46 || min(2)>=48, 'e11');
    assert.ok(max(0)<=14 || min(0)>=60 || max(2)<=38.1 || min(2)>=40, 'vendor aisle');
  }
});
