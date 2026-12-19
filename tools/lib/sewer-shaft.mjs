// The R7 and R8 lips share an inset kerb. Leave a break exactly on
// the R7 stair and on the watercourse spilling over R8.
function brink(m,from,to,y,z) {
  for (let x=from;x<to;x+=2) {
    const right=Math.min(x+2,to);
    m.box((x+right)/2,y+.005,z-.27,right-x,.058,.54,m.wet,0);
    m.box((x+right)/2,y+.063,z-.46,right-x,.018,.1,m.hoop,0);
    m.box((x+right)/2,y+.063,z-.13,right-x,.034,.18,m.iron,0);
    m.box(x+.22,y+.097,z-.13,.12,.028,.12,m.trim);
  }
}

// The lamp plinths flank the one safe lane across the upper sill.
// The steps themselves still use the original ladder and grade.
export function upperSill(m) {
  brink(m,38,78,22,18);
  brink(m,80,86,22,18);
  for (const x of [77.76,80.24]) {
    m.box(x,22,17.26,.43,.58,.54,m.wet);
    m.box(x,22.58,17.26,.53,.14,.64,m.trim);
    m.lantern(x,22.72,17.26,23.76);
    m.box(x,23.72,17.26,.38,.16,.38,m.hoop);
  }
}

// The galleries on each side are shallow reliefs. The innermost face
// is 0.72 blocks from the masonry, outside the fall and both landings.
function arcade(m,x,sign) {
  const bays=[146.6,160.8,176.8,189.5];
  const at=d=>x+sign*d;
  for (let tier=0;tier<3;tier++) {
    const spring=-3.75-15*tier;
    const stone=[m.wet,m.masonry,m.vault][tier];
    const recess={...m.masonry,lampGain:[.63,.43,.29][tier]};
    for (const z of bays) {
      for (let i=0;i<3;i++) m.box(at(.255),spring-8.5+i*5,z,.53,5,1.08,stone,1);
      m.box(at(.31),spring-.38,z,.64,.42,1.4,m.trim);
    }
    for (let i=1;i<bays.length;i++) {
      const centre=(bays[i]+bays[i-1])/2;
      const radius=centre-bays[i-1]-.54;
      const point=(k,d,w=0)=>[at(d),spring+(5.72+w)*Math.sin(k*Math.PI/8),
        centre-(radius+w)*Math.cos(k*Math.PI/8)];
      for (let j=0;j<4;j++) {
        const side=centre-radius+j*radius/2;
        for (const y of [spring-8.5,spring-4.5]) {
          m.face([[at(.04),y+4,side],[at(.04),y,side],[at(.04),y,side+radius/2],[at(.04),y+4,side+radius/2]],recess,0,sign);
        }
      }
      for (let k=0;k<8;k++) {
        const a=point(k,.04), b=point(k+1,.04);
        m.face([a,[a[0],spring-.5,a[2]],[b[0],spring-.5,b[2]],b],recess,0,sign);
        m.face([point(k,.51),point(k,.51,.54),point(k+1,.51,.54),point(k+1,.51)],
          k%2 ? stone : m.trim,0,sign);
        for (const w of [0,.54]) {
          m.face([point(k,.035,w),point(k,.51,w),point(k+1,.51,w),point(k+1,.035,w)],stone,1,w ? 1 : -1);
        }
      }
      m.box(at(.29),spring-8.6,centre,.6,.47,radius*2+.06,stone);
      m.box(at(.34),spring-8.13,centre,.7,.14,radius*2+.14,m.trim);
    }
  }
  for (const z of bays) m.box(at(.25),-50,z,.51,7.75,1.24,m.vault);
}

// An overflow ring on the far retaining wall. Recess it behind the large
// riser. Both outer pipe runs remain clear of the rim and its foot.
function overflow(m) {
  const x=49,y=-10.3;
  m.turn(2,[x,y,191.04],[
    [.31,.01],[.31,4.76,m.silt],[.02,4.76,m.iron],[0,5.08,m.hoop],
    [.04,5.57,m.wet],[.24,5.57,m.vault],
  ],20);
  for (let i=-5;i<=5;i++) {
    if (!i) continue;
    const u=i*.85, half=Math.sqrt(4.76**2-u*u);
    m.box(x+u,y-half,191.23,.19,half*2,.15,m.iron,1);
  }
  for (const d of [-2.8,0,2.8]) {
    const span=2*Math.sqrt(4.76**2-d*d);
    m.box(x,y+d-.13,191.13,span,.26,.12,m.hoop,0);
  }
}

// A raised screen, high enough for the full-width drop. The comb and
// the two hanging lights give the player an early outline from upstream.
function headgate(m) {
  m.box(49,4.57,145.5,21.6,.36,.53,m.iron);
  m.box(49,4.93,145.5,21.6,.1,.64,m.hoop);
  for (let i=-10;i<=10;i++) {
    const x=49+i, toe=3.82+(i%3)*.14;
    const crown=3.9+5.8*Math.sqrt(1-(i/11)**2);
    m.box(x,toe,145.49,.18,crown+.3-toe,.23,i%3 ? m.iron : m.rust);
    m.box(x,4.66,145.18,.13,.14,.13,m.hoop);
  }
  for (const x of [39.5,58.5]) {
    m.box(x,4.45,145.49,.96,.76,.82,m.rust);
    m.lantern(x,2.91,145.5,4.54);
  }
}

export function waterfall(m) {
  brink(m,38,47,0,146);
  brink(m,51,60,0,146);
  headgate(m);
  arcade(m,38,1);
  arcade(m,60,-1);
  overflow(m);
}
