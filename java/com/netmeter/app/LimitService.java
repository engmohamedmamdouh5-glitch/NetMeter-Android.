package com.netmeter.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;

/** بيراقب الحد كل 20 ثانية ويقفل/يفتح النت. */
public class LimitService extends Service {
    private final Handler h = new Handler();
    private final Runnable loop = new Runnable() {
        public void run() {
            check();
            h.postDelayed(this, 20000);
        }
    };

    static void start(Context c) {
        Intent i = new Intent(c, LimitService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            try {   // reflection عشان البناء يشتغل كمان على SDK قديم
                Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
            } catch (Exception e) {
                c.startService(i);
            }
        } else {
            c.startService(i);
        }
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        startForeground(1, note("بيراقب استهلاكك"));
        h.removeCallbacks(loop);
        h.post(loop);
        return START_STICKY;
    }

    private Notification note(String text) {
        Notification.Builder b = new Notification.Builder(this);
        if (Build.VERSION.SDK_INT >= 26) {
            try {   // قناة الإشعارات (أندرويد 8+)
                Class<?> channel = Class.forName("android.app.NotificationChannel");
                Object ch = channel.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance("limit", "عداد النت", 2);
                NotificationManager.class.getMethod("createNotificationChannel", channel)
                        .invoke(getSystemService(NOTIFICATION_SERVICE), ch);
                Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, "limit");
            } catch (Exception e) {
                android.util.Log.e("netmeter", "channel", e);
            }
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        return b.setSmallIcon(R.drawable.icon).setContentTitle("عداد النت").setContentText(text)
                .setContentIntent(open).setOngoing(true).build();
    }

    private void check() {
        if (!Usage.allowed(this)) return;
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo n = cm.getActiveNetworkInfo();   // تطبيقنا بره الـ VPN فبيشوف الشبكة الحقيقية
        boolean wifi = n != null && n.getType() == ConnectivityManager.TYPE_WIFI;
        boolean block = wifi && Usage.over(this);    // الحد للواي فاي بس، باقة الموبايل مبتتقفلش
        String text = "بيراقب استهلاكك";
        if (block && VpnService.prepare(this) != null) {
            text = "وصلت للحد، بس إذن القفل متلغي. افتح التطبيق";
        } else if (block) {
            startService(new Intent(this, BlockVpn.class));
            text = "وصلت للحد: النت مقفول على الواي فاي";
        } else if (BlockVpn.active) {
            startService(new Intent(this, BlockVpn.class).setAction(BlockVpn.STOP));
        }
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, note(text));
    }

    @Override public void onDestroy() { h.removeCallbacks(loop); }
    @Override public IBinder onBind(Intent i) { return null; }
}
