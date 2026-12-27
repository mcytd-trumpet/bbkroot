package af.shizuku.poc.ui;

import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.Channel;
import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.Session;
import af.shizuku.poc.core.Shell;
import af.shizuku.poc.core.ShizukuBridge;

public class ScanPage extends Page {

    private LinearLayout logCol;
    private ScrollView scroll;
    private TextView cta;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean finished;

    public ScanPage(MainActivity a) {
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
        header.addView(Ui.text(act, "扫描与交接", 15f, Ui.TEXT, true), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(Ui.mono(act, "06 / 06", 10f, Ui.TEXT_3));
        root.addView(header);

        LinearLayout titleRow = Ui.row(act);
        titleRow.setPadding(Ui.dp(act, 20), Ui.dp(act, 6), Ui.dp(act, 20), Ui.dp(act, 10));
        LinearLayout tc = Ui.col(act);
        tc.addView(Ui.text(act, "定位 libshizuku.so", 19f, Ui.TEXT, true));
        TextView sub = Ui.mono(act, Flow.targetPkg, 10f, Ui.TEXT_3);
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

        cta = Ui.button(act, "扫描中…", false, 54);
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

    // ---------- 演示回放 ----------

    private void runDemo() {
        final String pkg = Flow.targetPkg;
        final String hash = "~~79hdPiHcLdyKbZXtzL2I8A==";
        final String dir = hash + "/" + pkg + "-mlCrgwuOTc-AyfH3X5l7cw==";
        final String path = "/data/app/" + dir + "/lib/arm64/libshizuku.so";

        long t = 120;
        at(t, "$ " + Shell.scanCommand(pkg), Session.KIND_ECHO); t += 380;
        at(t, "resolving package dirs …", Session.KIND_DIM); t += 360;
        at(t, "/data/app/" + hash, Session.KIND_DIM); t += 220;
        at(t, "  " + pkg + "-mlCrgwuOTc-AyfH3X5l7cw==", Session.KIND_DIM); t += 420;
        at(t, "probing lib/arm64 …", Session.KIND_DIM); t += 460;
        at(t, "+ " + path, Session.KIND_OK); t += 380;
        at(t, "candidate 1/1 · arm64 preferred", Session.KIND_DIM); t += 420;
        at(t, "$ " + path, Session.KIND_ECHO); t += 500;
        at(t, "handshake · uid=0 gid=0", Session.KIND_OK); t += 300;
        at(t, "binder: service registered", Session.KIND_OK); t += 340;
        at(t, "permission granted to " + Flow.targetLabel(), Session.KIND_OK);
        final long end = t + 380;
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                finish(path, true);
            }
        }, end);
    }

    private void at(long t, final String text, final int kind) {
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                line(text, kind);
            }
        }, t);
    }

    // ---------- 真机执行 ----------

    private void runReal() {
        final String pkg = Flow.targetPkg;
        final String scan = Shell.scanCommand(pkg);
        line("$ " + scan, Session.KIND_ECHO);
        line("通道：" + Channel.name() + " · 目标 " + pkg + " · " + ShizukuBridge.describe(), Session.KIND_DIM);

        new Thread(new Runnable() {
            @Override
            public void run() {
                final StringBuilder trace = new StringBuilder();
                String path = "";

                if (!Channel.connect(act)) {
                    final String err = Channel.error();
                    h.post(new Runnable() {
                        @Override
                        public void run() {
                            line("✗ 执行通道未就绪：" + err, Session.KIND_ERR);
                            finishFail();
                        }
                    });
                    return;
                }

                // 同一个 cli64 通道，两条 ls 只差 ABI 目录
                String[] probes = {
                        scan,
                        "ls -d /data/app/*" + pkg + "*/lib/arm64-v8a/libshizuku.so"
                };
                for (String probe : probes) {
                    Channel.Result r = Channel.exec(probe, 8000);
                    trace.append(r.out).append('\n');
                    path = Shell.findLibPath(r.out, pkg);
                    if (!path.isEmpty()) break;
                }

                if (path.isEmpty()) {
                    String self = scanSelf(pkg);
                    if (!self.isEmpty()) {
                        path = self;
                        trace.append("(fallback) ").append(self);
                    }
                }

                final String finalPath = path;
                final String finalTrace = trace.toString();
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!finalTrace.trim().isEmpty()) {
                            for (String s : finalTrace.split("\n")) {
                                if (!s.trim().isEmpty()) line(s.trim(), Session.KIND_DIM);
                            }
                        }
                        if (finalPath.isEmpty()) {
                            finishFail();
                        } else {
                            line("+ " + finalPath, Session.KIND_OK);
                            executeLib(finalPath);
                        }
                    }
                });
            }
        }).start();
    }

    /** app 自身能读到的路径兜底（多数设备只能命中自己或已共享的包）。 */
    private String scanSelf(String pkg) {
        File base = new File("/data/app");
        File[] kids = base.listFiles();
        if (kids == null) return "";
        for (File k : kids) {
            File[] subs = k.listFiles();
            if (subs == null) continue;
            for (File s : subs) {
                if (!s.getName().startsWith(pkg)) continue;
                File lib = new File(s, "lib/arm64/libshizuku.so");
                if (lib.exists()) return lib.getAbsolutePath();
                File lib2 = new File(s, "lib/arm64-v8a/libshizuku.so");
                if (lib2.exists()) return lib2.getAbsolutePath();
            }
        }
        return "";
    }

    private void executeLib(final String path) {
        line("$ " + path, Session.KIND_ECHO);
        new Thread(new Runnable() {
            @Override
            public void run() {
                // 仍然是同一条 cli64 通道：cli64 把这一行交给 cmd_skt 服务端执行，
                // 服务端已是 root/shell 身份，不需要再经 sh 或 linker64 包一层。
                final Channel.Result r = Channel.exec(path, 6000);
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        String o = r.out;
                        if (!o.isEmpty()) {
                            for (String s : o.split("\n")) {
                                if (!s.trim().isEmpty()) line(s.trim(), Session.KIND_OK);
                            }
                        }
                        if (!r.alive) {
                            line("✗ 通道已断开，交接未完成", Session.KIND_ERR);
                            finishFail();
                        } else if (o.contains("Permission denied") || o.contains("No such file")) {
                            line("✗ 服务端拒绝执行该路径", Session.KIND_ERR);
                            finishFail();
                        } else {
                            line("handshake ok · 服务已在目标进程内注册", Session.KIND_OK);
                            finish(path, true);
                        }
                    }
                });
            }
        }).start();
    }

    private void finish(String path, boolean ok) {
        if (finished) return;
        finished = true;
        // 授权完成：root shell 与 cli64 都用不上了，立刻清场
        Channel.shutdown();
        Flow.libPath = path;
        Flow.step = Flow.STEP_DONE;
        line("done · 权限已交接给 " + Flow.targetLabel(), Session.KIND_OK);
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

    private void finishFail() {
        if (finished) return;
        finished = true;
        line("✗ 未定位到 libshizuku.so", Session.KIND_ERR);
        line("需要 root 上下文才能列 /data/app；可切到演示回放看完整链路。", Session.KIND_DIM);
        cta.setText("切换演示回放");
        cta.setAlpha(1f);
        cta.setEnabled(true);
        cta.setBackground(Ui.ripple(Ui.round(act, Ui.PRIMARY, 18), 0x33000000));
        cta.setTextColor(Ui.ON_PRIMARY);
        cta.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Flow.demo = true;
                finished = false;
                logCol.removeAllViews();
                cta.setText("扫描中…");
                cta.setAlpha(0.5f);
                cta.setEnabled(false);
                cta.setBackground(Ui.round(act, 0xFF2A262A, 18));
                runDemo();
            }
        });
    }
}
