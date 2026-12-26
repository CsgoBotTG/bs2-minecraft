import test from 'node:test';
import assert from 'node:assert/strict';
import { riverBoat, riverEdges } from '../lib/water.mjs';

function boat(sail, id=31) {
  const M = {grid:{map:{__id:id},w:100,tile:()=>0}, empty:new Uint8Array(7000), parKind:'water', OPEN_LEVEL:id === 31 ? -4.45 : -.45};
  const f = {ev:{id:sail ? 51 : 3,x:30,y:38}, ax:96,ay:32, g:{character_name:sail ? '!$_boat2' : '!$_boat'},
    info:sail ? {fw:132,fh:192} : {fw:64,fh:48}};
  M.empty[3830]=1;
  return {M,f};
}

test('river boat geometry uses its own frame, leaves the course open and follows the VR water level', () => {
  for (const id of [31,32,107,304]) for (const sail of [false,true]) {
    const {M,f}=boat(sail,id);
    const out=[];
    assert.ok(riverBoat(M,f,out));
    assert.ok(out.length>20 && out.length<110);
    const all=out.flatMap(q=>q.p);
    const low=Math.min(...all.map(p=>p[1]));
    assert.ok(low<2*M.OPEN_LEVEL && low>2*M.OPEN_LEVEL-.1);
    assert.ok(all.every(([x,y,z])=>Math.abs(x-61)<5 && Math.abs(z-77)<(id===31 && !sail ? 7 : 5) && y<2*M.OPEN_LEVEL+12));
    for (const q of out) {
      assert.ok(q.detail && !q.solid && q.both && q.atlas===2);
      assert.ok(Math.hypot(...q.n)>1e-4);
      for (const [u,v] of q.uv) assert.ok(u>=f.ax && u<=f.ax+f.info.fw && v>=f.ay && v<=f.ay+f.info.fh);
    }
  }
});

test('same graphic on a bank, from a different sheet or outside the river retains its normal placement', () => {
  for (const change of [(m)=>m.empty.fill(0),(m)=>m.grid.map.__id=11,(m)=>m.parKind='sky',
      (_,f)=>f.info.fw=96,(_,f)=>f.g.character_name='!Other3']) {
    const {M,f}=boat(false);
    change(M,f);
    const out=[];
    assert.equal(riverBoat(M,f,out),false);
    assert.deepEqual(out,[]);
  }
});

test('transparent A5 restores a deck edge without changing arrivals, solids or neighbouring art', () => {
  const hidden = -2147483648;
  const cells = [[1544,0,0],[1544,0,867],[1544,0,875],[1544,0,883],[1544,0,650],[0,0,0]];
  const tops = [hidden,hidden,-1,1,hidden,hidden];
  for (const id of [31,108,107,109]) {
    const grid = {w:1,map:{__id:id},tile:(x,z,layer)=>cells[z][layer]};
    const M = {grid, parKind:'water', OPEN_LEVEL:id === 31 ? -4.45 : -.45};
    const uv = [[0,0],[0,16],[16,16],[16,0]];
    const faces = cells.map((_,z)=>({x:0,z:z*2,y:z===2 ? -1 : 11,d:1,layers:[{uv,atlas:0}]}));
    faces.push({x:1,z:2,y:3,d:3,layers:[]});
    const old = faces.slice(), free = [];
    riverEdges(M,faces,free,tops,[]);
    if (id===31 || id===108) {
      assert.deepEqual(faces,old.slice(2,6));
      assert.ok(free.length>=3);
      for (const q of free) {
        assert.deepEqual(q.o,[0,-1,4]);
        for (const [u,v] of q.uv) assert.ok(u>=1 && u<=7 && v>=0 && v<=16);
        assert.ok(q.both && !q.solid && q.p.length===4);
        for (const [,y] of q.p) assert.ok(y-1>=2*M.OPEN_LEVEL && y-1<=1.23);
      }
    } else {
      assert.deepEqual(faces,old);
      assert.equal(free.length,0);
    }
    assert.deepEqual(tops,[hidden,hidden,-1,1,hidden,hidden]);
  }
});

test('one hidden sail is anchored to the existing shell, never duplicated or lifted to the wall top', () => {
  const grid = {w:1,map:{__id:31},tile:(x,z,layer)=>layer===0?1544:0};
  const M = {grid,parKind:'water',OPEN_LEVEL:-4.45};
  const uv = [[0,0],[0,16],[16,16],[16,0]];
  const sail = {hull:true,c:[.5,-8.5,.5],p:[[0,-8,.5],[0,-9,.5],[1,-9,.5],[1,-8,.5]],uv,n:[0,0,1],atlas:2};
  for (const visible of [true,false]) {
    const free = visible ? [{uv}] : [];
    riverEdges(M,[{x:0,z:0,y:11,d:1}],free,[-2147483648],[sail]);
    assert.equal(free.length,1);
    if (!visible) {
      const q = free[0];
      assert.deepEqual(q.o,[0,11,0]);
      assert.deepEqual(q.p.map(p=>p.map((v,k)=>v+q.o[k])),sail.p);
    }
  }
});

test('both halves of the high bridge lip take wood from the inner half of their own tile', () => {
  for (const west of [true,false]) {
    const grid = {w:3,map:{__id:108},tile:(x,z,layer)=>
      x===1 ? (layer===2 ? (west ? 869 : 871) : 0) : (layer===0 ? 1544 : 0)};
    const M = {grid,parKind:'water',OPEN_LEVEL:-.45};
    const faces = [0,1].map(z=>{
      const u = 41+16*z;
      return {x:west?3:2,y:0,z,d:west?5:4,layers:[{atlas:0,uv:[[u,0],[u,16],[u+16,16],[u+16,0]]}]};
    });
    riverEdges(M,faces,[],[-2147483648,0,-2147483648],[]);
    assert.equal(faces.length,2);
    assert.deepEqual(faces[0].layers[0].uv,faces[1].layers[0].uv);
    assert.equal(faces[0].layers[0].uv[0][0],west?57:41);
  }
});
