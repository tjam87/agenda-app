package pt.agenda.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks GitHub for a newer APK, downloads it and hands it to Android's installer. */
public class Updater extends BroadcastReceiver {
    static final String BASE = "https://github.com/tjam87/agenda-app/releases/latest/download/";
    static final String ACTION = "pt.agenda.app.INSTALL_STATUS";

    interface Js { void run(String code); }

    @SuppressWarnings("deprecation")
    static long currentCode(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static String currentName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setInstanceFollowRedirects(true);
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setRequestProperty("Cache-Control", "no-cache");
        return h;
    }

    static void check(Context c, Js js) {
        new Thread(() -> {
            try {
                HttpURLConnection h = open(BASE + "version.json?t=" + System.currentTimeMillis());
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                try (InputStream in = h.getInputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                } finally {
                    h.disconnect();
                }
                JSONObject o = new JSONObject(b.toString("UTF-8"));
                long code = o.getLong("versionCode");
                JSONObject r = new JSONObject();
                r.put("available", code > currentCode(c));
                r.put("version", o.optString("versionName"));
                r.put("code", code);
                js.run("window.onUpdate&&window.onUpdate(" + r + ")");
            } catch (Exception ignored) {
                // Offline or no release yet: stay quiet, the next check will try again.
            }
        }).start();
    }

    static void install(Activity a, Js js) {
        if (!a.getPackageManager().canRequestPackageInstalls()) {
            js.run("window.onUpdateError&&window.onUpdateError("
                    + JSONObject.quote("Ativa “Permitir desta fonte” para a Agenda e depois toca outra vez em Atualizar.") + ")");
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + a.getPackageName())));
            return;
        }
        new Thread(() -> {
            try {
                PackageInstaller pi = a.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(a.getPackageName());
                int id = pi.createSession(params);
                try (PackageInstaller.Session s = pi.openSession(id)) {
                    HttpURLConnection h = open(BASE + "agenda.apk");
                    long total = h.getContentLengthLong();
                    try (InputStream in = h.getInputStream();
                         OutputStream out = s.openWrite("agenda.apk", 0, total > 0 ? total : -1)) {
                        byte[] buf = new byte[16384];
                        long done = 0;
                        int n, last = -1;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            done += n;
                            if (total > 0) {
                                int pct = (int) (done * 100 / total);
                                if (pct != last && pct % 10 == 0 && pct < 100) {
                                    last = pct;
                                    js.run("window.onUpdateProgress&&window.onUpdateProgress(" + pct + ")");
                                }
                            }
                        }
                        s.fsync(out);
                    } finally {
                        h.disconnect();
                    }
                    Intent i = new Intent(a, Updater.class).setAction(ACTION);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT
                            | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    PendingIntent result = PendingIntent.getBroadcast(a, 77, i, flags);
                    s.commit(result.getIntentSender());
                }
                js.run("window.onUpdateProgress&&window.onUpdateProgress(100)");
            } catch (Exception e) {
                js.run("window.onUpdateError&&window.onUpdateError("
                        + JSONObject.quote("Não foi possível atualizar: " + e.getMessage()) + ")");
            }
        }).start();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent in) {
        if (!ACTION.equals(in.getAction())) return;
        int status = in.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = in.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(confirm);
            }
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            String msg = in.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            MainActivity.toJs("window.onUpdateError&&window.onUpdateError("
                    + JSONObject.quote(status == PackageInstaller.STATUS_FAILURE_ABORTED
                        ? "Atualização cancelada."
                        : "A atualização falhou" + (msg != null ? ": " + msg : ".")) + ")");
        }
    }
}
