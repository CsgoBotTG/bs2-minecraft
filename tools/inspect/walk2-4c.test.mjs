import test from 'node:test';
import assert from 'node:assert/strict';
import { facadeMaterials, repeatFloor, reserveGable } from '../lib/workshop.mjs';

function floor(width, height, w, h, repeat=true) {
  const quads = [], draws = [];
  const canvas = repeatFloor({width,height}, {w,h}, quads, repeat, (width,height) => ({
    width, height, getContext: () => ({drawImage: (_,x,y) => draws.push([x,y])}),
  }));
  return { quads, draws, canvas };
}

test('295: the 200×150 floor wraps in both axes without creating new support', () => {
  const {quads,draws,canvas} = floor(200,150,70,35);
  assert.deepEqual(draws,[[0,0],[200,0],[0,150],[200,150]]);
  assert.equal(quads.length,2450);
  assert.equal(quads.filter(q => q.backing && q.detail).length,742);
  const seam = quads[44+16*70];
  assert.deepEqual(seam.uv,[[8,142],[8,174],[40,174],[40,142]]);
  assert.ok(seam.detail && seam.backing);
  assert.equal(quads[44+15*70].detail,false);
  for (const q of quads) for (const [u,v] of q.uv) assert.ok(u<=canvas.width && v<=canvas.height);
});

test('scorched floor wraps, aligned floors and authored wall crops retain their layout', () => {
  assert.equal(floor(50,50,20,25).quads.filter(q => q.backing).length,420);
  assert.deepEqual(floor(128,128,45,60).draws,[[0,0]]);
  const backdrop = floor(816,624,26,22,false);
  assert.ok(backdrop.quads.length<26*22);
  assert.ok(backdrop.quads.every(q => !q.detail));
  assert.deepEqual(backdrop.draws,[[0,0]]);
});

function house(base=261, rows=[285,277,269,261,325,317]) {
  const sheets = {4:'TileA5_interior',6:'City_TileC',7:'City_TileD'};
  const tiles = Array.from({length:4}, (_,r) => [base+r*8,base+r*8+1]);
  tiles.push(...rows.toReversed().map(t => [t,t+1]));
  const grid = {
    tileset:{tileset_names:sheets}, w:2, h:tiles.length,
    anyPassable: (x,z) => z===-1,
    tile:(x,z,l) => [1581,0,tiles[z]?.[x]][l],
  };
  const strip = rows.map((_,j) => ({x:0,y:tiles.length-1-j,ext:false}));
  const stripOf = new Array(grid.w*grid.h).fill(strip);
  const index = new Map(), cols = 8;
  const uv = id => {
    const key = 'O1581,'+id+'|0';
    if (!index.has(key)) index.set(key,index.size);
    const i = index.get(key), u = i%cols*48+8, v = Math.floor(i/cols)*48+8;
    return [[u,v],[u,v+32],[u+32,v+32],[u+32,v]];
  };
  const quads = rows.map((id,r) => ({
    c:[1,r*2+1,0], n:[0,0,-1], solid:true, ss:4, tt:4, atlas:0, uv:uv(id)
  }));
  for (let r=0; r<=8; r++) uv(base+r*8);
  if (base===654) uv(685);
  const M = {grid,stripOf,solidBase:[0],staticAtlas:{index,cols}};
  return {M,quads,tiles,uv,run:() => facadeMaterials(M,quads,48,8)};
}

test('restore only the intact wall below the local eave, using current atlas slots and winding', () => {
  for (const [base,rows,want] of [
    [261,[285,277,269,261,325,317],[325,317,309,301,293,285]],
    [654,[403,395,715,707,699,691],[685,686,678,670,662,654]],
    [642,[666,658,650,642],[682,674,666,658]],
  ]) {
    const s = house(base,rows);
    assert.equal(s.run(),rows.length);
    assert.deepEqual(s.quads.map(q=>q.uv),want.map(id=>s.uv(id).reverse()));
    assert.equal(s.run(),0);
  }
});

test('leave other sheets, repaints, mixed corners, canopies and paired or incomplete walls alone', () => {
  for (const alter of [
    s => s.M.grid.tileset.tileset_names[6]='Rural_TileC',
    s => s.tiles[2][1]=0,
    s => { s.tiles[7][0]=900; s.quads[2].uv=s.uv(900); },
    s => s.M.stripOf[0][5].ext=true,
    s => s.M.grid.anyPassable=()=>false,
    s => s.quads[0].uv.reverse(),
    s => s.quads[1].uv=s.uv(7136),
    s => s.quads[1].detail=true,
    s => s.quads[2].n=[0,1,0],
    s => s.quads[2].n=[0,0,1],
    s => s.quads[1].ss=1,
    s => s.quads.pop(),
    s => s.M.staticAtlas.index.delete('O1581,301|0'),
  ]) {
    const s=house();
    alter(s);
    const before=structuredClone(s.quads);
    assert.equal(s.run(),0);
    assert.deepEqual(s.quads,before);
  }
});

test('the clipped gable requests only its missing timber, with a closed foundation', () => {
  const s = house(524,[276,268,260,290,282,274]);
  const calls = [];
  s.M.requestComposite = (ids, shadow, opaque) => calls.push([ids, shadow, opaque]);
  reserveGable(s.M);
  assert.deepEqual(calls, [548,549,550,551,556,557,558,559].map(t=>[[1581,t],0,true]));
  s.uv(322);
  assert.equal(s.run(),6);
  assert.deepEqual(s.quads.map(q=>q.uv),[322,556,548,540,532,524].map(id=>s.uv(id).reverse()));
  calls.length=0;
  s.M.grid.tileset.tileset_names[7]='Rural_TileD';
  reserveGable(s.M);
  assert.deepEqual(calls,[]);
});

test('east return keeps the original UV winding', () => {
  const s=house();
  for (const q of s.quads) {
    q.n=[1,0,0];
    q.c=[2,q.c[1],1];
  }
  s.M.grid.anyPassable=(x,z)=>x===1 && z===0;
  assert.equal(s.run(),6);
  assert.deepEqual(s.quads[0].uv,s.uv(325));
});

test('a turret keeps its original jamb unless its adjoining column has both clear fillers', () => {
  const s=house(654,[714,706,698,690,682,674]);
  assert.equal(s.run(),0);
  s.tiles[9][1]=403;
  s.tiles[8][1]=395;
  s.M.stripOf[1]=s.M.stripOf[0].map(c=>({...c,x:1}));
  assert.equal(s.run(),6);
  assert.deepEqual(s.quads[0].uv,s.uv(685).reverse());
});

test('403: integer UVs at a rounded seam must not become new solid ground', () => {
  const {quads,canvas}=floor(96,96,100,16);
  assert.deepEqual([canvas.width,canvas.height],[96,96]);
  assert.equal(quads.filter(q=>q.detail).length,200);
  for (const q of quads) {
    const z=q.p[0][2]/2;
    assert.equal(q.detail,z===0 || z===3);
    if (q.detail) assert.deepEqual(q.uv.map(p=>p[1]),[64,96,96,64]);
  }
});
