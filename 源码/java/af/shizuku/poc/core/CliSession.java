package af.shizuku.poc.core;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/**
 * 把 {@link CliChannel} 适配成终端会话。
 *
 * <p>启动是异步的：cli64 起来后要等它 connect(cmd_skt)，这个等待不能压在主线程上。
 * 就绪后向 UI 抛一条 {@code ✓ cmd_skt connected}，由 UI 决定是否"伪装用户输入"。
 */
public class CliSession implements Session {

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;
    private volatile boolean closed;
    private volatile boolean ready;

    public CliSession(Context c) {
        this.ctx = c.getApplicationContext();
    }

    public boolean ready() {
        return ready;
    }

    @Override
    public void start(final Listener l) {
        this.listener = l;
        CliChannel.get().setSink(new CliChannel.Sink() {
            @Override
            public void onLine(String text, int kind) {
                l.onLine(text, kind);
            }
        });
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean ok = CliChannel.get().connect(ctx);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (closed) return;
                        if (ok) {
                            ready = true;
                            l.onLine("✓ cmd_skt connected · " + CliChannel.get().describe(), KIND_OK);
                        } else {
                            l.onFail(CliChannel.get().error());
                        }
                    }
                });
            }
        }, "poc-connect").start();
    }

    @Override
    public void send(final String line) {
        if (closed || listener == null) return;
        final String cmd = line == null ? "" : line.trim();
        if (cmd.isEmpty()) return;
        if ("exit".equals(cmd) || "logout".equals(cmd)) {
            closed = true;
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (listener != null) listener.onExit(0);
                }
            });
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final CliChannel.Result r = CliChannel.get().exec(cmd, 15000);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (closed || listener == null) return;
                        String text = r.out;
                        if (!text.isEmpty()) {
                            for (String s : text.split("\n")) {
                                if (!s.trim().isEmpty()) listener.onLine(s.trim(), KIND_NORMAL);
                            }
                        }
                        if (r.timeout) listener.onLine("(命令超时，cli64 未回包)", KIND_ERR);
                        if (!r.alive) listener.onExit(-1);
                    }
                });
            }
        }, "poc-exec").start();
    }

    @Override
    public void close() {
        // 只解绑 UI，不杀通道：cli64 是进程级资源，下一页/下一次输入还要用
        closed = true;
        listener = null;
        CliChannel.get().setSink(null);
    }
}
