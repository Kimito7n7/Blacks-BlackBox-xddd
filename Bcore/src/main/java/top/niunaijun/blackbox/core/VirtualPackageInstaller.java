package top.niunaijun.blackbox.core;

import android.content.Intent;
import android.content.IntentSender;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.entity.pm.InstallResult;
import top.niunaijun.blackbox.utils.Slog;

/**
 * PackageInstaller bridge: guest stores (Aurora) write APKs into a
 * session; commit installs them into the container, not the phone.
 */
public final class VirtualPackageInstaller {
    private static final String TAG = "VirtualInstaller";
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1000);
    private static final Map<Integer, File> SESSIONS = new ConcurrentHashMap<>();

    private VirtualPackageInstaller() {}

    public static Object create() throws Exception {
        Class<?> iface = Class.forName("android.content.pm.IPackageInstaller");
        return Proxy.newProxyInstance(iface.getClassLoader(),
                new Class<?>[]{iface}, new InstallerHandler());
    }

    private static Object sessionProxy(int sessionId) throws Exception {
        Class<?> iface = Class.forName(
                "android.content.pm.IPackageInstallerSession");
        return Proxy.newProxyInstance(iface.getClassLoader(),
                new Class<?>[]{iface}, new SessionHandler(sessionId));
    }

    private static Object defaultValue(Class<?> t) {
        if (t == Boolean.TYPE) return false;
        if (t == Integer.TYPE) return 0;
        if (t == Long.TYPE) return 0L;
        if (t == Float.TYPE) return 0f;
        if (t == Double.TYPE) return 0d;
        return null;
    }

    private static class InstallerHandler implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args)
                throws Throwable {
            String name = method.getName();
            switch (name) {
                case "createSession": {
                    int id = NEXT_ID.incrementAndGet();
                    File dir = new File(BlackBoxCore.getContext().getCacheDir(),
                            "installer-session-" + id);
                    dir.mkdirs();
                    SESSIONS.put(id, dir);
                    Slog.d(TAG, "createSession " + id);
                    return id;
                }
                case "openSession":
                    return sessionProxy((Integer) args[0]);
                case "getMySessions":
                case "getAllSessions": {
                    ArrayList<Object> infos = new ArrayList<>();
                    for (Integer id : SESSIONS.keySet()) {
                        Object info = sessionInfo(id);
                        if (info != null) infos.add(info);
                    }
                    return top.niunaijun.blackbox.utils.compat
                            .ParceledListSliceCompat.create(infos);
                }
                case "getSessionInfo":
                    return sessionInfo((Integer) args[0]);
                case "abandonSession":
                    SESSIONS.remove((Integer) args[0]);
                    return null;
                case "asBinder":
                    return null;
                default:
                    return defaultValue(method.getReturnType());
            }
        }
    }

    private static class SessionHandler implements InvocationHandler {
        private final int sessionId;
        SessionHandler(int sessionId) { this.sessionId = sessionId; }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args)
                throws Throwable {
            String name = method.getName();
            File dir = SESSIONS.get(sessionId);
            switch (name) {
                case "openWrite": {
                    String fileName = (String) args[0];
                    File out = new File(dir, fileName);
                    out.getParentFile().mkdirs();
                    return ParcelFileDescriptor.open(out,
                            ParcelFileDescriptor.MODE_CREATE
                                    | ParcelFileDescriptor.MODE_READ_WRITE
                                    | ParcelFileDescriptor.MODE_TRUNCATE);
                }
                case "commit": {
                    IntentSender sender = (IntentSender) args[0];
                    new Thread(() -> commitInstall(dir, sender)).start();
                    return null;
                }
                case "openRead": {
                    File in = new File(dir, (String) args[0]);
                    return ParcelFileDescriptor.open(in,
                            ParcelFileDescriptor.MODE_READ_ONLY);
                }
                case "fsync":
                    return null;
                case "abandon":
                case "close":
                    return null;
                case "asBinder":
                    return null;
                default:
                    return defaultValue(method.getReturnType());
            }
        }
    }

    private static Object sessionInfo(int sessionId) {
        try {
            Class<?> cls = Class.forName(
                    "android.content.pm.PackageInstaller$SessionInfo");
            java.lang.reflect.Constructor<?> c =
                    cls.getDeclaredConstructor();
            c.setAccessible(true);
            Object info = c.newInstance();
            java.lang.reflect.Field f = cls.getDeclaredField("sessionId");
            f.setAccessible(true);
            f.setInt(info, sessionId);
            return info;
        } catch (Throwable e) {
            Slog.w(TAG, "sessionInfo failed", e);
            return null;
        }
    }

    private static void commitInstall(File dir, IntentSender sender) {
        int status = 1; // STATUS_FAILURE
        String message = "no apk";
        try {
            File apk = findApk(dir);
            if (apk != null) {
                InstallResult result = BlackBoxCore.get()
                        .installPackageAsUser(apk, BActivityThread.getUserId());
                Slog.d(TAG, "install " + apk + " -> " + result);
                if (result != null && result.success) {
                    status = 0; // STATUS_SUCCESS
                    message = "success";
                } else if (result != null) {
                    message = String.valueOf(result.msg);
                }
            }
        } catch (Throwable e) {
            message = String.valueOf(e);
            Slog.w(TAG, "commit failed", e);
        }
        try {
            Intent intent = new Intent();
            intent.putExtra("android.content.pm.extra.STATUS", status);
            intent.putExtra("android.content.pm.extra.STATUS_MESSAGE", message);
            sender.sendIntent(BlackBoxCore.getContext(), 0, intent,
                    null, null);
        } catch (Throwable e) {
            Slog.w(TAG, "status send failed", e);
        }
    }

    private static File findApk(File dir) {
        if (dir == null) return null;
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File f : files) {
            if (f.isDirectory()) {
                File r = findApk(f);
                if (r != null) return r;
            } else if (f.getName().endsWith(".apk")
                    || f.getName().endsWith(".apks")) {
                return f;
            }
        }
        // Aurora writes split names without extension sometimes
        for (File f : files) if (f.isFile() && f.length() > 0) return f;
        return null;
    }
}
