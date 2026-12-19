// A closed rectangular section along a line in the XY or YZ plane.
export function beamBuilder(quads, picture, prepare, X = 0, Z = 0) {
  const scale = (v, s) => v.map(c => c * s);
  const move = (a, b, s) => a.map((c, i) => c + b[i] * s);
  const face = (...args) => quads.push(prepare({
    ...picture(...args, 0), detail: true, decal: true, both: false, lampGain: 1,
  }));
  // The long axis follows the grain, including the inclined knees and the loop.
  return (a, b, width, depth, material) => {
    const delta = move(b, a, -1), length = Math.hypot(...delta);
    const up = scale(delta, 1 / length);
    const right = up[2] ? [1, 0, 0] : [up[1], -up[0], 0];
    const normal = up[2] ? [0, -up[2], up[1]] : [0, 0, 1];
    const start = move(a, [X, 0, Z], 1);
    for (const sign of [-1, 1]) {
      face(move(start, normal, sign * depth / 2), scale(right, sign), up, scale(normal, sign), width, length, material);
      face(move(start, right, sign * width / 2), scale(normal, -sign), up, scale(right, sign), depth, length, material);
      const end = move(start, up, sign > 0 ? length : 0);
      face(move(end, normal, sign * depth / 2), right, scale(normal, -sign), scale(up, sign), width, depth, material);
    }
  };
}

// City_TileD 742–767. Each half of the scaffold has four painted courses.
// The upper two map rows are walkable. Its blocked base is two by two tiles.
export function scaffolds(grid, quads, picture, prepare) {
  const removed = new Set();
  for (const [x, z] of [[14, 27], [64, 37], [67, 37], [70, 37]]) {
    const X = 2 * x + 2, Z = 2 * z + 1;
    const columns = [0, 1].map(i => [0, 1, 2, 3].map(j =>
      grid.tile(x + i, z - j, 2) === 766 + i - 8 * j && (j >= 2 || !grid.anyPassable(x + i, z - j))));
    if (!columns.flat().every(Boolean)) continue;
    const stack = quads.filter(q => !q.solid && !q.detail && q.atlas === 0 &&
      ((q.n[2] === 1 && q.c[2] === Z && Math.abs(q.c[0] - X) === 1) ||
       (q.n[0] === 1 && q.c[0] === X && Math.abs(q.c[2] - Z) === 1)));
    const front = stack.filter(q => q.n[2] === 1);
    if (stack.length !== 16 || front.length !== 8 || !front.every(q => stack.some(side =>
      side.n[0] === 1 && side.c[2] === Z + X - q.c[0] && side.c[1] === q.c[1] &&
      side.uv[0][0] === q.uv[0][0] && side.uv[0][1] === q.uv[0][1]))) continue;
    const art = [0, 1].flatMap(i => [1, 3, 5, 7].map(y =>
      front.find(q => q.c[0] === X - 1 + 2 * i && q.c[1] === y)));
    if (!art.every(Boolean)) continue;
    for (const q of stack) removed.add(q);
    scaffold(X, Z - 1, art, quads, picture, prepare);
  }
  return quads.filter(q => !removed.has(q));
}

function scaffold(X, Z, art, quads, picture, prepare) {
  const crop = (index, l, t, r, b) => {
    const [u, v] = art[index].uv[0].map(Math.round);
    return [u + l, v + t, u + r, v + b];
  };
  // Sample inside the painted wood and rope. Expand narrow crops before mip generation.
  const post = crop(2, 1, 1, 8, 31), timber = crop(3, 10, 0, 29, 10);
  const boards = crop(1, 10, 2, 24, 26), tread = crop(4, 1, 1, 31, 7);
  const hatch = crop(5, 0, 13, 14, 30), iron = crop(5, 10, 11, 13, 13);
  const cord = crop(6, 4, 0, 6, 8);
  const beam = beamBuilder(quads, picture, prepare, X, Z);
  // The stairs and four feet stay within the original obstruction.
  for (const x of [-1.61, 1.61]) {
    for (const z of [-1.68, .55]) beam([x, 0, z], [x, 1.34, z], .34, .34, post);
    beam([x, 1.18, -1.91], [x, 1.18, .81], .38, .29, boards);
    beam([x, .24, -1.61], [x, 1.12, -.64], .2, .22, post);
  }
  for (const z of [-1.71, .56]) beam([-1.93, 1.18, z], [1.93, 1.18, z], .32, .38, timber);
  for (let i = 0; i < 9; i++) {
    const x = (i - 4) * .43;
    beam([x, 1.44, -1.95], [x, 1.44, .84], .421, .22, boards);
  }
  for (let i = 0; i < 3; i++) {
    const y = .35 + .39 * i, z = 1.77 - .4 * i;
    beam([-1.91, y, z], [-.49, y, z], .21, .42, tread);
  }
  for (const x of [-1.76, -.64]) {
    beam([x, 0, 1.82], [x, .25, 1.82], .21, .31, post);
    beam([x, .12, 1.83], [x, 1.27, .63], .16, .2, post);
  }
  // The blocked edge continues in front of the platform, including the decorative steps.
  // Show the boundary from both sides and keep the alley between the scaffolds open.
  const stakes = [-1.84, -.43, 1.84];
  for (const x of stakes) {
    beam([x, 0, 1.87], [x, 1.52, 1.87], .18, .19, post);
    for (const y of [.65, 1.28, 1.52])
      beam([x, y - .05, 1.87], [x, y + .05, 1.87], .23, .23, iron);
  }
  for (const [a, b] of [[stakes[0], stakes[1]], [stakes[1], stakes[2]]]) {
    for (const y of [.65, 1.28]) {
      const point = t => [a + (b - a) * t, y - (b - a) * .33 * t * (1 - t), 1.87];
      for (let i = 0; i < 4; i++) beam(point(i / 4), point((i + 1) / 4), .074, .076, cord);
    }
  }
  for (const x of [-1.84, 1.84])
    beam([x, 1.24, .65], [x, 1.24, 1.87], .12, .13, timber);
  beam([.63, 1.59, -1.35], [.63, 1.59, .12], 1.41, .08, hatch);
  for (const x of [.19, 1.07]) beam([x, 1.65, -1.39], [x, 1.65, -1.02], .13, .05, iron);

  const z = -.61;
  beam([-1.63, 1.55, z], [-1.63, 7.61, z], .48, .5, post);
  beam([-1.9, 7.49, z], [1.68, 7.49, z], .46, .56, boards);
  beam([-1.56, 5.82, z], [-.07, 7.34, z], .31, .33, post);
  beam([-1.63, 1.58, -1.79], [-1.63, 2.91, z], .24, .22, post);
  for (const [x, y] of [[-1.63, 7.49], [-1.63, 5.92], [-.18, 7.49]])
    beam([x, y, z - .31], [x, y, z + .31], .119, .119, iron);

  for (const x of [.5, .63, .76])
    beam([x, 7.21, z], [x, 7.76, z], .102, .61, cord);
  beam([.63, 4.89, z], [.63, 7.29, z], .102, .102, cord);
  for (let i = 0; i < 4; i++) {
    const y = 4.82 + .09 * i;
    beam([.63, y, z], [.63, y + .09, z], i % 2 ? .21 : .24, .22, cord);
  }
  const point = a => [.63 + .296 * Math.sin(a), 4.43 + .45 * Math.cos(a), z];
  const extend = (u, v) => u.map((c, i) => c + (c - v[i]) * .09);
  for (let i = 0; i < 12; i++) {
    const a = point(i * Math.PI / 6), b = point((i + 1) * Math.PI / 6);
    beam(extend(a, b), extend(b, a), .094, .094, cord);
  }
}

// At 5/e124 VR stands the whole gable on the last row, leaving five blocked
// rows of bare paving. Restore the footprint without touching either alley.
export function alley(grid, quads, prepare) {
  for (let z = 50; z <= 55; z++) for (let x = 84; x <= 85; x++) {
    if (grid.tile(x, z, 2) !== 16 + 8 * (z - 50) + 2 * (x - 84) || grid.anyPassable(x, z)) return quads;
  }
  const column = (x, z) => [1, 3, 5, 7, 9, 11].map(y =>
    quads.find(q => q.solid && q.c[0] === x && q.c[1] === y && q.c[2] === z));
  // A complete City_TileB gable and a pair of matching half-timbered bays.
  // The original door and window were split across two unrelated side walls.
  const gable = [31, 33, 35].map(x => column(x, 18));
  const bays = [171, 173].map(x => column(x, 96));
  const roof = column(175, 100)[5];
  if (!roof || ![...gable, ...bays].flat().every(Boolean)) return quads;
  const out = quads.filter(q => {
    const [x, , z] = q.c;
    return !(x >= 168 && x <= 172 && z >= 100 && z <= 112);
  });
  const wall = (x, z, dx, dz, pattern) => {
    for (const panel of pattern) {
      for (const q of panel) {
        const p = q.p.map(([u, y]) => [x + dx * (u - q.c[0]), y, z + dz * (u - q.c[0])]);
        out.push(prepare({ ...q, p, n: [-dz, 0, dx] }));
      }
      x += 2 * dx;
      z += 2 * dz;
    }
  };
  wall(168, 101, 0, 1, [...gable, ...gable]);
  wall(172, 111, 0, -1, [...gable, ...gable]);
  wall(171, 100, -1, 0, bays);
  wall(169, 112, 1, 0, bays);
  for (let x = 169; x <= 171; x += 2) for (let z = 101; z <= 111; z += 2) {
    const p = [[x-1,12,z-1], [x-1,12,z+1], [x+1,12,z+1], [x+1,12,z-1]];
    out.push(prepare({ ...roof, p, n: [0, 1, 0] }));
  }
  // Across the lane the same clipped edge repeats once per tile. Keep the
  // opening at (87,50), including the threshold next to the ambush at e128.
  for (const q of out) {
    const [x, y, z] = q.c;
    if (!q.solid || x !== 174 || q.n[0] !== -1 || z < 97 || z > 115 || z === 101) continue;
    const panel = z < 101 ? bays[(z - 97) / 2] : z < 115 ? gable[((z - 103) / 2) % 3] : bays[0];
    if (panel?.[(y - 1) / 2]) q.uv = panel[(y - 1) / 2].uv;
  }
  return out;
}

// At masonry corners VR promoted six City_TileB lights to solid towers. Uncover
// the walls behind each tower and reuse the matching freestanding light's art.
export function lampSites(grid, quads, prepare, removed) {
  const sites = new Map();
  const paving = quads.find(q => q.solid && q.n[1] === 1 && q.c[0] === 193 && q.c[1] === 0 && q.c[2] === 41);
  if (!paving) return sites;
  // Wall normals point towards the lamp. The adjacent course supplies the missing stone.
  for (const [x, z, height, normals] of [
    [71, 5, 4, [[-1, 0], [0, 1]]], [31, 47, 12, [[-1, 0], [0, -1]]],
    [78, 41, 6, [[-1, 0]]], [57, 47, 6, [[1, 0]]],
    [70, 65, 6, [[1, 0]]], [73, 67, 6, [[-1, 0]]],
  ]) {
    const id = grid.tile(x, z, 2);
    if ((id !== 126 && id !== 127) || grid.anyPassable(x, z) ||
        grid.tile(x, z - 1, 2) !== id - 8 || grid.tile(x, z - 2, 2) !== id - 16) continue;
    const X = 2 * x + 1, Z = 2 * z + 1;
    const donor = id === 127 ? 35 : 153; // (17,12) and (76,12)
    const front = quads.filter(q => !q.solid && !q.detail && q.n[2] === 1 && q.c[0] === donor && q.c[2] === 25)
      .sort((a, b) => a.c[1] - b.c[1]);
    if (front.length !== 3) continue;
    const tower = quads.filter(q => q.solid && q.c[1] <= height &&
      q.c[0] === X + q.n[0] && q.c[2] === Z + q.n[2]);
    if (tower.length !== 1 + (4 - normals.length) * height / 2 ||
        !tower.some(q => q.n[1] === 1 && q.c[1] === height)) continue;
    const backing = [];
    for (const [nx, nz] of normals) {
      const dx = nz ? 2 : 0, dz = nx ? (x === 71 ? -2 : 2) : 0;
      for (const q of quads) {
        if (q.solid && q.n[0] === nx && q.n[2] === nz && q.c[0] === X - nx - dx &&
            q.c[2] === Z - nz - dz && q.c[1] > 0 && q.c[1] < height) {
          backing.push(prepare({ ...q, p: q.p.map(([u, y, v]) => [u + dx, y, v + dz]) }));
        }
      }
    }
    if (backing.length !== normals.length * height / 2) continue;
    for (const q of tower) removed.add(q);
    const p = paving.p.map(([u, y, v]) => [u + X - 193, y, v + Z - 41]);
    quads.push(prepare({ ...paving, p }), ...backing);
    sites.set(x + z * grid.w, front);
  }
  return sites;
}

// Reserve the original tiles before VR packs the atlas. Several parts of the
// forge are buried inside a solid or composited with the black street autotile.
export function cityArt({ grid, requestComposite }) {
  const tiles = new Map();
  for (const [right, from, to] of [[33,19,27], [29,34,39]]) {
    for (let x = 26; x <= right; x++) for (let z = from; z <= to; z++) {
      const id = grid.tile(x,z,2);
      if (id && !tiles.has(id)) tiles.set(id, requestComposite([id],0,true));
    }
  }
  return id => {
    const { atlas, i } = tiles.get(id);
    const [l,t,r,b] = atlas.uv(i);
    const u = Math.round(l*atlas.W), v = Math.round((1-t)*atlas.H);
    const w = Math.round(r*atlas.W), h = Math.round((1-b)*atlas.H);
    return [[u,v],[u,h],[w,h],[w,v]];
  };
}

// The smithy and adjoining steps are a single City_TileB panel. VR folds the
// same hearth and stair across all the sides of several stacked boxes.
export function forge(grid, input, picture, prepare, art) {
  if (!art || grid.w !== 102 || grid.h !== 72) return input;
  for (let x = 26; x <= 33; x++) for (let z = 19; z <= 27; z++) {
    if (x === 26 && z === 27) continue;
    if (grid.tile(x,z,2) !== 128 + (z-19)*8 + x-26) return input;
    if (z >= 26 && grid.anyPassable(x,z)) return input;
  }
  const quads = input.filter(q => {
    const [x,,z] = q.c;
    return q.solid || q.detail || q.atlas !== 0 || z < 46 || z > 56 ||
      !(x > 52 && x < 62 || x > 66 && x < 68 && z > 54);
  });
  const beam = beamBuilder(quads,picture,prepare);
  const crop = (id,l=0,t=0,r=32,b=32) => {
    const [u,v] = art(id)[0];
    return [u+l,v+t,u+r,v+b];
  };
  const box = (x,z,lo,hi,w,d,uv) => beam([x,lo,z],[x,hi,z],w,d,uv);
  const stone = crop(161,6,8,28,30), wood = crop(176,5,0,15,28);
  const trim = crop(160,24,9,30,19), roof = crop(136,0,13,32,31);
  // Recess the workbench. The main flue and roof follow the original panel.
  for (let i = 0; i < 4; i++) for (let j = 0; j < 6; j++) {
    box(53+2*i,51.14,1+2*j,Math.min(12,3+2*j),2,1.95,crop(176-8*j+(i===3 ? 0 : i)));
  }
  for (const x of [52.3,59.7]) {
    box(x,53,1,6.2,.55,.55,wood);
    beam([x,4.68,53],[x,6.22,52.05],.25,.26,wood);
  }
  box(56,52.63,6.16,6.48,8,1.87,trim);
  // e158 is a collectible at (57,0,55). Its picture must stay in front of
  // the hearth even though the hand-painted tools partly cover the coals.
  box(56,53.14,0,3.6,4,1.44,stone);
  const front = (x,y,width,h,uv) => quads.push(prepare({
    ...picture([x,y,53.875],[1,0,0],[0,1,0],[0,0,1],width,h,uv,0),
    detail: true, decal: true, both: false, lampGain: 1,
  }));
  for (const i of [0,1]) {
    const x = 55.5+2*i, w = i ? 1 : 3, r = i ? 10 : 32;
    front(x,.45,w,.62,crop(193+i,0,0,r,9));
    front(x,1.07,w,2.53,crop(185+i,0,0,r,32));
  }
  box(56,52.35,3,6.15,1.88,.6,stone);
  beam([56,4.28,52.12],[56,3.57,55.68],4.28,.28,roof);
  box(56,55.63,3.27,3.53,4.36,.29,wood);
  // The anvil sits between the fire and the shop stair.
  const iron = crop(186,25,7,31,10);
  box(59,53.91,1,1.25,1.24,.97,iron);
  box(59,53.91,1.25,1.75,.6,.57,iron);
  box(59,53.91,1.75,2.1,1.67,.82,iron);

  for (const q of quads) {
    if (!q.solid || q.n[1]) continue;
    const [x,y,z] = q.c;
    if ((x === 63 || x === 65) && z === 56) q.uv = art(197 + (x-63)/2 - 8*((y-1)/2));
    if (x === 62 && z === 55) q.uv = art(161);
  }
  for (let i = 0; i < 6; i++) {
    box(67,55,Math.max(1,i*2),2*i+2,2,2,crop(199-8*i,0,0,i<3 ? 26 : 32,32));
    box(61,53,Math.max(1,i*2),2*i+2,2,2,i ? crop(196-8*i) : stone);
  }
  for (let i = 0; i < 5; i++) {
    const h = 1.25+i*.32;
    box(60.2+i*.4,55,1,h,.4,1.98,stone);
    box(60.2+i*.4,55.83,h,h+1.1,.11,.12,trim);
  }
  beam([60,2.17,55.83],[62,3.77,55.83],.16,.22,wood);
  box(64.97,56.08,2.37,2.57,6,.28,trim);
  box(64.97,56.08,3.65,3.82,6,.23,wood);
  for (let x = 62; x < 68; x += .65) box(x,56.08,2.57,3.65,.1,.12,trim);
  return quads;
}

// Both elevated galleries run all the way to the houses. VR kept their six
// middle courses but folded the end tiles into the houses' side walls.
export function gallery(grid, group, row, quads, picture, prepare) {
  if (grid.w !== 102 || grid.h !== 72 || grid.tile(42,row,2) !== 122 ||
      grid.tile(49,row,2) !== 125 || group.length !== 42) return false;
  const courses = [1,3,5].map(y => group.find(q => q.c[1] === y && q.n[2] === 1));
  if (!courses.every(Boolean)) return false;
  const z = row*2+1;
  const beam = beamBuilder(quads,picture,prepare);
  const material = courses.map(q => {
    const [u,v] = q.uv[0].map(Math.round);
    return [u,v,u+32,v+32];
  });
  const [u,v] = material[0], wood = [u+6,v+22,u+20,v+30];
  for (let x = 85; x < 100; x += 2) {
    for (let j = 0; j < 3; j++) beam([x,3+2*j,z],[x,5+2*j,z],2,2,material[j]);
  }
  for (const x of [86.2,97.8]) {
    beam([x,0,z],[x,3,z],.4,.4,wood);
    for (const dx of [-1,1]) beam([x,2.32,z],[x+dx,3.03,z],.16,.24,wood);
  }
  for (const sign of [-1,1]) {
    const side = z+sign;
    for (const y of [3.13,4.58,6.06]) beam([84,y,side],[100,y,side],.19,.22,wood);
    for (let x = 84.2; x < 100; x += 3.9) {
      beam([x,3,side],[x,6.18,side],.23,.26,wood);
      for (const dx of [-1,1]) if (x+dx>84 && x+dx<100) {
        beam([x,5.21,side],[x+dx,6.01,side],.17,.2,wood);
      }
    }
  }
  return true;
}
