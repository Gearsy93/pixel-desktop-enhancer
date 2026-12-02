package io.github.pixeldesktopenhancer;

import android.app.KeyguardManager;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.util.Log;
import android.view.Display;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Experimental taskbar-only correction for an already active, always-unlocked scrcpy display. */
public final class TaskbarDiagnostics implements IXposedHookLoadPackage {
    private static final String TARGET = "com.google.android.apps.nexuslauncher";
    private static final String TAG = "PDE";
    private final WeakHashMap<Object, Long> lastFlags = new WeakHashMap<>();
    private final WeakHashMap<Object, Long> lastEffectiveFlags = new WeakHashMap<>();
    private boolean errorLogged;
    private final Set<String> establishedDisplays = new HashSet<>();
    // QuickStepContract flags, checked against AOSP and the Pixel Launcher dumps.
    private static final long BOUNCER = 1L << 3;
    private static final long KEYGUARD = 1L << 6;
    private static final long KEYGUARD_OCCLUDED = 1L << 9;
    private static final long DOZING = 1L << 21;
    private static final long DREAMING = 1L << 27;
    private static final long AWAKE = 1L << 28;
    private static final long WAKE_TRANSITION = 1L << 29;
    private static final long LOCK_OR_SLEEP = BOUNCER | KEYGUARD | KEYGUARD_OCCLUDED | DOZING | DREAMING;

    private long taskbarFlags(Object target, int id, long flags) {
        if (id == Display.DEFAULT_DISPLAY || !(target instanceof Context)) return flags;
        Context context = (Context) target;
        DisplayManager manager = context.getSystemService(DisplayManager.class);
        if (manager == null) return flags;
        Display display = manager.getDisplay(id);
        if (display == null || !display.isValid() || display.getState() != Display.STATE_ON
                || !"scrcpy".equals(display.getName())) return flags;
        int type = (Integer) XposedHelpers.callMethod(display, "getType");
        int virtual = XposedHelpers.getStaticIntField(Display.class, "TYPE_VIRTUAL");
        int required = XposedHelpers.getStaticIntField(Display.class, "FLAG_TRUSTED")
                | XposedHelpers.getStaticIntField(Display.class, "FLAG_OWN_DISPLAY_GROUP")
                | XposedHelpers.getStaticIntField(Display.class, "FLAG_ALWAYS_UNLOCKED");
        if (type != virtual || (display.getFlags() & required) != required
                || (Integer) XposedHelpers.callMethod(display, "getOwnerUid") != 2000
                || !"com.android.shell".equals(XposedHelpers.callMethod(display, "getOwnerPackageName"))) {
            return flags;
        }
        String uniqueId = (String) XposedHelpers.callMethod(display, "getUniqueId");
        if (uniqueId == null || uniqueId.isEmpty()) return flags;
        String session = id + ":" + uniqueId;
        KeyguardManager keyguard = context.getSystemService(KeyguardManager.class);
        synchronized (establishedDisplays) {
            // Do not establish a new session while the device is locked.
            if ((flags & (LOCK_OR_SLEEP | WAKE_TRANSITION)) == 0 && (flags & AWAKE) != 0
                    && keyguard != null && !keyguard.isDeviceLocked()) {
                establishedDisplays.add(session);
            }
            if (!establishedDisplays.contains(session)) return flags;
        }
        // Preserve the bouncer and unrelated policy / navigation restrictions.
        if ((flags & BOUNCER) != 0 || (flags & LOCK_OR_SLEEP) == 0) return flags;
        return (flags & ~(KEYGUARD | KEYGUARD_OCCLUDED | DOZING | DREAMING | WAKE_TRANSITION)) | AWAKE;
    }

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
                            long effective = taskbarFlags(p.thisObject, id, flags);
                            p.args[0] = effective;
                            synchronized (lastFlags) {
                                Long old = lastFlags.put(p.thisObject, flags);
                                Long oldEffective = lastEffectiveFlags.put(p.thisObject, effective);
                                if (old != null && old.longValue() == flags
                                        && oldEffective != null && oldEffective.longValue() == effective) return;
                            }
                            Log.i(TAG, "display=" + id + " flags=0x" + Long.toHexString(flags)
                                + " effective=0x" + Long.toHexString(effective) + " skipAnim=" + p.args[1]);
                        } catch (Throwable t) {
                            synchronized (lastFlags) {
                                if (!errorLogged) { errorLogged = true; Log.w(TAG, "Observer failed", t); }
                            }
                        }
                    }
                });
            Log.i(TAG, "Taskbar hook installed (experimental)");
            XposedBridge.log("PDE: experimental taskbar hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "Diagnostic hook not installed", t);
            XposedBridge.log(t);
        }
    }
}
