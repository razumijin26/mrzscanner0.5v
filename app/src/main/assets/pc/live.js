(function(){
'use strict';
const by=id=>document.getElementById(id),queue=new ScannerSimulator.Queue(),attachments=new Map();
let active=null, portraitURL=null, lastTransfer='', exporting=false;
const e=(tag,t,cls)=>{const n=document.createElement(tag);if(t!==undefined)n.textContent=t;if(cls)n.className=cls;return n;};
const msg=t=>{by('reviewMessage').textContent=t;};
const item=()=>queue.items.find(i=>i.key===active);
const fieldLabel=k=>k.replaceAll('_',' ').replace(/^./,x=>x.toUpperCase());
const val=k=>by('review-'+k).value;
function status(){const x=item();if(!x)return;by('reviewStatus').textContent=x.status==='reviewed'?'Reviewed':'Pending review';by('copyReviewed').disabled=by('exportReviewed').disabled=x.status!=='reviewed';by('markReviewed').disabled=x.status==='reviewed';by('removeProfile').disabled=!!state.capture_pending&&state.capture_pending===x.profile.profile_id;}
function renderList(){by('queueCount').textContent=queue.items.length;const list=by('queueList');list.replaceChildren();if(!queue.items.length)list.append(e('p','No profiles received.'));for(const x of queue.items){const b=e('button',([x.fields.first_name,x.fields.last_name].filter(Boolean).join(' ')||'Unidentified profile'),'queue-choice'+(x.key===active?' selected':''));b.append(e('span',x.profile.profile_id.slice(0,8)+' · '+x.status+(attachments.has(x.key)?' · portrait':'')));b.onclick=()=>{active=x.key;render();};list.append(b);}}
function rules(x){const r=by('hotelRules');r.replaceChildren();for(const [k,v] of Object.entries(x.rules)){if(k==='flags')continue;r.append(e('div',fieldLabel(k)+': '+(v??'—')));}const ul=e('ul');for(const f of x.rules.flags)ul.append(e('li',f));r.append(ul);}
function change(){const x=item();if(!x)return;queue.update(active,Object.fromEntries(Decoder.fieldNames.map(k=>[k,val(k)])),by('reviewEmbassy').checked,by('reviewNote').value);rules(x);renderList();status();}
function render(){renderList();const x=item();by('reviewDetail').hidden=!x;if(portraitURL){URL.revokeObjectURL(portraitURL);portraitURL=null;}by('reviewPortrait').removeAttribute('src');if(!x)return;msg('');by('reviewTitle').textContent=x.profile.profile_id.slice(0,8)+' · '+x.profile.device_id;
 const d=x.decoded,v=by('reviewValidation');v.className='queue-validation'+(d.errors.length||d.conflicts.length?' bad':'');v.replaceChildren(e('strong',d.format?d.format+' · '+(d.verified?'MRZ checks passed':'MRZ validation failed'):'No MRZ verification'));
 const ul=e('ul');for(const r of [...d.errors,...d.warnings,...d.conflicts.map(c=>c.field+': '+c.kept+' vs '+c.other+' ('+c.source+')')])ul.append(e('li',r));if(ul.children.length)v.append(ul);
 by('reviewChecks').replaceChildren(...d.checks.map(c=>e('span',c.label+' '+(c.passed?'✓':'✕')+' ('+c.actual+'/'+c.expected+')','queue-check'+(c.passed?'':' bad'))));
 const f=by('reviewFields');f.replaceChildren();for(const k of Decoder.fieldNames){const wrap=e('div'),label=e('label',fieldLabel(k));label.htmlFor='review-'+k;const row=e('div',undefined,'queue-field'),i=e('input');i.id='review-'+k;i.value=x.fields[k]||'';i.maxLength=300;i.oninput=change;const b=e('button','Copy','secondary');b.onclick=()=>copy(i.value);row.append(i,b);wrap.append(label,row,e('small','Source: '+(d.sources[k]||'Manual entry')));f.append(wrap);}
 const photo=attachments.get(x.key);by('portraitArea').hidden=!photo;if(photo){portraitURL=URL.createObjectURL(photo);by('reviewPortrait').src=portraitURL;const m=x.profile.portrait;by('portraitMeta').textContent=m.width+' × '+m.height+' px · inspect sharpness';}
 by('reviewEmbassy').checked=x.embassy;by('reviewNote').value=x.note;by('reviewRaw').textContent=JSON.stringify(x.profile,null,2);rules(x);status();
}
async function copy(t){try{if(!navigator.clipboard)throw Error();await navigator.clipboard.writeText(t);msg('Copied.');}catch{by('manualCopyText').value=t;by('manualCopy').showModal();by('manualCopyText').select();}}
by('closeCopy').onclick=()=>by('manualCopy').close();
by('reviewNote').oninput=change;by('reviewEmbassy').onchange=change;
by('markReviewed').onclick=()=>{change();const r=queue.review(active);if(r.ok){render();msg('Profile reviewed.');}else msg(r.error);};
by('copyReviewed').onclick=()=>{const x=item();if(x?.status==='reviewed')copy(Object.entries(x.fields).map(([k,v])=>fieldLabel(k)+': '+v).join('\n')+'\n'+Object.entries(x.rules).filter(([k])=>k!=='flags').map(([k,v])=>fieldLabel(k)+': '+(v??'')).join('\n'));};
const dataURL=blob=>new Promise((resolve,reject)=>{const r=new FileReader;r.onload=()=>resolve(r.result);r.onerror=reject;r.readAsDataURL(blob);});
by('exportReviewed').onclick=async()=>{const x=item();if(x?.status!=='reviewed'||exporting)return;exporting=true;try{const attachment=attachments.get(x.key),record={record_version:'0.2',review_status:'reviewed',capture:x.profile,fields:x.fields,hotel_suggestions:x.rules,review_note:x.note,portrait_data_url:attachment?await dataURL(attachment):null};const url=URL.createObjectURL(new Blob([JSON.stringify(record,null,2)],{type:'application/json'}));const a=e('a');a.href=url;a.download=x.profile.profile_id+'-reviewed.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);msg('Synthetic review record downloaded.');}catch(err){msg('Export failed: '+err.message);}finally{exporting=false;}};
by('removeProfile').onclick=()=>{const x=item();if(!x||state.capture_pending===x.profile.profile_id||!confirm('Remove this synthetic profile from the PC queue?'))return;attachments.delete(x.key);queue.remove(x.key);active=queue.items[0]?.key||null;render();};
by('sendProfile').onclick=()=>command('publish');
by('portraitMode').onclick=()=>command('mode,Portrait');
by('retakePortrait').onclick=()=>command('retake');
function renderDraft(s,busy){
 const pending=!!s.capture_pending,sub=!!s.capture_submitted,has=!!s.capture_mrz||!!s.capture_codes?.length||!!s.capture_portrait;
 by('draftMrz').textContent=s.capture_mrz||'—';by('draftCodes').textContent=(s.capture_codes||[]).map(c=>c.format+': '+c.raw).join('\n\n')||'—';
 by('draftPortrait').textContent=s.capture_portrait?'Portrait candidate · '+s.capture_portrait.width+' × '+s.capture_portrait.height+' px':'Portrait not captured';
 by('draftState').textContent=s.capture_ack?'Acknowledged by PC · Next document':pending?'Awaiting PC ACK':has?'Draft ready · inspect and send':'Waiting for capture';
 by('sendProfile').disabled=busy||pending||sub||!has;
 by('portraitMode').disabled=busy||pending||sub;by('retakePortrait').disabled=busy||pending||sub;
 if(pending)by('next').disabled=true;if(sub)by('scan').disabled=true;status();
}
async function validateImage(blob,m){const url=URL.createObjectURL(blob);try{const img=new Image();img.src=url;await img.decode();if(img.naturalWidth!==m.width||img.naturalHeight!==m.height)throw Error('Portrait dimensions mismatch');}finally{URL.revokeObjectURL(url);}}
async function poll(eid){
 try{
  if(!state.capture_pending)return;
  const before=queue.items.length;
  const result=await LiveDelivery.pull({request:(path,options)=>{if(eid!==epoch||!token)throw Error('Session ended');return request(path,options);},queue,attachments,validateImage,isCurrent:()=>eid===epoch&&!!token});
  if(eid!==epoch)return;
  if(result.key){if(!active||queue.items.length>before){active=result.key;render();}else renderList();lastTransfer='ACK · '+result.status+' · '+result.key.split('/').pop().slice(0,8);by('deliveryStatus').textContent=lastTransfer;}
 }catch(err){if(eid===epoch){by('deliveryStatus').textContent='Transfer waiting · '+err.message; if(!active&&queue.items.length){active=queue.items.at(-1).key;render();}else renderList();}}
 finally{schedule(poll,850,eid);}
}
window.LiveDesk={renderDraft,start:eid=>poll(eid),disconnected:()=>{by('deliveryStatus').textContent='Disconnected · PC queue remains in this tab';status();}};
render();
window.addEventListener('pagehide',()=>{if(portraitURL)URL.revokeObjectURL(portraitURL);});
})();
