package com.netmeter.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.security.MessageDigest;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String[][] ISPS = {
            {"we", "وي", "و", "#5B2A86"}, {"vodafone", "فودافون", "ف", "#D32F2F"},
            {"orange", "أورانج", "أ", "#EF6C00"}, {"etisalat", "اتصالات", "ا", "#2E7D32"}};
    private SharedPreferences p;
    private TextView today, month, status, routerOut;
    private EditText dayLimit, monthLimit, renew, routerPw;
    private final LinearLayout[] ispViews = new LinearLayout[ISPS.length];
    private String isp;
    private Spinner line;
    private final Handler h = new Handler();
    private final Runnable tick = new Runnable() {
        public void run() { refresh(); h.postDelayed(this, 5000); }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        p = Usage.prefs(this);
        isp = p.getString("isp", "we");
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout root = column();
        root.setPadding(dp(16), dp(20), dp(16), dp(24));
        root.addView(text("عداد النت", 26, Color.WHITE));

        LinearLayout u = card(root, "استهلاك الموبايل ده (واي فاي)");
        today = text("", 24, Color.WHITE);
        month = text("", 16, Color.LTGRAY);
        status = text("", 14, Color.parseColor("#FFB74D"));
        u.addView(today); u.addView(month); u.addView(status);

        LinearLayout l = card(root, "حد الاستهلاك (بالميجا، 0 = مفيش)");
        dayLimit = field(l, "الحد اليومي", String.valueOf(p.getLong("day_mb", 0)), InputType.TYPE_CLASS_NUMBER);
        monthLimit = field(l, "الحد الشهري", String.valueOf(p.getLong("month_mb", 0)), InputType.TYPE_CLASS_NUMBER);
        renew = field(l, "يوم تجديد الباقة (1-28)", String.valueOf(p.getInt("renew", 1)), InputType.TYPE_CLASS_NUMBER);
        l.addView(button("حفظ الحد (برقم سري)", new View.OnClickListener() {
            public void onClick(View v) { askPin(); }
        }));

        LinearLayout r = card(root, "الراوتر");
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < ISPS.length; i++) {
            final int n = i;
            ispViews[i] = company(ISPS[i]);
            ispViews[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { isp = ISPS[n][0]; p.edit().putString("isp", isp).apply(); mark(); }
            });
            row.addView(ispViews[i], new LinearLayout.LayoutParams(0, -2, 1));
        }
        r.addView(row);
        line = new Spinner(this);
        line.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"لاسلكي 4G (ZTE)", "أرضي، أو ماركة تانية"}));
        line.setSelection(p.getInt("line", 0));
        r.addView(line);
        routerPw = field(r, "باسورد صفحة الراوتر", p.getString("router_pw", ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        r.addView(button("اقرأ استهلاك الراوتر", new View.OnClickListener() {
            public void onClick(View v) { readRouter(); }
        }));
        routerOut = text("", 15, Color.LTGRAY);
        r.addView(routerOut);
        mark();

        TextView about = text("الإصدار 1.1\nDeveloper: Mohamed Mamdouh El Roby", 13, Color.GRAY);
        about.setGravity(Gravity.CENTER);
        about.setPadding(0, dp(18), 0, 0);
        root.addView(about);

        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Color.parseColor("#0B1020"));
        s.addView(root);
        setContentView(s);

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        if (p.contains("pin")) LimitService.start(this);
    }

    @Override protected void onResume() {
        super.onResume();
        h.post(tick);
        if (!Usage.allowed(this)) {
            new AlertDialog.Builder(this).setMessage("محتاجين إذن «الوصول إلى بيانات الاستخدام» عشان نعد استهلاكك.")
                    .setPositiveButton("افتح الإعدادات", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                        }
                    }).show();
        }
    }

    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    private void refresh() {
        if (!Usage.allowed(this)) { today.setText("الإذن ناقص"); return; }
        today.setText("النهارده: " + size(Usage.wifiSince(this, Usage.dayStart())));
        month.setText("من أول الدورة: " + size(Usage.wifiSince(this, Usage.cycleStart(p.getInt("renew", 1)))));
        status.setText(BlockVpn.active ? "النت مقفول: وصلت للحد" : "");
    }

    private static String size(long b) {
        if (b < 0) return "-";
        return b >= 1L << 30 ? String.format(Locale.US, "%.2f GB", b / 1073741824.0)
                : String.format(Locale.US, "%.1f MB", b / 1048576.0);
    }

    // ---- الحد
    private void askPin() {
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
                .setTitle(p.contains("pin") ? "اكتب الرقم السري" : "اعمل رقم سري (4 أرقام على الأقل)")
                .setView(e).setPositiveButton("تمام", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { saveLimits(e.getText().toString()); }
                }).show();
    }

    private void saveLimits(String pin) {
        String hash = hash(pin);
        if (p.contains("pin") ? !hash.equals(p.getString("pin", "")) : pin.length() < 4) {
            toast("الرقم السري غلط أو قصير");
            return;
        }
        p.edit().putString("pin", hash).putLong("day_mb", num(dayLimit)).putLong("month_mb", num(monthLimit))
                .putInt("renew", (int) Math.max(1, Math.min(28, num(renew)))).apply();
        Intent ask = VpnService.prepare(this);   // إذن القفل
        if (ask != null) startActivityForResult(ask, 2);
        LimitService.start(this);
        toast("اتحفظ");
    }

    private static long num(EditText e) {
        try { return Long.parseLong(e.getText().toString().trim()); } catch (Exception x) { return 0; }
    }

    private static String hash(String s) {
        try {
            return new java.math.BigInteger(1, MessageDigest.getInstance("SHA-256")
                    .digest(("netmeter:" + s).getBytes("UTF-8"))).toString(16);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // ---- الراوتر
    private void readRouter() {
        if (line.getSelectedItemPosition() != 0) {
            p.edit().putInt("line", 1).apply();
            routerOut.setText("قراءة عداد النوع ده لسه مش مدعومة في تطبيق الموبايل. الحد الخاص بالموبايل شغال عادي.");
            return;
        }
        final String pw = routerPw.getText().toString();
        p.edit().putInt("line", 0).putString("router_pw", pw).apply();
        int g = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).getDhcpInfo().gateway;
        final String host = (g & 255) + "." + (g >> 8 & 255) + "." + (g >> 16 & 255) + "." + (g >> 24 & 255);
        if (g == 0 || pw.length() == 0) { routerOut.setText("اتوصل بالواي فاي واكتب الباسورد"); return; }
        routerOut.setText("بيقرا من " + host + " ...");
        new Thread(new Runnable() {
            public void run() {
                String out;
                try {
                    long[] v = new ZteRouter(host).read(pw);
                    out = "عداد الشهر في الراوتر: " + size(v[0]) + "\nالجلسة الحالية: " + size(v[1]);
                } catch (Exception e) {
                    out = "مقدرناش نقرا: " + e.getMessage();
                }
                final String result = out;
                runOnUiThread(new Runnable() { public void run() { routerOut.setText(result); } });
            }
        }).start();
    }

    // ---- شكل
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }

    private static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private LinearLayout card(LinearLayout root, String title) {
        LinearLayout c = column();
        c.setBackground(round(Color.parseColor("#151B2E"), dp(16)));
        c.setPadding(dp(16), dp(12), dp(16), dp(14));
        TextView t = text(title, 17, Color.parseColor("#8FA8FF"));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        c.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        root.addView(c, lp);
        return c;
    }

    private EditText field(LinearLayout parent, String label, String value, int type) {
        parent.addView(text(label, 13, Color.GRAY));
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setText(value);
        e.setTextColor(Color.WHITE);
        parent.addView(e);
        return e;
    }

    private Button button(String s, View.OnClickListener on) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setBackground(round(Color.parseColor("#5B7CFA"), dp(12)));
        b.setOnClickListener(on);
        return b;
    }

    private LinearLayout company(String[] c) {
        LinearLayout box = column();
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, dp(8), 0, dp(8));
        View icon;
        try {   // أيقونة رسمية لو المستخدم حطها في assets/logos
            ImageView img = new ImageView(this);
            img.setImageBitmap(BitmapFactory.decodeStream(getAssets().open("logos/" + c[0] + ".png")));
            icon = img;
        } catch (Exception e) {
            TextView t = text(c[2], 22, Color.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setBackground(round(Color.parseColor(c[3]), dp(14)));
            icon = t;
        }
        box.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView n = text(c[1], 13, Color.WHITE);
        n.setGravity(Gravity.CENTER);
        box.addView(n);
        return box;
    }

    private void mark() {
        for (int i = 0; i < ISPS.length; i++)
            ispViews[i].setBackground(ISPS[i][0].equals(isp) ? round(Color.parseColor("#2A3560"), dp(12)) : null);
    }

    private void toast(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show(); }
}
