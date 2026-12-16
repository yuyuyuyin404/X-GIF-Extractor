package com.xgif.extractor;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.webkit.*;
import android.view.*;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final String ORIGIN="https://xgif.local";
    private static final int PICK_VIDEO=101, SAVE_GIF=102, PICK_APK=103;
    private static final long MAX_MEDIA=100L*1024*1024, MAX_GIF=160L*1024*1024;
    private WebView web; private boolean ready=false;
    private Intent pendingIntent; private ValueCallback<Uri[]> chooser;
    private final ExecutorService pool=Executors.newFixedThreadPool(4);
    private final Map<String,Job> jobs=new ConcurrentHashMap<>();
    private final Map<String,File> media=new ConcurrentHashMap<>();
    private final Map<String,String> mediaTypes=new ConcurrentHashMap<>();
    private File outputDir; private File pendingSave; private String pendingSaveName;
    private final Map<String,File> outputs=new ConcurrentHashMap<>();
    private final Map<String,String> names=new ConcurrentHashMap<>();
    private static class Job {volatile boolean cancelled; volatile HttpURLConnection connection;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);pendingIntent=getIntent();outputDir=new File(getCacheDir(),"outputs");outputDir.mkdirs();pool.execute(()->{long cutoff=System.currentTimeMillis()-7L*24*3600*1000;for(File dir:new File[]{getCacheDir(),outputDir}){File[] files=dir.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&f.lastModified()<cutoff&&(dir.equals(outputDir)||f.getName().startsWith("media-")))f.delete();}});
        web=new WebView(this);setContentView(web);web.setFitsSystemWindows(true);
        if(Build.VERSION.SDK_INT>=35){web.setOnApplyWindowInsetsListener((view,insets)->{android.graphics.Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());view.setPadding(b.left,b.top,b.right,b.bottom);return insets;});web.requestApplyInsets();}
        WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setMediaPlaybackRequiresUserGesture(false);s.setSupportMultipleWindows(false);
        web.addJavascriptInterface(new Bridge(),"AndroidApp");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){String url=r.getUrl().toString();if(url.equals(ORIGIN+"/index.html"))return false;if(r.isForMainFrame())openExternal(url);return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                Uri u=r.getUrl();if(!"https".equals(u.getScheme())||!"xgif.local".equals(u.getHost()))return blocked();
                try{String path=u.getPath();if("/index.html".equals(path)){Map<String,String> h=new HashMap<>();h.put("Content-Security-Policy","default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src 'self' blob: data:; media-src 'self' blob:; connect-src 'self' blob:; base-uri 'none'; form-action 'none'; frame-src 'none'");return new WebResourceResponse("text/html","UTF-8",200,"OK",h,getAssets().open("index.html"));}
                    if(path!=null&&path.startsWith("/media/")){String id=u.getLastPathSegment();File f=media.get(id);if(f!=null){Map<String,String> h=new HashMap<>();h.put("Content-Length",String.valueOf(f.length()));return new WebResourceResponse(mediaTypes.getOrDefault(id,"video/mp4"),null,200,"OK",h,new FileInputStream(f));}}
                }catch(Exception ignored){}return blocked();
            }
            @Override public void onPageFinished(WebView v,String url){if(url.equals(ORIGIN+"/index.html")){ready=true;deliverIntent();}}
        });
        web.setWebChromeClient(new WebChromeClient(){@Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*");try{startActivityForResult(i,PICK_VIDEO);}catch(Exception e){chooser=null;cb.onReceiveValue(null);toast("无法打开文件选择器");}return true;}});
        web.loadUrl(ORIGIN+"/index.html");
    }
    private WebResourceResponse blocked(){return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);pendingIntent=i;deliverIntent();}
    private void deliverIntent(){if(!ready||pendingIntent==null)return;Intent i=pendingIntent;pendingIntent=null;if(!Intent.ACTION_SEND.equals(i.getAction()))return;
        String text=i.getStringExtra(Intent.EXTRA_TEXT);if(text!=null&&!text.isEmpty()){js("window.receiveSharedText("+JSONObject.quote(text)+")");return;}
        Uri uri=i.getParcelableExtra(Intent.EXTRA_STREAM);if(uri!=null&&"content".equals(uri.getScheme()))pool.execute(()->{String id=UUID.randomUUID().toString();File f=new File(getCacheDir(),"media-"+id);try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){copyLimited(in,out,MAX_MEDIA);media.put(id,f);String type=getContentResolver().getType(uri);mediaTypes.put(id,type!=null&&type.startsWith("video/")?type:"video/mp4");js("window.receiveSharedVideo("+JSONObject.quote(id)+")");}catch(Exception e){f.delete();toast("导入失败："+e.getMessage());}});
    }
    private void js(String script){runOnUiThread(()->{if(!isFinishing()&&web!=null)web.evaluateJavascript(script,null);});}
    private void toast(String t){runOnUiThread(()->Toast.makeText(this,t,Toast.LENGTH_LONG).show());}
    private void openExternal(String url){try{Uri u=Uri.parse(url);if(!"https".equals(u.getScheme()))return;startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){toast("无法打开外部链接");}}
    private static boolean allowed(URL u){String h=u.getHost().toLowerCase(Locale.ROOT);return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&(h.equals("twimg.com")||h.endsWith(".twimg.com")||h.equals("fxtwitter.com")||h.endsWith(".fxtwitter.com")||h.equals("fxembed.com")||h.endsWith(".fxembed.com")||h.equals("api.vxtwitter.com")||(h.equals("raw.githubusercontent.com")&&u.getPath().startsWith("/yuyuyuyin404/"))||("api.github.com".equals(h)&&u.getPath().equals("/repos/yuyuyuyin404/-X-GIF-Extractor2/releases/latest")));}
    private static long copyLimited(InputStream in,OutputStream out,long max)throws IOException{if(in==null)throw new IOException("无法读取文件");byte[] b=new byte[65536];long n=0;int k;while((k=in.read(b))!=-1){n+=k;if(n>max)throw new IOException("文件超过大小限制");out.write(b,0,k);}return n;}
    private void event(String id,String event,Object value,long total){String arg=value instanceof Number?value.toString():JSONObject.quote(String.valueOf(value));js("window.nativeEvent("+JSONObject.quote(id)+","+JSONObject.quote(event)+","+arg+","+total+")");}
    private void network(String id,String raw,boolean blob,int ms,Job job){File file=null;HttpURLConnection c=null;boolean done=false;try{
        URL url=new URL(raw);long deadline=SystemClock.elapsedRealtime()+ms;int status=0;
        for(int redirect=0;redirect<6;redirect++){if(job.cancelled)throw new IOException("已取消");if(!allowed(url))throw new IOException("不支持的媒体域名");c=(HttpURLConnection)url.openConnection();job.connection=c;c.setInstanceFollowRedirects(false);int remain=(int)Math.max(1,deadline-SystemClock.elapsedRealtime());c.setConnectTimeout(remain);c.setReadTimeout(remain);c.setRequestProperty("User-Agent","XGifExtractor/3.2 Android");c.setRequestProperty("Accept",blob?"video/*,image/gif,application/octet-stream,*/*":"application/json");status=c.getResponseCode();if(status>=300&&status<400){String next=c.getHeaderField("Location");c.disconnect();c=null;if(next==null)throw new IOException("重定向无目标");url=new URL(url,next);continue;}break;}
        event(id,"http",status,0);if(c==null||status<200||status>=300)throw new IOException("HTTP "+status);long total=c.getContentLengthLong(), limit=blob?MAX_MEDIA:4L*1024*1024;if(total>limit)throw new IOException("文件过大");String type=c.getContentType();String mime=type==null?"":type.split(";")[0].trim().toLowerCase(Locale.ROOT);if(blob&&!mime.startsWith("video/")&&!mime.equals("image/gif")&&!mime.equals("application/octet-stream")&&!mime.isEmpty())throw new IOException("返回的不是视频/GIF："+mime);
        ByteArrayOutputStream memory=blob?null:new ByteArrayOutputStream();if(blob)file=new File(getCacheDir(),"media-"+id);long n=0,last=0;try(InputStream in=c.getInputStream();OutputStream out=blob?new FileOutputStream(file):memory){byte[] buf=new byte[65536];int k;while(true){if(job.cancelled)throw new IOException("已取消");long remain=deadline-SystemClock.elapsedRealtime();if(remain<=0)throw new SocketTimeoutException("请求超时");c.setReadTimeout((int)remain);k=in.read(buf);if(k<0)break;n+=k;if(n>limit)throw new IOException("文件超过大小限制");out.write(buf,0,k);long now=SystemClock.elapsedRealtime();if(now-last>200){event(id,"progress",n,total);last=now;}}}
        if(job.cancelled)throw new IOException("已取消");event(id,"progress",n,total);if(blob){if(n==0)throw new IOException("空媒体文件");media.put(id,file);mediaTypes.put(id,mime.equals("image/gif")?"image/gif":mime.startsWith("video/")?mime:"video/mp4");event(id,"blob",id,0);}else event(id,"text",memory.toString("UTF-8"),0);done=true;
    }catch(Exception e){event(id,"error",job.cancelled?"已取消":e instanceof SocketTimeoutException?"请求超时":e.getClass().getSimpleName()+"："+e.getMessage(),0);}finally{if(c!=null)c.disconnect();if(!done&&file!=null)file.delete();jobs.remove(id);}}
    public class Bridge {

        @JavascriptInterface public String lookupQuick32(String key,boolean gif){return MainActivity.this.lookupQuick32(key,gif);}
        @JavascriptInterface public void openQuickMedia32(String token,String taskId){pool.execute(()->MainActivity.this.openQuickMedia32(token,taskId));}
        @JavascriptInterface public void saveQuickOutput32(String token,String key,String id){pool.execute(()->MainActivity.this.saveQuickOutput32(token,key,id));}
        @JavascriptInterface public void saveQuickRaw32(String token,String key,String taskId){pool.execute(()->MainActivity.this.saveQuickRaw32(token,key,taskId));}
        @JavascriptInterface public String thumbnail32(String raw){return MainActivity.this.thumbnail32(raw);}
        @JavascriptInterface public int androidVersion32(){return Build.VERSION.SDK_INT;}
        @JavascriptInterface public void pasteBatch32(){runOnUiThread(()->{ClipboardManager c=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData d=c.getPrimaryClip();if(d==null||d.getItemCount()==0){toast("剪贴板为空");return;}StringBuilder b=new StringBuilder();for(int i=0;i<d.getItemCount();i++){if(b.length()>65536)break;CharSequence t=d.getItemAt(i).coerceToText(MainActivity.this);if(t!=null)b.append(t).append('\n');}js("window.receiveClipboard32("+JSONObject.quote(b.substring(0,Math.min(65536,b.length())))+")");});}

        @JavascriptInterface public String readQuickManifest32(String id){return MainActivity.this.readQuickManifest32(id);}
        @JavascriptInterface public boolean saveQuickManifest32(String id,String raw){return MainActivity.this.saveQuickManifest32(id,raw);}


        @JavascriptInterface public String deviceCheck(){try{JSONObject d=new JSONObject();android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);android.net.NetworkCapabilities nc=cm.getNetworkCapabilities(cm.getActiveNetwork());d.put("network",nc!=null&&nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED));d.put("android",Build.VERSION.SDK_INT);d.put("freeMB",getCacheDir().getUsableSpace()/1048576);d.put("heapMB",Runtime.getRuntime().maxMemory()/1048576);d.put("webview",WebView.getCurrentWebViewPackage()==null?"unknown":WebView.getCurrentWebViewPackage().versionName);return d.toString();}catch(Exception e){return "{}";}}
        @JavascriptInterface public String enqueueBackground(String raw,String name,boolean apk){try{return new JSONObject(enqueueOrRetry31(raw,name,apk,"")).getString("id");}catch(Exception e){return "error:"+e.getMessage();}}
        @JavascriptInterface public String enqueueOrRetryBackground(String raw,String name,boolean apk,String retryId){try{return enqueueOrRetry31(raw,name,apk,retryId);}catch(Exception e){try{return new JSONObject().put("error",String.valueOf(e.getMessage())).toString();}catch(Exception ignored){return "{}";}}}
        @JavascriptInterface public String readBatchState31(){return MainActivity.this.readBatchState31();}
        @JavascriptInterface public String saveBatchState31(String raw){return MainActivity.this.saveBatchState31(raw);}
        @JavascriptInterface public String backgroundTasks(){return taskJson();}
        @JavascriptInterface public void cancelBackground(String id){synchronized(MainActivity.this){try{long n=Long.parseLong(id);if(taskPrefs().contains(id)){downloadManager().remove(n);taskPrefs().edit().remove(id).commit();}}catch(Exception ignored){}}}
        @JavascriptInterface public void openBackground(String id){pool.execute(()->openTask(id));}
        @JavascriptInterface public void chooseUpdate(){runOnUiThread(()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/vnd.android.package-archive"),PICK_APK);}catch(Exception e){toast("无法打开 APK 选择器");}});}

        @JavascriptInterface public void request(String id,String url,boolean blob,int timeout){if(!id.matches("[a-f0-9-]{36}"))return;Job j=new Job();jobs.put(id,j);pool.execute(()->network(id,url,blob,Math.max(1000,Math.min(timeout,60000)),j));}
        @JavascriptInterface public void cancel(String id){Job j=jobs.get(id);if(j!=null){j.cancelled=true;new Thread(()->{if(j.connection!=null)j.connection.disconnect();},"xgif-cancel").start();}}
        @JavascriptInterface public void releaseMedia(String id){File f=media.remove(id);mediaTypes.remove(id);if(f!=null)f.delete();}
        @JavascriptInterface public void paste(){runOnUiThread(()->{ClipboardManager c=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData d=c.getPrimaryClip();if(d!=null&&d.getItemCount()>0)js("document.getElementById('url').value="+JSONObject.quote(d.getItemAt(0).coerceToText(MainActivity.this).toString()));else toast("剪贴板为空");});}
        @JavascriptInterface public void copy(String t){runOnUiThread(()->{((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("解析日志",t));toast("日志已复制");});}
        @JavascriptInterface public void viewSaved(String raw){runOnUiThread(()->{try{Uri u=Uri.parse(raw);if(!"content".equals(u.getScheme()))return;Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(u,getContentResolver().getType(u)==null?"image/gif":getContentResolver().getType(u)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){toast("无法打开文件，请在相册中查看");}});}
        @JavascriptInterface public void external(String u){runOnUiThread(()->openExternal(u));}
        @JavascriptInterface public String beginOutput(String name){try{String id=UUID.randomUUID().toString();File f=new File(outputDir,id+".gif");if(!f.createNewFile())return "";outputs.put(id,f);names.put(id,cleanName(name));return id;}catch(Exception e){return "";}}
        @JavascriptInterface public boolean appendOutput(String id,String b64){File f=outputs.get(id);if(f==null||b64.length()>400000)return false;try{byte[] data=android.util.Base64.decode(b64,android.util.Base64.DEFAULT);if(f.length()+data.length>MAX_GIF)return false;try(OutputStream out=new FileOutputStream(f,true)){out.write(data);}return true;}catch(Exception e){return false;}}
        @JavascriptInterface public void discardOutput(String id){File f=outputs.remove(id);names.remove(id);if(f!=null)f.delete();}
        @JavascriptInterface public void save(String id){File f=outputs.get(id);if(f!=null)runOnUiThread(()->saveFile(f,names.get(id)));}
        @JavascriptInterface public void share(String id){File f=outputs.get(id);if(f!=null)runOnUiThread(()->{Uri u=Uri.parse("content://com.xgif.extractor.files/"+f.getName()).buildUpon().appendQueryParameter("name",names.get(id)).build();Intent i=new Intent(Intent.ACTION_SEND).setType("image/gif").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("GIF",u));startActivity(Intent.createChooser(i,"分享 GIF"));});}
    }
    

    private static final int MAX_BATCH_STATE31=1024*1024;
    private android.util.AtomicFile batchFile31(){
        return new android.util.AtomicFile(new File(getFilesDir(),"batch-state-v31.json"));
    }
    private org.json.JSONArray parseBatch31(String raw)throws Exception{
        if(raw==null||raw.length()>MAX_BATCH_STATE31)throw new IOException("批次记录过大或为空");
        org.json.JSONArray a=new org.json.JSONArray(raw);
        if(a.length()>10)throw new IOException("批次最多10条");
        for(int i=0;i<a.length();i++){
            JSONObject row=a.getJSONObject(i);
            if(!(row.opt("url") instanceof String)||!(row.opt("status") instanceof String))throw new IOException("批次记录格式无效");
        }
        return a;
    }
    private String batchError31(Exception e){
        try{return new JSONObject().put("state","error").put("error",String.valueOf(e.getMessage())).toString();}
        catch(Exception ignored){return "{\"state\":\"error\"}";}
    }
    private synchronized String readBatchState31(){
        try{
            android.util.AtomicFile file=batchFile31();
            byte[] data;
            try{data=file.readFully();}
            catch(FileNotFoundException e){
                File base=file.getBaseFile();
                if(!base.exists()&&!new File(base.getPath()+".bak").exists()&&!new File(base.getPath()+".new").exists())
                    return "{\"state\":\"absent\"}";
                throw e;
            }
            if(data.length>MAX_BATCH_STATE31)throw new IOException("批次记录超过安全上限");
            org.json.JSONArray rows=parseBatch31(new String(data,java.nio.charset.StandardCharsets.UTF_8));
            return new JSONObject().put("state","ok").put("rows",rows).toString();
        }catch(Exception e){return batchError31(e);}
    }
    private synchronized String saveBatchState31(String raw){
        android.util.AtomicFile file=batchFile31();FileOutputStream out=null;
        try{
            parseBatch31(raw);
            byte[] data=raw.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if(data.length>MAX_BATCH_STATE31)throw new IOException("批次记录超过安全上限");
            out=file.startWrite();
            out.write(data);
            out.flush();
            out.getFD().sync();
            file.finishWrite(out);out=null;
            // AtomicFile.finishWrite returns void; verify that the committed bytes are actually readable.
            if(!Arrays.equals(data,file.readFully()))throw new IOException("批次落盘回读不一致");
            return "{\"state\":\"ok\"}";
        }catch(Exception e){if(out!=null)file.failWrite(out);return batchError31(e);}
    }

    private android.app.DownloadManager downloadManager(){return (android.app.DownloadManager)getSystemService(DOWNLOAD_SERVICE);}
    private SharedPreferences taskPrefs(){return getSharedPreferences("background-tasks-v22",MODE_PRIVATE);}
    private synchronized long enqueueDownload(String raw,String name,boolean apk,List<String> stale)throws Exception{
        URL u=new URL(raw);String host=u.getHost().toLowerCase(Locale.ROOT);
        if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443))throw new IOException("仅允许 HTTPS");
        if(apk){if(!host.equals("github.com")||!u.getPath().matches("/yuyuyuyin404/[A-Za-z0-9_.-]+/releases/download/[^/]+/[^/]+\\.apk"))throw new IOException("仅支持项目所有者公开 Release APK");}
        else if(!host.equals("video.twimg.com")&&!host.equals("pbs.twimg.com"))throw new IOException("后台下载仅支持 X 官方媒体 CDN");
        if(taskPrefs().getAll().size()-stale.size()>=20)throw new IOException("请先移除旧任务（最多 20 项）");
        File dir=getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);if(dir==null||dir.getUsableSpace()<100L*1048576)throw new IOException("存储空间不足");
        String file=UUID.randomUUID().toString()+(apk?".apk":u.getPath().endsWith(".gif")?".gif":".mp4");
        android.app.DownloadManager.Request req=new android.app.DownloadManager.Request(Uri.parse(raw)).setTitle(apk?"X GIF 更新包":"X GIF 原媒体").setDescription("后台下载").setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalFilesDir(this,Environment.DIRECTORY_DOWNLOADS,file).setAllowedOverMetered(true).setAllowedOverRoaming(false);
        long id=downloadManager().enqueue(req);JSONObject meta=new JSONObject();meta.put("name",name);meta.put("url",raw);meta.put("apk",apk);meta.put("file",file);SharedPreferences.Editor edit=taskPrefs().edit().putString(Long.toString(id),meta.toString());for(String old:stale)edit.remove(old);if(!edit.commit())throw new IOException("任务状态保存失败");return id;
    }

    private JSONObject taskSnapshot31(String key,Object value)throws Exception{
        JSONObject m=new JSONObject(String.valueOf(value));m.put("id",key);
        try(android.database.Cursor c=downloadManager().query(new android.app.DownloadManager.Query().setFilterById(Long.parseLong(key)))){
            if(c==null)throw new IOException("无法读取系统下载状态");
            if(!c.moveToFirst()){m.put("status",0);return m;}
            m.put("status",c.getInt(c.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS)));
            m.put("bytes",c.getLong(c.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)));
            m.put("total",c.getLong(c.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES)));
            m.put("reason",c.getInt(c.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_REASON)));
            // V2.2 metadata lacked URL. DownloadManager retains the original URI.
            if(m.optString("url").isEmpty()){
                String url=c.getString(c.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_URI));
                if(url!=null&&!url.isEmpty()){m.put("url",url);JSONObject saved=new JSONObject(String.valueOf(value));saved.put("url",url);taskPrefs().edit().putString(key,saved.toString()).apply();}
            }
            return m;
        }
    }
    private boolean matchesTask31(JSONObject m,String raw,String name,boolean apk,String retryId){
        if(m.optBoolean("apk")!=apk)return false;
        String url=m.optString("url");
        return (!raw.isEmpty()&&raw.equals(url))||(url.isEmpty()&&name.equals(m.optString("name")))||(!retryId.isEmpty()&&retryId.equals(m.optString("id"))&&name.equals(m.optString("name")));
    }
    private synchronized String enqueueOrRetry31(String raw,String name,boolean apk,String retryId)throws Exception{
        // Only active/completed exact-media matches suppress a new download.
        // Failed/expired records are replaced atomically in our preferences, never removed from DownloadManager.
        ArrayList<String> stale=new ArrayList<>();
        JSONObject keep=null;
        for(Map.Entry<String,?> e:taskPrefs().getAll().entrySet()){
            JSONObject meta=new JSONObject(String.valueOf(e.getValue()));meta.put("id",e.getKey());
            // Only query potentially matching records; unknown legacy URLs still get reconciled.
            if(!meta.optString("url").isEmpty()&&!matchesTask31(meta,raw,name,apk,retryId))continue;
            JSONObject m=taskSnapshot31(e.getKey(),e.getValue());
            if(!matchesTask31(m,raw,name,apk,retryId))continue;
            int status=m.optInt("status",-1);
            if(status==1||status==2||status==4||status==8){
                if(keep==null||status==8)keep=m;
            }else if(status==0||status==16)stale.add(e.getKey());
            else throw new IOException("下载状态未知，暂不重复入队");
        }
        JSONObject result=new JSONObject();
        if(keep!=null){
            if(!stale.isEmpty()){SharedPreferences.Editor edit=taskPrefs().edit();for(String old:stale)edit.remove(old);if(!edit.commit())throw new IOException("任务状态保存失败");}
            result.put("id",keep.getString("id"));result.put("status",keep.getInt("status"));result.put("kind","skipped");return result.toString();
        }
        long id=enqueueDownload(raw,name,apk,stale);
        result.put("id",Long.toString(id));result.put("status",1);result.put("kind",stale.isEmpty()?"added":"retried");return result.toString();
    }
    private synchronized String taskJson(){
        org.json.JSONArray a=new org.json.JSONArray();
        for(Map.Entry<String,?> e:taskPrefs().getAll().entrySet()){
            try{a.put(taskSnapshot31(e.getKey(),e.getValue()));}
            catch(Exception problem){try{JSONObject m=new JSONObject(String.valueOf(e.getValue()));m.put("id",e.getKey());m.put("status",-1);m.put("reason",0);a.put(m);}catch(Exception ignored){}}
        }
        return a.toString();
    }

    private void openTask(String key){try{
        JSONObject m=new JSONObject(taskPrefs().getString(key,"{}"));long id=Long.parseLong(key);
        try(android.database.Cursor c=downloadManager().query(new android.app.DownloadManager.Query().setFilterById(id))){if(c==null||!c.moveToFirst()||c.getInt(c.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS))!=android.app.DownloadManager.STATUS_SUCCESSFUL)throw new IOException("任务尚未完成");}
        Uri uri=downloadManager().getUriForDownloadedFile(id);if(uri==null)throw new IOException("文件已丢失");
        if(m.optBoolean("apk")){installChecked(uri);return;}
        String mid=UUID.randomUUID().toString();File f=new File(getCacheDir(),"media-"+mid);
        try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){copyLimited(in,out,MAX_MEDIA);}catch(Exception e){f.delete();throw e;}
        media.put(mid,f);String type=downloadManager().getMimeTypeForDownloadedFile(id);if(m.optString("file").endsWith(".gif"))type="image/gif";else if(type==null||!type.startsWith("video/"))type="video/mp4";mediaTypes.put(mid,type);
        js("window.receiveBackground("+JSONObject.quote(mid)+","+JSONObject.quote(m.optString("name","background-video"))+","+JSONObject.quote(type)+")");
    }catch(Exception e){toast("打开任务失败："+e.getMessage());}}
    @SuppressWarnings("deprecation")
    private void installChecked(Uri uri){
        File apk=new File(outputDir,"update.apk");
        try{
            try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(apk)){copyLimited(in,out,100L*1048576);}
            android.content.pm.PackageManager pm=getPackageManager();
            int flags=Build.VERSION.SDK_INT>=28?android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES:android.content.pm.PackageManager.GET_SIGNATURES;
            android.content.pm.PackageInfo next=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags),curr=pm.getPackageInfo(getPackageName(),flags);
            if(next==null||!getPackageName().equals(next.packageName))throw new IOException("不是本应用的安装包");
            long nv=Build.VERSION.SDK_INT>=28?next.getLongVersionCode():next.versionCode,cv=Build.VERSION.SDK_INT>=28?curr.getLongVersionCode():curr.versionCode;
            if(nv<=cv)throw new IOException("版本号没有提高");
            android.content.pm.Signature[] ns=Build.VERSION.SDK_INT>=28?next.signingInfo.getApkContentsSigners():next.signatures,cs=Build.VERSION.SDK_INT>=28?curr.signingInfo.getApkContentsSigners():curr.signatures;
            if(ns==null||cs==null||!new HashSet<>(Arrays.asList(ns)).equals(new HashSet<>(Arrays.asList(cs))))throw new IOException("签名不一致，拒绝安装");
            runOnUiThread(()->{try{if(Build.VERSION.SDK_INT>=26&&!pm.canRequestPackageInstalls()){startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));toast("允许安装来源后重新选择 APK");return;}Uri u=Uri.parse("content://com.xgif.extractor.files/update.apk");Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(u,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){toast("无法启动安装程序");}});
        }catch(Exception e){apk.delete();toast("更新校验失败："+e.getMessage());}
    }


    // V3.2: deterministic, owner-scoped MediaStore destination. A pending row
    // survives process death and is overwritten in place, never duplicated/deleted.
    private String quickHash32(String key)throws Exception{
        if(key==null||key.length()>8192||key.isEmpty())throw new IOException("无效保存标识");
        byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder b=new StringBuilder();for(byte x:digest)b.append(String.format(Locale.ROOT,"%02x",x&255));return b.toString();
    }
    private Uri quickCollection32(boolean gif){return gif?MediaStore.Images.Media.EXTERNAL_CONTENT_URI:MediaStore.Video.Media.EXTERNAL_CONTENT_URI;}
    private String quickPath32(boolean gif){return gif?"Pictures/X GIF/":"Movies/X GIF/";}
    private String quickName32(String key,boolean gif)throws Exception{return "xgif-"+quickHash32(key)+(gif?".gif":".mp4");}
    private JSONObject quickRecord32(String key,boolean gif)throws Exception{
        if(Build.VERSION.SDK_INT<29)throw new IOException("自动保存需要 Android 10 或更高版本；请使用编辑页手动保存");
        String name=quickName32(key,gif);
        Uri collection=quickCollection32(gif);
        String[] cols={"_id","_display_name","_size","is_pending","owner_package_name"};
        String selection="_display_name=? AND relative_path=?";
        String[] args={name,quickPath32(gif)};
        android.database.Cursor cursor;
        if(Build.VERSION.SDK_INT>=30){
            Bundle query=new Bundle();
            query.putString(ContentResolver.QUERY_ARG_SQL_SELECTION,selection);
            query.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,args);
            query.putInt(MediaStore.QUERY_ARG_MATCH_PENDING,MediaStore.MATCH_INCLUDE);
            cursor=getContentResolver().query(collection,cols,query,null);
        }else cursor=getContentResolver().query(MediaStore.setIncludePending(collection),cols,selection,args,null);
        try(android.database.Cursor c=cursor){
            if(c==null)throw new IOException("无法读取相册保存状态");
            JSONObject result=new JSONObject().put("state","missing");
            while(c.moveToNext()){
                if(!getPackageName().equals(c.getString(4)))continue;
                if(!"missing".equals(result.getString("state")))throw new IOException("发现重复保存记录，请在相册中核对");
                long size=c.getLong(2);int pending=c.getInt(3);
                result.put("state",pending!=0?"pending":size>0?"saved":"invalid");
                result.put("uri",ContentUris.withAppendedId(collection,c.getLong(0)).toString());
                result.put("name",c.getString(1));result.put("bytes",size);
            }
            return result;
        }
    }
    private final Object quickSaveLock32=new Object();
    private String lookupQuick32(String key,boolean gif){synchronized(quickSaveLock32){
        try{return quickRecord32(key,gif).toString();}catch(Exception e){return batchError31(e);}
    }}
    private JSONObject saveQuickFile32(String key,boolean gif,InputStream input,long expected)throws Exception{synchronized(quickSaveLock32){
        if(expected<=0||expected>MAX_GIF)throw new IOException("媒体长度无效");
        JSONObject prior=quickRecord32(key,gif);
        String state=prior.getString("state");
        if("saved".equals(state))return prior.put("skipped",true);
        if("invalid".equals(state))throw new IOException("相册已有异常文件，请手动核对，不自动覆盖");
        Uri uri;
        if("pending".equals(state))uri=Uri.parse(prior.getString("uri"));
        else{
            ContentValues values=new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,quickName32(key,gif));
            values.put(MediaStore.MediaColumns.MIME_TYPE,gif?"image/gif":"video/mp4");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,quickPath32(gif));
            values.put(MediaStore.MediaColumns.IS_PENDING,1);
            uri=getContentResolver().insert(quickCollection32(gif),values);
            if(uri==null)throw new IOException("无法创建相册文件");
        }
        try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"rwt")){
            if(fd==null)throw new IOException("无法打开相册文件");
            try(FileOutputStream out=new FileOutputStream(fd.getFileDescriptor())){
                long n=copyLimited(input,out,MAX_GIF);out.flush();out.getFD().sync();
                if(n!=expected)throw new IOException("相册写入长度不一致");
            }
        }
        ContentValues finish=new ContentValues();finish.put(MediaStore.MediaColumns.IS_PENDING,0);
        if(getContentResolver().update(uri,finish,null,null)!=1)throw new IOException("相册提交失败，可重试");
        JSONObject verified=quickRecord32(key,gif);
        if(!"saved".equals(verified.optString("state"))||verified.optLong("bytes")!=expected)throw new IOException("相册保存回读校验失败");
        return verified.put("skipped",false);
    }}
    private JSONObject quickTask32(String key)throws Exception{
        JSONObject task=new JSONObject(taskPrefs().getString(key,"{}"));
        if(task.optBoolean("apk")||task.optString("file").isEmpty())throw new IOException("无效媒体任务");
        JSONObject snapshot=taskSnapshot31(key,task.toString());
        if(snapshot.optInt("status")!=8)throw new IOException("下载尚未完成");
        return snapshot;
    }
    private void quickReply32(String token,JSONObject result){js("window.quickReply32("+JSONObject.quote(token)+","+JSONObject.quote(result.toString())+")");}
    private void quickFail32(String token,Exception e){
        try{quickReply32(token,new JSONObject().put("state","error").put("error",String.valueOf(e.getMessage())));}catch(Exception ignored){}
    }
    private void openQuickMedia32(String token,String taskId){
        File f=null;
        try{
            JSONObject task=quickTask32(taskId);
            Uri uri=downloadManager().getUriForDownloadedFile(Long.parseLong(taskId));
            if(uri==null)throw new IOException("原媒体已丢失");
            String mid=UUID.randomUUID().toString();f=new File(getCacheDir(),"media-"+mid);
            try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){copyLimited(in,out,MAX_MEDIA);}
            boolean gif=task.optString("file").endsWith(".gif");
            try(InputStream in=new FileInputStream(f)){byte[] hdr=new byte[6];int n=in.read(hdr);if(n==6&&new String(hdr,java.nio.charset.StandardCharsets.US_ASCII).startsWith("GIF8"))gif=true;}
            String mime=gif?"image/gif":"video/mp4";media.put(mid,f);mediaTypes.put(mid,mime);
            quickReply32(token,new JSONObject().put("state","ok").put("mediaId",mid).put("mime",mime));
        }catch(Exception e){if(f!=null)f.delete();quickFail32(token,e);}
    }
    private void saveQuickOutput32(String token,String key,String id){
        try{
            File f=outputs.get(id);if(f==null||!f.isFile())throw new IOException("转换结果不存在");
            try(InputStream in=new FileInputStream(f)){quickReply32(token,saveQuickFile32(key,true,in,f.length()));}
        }catch(Exception e){quickFail32(token,e);}
    }
    private void saveQuickRaw32(String token,String key,String taskId){
        try{
            JSONObject t=quickTask32(taskId);Uri u=downloadManager().getUriForDownloadedFile(Long.parseLong(taskId));
            if(u==null)throw new IOException("原媒体已丢失");
            boolean gif=t.optString("file").endsWith(".gif");
            try(InputStream in=getContentResolver().openInputStream(u)){
                if(in==null)throw new IOException("原媒体不可读");
                java.io.BufferedInputStream buffered=new java.io.BufferedInputStream(in);buffered.mark(8);
                byte[] hdr=new byte[6];int n=buffered.read(hdr);buffered.reset();
                if(n==6&&new String(hdr,java.nio.charset.StandardCharsets.US_ASCII).startsWith("GIF8"))gif=true;
                quickReply32(token,saveQuickFile32(key,gif,buffered,t.optLong("bytes")));
            }
        }catch(Exception e){quickFail32(token,e);}
    }
    private String thumbnail32(String raw){
        if(Build.VERSION.SDK_INT<29)return "";
        try{
            Uri u=Uri.parse(raw);if(!"content".equals(u.getScheme())||!"media".equals(u.getAuthority()))return "";
            android.graphics.Bitmap b=getContentResolver().loadThumbnail(u,new android.util.Size(96,96),null);
            if(b==null)return "";
            ByteArrayOutputStream out=new ByteArrayOutputStream();b.compress(android.graphics.Bitmap.CompressFormat.JPEG,70,out);b.recycle();
            return "data:image/jpeg;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
        }catch(Exception e){return "";}
    }

    // Bounded, optional manifest index. The batch itself remains in AtomicFile.
    private synchronized String readQuickManifest32(String id){
        if(id==null||!id.matches("[0-9]{1,30}"))return "";
        return getSharedPreferences("quick-manifest-v32",MODE_PRIVATE).getString(id,"");
    }
    private synchronized boolean saveQuickManifest32(String id,String raw){
        try{
            if(id==null||!id.matches("[0-9]{1,30}")||raw==null||raw.length()>65536)return false;
            org.json.JSONArray a=new org.json.JSONArray(raw);
            if(a.length()==0||a.length()>100)return false;
            SharedPreferences p=getSharedPreferences("quick-manifest-v32",MODE_PRIVATE);
            SharedPreferences.Editor edit=p.edit().putString(id,raw);
            Map<String,?> all=p.getAll();
            // Cap stored manifests; eviction affects only future parsing, never saved files.
            int count=all.size()+(all.containsKey(id)?0:1);
            if(count>80)for(String k:new TreeSet<>(all.keySet())){if(!k.equals(id)){edit.remove(k);if(--count<=80)break;}}
            return edit.commit();
        }catch(Exception e){return false;}
    }

    private String cleanName(String n){String s=n==null?"animation":n.replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|]","_");if(s.length()>100)s=s.substring(0,100);if(!s.toLowerCase(Locale.ROOT).endsWith(".gif"))s+=".gif";return s;}
    private void saveFile(File f,String name){if(Build.VERSION.SDK_INT>=29){pool.execute(()->{Uri u=null;try{ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/gif");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/X GIF");v.put(MediaStore.Images.Media.IS_PENDING,1);u=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("无法创建相册文件");try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(u)){if(out==null)throw new IOException("无法打开文件");copyLimited(in,out,MAX_GIF);}ContentValues end=new ContentValues();end.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(u,end,null,null);saveResult("已保存到相册 Pictures/X GIF / "+name); js("window.historySaved("+JSONObject.quote(name)+","+f.length()+","+JSONObject.quote(u.toString())+")");}catch(Exception e){if(u!=null)getContentResolver().delete(u,null,null);saveResult("保存失败："+e.getMessage());}});}else{if(pendingSave!=null){toast("已有保存任务");return;}pendingSave=f;pendingSaveName=name;try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/gif").putExtra(Intent.EXTRA_TITLE,name),SAVE_GIF);}catch(Exception e){pendingSave=null;saveResult("无法打开保存窗口");}}}
    private void saveResult(String s){toast(s);js("window.nativeSaveResult("+JSONObject.quote(s)+")");}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==PICK_APK){if(result==RESULT_OK&&data!=null&&data.getData()!=null){Uri u=data.getData();pool.execute(()->installChecked(u));}return;}if(req==PICK_VIDEO){if(chooser!=null){chooser.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new Uri[]{data.getData()}:null);chooser=null;}}else if(req==SAVE_GIF){File f=pendingSave;String n=pendingSaveName;pendingSave=null;if(f!=null&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri u=data.getData();pool.execute(()->{try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(u)){if(out==null)throw new IOException("无法打开文件");copyLimited(in,out,MAX_GIF);saveResult("已保存："+n); js("window.historySaved("+JSONObject.quote(n)+","+f.length()+","+JSONObject.quote(u.toString())+")");}catch(Exception e){saveResult("保存失败："+e.getMessage());}});}else saveResult("已取消保存");}}
    @Override protected void onDestroy(){for(Job j:jobs.values()){j.cancelled=true;}pool.shutdownNow();if(web!=null){web.removeJavascriptInterface("AndroidApp");web.destroy();web=null;}super.onDestroy();}
}
