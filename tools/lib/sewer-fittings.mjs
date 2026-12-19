// Stationary props on 56. Event positions and living pages never enter this
// list: only the two baked planes of a known, static picture are replaced.
function barrel(m,x,y,z,scale,open) {
  const { stave, rust, hoop, shadow }=m;
  const profile = [
    [0,.51],[.12,.55,rust],[.33,.61,stave],[.34,.64,hoop],[.43,.65,hoop],
    [.44,.62,rust],[.81,.62,stave],[.82,.65,hoop],[.91,.64,hoop],
    [.92,.61,rust],[1.19,.54,stave],[1.23,.57,hoop],[1.31,.57,hoop],[1.31,.47,hoop],
    [open ? .74 : 1.24,.47,rust],
  ];
  m.turn(1,[x,y,z],profile.map(([h,r,mat])=>[h*scale,r*scale,mat]));
  m.box(x,y+(open ? .69 : 1.19)*scale,z,.96*scale,.05*scale,.96*scale,open ? shadow : m.plank);
}

function glassware(m,q,id,x,y,z) {
  if (id===723 || id===724) {
    const red=m.swatch(q,1.2,id===723 ? 13 : 20,5,id===723 ? 18 : 25,14);
    const bottle = (cx,r,h,mat) => m.turn(1,[cx,y,z],[
      [0,r],[h*.57,r,mat],[h*.76,r*.45,mat],[h*.95,r*.45,mat],[h,.03,m.rust]
    ],6);
    bottle(x+.16,.155,.95,red);
    if (id===724) bottle(x-.23,.105,.59,m.swatch(q,1.1,10,10,14,16));
  } else {
    const china=m.swatch(q,.9,id===737 ? 8 : 13,id===740 ? 10 : 8,id===737 ? 24 : 17,id===740 ? 14 : 12);
    if (id===737) {
      m.turn(1,[x,y,z],[[0,.44],[.25,.5,china],[.25,.01,china]]);
    } else {
      m.turn(1,[x,y,z],[[0,.16],[.14,.29,china],[.31,.26,china],[.38,.13,china],[.43,.06,china]]);
      m.box(x+.29,y+.21,z,.25,.095,.1,china);
      if (id===732) m.turn(1,[x-.45,y,z+.27],[[0,.12],[.16,.16,china],[.16,.11,china],[.12,.08,m.shadow]],6);
    }
  }
}

function drain(m,q) {
  const [x,,z]=q.c;
  // !$sewagedrain is 32x64 including eight empty rows below the foam.
  // Seat the grating in a cast socket. Wrap the falling water around its
  // front instead of showing a second stream standing out from the wall.
  m.turn(2,[x,2.81,z-1],[[0,.95],[.42,.95,m.rust],[.42,.74,m.hoop],[.22,.74,m.iron]],12);
  m.face([[x-.86,2.3,z-.98],[x-.86,.014,z-.98],[x+.86,.014,z-.98],[x+.86,2.3,z-.98]],m.seep,2);
  const grate=m.swatch(q,0,0,0,32,24);
  m.face([[x-1,3.57,z-.74],[x-1,2.07,z-.74],[x+1,2.07,z-.74],[x+1,3.57,z-.74]],grate,2);
  for (const a of [-.39,0,.39]) m.box(x+a,2.24,z-.66,.075,1.13,.09,m.rust);
  // The stream leaves the grate almost horizontally, then bends down.
  // Join adjacent strips along the same edges, preserving the splash art.
  const path=[[19,2.46,-.77,.21,1],[22,2.35,-.41,.20,.83],[25,2.12,-.13,.18,.64],
    [35,1.46,.14,.15,.25],[45,.48,.29,.17,.12],[52,.014,.34,.29,0]];
  function edge(i,[,h,d,r,tilt]) {
    const angle=i*Math.PI/3, side=r*Math.sin(angle);
    return [x+r*Math.cos(angle),h+side*tilt,z+d+side*Math.sqrt(1-tilt*tilt)];
  }
  for (let i=1; i<path.length; i++) for (let k=0; k<6; k++) {
    const a=path[i-1], b=path[i];
    m.face([edge(k+1,a),edge(k+1,b),edge(k,b),edge(k,a)],m.swatch(q,0,12,a[0],19,b[0]));
  }
  m.face([[x-1,.025,z-.43],[x-1,.025,z+.93],[x+1,.025,z+.93],[x+1,.025,z-.43]],m.swatch(q,0,0,40,32,58),1);
}

function skiff(m,q) {
  const [x,,z]=q.c;
  const hull=m.swatch(q,0,7,22,20,28), rail=m.plank;
  // The painted gunwale is kept on the floor of the hull. This boat
  // sits across e23..25, with the pointed bow facing east.
  const sections=[[-1.9,.64],[-1.41,.87],[.64,.87],[1.49,.48],[1.94,.06]];
  const p=([s,r],sign,top)=>[x+s*(top ? 1 : .87),top ? .74 : 0,z+sign*r*(top ? 1 : .82)];
  for (let i=1; i<sections.length; i++) for (const sign of [-1,1]) {
    const a=sections[i-1], b=sections[i];
    m.face([p(a,sign,true),p(a,sign,false),p(b,sign,false),p(b,sign,true)],hull,2,sign,true);
    const inset=v=>[v[0],v[1],z+(v[2]-z)*.84];
    const A=p(a,sign,true), B=p(b,sign,true);
    m.face([A,inset(A),inset(B),B],rail,1);
  }
  for (const [s,sign] of [[sections[0],-1],[sections.at(-1),1]]) {
    m.face([p(s,-1,true),p(s,-1,false),p(s,1,false),p(s,1,true)],hull,0,sign,true);
  }
  m.face([[x-1.69,.046,z-.69],[x-1.69,.046,z+.69],[x+1.69,.046,z+.69],[x+1.69,.046,z-.69]],
    m.swatch(q,0,0,5,64,42),1);
  for (const a of [-1,.29]) m.box(x+a,.47,z,.32,.14,1.63,rail);
}

function picture(m,q) {
  const [x,,z]=q.c;
  if (z===39 && [43,51,61,71].includes(x)) return drain(m,q);
  if (z===105 && x===41) return skiff(m,q);
  // The other static pictures are blood, bones and a pair of cups.
  const y=q.p[1][1]+.029;
  const v=q.uv[2][1]===64 ? 32 : 0;
  m.face([[x-1,y,z-1],[x-1,y,z+1],[x+1,y,z+1],[x+1,y,z-1]],m.swatch(q,0,0,v,32,v+32),1);
}

function prop(m,q,id) {
  const [x,h,z]=q.c;
  const y=z<18 ? 22 : z<54 && x<38 ? 8 : 0;
  switch (id) {
    case 100:
      if (h!==23) break;
      m.box(x,y,z,1.17,.34,1.17,m.stone);
      m.box(x,y+.34,z,.52,.66,.52,m.iron);
      m.box(x,y+1,z,.62,.16,.62,m.hoop);
      m.box(x,y+1.16,z,.27,3.07,.27,m.iron);
      m.lantern(x,y+4.23,z,y+5.37);
      break;
    case 134:
    case 142: {
      // White pickup glints (83, 87, 88, 94, 98) still occupy their
      // original cells. Keep their centres visible above the open rims.
      const loot=id===142 || z!==51 || x===77 || x===85;
      barrel(m,x,y,z+(z===51 ? .32 : 0),loot ? .61 : 1,loot);
      break;
    }
    case 723: case 724: case 732: case 737: case 739: case 740:
      glassware(m,q,id,x,y,z);
      break;
    case 86:
      for (let i=0; i<3; i++) m.box(x+.34*(i-1),y,z,.24,.11,1.43,m.plank);
      m.box(x,y+.11,z,1.53,.11,.25,m.rust);
      break;
    case 150:
      m.face([[x-1,y+.02,z-1],[x-1,y+.02,z+1],[x+1,y+.02,z+1],[x+1,y+.02,z-1]],q,1);
      break;
    case 232:
      if (h===9) {
        m.box(x,y,z,1.7,.32,1.71,m.wet);
        m.box(x,y+.32,z,1.34,1.27,1.29,m.stone);
        m.box(x,y+1.59,z,1.84,.41,1.7,m.trim);
      } else {
        m.box(x,y+2,z-.36,.96,1.65,.78,m.shadow);
        m.face([[x-1,h+1,z+.045],[x-1,h-1,z+.045],[x+1,h-1,z+.045],[x+1,h+1,z+.045]],q,2,1,true);
      }
      break;
    case 968:
      // Vines follow the side of the stair instead of cutting it in half.
      m.face([[29.96,h+1,58],[29.96,h-1,58],[29.96,h-1,60],[29.96,h+1,60]],q,0,-1,true);
      break;
    case 607:
    case 113:
      if (h===y+1) m.box(x,y,z-.16,.19,3.12,.19,m.plank);
      m.face([[x-1,h+1,z],[x-1,h-1,z],[x+1,h-1,z],[x+1,h+1,z]],q,2,1,true);
      break;
  }
}

export function fittings(m,grid,quads,out) {
  const staticCells=new Set();
  for (const ev of grid.map.events.values()) {
    if (ev.pages.length!==1) continue;
    const name=ev.pages[0].graphic.character_name;
    if (['!$sewagedrain','!$_boat','!Map1_a','!Other3'].includes(name)) {
      staticCells.add(ev.x+ev.y*grid.w);
    }
  }
  for (const q of quads) {
    if (q.solid || q.detail || q.n[0]!==1 && q.n[2]!==1) { out.push(q); continue; }
    const [x,,z]=q.c;
    if (q.atlas===2 && staticCells.has((x-1)/2+(z-1)/2*grid.w)) {
      if (q.n[2]===1) picture(m,q);
      continue;
    }
    const id=grid.tile(Math.floor(x/2),Math.floor(z/2),2);
    if (q.atlas!==0 || ![100,134,142,723,724,732,737,739,740,86,150,232,968,607,113].includes(id)) {
      out.push(q);
      continue;
    }
    if (q.n[2]===1) prop(m,q,id);
  }
}
