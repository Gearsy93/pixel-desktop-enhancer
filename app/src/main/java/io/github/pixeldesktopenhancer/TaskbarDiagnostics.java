package io.github.pixeldesktopenhancer;

import android.util.Log;
import java.util.WeakHashMap;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Observes calls only. Never changes arguments, return values, or system state. */
public final class TaskbarDiagnostics implements IXposedHookLoadPackage {
    private static final String TARGET = "com.google.android.apps.nexuslauncher";
    private static final String TAG = "PDE";
    private final WeakHashMap<Object, Long> lastFlags = new WeakHashMap<>();
    private boolean errorLogged;

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!TARGET.equals(lp.packageName) || !TARGET.equals(lp.processName)) return;
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.launcher3.taskbar.TaskbarActivityContext", lp.classLoader,
                "updateSysuiStateFlags", long.class, boolean.class, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        try {
                            int id = (Integer) XposedHelpers.callMethod(p.thisObject, "getDisplayId");
                            long flags = (Long) p.args[0];
                            synchronized (lastFlags) {
                                Long old = lastFlags.put(p.thisObject, flags);
                                if (old != null && old.longValue() == flags) return;
                            }
                            Log.i(TAG, "display=" + id + " flags=0x" + Long.toHexString(flags)
                                + " decimal=" + flags + " skipAnim=" + p.args[1]);
                        } catch (Throwable t) {
                            synchronized (lastFlags) {
                                if (!errorLogged) { errorLogged = true; Log.w(TAG, "Observer failed", t); }
                            }
                        }
                    }
                });
            Log.i(TAG, "Diagnostic hook installed (read-only)");
            XposedBridge.log("PDE: diagnostic hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "Diagnostic hook not installed", t);
            XposedBridge.log(t);
        }
    }
}
