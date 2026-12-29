package af.shizuku.poc.core;

import android.content.Context;

/**
 * 进程级的 cli64 通道。
 *
 * <p>这是整个 POC 唯一的执行通道：APK 的 {@code lib/arm64/libcli64.so} 由 Shizuku
 * 以服务端身份（shell 或 root）fork 出来，之后终端里的输入、扫描 /data/app、
 * 执行 libshizuku.so，全部写进同一个 cli64 进程的 stdin，不再另开分支。
 *
 * <p>为什么必须"先起来、再等、再喂"：cli64 启动时会先
 * {@code socket_local_client("cmd_skt")} 再 {@code fopen(...)} 建结果文件，
 * 这两步没有回显。在它 connect 成功之前写 stdin 是无效的——它还没进 fgets 循环。
 * 所以 {@link #connect} 会等一个最短就绪窗口，{@link #exec} 再按"输出静默"判定一条命令结束。
 *
 * <p>为什么不再用 {@code /system/bin/sh -c}：那会把 cli64 变成 sh 的子命令，
 * 既改变 stdin 语义，也会被服务端的 shell 作用域与工作目录权限拦截
 * （{@code Cannot run program "/system/bin/sh" (in directory "/data/local/tmp"): error=13}）。
 */
public final class CliChannel {

    /** 启动后至少等这么久，让 cli64 完成 connect + 建文件。测试里可调成 0。 */
    private static volatile long readyMs = 2200;
    /** 一条命令的输出静默这么久，就认为它跑完了。 */
    private static final long QUIET_MS = 700;

    public static void setReadyMs(long ms) {
        readyMs = ms;
    }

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
            return alive && !timeout && !out.startsWith("!");
        }
    }

    private static final CliChannel INSTANCE = new CliChannel();

    public static CliChannel get() {
        return INSTANCE;
    }

    private final StringBuilder buf = new StringBuilder();
    private final Object lock = new Object();

    /** 实时旁路：连接阶段的横幅不走 exec 的返回值，直接推给 UI。 */
    public interface Sink {
        void onLine(String text, int kind);
    }

    private volatile Sink sink;

    private Session session;
    private volatile boolean alive;
    private volatile String error = "";
    private volatile boolean connecting;
    private volatile boolean local;
    private volatile String route = "";

    private CliChannel() {}

    public void setSink(Sink s) {
        sink = s;
    }

    public String error() {
        return error;
    }

    public boolean alive() {
        return alive;
    }

    /** 是否白名单直连（应用进程直接跑 cli64，不经过 Shizuku）。 */
    public boolean isLocal() {
        return local;
    }

    public String route() {
        return route;
    }

    /** 当前通道身份的一行摘要。 */
    public String describe() {
        return local ? "白名单直连 · 本地 cli64" : ShizukuBridge.describe();
    }

    /** 起一次 cli64；已起过就直接复用。返回是否可用。 */
    public synchronized boolean connect(Context c) {
        if (alive) return true;
        if (connecting) return false;
        connecting = true;
        error = "";
        try {
            if (Whitelist.active(c)) {
                // 白名单包名 + signature 权限已授予：应用进程直接执行 cli64 连 cmd_skt，
                // 不需要 Shizuku 授权，也不借它的 1000 身份。
                String cli = ShizukuBridge.ensureLocalCli(c);
                if (cli == null) {
                    error = "cli64 落位失败（nativeLibraryDir 不可执行）";
                    return false;
                }
                local = true;
                route = "白名单直连 " + cli;
                session = new LocalSession(cli);
            } else {
                if (!ShizukuBridge.connected()) {
                    error = "Shizuku 未连接";
                    return false;
                }
                if (!ShizukuBridge.granted()) {
                    error = "Shizuku 尚未授权本应用";
                    return false;
                }
                local = false;
                route = "Shizuku newProcess cli64";
                session = ShizukuBridge.openCli(c);
            }
            alive = true;
            session.start(new Session.Listener() {
                @Override
                public void onLine(String text, int kind) {
                    if (text == null) return;
                    synchronized (lock) {
                        buf.append(text).append('\n');
                        lock.notifyAll();
                    }
                    Sink s = sink;
                    if (s != null) s.onLine(text, kind);
                }

                @Override
                public void onExit(int code) {
                    alive = false;
                    synchronized (lock) {
                        lock.notifyAll();
                    }
                }

                @Override
                public void onFail(String reason) {
                    error = reason;
                    alive = false;
                    synchronized (lock) {
                        lock.notifyAll();
                    }
                }
            });
            waitQuiet(readyMs);
            if (!alive && error.isEmpty()) {
                String tail;
                synchronized (lock) {
                    tail = buf.toString().trim();
                    buf.setLength(0);
                }
                error = tail.isEmpty() ? "cli64 启动后立即退出" : "cli64 启动失败：" + tail;
            }
            return alive;
        } catch (Throwable e) {
            error = String.valueOf(e.getMessage());
            return false;
        } finally {
            connecting = false;
        }
    }

    /** 往 cli64 写一行，收集到它安静下来为止。 */
    public Result exec(String cmd, long timeoutMs) {
        if (!alive || session == null) {
            return new Result("! " + (error.isEmpty() ? "通道未就绪" : error), false, false);
        }
        synchronized (lock) {
            // 这条命令的输出由返回值统一回放，避免和实时旁路重复
            Sink prev = sink;
            sink = null;
            int start = buf.length();
            session.send(cmd);
            long t0 = System.currentTimeMillis();
            long lastGrow = t0;
            int lastLen = start;
            boolean timedOut = false;
            try {
                while (true) {
                    long now = System.currentTimeMillis();
                    if (buf.length() > lastLen) {
                        lastLen = buf.length();
                        lastGrow = now;
                    }
                    if (buf.length() > start && now - lastGrow >= QUIET_MS) break;
                    if (now - t0 >= timeoutMs) {
                        timedOut = true;
                        break;
                    }
                    if (!alive) break;
                    lock.wait(90);
                }
            } catch (InterruptedException ignored) {
            }
            String s = buf.substring(start);
            buf.setLength(0);
            sink = prev;
            return new Result(s.replace("\r", "").trim(), alive, timedOut);
        }
    }

    /** 取走并清空已经缓冲的输出（启动横幅，或上一次命令的尾巴）。 */
    public String take() {
        synchronized (lock) {
            String s = buf.toString();
            buf.setLength(0);
            return s.replace("\r", "").trim();
        }
    }

    /** 只读地等一段时间，不做唤醒风暴。 */
    private void waitQuiet(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end && alive) {
            try {
                Thread.sleep(80);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** 主动收掉 cli64。 */
    public synchronized void close() {
        if (session != null) {
            try {
                session.close();
            } catch (Throwable ignored) {
            }
        }
        reset();
    }

    /** 进程没了就丢弃，下次重新拉起。 */
    public synchronized void reset() {
        alive = false;
        session = null;
        local = false;
        route = "";
        synchronized (lock) {
            buf.setLength(0);
        }
    }
}
