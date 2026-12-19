import { beamBuilder } from './city.mjs';

// Map 20, VXTileC. The upper course of the front railing is painted over
// walkable row 27. Only the feet at row 28 obstruct the player.
const feet = [
  [11,20,432], [12,20,441], [14,20,441], [27,20,434],
  [11,27,448], [27,27,450], [11,28,456], [27,28,458],
  [16,28,474], [18,28,476],
];
for (let z=21; z<=26; z++) feet.push([11,z,440], [27,z,442]);
for (let x=12; x<=26; x++) if (x<16 || x>18) feet.push([x,28,457]);

function matches(grid) {
  return grid.w===35 && grid.h===43 && grid.map?.tileset_id===8 &&
    grid.tile(17,28,2)===475 && grid.tile(14,18,2)===9 &&
    grid.anyPassable(17,28) && grid.anyPassable(13,20) &&
    feet.every(([x,z,t])=>grid.tile(x,z,2)===t && !grid.anyPassable(x,z));
}

// The VR mass included the house and the railings in the same twelve-block
// wall. Replace the exact footprint and restore the newly exposed side faces.
export function dorothyFence(grid, input, picture, prepare) {
  if (!matches(grid)) return input;
  const source = (x,y,z) => input.find(q => q.atlas===0 && q.c[0]===x && q.c[1]===y && q.c[2]===z);
  const boards=source(39,0,53), grass=source(23,0,39), plaster=source(54,3,39);
  const fascia=source(25,1,58), rail=source(25,3,58), letter=source(37,3,58);
  const leaves=source(27,3,58), flowers=source(43,3,58), logs=source(53,1,52);
  const sign=input.find(q=>q.atlas===0 && q.c[0]===29 && q.c[1]===5 && q.c[2]===41 && q.n[2]===1);
  if (![boards,grass,plaster,fascia,rail,letter,leaves,flowers,logs,sign].every(Boolean)) return input;
  const cells=new Set(feet.map(([x,z])=>x+grid.w*z));
  const result=input.filter(q=>{
    if (q.detail || q.atlas!==0) return true;
    const x=Math.floor((q.c[0]-.1*q.n[0])/2), z=Math.floor((q.c[2]-.1*q.n[2])/2);
    return !cells.has(x+grid.w*z);
  });
  const swatch=(q,l,t,r,b)=>{
    const [u,v]=q.uv[0].map(Math.round);
    return [u+l,v+t,u+r,v+b];
  };
  const beam=beamBuilder(result,picture,prepare);
  const face=(pos,right,up,n,w,h,uv,both=false)=>result.push(prepare({
    ...picture(pos,right,up,n,w,h,uv,0), detail:true, decal:true, both,
  }));
  const wood=swatch(fascia,1,0,7,13), grain=swatch(fascia,16,0,23,13);
  const dark=swatch(rail,5,21,11,31), trim=swatch(rail,1,8,31,14);
  const oak=swatch(fascia,1,14,31,19), support=swatch(fascia,0,20,32,32);
  const iron=swatch(sign,11,14,15,17);
  for (const [x,z] of feet) {
    const floor=z===20 ? grass : boards;
    const p=floor.p.map(([u,y,v])=>[u-floor.c[0]+2*x+1,y,v-floor.c[2]+2*z+1]);
    result.push(prepare({...floor,p}));
    // Free decking remains visible through the balusters after collision is added.
    result.push(prepare({...floor,p:p.map(([u,,v])=>[u,.008,v]),solid:false,both:false,detail:true,decal:true}));
  }
  // The plaster, log pile and adjacent trees had no face at
  // the old shared boundary. Keep them behind the open spans.
  for (const [x,z,height,dir,art] of [
    [54,41,12,1,plaster], [54,43,12,1,plaster], [54,45,12,1,plaster],
    [54,47,12,1,plaster], [54,49,12,1,plaster], [54,51,4,1,logs],
    [22,41,4,1,source(21,1,40)], [22,45,4,1,source(21,1,46)],
    ...[41,45,49,53,57].map(z=>[56,z,4,-1,source(57,1,z+1)]),
  ]) {
    if (!art) return input;
    for (let y=0; y<height; y+=2)
      face([x+.02*dir,y,z],[0,0,-dir],[0,1,0],[dir,0,0],2,2,swatch(art,0,0,32,32));
  }

  const upright=(x,z,base,top,w,d,mat)=>beam([x,base,z],[x,top,z],w,d,mat);
  const post=(x,z)=>{
    upright(x,z,0,.68,.86,.86,grain);
    upright(x,z,.68,.82,.94,.94,oak);
    upright(x,z,.82,2.65,.55,.55,wood);
    upright(x,z,2.65,3,.69,.69,grain);
    upright(x,z,3,3.15,.85,.85,trim);
    upright(x,z,3.15,3.23,.62,.62,oak);
  };
  // Each bay has an open balustrade above a board with carved diagonal braces.
  const run=(start,end,fixed,side=false)=>{
    const at=(u,y)=>side ? [fixed,y,u] : [u,y,fixed];
    const along=(lo,hi,y,h,d,mat)=>beam(at(lo,y),at(hi,y),side?d:h,side?h:d,mat);
    const count=Math.round((end-start)/4);
    for (let i=0; i<count; i++) {
      const l=start+(end-start)*i/count, r=start+(end-start)*(i+1)/count;
      if (i) post(...(side?[fixed,l]:[l,fixed]));
      const middle=(l+r)/2;
      for (const dir of [-1,1]) {
        const a=at(middle,0);
        const n=side?[dir,0,0]:[0,0,dir];
        a[side?0:2]+=dir*.34;
        face(a,side?[0,0,-dir]:[dir,0,0],[0,1,0],n,r-l-.7,.49,support);
      }
      along(l+.35,r-.35,.25,.49,.66,dark);
      along(l+.3,r-.3,.58,.2,.96,oak);
      along(l+.26,r-.26,.81,.26,.54,grain);
      along(l+.26,r-.26,2.61,.2,.52,dark);
      along(l+.29,r-.29,2.84,.26,.84,trim);
      const n=Math.max(2,Math.round((r-l-.5)/.75));
      for (let j=0; j<n; j++) {
        const u=l+.28+(r-l-.56)*(j+.5)/n;
        beam(at(u,.94),at(u,2.51),.21,.21,j%2 ? grain : wood);
        beam(at(u,1.05),at(u,1.17),.28,.28,oak);
        beam(at(u,2.26),at(u,2.38),.28,.28,oak);
      }
    }
  };
  for (const x of [23,55]) {
    post(x,41);
    run(41,57,x,true);
    post(x,57);
  }
  for (const [x,z] of [[25.5,41],[28.5,41],[29.5,41],[33.5,57],[36.5,57]]) post(x,z);
  run(23,25.5,41);
  run(23,33.5,57);
  run(36.5,55,57);
  // The emblem at (14,18) belongs to the short return beside the back gate.
  upright(29,41,0,5.55,.47,.47,wood);
  beam([28.03,5.58,41],[29.97,5.58,41],.14,.36,iron);
  for (const dir of [-1,1])
    face([29,3.87,41+dir*.25],[dir,0,0],[0,1,0],[0,0,dir],1.9,1.9,swatch(sign,0,0,32,32));

  // The postbox and three hanging planters are painted on row 27.
  const red=swatch(letter,9,16,22,19);
  upright(37,57.56,1.68,2.47,1.31,.66,red);
  upright(37,57.56,2.47,2.61,1.42,.77,swatch(letter,10,14,25,17));
  face([37,1.69,57.902],[1,0,0],[0,1,0],[0,0,1],1.3,.77,swatch(letter,5,16,28,29));
  for (const [x,art] of [[27,leaves],[43,flowers],[49,leaves]]) {
    for (const dx of [-.47,.47]) {
      upright(x+dx,57.56,1.96,2.97,.1,.11,iron);
      beam([x+dx,2.97,57.59],[x+dx,2.97,56.92],.1,.09,iron);
    }
    upright(x,57.57,1.76,2.13,1.49,.62,swatch(art,10,25,18,28));
    upright(x,57.57,2.13,2.22,1.62,.73,iron);
    upright(x,57.57,2.22,2.49,1.44,.55,swatch(art,6,16,24,23));
    for (let j=-2; j<=2; j++) {
      const dx=j*.3;
      upright(x+dx,57.57,2.48,2.65+(j%2)*.08,.32,.4,swatch(art,8+j,19,17+j,24));
    }
    face([x,1.84,57.95],[1,0,0],[0,1,0],[0,0,1],1.54,.8,swatch(art,3,15,29,28));
  }
  return result;
}

// Keep the blocked footprint intact. MapBuilder skips completely enclosed
// blocks, so anchor any buried plinth faces on the top of the same column.
export function dorothyCores(grid, fill, free, solid) {
  if (!matches(grid) || solid(22,3,40)) return;
  for (const [x,z] of feet) fill(2*x,2*z,2,2,0,3);
  for (const q of free) {
    const [x,y,z]=q.o;
    if (y<0 || y>=2 || !feet.some(([i,j])=>i===(x>>1) && j===(z>>1))) continue;
    if (solid(x-1,y,z) && solid(x+1,y,z) && solid(x,y,z-1) && solid(x,y,z+1)) {
      q.o=[x,2,z];
      q.p=q.p.map(([a,b,c])=>[a,b+y-2,c]);
    }
  }
}
