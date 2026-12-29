package af.shizuku.poc.core;

import android.content.Context;

/**
 * 执行通道统一入口。
 *
 * <p>按"权限自持程度"挑通道：
 * <ol>
 *   <li><b>libterm（内部服务）</b>——自己 setresuid(0)、自己 fork shell，命令在
 *       本进程组内执行，输出直接走 stdout；</li>
 *   <li><b>cli64（外部服务）</b>——连 cmd_skt，把命令转给别的进程，结果经
 *       {@code /sdcard/Download/result} 中转。作为 libterm 起不来时的兜底。</li>
 * </ol>
 *
 * <p>扫描、执行 libshizuku.so 全部走这里，不再关心背后是哪条。
 */
public final class Channel {

    public static final class Result {
        public final String out;
        public final boolean alive;
        public final boolean timeout;

        Result(String out, boolean alive, boolean timeout) {
            this.out = out;
            this.alive = alive;
            this.timeout = timeout;
        }

        public boolean ok() {
            return alive && !timeout;
        }
    }

    private static volatile boolean term;

    private Channel() {}

    public static boolean connect(Context c) {
        // 白名单直连：应用进程直接跑 cli64 连 cmd_skt，不依赖 Shizuku 授权 / libterm。
        if (Whitelist.active(c)) {
            term = false;
            return CliChannel.get().connect(c);
        }
        if (TermChannel.get().connect(c)) {
            term = true;
            return true;
        }
        term = false;
        return CliChannel.get().connect(c);
    }

    /** 当前用的是不是内部服务。 */
    public static boolean isTerm() {
        return term;
    }

    public static String name() {
        if (term) return "libterm · 内部 root shell";
        return CliChannel.get().isLocal() ? "cli64 · cmd_skt（白名单直连）" : "cli64 · cmd_skt";
    }

    public static String error() {
        return term ? TermChannel.get().error() : CliChannel.get().error();
    }

    public static Result exec(String cmd, long timeoutMs) {
        if (term) {
            TermChannel.Result r = TermChannel.get().exec(cmd, timeoutMs);
            return new Result(r.out, r.alive, r.timeout);
        }
        CliChannel.Result r = CliChannel.get().exec(cmd, timeoutMs);
        return new Result(r.out, r.alive, r.timeout);
    }

    public static void reset() {
        TermChannel.get().reset();
        CliChannel.get().reset();
    }

    /** 链路结束（libshizuku.so 交接完成）时调用：把两条通道的进程都收掉。 */
    public static void shutdown() {
        term = false;
        TermChannel.get().close();
        CliChannel.get().close();
    }
}
