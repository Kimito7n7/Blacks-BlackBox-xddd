package com.onebitmonochrome.blacksbbox.ext32;

import android.app.Application;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.util.Log;

import java.io.File;

import black.android.app.BRActivityThread;
import black.android.app.BRActivityThreadAppBindData;
import black.android.app.BRLoadedApk;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.configuration.ClientConfiguration;

/**
 * Plugin-32 host application. This package only provides 32-bit stub
 * processes (:p0..:p49). The host package reported to Bcore is the MAIN
 * package, so service lookup (SystemCallProvider), ProxyManifest
 * authorities for the server and BEnvironment's virtual root all point
 * at the main container: one space, one server, two process modes.
 */
public class ExtApp extends Application {
    public static final String MAIN_PKG = "com.onebitmonochrome.blacksbbox";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        BlackBoxCore.get().closeCodeInit();
        BlackBoxCore.get().doAttachBaseContext(base, new ClientConfiguration() {
            @Override
            public String getHostPackageName() {
                return MAIN_PKG;
            }

            @Override
            public boolean isEnableDaemonService() {
                return false;
            }

            @Override
            public boolean requestInstallPackage(File file, int userId) {
                return false;
            }
        });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        BlackBoxCore.get().doCreate();
        repairBoundApplication();
    }

    /**
     * After doCreate() in an ext32 stub process, ActivityThread's
     * AppBindData.appInfo (and/or LoadedApk.mApplicationInfo) ends up
     * null, and the system then crashes in handleBindApplication
     * reading appInfo.metaData right after onCreate returns
     * (observed on Android 14, vivo V25e). Restore both from this
     * package's real ApplicationInfo before returning.
     */
    private void repairBoundApplication() {
        try {
            Object bound = BRActivityThread.get(BlackBoxCore.mainThread()).mBoundApplication();
            if (bound == null) {
                Log.w("ExtApp", "repairBoundApplication: mBoundApplication is null");
                return;
            }
            ApplicationInfo real = getApplicationInfo();
            ApplicationInfo boundInfo = BRActivityThreadAppBindData.get(bound).appInfo();
            Object loadedApk = BRActivityThreadAppBindData.get(bound).info();
            ApplicationInfo loadedInfo = loadedApk != null
                    ? BRLoadedApk.get(loadedApk).mApplicationInfo() : null;
            Log.i("ExtApp", "repairBoundApplication: boundInfo=" + boundInfo
                    + " loadedInfo=" + loadedInfo + " real=" + real
                    + " instrumentationName="
                    + BRActivityThreadAppBindData.get(bound).instrumentationName()
                    + " processName="
                    + BRActivityThreadAppBindData.get(bound).processName());
            // If something pointed instrumentation at another package,
            // the system may resolve it to null and crash reading its
            // metaData after onCreate. ext32 needs no instrumentation.
            android.content.ComponentName instr =
                    BRActivityThreadAppBindData.get(bound).instrumentationName();
            if (instr != null && !getPackageName().equals(instr.getPackageName())) {
                BRActivityThreadAppBindData.get(bound)._set_instrumentationName(null);
            }
            if (boundInfo == null && real != null) {
                BRActivityThreadAppBindData.get(bound)._set_appInfo(real);
            }
            if (loadedApk != null && loadedInfo == null && real != null) {
                BRLoadedApk.get(loadedApk)._set_mApplicationInfo(real);
            }
        } catch (Throwable t) {
            Log.w("ExtApp", "repairBoundApplication failed", t);
        }
    }
}
