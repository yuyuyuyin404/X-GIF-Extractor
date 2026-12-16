const fs=require('fs'),vm=require('vm'),assert=require('assert');
const els=new Map(),store=new Map();function element(id){return {id,value:id==='preset'?'standard':id==='targetMB'?'8':'',textContent:'',hidden:false,checked:false,disabled:false,children:[],style:{},addEventListener(){},removeEventListener(){},append(...args){this.children.push(...args)},appendChild(a){this.children.push(a)},setAttribute(k,v){this[k]=v},removeAttribute(){},scrollIntoView(){},pause(){}}}
const doc={getElementById(id){if(!els.has(id))els.set(id,element(id));return els.get(id)},createElement:t=>element(t),addEventListener(){}};
let durable=null,tasks=[],receipts=new Map(),events=[],calls=0,failSave=false,queries=0,writes=0,manifests=new Map();
const bridge={androidVersion32:()=>35,backgroundTasks:()=>{queries++;return JSON.stringify(tasks)},readQuickManifest32:id=>manifests.get(id)||'',saveQuickManifest32:(id,raw)=>{manifests.set(id,raw);return true},readBatchState31:()=>JSON.stringify(durable===null?{state:'absent'}:{state:'ok',rows:JSON.parse(durable)}),saveBatchState31(raw){writes++;durable=raw;return '{"state":"ok"}'},enqueueOrRetryBackground(url,name,apk,id){const t=tasks.find(x=>x.url===url);if(t)return JSON.stringify({kind:'skipped',id:t.id,status:8});const n=String(tasks.length+1);tasks.push({id:n,url,name,apk:false,status:8});return JSON.stringify({kind:'added',id:n,status:8})},lookupQuick32(key,gif){return JSON.stringify(receipts.get(key)||{state:'missing'})},saveQuickRaw32(token,key,id){calls++;const a=JSON.parse(durable);assert(a.some(r=>r.media.some(m=>m.quickState==='saving')));if(failSave){c.quickReply32(token,JSON.stringify({state:'error',error:'disk full'}));return}const receipt={state:'saved',uri:'content://media/external/video/media/'+id,name:'xgif-'+id+'.mp4',bytes:100};receipts.set(key,receipt);c.quickReply32(token,JSON.stringify(receipt))},cancelBackground(){throw Error('no deletion')}};
const c={document:doc,console,URL,Blob,Uint8Array,Uint32Array,Map,Set,Date,Math,JSON,Error,Number,String,RegExp,Promise,location:{protocol:'https:'},navigator:{onLine:true},localStorage:{getItem:k=>store.get(k)??null,setItem:(k,v)=>store.set(k,v)},AndroidApp:bridge,setTimeout,clearTimeout,setInterval:()=>0,clearInterval(){},confirm:()=>true,assert};
c.window=c;c.addEventListener=()=>{};c.performance=require('perf_hooks').performance;c.requestAnimationFrame=f=>setTimeout(()=>f(c.performance.now()),8);c.cancelAnimationFrame=clearTimeout;vm.createContext(c);
for(const m of fs.readFileSync(process.argv[2],'utf8').matchAll(/<script>([\s\S]*?)<\/script>/g))new vm.Script(m[1]).runInContext(c);
const run=s=>vm.runInContext(s,c);
(async()=>{
 c.input='look https://x.com/a/status/123?s=20, https://twitter.com/b/status/456\nhttps://x.com/a/status/123 https://x.com/a/status/123abc';
 assert.deepEqual(Array.from(run("collectLinks32(input)"),x=>x.id),['123','456']);
 run("page32('tasks')");assert.equal(els.get('quickPanel32').style.display,'none');assert.equal(els.get('taskPanel').style.display,'');
 run("page32('mine')");assert.equal(els.get('taskPanel').style.display,'none');assert.equal(els.get('historyPanel').style.display,'');
 run("page32('editor')");assert.equal(els.get('localPanel32').style.display,'');
 run("$('quickFormat32').value='raw';$('quickQuality32').value='standard';resolveBatch30=async row=>{assert(JSON.parse(AndroidApp.readBatchState31()).rows.some(x=>x.id===row.id));return [{url:'https://video.twimg.com/'+row.id+'.mp4'}]}");
 await run("startQuick32(input)");
 assert.equal(calls,2);assert.equal(tasks.length,2);assert.equal(run("readHistory().length"),2);assert.equal(run("quickSummary32(readBatch30()).saved"),2);
 // Same batch and simulated crash after save, before JS checkpoint: deterministic receipt prevents duplicates.
 run("let replay32=readBatch30();replay32[0].media[0].quickState='saving';writeBatch30(replay32)");
 await run("runQuick32(readBatch30())");assert.equal(calls,2);assert.equal(run("quickSummary32(readBatch30()).saved"),2);
 await run("startQuick32(input)");assert.equal(calls,2);assert.equal(tasks.length,2);
 // Save failure must not be reported as saved; explicit resume retries.
 c.next='https://x.com/a/status/789';failSave=true;await run("startQuick32(next)");assert.equal(run("readBatch30()[0].media[0].quickState"),'failed');
 failSave=false;await run("runQuick32(readBatch30())");assert.equal(run("readBatch30()[0].media[0].quickState"),'saved');
 // Two unresolved posts run concurrently. Ready post B saves before stalled A resolves.
 let releaseSlow,started=0,peak=0,active=0;const before=calls,oldQueries=queries,oldWrites=writes;
 c.slowPromise=new Promise(r=>{releaseSlow=r});
 c.noteResolve=async id=>{started++;active++;peak=Math.max(peak,active);if(id==='900')await c.slowPromise;active--;return [{url:'https://video.twimg.com/'+id+'.mp4'}]};
 c.pipeline='https://x.com/a/status/900\nhttps://x.com/a/status/901\nhttps://x.com/a/status/902';
 run("resolveBatch30=row=>noteResolve(row.id);page32('extract');$('batchLinks').value='draft user text';$('start').value='1.25'");
 const pipeline=run("startQuick32(pipeline)");
 await new Promise(r=>setTimeout(r,800));
 assert(started>=2&&peak===2);assert(calls>before,'ready media must save while slow resolver pending');
 for(const page of ['mine','editor','extract','tasks','mine']){c.page=page;run("page32(page)");assert.equal(run("quickPage32"),page)}
 assert.equal(els.get('batchLinks').value,'draft user text');assert.equal(els.get('start').value,'1.25');
 releaseSlow();await pipeline;assert.equal(calls,before+3);assert.equal(run("quickPage32"),'mine');
 assert(queries-oldQueries<30,'bounded snapshot queries');assert(writes-oldWrites<30,'bounded checkpoint writes');
 // Re-submit a saved post no longer in current batch. Manifest + album receipt avoid network and enqueue.
 c.cached='https://x.com/a/status/123';const savedCalls=calls,oldStarted=started,oldTasks=tasks.length;
 await run("startQuick32(cached)");assert.equal(started,oldStarted);assert.equal(calls,savedCalls);assert.equal(tasks.length,oldTasks);
 // New first candidate still downloading must not block a later completed task.
 c.readyInput='https://x.com/a/status/910\nhttps://x.com/a/status/911';const oldEnqueue=bridge.enqueueOrRetryBackground;
 bridge.enqueueOrRetryBackground=(url,name,apk,id)=>{const result=oldEnqueue(url,name,apk,id);if(url.includes('/910.')){const task=tasks.find(x=>x.url===url);task.status=2;const obj=JSON.parse(result);obj.status=2;return JSON.stringify(obj)}return result};
 const readyRun=run("startQuick32(readyInput)");await new Promise(r=>setTimeout(r,800));
 assert(tasks.some(t=>t.url.includes('/910.')&&t.status===2));assert(run("readBatch30().find(r=>r.id==='911').media[0].quickState")==='saved');
 tasks.find(t=>t.url.includes('/910.')).status=8;await readyRun;
 assert.equal(run("quickSummary32(readBatch30()).saved"),2);
 console.log('V3.2 concurrent pipeline, ready-first, album-first cache, bounded queries and navigation while active passed');

 // Fresh rVFC after seek, stale or duplicate metadata, no callback and manual P0.
 function mockVideo(mode='fresh',fps=15){
  const handlers=new Map();let time=0,frame=0,callbacks=new Map(),seq=0,submitted=0,active=false,events=[];
  const video={paused:true,readyState:2,seeking:false,duration:3,videoWidth:16,videoHeight:16,events,
   get frame(){return frame},
   addEventListener(k,f){if(!handlers.has(k))handlers.set(k,new Set());handlers.get(k).add(f)},
   removeEventListener(k,f){handlers.get(k)?.delete(f)},emit(k){for(const f of [...(handlers.get(k)||[])])f()},
   requestVideoFrameCallback(f){callbacks.set(++seq,f);return seq},cancelVideoFrameCallback(i){callbacks.delete(i)}};
  if(mode==='none')delete video.requestVideoFrameCallback;
  Object.defineProperty(video,'currentTime',{get(){return time},set(target){
   assert(!active,'overlapping seeks');active=true;time=target;video.seeking=true;video.readyState=1;events.push(['seek',target]);
   setTimeout(()=>{frame=Math.floor(target*fps+1e-7);video.seeking=false;video.readyState=2;video.emit('seeked')},1);
   setTimeout(()=>{active=false;const now=c.performance.now();const cb=[...callbacks.entries()];callbacks.clear();submitted++;
    const mediaTime=mode==='duplicate'?0:mode==='far'?Math.max(0,(frame-3)/fps):frame/fps;
    for(const [,f] of cb)f(now,{mediaTime,presentedFrames:mode==='duplicate'?1:submitted,presentationTime:mode==='stale'?now-1000:now-0.01,expectedDisplayTime:mode==='future'?now+4:now});
   },3);
  }});
  return video;
 }
 async function seekTest(mode,quick=true){
  c.mv=mockVideo(mode);let first=await run("seekPresented30(mv,1/30,()=>false,{previous:null,maxLag:.038})");
  c.prev=first;
  const second=await run(quick?"seekPresented30(mv,.1,()=>false,{previous:prev,maxLag:.038})":"seekPresented30(mv,.1,()=>false)");
  return {first,second};
 }
 let x=await seekTest('fresh');assert.equal(x.first.mode,'video-frame-callback');assert.equal(x.first.renderWaits,2);assert.equal(x.second.mode,'video-frame-fast');assert.equal(x.second.renderWaits,0);
 x=await seekTest('future');assert.equal(x.second.mode,'video-frame-fast');assert.equal(x.second.renderWaits,1);
 for(const mode of ['stale','duplicate','far']){x=await seekTest(mode);assert.equal(x.second.mode,'video-frame-callback');assert.equal(x.second.renderWaits,2)}
 x=await seekTest('none');assert.equal(x.second.mode,'paint-fallback');assert.equal(x.second.renderWaits,2);
 x=await seekTest('fresh',false);assert.equal(x.second.mode,'video-frame-callback');assert.equal(x.second.renderWaits,undefined);
 // Use the actual encoder and actual sampling/delay functions. Mock only decoded
 // pixels and compositor events; compare every byte with sequential P0 output.
 c.mv=mockVideo();c.snapshots=[];c.ctx={getImageData(){const id=c.mv.frame;c.snapshots.push(id);c.mv.events.push(['capture',id]);const pixels=new Uint8Array(16*16*4);for(let i=0;i<pixels.length;i+=4){pixels[i]=id*5;pixels[i+1]=(i/4)%256;pixels[i+2]=255-id*5;pixels[i+3]=255}return {data:pixels}}};
 run("let originalDraw32=drawEdited30;drawEdited30=()=>{};let mockOpts32={reverse:false,speed:1,rotation:0,mirror:false,dither:false,merge:true,text:''};let parts32=gifStart(16,16);configureEncoder30(parts32,mockOpts32)");
 const quickBlob=await run("encodeQuickFrames32(mv,ctx,parts32,mockOpts32,{duration:3,fps:15,n:45,w:16,h:16,name:'numbered'})");
 const seq=Array.from({length:45},(_,i)=>i);assert.deepEqual(c.snapshots,seq);
 assert.equal(run("xgifQuickPerf32.fast"),44);assert.equal(run("xgifQuickPerf32.renderWaits"),2);
 for(let i=0;i<45;i++){assert.equal(c.mv.events[2*i][0],'seek');assert.deepEqual(c.mv.events[2*i+1],['capture',i])}
 c.mv=mockVideo();c.snapshots=[];
 const baselineBlob=await run("(async()=>{let p=gifStart(16,16);configureEncoder30(p,mockOpts32);for(let i=0;i<45;i++){await seekPresented30(mv,frameTime30(0,3,15,i,45,false));gifFrame(p,ctx.getImageData().data,16,16,frameDelay30(3,i,15,1,false,45))}p.push(Uint8Array.of(0x3b));return new Blob(p,{type:'image/gif'})})()");
 assert.deepEqual(c.snapshots,seq);assert.deepEqual(Buffer.from(await quickBlob.arrayBuffer()),Buffer.from(await baselineBlob.arrayBuffer()));
 run("drawEdited30=originalDraw32");
 // Cancellation cleans outstanding seek; no subsequent media seek may be issued.
 c.mv=mockVideo();c.snapshots=[];run("drawEdited30=()=>{};quickPaused32=false;parts32=gifStart(16,16);configureEncoder30(parts32,mockOpts32)");
 const cancelledRun=run("encodeQuickFrames32(mv,ctx,parts32,mockOpts32,{duration:3,fps:15,n:45,w:16,h:16,name:'cancel'})");
 setTimeout(()=>run("quickPaused32=true"),25);
 await assert.rejects(cancelledRun,/已暂停|已取消/);const countAfter=c.mv.events.length;
 await new Promise(r=>setTimeout(r,50));assert.equal(c.mv.events.length,countAfter);
 run("quickPaused32=false;drawEdited30=originalDraw32");
 console.log('V3.2 quick rVFC freshness, zero/one/two-render paths, conservative fallback, exact GIF byte equivalence and cancellation passed');

 console.log('V3.2 navigation, link dedup, durable quick queue, raw save acknowledgement, crash replay, duplicate prevention and retry passed');
})().catch(e=>{console.error(e);process.exit(1)});
