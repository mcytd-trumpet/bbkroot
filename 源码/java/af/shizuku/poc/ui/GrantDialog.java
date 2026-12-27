package af.shizuku.poc.ui;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.Shell;

/**
 * chid 落权成功后弹出的目标选择框。
 *
 * <p>chid 落权（uid=0、gid=0）后弹出。点哪一项，就用哪个包名去
 * {@code /data/app} 下找 {@code lib/arm64/libshizuku.so} 并执行——选择即执行。
 */
public final class GrantDialog {

    private GrantDialog() {}

    public static void show(final MainActivity act) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout root = new FrameLayout(act);
        root.setPadding(Ui.dp(act, 20), Ui.dp(act, 20), Ui.dp(act, 20), Ui.dp(act, 20));

        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(act, 0xFF241F24, 26, 0x2EFFFFFF, 1));
        card.setPadding(Ui.dp(act, 18), Ui.dp(act, 18), Ui.dp(act, 18), Ui.dp(act, 16));
        card.setElevation(Ui.dp(act, 18));

        TextView title = Ui.text(act, "把 root 交给谁", 20f, Ui.TEXT, true);
        card.addView(title);

        TextView body = Ui.text(act,
                "libchid.so 已把 gid 归零（uid=0 · gid=0）。"
                        + "选择交给谁，就执行那个包自己的 libshizuku.so。",
                12f, Ui.TEXT_2);
        body.setPadding(0, Ui.dp(act, 6), 0, Ui.dp(act, 14));
        card.addView(body);

        // 默认给原版 Shizuku，放第一项；Shizuku+ 需要用户明确选
        card.addView(target(act, d, "Shizuku", Shell.PKG_ORIG, false));
        card.addView(Ui.gap(act, 9));
        card.addView(target(act, d, "Shizuku+", Shell.PKG_PLUS, true));

        TextView note = Ui.mono(act, "ls -d /data/app/*<pkg>*/lib/arm64/libshizuku.so",
                10f, Ui.TEXT_3);
        note.setPadding(0, Ui.dp(act, 14), 0, 0);
        note.setTextIsSelectable(true);
        card.addView(note);

        TextView cancel = Ui.text(act, "取消", 12f, Ui.TEXT_3, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, Ui.dp(act, 12), 0, 0);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        card.addView(cancel);

        root.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        d.setContentView(root);
        d.setCanceledOnTouchOutside(true);

        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.CENTER);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.7f);
        }
        d.show();

        card.setAlpha(0f);
        card.setScaleX(0.94f);
        card.setScaleY(0.94f);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190).start();
    }

    private static LinearLayout target(final MainActivity act, final Dialog d,
                                       String name, final String pkg, boolean plus) {
        LinearLayout row = Ui.row(act);
        row.setPadding(Ui.dp(act, 13), Ui.dp(act, 12), Ui.dp(act, 13), Ui.dp(act, 12));
        row.setBackground(Ui.ripple(
                Ui.roundStroke(act, Ui.SURFACE, 18, 0x26FFFFFF, 1f), 0x22FFFFFF));

        FrameLayout iconWrap = new FrameLayout(act);
        iconWrap.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40)));
        if (plus) {
            ImageView iv = new ImageView(act);
            iv.setImageBitmap(LogoAsset.bitmap(act));
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            iconWrap.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            TextView s = Ui.text(act, "S", 17f, 0xFFFFFFFF, true);
            s.setGravity(Gravity.CENTER);
            s.setBackground(Ui.round(act, 0xFF3F51B5, 12));
            iconWrap.addView(s, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        row.addView(iconWrap);

        LinearLayout texts = Ui.col(act);
        texts.setPadding(Ui.dp(act, 11), 0, 0, 0);
        texts.addView(Ui.text(act, name, 14f, Ui.TEXT, true));
        TextView pk = Ui.mono(act, pkg, 9.5f, Ui.TEXT_3);
        pk.setPadding(0, Ui.dp(act, 2), 0, 0);
        texts.addView(pk);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Icon chev = new Icon(act, Icon.CHEVRON, Ui.PRIMARY, 16);
        row.addView(chev, new LinearLayout.LayoutParams(Ui.dp(act, 16), Ui.dp(act, 16)));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Flow.targetPkg = pkg;
                Flow.step = Flow.STEP_GRANT;
                d.dismiss();
                act.push(new ScanPage(act), true);
            }
        });
        Ui.pressScale(row);
        return row;
    }
}
