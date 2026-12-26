"use strict";
// Preview-only transform: flip in source coordinates, THEN rotate clockwise.
const PreviewMath=(()=>{
  const point=(x,y,o)=>{
    if(o.mirror)x=1-x;if(o.flip)y=1-y;
    switch(o.rotation){case 90:return [1-y,x];case 180:return [1-x,1-y];case 270:return [y,1-x];default:return [x,y];}
  };
  const inverse=(x,y,o)=>{
    let a=x,b=y;
    switch(o.rotation){case 90:a=y;b=1-x;break;case 180:a=1-x;b=1-y;break;case 270:a=1-y;b=x;break;}
    return [o.mirror?1-a:a,o.flip?1-b:b];
  };
  const rect=(v,o)=>{
    const points=[[v[0],v[1]],[v[0]+v[2],v[1]],[v[0],v[1]+v[3]],[v[0]+v[2],v[1]+v[3]]].map(p=>point(...p,o));
    const left=Math.min(...points.map(p=>p[0])),top=Math.min(...points.map(p=>p[1]));
    return [left,top,Math.max(...points.map(p=>p[0]))-left,Math.max(...points.map(p=>p[1]))-top];
  };
  const quarter=o=>o.rotation===90||o.rotation===270;
  return {point,inverse,rect,quarter};
})();
if(typeof module!=="undefined")module.exports=PreviewMath;
