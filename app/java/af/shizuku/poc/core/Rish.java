package af.shizuku.poc.core;

import android.content.Context;
import android.system.Os;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Shizuku 官方 remote shell（rish）。
 *
 * <p>新版 Shizuku 把"以服务端身份开一个终端"做成了 rish：一个 shell 脚本 +
 * {@code rish_shizuku.dex}。脚本只做转调：
 * <pre>
 * app_process -Djava.class.path=rish_shizuku.dex /system/bin --nice-name=rish \
 *     rikka.shizuku.shell.ShizukuShellLoader "$@"
 * </pre>
 * loader 通过 {@code rikka.shizuku.intent.action.REQUEST_BINDER} 广播向服务端要 binder，
 * 之后 stdin/stdout 直接接到服务端 fork 出来的 shell —— 敲进去的每条命令都在
 * 服务端身份（交接完成后是 uid 0）下执行，和 cli64 那条通道完全无关。
 *
 * <p>落地时有三个必须处理的点：
 * <ul>
 *   <li>脚本里的 {@code PKG} 占位符要换成<b>本应用包名</b>，服务端据此校验调用方；
 *       用 {@code RISH_APPLICATION_ID} 环境变量也行，但 {@code newProcess} 传 env 会清空
 *       PATH，脚本里的 {@code getprop}/{@code chmod} 就找不到，所以写死在脚本里更稳；</li>
 *   <li>Android 14+ 的 app_process 拒绝加载<b>可写</b> dex，dex 必须 chmod 0400；</li>
 *   <li>目录链要 o+x，否则 uid=0 的服务端进不来本应用私有目录。</li>
 * </ul>
 */
public final class Rish {

    public static final String SCRIPT = "rish";
    public static final String DEX = "rish_shizuku.dex";

    private Rish() {}

    /** 把 assets 里的 rish + dex 释放到私有目录，返回脚本绝对路径。 */
    public static String prepare(Context c) throws IOException {
        File dir = c.getFilesDir();
        if (dir == null) throw new IOException("filesDir 不可用");
        openTraverse(dir);

        // dex 先放开写权限再覆盖，最后收回 0400
        File dex = new File(dir, DEX);
        if (dex.exists() && !dex.delete()) {
            chmod(dex, 0600);
            // 删不掉就截断重写
        }
        copyAsset(c, DEX, dex);
        chmod(dex, 0400);

        File script = new File(dir, SCRIPT);
        String body = applyPackage(readAssetText(c, SCRIPT), c.getPackageName());
        write(script, body);
        chmod(script, 0700);
        return script.getAbsolutePath();
    }

    /** 把脚本里的 {@code "PKG"} 占位符换成本应用包名（纯逻辑，可单测）。 */
    public static String applyPackage(String body, String pkg) {
        return body == null ? "" : body.replace("\"PKG\"", "\"" + pkg + "\"");
    }

    /** 供 UI 展示的启动命令行。 */
    public static String command(Context c) {
        return "/system/bin/sh " + new File(c.getFilesDir(), SCRIPT).getAbsolutePath();
    }

    private static void copyAsset(Context c, String name, File dst) throws IOException {
        InputStream in = c.getAssets().open(name);
        try {
            OutputStream out = new FileOutputStream(dst);
            try {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }

    private static String readAssetText(Context c, String name) throws IOException {
        InputStream in = c.getAssets().open(name);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
            return new String(bos.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }

    private static void write(File f, String text) throws IOException {
        if (f.exists() && !f.delete()) chmod(f, 0600);
        OutputStream out = new FileOutputStream(f);
        try {
            out.write(text.getBytes("UTF-8"));
        } finally {
            out.close();
        }
    }

    /** chmod 失败不抛：退化为 Java 的三段权限设置。 */
    static void chmod(File f, int mode) {
        try {
            Os.chmod(f.getAbsolutePath(), mode);
        } catch (Throwable e) {
            boolean ownerR = (mode & 0400) != 0;
            boolean ownerW = (mode & 0200) != 0;
            boolean ownerX = (mode & 0100) != 0;
            f.setReadable(ownerR, false);
            f.setWritable(ownerW, false);
            f.setExecutable(ownerX, false);
        }
    }

    private static void openTraverse(File dir) {
        File d = dir;
        while (d != null && d.getParentFile() != null
                && !"/data".equals(d.getAbsolutePath())
                && !"/".equals(d.getAbsolutePath())) {
            d.setExecutable(true, false);
            d = d.getParentFile();
        }
    }
}
