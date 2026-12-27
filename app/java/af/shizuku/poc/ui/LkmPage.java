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

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.Channel;
import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.LkmRunner;
import af.shizuku.poc.core.Session;

/**
 * 一键链路的下半部分：不传回 Shizuku / Shizuku+，
 * 直接用 uid=0 / gid=0 的 root shell 执行 ksud insmod 加载内核模块。
 * 失败最多重试 3 次，三次仍失败提供手动导入 KO 文件。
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

    public LkmPage(MainActivity a) {
        super(a);
        build();
        if (Flow.demo) runDemo();
        else runReal();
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
        tc.addView(Ui.text(act, "KernelSU LKM · 一键加载", 19f, Ui.TEXT, true));
        TextView sub = Ui.mono(act, "ksud insmod " + LkmRunner.TMP_KO + " allow_shell=1", 10f, Ui.TEXT_3);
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
        String ksud = "/data/data/af.shizuku.poc/files/ksud";
        String[] lines = {
                "$ cp -f <files>/kernelsu.ko /data/local/tmp/kernelsu.ko",
                "— 第 1/3 次尝试 —",
                "$ dmesg -c >/dev/null 2>&1",
                "$ " + ksud + " insmod /data/local/tmp/kernelsu.ko allow_shell=1",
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
                    || s.startsWith("kernelsu ") ? Session.KIND_OK
                    : (s.startsWith("$") ? Session.KIND_ECHO : Session.KIND_DIM);
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    line(s, kind);
                }
            }, t);
            t += 260;
        }
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                finish(true, "com.sukisu.nova.ui", "kernelsu 20480 0 - Live 0xffffffc000000000 (OE)");
            }
        }, t + 300);
    }

    // ---------- 真机执行 ----------

    private void runReal() {
        line("$ " + LkmRunner.attemptCommands("<files>/ksud")[1], Session.KIND_ECHO);
        line("通道：" + Channel.name() + " · 最多重试 " + LkmRunner.MAX_ATTEMPTS + " 次", Session.KIND_DIM);

        new Thread(new Runnable() {
            @Override
            public void run() {
                if (!Channel.connect(act)) {
                    fail("执行通道未就绪：" + Channel.error(), false);
                    return;
                }
                if (!LkmRunner.assetsReady(act)) {
                    fail("APK 内缺少 kernelsu.ko 或 ksud 资源", false);
                    return;
                }
                try {
                    filesDir = LkmRunner.stage(act);
                    ksudPath = LkmRunner.ksudPath(filesDir);
                } catch (Throwable e) {
                    fail("释放内置资源失败：" + e.getMessage(), false);
                    return;
                }
                lineAsync("✓ ksud 已就位：" + ksudPath + " (0755)", Session.KIND_OK);

                for (int attempt = 1; attempt <= LkmRunner.MAX_ATTEMPTS; attempt++) {
                    lineAsync("— 第 " + attempt + "/" + LkmRunner.MAX_ATTEMPTS + " 次尝试 —",
                            Session.KIND_DIM);
                    String push = LkmRunner.pushKoCommand(filesDir);
                    lineAsync("$ " + push, Session.KIND_ECHO);
                    Channel.Result pr = Channel.exec(push, 25000);
                    dumpAsync(pr.out, Session.KIND_DIM);
                    if (!pr.alive) {
                        fail("root shell 在推送 KO 阶段断开", false);
                        return;
                    }

                    StringBuilder verify = new StringBuilder();
                    String[] cmds = LkmRunner.attemptCommands(ksudPath);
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

                fail("连续 " + LkmRunner.MAX_ATTEMPTS + " 次加载失败：内置 KO 可能与本设备内核不匹配，请手动导入 KO 文件",
                        true);
            }
        }).start();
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
            finish(true, "", LkmRunner.TMP_KO);
            return;
        }
        String launch = LkmRunner.launchCommand(manager);
        lineAsync("$ " + launch, Session.KIND_ECHO);
        Channel.Result l = Channel.exec(launch, 8000);
        dumpAsync(l.out, Session.KIND_DIM);
        lineAsync("✓ 已拉起 " + manager + "，内核将加冕其为 manager 并授权 Sukisu",
                Session.KIND_OK);
        finish(true, manager, LkmRunner.TMP_KO);
    }

    /** 三次失败后提供手动导入 KO 文件。 */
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
                            runReal();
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
                    LkmRunner.saveManualKo(act, act.getContentResolver().openInputStream(uri));
                    lineAsync("✓ 已导入手动选择的 kernelsu.ko", Session.KIND_OK);
                    runReal();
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
