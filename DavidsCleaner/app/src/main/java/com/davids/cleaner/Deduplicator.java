package com.davids.cleaner;

import android.os.Environment;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Busca archivos idénticos (mismo contenido byte a byte, comparado por huella MD5). */
public final class Deduplicator {

    private static final long MIN_SIZE = 4 * 1024; // ignora archivos muy chicos
    private static final int MAX_GROUPS = 400;

    public static List<Junk.Group> scan(boolean storageAccess, Junk.Progress p) {
        List<Junk.Group> out = new ArrayList<>();
        if (!storageAccess) return out;

        // 1) agrupar por tamaño
        Map<Long, List<File>> bySize = new HashMap<>();
        walk(Environment.getExternalStorageDirectory(), 0, bySize, p);

        // 2) dentro de cada tamaño, comparar huella rápida y luego completa
        int checked = 0, total = 0;
        for (List<File> l : bySize.values()) if (l.size() > 1) total++;
        DateFormat df = DateFormat.getDateInstance(DateFormat.SHORT);

        for (List<File> same : bySize.values()) {
            if (same.size() < 2) continue;
            checked++;
            if (checked % 20 == 0) p.on("Comparando " + checked + " de " + total);

            Map<String, List<File>> byQuick = groupBy(same, true);
            for (List<File> q : byQuick.values()) {
                if (q.size() < 2) continue;
                Map<String, List<File>> byFull = groupBy(q, false);
                for (List<File> dup : byFull.values()) {
                    if (dup.size() < 2) continue;
                    // el más antiguo queda como original (desmarcado)
                    dup.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                    Junk.Group g = new Junk.Group(dup.get(0).getName(),
                            dup.size() + " copias · " + Junk.size(dup.get(0).length()) + " c/u", true);
                    for (int i = 0; i < dup.size(); i++) {
                        File f = dup.get(i);
                        Junk.Item it = g.add(f, (i == 0 ? "ORIGINAL · " : "")
                                + f.getParent() + " · " + df.format(new Date(f.lastModified())));
                        it.checked = i > 0;
                    }
                    out.add(g);
                    if (out.size() >= MAX_GROUPS) return sortBySaving(out);
                }
            }
        }
        return sortBySaving(out);
    }

    private static List<Junk.Group> sortBySaving(List<Junk.Group> l) {
        l.sort((a, b) -> Long.compare(b.checkedSize(), a.checkedSize()));
        return l;
    }

    private static void walk(File dir, int depth, Map<Long, List<File>> bySize, Junk.Progress p) {
        if (depth > 14) return;
        String n = dir.getName();
        if (depth == 1 && n.equalsIgnoreCase("Android")) return;
        if (depth >= 1 && n.startsWith(".")) return; // carpetas ocultas (miniaturas, cachés)
        if (depth <= 2) p.on("Buscando en " + (n.isEmpty() ? "almacenamiento" : n));
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (f.isDirectory()) walk(f, depth + 1, bySize, p);
            else if (f.length() >= MIN_SIZE)
                bySize.computeIfAbsent(f.length(), k -> new ArrayList<>()).add(f);
        }
    }

    private static Map<String, List<File>> groupBy(List<File> files, boolean quick) {
        Map<String, List<File>> m = new HashMap<>();
        for (File f : files) {
            String h = quick ? quickHash(f) : fullHash(f);
            if (h != null) m.computeIfAbsent(h, k -> new ArrayList<>()).add(f);
        }
        return m;
    }

    /** Huella de los primeros y últimos 16 KB. */
    private static String quickHash(File f) {
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] buf = new byte[16 * 1024];
            int n = raf.read(buf);
            if (n > 0) md.update(buf, 0, n);
            long len = raf.length();
            if (len > buf.length * 2L) {
                raf.seek(len - buf.length);
                n = raf.read(buf);
                if (n > 0) md.update(buf, 0, n);
            }
            return hex(md.digest());
        } catch (Exception e) { return null; }
    }

    private static String fullHash(File f) {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] buf = new byte[256 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return hex(md.digest());
        } catch (Exception e) { return null; }
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    private Deduplicator() { }
}
