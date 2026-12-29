package af.shizuku.poc.core;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/**
 * Shizuku 客户端接入层。
 *
 * <p>连接方式与 Shizuku 官方 API 完全一致，没有自定义 socket：
 * 应用在自己的包名下声明 {@code rikka.shizuku.ShizukuProvider}，
 * 服务端通过 {@code getContentProviderExternal("<pkg>.shizuku")} 调用
 * {@code sendBinder}，把 {@code moe.shizuku.server.IShizukuService} 的 binder 推过来；
 * 客户端调用 {@code attachApplication} 完成握手后即可使用。
 *
 * <p>启动二进制的三条硬约束，都是实测踩出来的：
 * <ol>
 *   <li><b>绝不经过 {@code /system/bin/sh} 去跑 cli64。</b>cli64 自己就是通道客户端，
 *       被 {@code sh -c} 包一层既改变 stdin 语义，也会撞服务端作用域；</li>
 *   <li><b>绝不设置 working directory。</b>{@code newProcess} 的 dir 参数会让服务端先 chdir，
 *       目录不可进入时子进程报 {@code Cannot run program ... (in directory "..."): error=13}，
 *       看着像可执行文件没权限，实际是 chdir 失败；</li>
 *   <li><b>不依赖 /data/local/tmp。</b>服务端身份若不是 shell(2000)，该目录对它是只读的
 *       （mode 0771，other 只有 x 没有 w），落位一定失败。</li>
 * </ol>
 *
 * <p>所以落位规则改为：<b>把 so 复制到本应用自己的私有目录，chmod 0755，
 * 并把目录链放开 o+x</b>。这条路的权限全部由 App 自己持有，不依赖服务端身份；
 * 剩余只受 SELinux 约束（服务端域能否 read/exec app_data_file）。
 */
public final class ShizukuBridge {

    /** 请求授权的 requestCode，回调里用来区分。 */
    public static final int REQUEST_CODE = 0x5A11;

    /** 旧版暂存目录，仅作为最后兜底保留。 */
    public static final String STAGE_DIR = "/data/local/tmp/.sppoc";

    /** 最近一次成功启动用的路径，供 UI 展示。 */
    private static volatile String route = "";

    public static String route() {
        return route;
    }

    /**
     * 会话入口的注入口。生产路径永远走 {@code newProcess}；
     * Robolectric 的 ParcelFileDescriptor 管道跨线程读会立刻 EOF，
     * 所以 UI 测试用内存管道替换这一层，其余逻辑不变。
     */
    public interface Launcher {
        Session open(Context c, String kind) throws Exception;
    }

    private static Launcher launcher;

    public static void setLauncher(Launcher l) {
        launcher = l;
    }

    private ShizukuBridge() {}

    /** binder 是否已就绪（服务端存活且已推送过来）。 */
    public static boolean connected() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable e) {
            return false;
        }
    }

    /** 是否已被用户授权使用 Shizuku API。 */
    public static boolean granted() {
        try {
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable e) {
            return false;
        }
    }

    /** 测试注入口：Robolectric 没有真 binder，用它指定服务端身份。 */
    public static Integer uidOverride;

    /** 服务端 uid：0 = root，2000 = shell，1000 = system。未连接返回 -1。 */
    public static int serverUid() {
        if (uidOverride != null) return uidOverride;
        try {
            return Shizuku.getUid();
        } catch (Throwable e) {
            return -1;
        }
    }

    public static String uidLabel(int uid) {
        if (uid == 0) return "root";
        if (uid == 2000) return "shell";
        if (uid == 1000) return "system";
        return uid < 0 ? "未知" : ("uid=" + uid);
    }

    /** 首页状态行用的一行摘要。 */
    public static String describe() {
        if (!connected()) return "未连接";
        if (!granted()) return "已连接 · 待授权";
        return uidLabel(serverUid()) + " " + serverUid();
    }

    /** 拉起系统授权弹窗（由 Shizuku 应用接管）。 */
    public static void requestPermission() {
        try {
            Shizuku.requestPermission(REQUEST_CODE);
        } catch (Throwable ignored) {
        }
    }

    public static IBinder binder() {
        try {
            return Shizuku.getBinder();
        } catch (Throwable e) {
            return null;
        }
    }

    /** 取服务端代理。 */
    public static IShizukuService service() {
        IBinder b = binder();
        if (b == null) throw new IllegalStateException("Shizuku binder 未就绪");
        return IShizukuService.Stub.asInterface(b);
    }

    // ---------------------------------------------------------------- 启动

    public static Session openCli(Context c) throws Exception {
        if (launcher != null) return launcher.open(c, "cli");
        return launch(c, Binaries.CLI, "cli64");
    }

    /**
     * 开一条**新的**权限继承终端。
     *
     * <p>不再复用 cli64 那条通道，也不经过外部 {@code sh -c}：
     * 由 Shizuku 以服务端身份直接 exec {@code libterm.so}，
     * 该程序自己 {@code setresuid(0)}，再在内部 fork 一个 shell。
     * 用户拿到的 stdin/stdout 就是那个新 shell 的，与 cli64 完全独立。
     *
     * @param parentPid App 主进程 pid，传给 watchdog；App 一消失终端自动关闭
     */
    public static Session openTerm(Context c, int parentPid) throws Exception {
        if (launcher != null) return launcher.open(c, "term");
        return launch(c, Binaries.TERM, "libterm",
                "--parent", String.valueOf(parentPid),
                "--shell", "/system/bin/sh");
    }

    /**
     * 在 Shizuku 给的终端里执行 {@code libchid.so}。
     *
     * <p>由 libterm 落权后再 fork/exec libchid，chid 自己
     * {@code setgroups/setgid/setuid} 然后 execve sh。libterm 留在父进程做 watchdog，
     * 所以"chid 起的 shell"仍然受"App 消失就清场"约束。
     *
     * <p>服务端不是 root 时 chid 会如实打印实际 uid，不会假装成功。
     */
    public static Session openChid(Context c, int parentPid) throws Exception {
        if (launcher != null) return launcher.open(c, "chid");
        String chid = chidPath(c);
        return launch(c, Binaries.TERM, "libterm",
                "--parent", String.valueOf(parentPid),
                "--exec", chid,
                "--arg", "root:root:root");
    }

    /** libchid.so 落在私有目录后的绝对路径（0755，服务端身份能 exec）。 */
    public static String chidPath(Context c) {
        String chid = copyToLocal(c, Binaries.CHID, "libchid");
        return chid != null ? chid : Binaries.path(c, Binaries.CHID);
    }

    /**
     * 用 Shizuku 官方 remote shell（rish）开一条**新的 Shizuku 终端**。
     *
     * <p>这才是"切换到 Shizuku 的终端"：rish 通过 REQUEST_BINDER 广播向服务端要 binder，
     * 之后 stdin/stdout 直连服务端 fork 出来的 shell，敲的每条命令都在服务端身份下跑。
     * 外层仍套一个 libterm 做 watchdog（App 进程没了就一起收掉），不影响终端本身。
     *
     * <p>前提：交接已完成，服务端已经是 uid 0。否则 rish 里也只有 system/shell 权限。
     */
    public static Session openRish(Context c, int parentPid) throws Exception {
        if (launcher != null) return launcher.open(c, "rish");
        String script = Rish.prepare(c);
        Session s = launch(c, Binaries.TERM, "libterm",
                "--parent", String.valueOf(parentPid),
                "--exec", "/system/bin/sh",
                "--arg", script);
        route = "rish " + script;
        return s;
    }

    /** 交接后的确认：服务端真的换成了 uid 0。 */
    public static boolean serverIsRoot() {
        return connected() && serverUid() == 0;
    }

    /**
     * 按"权限自持程度"从高到低尝试四条启动路径，第一条能 exec 的就用。
     *
     * <table>
     *   <tr><th>#</th><th>路径</th><th>依赖</th></tr>
     *   <tr><td>1</td><td>App 私有目录副本（0755 + 目录 o+x）</td><td>仅 SELinux：服务端域 read/exec app_data_file</td></tr>
     *   <tr><td>2</td><td>nativeLibraryDir 原文件</td><td>需 so 自带 x 位（安装时通常 0644，多半失败）</td></tr>
     *   <tr><td>3</td><td>经 sh 的 stdin 把 so 字节推到 /data/local/tmp</td><td>/data/local/tmp 对该身份可写</td></tr>
     *   <tr><td>4</td><td>linker64 直接加载 so</td><td>只需 read，不需 x 位</td></tr>
     * </table>
     */
    private static Session launch(Context c, String name, String as, String... extra) throws Exception {
        StringBuilder fail = new StringBuilder();
        String nativePath = Binaries.path(c, name);

        // 1. 私有目录副本 —— 权限完全由 App 自己持有
        String local = copyToLocal(c, name, as);
        if (local != null) {
            Session s = tryStart(new String[]{local}, extra, fail);
            if (s != null) {
                route = "私有目录 " + local;
                return s;
            }
        }

        // 2. 直接执行 nativeLibraryDir 里的 so
        Session s = tryStart(new String[]{nativePath}, extra, fail);
        if (s != null) {
            route = "原生库 " + nativePath;
            return s;
        }

        // 3. 通过 sh 的 stdin 推送到 /data/local/tmp
        String tmp = pushToTmp(c, name, as, fail);
        if (tmp != null) {
            s = tryStart(new String[]{tmp}, extra, fail);
            if (s != null) {
                route = "tmp " + tmp;
                return s;
            }
        }

        // 4. linker64 显式加载
        s = tryStart(new String[]{"/system/bin/linker64", nativePath}, extra, fail);
        if (s != null) {
            route = "linker64 " + nativePath;
            return s;
        }

        throw new IOException("四条启动路径都失败：" + fail.toString().trim());
    }

    private static Session tryStart(String[] base, String[] extra, StringBuilder fail) {
        String[] cmd = new String[base.length + extra.length];
        System.arraycopy(base, 0, cmd, 0, base.length);
        System.arraycopy(extra, 0, cmd, base.length, extra.length);
        try {
            IRemoteProcess p = service().newProcess(cmd, null, null);
            return new RemoteSession(p);
        } catch (Throwable e) {
            fail.append("\n  ✗ ").append(base[0]).append(" → ").append(brief(e));
            return null;
        }
    }

    /**
     * 把 so 复制到 App 私有目录，并保证服务端身份能穿过目录、能执行文件。
     *
     * <p>三个权限点缺一不可：
     * <ul>
     *   <li>文件 0755 —— DAC 上允许 others 读+执行；</li>
     *   <li>目录 o+x —— {@code /data/user/0/<pkg>} 默认 0700，非本 App 身份连穿都穿不过；</li>
     *   <li>目录 o+r 不必须，但放开后服务端才能 ls 到文件。</li>
     * </ul>
     * 这些 chmod 都是 App 对自己文件做的，不需要任何特权。
     */
    private static String copyToLocal(Context c, String name, String as) {
        try {
            File src = new File(Binaries.path(c, name));
            if (!src.exists()) return null;
            File dir = c.getFilesDir();
            if (dir == null) return null;
            openTraverse(dir);

            File dst = new File(dir, as);
            if (!dst.exists() || dst.length() != src.length()) {
                copy(src, dst);
            }
            dst.setReadable(true, false);
            dst.setExecutable(true, false);
            return dst.getAbsolutePath();
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * 白名单直连用：返回应用进程可执行的 cli64 路径。
     *
     * <p>必须用 nativeLibraryDir 里的 libcli64.so：Android 10+ W^X 禁止应用进程执行
     * 可写目录（app_data_file）里的文件，私有目录副本 files/cli64 实测直接
     * {@code error=13, Permission denied}；nativeLibraryDir 的 app_lib_file 可执行。
     * 私有目录副本只作为个别未解压环境的兜底。
     */
    public static String ensureLocalCli(Context c) {
        String nativePath = Binaries.path(c, Binaries.CLI);
        File f = new File(nativePath);
        if (f.exists() && f.canExecute()) return nativePath;
        return copyToLocal(c, Binaries.CLI, "cli64");
    }

    /** 逐级放开目录的 o+x（穿过）与 o+r（列举），失败忽略。 */
    private static void openTraverse(File dir) {
        File d = dir;
        while (d != null && d.getParentFile() != null
                && !"/data".equals(d.getAbsolutePath())
                && !"/".equals(d.getAbsolutePath())) {
            d.setExecutable(true, false);
            d = d.getParentFile();
        }
    }

    private static void copy(File src, File dst) throws IOException {
        InputStream in = new FileInputStream(src);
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

    /**
     * 把 so 的字节通过 stdin 灌给服务端的 {@code cat}，写到 /data/local/tmp。
     * 只在服务端身份对 tmp 可写时有效；任何一步失败返回 null。
     */
    private static String pushToTmp(Context c, String name, String as, StringBuilder fail) {
        String dst = "/data/local/tmp/" + as;
        try {
            exec("/system/bin/mkdir", "-p", "/data/local/tmp");
            byte[] data = readAll(new File(Binaries.path(c, name)));
            if (data.length == 0) return null;

            IRemoteProcess p = service().newProcess(
                    new String[]{"/system/bin/sh", "-c", "cat > " + dst}, null, null);
            OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(p.getOutputStream());
            try {
                out.write(data);
                out.flush();
            } finally {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
            int code = p.waitFor();
            if (code != 0) {
                fail.append("\n  ✗ 推送到 ").append(dst).append(" → cat exit ").append(code);
                return null;
            }
            exec("/system/bin/chmod", "700", dst);
            return dst;
        } catch (Throwable e) {
            fail.append("\n  ✗ 推送到 ").append(dst).append(" → ").append(brief(e));
            return null;
        }
    }

    private static byte[] readAll(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
            return bos.toByteArray();
        } finally {
            in.close();
        }
    }

    private static int exec(String... cmd) throws Exception {
        IRemoteProcess p = service().newProcess(cmd, null, null);
        try {
            return p.waitFor();
        } finally {
            try {
                p.destroy();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String brief(Throwable e) {
        String m = String.valueOf(e.getMessage());
        int i = m.indexOf("error=");
        if (i > 0) m = m.substring(i);
        m = m.replace('\n', ' ');
        return m.length() > 90 ? m.substring(0, 90) + "…" : m;
    }

    // ---------------------------------------------------------------- 诊断

    /**
     * 失败时的现场诊断：一条 sh 把身份、SELinux 域、目录权限、文件权限全部打出来。
     * 服务端连 sh 都起不来时，退化为逐条直接 exec。
     */
    public static String diagnose(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("— 诊断 —\n");
        sb.append("server uid ").append(serverUid()).append('\n');

        String lib = Binaries.path(c, Binaries.CLI);
        String files = c.getFilesDir() == null ? "-" : c.getFilesDir().getAbsolutePath();
        String script = "id; echo --ctx--; cat /proc/self/attr/current 2>&1; "
                + "echo --tmp--; ls -ld /data/local/tmp 2>&1; "
                + "echo --app--; ls -ld " + c.getApplicationInfo().dataDir + " 2>&1; "
                + "echo --lib--; ls -l " + lib + " 2>&1; "
                + "echo --copy--; ls -l " + files + " 2>&1";

        String out = run("-", 2600, "/system/bin/sh", "-c", script);
        if (out != null && !out.trim().isEmpty()) {
            sb.append(out.trim()).append('\n');
            return sb.toString().trim();
        }

        sb.append("sh 起不来，逐条直连：\n");
        sb.append(runLine("id", "/system/bin/id"));
        sb.append(runLine("ctx", "/system/bin/cat", "/proc/self/attr/current"));
        sb.append(runLine("tmp", "/system/bin/ls", "-ld", "/data/local/tmp"));
        sb.append(runLine("app", "/system/bin/ls", "-ld", c.getApplicationInfo().dataDir));
        sb.append(runLine("lib", "/system/bin/ls", "-l", lib));
        sb.append(runLine("copy", "/system/bin/ls", "-l", files));
        return sb.toString().trim();
    }

    private static String runLine(String tag, String... cmd) {
        String out = run(tag, 1500, cmd);
        return tag + " → " + (out == null ? "（无法启动）" : out.replace('\n', ' '));
    }

    /** 启动一条命令并收集 stdout/stderr，超时返回已有内容。 */
    private static String run(String tag, long ms, String... cmd) {
        try {
            IRemoteProcess p = service().newProcess(cmd, null, null);
            final IRemoteProcess fp = p;
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(
                                fp.getInputStream());
                        byte[] b = new byte[4096];
                        int n;
                        while ((n = in.read(b)) > 0 && bos.size() < 16384) {
                            bos.write(b, 0, n);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }, "poc-probe");
            t.setDaemon(true);
            t.start();
            try {
                t.join(ms);
            } catch (InterruptedException ignored) {
            }
            try {
                p.destroy();
            } catch (Throwable ignored) {
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable e) {
            return null;
        }
    }
}
