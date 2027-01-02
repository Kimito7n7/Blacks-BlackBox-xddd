package top.niunaijun.blackbox.fake.service;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.IBinder;

import java.lang.reflect.Method;
import java.util.List;

import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.utils.Slog;

/**
 * Fake SMS delivery: guest apps believe the message was sent and
 * delivered (their PendingIntents fire with RESULT_OK), but nothing
 * leaves the phone. For testing untrusted APKs in the bubble.
 */
public class ISmsProxy extends BinderInvocationStub {
    private static final String SERVICE_NAME = "isms";

    public ISmsProxy() {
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
    public boolean isBadEnv() { return false; }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args)
            throws Throwable {
        String name = method.getName();
        if (name.startsWith("send")) {
            Slog.d(TAG, "Fake SMS: " + name + " (not sent)");
            firePendingIntents(args);
            Class<?> t = method.getReturnType();
            if (t == Boolean.TYPE) return true;
            if (t == Integer.TYPE) return 0;
            return null;
        }
        try {
            return super.invoke(proxy, method, args);
        } catch (SecurityException | IllegalArgumentException e) {
            Slog.w(TAG, "ISms default for " + name, e);
            Class<?> t = method.getReturnType();
            if (t == Boolean.TYPE) return false;
            if (t == Integer.TYPE) return 0;
            return null;
        }
    }

    private void firePendingIntents(Object[] args) {
        if (args == null) return;
        for (Object arg : args) {
            if (arg instanceof PendingIntent) {
                fire((PendingIntent) arg);
            } else if (arg instanceof List) {
                for (Object item : (List<?>) arg) {
                    if (item instanceof PendingIntent) {
                        fire((PendingIntent) item);
                    }
                }
            }
        }
    }

    private void fire(PendingIntent pi) {
        try {
            pi.send(BlackBoxCore.getContext(), Activity.RESULT_OK,
                    new Intent());
        } catch (Throwable e) {
            Slog.w(TAG, "Fake SMS PendingIntent failed", e);
        }
    }

    private static Object asInterface(IBinder binder) {
        try {
            Class<?> stub = Class.forName(
                    "com.android.internal.telephony.ISms$Stub");
            return stub.getDeclaredMethod("asInterface", IBinder.class)
                    .invoke(null, binder);
        } catch (Throwable e) {
            throw new IllegalStateException("isms stub", e);
        }
    }
}
