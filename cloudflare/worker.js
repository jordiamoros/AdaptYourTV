import { page } from './panel.js';
const VERSION='0.3.27';
const headers={'content-type':'application/json; charset=utf-8','cache-control':'no-store','x-content-type-options':'nosniff'};
const json=(data,status=200)=>new Response(JSON.stringify(data),{status,headers});
const hex=b=>Array.from(new Uint8Array(b),n=>n.toString(16).padStart(2,'0')).join('');
const pairingCode=()=>{const a=new Uint32Array(1);do{crypto.getRandomValues(a);}while(a[0]>=4200000000);return String(a[0]%100000000).padStart(8,'0');};
const hash=async s=>hex(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(s)));
const bearer=r=>r.headers.get('authorization')?.match(/^Bearer (.{1,256})$/)?.[1]||'';
async function legacyAdmin(r,e){if(!e.ADMIN_SECRET||e.ADMIN_SECRET.length<24)return false;const a=await hash(bearer(r)),b=await hash(e.ADMIN_SECRET);let diff=0;for(let i=0;i<a.length;i++)diff|=a.charCodeAt(i)^b.charCodeAt(i);return diff===0;}
async function body(r){if(r.headers.get('content-type')?.split(';')[0]!=='application/json')throw Error('body');const reader=r.body.getReader(),chunks=[];let n=0;while(true){const {done,value}=await reader.read();if(done)break;n+=value.length;if(n>650000){await reader.cancel();throw Error('body');}chunks.push(value);}const all=new Uint8Array(n);let off=0;for(const c of chunks){all.set(c,off);off+=c.length;}return JSON.parse(new TextDecoder().decode(all));}

const randomHex=n=>hex(crypto.getRandomValues(new Uint8Array(n)));
const cookie=r=>r.headers.get('cookie')?.match(/(?:^|; *)bravia=([a-f0-9]{64})(?:;|$)/)?.[1]||'';
function equal(a,b){if(a.length!==b.length)return false;let d=0;for(let i=0;i<a.length;i++)d|=a.charCodeAt(i)^b.charCodeAt(i);return d===0;}
async function derive(password,salt){const key=await crypto.subtle.importKey('raw',new TextEncoder().encode(password),'PBKDF2',false,['deriveBits']);return hex(await crypto.subtle.deriveBits({name:'PBKDF2',hash:'SHA-256',salt:new TextEncoder().encode(salt),iterations:100000},key,256));}
async function admin(r,e,now){const t=cookie(r);if(t&&await e.DB.prepare('SELECT token_hash FROM tv_sessions WHERE token_hash=? AND expires>?').bind(await hash(t),now).first())return true;return legacyAdmin(r,e);}
async function login(r,e,now){const j=await body(r);if(j?.user!=='admin'||typeof j.password!=='string'||j.password.length>256)return json({error:'Credenciales incorrectas'},401);const win=Math.floor(now/60000);const allowed=await e.DB.prepare('INSERT INTO tv_login_limit(id,window,n) VALUES(1,?,1) ON CONFLICT(id) DO UPDATE SET n=CASE WHEN window=excluded.window THEN n+1 ELSE 1 END,window=excluded.window WHERE window<>excluded.window OR n<8 RETURNING n').bind(win).first();if(!allowed)return json({error:'Demasiados intentos; espera un minuto'},429);const a=await e.DB.prepare('SELECT salt,password_hash FROM tv_admin WHERE id=1').first();const valid=(e.ADMIN_SECRET&&e.ADMIN_SECRET.length>=24&&equal(await hash(j.password),await hash(e.ADMIN_SECRET)))||(a&&equal(await derive(j.password,a.salt),a.password_hash));if(!valid)return json({error:'Credenciales incorrectas'},401);const token=randomHex(32),seconds=j.remember===true?2592000:43200;await e.DB.batch([e.DB.prepare('DELETE FROM tv_sessions WHERE expires<?').bind(now),e.DB.prepare('INSERT INTO tv_sessions(token_hash,expires) VALUES(?,?)').bind(await hash(token),now+seconds*1000)]);return new Response(JSON.stringify({ok:true}),{headers:{...headers,'set-cookie':'bravia='+token+'; Path=/; Max-Age='+seconds+'; Secure; HttpOnly; SameSite=Strict'}});}
async function tv(r,e,now){const t=bearer(r);if(!/^[a-f0-9]{64}$/.test(t))return null;return e.DB.prepare('UPDATE devices SET last_seen=? WHERE token_hash=? RETURNING id').bind(now,await hash(t)).first();}
const size=n=>Number.isFinite(n)&&n>=0&&n<=Number.MAX_SAFE_INTEGER?Math.floor(n):null;
const pkgOk=p=>typeof p==='string'&&/^[a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+$/.test(p)&&p.length<=160;
function cleanLayout(x){
 if(!x||x.version!==1||!Number.isInteger(x.columns)||x.columns<1||x.columns>8||!Array.isArray(x.dock)||!Array.isArray(x.grid))return null;
 const dock=[...new Set(x.dock.filter(pkgOk))].slice(0,8),grid=[...new Set(x.grid.filter(pkgOk))].filter(p=>!dock.includes(p)).slice(0,300);
 return {version:1,columns:x.columns,revision:Number.isInteger(x.revision)?x.revision:0,dock,grid,dockRow:!!x.dockRow,fillDock:!!x.fillDock,library:!!x.library};
}
function cleanProcesses(m){
 if(!m||!Array.isArray(m.rows)||!['partial','own-only'].includes(m.scope)||!Number.isSafeInteger(m.at)||m.at<=0)return null;
 const seen=new Set(),rows=[];
 for(const p of m.rows.slice(0,120)){
  if(!p||!Number.isInteger(p.pid)||p.pid<=0||p.pid>4194304||seen.has(p.pid)||typeof p.name!=='string')continue;
  seen.add(p.pid);
  rows.push({pid:p.pid,name:p.name.slice(0,160),packages:Array.isArray(p.packages)?[...new Set(p.packages.filter(pkgOk))].slice(0,12):[],own:p.own===true,importance:Number.isInteger(p.importance)&&p.importance>=0&&p.importance<=1000?p.importance:null,pss:Number.isSafeInteger(p.pss)&&p.pss>0&&p.pss<=64*1024**3?p.pss:null,cpu:Number.isFinite(p.cpu)&&p.cpu>=0&&p.cpu<=3200?p.cpu:null});
 }
 return {at:m.at,scope:rows.some(p=>!p.own)?'partial':'own-only',discovered:Number.isInteger(m.discovered)&&m.discovered>=rows.length?Math.min(m.discovered,100000):rows.length,rows};
}
const LOG_TTL=7*86400000;
function cleanOnlineStatus(input){
 const out={};for(const mode of ['wallpaper','clock']){
 const a=input?.[mode];if(!a||!Number.isSafeInteger(a.at)||a.at<=0||!['downloaded','error'].includes(a.state))continue;
 const detail=typeof a.detail==='string'&&(/^[a-zA-Z0-9_().-]{1,140}\.jpg$/.test(a.detail)||/^Commons #[0-9]{1,16}$/.test(a.detail)||/^Openverse #[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(a.detail)||/^(Catalog|Image): (HTTP [0-9]{3}|No eligible new photo(?: \[total=[0-9]{1,2},missing=[0-9]{1,2},license=[0-9]{1,2},size=[0-9]{1,2},format=[0-9]{1,2},url=[0-9]{1,2},seen=[0-9]{1,2}\])?|Timeout|DNS|TLS|API error|Response limit|Size limit|Invalid image|Request failed)$/.test(a.detail)||/^IOException: HTTP [0-9]{3}$/.test(a.detail)||a.detail==='Download or decode failed'||a.detail==='Image decode failed')?a.detail:'';
 out[mode]={at:a.at,state:a.state,detail,minutes:Number.isInteger(a.minutes)&&a.minutes>=1&&a.minutes<=1440?a.minutes:null};
 }return out;
}
async function logEvent(e,id,now,kind,direction,detail,uniq=''){
 try{
  const stamp=uniq||crypto.randomUUID();
  await e.DB.batch([
   e.DB.prepare('INSERT OR IGNORE INTO tv_log(id,at,kind,direction,detail,uniq) VALUES(?,?,?,?,?,?)').bind(id,now,kind,direction,JSON.stringify(detail),stamp),
   e.DB.prepare('DELETE FROM tv_log WHERE at<?').bind(now-LOG_TTL)
  ]);
 }catch{} // diagnostics must never prevent configuration or pairing
}
function configSummary(cfg){const theme=cfg?.theme||{},settings={};for(const [k,v] of Object.entries(theme)){if(typeof v==='boolean'||typeof v==='number'||k==='background_color')settings[k]=v;else if(Array.isArray(v))settings[k]={count:v.length};}return {reset:cfg?.reset===true,settings,wallpaper:!!cfg?.wallpaper_asset,icons:Object.keys(cfg?.icons||{}).length};}
function cleanTelemetry(t){return {onlineStatus:cleanOnlineStatus(t.onlineStatus),onlineClockSupported:t.onlineClockSupported===true,onlineWallpaperSupported:t.onlineWallpaperSupported===true,processMonitor:cleanProcesses(t.processMonitor),ambientGlow:typeof t.ambientGlow==='boolean'?t.ambientGlow:null,layout:cleanLayout(t.layout),model:String(t.model||'').slice(0,120),android:String(t.android||'').slice(0,30),agent:String(t.agent||'').slice(0,20),ramTotal:size(t.ramTotal),ramFree:size(t.ramFree),diskTotal:size(t.diskTotal),diskFree:size(t.diskFree),cpu:Number.isFinite(t.cpu)&&t.cpu>=0&&t.cpu<=100?t.cpu:null,apps:Array.isArray(t.apps)?t.apps.slice(0,600).filter(a=>a&&pkgOk(a.pkg)).map(a=>({pkg:a.pkg,name:String(a.name||a.pkg).slice(0,120),system:!!a.system,enabled:!!a.enabled,launch:!!a.launch,...(Array.isArray(a.boot)?{boot:a.boot.slice(0,20).filter(b=>b&&typeof b.name==='string'&&b.name.length<=220&&/^[a-zA-Z0-9_$]+(?:\.[a-zA-Z0-9_$]+)+$/.test(b.name)).map(b=>({name:b.name,enabled:!!b.enabled,action:String(b.action||'').slice(0,120)}))}:{})})):[]};}
const assetOk=a=>typeof a==='string'&&/^[a-f0-9]{64}$/.test(a);
function validImage(data,kind){try{if(!/^[A-Za-z0-9+/]+={0,2}$/.test(data))return false;const b=atob(data.slice(0,24));return kind==='wallpaper'?b.charCodeAt(0)===255&&b.charCodeAt(1)===216:b.startsWith('\x89PNG\r\n\x1a\n');}catch{return false;}}
function validAppIcon(x){
 if(!x||!pkgOk(x.pkg)||typeof x.stamp!=='string'||!/^\d{1,16}:\d{1,10}$/.test(x.stamp)||typeof x.data!=='string'||x.data.length>52000||x.data.length<44||!validImage(x.data,'icon'))return false;
 try{const b=atob(x.data.slice(0,44));const n=i=>((b.charCodeAt(i)*16777216)+(b.charCodeAt(i+1)<<16)+(b.charCodeAt(i+2)<<8)+b.charCodeAt(i+3));return b.slice(12,16)==='IHDR'&&n(16)>0&&n(16)<=96&&n(20)>0&&n(20)<=96}catch{return false}
}
async function installedPackages(e,id){
 const st=await e.DB.prepare('SELECT telemetry FROM tv_state WHERE id=?').bind(id).first();
 if(!st?.telemetry)return null;return new Set((JSON.parse(st.telemetry).apps||[]).map(a=>a.pkg));
}
async function getAsset(e,id,a){if(!assetOk(a))return json({ok:false},400);const r=await e.DB.prepare('SELECT data FROM tv_assets WHERE id=? AND asset=?').bind(id,a).first();return r?json({ok:true,data:r.data}):json({ok:false},404);}
function validateConfig(c){if(!c||typeof c!=='object'||Array.isArray(c))return null;if(c.reset===true)return {reset:true};const out={theme:{},icons:{}};const bools=['cc_clock_online_wallpaper','cc_online_wallpaper','ambient_glow','show_stats','animations','reduced_motion','focus_overshoot','advanced_effects','wallpaper','clock_wallpaper','uniform_tiles','fill_dock'];const ints={cc_clock_wallpaper_minutes:[1,1440],cc_wallpaper_minutes:[1,1440],columns:[1,8],wallpaper_dim:[0,90],home_idle_clock_minutes:[0,1440],clock_wallpaper_dim:[0,90],dock_opacity:[30,100]};for(const [k,v] of Object.entries(c.theme||{})){if(bools.includes(k)&&typeof v==='boolean')out.theme[k]=v;else if(ints[k]&&Number.isInteger(v)&&v>=ints[k][0]&&v<=ints[k][1])out.theme[k]=v;else if(k==='background_color'&&typeof v==='string'&&/^#[a-fA-F0-9]{6}$/.test(v))out.theme[k]=v;else if((k==='dock_apps'||k==='cc_hidden_apps'||k==='cc_grid_order')&&Array.isArray(v)&&v.length<=(k==='dock_apps'?8:300)&&v.every(pkgOk)&&new Set(v).size===v.length)out.theme[k]=v;else if(k==='cc_order_token'&&typeof v==='string'&&/^[a-zA-Z0-9-]{1,64}$/.test(v))out.theme[k]=v;else return null;}if(c.wallpaper_asset!==undefined){if(!assetOk(c.wallpaper_asset))return null;out.wallpaper_asset=c.wallpaper_asset;}const icons=Object.entries(c.icons||{});if(icons.length>30)return null;for(const [k,v] of icons){if(!pkgOk(k)||!assetOk(v))return null;out.icons[k]=v;}return out;}
// WebSocket carries only a wake-up signal; HTTPS sync remains authoritative.
function tvSocket(e,id){return e.TV_EVENTS.get(e.TV_EVENTS.idFromName(id));}
async function signal(e,id,action='notify'){
 try{const response=await tvSocket(e,id).fetch('https://internal/'+action,{method:'POST'});const j=await response.json();return j.delivered||0;}catch{return 0;}
}
export class TVEvents {
 constructor(ctx,env){this.ctx=ctx;}
 async fetch(request){
  const path=new URL(request.url).pathname;
  if(path==='/connect'&&request.headers.get('Upgrade')?.toLowerCase()==='websocket'){
   const pair=new WebSocketPair();const client=pair[0],server=pair[1];
   for(const old of this.ctx.getWebSockets()){try{old.close(1000,'Reconnected')}catch{}}
   this.ctx.acceptWebSocket(server);
   server.send('sync');
   return new Response(null,{status:101,webSocket:client});
  }
  if(request.method==='POST'&&(path==='/notify'||path==='/revoke')){
   let delivered=0;
   for(const ws of this.ctx.getWebSockets()){try{if(path==='/revoke')ws.close(1008,'Unlinked');else{ws.send('sync');delivered++;}}catch{try{ws.close(1011,'Reconnect')}catch{}}}
   return json({ok:true,delivered});
  }
  return json({ok:false},404);
 }
 webSocketMessage(ws,message){try{ws.close(1008,'Receive-only channel')}catch{}}
 webSocketClose(ws,code,reason,wasClean){try{ws.close(code,reason)}catch{}}
 webSocketError(ws,error){try{ws.close(1011,'Reconnect')}catch{}}
}
async function writeConfig(e,id,cfg,now){const config=JSON.stringify(cfg);const st=await e.DB.prepare('INSERT INTO tv_state(id,rev,config) VALUES(?,1,?) ON CONFLICT(id) DO UPDATE SET rev=rev+1,config=excluded.config RETURNING rev').bind(id,config).first();await e.DB.batch([e.DB.prepare('INSERT INTO tv_history(id,rev,config,created) VALUES(?,?,?,?)').bind(id,st.rev,config,now),e.DB.prepare('DELETE FROM tv_history WHERE id=? AND rev<=?').bind(id,st.rev-20)]);const delivered=await signal(e,id);await logEvent(e,id,now,'config','web-tv',{rev:st.rev,push:delivered>0,...configSummary(cfg)});return json({ok:true,rev:st.rev,push:delivered>0});}

export default {async fetch(r,e){const p=new URL(r.url).pathname,m=r.method,now=Date.now();try{
if(p==='/'&&m==='GET')return new Response(page,{headers:{'content-type':'text/html; charset=utf-8','cache-control':'no-store','x-content-type-options':'nosniff','referrer-policy':'no-referrer','content-security-policy':"default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self' https://api.iconify.design https://cdn.jsdelivr.net; img-src 'self' data: blob: https://api.iconify.design https://cdn.jsdelivr.net; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"}});
if(p==='/health'&&m==='GET')return json({ok:true,version:VERSION,configured:!!e.ADMIN_SECRET&&e.ADMIN_SECRET.length>=24});
if(m==='POST'&&(p.startsWith('/admin/')||p==='/login'||p==='/logout')&&r.headers.get('origin')&&r.headers.get('origin')!==new URL(r.url).origin)return json({ok:false},403);
if(p==='/login'&&m==='POST')return await login(r,e,now);
if(p==='/logout'&&m==='POST'){const t=cookie(r);if(t)await e.DB.prepare('DELETE FROM tv_sessions WHERE token_hash=?').bind(await hash(t)).run();return new Response(JSON.stringify({ok:true}),{headers:{...headers,'set-cookie':'bravia=; Path=/; Max-Age=0; Secure; HttpOnly; SameSite=Strict'}});}
if(p.startsWith('/admin/')&&!await admin(r,e,now))return json({ok:false},401);
if(p==='/admin/password'&&m==='POST'){const j=await body(r);if(typeof j?.password!=='string'||j.password.length<12||j.password.length>128)return json({error:'Contraseña de 12 a 128 caracteres'},400);const salt=randomHex(16);const ph=await derive(j.password,salt);await e.DB.batch([e.DB.prepare('INSERT INTO tv_admin(id,salt,password_hash) VALUES(1,?,?) ON CONFLICT(id) DO UPDATE SET salt=excluded.salt,password_hash=excluded.password_hash').bind(salt,ph),e.DB.prepare('DELETE FROM tv_sessions WHERE token_hash<>?').bind(await hash(cookie(r)||''))]);return json({ok:true});}
if(p==='/events'&&m==='GET'){
 if(r.headers.get('Upgrade')?.toLowerCase()!=='websocket')return json({ok:false},426);
 const dev=await tv(r,e,now);if(!dev)return json({ok:false},401);
 const response=await tvSocket(e,dev.id).fetch(new Request('https://internal/connect',{headers:{Upgrade:'websocket'}}));await logEvent(e,dev.id,now,'websocket','tv-web',{status:response.status});return response;
}
if(p==='/ack'&&m==='POST'){
 const dev=await tv(r,e,now);if(!dev)return json({ok:false},401);
 const j=await body(r);if(!Number.isInteger(j.applied)||j.applied<0||typeof j.result!=='string')return json({ok:false},400);
 await e.DB.prepare('UPDATE tv_state SET applied=?,result=? WHERE id=? AND applied<=? AND rev>=?').bind(j.applied,j.result.slice(0,250),dev.id,j.applied,j.applied).run();
 await logEvent(e,dev.id,now,'ack','tv-web',{rev:j.applied,loaded:j.result.startsWith('Launcher recargado r')});
 return json({ok:true});
}
if(p==='/sync'&&m==='POST'){const dev=await tv(r,e,now);if(!dev)return json({ok:false},401);const j=await body(r);if(!j||typeof j.telemetry!=='object'||!j.telemetry)return json({ok:false},400);const tele=cleanTelemetry(j.telemetry);const applied=Number.isInteger(j.applied)&&j.applied>=0?j.applied:0;const result=typeof j.result==='string'?j.result.slice(0,250):'';await e.DB.batch([e.DB.prepare('INSERT INTO tv_state(id,telemetry,reported,applied,result) VALUES(?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET telemetry=excluded.telemetry,reported=excluded.reported,applied=excluded.applied,result=excluded.result').bind(dev.id,JSON.stringify(tele),now,applied,result),e.DB.prepare('INSERT OR REPLACE INTO tv_samples(id,at,ram,total,disk,cpu) VALUES(?,?,?,?,?,?)').bind(dev.id,Math.floor(now/300000)*300000,tele.ramFree,tele.ramTotal,tele.diskFree,tele.cpu),e.DB.prepare('DELETE FROM tv_samples WHERE id=? AND at<?').bind(dev.id,now-86400000)]);const st=await e.DB.prepare('SELECT rev,config FROM tv_state WHERE id=?').bind(dev.id).first();await logEvent(e,dev.id,now,'sync','tv-web',{agent:tele.agent,rev:st.rev,applied,ramFree:tele.ramFree,ramTotal:tele.ramTotal,diskFree:tele.diskFree,cpu:tele.cpu,apps:tele.apps.length,configPending:st.rev>applied});if(st.rev>applied)await logEvent(e,dev.id,now,'delivery','web-tv',{rev:st.rev});for(const [mode,status] of Object.entries(tele.onlineStatus||{})){await logEvent(e,dev.id,now,'wallpaper','tv-web',{mode,...status},mode+':'+status.at+':'+status.state);}return json({ok:true,rev:st.rev,config:st.rev>applied?JSON.parse(st.config):null});}
if(p==='/app-icons/index'&&m==='POST'){
 const dev=await tv(r,e,now);if(!dev)return json({ok:false},401);
 const installed=await installedPackages(e,dev.id);if(!installed)return json({error:'Sin inventario'},409);
 const rows=(await e.DB.prepare('SELECT pkg,stamp FROM tv_app_icons WHERE id=?').bind(dev.id).all()).results;
 const removed=rows.filter(x=>!installed.has(x.pkg));
 if(removed.length)for(let i=0;i<removed.length;i+=40)await e.DB.batch(removed.slice(i,i+40).map(x=>e.DB.prepare('DELETE FROM tv_app_icons WHERE id=? AND pkg=?').bind(dev.id,x.pkg)));
 return json({ok:true,icons:rows.filter(x=>installed.has(x.pkg))});
}
if(p==='/app-icons'&&m==='POST'){
 const dev=await tv(r,e,now);if(!dev)return json({ok:false},401);
 const j=await body(r);const items=j?.icons;
 if(!Array.isArray(items)||!items.length||items.length>8||!items.every(validAppIcon)||new Set(items.map(x=>x.pkg)).size!==items.length)return json({error:'Lote de iconos no válido'},400);
 const installed=await installedPackages(e,dev.id);if(!installed||!items.every(x=>installed.has(x.pkg)))return json({error:'Paquete fuera del inventario'},409);
 await e.DB.batch(items.map(x=>e.DB.prepare('INSERT INTO tv_app_icons(id,pkg,stamp,data) SELECT ?,?,?,? WHERE EXISTS(SELECT 1 FROM devices WHERE id=? AND token_hash IS NOT NULL) ON CONFLICT(id,pkg) DO UPDATE SET stamp=excluded.stamp,data=excluded.data WHERE stamp<>excluded.stamp').bind(dev.id,x.pkg,x.stamp,x.data,dev.id)));
 return json({ok:true});
}
if(p==='/asset'&&m==='POST'){const dev=await tv(r,e,now);if(!dev)return json({ok:false},401);const j=await body(r);return await getAsset(e,dev.id,j?.asset);}
if(p.startsWith('/admin/')&&['/admin/state','/admin/config','/admin/asset','/admin/restore','/admin/app-icons','/admin/log'].includes(p)){const id=new URL(r.url).searchParams.get('id');if(!await e.DB.prepare('SELECT id FROM devices WHERE id=? AND token_hash IS NOT NULL').bind(id).first())return json({error:'Televisor no vinculado'},404);
if(p==='/admin/app-icons'&&m==='GET'){
 const pkgs=(new URL(r.url).searchParams.get('pkgs')||'').split(',');
 if(!pkgs.length||pkgs.length>16||!pkgs.every(pkgOk))return json({ok:false},400);
 const unique=[...new Set(pkgs)];const rows=await e.DB.prepare('SELECT pkg,stamp,data FROM tv_app_icons WHERE id=? AND pkg IN ('+unique.map(()=>'?').join(',')+')').bind(id,...unique).all();return json({ok:true,icons:rows.results});
}
if(p==='/admin/log'&&m==='GET'){
 const u=new URL(r.url),kind=u.searchParams.get('kind')||'all',allowed=['all','sync','websocket','config','delivery','ack','pair','wallpaper'];
 if(!allowed.includes(kind))return json({ok:false},400);
 const before=Number(u.searchParams.get('before')||now+1),beforeRow=Number(u.searchParams.get('beforeRow')||Number.MAX_SAFE_INTEGER),limit=Math.min(250,Math.max(1,Number(u.searchParams.get('limit'))||150));
 if(!Number.isSafeInteger(before)||!Number.isSafeInteger(beforeRow)||beforeRow<1||!Number.isInteger(limit))return json({ok:false},400);
 const rows=await e.DB.prepare("SELECT rowid AS seq,at,kind,direction,detail FROM tv_log WHERE id=? AND at>=? AND (at<? OR (at=? AND rowid<?)) AND (?='all' OR kind=?) ORDER BY at DESC,rowid DESC LIMIT ?").bind(id,now-LOG_TTL,before,before,beforeRow,kind,kind,limit+1).all();
 const page=rows.results.slice(0,limit),last=page[page.length-1];
 return json({events:page.map(x=>({...x,detail:JSON.parse(x.detail)})),next:rows.results.length>limit&&last?{at:last.at,seq:last.seq}:null,retentionDays:7});
}
if(p==='/admin/state'&&m==='GET'){const st=await e.DB.prepare('SELECT * FROM tv_state WHERE id=?').bind(id).first();const history=await e.DB.prepare('SELECT rev,created FROM tv_history WHERE id=? ORDER BY rev DESC LIMIT 20').bind(id).all();const samples=await e.DB.prepare('SELECT at,ram,total,disk,cpu FROM tv_samples WHERE id=? ORDER BY at').bind(id).all();const originalIcons=(await e.DB.prepare('SELECT pkg,stamp FROM tv_app_icons WHERE id=?').bind(id).all()).results;return json({originalIcons:Object.fromEntries(originalIcons.map(x=>[x.pkg,x.stamp])),rev:st?.rev||0,applied:st?.applied||0,result:st?.result||'',config:JSON.parse(st?.config||'{}'),telemetry:st?.telemetry?JSON.parse(st.telemetry):null,history:history.results,samples:samples.results});}
if(p==='/admin/asset'&&m==='GET')return await getAsset(e,id,new URL(r.url).searchParams.get('asset'));
if(p==='/admin/asset'&&m==='POST'){const j=await body(r);if(!['icon','wallpaper'].includes(j?.kind)||typeof j?.data!=='string'||j.data.length>550000||!validImage(j.data,j.kind))return json({error:'Imagen no válida o demasiado grande'},400);const asset=await hash(j.data);const count=await e.DB.prepare('SELECT count(*) n FROM tv_assets WHERE id=?').bind(id).first();const exists=await e.DB.prepare('SELECT asset FROM tv_assets WHERE id=? AND asset=?').bind(id,asset).first();if(count.n>=40&&!exists)return json({error:'Límite de 40 imágenes alcanzado'},409);await e.DB.prepare('INSERT OR IGNORE INTO tv_assets(id,asset,data,created) VALUES(?,?,?,?)').bind(id,asset,j.data,now).run();return json({ok:true,asset});}
if(p==='/admin/config'&&m==='POST'){const cfg=validateConfig(await body(r));if(!cfg)return json({error:'Configuración no válida'},400);for(const a of [cfg.wallpaper_asset,...Object.values(cfg.icons||{})].filter(Boolean)){if(!await e.DB.prepare('SELECT asset FROM tv_assets WHERE id=? AND asset=?').bind(id,a).first())return json({error:'Imagen no disponible'},400);}return await writeConfig(e,id,cfg,now);}
if(p==='/admin/restore'&&m==='POST'){const j=await body(r);const old=await e.DB.prepare('SELECT config FROM tv_history WHERE id=? AND rev=?').bind(id,j?.rev??-1).first();if(!old)return json({error:'Copia no encontrada'},404);return await writeConfig(e,id,JSON.parse(old.config),now);}
}
if(p==='/admin/pair'&&m==='POST'){const code=pairingCode();await e.DB.batch([e.DB.prepare('DELETE FROM devices WHERE token_hash IS NULL'),e.DB.prepare('INSERT INTO devices(id,code_hash,expires) VALUES(?,?,?)').bind(crypto.randomUUID(),await hash(code),now+600000)]);return json({ok:true,code});}
if(p==='/pair'&&m==='POST'){const j=await body(r);if(!j||typeof j.code!=='string'||!/^[0-9]{8}$/.test(j.code)||typeof j.token!=='string'||!/^[a-f0-9]{64}$/.test(j.token))return json({ok:false},400);const window=Math.floor(now/60000);const allowed=await e.DB.prepare('INSERT INTO pair_limit(id,window,n) VALUES(1,?,1) ON CONFLICT(id) DO UPDATE SET n=CASE WHEN window=excluded.window THEN n+1 ELSE 1 END,window=excluded.window WHERE window<>excluded.window OR n<10 RETURNING n').bind(window).first();if(!allowed)return json({ok:false,error:'too_many_attempts'},429);const h=await hash(j.token);const row=await e.DB.prepare('UPDATE devices SET token_hash=?,last_seen=?,code_hash=id WHERE code_hash=? AND expires>=? AND token_hash IS NULL RETURNING id').bind(h,now,await hash(j.code),now).first();if(!row)return json({ok:false},409);await logEvent(e,row.id,now,'pair','tv-web',{linked:true});return json({ok:true,id:row.id});}
if(p==='/heartbeat'&&m==='POST'){const t=bearer(r);if(!/^[a-f0-9]{64}$/.test(t))return json({ok:false},401);const row=await e.DB.prepare('UPDATE devices SET last_seen=? WHERE token_hash=? RETURNING id').bind(now,await hash(t)).first();return row?json({ok:true,id:row.id}):json({ok:false},401);}
if(p==='/admin/devices'&&m==='GET'){const rows=await e.DB.prepare("SELECT devices.id,last_seen, json_extract(tv_state.telemetry,'$.model') AS model FROM devices LEFT JOIN tv_state ON devices.id=tv_state.id WHERE token_hash IS NOT NULL ORDER BY last_seen DESC").all();return json({devices:rows.results.map(d=>({...d,online:now-d.last_seen<180000}))});}
if(p==='/admin/revoke'&&m==='POST'){const j=await body(r);if(typeof j?.id!=='string'||j.id.length>64)return json({ok:false},400);await e.DB.batch([e.DB.prepare('DELETE FROM devices WHERE id=? AND token_hash IS NOT NULL').bind(j.id),...['tv_state','tv_history','tv_assets','tv_samples','tv_app_icons','tv_log'].map(t=>e.DB.prepare('DELETE FROM '+t+' WHERE id=?').bind(j.id))]);await signal(e,j.id,'revoke');return json({ok:true});}
return json({ok:false},404);
}catch(err){return json({ok:false},err.message==='body'||err instanceof SyntaxError?400:500);}}};
