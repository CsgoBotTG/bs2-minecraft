// The VR mod's Atlas.build (mapgen/common.js) draws each tile on one small canvas, extrudes its edges into the padding by
// copying that canvas onto itself, then copies it into the atlas - and reuses the small canvas for the next tile. In a
// browser every drawImage happens at once; @napi-rs/canvas in Node defers a canvas-to-canvas drawImage, so each slot of
// the atlas came out with the NEXT tile's drawing (the tower of map 1: a statue on every brick). Same result as the mod's
// build, done with pixel copies (getImageData / putImageData happen at once). Applied by the tools that keep the atlas.
const SRC = '../../vendor/bs2vr/BLACKSOULS_VR/app/src/';
const { Atlas, PAD, SLOT } = await import(SRC + 'mapgen/common.js');
const { TS } = await import(SRC + 'tiles.js');

Atlas.prototype.build = function build() {
  const n = Math.max(1, this.draws.length);
  this.cols = Math.ceil(Math.sqrt(n));
  this.rows = Math.ceil(n / this.cols);
  this.regionW = this.cols * SLOT;
  const c = document.createElement('canvas');
  c.width = this.regionW * this.frames;
  c.height = this.rows * SLOT;
  const ctx = c.getContext('2d');
  for (let f = 0; f < this.frames; f++) {
    this.draws.forEach((fn, i) => {
      const slot = document.createElement('canvas');
      slot.width = SLOT; slot.height = SLOT;
      const sctx = slot.getContext('2d', { willReadFrequently: true });
      sctx.imageSmoothingEnabled = false;
      fn(sctx, PAD, PAD, f);
      const im = sctx.getImageData(0, 0, SLOT, SLOT), a = im.data;
      const px = (x, y) => (y * SLOT + x) * 4;
      const copy = (to, from) => { a[to] = a[from]; a[to + 1] = a[from + 1]; a[to + 2] = a[from + 2]; a[to + 3] = a[from + 3]; };
      // the tile's edge columns out to the sides, then its edge rows (padding corners included) up and down
      for (let y = PAD; y < PAD + TS; y++) for (let x = 0; x < PAD; x++) {
        copy(px(x, y), px(PAD, y));
        copy(px(PAD + TS + x, y), px(PAD + TS - 1, y));
      }
      for (let y = 0; y < PAD; y++) for (let x = 0; x < SLOT; x++) {
        copy(px(x, y), px(x, PAD));
        copy(px(x, PAD + TS + y), px(x, PAD + TS - 1));
      }
      ctx.putImageData(im, f * this.regionW + (i % this.cols) * SLOT, Math.floor(i / this.cols) * SLOT);
    });
  }
  this.canvas = c;
  this.W = c.width; this.H = c.height;
  return c;
};
