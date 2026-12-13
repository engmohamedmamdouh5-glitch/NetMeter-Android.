package com.netmeter.app;

import android.app.AppOpsManager;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.os.Process;
import java.util.Calendar;

/** استهلاك الموبايل ده على الواي فاي (من أندرويد نفسه). */
final class Usage {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("netmeter", Context.MODE_PRIVATE); }

    static boolean allowed(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                == AppOpsManager.MODE_ALLOWED;
    }

    static long wifiSince(Context c, long start) {
        NetworkStatsManager m = (NetworkStatsManager) c.getSystemService("netstats");
        try {
            NetworkStats.Bucket b = m.querySummaryForDevice(ConnectivityManager.TYPE_WIFI, null,
                    start, System.currentTimeMillis());
            return b.getRxBytes() + b.getTxBytes();
        } catch (Exception e) {
            return -1;
        }
    }

    static long dayStart() {
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    /** أول دورة الباقة الحالية حسب يوم التجديد (1-28). */
    static long cycleStart(int renewDay) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(dayStart());
        if (k.get(Calendar.DAY_OF_MONTH) < renewDay) k.add(Calendar.MONTH, -1);
        k.set(Calendar.DAY_OF_MONTH, renewDay);
        return k.getTimeInMillis();
    }

    /** هل وصلنا للحد؟ (الحدود بالميجا، 0 = مفيش حد). */
    static boolean over(Context c) {
        SharedPreferences p = prefs(c);
        long day = p.getLong("day_mb", 0), month = p.getLong("month_mb", 0);
        if (day > 0 && wifiSince(c, dayStart()) >= day << 20) return true;
        return month > 0 && wifiSince(c, cycleStart(p.getInt("renew", 1))) >= month << 20;
    }
}
