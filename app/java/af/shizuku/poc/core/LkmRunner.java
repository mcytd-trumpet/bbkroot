package af.shizuku.poc.core;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 一键链路的下半部分：在已取得 uid=0 / gid=0 的 root shell 中，
 * 用应用私有目录（/data/data/<pkg>/，0755）里的 ksud 加载 kernelsu.ko。
 *
 * <p>不刷 boot / 不动分区，重启即失效。
 */
public final class LkmRunner {

    public static final String KO = "kernelsu.ko";
    public static final String KSUD = "ksud";
    public static final String TMP_KO = "/data/local/tmp/kernelsu.ko";
    public static final int MAX_ATTEMPTS = 3;

    /** 内核搜索的 manager 包名前缀为 com.sukisu.nova；其余为常见分支兜底。 */
    public static final String[] MANAGERS = {
            "com.sukisu.nova.ui",
            "com.sukisu.ultra",
            "com.sukisu.nova",
            "com.rikka.manager"
    };

    private LkmRunner() {}

    public static boolean assetsReady(Context c) {
        return hasAsset(c, KO) && hasAsset(c, KSUD);
    }

    public static String describe(Context c) {
        return "ksud " + (hasAsset(c, KSUD) ? "ok" : "缺")
                + " · ko " + (hasAsset(c, KO) ? "ok" : "缺");
    }

    public static boolean hasAsset(Context c, String name) {
        try {
            String[] list = c.getAssets().list("");
            if (list == null) return false;
            for (String s : list) if (name.equals(s)) return true;
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * 释放 ksud 与默认 kernelsu.ko 到应用私有目录 /data/data/<pkg>/files/，
     * ksud 设为 0755（可执行），供 root shell 直接调用。
     */
    public static String stage(Context c) throws IOException {
        File dir = c.getFilesDir();
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建私有目录");
        File ksud = new File(dir, KSUD);
        copyAsset(c, KSUD, ksud);
        if (!ksud.setExecutable(true, false)) throw new IOException("ksud chmod 0755 失败");
        if (!ksud.setReadable(true, false)) throw new IOException("ksud chmod 失败");
        File ko = new File(dir, KO);
        if (!ko.exists() || ko.length() == 0) copyAsset(c, KO, ko);
        if (!ko.setReadable(true, false)) throw new IOException("kernelsu.ko chmod 失败");
        return dir.getAbsolutePath();
    }

    private static void copyAsset(Context c, String name, File dst) throws IOException {
        InputStream in = c.getAssets().open(name);
        try {
            copy(in, dst);
        } finally {
            in.close();
        }
    }

    /** 保存用户手动导入的 KO 文件，替换默认模块。 */
    public static void saveManualKo(Context c, InputStream in) throws IOException {
        File dir = c.getFilesDir();
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建私有目录");
        File ko = new File(dir, KO);
        copy(in, ko);
        ko.setReadable(true, false);
    }

    private static void copy(InputStream in, File dst) throws IOException {
        OutputStream out = new FileOutputStream(dst);
        try {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            out.close();
        }
    }

    public static String ksudPath(String filesDir) {
        return filesDir + "/" + KSUD;
    }

    /** 内置默认 KO 推送到 /data/local/tmp/kernelsu.ko。 */
    public static String pushKoCommand(String filesDir) {
        return "cp -f " + filesDir + "/" + KO + " " + TMP_KO;
    }

    /** 用户给的四行加载命令；ksud 在应用私有目录（0755），KO 在 /data/local/tmp。 */
    public static String[] attemptCommands(String ksudPath) {
        return new String[]{
                "dmesg -c >/dev/null 2>&1",
                ksudPath + " insmod " + TMP_KO + " allow_shell=1",
                "echo \"EXIT=$?\"",
                "cat /proc/modules | grep -i kernelsu"
        };
    }

    public static String dmesgCommand() {
        return "dmesg | grep -iE 'kernelsu|Crowning manager|allow_shell' | tail -n 12";
    }

    /** 只有 /proc/modules 中确实出现 kernelsu 才算加载成功。 */
    public static boolean loaded(String output) {
        if (output == null) return false;
        String s = output.toLowerCase();
        return s.contains("kernelsu") && !s.contains("no such file");
    }

    /** 从 pm path 输出中挑出第一个已安装的管理器包名。 */
    public static String findManager(String pmOutput) {
        if (pmOutput == null) return "";
        for (String pkg : MANAGERS) {
            if (pmOutput.contains("package:") && pmOutput.contains(pkg)) return pkg;
        }
        return "";
    }

    public static String managerProbeCommand(String pkg) {
        return "pm path " + pkg;
    }

    /** 拉起管理器：内核在 execve 时搜索 com.sukisu.nova 并自动加冕为 manager。 */
    public static String launchCommand(String pkg) {
        if ("com.sukisu.nova.ui".equals(pkg)) {
            return "am start -n com.sukisu.nova.ui/.MainActivity";
        }
        return "monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1";
    }
}
