// Western trail in the Nameless Forest. The VR slope is the right length
// and gradient but starts one entire plateau (20 blocks) too high. The two
// short ramps at its ends then climb 18 and drop 22 blocks in a single tile.
// Follow the original path between the level approaches at z=60 and z=96.
const rows = [
  [27,38],[27,38],[27,36],[27,36],[27,35],[29,35],[30,30],
  [27,34],[27,33],[27,32],[27,31],[27,31],[27,31],[29,31],
  [26,31],[26,30],[26,29],[26,29],
];
const original = z => 40-(z-60)*22/36;
// BattleFooting checks the entire spider and every intervening column.
// Keep a level landing around e75, facing both ways. A slight inset below
// 2 avoids half-block ties on the four final southbound steps.
const landing = 1.96;
const height = z => z < 82 ? 20+(z-60)*(landing-20)/22 :
  z <= 92 ? landing : landing-(z-92)*(landing+2)/4;
const onTrail = (x,z) => {
  const row=rows[Math.floor(z/2)-30];
  return row && x>=row[0]*2 && x<(row[1]+1)*2;
};

export function descent(grid, quads, picture, prepare, {paint}) {
  if (grid.tile(30,36,0)!==1622 || grid.tile(29,43,2)!==762 ||
      grid.tile(27,48,0)!==3684 || !grid.anyPassable(29,43)) return quads;
  const root=paint(3,-3,292), trunk=paint(3,-1,292), top=paint(3,5,292);
  if (!root || !trunk || !top) return quads;
  const floors=new Map(), changed=new Map();
  for (const q of quads) {
    const [x,y,z]=q.c;
    if (x<51 || x>79 || z<59 || z>97 || !q.solid || q.atlas!==0 || q.n[1]!==1) continue;
    floors.set(z*280+x,y);
    if (!onTrail(x,z)) continue;
    // The small eastern landing and the two ends are separate VR surfaces.
    const expected=z===61 && x<58 ? 29.08 : z===95 && x<56 ? 8.92 :
      x>=65 && x+z<=144 && z>=75 && z<=79 ? 20 : original(z);
    if (Math.abs(y-expected)>.03) return quads;
    changed.set(q,q.p.map(([x,,z])=>[x,height(z),z]));
  }
  if (changed.size!==119) return quads;
  for (let x=55; x<=77; x+=2) if (floors.get(59*280+x)!==20) return quads;
  for (let x=53; x<=59; x+=2) if (floors.get(97*280+x)!==-2) return quads;

  // Bring the painted trees and the web down with their bases. The spider
  // itself is controlled by e75. Do not cover its only trigger at (29,43).
  const art=[[60,61,39.08],[72,65,36.63],[59,85,24.72],[62,87,23.43],[58,95,18.61]];
  const remove=new Set();
  for (const q of quads) {
    const [x,,z]=q.c;
    if (x<52 || x>78 || z<60 || z>96 || q.detail || q.atlas!==0) continue;
    const sprite=!q.solid && art.find(([u,v])=>x===u && z===v);
    if (sprite) changed.set(q,q.p.map(([a,b,c])=>[a,b-sprite[2]+height(z),c]));
    if (q.solid && q.n[1]===0 && (onTrail(x+.1*q.n[0],z+.1*q.n[2]) ||
        onTrail(x-.1*q.n[0],z-.1*q.n[2]))) remove.add(q);
  }
  // Re-line only the exposed faces. Neighbouring canopies and all the
  // original passability masks, including the two sides of the web, stay put.
  const lining=[];
  for (const q of changed.keys()) {
    if (!q.solid) continue;
    const [x,,z]=q.c;
    for (const [a,b] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      const u=x+2*a, v=z+2*b;
      if (onTrail(u,v) || v===59 || v===97) continue;
      const end=floors.get(v*280+u);
      if (end===undefined) return quads;
      const start=Math.floor(height(z+b+Math.abs(a)));
      for (let y=start; y<end; y+=2) {
        const mat=y===start ? root : y+2>=end ? top : trunk;
        lining.push(prepare({...picture([x+a,y,z+b],[-b,0,a],[0,1,0],[-a,0,-b],
          2,Math.min(2,end-y),mat,0),solid:true}));
      }
    }
  }
  return quads.filter(q=>!remove.has(q))
    .map(q=>changed.has(q)?prepare({...q,p:changed.get(q)}):q).concat(lining);
}

// Tiles 382 and 390 draw a vine ladder on a 45-degree face. Its half-block
// intersections occasionally round down instead of up (notably at 74 and
// 79), introducing two-block risers. Keep the joins fixed and choose the
// upper half consistently along the entire flight.
export function vines(grid, quads, prepare, {limb,crown}, bark, green) {
  const eastern=quads.filter(q=>q.solid && q.atlas===0 && q.n[1]===1 &&
    q.c[0]===201 && q.c[2]>144 && q.c[2]<162);
  if (eastern.length!==9 || !eastern.every(q=> {
    const row=(q.c[2]-1)/2;
    return grid.tile(100,row,2)===(row===80?390:382) &&
      q.p.every(([,y,z])=>Math.abs(y+z-162)<.001);
  })) return quads;
  const slopes=new Set(eastern);
  for (let i=0; i<quads.length; i++) if (slopes.has(quads[i])) {
    const q=quads[i], p=q.p.map(([x,y,z])=>[x,y+(z>144 && z<162 ? .001 : 0),z]);
    quads[i]=prepare({...q,p});
  }
  for (const s of [-1,1]) {
    const x=201+s*.89;
    const guide=[[x,18.16,143.84,.086]];
    for (let k=1; k<9; k++) {
      const z=144+2*k;
      guide.push([x+s*.084*(k%2?1:-1),162.08-z,z,.074]);
    }
    guide.push([x,.07,162,.055]);
    limb(guide,green,6);
    for (let k=s+2; k<9; k+=3) {
      const [u,h,z]=guide[k];
      limb([[u,h,z,.061],[u+s*.36,h+.13,z+.25,.055],
        [u+s*.73,h-.52,z+.56,.033]],bark);
      crown(u+s*.44,h-.06,z+.3,.31,.16,.28,green,.04*s);
    }
    // Short vine on the southern bank. Leave the jump strips to either
    // side untouched (region 8, CE195).
    if (grid.tile(121,132,2)===382 && grid.tile(121,133,2)===390) {
      const v=243+s*.89;
      limb([[v,-1.92,264.03,.076],[v-s*.09,-1.93,265.93,.085],
        [v,-3.93,268.03,.08]],green,6);
    }
  }
  return quads;
}
