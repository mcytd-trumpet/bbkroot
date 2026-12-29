package af.shizuku.poc.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.Binaries;
import af.shizuku.poc.core.DemoSession;
import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.RealSession;
import af.shizuku.poc.core.RunLog;
import af.shizuku.poc.core.CliChannel;
import af.shizuku.poc.core.CliSession;
import af.shizuku.poc.core.RootHandoff;
import af.shizuku.poc.core.Session;
import af.shizuku.poc.core.Shell;
import af.shizuku.poc.core.ShizukuBridge;
import af.shizuku.poc.core.Whitelist;

public class TerminalPage extends Page {

    public static final int MODE_CLI = 0;
    /** Shizuku 官方终端（rish）：交接完成后在里面执行 libchid.so。 */
    public static final int MODE_SHIZUKU = 1;

    private final int mode;

    private Session session;
    private LinearLayout termCol;
    private ScrollView termScroll;
    private LinearLayout hintBar;
    private TextView hintTitle;
    private TextView hintText;
    private TextView hintAction;
    private TextView hintSecondary;
    private LinearLayout chipRow;
    private EditText input;
    private TextView promptView;
    private TextView statusPill;

    private final android.os.Handler h = new android.os.Handler();
    private boolean awaiting;
    private String lastOutput;
    private String lastCmd = "";
    private boolean manual;
    private boolean resolved;
    private boolean started;
    private int lineCount;
    private int binderTries;
    /** root 交接进行中，避免重复点击把 libshizuku.so 拉起两次。 */
    private boolean handingOff;

    /** 测试注入口：生产为 null，走真实 CliChannel + Shizuku 连接状态。 */
    public static RootHandoff.Runner handoffRunner;
    public static RootHandoff.Status handoffStatus;

    /**
     * 通道就绪后伪装一次用户输入：逐字敲入 id，再回车。
     * cli64 的 connect 窗口由 {@link af.shizuku.poc.core.CliChannel} 保证，
     * 这里只留一点点延迟，让"就绪"那行先渲染出来。
     */
    private static final long READY_QUIET_MS = 420;
    private static final long REPLY_WAIT_MS = 2600;

    private long bootAt;
    private boolean autoFed;
    private boolean exited;
    /** chid 落到 uid=0 但 gid 没归零时只报一次，避免刷屏。 */
    private boolean gidWarned;

    private final Runnable timeoutCheck = new Runnable() {
        @Override
        public void run() {
            if (!awaiting) return;
            awaiting = false;
            failWith(lastOutput);
        }
    };

    /** 通道就绪后伪装一次用户输入：逐字敲入 id，再回车。 */
    private final Runnable readyTick = new Runnable() {
        @Override
        public void run() {
            if (!started || resolved || autoFed || exited) return;
            if (mode != MODE_CLI) return;
            autoFed = true;
            setPill("● ready", Ui.PRIMARY, 0x1FEBB2FF, 0x33EBB2FF);
            appendLine("→ 伪装用户输入：id ⏎", Session.KIND_DIM);
            typeInto("id");
        }
    };

    /**
     * rish 连上之后，自动把 libchid.so 敲进去。
     *
     * <p>参数用 {@code root:root:root} 而不是单个 {@code root}：
     * libchid 把第一段当 uid、第二段当 gid、后面每段都是 supplementary group，
     * 单参数只会走 getpwnam 的默认值。显式写全，setgroups/setgid/setuid 三步都会执行。
     */
    private final Runnable chidTick = new Runnable() {
        @Override
        public void run() {
            if (!started || resolved || autoFed || exited) return;
            if (mode != MODE_SHIZUKU) return;
            autoFed = true;
            setPill("● root", Ui.PRIMARY, 0x1FEBB2FF, 0x33EBB2FF);
            final String cmd = ShizukuBridge.chidPath(act) + " root:root:root";
            appendLine("→ 在 Shizuku 终端里执行：", Session.KIND_DIM);
            appendLine("  " + cmd, Session.KIND_ECHO);
            typeInto(cmd);
            h.removeCallbacks(chidCheck);
            h.postDelayed(chidCheck, 6000);
        }
    };

    /** 6 秒还没看到 chid 的输出，说明这行没被 shell 读到，提示手动补一次。 */
    private final Runnable chidCheck = new Runnable() {
        @Override
        public void run() {
            if (resolved || exited || mode != MODE_SHIZUKU) return;
            setPill("● waiting", Ui.TEXT_3, 0x14FFFFFF, 0x22FFFFFF);
            appendLine("没等到 chid 的输出：rish 可能还没连上 binder，写入被丢掉了。",
                    Session.KIND_DIM);
            appendLine("在下面输入框回车执行一次上面那条命令即可。", Session.KIND_DIM);
        }
    };

    public TerminalPage(MainActivity a, int mode) {
        super(a);
        this.mode = mode;
        build();
        startSession();
    }

    private void build() {
        LinearLayout root = Ui.col(act);
        root.setPadding(0, act.statusBarHeight, 0, 0);
        addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(header());

        FrameLayout termWrap = new FrameLayout(act);
        termWrap.setBackground(Ui.roundStroke(act, Ui.TERM_BG, 18, Ui.TERM_BORDER, 1));
        LinearLayout.LayoutParams twlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        twlp.leftMargin = Ui.dp(act, 14);
        twlp.rightMargin = Ui.dp(act, 14);
        twlp.topMargin = Ui.dp(act, 4);
        termWrap.setLayoutParams(twlp);

        termScroll = new ScrollView(act);
        termScroll.setVerticalScrollBarEnabled(false);
        termScroll.setClipToPadding(false);
        termCol = Ui.col(act);
        termCol.setPadding(Ui.dp(act, 13), Ui.dp(act, 12), Ui.dp(act, 13), Ui.dp(act, 14));
        termScroll.addView(termCol, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        termWrap.addView(termScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        termWrap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (input != null) {
                    input.requestFocus();
                    act.getWindow().setSoftInputMode(
                            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                }
            }
        });
        root.addView(termWrap);

        root.addView(hintBar());
        root.addView(inputArea());
    }

    private View header() {
        LinearLayout bar = Ui.row(act);
        bar.setPadding(Ui.dp(act, 8), Ui.dp(act, 6), Ui.dp(act, 14), Ui.dp(act, 8));

        FrameLayout back = new FrameLayout(act);
        back.setBackground(Ui.ripple(Ui.round(act, 0x00000000, 20), 0x22FFFFFF));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40));
        back.setLayoutParams(blp);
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
        bar.addView(back);

        LinearLayout titles = Ui.col(act);
        titles.setPadding(Ui.dp(act, 6), 0, 0, 0);
        String t1 = mode == MODE_CLI ? "cli64" : "Shizuku shell";
        String t2 = mode == MODE_CLI ? "cmd_skt · aarch64" : "rish · uid=0 · 独立会话";
        titles.addView(Ui.text(act, t1, 14.5f, Ui.TEXT, true));
        TextView sub = Ui.mono(act, t2, 9.5f, Ui.TEXT_3);
        sub.setPadding(0, Ui.dp(act, 1), 0, 0);
        titles.addView(sub);
        bar.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        statusPill = Ui.mono(act, "● live", 9.5f, Ui.PRIMARY);
        statusPill.setPadding(Ui.dp(act, 9), Ui.dp(act, 5), Ui.dp(act, 9), Ui.dp(act, 5));
        statusPill.setBackground(Ui.roundStroke(act, 0x1FEBB2FF, 9, 0x33EBB2FF, 1));
        bar.addView(statusPill);
        return bar;
    }

    private View hintBar() {
        hintBar = Ui.col(act);
        hintBar.setBackground(Ui.roundStroke(act, 0x1AEBB2FF, 16, 0x40EBB2FF, 1));
        hintBar.setPadding(Ui.dp(act, 14), Ui.dp(act, 11), Ui.dp(act, 14), Ui.dp(act, 11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(act, 14);
        lp.rightMargin = Ui.dp(act, 14);
        lp.topMargin = Ui.dp(act, 10);
        hintBar.setLayoutParams(lp);
        hintBar.setVisibility(View.GONE);

        hintTitle = Ui.text(act, "", 12.5f, Ui.PRIMARY, true);
        hintText = Ui.text(act, "", 11f, Ui.TEXT_2);
        hintText.setPadding(0, Ui.dp(act, 3), 0, 0);

        hintAction = Ui.text(act, "继续", 12.5f, Ui.ON_PRIMARY, true);
        hintAction.setGravity(Gravity.CENTER);
        hintAction.setPadding(Ui.dp(act, 14), Ui.dp(act, 9), Ui.dp(act, 14), Ui.dp(act, 9));
        hintAction.setBackground(Ui.ripple(Ui.round(act, Ui.PRIMARY, 12), 0x33000000));
        Ui.pressScale(hintAction);

        LinearLayout top = Ui.row(act);
        LinearLayout col = Ui.col(act);
        col.addView(hintTitle);
        col.addView(hintText);
        top.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(hintAction);
        hintBar.addView(top);

        hintSecondary = Ui.text(act, "", 11.5f, Ui.TEXT_2, true);
        hintSecondary.setGravity(Gravity.CENTER);
        hintSecondary.setPadding(Ui.dp(act, 12), Ui.dp(act, 8), Ui.dp(act, 12), Ui.dp(act, 8));
        hintSecondary.setBackground(Ui.ripple(
                Ui.roundStroke(act, 0x00000000, 11, 0x33FFFFFF, 1), 0x22FFFFFF));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.gravity = Gravity.END;
        slp.topMargin = Ui.dp(act, 9);
        hintSecondary.setLayoutParams(slp);
        hintSecondary.setVisibility(View.GONE);
        Ui.pressScale(hintSecondary);
        hintBar.addView(hintSecondary);
        return hintBar;
    }

    private View inputArea() {
        LinearLayout area = Ui.col(act);
        area.setPadding(Ui.dp(act, 14), Ui.dp(act, 10), Ui.dp(act, 14), Ui.dp(act, 12));

        LinearLayout row = Ui.row(act);
        row.setBackground(Ui.roundStroke(act, 0xFF1A171A, 14, 0x2EFFFFFF, 1));
        row.setPadding(Ui.dp(act, 12), Ui.dp(act, 3), Ui.dp(act, 4), Ui.dp(act, 3));

        promptView = Ui.mono(act, "$", 13f, Ui.PRIMARY);
        row.addView(promptView);

        input = new EditText(act);
        input.setBackground(null);
        input.setHint("输入命令…");
        input.setHintTextColor(0xFF6C6470);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(13f);
        input.setTypeface(Typeface.MONOSPACE);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(Ui.dp(act, 8), Ui.dp(act, 10), Ui.dp(act, 6), Ui.dp(act, 10));
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submit();
                    return true;
                }
                return false;
            }
        });
        row.addView(input, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout send = new FrameLayout(act);
        send.setBackground(Ui.ripple(Ui.round(act, Ui.PRIMARY, 12), 0x33000000));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(act, 38), Ui.dp(act, 38));
        send.setLayoutParams(slp);
        Icon si = new Icon(act, Icon.CHEVRON, Ui.ON_PRIMARY, 18);
        FrameLayout.LayoutParams silp = new FrameLayout.LayoutParams(Ui.dp(act, 18), Ui.dp(act, 18));
        silp.gravity = Gravity.CENTER;
        send.addView(si, silp);
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submit();
            }
        });
        Ui.pressScale(send);
        row.addView(send);
        area.addView(row);

        chipRow = Ui.row(act);
        chipRow.setPadding(0, Ui.dp(act, 9), 0, 0);
        String[] quick = mode == MODE_CLI
                ? new String[]{"id", "whoami", "exit"}
                : new String[]{"id", "exit"};
        for (final String q : quick) {
            TextView c = Ui.chip(act, q);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Ui.dp(act, 7);
            c.setLayoutParams(lp);
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    typeInto(q);
                }
            });
            chipRow.addView(c);
        }
        area.addView(chipRow);
        return area;
    }

    private void startSession() {
        if (Flow.demo) {
            startDemo();
            return;
        }

        // 白名单包名（com.hpplay.happycast）拿到 signature 权限后，应用进程直接执行 cli64
        // 连 cmd_skt，不需要 Shizuku 授权；未命中白名单的设备仍走下面的原 Shizuku 链路。
        if (Whitelist.active(act)) {
            openRemote();
            return;
        }

        // 普通设备回退：应用自身 uid 连不上 cmd_skt，也写不了
        // /sdcard/Download/result（就是 create RET_FILE failed 的来源），必须经 Shizuku。
        if (!ShizukuBridge.connected()) {
            appendLine("Shizuku 未连接，等待服务端下发 binder…", Session.KIND_DIM);
            appendLine("本应用自身 uid 没有 shell 权限，每条命令都要借服务端的身份执行。", Session.KIND_DIM);
            showHint("需要 Shizuku", "本 POC 直接使用服务端身份执行命令，至少要 shell 身份。确认 Shizuku 正在运行并已授权。",
                    "重试连接", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            hintBar.setVisibility(View.GONE);
                            binderTries = 0;
                            waitForBinder(0);
                        }
                    });
            binderTries = 0;
            waitForBinder(0);
            return;
        }

        if (!ShizukuBridge.granted()) {
            int uid = ShizukuBridge.serverUid();
            appendLine("Shizuku 已连接（" + ShizukuBridge.uidLabel(uid) + "），尚未授权本应用", Session.KIND_DIM);
            showHint("等待授权", "在 Shizuku 里允许 " + act.getPackageName() + " 使用 API，再回到本页。",
                    "请求授权", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            ShizukuBridge.requestPermission();
                        }
                    });
            return;
        }

        openRemote();
    }

    private void waitForBinder(final int attempt) {
        if (attempt > 12) {
            appendLine("✗ 仍未收到 Shizuku binder", Session.KIND_ERR);
            appendLine("请先启动 Shizuku（用电脑执行它 APK 里的 libshizuku.so），再把本应用切到前台。", Session.KIND_DIM);
            return;
        }
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (ShizukuBridge.connected()) {
                    if (hintBar != null) hintBar.setVisibility(View.GONE);
                    startSession();
                } else {
                    waitForBinder(attempt + 1);
                }
            }
        }, 600);
    }

    private void openRemote() {
        try {
            if (mode == MODE_CLI) {
                session = new CliSession(act);
            } else {
                // 交接完成后服务端必须真的变成 uid 0，否则 rish 里也只有 system/shell 权限。
                if (!ShizukuBridge.serverIsRoot()) {
                    appendLine("✗ Shizuku 现在的身份是 " + ShizukuBridge.describe() + "，不是 root",
                            Session.KIND_ERR);
                    appendLine("先在 cli64 里把 root 交给它（执行 libshizuku.so），再开这个终端。",
                            Session.KIND_DIM);
                    setPill("● not root", Ui.ERROR, 0x1AFFB4AB, 0x40FFB4AB);
                    showHint("还不是 root", "回上一页重新提权：会自动把 root 交给 Shizuku，"
                                    + "再重新打开这个终端。", "返回", new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    act.pop(true);
                                }
                            });
                    return;
                }
                appendLine("✓ 检测到 Shizuku 已以 uid=0 运行（原版已拿到 root）", Session.KIND_OK);
                appendLine("→ rish / chid 依赖 binder，交接后易 Request timeout；跳过，直接校验 root 权限",
                        Session.KIND_DIM);
                Flow.step = Flow.STEP_CHID;
                setPill("● root", Ui.OK, 0x14FFB4AB, 0x40FFB4AB);
                h.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        hintBar.setVisibility(View.GONE);
                        act.push(new LkmPage(act), true);
                    }
                }, 1500);
                return;
            }
        } catch (Throwable e) {
            String msg = String.valueOf(e.getMessage());
            for (String s : msg.split("\n")) {
                if (!s.trim().isEmpty()) appendLine(s.trim(), Session.KIND_ERR);
            }
            if (Whitelist.active(act)) {
                appendLine("白名单直连启动失败：" + msg, Session.KIND_ERR);
                failWith(msg);
                return;
            }
            appendLine("服务端身份 " + ShizukuBridge.describe() + "，四条落位路径都没能 exec，逐条探测如下：",
                    Session.KIND_DIM);
            runDiagnose();
            failWith(msg);
            return;
        }
        started = true;
        bootAt = SystemClock.uptimeMillis();
        if (mode == MODE_CLI && Whitelist.active(act)) {
            // 白名单直连：cli64 由应用进程直接 fork，命令由 cmd_skt 服务端以 uid=0 执行
            appendLine("$ ./libcli64.so  ·  白名单直连（应用进程执行，无需 Shizuku 授权）",
                    Session.KIND_ECHO);
            appendLine("包名 " + act.getPackageName() + " · " + Whitelist.describe(act),
                    Session.KIND_DIM);
            boolean storageOk = Whitelist.hasStorage(act);
            appendLine("存储权限 " + Whitelist.storageSummary(act),
                    storageOk ? Session.KIND_DIM : Session.KIND_ERR);
            if (!storageOk) {
                storageOk = Whitelist.ensureStorage(act);
                if (storageOk) {
                    appendLine("✓ 已通过白名单 GRANT_RUNTIME_PERMISSIONS 授予存储权限", Session.KIND_OK);
                } else {
                    appendLine("! 未授予存储权限：本固件只给「所有文件访问权限」无效，"
                            + "必须授予 READ/WRITE_EXTERNAL_STORAGE，否则 /sdcard/Download/result 写不进去",
                            Session.KIND_DIM);
                    appendLine("→ 请在弹出的系统授权框点「允许」，或到系统设置里授予本应用「存储 / 文件和媒体」权限后重试",
                            Session.KIND_DIM);
                    act.requestStoragePermission();
                }
            }
            appendLine("等待 cli64 connect(cmd_skt)…", Session.KIND_DIM);
            session.start(listener());
            return;
        }
        int uid = ShizukuBridge.serverUid();
        String r = ShizukuBridge.route();
        appendLine(mode == MODE_CLI
                ? "$ ./libcli64.so  ·  " + ShizukuBridge.uidLabel(uid) + " " + uid
                : "$ rish  ·  " + ShizukuBridge.uidLabel(uid) + " " + uid,
                Session.KIND_ECHO);
        if (!r.isEmpty()) appendLine("落位：" + r, Session.KIND_DIM);
        if (mode == MODE_CLI) {
            appendLine("等待 cli64 connect(cmd_skt)…", Session.KIND_DIM);
        } else {
            appendLine("等待 rish 连上 Shizuku（REQUEST_BINDER）…", Session.KIND_DIM);
            // rish 要先连上 binder 才会读 stdin，太早写会被丢掉
            h.removeCallbacks(chidTick);
            h.postDelayed(chidTick, 2400);
        }
        session.start(listener());
    }

    private void runDiagnose() {
        final Context ctx = act;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String d = ShizukuBridge.diagnose(ctx);
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        for (String s : d.split("\n")) {
                            if (!s.trim().isEmpty()) appendLine(s.trim(), Session.KIND_DIM);
                        }
                    }
                });
            }
        }, "poc-diag").start();
    }

    private void startDemo() {
        session = new DemoSession(mode == MODE_CLI ? "cli" : "chid", Flow.demoCase);
        started = true;
        if (mode == MODE_SHIZUKU) {
            appendLine("✓ 检测到 Shizuku 已以 uid=0 运行（原版已拿到 root）", Session.KIND_OK);
            appendLine("→ 执行 libchid.so：把 gid 从 1000 变成 0", Session.KIND_DIM);
        }
        appendLine(mode == MODE_CLI ? "$ ./libcli64.so" : "$ rish", Session.KIND_ECHO);
        session.start(listener());
    }

    private Session.Listener listener() {
        return new Session.Listener() {
            @Override
            public void onLine(String text, int kind) {
                appendLine(text, kind);
                if (mode == MODE_CLI && text != null && text.startsWith("✓ cmd_skt connected")) {
                    // 通道已就绪，等输出刷完再伪装输入
                    h.removeCallbacks(readyTick);
                    h.postDelayed(readyTick, READY_QUIET_MS);
                }
                if (awaiting) {
                    lastOutput = text;
                    if (Shell.looksRoot(text) && text.contains("uid=")) {
                        awaiting = false;
                        h.removeCallbacks(timeoutCheck);
                        markRoot(text);
                    }
                }
                if (mode == MODE_SHIZUKU && text != null) {
                    // 只认 chid 自己那行「chid: 已切换到 uid=0, gid=0」。
                    // 之前用 contains("uid=0") 太宽：rish 的欢迎语、id 的输出都会命中，
                    // 结果 chid 还没落 gid 就弹窗，看起来像「gid 没变成 0」。
                    int st = Shell.chidState(text);
                    if (st == Shell.CHID_OK) {
                        markChid(text.trim());
                    } else if (st == Shell.CHID_GID_BAD && !gidWarned) {
                        gidWarned = true;
                        appendLine("✗ chid 起来了，但 gid 没有归零：" + text.trim(), Session.KIND_ERR);
                        appendLine("setgid(0) 被内核或 SELinux 拒绝（no_new_privs）。"
                                + "先 getenforce 确认是 Permissive，没关就在 root shell 里 setenforce 0，再重试。",
                                Session.KIND_DIM);
                    }
                }
            }

            @Override
            public void onExit(int code) {
                exited = true;
                h.removeCallbacks(readyTick);
                h.removeCallbacks(chidTick);
                h.removeCallbacks(chidCheck);
                appendLine("进程结束，exit code " + code, Session.KIND_DIM);
                if (statusPill != null) {
                    statusPill.setText("● closed");
                    statusPill.setTextColor(Ui.TEXT_3);
                    statusPill.setBackground(Ui.roundStroke(act, 0x14FFFFFF, 9, 0x22FFFFFF, 1));
                }
            }

            @Override
            public void onFail(String reason) {
                exited = true;
                h.removeCallbacks(readyTick);
                if (reason != null) {
                    for (String s : reason.split("\n")) {
                        if (!s.trim().isEmpty()) appendLine(s.trim(), Session.KIND_ERR);
                    }
                }
                if (Whitelist.active(act) && reason != null && reason.contains("Permission denied")) {
                    appendLine("注意：这不是存储权限问题（存储已单独校验）。"
                            + "EACCES 出现在创建/连接 cmd_skt 上，通常是 SELinux 拒绝 untrusted_app 连 cmd_skt，"
                            + "或 cmd_skt 尚未就绪。", Session.KIND_DIM);
                    appendLine("→ 可在工程模式 shell 执行 dmesg | grep -i avc 查看拒绝记录；"
                            + "并确认 persist.sys.cmdservice.enable=enable 后重启重走两行。", Session.KIND_DIM);
                }
                if (Whitelist.active(act) && reason != null
                        && (reason.contains("立即退出") || reason.contains("启动失败")
                        || reason.contains("落位失败"))) {
                    appendLine("cmd_skt 每次开机只可用一次：若工程模式未启用、或连接已被系统掐断，"
                            + "重连都无效。", Session.KIND_DIM);
                    appendLine("→ 在工程模式 Adb shell 重新执行两行（persist.sys.cmdservice.enable 需为 enable）；"
                            + "若本机已断开过，必须先重启设备再重新触发。", Session.KIND_DIM);
                } else if (reason != null && (reason.contains("四条启动路径") || reason.contains("没有可写")
                        || reason.contains("立即退出"))) {
                    runDiagnose();
                }
                failWith(reason);
            }
        };
    }

    private void typeInto(final String text) {
        input.requestFocus();
        input.setText("");
        final int[] i = {0};
        final Runnable[] step = new Runnable[1];
        step[0] = new Runnable() {
            @Override
            public void run() {
                if (i[0] < text.length()) {
                    i[0]++;
                    input.setText(text.substring(0, i[0]));
                    input.setSelection(i[0]);
                    h.postDelayed(step[0], 42);
                } else {
                    h.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            submit();
                        }
                    }, 110);
                }
            }
        };
        h.postDelayed(step[0], 40);
    }

    private void submit() {
        if (session == null) return;
        String raw = input.getText().toString();
        String reason = Shell.rejectReason(raw);
        if (reason != null) {
            appendLine("拒绝执行：" + reason, Session.KIND_ERR);
            return;
        }
        final String cmd = raw.trim();
        input.setText("");
        if (!autoFed) {
            // 用户先动手了，就别再自动喂 id
            autoFed = true;
            h.removeCallbacks(readyTick);
        }
        appendLine("$ " + cmd, Session.KIND_ECHO);
        lastCmd = cmd;
        if (mode == MODE_CLI && ("id".equals(cmd) || "whoami".equals(cmd))) {
            awaiting = true;
            lastOutput = null;
            h.removeCallbacks(timeoutCheck);
            h.postDelayed(timeoutCheck, REPLY_WAIT_MS);
        }
        session.send(cmd);
    }

    /** uid=0 已确认后自动衔接的延迟：先让 id 的输出和说明渲染出来。 */
    private static final long AUTO_HANDOFF_MS = 700;

    private void markRoot(String line) {
        if (resolved) return;
        resolved = true;
        Flow.uidLine = Shell.uidOf(line);
        Flow.step = Flow.STEP_ROOT;

        String gid = Shell.gidOf(line);
        if (Whitelist.active(act)) {
            appendLine("✓ 已确认 uid=0" + (gid.isEmpty() ? "" : " · " + gid)
                    + "（白名单直连 cmd_skt；gid 保持 1000，insmod 只需 uid=0）", Session.KIND_OK);
            appendLine("→ 1. setenforce 0：不关 SELinux，pm path / ls /data/app 会被拦成空输出",
                    Session.KIND_DIM);
            appendLine("→ 2. 执行原版 Shizuku 的 libshizuku.so，把 root 交给它（失败不阻断）",
                    Session.KIND_DIM);
            appendLine("→ 3. 直接用当前 root 通道加载 KernelSU LKM（ksud insmod）", Session.KIND_DIM);
            h.removeCallbacks(autoHandoff);
            h.postDelayed(autoHandoff, AUTO_HANDOFF_MS);
            return;
        }
        appendLine("✓ 已确认 uid=0" + (gid.isEmpty() ? "" : " · " + gid)
                + "（POC 只拿到 uid=0，gid 尚未归零）", Session.KIND_OK);
        appendLine("→ 1. setenforce 0：不关 SELinux，pm path 会被拦成空输出", Session.KIND_DIM);
        appendLine("→ 2. 执行原版 Shizuku 自己的 libshizuku.so，把 root 交给它", Session.KIND_DIM);
        appendLine("→ 3. 交接完成后终端自动退出，再重新打开 Shizuku 终端执行 libchid.so（gid → 0）",
                Session.KIND_DIM);

        // 不再提供「直接继承」：uid=0 但 gid=1000 的通道自己改不动 gid，
        // 必须先把 root 交给 Shizuku，让服务端自己重新起来。
        h.removeCallbacks(autoHandoff);
        h.postDelayed(autoHandoff, AUTO_HANDOFF_MS);
    }

    private final Runnable autoHandoff = new Runnable() {
        @Override
        public void run() {
            if (exited || handingOff) return;
            runHandoff();
        }
    };

    /** 演示回放：按 RootHandoff 的输出时序走一遍，然后自动切到 Shizuku 终端。 */
    private void demoHandoff() {
        final String pkg = Shell.PKG_ORIG;
        final String apk = "/data/app/~~x==/" + pkg + "-y==/base.apk";
        final String so = RootHandoff.soOf(apk);
        at(0, "$ getenforce", Session.KIND_ECHO);
        at(90, "Enforcing", Session.KIND_DIM);
        at(230, "$ setenforce 0", Session.KIND_ECHO);
        at(380, "$ getenforce", Session.KIND_ECHO);
        at(470, "Permissive", Session.KIND_DIM);
        at(560, "✓ SELinux 已切到 Permissive", Session.KIND_OK);
        at(820, "— 把 root 交给 Shizuku（执行 libshizuku.so）—", Session.KIND_DIM);
        at(940, "$ pm path " + pkg, Session.KIND_ECHO);
        at(1080, "package:" + apk, Session.KIND_DIM);
        at(1220, "pkg : " + pkg, Session.KIND_DIM);
        at(1300, "apk : " + apk, Session.KIND_DIM);
        at(1380, "so  : " + so, Session.KIND_DIM);
        at(1520, "$ ls -l " + so, Session.KIND_ECHO);
        at(1640, "-rwxr-xr-x 1 root root 1234 " + so, Session.KIND_DIM);
        at(1830, "$ " + so + " --apk=" + apk, Session.KIND_ECHO);
        at(2020, "info: starter begin", Session.KIND_DIM);
        at(2200, "info: killing old process...", Session.KIND_DIM);
        at(2480, "· 旧 binder 已断开", Session.KIND_DIM);
        at(2760, "✓ Shizuku 已重启 · root 0", Session.KIND_OK);
        at(2950, "✓ 授权完成：原版 Shizuku 已以 root 运行（uid=0）", Session.KIND_OK);
        at(3120, "→ 终端自动退出，重新打开 Shizuku 终端执行 libchid.so（gid → 0）",
                Session.KIND_DIM);
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                switchToShizukuTerminal();
            }
        }, 3600);
    }

    private void at(long delay, final String text, final int kind) {
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!exited) appendLine(text, kind);
            }
        }, delay);
    }

    /** 关闭当前 cli64 终端，自动打开一条新的 Shizuku 终端（rish）。 */
    private void switchToShizukuTerminal() {
        if (exited) return;
        h.removeCallbacksAndMessages(null);
        if (session != null) {
            try {
                session.close();
            } catch (Throwable ignored) {
            }
        }
        CliChannel.get().close();
        session = null;
        exited = true;
        appendLine("— cli64 终端已自动退出 —", Session.KIND_DIM);
        appendLine("→ 重新打开 Shizuku 终端…", Session.KIND_DIM);
        act.push(new TerminalPage(act, MODE_SHIZUKU), true);
    }

    private RootHandoff.Runner runner() {
        return handoffRunner != null ? handoffRunner : new RootHandoff.Runner() {
            @Override
            public String run(String cmd, long ms) {
                return CliChannel.get().exec(cmd, ms).out;
            }
        };
    }

    /**
     * 把 root 交给原版 Shizuku。
     *
     * <p>这一步走的是**当前这条 cli64 通道**——它此时已经是 uid=0，
     * 用它执行 Shizuku 自己的 libshizuku.so，等于"以 root 身份把 Shizuku 拉起来"。
     * 它会 daemon 化，所以判据不是退出码，而是 binder 换了一轮。
     */
    private void runHandoff() {
        if (handingOff) return;
        handingOff = true;
        hintBar.setVisibility(View.GONE);
        setPill("● handoff", Ui.PRIMARY, 0x1FEBB2FF, 0x33EBB2FF);
        if (Flow.demo) {
            demoHandoff();
            return;
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean[] ok = {false};
                final RootHandoff.Runner runner = runner();
                final RootHandoff.Status status = handoffStatus != null ? handoffStatus
                        : new RootHandoff.Status() {
                            @Override
                            public boolean connected() {
                                return ShizukuBridge.connected();
                            }

                            @Override
                            public String describe() {
                                return ShizukuBridge.describe();
                            }
                        };
                try {
                    ok[0] = RootHandoff.run(
                            runner,
                            status,
                            new RootHandoff.Log() {
                                @Override
                                public void line(final String text, final int kind) {
                                    h.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            appendLine(text, kind);
                                        }
                                    });
                                }
                            },
                            Whitelist.active(act) ? 6000 : 12000);
                } catch (Throwable e) {
                    h.post(new Runnable() {
                        @Override
                        public void run() {
                            appendLine("✗ 交接异常：" + e, Session.KIND_ERR);
                        }
                    });
                }
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        afterHandoff(ok[0]);
                    }
                });
            }
        }, "poc-handoff").start();
    }

    private void afterHandoff(boolean ok) {
        handingOff = false;
        if (Whitelist.active(act)) {
            // 白名单模式不依赖 Shizuku 授权：交接成功只是把 root 也给了 Shizuku；
            // 失败（未装/未运行）不阻断，直接用 cmd_skt 的 uid=0 通道进入加载。
            if (ok) {
                appendLine("✓ 授权完成：原版 Shizuku 已以 root 运行（uid=0）", Session.KIND_OK);
            } else {
                appendLine("· Shizuku 交接未完成（未安装或未运行），白名单模式直接用 cmd_skt 的 uid=0 继续",
                        Session.KIND_DIM);
            }
            appendLine("→ 不依赖 Shizuku 授权，直接进入 KernelSU LKM 加载", Session.KIND_DIM);
            setPill("● root", Ui.OK, 0x14FFB4AB, 0x40FFB4AB);
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!exited) {
                        hintBar.setVisibility(View.GONE);
                        Flow.step = Flow.STEP_CHID;
                        act.push(new LkmPage(act), true);
                    }
                }
            }, 500);
            return;
        }
        if (ok) {
            // 启动命令跑完 ≠ 拿到 root：必须再问一次服务端身份
            int uid = ShizukuBridge.serverUid();
            if (uid != 0) {
                appendLine("✗ 启动命令执行了，但 Shizuku 现在是 "
                        + ShizukuBridge.uidLabel(uid) + " " + uid, Session.KIND_ERR);
                appendLine("新实例没起来：旧服务端没被杀掉，或 su 拒绝了 app_process。",
                        Session.KIND_DIM);
                setPill("● not root", Ui.ERROR, 0x1AFFB4AB, 0x40FFB4AB);
                showHint2("交接后仍不是 root",
                        "先确认上一层 cli64 是 uid=0，再重试；也可以在 Shizuku 里手动退出后回来。",
                        "重试", new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                runHandoff();
                            }
                        },
                        "回首页", new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                act.resetToHome();
                            }
                        });
                return;
            }

            appendLine("✓ 授权完成：原版 Shizuku 已以 root 运行（uid=0）", Session.KIND_OK);
            appendLine("→ 交接后不再走 rish / chid（binder 易超时），直接校验 root shell 权限并加载",
                    Session.KIND_DIM);
            setPill("● switching", Ui.TEXT_3, 0x14FFFFFF, 0x22FFFFFF);
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    // 真正杀掉 cli64；新终端由 rish 另起，不在这个进程里
                    switchToShizukuTerminal();
                }
            }, 900);
            return;
        }

        appendLine("✗ 未完成交接", Session.KIND_ERR);
        setPill("● failed", Ui.ERROR, 0x1AFFB4AB, 0x40FFB4AB);
        showHint2("交接未完成",
                "可以重试，或手动在终端里执行 Shizuku 的启动命令（先 ls 看路径）。",
                "重试", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        runHandoff();
                    }
                },
                "手动输入", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        manual = true;
                        hintBar.setVisibility(View.GONE);
                        chipRow.setVisibility(View.GONE);
                        promptView.setText(">");
                        input.setHint("手动输入启动命令");
                        input.requestFocus();
                    }
                });
    }

    private void reconnect() {
        act.pop(false);
        act.push(new TerminalPage(act, MODE_CLI), true);
    }

    private void markChid(String line) {
        if (resolved) return;
        resolved = true;
        h.removeCallbacks(chidCheck);
        Flow.step = Flow.STEP_CHID;
        appendLine("✓ chid 已落权：uid=0 gid=0，这是 Shizuku 给的新终端", Session.KIND_OK);
        appendLine("→ 自动加载 KernelSU LKM 并拉起 SukiSU 管理器（授权 Sukisu）",
                Session.KIND_DIM);
        showHint2("uid = 0 · gid = 0", "上半部分完成，自动进入内核态加载与授权",
                "立即加载内核", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        hintBar.setVisibility(View.GONE);
                        act.push(new LkmPage(act), true);
                    }
                },
                "改为交接 Shizuku", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        hintBar.setVisibility(View.GONE);
                        GrantDialog.show(act);
                    }
                });
        // 一键模式：chid 成功后无需再点，自动进入下半部分
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!exited) {
                    hintBar.setVisibility(View.GONE);
                    act.push(new LkmPage(act), true);
                }
            }
        }, 700);
    }

    private void setPill(String text, int color, int fill, int stroke) {
        if (statusPill == null) return;
        statusPill.setText(text);
        statusPill.setTextColor(color);
        statusPill.setBackground(Ui.roundStroke(act, fill, 9, stroke, 1));
    }

    /** 带"次按钮"的提示条：主按钮强调，次按钮是另一条路。 */
    private void showHint2(String title, String body, String action, View.OnClickListener l,
                           String second, View.OnClickListener l2) {
        showHint(title, body, action, l);
        hintSecondary.setText(second);
        hintSecondary.setOnClickListener(l2);
        hintSecondary.setVisibility(View.VISIBLE);
    }

    private void showHint(String title, String body, String action, View.OnClickListener l) {
        hintSecondary.setVisibility(View.GONE);
        hintTitle.setText(title);
        hintText.setText(body);
        hintAction.setText(action);
        hintAction.setOnClickListener(l);
        hintBar.setVisibility(View.VISIBLE);
        hintBar.setAlpha(0f);
        hintBar.animate().alpha(1f).setDuration(200).start();
    }

    private void failWith(String detail) {
        if (resolved) return;
        if (mode != MODE_CLI) return;
        appendLine("✗ 未取得 uid=0", Session.KIND_ERR);
        ErrorSheet.show(act, manual, detail, new ErrorSheet.Callback() {
            @Override
            public void onRetry() {
                manual = false;
                if (session == null) {
                    startSession();
                    return;
                }
                appendLine("$ id", Session.KIND_ECHO);
                awaiting = true;
                lastOutput = null;
                h.removeCallbacks(timeoutCheck);
                h.postDelayed(timeoutCheck, REPLY_WAIT_MS);
                session.send("id");
            }

            @Override
            public void onManual() {
                manual = true;
                chipRow.setVisibility(View.GONE);
                promptView.setText(">");
                input.setHint("手动输入命令，回车执行");
                input.requestFocus();
                showHint("手动输入模式", "已关闭快捷字。逐条输入命令，回车执行。",
                        "继续", new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                hintBar.setVisibility(View.GONE);
                            }
                        });
            }
        });
    }

    private void appendLine(String text, int kind) {
        if (termCol == null || text == null) return;
        if (text.isEmpty()) return;
        int color;
        switch (kind) {
            case Session.KIND_OK: color = Ui.OK; break;
            case Session.KIND_ERR: color = Ui.ERROR; break;
            case Session.KIND_DIM: color = 0xFF8A8290; break;
            case Session.KIND_ECHO: color = Ui.PRIMARY; break;
            default: color = 0xFFD9D2DC;
        }
        String[] lines = text.split("\n");
        for (String ln : lines) {
            if (ln.trim().isEmpty()) continue;
            TextView t = Ui.mono(act, ln, 11.5f, color);
            t.setLineSpacing(Ui.dp(act, 2), 1f);
            t.setTextIsSelectable(true);
            termCol.addView(t);
            lineCount++;
        }
        RunLog.add(text, kind);
        termScroll.post(new Runnable() {
            @Override
            public void run() {
                termScroll.scrollTo(0, Math.max(0, termCol.getHeight() - termScroll.getHeight()));
            }
        });
    }

    @Override
    public void onHide() {
        h.removeCallbacksAndMessages(null);
        binderTries = 99;
        if (mode == MODE_SHIZUKU) {
            // 这条 root 会话要留给后续的扫描 / 执行 libshizuku.so 用，
            // 不能因为翻页就关掉。进程清场由 libterm 的 watchdog（App 消失）
            // 和 ScanPage 完成交接后的 Channel.shutdown() 负责。
            session = null;
            return;
        }
        if (session != null) {
            session.close();
            session = null;
        }
    }
}
