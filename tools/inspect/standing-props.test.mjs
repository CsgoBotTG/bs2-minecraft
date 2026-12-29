import test from 'node:test';
import assert from 'node:assert/strict';
import { clockTreads, standingProps, panelDoor, tableware } from '../lib/standing-props.mjs';

const sheets = {5:'VXTileB',7:'VXTileD'};
function scene(tile=42, height=0) {
  const tiles = [[tile]], quads=[];
  if (tile===64) tiles.splice(0,1,[64,56],[65,57]);
  if (tile===58) tiles[0].push(50);
  if (tile===151) tiles[0].push(143,135);
  const grid={w:4,h:5,anyPassable:()=>false,tile:(x,z)=>tiles[x-1]?.[3-z] ?? 0};
  const middle=2+tiles.length;
  for (const [i,column] of tiles.entries()) for (const [j,id] of column.entries()) {
    const x=3+2*i,y=height+1+2*j;
    for (const side of [0,1]) quads.push({
      c:side ? [middle,y,7+middle-x] : [x,y,7], n:[side,0,1-side],
      both:true, standee:true, atlas:0, ss:4, tt:4,
      uv:[[id,0],[id,32],[id+32,32],[id+32,0]]
    });
  }
  return {grid,quads,solid:(x,y,z)=>y<height};
}

function run({grid,quads,solid},source=sheets) {
  const picture=(o,r,u,n,w,h,uv) => ({p:[o],n,uv,solid:false});
  return standingProps(grid,source,quads,picture,q=>q,solid);
}

test('complete matched pairs become non-colliding details at the original elevation',()=>{
  for (const tile of [34,42,51,52,58,64,151,639]) for (const h of [-4,0,10]) {
    const s=scene(tile,h), before=s.quads.length;
    assert.equal(run(s),1);
    assert.ok(s.quads.slice(0,before).every(q=>q.used));
    assert.ok(s.quads.length>before && s.quads.length<=before+48);
    for (const q of s.quads.slice(before)) {
      assert.ok(q.detail && q.decal && !q.solid);
      assert.ok(q.p.flat().every(Number.isFinite));
      assert.ok(q.p.every(p=>p[1]>=h && p[1]<=h+4));
    }
  }
});

test('reject incomplete trees, shifted or repainted pieces, occupied and passable cells',()=>{
  const changes=[
    s=>s.quads.pop(),
    s=>s.quads[2].uv[0][0]++,
    s=>s.quads[3].c[1]+=.5,
    s=>s.quads[1].used=true,
    s=>s.quads[1].detail=true,
    s=>s.quads[1].standee=false,
    s=>s.quads.push({...s.quads[0]}),
    s=>s.grid.anyPassable=x=>x===2,
    s=>s.solid=(x,y,z)=>y<0 && (x!==5 || z!==7),
    s=>s.solid=(x,y,z)=>y<0 || x===2 && z===6,
  ];
  for (const change of changes) {
    const s=scene(64);
    change(s);
    const before=structuredClone(s.quads);
    assert.equal(run(s),0);
    assert.deepEqual(s.quads,before);
  }
  assert.equal(run(scene(64),{5:'Inside_B'}),0);
});

test('fixed panels include returns and a knob inside their slot, but no open pose',()=>{
  const frame={g:{character_name:'!Door3',character_index:4,direction:2},info:{fw:32,fh:64},ax:192,ay:64};
  const quads=[];
  const picture=(o,r,u,n,w,h,uv,atlas) => ({o,n,w,h,uv,atlas});
  const build=()=>panelDoor(frame,[0,0,0],[1,0,0],[0,0,1],picture,quads);
  assert.ok(build());
  assert.equal(quads.length,12);
  for (const q of quads) {
    assert.equal(q.atlas,2);
    assert.ok(q.detail && !q.both && !q.solid);
    assert.ok(q.uv.every((v,i)=>i%2 ? v>=64 && v<=128 : v>=192 && v<=224));
  }
  assert.ok(quads.some(q=>q.n[2]===-1));
  assert.ok(quads.some(q=>q.o[2]>.2));
  frame.g.direction=8;
  assert.equal(build(),false);
  assert.equal(quads.length,12);
});

// Optional inventory of live candidates in a specific export. Runtime still
// checks the active page, image dimensions, pose, opacity and movement.
// BS2_PROP_SCAN=1 node --test tools/inspect/standing-props.test.mjs
if (process.env.BS2_PROP_SCAN === '1') test('live relief candidates by map, event and page', async () => {
  const {readFileSync,readdirSync}=await import('node:fs');
  const {join}=await import('node:path');
  const {fileURLToPath}=await import('node:url');
  const {loadMarshal,bytesToString}=await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
  const root=fileURLToPath(new URL('../../',import.meta.url));
  const out=process.env.BS2_OUT_DIR || join(root,'out/maps');
  const game=process.env.BS2_GAME_DIR || join(root,'gamedata');
  const art=new Set(['!Doorh4:7','!door:2','!Doorhoh1:4','!Door3:4','!_doors:3','!_switches:1',
    '!$Shadow-Mirror(Ace):0','!$Shadow-Mirror-Parts1(Ace):0']);
  const files=readdirSync(out).filter(f=>/^Map\d+_events\.json$/.test(f)).sort();
  assert.ok(files.length,'no exported _events.json');
  for (const file of files) {
    const {mapId,events}=JSON.parse(readFileSync(join(out,file)));
    const source=loadMarshal(readFileSync(join(game,'Data',file.replace('_events.json','.rvdata2'))));
    for (const {id,mode} of events) {
      if (mode===2) continue;
      const event=source.events.get(id);
      for (const [i,page] of event.pages.entries()) {
        const key=bytesToString(page.graphic.character_name)+':'+page.graphic.character_index;
        if (key==='!Doorh4:7' && (mapId!==51 || id!==3)) continue;
        if (!page.move_type && art.has(key))
          console.log(`relief ${mapId}/e${id}p${i} (${event.x},${event.y}) ${key}`);
      }
    }
  }
});

function flight(change=()=>{}) {
  const quads=[1,3].map(z=>{
    const y=4-z;
    return {ramp:true,solid:true,atlas:0,c:[3,y,z],uv:[[32,64],[32,96],[64,96],[64,64]],
      p:[[2,y+1,z-1],[2,y-1,z+1],[4,y-1,z+1],[4,y+1,z-1]]};
  });
  const grid={w:3,h:2,map:{__id:160,tileset_id:85},tile:()=>1612,anyPassable:()=>true};
  const source={quads,grid,sheet:'TileA5_interior',solid:(x,y,z)=>y<4-z};
  change(source);
  const picture=(o,r,u,n,w,h,uv)=>({o,n,w,h,uv,solid:false});
  return [clockTreads(grid,source.sheet,quads,picture,q=>q,source.solid),quads];
}

test('two actual treads per clock row, leaving the first riser to the local trim',()=>{
  const [count,quads]=flight();
  assert.equal(count,2);
  assert.ok(quads[0].used && quads[1].used);
  assert.deepEqual(quads.slice(2).filter(q=>q.n[1]).map(q=>q.o),
    [[3,4,1],[3,3,2],[3,2,3],[3,1,4]]);
  assert.deepEqual(quads.slice(2).filter(q=>q.n[2]).map(q=>q.o),
    [[3,3,1],[3,2,2],[3,1,3]]);
  assert.ok(quads.slice(2).every(q=>q.detail && !q.solid && q.w===2 && q.h===1));
  assert.equal(flight(({grid})=>{ grid.map.__id=157; grid.tile=()=>1622; })[0],2);
});

test('one missing quarter, a tilted grade or a foreign stair retains its whole source',()=>{
  for (const change of [
    s=>s.solid=(x,y,z)=>y<4-z && !(x===3 && y===2 && z===1),
    s=>s.quads[0].p[2][1]-=.25,
    s=>s.grid.tile=()=>1614,
    s=>s.grid.map.__id=1,
    s=>s.sheet='VXTileA5',
  ]) {
    const [count,quads]=flight(change);
    assert.equal(count,0);
    assert.ok(quads.length===2 && quads.every(q=>!q.used));
  }
});

test('both dining sets sit on the counter and leave unrelated art and gaps intact',()=>{
  function place(id,change=()=>{}) {
    const x=id===4 ? 9 : 13;
    const frame={ev:{id,x,y:20},g:{character_name:'!Other3',character_index:1,direction:2},
      info:{fw:32,fh:64},ax:32,ay:64};
    const quads=[0,1].map(()=>({atlas:2,c:[2*x+1,3.02,41]}));
    const grid={map:{__id:21},tile:()=>id===4 ? 3552 : 3560};
    const source={grid,quads,frame,solid:(i,y,j)=>y<1};
    change(source);
    const count=tableware(grid,[{frame,first:0}],quads,null,q=>q,source.solid);
    return {count,quads};
  }
  for (const id of [4,5]) {
    const {count,quads}=place(id);
    assert.equal(count,1);
    assert.ok(quads[0].used && quads[1].used);
    const added=quads.slice(2);
    assert.equal(added.filter(q=>q.p.some(p=>p[1]===1)).length,16);
    for (const q of added) {
      assert.ok(q.atlas===2 && q.detail && !q.solid);
      assert.ok(q.p.every(([,y,z])=>y>=1 && y<=2.4 && z>40 && z<42));
      assert.ok(q.uv.every(([u,v])=>u>=32 && u<=64 && v>=64 && v<=128));
    }
  }
  for (const change of [
    s=>s.grid.map.__id=156, s=>s.frame.g.direction=8, s=>s.frame.g.character_index=3,
    s=>s.quads[1].c[1]++, s=>s.quads[0].used=true, s=>s.grid.tile=()=>0,
    s=>s.solid=(i,y,j)=>y<1 && !(i===18 && j===40), s=>s.solid=(i,y,j)=>y<2
  ]) {
    const {count,quads}=place(4,change);
    assert.equal(count,0);
    assert.equal(quads.length,2);
    assert.ok(!quads[1].used);
  }
});
