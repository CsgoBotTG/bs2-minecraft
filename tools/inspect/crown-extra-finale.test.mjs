import {test} from 'node:test';
import assert from 'node:assert/strict';
import {existsSync, readFileSync} from 'node:fs';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {finale} from '../lib/regions/crown/finale.mjs';

const dir = process.env.BS2_DATA_DIR || join(process.env.BS2_GAME_DIR ||
  fileURLToPath(new URL('../../gamedata/', import.meta.url)), 'Data');
const load = name => loadMarshal(readFileSync(join(dir, name+'.rvdata2')));
const skip = !existsSync(join(dir,'CommonEvents.rvdata2')) && 'needs original game data';
const {loadMarshal} = skip ? {} : await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
const events = id => load('Map'+id).events;
const list = (id,e) => events(id).get(e).pages[0].list;
const args = (commands,code) => commands.filter(c=>c.code===code).map(c=>c.parameters);
const transfers = commands => args(commands,201).map(p=>p.slice(1,4));

test('363 hands the moving event to e24 before all five wait loops can proceed',{skip},()=>{
  const map = events(363);
  const actor = map.get(3), route = actor.pages[1], target = map.get(24);
  assert.deepEqual(args(map.get(4).pages[0].list,121),[[998,998,0]]);
  assert.equal(route.condition.switch1_id,998);
  assert.equal(route.move_type,3);
  assert.ok(route.through && !route.move_route.repeat);
  const moves = route.move_route.list;
  assert.deepEqual(moves.map(c=>c.code),[1,1,1,1,1,1,3,1,1,2,19,27,0]);
  assert.deepEqual(moves.at(-2).parameters,[999]);
  assert.deepEqual([actor.x,actor.y+8,actor.pages[2].condition.switch1_id],
    [target.x,target.y,target.pages[0].condition.switch1_id]);
  for (let x=7; x<=11; x++) {
    const commands = [...map.values()].find(e=>e.x===x && e.y===14).pages[0].list;
    assert.deepEqual(args(commands,111),[[0,999,0]]);
    assert.deepEqual(args(commands,122),[[896,896,1,0,1]]);
    assert.deepEqual(args(commands,230),[[1]]);
    assert.deepEqual(args(commands,119),args(commands,118));
  }
  const next = map.get(25).pages[0].condition;
  assert.deepEqual([next.variable_id,next.variable_value],[896,1]);
});

test('all six lower exits, both ways back and the three approaches on 370',{skip},()=>{
  for (let id=363; id<=368; id++) {
    const map = events(id);
    const at = (x,y)=>[...map.values()].find(e=>e.x===x && e.y===y).pages[0].list;
    assert.deepEqual(transfers(at(9,20)),[[369,6,1]]);
    if (id<368) assert.deepEqual(args(id===363 ? map.get(25).pages[0].list : at(9,13),201),
      [[0,id+1,9,14,0,2]]);
  }
  assert.deepEqual(transfers(events(369).get(5).pages[1].list),[[368,9,16]]);
  for (const [id,e,...dest] of [[369,9,368,9,19],[369,11,370,1,14],[370,14,369,21,15],
    [370,4,371,31,32],[370,15,371,31,32],[370,16,371,31,32],[371,6,372,15,40]])
    assert.deepEqual(transfers(list(id,e)),[dest]);
});

test('372 and 373 alternate eight times with five-frame holds before 374',{skip},()=>{
  const enter = list(372,15), scene = list(373,2);
  assert.deepEqual(transfers(enter),[[373,21,35]]);
  assert.deepEqual(args(enter,121),[[1049,1049,0]]);
  assert.deepEqual(args(enter,122),[[38,38,0,0,0]]);
  assert.deepEqual(args(scene,121),[[1049,1049,1]]);
  assert.deepEqual(args(scene,122),Array(2).fill([897,897,1,0,1]));
  assert.deepEqual(scene.filter(c=>[201,230].includes(c.code)).map(c=>c.parameters),
    [...Array.from({length:8},(_,i)=>[[0,372+i%2,21,13,8,2],[5]]).flat(),[0,374,17,13,8,2]]);
});

test('T620 retry and preparation labels, both surrenders and the victory montage',{skip},()=>{
  const scene = list(374,74);
  assert.deepEqual(args(scene,301),[[0,620,false,true]]);
  assert.deepEqual(args(scene,118),[['1'],['2']]);
  assert.deepEqual(args(scene,119),[['1'],['2'],['2']]);
  const loss = scene.findIndex(c=>c.code===603);
  assert.ok(loss>0);
  assert.deepEqual(args(scene.slice(loss),121).filter(([id])=>id===1050),[]);
  assert.deepEqual(transfers(scene.slice(loss)),[[387,12,10],[387,11,10]]);
  assert.equal(list(387,2)[56].code,353);
  const win = scene.slice(scene.findIndex(c=>c.code===601),loss);
  assert.deepEqual(transfers(win),[[392,15,18],[393,17,15],[394,10,12],[395,14,13],
    [396,29,18],[398,10,14],[399,12,17],[400,15,15],[402,9,8],[401,21,14],
    [374,17,9],[390,24,34]]);
  assert.deepEqual(args(win,121).at(-1),[1050,1050,0]);
  assert.deepEqual(args(win,117)[0],[191]);
});

test('H distinguishes equipped ring dialogue and inventory, retains a post-credits choice',{skip},()=>{
  assert.deepEqual(transfers(list(390,6)),[[389,59,8]]);
  const dialogue = load('CommonEvents')[189].list;
  assert.deepEqual(args(dialogue,111),Array.from({length:10},(_,i)=>[4,i+1,5,152]));
  const hell = list(389,34);
  assert.deepEqual(hell[173].parameters,[10,152,true]);
  assert.deepEqual(transfers(hell),[[391,8,6]]);
  assert.equal(hell[186].code,354);
  const ending = list(391,2);
  assert.deepEqual(args(ending,117),[[212]]);
  assert.ok(args(ending.slice(160,223),205).some(([who])=>who===3));
  assert.equal(ending[223].code,102);
  assert.equal(ending[258].code,354);
});

test('374 forced approach crosses the barrier, 390 ring event is on a blocked tile',{skip},()=>{
  const routes = args(list(374,74),205).slice(0,2);
  assert.ok(routes.every(([who,route])=>who===-1 && route.wait));
  assert.deepEqual(routes.map(([,route])=>route.list.map(c=>c.code)),
    [[37,29,4,0],[4,4,15,4,4,0]]);
  const map = load('Map390'), ring = map.events.get(5);
  assert.deepEqual(args(ring.pages[0].list,128),[[152,0,0,1,false]]);
  assert.deepEqual([ring.x,ring.y,ring.pages[0].priority_type],[28,30,0]);
  const tile = map.data.data[ring.x+ring.y*map.width+2*map.width*map.height];
  const flags = load('Tilesets')[map.tileset_id].flags.data[tile];
  assert.equal(flags & 0x1f,0x0f); // not a star, blocks every direction
});

function picture(base,right,up,n,w,h,uv) {
  const corner = (s,t)=>base.map((x,i)=>x+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,0),corner(-.5,1),corner(.5,0),corner(.5,1)],n,uv,solid:false};
}

test('363–366 ties follow the walls without intruding on the actor route',()=>{
  for (let id=363; id<=366; id++) {
    const wall = 4+(id-363);
    const grid = {w:20,h:21,map:{tileset_id:3},anyPassable:(x,y)=>x===9 && y===5,
      tile:(x,y)=>y===5 && x===9 ? 4096 : y===6 && (x===wall || x===18-wall) ? 7333 : 0};
    const originals = [17,21].map(x=>({solid:true,c:[x,3,12],atlas:0,n:[0,0,1],
      uv:[[48,64],[48,96],[80,96],[80,64]]}));
    const run = (map,source)=>finale(map,grid,source,picture,q=>q);
    for (const other of [362,367,368,379,397]) {
      const untouched = originals.slice();
      assert.equal(run(other,untouched),untouched);
      assert.deepEqual(untouched,originals);
    }
    assert.deepEqual(run(id,[originals[0]]),[originals[0]]);
    const result = run(id,originals.slice());
    assert.deepEqual(result.filter(q=>q.solid),originals);
    const detail = result.filter(q=>q.detail);
    assert.ok(detail.some(q=>q.n[2]===1 && q.p.some(([x,y])=>x===18 && y===12)));
    assert.ok(detail.every(q=>q.decal && !q.solid && q.p.every(([x,y,z])=>
      x>=2*(wall+1)-1e-9 && x<=2*(18-wall)+1e-9 && y>=3.7 && z<=28.01)));
    grid.anyPassable = ()=>false;
    assert.deepEqual(run(id,originals.slice()),originals);
  }
});

function surfaces(centres) {
  return centres.map(c=>({solid:true,c,atlas:0,n:[0,0,1],
    uv:[[48,64],[48,96],[80,96],[80,64]]}));
}

test('mirrored corridors leave both stair runs and the scene on the upper floor clear',()=>{
  for (const id of [372,373]) {
    const grid={w:44,h:50,map:{tileset_id:id===372 ? 19 : 100},
      tile:(x,y)=>x===21 && y===12 ? (id===372 ? 3748 : 1585) : 0};
    const source=surfaces(id===372 ? [[30,1,79],[30,3,77],[30,3,79]] :
      [[34,3,69],[34,7,69],[43,0,69]]);
    const out=finale(id,grid,source.slice(),picture,q=>q);
    assert.deepEqual(out.filter(q=>q.solid),source);
    assert.ok(out.length>source.length);
    const detail=out.filter(q=>q.detail);
    // At the library entrance the stair ceiling drops below the main
    // vault. On the two upper stair runs the floor rises four blocks.
    for (const q of detail) {
      assert.ok(q.p.every(([,y,z])=>z>=30 && y>=(z>=76 ? 3.7 : 3.9)));
      if (q.p.some(([x])=>x>34 && x<54)) assert.ok(q.p.every(([,y])=>y>4));
      if (q.p.some(([x,,z])=>z<=36 && ((x>=26 && x<=32) || (x>=56 && x<=62))))
        assert.ok(q.p.every(([,y])=>y>=6));
    }
    const [x,z]=id===372 ? [31,81] : [43,71];
    assert.ok(detail.some(q=>q.n[1]<0 && [1,-1].every(s=>
      q.p.some(p=>s*(p[0]-x)>0) && q.p.some(p=>s*(p[2]-z)>0))));
  }
});

test('montage wings keep the sightline between each real transfer and its doll',{skip},()=>{
  const palette = new Map([
    [392,[[31,1,30],[29,0,33]]], [393,[[39,1,24],[35,0,29],[37,0,25]]],
    [394,[[21,3,14],[19,1,14],[19,0,35]]], [395,[[29,1,20],[29,3,20],[29,0,25]]],
    [396,[[56,1,33],[56,3,33],[59,1,32]]], [398,[[18,1,29],[19,1,26],[21,3,26]]],
    [399,[[38,1,37],[24,1,55],[39,4,37]]], [400,[[31,0,29],[31,0,27]]],
    [401,[[43,1,30],[43,3,30],[41,3,24]]], [402,[[19,1,14],[17,4,13]]],
  ]);
  for (const [id,x,y] of transfers(list(374,74)).slice(0,10)) {
    const map=load('Map'+id), doll=map.events.get(2);
    assert.deepEqual([doll.x,doll.y],[x,y-2]);
    const grid={map,w:map.width,h:map.height,tile:(x,y)=>map.data.data[x+map.width*y]};
    const source=surfaces(palette.get(id));
    const result=finale(id,grid,source.slice(),picture,q=>q);
    assert.deepEqual(result.filter(q=>q.solid),source);
    assert.ok(result.length>source.length,'missing montage scenery on '+id);
    for (const q of result.filter(q=>q.detail)) {
      // Include the near face of wall-mounted dolls on 398 and 402.
      const outside=(axis,sign,bound)=>q.p.every(p=>sign*p[axis]>sign*bound);
      assert.ok(outside(0,-1,2*x) || outside(0,1,2*x+2) || outside(2,-1,2*doll.y+1) ||
        outside(2,1,2*y+1) || outside(1,1,2.8),'blocked close-up on '+id);
    }
  }
});

test('394 keeps the chair on its blocked tile and the doll visible from (10,12)',()=>{
  const grid={w:20,h:23,map:{tileset_id:22},tile:(x,y,z)=>x===10 && y===11 && z===2 ? 685 : 4112};
  const [floor]=surfaces([[21,0,23]]);
  const chair={solid:false,both:true,c:[21,1,23],atlas:0,uv:floor.uv};
  const front={...chair,n:[0,0,1],p:[[20,2,23],[20,0,23],[22,0,23],[22,2,23]]};
  const side={...chair,n:[1,0,0],p:[[21,2,24],[21,0,24],[21,0,22],[21,2,22]]};
  const run=quads=>finale(394,grid,quads,picture,q=>q);
  const out=run([floor,front,side]);
  assert.equal(out[0],floor);
  assert.equal(out.length,2);
  assert.equal(out[1].uv,side.uv);
  assert.ok(out[1].p.every(([x,y,z])=>x<=22 && z>=22 && z<=24 && y>=0 && y<=2 &&
    (x-21)*4>(25-z)*.85));
  assert.deepEqual(run([floor,front]),[floor,front]);
});
