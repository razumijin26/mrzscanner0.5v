const assert=require('node:assert/strict');
const m=require('../app/src/main/assets/pc/orientation.js');
let n=0;
const near=(a,b)=>assert.ok(Math.abs(a-b)<1e-8,`${a} != ${b}`);
for (const rotation of [0,90,180,270]) for (const mirror of [false,true]) for (const flip of [false,true]){
 const o={rotation,mirror,flip};
 for(const p of [[0,0],[1,1],[.23,.82],[.65,.17],[.5,.5]]){
  const q=m.inverse(...m.point(...p,o),o);near(q[0],p[0]);near(q[1],p[1]);n++;
 }
 const r=m.rect([.1,.4,.8,.2],o);
 near(r[2],m.quarter(o)?.2:.8);near(r[3],m.quarter(o)?.8:.2);
}
const p=m.point(.1,.2,{rotation:90,mirror:false,flip:false});near(p[0],.8);near(p[1],.1);
console.log(`PASS: ${n} point round trips + 16 transformed guide rectangles and known clockwise point`);
