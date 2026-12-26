// Sweep a tapered limb or spar along a hand-drawn line. Keep one shared ring
// at each elbow so the outside of a bend never opens up when seen from below.
const minus = (a,b) => [a[0]-b[0], a[1]-b[1], a[2]-b[2]];
const cross = (a,b) => [a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]];
const unit = a => {
  const length = Math.hypot(...a);
  return a.map(x => x/length);
};

export function wood(quads, prepare) {
  function panel(p, [l,t,r,b], gain) {
    const n = unit(cross(minus(p[1],p[3]), minus(p[2],p[0])));
    quads.push(prepare({ p, n, uv:[[l,t],[l,b],[r,b],[r,t]], atlas:0,
      solid:false, both:false, detail:true, decal:true, lampGain:gain }));
  }

  // Points are [x,y,z,radius] in block units. Split the octagonal ends into
  // three quads instead of using zero-area triangles at the centre.
  function limb(points, colour, sides=4, gain=1) {
    let radial, previous;
    for (let k=0; k<points.length; k++) {
      const centre = points[k], radius = centre[3];
      const axis = unit(minus(points[k+1] ?? centre, points[k-1] ?? centre));
      // Carry the previous ring's orientation into the next tangent plane.
      if (!radial || Math.hypot(...cross(axis,radial)) < .01)
        radial = Math.abs(axis[2]) < .9 ? [0,0,1] : [1,0,0];
      const across = unit(cross(axis,radial));
      radial = cross(across,axis);
      const ring = Array.from({length:sides}, (_,i) => {
        const a = (2*i+1)*Math.PI/sides;
        return radial.map((v,j) => centre[j]+radius*(v*Math.cos(a)+across[j]*Math.sin(a)));
      });
      if (previous) for (let i=0; i<sides; i++) {
        const j = (i+1)%sides;
        panel([ring[i],previous[i],previous[j],ring[j]], colour, gain);
      }
      if (!k || k===points.length-1) for (let i=1; i<sides-1; i+=2) {
        const p = [ring[0],ring[i],ring[i+1],ring[i+2]];
        panel(k ? p : p.reverse(), colour, gain);
      }
      previous = ring;
    }
  }

  // A low hanging, uneven mass of leaves. Offset the top to break up the
  // straight skyline of the repeated edge tiles.
  function crown(x,y,z,rx,ry,rz,colour,lean=0) {
    const ring = (h,r,shift) => [[-.6,1],[.7,1],[1,.34],[1,-.65],[.38,-1],[-.65,-1],[-1,-.5],[-1,.6]]
      .map(([u,v]) => [x+rx*r*u+shift,y+h*ry,z+rz*r*v]);
    const low=ring(-1,.58,-lean), mid=ring(-.24,1,0), high=ring(1,.73,lean);
    for (let i=0; i<8; i++) {
      const j=(i+1)%8;
      panel([mid[i],low[i],low[j],mid[j]], colour, .73);
      panel([high[i],mid[i],mid[j],high[j]], colour, .95);
    }
    for (let i=1; i<7; i+=2) {
      panel([high[0],high[i],high[i+1],high[i+2]], colour, 1);
      panel([low[0],low[i+2],low[i+1],low[i]], colour, .64);
    }
  }
  return { limb, crown };
}
