package com.jordiamoros.tvagent;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;
final class ThemeSync {
 private static final String PKG="com.gathin.tvhome";
 static void apply(Context c,JSONObject cfg,String token,int rev)throws Exception{
  if(Build.VERSION.SDK_INT!=28||c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED)throw new IOException("Se requiere permiso de almacenamiento Android 9");
  File dir=new File(Environment.getExternalStorageDirectory(),"Android/data/"+PKG+"/files");if(!dir.isDirectory()||!dir.canWrite())throw new IOException("Carpeta del launcher no accesible");
  File backup=new File(c.getFilesDir(),"theme-original");if(!backup.isDirectory()&&!backup.mkdirs())throw new IOException("No se pudo crear copia");
  File config=new File(dir,"config.json"),wall=new File(dir,"wallpaper.jpg"),icons=new File(dir,"cc-icons");
  snapshot(config,new File(backup,"config"));snapshot(wall,new File(backup,"wallpaper"));
  if(cfg.optBoolean("reset")){restore(config,new File(backup,"config"));restore(wall,new File(backup,"wallpaper"));clearIcons(icons,Collections.emptySet());}
  else{
   JSONObject merged=new JSONObject();if(config.isFile())merged=new JSONObject(new String(read(config,65536),StandardCharsets.UTF_8));JSONObject theme=cfg.optJSONObject("theme");
   // Restore original values for managed keys absent in the chosen revision.
   JSONObject original=new File(backup,"config").isFile()?new JSONObject(new String(read(new File(backup,"config"),65536),StandardCharsets.UTF_8)):new JSONObject();
   for(String k:new String[]{"columns","background_color","ambient_glow","show_stats","animations","reduced_motion","focus_overshoot","advanced_effects","wallpaper","cc_online_wallpaper","cc_wallpaper_minutes","wallpaper_dim","home_idle_clock_minutes","clock_wallpaper","cc_clock_online_wallpaper","cc_clock_wallpaper_minutes","clock_wallpaper_dim","dock_opacity","uniform_tiles","dock_apps","fill_dock","cc_hidden_apps","cc_grid_order","cc_order_token"}){if(theme!=null&&theme.has(k))merged.put(k,theme.get(k));else if(original.has(k))merged.put(k,original.get(k));else merged.remove(k);}
   String asset=cfg.optString("wallpaper_asset","");byte[] wallpaper=asset.isEmpty()?null:download(asset,token,false);
   JSONObject custom=cfg.optJSONObject("icons");Map<String,byte[]> art=new HashMap<>();if(custom!=null){Iterator<String> it=custom.keys();while(it.hasNext()){String pkg=it.next();if(!pkg.matches("[a-zA-Z0-9_]+(?:\\.[a-zA-Z0-9_]+)+"))throw new IOException("Paquete no válido");art.put(pkg+".png",download(custom.getString(pkg),token,true));}}
   if(wallpaper!=null)write(wall,wallpaper);else restore(wall,new File(backup,"wallpaper"));
   if(!art.isEmpty()&&!icons.isDirectory()&&!icons.mkdirs())throw new IOException("No se pudo crear carpeta de iconos");
   for(Map.Entry<String,byte[]> a:art.entrySet())write(new File(icons,a.getKey()),a.getValue());clearIcons(icons,art.keySet());
   byte[] out=merged.toString().getBytes(StandardCharsets.UTF_8);if(out.length>65536)throw new IOException("Tema demasiado grande");write(config,out);
  }
  write(new File(dir,"cc-revision"),String.valueOf(rev).getBytes(StandardCharsets.UTF_8));
 }
 static JSONObject onlineStatus(){
  JSONObject out=new JSONObject();File dir=new File(Environment.getExternalStorageDirectory(),"Android/data/"+PKG+"/files");
  for(String mode:new String[]{"wallpaper","clock"})try{
    File file=new File(dir,"cc-"+mode+"-status.json");if(!file.isFile())continue;
    out.put(mode,new JSONObject(new String(read(file,4096),StandardCharsets.UTF_8)));
  }catch(Exception ignored){}
  return out;
 }
 static boolean onlineClockSupported(){
  File dir=new File(Environment.getExternalStorageDirectory(),"Android/data/"+PKG+"/files");
  return new File(dir,"cc-online-clock-v1").isFile();
 }
 static boolean onlineWallpaperSupported(){
  File dir=new File(Environment.getExternalStorageDirectory(),"Android/data/"+PKG+"/files");
  return new File(dir,"cc-online-wallpaper-v1").isFile();
 }
 static Boolean ambientGlow(){
  try{
   File dir=new File(Environment.getExternalStorageDirectory(),"Android/data/"+PKG+"/files");
   if(!dir.isDirectory()||!dir.canRead())return null;
   File config=new File(dir,"config.json");
   if(!config.isFile())return true;
   JSONObject j=new JSONObject(new String(read(config,65536),StandardCharsets.UTF_8));
   return j.optBoolean("ambient_glow",true);
  }catch(Exception e){return null;}
 }
 static JSONObject launcherLayout(){
  try{
   File dir=new File(Environment.getExternalStorageDirectory(),"Android/data/"+PKG+"/files");
   File f=new File(dir,"cc-layout.json");if(!f.isFile())return null;
   JSONObject j=new JSONObject(new String(read(f,65536),StandardCharsets.UTF_8));
   return j.optInt("version",0)==1?j:null;
  }catch(Exception e){return null;}
 }
 static String launcherResult(int rev,String fallback){
  if(rev<=0)return fallback;
  File dir=new File(Environment.getExternalStorageDirectory(),"Android/data/"+PKG+"/files");
  try{
   File f=new File(dir,"cc-applied");if(!f.isFile())return fallback;
   JSONObject j=new JSONObject(new String(read(f,4096),StandardCharsets.UTF_8));
   if(j.optInt("revision",-1)!=rev)return fallback;
   return "Launcher recargado r"+rev+" · "+j.optInt("columns",0)+" columnas; presentación visual no verificada";
  }catch(Exception e){return fallback;}
 }
 private static byte[] download(String a,String token,boolean icon)throws Exception{if(!a.matches("[a-f0-9]{64}"))throw new IOException("Imagen inválida");String data=Api.post("/asset",new JSONObject().put("asset",a),token).getString("data");byte[] hash=MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8));StringBuilder h=new StringBuilder();for(byte b:hash)h.append(String.format(Locale.ROOT,"%02x",b&255));if(!a.equals(h.toString()))throw new IOException("Integridad de imagen incorrecta");byte[] bytes=Base64.decode(data,Base64.DEFAULT);if(bytes.length>420000)throw new IOException("Imagen demasiado grande");android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);int limit=icon?256:1280;if(o.outWidth<=0||o.outHeight<=0||o.outWidth>limit||o.outHeight>limit||!(icon?"image/png":"image/jpeg").equals(o.outMimeType))throw new IOException("Formato o dimensiones inválidos");return bytes;}
 private static byte[] read(File f,int max)throws IOException{try(InputStream i=new FileInputStream(f);ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=i.read(b))!=-1){if(o.size()+n>max)throw new IOException("Archivo demasiado grande");o.write(b,0,n);}return o.toByteArray();}}
 private static void write(File f,byte[] b)throws IOException{File tmp=new File(f.getParentFile(),f.getName()+".cc-tmp");try(FileOutputStream o=new FileOutputStream(tmp)){o.write(b);o.getFD().sync();}if(!tmp.renameTo(f)){tmp.delete();throw new IOException("No se pudo escribir "+f.getName());}}
 private static void snapshot(File src,File dst)throws IOException{File absent=new File(dst.getPath()+".absent");if(dst.exists()||absent.exists())return;if(src.isFile())write(dst,read(src,16*1024*1024));else write(absent,new byte[0]);}
 private static void restore(File dst,File src)throws IOException{if(src.isFile())write(dst,read(src,16*1024*1024));else if(dst.exists()&&!dst.delete())throw new IOException("No se pudo restaurar "+dst.getName());}
 private static void clearIcons(File dir,Set<String> keep)throws IOException{File[] files=dir.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&f.getName().endsWith(".png")&&!keep.contains(f.getName())&&!f.delete())throw new IOException("No se pudo quitar icono");}
}
