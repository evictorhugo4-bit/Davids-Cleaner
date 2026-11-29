package com.davids.cleaner;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;

import java.util.ArrayList;
import java.util.List;

/** Limpieza automática programada (se ejecuta sola en segundo plano). */
public class CleanJobService extends JobService {

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            long freed = run(this);
            notify(this, freed);
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) { return true; }

    static long run(Context c) {
        SharedPreferences sp = c.getSharedPreferences(SchedulerScreen.PREFS, Context.MODE_PRIVATE);
        boolean access = Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager()
                : c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                  == android.content.pm.PackageManager.PERMISSION_GRANTED;
        Junk.Progress none = m -> { };
        List<Junk.Group> groups = new ArrayList<>();
        if (sp.getBoolean("system", true)) {
            SystemCleaner.Result r = SystemCleaner.scan(c, access, none);
            // solo categorías seguras
            groups.add(r.cache); groups.add(r.thumbs); groups.add(r.temp); groups.add(r.empty);
        }
        if (sp.getBoolean("corpse", false)) groups.addAll(CorpseFinder.scan(c, access, none));
        long freed = Junk.clean(groups);
        sp.edit().putLong("last", System.currentTimeMillis()).putLong("lastFreed", freed).apply();
        return freed;
    }

    static void notify(Context c, long freed) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("auto", "Limpieza automática",
                    NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(c, "auto");
        } else {
            b = new Notification.Builder(c);
        }
        PendingIntent pi = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        b.setSmallIcon(android.R.drawable.ic_menu_delete)
                .setContentTitle("David's Cleaner")
                .setContentText("Limpieza automática: se liberaron " + Junk.size(freed))
                .setContentIntent(pi)
                .setAutoCancel(true);
        try { nm.notify(1, b.build()); } catch (SecurityException ignored) { }
    }
}
