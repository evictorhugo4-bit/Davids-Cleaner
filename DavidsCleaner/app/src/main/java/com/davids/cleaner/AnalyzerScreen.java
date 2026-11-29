package com.davids.cleaner;

import android.graphics.Color;
import android.os.Environment;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Analizador: muestra qué carpetas y archivos ocupan más. Tocá para entrar, mantené para borrar. */
public class AnalyzerScreen {

    private final MainActivity a;
    private final File root = Environment.getExternalStorageDirectory();
    private final Map<String, Long> cache = new HashMap<>();

    AnalyzerScreen(MainActivity a) { this.a = a; }

    void show() { open(root); }

    private void open(File dir) {
        LinearLayout page = a.page();
        page.addView(a.toolHeader("Analizador"));
        TextView status = a.text("Calculando tamaños…", 14, MainActivity.MUTED, false);
        status.setGravity(Gravity.CENTER);
        page.addView(status, a.mw(a.dp(40)));
        Runnable back = dir.equals(root) ? a::showDashboard : () -> open(dir.getParentFile());
        a.setPage(page, back);

        new Thread(() -> {
            File[] list = dir.listFiles();
            List<File> children = new ArrayList<>();
            if (list != null) for (File f : list) children.add(f);
            Map<File, Long> sizes = new HashMap<>();
            int i = 0;
            for (File f : children) {
                i++;
                final String msg = "Calculando " + i + " de " + children.size() + "…";
                a.ui.post(() -> status.setText(msg));
                sizes.put(f, size(f));
            }
            children.sort((x, y) -> Long.compare(sizes.get(y), sizes.get(x)));
            a.ui.post(() -> render(dir, children, sizes, back));
        }).start();
    }

    private long size(File f) {
        Long c = cache.get(f.getAbsolutePath());
        if (c != null) return c;
        long s;
        if (f.isDirectory()) {
            s = 0;
            File[] l = f.listFiles();
            if (l != null) for (File x : l) s += size(x);
        } else s = f.length();
        cache.put(f.getAbsolutePath(), s);
        return s;
    }

    private void render(File dir, List<File> children, Map<File, Long> sizes, Runnable back) {
        LinearLayout page = a.page();
        page.addView(a.toolHeader("Analizador"));

        long total = 0;
        for (Long s : sizes.values()) total += s;

        String rel = dir.getAbsolutePath().replace(root.getAbsolutePath(), "");
        TextView path = a.text(rel.isEmpty() ? "Almacenamiento interno" : "Almacenamiento" + rel, 13, MainActivity.BLUE, false);
        page.addView(path, a.mw(a.dp(12)));
        TextView t = a.text(Junk.size(total), 32, Color.WHITE, true);
        page.addView(t, a.mw(a.dp(4)));
        page.addView(a.text(children.size() + " elementos · tocá una carpeta para entrar, mantené apretado para borrar",
                12, MainActivity.MUTED, false), a.mw(0));

        int shown = 0;
        for (File f : children) {
            if (shown++ >= 200) break;
            long s = sizes.get(f);
            int pct = total > 0 ? (int) (s * 100 / total) : 0;
            LinearLayout row = a.card();
            LinearLayout top = new LinearLayout(a);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(a.text(f.isDirectory() ? "📁" : "📄", 18, Color.WHITE, false));
            TextView name = a.text(f.getName(), 14, Color.WHITE, f.isDirectory());
            name.setSingleLine(true);
            name.setPadding(a.dp(8), 0, a.dp(8), 0);
            top.addView(name, a.weight());
            top.addView(a.text(Junk.size(s), 13, pct >= 25 ? MainActivity.ORANGE : MainActivity.GREEN, true));
            row.addView(top);
            row.addView(a.bar(Math.max(pct, 1), pct >= 25 ? MainActivity.ORANGE : MainActivity.BLUE), a.mw(a.dp(6)));
            if (f.isDirectory()) row.setOnClickListener(v -> open(f));
            row.setOnLongClickListener(v -> { confirmDelete(f, s, dir); return true; });
            page.addView(row, a.mw(a.dp(8)));
        }
        a.setPage(page, back);
    }

    private void confirmDelete(File f, long s, File current) {
        String name = f.getName().toLowerCase();
        if (f.getParentFile() != null && f.getParentFile().equals(root) && f.isDirectory()
                && (SystemCleaner.PROTECTED.contains(name))) {
            a.dialog().setTitle("Carpeta del sistema")
                    .setMessage("\"" + f.getName() + "\" es una carpeta principal del teléfono y no se puede borrar entera. "
                            + "Entrá y borrá lo que no necesites.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        a.dialog().setTitle("¿Borrar " + (f.isDirectory() ? "carpeta" : "archivo") + "?")
                .setMessage("\"" + f.getName() + "\" (" + Junk.size(s) + ")"
                        + (f.isDirectory() ? "\nSe borra con todo lo que tiene adentro." : "")
                        + "\n\nEsto no se puede deshacer.")
                .setPositiveButton("Borrar", (x, y) -> {
                    Junk.delete(f);
                    // invalidar tamaños de esta carpeta hacia arriba
                    cache.keySet().removeIf(k -> k.startsWith(f.getAbsolutePath()));
                    for (File p = current; p != null; p = p.getParentFile()) cache.remove(p.getAbsolutePath());
                    open(current);
                })
                .setNegativeButton("Cancelar", null).show();
    }
}
