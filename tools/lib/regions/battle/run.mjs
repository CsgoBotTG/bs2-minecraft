import { hallsOfChaos } from './halls.mjs';
import { workshop } from '../../workshop.mjs';

// The red doors of 202/e10 sit in a deep recess. Frame the whole recess
// above the moving leaves and keep the two return routes visually distinct.
function vestibule(grid, quads, picture, prepare) {
  if (grid.tile(18,4,0) !== 6472 || grid.tile(18,9,0) !== 2906) return;
  const { paint, post, beam, lamp, face } = workshop(quads, picture, prepare);
  const stone = paint(34,3,11,19,1,31,31);
  const brass = paint(31,6,9,12,27,19,30);
  const crystal = paint(35,0,19,22,6,27,11);
  const velvet = paint(37,0,19,2,2,30,30);
  if (!stone || !brass || !crystal || !velvet) return;

  for (const side of [-1,1]) {
    const x = 37 + side*1.43;
    post(x,10.26,0,3.22,.38,.44,stone);
    for (const y of [0,2.96]) {
      post(x,10.31,y,y+.23,.64,.58,stone);
      post(x,10.32,y+.23,y+.3,.67,.6,brass);
    }
    const rib = [[x,3.26], [37+side*1.21,3.91], [37,4.86]];
    for (let i=1; i<rib.length; i++) {
      const [a,b] = rib[i-1], [c,d] = rib[i];
      beam([a,b,10.26],[c,d,10.26],.33,.44,stone);
      beam([a,b,10.5],[c,d,10.5],.06,.05,brass);
    }
    const bracket = 37 + side*2.37;
    post(bracket,10.39,1.59,1.76,.61,.76,stone);
    lamp(bracket,1.83,10.48,brass,crystal);
  }
  // Extend the carpet to the threshold. Keep the whole passage level.
  for (let z=10; z<18; z+=2)
    face([37,.012,z+2],[1,0,0],[0,0,-1],[0,1,0],2,2,velvet);
  for (const x of [36.08,37.92])
    face([x,.02,18],[1,0,0],[0,0,-1],[0,1,0],.052,8,brass);
}

export function run(mapId, grid, quads, picture, prepare) {
  hallsOfChaos(mapId,grid,quads,picture,prepare);
  if (mapId === 202) vestibule(grid, quads, picture, prepare);
  if (mapId === 292 && !quads.length && grid.w === 27 && grid.h === 24) {
    // 291/e2 transfers the party here for the two prompts of 292/e2.
    // Keep the void blank. A consumed decal contributes support but no
    // visible face, texture lookup or free-standing picture.
    // Every cell is impassable in the source. The exporter samples its
    // north-west column for a wall marker. Leave that column empty under
    // (13,12) so MapBuilder cannot put a barrier through the party.
    // The other three blocks meet at the spawn centre (27,25).
    function support(x,z,width,depth) {
      const floor = prepare(picture([x,0,z],[1,0,0],[0,0,1],[0,1,0],width,depth,[0,0,0,0],0));
      quads.push({...floor, solid:true, decal:true, used:true});
    }
    support(27,22,6,2);
    support(25,24,2,1);
    support(28.5,24,3,1);
    support(27,25,6,3);
  }
  return quads;
}
