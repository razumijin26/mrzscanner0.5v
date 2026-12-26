(function(root,factory){const api=typeof module==='object'&&module.exports?factory(require('../decoder'),require('../decoder/rules')):factory(root.Decoder,root.HotelRules);if(typeof module==='object'&&module.exports)module.exports=api;else root.ScannerSimulator=api;})(globalThis,function(D,R){
function canonical(o){if(Array.isArray(o))return '['+o.map(canonical).join(',')+']';if(o&&typeof o==='object')return '{'+Object.keys(o).sort().map(k=>JSON.stringify(k)+':'+canonical(o[k])).join(',')+'}';return JSON.stringify(o);}
class Queue{
 constructor(){this.items=[];this.connected=false;this.transport='';}
 connect(transport){if(!['wifi','usb'].includes(transport))throw Error('Unknown simulated transport');this.connected=true;this.transport=transport;}
 disconnect(){this.connected=false;}
 receive(p,{manual=false}={}){
 if(!manual&&!this.connected)return {status:'disconnected'};
 const decoded=D.decode(p);if(!decoded.ok)return {status:'rejected',errors:decoded.errors};
 const key=p.session_id+'/'+p.profile_id,old=this.items.find(x=>x.key===key),fingerprint=canonical(p);
 if(old)return {status:old.fingerprint===fingerprint?'duplicate':'conflict',key};
 const item={key,fingerprint,profile:JSON.parse(JSON.stringify(p)),decoded,fields:{...decoded.fields},embassy:false,status:'pending',note:'',rules:decoded.rules};this.items.push(item);return {status:'accepted',key};
 }
 update(key,fields,embassy=false,note=''){const item=this.items.find(x=>x.key===key);if(!item)return false;item.fields=Object.fromEntries(D.fieldNames.map(k=>[k,String(fields[k]||'').trim().slice(0,300)]));item.embassy=!!embassy;item.note=String(note).slice(0,1000);item.rules=R.evaluate(item.fields,{embassy:item.embassy});item.status='pending';return true;}
 review(key){const i=this.items.find(x=>x.key===key);if(!i)return {ok:false,error:'Missing profile'};for(const k of ['first_name','last_name','document_number','nationality','birth_date','expiry_date'])if(!i.fields[k])return {ok:false,error:'Required: '+k.replaceAll('_',' ')};if(!R.realDate(i.fields.birth_date)||!R.realDate(i.fields.expiry_date)||new Date(i.fields.birth_date+'T00:00:00Z')>new Date())return {ok:false,error:'Check dates (YYYY-MM-DD)'};if(!/^[A-Z]{3}$/.test(i.fields.nationality))return {ok:false,error:'Use a three-letter nationality code'};if((i.decoded.errors.length||i.decoded.conflicts.length||i.decoded.warnings.some(w=>w.includes('century/date')||w.includes('manually edited on phone'))||i.embassy||i.rules.flags.some(f=>f.includes('expired'))||D.fieldNames.some(k=>(i.fields[k]||'')!==(i.decoded.fields[k]||'')))&&!i.note.trim())return {ok:false,error:'Add a review note explaining the exception or manual edits'};i.status='reviewed';return {ok:true};}
 remove(key){this.items=this.items.filter(x=>x.key!==key);}
}
return {Queue};
});
