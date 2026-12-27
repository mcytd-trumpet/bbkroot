package af.shizuku.poc.core;

import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 会话公共骨架：把一路 stdout 按行切分后回调给 UI，stdin 按行写入。
 * 本地 Process 与 Shizuku 远程进程只在 open/waitFor/kill 三处不同。
 */
public abstract class StreamSession implements Session {

    protected final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuilder buf = new StringBuilder();

    protected Listener listener;
    private InputStream out;
    private OutputStream in;
    private volatile boolean closed;
    private boolean flushScheduled;

    /** 建立连接并交出读写流，抛异常即视为启动失败。 */
    protected abstract void open() throws Exception;

    protected abstract int waitFor();

    protected abstract void kill();

    protected abstract boolean alive();

    protected final void bind(InputStream stdout, OutputStream stdin) {
        this.out = stdout;
        this.in = stdin;
    }

    /**
     * 接上 stderr。cli64 / linker64 的致命错误都走这里
     * （{@code create RET_FILE failed: Permission denied}、
     * {@code CANNOT LINK EXECUTABLE}），不接就等于把真正的原因吞掉。
     */
    protected final void bindErr(final InputStream err) {
        if (err == null) return;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                BufferedReader r = new BufferedReader(
                        new InputStreamReader(err, StandardCharsets.UTF_8));
                try {
                    String line;
                    while ((line = r.readLine()) != null) {
                        String s = line.replace("\r", "").trim();
                        if (!s.isEmpty()) emit(s, KIND_ERR);
                    }
                } catch (Throwable ignored) {
                }
            }
        }, "poc-stderr");
        t.setDaemon(true);
        t.start();
    }

    /** 从任意线程把一行推给 UI。 */
    protected final void emit(final String text, final int kind) {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (!closed && listener != null) listener.onLine(text, kind);
            }
        });
    }

    @Override
    public void start(Listener l) {
        this.listener = l;
        try {
            open();
        } catch (Throwable e) {
            l.onFail(reason(e));
            return;
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                pump();
            }
        }, "poc-session");
        t.setDaemon(true);
        t.start();
    }

    private static String reason(Throwable e) {
        String msg = e.getMessage();
        return e.getClass().getSimpleName() + (msg == null || msg.isEmpty() ? "" : ": " + msg);
    }

    private void pump() {
        try {
            int ch;
            while ((ch = out.read()) != -1) {
                char c = (char) (ch & 0xFF);
                synchronized (buf) {
                    buf.append(c);
                }
                if (c == '\n') {
                    flushNow();
                } else {
                    scheduleFlush();
                }
            }
            flushNow();
        } catch (IOException ignored) {
            // 进程被销毁或连接断开
        }
        final int exit = waitFor();
        main.post(new Runnable() {
            @Override
            public void run() {
                if (!closed && listener != null) listener.onExit(exit);
            }
        });
    }

    private void scheduleFlush() {
        if (flushScheduled) return;
        flushScheduled = true;
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                flushScheduled = false;
                flushNow();
            }
        }, 180);
    }

    private void flushNow() {
        final String s;
        synchronized (buf) {
            s = buf.toString();
            buf.setLength(0);
        }
        final String text = s.replace("\r", "").trim();
        if (text.isEmpty()) return;
        main.post(new Runnable() {
            @Override
            public void run() {
                if (!closed && listener != null) listener.onLine(text, KIND_NORMAL);
            }
        });
    }

    @Override
    public void send(String line) {
        if (in == null || closed || !alive()) return;
        try {
            in.write((line + "\n").getBytes("UTF-8"));
            in.flush();
        } catch (IOException ignored) {
        }
    }

    @Override
    public void close() {
        closed = true;
        try {
            if (in != null) in.close();
        } catch (IOException ignored) {
        }
        try {
            if (out != null) out.close();
        } catch (IOException ignored) {
        }
        kill();
    }
}
