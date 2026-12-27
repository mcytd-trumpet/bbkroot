package af.shizuku.poc;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import af.shizuku.poc.core.CliChannel;
import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.RootHandoff;
import af.shizuku.poc.core.Rish;
import af.shizuku.poc.core.Session;
import af.shizuku.poc.core.Shell;
import af.shizuku.poc.core.ShizukuBridge;
import af.shizuku.poc.ui.TerminalPage;
import rikka.shizuku.Shizuku;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 用假 Shizuku 服务端验证客户端协议与界面接线：
 * binder 交接 → attachApplication → newProcess 命令 → 终端取流 → uid=0 判定。
 *
 * <p>注：Robolectric 的 ParcelFileDescriptor 管道跨线程读会立刻 EOF，
 * 所以用 {@link ShizukuBridge.Launcher} 注入口把流换成内存管道；
 * 握手与 newProcess 参数仍走真实 AIDL stub。
 */
@RunWith(RobolectricTestRunner.class)
@Config(manifest = "../AndroidManifest.xml", sdk = 33,
        qualifiers = "w411dp-h891dp-xxhdpi")
public class ShizukuFlowTest {

    private MainActivity act;

    @After
    public void reset() {
        Shizuku.onBinderReceived(null, null);
        ShizukuBridge.setLauncher(null);
        CliChannel.get().reset();
        CliChannel.setReadyMs(2200);
    }

    @Test
    public void handshakeWithServer() {
        FakeServer server = new FakeServer();
        server.attach();

        assertTrue("binder 应就绪", ShizukuBridge.connected());
        assertTrue("应视为已授权", ShizukuBridge.granted());
        assertEquals(2000, ShizukuBridge.serverUid());
        assertEquals("shell 2000", ShizukuBridge.describe());
    }

    @Test
    public void cliRunsFromAppPrivateCopy() throws Exception {
        seedNativeLibs();
        FakeServer server = new FakeServer();
        server.attach();

        assertNotNull(ShizukuBridge.openCli(RuntimeEnvironment.getApplication()));

        List<String> s = server.spawned;
        assertEquals("第一条路径就应成功，不做多余探测：" + s, 1, s.size());
        String first = s.get(0);
        assertTrue("应执行 App 私有目录里的副本：" + first, first.contains("/files/cli64"));
        assertNull("不应设置 working directory（chdir 会 error=13）", server.lastDir);
        assertTrue("route 应记录落位路径：" + ShizukuBridge.route(),
                ShizukuBridge.route().startsWith("私有目录"));
    }

    /** Robolectric 的 nativeLibraryDir 是 null，先造一份，copyToLocal 才有源可拷。 */
    private void seedNativeLibs() throws IOException {
        android.content.pm.ApplicationInfo ai =
                RuntimeEnvironment.getApplication().getApplicationInfo();
        File nl = new File(RuntimeEnvironment.getApplication().getCacheDir(), "native");
        nl.mkdirs();
        ai.nativeLibraryDir = nl.getAbsolutePath();
        for (String n : new String[]{"libcli64.so", "libchid.so", "libterm.so"}) {
            java.io.FileOutputStream o = new java.io.FileOutputStream(new File(nl, n));
            try {
                o.write(new byte[]{0x7f, 'E', 'L', 'F'});
            } finally {
                o.close();
            }
        }
    }

    @Test
    public void termStartsNewSessionWithWatchdog() throws Exception {
        seedNativeLibs();
        FakeServer server = new FakeServer();
        server.attach();

        assertNotNull(ShizukuBridge.openTerm(RuntimeEnvironment.getApplication(), 4242));
        String last = server.spawned.get(server.spawned.size() - 1);
        assertTrue("应执行私有目录里的 libterm：" + last, last.contains("/files/libterm"));
        assertTrue("应把 App pid 交给 watchdog：" + last, last.contains("--parent 4242"));
        assertTrue("应指定自有 shell：" + last, last.contains("--shell /system/bin/sh"));
    }

    @Test
    public void chidRunsInsideLibtermWithWatchdog() throws Exception {
        seedNativeLibs();
        FakeServer server = new FakeServer();
        server.attach();

        assertNotNull(ShizukuBridge.openChid(RuntimeEnvironment.getApplication(), 4242));
        String last = server.spawned.get(server.spawned.size() - 1);
        assertTrue("应执行私有目录里的 libterm：" + last, last.contains("/files/libterm"));
        assertTrue("应把 App pid 交给 watchdog：" + last, last.contains("--parent 4242"));
        assertTrue("应让 libterm 转去 exec chid：" + last, last.contains("--exec"));
        assertTrue("应带 chid 副本：" + last, last.contains("/files/libchid"));
        assertTrue("应把 root 作为 chid 参数：" + last, last.contains("--arg root"));
    }

    @Test
    public void rishScriptGetsPackageName() {
        String src = "export RISH_APPLICATION_ID=\"PKG\"\nexec app_process \"$@\"";
        String out = Rish.applyPackage(src, "af.shizuku.poc");
        assertTrue(out.contains("RISH_APPLICATION_ID=\"af.shizuku.poc\""));
        assertFalse("不能留占位符", out.contains("\"PKG\""));
        assertEquals("", Rish.applyPackage(null, "af.shizuku.poc"));
    }

    @Test
    public void handoffResolvesLibSoFromPmPath() {
        String apk = "package:/data/app/~~Zk1==/af.shizuku.plus.api-AbCd==/base.apk";
        assertEquals("/data/app/~~Zk1==/af.shizuku.plus.api-AbCd==/base.apk",
                RootHandoff.pickApk(apk));
        assertEquals("/data/app/~~Zk1==/af.shizuku.plus.api-AbCd==/lib/arm64/libshizuku.so",
                RootHandoff.soOf(RootHandoff.pickApk(apk)));
        assertEquals("", RootHandoff.pickApk("Error: package not found"));
        assertEquals("", RootHandoff.soOf(""));
        assertEquals(Shell.PKG_ORIG, RootHandoff.packages(Shell.PKG_ORIG)[0]);
        assertEquals("默认必须是原版 Shizuku", Shell.PKG_ORIG, RootHandoff.packages(null)[0]);
    }

    @Test
    public void handoffRunsLibSoThenWaitsForBinderBounce() {
        final String apk = "/data/app/~~Zk1==/af.shizuku.plus.api-AbCd==/base.apk";
        final String so = "/data/app/~~Zk1==/af.shizuku.plus.api-AbCd==/lib/arm64/libshizuku.so";
        final String[] ran = {""};
        final int[] n = {0};
        RootHandoff.Runner ex = new RootHandoff.Runner() {
            @Override
            public String run(String cmd, long ms) {
                if (cmd.equals("getenforce")) return "Permissive";
                if (cmd.startsWith("pm path")) return "package:" + apk;
                if (cmd.startsWith("ls -l")) return "-rwxr-xr-x 1 root root 1234 " + so;
                ran[0] = cmd;
                return "info: starter begin";
            }
        };
        RootHandoff.Status st = new RootHandoff.Status() {
            @Override
            public boolean connected() {
                n[0]++;
                return n[0] != 2;   // 第二次断开 → 说明服务端换了进程
            }

            @Override
            public String describe() {
                return "root 0";
            }
        };
        assertTrue("binder 断开又重连应判成功", RootHandoff.run(ex, st,
                new RootHandoff.Log() {
                    @Override
                    public void line(String text, int kind) {
                    }
                }, 3000));
        assertEquals("必须直接执行包里的 libshizuku.so", so + " --apk=" + apk, ran[0]);
    }

    @Test
    public void handoffTurnsOffSelinuxBeforeAnyPackageQuery() {
        final java.util.List<String> seen = new java.util.ArrayList<String>();
        final String[] enf = {"Enforcing"};
        RootHandoff.Runner ex = new RootHandoff.Runner() {
            @Override
            public String run(String cmd, long ms) {
                seen.add(cmd);
                if (cmd.equals("getenforce")) return enf[0];
                if (cmd.equals("setenforce 0")) {
                    enf[0] = "Permissive";
                    return "";
                }
                return "";
            }
        };
        RootHandoff.run(ex, new RootHandoff.Status() {
            @Override
            public boolean connected() {
                return false;
            }

            @Override
            public String describe() {
                return "";
            }
        }, new RootHandoff.Log() {
            @Override
            public void line(String text, int kind) {
            }
        }, 200);

        int set = seen.indexOf("setenforce 0");
        int path = seen.indexOf("pm path " + Shell.PKG_ORIG);
        assertTrue("必须先 setenforce 0", set >= 0);
        assertTrue("pm path 必须在关掉 SELinux 之后", path > set);
    }

    @Test
    public void handoffStopsWhenSelinuxStaysEnforcing() {
        final java.util.List<String> seen = new java.util.ArrayList<String>();
        RootHandoff.Runner ex = new RootHandoff.Runner() {
            @Override
            public String run(String cmd, long ms) {
                seen.add(cmd);
                if (cmd.equals("getenforce")) return "Enforcing";
                return "";
            }
        };
        boolean ok = RootHandoff.run(ex, new RootHandoff.Status() {
            @Override
            public boolean connected() {
                return false;
            }

            @Override
            public String describe() {
                return "";
            }
        }, new RootHandoff.Log() {
            @Override
            public void line(String text, int kind) {
            }
        }, 200);
        assertFalse("SELinux 关不掉就不该继续", ok);
        boolean touched = false;
        for (String c : seen) if (c.startsWith("pm path")) touched = true;
        assertFalse("关不掉 SELinux 时不能再 pm path", touched);
    }

    @Test
    public void terminalReceivesRootFromRemoteProcess() throws Exception {
        FakeServer server = new FakeServer();
        server.attach();
        CliChannel.get().reset();
        CliChannel.setReadyMs(0);
        ShizukuBridge.setLauncher(new ShizukuBridge.Launcher() {
            @Override
            public Session open(android.content.Context c, String kind) throws Exception {
                return new PipedCli("cli");
            }
        });

        Flow.reset();
        Flow.demo = false;

        act = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);

        click("开始提权");
        waitForText("Connected to the server.", 4000);
        assertTrue("应显示 cli64 提示行", hasText("Connected to the server."));
        assertTrue("启动行应标明身份", hasText("shell"));

        // 通道就绪后 UI 会自己"伪装输入" id 并回车；这里再手动补一条，覆盖手动路径
        EditText input = edit();
        assertNotNull("终端应有输入框", input);
        input.setText("id");
        input.onEditorAction(EditorInfo.IME_ACTION_SEND);
        waitForText("uid=0(root)", 4000);

        assertTrue("应看到 uid=0 输出", hasText("uid=0(root)"));
        assertTrue("应进入已确认状态", hasText("已确认 uid=0"));
        assertEquals(Flow.STEP_ROOT, Flow.step);
    }

    @Test
    public void uidZeroStillHandsOffThenReopensShizukuTerminal() throws Exception {
        FakeServer server = new FakeServer();
        server.attach();
        CliChannel.get().reset();
        CliChannel.setReadyMs(0);
        ShizukuBridge.setLauncher(new ShizukuBridge.Launcher() {
            @Override
            public Session open(android.content.Context c, String kind) throws Exception {
                return new PipedCli("cli".equals(kind) ? "cli" : "chid");
            }
        });
        // 模拟「POC 已经有 uid=0，但 gid 还是 1000」：serverUid()==0 也必须继续 handoff
        ShizukuBridge.uidOverride = 0;

        final List<String> seen = new ArrayList<String>();
        final String[] enf = {"Enforcing"};
        final int[] bounce = {0};
        TerminalPage.handoffRunner = new RootHandoff.Runner() {
            @Override
            public String run(String cmd, long ms) {
                seen.add(cmd);
                if (cmd.equals("getenforce")) return enf[0];
                if (cmd.equals("setenforce 0")) {
                    enf[0] = "Permissive";
                    return "";
                }
                if (cmd.startsWith("pm path"))
                    return "package:/data/app/~~x==/moe.shizuku.privileged.api-y==/base.apk";
                if (cmd.startsWith("ls -l"))
                    return "-rwxr-xr-x 1 root root 1234 /data/app/~~x==/moe.shizuku.privileged.api-y==/lib/arm64/libshizuku.so";
                return "info: starter begin";
            }
        };
        TerminalPage.handoffStatus = new RootHandoff.Status() {
            @Override
            public boolean connected() {
                bounce[0]++;
                return bounce[0] != 2;
            }

            @Override
            public String describe() {
                return "root 0";
            }
        };

        try {
            Flow.reset();
            Flow.demo = false;
            act = Robolectric.buildActivity(MainActivity.class).setup().get();
            ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);

            click("开始提权");
            waitForText("Connected to the server.", 4000);
            EditText input = edit();
            assertNotNull(input);
            input.setText("id");
            input.onEditorAction(EditorInfo.IME_ACTION_SEND);
            waitForText("uid=0(root)", 4000);

            waitForText("授权完成", 8000);
            assertTrue("uid=0 也必须继续执行 libshizuku.so（不能跳过 handoff）",
                    hasText("以 root 运行（uid=0）"));
            assertFalse("不应再出现「跳过 handoff」分支", hasText("跳过 libshizuku.so 重启"));

            int set = seen.indexOf("setenforce 0");
            int pm = -1;
            for (int i = 0; i < seen.size(); i++) {
                if (seen.get(i).startsWith("pm path")) {
                    pm = i;
                    break;
                }
            }
            assertTrue("必须先 setenforce 0", set >= 0);
            assertTrue("pm path 必须在 setenforce 0 之后（否则被 SELinux 拦成空输出）", pm > set);
            boolean ranSo = false;
            for (String c : seen) if (c.contains("libshizuku.so --apk=")) ranSo = true;
            assertTrue("必须执行原版 Shizuku 的 libshizuku.so", ranSo);

            waitForText("cli64 终端已自动退出", 6000);
            waitForText("检测到 Shizuku 已以 uid=0 运行", 6000);
            waitForText("chid: uid=0, gid=0", 6000);
            ShadowLooper.idleMainLooper(900, TimeUnit.MILLISECONDS);
            assertTrue("应直接进入 LKM 导入运行页，不再传回 Shizuku / Shizuku+",
                    hasText("导入并运行模块"));
            assertTrue("不应再弹出目标选择框", ShadowDialog.getLatestDialog() == null
                    || !ShadowDialog.getLatestDialog().isShowing());
        } finally {
            TerminalPage.handoffRunner = null;
            TerminalPage.handoffStatus = null;
            ShizukuBridge.uidOverride = null;
            Shizuku.onBinderReceived(null, null);
        }
    }

    /** 后台线程推进的 UI 更新要在主线程 idle 后才可见，所以循环等。 */
    private void waitForText(String needle, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            ShadowLooper.idleMainLooper(80, TimeUnit.MILLISECONDS);
            if (hasText(needle)) return;
            try {
                Thread.sleep(30);
            } catch (InterruptedException ignored) {
                return;
            }
        }
        ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS);
    }

    // ---------- 内存管道模拟的 cli64 ----------

    static class PipedCli implements Session {
        private final PipedInputStream appStdout = new PipedInputStream(1 << 16);
        private final PipedOutputStream appStdoutW = new PipedOutputStream(appStdout);
        private final PipedOutputStream appStdinW = new PipedOutputStream();
        private final PipedInputStream appStdin = new PipedInputStream(appStdinW, 1 << 12);
        private final String mode;
        private final Handler main = new Handler(Looper.getMainLooper());
        private Listener listener;

        PipedCli(String mode) throws IOException {
            this.mode = mode;
        }

        @Override
        public void start(Listener l) {
            this.listener = l;
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        BufferedReader br = new BufferedReader(new InputStreamReader(appStdin));
                        String line;
                        while ((line = br.readLine()) != null) {
                            if ("id".equals(line.trim())) {
                                emit("Server response:\nuid=0(root) gid=1000(system) groups=1000(system)");
                            } else if ("exit".equals(line.trim())) {
                                break;
                            } else {
                                emit("Server response:\n" + line + ": ok");
                            }
                        }
                    } catch (IOException ignored) {
                    }
                }
            }, "piped-cli");
            t.setDaemon(true);
            t.start();

            if ("chid".equals(mode)) {
                emit("chid: uid=0, gid=0");
            } else {
                emit("Connected to the server.\nEnter command (type 'exit' to quit):");
            }
        }

        private void emit(final String text) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (listener != null) listener.onLine(text, KIND_NORMAL);
                }
            });
        }

        @Override
        public void send(String line) {
            try {
                appStdinW.write((line + "\n").getBytes("UTF-8"));
                appStdinW.flush();
            } catch (IOException ignored) {
            }
        }

        @Override
        public void close() {
            try {
                appStdinW.close();
            } catch (IOException ignored) {
            }
        }
    }

    // ---------- 工具 ----------

    private void click(String label) {
        for (View v : all()) {
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE) {
                CharSequence t = ((TextView) v).getText();
                if (t != null && label.equals(t.toString())) {
                    v.performClick();
                    return;
                }
            }
        }
        throw new AssertionError("找不到按钮：" + label);
    }

    private EditText edit() {
        for (View v : all()) if (v instanceof EditText) return (EditText) v;
        return null;
    }

    private boolean hasText(String needle) {
        for (View v : all()) {
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE) {
                CharSequence t = ((TextView) v).getText();
                if (t != null && t.toString().contains(needle)) return true;
            }
        }
        return false;
    }

    private List<View> all() {
        List<View> out = new ArrayList<>();
        if (act != null && act.host != null) collect(act.host, out);
        return out;
    }

    private void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }
}
