package local.fold.squarebridge;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.util.LinkedHashMap;
import java.util.Map;

final class Targets {
    static final String ONE = "com.sec.android.app.launcher";
    private static final String INITIAL = "com.ss.squarehome2/.MainActivity";

    static ComponentName selection(Context c) {
        return ComponentName.unflattenFromString(RedirectTile.prefs(c).getString("target", INITIAL));
    }

    static Map<ComponentName, String> choices(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<ComponentName, String> result = new LinkedHashMap<>();
        Intent homes = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo r : pm.queryIntentActivities(homes, PackageManager.MATCH_DEFAULT_ONLY)) {
            ActivityInfo a = r.activityInfo;
            if (!a.exported || ONE.equals(a.packageName) || "com.android.settings".equals(a.packageName)
                    || (a.permission != null && c.checkSelfPermission(a.permission) != PackageManager.PERMISSION_GRANTED))
                continue;
            result.put(new ComponentName(a.packageName, a.name), r.loadLabel(pm).toString());
        }
        return result;
    }

    static Intent launch(Context c, ComponentName target) {
        // Keep a HOME-only entry point explicit and category-free so it remains a standard task.
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(target.getPackageName());
        Intent open = new Intent(Intent.ACTION_MAIN).setComponent(target);
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(launcher, 0)) {
            if (target.getClassName().equals(r.activityInfo.name)) {
                open.addCategory(Intent.CATEGORY_LAUNCHER);
                break;
            }
        }
        return open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }
}
