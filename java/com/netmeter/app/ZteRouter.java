package com.netmeter.app;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import org.json.JSONObject;
import android.util.Base64;

/** قراءة عداد راوتر ZTE (زي WE K10). */
final class ZteRouter {
    private final String host;
    private String base, cookie = "";

    ZteRouter(String host) { this.host = host; }

    private String request(String path, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection(java.net.Proxy.NO_PROXY);
        if (c instanceof HttpsURLConnection) trustRouter((HttpsURLConnection) c);
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Referer", base + "/index.html");
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        if (cookie.length() > 0) c.setRequestProperty("Cookie", cookie);
        if (body != null) {
            c.setDoOutput(true);
            c.getOutputStream().write(body.getBytes("UTF-8"));
        }
        String set = c.getHeaderField("Set-Cookie");
        if (set != null) cookie = set.split(";")[0];
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder s = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null && s.length() < 100000) s.append(line);
        r.close();
        return s.toString();
    }

    /** شهادة الراوتر self-signed: بنقبلها للعناوين الداخلية بس. */
    private void trustRouter(HttpsURLConnection c) throws Exception {
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, new TrustManager[]{new X509TrustManager() {
            public void checkClientTrusted(X509Certificate[] a, String t) { }
            public void checkServerTrusted(X509Certificate[] a, String t) { }
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }}, new SecureRandom());
        c.setSSLSocketFactory(ctx.getSocketFactory());
        c.setHostnameVerifier(new HostnameVerifier() {
            public boolean verify(String h, SSLSession s) { return h.equals(host); }
        });
    }

    private JSONObject get(String cmds) throws Exception {
        return new JSONObject(request("/goform/goform_get_cmd_process?isTest=false&multi_data=1&cmd="
                + URLEncoder.encode(cmds, "UTF-8"), null));
    }

    private static String sha(String s) throws Exception {
        StringBuilder out = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8")))
            out.append(String.format(java.util.Locale.US, "%02X", b & 0xff));
        return out.toString();
    }

    /** بيرجع {الشهر, الجلسة الحالية} بالبايت. */
    long[] read(String password) throws Exception {
        if (!InetAddress.getByName(host).isSiteLocalAddress()) throw new Exception("العنوان مش داخلي");
        JSONObject ld = null;
        Exception last = null;
        for (String scheme : new String[]{"https", "http"}) {
            base = scheme + "://" + host;
            try { ld = get("LD"); break; } catch (Exception e) { last = e; }
        }
        if (ld == null) throw new Exception("الراوتر ده مش ZTE مدعوم (" + last.getMessage() + ")");
        String salt = ld.optString("LD");
        String pw = salt.length() > 0 ? sha(sha(password) + salt)
                : Base64.encodeToString(password.getBytes("UTF-8"), Base64.NO_WRAP);
        String res = new JSONObject(request("/goform/goform_set_cmd_process",
                "isTest=false&goformId=LOGIN&password=" + URLEncoder.encode(pw, "UTF-8"))).optString("result");
        if (!res.equals("0") && !res.equals("success")) throw new Exception("الراوتر رفض الباسورد");
        JSONObject d = get("realtime_rx_bytes,realtime_tx_bytes,monthly_rx_bytes,monthly_tx_bytes");
        return new long[]{d.optLong("monthly_rx_bytes") + d.optLong("monthly_tx_bytes"),
                d.optLong("realtime_rx_bytes") + d.optLong("realtime_tx_bytes")};
    }
}
