(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.ProfileSchema=api;})(globalThis,function(){
const id=/^[A-Za-z0-9_-]{1,80}$/;
const obj=x=>x!==null&&typeof x==='object'&&!Array.isArray(x);
const keys=(x,allowed)=>Object.keys(x).every(k=>allowed.includes(k));
function validate(p){
 const errors=[];
 if(!obj(p))return ['Profile must be an object'];
 if(!keys(p,['schema_version','profile_id','session_id','device_id','synthetic','document','portrait']))errors.push('Unknown profile property');
 if(!['1.0','1.1'].includes(p.schema_version))errors.push('Unsupported schema_version');
 for(const k of ['profile_id','session_id','device_id'])if(typeof p[k]!=='string'||!id.test(p[k]))errors.push('Invalid '+k);
 if(p.synthetic!==true)errors.push('Only synthetic captures are accepted');
 const d=p.document;
 if(!obj(d)||!keys(d,p.schema_version==='1.1'?['mrz_raw','qr_raw','barcodes','mrz_original']:['mrz_raw','qr_raw','barcodes']))errors.push('Invalid document object');
 else{
 if(!Array.isArray(d.mrz_raw)||d.mrz_raw.length>3||d.mrz_raw.some(x=>typeof x!=='string'||!/^[A-Z0-9<]{1,44}$/.test(x)))errors.push('Invalid MRZ lines');
 if(d.mrz_original!==undefined&&(!Array.isArray(d.mrz_original)||d.mrz_original.length>3||d.mrz_original.some(x=>typeof x!=='string'||!/^[A-Z0-9<]{1,44}$/.test(x))))errors.push('Invalid original MRZ lines');
 if(d.qr_raw!==null&&(typeof d.qr_raw!=='string'||d.qr_raw.length>8192))errors.push('Invalid QR payload');
 if(!Array.isArray(d.barcodes)||d.barcodes.length>10||d.barcodes.some(b=>!obj(b)||!keys(b,['format','raw'])||typeof b.format!=='string'||!b.format.length||b.format.length>40||typeof b.raw!=='string'||!b.raw.length||b.raw.length>8192))errors.push('Invalid barcode payload');
 }
 if(p.portrait!==undefined&&p.portrait!==null){
 const m=p.portrait;
 const absent=obj(m)&&keys(m,['status'])&&m.status==='not_captured';
 const present=p.schema_version==='1.1'&&obj(m)&&keys(m,['status','attachment_id','mime_type','width','height','byte_length'])&&m.status==='captured'&&m.attachment_id===p.profile_id&&m.mime_type==='image/jpeg'&&Number.isInteger(m.width)&&m.width>=1&&m.width<=1920&&Number.isInteger(m.height)&&m.height>=1&&m.height<=1920&&Number.isInteger(m.byte_length)&&m.byte_length>=4&&m.byte_length<=2000000;
 if(!absent&&!present)errors.push('Invalid portrait metadata');
 }
 return errors;
}
function make(id,document,session='lab-session',device='synthetic-phone'){return {schema_version:'1.0',profile_id:id,session_id:session,device_id:device,synthetic:true,document,portrait:{status:'not_captured'}};}
return {validate,make};
});
