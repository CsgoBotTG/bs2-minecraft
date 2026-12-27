import { wood } from './wood.mjs';

// The reefs are built on the four-block-high shelves of the original
// mesh. Overhanging branches can reach across a channel without placing
// a new obstacle on the sand below.
export function shoals(id,grid,quads,kit,prepare) {
  if (!grid?.tile || !quads.length) return;
  const {limb,crown}=wood(quads,prepare);
  const tools={...kit,limb,crown};
  if (id===120) antlers(grid,tools);
  if (id===122) glassGarden(grid,tools);
  if (id===123) fireCourt(grid,tools);
  if (id===140) oyster(grid,tools,quads,prepare);
}

// A small patch of luminous tissue on the end of a branch. Use the
// original shell highlights and leave the stem shaded.
function gem({face,turned},x,y,z,size,rim,light) {
  const r=.92*size;
  for (let i=0;i<6;i++) {
    const a=i*Math.PI/3, s=Math.sin(a), c=Math.cos(a);
    face([x+r*s,y,z+r*c],[c,0,-s],[0,1,0],[s,0,c],1.07*size,1.26*size,light,true);
  }
  turned(x,z,y-.65*size,.34*size,[[y,1.12*size,rim]]);
  turned(x,z,y+1.26*size,1.12*size,[[y+1.92*size,.29*size,rim]],rim);
}

// A sea fan in a vertical plane turned to face the path. The smaller
// branches grow from the elbows of the main stems, not from the ground.
function fan(kit,x,y,z,angle,k,stem,tip,light) {
  const {limb}=kit, s=Math.sin(angle), c=Math.cos(angle);
  const p=(u,h,d,r)=>[x+k*(u*c-d*s),y+k*h,z+k*(d*c+u*s),r*k];
  limb([p(0,0,0,.74),p(-.38,1.39,0,.45),p(.2,2.84,.13,.33),
    p(-.5,4.24,0,.21),p(-.32,5.15,-.26,.06)],stem,6);
  for (const side of [-1,1]) {
    const h=side===1?0:.53;
    limb([p(-.38,1.39,0,.34),p(1.68*side,2.11+h,.12,.26),
      p(2.1*side,3.31+h,.23,.2),p(3.34*side,3.73+h,.28,.13),
      p(3.71*side,4.78+h,.18,.046)],stem,6);
    limb([p(2.1*side,3.31+h,.23,.16),p(1.61*side,4.18+h,.42,.11),
      p(1.84*side,5.07+h,.31,.035)],tip,6);
    limb([p(1.68*side,2.11+h,.12,.15),p(3.33*side,2.24+h,-.22,.11),
      p(4.01*side,3.17+h,-.28,.037)],tip);
    limb([p(.2,2.84,.13,.17),p(side*.84,3.49,.73,.12),p(side*.9,4.6,.76,.032)],tip);
    const [u,v,w]=p(1.84*side,5.06+h,.31,0);
    gem(kit,u,v,w,k*.125,tip,light);
  }
}

function antlers(grid,kit) {
  if (grid.tile(10,9,2)!==46 || grid.tile(25,13,0)!==2897) return;
  const {paint,limb}=kit;
  const pink=paint(27,4,13,13,18,19,24), red=paint(33,4,13,20,8,24,12);
  const plum=paint(13,4,17,8,20,12,24), gold=paint(53,4,17,14,14,18,18);
  if (!pink || !red || !plum || !gold) return;

  // A forked colony across the two walls of the crab pool. Leave a
  // break in the crown above the centre so the water remains visible.
  for (const [x,z,s,k] of [[13,21,1,1],[27,18,1,.82],[40,35,-1,.8],[49,23,1,.62]]) {
    const p=(a,h,b,r)=>[x+k*a,3.88+k*h,z+s*k*b,k*r];
    limb([p(0,0,0,1.18),p(-.4,2.1,1,.84),p(.4,3.63,3.1,.66),
      p(1.3,4.36,6,.41),p(.58,5.61,8.2,.23),p(-.1,7.43,8.3,.1)],plum,8);
    limb([p(.4,3.63,3.1,.55),p(-1.42,4.21,3.8,.4),
      p(-2.54,5.78,4,.26),p(-2.32,7.8,5.21,.07)],red,6);
    limb([p(1.3,4.36,6,.35),p(3.01,4.71,7.12,.26),
      p(3.78,6.01,7.75,.17),p(4.6,6.5,8,.05)],pink,6);
    for (const [a,h,b] of [[.5,5.6,8.2],[-2.54,5.76,4]]) {
      const [u,v,w]=p(a,h,b,0);
      fan(kit,u,v,w,.94*s,.53*k,red,pink,gold);
    }
  }
  for (const [x,z,a,k] of [[10,26,1.4,.81],[25,35,1,.96],[38,19,.8,.82],[53,30,1.8,.57]])
    fan(kit,x,3.8,z,a,k,red,pink,gold);
}

function glassGarden(grid,kit) {
  if (grid.tile(10,9,0)!==2898 || grid.tile(26,12,0)!==2897) return;
  const {paint,limb}=kit;
  const frost=paint(27,4,17,8,8,12,12), lapis=paint(13,4,13,14,19,19,25);
  const ice=paint(5,4,13,14,8,18,12), shale=paint(33,4,17,2,26,6,30);
  if (!frost || !lapis || !ice || !shale) return;
  // Offset hexagonal columns. The highest tips frame the dark creature
  // at the west end. No glass is placed on its patrol strip at row 12.
  for (const [x,z,h,dx,dz] of [[3,25,12,3,.4],[15,21,8,2,2],[19,29,9,4,-2],
      [25,16,11,-2,2],[30,36,6,.3,-2],[39,36,9,-2,-2],[46,16,7,1,3],[50,29,5,-1,-1]]) {
    for (let i=-2;i<=2;i++) {
      const a=i*.765, k=1-.24*Math.abs(i), t=h*k;
      const u=x+1.9*Math.sin(a), w=z+1.76*(1-Math.cos(a));
      const p=(v,r)=>[u+(dx+1.6*i)*v*k,3.72+v*t,w+(dz+i*.44)*v*k,r*k];
      limb([p(0,1.61),p(.36,1.34),p(.84,1.12),p(1,.035)],i%2?shale:lapis,6);
      limb([p(.79,1.19),p(.85,1.2),p(1.04,.024)],i%2?lapis:ice,6);
      if (i===0) {
        const [a,b,c]=p(1.04,0);
        gem(kit,a,b,c,.21,ice,frost);
      }
    }
  }
}

function fireCourt(grid,kit) {
  if (grid.tile(18,11,1)!==3533 || grid.tile(24,12,0)!==2849) return;
  const {paint,turned,beam,limb}=kit;
  const base=paint(47,4,17,26,8,30,12), stone=paint(9,4,7,8,20,12,24);
  const gold=paint(49,4,37,20,8,24,12), fire=paint(25,0,27,14,8,18,12);
  const purple=paint(21,4,5,19,13,25,19);
  if (!base || !stone || !gold || !fire || !purple) return;
  // Broken peristyle around the fire, with two long arms along the
  // southern channel. Preserve the cat's ledge at (15,3).
  const piers=[[13,21,7],[13,14,5],[20,10,9],[36,10,9],[45,14,6],[45,21,8],
    [22,28,5],[34,28,5],[22,37,3.5],[34,37,3.5],[22,44,6],[34,41,2]];
  for (const [x,z,h] of piers) {
    const y=h+4;
    turned(x,z,3.88,1.12,[[4.38,1.12,base],[4.76,.74,gold],[y-.48,.51,stone],
      [y-.24,.92,purple],[y,.98,base]],base);
    for (const d of [-1,1]) beam([x+d*.58,4.65,z+.37],[x+d*.43,y-.36,z+.29],.11,.11,gold);
    if (h>=5) gem(kit,x,y+.29,z,.45,gold,fire);
  }
  for (const s of [-1,1]) {
    const x=28+s*8;
    limb([[x,12,10,.68],[x-s*1.32,14.41,10,.54],
      [28+s*3.58,16.17,10,.52],[28,16.58,10,.47]],stone,6);
    for (const z of [28,37]) {
      const y=z===28?8.5:7;
      limb([[28+s*6,y,z,.61],[28+s*4.92,y+1.67,z,.45],
        [28+s*2,y+2.77,z,.38],[28,y+2.85,z,.4]],base,6);
    }
  }
  // The long approach from the lower passage in 118 is hidden from
  // the bonfire. Follow the original flowers with a garland of violet
  // fans and pendants to the corner where the two routes converge.
  for (const [x,side,scale] of [[30,-1,.92],[37,1,.58],[42,-1,.78],[48,1,.63],[54,-1,.93]]) {
    fan(kit,x,3.88,45+1.98*side,-.45*side,scale,purple,stone,fire);
  }
  for (const x of [32,40,48,56]) {
    for (const d of [-1,1]) {
      limb([[x,3.72,45+1.15*d,.31],[x-.34,4.38,45+.77*d,.23],
        [x,4.74,45,.18]],stone,6);
      limb([[x,3.74,45+1.09*d,.092],[x+.8,3.46,45+.84*d,.062],
        [x+1.6,3.49,45+.89*d,.025]],gold);
      gem(kit,x+.74,3.17,45+.89*d,.16,purple,fire);
    }
    if (x>32) {
      limb([[x-8,4.7,45,.1],[x-6,3.82,45,.066],[x-4,3.64,45,.053],
        [x-2,3.82,45,.066],[x,4.7,45,.1]],gold);
      gem(kit,x-4,3.18,45,.27,purple,fire);
    }
  }

  // Ring suspended over the bonfire at e2. Its open centre gives a
  // clear view of the source animation from both entrances.
  for (let i=0;i<12;i++) {
    const vertex=j=>[27+3.8*Math.sin(j*Math.PI/6),6.1,21+3.8*Math.cos(j*Math.PI/6)];
    const v=vertex(i);
    limb([[...v,.16],[...vertex(i+1),.16]],gold,6);
    if (i%3===0) gem(kit,v[0],5.42,v[2],.29,purple,fire);
    if (i===4 || i===8) limb([[...v,.09],[28+(i===4?3:-3),15.92,10,.12]],gold);
  }
}

function oyster(grid,kit,quads,prepare) {
  if (grid.tile(12,4,2)!==23 || grid.tile(11,17,2)!==588) return;
  const {paint,limb}=kit;
  const nacre=paint(39,0,15,26,20,30,24), dusk=paint(9,4,5,8,14,12,18);
  const bronze=paint(43,4,11,14,20,18,24), bloom=paint(29,0,33,14,20,18,24);
  const sky=paint(3,4,11,8,20,12,24), sea=paint(3,4,11,26,20,30,24);
  if (!nacre || !dusk || !bronze || !bloom || !sky || !sea) return;

  // Fluted shell over e21. Twelve scallops are joined at shared ribs.
  // Tilt the lip out towards the viewer without hiding the wall-mounted
  // oyster at y=0 or occupying the row of hexagrams at z=3.
  const stitch=(p,[l,t,r,b])=>quads.push(prepare({p,uv:[[l,t],[l,b],[r,b],[r,t]],
    n:[0,-.32,1],atlas:0,solid:false,both:true,detail:true,decal:true,lampGain:1}));
  const point=(i,r)=>{
    const a=(i-12)*Math.PI/32, fluted=i%2===1;
    const reach=r*(fluted?10.85:10);
    return [25+Math.sin(a)*reach,3.15+Math.cos(a)*reach,
      7.8+r*(fluted?.55:1.25)+r*r*(fluted?3.5:4.3)];
  };
  for (let i=0;i<24;i++) {
    for (const [v,u] of [[.12,.48],[.48,.79],[.79,.97],[.97,1]]) {
      const shade=(i%2?[dusk,sea,sky,nacre]:[sea,sky,nacre,bronze]);
      stitch([point(i,u),point(i,v),point(i+1,v),point(i+1,u)],shade[v===.12?0:v===.48?1:v===.79?2:3]);
    }
    if (i%2===0) {
      limb([[...point(i,.12),.13],[...point(i,.48),.19],[...point(i,.79),.13],
        [...point(i,1),.09]],nacre,6);
      limb([[...point(i,1),.1],[...point(i+1,1),.13],[...point(i+2,1),.1]],bronze,6);
    }
  }
  const end=24;
  limb([[...point(end,.12),.13],[...point(end,.48),.19],[...point(end,.79),.13],
    [...point(end,1),.09]],nacre,6);
  gem(kit,25,4.71,9.87,1.04,bronze,nacre);
  for (const s of [-1,1]) {
    limb([[25+s*9,3.84,10,.72],[25+s*8,6.09,12,.51],
      [25+s*5,6.8,11,.31],[25+s*2.83,6,10,.14]],dusk,8);
    fan(kit,25+s*10,3.92,10,.24*s,.9,bloom,sky,nacre);
    fan(kit,25+s*13.6,3.85,27,1.41,.69,sea,bloom,nacre);
  }
}
