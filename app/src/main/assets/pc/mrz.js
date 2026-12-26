(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.MRZ=api;})(globalThis,function(){
const weights=[7,3,1];
function digit(s){return String([...s].reduce((n,c,i)=>{const v=c==='<'?0:/^[0-9]$/.test(c)?Number(c):/^[A-Z]$/.test(c)?c.charCodeAt(0)-55:NaN;return n+v*weights[i%3];},0)%10);}
function name(s){const [last,...rest]=s.split('<<');return {last_name:last.replace(/<+/g,' ').trim(),first_name:rest.join(' ').replace(/<+/g,' ').trim()};}
function isoDate(s,kind,now){
 if(!/^\d{6}$/.test(s))return {value:'',warning:'Invalid '+kind+' date'};
 const yy=+s.slice(0,2),m=+s.slice(2,4),d=+s.slice(4,6),y=now.getUTCFullYear(),cand=[];
 for(let yr=y-120;yr<=y+30;yr++){if(yr%100!==yy)continue;
 const dt=new Date(Date.UTC(yr,m-1,d));if(dt.getUTCMonth()!==m-1||dt.getUTCDate()!==d)continue;
 if(kind==='birth'&&dt>now)continue;
 if(kind==='expiry'&&(yr<y-30||yr>y+20))continue;
 cand.push(dt.toISOString().slice(0,10));}
 return cand.length===1?{value:cand[0]}:{value:'',warning:kind+' date '+s+' requires manual century/date review'+(cand.length?' ('+cand.join(' / ')+')':'')};
}
function parse(input,now=new Date()){
 const lines=Array.isArray(input)?input:String(input).trim().split(/\r?\n/);
 const errors=[],warnings=[],checks=[],fields={};
 const fail=e=>({format:null,valid:false,fields,checks,errors:[e],warnings,raw:lines});
 if(!lines.every(l=>typeof l==='string'&&/^[A-Z0-9<]+$/.test(l)))return fail('Only uppercase MRZ characters A–Z, 0–9 and < are accepted');
 let a=lines[0],b=lines[1],c=lines[2],format='',birth='',expiry='';
 const check=(label,data,actual,optional=false)=>{const expected=digit(data),passed=actual===expected||(optional&&actual==='<'&&/^<+$/.test(data));checks.push({label,expected,actual,passed});};
 if(lines.length===2&&lines.every(l=>l.length===44)){
 format='TD3';Object.assign(fields,name(a.slice(5)),{document_type:a.slice(0,2).replace(/</g,''),issuing_country:a.slice(2,5),document_number:b.slice(0,9).replace(/</g,''),nationality:b.slice(10,13),sex:b[20]});birth=b.slice(13,19);expiry=b.slice(21,27);
 check('Document number',b.slice(0,9),b[9]);check('Birth date',birth,b[19]);check('Expiry date',expiry,b[27]);check('Optional data',b.slice(28,42),b[42],true);check('Composite',b.slice(0,10)+b.slice(13,20)+b.slice(21,43),b[43]);
 }else if(lines.length===2&&lines.every(l=>l.length===36)){
 format='TD2';Object.assign(fields,name(a.slice(5)),{document_type:a.slice(0,2).replace(/</g,''),issuing_country:a.slice(2,5),document_number:b.slice(0,9).replace(/</g,''),nationality:b.slice(10,13),sex:b[20]});birth=b.slice(13,19);expiry=b.slice(21,27);
 check('Document number',b.slice(0,9),b[9]);check('Birth date',birth,b[19]);check('Expiry date',expiry,b[27]);check('Composite',b.slice(0,10)+b.slice(13,20)+b.slice(21,35),b[35]);
 }else if(lines.length===3&&lines.every(l=>l.length===30)){
 format='TD1';Object.assign(fields,name(c),{document_type:a.slice(0,2).replace(/</g,''),issuing_country:a.slice(2,5),document_number:a.slice(5,14).replace(/</g,''),nationality:b.slice(15,18),sex:b[7]});birth=b.slice(0,6);expiry=b.slice(8,14);
 check('Document number',a.slice(5,14),a[14]);check('Birth date',birth,b[6]);check('Expiry date',expiry,b[14]);check('Composite',a.slice(5,30)+b.slice(0,7)+b.slice(8,15)+b.slice(18,29),b[29]);
 }else return fail('Expected TD3 (2 × 44), TD2 (2 × 36), or TD1 (3 × 30)');
 for(const x of checks)if(!x.passed)errors.push(x.label+' checksum failed');
 if(!fields.document_number||!fields.last_name||!/^([A-Z]{3}|[A-Z]{1,2}<+)$/.test(fields.nationality)||!/^[MFX<]$/.test(fields.sex))errors.push('Invalid required MRZ field');
 for(const [k,v] of [['birth',birth],['expiry',expiry]]){const r=isoDate(v,k,now);fields[k+'_date']=r.value;if(r.warning)warnings.push(r.warning);}
 if(fields.sex==='<')fields.sex='';
 return {format,valid:errors.length===0,fields,checks,errors,warnings,raw:lines};
}
return {digit,parse};
});
