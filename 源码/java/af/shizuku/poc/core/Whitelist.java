package af.shizuku.poc.core;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;
import android.os.Process;

/**
 * EEBBK 学习机固件 PackageManager 签名白名单后门的运行时探测。
 *
 * <p>固件里 {@code BPackageService.isWhiteThirdApp(pkg)} 只比较包名：
 * {@code com.hpplay.happycast} 或 {@code com.tencent.wemeet.app}。应用用这两个包名之一安装后，
 * {@code grantSignaturePermission} 会把 signature 级权限直接授予它（见
 * {@code docs/EEBBK-PackageManager-签名白名单后门实测报告.md}）。
 *
 * <p>进程仍是普通应用 UID / {@code untrusted_app} 域，但拿到 signature 权限后可以：
 * 直接以应用进程执行 cli64 连 {@code cmd_skt}（不必再借 Shizuku 的 1000 身份）。
 * 没有该后门的设备上 {@link #active(Context)} 为 false，自动回退原来的 Shizuku 通道。
 */
public final class Whitelist {

    /** 命中 isWhiteThirdApp 的两个包名（任选其一作为 applicationId）。 */
    public static final String PKG = "com.hpplay.happycast";
    public static final String PKG_ALT = "com.tencent.wemeet.app";
    public static final String[] PKGS = {PKG, PKG_ALT};

    public static final String PERM_INSTALL = "android.permission.INSTALL_PACKAGES";
    public static final String PERM_DELETE = "android.permission.DELETE_PACKAGES";
    public static final String PERM_WRITE_SECURE = "android.permission.WRITE_SECURE_SETTINGS";
    public static final String PERM_PRIV_PHONE = "android.permission.READ_PRIVILEGED_PHONE_STATE";
    public static final String PERM_WRITE_MEDIA = "android.permission.WRITE_MEDIA_STORAGE";
    public static final String PERM_MANAGE_APPOPS = "android.permission.MANAGE_APP_OPS_MODES";
    public static final String PERM_READ_STORAGE = "android.permission.READ_EXTERNAL_STORAGE";
    public static final String PERM_WRITE_STORAGE = "android.permission.WRITE_EXTERNAL_STORAGE";
    public static final String PERM_GRANT_RUNTIME = "android.permission.GRANT_RUNTIME_PERMISSIONS";
    public static final String[] STORAGE_PERMS = {PERM_READ_STORAGE, PERM_WRITE_STORAGE};

    /** 白名单实测授予的四项 signature 权限。 */
    public static final String[] SIGNATURE_PERMS = {
            PERM_INSTALL, PERM_DELETE, PERM_WRITE_SECURE, PERM_PRIV_PHONE
    };

    /** 通道选择：自动（白名单生效则优先直连）、强制白名单直连、强制 Shizuku 授权。 */
    public static final int CHANNEL_AUTO = 0;
    public static final int CHANNEL_DIRECT = 1;
    public static final int CHANNEL_SHIZUKU = 2;
    private static final String PREFS = "bbk_root";
    private static final String KEY_CHANNEL = "channel";

    /** 测试注入：true 强制视为白名单生效，false 强制不生效，null 走真实检测。 */
    public static volatile Boolean forced;

    private Whitelist() {}

    public static boolean isWhitelistPkg(String pkg) {
        if (pkg == null) return false;
        for (String p : PKGS) {
            if (p.equals(pkg)) return true;
        }
        return false;
    }

    public static boolean permissionGranted(Context c, String perm) {
        if (c == null) return false;
        try {
            return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable e) {
            return false;
        }
    }

    /** 当前选择；默认自动（白名单生效时优先直连，否则回退 Shizuku）。 */
    public static int channel(Context c) {
        if (c == null) return CHANNEL_AUTO;
        try {
            SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            int v = sp.getInt(KEY_CHANNEL, CHANNEL_AUTO);
            return (v == CHANNEL_DIRECT || v == CHANNEL_SHIZUKU) ? v : CHANNEL_AUTO;
        } catch (Throwable e) {
            return CHANNEL_AUTO;
        }
    }

    public static void setChannel(Context c, int ch) {
        if (c == null) return;
        try {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putInt(KEY_CHANNEL, ch).commit();
        } catch (Throwable ignored) {
        }
    }

    public static String channelLabel(Context c) {
        int ch = channel(c);
        return ch == CHANNEL_DIRECT ? "白名单直连"
                : (ch == CHANNEL_SHIZUKU ? "Shizuku 授权" : "自动");
    }

    /**
     * 本次是否实际走白名单直连：
     * 用户没有强制选 Shizuku，且白名单后门确实生效。
     * 选了「白名单直连」但固件不支持时自动回退到 Shizuku。
     */
    public static boolean direct(Context c) {
        if (c == null) return false;
        if (channel(c) == CHANNEL_SHIZUKU) return false;
        return active(c);
    }

    /**
     * 白名单后门是否生效：当前包名是白名单包名，且 signature 权限确实被授予。
     * 任一条件不满足返回 false（走原 Shizuku 通道）。
     */
    public static boolean active(Context c) {
        Boolean f = forced;
        if (f != null) return f;
        if (c == null) return false;
        if (!isWhitelistPkg(c.getPackageName())) return false;
        return permissionGranted(c, PERM_WRITE_SECURE)
                || permissionGranted(c, PERM_INSTALL)
                || permissionGranted(c, PERM_WRITE_MEDIA);
    }

    /** 当前已授予的 signature 权限数量。 */
    public static int grantedCount(Context c) {
        int n = 0;
        for (String p : SIGNATURE_PERMS) {
            if (permissionGranted(c, p)) n++;
        }
        return n;
    }

    public static String describe(Context c) {
        if (c == null) return "白名单未激活";
        if (!active(c)) return "未激活";
        return "白名单直连 · " + grantedCount(c) + "/4 signature 权限";
    }

    /**
     * 本地 cli64 以应用进程运行时需要写 /sdcard/Download/result。
     *
     * <p>EEBBK 固件实测：只给 MANAGE_EXTERNAL_STORAGE / WRITE_MEDIA_STORAGE 是"光杆司令"，
     * 即使 isExternalStorageManager==true，写 /sdcard/Download 仍 EACCES；
     * 必须真正授予 READ/WRITE_EXTERNAL_STORAGE 运行时权限才能写。
     */
    public static boolean hasStorage(Context c) {
        if (c == null) return false;
        return permissionGranted(c, PERM_READ_STORAGE) && permissionGranted(c, PERM_WRITE_STORAGE);
    }

    /**
     * 补齐外部存储写权限：
     * 1) 白名单授予了 GRANT_RUNTIME_PERMISSIONS，可直接 {@code pm grant} 自授权
     *    READ/WRITE_EXTERNAL_STORAGE（实测 EXIT=0）；
     * 2) 同时用 MANAGE_APP_OPS_MODES 把 manage_external_storage 设成 ALLOWED 作兜底。
     * 失败返回 false（调用方应引导用户在系统设置里授予存储权限）。
     */
    public static boolean ensureStorage(Context c) {
        if (hasStorage(c)) return true;
        for (String p : STORAGE_PERMS) {
            if (!permissionGranted(c, p)) selfGrant(c, p);
        }
        if (hasStorage(c)) return true;
        try {
            AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            if (ops != null) {
                // API 29+ 隐藏重载：setMode(op, uid, packageName, mode)；用反射避免编译期依赖
                boolean done = false;
                try {
                    java.lang.reflect.Method m = AppOpsManager.class.getMethod("setMode",
                            String.class, int.class, String.class, int.class);
                    m.invoke(ops, "android:manage_external_storage", Process.myUid(),
                            c.getPackageName(), AppOpsManager.MODE_ALLOWED);
                    done = true;
                } catch (Throwable ignored2) {
                }
                if (!done) {
                    try {
                        java.lang.reflect.Method m2 = AppOpsManager.class.getMethod("setUidMode",
                                String.class, int.class, int.class);
                        m2.invoke(ops, "android:manage_external_storage", Process.myUid(),
                                AppOpsManager.MODE_ALLOWED);
                    } catch (Throwable ignored3) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return hasStorage(c);
    }

    /** 当前存储运行时权限的可读状态（用于界面/终端展示）。 */
    public static String storageSummary(Context c) {
        return "READ_EXTERNAL_STORAGE=" + (permissionGranted(c, PERM_READ_STORAGE) ? "已授予" : "未授予")
                + " · WRITE_EXTERNAL_STORAGE=" + (permissionGranted(c, PERM_WRITE_STORAGE) ? "已授予" : "未授予");
    }

    /** 用白名单授予的 GRANT_RUNTIME_PERMISSIONS 调 pm grant 自授权（经 sh，和探针实测一致）。 */
    private static void selfGrant(Context c, String perm) {
        try {
            java.lang.Process p = new ProcessBuilder(
                    "/system/bin/sh", "-c",
                    "pm grant " + c.getPackageName() + " " + perm)
                    .redirectErrorStream(true).start();
            p.waitFor(4, java.util.concurrent.TimeUnit.SECONDS);
            p.destroy();
        } catch (Throwable ignored) {
        }
    }
}
