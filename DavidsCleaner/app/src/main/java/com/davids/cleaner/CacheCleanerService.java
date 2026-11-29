package com.davids.cleaner;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;

/**
 * Igual que SD Maid: abre la ficha de cada app en Ajustes y toca
 * "Almacenamiento" → "Borrar caché" automáticamente.
 * NUNCA toca "Borrar datos" ni "Borrar almacenamiento".
 */
public class CacheCleanerService extends AccessibilityService {

    public interface Listener { void onFinished(int ok, int skipped); }

    private static CacheCleanerService instance;
    private static final ArrayDeque<String> queue = new ArrayDeque<>();
    private static Listener listener;
    private static boolean running;

    private static final int STEP_STORAGE = 1, STEP_CLEAR = 2, STEP_DONE = 3;
    private final Handler h = new Handler(Looper.getMainLooper());
    private int step, scrolls, ok, skipped;

    public static boolean isEnabled(Context c) {
        if (instance != null) return true;
        String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        String me = new ComponentName(c, CacheCleanerService.class).flattenToString();
        return s != null && s.contains(me);
    }

    public static boolean start(List<String> pkgs, Listener l) {
        if (instance == null || pkgs.isEmpty()) return false;
        queue.clear();
        queue.addAll(pkgs);
        listener = l;
        running = true;
        instance.ok = 0;
        instance.skipped = 0;
        instance.next();
        return true;
    }

    @Override protected void onServiceConnected() { instance = this; }

    @Override public void onDestroy() { instance = null; running = false; super.onDestroy(); }

    @Override public void onInterrupt() { }

    private final Runnable timeout = () -> { skipped++; next(); };
    private final Runnable tick = this::tick;

    private void next() {
        h.removeCallbacksAndMessages(null);
        String pkg = queue.poll();
        if (pkg == null) { finish(); return; }
        step = STEP_STORAGE;
        scrolls = 0;
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NO_HISTORY);
        try { startActivity(i); } catch (Exception e) { skipped++; h.post(this::next); return; }
        h.postDelayed(timeout, 8000);
        h.postDelayed(tick, 900);
    }

    private void finish() {
        running = false;
        h.removeCallbacksAndMessages(null);
        Intent back = new Intent(this, MainActivity.class);
        back.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(back);
        Listener l = listener;
        listener = null;
        if (l != null) h.postDelayed(() -> l.onFinished(ok, skipped), 400);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (!running || step == STEP_DONE) return;
        h.removeCallbacks(tick);
        h.postDelayed(tick, 350); // espera a que la pantalla termine de dibujarse
    }

    private void tick() {
        if (!running) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || getPackageName().contentEquals(String.valueOf(root.getPackageName()))) return;

        if (step == STEP_STORAGE) {
            AccessibilityNodeInfo n = find(root, true);
            if (n != null && click(n)) { step = STEP_CLEAR; scrolls = 0; }
            else scroll(root);
        } else if (step == STEP_CLEAR) {
            AccessibilityNodeInfo n = find(root, false);
            if (n == null) { scroll(root); return; }
            AccessibilityNodeInfo target = clickable(n);
            step = STEP_DONE;
            if (target != null && target.isEnabled()) { target.performAction(AccessibilityNodeInfo.ACTION_CLICK); ok++; }
            else skipped++; // botón deshabilitado = no había caché
            h.removeCallbacks(timeout);
            h.postDelayed(this::next, 600);
        }
    }

    private void scroll(AccessibilityNodeInfo root) {
        if (scrolls >= 3) return;
        AccessibilityNodeInfo s = findScrollable(root);
        if (s != null) { scrolls++; s.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); }
    }

    // ── búsqueda de botones por texto (español e inglés) ──

    private static boolean isStorage(String t) {
        return t.length() < 40 && (t.startsWith("almacenamiento") || t.startsWith("storage")
                || t.equals("memoria") || t.startsWith("espacio de almacenamiento"));
    }

    private static boolean isClearCache(String t) {
        if (t.length() > 30 || !t.contains("cach")) return false;
        if (t.contains("datos") || t.contains("data")) return false; // seguridad extra
        return t.startsWith("borrar") || t.startsWith("vaciar") || t.startsWith("limpiar")
                || t.startsWith("eliminar") || t.startsWith("clear");
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo n, boolean storage) {
        if (n == null) return null;
        CharSequence cs = n.getText();
        if (cs != null) {
            String t = cs.toString().trim().toLowerCase(Locale.ROOT);
            if (storage ? isStorage(t) : isClearCache(t)) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = find(n.getChild(i), storage);
            if (r != null) return r;
        }
        return null;
    }

    private AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isScrollable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = findScrollable(n.getChild(i));
            if (r != null) return r;
        }
        return null;
    }

    private static AccessibilityNodeInfo clickable(AccessibilityNodeInfo n) {
        int depth = 0;
        while (n != null && !n.isClickable() && depth++ < 6) n = n.getParent();
        return n;
    }

    private static boolean click(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo c = clickable(n);
        return c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
}
