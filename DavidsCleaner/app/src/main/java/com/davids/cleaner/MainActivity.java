package com.davids.cleaner;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

public class MainActivity extends Activity {

    // Paleta
    static final int BG = Color.parseColor("#0F1B2D");
    static final int CARD = Color.parseColor("#18263D");
    static final int GREEN = Color.parseColor("#2ECC71");
    static final int BLUE = Color.parseColor("#3DA5F4");
    static final int ORANGE = Color.parseColor("#F39C12");
    static final int MUTED = Color.parseColor("#9FB3C8");

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Scanner scanner;
    private float d; // densidad de pantalla
    private boolean waitingPermission = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = getResources().getDisplayMetrics().density;
        showHome();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Volvió de la pantalla de permisos: arrancamos el análisis
        if (waitingPermission) {
            waitingPermission = false;
            startScan();
        }
    }

    // ───────────────────────── PANTALLA PRINCIPAL ─────────────────────────

    private void showHome() {
        LinearLayout root = page();

        root.addView(header());

        GaugeView gauge = new GaugeView(this);
        LinearLayout.LayoutParams gp = wrap();
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = dp(24);
        root.addView(gauge, gp);

        StatFs st = new StatFs(Environment.getDataDirectory().getPath());
        long total = st.getTotalBytes(), free = st.getAvailableBytes();
        float used = total > 0 ? (float) (total - free) / total : 0f;
        gauge.setTexts(Math.round(used * 100) + "%", "almacenamiento usado");
        gauge.setColor(used > 0.85f ? ORANGE : GREEN);
        gauge.animateTo(used);

        TextView info = text(Scanner.size(free) + " libres de " + Scanner.size(total), 15, MUTED, false);
        info.setGravity(Gravity.CENTER);
        root.addView(info, matchWrap(dp(8)));

        root.addView(ramCard(), matchWrap(dp(24)));

        View scan = bigButton("ANALIZAR", GREEN);
        scan.setOnClickListener(v -> askPermissionThenScan());
        root.addView(scan, matchWrap(dp(28)));

        View ram = bigButton("LIBERAR RAM", BLUE);
        ram.setOnClickListener(v -> freeRam());
        root.addView(ram, matchWrap(dp(12)));

        TextView about = text("¿Qué limpia esta app?", 14, MUTED, false);
        about.setGravity(Gravity.CENTER);
        about.setPadding(0, dp(18), 0, dp(8));
        about.setOnClickListener(v -> showAbout());
        root.addView(about, matchWrap(0));

        setPage(root);
    }

    private View ramCard() {
        LinearLayout card = card();
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        int pct = mi.totalMem > 0 ? (int) ((mi.totalMem - mi.availMem) * 100 / mi.totalMem) : 0;

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView t = text("Memoria RAM", 16, Color.WHITE, true);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(text(pct + "%", 16, pct > 80 ? ORANGE : GREEN, true));
        card.addView(row);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(pct);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(pct > 80 ? ORANGE : GREEN));
        card.addView(bar, matchWrap(dp(8)));

        card.addView(text(Scanner.size(mi.availMem) + " libres de " + Scanner.size(mi.totalMem),
                13, MUTED, false), matchWrap(dp(4)));
        return card;
    }

    // ───────────────────────── PERMISOS ─────────────────────────

    private boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void askPermissionThenScan() {
        if (hasStorageAccess()) { startScan(); return; }

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Permiso de archivos")
                .setMessage("Para buscar archivos basura en tu teléfono, David's Cleaner necesita "
                        + "acceso a tus archivos. No se borra nada sin que vos lo confirmes.")
                .setPositiveButton("Dar permiso", (x, y) -> {
                    if (Build.VERSION.SDK_INT >= 30) {
                        waitingPermission = true;
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                        }
                    } else {
                        requestPermissions(new String[]{
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
                    }
                })
                .setNegativeButton("Solo caché", (x, y) -> startScan())
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == 7) startScan();
    }

    // ───────────────────────── ESCANEO ─────────────────────────

    private void startScan() {
        LinearLayout root = page();
        root.addView(header());

        GaugeView gauge = new GaugeView(this);
        LinearLayout.LayoutParams gp = wrap();
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = dp(40);
        root.addView(gauge, gp);
        gauge.setTexts("0 B", "basura encontrada");
        gauge.setSpinning(true);

        TextView status = text("Analizando…", 15, MUTED, false);
        status.setGravity(Gravity.CENTER);
        root.addView(status, matchWrap(dp(24)));
        setPage(root);

        scanner = new Scanner(this);
        final boolean access = hasStorageAccess();
        new Thread(() -> {
            long t0 = System.currentTimeMillis();
            scanner.scan(access, name -> ui.post(() -> {
                status.setText("Analizando: " + name);
                gauge.setTexts(Scanner.size(sumAll()), "basura encontrada");
            }));
            // mínimo 1.5 s para que se vea la animación
            long wait = 1500 - (System.currentTimeMillis() - t0);
            if (wait > 0) try { Thread.sleep(wait); } catch (InterruptedException ignored) { }
            ui.post(() -> { gauge.setSpinning(false); showResults(access); });
        }).start();
    }

    private long sumAll() {
        long t = 0;
        for (Scanner.Category c : scanner.all()) t += c.bytes;
        return t;
    }

    // ───────────────────────── RESULTADOS ─────────────────────────

    private void showResults(boolean access) {
        LinearLayout root = page();
        root.addView(header());

        TextView total = text("", 40, Color.WHITE, true);
        total.setGravity(Gravity.CENTER);
        root.addView(total, matchWrap(dp(20)));
        TextView sub = text("seleccionados para limpiar", 14, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub, matchWrap(0));

        Runnable refresh = () -> total.setText(Scanner.size(scanner.totalChecked()));
        refresh.run();

        if (!access) {
            TextView warn = text("Sin permiso de archivos solo se analizó la caché de la app.",
                    13, ORANGE, false);
            warn.setGravity(Gravity.CENTER);
            root.addView(warn, matchWrap(dp(10)));
        }

        for (Scanner.Category c : scanner.all()) {
            if (c.count() == 0) continue;
            root.addView(categoryRow(c, refresh), matchWrap(dp(12)));
        }

        if (sumAll() == 0 && scanner.empty.count() == 0) {
            TextView ok = text("✨ ¡Tu teléfono está limpio! No encontramos basura.", 16, GREEN, true);
            ok.setGravity(Gravity.CENTER);
            root.addView(ok, matchWrap(dp(30)));
            View back = bigButton("VOLVER", BLUE);
            back.setOnClickListener(v -> showHome());
            root.addView(back, matchWrap(dp(24)));
        } else {
            View clean = bigButton("LIMPIAR", GREEN);
            clean.setOnClickListener(v -> confirmClean());
            root.addView(clean, matchWrap(dp(24)));
            View back = bigButton("CANCELAR", CARD);
            back.setOnClickListener(v -> showHome());
            root.addView(back, matchWrap(dp(10)));
        }
        setPage(root);
    }

    private View categoryRow(Scanner.Category c, Runnable refresh) {
        LinearLayout card = card();
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);

        CheckBox cb = new CheckBox(this);
        cb.setChecked(c.checked);
        cb.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));
        cb.setOnCheckedChangeListener((v, on) -> { c.checked = on; refresh.run(); });
        card.addView(cb);

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(dp(8), 0, dp(8), 0);
        txt.addView(text(c.title, 16, Color.WHITE, true));
        txt.addView(text(c.subtitle + " · " + c.count() + (c.count() == 1 ? " elemento" : " elementos"),
                12, MUTED, false));
        card.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        card.addView(text(Scanner.size(c.bytes), 15, c == scanner.large ? ORANGE : GREEN, true));
        card.setOnClickListener(v -> cb.toggle());
        return card;
    }

    private void confirmClean() {
        String msg = "Se van a borrar " + Scanner.size(scanner.totalChecked()) + ". Esto no se puede deshacer.";
        if (scanner.large.checked) msg += "\n\nOjo: marcaste \"Archivos grandes\" (pueden ser videos o fotos tuyas).";
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("¿Limpiar ahora?")
                .setMessage(msg)
                .setPositiveButton("Limpiar", (x, y) -> doClean())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void doClean() {
        LinearLayout root = page();
        root.addView(header());
        GaugeView gauge = new GaugeView(this);
        LinearLayout.LayoutParams gp = wrap();
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = dp(40);
        root.addView(gauge, gp);
        gauge.setTexts("🧹", "limpiando…");
        gauge.setSpinning(true);
        setPage(root);

        new Thread(() -> {
            long freed = scanner.clean();
            try { Thread.sleep(1200); } catch (InterruptedException ignored) { }
            ui.post(() -> { gauge.setSpinning(false); showDone(freed); });
        }).start();
    }

    private void showDone(long freed) {
        LinearLayout root = page();
        root.addView(header());

        GaugeView gauge = new GaugeView(this);
        LinearLayout.LayoutParams gp = wrap();
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = dp(40);
        root.addView(gauge, gp);
        gauge.setTexts("✓", "¡listo!");
        gauge.animateTo(1f);

        TextView t = text("Liberaste " + Scanner.size(freed), 26, GREEN, true);
        t.setGravity(Gravity.CENTER);
        root.addView(t, matchWrap(dp(24)));

        View back = bigButton("VOLVER AL INICIO", BLUE);
        back.setOnClickListener(v -> showHome());
        root.addView(back, matchWrap(dp(30)));
        setPage(root);
    }

    // ───────────────────────── RAM ─────────────────────────

    private void freeRam() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo before = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(before);

        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = getPackageManager().queryIntentActivities(launcher, 0);
        int n = 0;
        for (ResolveInfo ri : apps) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            am.killBackgroundProcesses(pkg);
            n++;
        }
        final int closed = n;
        ui.postDelayed(() -> {
            ActivityManager.MemoryInfo after = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(after);
            long gained = Math.max(0, after.availMem - before.availMem);
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("RAM optimizada")
                    .setMessage("Se cerraron procesos en segundo plano de " + closed + " apps.\n"
                            + (gained > 0 ? "Memoria recuperada: " + Scanner.size(gained) : "La memoria ya estaba en buen estado."))
                    .setPositiveButton("OK", (x, y) -> showHome())
                    .show();
        }, 800);
    }

    private void showAbout() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("David's Cleaner")
                .setMessage("Busca y borra:\n\n"
                        + "• Caché de esta app\n"
                        + "• Miniaturas de fotos (.thumbnails)\n"
                        + "• Archivos temporales y registros (.tmp, .log)\n"
                        + "• Instaladores APK descargados\n"
                        + "• Carpetas vacías\n"
                        + "• Archivos grandes (desmarcados por defecto)\n\n"
                        + "Android no deja que ninguna app borre la caché interna de otras apps "
                        + "(desde Android 6). Para eso andá a Ajustes › Aplicaciones › [app] › Almacenamiento.")
                .setPositiveButton("Entendido", null)
                .show();
    }

    // ───────────────────────── AYUDANTES DE UI ─────────────────────────

    private LinearLayout page() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(28), dp(20), dp(28));
        return l;
    }

    private void setPage(LinearLayout content) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        sv.addView(content);
        sv.setAlpha(0f);
        setContentView(sv);
        sv.animate().alpha(1f).setDuration(250).start();
    }

    private View header() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = text("DAVID'S CLEANER", 24, Color.WHITE, true);
        title.setLetterSpacing(0.08f);
        h.addView(title);
        h.addView(text("el limpiador de David", 13, GREEN, false));
        return h;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(16));
        c.setBackground(g);
        return c;
    }

    private View bigButton(String label, int color) {
        TextView b = text(label, 17, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setLetterSpacing(0.1f);
        b.setPadding(0, dp(16), 0, dp(16));
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(30));
        b.setBackground(g);
        b.setClickable(true);
        b.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start(); break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(80).start(); break;
            }
            return false;
        });
        return b;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout.LayoutParams matchWrap(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = top;
        return p;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int v) { return (int) (v * d); }
}
