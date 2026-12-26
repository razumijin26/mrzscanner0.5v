(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.HotelRules=api;})(globalThis,function(){
const es=new Set('ARG BOL CHL COL CRI CUB DOM ECU SLV GNQ GTM HND MEX NIC PAN PRY PER ESP URY VEN'.split(' '));
function realDate(s){if(!/^\d{4}-\d{2}-\d{2}$/.test(s||''))return null;const d=new Date(s+'T00:00:00Z');return !isNaN(d)&&d.toISOString().slice(0,10)===s?d:null;}
function evaluate(f,{embassy=false,now=new Date()}={}){
 const flags=[],nat=(f.nationality||'').toUpperCase(),doc=f.document_number||'',language=nat?(es.has(nat)?'ES':'EN'):'';
 const panID=nat==='PAN'&&/^(?:8|E|N)-/i.test(doc)||/^(?:E|N)-\d/i.test(doc);
 if(nat==='USA')flags.push('Review preferred language (default EN).');
 if(!nat)flags.push('Nationality is missing; select before transfer.');
 const dob=realDate(f.birth_date),expiry=realDate(f.expiry_date);let age=null,age_group='';
 if(dob&&dob<=now){age=now.getUTCFullYear()-dob.getUTCFullYear();if(now.getUTCMonth()<dob.getUTCMonth()||(now.getUTCMonth()===dob.getUTCMonth()&&now.getUTCDate()<dob.getUTCDate()))age--;age_group=age<12?'CHILD':'ADULT';}else flags.push('Confirm birth date.');
 if(expiry){if(f.expiry_date<now.toISOString().slice(0,10))flags.push('Document expired — manual review required.');}else flags.push('Confirm expiry date.');
 if(panID)flags.push('Panama ID/residency pattern: verify; senior eligibility requires local policy confirmation.');
 if(age_group==='ADULT')flags.push('Review additional-person fee if applicable; not automatically charged.');
 if(embassy)flags.push('Embassy exemption manually selected; verify authorization.');
 return {language,client_type:embassy?'EMBASSY':nat==='PAN'?'NATIONAL':nat?'FOREIGN':'',tax_code:embassy?'01':'02',age,age_group,opera_country_code:'',flags};
}
return {evaluate,realDate};
});
