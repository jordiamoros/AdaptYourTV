package com.jordiamoros.tvagent;
import android.content.*;
public final class BootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context c,Intent i){if((Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())||Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()))&&!c.getSharedPreferences(ConnectionService.PREF,Context.MODE_PRIVATE).getString("token","").isEmpty())c.startForegroundService(new Intent(c,ConnectionService.class));}
}
