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

public class InheritPage extends Page {

    public InheritPage(MainActivity a) {
        super(a);
        build();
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
        header.addView(Ui.text(act, "权限继承", 15f, Ui.TEXT, true), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView step = Ui.mono(act, "04 / 06", 10f, Ui.TEXT_3);
        header.addView(step);
        root.addView(header);

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.dp(act, 20), Ui.dp(act, 8), Ui.dp(act, 20), Ui.dp(act, 16));
        sv.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView h = Ui.text(act, "先继承，再动 gid", 23f, Ui.TEXT, true);
        col.addView(h);
        TextView p = Ui.text(act,
                "这一步不碰 cli64：Shizuku 先起 libterm 当宿主，宿主再把 libchid.so 拉起来。"
                        + "chid 自己 setgroups / setgid / setuid 到 0，然后 execve 一个新的 sh——"
                        + "你拿到的是 Shizuku 给的新终端，不是原来那条通道。",
                12.5f, Ui.TEXT_2);
        p.setPadding(0, Ui.dp(act, 8), 0, 0);
        col.addView(p);

        col.addView(Ui.gap(act, 18));

        LinearLayout card = Ui.card(act, 20, Ui.SURFACE);
        card.setPadding(Ui.dp(act, 16), Ui.dp(act, 14), Ui.dp(act, 16), Ui.dp(act, 14));
        card.addView(cardRow("01", "派生会话", "继承 uid=0 的文件系统访问上下文"));
        card.addView(cardRow("02", "执行 libchid.so", "setgroups / setgid / setuid 后 execve 新 sh"));
        card.addView(cardRow("03", "自授权", "进程 gid 归零，后续可读 /data/app"));
        col.addView(card);

        col.addView(Ui.gap(act, 14));

        LinearLayout code = Ui.col(act);
        code.setBackground(Ui.round(act, Ui.TERM_BG, 16));
        code.setPadding(Ui.dp(act, 14), Ui.dp(act, 12), Ui.dp(act, 14), Ui.dp(act, 12));
        code.addView(Ui.mono(act, "setgroups(0) → setgid(0) → setuid(0)",
                10f, 0xFF8A8290));
        TextView out = Ui.mono(act, "chid: uid=0, gid=0", 12f, Ui.OK);
        out.setPadding(0, Ui.dp(act, 3), 0, 0);
        code.addView(out);
        TextView fork = Ui.mono(act, "→ execve /system/bin/sh", 10f, 0xFF8A8290);
        fork.setPadding(0, Ui.dp(act, 3), 0, 0);
        code.addView(fork);
        col.addView(code);
        col.addView(Ui.gap(act, 14));
        col.addView(Ui.text(act,
                "注意：chid 的 setgid(0)/setuid(0) 最多只能到服务端本身的权限。"
                        + "服务端已是 uid=0（gid 可能还是 1000）时，chid 直接把 gid 归零；"
                        + "服务端还是 system(1000) 时才会失败，那就得先回上一步 handoff。",
                11f, Ui.TEXT_3));

        TextView cta = Ui.button(act, "在 Shizuku 终端里执行 chid", true, 54);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 54));
        clp.leftMargin = Ui.dp(act, 20);
        clp.rightMargin = Ui.dp(act, 20);
        clp.bottomMargin = Ui.dp(act, 18);
        cta.setLayoutParams(clp);
        cta.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Flow.step = Flow.STEP_INHERIT;
                act.push(new TerminalPage(act, TerminalPage.MODE_SHIZUKU), true);
            }
        });
        root.addView(cta);
    }

    private View cardRow(String idx, String title, String sub) {
        LinearLayout row = Ui.row(act);
        row.setPadding(0, 0, 0, Ui.dp(act, 12));

        TextView n = Ui.mono(act, idx, 10f, Ui.PRIMARY);
        n.setGravity(Gravity.CENTER);
        n.setBackground(Ui.round(act, 0x1FEBB2FF, 9));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(Ui.dp(act, 28), Ui.dp(act, 24));
        n.setLayoutParams(nlp);
        row.addView(n);

        LinearLayout t = Ui.col(act);
        t.setPadding(Ui.dp(act, 10), 0, 0, 0);
        t.addView(Ui.text(act, title, 12.5f, Ui.TEXT, true));
        TextView s = Ui.text(act, sub, 11f, Ui.TEXT_3);
        s.setPadding(0, Ui.dp(act, 2), 0, 0);
        t.addView(s);
        row.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }
}
