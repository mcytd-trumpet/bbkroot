package af.shizuku.poc;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuApplication;
import moe.shizuku.server.IShizukuService;
import moe.shizuku.server.IShizukuServiceConnection;

/**
 * 假的 Shizuku 服务端：实现真实的 IShizukuService / IRemoteProcess 接口，
 * 用来在没有设备的 JVM 上验证客户端的 binder 握手与流式读写。
 */
public class FakeServer {

    public final Service service = new Service();

    public volatile String[] lastCmd;
    public volatile String lastDir;
    public volatile int uid = 2000;
    public final List<String> spawned = new ArrayList<>();

    public class Service extends IShizukuService.Stub {
        @Override public int getVersion() { return 13; }
        @Override public int getUid() { return uid; }
        @Override public int checkPermission(String pkg) { return PackageManager.PERMISSION_GRANTED; }
        @Override public IRemoteProcess newProcess(String[] cmd, String[] env, String dir) {
            lastCmd = cmd;
            lastDir = dir;
            spawned.add(cmd == null ? "null" : join(cmd));
            return new Proc(cmd);
        }
        @Override public String getSELinuxContext() { return "u:r:shell:s0"; }
        @Override public String getSystemProperty(String k, String v) { return v; }
        @Override public void setSystemProperty(String k, String v) { }
        @Override public int addUserService(IShizukuServiceConnection c, Bundle b) { return 0; }
        @Override public int removeUserService(IShizukuServiceConnection c, Bundle b) { return 0; }
        @Override public void requestPermission(int code) { }
        @Override public boolean checkSelfPermission() { return true; }
        @Override public boolean shouldShowRequestPermissionRationale() { return false; }
        @Override public void attachApplication(IShizukuApplication app, Bundle b) { }
        @Override public void exit() { }
        @Override public void attachUserService(IBinder b, Bundle e) { }
        @Override public void dispatchPackageChanged(Intent i) { }
        @Override public boolean isHidden(int uid) { return false; }
        @Override public void dispatchPermissionConfirmationResult(int a, int b, int c, Bundle d) { }
        @Override public int getFlagsForUid(int uid, int f) { return 0; }
        @Override public void updateFlagsForUid(int uid, int f, int m) { }
    }

    /** 用真实管道模拟一个 cli64：启动后打印提示，收到 id 回 uid=0。 */
    class Proc extends IRemoteProcess.Stub {
        private ParcelFileDescriptor stdinRead, stdinWrite, stdoutRead, stdoutWrite;
        private volatile boolean running = true;
        private volatile int exit;

        Proc(String[] cmd) {
            try {
                ParcelFileDescriptor[] in = ParcelFileDescriptor.createPipe();
                stdinRead = in[0];
                stdinWrite = in[1];
                ParcelFileDescriptor[] out = ParcelFileDescriptor.createPipe();
                stdoutRead = out[0];
                stdoutWrite = out[1];

                final FileInputStream fromClient =
                        new FileInputStream(stdinRead.getFileDescriptor());
                final FileOutputStream toClient =
                        new FileOutputStream(stdoutWrite.getFileDescriptor());

                toClient.write(("Connected to the server.\n"
                        + "Enter command (type 'exit' to quit):\n").getBytes("UTF-8"));
                toClient.flush();
                System.out.println("FAKE prompt written");

                Thread t = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            int ch;
                            StringBuilder sb = new StringBuilder();
                            while ((ch = fromClient.read()) != -1) {
                                if (ch != '\n') {
                                    sb.append((char) ch);
                                    continue;
                                }
                                String line = sb.toString().trim();
                                sb.setLength(0);
                                if (line.isEmpty()) continue;
                                if ("exit".equals(line)) break;
                                if ("id".equals(line)) {
                                    toClient.write(("Server response:\n"
                                            + "uid=0(root) gid=0(root) groups=0(root) "
                                            + "context=u:r:su:s0\n").getBytes("UTF-8"));
                                } else {
                                    toClient.write(("Server response:\n" + line + ": ok\n")
                                            .getBytes("UTF-8"));
                                }
                                toClient.flush();
                            }
                        } catch (Exception e) {
                            System.out.println("FAKE reader err " + e);
                        }
                        System.out.println("FAKE reader finished");
                        running = false;
                        try {
                            toClient.close();
                        } catch (Exception ignored) {
                        }
                    }
                }, "fake-cli64");
                t.setDaemon(true);
                t.start();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }

        @Override public ParcelFileDescriptor getOutputStream() { return stdinWrite; }
        @Override public ParcelFileDescriptor getInputStream() { return stdoutRead; }
        @Override public ParcelFileDescriptor getErrorStream() { return null; }
        @Override public int waitFor() { return exit; }
        @Override public int exitValue() { return exit; }
        @Override public void destroy() { running = false; exit = 137; }
        @Override public boolean alive() { return running; }
        @Override public boolean waitForTimeout(long t, String s) { return !running; }
    }

    static String join(String[] a) {
        StringBuilder sb = new StringBuilder();
        for (String s : a) sb.append(s).append(' ');
        return sb.toString().trim();
    }

    /** 让客户端完成 attachApplication + 权限缓存。 */
    public void attach() {
        rikka.shizuku.Shizuku.onBinderReceived(service, "af.shizuku.poc");
    }
}
