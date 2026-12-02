package com.dompetku.app;

import android.app.Notification;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Membaca notifikasi yang memuat nominal Rupiah dan menyimpannya sebagai DRAF (di HP saja). */
public class NotifService extends NotificationListenerService {
    static final String PREF = "dompetku", KEY = "drafts";
    static final Pattern AMT = Pattern.compile("(?:Rp|IDR)\\.?\\s?([0-9][0-9.,]*)", Pattern.CASE_INSENSITIVE);
    static final String[] IN = {"masuk", "diterima", "menerima", "top up berhasil", "topup berhasil", "setoran"};
    static final String[] OUT = {"keluar", "pembayaran", "membayar", "dibayar", "bayar", "transfer ke", "tarik", "debit",
            "pembelian", "belanja", "mengirim", "kirim", "transfer berhasil", "berhasil transfer"};

    static synchronized JSONArray load(Context c) {
        try { return new JSONArray(c.getSharedPreferences(PREF, 0).getString(KEY, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
    static synchronized void save(Context c, JSONArray a) {
        c.getSharedPreferences(PREF, 0).edit().putString(KEY, a.toString()).apply();
    }
    static synchronized void remove(Context c, String id) {
        JSONArray a = load(c), n = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) n.put(o);
        }
        save(c, n);
    }
    static synchronized void add(Context c, JSONObject o) {
        JSONArray a = load(c);
        for (int i = 0; i < a.length(); i++)
            if (o.optString("id").equals(a.optJSONObject(i).optString("id"))) return;
        a.put(o);
        save(c, a);
    }
    static boolean has(String s, String[] k) {
        for (String x : k) if (s.contains(x)) return true;
        return false;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn.getPackageName().equals(getPackageName())) return;
            Notification n = sbn.getNotification();
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || sbn.isOngoing()) return;
            Bundle e = n.extras;
            CharSequence ti = e.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence big = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
            CharSequence tx = e.getCharSequence(Notification.EXTRA_TEXT);
            CharSequence body = big != null ? big : tx;
            String text = ((ti != null ? ti + ". " : "") + (body != null ? body : "")).trim();

            Matcher m = AMT.matcher(text);
            if (!m.find()) return;
            String raw = m.group(1).replaceAll("[.,]+$", "").replaceAll("[.,]\\d{1,2}$", "").replaceAll("\\D", "");
            if (raw.isEmpty() || raw.length() > 12) return;
            long amt = Long.parseLong(raw);
            if (amt <= 0) return;

            String low = text.toLowerCase(Locale.ROOT);
            String type = has(low, IN) ? "in" : has(low, OUT) ? "out" : null;
            if (type == null) return; // bukan notifikasi transaksi yang dikenali

            String app;
            try {
                PackageManager pm = getPackageManager();
                app = pm.getApplicationLabel(pm.getApplicationInfo(sbn.getPackageName(), 0)).toString();
            } catch (Exception ex) { app = sbn.getPackageName(); }

            JSONObject o = new JSONObject()
                    .put("id", sbn.getPackageName() + "|" + text.hashCode())
                    .put("app", app)
                    .put("text", text.length() > 140 ? text.substring(0, 140) : text)
                    .put("amt", amt)
                    .put("t", type)
                    .put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(sbn.getPostTime())));
            add(this, o);
        } catch (Exception ignored) { }
    }
}
