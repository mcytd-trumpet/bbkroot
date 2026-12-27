package af.shizuku.poc.core;

import java.util.Map;

/**
 * 本地子进程会话。只在没有 Shizuku 时作为降级路径使用：
 * 以应用自身 uid 运行时无法写 /sdcard/Download，cli64 会在建 RET_FILE 时被拒绝。
 */
public class RealSession extends StreamSession {

    private final String[] cmd;
    private Process proc;

    public RealSession(String exe, String... args) {
        cmd = new String[args.length + 1];
        cmd[0] = exe;
        System.arraycopy(args, 0, cmd, 1, args.length);
    }

    @Override
    protected void open() throws Exception {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        env.put("PATH", "/sbin:/system/sbin:/system/bin:/system/xbin:/odm/bin:/vendor/bin");
        env.put("ANDROID_ROOT", "/system");
        env.put("ANDROID_DATA", "/data");
        proc = pb.start();
        bind(proc.getInputStream(), proc.getOutputStream());
    }

    @Override
    protected int waitFor() {
        try {
            return proc == null ? -1 : proc.waitFor();
        } catch (InterruptedException e) {
            return -1;
        }
    }

    @Override
    protected void kill() {
        if (proc != null) proc.destroy();
    }

    @Override
    protected boolean alive() {
        return proc != null && proc.isAlive();
    }
}
