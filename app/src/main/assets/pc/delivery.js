(function(root,factory){const api=typeof module==='object'&&module.exports?factory(require('../shared/profile')):factory(root.ProfileSchema);if(typeof module==='object'&&module.exports)module.exports=api;else root.LiveDelivery=api;})(globalThis,function(S){
/** Stages the entire immutable profile and attachment before ACK.
 * request(path, options) is supplied by the authenticated same-origin transport.
 */
async function pull({request,queue,attachments,validateImage,isCurrent=()=>true,maxProfiles=100,maxBytes=40_000_000}){
 const r=await request('/api/profile');if(r.status===204)return {status:'empty'};if(!r.ok)throw Error('Profile HTTP '+r.status);
 const p=await r.json(),errors=S.validate(p);if(errors.length)throw Error(errors.join('; '));
 if(p.schema_version!=='1.1')throw Error('Unexpected live schema');
 if(!isCurrent())return {status:'cancelled'};
 const key=p.session_id+'/'+p.profile_id, prior=queue.items.find(i=>i.key===key),meta=p.portrait;
 if(!prior&&queue.items.length>=maxProfiles)throw Error('Queue full. Export and remove reviewed profiles before receiving more.');
 let photo=attachments.get(key);
 if(meta?.status==='captured'){
  if(!photo){
   const held=[...attachments.values()].reduce((n,b)=>n+b.size,0);
   if(held+meta.byte_length>maxBytes)throw Error('Portrait memory limit reached. Export and remove reviewed profiles.');
   const a=await request('/api/profile-portrait?id='+encodeURIComponent(meta.attachment_id));
   if(!a.ok)throw Error('Portrait HTTP '+a.status);
   photo=await a.blob();
   if(photo.type.split(';')[0]!=='image/jpeg'||photo.size!==meta.byte_length)throw Error('Portrait metadata mismatch');
   const bytes=new Uint8Array(await photo.slice(0,2).arrayBuffer());
   if(bytes[0]!==255||bytes[1]!==216)throw Error('Invalid JPEG signature');
   await validateImage(photo,meta);
  }
 }
 if(!isCurrent())return {status:'cancelled'};
 const result=queue.receive(p,{manual:true});
 if(!['accepted','duplicate'].includes(result.status))throw Error('Capture '+result.status+'; no ACK sent');
 if(photo)attachments.set(key,photo);
 // If ACK fails, queue/attachment remain; retry is idempotent.
 const ack=await request('/api/profile-ack',{method:'POST',headers:{'Content-Type':'text/plain'},body:p.profile_id});
 if(!ack.ok)throw Error('ACK HTTP '+ack.status+'; captured profile retained locally');
 return {status:result.status,key};
}
return {pull};
});
