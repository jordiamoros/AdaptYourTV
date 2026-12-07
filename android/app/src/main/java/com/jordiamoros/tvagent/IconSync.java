package com.jordiamoros.tvagent;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.util.*;
import org.json.*;

final class IconSync {
 // Isolated from launcher settings and their real-time executor.
 static boolean run(Context c,String token)throws Exception{
  JSONObject reply=Api.post("/app-icons/index",new JSONObject(),token);
  Map<String,String> stamps=new HashMap<>();
  JSONArray existing=reply.optJSONArray("icons");
  if(existing!=null)for(int i=0;i<existing.length();i++){JSONObject x=existing.getJSONObject(i);stamps.put(x.getString("pkg"),x.getString("stamp"));}
  PackageManager pm=c.getPackageManager();
  List<PackageInfo> packages=pm.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS);
  Set<String> launch=new HashSet<>();
  for(ResolveInfo ri:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),PackageManager.MATCH_DISABLED_COMPONENTS))if(ri.activityInfo!=null)launch.add(ri.activityInfo.packageName);
  packages.sort(Comparator.comparing((PackageInfo p)->!launch.contains(p.packageName)).thenComparing(p->p.packageName));
  JSONArray batch=new JSONArray();
  int examined=0;
  for(PackageInfo p:packages){
   if(Thread.currentThread().isInterrupted())return false;
   if(p.applicationInfo==null||!p.packageName.matches("[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+")||p.packageName.length()>160)continue;
   if(++examined>600)break;
   String stamp=p.lastUpdateTime+":"+Integer.toUnsignedString(p.applicationInfo.icon);
   if(stamp.equals(stamps.get(p.packageName)))continue;
   try{
    Drawable icon=pm.getApplicationIcon(p.applicationInfo);
    Bitmap bitmap=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
    try{
     Canvas canvas=new Canvas(bitmap);int iw=Math.max(1,icon.getIntrinsicWidth()),ih=Math.max(1,icon.getIntrinsicHeight());
     float scale=96f/Math.max(iw,ih);int width=Math.max(1,Math.round(iw*scale)),height=Math.max(1,Math.round(ih*scale));
     icon.setBounds((96-width)/2,(96-height)/2,(96-width)/2+width,(96-height)/2+height);icon.draw(canvas);
     ByteArrayOutputStream bytes=new ByteArrayOutputStream();
     if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,bytes))continue;
     String data=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
     if(data.length()<=52000)batch.put(new JSONObject().put("pkg",p.packageName).put("stamp",stamp).put("data",data));
    }finally{bitmap.recycle();}
   }catch(Exception ignored){}
   if(batch.length()>=8)break;
  }
  if(batch.length()>0)Api.post("/app-icons",new JSONObject().put("icons",batch),token);
  return batch.length()>=8;
 }
}
