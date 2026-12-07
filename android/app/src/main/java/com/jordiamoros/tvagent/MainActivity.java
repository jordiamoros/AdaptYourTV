package com.jordiamoros.tvagent;
import android.app.Activity;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONObject;
public final class MainActivity extends Activity {
 private SharedPreferences prefs;private TextView status;private EditText code;private Button pair;private boolean busy,closed;private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable ticker=new Runnable(){public void run(){refresh();handler.postDelayed(this,2000);}};
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences(ConnectionService.PREF,MODE_PRIVATE);
 LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER);root.setPadding(48,24,48,24);root.setBackgroundColor(Color.rgb(15,23,42));
 TextView title=new TextView(this);title.setText("AdaptYourTV Agent · 0.4.8");title.setTextColor(Color.WHITE);title.setTextSize(26);ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_tv_control);int logoSize=(int)(64*getResources().getDisplayMetrics().density);root.addView(logo,new LinearLayout.LayoutParams(logoSize,logoSize));root.addView(title);
 status=new TextView(this);status.setTextColor(Color.WHITE);status.setTextSize(18);status.setGravity(Gravity.CENTER);status.setPadding(0,20,0,20);root.addView(status);
 code=new EditText(this);code.setSingleLine(true);code.setHint("Código de 8 dígitos");code.setTextColor(Color.WHITE);code.setHintTextColor(Color.LTGRAY);code.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);code.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});root.addView(code,new LinearLayout.LayoutParams(600,LinearLayout.LayoutParams.WRAP_CONTENT));
 pair=new Button(this);pair.setText("Vincular televisor");pair.setOnClickListener(v->pair());root.addView(pair);setContentView(root);if(android.os.Build.VERSION.SDK_INT==28&&checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},7);refresh();}
 private boolean linked(){return !prefs.getString("token","").isEmpty();}
 private void startAgent(){startForegroundService(new Intent(this,ConnectionService.class));}
 private void refresh(){if(busy)return;boolean active=linked();code.setVisibility(active?android.view.View.GONE:android.view.View.VISIBLE);pair.setVisibility(active?android.view.View.GONE:android.view.View.VISIBLE);if(active)status.setText("Televisor vinculado\n"+prefs.getString("id","")+"\n"+prefs.getString("status","Conectando..."));else if(!status.getText().toString().startsWith("Error"))status.setText("Introduce el código generado desde el panel web.");}
 private void pair(){if(busy||linked())return;String value=code.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);if(!value.matches("[0-9]{8}")){status.setText("Error: código no válido");return;}busy=true;pair.setEnabled(false);status.setText("Vinculando...");new Thread(()->{
 String error=null;try{String token=Api.randomToken();JSONObject reply=Api.post("/pair",new JSONObject().put("code",value).put("token",token),null);String id=reply.getString("id");if(!prefs.edit().putString("token",token).putString("id",id).putString("status","Conectando...").commit())throw new java.io.IOException("No se pudo guardar la vinculación");}catch(Exception e){error="Error de vinculación: "+e.getMessage();}
 final String result=error;runOnUiThread(()->{if(closed)return;busy=false;pair.setEnabled(true);if(result==null){code.setText("");startAgent();refresh();}else status.setText(result);});},"tv-pair").start();}
 @Override protected void onResume(){super.onResume();if(linked())startAgent();handler.post(ticker);}
 @Override protected void onPause(){handler.removeCallbacks(ticker);super.onPause();}
 @Override protected void onDestroy(){closed=true;handler.removeCallbacks(ticker);super.onDestroy();}
}
