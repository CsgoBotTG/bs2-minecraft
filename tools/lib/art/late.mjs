import { sample, workshop } from '../workshop.mjs';

// Ordered after the regional builders. Keep their solids, event layers and
// cutouts intact. Measurements below are in blocks, centred on the VX cells.
const scenes = new Map([
  [19,[37,20,45,gatehouse]],
  [30,[70,30,50,abattoir]],
  [33,[70,100,29,westFront]],
  [35,[60,70,68,roseWalk]],
  [36,[25,35,70,roseWalk]],
  [37,[65,65,34,escarpment]],
  [39,[55,45,39,thatchedVillage]],
  [40,[35,30,39,giantGate]],
  [41,[31,37,40,upperManor]],
  [42,[61,50,44,sugarCanal]],
  [45,[40,50,91,stationCutting]],
  [61,[45,60,31,ossuary]],
  [62,[49,32,32,sanctuary]],
  [63,[55,55,137,lowerPassage]],
  [64,[40,30,34,suspension]],
  [65,[45,110,34,mirrorCourt]],
  [77,[20,45,41,maskHall]],
  [78,[25,35,41,webbedBay]],
  [81,[37,20,45,gatehouse]],
  [82,[40,37,46,throat]],
  [83,[45,65,44,shortcake]],
  [84,[60,30,44,shortcake]],
  [86,[70,88,47,fishRows]],
  [92,[40,20,48,chiller]],
  [93,[45,55,47,fishRows]],
  [95,[50,32,50,steamMain]],
  [102,[35,40,50,shutoff]],
  [104,[30,30,67,orchard]],
  [135,[30,35,71,stateStair]],
  [137,[21,33,73,throneDoor]],
  [138,[30,30,72,treasury]],
  [145,[65,26,71,armourHall]],
  [147,[70,70,75,execution]],
  [148,[70,50,72,saintsGallery]],
  [172,[25,20,99,drawingShelf]],
  [177,[25,80,95,clownAlley]],
  [275,[40,25,94,roseWindow]],
  [276,[30,20,41,hauntedEntry]],
]);

export const lateMaps = [...scenes.keys()];

export function late(mapId, grid, quads, picture, prepare) {
  const scene = scenes.get(mapId);
  if (!scene) return quads;
  const [w,h,tileset,build] = scene;
  if (grid.w===w && grid.h===h && grid.map.tileset_id===tileset)
    build(grid,workshop(quads,picture,prepare),quads,mapId);
  return quads;
}

function abattoir(grid,{paint,post,beam,face}) {
  if (grid.tile(36,27,0)!==1539 || grid.tile(54,9,2)!==40) return;
  const iron=paint(58,1,15,3,5,14,26), brass=paint(58,3,15,7,5,11,27);
  const rust=paint(41,1,32,13,5,23,11), valve=paint(129,4,25,10,5,23,18);
  if (!iron || !brass || !rust || !valve) return;

  // The hot lines in Slaughterhouse.java cross the intake at y=3.69.
  // Fold their supports down the walls and give each drop a shutoff.
  for (const z of [41,51]) for (const s of [-1,1]) {
    const x=74+1.88*s;
    post(x,z,.09,3.42,.24,.34,iron);
    for (const y of [.15,1.39,2.82]) post(x,z,y,y+.13,.38,.52,brass);
    beam([x,2.58,z],[74+s,3.38,z],.19,.24,rust);
    if ((z===41) !== (s<0)) continue;
    post(x-s*.18,z,1.55,1.99,.24,.47,rust);
    face([x-s*.31,1.52,z],[0,0,s],[0,1,0],[-s,0,0],.52,.52,valve);
  }

  // Empty overhead conveyor above the eastern sorting floor. Leave the
  // irregular gaps between carriers and the blood trail beneath them.
  for (const z of [18.6,21.4]) {
    post(100,z,3.43,3.59,24,.18,iron);
    post(100,z,3.41,3.46,24,.32,brass);
    for (const x of [88.1,94,102,110,111.9]) post(x,z,3.57,4,.17,.17,rust);
  }
  for (const x of [88.1,111.9]) post(x,20,3.43,3.59,.19,2.8,iron);
  for (const [x,z] of [[90,18.6],[91.2,18.6],[96,21.4],[100.4,18.6],[105,21.4],[108,18.6],[110.6,21.4]]) {
    post(x,z,3.24,3.52,.45,.39,rust);
    post(x,z,2.88,3.25,.07,.07,iron);
    beam([x,2.9,z],[x+.19,2.67,z],.075,.08,brass);
    beam([x+.19,2.67,z],[x+.37,2.74,z],.075,.08,brass);
    post(x+.37,z,2.72,2.87,.066,.072,brass);
  }
}

// Preserve the existing northern vault, pews and lever. The broad crossing
// has no place for columns, so spring the nave ribs from wall corbels.
function ossuary(grid,{paint,post,beam}) {
  if (grid.tile(21,46,0)!==1544 || grid.tile(18,6,2)!==780) return;
  const stone=paint(12,3,89), trim=paint(12,1,89,1,17,31,31);
  const metal=paint(13,0,89,1,1,13,8);
  if (!stone || !trim || !metal) return;
  for (const [z,r] of [[49,6],[53,6],[67,6],[74,6],[82.4,2],[88,2],[94,2],[97.6,2]]) {
    for (const s of [-1,1]) {
      const x=44+s*r, mid=44+s*r*.76;
      post(x,z,2.33,3.86,.62,.65,stone);
      post(x,z,2.48,2.68,.88,.83,trim);
      beam([x,2.59,z],[mid,3.23,z],.32,.53,trim);
      beam([mid,3.23,z],[44,3.6,z],.32,.53,stone);
    }
    post(44,z,3.27,3.96,.61,.73,trim);
    post(44,z,3.21,3.32,.46,.55,metal);
  }
}

function maskHall(grid,{paint,post,beam,face}) {
  if (grid.tile(7,6,0)!==1550 || grid.tile(6,2,0)!==1548) return;
  const timber=paint(17,1,10,6,20,23,26), dark=paint(16,1,7,6,24,16,29);
  const trim=paint(17,11,34,2,3,6,26), mask=paint(17,4,7,3,4,29,29);
  if (!timber || !dark || !trim || !mask) return;
  // Repeat the carved animal from the return passage in two projecting
  // oak pediments, facing each other above the ends of the striped runner.
  for (const s of [-1,1]) {
    const z=10-5.88*s;
    post(14,z,.88,3,2.42,.26,dark);
    for (const side of [-1,1]) {
      const x=14+side*1.21;
      post(x,z,.77,2.96,.19,.43,timber);
      beam([x,2.94,z],[14,3.52,z],.18,.45,trim);
      beam([x,.83,z],[14,.49,z],.12,.29,trim);
    }
    for (const y of [.81,2.91]) post(14,z,y,y+.13,2.81,.51,trim);
    face([14,.99,z+s*.14],[s,0,0],[0,1,0],[0,0,s],1.91,1.91,mask);
  }
}

// Tie the two towers to the central gable, avoiding the gargoyles and the
// moving door. The lantern grows out of the ridge behind the front plane.
function westFront(grid,{paint,beam,post,turned}) {
  if (grid.tile(36,7,2)!==892 || grid.tile(36,18,0)!==3235) return;
  const stone=paint(57,5,20,2,2,31,30), trim=paint(57,1,20,0,19,30,30);
  const lead=paint(73,10,9,12,8,19,24), roof=paint(67,10,9,1,1,22,30);
  if (!stone || !trim || !lead || !roof) return;
  for (const s of [-1,1]) {
    const outer=73+s*14, inner=73+s*8.85;
    for (const z of [14.9,17.6]) {
      beam([outer,10.15,z],[73+s*12.26,12.59,z],.78,.91,stone);
      beam([73+s*12.26,12.59,z],[inner,13.95,z],.76,.91,stone);
      beam([outer,12.37,z],[inner,15.13,z],.43,1.05,trim);
      post(73+s*11.1,z,13.04,14.04,.42,.79,stone);
    }
    post(inner,17.05,11.32,16.14,.92,2.86,stone);
    post(inner,17.63,15.91,16.41,1.34,1.66,trim);
    turned(inner,17.63,16.41,.71,[[18.91,.04,lead]]);
    for (const dx of [18.9,24.8,30.7]) {
      const x=73+s*dx;
      post(x,13,3.85,11.69,1.99,2.47,stone);
      post(x,13,11.69,12.12,2.46,2.83,trim);
      turned(x,13,12.12,1.15,[[13.83,.72,stone],[16.46,.04,roof]]);
    }
  }
  turned(73,10,17.21,2.66,[[19.28,2.66,stone],[19.66,2.95,trim],
    [20.21,2.51,lead],[22.52,2.51,lead],[22.88,2.94,trim],
    [23.43,2.24,roof],[28.76,.09,roof]],lead);
  for (let i=0;i<8;i++) {
    const angle=i*Math.PI/4;
    post(73+2.51*Math.sin(angle),10+2.51*Math.cos(angle),19.65,22.77,.49,.49,stone);
  }
  post(73,10,28.6,30.18,.16,.16,lead);
  post(73,10,29.57,29.74,1.13,.15,lead);
}

// The altar's low stone ties belong to the regional pass. Raise a second
// storey from the abaci, with narrow side aisles and a pointed barrel vault.
function sanctuary(grid,{paint,beam,post,face}) {
  if (grid.tile(28,5,2)!==531 || grid.tile(18,9,2)!==791) return;
  const panel=paint(49,1,10), stone=paint(34,1,15), trim=paint(34,3,15,0,0,32,14);
  const gilt=paint(33,4,5,4,1,21,6);
  if (!panel || !stone || !trim || !gilt) return;
  const profile=[[12,5.77],[10.04,8.03],[6,9.92],[0,11.57]];
  for (const s of [-1,1]) {
    const x=49+12*s;
    post(49+s*15.09,31,3.96,11.83,.29,42,panel);
    post(x,31,5.62,6.07,.91,42,trim);
    post(x+s*1.5,31,6.08,6.31,3,42,stone);
    for (let i=1;i<profile.length;i++) {
      const [a,b]=profile[i-1], [c,d]=profile[i];
      const length=Math.hypot(a-c,d-b);
      const up=[s*(c-a)/length,(d-b)/length,0];
      for (let z=13;z<=49;z+=6)
        face([49+s*a,b,z],[0,0,s],up,[-s*up[1],s*up[0],0],6,length,panel);
    }
    for (const z of [10.24,19,33,47,51.75]) {
      post(x,z,z===19 || z===33 ? 3.3 : 4.8,5.62,.67,.71,stone);
      post(x,z,5.34,5.73,1.05,1.12,gilt);
      beam([x,5.55,z],[x+2.96*s,4.21,z],.51,.52,trim);
      for (let i=1;i<profile.length;i++) {
        const [a,b]=profile[i-1], [c,d]=profile[i];
        beam([49+s*a,b-.21,z],[49+s*c,d-.21,z],.48,.71,trim);
      }
    }
  }
  post(49,9.91,3.93,11.89,30,.24,panel);
  for (const dx of [-9.5,-4,0,4,9.5])
    post(49+dx,10.1,4,dx===0?11.26:9.12,.32,.38,trim);
  for (const z of [19,33,47]) {
    post(49,z,10.56,11.48,.88,1,gilt);
    if (z!==47) post(49,z,3.48,10.59,.09,.09,trim);
  }
  // Continue the central barrel over both return screens. The old four-
  // block lintel hid the high vault from the arrival square at (24,28).
  for (const s of [-1,1]) {
    post(49+s*11,52.09,3.93,11.89,8,.24,panel);
    post(49+s*7.08,55,3.93,9.53,.23,6,stone);
    post(49+s*6,58,3.93,9.53,2,.23,panel);
    post(49+s*5.08,61,3.93,9.53,.23,6,stone);
    for (const z of [55,61]) {
      beam([49+s*7,9.49,z],[49,11.56,z],.21,6,panel);
      const r=z===55 ? 7 : 5;
      post(49+s*r,z,3.93,9.49,.32,.48,trim);
      beam([49+s*r,9.36,z],[49,11.28,z],.33,.48,trim);
    }
  }
  post(49,63.86,3.88,11.64,10,.22,panel);
}

// Continue the fractured ridge either side of the waterfall. All additions
// stay on the lip of the cliff, behind the water and the tile of the bird.
function escarpment(grid,{paint,post,turned}) {
  if (grid.tile(44,46,2)!==241 || grid.tile(46,37,0)!==2675) return;
  const rock=paint(91,3,76),shade=paint(95,1,76);
  const fir=paint(119,3,110), bark=paint(119,1,110,1,16,15,31);
  if (!rock || !shade || !fir || !bark) return;
  for (const [x,z,r,h] of [[37,72,6,14],[48,72,5,18],[56,72,5,15],[63,73,4,11.7],
      [112,72,5,13.8],[119,72,5.5,16.5],[126,72,3,12.7]]) {
    turned(x,z,7,r,[[h-2,r*.92,rock],[h,r*.71,shade]],rock);
    for (const side of [-1,1]) {
      const u=x+side*r*.37, y=h-.12, k=side<0?1.24:.82;
      post(u,z,y,y+k*5,.62,.65,bark);
      for (const j of [0,1,2]) {
        const bottom=y+(1.45+j*1.64)*k;
        turned(u,z,bottom,.15,[[bottom+.32,(2.37-j*.48)*k,bark],[bottom+3.19*k,.05,fir]]);
      }
    }
  }
}

// Reprise a wrought heart above both hedge walks. The palace passage is
// only one tile wide; keep the uprights inside the leaves on either side.
function roseWalk(grid,{paint,post,beam,turned}) {
  const garden=grid.w===60;
  if (garden ? grid.tile(11,68,0)!==3216 : grid.tile(11,33,0)!==4048) return;
  const leaf=paint(22,3,garden?129:65);
  const red=garden ? paint(79,0,7,16,8,23,14) : paint(23,10,5,4,2,28,30);
  const metal=garden ? paint(23,5,68,4,8,28,24) : paint(23,0,13,1,2,19,20);
  if (!leaf || !red || !metal) return;
  const x=garden?24:23, r=garden?2:1, z=garden?131:63.93;
  for (const s of [-1,1]) {
    const edge=x+s*(r+.015);
    for (const dz of [-.53,.53]) {
      post(edge,z+dz,0,4.23,.14,.14,metal);
      beam([edge,3.51,z+dz],[x+s*.66,4.83,z+dz],.13,.14,metal);
      beam([x+s*.66,4.83,z+dz],[x,4.54,z+dz],.13,.14,metal);
    }
    for (const h of [.35,1.74,3.41,4.16]) post(edge,z,h,h+.13,.19,1.22,metal);
    for (let j=0;j<4;j++) {
      const a=j%2?.53:-.53;
      beam([edge,.38+j*.79,z+a],[edge,1.19+j*.79,z-a],.11,.09,leaf);
    }
    const line=[[0,3.24],[.8,4.04],[.79,4.38],[.47,4.65],[.21,4.63],[0,4.39]];
    for (let j=1;j<line.length;j++) {
      const at=k=>[x+s*line[k][0],line[k][1],z];
      beam(at(j-1),at(j),.14,.19,red);
    }
    beam([x+s*.75,4.34,z-.62],[x+s*.75,4.34,z+.62],.1,.13,metal);
    for (const offset of (garden?[-2.05,0,3.8]:[-5.1,-2.9,0])) {
      const u=edge+s*(offset===0?.36:.74), v=z+offset, h=offset===0?1.24:.72;
      turned(u,v,3.91,.68,[[4+h*.5,.8,leaf],[4+h,.25,leaf]],leaf);
      turned(u-s*.42,v+.29,4+h*.49,.15,[[4+h*.69,.33,red],[4+h*.86,.13,red]],red);
    }
  }
}

// Continue the existing gold and crimson banners down the six-tile drop.
// Mount the rail above the sconces so the lower walls frame the stair.
function stateStair(grid,{paint,post,beam,face}) {
  if (grid.tile(14,19,2)!==960 || grid.tile(14,24,2)!==976) return;
  const gold=paint(3,12,11,16,23,20,32), wood=paint(1,1,36);
  const banner=paint(3,12,11), tip=paint(3,12,13);
  if (!gold || !wood || !banner || !tip) return;
  for (const s of [-1,1]) {
    const edge=30+3.96*s;
    for (const y of [-11.31,-6.89,-1.03]) post(edge,64,y,y+.17,.32,12,gold);
    for (const z of [58.22,64.05,69.68]) {
      post(edge,z,-11.85,.12,.43,.46,wood);
      for (const y of [-11.77,-7.25,-1.31]) post(edge,z,y,y+.37,.67,.64,gold);
      beam([edge,-5.21,z],[30,-2.84,z],.32,.46,wood);
      beam([edge,-4.62,z],[30,-2.25,z],.13,.35,gold);
    }
    for (const z of [61,66.9]) for (const [y,cloth] of [[-4.26,banner],[-6.68,tip]])
      face([edge-.21*s,y,z],[0,0,s],[0,1,0],[-s,0,0],2.42,2.42,cloth);
  }
}

// Fields of stacked log tiles along the north edge of the well square.
// Use the straw and oak of the well to carry a staggered row of steep eaves.
function thatchedVillage(grid,{paint,post,beam,turned}) {
  if (grid.tile(31,33,2)!==717 || grid.tile(44,34,2)!==866) return;
  const stone=paint(37,1,68), wood=paint(66,3,37,5,3,19,21);
  const straw=paint(10,11,9,5,3,19,27), dark=paint(31,1,20,6,19,28,30);
  if (!stone || !wood || !straw || !dark) return;
  for (const [x,z,width,depth,lo,rise] of [[53,62,10,12,12,4.3],[63,63,10,10,12,5.3],
      [73,61,6,6,12,3.45],[85,57,6,6,10,4.26]]) {
    const front=z+depth*.5, top=lo+rise;
    post(x,z,lo-2.21,lo,width,depth,wood);
    post(x,z,lo-.28,lo+.19,width+1,depth+1,dark);
    for (const s of [-1,1]) {
      const edge=x+s*(width*.5+.82);
      beam([edge,lo-.38,z],[x,top,z],.72,depth+1.93,straw);
      for (const side of [-1,1]) {
        const v=z+side*(depth*.5+.98);
        beam([edge,lo-.39,v],[x,top,v],.28,.32,wood);
      }
      beam([x,lo,front+.29],[x+s*width*.34,lo+rise*.31,front+.29],.31,.41,dark);
    }
    for (let i=0;i<5;i++)
      post(x,z,lo+rise*i/5,lo+rise*(i+1)/5,width*(1-i*.2),depth,i%2?wood:stone);
    post(x,z,top-.19,top+.31,.49,depth+2.27,dark);
    post(x,front+.18,lo-.5,top,.32,.43,wood);
    if (x===63 || x===85)
      turned(x+1,z-1,lo,.53,[[top+.88,.61,stone],[top+1.28,.76,dark]],dark);
  }
}

// The existing gate is low and the two older pitched roofs face the back
// yard. Set twin bays over the square forward wings and bridge them behind
// the awning, leaving William's lawn and both peripheral alleys untouched.
function upperManor(grid,{paint,post,beam,face,turned}) {
  if (grid.tile(12,21,2)!==478 || grid.tile(18,21,2)!==478) return;
  const roof=paint(29,6,19), oak=paint(25,3,14,4,4,23,26);
  const wall=paint(39,6,35,2,15,14,28), brass=paint(27,3,50,5,4,18,8);
  const sill=paint(17,3,46), window=paint(17,5,46);
  if (!roof || !oak || !wall || !brass || !sill || !window) return;
  post(31,33,5.96,11.68,29,13.3,wall);
  for (const s of [-1,1]) {
    beam([31,15.53,33],[31+s*10.72,11.12,33],.55,14.69,roof);
    for (let i=0;i<5;i++) post(31+s*(1+2*i),33,11.67,15.48-i*.86,2,13.34,oak);
    const x=31+s*11.3;
    turned(x,41,5.81,4.52,[[6.47,4.65,oak],[6.79,4.28,brass],[12.36,4.28,wall],
      [12.78,4.57,oak],[13.16,4.96,brass],[14.33,3.55,roof],[19.24,.21,roof]],oak);
    post(x,41,19.16,20.44,.17,.17,brass);
    post(x,44.62,6.76,12.41,4.69,1.38,oak);
    for (const dx of [-1.14,1.14]) {
      const u=x+dx;
      for (const [y,tile] of [[7.16,sill],[9.27,window]])
        face([u,y,45.33],[1,0,0],[0,1,0],[0,0,1],2.1,2.11,tile);
      post(u,45.34,7.01,7.21,2.13,.35,oak);
    }
    for (const dx of [-2.28,0,2.28])
      post(x+dx,45.32,6.78,12.47,.18,.22,oak);
    post(x,45.28,11.31,11.52,4.79,.31,oak);
    post(x,45.18,12.35,12.73,5.04,.44,oak);
    for (const dx of [-2.31,2.31])
      beam([x+dx,11.48,45.38],[x+dx*.64,12.58,45.38],.17,.18,brass);
    const chimney=31+6.48*s;
    post(chimney,29,11.63,17.92,1.39,1.83,wall);
    for (const y of [16.88,17.84]) post(chimney,29,y,y+.27,1.67,2.17,oak);
  }
  post(31,33,15.43,15.84,.46,15,oak);
  for (const x of [27.5,31,34.5]) {
    for (const [y,tile] of [[7.16,sill],[9.27,window]])
      face([x,y,39.73],[1,0,0],[0,1,0],[0,0,1],2.1,2.11,tile);
    post(x,39.78,11.28,11.57,2.49,.38,oak);
  }
}

// Lower oesophagus. An icing shell folds over the two-cell run, and the
// wafer ribs close around it more tightly near the bend. The heart cutout
// and the transfer at (38,32) remain below the spring line.
function throat(grid,{paint,post,beam}) {
  if (grid.tile(38,32,2)!==554 || grid.tile(12,1,2)!==540) return;
  const sugar=paint(13,4,1,4,17,26,26), crust=paint(19,60,1,8,7,23,11);
  const dark=paint(25,20,29,3,7,27,11), icing=paint(71,1,64,4,4,28,26);
  if (!sugar || !crust || !dark || !icing) return;
  for (const s of [-1,1]) {
    const z=66+2*s;
    for (let x=34;x<80;x+=8) {
      const width=Math.min(8,80-x);
      beam([x+width/2,3.77,z],[x+width/2,5.11,66],width,.29,icing);
    }
    post(57,z,3.51,3.81,46,.29,dark);
    for (const x of [35,38,41,45,50,56,63,70,77]) {
      beam([x,2.66,z],[x,4.15,66+s*1.19],.51,.29,sugar);
      beam([x,4.14,66+s*1.23],[x,4.77,66],.49,.33,crust);
      post(x,z,2.54,2.86,.78,.28,dark);
      post(x,z,2.88,3.29,.62,.29,sugar);
    }
  }
  post(57,66,4.68,5.21,46,.32,dark);
}

// At the fish market and the pier the sides of the street are different
// heights. Step the brackets down accordingly. Interrupt the long roof at
// the side turnings instead of running a canopy over a junction.
function fishRows(grid,{paint,post,beam}) {
  const port=grid.w===45;
  if (port ? grid.tile(1,46,2)!==774 : grid.tile(1,18,0)!==2432) return;
  const timber=port?paint(31,0,19,4,5,21,23):paint(103,1,106,2,1,29,18);
  const iron=port?paint(54,1,61,1,1,28,6):paint(121,7,162,2,2,30,25);
  const pale=port?paint(31,0,19,6,3,9,30):paint(115,1,26,10,2,21,30);
  if (!timber || !iron || !pale) return;
  const runs=port ? [[0,10,88,1],[14,36,88,1],[44,58,88,1],[0,64,98,-1]]
    : [[0,12,28,1],[12,26,34,1],[0,30,44,-1]];
  for (const [start,end,z,s] of runs) {
    const h=port?3.91:5.79, extent=s===1?3.01:1.94;
    const bays=Math.ceil((end-start)/6), step=(end-start)/bays;
    for (let i=0;i<=bays;i++) {
      const x=start+.21+(end-start-.42)*i/bays;
      post(x,z,0,h+.43,.28,.37,timber);
      post(x,z,.17,.64,.42,.51,iron);
      beam([x,h-1.57,z],[x,h-.56,z+s*extent],.24,.21,timber);
      beam([x,h,z],[x,h-.6,z+s*extent],.27,.2,iron);
      if (i===bays) continue;
      const u=start+(i+.5)*step;
      beam([u,h+.18,z],[u,h-.45,z+s*extent],step,.18,i%2?timber:iron);
      post(u,z+s*extent,h-.69,h-.41,step,.18,pale);
    }
  }
}

function steamMain(grid,{paint,post,beam}) {
  if (grid.tile(3,1,0)!==1538 || grid.tile(5,1,0)!==6160) return;
  const pipe=paint(6,3,3,3,8,26,24), iron=paint(6,1,3,2,22,28,28);
  if (!pipe || !iron) return;
  for (const z of [2.3,6.1,10.4,13.6])
    post(8,z,3.54,3.78,3.95,.29,iron);
  for (const s of [-1,1]) {
    const x=8+s*1.78;
    for (const y of [.53,1.02,3.12]) post(x,7,y,y+.21,.25,14,pipe);
    for (const z of [2.3,6.1,10.4,13.6]) {
      post(x,z,.25,3.43,.36,.18,iron);
      for (const y of [.48,.97,3.07]) post(x,z,y,y+.31,.39,.33,iron);
      beam([x,2.53,z],[8+s*.68,3.67,z],.18,.25,pipe);
    }
  }
}

// Two wafer gates already carry the cherries. Continue the flavour bands
// into a fluted roof above them, leaving the openings to the green pools.
function sugarCanal(grid,{paint,post,beam,turned}) {
  if (grid.tile(7,29,2)!==554 || grid.tile(3,31,0)!==4498) return;
  const cake=paint(1,4,17,3,3,13,13), cream=paint(101,4,1,4,8,26,28);
  const sugar=paint(99,0,35,3,3,27,27), jam=paint(85,4,61,6,9,10,14);
  if (!cake || !cream || !sugar || !jam) return;
  for (const s of [-1,1]) {
    const edge=60+2.09*s;
    post(9,edge,3.83,4.13,18,.23,cake);
    post(9,edge,4.13,4.34,18,.22,sugar);
    for (let x=1;x<18;x+=2) {
      beam([x,4.27,edge],[x,5.72,60+s*1.4],2,.16,cream);
      beam([x,5.72,60+s*1.4],[x,6.45,60],2,.16,x%4===1?cake:jam);
    }
    for (const x of [2,10,17.7]) {
      beam([x,4.22,edge],[x,5.53,60+s*1.32],.32,.29,sugar);
      beam([x,5.52,60+s*1.32],[x,6.27,60],.32,.29,sugar);
      turned(x,edge,3.22,.074,[[3.6,.22,cream],[3.92,.25,cream]]);
    }
  }
  post(9,60,6.15,6.47,18,.33,cream);
}

// Bind the repeated pictures of the execution gallery into a ruined,
// roofless arcade. Nothing in e62's cross-stage dash is below the cornice.
function mirrorCourt(grid,{post,beam,turned},quads) {
  if (grid.tile(13,104,2)!==465 || grid.tile(1,103,2)!==774) return;
  const jamb=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 && q.n[2]===1 &&
    q.c[0]===41 && Math.abs(q.c[2]-199.98)<.01).sort((a,b)=>a.c[1]-b.c[1]);
  if (jamb.length!==4) return;
  const green=sample(jamb[1],6,2,24,30), relief=sample(jamb[2],0,0,31,16);
  const pale=sample(jamb[3],2,2,30,17);
  for (const s of [-1,1]) {
    const z=207+s*7;
    post(13.5,z,4.01,4.49,25,.81,relief);
    post(13.5,z,4.51,4.8,25,.97,pale);
    for (const x of [2,8,14,20,25]) {
      post(x,z,3.78,5.18,1.27,1.42,green);
      post(x,z,5.18,5.56,1.49,1.56,pale);
      turned(x,z,5.56,.71,[[6.08,.59,relief],[8.66,.06,pale]]);
      if (x!==25) {
        for (const k of [-1,1])
          beam([x+2.89+2.89*k,4.8,z],[x+2.89,6.41,z],.31,.36,green);
      }
      if (x!==2 && x!==20) continue;
      beam([x,5.06,z],[x,8.02,207+4.42*s],.61,.49,relief);
      beam([x,8.02,207+4.42*s],[x,9.54,207],.61,.49,pale);
    }
  }
}

function hauntedEntry(grid,{paint,post,beam,lamp}) {
  if (grid.tile(16,5,1)!==4324 || grid.tile(15,18,1)!==4328) return;
  const wood=paint(29,1,10,3,26,27,32), stone=paint(31,3,10,6,6,24,24);
  const amber=paint(33,5,10,12,16,15,19);
  if (!wood || !stone || !amber) return;
  for (const z of [32.17,35.81,39.64]) {
    for (const s of [-1,1]) {
      const x=30+s*1.95;
      post(x,z,0,4,.23,.38,wood);
      post(x,z,.13,.65,.41,.49,stone);
      post(x,z,2.93,3.28,.43,.53,stone);
      beam([x,3.24,z],[30+s*1.16,4.24,z],.37,.44,wood);
      beam([30+s*1.16,4.24,z],[30,4.94,z],.37,.44,wood);
      if (z===32.17) lamp(x,2.13,z+.41,wood,amber);
    }
    post(30,z,4.72,5.85,.47,.62,stone);
  }
  for (const s of [-1,1]) {
    post(30+s*1.92,36,3.13,3.37,.25,8,wood);
    beam([30+s*2,3.53,36],[30,5.29,36],.23,8,stone);
  }
}

// Arrival from the forest: progressively replace the rock cutting with
// riveted steelwork. The distant clock hangs on the final open truss.
function stationCutting(grid,{paint,beam,post,lamp,face}) {
  if (grid.tile(38,45,1)!==3940 || grid.tile(16,10,2)!==368) return;
  const iron=paint(37,7,24,1,18,31,26), steel=paint(37,7,24,2,2,31,16);
  const gold=paint(53,7,24,2,2,28,17), light=paint(57,10,55,7,3,14,9);
  const ivory=paint(33,0,27,6,6,20,10);
  if (!iron || !steel || !gold || !light || !ivory) return;
  for (const [x,north,south] of [[73,90,94],[63,88,94],[54,86,94],[45,86,92]]) {
    const mid=(north+south)/2;
    post(x,mid,5.62,6.04,.51,south-north+.4,steel);
    for (const z of [north,south]) {
      const s=Math.sign(mid-z);
      post(x,z,0,6.72,.62,.39,iron);
      post(x,z,1.28,1.58,.69,.52,steel);
      beam([x,4.13,z],[x,5.82,z+1.43*s],.42,.28,steel);
    }
  }
  for (const z of [67,75,83]) {
    for (const s of [-1,1]) {
      const x=31+s*4.93;
      post(x,z,.02,8.13,.52,.77,iron);
      for (const y of [.16,1.22,4.17,7.96]) post(x,z,y,y+.29,.71,.91,steel);
      beam([x,4.56,z],[31+s*2.27,6.93,z],.38,.4,steel);
      beam([x,8.05,z],[31,9.74,z],.41,.52,steel);
      beam([x,3.32,z],[x-s*.73,3.53,z],.16,.16,gold);
      lamp(x-s*.71,3.61,z,iron,light);
    }
    post(31,z,6.87,7.21,10.11,.53,iron);
    post(31,z,7.23,7.35,10.11,.61,gold);
    post(31,z,7.34,9.78,.31,.44,steel);
  }
  // Place the dial on both faces; the viewer can return to the woods.
  post(31,67,5.43,8.55,3.12,.86,iron);
  for (const s of [-1,1]) {
    const z=67+.45*s;
    face([31,5.61,z],[s,0,0],[0,1,0],[0,0,s],2.76,2.76,ivory,true);
    for (let j=0;j<12;j++) {
      const a=j*Math.PI/6;
      const tick=r=>[31+r*Math.sin(a),6.99+r*Math.cos(a),z+s*.036];
      beam(tick(1.09),tick(1.27),.08,.05,iron);
    }
    beam([31,6.99,z+.09*s],[31-.65*s,7.42,z+.09*s],.11,.055,iron);
    beam([31,6.99,z+.11*s],[31+.74*s,7.72,z+.11*s],.08,.047,iron);
  }
}

function lowerPassage(grid,{paint,post,beam}) {
  if (grid.tile(17,53,0)!==7552 || grid.tile(18,51,0)!==1544) return;
  const stone=paint(36,1,107), rim=paint(36,3,107,3,6,29,18);
  if (!stone || !rim) return;
  for (const [x,z,r] of [[37,104.16,1],[37,108.8,1],[37,102.68,5],
      [37,98.46,5],[38,94.24,4],[40,90.42,6]]) {
    for (const sign of [-1,1]) {
      const edge=x+sign*(r-.04);
      post(edge,z,.06,3.65,.26,.44,stone);
      for (const y of [.23,2.36]) post(edge,z,y,y+.22,.44,.65,rim);
      beam([edge,2.58,z],[x,3.57,z],.27,.53,stone);
    }
    post(x,z,3.29,3.99,.46,.73,rim);
  }
}

// The return to the spore forest leaves the bridge on the north at x=42.
// Sit both cable bents on the blocked parapets, well before the opening.
function suspension(grid,{paint,post,beam,turned}) {
  if (grid.tile(2,12,2)!==395 || grid.tile(18,17,2)!==395) return;
  const oak=paint(3,0,29,3,5,28,22), black=paint(47,0,13,10,19,13,21);
  const band=paint(47,0,13,7,15,15,18);
  if (!oak || !black || !band) return;
  for (const z of [25,35]) {
    for (const x of [9,35]) {
      post(x,z,-.08,8.45,.76,.75,oak);
      for (const h of [1.56,5.74,7.98]) post(x,z,h,h+.27,.94,.95,black);
      turned(x,z,8.42,.54,[[8.66,.55,band],[9.91,.04,black]]);
      beam([x,4.37,z],[x,6.27,z+Math.sign(30-z)*2.2],.38,.33,oak);
    }
    const cable=x=>[x,3.45+4.55*((x-22)/13)**2,z];
    for (let j=0;j<10;j++) {
      const x=9+j*2.6;
      beam(cable(x),cable(x+2.6),.15,.15,black);
      if (j) post(x,z,1.17,cable(x)[1],.065,.08,black);
    }
    beam([.32,1.32,z],cable(9),.16,.23,black);
    beam(cable(35),[39.5,1.3,z],.16,.23,black);
  }
  for (const x of [9,35]) {
    post(x,30,6.18,6.59,.64,10.5,oak);
    for (const z of [25,35]) beam([x,6.62,z],[x,8.27,30],.39,.26,black);
  }
}

function throneDoor(grid,{paint,post,beam,lamp}) {
  if (grid.tile(10,12,2)!==217 || grid.tile(10,17,2)!==984) return;
  const oak=paint(11,1,28,0,1,32,14), gold=paint(21,12,21,27,23,32,28);
  const glass=paint(17,4,29,28,0,32,4), stone=paint(18,3,31,4,0,21,32);
  if (!oak || !gold || !glass || !stone) return;
  for (const s of [-1,1]) {
    const x=21+s*2.96;
    for (const y of [.39,1.92,3.72]) post(x,61,y,y+.14,.23,10,gold);
    for (const z of [56.3,60.76,65.62]) {
      post(x,z,.02,4.33,.39,.38,stone);
      for (const y of [.09,2.96,3.96]) post(x,z,y,y+.21,.53,.57,gold);
      beam([x,3.63,z],[21,5.42,z],.36,.44,oak);
      beam([x,3.91,z],[21,5.71,z],.13,.37,gold);
      if (z===56.3) lamp(x-s*.21,2.17,z+.18,oak,glass);
    }
  }
}

// Raised, ribbed galleries above the four trap runs. All supports on the
// long loop start above the walls so the wind and fire cues stay visible.
function execution(grid,{paint,post,beam,face}) {
  if (grid.tile(65,50,0)!==6616 || grid.tile(65,54,0)!==6148) return;
  const stone=paint(133,3,102), wood=paint(133,1,102,2,22,28,30);
  const brick=paint(133,3,108), edge=paint(133,1,108,1,21,30,29);
  if (!stone || !wood || !brick || !edge) return;
  // Keep each span close to its owning chunk. Only the soffit is visible
  // from the corridor, so there are no duplicate caps at the bay joints.
  const rise=2.52, length=Math.hypot(3,rise);
  for (const [start,end,z] of [[20,108,69],[20,108,123],[110,140,105]]) {
    for (let x=start;x<end;x+=8) {
      const len=Math.min(8,end-x), mid=x+len/2;
      for (const s of [-1,1]) {
        const u=z+3*s;
        face([mid,3.91,u],[-s,0,0],[0,rise/length,-s*3/length],
          [0,-3/length,-s*rise/length],len,length,brick);
        face([mid,3.66,u-s*.245],[-s,0,0],[0,1,0],[0,0,-s],len,.47,wood);
        face([mid,3.66,u],[1,0,0],[0,0,1],[0,-1,0],len,.49,wood);
        beam([mid,3.82,u],[mid,6.18,z],.38,.46,edge);
        if (z!==105) continue;
        post(mid,u,0,3.74,.54,.36,stone);
        post(mid,u,2.54,2.84,.72,.61,wood);
        beam([mid,2.83,u],[mid,4.86,z+1.63*s],.41,.32,wood);
      }
      face([mid,6.04,z],[1,0,0],[0,0,1],[0,-1,0],len,.51,wood);
      for (const s of [-1,1])
        face([mid,6.04,z+s*.255],[s,0,0],[0,1,0],[0,0,s],len,.51,wood);
    }
  }
  for (const x of [23,105]) for (const s of [-1,1]) {
    const u=x+3*s;
    for (let z=76;z<120;z+=8) {
      face([u,3.91,z],[0,0,s],[-s*3/length,rise/length,0],
        [-s*rise/length,-3/length,0],8,length,stone);
      face([u-s*.245,3.72,z],[0,0,s],[0,1,0],[-s,0,0],8,.37,wood);
      face([u,3.72,z],[1,0,0],[0,0,1],[0,-1,0],.49,8,wood);
      beam([u,3.84,z],[x,6.16,z],.39,.4,edge);
    }
  }
}

// The transfer from 171 faces the bare south wall. Hang a small pair of
// the child's own drawings there, copied from the nursery's original tiles.
function drawingShelf(grid,{paint,post,face}) {
  if (grid.tile(7,14,2)!==776 || grid.tile(10,16,0)!==3004) return;
  const flowers=paint(11,6,9,1,5,30,24), colours=paint(13,6,11,1,5,30,24);
  const wood=paint(11,6,7,3,1,27,11), rose=paint(25,3,34,3,2,27,8);
  if (!flowers || !colours || !wood || !rose) return;
  post(26,33.82,1.42,1.54,7.57,.35,wood);
  for (const [x,y,tile] of [[24.28,1.79,flowers],[27.58,2.13,colours]]) {
    post(x,33.89,y-.13,y+1.95,3.03,.18,wood);
    face([x,y,33.78],[-1,0,0],[0,1,0],[0,0,-1],2.81,1.82,tile);
    for (const dx of [-1.38,1.38]) post(x+dx,33.76,y-.04,y+1.86,.091,.09,rose);
  }
}

// The web tiles continue across the floor. Hang two partial fans between
// the skirting and the lower faces of the beams, above the clear opening.
function webbedBay(grid,{paint,post,beam}) {
  if (grid.tile(4,28,2)!==156 || grid.tile(5,33,2)!==190) return;
  const oak=paint(16,1,13,9,2,17,28), silk=paint(9,0,45,14,2,17,5);
  const iron=paint(37,1,8,13,12,19,18);
  if (!oak || !silk || !iron) return;
  for (const z of [54,64]) {
    post(8.09,z,.08,3.56,.26,.4,oak);
    for (const h of [.31,2.56]) post(8.09,z,h,h+.18,.45,.55,iron);
    const span=z===64?2.24:3.52;
    const at=(j,r)=>[8.16+span*r*Math.sin(j*Math.PI/10),3.51-1.31*r*Math.cos(j*Math.PI/10),z+.23];
    for (let j=0;j<6;j++) {
      beam(at(j,.12),at(j,1),.031,.032,silk);
      if (!j) continue;
      for (const r of [.33,.58,.95]) {
        if (j===4 && r>.5) continue;
        beam(at(j-1,r),at(j,r),.025,.024,silk);
      }
    }
  }
}

// The cold-store floor is at -4. Mount the return pipes above the rack
// tops and run the narrow pair into the entrance, leaving its full width.
function chiller(grid,{paint,post,beam,turned}) {
  if (grid.tile(8,15,2)!==799 || grid.tile(7,18,0)!==4048) return;
  const ice=paint(17,-4,29,2,4,19,20), iron=paint(14,-1,35,7,17,25,21);
  const frost=paint(14,-3,35,4,4,21,18);
  if (!ice || !iron || !frost) return;
  for (const s of [-1,1]) {
    const x=15+s*.73;
    post(x,29,-.53,-.19,.31,22,iron);
    for (const z of [19,23,27,31,35,38.8]) {
      post(x,z,-.59,-.14,.44,.31,ice);
      if (z<31) continue;
      beam([15+s*.98,-1.19,z],[x,-.45,z],.16,.21,frost);
      turned(x,z,-1.12+(z%3)*.11,.02,[[-.54,.12,ice]]);
    }
  }
  post(32,25,-.51,-.2,.34,12.42,iron);
  for (const z of [19,23,27,31]) {
    post(24,z,.41,.67,20,.28,iron);
    for (const x of [15,21,27,33]) post(x,z,.54,3.94,.13,.22,frost);
    for (const x of [15.75,32]) post(x,z,-.29,.58,.27,.33,ice);
  }
}

// The central tree and the characters entering the clearing are scripted.
// Echo the glowing tips of the tree in the passage behind the encounter.
function orchard(grid,{cutout,beam},quads) {
  if (grid.tile(14,28,0)!==2048 || grid.tile(14,15,2)!==748) return;
  const branches=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 && q.n[2]===1
    && q.c[0]===29 && Math.abs(q.c[2]-31.98)<.01).sort((a,b)=>a.c[1]-b.c[1]);
  if (branches.length!==12) return;
  const bark=sample(branches[2],1,5,14,28);
  for (const [s,z,h] of [[-1,50.5,4.8],[1,51,5.7],[1,55.8,4],[-1,57,5.5]]) {
    const x=29+3.03*s;
    beam([x,1,z],[x-.32*s,h-1.44,z],.39,.46,bark);
    beam([x-.32*s,h-1.44,z],[x-1.59*s,h-.64,z],.33,.39,bark);
    beam([x-1.59*s,h-.64,z],[x-2.82*s,h,z],.19,.22,bark);
    beam([x-1.59*s,h-.64,z],[x-1.92*s,h+.38,z],.15,.19,bark);
    for (const t of [-1,1]) {
      const n=[0,0,t],right=[t,0,0];
      for (const [i,dx,dy] of [[8,1.68,-.71],[7,2.68,-.48],[9,.65,-1.62]]) {
        // These swatches are interior tiles of the crown. Trim their
        // rectangular edges and keep the fireflies in the middle rows.
        for (const [top,bottom,pad] of [[0,4,10],[4,8,5],[8,13,2],[13,22,0],[22,27,4],[27,32,9]]) {
          const y=h+dy+(32-bottom)*.05;
          cutout([x-s*dx,y,z+t*.21],right,[0,1,0],n,(32-2*pad)*.05,
            (bottom-top)*.05,sample(branches[i],pad,top,32-pad,bottom));
        }
      }
    }
  }
}

function treasury(grid,{paint,beam,post}) {
  if (grid.tile(14,28,0)!==3232 || grid.tile(14,15,2)!==182) return;
  const gold=paint(29,0,49,8,7,21,19), stone=paint(16,3,33,3,4,29,27);
  const ribbon=paint(35,1,30,10,14,18,30);
  if (!gold || !stone || !ribbon) return;
  for (const s of [-1,1]) {
    const x=29+s*.955;
    post(x,54,3.34,3.55,.29,12,stone);
    post(x,54,3.31,3.38,.35,12,gold);
    for (const z of [48,52,56,59.62]) {
      post(x,z,0,3.35,.18,.45,stone);
      for (const h of [.29,2.24,3.5]) post(x,z,h,h+.17,.32,.61,gold);
      beam([x,2.49,z],[29,3.38,z],.21,.48,stone);
      beam([x,2.4,z],[29,3.29,z],.08,.52,gold);
    }
    for (const x of [16.1,41.9]) {
      const z=39+5.8*s;
      post(x,z,0,3.94,.54,.72,ribbon);
      for (const h of [.26,2.62,3.69]) post(x,z,h,h+.16,.69,.96,gold);
      beam([x,2.76,z],[x+Math.sign(29-x)*1.51,3.81,z],.29,.57,stone);
    }
  }
  for (const z of [48,52,56,59.62]) {
    post(29,z,3.17,3.99,.36,.54,ribbon);
    post(29,z,3.07,3.23,.44,.61,gold);
  }
}

// The armour stands on the north side. Break the opposite panelled wall
// into bays of the same pitch and stop at the gap in front of the dice.
function armourHall(grid,{paint,post,beam}) {
  if (grid.tile(57,7,2)!==877 || grid.tile(63,9,0)!==2912) return;
  const brass=paint(125,6,9,16,20,32,28), slate=paint(41,0,29,4,11,24,29);
  const white=paint(25,4,33,6,7,26,13);
  if (!brass || !slate || !white) return;
  for (const y of [.99,3.46]) post(112,21.91,y,y+.11,34,.34,white);
  for (let x=95;x<=127;x+=4) {
    post(x,21.92,.05,3.98,.43,.39,slate);
    for (const y of [.28,1,3.33]) post(x,21.91,y,y+.14,.57,.51,brass);
    if (x===127) break;
    for (const s of [-1,1]) {
      const side=x+2+s*.63;
      beam([side,2.25,21.93],[x+2,3.16,21.93],.084,.23,brass);
      beam([side,2.25,21.93],[x+2,1.34,21.93],.084,.23,brass);
    }
    post(x+2,21.94,1.99,2.51,.43,.25,slate);
  }
}

function saintsGallery(grid,{paint,post,beam}) {
  if (grid.tile(1,28,0)!==2912 || grid.tile(4,25,2)!==127) return;
  const red=paint(9,-4,57,12,7,28,21), oak=paint(11,-1,60,1,1,28,15);
  const trim=paint(11,-3,60,2,18,30,27);
  if (!red || !oak || !trim) return;
  for (const h of [-2.91,.44,2.4]) post(28,59.84,h,h+.17,56,.41,trim);
  for (let x=2;x<56;x+=6) {
    post(x,59.88,-4,3,.58,.52,oak);
    for (const y of [-3.7,-2.92,.32,2.29]) post(x,59.85,y,y+.26,.82,.74,trim);
    post(x,59.58,-2.62,.32,.32,.15,red);
    beam([x,-.47,59.82],[x,1.54,58.47],.54,.52,oak);
    beam([x,1.54,58.47],[x,2.41,56],.51,.5,trim);
    beam([x,2.41,56],[x,1.54,53.53],.51,.5,trim);
    beam([x,1.54,53.53],[x,.72,52.01],.54,.52,oak);
    post(x,56,2.09,2.96,.73,.75,red);
  }
}

// The pursuing figure needs an uninterrupted sightline down a single
// tile. Irregular breaks in the masonry preserve slivers of the night sky.
function clownAlley(grid,{paint,post,beam}) {
  if (grid.tile(12,78,0)!==1537 || grid.tile(11,78,0)!==6680) return;
  const stone=paint(24,3,157,0,5,32,30), edge=paint(23,4,11,3,1,15,31);
  if (!stone || !edge) return;
  for (const z of [68,77,86,104,113,128,137,146,155]) {
    for (const s of [-1,1]) {
      const x=25+.96*s;
      post(x,z,.03,3.31,.18,.63,stone);
      post(x,z,2.57,2.81,.38,.81,edge);
      if ((z===137 || z===77) && s===1) continue;
      beam([x,2.91,z],[25+.49*s,3.76,z],.33,.61,edge);
      beam([25+.49*s,3.76,z],[25,4.13,z],.32,.57,stone);
    }
    if (z!==137 && z!==77) post(25,z,3.79,4.35,.37,.72,edge);
  }
}

// Above the log lintel only. The jumping house is a pair of live events
// which can approach the gate from the north.
function giantGate(grid,{paint,post,beam,turned}) {
  if (grid.tile(17,28,0)!==3200 || grid.tile(14,24,2)!==854) return;
  const oak=paint(22,3,9,12,4,23,16), pale=paint(48,1,9,2,3,13,15);
  const cap=paint(63,6,41,12,4,23,16), dark=paint(65,6,41,2,3,13,15);
  if (!oak || !pale || !cap || !dark) return;
  for (const s of [-1,1]) {
    const x=36+s*6.06;
    for (const y of [1.12,3.72,4.56]) post(x,53,y,y+.27,1.14,1.03,dark);
    post(x,53,4.81,5.61,.62,.63,pale);
    turned(x,53,5.53,1.24,[[5.68,1.42,pale],[6.21,.92,cap],[6.45,.36,cap]],cap);
    beam([x,4.82,53],[36,7.32,53],.42,.71,oak);
    beam([36+s*2.76,4.65,53],[36,7.13,53],.29,.47,pale);
    post(36+s*4,53,4.54,5.68,.24,.53,dark);
  }
  post(36,53,4.16,7.66,.38,.79,oak);
  post(36,53,4.03,4.38,1.14,.95,dark);
}

// The three portcullises move independently. Carry an inset ceiling
// across the bars without extending their silhouettes into the lane.
function gatehouse(grid,{paint,post,beam},quads,mapId) {
  if (grid.tile(3,1,0)!==1550 || grid.tile(23,9,2)!==358) return;
  const panel=paint(5,0,1,2,3,13,15), rim=paint(61,6,29,12,4,23,16);
  const iron=paint(43,1,28,19,19,30,31);
  if (!panel || !rim || !iron) return;
  // The same basement appears before and after the encounter. Map 19
  // already has a ceiling with recessed lights. Keep its middle open.
  for (let z=2;z<28;z+=4) {
    if (mapId===81) post(6,z,4.02,4.31,4.18,4,panel);
    else for (const x of [4.55,7.45]) post(x,z,3.96,4.09,1.14,4,panel);
    for (const s of [-1,1]) {
      post(6+s*1.24,z,3.91,4.04,.15,4,rim);
      beam([6+s*1.98,3.66,z],[6+s*1.41,3.93,z],.18,3.99,iron);
    }
  }
  for (const z of [.32,6.27,10.46,14.43,18.7,23.69,27.56]) {
    post(6,z,3.75,4.01,4,.34,iron);
    post(6,z,3.72,3.8,3.64,.21,rim);
    for (const x of [4.08,7.92]) {
      post(x,z,.03,3.84,.21,.4,panel);
      for (const y of [.75,3.43]) post(x,z,y,y+.12,.33,.46,rim);
    }
  }
  // Stop the brackets short of the lamplit door at x=47.
  for (let x=6;x<54;x+=6) {
    if (mapId===81) post(x+3,30,4.02,4.31,6,4,panel);
    for (const s of [-1,1]) {
      const z=30+s*1.93;
      post(x+3,z,3.57,3.88,6,.33,panel);
      post(x+3,z,3.52,3.64,6,.42,rim);
      if (x===6 || x===48) continue;
      post(x,z,.03,3.57,.46,.24,iron);
      for (const y of [1.01,2.42]) post(x,z,y,y+.15,.53,.41,rim);
      beam([x,2.62,z],[x,3.69,30+s*.85],.47,.24,panel);
    }
    if (x!==6 && x!==48) post(x,30,3.63,3.96,.38,4.06,iron);
  }
}

// Two stacked cake levels. Carry the filling between the wafer walls
// above the striped piers, then fold a second layer into a shallow roof.
function shortcake(grid,{paint,post,beam}) {
  const upper=grid.w===60;
  if (upper ? grid.tile(6,28,1)!==4328 : grid.tile(21,46,2)!==775) return;
  const cream=upper?paint(101,4,13,12,4,23,16):paint(39,4,21,19,19,30,31);
  const red=upper?paint(57,4,41,4,16,15,28):paint(85,4,73,19,19,30,31);
  const crumb=upper?paint(29,4,31,19,19,30,31):paint(78,3,1,12,4,23,16);
  if (!cream || !red || !crumb) return;
  const lanes=upper?[[12,46,60,[46.4,51.5,57.8]]]:[[6,6,16,[8.3,13.1]],[81,0,16,[2,7,12]]];
  for (const [x,start,end,bays] of lanes) {
    const r=x===81?3:2;
    for (const s of [-1,1]) {
      const edge=x+s*r;
      for (let z=start;z<end;z+=4) {
        const size=Math.min(4,end-z),mid=z+size/2;
        beam([edge,3.83,mid],[x,5.24,mid],.36,size,cream);
        post(edge,mid,3.61,3.86,.53,size,red);
        post(edge,mid,3.45,3.62,.42,size,crumb);
      }
      for (const z of bays) {
        post(edge,z,0,3.87,.31,.46,cream);
        for (let i=0;i<5;i++) post(edge,z,.28+i*.7,.54+i*.7,.38,.51,red);
        beam([edge,2.85,z],[x+s*r*.62,4.14,z],.25,.48,crumb);
        beam([edge,3.61,z],[x,4.94,z],.33,.5,red);
        beam([edge,3.47,z],[x,4.8,z],.15,.52,cream);
      }
    }
    for (const z of bays) post(x,z,4.53,5.44,.57,.57,crumb);
  }
}

// West sluice. Keep the barred window on the north wall visible.
// The handwheel is on the south return, inside the depth of its housing.
function shutoff(grid,{paint,post,beam}) {
  if (grid.tile(1,19,0)!==1538 || grid.tile(6,11,0)!==1538) return;
  const heat=paint(55,0,69,4,16,15,28), brass=paint(61,4,61,19,19,30,31);
  const metal=paint(53,4,9,4,16,15,28), grime=paint(53,0,41,12,4,23,16);
  if (!heat || !brass || !metal || !grime) return;
  for (const z of [38.25,41.75]) {
    post(7.25,z,3.27,3.64,14.5,.34,metal);
    for (const x of [1,4.2,7.4,9.76,13]) {
      post(x,z,3.18,3.73,.26,.48,brass);
      post(x,z,3.72,4,.18,.32,grime);
    }
  }
  for (const x of [4.2,9.76,13]) {
    post(x,40,3.63,3.88,.25,4,metal);
    post(x,40,3.55,3.68,.38,.73,grime);
  }
  post(7.4,41.88,.01,3.46,.39,.29,metal);
  for (const h of [.27,1.55,2.89]) post(7.4,41.84,h,h+.27,.56,.39,grime);
  post(7.4,41.67,1.59,1.79,.25,.26,brass);
  const rim=i=>[7.4+.52*Math.cos(i*Math.PI/6),1.69+.52*Math.sin(i*Math.PI/6),41.57];
  for (let i=0;i<12;i++) {
    beam(rim(i),rim(i+1),.071,.085,heat);
    if (i%3===0) beam([7.4,1.69,41.57],rim(i),.062,.061,heat);
  }
}

// A carved wheel on the east gable, repeating the colours of the
// roundabout across the moat. The bridge starts at z=16.
function roseWindow(grid,{paint,post,beam}) {
  if (grid.tile(38,7,2)!==16 || grid.tile(34,7,0)!==6284) return;
  const stone=paint(27,6,19,19,19,30,31), dark=paint(47,12,7,19,19,30,31);
  const brass=paint(65,12,13,2,3,13,15), crimson=paint(47,12,13,2,3,13,15);
  if (!stone || !dark || !brass || !crimson) return;
  for (const z of [.58,5.71,15.26]) {
    post(70.18,z,0,12,.64,.85,stone);
    for (const y of [.49,1.61,10.6,11.79]) post(70.23,z,y,y+.29,.87,1.09,dark);
    post(70.51,z,1.89,10.59,.11,.17,brass);
  }
  for (const y of [1.33,10.96]) {
    post(70.14,8,y,y+.32,.51,15.92,stone);
    post(70.34,8,y+.23,y+.36,.18,15.94,brass);
  }
  const at=(i,r,x=70.28)=>[x,6.32+r*Math.cos(i*Math.PI/8),10.41+r*Math.sin(i*Math.PI/8)];
  for (let i=0;i<16;i++) {
    beam(at(i,3.94),at(i+1,3.94),.55,.41,stone);
    beam(at(i,3.75,70.55),at(i+1,3.75,70.55),.19,.14,brass);
    beam(at(i,.71),at(i+1,.71),.56,.31,brass);
    beam(at(i,.98),at(i,3.76),.27,.17,dark);
    const radius=i%2===0?3.66:1.68;
    beam(at(i,radius,70.47),at(i+1,5.34-radius,70.47),.27,.21,crimson);
    if (i%2===0) beam(at(i,1.01,70.49),at(i,3.45,70.49),.19,.12,brass);
  }
  post(70.21,10.41,5.68,6.96,.46,1.28,crimson);
}
