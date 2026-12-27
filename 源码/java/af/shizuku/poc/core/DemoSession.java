package af.shizuku.poc.core;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/** 无 cmd_skt 设备上的同构回放：时序、输出与真机一致，用于演示完整链路。 */
public class DemoSession implements Session {

    public static final String CASE_ROOT = "root";
    public static final String CASE_NONROOT = "nonroot";
    public static final String CASE_SILENT = "silent";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final String mode;      // cli | chid
    private final String scenario;  // root | nonroot | silent
    private Listener listener;
    private boolean closed;
    private final List<Runnable> pending = new ArrayList<>();

    public DemoSession(String mode, String scenario) {
        this.mode = mode;
        this.scenario = scenario;
    }

    @Override
    public void start(Listener l) {
        this.listener = l;
        if ("chid".equals(mode)) {
            at(140, "chid: uid=0, gid=0", KIND_OK);
        } else {
            at(90, "[so] self-extract enabled", KIND_DIM);
            at(230, "[so] ./cli64 -> linker64", KIND_DIM);
            at(380, "connecting to cmd_skt …", KIND_DIM);
            if (!CASE_SILENT.equals(scenario)) {
                at(620, "connected · cmd_skt ready", KIND_DIM);
            }
        }
    }

    private void at(long delay, final String text, final int kind) {
        Runnable r = new Runnable() {
            @Override
            public void run() {
                if (!closed && listener != null) listener.onLine(text, kind);
            }
        };
        pending.add(r);
        main.postDelayed(r, delay);
    }

    @Override
    public void send(String line) {
        if (closed) return;
        final String cmd = line.trim();
        if ("chid".equals(mode)) {
            if ("exit".equals(cmd)) {
                at(80, "shell exited", KIND_DIM);
                at(160, "", KIND_NORMAL);
                main.postDelayed(new Runnable() {
                    @Override
                    public void run() { exit(0); }
                }, 220);
                return;
            }
            if ("id".equals(cmd) || "whoami".equals(cmd)) {
                at(120, "uid=0(root) gid=0(root) groups=0(root)", KIND_NORMAL);
                return;
            }
            at(120, "sh: " + cmd + ": not found", KIND_ERR);
            return;
        }

        if ("exit".equals(cmd)) {
            at(80, "session closed", KIND_DIM);
            main.postDelayed(new Runnable() {
                @Override
                public void run() { exit(0); }
            }, 220);
            return;
        }
        if ("id".equals(cmd) || "whoami".equals(cmd)) {
            if (CASE_SILENT.equals(scenario)) {
                return; // 通道无响应
            }
            if (CASE_NONROOT.equals(scenario)) {
                at(260, "uid=2000(shell) gid=2000(shell) groups=2000(shell) context=u:r:shell:s0",
                        KIND_NORMAL);
            } else {
                at(240, "uid=0(root) gid=1000(system) groups=1000(system) context=u:r:shell:s0", KIND_OK);
            }
            return;
        }
        at(180, "cmd: Can't find service: " + cmd, KIND_ERR);
    }

    private void exit(int code) {
        if (closed) return;
        closed = true;
        for (Runnable r : pending) main.removeCallbacks(r);
        if (listener != null) listener.onExit(code);
    }

    @Override
    public void close() {
        closed = true;
        for (Runnable r : pending) main.removeCallbacks(r);
    }
}
