package com.jordiamoros.tvagent;
import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.*;
public final class ConnectionService extends Service {
 static final String PREF="agent";
 private static final String TAG="AdaptYourTV";
 private ScheduledExecutorService executor,iconExecutor;
 private final AtomicBoolean pending=new AtomicBoolean();
 private final Object socketLock=new Object();
 private volatile boolean stopped,live;
 private OkHttpClient client;
 private WebSocket socket;
 private boolean reconnectScheduled,started;
 private int backoff=2;
 @Override public void onCreate(){
  super.onCreate();
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("connection","Conexión TV",NotificationManager.IMPORTANCE_LOW));
  Notification n=new Notification.Builder(this,"connection").setContentTitle("AdaptYourTV").setContentText("Conexión segura activa").setSmallIcon(R.drawable.ic_tv_notification).setOngoing(true).build();
  startForeground(23,n);
  executor=Executors.newSingleThreadScheduledExecutor();iconExecutor=Executors.newSingleThreadScheduledExecutor();
  client=new OkHttpClient.Builder().connectTimeout(10,TimeUnit.SECONDS).readTimeout(0,TimeUnit.MILLISECONDS).pingInterval(30,TimeUnit.SECONDS).retryOnConnectionFailure(true).build();
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(!started){started=true;executor.scheduleWithFixedDelay(this::heartbeat,0,60,TimeUnit.SECONDS);schedule(this::connect,0);scheduleIcons(8);}
  return START_STICKY;
 }
 private void scheduleIcons(long delay){
  if(stopped||iconExecutor==null)return;
  try{iconExecutor.schedule(()->{
   if(stopped)return;String token=prefs().getString("token","");if(token.isEmpty())return;
   long next=300;
   try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);if(IconSync.run(this,token))next=12;}
   catch(Exception e){Log.w(TAG,"Sincronización de iconos pendiente: "+e.getClass().getSimpleName());next=60;}
   scheduleIcons(next);
  },delay,TimeUnit.SECONDS);}catch(RejectedExecutionException ignored){}
 }
 private SharedPreferences prefs(){return getSharedPreferences(PREF,MODE_PRIVATE);}
 private void schedule(Runnable r,long seconds){if(stopped||executor==null)return;try{executor.schedule(r,seconds,TimeUnit.SECONDS);}catch(RejectedExecutionException ignored){}}
 private void wake(){if(!pending.compareAndSet(false,true))return;schedule(()->{pending.set(false);heartbeat();},0);}
 private void connect(){
  synchronized(socketLock){
   if(stopped||socket!=null)return;
   String token=prefs().getString("token","");if(token.isEmpty()){stopSelf();return;}
   Request request=new Request.Builder().url(Api.BASE.replaceFirst("^https:","wss:")+"/events").header("Authorization","Bearer "+token).build();
   socket=client.newWebSocket(request,new WebSocketListener(){
    @Override public void onOpen(WebSocket ws,Response response){synchronized(socketLock){if(stopped||socket!=ws){ws.cancel();return;}live=true;backoff=2;}Log.i(TAG,"WebSocket conectado");}
    @Override public void onMessage(WebSocket ws,String text){synchronized(socketLock){if(stopped||socket!=ws)return;}if("sync".equals(text))wake();}
    @Override public void onClosing(WebSocket ws,int code,String reason){ws.close(code,null);}
    @Override public void onClosed(WebSocket ws,int code,String reason){lost(ws);if(code==1008)wake();}
    @Override public void onFailure(WebSocket ws,Throwable t,Response response){Log.w(TAG,"WebSocket desconectado");lost(ws);if(response!=null&&response.code()==401)wake();}
   });
  }
 }
 private void lost(WebSocket ws){
  synchronized(socketLock){
   if(stopped||socket!=ws)return;socket=null;live=false;
   if(reconnectScheduled)return;reconnectScheduled=true;int delay=backoff;backoff=Math.min(60,backoff*2);
   schedule(()->{synchronized(socketLock){reconnectScheduled=false;}connect();},delay);
  }
 }
 private void heartbeat(){
  if(stopped)return;SharedPreferences p=prefs();String token=p.getString("token","");
  if(token.isEmpty()){stopSelf();return;}
  try{
   boolean changed=Sync.run(this,p,token);
   if(token.equals(p.getString("token",""))){
    p.edit().putLong("lastOk",System.currentTimeMillis()).putString("status",live?"Conectado · tiempo real":"Conectado · sincronización de respaldo").apply();
    if(changed){int rev=p.getInt("applied",0);schedule(()->ack(rev,token,0),4);}
   }
  }catch(Api.HttpError e){
   if(token.equals(p.getString("token",""))){if(e.code==401){p.edit().clear().apply();stopSelf();}else p.edit().putString("status","Error "+e.code).apply();}
  }catch(Exception e){if(token.equals(p.getString("token","")))p.edit().putString("status","Sin conexión; reintentando").apply();Log.w(TAG,"Fallo de sincronización: "+e.getClass().getSimpleName());}
 }
 private void ack(int rev,String token,int attempt){
  SharedPreferences p=prefs();if(stopped||rev!=p.getInt("applied",0)||!token.equals(p.getString("token","")))return;
  try{if(Sync.acknowledge(p,token))return;}catch(Exception e){Log.w(TAG,"Confirmación pendiente");}
  if(attempt<2)schedule(()->ack(rev,token,attempt+1),4);
 }
 @Override public void onDestroy(){
  stopped=true;synchronized(socketLock){if(socket!=null){socket.cancel();socket=null;}live=false;}
  if(executor!=null)executor.shutdownNow();if(iconExecutor!=null)iconExecutor.shutdownNow();
  if(client!=null){client.dispatcher().cancelAll();client.dispatcher().executorService().shutdown();client.connectionPool().evictAll();}
  super.onDestroy();
 }
 @Override public IBinder onBind(Intent intent){return null;}
}
