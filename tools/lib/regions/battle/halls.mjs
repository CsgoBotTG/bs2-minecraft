import { workshop } from '../../workshop.mjs';
import { wood } from '../tide/wood.mjs';

// Masonry, metal and glass taken from the room's own static surfaces.
// The last number is the number of points on the boss seal.
const halls = new Map([
  [202, [[59,6,5],[31,6,41],[67,6,25],4]],
  [263, [[37,8,9],[36,3,21],[39,0,37],8]],
  [264, [[37,0,17],[37,0,71],[37,0,17],6]],
  [265, [[35,1,18],[37,8,9],[37,0,15],5]],
  [266, [[37,8,9],[35,8,27],[27,8,27],4]],
  [267, [[41,8,19],[35,8,61],[37,12,9],7]],
  [268, [[35,10,7],[36,3,21],[37,0,17],9]],
  [269, [[46,3,35],[27,0,41],[43,8,31],5]],
  [270, [[37,0,15],[35,8,57],[34,1,15],6]],
  [271, [[39,5,26],[32,9,1],[29,0,27],8]],
  [272, [[35,1,18],[37,10,9],[37,10,7],3]],
  [291, [[1,1,40],[1,1,40],[1,1,40],12]],
  [408, [[26,1,35],[38,3,61],[35,5,62],6]],
]);

export function hallsOfChaos(id,grid,quads,picture,prepare) {
  if (!halls.has(id) || !grid.map) return;
  const [a,b,c,points]=halls.get(id);
  const {paint}=workshop(quads,picture,prepare);
  const stone=paint(...a,3,3,29,29), gold=paint(...b,4,4,24,24), glass=paint(...c,7,7,22,22);
  if (!stone || !gold || !glass) return;
  const dark=stone.slice();
  const gains=new Map([[stone,id===271?1.55:.73],[dark,.23],[gold,id===271?3.4:1.23],
    [glass,id===291?8:id===271?2.55:1.85]]);
  const {beam,post,face}=workshop(quads,(...args)=>({
    ...picture(...args), material:args[6],
  }),q=>prepare({...q,lit:q.material===glass,lampGain:gains.get(q.material)}));
  const {limb}=wood(quads,prepare);
  const rod=(path,r,mat)=>limb(path.map(p=>[...p,r]),mat,4,gains.get(mat));

  // A hanging faceted pendant with a metal waist and a pointed bottom.
  function drop(x,y,z,h) {
    post(x,z,y,y+h,.055,.055,dark);
    post(x,z,y-.13,y+.04,.29,.29,gold);
    for (const s of [-1,1]) {
      beam([x,y-.11,z],[x+s*.23,y-.42,z],.08,.11,gold);
      beam([x+s*.23,y-.42,z],[x,y-.92,z],.07,.11,gold);
    }
    post(x,z,y-.69,y-.2,.18,.18,glass);
    post(x,z,y-.47,y-.4,.53,.25,gold);
    post(x,z,y-1.07,y-.88,.09,.09,glass);
  }

  function seal(x,y,z,r,count) {
    const polar=(i,n,radius)=>[x+radius*Math.sin(i*2*Math.PI/n),y+radius*Math.cos(i*2*Math.PI/n),z];
    for (const [radius,mat,w] of [[r,gold,.08],[r*.87,dark,.095],[r*.46,gold,.045]]) {
      rod(Array.from({length:25},(_,i)=>polar(i,24,radius)),w,mat);
    }
    for (let i=0;i<count;i++) {
      const tip=polar(i,count,r*.91);
      for (const s of [-1,1])
        beam(polar(i+s*.5,count,r*.39),tip,.068,.09,gold);
      beam(polar(i,count,r*.56),polar(i,count,r*.8),.068,.11,glass);
    }
    post(x,z,y-r*.27,y+r*.27,.095,.15,glass);
    beam([x-r*.17,y,z],[x+r*.17,y,z],.082,.14,glass);
  }

  // Rib on the inner edge of a wall. Raise the springing point over all
  // event frames, keep the centre open and leave the floor untouched.
  function arch(x,z,r,h,rise,thick) {
    for (const s of [-1,1]) {
      const path=[[1,0],[.91,.32],[.68,.63],[.37,.86],[0,1]]
        .map(([u,v])=>[x+s*u*r,h+v*rise,z]);
      rod(path,thick,stone);
      rod(path.map(([X,Y,Z])=>[X,Y,Z+thick*.78]),thick*.18,gold);
      const X=x+s*r;
      post(X,z,h-.35,h+.07,thick*2.1,thick*2.1,dark);
      post(X,z,h-.13,h+.02,thick*2.3,thick*2.3,gold);
    }
  }

  // Two matching bays in the entrance hall, with a different span at
  // the narrow fog gate. The columns hug the side walls of the approach.
  function entrance(x,z,r,h) {
    for (const s of [-1,1]) {
      const X=x+s*r;
      post(X,z,0,h,.42,.48,stone);
      post(X,z,.55,h-.6,.18,.52,dark);
      for (const lo of [0,h-.64]) {
        post(X,z,lo,lo+.52,.59,.65,dark);
        post(X,z,lo+.43,lo+.55,.64,.7,gold);
      }
      post(X,z+.27,1,h-.97,.062,.038,glass);
      // At .78 span the rib centre is .96 above the spring line. The old
      // cord stopped .42 below it and left daylight under the stone.
      drop(x+s*r*.78,h-.45,z,1.41);
    }
    arch(x,z,r,h,1.94,.35);
  }

  if (id===291) {
    // Sparse constellation above the five figures. Keep the galaxy visible.
    for (const s of [-1,1]) {
      const stars=[[0,5.2,4],[3,4.5,5],[5.7,5,6],[8.2,3.2,8],[11,4.8,10]];
      let last;
      for (const [d,y,z] of stars) {
        const X=37+s*d;
        if (last) rod([last,[X,y,z]],.021,gold);
        last=[X,y,z];
        if (!d && s<0) continue;
        post(X,z,y-.25,y+.25,.053,.052,glass);
        beam([X-.16,y,z],[X+.16,y,z],.048,.045,glass);
      }
    }
    return;
  }

  if (id===202) {
    // The low existing ceiling above the chess piece leaves room for
    // transverse brass coffers. Keep the knight and all three doors clear.
    for (const z of [30.5,34.5,38.5]) {
      arch(37,z,2.87,3.72,1.63,.23);
      for (const s of [-1,1]) {
        const x=37+s*2.85;
        post(x,z,0,3.65,.24,.3,dark);
        post(x,z,.26,3.34,.29,.12,gold);
        drop(37+s*2.38,3.98,z,.5);
      }
    }
    // A suspended orrery over the non-walkable centrepiece. The two rings
    // are tilted in opposite directions, so both are readable from either
    // side entrance. Leave the sightline to the north door clear.
    for (const s of [-1,1]) {
      const rim=Array.from({length:25},(_,i)=>{
        const a=i*Math.PI/12;
        return [37+2.22*Math.sin(a),4.42+s*.56*Math.cos(a),23+2.22*Math.cos(a)];
      });
      rod(rim,.115,gold);
      for (let i=0;i<12;i+=3) {
        const [x,h,z]=rim[i+(s<0?12:0)];
        post(x,z,h,6,.05,.05,stone);
        post(x,z,h-.1,h+.12,.24,.24,dark);
        post(x,z,h-.36,h-.09,.12,.12,glass);
      }
    }
    post(37,23,4.45,6,.16,.16,gold);
    drop(37,4.53,23,.3);

    // The library is the east arm, ashes the west. Bind the former like
    // the backs of books. The other passage has black iron and blue slits.
    for (const [cx,side] of [[13,1],[63,-1]]) {
      for (const k of [2.34,5.41,8.48]) {
        const x=cx+side*k;
        for (const s of [-1,1]) {
          const z=22+s*1.92;
          post(x,z,0,5.76,.32,.18,dark);
          post(x,z,.41,5.29,.16,.24,side>0?stone:gold);
          for (const h of [.28,1.48,4.08,5.24]) post(x,z,h,h+.14,.4,.31,gold);
          if (side>0) post(x,z,1.62,4.08,.057,.28,glass);
          beam([x,4.58,z],[x,5.53,22+s*.68],.25,.18,gold);
        }
        post(x,22,5.46,5.82,.38,4,dark);
        if (side<0) drop(x,5.12,22,.41);
      }
    }
    // Beneath the castle return leave the unmarked transfer tile untouched.
    // The fan points south over the two side piers.
    for (const s of [-1,1]) {
      for (let i=0;i<4;i++) {
        const X=37+s*(.78+.47*i);
        beam([37,4.02,43.73],[X,5.46,43.73],.09,.16,gold);
        post(X,43.73,5.36,5.55,.18,.26,glass);
      }
    }
    for (const x of [26,30,44,48]) {
      beam([x,5.47,14],[x,5.47,28],.27,.36,dark);
      for (const z of [16,25]) drop(x,4.28,z,1.24);
    }
    return;
  }

  if (id===271) {
    // Serrated red ribs around the King's fog gate. The lantern and
    // companion at the start of the slit still stand in front of the jambs.
    for (const s of [-1,1]) {
      const x=29+s*1.21;
      post(x,42.26,0,6.93,.37,.49,stone);
      for (const h of [1.3,2.5,3.7,4.9]) {
        beam([x,h,42.53],[29+s*2.91,h+1.9,42.53],.26,.24,dark);
        beam([x,h+.15,42.7],[29+s*2.91,h+2.05,42.7],.066,.13,glass);
      }
      post(x,42.55,0,6.9,.092,.11,glass);
      for (const d of [34.5,37,39.5]) {
        const edge=29+s*.97;
        post(edge,d,0,5.2,.102,.26,dark);
        post(edge,d,.25,4.8,.14,.061,glass);
        beam([edge,4.7,d],[29,5.71,d],.13,.21,stone);
      }
    }
    seal(29,5.46,42.42,1.44,8);
    for (const z of [47,54,61,66]) entrance(29,z,2.89,5.6);
    for (const s of [-1,1]) {
      const X=29+s*2.78;
      beam([X,5.58,44],[X,5.58,68],.34,.26,dark);
      beam([X,5.32,44],[X,5.32,68],.11,.105,glass);
      // Open sky above the arena. Cantilever from the high side walls,
      // inside the six-block buttresses that used to bury the lower lamps.
      const wall=29+11.08*s, hook=29+7.82*s;
      for (const z of [20.5,24.5,30.5]) {
        post(wall,z,6.18,7.88,.55,.63,stone);
        beam([wall,7.56,z],[hook,7.56,z],.23,.29,dark);
        beam([wall,6.46,z],[hook+s*.86,7.56,z],.17,.23,stone);
        post(hook,z,7.4,7.72,.29,.34,gold);
        drop(hook,5.7,z,1.86);
      }
    }
    seal(29,7,16.45,2.36,points);
    arch(29,17,4.6,5.6,4.4,.51);
    return;
  }

  // The first two steps used to reveal the same slit of sky on every
  // arena. Carry each room's materials out to the threshold, ahead of
  // the dark-hole event that occupies the centre of the player's view.
  function threshold(z,level) {
    const at=z+18.6;
    for (const s of [-1,1]) {
      const X=d=>37+s*d;
      if (id===263 || id===268) {
        // Narrow lancet windows with a split tracery and a red inset.
        for (const x of [X(1.55),X(2.25)]) {
          const Z=at-(id===263?2.51:.53);
          post(x,Z,1.04,4.08,.61,.17,dark);
          post(x,Z+.1,1.21,3.94,.4,.065,glass);
          post(x,Z+.15,1.16,3.98,.055,.06,gold);
          for (const u of [-1,1]) {
            post(x+.3*u,Z+.12,.95,4.08,.07,.12,gold);
            beam([x+.3*u,4,Z+.12],[x,4.6,Z+.12],.087,.1,gold);
          }
          for (const h of [1.35,2.7,3.58])
            post(x,Z+.16,h,h+.058,.61,.088,dark);
        }
        if (id===268) {
          // Votive candles ascend along the wall on either side of the rubble.
          for (let i=0;i<5;i++) {
            const x=X(2.74), y=1.48+.21*i, Z=at+.38+i*.54;
            post(x,Z,y-.1,y,.44,.37,dark);
            post(x,Z,y,y+.43,.11,.11,stone);
            post(x,Z,y+.43,y+.62,.064,.064,glass);
          }
        }
      } else if (id===264) {
        // The garden roots cross overhead but never in front of the gate.
        for (const dz of [1.6,5.8]) {
          const Z=at+dz, r=dz<2?2.89:4.79;
          rod([[X(r),0,Z],[X(r-.16),2.1,Z-.25],[X(r),3.4,Z],
               [X(r*.77),5.1,Z+.55],[X(.62),6.42,Z]],.28,dark);
          for (let i=0;i<7;i++) {
            const x=X(r*(1-i*.14)), y=4.53+Math.sin(i*.23)*1.68;
            rod([[x,y+.36,Z],[x-.5*s,y-.12,Z+.29],[x+.13*s,y-.77,Z+.36]],.24,stone);
            if (i%3===0) drop(x,y-.82,Z+.35,.93);
          }
        }
      } else if (id===265 || id===269 || id===270) {
        // Mine headframes, crooked rafters, and the yard and shrouds of
        // the wreck. Keep the diagonal knees high above the walking lane.
        const h=id===269?4.8+s*.41:5.12;
        const radius=dz=>dz<3?2.89:4.9;
        for (const dz of [1,4.3,8.1]) {
          const Z=at+dz, r=radius(dz);
          post(X(r),Z,0,h,.45,.5,stone);
          beam([X(r),h,Z],[37,5.5,Z],.45,.53,stone);
          beam([X(r),h-1.51,Z],[X(r-1.68),h,Z],.27,.37,gold);
          for (const y of [1.11,h-1.5,h-.45]) post(X(r),Z,y,y+.16,.5,.59,dark);
          if (id===265 && s===1) drop(37,4.56,Z,.99);
        }
        if (id===265) {
          const x=X(1.32);
          beam([x,5.1,at+.8],[x,5.1,at+9],.15,.17,dark);
        }
        if (id===270) for (let k=0;k<5;k++) {
          const Z=at+1.8+k*1.42;
          rod([[X(2.77),5.18,at+1],[X(5.06),1.1,Z+3]],.046,gold);
        }
        if (id===269) {
          // Carry the four lamps between the rafters. The near frame is
          // narrower, and the west eave sits lower than the east one.
          const x=X(2.55), seat=dz=>5.5+(h-5.5)*2.55/radius(dz);
          for (const [a,b,dz] of [[1,4.3,2.3],[4.3,8.1,6.2]]) {
            beam([x,seat(a),at+a],[x,seat(b),at+b],.16,.19,dark);
            const y=seat(a)+(seat(b)-seat(a))*(dz-a)/(b-a);
            drop(x,3.54,at+dz,y-3.54);
          }
        }
      } else if (id===266 || id===267) {
        // Pleated curtains drawn to the sides of the stage, or two
        // swallowtail standards on the stone fortress.
        for (let k=0;k<8;k++) {
          const t=k/7, x=X(1.27+t*1.45), Z=at+.58+.094*(k%2);
          const h=id===266?2.8-1.92*t:2.05+.81*(1-Math.abs(2*t-1));
          const mat=k%2?stone:gold;
          post(x,Z,h,5.03,.216,.083,mat);
          post(x,Z+.01,h-.09,h+.02,.219,.097,glass);
          if (id===267) post(x,Z+.065,3.67-.78*Math.abs(2*t-1),3.87-.78*Math.abs(2*t-1),.211,.054,dark);
        }
        beam([X(1.09),5.07,at+.65],[X(2.92),5.07,at+.65],.14,.2,gold);
      } else if (id===272) {
        for (const dz of [1,4.4,7.3]) {
          const Z=at+dz, x=X(dz<3?2.62:4.5);
          post(x,Z,.14,6.34,.42,.65,dark);
          for (let k=0;k<6;k++) {
            const h=.61+k*.94;
            post(x,Z,h,h+.18,.47,.68,glass);
            beam([x,h+.53,Z],[X(.74),6.45,Z],.073,.11,gold);
          }
        }
      } else if (id===408) {
        // Each cleared tier adds a light to the next pair of stelae.
        const x=X(1.96);
        post(x,at-2.48,.46,4.55,1.18,.17,dark);
        for (let i=0;i<=level;i++) {
          const h=1.05+.56*i;
          for (const u of [-1,1])
            beam([x+.42*u,h+.21,at-2.37],[x,h,at-2.37],.082,.073,glass);
        }
      }
    }
  }

  // The six ash chambers repeat at intervals of 34 RPG cells. Count the
  // rays from the entrance upwards, so the return route reads in reverse.
  const ashes=id===408;
  for (let floor=0;floor<(ashes?6:1);floor++) {
    const z=ashes ? 386-68*floor : 46;
    // The roof faces down only. The top view stays useful for navigation.
    for (let j=0;j<5;j++) {
      const Z=z+12+j*4;
      face([37,7.95,Z],[1,0,0],[0,0,1],[0,-1,0],10,4,dark);
      beam([32,7.74,Z],[42,7.74,Z],.4,.34,stone);
      beam([32,7.53,Z],[42,7.53,Z],.05,.26,gold);
    }
    for (const s of [-1,1]) {
      const x=37+s*.966;
      post(x,z+12.2,0,3.87,.12,.28,dark);
      for (const Z of [z+11,z+14.6]) {
        post(x,Z,.02,7.91,.12,.32,stone);
        post(x,Z,.55,5.3,.14,.095,glass);
      }
    }
    threshold(z,floor);
    entrance(37,z+18.6,2.84,4.74);
    arch(37,z+12.2,1.03,3.96,1.89,.27);
    const width=11, back=z-12;
    // Clerestory, paired flying ribs and a recessed rose over the exit.
    for (const s of [-1,1]) {
      const X=37+s*width;
      beam([X,7.76,back],[X,7.76,z+10],.42,.48,dark);
      beam([X,7.48,back],[X,7.48,z+10],.24,.12,gold);
      for (const d of [-9,-2,5,9]) {
        const Z=z+d;
        post(X,Z,0,7.9,.43,.64,stone);
        post(X,Z,0,.74,.62,.92,dark);
        post(X,Z,6.61,7.2,.61,.96,gold);
        rod([[X,6.8,Z],[X-s*.87,8.2,Z],[X-s*3.9,9.38,Z],[37,10.9,Z]],.3,dark);
        drop(X-s*1.22,6.52,Z,1.85);
      }
    }
    for (const s of [-1,1]) {
      const x=37+s*7.65;
      post(x,back+.43,0,5.51,.72,.69,stone);
      post(x,back+.8,.72,5.22,.21,.16,gold);
      post(x,back+.43,0,.74,1.05,1.1,dark);
      for (const h of [.75,5.23]) post(x,back+.43,h,h+.17,1,.99,gold);
      // Recessed traceries fill the wall either side of the return aisle.
      for (const d of [2.35,3.76,5.17]) {
        const X=37+s*d;
        post(X,back+.12,1.1,5.98,1.2,.21,dark);
        for (const side of [-1,1]) {
          post(X+side*.53,back+.31,1.3,6,.082,.17,stone);
          beam([X+side*.53,5.96,back+.31],[X,6.68,back+.31],.12,.12,gold);
        }
        post(X,back+.25,1.34,5.86,.08,.09,glass);
        for (const h of [1.12,2.31,5.1]) post(X,back+.36,h,h+.12,1.24,.16,gold);
      }
    }
    arch(37,back+.43,7.65,5.7,4.66,.48);
    seal(37,7.12,back+.72,2.28,ashes?floor+3:points);
    for (const d of [-9,-2,5,9]) {
      beam([27,8.25,z+d],[47,8.25,z+d],.17,.18,gold);
      drop(37,7.35,z+d,.95);
    }
    // One-sided vaulted roof lining. Visible from inside, open from above.
    for (const s of [-1,1]) {
      const up=[-s*.96,.28,0];
      for (let i=0;i<6;i++)
        face([37+s*11,8.03,back+2+i*4],[0,0,s],up,[-s*.28,-.96,0],4,11.47,dark);
    }
  }
}
