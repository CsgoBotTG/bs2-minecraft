// A reference picture of a map as the VR mod draws it, to compare with the Minecraft build (mod: ./gradlew runClientShot).
//
//   cd tools && node --import ./lib/register.mjs vr-shot.mjs <mapId> <x> <y> <z> <yaw> <pitch> [out.png]
//
// x y z: the eye, in Minecraft blocks from the map's north-west corner (y: blocks above the floor of height 0); yaw and
// pitch as Minecraft has them (yaw 0 looks south, 180 north; pitch 90 straight down). The VR mod's scene (its map build,
// atlases and all) is drawn by three.js in headless Chromium: lit flat (the tiles' own colours), pictures turning to the
// eye, 70° field of view like Minecraft's default. Not the whole VR mod (no fog, sky, sprites of events) - its map.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const SRC = '../vendor/bs2vr/BLACKSOULS_VR/app/src/';
const { initAssets } = await import(SRC + 'assets.js');
const { $data, loadDatabase, loadMap } = await import(SRC + 'data.js');
const { MapGrid } = await import(SRC + 'mapmesh.js');
const { T } = await import(SRC + 'mapgen/common.js');
const { buildGeometry } = await import(SRC + 'mapgen/geometry.js');
await import('./lib/atlas-fix.mjs');
const { analyzeMapState } = await import('./lib/mapstate.mjs');
const { scanArrivals } = await import('./export-map.mjs');

const here = path.dirname(fileURLToPath(import.meta.url));
const BLOCK = T / 2;

export async function sceneOf(mapId, arrivals) {
  const map = await loadMap(mapId);
  map.__id = mapId;
  const grid = new MapGrid(map, $data.tilesets[map.tileset_id]);
  const { M } = await analyzeMapState({ map, grid, mapId, events: [...map.events.values()], seeds: arrivals.get(mapId) || [] });
  buildGeometry(M);
  M.staticAtlas.build();
  M.animAtlas.build();
  for (const op of M.pending) op();
  const atlases = [M.staticAtlas, M.animAtlas].map(A => 'data:image/png;base64,' + A.canvas.toBuffer('image/png').toString('base64'));
  const bufs = Object.entries(M.bufs).map(([name, b]) => ({
    name, atlas: /anim|Anim/.test(name) ? 1 : 0, billboard: !!b.center,
    pos: b.pos, uv: b.uv, col: b.col, idx: b.idx, center: b.center || null,
  })).filter(b => b.idx.length);
  return { atlases, bufs, animFrameW: M.animAtlas.regionW / M.animAtlas.W };
}

async function main() {
  const [id, x, y, z, yaw, pitch] = process.argv.slice(2, 8).map(Number);
  const out = process.argv[8] || path.join(here, `../out/maps/Map${String(id).padStart(3, '0')}_vr.png`);
  if (!id || [x, y, z, yaw, pitch].some(v => !Number.isFinite(v))) {
    console.log('usage: vr-shot.mjs <mapId> <x> <y> <z> <yaw> <pitch> [out.png]  (blocks from the map corner, Minecraft yaw/pitch)');
    process.exit(1);
  }
  await initAssets();
  await loadDatabase();
  const scene = await sceneOf(id, await scanArrivals());
  const { chromium } = (await import('node:module')).createRequire(import.meta.url)('playwright');
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const page = await browser.newPage({ viewport: { width: 854, height: 480 } });
  const threeFile = path.join(here, 'node_modules/three/build/three.module.js');
  await page.route('http://bs2.local/three.js', r => r.fulfill({ body: fs.readFileSync(threeFile), contentType: 'text/javascript' }));
  await page.route('http://bs2.local/', r => r.fulfill({ body: '<!doctype html><body style="margin:0;background:#9cf"></body>', contentType: 'text/html' }));
  await page.goto('http://bs2.local/');
  page.on('console', m => console.log('[page]', m.text()));
  const eye = [x * BLOCK, y * BLOCK, z * BLOCK];
  await page.evaluate(async ({ scene, eye, yaw, pitch }) => {
    const THREE = await import('http://bs2.local/three.js');
    const renderer = new THREE.WebGLRenderer({ antialias: false, preserveDrawingBuffer: true });
    renderer.setSize(854, 480);
    renderer.setClearColor(0x9cc8ff);
    document.body.appendChild(renderer.domElement);
    const s = new THREE.Scene();
    const load = src => new Promise(res => new THREE.TextureLoader().load(src, t => {
      t.magFilter = THREE.NearestFilter; t.minFilter = THREE.NearestFilter; t.generateMipmaps = false;
      t.colorSpace = THREE.SRGBColorSpace; res(t);
    }));
    const tex = await Promise.all(scene.atlases.map(load));
    for (const b of scene.bufs) {
      const g = new THREE.BufferGeometry();
      let pos = b.pos;
      if (b.billboard) {          // turned to the eye once, about each picture's centre (as the mod's shader does)
        pos = pos.slice();
        for (let i = 0; i < pos.length; i += 3) {
          const cx = b.center[i], cz = b.center[i + 2];
          let dx = eye[0] - cx, dz = eye[2] - cz;
          const l = Math.hypot(dx, dz) || 1; dx /= l; dz /= l;
          const ox = pos[i];
          pos[i] = cx + dz * ox; pos[i + 2] = cz - dx * ox;
        }
      }
      g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
      g.setAttribute('uv', new THREE.Float32BufferAttribute(b.uv, 2));
      g.setAttribute('color', new THREE.Float32BufferAttribute(b.col, 3));
      g.setIndex(b.idx);
      const m = new THREE.MeshBasicMaterial({ map: tex[b.atlas], vertexColors: true, alphaTest: 0.5, side: THREE.DoubleSide });
      s.add(new THREE.Mesh(g, m));
    }
    const cam = new THREE.PerspectiveCamera(70, 854 / 480, 0.05, 2000);
    cam.position.set(...eye);
    // Minecraft: yaw 0 looks +z (south), 90 looks -x (west); pitch > 0 looks down
    const yr = yaw * Math.PI / 180, pr = pitch * Math.PI / 180;
    const dir = new THREE.Vector3(-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr));
    cam.lookAt(cam.position.clone().add(dir));
    renderer.render(s, cam);
  }, { scene, eye, yaw, pitch });
  await page.screenshot({ path: out });
  await browser.close();
  console.log('->', out);
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) await main();
