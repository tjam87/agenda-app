package pt.agenda.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/** Schedules the reminders the page sends, shows them, and restores them after a reboot. */
public class Alarms extends BroadcastReceiver {
    static final String CHANNEL = "lembretes";
    static final String ACTION = "pt.agenda.app.ALARM";

    static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Lembretes", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Lembretes das tarefas");
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 300, 150, 300});
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build());
        nm.createNotificationChannel(ch);
    }

    private static PendingIntent pending(Context c, int id, String title, String body) {
        Intent i = new Intent(c, Alarms.class).setAction(ACTION);
        if (title != null) {
            i.putExtra("id", id);
            i.putExtra("title", title);
            i.putExtra("body", body);
        }
        return PendingIntent.getBroadcast(c, id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static synchronized void replaceAll(Context c, String json) {
        SharedPreferences p = c.getSharedPreferences("alarms", Context.MODE_PRIVATE);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        try {
            JSONArray old = new JSONArray(p.getString("list", "[]"));
            for (int k = 0; k < old.length(); k++) {
                am.cancel(pending(c, old.getJSONObject(k).getInt("id"), null, null));
            }
        } catch (Exception ignored) { }
        p.edit().putString("list", json).apply();
        scheduleList(c, json);
    }

    static void scheduleList(Context c, String json) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        long now = System.currentTimeMillis();
        try {
            JSONArray arr = new JSONArray(json);
            for (int k = 0; k < arr.length(); k++) {
                JSONObject o = arr.getJSONObject(k);
                long at = o.getLong("at");
                if (at < now - 60_000) continue;
                PendingIntent pi = pending(c, o.getInt("id"), o.optString("title"), o.optString("body"));
                boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Exception ignored) { }
    }

    @Override
    public void onReceive(Context c, Intent in) {
        String a = in.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)
                || "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED".equals(a)) {
            scheduleList(c, c.getSharedPreferences("alarms", Context.MODE_PRIVATE).getString("list", "[]"));
            return;
        }
        if (!ACTION.equals(a)) return;
        ensureChannel(c);
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(in.getStringExtra("title"))
                .setContentText(in.getStringExtra("body"))
                .setStyle(new Notification.BigTextStyle().bigText(in.getStringExtra("body")))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setColor(0xFFE8432A)
                .setAutoCancel(true)
                .setContentIntent(tap)
                .build();
        try {
            c.getSystemService(NotificationManager.class).notify(in.getIntExtra("id", 1), n);
        } catch (SecurityException ignored) { }
    }
}
