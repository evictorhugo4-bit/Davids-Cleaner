package com.davids.cleaner;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    // Paleta
    static final int BG = Color.parseColor("#0F1B2D");
    static final int CARD = Color.parseColor("#18263D");
    static final int CARD2 = Color.parseColor("#22344F");
    static final int GREEN = Color.parseColor("#2ECC71");
    static final int BLUE = Color.parseColor("#3DA5F4");
    static final int ORANGE = Color.parseColor("#F39C12");
    static final int RED = Color.parseColor("#E74C3C");
    static final int MUTED = Color.parseColor("#9FB3C8");

    final Handler ui = new Handler(Looper.getMainLooper());
    private float d;
    private Runnable backAction;       // qué hace el botón "atrás"
    Runnable onResumeOnce;             // se ejecuta al volver de Ajustes

    interface ScanJob { List<Junk.Group> run(Junk.Progress p); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = getResources().getDisplayMetrics().density;
        showDashboard();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (onResumeOnce != null) {
            Runnable r = onResumeOnce;
            onResumeOnce = null;
            ui.postDelayed(r, 300);
        }
    }

    @Override
    public void onBackPressed() {
        if (backAction != null) backAction.run();
        else super.onBackPressed();
    }

    // ═════════════════════════ PANEL PRINCIPAL ═════════════════════════

    void showDashboard() {
        LinearLayout root = page();
        root.addView(mainHeader());

        GaugeView gauge = new GaugeView(this);
        LinearLayout.LayoutParams gp = wrap();
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = dp(16);
        root.addView(gauge, gp);
        StatFs st = new StatFs(Environment.getDataDirectory().getPath());
        long total = st.getTotalBytes(), free = st.getAvailableBytes();
        float used = total > 0 ? (float) (total - free) / total : 0f;
        gauge.setTexts(Math.round(used * 100) + "%", "almacenamiento usado");
        gauge.setColor(used > 0.85f ? ORANGE : GREEN);
        gauge.animateTo(used);

        TextView info = text(Junk.size(free) + " libres de " + Junk.size(total), 14, MUTED, false);
        info.setGravity(Gravity.CENTER);
        root.addView(info, mw(dp(6)));

        TextView all = button("ESCANEAR TODO", GREEN);
        all.setOnClickListener(v -> withStorage(this::scanAll));
        root.addView(all, mw(dp(20)));

        TextView sec = text("HERRAMIENTAS", 12, MUTED, true);
        sec.setLetterSpacing(0.15f);
        root.addView(sec, mw(dp(24)));

        String[][] tools = {
                {"🧹", "Limpiador del sistema", "Temporales, miniaturas, APKs"},
                {"👻", "Restos de apps", "Lo que dejaron apps borradas"},
                {"📦", "Caché de apps", "Vacía la caché de otras apps"},
                {"👯", "Duplicados", "Fotos y archivos repetidos"},
                {"📊", "Analizador", "Qué ocupa más espacio"},
                {"📱", "Administrar apps", "Ver, abrir y desinstalar"},
                {"⏰", "Programador", "Limpieza automática"},
                {"⚡", "Liberar RAM", "Cierra apps en segundo plano"},
        };
        Runnable[] actions = {
                () -> withStorage(() -> runScan("Limpiador del sistema", p ->
                        SystemCleaner.scan(this, hasStorageAccess(), p).groups())),
                () -> withStorage(() -> runScan("Restos de apps", p ->
                        CorpseFinder.scan(this, hasStorageAccess(), p))),
                () -> new AppCacheScreen(this).show(),
                () -> withStorage(() -> runScan("Duplicados", p ->
                        Deduplicator.scan(hasStorageAccess(), p))),
                () -> withStorage(() -> new AnalyzerScreen(this).show()),
                () -> new AppControlScreen(this).show(),
                () -> new SchedulerScreen(this).show(),
                this::freeRam,
        };
        for (int i = 0; i < tools.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < i + 2; j++) {
                View c = toolCard(tools[j][0], tools[j][1], tools[j][2]);
                final Runnable a = actions[j];
                c.setOnClickListener(v -> a.run());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                if (j == i) lp.rightMargin = dp(6); else lp.leftMargin = dp(6);
                row.addView(c, lp);
            }
            root.addView(row, mw(dp(12)));
        }

        root.addView(ramCard(), mw(dp(16)));
        setPage(root, null);
    }

    private View toolCard(String emoji, String title, String sub) {
        LinearLayout c = card();
        c.addView(text(emoji, 26, Color.WHITE, false));
        c.addView(text(title, 15, Color.WHITE, true), mw(dp(6)));
        c.addView(text(sub, 12, MUTED, false), mw(dp(2)));
        pressEffect(c);
        return c;
    }

    private View ramCard() {
        LinearLayout card = card();
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        int pct = mi.totalMem > 0 ? (int) ((mi.totalMem - mi.availMem) * 100 / mi.totalMem) : 0;
        LinearLayout row = new LinearLayout(this);
        row.addView(text("Memoria RAM", 15, Color.WHITE, true), weight());
        row.addView(text(pct + "%", 15, pct > 80 ? ORANGE : GREEN, true));
        card.addView(row);
        card.addView(bar(pct, pct > 80 ? ORANGE : GREEN), mw(dp(8)));
        card.addView(text(Junk.size(mi.availMem) + " libres de " + Junk.size(mi.totalMem), 12, MUTED, false), mw(dp(4)));
        return card;
    }

    private void scanAll() {
        runScan("Escaneo completo", p -> {
            List<Junk.Group> l = new ArrayList<>(SystemCleaner.scan(this, hasStorageAccess(), p).groups());
            l.addAll(CorpseFinder.scan(this, hasStorageAccess(), p));
            return l;
        });
    }

    // ═════════════════════════ PERMISOS ═════════════════════════

    boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    /** Ejecuta la acción; si falta el permiso de archivos, lo pide primero. */
    void withStorage(Runnable then) {
        if (hasStorageAccess()) { then.run(); return; }
        dialog().setTitle("Permiso de archivos")
                .setMessage("Para revisar tu almacenamiento, David's Cleaner necesita acceso a tus archivos. "
                        + "Nunca se borra nada sin que vos lo confirmes.")
                .setPositiveButton("Dar permiso", (x, y) -> {
                    if (Build.VERSION.SDK_INT >= 30) {
                        onResumeOnce = () -> { if (hasStorageAccess()) then.run(); };
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                        }
                    } else {
                        pendingAfterPermission = then;
                        requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
                    }
                })
                .setNegativeButton("Ahora no", null).show();
    }

    private Runnable pendingAfterPermission;

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == 7 && pendingAfterPermission != null && hasStorageAccess()) pendingAfterPermission.run();
        pendingAfterPermission = null;
    }

    // ═════════════════════════ FLUJO: ESCANEAR → RESULTADOS → LIMPIAR ═════════════════════════

    void runScan(String title, ScanJob job) {
        LinearLayout root = page();
        root.addView(toolHeader(title));
        GaugeView gauge = new GaugeView(this);
        LinearLayout.LayoutParams gp = wrap();
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = dp(40);
        root.addView(gauge, gp);
        gauge.setTexts("…", "analizando");
        gauge.setSpinning(true);
        TextView status = text("Analizando…", 14, MUTED, false);
        status.setGravity(Gravity.CENTER);
        root.addView(status, mw(dp(24)));
        final boolean[] cancelled = {false};
        setPage(root, () -> { cancelled[0] = true; showDashboard(); });

        new Thread(() -> {
            long t0 = System.currentTimeMillis();
            List<Junk.Group> groups = job.run(msg -> ui.post(() -> status.setText(msg)));
            long wait = 1200 - (System.currentTimeMillis() - t0);
            if (wait > 0) try { Thread.sleep(wait); } catch (InterruptedException ignored) { }
            ui.post(() -> {
                gauge.setSpinning(false);
                if (!cancelled[0]) showResults(title, groups);
            });
        }).start();
    }

    void showResults(String title, List<Junk.Group> groups) {
        LinearLayout root = page();
        root.addView(toolHeader(title));

        TextView total = text("", 38, Color.WHITE, true);
        total.setGravity(Gravity.CENTER);
        root.addView(total, mw(dp(16)));
        TextView sub = text("", 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub, mw(0));
        Runnable refresh = () -> {
            total.setText(Junk.size(Junk.checkedSize(groups)));
            sub.setText(Junk.checkedCount(groups) + " elementos seleccionados");
        };
        refresh.run();

        if (groups.isEmpty()) {
            TextView ok = text("✨ ¡Todo limpio! No encontramos nada para borrar.", 16, GREEN, true);
            ok.setGravity(Gravity.CENTER);
            root.addView(ok, mw(dp(30)));
            TextView back = button("VOLVER", BLUE);
            back.setOnClickListener(v -> showDashboard());
            root.addView(back, mw(dp(24)));
            setPage(root, this::showDashboard);
            return;
        }

        TextView hint = text("Tocá un grupo para ver los archivos uno por uno.", 12, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint, mw(dp(6)));

        for (Junk.Group g : groups) root.addView(groupView(g, refresh), mw(dp(10)));

        TextView clean = button("LIMPIAR", GREEN);
        clean.setOnClickListener(v -> confirmClean(title, groups));
        root.addView(clean, mw(dp(20)));
        setPage(root, this::showDashboard);
    }

    private View groupView(Junk.Group g, Runnable refreshTotal) {
        LinearLayout box = card();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        CheckBox cb = checkbox(g.checkedCount() == g.items.size());
        head.addView(cb);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(dp(6), 0, dp(6), 0);
        txt.addView(text(g.title, 15, Color.WHITE, true));
        TextView meta = text("", 12, MUTED, false);
        txt.addView(meta);
        head.addView(txt, weight());
        TextView sz = text("", 14, g.defaultChecked ? GREEN : ORANGE, true);
        head.addView(sz);
        TextView arrow = text(" ▾", 16, MUTED, false);
        head.addView(arrow);
        box.addView(head);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setVisibility(View.GONE);
        box.addView(list);

        Runnable refresh = () -> {
            meta.setText(g.sub + " · " + g.checkedCount() + "/" + g.items.size());
            sz.setText(Junk.size(g.checkedSize()));
            refreshTotal.run();
        };
        refresh.run();

        List<CheckBox> itemBoxes = new ArrayList<>();
        cb.setOnClickListener(v -> {
            g.setAll(cb.isChecked());
            for (CheckBox ib : itemBoxes) ib.setChecked(cb.isChecked());
            refresh.run();
        });

        head.setOnClickListener(v -> {
            g.expanded = !g.expanded;
            arrow.setText(g.expanded ? " ▴" : " ▾");
            if (g.expanded && list.getChildCount() == 0) {
                int max = Math.min(g.items.size(), 150);
                for (int i = 0; i < max; i++) {
                    Junk.Item it = g.items.get(i);
                    LinearLayout r = new LinearLayout(this);
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setPadding(0, dp(6), 0, 0);
                    CheckBox icb = checkbox(it.checked);
                    itemBoxes.add(icb);
                    icb.setOnCheckedChangeListener((b2, on) -> {
                        it.checked = on;
                        cb.setChecked(g.checkedCount() == g.items.size());
                        refresh.run();
                    });
                    r.addView(icb);
                    LinearLayout t2 = new LinearLayout(this);
                    t2.setOrientation(LinearLayout.VERTICAL);
                    t2.setPadding(dp(4), 0, dp(6), 0);
                    TextView name = text(it.title, 13, Color.WHITE, false);
                    name.setSingleLine(true);
                    name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                    t2.addView(name);
                    TextView path = text(it.sub, 11, MUTED, false);
                    path.setSingleLine(true);
                    path.setEllipsize(android.text.TextUtils.TruncateAt.START);
                    t2.addView(path);
                    r.addView(t2, weight());
                    r.addView(text(Junk.size(it.size), 12, MUTED, false));
                    r.setOnClickListener(x -> icb.toggle());
                    list.addView(r);
                }
                if (g.items.size() > max)
                    list.addView(text("…y " + (g.items.size() - max) + " más", 12, MUTED, false));
            }
            list.setVisibility(g.expanded ? View.VISIBLE : View.GONE);
        });
        return box;
    }

    private void confirmClean(String title, List<Junk.Group> groups) {
        if (Junk.checkedCount(groups) == 0) return;
        dialog().setTitle("¿Limpiar ahora?")
                .setMessage("Se van a borrar " + Junk.checkedCount(groups) + " elementos ("
                        + Junk.size(Junk.checkedSize(groups)) + ").\nEsto no se puede deshacer.")
                .setPositiveButton("Limpiar", (x, y) -> doClean(title, groups))
                .setNegativeButton("Cancelar", null).show();
    }

    private void doClean(String title, List<Junk.Group> groups) {
        LinearLayout root = page();
        root.addView(toolHeader(title));
        GaugeView gauge = new GaugeView(this);
        LinearLayout.LayoutParams gp = wrap();
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = dp(40);
        root.addView(gauge, gp);
        gauge.setTexts("🧹", "limpiando…");
        gauge.setSpinning(true);
        setPage(root, () -> { });
        new Thread(() -> {
            long freed = Junk.clean(groups);
            try { Thread.sleep(900); } catch (InterruptedException ignored) { }
            ui.post(() -> { gauge.setSpinning(false); showDone(title, "Liberaste " + Junk.size(freed)); });
        }).start();
    }

    void showDone(String title, String message) {
        LinearLayout root = page();
        root.addView(toolHeader(title));
        ImageView face = avatar(150);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(dp(150), dp(150));
        fp.gravity = Gravity.CENTER_HORIZONTAL;
        fp.topMargin = dp(40);
        root.addView(face, fp);
        face.setScaleX(0.3f);
        face.setScaleY(0.3f);
        face.animate().scaleX(1f).scaleY(1f).setDuration(450)
                .setInterpolator(new android.view.animation.OvershootInterpolator()).start();
        TextView ok = text("¡David dejó todo limpio! ✓", 16, Color.WHITE, true);
        ok.setGravity(Gravity.CENTER);
        root.addView(ok, mw(dp(16)));
        TextView t = text(message, 24, GREEN, true);
        t.setGravity(Gravity.CENTER);
        root.addView(t, mw(dp(24)));
        TextView back = button("VOLVER AL INICIO", BLUE);
        back.setOnClickListener(v -> showDashboard());
        root.addView(back, mw(dp(28)));
        setPage(root, this::showDashboard);
    }

    // ═════════════════════════ RAM ═════════════════════════

    private void freeRam() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo before = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(before);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        int n = 0;
        for (ResolveInfo ri : getPackageManager().queryIntentActivities(launcher, 0)) {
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
            dialog().setTitle("RAM optimizada")
                    .setMessage("Se cerraron procesos en segundo plano de " + closed + " apps.\n"
                            + (gained > 0 ? "Memoria recuperada: " + Junk.size(gained) : "La memoria ya estaba en buen estado."))
                    .setPositiveButton("OK", (x, y) -> showDashboard()).show();
        }, 800);
    }

    // ═════════════════════════ AYUDANTES DE INTERFAZ ═════════════════════════

    LinearLayout page() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(22), dp(18), dp(28));
        return l;
    }

    void setPage(View content, Runnable back) {
        backAction = back;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        sv.addView(content);
        sv.setAlpha(0f);
        setContentView(sv);
        sv.animate().alpha(1f).setDuration(220).start();
    }

    private View mainHeader() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER);
        h.addView(avatar(64));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(14), 0, 0, 0);
        TextView title = text("DAVID'S CLEANER", 22, Color.WHITE, true);
        title.setLetterSpacing(0.08f);
        t.addView(title);
        t.addView(text("el limpiador de David", 13, GREEN, false));
        h.addView(t);
        return h;
    }

    /** Foto de David, redonda y con borde verde. */
    ImageView avatar(int sizeDp) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.david);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(GREEN);
        iv.setBackground(ring);
        int pad = Math.max(dp(2), dp(sizeDp) / 30);
        iv.setPadding(pad, pad, pad, pad);
        iv.setClipToOutline(true);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        // la imagen también redonda (por dentro del borde)
        iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setOval(0, 0, v.getWidth(), v.getHeight());
            }
        });
        return iv;
    }

    View toolHeader(String title) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text("←", 26, Color.WHITE, true);
        back.setPadding(0, 0, dp(14), 0);
        back.setOnClickListener(v -> onBackPressed());
        h.addView(back);
        h.addView(text(title, 20, Color.WHITE, true), weight());
        return h;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(16));
        c.setBackground(g);
        return c;
    }

    TextView button(String label, int color) {
        TextView b = text(label, 16, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setLetterSpacing(0.1f);
        b.setPadding(dp(12), dp(15), dp(12), dp(15));
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(30));
        b.setBackground(g);
        b.setClickable(true);
        pressEffect(b);
        return b;
    }

    void pressEffect(View v) {
        v.setClickable(true);
        v.setOnTouchListener((x, e) -> {
            int a = e.getAction();
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start();
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1f).scaleY(1f).setDuration(80).start();
            return false;
        });
    }

    TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    CheckBox checkbox(boolean on) {
        CheckBox cb = new CheckBox(this);
        cb.setChecked(on);
        cb.setButtonTintList(ColorStateList.valueOf(GREEN));
        return cb;
    }

    ProgressBar bar(int pct, int color) {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(pct);
        bar.setProgressTintList(ColorStateList.valueOf(color));
        return bar;
    }

    AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert);
    }

    LinearLayout.LayoutParams mw(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = top;
        return p;
    }

    LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    int dp(int v) { return (int) (v * d); }
}
