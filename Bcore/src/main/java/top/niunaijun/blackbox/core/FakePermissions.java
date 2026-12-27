package top.niunaijun.blackbox.core;

import android.content.Context;
import android.content.SharedPreferences;

import top.niunaijun.blackbox.BlackBoxCore;

/**
 * Per-app fake permission grants: guests are told a permission is
 * granted without the host app holding it for real. Location is
 * fake-granted by default (answers come from Fake Location);
 * everything else is opt-in per app from the app actions menu.
 */
public final class FakePermissions {
    private static final String PREFS = "fake_permissions";

    public static final String[] PERMISSIONS = {
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS",
            "android.permission.READ_SMS",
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

    private static SharedPreferences prefs() {
        Context ctx = BlackBoxCore.getContext();
        return ctx == null ? null
                : ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static boolean isLocation(String permission) {
        return permission != null && permission.contains("LOCATION")
                && !permission.contains("MEDIA");
    }

    public static boolean isFakeGranted(String packageName, String permission) {
        if (packageName == null || permission == null) return false;
        SharedPreferences p = prefs();
        if (p == null) return isLocation(permission);
        String key = packageName + "|" + permission;
        if (p.contains(key)) return p.getBoolean(key, false);
        return isLocation(permission);
    }

    public static void setFakeGranted(String packageName, String permission,
                                      boolean granted) {
        SharedPreferences p = prefs();
        if (p == null) return;
        p.edit().putBoolean(packageName + "|" + permission, granted).apply();
    }
}
