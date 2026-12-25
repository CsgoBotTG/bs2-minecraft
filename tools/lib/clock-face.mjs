// Fixed architectural dial, viewed from the south. The hands point to tea time.
// Small markings are single inlays, the rim and the hands cast a silhouette.
export function dial({beam, face}, {gold, dark, ivory}, x, y, z, r) {
  function pt(a, distance, depth) {
    return [x+r*distance*Math.sin(a), y+r*distance*Math.cos(a), z+r*depth];
  }
  function mark(a, start, end, w, mat, depth=.052) {
    face(pt(a,start,depth), [Math.cos(a),-Math.sin(a),0], [Math.sin(a),Math.cos(a),0],
      [0,0,1],w*r,(end-start)*r,mat);
  }
  for (let i=0; i<32; i++) {
    const a=i*Math.PI/16, b=(i+1)*Math.PI/16;
    beam(pt(a,1,0),pt(b,1,0),r*.084,r*.12,gold);
    beam(pt(a,.66,.037),pt(b,.66,.037),r*.025,r*.076,gold);
  }
  for (let i=0; i<60; i++) {
    const a=i*Math.PI/30;
    if (i%5) mark(a,.887,.932,.013,gold);
    else {
      mark(a,.715,.922,.038,ivory);
      if (i%15===0) for (const side of [-1,1]) mark(a+side*.074,.73,.907,.027,ivory);
    }
  }
  for (const [a,length,w] of [[0,.82,.039],[Math.PI,.56,.056]]) {
    beam(pt(a,0,.108),pt(a,length,.108),r*w,r*.04,ivory);
    for (const s of [-1,1])
      beam(pt(a+s*.109,length-.138,.108),pt(a,length,.108),r*w*.8,r*.051,ivory);
  }
  beam(pt(0,0,.02),pt(0,0,.16),.183*r,.183*r,gold);
  beam(pt(0,0,.16),pt(0,0,.18),.092*r,.092*r,dark);
}
