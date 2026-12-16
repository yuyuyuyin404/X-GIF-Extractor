const fs=require('fs'),vm=require('vm'),assert=require('assert');
const els=new Map(),store=new Map();
function element(id){return {id,value:id==='preset'?'standard':id==='targetMB'?'8':'',textContent:'',hidden:false,checked:false,disabled:false,children:[],style:{},addEventListener(){},removeEventListener(){},append(...args){this.children.push(...args)},appendChild(a){this.children.push(a)},setAttribute(){},removeAttribute(){},scrollIntoView(){}}}
const doc={getElementById(id){if(!els.has(id))els.set(id,element(id));return els.get(id)},createElement:t=>element(t),addEventListener(){}};
let tasks=[],seq=100,calls=[],fail=false,durable=null,writeFail=false,readFail=false,saveCount=0;
const bridge={
 readBatchState31:()=>JSON.stringify(readFail?{state:'error',error:'read fault'}:durable===null?{state:'absent'}:{state:'ok',rows:JSON.parse(durable)}),
 saveBatchState31(raw){saveCount++;if(writeFail)return JSON.stringify({state:'error',error:'disk write fault'});durable=raw;return '{"state":"ok"}'},
 backgroundTasks:()=>JSON.stringify(tasks),enqueueOrRetryBackground(url,name,apk,retryId){
 calls.push({url,name,apk,retryId});if(fail)return JSON.stringify({error:'offline'});
 const match=tasks.filter(t=>t.apk===apk&&(t.url===url||(!t.url&&t.name===name)||t.id===retryId));
 const live=match.find(t=>[1,2,4,8].includes(t.status));if(live)return JSON.stringify({kind:'skipped',id:live.id,status:live.status});
 const stale=match.filter(t=>[0,16].includes(t.status));tasks=tasks.filter(t=>!stale.includes(t));const id=String(++seq);tasks.push({id,url,name,apk,status:1});return JSON.stringify({kind:stale.length?'retried':'added',id,status:1});
},cancelBackground(){throw Error('automatic delete is forbidden')}};
const c={document:doc,console,URL,Blob,Uint8Array,Uint32Array,Map,Set,Date,Math,JSON,Error,Number,String,RegExp,Promise,location:{protocol:'https:'},navigator:{onLine:true},localStorage:{getItem:k=>store.get(k)??null,setItem:(k,v)=>store.set(k,v)},AndroidApp:bridge,setTimeout,clearTimeout,setInterval:()=>0,clearInterval(){},confirm:()=>true,assert};
c.window=c;c.addEventListener=()=>{};vm.createContext(c);
for(const m of fs.readFileSync(process.argv[2],'utf8').matchAll(/<script>([\s\S]*?)<\/script>/g))new vm.Script(m[1]).runInContext(c);
const run=s=>vm.runInContext(s,c);
(async()=>{
 const u='https://video.twimg.com/a.mp4',b='https://video.twimg.com/b.mp4';
 tasks=[{id:'1',url:u,name:'x-123-1',status:16,reason:1008,apk:false},{id:'2',url:b,name:'x-123-2',status:8,apk:false}];
 c.fixture=[{id:'123',url:'https://x.com/test/status/123',status:'queued',error:'2 / 2 项已加入队列'}];
 run("writeBatch30(fixture)");assert(els.get('batchStatus').textContent.includes('系统错误 1008'));
 run("resolveBatch30=async()=>[{url:'https://video.twimg.com/a.mp4'},{url:'https://video.twimg.com/b.mp4'}]");
 await run("runBatch30(readBatch30())");
 let rows=run("readBatch30()");assert.equal(rows[0].lastRun.retried,1);assert.equal(rows[0].lastRun.skipped,1);assert.equal(rows[0].lastRun.added,0);assert.equal(tasks.length,2);assert.equal(calls.length,1);
 assert.equal(tasks.find(t=>t.url===b).id,'2');assert(!tasks.some(t=>t.id==='1'));
 await run("runBatch30(readBatch30())");rows=run("readBatch30()");assert.equal(rows[0].lastRun.skipped,2);assert.equal(calls.length,1);
 tasks.forEach(t=>t.status=8);run("refreshTasks()");assert(els.get('batchStatus').textContent.includes('全部下载完成'));
 tasks.find(t=>t.url===u).status=16;tasks.find(t=>t.url===u).reason=1008;run("refreshTasks()");assert(els.get('batchStatus').textContent.includes('下载失败/缺失'));
 fail=true;await run("runBatch30(readBatch30())");assert.equal(run("readBatch30()[0].lastRun.failed"),1);assert.equal(tasks.length,2);
 fail=false;await run("runBatch30(readBatch30())");assert.equal(run("readBatch30()[0].lastRun.retried"),1);assert.equal(tasks.length,2);
 // Old queued state with no successful parser: known failed original URL is still recoverable.
 tasks=[{id:'3',url:u,name:'x-456-1',status:16,reason:1008,apk:false}];c.fixture=[{id:'456',url:'https://x.com/test/status/456',status:'queued'}];
 run("writeBatch30(fixture);resolveBatch30=async()=>{throw Error('UnknownHostException')}");
 await run("runBatch30(readBatch30())");assert.equal(run("readBatch30()[0].lastRun.retried"),1);assert.equal(tasks.length,1);assert.equal(run("readBatch30()[0].resolved"),false);
 // DNS failure on a never-resolved post, followed by recovery.
 c.fixture=[{id:'789',url:'https://x.com/test/status/789',status:'failed'}];run("writeBatch30(fixture)");
 await run("runBatch30(readBatch30())");assert.equal(run("readBatch30()[0].resolved"),false);
 run("resolveBatch30=async()=>[{url:'https://video.twimg.com/b.mp4'},{url:'https://video.twimg.com/b.mp4'}]");
 await run("runBatch30(readBatch30())");assert.equal(run("readBatch30()[0].lastRun.added"),1);assert.equal(run("readBatch30()[0].media.length"),1);
 // Version comparison remains false for public 30/31, true for 32.
 for(const [code,expected] of [[30,false],[31,false],[32,false],[33,true]]){
  c.ver=code;run("nativeRequest=async()=>JSON.stringify({versionCode:ver,download:'https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/download/v3.2/test.apk'});$('updateURL').value='';");
  await run("$('checkUpdate').onclick()");assert.equal(!els.get('updateDownload').hidden,expected);
  assert.equal(els.get('updateState').textContent.includes('发现新版本'),expected);
 }

 // Initial upgrade: migrate old data only when native explicitly has no state.
 durable=null;store.set('v21.batch30',JSON.stringify([{id:'111',url:'https://x.com/test/status/111',status:'queued'}]));
 assert.equal(run("readBatch30()[0].id"),'111');assert.equal(JSON.parse(durable)[0].id,'111');
 // New batch must be on native disk before the first resolver call; simulate stale WebView disk.
 c.newInput='https://x.com/test/status/222\nhttps://x.com/test/status/333\nhttps://x.com/test/status/222';
 run("$('batchLinks').value=newInput;resolveBatch30=()=>new Promise(resolve=>{window.resolveForCrash=resolve})");
 const running=run("$('batchStart').onclick()");
 assert.deepEqual(JSON.parse(durable).map(x=>x.id),['222','333']);
 assert.equal(JSON.parse(durable)[0].status,'running');
 assert.equal(JSON.parse(store.get('v21.batch30'))[0].id,'111');
 assert.deepEqual(Array.from(run("readBatch30()"),x=>x.id),['222','333']);
 // Simulate kill at first network request using a fresh JS VM and the same native disk.
 const freshEls=new Map();const freshDoc={...doc,getElementById(id){if(!freshEls.has(id))freshEls.set(id,element(id));return freshEls.get(id)}};const fresh={...c,document:freshDoc,AndroidApp:bridge,localStorage:{getItem:k=>store.get(k)??null,setItem:(k,v)=>store.set(k,v)},xgifBatchStorageError31:''};
 fresh.window=fresh;vm.createContext(fresh);
 // Directly load the page in a fresh VM; no native writes should restore old localStorage.
 for(const m of fs.readFileSync(process.argv[2],'utf8').matchAll(/<script>([\s\S]*?)<\/script>/g))new vm.Script(m[1]).runInContext(fresh);
 assert.deepEqual(Array.from(vm.runInContext("readBatch30()",fresh),x=>x.id),['222','333']);
 // Finish the first VM without a second pending request.
 run("netCancelled=true;window.resolveForCrash([])");await running;
 // Fail initial save: do not begin resolver or enqueue and leave last committed data intact.
 const before=durable,enqueueBefore=calls.length;
 writeFail=true;c.newInput='https://x.com/test/status/444';
 run("$('batchLinks').value=newInput;resolveBatch30=async()=>{throw Error('unexpected resolver')}");
 await run("$('batchStart').onclick()");assert.equal(durable,before);assert.equal(calls.length,enqueueBefore);
 assert(els.get('batchPersistStatus').textContent.includes('disk write fault'));
 assert(els.get('net').textContent.includes('批次未开始'));
 writeFail=false;
 // Failure after resolution must stop before enqueue, with the complete prior snapshot recoverable.
 run("resolveBatch30=async()=>{window.failDiskAfterParse();return [{url:'https://video.twimg.com/fresh.mp4'}]}");
 c.failDiskAfterParse=()=>{writeFail=true};
 await run("$('batchStart').onclick()");
 assert.equal(calls.length,enqueueBefore);assert.equal(JSON.parse(durable)[0].id,'444');assert.equal(JSON.parse(durable)[0].status,'running');
 assert(els.get('batchPersistStatus').textContent.includes('disk write fault'));
 writeFail=false;run("resolveBatch30=async()=>[{url:'https://video.twimg.com/fresh.mp4'}]");
 await run("$('batchResume').onclick()");assert.equal(calls.length,enqueueBefore+1);assert.equal(JSON.parse(durable)[0].lastRun.added,1);
 // Native read error must not silently resurrect legacy localStorage or start recovery.
 readFail=true;const stable=durable;assert.equal(run("readBatch30()"),null);await run("$('batchResume').onclick()");
 assert.equal(durable,stable);assert.equal(calls.length,enqueueBefore+1);
 assert(els.get('batchPersistStatus').textContent.includes('read fault'));readFail=false;
 // Empty committed array is valid and must not resurrect older batch.
 run("writeBatch30([])");assert.equal(run("readBatch30().length"),0);assert.equal(durable,'[]');
 console.log('V3.1 synchronous batch checkpoint, stale legacy storage, restart, and disk fault regressions passed');

 console.log('V3.1 recovery, legacy migration, duplicate suppression, live status, retry, DNS recovery and version gates passed');
})().catch(e=>{console.error(e);process.exit(1)});
