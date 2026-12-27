package af.shizuku.poc.core;

import java.io.InputStream;

/** 一次性同步探测：启动进程、喂一行 stdin、限时收集输出。 */
public final class Probe {

    private Probe() {}

    public static String run(String[] cmd, String stdin, long timeoutMs) {
        Process p = null;
        StringBuilder sb = new StringBuilder();
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            pb.environment().put("PATH",
                    "/sbin:/system/sbin:/system/bin:/system/xbin:/odm/bin:/vendor/bin");
            p = pb.start();
            if (stdin != null) {
                p.getOutputStream().write((stdin + "\n").getBytes("UTF-8"));
                p.getOutputStream().flush();
            }
            InputStream in = p.getInputStream();
            long end = System.currentTimeMillis() + timeoutMs;
            byte[] buf = new byte[4096];
            while (System.currentTimeMillis() < end) {
                while (in.available() > 0) {
                    int n = in.read(buf);
                    if (n > 0) sb.append(new String(buf, 0, n, "UTF-8"));
                }
                if (!p.isAlive()) {
                    while (in.available() > 0) {
                        int n = in.read(buf);
                        if (n > 0) sb.append(new String(buf, 0, n, "UTF-8"));
                    }
                    break;
                }
                try {
                    Thread.sleep(40);
                } catch (InterruptedException ignored) {
                }
            }
        } catch (Throwable e) {
            sb.append("! ").append(e.getClass().getSimpleName()).append(": ").append(e.getMessage());
        } finally {
            if (p != null) p.destroy();
        }
        return sb.toString().replace("\r", "").trim();
    }
}
