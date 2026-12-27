package af.shizuku.poc;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.Test;

import static org.junit.Assert.assertTrue;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import af.shizuku.poc.core.Flow;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = "../AndroidManifest.xml", sdk = 33,
        qualifiers = "w411dp-h891dp-xxhdpi")
public class ShotTest {

    private static final int W = 1233;
    private static final int H = 2673;

    private MainActivity act;

    private void shot(String name) throws Exception {
        View root = act.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        root.draw(c);
        File f = new File(shotDir(), name + ".png");
        f.getParentFile().mkdirs();
        FileOutputStream fos = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("SHOT " + f.getAbsolutePath());
    }

    /** 把 Activity 画面 + 遮罩 + 弹窗合成一张，用于拍 Dialog。 */
    private void shotDialog(String name) throws Exception {
        View base = act.getWindow().getDecorView();
        base.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        base.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        base.draw(c);
        c.drawColor(0x99000000);

        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        if (d != null) {
            View dv = d.getWindow().getDecorView();
            dv.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.AT_MOST));
            dv.layout(0, 0, W, dv.getMeasuredHeight());
            c.save();
            c.translate(0, Math.max(0, (H - dv.getMeasuredHeight()) / 2f));
            dv.draw(c);
            c.restore();
        }

        File f = new File(shotDir(), name + ".png");
        f.getParentFile().mkdirs();
        FileOutputStream fos = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("SHOT " + f.getAbsolutePath());
    }

    /** 在 Dialog 里按文字找控件，并点它最近的可点击祖先。 */
    private boolean clickInDialog(String label) {
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        if (d == null) return false;
        List<View> out = new ArrayList<>();
        collect(d.getWindow().getDecorView(), out);
        for (View v : out) {
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (t != null && label.equals(t.toString())) {
                    View p = v;
                    while (p != null && !p.isClickable()) {
                        p = (View) p.getParent();
                    }
                    if (p != null) {
                        p.performClick();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private TextView find(String s) {
        List<View> out = new ArrayList<>();
        collect(act.getWindow().getDecorView(), out);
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
    public void renderFlow() throws Exception {
        Flow.reset();
        Flow.demo = true;
        Flow.demoCase = "root";
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        act = c.get();

        shot("01_home");

        find("开始提权").performClick();
        ShadowLooper.idleMainLooper(900, TimeUnit.MILLISECONDS);
        shot("02_terminal");

        EditText e = edit();
        e.setText("id");
        e.onEditorAction(EditorInfo.IME_ACTION_SEND);
        ShadowLooper.idleMainLooper(450, TimeUnit.MILLISECONDS);
        shot("03_root");

        // 自动 handoff：setenforce 0 → pm path → libshizuku.so → 自动退出
        ShadowLooper.idleMainLooper(3500, TimeUnit.MILLISECONDS);
        // 600ms 后切到新终端，新终端里 chid 自动落权
        ShadowLooper.idleMainLooper(600 + 250, TimeUnit.MILLISECONDS);
        shot("05_chid");

        // chid 落权后 700ms 自动进入 LKM 导入运行页
        ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
        shot("06_lkm");

        ShadowLooper.idleMainLooper(5000, TimeUnit.MILLISECONDS);
        shot("07_lkm_done");

        find("查看结果").performClick();
        ShadowLooper.idleMainLooper(600, TimeUnit.MILLISECONDS);
        shot("08_success");

        System.out.println("DONE");
    }

    @Test
    public void renderError() throws Exception {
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
        shot("09_error");
    }

    private static String shotDir() {
        File d = new File(System.getProperty("poc.shotDir", "/tmp/shots"));
        d.mkdirs();
        return d.getAbsolutePath();
    }
}
