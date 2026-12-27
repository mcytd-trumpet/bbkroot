package af.shizuku.poc;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import af.shizuku.poc.core.CliChannel;
import af.shizuku.poc.core.RootHandoff;
import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.Session;
import af.shizuku.poc.core.ShizukuBridge;
import af.shizuku.poc.ui.InfoPage;
import af.shizuku.poc.ui.LogPage;
import af.shizuku.poc.ui.TerminalPage;
import rikka.shizuku.Shizuku;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = "../AndroidManifest.xml", sdk = 33,
        qualifiers = "w411dp-h891dp-xxhdpi")
public class ShotExtra {
    private static final int W = 1233, H = 2673;
    private MainActivity act;

    private void draw(String name, View v, int w, int h) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(bmp));
        File f = new File(shotDir(), name + ".png");
        FileOutputStream fos = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("SHOT " + f);
    }

    private void shot(String n) throws Exception { draw(n, act.getWindow().getDecorView(), W, H); }

    private void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private TextView find(String s) {
        List<View> out = new ArrayList<>();
        collect(act.getWindow().getDecorView(), out);
        Dialog d = ShadowDialog.getLatestDialog();
        if (d != null && d.isShowing() && d.getWindow() != null) collect(d.getWindow().getDecorView(), out);
        for (View v : out) {
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE) {
                CharSequence t = ((TextView) v).getText();
                if (t != null && t.toString().equals(s)) return (TextView) v;
            }
        }
        return null;
    }

    private EditText edit() {
        List<View> out = new ArrayList<>();
        collect(act.getWindow().getDecorView(), out);
        for (View v : out) if (v instanceof EditText) return (EditText) v;
        return null;
    }

    @Test
    public void handoff() throws Exception {
        Flow.reset();
        Flow.demo = true;
        Flow.demoCase = "root";
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        act = c.get();
        find("开始提权").performClick();
        ShadowLooper.idleMainLooper(600, TimeUnit.MILLISECONDS);
        EditText e = edit();
        e.setText("id");
        e.onEditorAction(EditorInfo.IME_ACTION_SEND);
        // id 输出后 700ms 自动开始 handoff，再跑 ~3s 到「授权完成」
        ShadowLooper.idleMainLooper(450 + 3500, TimeUnit.MILLISECONDS);
        shot("14_handoff");
    }

    @Test
    public void info() throws Exception {
        Flow.reset();
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        act = c.get();
        act.push(new InfoPage(act), false);
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);
        shot("10_info");
    }

    @Test
    public void log() throws Exception {
        Flow.reset();
        Flow.demo = true;
        Flow.demoCase = "root";
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        act = c.get();
        find("开始提权").performClick();
        ShadowLooper.idleMainLooper(800, TimeUnit.MILLISECONDS);
        EditText e = edit();
        e.setText("id");
        e.onEditorAction(EditorInfo.IME_ACTION_SEND);
        ShadowLooper.idleMainLooper(1500, TimeUnit.MILLISECONDS);
        act.push(new LogPage(act), false);
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);
        shot("11_log");
    }

    @Test
    public void waitShizuku() throws Exception {
        Flow.reset();
        Flow.demo = false;
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        act = c.get();
        find("开始提权").performClick();
        ShadowLooper.idleMainLooper(900, TimeUnit.MILLISECONDS);
        shot("12_wait_shizuku");
    }

    @Test
    public void shellIdentity() throws Exception {
        FakeServer server = new FakeServer();
        server.attach();
        CliChannel.get().reset();
        CliChannel.setReadyMs(0);
        ShizukuBridge.setLauncher(new ShizukuBridge.Launcher() {
            @Override
            public Session open(android.content.Context ctx, String kind) throws Exception {
                return new ShizukuFlowTest.PipedCli("cli");
            }
        });

        Flow.reset();
        Flow.demo = false;
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        act = c.get();
        find("开始提权").performClick();
        until("uid=0(root)", 6000);
        ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS);
        shot("13_shizuku_shell");

        Shizuku.onBinderReceived(null, null);
        ShizukuBridge.setLauncher(null);
        CliChannel.get().reset();
        CliChannel.setReadyMs(2200);
    }

    /** 后台线程推进的 UI 更新要主线程 idle 后才可见，循环等一会儿。 */
    private void until(String needle, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            ShadowLooper.idleMainLooper(80, TimeUnit.MILLISECONDS);
            if (find(needle) != null) return;
            try {
                Thread.sleep(25);
            } catch (InterruptedException ignored) {
                return;
            }
        }
    }

    @Test
    public void error() throws Exception {
        Flow.reset();
        Flow.demo = true;
        Flow.demoCase = "nonroot";
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        act = c.get();
        find("开始提权").performClick();
        ShadowLooper.idleMainLooper(800, TimeUnit.MILLISECONDS);
        EditText e = edit();
        e.setText("id");
        e.onEditorAction(EditorInfo.IME_ACTION_SEND);
        ShadowLooper.idleMainLooper(2600, TimeUnit.MILLISECONDS);

        Dialog d = ShadowDialog.getLatestDialog();
        View dv = d.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.AT_MOST));
        int dw = dv.getMeasuredWidth(), dh = dv.getMeasuredHeight();
        dv.layout(0, 0, dw, dh);

        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        act.getWindow().getDecorView().draw(cv);
        cv.drawColor(0xAD000000);
        cv.save();
        cv.translate((W - dw) / 2f, (H - dh) / 2f);
        dv.draw(cv);
        cv.restore();
        File f = new File(shotDir(), "09_error.png");
        FileOutputStream fos = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("SHOT " + f);
    }

    private static String shotDir() {
        File d = new File(System.getProperty("poc.shotDir", "/tmp/shots"));
        d.mkdirs();
        return d.getAbsolutePath();
    }
}
