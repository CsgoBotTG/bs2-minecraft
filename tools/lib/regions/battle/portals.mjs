import { workshop } from '../../workshop.mjs';

// Leave the individual portals, tight hedges, overhead machinery and
// paired chests alone. 247 already has a wheel just over the door.
const bespoke = new Set([203,207,211,213,214,218,226,227,247,257,278,287,301,403,405,406]);
const timber = new Set([209,216,217,221,222,228,230,235,245,249,250,253,285,286,289,294,295,300,305,308,404]);
const spires = new Set([210,219,220,224,229,233,239,241,243,246,251,258,259,288,290,296,297,303,309,315]);

export function portals(id,grid,quads,picture,prepare) {
  if (bespoke.has(id) || !grid?.map?.events) return;
  const door=[...grid.map.events.values()].find(e=>e.name==='扉' || e.name===']');
  if (!door) return;
  const x=door.x*2+1, z=door.y*2, y=[228,229,283].includes(id)?-4:0;
  const floor=quads.find(q=>q.solid && q.atlas===0 && q.c[1]===y && q.c[0]===x && q.c[2]===z+1)
    ?? quads.find(q=>q.solid && q.atlas===0 && q.c[1]===y);
  const wall=quads.find(q=>q.solid && q.atlas===0 && Math.abs(q.n[1])<.1 && q.c[1]===y+1) ?? floor;
  if (!floor || !wall) return;
  const swatch=(q,pad)=> {
    const [u,v]=[0,1].map(k=>Math.round(Math.min(...q.uv.map(p=>p[k]))));
    return [u+pad,v+pad,u+32-pad,v+32-pad];
  };
  const iron=swatch(wall,3), oak=swatch(wall,6), trim=swatch(floor,5), light=swatch(floor,12);
  const gains=new Map([[iron,.39],[oak,.85],[trim,1.24],[light,2.38]]);
  const {beam,post}=workshop(quads,(...args)=>({...picture(...args),mat:args[6]}),
    q=>prepare({...q,lit:q.mat===light,lampGain:gains.get(q.mat)}));
  // Both regular and boss leaves animate at z+.04. The posts are behind
  // that plane and entirely inside the trigger cell. Link them overhead
  // so the return is visible even from the edge of the door.
  const lintel=y+4.31;
  for (const s of [-1,1]) {
    const X=x+s*.82;
    post(X,z+.32,y,lintel,.24,.44,oak);
    post(X,z+.548,y+.52,lintel-.44,.09,.045,iron);
    for (const lo of [y,lintel-.48]) {
      post(X,z+.34,lo,lo+.37,.31,.51,iron);
      post(X,z+.34,lo+.32,lo+.406,.32,.54,trim);
    }
    post(X,z+.35,y+2.53,y+3.07,.275,.51,light);
    for (const h of [y+2.5,y+2.76,y+3.06]) post(X,z+.35,h,h+.057,.312,.54,iron);
  }
  post(x,z+.2,lintel,lintel+.24,2.99,.74,iron);
  post(x,z+.2,lintel+.24,lintel+.32,3.05,.79,trim);

  if (timber.has(id)) {
    // Deep pitched hood, visible from either side of a freestanding door.
    for (const s of [-1,1]) {
      beam([x+1.66*s,lintel+.21,z+.2],[x,lintel+1.04,z+.2],.17,1.14,oak);
      for (const d of [-.4,.8])
        beam([x+1.71*s,lintel+.17,z+d],[x,lintel+1.04,z+d],.104,.076,trim);
    }
    post(x,z+.2,lintel+.31,lintel+.92,.14,.22,light);
  } else if (spires.has(id)) {
    for (const s of [-1,1]) {
      for (let k=0;k<3;k++) {
        const X=x+s*(.45+k*.42), h=lintel+.62+k*.29;
        post(X,z+.2,lintel+.31,h,.32,.41,oak);
        post(X,z+.2,h,h+.17,.14,.19,light);
      }
      beam([x+s*.32,lintel+.67,z+.2],[x,lintel+1.42,z+.2],.11,.23,trim);
    }
    // A central tenon ties the two upper ribs into the lintel.
    post(x,z+.2,lintel+.29,lintel+1.39,.13,.14,light);
    for (const h of [.38,1.09]) post(x,z+.2,lintel+h,lintel+h+.09,.22,.23,iron);
  } else {
    for (const s of [-1,1]) {
      const line=[[1.36,.32],[.97,.72],[.5,.91],[0,.97]];
      for (let i=1;i<line.length;i++) {
        const point=([r,h])=>[x+s*r,lintel+h,z+.2];
        beam(point(line[i-1]),point(line[i]),.17,.47,oak);
      }
    }
    post(x,z+.2,lintel+.38,lintel+.84,.34,.36,light);
    post(x,z+.2,lintel+.59,lintel+.65,.46,.51,iron);
  }
}
