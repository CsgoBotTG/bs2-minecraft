// Three obstacles on 44. Tiles 372/373 make up a stump and a root. The
// standing snags 614/615 and 717 are on opposite sides of the trail.
export function orchard(grid, quads, picture, prepare, {limb,turned,paint}) {
  const cells=[[25,3,372,8],[26,3,373,8],[12,14,614,6],[13,14,615,6],[10,15,717,4]];
  const plots=new Map();
  for (const [x,z,id,h] of cells) {
    if (grid.tile(x,z,2)!==id || grid.anyPassable(x,z)) return quads;
    plots.set((2*z+1)*64+2*x+1,h);
  }
  const left=paint(20,5,31), right=paint(28,7,29);
  const bank=paint(54,1,9), bankRoot=paint(49,1,6), bankTrunk=paint(49,3,6);
  const wood=paint(25,3,28,24,1,31,31), bleached=paint(21,1,30,12,8,15,18);
  const heart=paint(51,1,8,12,11,22,14), dark=paint(51,3,8,11,13,16,24);
  const earth=paint(51,0,9), trail=paint(23,0,29), grass=paint(21,0,33);
  if (![left,right,bank,bankRoot,bankTrunk,wood,bleached,heart,dark,earth,trail,grass].every(Boolean)) return quads;
  const cut=new Set(quads.filter(q=>q.solid && q.atlas===0 && q.c[1]>0 &&
    plots.has((q.c[2]-q.n[2])*64+q.c[0]-q.n[0])));
  const tops=[...cut].filter(q=>q.n[1]===1);
  if (tops.length!==cells.length || !tops.every(q=>plots.get(q.c[2]*64+q.c[0])===q.c[1])) return quads;
  const patch=(...args)=>quads.push(prepare({...picture(...args,0),solid:true}));
  // Close the newly exposed inner faces of the four adjacent trees.
  for (const [x,z,h,s] of [[54,7,8,-1],[28,29,6,-1],[20,31,4,1]]) {
    for (let y=0; y<h; y+=2)
      patch([x,y,z],[0,0,-s],[0,1,0],[s,0,0],2,2,x===54?bank:s<0?right:left);
  }
  for (const x of [51,53]) for (let y=0; y<8; y+=2)
    patch([x,y,6],[1,0,0],[0,1,0],[0,0,1],2,2,y===0?bankRoot:bankTrunk);
  for (const [x,z] of cells)
    patch([2*x+1,0,2*z+2],[1,0,0],[0,0,-1],[0,1,0],2,2,z===3?earth:x===10?grass:trail);

  // The cut end faces the arrival point by the mirror. Shallow growth
  // rings and bark at the foot distinguish it from the long fallen limb.
  turned(51.11,7.04,.01,.95,[[.42,.66,dark],[1.08,.61,wood]],heart);
  turned(51.11,7.04,1.08,.44,[[1.1,.42,dark],[1.12,.34,heart]],heart);
  turned(51.14,7.01,1.12,.19,[[1.13,.19,dark]],dark);
  for (const [x,z] of [[50.14,7.39],[50.91,7.97],[51.93,6.32],[52.37,7.86]])
    limb([[51.1,.85,7,.38],[(51+x)/2,.29,(7+z)/2,.26],[x,.03,z,.06]],wood,6);
  limb([[53.75,.09,7.32,.16],[53.21,.43,7.25,.25],[52.41,.2,6.81,.18],
    [52.13,.02,6.42,.06]],dark,6);
  limb([[53.21,.4,7.25,.14],[52.98,.3,7.59,.1],[52.67,.07,7.94,.04]],wood);

  // The larger dead tree splits into two narrow twisted forks.
  limb([[26.15,.06,29,.68],[25.63,1.51,29.24,.49],[26.17,3.54,28.92,.36],
    [26.02,5.63,28.71,.19],[26.45,6.73,28.53,.08]],wood,8);
  limb([[25.93,2.52,29.17,.32],[26.83,3.7,29.43,.2],[27.04,4.52,29.14,.11],
    [27.64,4.88,29.29,.043]],wood,6);
  limb([[26.85,3.73,29.4,.15],[26.7,4.2,29.47,.07],[26.32,4.41,29.45,.025]],wood);
  limb([[26.08,4.73,28.82,.21],[25.17,4.14,28.91,.16],[24.46,4.68,29.17,.095],
    [24.42,5.49,28.83,.04]],wood,6);
  limb([[25.19,4.2,28.94,.11],[25.12,4.9,29.1,.06],[25.55,5.19,29.28,.022]],wood);
  for (const [x,z] of [[24.19,28.27],[24.48,29.91],[26.49,29.93],[27.84,28.96]])
    limb([[25.71,1.65,29.17,.39],[(x+25.67)/2,.5,(z+29)/2,.31],[x,.02,z,.08]],wood,6);

  limb([[21.04,.05,30.97,.41],[20.86,1.07,30.72,.24],[21.21,1.91,31.12,.19],
    [20.73,2.86,30.74,.17],[21.14,3.85,30.93,.06]],bleached,6);
  limb([[21.08,1.63,30.96,.21],[20.46,1.41,31.35,.13],[20.17,1.92,31.31,.04]],bleached);
  limb([[20.73,2.87,30.75,.15],[21.44,2.82,30.66,.11],[21.92,3.27,30.64,.04]],bleached);
  limb([[21.37,2.83,30.66,.1],[21.8,2.72,31,.06],[22.08,2.38,30.9,.02]],bleached);
  limb([[20.86,1.13,30.73,.18],[21.6,1.51,30.3,.09],[21.66,1.94,30.44,.03]],bleached);
  return quads.filter(q=>!cut.has(q));
}

// Looking south from the mirror, the last three pieces of the bank were
// flat ground. The inaccessible black tiles behind them showed through.
// Keep the roots on the three closed corners, behind the pickup at e9.
export function orchardEdge(grid,{limb,crown},bark,leaves) {
  for (const [x,z,id] of [[24,12,5],[25,11,5],[26,10,5],[14,13,5],[9,14,7]])
    if (grid.tile(x,z,2)!==id || grid.anyPassable(x,z)) return;
  for (const [x,z,h,s] of [[49,25,5.6,-1],[51,23,8.7,1],[53,21,6.8,1]]) {
    const fork=[x+.14,3.54,z+.08,.39];
    limb([[x,0,z,.81],[x-.12,1.02,z+.16,.52],fork,
      [x+.48*s,h-.8,z+.4,.28],[x-.32*s,h,z+.82,.1]],bark,6);
    for (const d of [-1,1])
      limb([[x-.12,.92,z+.16,.36],[x+.57*d,.28,z-.32*d,.23],
        [x+.86*d,.01,z-.78*d,.07]],bark);
    limb([fork,[x+1.23,h-.91,z+1.38,.22],[x+2.13,h-.49,z+1.56,.09]],bark);
    crown(x-.39*s,h,z+.64,1.89,1.56,1.74,leaves,.26*s);
    crown(x+1.98,h-.45,z+1.59,1.54,1.13,1.32,leaves,-.24*s);
    crown(x+.87,1.42,z+.94,1.56,1.46,1.43,leaves,.24*s);
  }
  // Wrap the abrupt square ends of the high cutting and stagger the
  // overhangs along both banks. Keep the garland below them visible.
  for (const [x,z,s] of [[19,28,-1],[29,26,1]]) {
    limb([[x,0,z+.91,.79],[x+.12*s,2.4,z+.65,.57],[x-.24*s,6.58,z-.17,.39],
      [x+.47*s,9.15,z-.64,.27],[x+s,10.81,z,.11]],bark,6);
    limb([[x-.22*s,6.58,z-.17,.34],[x-1.42*s,7.89,z-.37,.21],
      [x-2.37*s,8.23,z+.13,.08]],bark,6);
    crown(x-2.07*s,8.46,z+.21,2.04,1.29,1.95,leaves,.37*s);
    crown(x+.72*s,10.26,z,2.36,1.72,2.21,leaves,-.41*s);
    for (const [i,r] of [2.67,1.98,2.42,2.13,2.39].entries())
      crown(x,11.38-r*.52,31.4+i*4+(s>0?-.92:.2),r,.6+r*.52,2.31,leaves,.22*s);
  }
}
