package af.shizuku.poc.core;

import android.content.Context;

import java.io.File;

/**
 * 二进制落位与可用性检查。
 *
 * <p>注意：<b>不再用 {@code canExecute()} 判断"有没有"</b>。
 * Android 安装时解压出来的 native 库权限是 0644，x 位本来就没有；
 * 现在的落位方案是"复制到 App 私有目录再 chmod 0755"，
 * 源文件只需要存在且非空。
 */
public final class Binaries {

    public static final String CLI = "libcli64.so";
    public static final String CHID = "libchid.so";
    /** 权限继承终端宿主：自己落权、自己 fork shell、自己看门。 */
    public static final String TERM = "libterm.so";

    private Binaries() {}

    public static String path(Context c, String name) {
        return c.getApplicationInfo().nativeLibraryDir + "/" + name;
    }

    /** 源文件是否存在且非空（是否可执行由落位阶段决定）。 */
    public static boolean present(Context c, String name) {
        File f = new File(path(c, name));
        return f.isFile() && f.length() > 0;
    }

    public static boolean ready(Context c) {
        return present(c, CLI) && present(c, TERM);
    }

    public static String describe(Context c) {
        return "cli64 " + (present(c, CLI) ? "ok" : "缺") +
                " · term " + (present(c, TERM) ? "ok" : "缺");
    }
}
