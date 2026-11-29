package com.davids.cleaner;

import android.app.AppOpsManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Process;
import android.os.UserHandle;
import android.os.storage.StorageManager;

/** Tamaños de apps (requiere "Acceso a datos de uso"). */
public final class AppStats {

    public static boolean hasUsageAccess(Context c) {
        try {
            AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) { return false; }
    }

    /** {app, datos, caché} en bytes, o null si no se puede leer. */
    public static long[] sizes(Context c, ApplicationInfo ai) {
        if (Build.VERSION.SDK_INT < 26) return null;
        try {
            StorageStatsManager ssm = (StorageStatsManager) c.getSystemService(Context.STORAGE_STATS_SERVICE);
            UserHandle user = Process.myUserHandle();
            StorageStats s = ssm.queryStatsForPackage(
                    ai.storageUuid != null ? ai.storageUuid : StorageManager.UUID_DEFAULT, ai.packageName, user);
            return new long[]{s.getAppBytes(), s.getDataBytes(), s.getCacheBytes()};
        } catch (Exception e) { return null; }
    }

    private AppStats() { }
}
