package af.shizuku.poc.ui;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import af.shizuku.poc.MainActivity;

/** 失败弹窗：左「重试」，右「手动输入」。 */
public class ErrorSheet {

    public interface Callback {
        void onRetry();
        void onManual();
    }

    public static void show(MainActivity act, boolean manualMode, String detail, final Callback cb) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout root = new FrameLayout(act);
        root.setPadding(Ui.dp(act, 22), Ui.dp(act, 22), Ui.dp(act, 22), Ui.dp(act, 22));

        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(act, 0xFF241F24, 26, 0x2EFFFFFF, 1));
        card.setPadding(Ui.dp(act, 20), Ui.dp(act, 20), Ui.dp(act, 20), Ui.dp(act, 18));
        card.setElevation(Ui.dp(act, 18));

        FrameLayout badge = new FrameLayout(act);
        badge.setBackground(Ui.round(act, 0x1AFFB4AB, 22));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(act, 44), Ui.dp(act, 44));
        badge.setLayoutParams(blp);
        Icon warn = new Icon(act, Icon.INFO, Ui.ERROR, 22);
        FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(Ui.dp(act, 22), Ui.dp(act, 22));
        wlp.gravity = Gravity.CENTER;
        badge.addView(warn, wlp);
        card.addView(badge);

        TextView title = Ui.text(act, "提权中断", 20f, Ui.TEXT, true);
        title.setPadding(0, Ui.dp(act, 13), 0, Ui.dp(act, 6));
        card.addView(title);

        TextView body = Ui.text(act,
                manualMode
                        ? "已切换到手动输入模式。你也可以重试自动校验。"
                        : "cli64 未返回 uid=0。通道可能未就绪，或被拒绝。",
                12.5f, Ui.TEXT_2);
        card.addView(body);

        LinearLayout code = Ui.col(act);
        code.setBackground(Ui.round(act, 0xFF160F13, 12));
        code.setPadding(Ui.dp(act, 12), Ui.dp(act, 10), Ui.dp(act, 12), Ui.dp(act, 10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(act, 12);
        code.setLayoutParams(clp);

        TextView codeLabel = Ui.mono(act, "last output", 9.5f, 0xFF8A8290);
        code.addView(codeLabel);
        TextView codeText = Ui.mono(act,
                detail == null || detail.trim().isEmpty() ? "（无输出）" : detail.trim(),
                11f, Ui.ERROR);
        codeText.setPadding(0, Ui.dp(act, 5), 0, 0);
        codeText.setTextIsSelectable(true);
        code.addView(codeText);
        card.addView(code);

        LinearLayout actions = Ui.row(act);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(act, 18);
        actions.setLayoutParams(alp);

        TextView retry = Ui.button(act, "重试", false, 48);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, Ui.dp(act, 48), 1f);
        rlp.rightMargin = Ui.dp(act, 10);
        retry.setLayoutParams(rlp);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                cb.onRetry();
            }
        });

        TextView manual = Ui.button(act, "手动输入", true, 48);
        manual.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(act, 48), 1f));
        manual.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                cb.onManual();
            }
        });

        actions.addView(retry);
        actions.addView(manual);
        card.addView(actions);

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
            w.setDimAmount(0.68f);
        }
        d.show();

        card.setAlpha(0f);
        card.setScaleX(0.94f);
        card.setScaleY(0.94f);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190).start();
    }
}
