import { test } from 'node:test';
import assert from 'node:assert/strict';
import { finishArt } from '../lib/art/index.mjs';

const grid={
  w:23, h:25, map:{tileset_id:51},
  tile:x=>x===10 ? 1639 : 1647,
  anyPassable:x=>x===10,
};
const prepare=q=>({...q,c:[0,1,2].map(axis=>q.p.reduce((s,p)=>s+p[axis]/4,0))});
function source() {
  const quads=[];
  function face(p,n) { quads.push(prepare({solid:true,atlas:0,p,n})); }
  for (let z=0;z<50;z+=2) {
    for (let x=14;x<=26;x+=2) {
      const y=x===20 ? 0 : 12;
      face([[x,y,z],[x,y,z+2],[x+2,y,z+2],[x+2,y,z]],[0,1,0]);
    }
    for (const x of [20,22]) for (let y=0;y<12;y+=2) {
      const p=[[x,y,z],[x,y+2,z],[x,y+2,z+2],[x,y,z+2]];
      face(x===20 ? p : p.reverse(),[21-x,0,0]);
    }
  }
  return quads;
}

test('175 keeps e6 unavoidable, a full retreat bay and closed returns on both shoulders',()=>{
  const base=source(), scene=finishArt(175,grid,base,null,prepare);
  const surfaces=new Set(scene.map(q=>q.c.join()));
  assert.equal(surfaces.size,scene.length);
  for (let z=1;z<50;z+=2) {
    const radius=z>=3 && z<=13 ? 5 : z>=17 && z<=23 ? 3 : 1;
    for (let x=15;x<=27;x+=2)
      assert.ok(surfaces.has([x,Math.abs(x-21)<radius ? 0 : 12,z].join()));
    for (const s of [-1,1]) for (let y=1;y<12;y+=2)
      assert.ok(surfaces.has([21+radius*s,y,z].join()));
  }
  for (const [z,r] of [[2,5],[14,5],[16,3],[24,3]]) for (const s of [-1,1])
    for (let i=2;i<r;i+=2) for (let y=1;y<12;y+=2)
      assert.ok(surfaces.has([21+i*s,y,z].join()));
});

test('175 leaves other tilesets, incomplete walls and modified floors intact',()=>{
  const base=source();
  for (const g of [{...grid,map:{tileset_id:1}},{...grid,anyPassable:(x,y)=>x===10 || y===11}])
    assert.equal(finishArt(175,g,base,null,prepare),base);
  const missing=base.filter(q=>q.c.join()!=='20,11,23');
  assert.equal(finishArt(175,grid,missing,null,prepare),missing);
});

test('175 preview with a real map id cannot widen an unpaired mesh',()=>{
  const base=source();
  const preview={...grid,map:{...grid.map,__id:175}};
  assert.equal(finishArt(175,preview,base,null,prepare),base);
});

test('175 opens exactly the paired bays and rolls nothing forward on a late mismatch',()=>{
  const base=source(), real={...grid,map:{...grid.map,__id:175}};
  const layout={
    format:1,mapId:175,width:23,height:25,tileset:{id:51},
    events:[{id:6,x:10,y:7,pages:4}],
    cells:Array.from({length:575},(_,i)=>{
      const x=i%23,y=Math.floor(i/23);
      return {x,y,tiles:[0,1,2].map(n=>grid.tile(x,y,n)),pass:x===10,pit:false,floor:0,kind:'mass',top:6};
    })
  };
  const broken=structuredClone(layout);
  broken.cells[11+23*11].pit=true;
  const before=structuredClone(broken);
  assert.equal(finishArt(175,real,base,null,prepare,broken),base);
  assert.deepEqual(broken,before);
  assert.notEqual(finishArt(175,real,base,null,prepare,layout),base);
  for (const {x,y,pass} of layout.cells) {
    const radius=y>=1 && y<=6 ? 2 : y>=8 && y<=11 ? 1 : 0;
    assert.equal(pass,Math.abs(x-10)<=radius);
  }
});
