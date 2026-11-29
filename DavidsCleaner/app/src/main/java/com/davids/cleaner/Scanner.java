package com.davids.cleaner;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Busca archivos basura y los agrupa por categoría. */
public class Scanner {

    public interface Progress { void onFolder(String name); }

    public static class Category {
        public final String title, subtitle;
        public final List<File> files = new ArrayList<>();
        public final List<File> emptyDirs = new ArrayList<>();
        public long bytes = 0;
        public boolean checked;

        Category(String title, String subtitle, boolean checked) {
            this.title = title; this.subtitle = subtitle; this.checked = checked;
        }
        public int count() { return files.size() + emptyDirs.size(); }
        void add(File f) { files.add(f); bytes += f.length(); }
    }

    public final Category cache    = new Category("Caché", "Archivos temporales de esta app", true);
    public final Category thumbs   = new Category("Miniaturas", "Vistas previas de fotos (se regeneran solas)", true);
    public final Category temp     = new Category("Temporales y registros", "Archivos .tmp, .log y similares", true);
    public final Category apks     = new Category("Instaladores APK", "APK descargados que ya no hacen falta", true);
    public final Category empty    = new Category("Carpetas vacías", "Carpetas sin nada adentro", true);
    public final Category large    = new Category("Archivos grandes (+100 MB)", "Revisalos antes de borrar", false);

    public List<Category> all() {
        return Arrays.asList(cache, thumbs, temp, apks, empty, large);
    }

    private static final long LARGE = 100L * 1024 * 1024;
    private static final int MAX_DEPTH = 12;
    private static final Set<String> TEMP_EXT = new HashSet<>(Arrays.asList(
            "tmp", "temp", "log", "chck", "dmp"));
    // Carpetas del sistema que nunca se borran aunque estén vacías
    private static final Set<String> PROTECTED = new HashSet<>(Arrays.asList(
            "alarms", "android", "audiobooks", "dcim", "documents", "download", "movies",
            "music", "notifications", "pictures", "podcasts", "recordings", "ringtones"));

    private final Context ctx;
    private File root;

    public Scanner(Context ctx) { this.ctx = ctx; }

    public void scan(boolean storageAccess, Progress p) {
        // 1) Caché propia (siempre se puede)
        p.onFolder("Caché de la app");
        collectAll(ctx.getCacheDir(), cache);
        if (ctx.getExternalCacheDir() != null) collectAll(ctx.getExternalCacheDir(), cache);

        if (!storageAccess) return;

        // 2) Almacenamiento compartido
        root = Environment.getExternalStorageDirectory();
        walk(root, 0, p, false);
    }

    /** Devuelve true si la carpeta quedó vacía (para detectar carpetas vacías). */
    private boolean walk(File dir, int depth, Progress p, boolean inThumbs) {
        if (depth > MAX_DEPTH) return false;
        String dn = dir.getName().toLowerCase(Locale.ROOT);
        // Android/data y Android/obb no son accesibles en Android 11+ y son de otras apps
        if (depth == 1 && dn.equals("android")) return false;
        boolean thumbsHere = inThumbs || dn.equals(".thumbnails");

        if (depth <= 2) p.onFolder(dir.getName().isEmpty() ? "Almacenamiento" : dir.getName());

        File[] list = dir.listFiles();
        if (list == null) return false;
        boolean allEmpty = true;
        for (File f : list) {
            if (f.isDirectory()) {
                boolean subEmpty = walk(f, depth + 1, p, thumbsHere);
                if (!subEmpty) allEmpty = false;
            } else {
                allEmpty = false;
                classify(f, thumbsHere);
            }
        }
        if (allEmpty && depth >= 1 && !(depth == 1 && PROTECTED.contains(dn))) {
            empty.emptyDirs.add(dir);
        }
        return allEmpty;
    }

    private void classify(File f, boolean inThumbs) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        String ext = dot >= 0 ? n.substring(dot + 1) : "";
        long len = f.length();

        if (inThumbs) thumbs.add(f);
        else if (TEMP_EXT.contains(ext) || n.equals("thumbs.db") || n.equals(".ds_store")) temp.add(f);
        else if (ext.equals("apk")) apks.add(f);
        else if (len >= LARGE) large.add(f);
    }

    private void collectAll(File dir, Category c) {
        if (dir == null) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (f.isDirectory()) collectAll(f, c);
            else c.add(f);
        }
    }

    /** Borra lo marcado. Devuelve los bytes liberados. */
    public long clean() {
        long freed = 0;
        for (Category c : all()) {
            if (!c.checked) continue;
            for (File f : c.files) {
                long len = f.length();
                if (f.delete()) freed += len;
            }
            // carpetas vacías: ya están ordenadas de la más profunda a la menos profunda
            for (File d : c.emptyDirs) d.delete();
        }
        return freed;
    }

    public long totalChecked() {
        long t = 0;
        for (Category c : all()) if (c.checked) t += c.bytes;
        return t;
    }

    public static String size(long b) {
        if (b < 1024) return b + " B";
        double kb = b / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }
}
