// Node replacement for vendor/bs2vr/BLACKSOULS_VR/app/src/assets.js (same exports).
// The original asks the launcher's local web server for a manifest and files; here they come from the game folder on disk:
// BS2_GAME_DIR, or gamedata/ at the repository root.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import * as THREE from 'three';
import { createCanvas, loadImage as decodeImage } from '@napi-rs/canvas';
import { useBuiltinRules } from '../../vendor/bs2vr/BLACKSOULS_VR/app/src/maphints.js';

const here = path.dirname(fileURLToPath(import.meta.url));
export const GAME_DIR = path.resolve(process.env.BS2_GAME_DIR || path.join(here, '../../gamedata'));
// RPG Maker VX Ace RTP (the engine's shared assets: Outside_A1, Inside_B, Dungeon_*...), which a few maps draw from. Not part
// of the game folder; on Windows it is installed at C:\Program Files (x86)\Common Files\Enterbrain\RGSS3\RPGVXAce
// (or gamedata/RTP/ if it is there: a copy of the RTP's Graphics/Tilesets etc., same layout)
export const RTP_DIR = process.env.BS2_RTP_DIR ? path.resolve(process.env.BS2_RTP_DIR)
  : fs.existsSync(path.join(GAME_DIR, 'RTP')) ? path.join(GAME_DIR, 'RTP') : null;

let manifest = null;          // lowercased "Folder/Name.ext" -> real path
const byStem = new Map();     // lowercased "Folder/Name" -> [real paths]
const imageCache = new Map();
const canvasCache = new Map();
const missing = new Set();

const IMAGE_EXT = ['.png', '.jpg', '.jpeg', '.bmp', '.gif'];
const AUDIO_EXT = ['.ogg', '.m4a', '.mp3', '.wav'];

function walk(dir, rel = '', out = []) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const r = rel ? `${rel}/${e.name}` : e.name;
    if (e.isDirectory()) walk(path.join(dir, e.name), r, out);
    else out.push(r);
  }
  return out;
}

export async function initAssets() {
  if (!fs.existsSync(path.join(GAME_DIR, 'Data'))) throw new Error(`No Data/ folder in ${GAME_DIR} (set BS2_GAME_DIR)`);
  useBuiltinRules(true);      // BLACK SOULS II's own map rules on, as the launcher has them by default
  manifest = new Map();
  const add = (key, value) => {
    const lower = key.toLowerCase();
    if (manifest.has(lower)) return;
    manifest.set(lower, value);
    const stem = lower.replace(/\.[^./]+$/, '');
    if (!byStem.has(stem)) byStem.set(stem, []);
    byStem.get(stem).push(value);
  };
  const files = walk(GAME_DIR).filter(f => !f.startsWith('RTP/'));
  for (const f of files) add(f, f);
  // RTP files fill in whatever the game folder does not ship (game files take priority) - as the original's manifest
  if (RTP_DIR && fs.existsSync(RTP_DIR)) {
    const gameStems = new Set(files.map(f => f.toLowerCase().replace(/\.[^./]+$/, '')));
    for (const f of walk(RTP_DIR)) if (!gameStems.has(f.toLowerCase().replace(/\.[^./]+$/, ''))) add(f, 'rtp:' + f);
  }
  return files;
}

export function gameUrl(p) { return p.startsWith('rtp:') ? path.join(RTP_DIR, p.slice(4)) : path.join(GAME_DIR, p); }
export function hasFile(p) { return manifest.has(p.toLowerCase()); }
export function listFiles(prefix) {
  const p = prefix.toLowerCase();
  return [...manifest].filter(([k]) => k.startsWith(p)).map(([, v]) => v);
}

export function resolve(folder, name, exts) {
  if (!name) return null;
  const key = `${folder}/${name}`.toLowerCase();
  if (manifest.has(key)) return manifest.get(key);
  const cands = byStem.get(key);
  if (!cands) return null;
  for (const e of exts) {
    const hit = cands.find(c => c.toLowerCase().endsWith(e));
    if (hit) return hit;
  }
  return cands[0];
}
export const resolveImage = (folder, name) => resolve(folder, name, IMAGE_EXT);
export const resolveAudio = (folder, name) => resolve(folder, name, AUDIO_EXT);

export function loadImage(folder, name) {
  const p = resolveImage(folder, name);
  if (!p) {
    const k = `${folder}/${name}`;
    if (name && !missing.has(k)) { missing.add(k); console.warn('missing image', k); }
    return Promise.resolve(null);
  }
  if (imageCache.has(p)) return imageCache.get(p);
  const pr = decodeImage(fs.readFileSync(gameUrl(p))).catch(e => { console.warn('failed image', p, e.message); return null; });
  imageCache.set(p, pr);
  return pr;
}

export async function loadCanvas(folder, name, hue = 0) {
  const key = `${folder}/${name}#${hue}`;
  if (canvasCache.has(key)) return canvasCache.get(key);
  const pr = loadImage(folder, name).then(img => {
    if (!img) return null;
    const c = createCanvas(img.width, img.height);
    c.getContext('2d').drawImage(img, 0, 0);
    if (hue % 360) rotateHue(c, hue);
    return c;
  });
  canvasCache.set(key, pr);
  return pr;
}

// (same as the original's: RPG Maker battler hue)
function rotateHue(canvas, offset) {
  const ctx = canvas.getContext('2d');
  const d = ctx.getImageData(0, 0, canvas.width, canvas.height);
  const px = d.data;
  offset = ((offset % 360) + 360) % 360;
  for (let i = 0; i < px.length; i += 4) {
    const r = px[i], g = px[i + 1], b = px[i + 2];
    const cmin = Math.min(r, g, b), cmax = Math.max(r, g, b);
    const l = (cmin + cmax) / 2, delta = cmax - cmin;
    if (delta <= 0) continue;
    let h;
    if (r === cmax) h = 60 * (((g - b) / delta + 6) % 6);
    else if (g === cmax) h = 60 * ((b - r) / delta + 2);
    else h = 60 * ((r - g) / delta + 4);
    const s = delta / (255 - Math.abs(2 * l - 255));
    h = (h + offset) % 360;
    const c = (255 - Math.abs(2 * l - 255)) * s;
    const x = c * (1 - Math.abs((h / 60) % 2 - 1));
    const m = l - c / 2, cm = c + m, xm = x + m;
    const rgb = h < 60 ? [cm, xm, m] : h < 120 ? [xm, cm, m] : h < 180 ? [m, cm, xm] : h < 240 ? [m, xm, cm] : h < 300 ? [xm, m, cm] : [cm, m, xm];
    px[i] = rgb[0]; px[i + 1] = rgb[1]; px[i + 2] = rgb[2];
  }
  ctx.putImageData(d, 0, 0);
}

export function pixelTexture(source, { mipmaps = true } = {}) {
  const tex = new THREE.CanvasTexture(source);
  tex.colorSpace = THREE.SRGBColorSpace;
  tex.magFilter = THREE.NearestFilter;
  tex.minFilter = mipmaps ? THREE.LinearMipmapLinearFilter : THREE.LinearFilter;
  tex.generateMipmaps = mipmaps;
  return tex;
}

export async function fetchBinary(p) {
  return new Uint8Array(fs.readFileSync(gameUrl(p)));
}
