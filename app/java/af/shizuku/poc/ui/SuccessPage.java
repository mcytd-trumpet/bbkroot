package af.shizuku.poc.ui;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.Flow;

public class SuccessPage extends Page {

    public SuccessPage(MainActivity a) {
        super(a);
        build();
    }

    private void build() {
        LinearLayout root = Ui.col(act);
        root.setPadding(0, act.statusBarHeight, 0, 0);
        addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);
        LinearLayout col = Ui.col(act);
        col.setGravity(Gravity.CENTER);
        col.setPadding(Ui.dp(act, 24), Ui.dp(act, 30), Ui.dp(act, 24), Ui.dp(act, 20));
        sv.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout ring = new FrameLayout(act);
        ring.setBackground(Ui.round(act, 0x1A81C784, 44));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(act, 84), Ui.dp(act, 84));
        ring.setLayoutParams(rlp);
        Icon check = new Icon(act, Icon.CHECK, Ui.OK, 40);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40));
        clp.gravity = Gravity.CENTER;
        ring.addView(check, clp);
        col.addView(ring);

        TextView title = Ui.text(act, Flow.lkmLoaded ? "内核态 root 已就绪" : "权限已交接",
                26f, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(act, 18), 0, Ui.dp(act, 6));
        col.addView(title);

        TextView sub = Ui.text(act, Flow.lkmLoaded
                ? "KernelSU LKM 已加载，SukiSU 管理器已拉起并授权 Sukisu"
                : Flow.targetLabel() + " 现在以 root 身份运行", 12.5f, Ui.TEXT_2);
        sub.setGravity(Gravity.CENTER);
        col.addView(sub);

        col.addView(Ui.gap(act, 22));

        LinearLayout card = Ui.card(act, 20, Ui.SURFACE);
        card.setPadding(Ui.dp(act, 16), Ui.dp(act, 6), Ui.dp(act, 16), Ui.dp(act, 6));
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        card.setLayoutParams(klp);

        card.addView(kv("通道", "cli64 · cmd_skt"));
        card.addView(hr());
        card.addView(kv("uid", Flow.uidLine.isEmpty() ? "uid=0(root)" : Flow.uidLine));
        card.addView(hr());
        card.addView(kv("gid", "0"));
        card.addView(hr());
        card.addView(kv("目标", Flow.lkmLoaded ? "KernelSU LKM / Sukisu" : Flow.targetPkg));
        if (Flow.lkmLoaded) {
            card.addView(hr());
            card.addView(kv("管理器", Flow.managerPkg.isEmpty() ? "未检测到（请先安装）" : Flow.managerPkg));
            card.addView(hr());
            card.addView(kv("模块", Flow.moduleLine.isEmpty() ? "kernelsu" : Flow.moduleLine));
        }
        card.addView(hr());
        card.addView(pathRow());
        col.addView(card);

        col.addView(Ui.gap(act, 14));
        TextView tip = Ui.text(act, "会话退出后授权失效；重启设备需重新执行。", 11f, Ui.TEXT_3);
        tip.setGravity(Gravity.CENTER);
        col.addView(tip);

        TextView done = Ui.button(act, "完成", true, 54);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 54));
        dlp.leftMargin = Ui.dp(act, 24);
        dlp.rightMargin = Ui.dp(act, 24);
        dlp.bottomMargin = Ui.dp(act, 20);
        done.setLayoutParams(dlp);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Flow.reset();
                act.resetToHome();
            }
        });
        root.addView(done);
    }

    private View kv(String k, String v) {
        LinearLayout r = Ui.row(act);
        r.setPadding(0, Ui.dp(act, 12), 0, Ui.dp(act, 12));
        TextView kk = Ui.text(act, k, 11.5f, Ui.TEXT_3);
        kk.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(act, 56),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(kk);
        TextView vv = Ui.mono(act, v, 11.5f, Ui.TEXT);
        vv.setGravity(Gravity.END);
        vv.setTextIsSelectable(true);
        r.addView(vv, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private View pathRow() {
        LinearLayout c = Ui.col(act);
        c.setPadding(0, Ui.dp(act, 10), 0, Ui.dp(act, 12));
        c.addView(Ui.text(act, "libshizuku.so", 11.5f, Ui.TEXT_3));
        TextView p = Ui.mono(act, Flow.libPath.isEmpty() ? "—" : Flow.libPath, 10f, 0xFFDCCBF0);
        p.setPadding(0, Ui.dp(act, 4), 0, 0);
        p.setTextIsSelectable(true);
        c.addView(p);
        return c;
    }

    private View hr() {
        View v = new View(act);
        v.setBackgroundColor(0x14FFFFFF);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(act, 0.6f))));
        return v;
    }
}
