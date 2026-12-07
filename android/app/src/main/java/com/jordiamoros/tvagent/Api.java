package com.jordiamoros.tvagent;
import java.net.URL;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
final class Api {
 static final String BASE=BuildConfig.CONTROL_BASE_URL;
 static String randomToken(){byte[] b=new byte[32];new SecureRandom().nextBytes(b);StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return s.toString();}
 static final class HttpError extends IOException {final int code;HttpError(int c){super("HTTP "+c);code=c;}}
 static JSONObject post(String path,JSONObject body,String token)throws Exception{
  HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection();
  try{
   c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");c.setDoOutput(true);
   c.setRequestProperty("Content-Type","application/json");if(token!=null)c.setRequestProperty("Authorization","Bearer "+token);
   byte[] data=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(data.length);
   try(OutputStream o=c.getOutputStream()){o.write(data);}
   int status=c.getResponseCode();if(status!=200)throw new HttpError(status);
   ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[1024];int n;while((n=in.read(b))!=-1){if(out.size()+n>650000)throw new IOException("Respuesta demasiado grande");out.write(b,0,n);}}
   JSONObject j=new JSONObject(out.toString("UTF-8"));if(!j.optBoolean("ok"))throw new IOException("Respuesta no válida");return j;
  }finally{c.disconnect();}
 }
}
