package com.netmeter.app;

import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

/** "VPN" محلي مبيبعتش حاجة لأي مكان: بيوقف النت على الموبايل ده طول ما هو شغال. */
public class BlockVpn extends VpnService {
    static final String STOP = "stop";
    static volatile boolean active;
    private ParcelFileDescriptor tun;

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) {
            close();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (tun == null) {
            try {
                Builder b = new Builder().setSession("عداد النت - وصلت للحد")
                        .addAddress("10.111.0.1", 32).addRoute("0.0.0.0", 0)
                        .addAddress("fd00:111::1", 128).addRoute("::", 0);
                b.addDisallowedApplication(getPackageName());
                tun = b.establish();
                active = tun != null;
            } catch (Exception e) {
                active = false;
            }
        }
        return START_NOT_STICKY;
    }

    private void close() {
        try { if (tun != null) tun.close(); } catch (Exception ignored) { }
        tun = null;
        active = false;
    }

    @Override public void onRevoke() { close(); stopSelf(); }
    @Override public void onDestroy() { close(); }
}
