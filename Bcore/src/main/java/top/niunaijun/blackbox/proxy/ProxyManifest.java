package top.niunaijun.blackbox.proxy;

import java.util.Locale;

import top.niunaijun.blackbox.BlackBoxCore;


public class ProxyManifest {
    public static final int FREE_COUNT = 50;
    // Plugin-32: guest processes of 32-bit apps live in the ext32 package.
    // bpid 0..49 -> host package stubs (:p0..:p49)
    // bpid 50..99 -> ext32 package stubs (:p0..:p49 of the ext package)
    public static final String EXT32_PKG = "com.onebitmonochrome.blacksbbox.ext32";
    public static final int EXT32_BPId_BASE = FREE_COUNT;

    public static boolean isExt32Bpid(int bpid) {
        return bpid >= EXT32_BPId_BASE;
    }

    public static int stubIndex(int bpid) {
        return isExt32Bpid(bpid) ? bpid - EXT32_BPId_BASE : bpid;
    }

    public static String getStubPackage(int bpid) {
        return isExt32Bpid(bpid) ? EXT32_PKG : BlackBoxCore.getHostPkg();
    }

    public static boolean isProxy(String msg) {
        return getBindProvider().equals(msg) || msg.contains("proxy_content_provider_");
    }

    public static String getBindProvider() {
        return BlackBoxCore.getHostPkg() + ".blackbox.SystemCallProvider";
    }

    public static String getProxyAuthorities(int index) {
        return String.format(Locale.CHINA, "%s.proxy_content_provider_%d", getStubPackage(index), stubIndex(index));
    }

    public static String getProxyPendingActivity(int index) {
        return String.format(Locale.CHINA, "top.niunaijun.blackbox.proxy.ProxyPendingActivity$P%d", stubIndex(index));
    }

    public static String getProxyActivity(int index) {
        return String.format(Locale.CHINA, "top.niunaijun.blackbox.proxy.ProxyActivity$P%d", stubIndex(index));
    }

    public static String TransparentProxyActivity(int index) {
        return String.format(Locale.CHINA, "top.niunaijun.blackbox.proxy.TransparentProxyActivity$P%d", stubIndex(index));
    }

    public static String getProxyService(int index) {
        return String.format(Locale.CHINA, "top.niunaijun.blackbox.proxy.ProxyService$P%d", stubIndex(index));
    }

    public static String getProxyJobService(int index) {
        return String.format(Locale.CHINA, "top.niunaijun.blackbox.proxy.ProxyJobService$P%d", stubIndex(index));
    }

    public static String getProxyFileProvider() {
        return BlackBoxCore.getHostPkg() + ".blackbox.FileProvider";
    }

    public static String getMediaProviderAuthority() {
        return BlackBoxCore.getHostPkg() + ".blackbox.MediaProvider";
    }

    public static String getProxyReceiver() {
        return BlackBoxCore.getHostPkg() + ".stub_receiver";
    }

    public static String getProcessName(int bPid) {
        return getStubPackage(bPid) + ":p" + stubIndex(bPid);
    }
}
