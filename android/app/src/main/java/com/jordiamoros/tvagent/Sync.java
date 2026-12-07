package com.jordiamoros.tvagent;
import android.app.ActivityManager;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import java.io.*;
import java.util.*;
import org.json.*;
final class Sync {
 private static long prevTotal=-1,prevIdle;
 static boolean run(Context c,SharedPreferences p,String token)throws Exception{
  JSONObject t=telemetry(c);JSONObject reply=Api.post("/sync",new JSONObject().put("telemetry",t).put("applied",p.getInt("applied",0)).put("result",ThemeSync.launcherResult(p.getInt("applied",0),p.getString("applyResult",""))),token);
  JSONObject cfg=reply.optJSONObject("config");int rev=reply.optInt("rev",0);
  if(cfg!=null&&rev>p.getInt("applied",0)){try{ThemeSync.apply(c,cfg,token,rev);if(!p.edit().putInt("applied",rev).putString("applyResult","Archivos actualizados; recarga del launcher pendiente de comprobar").commit())throw new IOException("No se pudo guardar la revisión");return true;}catch(Exception e){p.edit().putString("applyResult","No aplicado: "+e.getMessage()).apply();}}
  return false;
 }
 static boolean acknowledge(SharedPreferences p,String token)throws Exception{
  int rev=p.getInt("applied",0);String result=ThemeSync.launcherResult(rev,p.getString("applyResult",""));
  Api.post("/ack",new JSONObject().put("applied",rev).put("result",result),token);
  return result.startsWith("Launcher recargado r"+rev+" ·");
 }
 private static JSONObject telemetry(Context c)throws Exception{
  ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();c.getSystemService(ActivityManager.class).getMemoryInfo(m);
  StatFs disk=new StatFs(c.getFilesDir().getAbsolutePath());JSONObject t=new JSONObject().put("model",Build.MODEL).put("android",Build.VERSION.RELEASE).put("agent","0.4.8").put("ramTotal",m.totalMem).put("ramFree",m.availMem).put("diskTotal",disk.getTotalBytes()).put("diskFree",disk.getAvailableBytes()).put("cpu",cpu());
  PackageManager pm=c.getPackageManager();JSONArray apps=new JSONArray();List<ApplicationInfo> list=pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS);list.sort(Comparator.comparing(a->a.packageName));Set<String> launch=new HashSet<>();for(ResolveInfo ri:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),PackageManager.MATCH_DISABLED_COMPONENTS))if(ri.activityInfo!=null)launch.add(ri.activityInfo.packageName);
  Map<String,Map<String,JSONObject>> boot=new HashMap<>();
  boolean bootRead=true;
  try{
   for(String action:new String[]{Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_LOCKED_BOOT_COMPLETED}){
    for(ResolveInfo ri:pm.queryBroadcastReceivers(new Intent(action),PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DIRECT_BOOT_AWARE|PackageManager.MATCH_DIRECT_BOOT_UNAWARE)){
     ActivityInfo ai=ri.activityInfo;if(ai==null)continue;
     int setting=pm.getComponentEnabledSetting(new ComponentName(ai.packageName,ai.name));
     boolean enabled=setting==PackageManager.COMPONENT_ENABLED_STATE_ENABLED||(setting==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&ai.enabled);
     Map<String,JSONObject> entries=boot.computeIfAbsent(ai.packageName,k->new LinkedHashMap<>());
     JSONObject existing=entries.get(ai.name);
     if(existing==null){if(entries.size()<20)entries.put(ai.name,new JSONObject().put("name",ai.name).put("enabled",enabled).put("action",action));}
     else existing.put("action",existing.getString("action")+" | "+action);
    }
   }
  }catch(Exception e){bootRead=false;}
  for(ApplicationInfo a:list){if(apps.length()>=600)break;String name;try{name=pm.getApplicationLabel(a).toString();}catch(Exception e){name=a.packageName;}JSONObject item=new JSONObject().put("pkg",a.packageName).put("name",name.substring(0,Math.min(100,name.length()))).put("enabled",a.enabled).put("system",(a.flags&ApplicationInfo.FLAG_SYSTEM)!=0).put("launch",launch.contains(a.packageName));
   if(bootRead){JSONArray receivers=new JSONArray();Map<String,JSONObject> entries=boot.get(a.packageName);if(entries!=null)for(JSONObject receiver:entries.values())receivers.put(receiver);item.put("boot",receivers);}apps.put(item);}
  try{t.put("processMonitor",ProcessMonitor.sample(c));}catch(Exception ignored){}t.put("onlineStatus",ThemeSync.onlineStatus());t.put("onlineClockSupported",ThemeSync.onlineClockSupported());t.put("onlineWallpaperSupported",ThemeSync.onlineWallpaperSupported());Boolean glow=ThemeSync.ambientGlow();if(glow!=null)t.put("ambientGlow",glow);JSONObject layout=ThemeSync.launcherLayout();if(layout!=null)t.put("layout",layout);return t.put("apps",apps);
 }
 private static Object cpu(){try(BufferedReader r=new BufferedReader(new FileReader("/proc/stat"))){String[] s=r.readLine().trim().split("\\s+");long total=0,idle=0;for(int i=1;i<Math.min(s.length,9);i++){long n=Long.parseLong(s[i]);total+=n;if(i==4||i==5)idle+=n;}Object result=prevTotal>=0&&total>prevTotal?Math.max(0,Math.min(100,100.0*(total-prevTotal-idle+prevIdle)/(total-prevTotal))):JSONObject.NULL;prevTotal=total;prevIdle=idle;return result;}catch(Exception e){return JSONObject.NULL;}}
}
