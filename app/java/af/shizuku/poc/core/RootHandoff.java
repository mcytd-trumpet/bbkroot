package af.shizuku.poc.core;

/**
 * 把 POC 拿到的 root 交给 Shizuku。
 *
 * <p><b>新版 Shizuku / Shizuku+ 没有任何启动脚本。</b>它的 root 入口就是自己 APK 里的
 * {@code lib/<abi>/libshizuku.so} —— 一个伪装成 .so 的 ELF 可执行文件
 * （AOSP 里是 {@code add_executable(libshizuku.so starter.cpp misc.cpp selinux.cpp cgroup.cpp)}，
 * 只链 {@code log} 与静态 libc++，系统自带库全够）。
 *
 * <p>这个二进制自己完成全部工作，参数只有 {@code --apk=}：
 * <ol>
 *   <li>校验调用者 uid ∈ {0, 1000, 2000}，否则
 *       {@code fatal: run Shizuku from non root/system/adb user}；</li>
 *   <li>{@code kill -9} 掉旧的 {@code shizuku_plus_server} / {@code shizuku_server}；</li>
 *   <li>fork + setsid + exec
 *       {@code app_process -Djava.class.path=<base.apk> --nice-name=<server>
 *       rikka.shizuku.server.ShizukuService}；</li>
 *   <li>父进程等子进程 ready 后 exit 0（daemon 化，退出码不代表成败）。</li>
 * </ol>
 *
 * <p>所以交接只要两条命令：{@code pm path <pkg>} 拿 base.apk，再执行同目录的
 * {@code libshizuku.so --apk=<base.apk>}。没有脚本，也就不存在"脚本不在默认位置"。
 *
 * <p>判据仍然是<b>旧 binder 断开过、之后又连上</b>——服务端确实换了进程。
 * 交接完成后由调用方再查一次 {@code Shizuku.getUid()}，确认真的是 0。
 */
public final class RootHandoff {

    public interface Log {
        void line(String text, int kind);
    }

    /** 执行一条命令，返回输出。生产环境是 CliChannel，测试里可替换。 */
    public interface Runner {
        String run(String cmd, long ms);
    }

    /** 服务连接状态，生产环境是 ShizukuBridge，测试里可替换。 */
    public interface Status {
        boolean connected();

        String describe();
    }

    /** 只按 arm64 找：POC 自身也只打包了 arm64。 */
    static final String ABI = "arm64";
    static final String LIB = "libshizuku.so";

    private RootHandoff() {}

    public static boolean run(Runner ex, Status st, Log log, long awaitMs) {
        return run(null, ex, st, log, awaitMs);
    }

    /**
     * @param prefer 优先尝试的包名（用户已选的目标），为空则原版 Shizuku 优先
     */
    public static boolean run(String prefer, Runner ex, Status st, Log log, long awaitMs) {
        // SELinux 不关，pm path / ls / 执行 libshizuku.so 都会被 avc 拦，
        // 表现就是"连包名都查不到"。这一步必须排在所有读写之前。
        if (!relax(ex, log)) return false;

        log.line("— 把 root 交给 Shizuku（执行 libshizuku.so）—", Session.KIND_DIM);

        String pkg = "";
        String apk = "";
        for (String p : packages(prefer)) {
            String q = "pm path " + p;
            log.line("$ " + q, Session.KIND_ECHO);
            String out = ex.run(q, 6000);
            dump(out, log);
            apk = pickApk(out);
            if (!apk.isEmpty()) {
                pkg = p;
                break;
            }
        }

        if (apk.isEmpty()) {
            log.line("✗ 两个包名都 pm path 不到，Shizuku / Shizuku+ 没装或已被卸载", Session.KIND_ERR);
            log.line("若 SELinux 还是 Enforcing，pm path 本身就会被拦成空输出——"
                    + "先 getenforce 确认是 Permissive。", Session.KIND_DIM);
            log.line("新版已经没有启动脚本可找，root 入口只在 APK 自己的 lib/" + ABI + "/"
                    + LIB + " 里。", Session.KIND_DIM);
            log.line("先安装并至少启动一次它，再回到本页。", Session.KIND_DIM);
            return false;
        }

        String so = soOf(apk);
        log.line("pkg : " + pkg, Session.KIND_DIM);
        log.line("apk : " + apk, Session.KIND_DIM);
        log.line("so  : " + so, Session.KIND_DIM);

        String ls = ex.run("ls -l " + so, 4000);
        dump(ls, log);
        if (ls != null && (ls.contains("No such file") || ls.contains("Permission denied"))) {
            log.line("✗ " + so + " 拿不到（该包没带 arm64 的 " + LIB + "？）", Session.KIND_ERR);
            return false;
        }

        String cmd = so + " --apk=" + apk;
        boolean wasUp = st.connected();
        log.line("$ " + cmd, Session.KIND_ECHO);
        String out = ex.run(cmd, 15000);
        dump(out, log);

        if (out != null && out.contains("fatal:")) {
            log.line("✗ libshizuku.so 自己拒绝了这次启动（见上面的 fatal 行）", Session.KIND_ERR);
            log.line("常见原因：当前通道不是 uid 0/1000/2000，或 su 不允许 app 通过 binder 连它。",
                    Session.KIND_DIM);
            return false;
        }

        // starter 会 daemon 化，退出码没有参考价值；真正的判据是 binder 换了一轮。
        log.line("等待 Shizuku 以 root 重启…", Session.KIND_DIM);
        long end = System.currentTimeMillis() + awaitMs;
        boolean bounced = false;
        while (System.currentTimeMillis() < end) {
            boolean up = st.connected();
            if (wasUp && !up) {
                if (!bounced) log.line("· 旧 binder 已断开", Session.KIND_DIM);
                bounced = true;
            }
            if (bounced && up) {
                log.line("✓ Shizuku 已重启 · " + st.describe(), Session.KIND_OK);
                return true;
            }
            sleep(300);
        }

        if (bounced) {
            log.line("… binder 已断开，但 " + (awaitMs / 1000) + "s 内没等到重连。", Session.KIND_DIM);
            log.line("Shizuku 可能正在申请 root 授权，稍后重连即可。", Session.KIND_DIM);
        } else {
            log.line("✗ " + (awaitMs / 1000) + "s 内 binder 没有变化，授权未生效。", Session.KIND_ERR);
            log.line("旧服务端可能不接受新实例（先关掉 Shizuku 再试），或 su 拒绝了这次 exec。",
                    Session.KIND_DIM);
        }
        return false;
    }

    /**
     * 关掉 SELinux（enforcing → permissive）。
     *
     * <p>这一步是整条链路的前置：enforcing 下 {@code pm path}、{@code ls /data/app}、
     * 执行别的应用的 {@code lib/arm64/*.so} 都会被 avc 拒绝，日志看起来就像
     * "包名查不到"。{@code setenforce 0} 写的是全局开关，之后本进程 fork 出来的
     * shell 和 Shizuku 服务端都不再受这套策略约束。
     *
     * <p>已经是 Permissive / Disabled 的设备直接跳过，不做多余操作。
     */
    public static boolean relax(Runner ex, Log log) {
        log.line("— 检查 SELinux —", Session.KIND_DIM);
        String before = ex.run("getenforce", 3000);
        dump(before, log);
        if (isPermissive(before)) {
            log.line("✓ SELinux 已是 " + firstLine(before) + "，不用改", Session.KIND_OK);
            return true;
        }

        log.line("$ setenforce 0", Session.KIND_ECHO);
        String out = ex.run("setenforce 0", 4000);
        dump(out, log);

        String after = ex.run("getenforce", 3000);
        dump(after, log);
        if (isPermissive(after)) {
            log.line("✓ SELinux 已切到 Permissive", Session.KIND_OK);
            return true;
        }

        // 个别 ROM 的 getenforce 被裁掉，直接读 selinuxfs 节点兜底。
        String node = ex.run("cat /sys/fs/selinux/enforce", 3000);
        dump(node, log);
        if (node != null && "0".equals(node.trim())) {
            log.line("✓ /sys/fs/selinux/enforce=0（Permissive）", Session.KIND_OK);
            return true;
        }

        log.line("✗ SELinux 还是 Enforcing：pm path、ls /data/app、libshizuku.so 都会被拦",
                Session.KIND_ERR);
        log.line("setenforce 只对 uid=0 生效。先确认上面那条 cli64 真的是 uid=0，"
                + "再手动执行一次 setenforce 0，然后重试。", Session.KIND_DIM);
        return false;
    }

    /** {@code getenforce} 的正常输出只有三种。 */
    static boolean isPermissive(String out) {
        if (out == null) return false;
        String s = out.trim();
        return s.contains("Permissive") || s.contains("Disabled");
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        String t = s.trim();
        int i = t.indexOf('\n');
        return i < 0 ? t : t.substring(0, i);
    }

    /** 优先用户选的包，另一个兜底。默认原版 Shizuku 优先。 */
    public static String[] packages(String prefer) {
        if (Shell.PKG_PLUS.equals(prefer)) {
            return new String[]{Shell.PKG_PLUS, Shell.PKG_ORIG};
        }
        return new String[]{Shell.PKG_ORIG, Shell.PKG_PLUS};
    }

    /** 从 {@code pm path} 输出里取 base.apk。 */
    public static String pickApk(String out) {
        if (out == null) return "";
        for (String line : out.split("\n")) {
            String t = line.trim();
            if (!t.startsWith("package:")) continue;
            String p = t.substring("package:".length()).trim();
            if (p.startsWith("/data/app/") && p.endsWith(".apk")) return p;
        }
        return "";
    }

    /** base.apk → 同目录 lib/<abi>/libshizuku.so。 */
    public static String soOf(String apk) {
        int i = apk == null ? -1 : apk.lastIndexOf('/');
        if (i <= 0) return "";
        return apk.substring(0, i) + "/lib/" + ABI + "/" + LIB;
    }

    private static void dump(String out, Log log) {
        if (out == null) return;
        String s = out.trim();
        if (s.isEmpty()) return;
        for (String line : s.split("\n")) {
            if (!line.trim().isEmpty()) log.line(line.trim(), Session.KIND_DIM);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }
}
