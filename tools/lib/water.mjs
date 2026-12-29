// VXTileA5/1544 is transparent over the parallax river. VR counts it as a
// solid retaining wall, sometimes twelve blocks high, including the broken
// ends of the bridge planks. Only alter the visible shell. Keep every solid,
// arrival height and obstacle (including holes in the bridge) as analysed.
const NO_TOP = -2147483648;
function riverMask(grid,x,z) {
  return grid.tile(x,z,0) === 1544 && !grid.tile(x,z,1)
    && [0,867,868,876,883,884].includes(grid.tile(x,z,2));
}

export function riverEdges(M,faces,free,tops,quads) {
  const { grid } = M;
  if (M.parKind !== 'water' || ![31,108].includes(grid.map.__id)) return;
  const cut = new Set();
  for (let i=0; i<tops.length; i++) {
    if (tops[i] === NO_TOP && riverMask(grid,i%grid.w,Math.floor(i/grid.w))) cut.add(i);
  }
  if (!cut.size) return;
  let keep = 0;
  const shell = new Map(), sides = new Map();
  for (const f of faces) {
    const x = f.x>>1, z = f.z>>1, i = x+z*grid.w;
    if (cut.has(i)) {
      if (f.d === 1) shell.set(f.x + f.z*2*grid.w, f.y);
      continue;
    }
    faces[keep++] = f;
    if (grid.map.__id === 108 && f.y === 0 && (f.d === 4 || f.d === 5) && f.layers.length === 1) {
      // The north arm has horizontal boards painted on just the inner
      // half of tiles 869/871. On the vertical lip use that half twice.
      const west = f.d === 5 && grid.tile(x,z,2) === 869 && cut.has(i-1);
      const east = f.d === 4 && grid.tile(x,z,2) === 871 && cut.has(i+1);
      const part = f.layers[0];
      if ((west || east) && part.atlas === 0) {
        const other = sides.get(i);
        if (!other) sides.set(i,part);
        else {
          const delta = part.uv[0][0]-other.uv[0][0];
          if (Math.abs(Math.abs(delta)-16) < .01) {
            if ((delta>0) === west) other.uv = part.uv;
            else part.uv = other.uv;
          }
        }
      }
    }
    if (f.d !== 1 || !f.layers.length || tops[i] !== f.y) continue;
    // The hidden walls previously concealed these edges. Cap them with the
    // adjacent deck's own grain and a low rail over the impassable border.
    const texture = f.layers.at(-1);
    const deck = grid.tile(x,z,2) === 875;
    // A quarter of 875 contains two planks separated by alpha-cut gaps.
    // Crop one strip of heartwood, turning it to run along a horizontal rail.
    const [u,v] = texture.uv[0];
    const post = deck ? [[u+1,v],[u+1,v+16],[u+7,v+16],[u+7,v]] : texture.uv;
    const beam = deck ? [post[0],post[3],post[2],post[1]] : texture.uv;
    const add = (p,n,uv=post) => free.push({ o:[f.x,f.y,f.z], p,n, atlas:texture.atlas, uv, both:true });
    for (const sign of [-1,1]) {
      const edge = (sign+1)/2;
      if ((f.z&1) === edge && cut.has(i+sign*grid.w)) {
        const panel = (a,b,l=0,r=1,w=edge,uv=beam) =>
          add([[l,a,w],[l,b,w],[r,b,w],[r,a,w]],[0,0,1],uv);
        panel(1, deck ? .55 : 2*M.OPEN_LEVEL-f.y);
        if (!deck) continue;
        const w = edge+.06*sign;
        panel(2.07,1.88,0,1,w);
        panel(1.47,1.35,0,1,w);
        add([[0,2.07,w-.08],[0,2.07,w+.08],[1,2.07,w+.08],[1,2.07,w-.08]],[0,1,0],beam);
        if (f.x%4 === 1 || !cut.has(i+sign*grid.w+1) && (f.x&1)) {
          const low = 2*M.OPEN_LEVEL-f.y;
          const a = w-.11, b = w+.11;
          panel(2.22,low,.37,.63,a,post);
          panel(2.22,low,.37,.63,b,post);
          for (const u of [.37,.63]) add([[u,2.22,a],[u,low,a],[u,low,b],[u,2.22,b]],[1,0,0]);
          add([[.37,2.22,a],[.37,2.22,b],[.63,2.22,b],[.63,2.22,a]],[0,1,0]);
        }
      }
      if ((f.x&1) === edge && x+sign>=0 && x+sign<grid.w && cut.has(i+sign)) {
        const low = 2*M.OPEN_LEVEL-f.y;
        add([[edge,1,0],[edge,low,0],[edge,low,1],[edge,1,1]],[1,0,0]);
      }
    }
  }
  faces.length = keep;
  // A boat inside the old retaining wall would be culled as buried. Attach
  // its skin to the existing shell, keeping every vertex at the waterline.
  const shown = new Set(free.map(q=>q.uv));
  for (const q of quads) {
    if (q.brokenDeck && grid.map.__id === 108) {
      if (shown.has(q.uv)) continue;
      const [cx,cz,gap] = q.brokenDeck;
      const x = Math.floor(q.c[0]);
      const y = tops[cx + cz*grid.w];
      if (y === NO_TOP || !cut.has(cx + gap*grid.w)) continue;
      const edge = gap < cz ? 2*cz : 2*cz+1;
      free.push({o:[x,y,edge], p:q.p.map(([u,v,w])=>[u-x,v-y,w-edge]),
        n:q.n, atlas:q.atlas, uv:q.uv, both:q.both, lampGain:q.lampGain});
      continue;
    }
    if (!q.hull || shown.has(q.uv)) continue;
    const x = Math.floor(q.c[0]), z = Math.floor(q.c[2]);
    const y = shell.get(x + z*2*grid.w);
    if (y === undefined) continue;
    free.push({o:[x,y,z], p:q.p.map(([u,v,w])=>[u-x,v-y,w-z]), n:q.n, atlas:q.atlas, uv:q.uv, both:true});
  }
  return true;
}

// Fixed river events only. Give a dinghy its real hollow hull and stretch the
// existing sail across one curved sheet. This keeps both high and low views
// legible. All material is cut out of that event's own atlas rectangle.
export function riverBoat(M, f, quads) {
  const { ev, g, info, ax, ay } = f;
  const id = M.grid.map.__id;
  if (M.parKind !== 'water' || ![31,32,107,304].includes(id)) return false;
  if (!M.empty[ev.x+ev.y*M.grid.w] && !(id === 31 && riverMask(M.grid,ev.x,ev.y))) return false;
  const post = g.character_name === '!Other3' && g.character_index === 4 && g.direction === 8
    && info.fw === 32 && info.fh === 64;
  const sail = g.character_name === '!$_boat2';
  if (!post && !(sail ? info.fw === 132 && info.fh === 192
             : g.character_name === '!$_boat' && info.fw === 64 && info.fh === 48)) return false;

  // Only the fixed dinghy at the quay. The moving return boat on 107 is an entity.
  const quay = id === 31 && ev.id === 3 || id === 32 || id === 304;
  const angle = quay || post ? 0 : (ev.id*2.39) % Math.PI;
  const c = Math.cos(angle), s = Math.sin(angle);
  const x = ev.x*2+1, z = ev.y*2+1;
  const y = M.OPEN_LEVEL*2;
  // At the high quay a passenger on the upper step has to see the boat
  // over the lip of the cliff. Put it at the end of the lower landing.
  const reach = quay && -y > 2 ? -y*.62 : 0;
  const point = (a,b,d) => [x+a*c-d*s,y+b,z+a*s+d*c+reach];
  function face(p, [l,t,r,b]) {
    const [a,e,,f] = p;
    const u=f[0]-a[0], v=f[1]-a[1], w=f[2]-a[2];
    const i=e[0]-a[0], j=e[1]-a[1], k=e[2]-a[2];
    const n=[j*w-k*v,k*u-i*w,i*v-j*u];
    quads.push({p,n, uv:[[ax+l,ay+t],[ax+l,ay+b],[ax+r,ay+b],[ax+r,ay+t]],
      atlas:2, solid:false, both:true, detail:true, hull:true});
  }
  function timber(u,d,width,bottom,top,texture) {
    const ring = h => [[-1,-1],[-1,1],[1,1],[1,-1]].map(([a,b])=>point(u+a*width,h,d+b*width));
    const a=ring(top), b=ring(bottom);
    for (let i=0; i<4; i++) {
      const j=(i+1)%4;
      face([a[i],b[i],b[j],a[j]],texture);
    }
    face(a,texture);
  }
  if (post) {
    // The pair of mooring piles flank the ladder. Keep the painted wet feet.
    timber(0,0,.29,-.06,1.03-y,[11,20,20,34]);
    face([point(-1,4,0),point(-1,0,0),point(1,0,0),point(1,4,0)],[0,0,32,64]);
    return true;
  }
  const planks = sail ? [50,171,94,179] : [19,15,28,30];
  const trim = sail ? [48,166,63,170] : [16,9,38,12];
  const wall = sail ? [10,164,121,184] : [16,27,48,37];
  const half = sail ? 3.9 : 1.91, beam = sail ? 1.23 : .69, high = sail ? 1.42 : .82;
  // Longitudinal stations: bow rises and narrows, stern ends at a transom.
  const stations = [[-1,.04,.32],[-.7,.78,.08],[-.25,1,0],[.5,.95,.03],[1,.74,.15]];
  const edge = ([u,w,h], side, scale, rise) => point(half*u*scale, rise+h, beam*w*scale*side);
  for (let j=1; j<stations.length; j++) {
    const a=stations[j-1], b=stations[j];
    for (const sign of [-1,1]) {
      const rim = (q,scale=1) => edge(q,sign,scale,high);
      const keel = q => point(half*q[0]*.85,-.06,beam*q[1]*.72*sign);
      face([rim(a),keel(a),keel(b),rim(b)],wall);
      face([rim(a,.89),rim(a),rim(b),rim(b,.89)],trim);
      face([rim(a,.89),edge(a,sign,.8,.2),edge(b,sign,.8,.2),rim(b,.89)],planks);
    }
    const deck = sail ? high-.08 : .32;
    face([edge(a,-1,.88,deck),edge(a,1,.88,deck),edge(b,1,.88,deck),edge(b,-1,.88,deck)],planks);
  }
  for (const q of [stations[0],stations.at(-1)]) {
    const end = sign => point(half*q[0]*.85,-.06,beam*q[1]*.72*sign);
    face([edge(q,-1,1,high),end(-1),end(1),edge(q,1,1,high)],wall);
  }
  if (sail) {
    // Split at the mast. A single painted face remains visible from both
    // sides, without the second perpendicular sail through the rigging.
    const cloth=(u,v) => point((u-66)/16,high-.12+(166-v)/16,.52*Math.sin(Math.PI*u/132));
    for (let u=0; u<132; u+=22)
      face([cloth(u,0),cloth(u,166),cloth(u+22,166),cloth(u+22,0)],[u,0,u+22,166]);
  } else {
    for (const u of [-.91,.56])
      face([point(u-.15,.68,-.58),point(u-.15,.68,.58),point(u+.15,.68,.58),point(u+.15,.68,-.58)],trim);
  }
  if (reach) {
    // 31/e3: the action still starts at the top of the ladder.
    const side = (u,b) => point(u,b,-reach-.84);
    for (let b=.96; b<.6-y; b+=.58)
      face([side(-.46,b+.1),side(-.46,b),side(.46,b),side(.46,b+.1)],planks);
    const count = Math.ceil(reach/.45);
    for (let j=0; j<count; j++) {
      const a = -.84-reach+j*reach/count, b = a+reach/count-.019;
      face([point(-.82,.52,a),point(-.82,.52,b),point(.82,.52,b),point(.82,.52,a)],planks);
    }
    for (const sign of [-1,1]) {
      timber(sign*.54,-reach-.84,.079,.46,1-y,trim);
      timber(sign*.73,-1.02,.089,-.06,1.08,trim);
      const beam = (h,d) => point(sign*.73,h,d);
      face([beam(.52,-reach-.84),beam(.28,-reach-.84),beam(.28,-.84),beam(.52,-.84)],wall);
      // The heavy lines run back to the original two mooring piles.
      const rope = (t,h) => point(sign*(4-2.6*t),(.59-y)*(1-t)+.88*t-.24*Math.sin(t*Math.PI)+h,
                                    -reach*(1-t));
      for (let j=0; j<4; j++) {
        const a=j/4,b=a+.25;
        face([rope(a,.06),rope(a,-.06),rope(b,-.06),rope(b,.06)],trim);
      }
    }
  }
  return true;
}
