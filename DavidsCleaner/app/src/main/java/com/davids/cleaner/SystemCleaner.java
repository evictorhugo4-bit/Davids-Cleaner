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

/** Limpiador del sistema: temporales, miniaturas, APKs, carpetas vacías, grandes. */
public final class SystemCleaner {

    private static final long LARGE = 100L * 1024 * 1024;
    private static final int MAX_DEPTH = 14;
    private static final Set<String> TEMP_EXT = new HashSet<>(Arrays.asList(
            "tmp", "temp", "log", "chck", "dmp", "crdownload", "part", "partial"));
    private static final Set<String> TEMP_NAMES = new HashSet<>(Arrays.asList(
            "thumbs.db", ".ds_store", "desktop.ini"));
    // Carpetas del sistema que nunca se borran aunque estén vacías
    static final Set<String> PROTECTED = new HashSet<>(Arrays.asList(
            "alarms", "android", "audiobooks", "dcim", "documents", "download", "movies",
            "music", "notifications", "pictures", "podcasts", "recordings", "ringtones"));

    public static class Result {
        public final Junk.Group cache = new Junk.Group("Caché de esta app", "Temporales propios de David's Cleaner", true);
        public final Junk.Group thumbs = new Junk.Group("Miniaturas", "Vistas previas de fotos (se regeneran solas)", true);
        public final Junk.Group temp = new Junk.Group("Temporales y registros", ".tmp, .log, descargas cortadas", true);
        public final Junk.Group trash = new Junk.Group("Papeleras olvidadas", "Carpetas .Trash de otras apps", true);
        public final Junk.Group apks = new Junk.Group("Instaladores APK", "APK descargados", true);
        public final Junk.Group empty = new Junk.Group("Carpetas vacías", "Carpetas sin nada adentro", true);
        public final Junk.Group large = new Junk.Group("Archivos grandes (+100 MB)", "Revisalos antes de borrar", false);

        public List<Junk.Group> groups() {
            List<Junk.Group> l = new ArrayList<>();
            for (Junk.Group g : Arrays.asList(cache, thumbs, temp, trash, apks, empty, large))
                if (!g.items.isEmpty()) l.add(g);
            return l;
        }
    }

    public static Result scan(Context ctx, boolean storageAccess, Junk.Progress p) {
        Result r = new Result();
        p.on("Caché de la app");
        addChildren(ctx.getCacheDir(), r.cache);
        addChildren(ctx.getExternalCacheDir(), r.cache);
        if (!storageAccess) return r;
        File root = Environment.getExternalStorageDirectory();
        walk(r, root, 0, p, false);
        return r;
    }

    private static void addChildren(File dir, Junk.Group g) {
        if (dir == null) return;
        File[] l = dir.listFiles();
        if (l != null) for (File f : l) g.add(f);
    }

    /** Devuelve true si la carpeta está vacía (recursivamente). */
    private static boolean walk(Result r, File dir, int depth, Junk.Progress p, boolean inThumbs) {
        if (depth > MAX_DEPTH) return false;
        String dn = dir.getName().toLowerCase(Locale.ROOT);
        if (depth == 1 && dn.equals("android")) return false; // datos de otras apps
        if (depth >= 1 && (dn.equals(".trash") || dn.startsWith(".trashed") || dn.equals(".recycle"))) {
            if (Junk.sizeOf(dir) > 0) { r.trash.add(dir); return false; }
        }
        boolean thumbsHere = inThumbs || dn.equals(".thumbnails");
        if (depth <= 2) p.on(dir.getName().isEmpty() ? "Almacenamiento" : dir.getName());

        File[] list = dir.listFiles();
        if (list == null) return false;
        boolean allEmpty = true;
        for (File f : list) {
            if (f.isDirectory()) {
                if (!walk(r, f, depth + 1, p, thumbsHere)) allEmpty = false;
            } else {
                allEmpty = false;
                classify(r, f, thumbsHere);
            }
        }
        // solo se marca la carpeta vacía de más arriba (borrarla borra las de adentro)
        if (allEmpty && depth >= 1 && !(depth == 1 && PROTECTED.contains(dn))) {
            r.empty.items.removeIf(i -> dir.equals(i.file.getParentFile()));
            r.empty.add(dir);
        }
        return allEmpty;
    }

    private static void classify(Result r, File f, boolean inThumbs) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        String ext = dot >= 0 ? n.substring(dot + 1) : "";
        if (inThumbs) r.thumbs.add(f);
        else if (TEMP_EXT.contains(ext) || TEMP_NAMES.contains(n)) r.temp.add(f);
        else if (ext.equals("apk")) r.apks.add(f);
        else if (f.length() >= LARGE) r.large.add(f);
    }

    private SystemCleaner() { }
}
