package af.shizuku.poc.ui;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.RunLog;

public class LogPage extends Page {

    private LinearLayout list;
    private ScrollView scroll;

    public LogPage(MainActivity a) {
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
        header.addView(Ui.text(act, "运行日志", 15f, Ui.TEXT, true), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = Ui.mono(act, "清空", 10.5f, Ui.PRIMARY);
        clear.setPadding(Ui.dp(act, 10), Ui.dp(act, 6), Ui.dp(act, 10), Ui.dp(act, 6));
        clear.setBackground(Ui.ripple(Ui.round(act, 0x1FEBB2FF, 9), 0x33EBB2FF));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                RunLog.clear();
                render();
            }
        });
        header.addView(clear);
        root.addView(header);

        FrameLayout box = new FrameLayout(act);
        box.setBackground(Ui.roundStroke(act, Ui.TERM_BG, 18, Ui.TERM_BORDER, 1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.leftMargin = Ui.dp(act, 16);
        blp.rightMargin = Ui.dp(act, 16);
        blp.topMargin = Ui.dp(act, 4);
        blp.bottomMargin = Ui.dp(act, 20);
        box.setLayoutParams(blp);

        scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        list = Ui.col(act);
        list.setPadding(Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 14));
        scroll.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(box);

        render();
    }

    private void render() {
        list.removeAllViews();
        List<RunLog.Item> items = RunLog.snapshot();
        if (items.isEmpty()) {
            TextView t = Ui.mono(act, "暂无日志。运行一次提权流程后这里会记录全部输出。",
                    11f, 0xFF8A8290);
            list.addView(t);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
        for (RunLog.Item it : items) {
            LinearLayout r = Ui.row(act);
            r.setPadding(0, Ui.dp(act, 2), 0, Ui.dp(act, 2));
            TextView ts = Ui.mono(act, f.format(new Date(it.time)), 9.5f, 0xFF6C6470);
            ts.setPadding(0, 0, Ui.dp(act, 8), 0);
            r.addView(ts);
            int color;
            switch (it.kind) {
                case 2: color = Ui.OK; break;
                case 3: color = Ui.ERROR; break;
                case 1: color = 0xFF8A8290; break;
                case 4: color = Ui.PRIMARY; break;
                default: color = 0xFFD9D2DC;
            }
            TextView msg = Ui.mono(act, it.text, 10.5f, color);
            msg.setTextIsSelectable(true);
            r.addView(msg, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            list.addView(r);
        }
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.scrollTo(0, Math.max(0, list.getHeight() - scroll.getHeight()));
            }
        });
    }
}
