import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { gunzipSync } from 'node:zlib';
import { extraRole, regionFor } from '../lib/regions/index.mjs';
import { extra } from '../lib/regions/battle/extra.mjs';

const arrivals = readFileSync(new URL('../../docs/reference/bs2-atlas/chaos.tsv', import.meta.url), 'utf8')
  .trim().split(/\r?\n/).slice(1).map(line => line.split('\t').map(Number));

test('CE286 keeps every roll, including all three starts on 226', () => {
  const weights = new Map();
  assert.equal(arrivals.length,157);
  for (const [i,[roll,command,map]] of arrivals.entries()) {
    assert.deepEqual([roll,command],[i+1,4*i+2]);
    assert.equal(extraRole(map),'battle');
    assert.equal(regionFor(map),extra);
    weights.set(map,(weights.get(map) ?? 0)+1);
  }
  assert.equal(weights.size,80);
  for (const [map,n] of weights)
    assert.equal(n,map === 226 ? 3 : [214,278,287,301].includes(map) ? 1 : 2);
  const untouched = [];
  for (const map of [152,165,201,204,215,237,248,252,262,273,280,281,293,304,306,407,409])
    assert.equal(extra(map,null,untouched),untouched);
});

test('the vestibule frame clears the moving leaves and never adds collision', () => {
  const cells = [[34,3,11],[31,6,9],[35,0,19],[37,0,19]];
  const quads = cells.map(c => ({c,solid:true,atlas:0,uv:[[0,0],[0,32],[32,32],[32,0]]}));
  const grid = {tile:(x,y) => y === 4 ? 6472 : 2906};
  function picture(base,right,up,n,w,h) {
    const point = (u,v) => base.map((b,i) => b + right[i]*u*w + up[i]*v*h);
    return {p:[point(-.5,0),point(-.5,1),point(.5,1),point(.5,0)],n};
  }
  const result = extra(202,grid,quads,picture,q=>q).slice(cells.length);
  assert.ok(result.some(q=>q.lit));
  assert.ok(result.every(q=>q.detail && q.decal && !q.solid));
  for (const {p} of result)
    assert.ok(p.every(([x,y])=>x<=36 || x>=38) || p.every(([,y])=>y>=3 || y<.03));
});

// Set BS2_CHAOS_MAPS to the directory of a complete DLC2 export. The CI
// checkout has the atlas but no game resources or generated maps.
const dir = process.env.BS2_CHAOS_MAPS;
function columns(id) {
  const raw = gunzipSync(readFileSync(join(dir, `Map${id}.vox`)));
  assert.equal(raw.toString('ascii',0,4),'BS2V');
  let offset=4;
  const int = () => { offset+=4; return raw.readInt32BE(offset-4); };
  const short = () => { offset+=2; return raw.readInt16BE(offset-2); };
  assert.deepEqual([int(),int()],[2,id]);
  const w=int(), h=int(), sx=int(), sy=int(), sz=int(), bottom=int();
  assert.deepEqual([sx,sz],[2*w,2*h]);
  const count=int();
  for (let i=0;i<count;i++) {
    const length=short();
    offset+=length+8;
  }
  const tops=Array.from({length:w*h},int);
  const spans=Array.from({length:sx*sz},()=>Array.from({length:short()},()=>[short(),short()]));
  function floor(x,z) {
    if (x<0 || x>=w || z<0 || z>=h) return;
    const y=tops[x+z*w];
    if (y<bottom || y>=bottom+sy) return;
    for (const i of [0,1,sx,sx+1]) {
      const runs=spans[2*(x+z*sx)+i];
      if (!runs.some(([,end])=>end===y+1) || runs.some(([start])=>start>y && start<=y+2)) return;
    }
    return y;
  }
  return {floor, spans, sx, tops};
}

test('exported CE286 arrivals have a 2×2 floor, two blocks of air and a first step', {skip:!dir}, () => {
  const maps = new Map();
  for (const [roll,,id,x,z] of arrivals) {
    if (!maps.has(id)) maps.set(id,columns(id).floor);
    const floor=maps.get(id), y=floor(x,z);
    assert.ok(Number.isFinite(y),`roll ${roll} on ${id} (${x},${z})`);
    assert.ok([[1,0],[-1,0],[0,1],[0,-1]].some(([dx,dz])=>Math.abs(floor(x+dx,z+dz)-y)<=1),
      `no step from roll ${roll} on ${id}`);
  }
});

test('292 supports the party at the transfer centre without a wall or a visible floor', () => {
  const grid = {w:27,h:24};
  const surfaces = extra(292,grid,[],(base,right,up,n,width,depth)=>({base,n,width,depth}),q=>q);
  assert.ok(surfaces.every(q=>q.solid && q.used && q.decal && q.n[1]===1 && q.base[1]===0));
  const supported = (x,z) => surfaces.some(({base:[cx,,start],width,depth}) =>
    Math.abs(x+.5-cx)<width/2 && z>=start && z<start+depth);
  for (let z=22;z<28;z++) for (let x=24;x<30;x++)
    assert.equal(supported(x,z),x!==26 || z!==24,`block ${x},${z}`);
  const occupied = [{}];
  assert.equal(extra(292,grid,occupied),occupied);
  assert.equal(occupied.length,1);
  assert.deepEqual(extra(292,{w:26,h:24},[]),[]);
});

// Static geometry only. Combat, dialogue and the state of the exit event
// are intentionally outside this flood fill.
test('the lobby and every boss arena connect their entrances to the route', {skip:!dir}, () => {
  function check(id, entrance, targets) {
    const {floor} = columns(id);
    const {cells,width} = JSON.parse(readFileSync(join(dir,`Map${id}.json`),'utf8'));
    assert.ok(Number.isFinite(floor(...entrance)),`no landing on ${id}`);
    const queue=[entrance], seen=new Set([entrance.join()]);
    for (const [x,z] of queue) {
      const y=floor(x,z);
      for (const next of [[x-1,z],[x+1,z],[x,z-1],[x,z+1]]) {
        const [a,b]=next;
        const height=floor(a,b);
        if (!Number.isFinite(height) || Math.abs(height-y)>1) continue;
        if (seen.has(next.join()) || !cells[a+b*width].pass) continue;
        seen.add(next.join());
        queue.push(next);
      }
    }
    for (const goal of targets) assert.ok(seen.has(goal.join()),`no path on ${id} from ${entrance} to ${goal}`);
  }
  check(202,[18,5],[[31,10],[18,21],[6,10]]);
  for (const id of [263,264,265,266,267,268,269,270,272]) check(id,[18,36],[[18,7]]);
  check(271,[14,32],[[14,16],[14,14],[14,8]]);
  check(408,[18,205],[197,163,129,95,61,27].map(z=>[18,z]));
});

test('the exported void supports the player without activating a blocked cell', {skip:!dir}, () => {
  const {floor,spans,sx,tops} = columns(292);
  assert.equal(tops[13+12*27],-2147483648);
  for (const [x,z] of [[26,25],[27,24],[27,25]])
    assert.equal(spans[x+z*sx].at(-1)?.[1],0);
  assert.equal(columns(291).floor(18,9),-1);
  assert.equal(floor(13,12),undefined);
});

// On stairs, the two halves of a tile can have different heights. Walk the
// individual block columns, keeping the lever and exit themselves occupied.
// This tests terrain after movable events have cleared the path.
test('every CE286 start connects to a lever and an exit on the exported terrain', {skip:!dir}, () => {
  const ids = new Set(arrivals.map(row=>row[2]));
  for (const id of ids) {
    const {spans,sx} = columns(id);
    const {cells,width,events} = JSON.parse(readFileSync(join(dir,`Map${id}.json`),'utf8'));
    const levers = events.filter(e=>e.name==='レバー');
    const doors = events.filter(e=>e.name==='扉' || e.name===']');
    assert.equal(levers.length,id===256 || id===289 ? 2 : 1,`lever count on ${id}`);
    assert.equal(doors.length,1,`exit count on ${id}`);
    const blocked = new Set([...levers,...doors].map(e=>e.x+width*e.y));
    // Map 254, move route 205, command 14. Jump two tiles over
    // the action cell, in either direction along its scripted axis.
    const jumps = new Map();
    if (id===254) for (const {id:event,x,y} of events) {
      if (event<11 || event>24) continue;
      const axis = event>=16 && event<=21 ? 1 : sx;
      for (const step of [-axis,axis]) {
        const from = 2*(x+y*sx)-2*step;
        for (const offset of [0,1,sx,sx+1]) {
          const start = from+offset;
          if (!jumps.has(start)) jumps.set(start,[]);
          jumps.get(start).push(start+4*step);
        }
      }
    }
    const heights = spans.map((runs,i)=>{
      const tile = Math.floor(i%sx/2)+width*Math.floor(i/(2*sx));
      if (!cells[tile].pass || blocked.has(tile)) return;
      return runs.at(-1)?.[1];
    });
    for (const [roll,,,x,z] of arrivals.filter(row=>row[2]===id)) {
      const queue = [2*(x+sx*z)], seen = new Set(queue);
      assert.ok(Number.isFinite(heights[queue[0]]),`blocked start ${roll}`);
      for (const i of queue) {
        for (const j of [i-sx,i+sx,i-1,i+1,...(jumps.get(i)??[])]) {
          if (seen.has(j) || !Number.isFinite(heights[j])) continue;
          if (Math.abs(j-i)===1 && Math.abs(j%sx-i%sx)>1) continue;
          if (Math.abs(heights[i]-heights[j])>1) continue;
          seen.add(j);
          queue.push(j);
        }
      }
      for (const event of [...levers,...doors]) {
        const i = 2*(event.x+event.y*sx);
        const sides = [i-sx,i-sx+1,i+2*sx,i+2*sx+1];
        if (event.x>0) sides.push(i-1,i+sx-1);
        if (event.x<width-1) sides.push(i+2,i+sx+2);
        assert.ok(sides.some(j=>seen.has(j)),`roll ${roll}, map ${id}, event ${event.id}`);
      }
    }
  }
});
