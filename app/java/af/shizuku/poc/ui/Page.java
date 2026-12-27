package af.shizuku.poc.ui;

import android.widget.FrameLayout;

import af.shizuku.poc.MainActivity;

public abstract class Page extends FrameLayout {

    protected final MainActivity act;

    public Page(MainActivity a) {
        super(a);
        this.act = a;
        setBackgroundColor(Ui.BG);
        setClickable(true);
    }

    /** 页面被弹出时调用，用于释放子进程等资源。 */
    public void onHide() {
    }
}
