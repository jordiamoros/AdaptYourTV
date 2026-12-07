package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.PowerManager;
import android.os.SystemClock;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.*;
import org.json.JSONArray;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Opt-in online wallpapers. No service, alarm or periodic network job. */
final class CcOnlineWallpaper {
    private static final long MAX_BYTES=2L*1024*1024, RETRY_MS=60_000L;
    // Search Openverse for CC0 photographs. Persist metadata, not image collections.
    private static final String[] TOPICS={"mountain landscape","lake landscape","forest landscape","coast landscape","waterfall landscape","desert landscape","island landscape","aurora landscape","countryside landscape","ocean landscape"};
    private static final int HISTORY_LIMIT=100, QUEUE_LIMIT=120;
    private static final Object CATALOG_LOCK=new Object();
    private static final String UA="AdaptYourTV/0.4.7 (Android TV Openverse wallpaper viewer)";
    private static final long CATALOG_MAX_AGE=86400000L;
    private final SharedPreferences catalog;
    private static final class Photo{
        final String id,sha,url;
        Photo(String id,String sha,String url){this.id=id;this.sha=sha;this.url=url;}
        String key(){return id;}
        JSONObject json()throws Exception{return new JSONObject().put("id",id).put("sha",sha).put("url",url);}
    }
    private final File cache, statusFile;
    private final boolean clock;
    private final SharedPreferences prefs;
    private final PowerManager power;
    private final long interval;
    private final Random random=new Random();
    private volatile long retryAt;
    private volatile int epoch;
    private volatile boolean active;
    private HttpsURLConnection connection;

    static CcOnlineWallpaper create(Context c, boolean wallpaperEnabled) {
        return create(c,wallpaperEnabled,false);
    }
    static CcOnlineWallpaper create(Context c, boolean wallpaperEnabled, boolean clock) {
        File dir=c.getExternalFilesDir(null);
        if(dir==null)return null;
        // Report capability even with the feature disabled; no network access here.
        try { File marker=new File(dir,"cc-online-wallpaper-v1"); if(!marker.exists())marker.createNewFile(); new File(dir,"cc-online-clock-v1").createNewFile(); } catch(IOException ignored){}
        if(!wallpaperEnabled)return null;
        File config=new File(dir,"config.json");
        if(!config.isFile()||config.length()>65536)return null;
        try(BufferedReader r=new BufferedReader(new FileReader(config))){
            StringBuilder b=new StringBuilder();String line;while((line=r.readLine())!=null){if(b.length()+line.length()>65536)return null;b.append(line);}
            JSONObject j=new JSONObject(b.toString());
            if(!j.optBoolean(clock?"cc_clock_online_wallpaper":"cc_online_wallpaper",false))return null;
            return new CcOnlineWallpaper(c,Math.max(1,Math.min(1440,j.optInt(clock?"cc_clock_wallpaper_minutes":"cc_wallpaper_minutes",clock?15:60))),clock);
        }catch(Exception e){return null;}
    }
    private CcOnlineWallpaper(Context c,int minutes,boolean clock){
        this.clock=clock;
        statusFile=new File(c.getExternalFilesDir(null),clock?"cc-clock-status.json":"cc-wallpaper-status.json");
        File dir=new File(c.getCacheDir(),clock?"cc-clock-openverse-wallpaper":"cc-openverse-wallpaper");dir.mkdirs();
        cache=new File(dir,"current.jpg");
        File[] old=dir.listFiles();
        if(old!=null)for(File file:old)if(file.getName().startsWith("next")&&System.currentTimeMillis()-file.lastModified()>120000)file.delete();
        prefs=c.getSharedPreferences(clock?"cc_clock_online_wallpaper":"cc_online_wallpaper",Context.MODE_PRIVATE);
        catalog=c.getSharedPreferences("cc_openverse_catalog_v1",Context.MODE_PRIVATE);
        power=(PowerManager)c.getSystemService(Context.POWER_SERVICE);
        interval=minutes*60_000L;
    }
    synchronized void start(){active=true;epoch++;}
    synchronized void stop(){active=false;epoch++;}
    int epoch(){return epoch;}
    boolean valid(int e){return active&&epoch==e&&power!=null&&power.isInteractive();}
    boolean ready(boolean need){
        if(!valid(epoch))return false;
        if(need&&cache.isFile())return true;
        if(SystemClock.elapsedRealtime()<retryAt||System.currentTimeMillis()<catalog.getLong("blockedUntil",0))return false;
        long last=prefs.getLong("changed",0),now=System.currentTimeMillis();
        return !cache.isFile()||last<=0||last>now||now-last>=interval;
    }
    static final class Candidate{
        final File file;final Photo photo;final boolean downloaded;
        Candidate(File f,Photo p,boolean d){file=f;photo=p;downloaded=d;}
    }
    private static boolean safeUrl(String raw){
        try {
            URL url=new URL(raw);
            if(!"https".equals(url.getProtocol())||url.getPort()!=-1||url.getUserInfo()!=null||url.getRef()!=null||url.getQuery()!=null||raw.length()>2048)return false;
            String h=url.getHost(),p=url.getPath();
            return ("cdn.stocksnap.io".equals(h)&&p.matches("/img-thumbs/960w/[A-Za-z0-9]+\\.jpg"))
                ||("live.staticflickr.com".equals(h)&&p.matches("/[0-9]+/[0-9]+_[a-fA-F0-9]+(?:_[bcz])?\\.jpg"));
        }catch(Exception e){return false;}
    }
    private static String mediaUrl(String raw,String source){
        if(raw.startsWith("//"))raw="https:"+raw;
        if(!safeUrl(raw))return "";
        if("stocksnap".equals(source)&&raw.startsWith("https://cdn.stocksnap.io/"))return raw;
        if("flickr".equals(source)&&raw.startsWith("https://live.staticflickr.com/"))return raw;
        return "";
    }
    private static String digest(String value)throws Exception{
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();
    }
    private static String mediaKey(String url){
        // Flickr's size variants represent the same original; StockSnap's path contains its stable photo ID.
        return url.replaceFirst("_[bcz]\\.jpg$",".jpg");
    }
    private static boolean unwanted(JSONObject item){
        StringBuilder words=new StringBuilder(item.optString("title",""));
        JSONArray tags=item.optJSONArray("tags");
        if(tags!=null)for(int i=0;i<Math.min(tags.length(),100);i++){JSONObject t=tags.optJSONObject(i);if(t!=null)words.append(' ').append(t.optString("name",""));}
        return java.util.regex.Pattern.compile("\\b(illustrations?|drawings?|paintings?|cartoons?|vectors?|clip[ -]?art|renders?|cgi|ai[ -]?generated|artificial intelligence|digital art|3d art|anime|sketch(?:es)?)\\b",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(words).find();
    }
    private static JSONArray array(String raw){try{return new JSONArray(raw);}catch(Exception e){return new JSONArray();}}
    private static Photo photo(JSONObject o){
        if(o==null)return null;
        String id=o.optString("id"),sha=o.optString("sha"),url=o.optString("url");
        if(url.startsWith("//"))url="https:"+url;
        return id.matches("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}")&&sha.matches("[a-f0-9]{64}")&&safeUrl(url)?new Photo(id,sha,url):null;
    }
    private boolean recent(Photo p){
        JSONArray a=array(catalog.getString("recent","[]"));
        for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&(p.id.equals(o.optString("id"))||p.sha.equals(o.optString("sha"))))return true;}
        return false;
    }
    private void remember(Photo p){
        synchronized(CATALOG_LOCK){
            JSONArray old=array(catalog.getString("recent","[]")),next=new JSONArray();
            for(int i=Math.max(0,old.length()-(HISTORY_LIMIT-1));i<old.length();i++){
                JSONObject o=old.optJSONObject(i);if(o!=null&&!p.id.equals(o.optString("id"))&&!p.sha.equals(o.optString("sha")))next.put(o);
            }
            try{next.put(new JSONObject().put("id",p.id).put("sha",p.sha));catalog.edit().putString("recent",next.toString()).apply();}catch(Exception ignored){}
        }
    }
    private Photo take(){
        synchronized(CATALOG_LOCK){
            if(System.currentTimeMillis()-catalog.getLong("queueAt",0)>CATALOG_MAX_AGE){catalog.edit().remove("queue").apply();return null;}
            JSONArray old=array(catalog.getString("queue","[]"));ArrayList<Photo> choices=new ArrayList<>();Set<String> ids=new HashSet<>(),hashes=new HashSet<>();
            for(int i=0;i<Math.min(QUEUE_LIMIT,old.length());i++){Photo p=photo(old.optJSONObject(i));if(p!=null&&!recent(p)&&ids.add(p.key())&&hashes.add(p.sha))choices.add(p);}
            if(choices.isEmpty())return null;
            Photo result=choices.remove(random.nextInt(choices.size()));
            JSONArray left=new JSONArray();for(Photo p:choices)try{left.put(p.json());}catch(Exception ignored){}
            catalog.edit().putString("queue",left.toString()).apply();
            return result;
        }
    }
    private void cooldown(HttpsURLConnection conn,int code){
        if(code!=429&&code!=503)return;
        long seconds=300;
        String raw=conn.getHeaderField("Retry-After");
        if(raw!=null)try{seconds=Math.max(300,Math.min(86400,Long.parseLong(raw.trim())));}catch(Exception ignored){
            try{java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z",Locale.US);long millis=fmt.parse(raw).getTime()-System.currentTimeMillis();seconds=Math.max(300,Math.min(86400,(millis+999)/1000));}catch(Exception ignored2){}
        }
        synchronized(CATALOG_LOCK){long until=System.currentTimeMillis()+seconds*1000;catalog.edit().putLong("blockedUntil",Math.max(until,catalog.getLong("blockedUntil",0))).apply();}
    }
    private int refill(int epoch)throws Exception{
        if(!valid(epoch))return 0;
        int topic=Math.floorMod(catalog.getInt("topic",random.nextInt(TOPICS.length)),TOPICS.length);
        int page=Math.max(1,Math.min(10,catalog.getInt("page_"+topic,1)));
        String uri="https://api.openverse.org/v1/images/?q="+Uri.encode(TOPICS[topic])
            +"&source=stocksnap%2Cflickr&license=cc0&category=photograph&aspect_ratio=wide&mature=false&page_size=20&page="+page;
        HttpsURLConnection conn=(HttpsURLConnection)new URL(uri).openConnection();
        try{
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(6000);conn.setReadTimeout(6000);conn.setRequestProperty("User-Agent",UA);conn.setRequestProperty("Accept","application/json");
            synchronized(this){if(!valid(epoch))throw new IOException("Cancelled");connection=conn;}
            int code=conn.getResponseCode();if(code!=200){cooldown(conn,code);throw new IOException("HTTP "+code);}
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            long deadline=SystemClock.elapsedRealtime()+20000;
            try(InputStream in=conn.getInputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(!valid(epoch)||SystemClock.elapsedRealtime()>deadline||data.size()+n>1024*1024)throw new IOException("Catalog too large or cancelled");data.write(b,0,n);}}
            JSONObject doc=new JSONObject(data.toString("UTF-8"));
            if(doc.has("error")||!doc.has("results"))throw new IOException("Catalog unavailable");
            JSONArray pages=doc.optJSONArray("results");
            JSONArray result=new JSONArray();Set<String> ids=new HashSet<>(),hashes=new HashSet<>();
            int missing=0,licenseRejected=0,dimensionsRejected=0,formatRejected=0,urlRejected=0,seenRejected=0;
            int total=pages==null?0:Math.min(20,pages.length());
            for(int i=0;i<total;i++){
                JSONObject item=pages.optJSONObject(i);if(item==null){missing++;continue;}
                String source=item.optString("source"),provider=item.optString("provider");
                if(!("stocksnap".equals(source)||"flickr".equals(source))||!source.equals(provider)){urlRejected++;continue;}
                if(!"cc0".equals(item.optString("license"))||!"1.0".equals(item.optString("license_version"))){licenseRejected++;continue;}
                if(!"photograph".equals(item.optString("category"))||item.optBoolean("mature",false)||unwanted(item)){formatRejected++;continue;}
                int width=item.optInt("width",0),height=item.optInt("height",0);
                if(width>0&&height>0&&(width<640||height<360||width<height||width>height*3L)){dimensionsRejected++;continue;}
                String media=mediaUrl(item.optString("url"),source);
                if(media.isEmpty()){urlRejected++;continue;}
                Photo p=photo(new JSONObject().put("id",item.optString("id")).put("sha",digest(mediaKey(media))).put("url",media));
                if(p==null){urlRejected++;continue;}
                if(recent(p)||!ids.add(p.key())||!hashes.add(p.sha)){seenRejected++;continue;}
                result.put(p.json());
            }
            int next=page<Math.min(10,doc.optInt("page_count",0))?page+1:1;
            synchronized(CATALOG_LOCK){
                if(!valid(epoch))return 0;
                catalog.edit().putInt("topic",(topic+1)%TOPICS.length).putInt("page_"+topic,next).putLong("queueAt",System.currentTimeMillis()).putString("queue",result.toString()).apply();
            }
            if(result.length()==0)throw new IOException("No eligible new photo [total="+total+",missing="+missing+",license="+licenseRejected+",size="+dimensionsRejected+",format="+formatRejected+",url="+urlRejected+",seen="+seenRejected+"]");
            return result.length();
        }finally{synchronized(this){if(connection==conn)connection=null;}conn.disconnect();}
    }
    Candidate load(boolean need,int e){
        if(!valid(e))return null;
        if(need&&cache.isFile())return new Candidate(cache,null,false);
        if(!ready(false))return null;
        HttpsURLConnection conn=null;
        File temp=null;
        Photo selected=null;
        String stage="catalog";
        try{
            selected=take();
            if(selected==null){refill(e);selected=take();}
            if(selected==null)throw new IOException("No eligible new photo");
            stage="image";
            if(!valid(e))return null;
            temp=File.createTempFile("next-",".jpg",cache.getParentFile());
            URL url=new URL(selected.url);
            conn=(HttpsURLConnection)url.openConnection();
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(6000);conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent",UA);
            conn.setRequestProperty("Accept","image/jpeg");
            synchronized(this){if(!valid(e))throw new IOException("Cancelled");connection=conn;}
            int http=conn.getResponseCode();if(http!=200){cooldown(conn,http);throw new IOException("HTTP "+http);}if(conn.getContentLengthLong()>MAX_BYTES)throw new IOException("Image too large");
            String mime=conn.getContentType();if(mime==null||!mime.toLowerCase(Locale.ROOT).startsWith("image/jpeg"))throw new IOException("Image format");
            long total=0,deadline=SystemClock.elapsedRealtime()+20000;
            try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){
                    total+=n;if(!valid(e)||SystemClock.elapsedRealtime()>deadline||total>MAX_BYTES)throw new IOException("Download cancelled or too large");
                    out.write(b,0,n);
                }
            }
            if(!valid(e)||!safeImage(temp))throw new IOException("Invalid image");
            return new Candidate(temp,selected,true);
        }catch(Exception ex){
            if(temp!=null)temp.delete();if(valid(e)){retryAt=SystemClock.elapsedRealtime()+RETRY_MS;String message=ex.getMessage()==null?"":ex.getMessage();
                String reason=message.matches("HTTP [0-9]{3}")?message:message.matches("No eligible new photo(?: \\[total=[0-9]{1,2},missing=[0-9]{1,2},license=[0-9]{1,2},size=[0-9]{1,2},format=[0-9]{1,2},url=[0-9]{1,2},seen=[0-9]{1,2}\\])?")?message:ex instanceof java.net.SocketTimeoutException?"Timeout":ex instanceof java.net.UnknownHostException?"DNS":ex instanceof javax.net.ssl.SSLException?"TLS":message.equals("Catalog unavailable")?"API error":message.equals("Catalog too large or cancelled")?"Response limit":message.equals("Image too large")?"Size limit":message.equals("Image format")||message.equals("Invalid image")?"Invalid image":"Request failed";
                status("error",(stage.equals("catalog")?"Catalog: ":"Image: ")+reason);}return null;
        }finally{
            synchronized(this){if(connection==conn)connection=null;}
            if(conn!=null)conn.disconnect();
        }
    }
    static boolean safeImage(File file){
        if(!file.isFile()||file.length()==0||file.length()>MAX_BYTES)return false;
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),o);
        return "image/jpeg".equals(o.outMimeType)&&o.outWidth>=640&&o.outHeight>=360&&o.outWidth<=1280&&o.outHeight<=1280&&o.outWidth>=o.outHeight;
    }
    boolean accept(Candidate c,int e){
        if(!valid(e)){discard(c);return false;}
        if(!c.downloaded)return true;
        if(!c.file.renameTo(cache)){discard(c);retryAt=SystemClock.elapsedRealtime()+RETRY_MS;return false;}
        remember(c.photo);prefs.edit().putLong("changed",System.currentTimeMillis()).remove("index").apply();
        retryAt=0;status("downloaded","Openverse #"+c.photo.id);return true;
    }
    void discard(Candidate c){if(c!=null&&c.downloaded)c.file.delete();}
    void failed(Candidate c){
        if(c!=null)c.file.delete();
        retryAt=SystemClock.elapsedRealtime()+RETRY_MS;
        status("error","Image decode failed");
    }
    private synchronized void status(String state,String detail){
        try {
            // Fixed diagnostic vocabulary; do not write arbitrary URLs or network identifiers.
            if("error".equals(state)&&!detail.matches("(Catalog|Image): (HTTP [0-9]{3}|No eligible new photo(?: \\[total=[0-9]{1,2},missing=[0-9]{1,2},license=[0-9]{1,2},size=[0-9]{1,2},format=[0-9]{1,2},url=[0-9]{1,2},seen=[0-9]{1,2}\\])?|Timeout|DNS|TLS|API error|Response limit|Size limit|Invalid image|Request failed)")&&!detail.equals("Image decode failed")) detail="Download or decode failed";
            JSONObject j=new JSONObject().put("at",System.currentTimeMillis()).put("state",state).put("detail",detail).put("minutes",interval/60000);
            File tmp=File.createTempFile("cc-status-",".tmp",statusFile.getParentFile());
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            if(!tmp.renameTo(statusFile))tmp.delete();
        }catch(Exception ignored){}
    }
}
