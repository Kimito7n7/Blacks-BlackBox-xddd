package com.onebitmonochrome.blacksbbox.ext32;

import android.app.Application;
import android.content.Context;

import java.io.File;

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
    }
}
