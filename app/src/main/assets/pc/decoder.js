(function(root,factory){const api=typeof module==='object'&&module.exports?factory(require('../shared/profile'),require('./mrz'),require('./rules')):factory(root.ProfileSchema,root.MRZ,root.HotelRules);if(typeof module==='object'&&module.exports)module.exports=api;else root.Decoder=api;})(globalThis,function(S,M,R){
const fieldNames=['first_name','last_name','document_type','document_number','nationality','issuing_country','birth_date','expiry_date','sex'];
function decode(p,now=new Date()){
 const errors=S.validate(p);if(errors.length)return {ok:false,errors,warnings:[],fields:{},checks:[],format:null,verified:false};
 const d=p.document, fields={},warnings=[],conflicts=[],sources={};let mrz=null;
 const merge=(values,source)=>{for(const k of fieldNames){const v=values[k];if(typeof v!=='string'||!v)continue;if(fields[k]&&fields[k]!==v){conflicts.push({field:k,kept:fields[k],other:v,source});continue;}fields[k]=v;sources[k]=sources[k]?sources[k]+' + '+source:source;}};
 if(d.mrz_original&&d.mrz_original.join('\n')!==d.mrz_raw.join('\n'))warnings.push('MRZ manually edited on phone — compare original capture before review.');
 if(d.mrz_raw.length){mrz=M.parse(d.mrz_raw,now);merge(mrz.fields,'MRZ');errors.push(...mrz.errors);warnings.push(...mrz.warnings);}
 const read=(raw,source)=>{if(!raw)return;try{const x=JSON.parse(raw);if(x&&x.kind==='arrival-desk-synthetic-v1'&&x.synthetic===true&&x.fields&&typeof x.fields==='object'){merge(x.fields,source);warnings.push(source+' synthetic adapter: fields are not authenticated.');return;}}catch{}warnings.push(source+' retained as raw text; no format adapter applied.');};
 read(d.qr_raw,'QR');d.barcodes.forEach((b,i)=>read(b.raw,'Barcode '+(i+1)));
 if(!Object.keys(fields).length)warnings.push('No decoded fields; enter values manually after reviewing raw input.');
 if(conflicts.length)warnings.push('Conflicting data sources — compare raw evidence before review.');
 return {ok:true,fields,sources,conflicts,errors,warnings,format:mrz?.format||null,checks:mrz?.checks||[],verified:mrz?.valid===true,rules:R.evaluate(fields,{now})};
}
return {decode,fieldNames};
});
