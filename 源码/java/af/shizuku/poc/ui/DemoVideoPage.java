package af.shizuku.poc.ui;

import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.R;

/**
 * 应用内播放工程模式 Adb shell 操作演示（res/raw/demo.mp4，480P 压缩版）。
 * 演示两行命令：填入本应用私有目录里的 cli64 真实路径 + setprop 打开 cmdservice，
 * 两个同时点，直到出现 Connected to the server.
 */
public class DemoVideoPage extends Page {

    /** 用 android.resource:// 播放 res/raw/demo.mp4，避免 file:///android_asset 兼容问题。 */
    public static Uri videoUri(android.content.Context c) {
        return Uri.parse("android.resource://" + c.getPackageName() + "/" + R.raw.demo);
    }

    public DemoVideoPage(MainActivity a) {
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
        header.addView(Ui.text(act, "工程模式操作演示", 15f, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(Ui.mono(act, "480P", 10f, Ui.TEXT_3));
        root.addView(header);

        FrameLayout box = new FrameLayout(act);
        box.setBackground(Ui.roundStroke(act, Ui.TERM_BG, 18, Ui.TERM_BORDER, 1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.leftMargin = Ui.dp(act, 16);
        blp.rightMargin = Ui.dp(act, 16);
        blp.bottomMargin = Ui.dp(act, 12);
        box.setLayoutParams(blp);

        VideoView video = new VideoView(act);
        video.setVideoURI(videoUri(act));
        video.setMediaController(new MediaController(act));
        video.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(android.media.MediaPlayer mp) {
                mp.setLooping(true);
            }
        });
        video.start();
        box.addView(video, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(box);

        LinearLayout tip = Ui.col(act);
        tip.setPadding(Ui.dp(act, 18), 0, Ui.dp(act, 18), Ui.dp(act, 18));
        tip.addView(Ui.text(act, "工程模式 → Adb shell", 13f, Ui.TEXT, true));
        TextView cmd = Ui.mono(act,
                "1) 填入 <本应用私有目录>/cli64（/data/local/tmp 权限不够，755 也无效）\n"
                        + "2) setprop persist.sys.cmdservice.enable enable\n"
                        + "两行同时点，直到出现 Connected to the server.",
                10.5f, Ui.TEXT_2);
        cmd.setPadding(0, Ui.dp(act, 6), 0, 0);
        cmd.setLineSpacing(Ui.dp(act, 3), 1f);
        tip.addView(cmd);
        root.addView(tip);
    }
}
