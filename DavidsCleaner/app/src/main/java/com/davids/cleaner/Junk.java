package com.davids.cleaner;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Modelo común: grupos de elementos a borrar y utilidades de borrado. */
public final class Junk {

    public interface Progress { void on(String msg); }

    public static class Item {
        public final File file;
        public final String title, sub;
        public final long size;
        public boolean checked;

        public Item(File f, String sub, boolean checked) {
            this.file = f;
            this.title = f.getName();
            this.sub = sub;
            this.size = sizeOf(f);
            this.checked = checked;
        }
    }

    public static class Group {
        public final String title, sub;
        public final boolean defaultChecked;
        public final List<Item> items = new ArrayList<>();
        public boolean expanded = false;

        public Group(String title, String sub, boolean defaultChecked) {
            this.title = title; this.sub = sub; this.defaultChecked = defaultChecked;
        }

        public Item add(File f) { return add(f, f.getParent()); }

        public Item add(File f, String sub) {
            Item i = new Item(f, sub, defaultChecked);
            items.add(i);
            return i;
        }

        public long size() { long t = 0; for (Item i : items) t += i.size; return t; }
        public long checkedSize() { long t = 0; for (Item i : items) if (i.checked) t += i.size; return t; }
        public int checkedCount() { int n = 0; for (Item i : items) if (i.checked) n++; return n; }
        public void setAll(boolean on) { for (Item i : items) i.checked = on; }
    }

    public static long checkedSize(List<Group> groups) {
        long t = 0; for (Group g : groups) t += g.checkedSize(); return t;
    }

    public static int checkedCount(List<Group> groups) {
        int n = 0; for (Group g : groups) n += g.checkedCount(); return n;
    }

    /** Borra todo lo marcado. Devuelve los bytes liberados. */
    public static long clean(List<Group> groups) {
        long freed = 0;
        for (Group g : groups)
            for (Item i : g.items)
                if (i.checked) freed += delete(i.file);
        return freed;
    }

    public static long sizeOf(File f) {
        if (f == null) return 0;
        if (!f.isDirectory()) return f.length();
        long t = 0;
        File[] list = f.listFiles();
        if (list != null) for (File c : list) t += sizeOf(c);
        return t;
    }

    /** Borra un archivo o carpeta completa. Devuelve los bytes liberados. */
    public static long delete(File f) {
        if (f == null || !f.exists()) return 0;
        long freed = 0;
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) for (File c : list) freed += delete(c);
            f.delete();
        } else {
            long len = f.length();
            if (f.delete()) freed += len;
        }
        return freed;
    }

    public static String size(long b) {
        if (b < 1024) return b + " B";
        double kb = b / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    private Junk() { }
}
