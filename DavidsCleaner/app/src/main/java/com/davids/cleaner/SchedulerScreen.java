package com.davids.cleaner;

import android.Manifest;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;

/** Programador: limpieza automática una vez por día. */
public class SchedulerScreen {

    static final String PREFS = "scheduler";
    static final int JOB_ID = 77;

    private final MainActivity a;
    SchedulerScreen(MainActivity a) { this.a = a; }

    void show() {
        SharedPreferences sp = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        LinearLayout page = a.page();
        page.addView(a.toolHeader("Programador"));

        LinearLayout c = a.card();
        Switch sw = new Switch(a);
        sw.setText("Limpieza automática diaria");
        sw.setTextColor(Color.WHITE);
        sw.setTextSize(16);
        sw.setChecked(sp.getBoolean("on", false));
        c.addView(sw);
        c.addView(a.text("Una vez por día, David's Cleaner limpia solo en segundo plano y te avisa con una notificación.",
                12, MainActivity.MUTED, false), a.mw(a.dp(6)));
        page.addView(c, a.mw(a.dp(16)));

        LinearLayout opts = a.card();
        opts.addView(a.text("Qué limpiar", 15, Color.WHITE, true));
        CheckBox sys = a.checkbox(sp.getBoolean("system", true));
        sys.setText("Limpiador del sistema (temporales, miniaturas, carpetas vacías)");
        sys.setTextColor(Color.WHITE);
        opts.addView(sys, a.mw(a.dp(6)));
        CheckBox corpse = a.checkbox(sp.getBoolean("corpse", false));
        corpse.setText("Restos de apps desinstaladas");
        corpse.setTextColor(Color.WHITE);
        opts.addView(corpse);
        opts.addView(a.text("Por seguridad, la limpieza automática nunca borra APKs, archivos grandes ni duplicados.",
                11, MainActivity.MUTED, false), a.mw(a.dp(4)));

        opts.addView(a.text("Cuándo", 15, Color.WHITE, true), a.mw(a.dp(14)));
        CheckBox charging = a.checkbox(sp.getBoolean("charging", true));
        charging.setText("Solo mientras se carga");
        charging.setTextColor(Color.WHITE);
        opts.addView(charging, a.mw(a.dp(6)));
        page.addView(opts, a.mw(a.dp(12)));

        long last = sp.getLong("last", 0);
        String lastTxt = last == 0 ? "Todavía no se ejecutó."
                : "Última: " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(last))
                + " · liberó " + Junk.size(sp.getLong("lastFreed", 0));
        TextView lt = a.text(lastTxt, 13, MainActivity.BLUE, false);
        page.addView(lt, a.mw(a.dp(14)));

        TextView save = a.button("GUARDAR", MainActivity.GREEN);
        save.setOnClickListener(v -> {
            if (sw.isChecked() && !a.hasStorageAccess()) {
                a.withStorage(this::show);
                return;
            }
            sp.edit().putBoolean("on", sw.isChecked()).putBoolean("system", sys.isChecked())
                    .putBoolean("corpse", corpse.isChecked()).putBoolean("charging", charging.isChecked()).apply();
            apply(a);
            if (sw.isChecked() && Build.VERSION.SDK_INT >= 33
                    && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9);
            a.dialog().setTitle(sw.isChecked() ? "Programado ✓" : "Desactivado")
                    .setMessage(sw.isChecked() ? "La limpieza automática va a correr una vez por día."
                            : "La limpieza automática quedó apagada.")
                    .setPositiveButton("OK", (x, y) -> a.showDashboard()).show();
        });
        page.addView(save, a.mw(a.dp(18)));
        a.setPage(page, a::showDashboard);
    }

    /** Programa o cancela el trabajo según las preferencias. */
    static void apply(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        js.cancel(JOB_ID);
        if (!sp.getBoolean("on", false)) return;
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, CleanJobService.class))
                .setPeriodic(24L * 60 * 60 * 1000)
                .setRequiresCharging(sp.getBoolean("charging", true))
                .setPersisted(true)
                .build();
        js.schedule(job);
    }
}
