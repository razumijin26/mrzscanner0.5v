"use strict";
const $=id=>document.getElementById(id);
let token="", epoch=0, state={}, commandBusy=false, errors=0, markTimer;
const defaultView=()=>({mirror:false,flip:false,rotation:0,cross:true});
let orientation=defaultView();
try{const saved=JSON.parse(localStorage.getItem("arrival-desk-pc-view-v04")||"null");if(saved)orientation={mirror:saved.mirror===true,flip:saved.flip===true,rotation:[0,90,180,270].includes(saved.rotation)?saved.rotation:0,cross:saved.cross!==false};}catch(_){}
function syncOrientation(){
 $("mirror").checked=orientation.mirror;$("flip").checked=orientation.flip;$("rotation").value=String(orientation.rotation);$("cross").checked=orientation.cross;
 try{localStorage.setItem("arrival-desk-pc-view-v04",JSON.stringify(orientation))}catch(_){}
 drawGuide();
}
const pictures={frame:{image:$("live"),waiting:$("waiting"),size:$("dimensions"),seq:0,url:null,lastSeen:0,cameraGeneration:null,width:0,height:0},crop:{image:$("crop"),waiting:$("cropWaiting"),size:$("cropSize"),seq:0,url:null,lastSeen:0,cameraGeneration:null,width:0,height:0}};
function clearPicture(p,preserveSequence=false){if(p.url)URL.revokeObjectURL(p.url);p.url=null;if(!preserveSequence)p.seq=0;p.lastSeen=0;p.cameraGeneration=null;p.width=0;p.height=0;p.image.removeAttribute("src");p.image.hidden=true;p.waiting.hidden=false;p.size.textContent="";if(p===pictures.frame){$("guide").hidden=true;$("reticle").hidden=true;$("crosshair").hidden=true;$("camera").classList.remove("has-frame","quarter");$("camera").style.aspectRatio="";}}
function reset(message){epoch++;token="";state={};window.LiveDesk?.disconnected();commandBusy=false;errors=0;Object.values(pictures).forEach(p=>clearPicture(p));$("workspace").hidden=true;$("pair").hidden=false;$("code").value="";$("pairResult").textContent=message;$("connection").textContent="Not paired";}
async function request(path,options={},t=token){const ctrl=new AbortController();const timer=setTimeout(()=>ctrl.abort(),3000);try{return await fetch(path,{...options,cache:"no-store",headers:{Authorization:"Bearer "+t,...options.headers},signal:ctrl.signal});}finally{clearTimeout(timer)}}
function authError(r){return ({401:"Incorrect or expired pairing code.",403:"Another PC is paired or access denied.",410:"Sharing has expired.",429:"Too many invalid attempts. Restart sharing on the phone."})[r.status];}
function schedule(fn,ms,e){if(e===epoch&&token)setTimeout(()=>{if(e===epoch&&token)fn(e)},ms);}
function fail(e,error){if(e!==epoch)return;if(error&&error.auth){reset(error.message);return;}if(++errors>=3)reset("Connection lost. Check the phone and reconnect.");}
function check(r){const msg=authError(r);if(msg)throw Object.assign(new Error(msg),{auth:true});if(!r.ok)throw new Error("HTTP "+r.status);return r;}
$("pair").addEventListener("submit",async e=>{e.preventDefault();const t=$("code").value.trim().toUpperCase();const id=++epoch;$("pairResult").textContent="Connecting…";try{const r=check(await request("/api/state",{},t));const s=await r.json();if(id!==epoch)return;token=t;state=s;errors=0;$("pair").hidden=true;$("workspace").hidden=false;$("connection").textContent="Paired · local connection";$("code").value="";$("commandResult").textContent="";render();pollState(id);pollPicture("frame",id);pollPicture("crop",id);window.LiveDesk?.start(id);}catch(err){if(id===epoch)reset(err.auth?err.message:"Unable to reach phone. Check the network and displayed address.");}});
function render(){
 const ready=state.cameraReady===true&&!state.switching;
 const lens=$("cameraLens");lens.value=state.camera||"rear";
 lens.options[0].disabled=!state.rearAvailable;lens.options[1].disabled=!state.frontAvailable;
 lens.disabled=commandBusy||state.switching||!state.frontAvailable||!state.rearAvailable;
 for(const p of Object.values(pictures))if(p.cameraGeneration!==null&&p.cameraGeneration!==state.cameraGeneration)clearPicture(p);
 if(state.switching){clearPicture(pictures.frame);clearPicture(pictures.crop);$("waiting").textContent="Switching camera…";}
 $("status").textContent=state.status||"Waiting for camera";
 $("details").textContent=state.details||"";
 $("focusState").textContent=(state.focusMode||"Waiting")+" · "+(state.focusStatus||"");
 $("scan").textContent=state.scanning?"Pause scan":"Start scan";
 document.querySelectorAll("[data-control]").forEach(el=>el.disabled=!ready||commandBusy);
 $("refocus").disabled=!ready||commandBusy||!state.autofocusSupported;$("lock").disabled=$("refocus").disabled;$("auto").disabled=!ready||commandBusy||(!state.autofocusSupported&&!state.manualSupported);
 for(const id of ["mode","engine"]){if(state[id]&&document.activeElement!==$(id))$(id).value=state[id]}
 function range(id,value,min,max,enabled){const el=$(id);el.min=min;el.max=max;el.disabled=!ready||commandBusy||!enabled;if(document.activeElement!==el&&!el.matches(":active"))el.value=value}
 range("zoom",state.zoom??1,state.zoomMin??1,state.zoomMax??1,state.zoomMax>state.zoomMin);
 range("ev",state.ev??0,state.evMin??0,state.evMax??0,state.evMax>state.evMin);
 range("manual",state.manualFraction??.5,0,1,!!state.manualSupported);
 $("zoomValue").textContent=Number(state.zoom??1).toFixed(2)+"×";
 $("evValue").textContent=((state.ev??0)*(state.evStep??0)).toFixed(2)+" EV";
 $("manualValue").textContent=state.manualSupported?Math.round((state.manualFraction??.5)*100)+"% near":"Unavailable";
 $("torch").disabled=!ready||commandBusy||!state.torchSupported;$("torch").checked=!!state.torch;$("assist").checked=!!state.assist;
 for(const id of ["sharpness","brightness","contrast"])$(id).textContent=Number.isFinite(state[id])?Math.round(state[id]):"—";
 if(!state.scanning||["Portrait","Barcode"].includes(state.mode))clearPicture(pictures.crop);
 window.LiveDesk?.renderDraft(state,commandBusy);
 drawGuide();
}
function drawGuide(){
 const p=pictures.frame,g=$("guide"),v=state.guide,box=$("camera");
 if(p.image.hidden||!p.width||!p.height||p.cameraGeneration!==state.cameraGeneration||state.switching){g.hidden=true;$("crosshair").hidden=true;return;}
 const q=PreviewMath.quarter(orientation);
 box.classList.add("has-frame");box.classList.toggle("quarter",q);
 box.style.aspectRatio=q?p.height+"/"+p.width:p.width+"/"+p.height;
 p.image.style.width=(q?p.width/p.height*100:100)+"%";
 p.image.style.transform="translate(-50%,-50%) rotate("+orientation.rotation+"deg) scale("+(orientation.mirror?-1:1)+","+(orientation.flip?-1:1)+")";
 $("crosshair").hidden=!orientation.cross;
 if(!Array.isArray(v)||v.length!==4||!v.every(Number.isFinite)){g.hidden=true;return;}
 const r=PreviewMath.rect(v,orientation);g.hidden=false;g.style.left=r[0]*100+"%";g.style.top=r[1]*100+"%";g.style.width=r[2]*100+"%";g.style.height=r[3]*100+"%";g.classList.toggle("ready",!!state.guideReady);
}
async function pollState(e){try{const r=check(await request("/api/state"));const s=await r.json();if(e!==epoch)return;state=s;errors=0;render();}catch(err){fail(e,err);}finally{schedule(pollState,300,e);}}
async function pollPicture(name,e){const p=pictures[name];try{const r=check(await request("/api/"+name+"?after="+p.seq));if(e!==epoch)return;if(r.status===204){if(r.headers.get("X-Frame-Cleared")==="1")clearPicture(p);else if(name==="frame"&&p.lastSeen&&Date.now()-p.lastSeen>4000){clearPicture(p,true);p.waiting.textContent="No new camera frames · check the phone";}}else{const b=await r.blob();if(e!==epoch)return;
const generation=Number(r.headers.get("X-Camera-Generation"));
if(state.switching||!state.cameraReady||generation!==state.cameraGeneration)return;
p.cameraGeneration=generation;p.width=Number(r.headers.get("X-Frame-Width"));p.height=Number(r.headers.get("X-Frame-Height"));
if(name==="crop"&&(!state.scanning||["Portrait","Barcode"].includes(state.mode)))return;const url=URL.createObjectURL(b);const previous=p.url;p.url=url;p.seq=Number(r.headers.get("X-Frame-Seq"))||0;p.lastSeen=Date.now();p.waiting.textContent=name==="frame"?"Waiting for camera frames…":"Available during MRZ recognition";p.image.src=url;p.image.hidden=false;p.waiting.hidden=true;p.size.textContent=(r.headers.get("X-Frame-Width")||"")+" × "+(r.headers.get("X-Frame-Height")||"");if(previous)URL.revokeObjectURL(previous);if(name==="frame")drawGuide();}}catch(err){if(e===epoch&&name==="frame"&&p.lastSeen&&Date.now()-p.lastSeen>4000){clearPicture(p,true);p.waiting.textContent="Camera connection interrupted";}fail(e,err);}finally{schedule(id=>pollPicture(name,id),name==="frame"?125:350,e);}}
async function command(raw){if(!token||commandBusy)return;const e=epoch;commandBusy=true;render();$("commandResult").textContent="Sending…";try{const r=await request("/api/control",{method:"POST",headers:{"Content-Type":"text/plain"},body:raw});if(e!==epoch)return;if(r.status===409){$("commandResult").textContent="Phone busy. Try again.";return;}check(r);$("commandResult").textContent="Request queued · check phone status.";}catch(err){if(e===epoch){$("commandResult").textContent="Request failed. Check connection.";fail(e,err);}}finally{if(e===epoch){commandBusy=false;render();}}}
$("disconnect").addEventListener("click",async()=>{if(commandBusy)return;await command("disconnect");reset("Disconnected. Stop sharing on the phone if it is still enabled.");});
for(const id of ["refocus","lock","auto"])$(id).addEventListener("click",()=>command(id));
$("next").addEventListener("click",()=>{if(state.capture_pending)return;if(state.capture_submitted||!state.capture_mrz&&!state.capture_codes?.length&&!state.capture_portrait||confirm("Discard this unsent synthetic draft?"))command("next");});
$("scan").addEventListener("click",()=>command("scan,"+(state.scanning?"pause":"start")));
$("cameraLens").addEventListener("change",()=>command("camera,"+$("cameraLens").value));
for(const id of ["mode","engine","zoom","ev","manual"])$(id).addEventListener("change",()=>command(id+","+$(id).value));
for(const id of ["torch","assist"])$(id).addEventListener("change",()=>command(id+","+($(id).checked?"on":"off")));
for(const id of ["zoom","ev","manual"])$(id).addEventListener("input",()=>{$(id+"Value").textContent=id==="zoom"?Number($(id).value).toFixed(2)+"×":id==="ev"?(Number($(id).value)*(state.evStep||0)).toFixed(2)+" EV":Math.round(Number($(id).value)*100)+"% near";});
$("camera").addEventListener("click",e=>{
 const p=pictures.frame;if(p.image.hidden||!state.cameraReady||state.switching||!state.autofocusSupported||commandBusy||p.cameraGeneration!==state.cameraGeneration)return;
 const r=$("camera").getBoundingClientRect(),x=(e.clientX-r.left)/r.width,y=(e.clientY-r.top)/r.height;
 if(x<0||x>1||y<0||y>1)return;
 const [a,b]=PreviewMath.inverse(x,y,orientation);
 $("reticle").style.left=x*100+"%";$("reticle").style.top=y*100+"%";$("reticle").hidden=false;clearTimeout(markTimer);markTimer=setTimeout(()=>$("reticle").hidden=true,1400);
 command("focus,"+a.toFixed(4)+","+b.toFixed(4)+","+p.cameraGeneration);
});
for(const id of ["mirror","flip","cross","rotation"])$(id).addEventListener("change",()=>{orientation[id]=id==="rotation"?Number($(id).value):$(id).checked;$("reticle").hidden=true;syncOrientation()});
$("resetView").addEventListener("click",()=>{orientation=defaultView();$("reticle").hidden=true;syncOrientation()});
syncOrientation();
window.addEventListener("pagehide",()=>{epoch++;token="";Object.values(pictures).forEach(p=>clearPicture(p));});
