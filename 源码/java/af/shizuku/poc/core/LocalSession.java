package af.shizuku.poc.core;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * 以应用自身进程直接执行 cli64（白名单直连 cmd_skt 模式）。
 *
 * <p>与 {@link RemoteSession} 的区别只在 open/waitFor/kill：这里用
 * {@link ProcessBuilder} 启动应用私有目录里的 cli64，不经过 Shizuku 的 newProcess。
 * cmd_skt 服务端自己会以 uid=0 执行命令，所以不需要借 Shizuku 的 1000 身份。
 *
 * <p>cli64 启动时会 {@code fopen("/sdcard/Download/result", "w")}：
 * 应用进程必须有外部存储写权限，否则 stderr 会打印
 * {@code create RET_FILE failed: Permission denied}（经 bindErr 透传到界面）。
 */
public class LocalSession extends StreamSession {

    private final String path;
    private Process proc;

    public LocalSession(String path) {
        this.path = path;
    }

    @Override
    protected void open() throws Exception {
        ProcessBuilder pb = new ProcessBuilder(path);
        pb.redirectErrorStream(false);
        proc = pb.start();
        InputStream out = proc.getInputStream();
        OutputStream in = proc.getOutputStream();
        bind(out, in);
        bindErr(proc.getErrorStream());
    }

    @Override
    protected int waitFor() {
        try {
            return proc != null ? proc.waitFor() : -1;
        } catch (Throwable e) {
            return -1;
        }
    }

    @Override
    protected void kill() {
        try {
            if (proc != null) proc.destroy();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected boolean alive() {
        try {
            return proc != null && proc.isAlive();
        } catch (Throwable e) {
            return false;
        }
    }
}
