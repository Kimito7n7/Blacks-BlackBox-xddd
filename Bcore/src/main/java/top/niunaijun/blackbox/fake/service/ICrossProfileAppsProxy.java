package top.niunaijun.blackbox.fake.service;

import android.os.IBinder;

import java.lang.reflect.Method;
import java.util.ArrayList;

import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.fake.hook.MethodHook;
import top.niunaijun.blackbox.fake.hook.ProxyMethod;
import top.niunaijun.blackbox.utils.Slog;

/**
 * Chromium/WebView asks CrossProfileApps with the guest package name;
 * the real service rejects it because the uid belongs to the host.
 * Guests have no cross-profile interaction: answer safely.
 */
public class ICrossProfileAppsProxy extends BinderInvocationStub {
    private static final String SERVICE_NAME = "crossprofileapps";

    public ICrossProfileAppsProxy() {
        super(BRServiceManager.get().getService(SERVICE_NAME));
    }

    @Override
    protected Object getWho() {
        return asInterface(BRServiceManager.get().getService(SERVICE_NAME));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(SERVICE_NAME);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethod("canInteractAcrossProfiles")
    public static class CanInteract extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) {
            return false;
        }
    }

    @ProxyMethod("getTargetUserProfiles")
    public static class TargetProfiles extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) {
            return new ArrayList<>();
        }
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        try {
            return super.invoke(proxy, method, args);
        } catch (SecurityException e) {
            Slog.w(TAG, "CrossProfileApps: safe default for " + method.getName(), e);
            Class<?> t = method.getReturnType();
            if (t == Boolean.TYPE) return false;
            if (t == Integer.TYPE) return 0;
            return null;
        }
    }

    private static Object asInterface(IBinder binder) {
        try {
            Class<?> stub = Class.forName("android.content.pm.ICrossProfileApps$Stub");
            return stub.getDeclaredMethod("asInterface", IBinder.class)
                    .invoke(null, binder);
        } catch (Throwable e) {
            throw new IllegalStateException("Unable to bind crossprofileapps", e);
        }
    }
}
