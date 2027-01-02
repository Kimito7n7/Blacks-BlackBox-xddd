package top.niunaijun.blackbox.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

import top.niunaijun.blackbox.core.env.BEnvironment;

/**
 * Per-app fake permission grants, stored in the container system dir
 * so host UI and guest processes read the same file. Location is
 * fake-granted by default; the rest is opt-in per app.
 */
public final class FakePermissions {
    public static final String[] PERMISSIONS = {
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS",
            "android.permission.READ_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.RECEIVE_MMS",
            "android.permission.READ_PHONE_NUMBERS",
            "android.permission.AUTHENTICATE_ACCOUNTS",
            "android.permission.MANAGE_ACCOUNTS",
            "android.permission.SEND_SMS",
            "android.permission.READ_PHONE_STATE",
            "android.permission.CALL_PHONE",
            "android.permission.GET_ACCOUNTS",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.BODY_SENSORS",
            "android.permission.READ_CALENDAR",
    };

    private FakePermissions() {}

    private static File confFile() {
        return new File(BEnvironment.getSystemDir(), "fake-permissions.conf");
    }

    private static Properties cached;
    private static long cachedMtime = -1;

    private static Properties load() {
        File f = confFile();
        long mtime = f.exists() ? f.lastModified() : 0;
        if (cached != null && mtime == cachedMtime) return cached;
        Properties p = new Properties();
        if (f.exists()) {
            try (FileInputStream in = new FileInputStream(f)) {
                p.load(in);
            } catch (Throwable ignored) { }
        }
        cached = p;
        cachedMtime = mtime;
        return p;
    }

    private static boolean isLocation(String permission) {
        return permission != null && permission.contains("LOCATION")
                && !permission.contains("MEDIA");
    }

    public static boolean isFakeGranted(String packageName, String permission) {
        if (packageName == null || permission == null) return false;
        String v = load().getProperty(packageName + "|" + permission);
        if (v != null) return Boolean.parseBoolean(v);
        return isLocation(permission);
    }

    public static synchronized void setFakeGranted(String packageName,
                                                   String permission,
                                                   boolean granted) {
        Properties p = new Properties();
        p.putAll(load());
        p.setProperty(packageName + "|" + permission, String.valueOf(granted));
        try {
            File f = confFile();
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            try (FileOutputStream out = new FileOutputStream(f)) {
                p.store(out, "fake permissions");
            }
        } catch (Throwable ignored) { }
    }
}
