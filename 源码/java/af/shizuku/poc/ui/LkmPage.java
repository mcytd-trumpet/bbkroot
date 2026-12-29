package af.shizuku.poc.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.Channel;
import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.LkmRunner;
import af.shizuku.poc.core.Session;
import af.shizuku.poc.core.ShizukuBridge;
import af.shizuku.poc.core.Whitelist;

/**
 * 一键链路的下半部分：不传回 Shizuku / Shizuku+，也不走易超时的 rish / chid，
 * 直接用已取得 root 的 shell（libterm）校验权限并加载内核模块。
 *
 * <p>每次加载前都复查：
 * <ol>
 *   <li>shell 权限是否为 uid=0 / gid=0；</li>
 *   <li>/proc/modules 是否已加载 kernelsu（已加载则跳过 insmod）；</li>
 *   <li>pm path 确认应用包名，私有目录里的 ksud 是否可执行（0755，不足则 chmod 修复）、
 *       kernelsu.ko 是否可读。</li>
 * </ol>
 * ksud 与 kernelsu.ko 均直接位于 /data/data/&lt;pkg&gt;/files，不复制到 /data/local/tmp。
 * 再校验 uname -r 与 KO 的 vermagic，防止错配模块导致内核恐慌：
 * <ul>
 *   <li>内核 == 4.14.193：用内置 KO，失败最多重试 3 次后提供手动导入；</li>
 *   <li>内核 != 4.14.193：跳过内置 KO，去 bbkroot 仓库检索匹配版本的 KO 并下载校验，
 *       命中则尝试加载；无匹配则直接让用户导入自己的 KO。</li>
 * </ul>
 */
public class LkmPage extends Page {

    public static final int REQ_PICK_KO = 4242;

    private LinearLayout logCol;
    private ScrollView scroll;
    private TextView cta;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean finished;
    private String filesDir = "";
    private String ksudPath = "";
    private String kernel = "";
    private byte[] manualKo;

    public LkmPage(MainActivity a) {
        super(a);
        build();
        if (Flow.demo) runDemo();
        else runReal(true);
    }

    private void build() {
        LinearLayout root = Ui.col(act);
        root.setPadding(0, act.statusBarHeight, 0, 0);
        addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = Ui.row(act);
        header.setPadding(Ui.dp(act, 8), Ui.dp(act, 6), Ui.dp(act, 16), Ui.dp(act, 4));
        FrameLayout back = new FrameLayout(act);
        back.setBackground(Ui.ripple(Ui.round(act, 0x00000000, 20), 0x22FFFFFF));
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40)));
        Icon bi = new Icon(act, Icon.BACK, Ui.TEXT_2, 21);
        FrameLayout.LayoutParams bilp = new FrameLayout.LayoutParams(Ui.dp(act, 21), Ui.dp(act, 21));
        bilp.gravity = Gravity.CENTER;
        back.addView(bi, bilp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.pop(true);
            }
        });
        Ui.pressScale(back);
        header.addView(back);
        header.addView(Ui.text(act, "导入并运行模块", 15f, Ui.TEXT, true), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(Ui.mono(act, "07 / 08", 10f, Ui.TEXT_3));
        root.addView(header);

        LinearLayout titleRow = Ui.row(act);
        titleRow.setPadding(Ui.dp(act, 20), Ui.dp(act, 6), Ui.dp(act, 20), Ui.dp(act, 10));
        LinearLayout tc = Ui.col(act);
        tc.addView(Ui.text(act, "KernelSU LKM · 校验后加载", 19f, Ui.TEXT, true));
        TextView sub = Ui.mono(act, "ksud insmod " + LkmRunner.KO_PATH + " allow_shell=1",
                10f, Ui.TEXT_3);
        sub.setPadding(0, Ui.dp(act, 3), 0, 0);
        tc.addView(sub);
        titleRow.addView(tc, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(titleRow);

        FrameLayout box = new FrameLayout(act);
        box.setBackground(Ui.roundStroke(act, Ui.TERM_BG, 18, Ui.TERM_BORDER, 1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.leftMargin = Ui.dp(act, 16);
        blp.rightMargin = Ui.dp(act, 16);
        box.setLayoutParams(blp);

        scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        logCol = Ui.col(act);
        logCol.setPadding(Ui.dp(act, 13), Ui.dp(act, 12), Ui.dp(act, 13), Ui.dp(act, 14));
        scroll.addView(logCol, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(box);

        cta = Ui.button(act, "执行中…", false, 54);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 54));
        clp.leftMargin = Ui.dp(act, 16);
        clp.rightMargin = Ui.dp(act, 16);
        clp.topMargin = Ui.dp(act, 12);
        clp.bottomMargin = Ui.dp(act, 16);
        cta.setLayoutParams(clp);
        cta.setAlpha(0.5f);
        cta.setEnabled(false);
        root.addView(cta);
    }

    private void line(String text, int kind) {
        int color;
        switch (kind) {
            case Session.KIND_OK: color = Ui.OK; break;
            case Session.KIND_ERR: color = Ui.ERROR; break;
            case Session.KIND_DIM: color = 0xFF8A8290; break;
            case Session.KIND_ECHO: color = Ui.PRIMARY; break;
            default: color = 0xFFD9D2DC;
        }
        TextView t = Ui.mono(act, text, 11f, color);
        t.setLineSpacing(Ui.dp(act, 2), 1f);
        t.setTextIsSelectable(true);
        logCol.addView(t);
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.scrollTo(0, Math.max(0, logCol.getHeight() - scroll.getHeight()));
            }
        });
    }

    private void dump(String out, int kind) {
        if (out == null || out.trim().isEmpty()) return;
        for (String s : out.split("\n")) {
            if (!s.trim().isEmpty()) line(s.trim(), kind);
        }
    }

    private void lineAsync(final String text, final int kind) {
        h.post(new Runnable() {
            @Override
            public void run() {
                line(text, kind);
            }
        });
    }

    private void dumpAsync(final String out, final int kind) {
        h.post(new Runnable() {
            @Override
            public void run() {
                dump(out, kind);
            }
        });
    }

    // ---------- 演示回放 ----------

    private void runDemo() {
        String ksud = LkmRunner.KSUD_PATH;
        String ko = LkmRunner.KO_PATH;
        String[] lines = {
                "$ id",
                "uid=0(root) gid=0(root) groups=0(root)",
                "✓ root shell 权限已确认：uid=0 gid=0",
                "$ cat /proc/modules | grep -i kernelsu",
                "✓ 尚未加载，继续",
                "$ " + LkmRunner.pmPathCommand(),
                "package:/data/app/~~demo==/" + LkmRunner.PKG + "-xxx==/base.apk",
                "✓ pm 已确认应用包名，直接使用 " + LkmRunner.PRIVATE_DIR,
                "$ ls -l " + ksud + "; test -x " + ksud + " && echo KSUD_EXEC_OK",
                "-rwxr-xr-x 1 root root 7308096 ksud",
                "KSUD_EXEC_OK",
                "✓ ksud 权限正常：0755 可执行",
                "$ ls -l " + ko + "; test -r " + ko + " && echo KO_READ_OK",
                "-rw-r--r-- 1 root root 6119744 kernelsu.ko",
                "KO_READ_OK",
                "✓ kernelsu.ko 可读，无需复制到 /data/local/tmp",
                "$ uname -r",
                "4.14.193",
                "✓ 匹配内置 KO 目标版本 4.14.193",
                "✓ vermagic 校验通过：4.14.193",
                "— 内置 KO · 第 1/3 次尝试 —",
                "$ dmesg -c >/dev/null 2>&1",
                "$ " + ksud + " insmod " + ko + " allow_shell=1",
                "kernelsu.ko loaded successfully!",
                "$ echo \"EXIT=$?\"",
                "EXIT=0",
                "$ cat /proc/modules | grep -i kernelsu",
                "kernelsu 20480 0 - Live 0xffffffc000000000 (OE)",
                "✓ KernelSU LKM 已加载（内核态 root）",
                "$ pm path com.sukisu.nova.ui",
                "package:/data/app/~~demo==/com.sukisu.nova.ui-xxx==/base.apk",
                "$ am start -n com.sukisu.nova.ui/.MainActivity",
                "✓ 已拉起 SukiSU 管理器，内核将加冕 manager 并授权 Sukisu"
        };
        long t = 120;
        for (int i = 0; i < lines.length; i++) {
            final String s = lines[i];
            final int kind = s.startsWith("✓") || s.startsWith("EXIT=0")
                    || s.startsWith("kernelsu ") || s.equals("KSUD_EXEC_OK")
                    || s.equals("KO_READ_OK")
                    ? Session.KIND_OK
                    : (s.startsWith("$") ? Session.KIND_ECHO : Session.KIND_DIM);
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    line(s, kind);
                }
            }, t);
            t += 180;
        }
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                finish(true, "com.sukisu.nova.ui", "kernelsu 20480 0 - Live 0xffffffc000000000 (OE)");
            }
        }, t + 300);
    }

    // ---------- 真机执行 ----------

    private void runReal(final boolean resetKo) {
        line("$ " + LkmRunner.idCommand(), Session.KIND_ECHO);
        line("通道：" + Channel.name() + " · 内置 KO 目标 " + LkmRunner.EXPECTED_KERNEL
                + " · 最多重试 " + LkmRunner.MAX_ATTEMPTS + " 次", Session.KIND_DIM);

        new Thread(new Runnable() {
            @Override
            public void run() {
                // Shizuku 原版从 system 切到 root 时 binder 会中断，随后自行恢复；
                // 延迟几秒再轮询 uid=0，稳定后才建立 root shell 并加载内核。
                // 白名单直连模式不依赖 Shizuku，直接跳过这一等待。
                if (Whitelist.active(act)) {
                    lineAsync("· 白名单直连模式：跳过 Shizuku binder 等待，直接用 cmd_skt 的 uid=0 通道",
                            Session.KIND_DIM);
                } else if (!waitForRootBinder()) {
                    fail("等待 Shizuku 切到 root 超时（binder 未恢复 uid=0），已阻止加载", false);
                    return;
                }
                boolean connected = false;
                for (int i = 0; i < 3 && !connected; i++) {
                    connected = Channel.connect(act);
                    if (!connected) {
                        lineAsync("! 执行通道未就绪（" + Channel.error() + "），2 秒后重试…",
                                Session.KIND_DIM);
                        sleep(2000);
                    }
                }
                if (!connected) {
                    fail("执行通道未就绪：" + Channel.error(), false);
                    return;
                }
                if (!LkmRunner.assetsReady(act)) {
                    fail("APK 内缺少 kernelsu.ko 或 ksud 资源", false);
                    return;
                }
                try {
                    filesDir = LkmRunner.stage(act);
                    if (resetKo) {
                        LkmRunner.restoreBundledKo(act);
                        manualKo = null;
                    }
                    ksudPath = LkmRunner.ksudPath(filesDir);
                } catch (Throwable e) {
                    fail("释放内置资源失败：" + e.getMessage(), false);
                    return;
                }
                lineAsync("✓ ksud 已就位：" + ksudPath + " (0755)", Session.KIND_OK);

                // 先确认这个 shell 自己已经是 uid=0 / gid=0，不靠继承
                lineAsync("$ " + LkmRunner.idCommand(), Session.KIND_ECHO);
                Channel.Result ir = Channel.exec(LkmRunner.idCommand(), 8000);
                dumpAsync(ir.out, Session.KIND_OK);
                boolean strict = LkmRunner.isRootShell(ir.out);
                boolean relaxed = Whitelist.active(act) && LkmRunner.isRootUid(ir.out);
                if (!ir.alive || (!strict && !relaxed)) {
                    fail("当前 shell 不是 uid=0 的 root，已阻止加载（"
                            + (ir.out == null ? "无输出" : ir.out.trim()) + "）", false);
                    return;
                }
                if (strict) {
                    lineAsync("✓ root shell 权限已确认：uid=0 gid=0", Session.KIND_OK);
                } else {
                    lineAsync("✓ root 权限已确认：uid=0（白名单直连 cmd_skt；gid 未归零，insmod 只需 uid=0）",
                            Session.KIND_OK);
                }

                decideAndLoad();
            }
        }).start();
    }

    /** 交接后 binder 会中断，延迟约 3 秒再轮询等待 Shizuku 恢复为 uid=0。 */
    private boolean waitForRootBinder() {
        lineAsync("→ 等待 Shizuku 从 system→root 切换后 binder 恢复（约 3 秒）…",
                Session.KIND_DIM);
        boolean notified = false;
        for (int i = 0; i < 12; i++) {
            sleep(i < 3 ? 1000 : 800);
            if (ShizukuBridge.connected() && ShizukuBridge.serverIsRoot()) {
                lineAsync("✓ Shizuku binder 已恢复，服务端 uid=0", Session.KIND_OK);
                return true;
            }
            if (!notified) {
                notified = true;
                lineAsync("· 服务重启中，binder 暂不可用，延迟后继续尝试…", Session.KIND_DIM);
            }
        }
        return false;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    /** 每次加载前的预检：已加载则跳过、pm 路径与文件权限复查；返回 false 表示应停止后续加载。 */
    private boolean preflight() {
        Channel.Result pre = Channel.exec(LkmRunner.moduleCheckCommand(), 6000);
        if (LkmRunner.loaded(pre.out)) {
            lineAsync("✓ " + LkmRunner.moduleCheckCommand(), Session.KIND_ECHO);
            dumpAsync(pre.out, Session.KIND_OK);
            lineAsync("✓ KernelSU LKM 已加载，跳过 insmod", Session.KIND_OK);
            launchManager();
            return false;
        }
        String pm = LkmRunner.pmPathCommand();
        lineAsync("$ " + pm, Session.KIND_ECHO);
        Channel.Result pmr = Channel.exec(pm, 6000);
        dumpAsync(pmr.out, Session.KIND_DIM);
        if (!LkmRunner.pkgVisible(pmr.out)) {
            lineAsync("· pm 未返回 " + LkmRunner.PKG + "，仍按私有目录 "
                    + LkmRunner.PRIVATE_DIR + " 执行", Session.KIND_DIM);
        }
        String permCmd = LkmRunner.ksudPermCommand(ksudPath);
        lineAsync("$ " + permCmd, Session.KIND_ECHO);
        Channel.Result pr = Channel.exec(permCmd, 6000);
        dumpAsync(pr.out, Session.KIND_DIM);
        if (!LkmRunner.ksudExecutable(pr.out)) {
            lineAsync("! ksud 缺少可执行权限，修复为 0755", Session.KIND_DIM);
            String chmod = LkmRunner.chmodKsudCommand(ksudPath);
            lineAsync("$ " + chmod, Session.KIND_ECHO);
            dumpAsync(Channel.exec(chmod, 6000).out, Session.KIND_DIM);
            Channel.Result re = Channel.exec(permCmd, 6000);
            if (!LkmRunner.ksudExecutable(re.out)) {
                fail("ksud 权限修复失败，无法执行 insmod", false);
                return false;
            }
            lineAsync("✓ ksud 权限已修复：0755 可执行", Session.KIND_OK);
        } else {
            lineAsync("✓ ksud 权限正常：0755 可执行", Session.KIND_OK);
        }
        String koPerm = LkmRunner.koPermCommand(LkmRunner.koPath(filesDir));
        lineAsync("$ " + koPerm, Session.KIND_ECHO);
        Channel.Result kor = Channel.exec(koPerm, 6000);
        dumpAsync(kor.out, Session.KIND_DIM);
        if (!LkmRunner.koReadable(kor.out)) {
            fail("私有目录里的 " + LkmRunner.KO_PATH + " 不可读，无法加载", false);
            return false;
        }
        lineAsync("✓ kernelsu.ko 可读：直接执行私有目录路径，无需复制", Session.KIND_OK);
        return true;
    }

    /** 确定 KO 来源并加载（手动 KO → 内置 KO → 仓库匹配 KO）。 */
    private void decideAndLoad() {
        if (!preflight()) return;

        Channel.Result ur = Channel.exec(LkmRunner.unameCommand(), 8000);
        lineAsync("$ " + LkmRunner.unameCommand(), Session.KIND_ECHO);
        dumpAsync(ur.out, Session.KIND_OK);
        kernel = LkmRunner.kernelVersion(ur.out);
        if (!ur.alive || kernel.isEmpty()) {
            fail("无法读取设备内核版本，已阻止加载以避免内核恐慌，请手动导入 KO 文件", true);
            return;
        }
        lineAsync("✓ 设备内核：" + kernel, Session.KIND_OK);

        // 手动导入的 KO 优先，仍强制校验 vermagic
        if (manualKo != null) {
            if (!LkmRunner.koMatches(kernel, manualKo)) {
                fail("已阻止加载：手动 KO 的 vermagic 为 "
                        + LkmRunner.vermagicKernel(manualKo) + "，与设备内核 "
                        + kernel + " 不一致，请重新导入匹配的 KO", true);
                return;
            }
            lineAsync("✓ 手动 KO 的 vermagic 校验通过：" + kernel, Session.KIND_OK);
            tryLoad("手动导入 KO");
            return;
        }

        if (LkmRunner.EXPECTED_KERNEL.equals(kernel)) {
            lineAsync("✓ 内核匹配内置 KO 目标版本 " + LkmRunner.EXPECTED_KERNEL, Session.KIND_OK);
            byte[] bundled;
            try {
                bundled = LkmRunner.readKo(act);
            } catch (Throwable e) {
                fail("读取内置 KO 失败：" + e.getMessage(), true);
                return;
            }
            if (!LkmRunner.koMatches(kernel, bundled)) {
                fail("已阻止加载：内置 KO 的 vermagic 为 "
                        + LkmRunner.vermagicKernel(bundled) + "，与设备内核 "
                        + kernel + " 不一致，请手动导入匹配的 KO", true);
                return;
            }
            lineAsync("✓ vermagic 校验通过：" + kernel, Session.KIND_OK);
            tryLoad("内置 KO");
            return;
        }

        // 非 4.14.193：绝不尝试内置 KO
        lineAsync("! 内核不是 " + LkmRunner.EXPECTED_KERNEL
                + "，跳过内置 KO 以避免不兼容模块导致内核恐慌", Session.KIND_ERR);
        lineAsync("→ 检索 bbkroot 仓库中匹配 " + kernel + " 的内核模块…", Session.KIND_DIM);
        LkmRunner.KoCandidate cand;
        try {
            cand = LkmRunner.findInRepo(kernel);
        } catch (Throwable e) {
            fail("仓库检索失败：" + e.getMessage() + "，请手动导入你自己的 KO 文件", true);
            return;
        }
        if (cand == null) {
            fail("bbkroot 仓库中未找到匹配 " + kernel + " 的内核模块，请手动导入你自己的 KO 文件",
                    true);
            return;
        }
        lineAsync("✓ 仓库命中：" + cand.name + "（vermagic=" + kernel + "）", Session.KIND_OK);
        try {
            LkmRunner.saveKo(act, cand.data);
        } catch (Throwable e) {
            fail("保存仓库 KO 失败：" + e.getMessage(), true);
            return;
        }
        tryLoad("仓库 KO " + cand.name);
    }

    /** 用已通过 vermagic 校验的 KO 执行四行加载命令，每次尝试前复查模块与权限，最多重试 3 次。 */
    private void tryLoad(String label) {
        for (int attempt = 1; attempt <= LkmRunner.MAX_ATTEMPTS; attempt++) {
            if (!preflight()) return;
            lineAsync("— " + label + " · 第 " + attempt + "/" + LkmRunner.MAX_ATTEMPTS + " 次尝试 —",
                    Session.KIND_DIM);

            StringBuilder verify = new StringBuilder();
            String[] cmds = LkmRunner.attemptCommands(ksudPath, LkmRunner.koPath(filesDir));
            for (String cmd : cmds) {
                lineAsync("$ " + cmd, Session.KIND_ECHO);
                Channel.Result r = Channel.exec(cmd, 20000);
                dumpAsync(r.out, cmd.startsWith("echo ") ? Session.KIND_OK : Session.KIND_DIM);
                if (cmd.startsWith("cat /proc/modules")) verify.append(r.out);
                if (!r.alive) {
                    fail("root shell 在加载阶段断开", false);
                    return;
                }
            }
            if (LkmRunner.loaded(verify.toString())) {
                lineAsync("✓ KernelSU LKM 已加载，内核态 root 就绪", Session.KIND_OK);
                Channel.Result dm = Channel.exec(LkmRunner.dmesgCommand(), 8000);
                dumpAsync(dm.out, Session.KIND_DIM);
                launchManager();
                return;
            }
            lineAsync("✗ 本次加载失败", Session.KIND_ERR);
            Channel.Result dm = Channel.exec(LkmRunner.dmesgCommand(), 8000);
            dumpAsync(dm.out, Session.KIND_DIM);
        }

        fail("连续 " + LkmRunner.MAX_ATTEMPTS + " 次加载失败（" + label
                + "）：请手动导入匹配 " + kernel + " 的 KO 文件", true);
    }

    private void launchManager() {
        String manager = "";
        for (String pkg : LkmRunner.MANAGERS) {
            String probe = LkmRunner.managerProbeCommand(pkg);
            lineAsync("$ " + probe, Session.KIND_ECHO);
            Channel.Result p = Channel.exec(probe, 6000);
            manager = LkmRunner.findManager(p.out);
            if (!manager.isEmpty()) {
                dumpAsync(p.out, Session.KIND_OK);
                break;
            }
        }
        if (manager.isEmpty()) {
            lineAsync("! 未检测到 SukiSU / KernelSU 管理器，请先安装后重新一键执行", Session.KIND_ERR);
            lineAsync("内核已加载，安装管理器后内核会自动加冕 manager。", Session.KIND_DIM);
            finish(true, "", LkmRunner.KO_PATH);
            return;
        }
        String launch = LkmRunner.launchCommand(manager);
        lineAsync("$ " + launch, Session.KIND_ECHO);
        Channel.Result l = Channel.exec(launch, 8000);
        dumpAsync(l.out, Session.KIND_DIM);
        lineAsync("✓ 已拉起 " + manager + "，内核将加冕其为 manager 并授权 Sukisu",
                Session.KIND_OK);
        finish(true, manager, LkmRunner.KO_PATH);
    }

    /** 加载失败或无匹配仓库 KO 时提供手动导入 KO 文件。 */
    private void fail(final String reason, final boolean manualKo) {
        h.post(new Runnable() {
            @Override
            public void run() {
                if (finished) return;
                finished = true;
                line("✗ " + reason, Session.KIND_ERR);
                cta.setText(manualKo ? "手动导入 KO 文件" : "重试");
                cta.setAlpha(1f);
                cta.setEnabled(true);
                cta.setBackground(Ui.ripple(Ui.round(act, Ui.PRIMARY, 18), 0x33000000));
                cta.setTextColor(Ui.ON_PRIMARY);
                cta.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (manualKo) {
                            pickKo();
                        } else {
                            finished = false;
                            logCol.removeAllViews();
                            cta.setText("执行中…");
                            cta.setAlpha(0.5f);
                            cta.setEnabled(false);
                            runReal(false);
                        }
                    }
                });
            }
        });
    }

    private void pickKo() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        act.startActivityForResult(intent, REQ_PICK_KO);
    }

    /** 从 MainActivity.onActivityResult 转发用户选中的 KO 文件。 */
    public void onKoPicked(final Uri uri) {
        if (uri == null) return;
        finished = false;
        logCol.removeAllViews();
        cta.setText("导入中…");
        cta.setAlpha(0.5f);
        cta.setEnabled(false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    java.io.InputStream in = act.getContentResolver().openInputStream(uri);
                    if (in == null) throw new IOException("无法打开所选文件");
                    byte[] data;
                    try {
                        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            if (out.size() + n > 30 * 1024 * 1024) throw new IOException("文件超出 30MB 上限");
                            out.write(buf, 0, n);
                        }
                        data = out.toByteArray();
                    } finally {
                        in.close();
                    }
                    if (kernel.isEmpty()) {
                        Channel.Result ur = Channel.exec(LkmRunner.unameCommand(), 8000);
                        kernel = LkmRunner.kernelVersion(ur.out);
                    }
                    String ver = LkmRunner.vermagicKernel(data);
                    lineAsync("KO vermagic=" + (ver.isEmpty() ? "未识别" : ver)
                            + " · 设备内核=" + kernel, Session.KIND_DIM);
                    if (!LkmRunner.koMatches(kernel, data)) {
                        fail("已阻止加载：KO 的 vermagic 与设备内核 " + kernel
                                + " 不一致，可能导致内核恐慌，请重新选择匹配的 KO", true);
                        return;
                    }
                    LkmRunner.saveKo(act, data);
                    manualKo = data;
                    lineAsync("✓ 已导入手动选择的 kernelsu.ko，vermagic 校验通过", Session.KIND_OK);
                    runReal(false);
                } catch (Throwable e) {
                    fail("导入 KO 失败：" + e.getMessage(), true);
                }
            }
        }).start();
    }

    private void finish(boolean ok, String manager, String moduleLine) {
        h.post(new Runnable() {
            @Override
            public void run() {
                if (finished) return;
                finished = true;
                Flow.lkmLoaded = ok;
                Flow.managerPkg = manager == null ? "" : manager;
                Flow.moduleLine = moduleLine == null ? "" : moduleLine;
                Flow.step = Flow.STEP_DONE;
                line("done · 一键临时 root 完成", Session.KIND_OK);
                cta.setText("查看结果");
                cta.setAlpha(1f);
                cta.setEnabled(true);
                cta.setBackground(Ui.ripple(Ui.round(act, Ui.PRIMARY, 18), 0x33000000));
                cta.setTextColor(Ui.ON_PRIMARY);
                cta.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        act.push(new SuccessPage(act), true);
                    }
                });
            }
        });
    }
}
