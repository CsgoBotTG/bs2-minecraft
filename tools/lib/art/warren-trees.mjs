import { sample } from '../workshop.mjs';

// Each tree occupies two cells. The donor draws either crossed cards or
// a hollow box with a repeated half-tree down both narrow ends.
export function gardenTrees(quads, {beam,post,turned}) {
  const removed = new Set();
  const trees = [[10,133],[22,143],[40,151],[88,147],
    [32,147,true],[56,147,true],[64,151,true],[78,147,true],
    [94,49,false,true],[106,53,false,true]];
  const cards = (x,z) => quads.filter(q => q.atlas===0 && !q.solid && !q.detail &&
    Math.abs(q.c[0]-x)<2.01 && Math.abs(q.c[2]-z)<1.01 && q.c[1]>.8 && q.c[1]<=3);
  const front = (group,x,top) => group.find(q=>q.n[2]===1 && q.c[0]<x && (q.c[1]>2)===top);
  const trunk = front(cards(94,49),94,false);
  if (!trunk) return quads;
  const bark = sample(trunk,28,5,31,16);
  for (const [x,row,fir,bare] of trees) {
    const group=cards(x,row), top=front(group,x,true), foot=front(group,x,false);
    if (!top || !foot || ![8,12].includes(group.length)) continue;
    // Removing the cards also keeps their back faces off the wall texture.
    for (const q of group) removed.add(q);
    const z=bare ? row+(x===94?-.63:.63) : row;
    const h=3.45+(x%7)*.095;
    post(x,z,0,bare?2.54:2.99,.43,.45,bark);
    for (const s of [-1,1]) {
      beam([x,0.63,z],[x+s*.74,.08,z],.24,.32,bark);
      if (!fir) beam([x,1.22,z],[x+s*.95,2.14,z],.2,.22,bark);
      if (bare) {
        beam([x+s*.91,2.08,z],[x+s*1.72,2.34,z],.13,.14,bark);
        beam([x+s*.91,2.08,z],[x+s*.81,3.01,z],.14,.16,bark);
        beam([x,2.48,z],[x,3.27,z+s*.31],.18,.16,bark);
        beam([x,3.19,z+s*.28],[x,3.86,z+s*.24],.1,.12,bark);
      }
    }
    if (bare) continue;
    if (fir) {
      const green=sample(foot,14,2,31,12), tip=sample(top,22,18,31,30);
      for (let i=0;i<3;i++) {
        const y=.86+i*.84, r=.96-i*.19;
        turned(x,z,y,.21,[[y+.25,r,green],[i===2?h+.21:y+1.41,.08,tip]],tip);
      }
    } else {
      const light=sample(top,18,10,31,29), dark=sample(foot,7,1,25,14);
      turned(x,z,1.42,.25,[[2.21,1.38,dark],[2.67,1.49,dark],[h,.57,light]],light);
      for (const s of [-1,1]) {
        const y=1.86+(s===1?.26:0);
        turned(x+s*.97,z+s*.31,y,.21,[[y+.39,.77,dark],[y+.96,.42,light]],light);
      }
    }
  }
  return quads.filter(q=>!removed.has(q));
}

// On 51 the three tiles of a vertical stack are all jars. The original
// cross showed six mouths floating above one another when viewed edge-on.
export function jarRacks(quads, {turned,post,beam}, trim) {
  for (const x of [31,43]) {
    const cards=quads.filter(q=>q.atlas===0 && !q.solid && !q.detail &&
      q.c[0]===x && q.c[2]===39 && [1,3,5].includes(q.c[1]));
    if (cards.length!==6) continue;
    const jar=cards.find(q=>q.c[1]===1 && q.n[2]===1);
    if (!jar) continue;
    const clay=sample(jar,3,10,12,16), rim=sample(jar,12,1,18,3), inside=sample(jar,13,5,20,9);
    for (const q of cards) q.used=true;
    for (const side of [-1,1]) for (const end of [-1,1])
      post(x+side*.88,39+end*.88,0,4,.14,.14,trim);
    for (let i=0;i<3;i++) {
      const y=.16+i*1.28;
      beam([x,y-.16,39],[x,y,39],1.84,1.84,trim);
      for (const s of [-1,1])
        turned(x,39+s*.4,y,.21,[[y+.64,.39,clay],[y+.91,.25,clay],
          [y+1,.28,rim],[y+1.01,.19,rim],[y+.88,.18,inside]],inside);
    }
    beam([x,3.91,39],[x,4.07,39],1.96,1.96,trim);
  }
}
