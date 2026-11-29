package com.davids.cleaner;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Caché de otras apps: medir y vaciar (con el servicio de accesibilidad). */
public class AppCacheScreen {

    static class AppCache {
        String pkg, name;
        Drawable icon;
        long cache;
        boolean checked = true;
    }

    private final MainActivity a;
    AppCacheScreen(MainActivity a) { this.a = a; }

    void show() {
        if (Build.VERSION.SDK_INT < 26) {
            a.dialog().setTitle("No disponible")
                    .setMessage("Esta herramienta necesita Android 8 o superior.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        if (!AppStats.hasUsageAccess(a)) { askUsageAccess(); return; }
        scan();
    }

    private void askUsageAccess() {
        a.dialog().setTitle("Acceso a datos de uso")
                .setMessage("Para medir cuánta caché tiene cada app, activá David's Cleaner en "
                        + "\"Acceso a datos de uso\" y volvé a la app.")
                .setPositiveButton("Abrir ajustes", (x, y) -> {
                    a.onResumeOnce = () -> { if (AppStats.hasUsageAccess(a)) scan(); };
                    a.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void scan() {
        LinearLayout root = a.page();
        root.addView(a.toolHeader("Caché de apps"));
        GaugeView gauge = new GaugeView(a);
        LinearLayout.LayoutParams gp = a.wrap();
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = a.dp(40);
        root.addView(gauge, gp);
        gauge.setTexts("…", "midiendo cachés");
        gauge.setSpinning(true);
        a.setPage(root, a::showDashboard);

        new Thread(() -> {
            PackageManager pm = a.getPackageManager();
            List<AppCache> list = new ArrayList<>();
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (ai.packageName.equals(a.getPackageName())) continue;
                long[] s = AppStats.sizes(a, ai);
                if (s == null || s[2] < 32 * 1024) continue; // menos de 32 KB no vale la pena
                AppCache c = new AppCache();
                c.pkg = ai.packageName;
                c.name = String.valueOf(pm.getApplicationLabel(ai));
                c.icon = pm.getApplicationIcon(ai);
                c.cache = s[2];
                list.add(c);
            }
            list.sort((x, y) -> Long.compare(y.cache, x.cache));
            a.ui.post(() -> { gauge.setSpinning(false); results(list); });
        }).start();
    }

    private long checkedTotal(List<AppCache> l) {
        long t = 0; for (AppCache c : l) if (c.checked) t += c.cache; return t;
    }

    private void results(List<AppCache> list) {
        LinearLayout root = a.page();
        root.addView(a.toolHeader("Caché de apps"));

        TextView total = a.text("", 38, Color.WHITE, true);
        total.setGravity(Gravity.CENTER);
        root.addView(total, a.mw(a.dp(16)));
        TextView sub = a.text("de caché en " + list.size() + " apps", 13, MainActivity.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub, a.mw(0));
        Runnable refresh = () -> total.setText(Junk.size(checkedTotal(list)));
        refresh.run();

        boolean acc = CacheCleanerService.isEnabled(a);
        if (!acc) {
            LinearLayout warn = a.card();
            warn.addView(a.text("Activá la limpieza automática", 15, MainActivity.ORANGE, true));
            warn.addView(a.text("Para vaciar la caché de otras apps, David's Cleaner usa el servicio de "
                    + "accesibilidad: abre los Ajustes de cada app y toca \"Borrar caché\" por vos, "
                    + "igual que SD Maid. Nunca toca \"Borrar datos\".", 12, MainActivity.MUTED, false), a.mw(a.dp(4)));
            TextView btn = a.button("ACTIVAR", MainActivity.ORANGE);
            btn.setOnClickListener(v -> explainAccessibility());
            warn.addView(btn, a.mw(a.dp(10)));
            root.addView(warn, a.mw(a.dp(14)));
        }

        for (AppCache c : list) {
            LinearLayout row = a.card();
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox cb = a.checkbox(c.checked);
            cb.setOnCheckedChangeListener((b, on) -> { c.checked = on; refresh.run(); });
            row.addView(cb);
            ImageView iv = new ImageView(a);
            iv.setImageDrawable(c.icon);
            row.addView(iv, new LinearLayout.LayoutParams(a.dp(34), a.dp(34)));
            TextView name = a.text(c.name, 14, Color.WHITE, true);
            name.setPadding(a.dp(10), 0, a.dp(6), 0);
            name.setSingleLine(true);
            row.addView(name, a.weight());
            row.addView(a.text(Junk.size(c.cache), 13, MainActivity.GREEN, true));
            row.setOnClickListener(v -> cb.toggle());
            row.setOnLongClickListener(v -> { openAppInfo(c.pkg); return true; });
            root.addView(row, a.mw(a.dp(8)));
        }

        if (list.isEmpty()) {
            TextView ok = a.text("✨ Ninguna app tiene caché para limpiar.", 16, MainActivity.GREEN, true);
            ok.setGravity(Gravity.CENTER);
            root.addView(ok, a.mw(a.dp(30)));
        } else {
            TextView hint = a.text("Mantené apretada una app para abrir sus ajustes.", 12, MainActivity.MUTED, false);
            hint.setGravity(Gravity.CENTER);
            root.addView(hint, a.mw(a.dp(12)));
            TextView go = a.button("BORRAR CACHÉ", MainActivity.GREEN);
            go.setOnClickListener(v -> clean(list));
            root.addView(go, a.mw(a.dp(14)));
        }
        a.setPage(root, a::showDashboard);
    }

    private void clean(List<AppCache> list) {
        List<String> pkgs = new ArrayList<>();
        long before = checkedTotal(list);
        for (AppCache c : list) if (c.checked) pkgs.add(c.pkg);
        if (pkgs.isEmpty()) return;
        if (!CacheCleanerService.isEnabled(a)) { explainAccessibility(); return; }

        a.dialog().setTitle("Vaciar caché de " + pkgs.size() + " apps")
                .setMessage("Vas a ver cómo se abren los Ajustes de cada app solos. No toques la pantalla "
                        + "hasta que vuelva a David's Cleaner.")
                .setPositiveButton("Empezar", (x, y) -> {
                    boolean started = CacheCleanerService.start(pkgs, (ok, skipped) -> afterClean(before));
                    if (!started) explainAccessibility();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void afterClean(long before) {
        // volvemos a medir para mostrar lo liberado de verdad
        new Thread(() -> {
            PackageManager pm = a.getPackageManager();
            long now = 0;
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                long[] s = AppStats.sizes(a, ai);
                if (s != null && s[2] >= 32 * 1024 && !ai.packageName.equals(a.getPackageName())) now += s[2];
            }
            long freed = Math.max(0, before - now);
            a.ui.post(() -> a.showDone("Caché de apps", "Liberaste " + Junk.size(freed)));
        }).start();
    }

    private void explainAccessibility() {
        String msg = "1. Tocá \"Abrir ajustes\".\n"
                + "2. Buscá \"David's Cleaner\" (a veces en \"Apps instaladas\" o \"Servicios descargados\").\n"
                + "3. Activalo y aceptá.\n";
        if (Build.VERSION.SDK_INT >= 33)
            msg += "\nSi aparece gris o dice \"Configuración restringida\": andá a Ajustes › Aplicaciones › "
                    + "David's Cleaner › menú ⋮ (arriba a la derecha) › \"Permitir configuración restringida\", "
                    + "y después repetí los pasos.";
        a.dialog().setTitle("Activar accesibilidad")
                .setMessage(msg)
                .setPositiveButton("Abrir ajustes", (x, y) -> {
                    a.onResumeOnce = this::show;
                    a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                })
                .setNeutralButton("Info de la app", (x, y) -> openAppInfo(a.getPackageName()))
                .setNegativeButton("Cancelar", null).show();
    }

    private void openAppInfo(String pkg) {
        a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
    }
}
