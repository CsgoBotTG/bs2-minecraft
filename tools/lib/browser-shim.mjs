// The few browser globals the VR mod's map code touches, backed by a real canvas (@napi-rs/canvas):
// the mod reads tile pixels (alpha, picture heights) while it builds a map, so an empty stub would change the result.
import { createCanvas, Image } from '@napi-rs/canvas';

globalThis.document ??= {
  createElement(tag) {
    if (tag === 'canvas') return createCanvas(300, 150);
    throw new Error(`document.createElement('${tag}') is not available in Node`);
  },
};
globalThis.Image ??= Image;
globalThis.location ??= { search: '', hash: '', href: 'file:///' };
if (!globalThis.localStorage) {
  const mem = new Map();
  globalThis.localStorage = {
    getItem: k => (mem.has(k) ? mem.get(k) : null),
    setItem: (k, v) => mem.set(k, String(v)),
    removeItem: k => mem.delete(k),
  };
}
