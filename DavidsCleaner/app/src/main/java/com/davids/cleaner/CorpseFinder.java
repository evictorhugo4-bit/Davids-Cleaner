package com.davids.cleaner;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Busca carpetas que dejaron apps que ya no están instaladas ("cadáveres"). */
public final class CorpseFinder {

    private static final Pattern PKG = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$");

    public static List<Junk.Group> scan(Context ctx, boolean storageAccess, Junk.Progress p) {
        List<Junk.Group> out = new ArrayList<>();
        if (!storageAccess) return out;

        p.on("Leyendo apps instaladas");
        Set<String> installed = new HashSet<>();
        PackageManager pm = ctx.getPackageManager();
        for (PackageInfo pi : pm.getInstalledPackages(PackageManager.MATCH_UNINSTALLED_PACKAGES))
            installed.add(pi.packageName.toLowerCase(Locale.ROOT));
        // Seguridad: si no podemos ver la lista completa de apps, no marcamos nada.
        if (installed.size() < 30) return out;

        File root = Environment.getExternalStorageDirectory();
        String[][] places = {
                {"Android/data", "Datos de apps desinstaladas"},
                {"Android/obb", "Archivos de juegos desinstalados"},
                {"Android/media", "Multimedia de apps desinstaladas"},
        };
        for (String[] pl : places) {
            p.on(pl[0]);
            Junk.Group g = new Junk.Group("Restos en " + pl[0], pl[1], true);
            File dir = new File(root, pl[0]);
            File[] list = dir.listFiles();
            if (list != null) for (File f : list) {
                String n = f.getName();
                if (f.isDirectory() && PKG.matcher(n).matches()
                        && !installed.contains(n.toLowerCase(Locale.ROOT)))
                    g.add(f, "App desinstalada: " + n);
            }
            if (!g.items.isEmpty()) out.add(g);
        }

        // Carpetas sueltas en la raíz con nombre de paquete (ej: com.empresa.app)
        p.on("Carpetas sueltas");
        Junk.Group loose = new Junk.Group("Carpetas sueltas de apps", "En la raíz del almacenamiento", true);
        File[] top = root.listFiles();
        if (top != null) for (File f : top) {
            String n = f.getName();
            int dots = n.length() - n.replace(".", "").length();
            if (f.isDirectory() && dots >= 2 && PKG.matcher(n).matches()
                    && !installed.contains(n.toLowerCase(Locale.ROOT)))
                loose.add(f, "App desinstalada: " + n);
        }
        if (!loose.items.isEmpty()) out.add(loose);
        return out;
    }

    private CorpseFinder() { }
}
