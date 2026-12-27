package af.shizuku.poc.ui;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.Binaries;

public class InfoPage extends Page {

    public InfoPage(MainActivity a) {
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
        header.addView(Ui.text(act, "关于", 15f, Ui.TEXT, true));
        root.addView(header);

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.dp(act, 20), Ui.dp(act, 8), Ui.dp(act, 20), Ui.dp(act, 28));
        sv.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        col.addView(Ui.text(act, "cli64 一键提权 POC", 21f, Ui.TEXT, true));
        TextView v = Ui.mono(act, "v1.0 · arm64-v8a · targetSdk 34", 10f, Ui.TEXT_3);
        v.setPadding(0, Ui.dp(act, 5), 0, 0);
        col.addView(v);

        col.addView(Ui.gap(act, 18));
        col.addView(section("二进制"));
        col.addView(item("cli64", "aarch64 ELF · ld /system/bin/linker64",
                "socket_local_client(\"cmd_skt\")，SO_RCVTIMEO 1s，逐行读 stdin 转发"));
        col.addView(item("libchid.so", "aarch64 PIE · 6.9 KB",
                "setgroups → setgid → setuid，随后 execve(/system/bin/sh)"));
        col.addView(item("libshizuku.so", "来自目标包 /data/app",
                "以 root 执行，完成 binder 服务注册"));

        col.addView(Ui.gap(act, 12));
        col.addView(section("行为"));
        col.addView(note("App 不申请网络权限，不上传任何数据。所有命令仅在本机执行。"));
        col.addView(note("「自动 · 真实」模式直接拉起 nativeLibraryDir 里的 cli64；"
                + "设备没有 cmd_skt 时会如实失败。"));
        col.addView(note("「演示回放」按真机时序复现同一链路，用于无该服务的设备验收 UI。"));
        col.addView(note("扫描规则：ls -d /data/app/*<包名>*/lib/arm64/libshizuku.so，"
                + "命中后原样执行该文件。"));

        col.addView(Ui.gap(act, 12));
        col.addView(section("本机"));
        LinearLayout b = Ui.card(act, 16, Ui.SURFACE);
        b.setPadding(Ui.dp(act, 14), Ui.dp(act, 12), Ui.dp(act, 14), Ui.dp(act, 12));
        b.addView(Ui.mono(act, "nativeLibraryDir", 9.5f, Ui.TEXT_3));
        TextView p = Ui.mono(act, act.getApplicationInfo().nativeLibraryDir, 9.5f, 0xFFDCCBF0);
        p.setPadding(0, Ui.dp(act, 3), 0, 0);
        p.setTextIsSelectable(true);
        b.addView(p);
        TextView s = Ui.mono(act, Binaries.describe(act), 10f, Ui.OK);
        s.setPadding(0, Ui.dp(act, 6), 0, 0);
        b.addView(s);
        col.addView(b);

        TextView footer = Ui.text(act, "界面配色取自 ShizukuPlus 源码 ThemeOverlay.Accent.Violet.Dark",
                10f, Ui.TEXT_3);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, Ui.dp(act, 18), 0, 0);
        col.addView(footer);
    }

    private View section(String s) {
        TextView t = Ui.text(act, s, 10f, Ui.TEXT_3, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(Ui.dp(act, 2), 0, 0, Ui.dp(act, 8));
        return t;
    }

    private View item(String name, String meta, String desc) {
        LinearLayout c = Ui.card(act, 16, Ui.SURFACE);
        c.setPadding(Ui.dp(act, 14), Ui.dp(act, 11), Ui.dp(act, 14), Ui.dp(act, 11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(act, 8);
        c.setLayoutParams(lp);

        LinearLayout r = Ui.row(act);
        r.addView(Ui.mono(act, name, 12f, Ui.TEXT));
        r.addView(Ui.flex(act));
        r.addView(Ui.mono(act, meta, 9f, Ui.TEXT_3));
        c.addView(r);

        TextView d = Ui.text(act, desc, 11f, Ui.TEXT_2);
        d.setPadding(0, Ui.dp(act, 4), 0, 0);
        c.addView(d);
        return c;
    }

    private View note(String s) {
        TextView t = Ui.text(act, s, 11.5f, Ui.TEXT_2);
        t.setPadding(Ui.dp(act, 2), 0, 0, Ui.dp(act, 10));
        return t;
    }
}
