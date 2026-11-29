package com.davids.cleaner;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Administrar apps: lista con tamaños, abrir, ajustes, desinstalar. */
public class AppControlScreen {

    static class App {
        String pkg, name, version;
        Drawable icon;
        boolean system;
        long size = -1;
    }

    private final MainActivity a;
    private boolean showSystem = false;
    private List<App> apps;

    AppControlScreen(MainActivity a) { this.a = a; }

    void show() {
        LinearLayout page = a.page();
        page.addView(a.toolHeader("Administrar apps"));
        TextView status = a.text("Cargando apps…", 14, MainActivity.MUTED, false);
        status.setGravity(Gravity.CENTER);
        page.addView(status, a.mw(a.dp(40)));
        a.setPage(page, a::showDashboard);

        new Thread(() -> {
            PackageManager pm = a.getPackageManager();
            boolean usage = AppStats.hasUsageAccess(a);
            List<App> l = new ArrayList<>();
            for (PackageInfo pi : pm.getInstalledPackages(0)) {
                ApplicationInfo ai = pi.applicationInfo;
                if (ai == null) continue;
                App x = new App();
                x.pkg = pi.packageName;
                x.name = String.valueOf(pm.getApplicationLabel(ai));
                x.version = pi.versionName == null ? "" : pi.versionName;
                x.icon = pm.getApplicationIcon(ai);
                x.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                if (usage) {
                    long[] s = AppStats.sizes(a, ai);
                    if (s != null) x.size = s[0] + s[1];
                }
                l.add(x);
            }
            if (usage) l.sort((p, q) -> Long.compare(q.size, p.size));
            else l.sort((p, q) -> p.name.compareToIgnoreCase(q.name));
            apps = l;
            a.ui.post(() -> render(""));
        }).start();
    }

    private void render(String filter) {
        LinearLayout page = a.page();
        page.addView(a.toolHeader("Administrar apps"));

        EditText search = new EditText(a);
        search.setHint("Buscar app…");
        search.setHintTextColor(MainActivity.MUTED);
        search.setTextColor(Color.WHITE);
        search.setSingleLine(true);
        search.setText(filter);
        page.addView(search, a.mw(a.dp(10)));

        TextView toggle = a.text(showSystem ? "☑ Mostrando apps del sistema" : "☐ Mostrar apps del sistema",
                13, MainActivity.BLUE, false);
        toggle.setPadding(0, a.dp(6), 0, a.dp(6));
        toggle.setOnClickListener(v -> { showSystem = !showSystem; render(search.getText().toString()); });
        page.addView(toggle, a.mw(0));

        if (!AppStats.hasUsageAccess(a)) {
            TextView t = a.text("Tip: dando \"Acceso a datos de uso\" (en Caché de apps) vas a ver cuánto ocupa cada una.",
                    12, MainActivity.MUTED, false);
            page.addView(t, a.mw(a.dp(4)));
        }

        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        page.addView(list, a.mw(a.dp(6)));
        TextView count = a.text("", 12, MainActivity.MUTED, false);
        page.addView(count, 1 + page.indexOfChild(toggle));

        Runnable fill = () -> {
            list.removeAllViews();
            String q = search.getText().toString().toLowerCase(Locale.ROOT).trim();
            int n = 0;
            for (App x : apps) {
                if (x.system && !showSystem) continue;
                if (!q.isEmpty() && !x.name.toLowerCase(Locale.ROOT).contains(q)
                        && !x.pkg.toLowerCase(Locale.ROOT).contains(q)) continue;
                n++;
                if (n <= 250) list.addView(row(x), a.mw(a.dp(8)));
            }
            count.setText(n + " apps");
        };
        fill.run();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            public void onTextChanged(CharSequence s, int st, int b, int c) { }
            public void afterTextChanged(Editable e) { fill.run(); }
        });
        a.setPage(page, a::showDashboard);
    }

    private View row(App x) {
        LinearLayout row = a.card();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(a);
        iv.setImageDrawable(x.icon);
        row.addView(iv, new LinearLayout.LayoutParams(a.dp(38), a.dp(38)));
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(a.dp(10), 0, a.dp(6), 0);
        TextView name = a.text(x.name, 14, Color.WHITE, true);
        name.setSingleLine(true);
        t.addView(name);
        TextView sub = a.text((x.system ? "Sistema · " : "") + "v" + x.version, 11, MainActivity.MUTED, false);
        sub.setSingleLine(true);
        t.addView(sub);
        row.addView(t, a.weight());
        if (x.size >= 0) row.addView(a.text(Junk.size(x.size), 13, MainActivity.GREEN, true));
        row.setOnClickListener(v -> options(x));
        return row;
    }

    private void options(App x) {
        List<String> opts = new ArrayList<>();
        opts.add("Abrir");
        opts.add("Información / ajustes de la app");
        if (!x.system) opts.add("Desinstalar");
        a.dialog().setTitle(x.name)
                .setItems(opts.toArray(new String[0]), (d, which) -> {
                    String o = opts.get(which);
                    if (o.equals("Abrir")) {
                        Intent i = a.getPackageManager().getLaunchIntentForPackage(x.pkg);
                        if (i != null) a.startActivity(i);
                    } else if (o.startsWith("Información")) {
                        a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + x.pkg)));
                    } else {
                        a.onResumeOnce = this::show; // recargar la lista al volver
                        a.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + x.pkg)));
                    }
                }).show();
    }
}
