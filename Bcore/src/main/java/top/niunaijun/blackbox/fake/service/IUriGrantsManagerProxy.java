package top.niunaijun.blackbox.fake.service;

import android.os.IBinder;

import java.lang.reflect.Method;
import java.util.ArrayList;

import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.fake.hook.MethodHook;
import top.niunaijun.blackbox.fake.hook.ProxyMethod;
import top.niunaijun.blackbox.utils.Slog;
import top.niunaijun.blackbox.utils.compat.ParceledListSliceCompat;

/** Guest package does not belong to host UID; answer grants locally. */
public class IUriGrantsManagerProxy extends BinderInvocationStub {
    private static final String SERVICE_NAME = "urigrants";

    public IUriGrantsManagerProxy() {
        super(BRServiceManager.get().getService(SERVICE_NAME));
    }

    @Override
    protected Object getWho() {
        return asInterface(BRServiceManager.get().getService(SERVICE_NAME));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(SERVICE_NAME);
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            java.lang.reflect.Field f =
                    at.getDeclaredField("sUriGrantsManagerService");
            f.setAccessible(true);
            f.set(null, proxyInvocation);
        } catch (Throwable e) {
            Slog.w(TAG, "sUriGrantsManagerService replace failed", e);
        }
    }

    @Override
    public boolean isBadEnv() { return false; }

    @ProxyMethod("getUriPermissions")
    public static class GetUriPermissions extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) {
            return ParceledListSliceCompat.create(new ArrayList<>());
        }
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args)
            throws Throwable {
        try {
            return super.invoke(proxy, method, args);
        } catch (SecurityException | IllegalArgumentException e) {
            Slog.w(TAG, "UriGrants default for " + method.getName(), e);
            Class<?> t = method.getReturnType();
            if (t == Boolean.TYPE) return false;
            if (t == Integer.TYPE) return 0;
            return null;
        }
    }

    private static Object asInterface(IBinder binder) {
        try {
            Class<?> stub = Class.forName("android.app.IUriGrantsManager$Stub");
            return stub.getDeclaredMethod("asInterface", IBinder.class)
                    .invoke(null, binder);
        } catch (Throwable e) {
            throw new IllegalStateException("urigrants stub", e);
        }
    }
}
