package af.shizuku.poc.core;

import android.content.Context;

/**
 * libterm.so 提供的 root shell 通道。
 *
 * <p>与 {@link CliChannel} 的区别：
 * <ul>
 *   <li>cli64 是"外部服务"——它连 cmd_skt，把命令转给别的进程，结果要落到
 *       {@code /sdcard/Download/result} 再读回；</li>
 *   <li>libterm 是"内部服务"——它自己就是 root，自己 fork 的 shell 直接执行命令，
 *       输出从 stdout 原样回来，没有中转、没有临时文件。</li>
 * </ul>
 *
 * <p>shell 是非交互模式（stdin 是 pipe 不是 tty），逐行解析执行；
 * 一条命令的结束用"输出静默"判定，和 CliChannel 保持同一套语义。
 */
public final class TermChannel {

    /** 一条命令的输出静默这么久，就认为它跑完了。 */
    private static final long QUIET_MS = 500;

    public static final class Result {
        public final String out;
        public final boolean alive;
        public final boolean timeout;

        Result(String out, boolean alive, boolean timeout) {
            this.out = out;
            this.alive = alive;
            this.timeout = timeout;
        }
    }

    private static final TermChannel INSTANCE = new TermChannel();

    public static TermChannel get() {
        return INSTANCE;
    }

    private final StringBuilder buf = new StringBuilder();
    private final Object lock = new Object();

    private Session session;
    private volatile boolean alive;
    private volatile String error = "";

    private TermChannel() {}

    public String error() {
        return error;
    }

    public boolean alive() {
        return alive;
    }

    /** 起一个 libterm 会话；已起过就复用。 */
    public synchronized boolean connect(Context c) {
        if (alive) return true;
        error = "";
        try {
            if (!ShizukuBridge.connected()) {
                error = "Shizuku 未连接";
                return false;
            }
            if (!ShizukuBridge.granted()) {
                error = "Shizuku 尚未授权本应用";
                return false;
            }
            session = ShizukuBridge.openTerm(c, android.os.Process.myPid());
            alive = true;
            session.start(new Session.Listener() {
                @Override
                public void onLine(String text, int kind) {
                    if (text == null) return;
                    synchronized (lock) {
                        buf.append(text).append('\n');
                        lock.notifyAll();
                    }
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

            // 等 banner（term: uid=... ）出来，确认 shell 真的起来了
            long end = System.currentTimeMillis() + 1200;
            while (System.currentTimeMillis() < end && alive) {
                synchronized (lock) {
                    if (buf.length() > 0) break;
                    lock.wait(60);
                }
            }
            synchronized (lock) {
                buf.setLength(0);
            }
            if (!alive && error.isEmpty()) error = "libterm 启动后立即退出";
            return alive;
        } catch (Throwable e) {
            error = String.valueOf(e.getMessage());
            return false;
        }
    }

    public Result exec(String cmd, long timeoutMs) {
        if (!alive || session == null) {
            return new Result("", false, false);
        }
        synchronized (lock) {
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
                    lock.wait(80);
                }
            } catch (InterruptedException ignored) {
            }
            String s = buf.substring(start);
            buf.setLength(0);
            return new Result(s.replace("\r", "").trim(), alive, timedOut);
        }
    }

    /** 授权完成时主动收掉终端进程，不留后台 shell。 */
    public synchronized void close() {
        if (session != null) {
            try {
                session.close();
            } catch (Throwable ignored) {
            }
        }
        reset();
    }

    public synchronized void reset() {
        alive = false;
        session = null;
        synchronized (lock) {
            buf.setLength(0);
        }
    }
}
