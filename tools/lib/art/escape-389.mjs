import { workshop } from '../workshop.mjs';

// The north watchers stand on rock. The south ones were painted over
// the cliff faces in VX, which leaves their feet in mid-air in 3D.
// Keep their broken spurs off the jumping line, without the red tread.
const watchers = [[4,57,13],[6,48,15],[7,47,15],[10,38,14],[14,29,15],[15,25,16]];

export function escapeSpurs(id,grid,quads,picture,prepare) {
  if (id!==389 || grid.w!==60 || grid.h!==20 || grid.map?.tileset_id!==100 ||
      grid.tile(6,8,0)!==1585 || grid.tile(5,8,0)!==1663) return quads;
  for (const [event,x,y] of watchers) {
    const actor=grid.map.events?.get(event), page=actor?.pages?.[0];
    if (actor?.x!==x || actor.y!==y || actor.pages.length!==1 || page.move_type!==0 ||
        page.graphic.direction!==8 || grid.anyPassable(x,y) ||
        grid.tile(x,y,0)!==(event===15 ? 1663 : 1601)) return quads;
  }
  const {paint,turned}=workshop(quads,picture,prepare);
  const rock=paint(13,-1,18), rim=paint(13,-1,18,0,1,32,8), dark=paint(14,-3,17,5,7,26,28);
  if (!rock || !rim || !dark) return quads;
  for (const [event,x,y] of watchers) {
    const depth=10+event%5;
    const r=event===6 || event===7 ? .98 : 1.18;
    turned(2*x+1,2*y+1,-depth,.03,[
      [-depth*.6,r*.47,dark],[-3.4,r*.72,rock],[-2.2,r*.66,dark],
      [-1.4,r*.89,rock],[-.26,r,rock],[-.06,r,rim],[0,r*.86,dark],
    ],dark);
  }
  return quads;
}
