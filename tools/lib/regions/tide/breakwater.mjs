// Add to the existing skiffs, clams and timber walks. Nothing here
// changes the waterline, the repaired decks or the lift jambs.
export function breakwater(id,grid,quads,kit,prepare) {
  if (!grid?.tile || !quads.length) return;
  if (id===28) shellBank(grid,kit);
  if (id===11) outerHarbour(grid,quads,kit,prepare);
}

function shellBank(grid,kit) {
  if (grid.tile(4,11,0)!==7960 || grid.tile(24,13,2)!==173 || grid.tile(3,15,0)!==2960) return;
  const {paint,limb,crown,turned,face}=kit;
  const nacre=paint(35,4,11,14,20,18,24), rose=paint(61,4,17,8,20,12,24);
  const copper=paint(25,4,17,26,8,30,12), violet=paint(43,0,41,20,14,24,18);
  const stem=paint(17,4,41,14,14,18,18), leaf=paint(61,4,37,26,14,30,18);
  if (!nacre || !rose || !copper || !violet || !stem || !leaf) return;

  // The small, open pearl shells on the sand sit beneath the remains
  // of much larger spiral shells, half buried in the edge of the reef.
  for (const [x,z,turn,k,lip] of [[22,19,.67,1,rose],[43,45,2.52,.73,violet],[56,15,-1.2,.51,copper]]) {
    const s=Math.sin(turn), c=Math.cos(turn);
    function point(i,d=0,w=1) {
      const angle=i*Math.PI/9, r=.57*Math.exp(.066*i);
      const u=k*r*Math.cos(angle), v=k*d*(.17+r*.24);
      return [x+u*c-v*s,7.76*k+2+k*r*Math.sin(angle),z+u*s+v*c,k*w*(.28+r*.43)];
    }
    limb(Array.from({length:36},(_,i)=>point(i)),nacre,8);
    for (let i=4;i<35;i+=2) {
      const p=point(i);
      const a=i*Math.PI/9, t=Math.sin(a), u=Math.cos(a);
      const rib=(h,d)=>[p[0]+p[3]*(h*u*c-d*s),p[1]+p[3]*h*t,
        p[2]+p[3]*(h*u*s+d*c),p[3]*.104];
      limb([rib(-.41,.95),rib(.46,.9),rib(.98,.11),rib(.58,-.87)],lip,6);
    }
    for (const side of [-1,1]) {
      crown(x+2.1*side,4.25,z,2.85,1.54*k,1.86,stem,side*.72);
      crown(x+.7*side,5.34,z+.82,1.96,1.63*k,1.44,copper,side*.42);
    }
  }

  // Luminous air bladders at the foot of each fork.
  function pearl(x,y,z,r) {
    turned(x,z,y-r,.016,[[y-.41*r,r,rose]]);
    for (let i=0;i<8;i++) {
      const a=(i+.5)*Math.PI/4, s=Math.sin(a), c=Math.cos(a);
      const w=r*Math.cos(Math.PI/8);
      face([x+w*s,y-.41*r,z+w*c],[c,0,-s],[0,1,0],[s,0,c],
        2*r*Math.sin(Math.PI/8),.82*r,nacre,true);
    }
    turned(x,z,y+.41*r,r,[[y+r,.041,nacre]],nacre);
  }

  // Kelp growing towards the current over the western outlet.
  // All four transfers remain open right up to the edge of the map.
  for (const [x,z,s,h] of [[5,21,1,9],[11,22,1,6.7],[7,38,-1,8.2],[14,38,-1,6.2],
      [33,16,1,8.5],[29,39,-1,5.8],[51,15,1,7.4],[54,42,-1,6.5]]) {
    const p=(a,t,b,w)=>[x+a,3.71+t*h,z+s*b,w];
    pearl(...p(-.78,.33,1.22,.57));
    pearl(...p(.71,.64,2.51,.41));
    limb([p(0,0,0,.55),p(-.78,.33,1.22,.37),p(.71,.64,2.51,.22),
      p(-.21,.83,3.96,.13),p(.18,1,6.3,.041)],stem,6);
    for (const d of [-1,1]) {
      limb([p(-.78,.33,1.22,.22),p(1.65*d,.52,1.54,.39),
        p(2.26*d,.69,2.34,.24),p(2.1*d,.87,3.6,.031)],leaf,6);
      limb([p(.71,.64,2.51,.14),p(1.64*d,.76,3.55,.24),p(1.98*d,.84,5.58,.027)],leaf,6);
    }
  }
}

function outerHarbour(grid,quads,kit,prepare) {
  if (grid.tile(31,8,2)!==104 || grid.tile(61,39,0)!==1536 || grid.tile(51,31,2)!==673) return;
  const {paint,post,beam,limb,lamp}=kit;
  const oak=paint(17,0,11,1,18,8,26), russet=paint(95,6,31,26,8,30,12);
  const cloth=paint(139,6,35,8,8,12,12), iron=paint(92,7,7,20,20,24,24);
  const red=paint(95,6,31,14,20,18,24), gilt=paint(77,12,1,20,14,24,18);
  const flax=paint(139,6,37,26,26,30,30);
  if (!oak || !russet || !cloth || !iron || !red || !gilt || !flax) return;
  const panel=(a,b,c,d,[l,t,r,f])=>{
    const [x,y,z]=a.map((u,i)=>b[i]-u),[v,w,k]=a.map((u,i)=>d[i]-u);
    quads.push(prepare({p:[a,b,c,d],n:[y*k-z*w,z*v-x*k,x*w-y*v],
      uv:[[l,t],[l,f],[r,f],[r,t]],atlas:0,solid:false,detail:true,decal:true,both:true,lampGain:1}));
  };
  const line=(a,b,sag,r)=>{
    const p=t=>[a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t-4*sag*t*(1-t),
      a[2]+(b[2]-a[2])*t,r];
    limb([p(0),p(.33),p(.67),p(1)],flax);
  };

  // Stranded ketch beyond the eastern lift approach. Its bowsprit leans
  // towards the continuation of the pier. Leave the ladder at (51,31)
  // and the Dagon approach across rows 25–28 entirely untouched.
  const keel=91.32;
  const stations=[[88,.09,4.38],[92,2.71,3.31],[98,3.31,3.05],
    [105,3.58,3.14],[110,3.12,3.86],[114,2.16,4.43]];
  const section=([x,w,h],s)=>{
    const p=(d,y)=>[x,y,keel+s*w*d];
    return [p(.22,.22),p(.78,h*.41),p(1,h-.37),p(1,h),p(.86,h)];
  };
  for (const s of [-1,1]) {
    let last;
    for (const st of stations) {
      const row=section(st,s);
      if (last) for (let i=0;i<4;i++)
        panel(last[i],row[i],row[i+1],last[i+1],[iron,oak,russet,gilt][i]);
      limb([[...row[0],.16],[...row[1],.16],[...row[2],.14],[...row[3],.18]],russet);
      last=row;
    }
    const end=section(stations.at(-1),s);
    panel(end[0],end[3],[114,end[3][1],keel],[114,end[0][1],keel],oak);
    line([103,3.04,keel+s*3.39],[110.17,11.7,keel],.5,.046);
    line([99,12.37,keel],[110,3.68,keel+s*3.19],.96,.057);
  }
  for (let i=1;i<stations.length;i++) {
    const a=stations[i-1], b=stations[i];
    panel(section(a,-1)[4],section(a,1)[4],section(b,1)[4],section(b,-1)[4],oak);
  }
  line([88,4.28,keel],[99,14.1,keel],.83,.068);
  limb([[92,3.21,keel,.31],[88,4.3,keel,.22],[82,6.79,keel,.08]],oak,6);

  // Billowed sails seen against the open water, separate from the
  // original tattered canvas on the far western wrecks.
  for (const [x,z,h,angle] of [[100,keel,15.22,.55],[111,keel,11.71,-.54],[107,38,18.21,1.17]]) {
    const p=(u,t,b=0)=>[x+u*Math.cos(angle)-b*Math.sin(angle)-.073*t,
      t-u*.074,z+u*Math.sin(angle)+b*Math.cos(angle)];
    limb([[...p(0,.17),.54],[...p(0,h*.64),.33],[...p(0,h),.18]],oak,8);
    for (const [t,w,drop] of [[h*.84,h*.31,h*.25],[h*.56,h*.34,h*.18]]) {
      limb([[...p(-w,t),.15],[...p(0,t),.22],[...p(w,t),.15]],russet,6);
      for (const s of [-1,1]) line(p(0,h),p(s*w,t),.24,.037);
      const point=(i,k)=>{
        const a=(i-6)/6;
        const wave=.25*Math.sin(2.76*i+t);
        const edge=k===1?wave+.04*i:0;
        return p(w*a*(1-.11*k),t-drop*k+edge,
          -.12-(1.04-.45*a*a)*Math.sin(k*2.53));
      };
      for (let i=0;i<12;i++) {
        if (i===2 || i===9 && t<10) continue;
        for (const [a,b] of [[0,.37],[.37,.73],[.73,1]]) {
          if (a===.73 && (i===3 || i===8)) continue;
          panel(point(i,a),point(i,b),point(i+1,b),point(i+1,a),i===5 || i===6?red:cloth);
        }
      }
    }
    const a=p(0,h), b=p(1.44,h+.38,.21), c=p(3.34,h-.22,-.31);
    const low=([x,y,z])=>[x,y-.94,z];
    panel(a,low(a),low(b),b,red);
    panel(b,low(b),low(c),c,red);
  }

  // Pair the 114 entrances across the deck, with a wider canopy on
  // the main side. The return cells x=11 and 31 are below the arch.
  for (const x of [24,64]) {
    for (const s of [-1,1]) {
      const u=x+s*2.12;
      post(u,17.83,.13,5.36,.46,.49,oak);
      for (const y of [.3,1.14,3.5,4.92]) post(u,17.84,y,y+.13,.55,.64,gilt);
      beam([u,3.42,17.87],[x+s*.88,4.88,17.87],.24,.25,russet);
      lamp(u,2.18,18.34,iron,gilt);
      beam([u,4.91,17.82],[x,6.32,17.82],.42,.66,iron);
    }
    beam([x-2.68,4.98,17.87],[x+2.68,4.98,17.87],.32,.75,oak);
    beam([x,5.68,17.91],[x,5.68,19.5],.16,.16,russet);
    lamp(x,4.72,19.35,iron,cloth);
  }
  for (const [x,z] of [[17.61,43],[22.39,54],[17.61,66],[22.39,78],[77.61,44.47],[82.39,62.75]]) {
    post(x,z,1.23,3.71,.16,.18,iron);
    beam([x-.41,3.6,z],[x+.41,3.6,z],.13,.24,russet);
    lamp(x<20 || x===77.61?x+.32:x-.32,2.66,z,iron,gilt);
  }
}
