package af.shizuku.poc;

import android.app.Dialog;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.RootHandoff;
import af.shizuku.poc.core.ShizukuBridge;
import af.shizuku.poc.ui.TerminalPage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(manifest = "../AndroidManifest.xml", sdk = 33,
        qualifiers = "w411dp-h891dp-xxhdpi")
public class UiTest {

    private ActivityController<MainActivity> controller;
    private MainActivity act;

    @Before
    public void setUp() {
        Flow.reset();
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        act = controller.get();
    }

    @After
    public void tearDown() {
        controller.pause().stop().destroy();
    }

    // ---------- 工具 ----------

    private static void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private List<View> all() {
        List<View> out = new ArrayList<>();
        collect(act.getWindow().getDecorView(), out);
        Dialog d = ShadowDialog.getLatestDialog();
        if (d != null && d.isShowing() && d.getWindow() != null) {
            collect(d.getWindow().getDecorView(), out);
        }
        return out;
    }

    private TextView text(String needle) {
        TextView partial = null;
        for (View v : all()) {
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE) {
                CharSequence t = ((TextView) v).getText();
                if (t == null) continue;
                if (t.toString().equals(needle)) return (TextView) v;
                if (partial == null && t.toString().contains(needle)) partial = (TextView) v;
            }
        }
        return partial;
    }

    /** 在弹窗里按文字点它最近的可点击祖先。 */
    private boolean clickInDialog(String label) {
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        if (d == null) return false;
        java.util.List<View> out = new java.util.ArrayList<>();
        collect(d.getWindow().getDecorView(), out);
        for (View v : out) {
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (t != null && label.equals(t.toString())) {
                    View p = v;
                    while (p != null && !p.isClickable()) p = (View) p.getParent();
                    if (p != null) {
                        p.performClick();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean hasText(String contains) {
        return text(contains) != null;
    }

    private EditText edit() {
        for (View v : all()) if (v instanceof EditText) return (EditText) v;
        return null;
    }

    private void type(String s) {
        EditText e = edit();
        assertNotNull("terminal input missing", e);
        e.setText(s);
        e.onEditorAction(EditorInfo.IME_ACTION_SEND);
    }

    // ---------- 用例 ----------

    @Test
    public void homeRendersBrandAndCta() {
        assertTrue(hasText("BBK 一键 Root"));
        assertTrue(hasText("一键临时 Root"));
        assertTrue(hasText("开始提权"));
        assertTrue(hasText("执行链路"));
        assertTrue(hasText("运行模式"));
        assertTrue(hasText("执行通道（两套并存，可手动切换）"));
        assertTrue(hasText("白名单直连"));
        assertTrue(hasText("Shizuku"));
        // 8 个步骤标题全部渲染
        assertTrue(hasText("启动 cli64，接管 cmd_skt"));
        assertTrue(hasText("拉起 SukiSU 管理器，授权 Sukisu"));
    }

    @Test
    public void demoRootFlowReachesInherit() {
        Flow.demo = true;
        Flow.demoCase = "root";
        flowStepToTerminal();

        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        type("id");
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);

        assertTrue("uid=0 输出缺失", hasText("uid=0(root)"));
        assertTrue("提示条未出现", hasText("已确认 uid=0"));
        assertEquals(Flow.STEP_ROOT, Flow.step);
    }

    @Test
    public void demoNonRootShowsErrorSheet() {
        Flow.demo = true;
        Flow.demoCase = "nonroot";
        flowStepToTerminal();

        type("id");
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);

        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull("错误弹窗未出现", d);
        assertTrue("弹窗未显示", d.isShowing());
        assertTrue(hasText("提权中断") || hasText("cli64 未返回 uid=0"));
    }

    @Test
    public void demoSilentShowsErrorSheet() {
        Flow.demo = true;
        Flow.demoCase = "silent";
        flowStepToTerminal();

        type("id");
        ShadowLooper.idleMainLooper(4, TimeUnit.SECONDS);

        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull("无响应也应弹窗", d);
        assertTrue(d.isShowing());
        assertTrue("应提示无输出", hasText("（无输出）") || hasText("提权中断"));
    }

    @Test
    public void pipeCommandIsRejected() {
        Flow.demo = true;
        flowStepToTerminal();
        ShadowLooper.idleMainLooper(600, TimeUnit.MILLISECONDS);

        type("id | grep root");
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);

        assertTrue("管道应被拒绝", hasText("拒绝执行"));
        assertNull("不应弹窗", ShadowDialog.getLatestDialog());
    }

    @Test
    public void manualModeHidesQuickChips() {
        Flow.demo = true;
        Flow.demoCase = "nonroot";
        flowStepToTerminal();
        type("id");
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);

        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull(d);
        // 点击「手动输入」
        TextView manual = null;
        for (View v : all()) {
            if (v instanceof TextView && "手动输入".equals(((TextView) v).getText().toString())) {
                manual = (TextView) v;
            }
        }
        assertNotNull("手动输入按钮缺失", manual);
        manual.performClick();
        ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS);

        assertTrue("应切到手动输入模式", hasText("手动输入模式"));
        assertTrue(hasText(">"));
    }

    @Test
    public void fullDemoChainToSuccess() {
        Flow.demo = true;
        Flow.demoCase = "root";
        flowStepToTerminal();
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        type("id");

        // 自动链路：id → setenforce 0 → pm path → libshizuku.so → 终端自动退出 → 新终端 chid
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS);
        assertTrue("应自动关 SELinux", hasText("SELinux 已切到 Permissive"));
        assertTrue("应执行 libshizuku.so", hasText("libshizuku.so --apk="));
        assertTrue("cli64 应自动退出", hasText("cli64 终端已自动退出"));
        assertTrue("新终端应检测到 Shizuku uid=0", hasText("检测到 Shizuku 已以 uid=0 运行"));
        assertTrue("libchid 输出缺失", hasText("chid: uid=0, gid=0"));

        // chid 成功后不再传回 Shizuku / Shizuku+，直接进入 LKM 导入运行
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS);
        assertTrue("应直接从私有目录 insmod", hasText(
                "insmod /data/data/com.hpplay.happycast/files/kernelsu.ko allow_shell=1"));
        assertFalse("不应复制到 /data/local/tmp", hasText("cp -f /data"));
        assertTrue("应加载内核模块", hasText("KernelSU LKM 已加载"));
        assertTrue("应拉起 SukiSU 管理器", hasText("com.sukisu.nova.ui"));

        TextView done = text("查看结果");
        assertNotNull(done);
        done.performClick();
        ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS);

        assertTrue(hasText("内核态 root 已就绪"));
        assertTrue("应显示管理器", hasText("com.sukisu.nova.ui"));
    }

    @Test
    public void realModeWithoutShizukuExplainsInsteadOfFailing() {
        Flow.demo = false;
        flowStepToTerminal();
        ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);

        // 未注入 binder：应停在“等待 Shizuku”，而不是以应用 uid 硬跑
        assertTrue("应说明等待 binder", hasText("等待服务端下发 binder"));
        assertTrue("应提示需要 shell 身份", hasText("至少要 shell 身份"));
        assertTrue("不应直接判定失败", !hasText("✗ 未取得 uid=0"));
    }

    @Test
    public void realModeNonRootStillRejected() {
        Flow.demo = true;
        Flow.demoCase = "nonroot";
        flowStepToTerminal();
        type("id");
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);
        assertTrue(hasText("uid=2000(shell)"));
        assertEquals("非 root 不应进入继承", Flow.STEP_IDLE, Flow.step);
    }

    @Test
    public void handoffClosesTerminalWhenShizukuReboots() {
        Flow.demo = true;
        Flow.demoCase = "root";
        flowStepToTerminal();
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        type("id");
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);

        assertTrue("应打印授权完成", hasText("授权完成"));
        assertTrue("应确认原版 Shizuku 已是 uid=0", hasText("以 root 运行（uid=0）"));
        assertTrue("cli64 应自动退出", hasText("cli64 终端已自动退出"));
        assertTrue("应重新打开 Shizuku 终端", hasText("Shizuku shell"));
        assertTrue("新终端应执行 chid 并落权", hasText("chid: uid=0, gid=0"));
    }

    @Test
    public void demoVideoEntryIsAvailable() {
        assertTrue("首页应有演示视频入口", hasText("观看工程模式演示"));
        assertEquals("android.resource://" + act.getPackageName() + "/" + com.hpplay.happycast.R.raw.demo,
                af.shizuku.poc.ui.DemoVideoPage.videoUri(act).toString());
    }

    private void flowStepToTerminal() {
        TextView cta = text("开始提权");
        assertNotNull(cta);
        cta.performClick();
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
    }
}
