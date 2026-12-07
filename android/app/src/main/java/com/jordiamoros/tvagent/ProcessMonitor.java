package com.jordiamoros.tvagent;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Debug;
import android.os.Process;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Read-only, best effort Android 9 process sample. Missing data is never a measured zero. */
final class ProcessMonitor {
 private static final long INTERVAL=45000;
 private static final int LIMIT=120;
 private static JSONObject cached;
 private static long lastElapsed=-1;
 private static Map<Integer,CpuSample> previous=new HashMap<>();
 private static final class CpuSample {
  final long start,ticks;
  CpuSample(long start,long ticks){this.start=start;this.ticks=ticks;}
 }

 static synchronized JSONObject sample(Context c)throws Exception {
  long now=SystemClock.elapsedRealtime();
  if(cached!=null&&now-lastElapsed<INTERVAL)return cached;
  long elapsed=lastElapsed<0?0:now-lastElapsed;
  ActivityManager am=c.getSystemService(ActivityManager.class);
  List<ActivityManager.RunningAppProcessInfo> reported=null;
  try{reported=am.getRunningAppProcesses();}catch(RuntimeException ignored){}
  List<ActivityManager.RunningAppProcessInfo> processes=new ArrayList<>();
  Set<Integer> seen=new HashSet<>();
  if(reported!=null)for(ActivityManager.RunningAppProcessInfo p:reported){
   if(p!=null&&p.pid>0&&seen.add(p.pid))processes.add(p);
  }
  if(seen.add(Process.myPid())){
   ActivityManager.RunningAppProcessInfo own=new ActivityManager.RunningAppProcessInfo();
   ActivityManager.getMyMemoryState(own);own.pid=Process.myPid();own.uid=Process.myUid();own.processName=c.getPackageName();own.pkgList=new String[]{c.getPackageName()};
   processes.add(own);
  }
  processes.sort(Comparator.comparingInt((ActivityManager.RunningAppProcessInfo p)->p.uid==Process.myUid()?0:1).thenComparingInt(p->p.importance).thenComparingInt(p->p.pid));
  int discovered=processes.size();
  if(processes.size()>LIMIT)processes=new ArrayList<>(processes.subList(0,LIMIT));
  Map<Integer,Long> ram=new HashMap<>();
  // Limit each Binder transaction; on newer Android versions foreign UID memory may be withheld.
  for(int off=0;off<processes.size();off+=16){
   int[] pids=new int[Math.min(16,processes.size()-off)];
   for(int i=0;i<pids.length;i++)pids[i]=processes.get(off+i).pid;
   try{
    Debug.MemoryInfo[] mem=am.getProcessMemoryInfo(pids);
    if(mem!=null)for(int i=0;i<Math.min(pids.length,mem.length);i++){
     if(mem[i]!=null&&mem[i].getTotalPss()>0)ram.put(pids[i],1024L*mem[i].getTotalPss());
    }
   }catch(RuntimeException ignored){}
  }
  if(!ram.containsKey(Process.myPid()))try{long pss=Debug.getPss();if(pss>0)ram.put(Process.myPid(),pss*1024L);}catch(RuntimeException ignored){}
  long hz=0;try{hz=Os.sysconf(OsConstants._SC_CLK_TCK);}catch(Exception ignored){}
  Map<Integer,CpuSample> next=new HashMap<>();
  JSONArray rows=new JSONArray();
  boolean other=false;
  for(ActivityManager.RunningAppProcessInfo p:processes){
   boolean own=p.uid==Process.myUid();if(!own)other=true;
   String name=p.processName==null?String.valueOf(p.pid):p.processName;
   if(name.length()>160)name=name.substring(0,160);
   JSONArray packages=new JSONArray();
   if(p.pkgList!=null)for(String pkg:p.pkgList){
    if(packages.length()>=12)break;
    if(pkg!=null&&pkg.length()<=160&&pkg.matches("[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+"))packages.put(pkg);
   }
   if(own&&packages.length()==0)packages.put(c.getPackageName());
   Object cpu=JSONObject.NULL;
   CpuSample cur=stat(p.pid);
   if(cur!=null){
    next.put(p.pid,cur);CpuSample old=previous.get(p.pid);
    if(old!=null&&old.start==cur.start&&cur.ticks>=old.ticks&&elapsed>=1000&&elapsed<=900000&&hz>0){
     double load=100000.0*(cur.ticks-old.ticks)/(hz*elapsed);
     if(Double.isFinite(load)&&load>=0&&load<=Runtime.getRuntime().availableProcessors()*100.0+5)cpu=load;
    }
   }
   Long bytes=ram.get(p.pid);
   rows.put(new JSONObject().put("pid",p.pid).put("name",name).put("packages",packages).put("own",own).put("importance",p.importance).put("pss",bytes==null?JSONObject.NULL:bytes).put("cpu",cpu));
  }
  previous=next;lastElapsed=now;
  cached=new JSONObject().put("at",System.currentTimeMillis()).put("scope",other?"partial":"own-only").put("discovered",discovered).put("rows",rows);
  return cached;
 }
 private static CpuSample stat(int pid){
  try(BufferedReader r=new BufferedReader(new FileReader("/proc/"+pid+"/stat"))){
   String line=r.readLine();if(line==null)return null;
   // comm may contain spaces and parentheses: parse after its final closing parenthesis.
   int end=line.lastIndexOf(')');if(end<0||end+2>=line.length())return null;
   String[] fields=line.substring(end+2).trim().split("\\s+");
   if(fields.length<20)return null;
   long ticks=Long.parseLong(fields[11])+Long.parseLong(fields[12]),start=Long.parseLong(fields[19]);
   return new CpuSample(start,ticks);
  }catch(Exception e){return null;}
 }
}
