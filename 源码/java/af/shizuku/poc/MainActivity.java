package af.shizuku.poc;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

import af.shizuku.poc.core.Whitelist;
import af.shizuku.poc.ui.HomePage;
import af.shizuku.poc.ui.Icon;
import af.shizuku.poc.ui.InfoPage;
import af.shizuku.poc.ui.LkmPage;
import af.shizuku.poc.ui.LogPage;
import af.shizuku.poc.ui.Page;
import af.shizuku.poc.ui.Ui;

public class MainActivity extends Activity {

    public FrameLayout host;
    public int statusBarHeight;
    private LinearLayout navBar;
    private final ArrayList<Page> stack = new ArrayList<>();
    private int currentTab = 0;
    private final View[] tabViews = new View[3];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setTitle("");

        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Ui.BG);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setNavigationBarDividerColor(Ui.BG);
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }

        statusBarHeight = getStatusBarHeight();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        host = new FrameLayout(this);
        root.addView(host, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        navBar = buildNav();
        FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 62));
        np.gravity = Gravity.BOTTOM;
        np.leftMargin = Ui.dp(this, 14);
        np.rightMargin = Ui.dp(this, 14);
        np.bottomMargin = Ui.dp(this, 12);
        root.addView(navBar, np);

        setContentView(root);
        push(new HomePage(this), false);
        ensureStoragePermission();
    }

    private static final int REQ_STORAGE = 9001;
    private boolean askedStorage;

    /**
     * 白名单模式需要 READ/WRITE_EXTERNAL_STORAGE 才能真正写 /sdcard/Download/result
     * （EEBBK 固件里 MANAGE_EXTERNAL_STORAGE 是"光杆司令"）。
     * 先后台用白名单放行的 GRANT_RUNTIME_PERMISSIONS 执行 pm grant 自授权，
     * 没成功再弹系统授权框。
     */
    private void ensureStoragePermission() {
        if (!Whitelist.active(this) || Whitelist.hasStorage(this) || askedStorage) return;
        askedStorage = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean ok = Whitelist.ensureStorage(MainActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!ok && Whitelist.active(MainActivity.this)) {
                            try {
                                requestPermissions(new String[]{
                                        "android.permission.READ_EXTERNAL_STORAGE",
                                        "android.permission.WRITE_EXTERNAL_STORAGE"
                                }, REQ_STORAGE);
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                });
            }
        }, "poc-storage").start();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE && Whitelist.active(this)) {
            Whitelist.ensureStorage(this);
        }
    }

    public int getStatusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) return getResources().getDimensionPixelSize(id);
        return Ui.dp(this, 24);
    }

    private LinearLayout buildNav() {
        LinearLayout bar = Ui.row(this);
        bar.setBackground(Ui.ripple(Ui.roundStroke(this, 0xFF221F22, 24, 0x22FFFFFF, 1),
                0x22EBB2FF));
        bar.setElevation(Ui.dp(this, 10));

        String[] labels = {"首页", "日志", "关于"};
        int[] icons = {Icon.SHIELD, Icon.TERM, Icon.INFO};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout item = Ui.col(this);
            item.setGravity(Gravity.CENTER);
            item.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            item.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 8));

            Icon ic = new Icon(this, icons[i], i == 0 ? Ui.PRIMARY : Ui.TEXT_3, 20);
            TextView tv = Ui.text(this, labels[i], 10f, i == 0 ? Ui.PRIMARY : Ui.TEXT_3, true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, Ui.dp(this, 3), 0, 0);

            item.addView(ic);
            item.addView(tv);
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentTab = idx;
                    if (idx == 0) {
                        while (stack.size() > 1) pop(false);
                        setNavVisible(true);
                    } else if (idx == 1) {
                        push(new LogPage(MainActivity.this), true);
                    } else {
                        push(new InfoPage(MainActivity.this), true);
                    }
                    paintTabs();
                }
            });
            tabViews[i] = item;
            bar.addView(item);
        }
        return bar;
    }

    private void paintTabs() {
        for (int i = 0; i < tabViews.length; i++) {
            LinearLayout item = (LinearLayout) tabViews[i];
            int color = (i == currentTab) ? Ui.PRIMARY : Ui.TEXT_3;
            ((Icon) item.getChildAt(0)).setColor(color);
            ((TextView) item.getChildAt(1)).setTextColor(color);
        }
    }

    public void setNavVisible(boolean visible) {
        navBar.animate().cancel();
        if (visible) {
            navBar.setVisibility(View.VISIBLE);
            navBar.animate().alpha(1f).translationY(0f).setDuration(180).start();
            navBar.setClickable(true);
            currentTab = 0;
            paintTabs();
        } else {
            navBar.setClickable(false);
            navBar.animate().alpha(0f).translationY(Ui.dp(this, 24)).setDuration(150)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            navBar.setVisibility(View.GONE);
                        }
                    }).start();
        }
    }

    public void push(Page p, boolean animate) {
        stack.add(p);
        host.addView(p, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (animate) {
            p.setAlpha(0f);
            p.setTranslationX(Ui.dp(this, 20));
            p.animate().alpha(1f).translationX(0f).setDuration(220).start();
        }
        setNavVisible(p instanceof HomePage);
    }

    public void pop(boolean animate) {
        if (stack.size() <= 1) return;
        final Page p = stack.remove(stack.size() - 1);
        p.onHide();
        if (animate) {
            p.animate().alpha(0f).translationX(Ui.dp(this, 16)).setDuration(150)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            host.removeView(p);
                        }
                    }).start();
        } else {
            host.removeView(p);
        }
        Page top = stack.get(stack.size() - 1);
        setNavVisible(top instanceof HomePage);
    }

    public void resetToHome() {
        while (stack.size() > 1) pop(false);
        Page top = stack.get(0);
        if (top instanceof HomePage) ((HomePage) top).refresh();
        setNavVisible(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从 Shizuku 授权页回来时刷新状态行
        if (!stack.isEmpty() && stack.get(stack.size() - 1) instanceof HomePage) {
            ((HomePage) stack.get(stack.size() - 1)).refresh();
        }
    }

    @Override
    public void onBackPressed() {
        if (stack.size() > 1) {
            pop(true);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == LkmPage.REQ_PICK_KO && resultCode == RESULT_OK
                && data != null && data.getData() != null
                && !stack.isEmpty() && stack.get(stack.size() - 1) instanceof LkmPage) {
            ((LkmPage) stack.get(stack.size() - 1)).onKoPicked(data.getData());
        }
    }

    @Override
    protected void onDestroy() {
        for (Page p : stack) p.onHide();
        super.onDestroy();
    }
}
