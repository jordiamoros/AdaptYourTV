package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

/** Local user-controlled Bluetooth settings. No hidden APIs or remote Bluetooth commands. */
final class CcBluetooth {
    private static boolean spanish(){return "es".equals(java.util.Locale.getDefault().getLanguage());}
    private static String t(String es,String en){return spanish()?es:en;}
    private static BluetoothAdapter adapter(){try{return BluetoothAdapter.getDefaultAdapter();}catch(Exception e){return null;}}
    static void show(Activity a,View anchor){
        BluetoothAdapter bt=adapter();
        boolean controllable=bt!=null&&Build.VERSION.SDK_INT<=30;
        boolean enabled=false;
        if(controllable)try{enabled=bt.isEnabled();}catch(SecurityException ex){controllable=false;}
        final boolean on=enabled,canToggle=controllable;
        String status=canToggle?(on?t("Activado","On"):t("Desactivado","Off")):t("Consultar en ajustes","Check settings");
        String manage=t("Vincular, desconectar o desvincular dispositivos","Pair, disconnect or unpair devices");
        String toggle=on?t("Desactivar Bluetooth","Turn Bluetooth off"):t("Activar Bluetooth","Turn Bluetooth on");
        String[] items=canToggle?new String[]{manage,toggle}:new String[]{manage};
        new AlertDialog.Builder(a).setTitle("Bluetooth · "+status).setItems(items,(d,which)->{
            if(which==0){settings(a);return;}
            if(!on){toggle(a,bt,true);return;}
            new AlertDialog.Builder(a).setTitle(t("¿Desactivar Bluetooth?","Turn off Bluetooth?"))
                .setMessage(t("También se desconectará un mando Bluetooth. Continúa solo si tienes un mando infrarrojo u otra forma de control.","This also disconnects Bluetooth remotes. Continue only if you have infrared or another control method."))
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(x,y)->toggle(a,bt,false)).show();
        }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private static void toggle(Activity a,BluetoothAdapter bt,boolean enabled){
        try{
            boolean ok=enabled?bt.enable():bt.disable();
            if(ok){Toast.makeText(a,t("Cambio solicitado","Change requested"),Toast.LENGTH_SHORT).show();return;}
        }catch(Exception ignored){}
        settings(a);
    }
    private static void settings(Activity a){
        for(String action:new String[]{Settings.ACTION_BLUETOOTH_SETTINGS,"android.settings.ACCESSORY_SETTINGS",Settings.ACTION_SETTINGS}){
            try{a.startActivity(new Intent(action));return;}catch(Exception ignored){}
        }
        Toast.makeText(a,t("Ajustes Bluetooth no disponibles","Bluetooth settings unavailable"),Toast.LENGTH_LONG).show();
    }
    static final class Icon extends Drawable{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private ColorFilter filter;
        public int getIntrinsicWidth(){return 24;}
        public int getIntrinsicHeight(){return 24;}
        public void draw(Canvas c){Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);p.setColor(0xffe6ffff);p.setColorFilter(filter);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.9f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);Path path=new Path();path.moveTo(6,7);path.lineTo(18,17);path.lineTo(12,22);path.lineTo(12,2);path.lineTo(18,7);path.lineTo(6,17);c.drawPath(path,p);c.restore();}
        public void setAlpha(int a){p.setAlpha(a);}
        public void setColorFilter(ColorFilter f){filter=f;}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
