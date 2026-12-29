package af.shizuku.poc.ui;

import android.graphics.Outline;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import af.shizuku.poc.MainActivity;
import af.shizuku.poc.core.Binaries;
import af.shizuku.poc.core.LkmRunner;
import af.shizuku.poc.core.ShizukuBridge;
import af.shizuku.poc.core.Flow;
import af.shizuku.poc.core.Whitelist;

public class HomePage extends Page {

    private LinearLayout col;
    private TextView modeAuto;
    private TextView modeDemo;
    private LinearLayout scenarioRow;

    public HomePage(MainActivity a) {
        super(a);
        build();
    }

    public void refresh() {
        build();
    }

    private void build() {
        removeAllViews();

        ScrollView sv = new ScrollView(act);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);

        col = Ui.col(act);
        col.setPadding(Ui.dp(act, 18), act.statusBarHeight + Ui.dp(act, 6),
                Ui.dp(act, 18), Ui.dp(act, 104));
        sv.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(sv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        col.addView(appbar());
        col.addView(Ui.gap(act, 16));
        col.addView(hero());
        col.addView(Ui.gap(act, 14));
        col.addView(statusCard());
        col.addView(Ui.gap(act, 15));
        col.addView(groupLabel("执行链路"));
        col.addView(steps());
        col.addView(Ui.gap(act, 15));
        col.addView(groupLabel("运行模式"));
        col.addView(segmented());
        col.addView(Ui.gap(act, 12));
        col.addView(groupLabel("执行通道（两套并存，可手动切换）"));
        col.addView(channelSegment());
        col.addView(Ui.gap(act, 10));
        col.addView(scenarios());
        col.addView(Ui.gap(act, 16));
        col.addView(cta());
        col.addView(Ui.gap(act, 10));
        TextView note = Ui.text(act, Flow.demo
                        ? "演示回放：按真机时序模拟输出，不触碰设备。"
                        : "上半部分经 Shizuku 取得 uid=0 / gid=0，下半部分自动加载内核模块并授权 Sukisu；不刷机、重启失效。",
                11f, Ui.TEXT_3);
        note.setGravity(Gravity.CENTER);
        col.addView(note);

        TextView demoVideo = Ui.button(act, "▶ 观看工程模式演示（480P）", false, 46);
        LinearLayout.LayoutParams dvlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 46));
        dvlp.topMargin = Ui.dp(act, 12);
        demoVideo.setLayoutParams(dvlp);
        demoVideo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.push(new DemoVideoPage(act), true);
            }
        });
        col.addView(demoVideo);
    }

    private View appbar() {
        LinearLayout bar = Ui.row(act);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 52)));

        ImageView logo = new ImageView(act);
        logo.setImageBitmap(LogoAsset.bitmap(act));
        logo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40));
        logo.setLayoutParams(lp);
        logo.setElevation(Ui.dp(act, 6));
        bar.addView(logo);

        LinearLayout titles = Ui.col(act);
        titles.setPadding(Ui.dp(act, 11), 0, 0, 0);
        TextView t1 = Ui.text(act, "BBK 一键 Root", 16.5f, Ui.TEXT, true);
        TextView t2 = Ui.text(act, "KernelSU LKM + Sukisu", 10.5f, Ui.TEXT_3);
        t2.setPadding(0, Ui.dp(act, 1), 0, 0);
        titles.addView(t1);
        titles.addView(t2);
        bar.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout info = new FrameLayout(act);
        info.setBackground(Ui.ripple(Ui.round(act, Ui.SURFACE, 20), 0x22EBB2FF));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(act, 38), Ui.dp(act, 38));
        info.setLayoutParams(ilp);
        Icon ic = new Icon(act, Icon.INFO, Ui.TEXT_2, 19);
        FrameLayout.LayoutParams iclp = new FrameLayout.LayoutParams(Ui.dp(act, 19), Ui.dp(act, 19));
        iclp.gravity = Gravity.CENTER;
        info.addView(ic, iclp);
        info.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.push(new InfoPage(act), true);
            }
        });
        Ui.pressScale(info);
        bar.addView(info);
        return bar;
    }

    private View hero() {
        FrameLayout wrap = new FrameLayout(act);
        wrap.setBackground(Ui.gradient(act, new int[]{0xFF4C135F, 0xFF2E1039, 0xFF1D151D}, 26));
        wrap.setClipToOutline(true);
        wrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(act, 26));
            }
        });

        Icon big = new Icon(act, Icon.SHIELD, 0x12FFFFFF, 148);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(Ui.dp(act, 148), Ui.dp(act, 148));
        blp.gravity = Gravity.TOP | Gravity.RIGHT;
        blp.topMargin = Ui.dp(act, -14);
        blp.rightMargin = Ui.dp(act, -20);
        wrap.addView(big, blp);

        LinearLayout c = Ui.col(act);
        c.setPadding(Ui.dp(act, 18), Ui.dp(act, 15), Ui.dp(act, 18), Ui.dp(act, 15));
        wrap.addView(c, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView badge = Ui.mono(act, "ONE-CLICK · 临时 root 一键化", 10f, Ui.PRIMARY);
        badge.setPadding(Ui.dp(act, 8), Ui.dp(act, 4), Ui.dp(act, 8), Ui.dp(act, 4));
        badge.setBackground(Ui.round(act, 0x1FEBB2FF, 8));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badge.setLayoutParams(bl);
        c.addView(badge);

        TextView h = Ui.text(act, "一键临时 Root", 23f, 0xFFF6EEFA, true);
        h.setPadding(0, Ui.dp(act, 9), 0, Ui.dp(act, 5));
        c.addView(h);

        TextView p = Ui.text(act,
                "白名单包名直连 cmd_skt（无需 Shizuku 授权），\n"
                        + "取得 uid=0 后自动 insmod kernelsu.ko 加载内核态 root，\n"
                        + "并拉起 SukiSU 管理器；旧 Shizuku 链路保留兜底。重启即失效。",
                12.5f, 0xFFC6BAD0);
        p.setMaxWidth(Ui.dp(act, 268));
        c.addView(p);

        LinearLayout tags = Ui.row(act);
        tags.setPadding(0, Ui.dp(act, 11), 0, 0);
        tags.addView(tag("cli64"));
        tags.addView(tagSpace());
        tags.addView(tag("chid"));
        tags.addView(tagSpace());
        tags.addView(tag("ksud"));
        tags.addView(tagSpace());
        tags.addView(tag("kernelsu.ko"));
        c.addView(tags);
        return wrap;
    }

    private View tag(String s) {
        TextView t = Ui.mono(act, s, 10f, 0xFFDCCBF0);
        t.setPadding(Ui.dp(act, 8), Ui.dp(act, 4), Ui.dp(act, 8), Ui.dp(act, 4));
        t.setBackground(Ui.roundStroke(act, 0x14FFFFFF, 8, 0x2EFFFFFF, 1));
        return t;
    }

    private View tagSpace() {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(act, 6), 1));
        return v;
    }

    private View statusCard() {
        LinearLayout card = Ui.card(act, 18, Ui.SURFACE);
        card.setPadding(Ui.dp(act, 14), Ui.dp(act, 12), Ui.dp(act, 14), Ui.dp(act, 12));

        boolean hasBin = Binaries.ready(act);
        boolean online = ShizukuBridge.connected();
        boolean authorized = online && ShizukuBridge.granted();

        LinearLayout r1 = Ui.row(act);
        r1.addView(Ui.dot(act, Flow.demo ? Ui.OK : (hasBin ? Ui.OK : Ui.WARN)));
        TextView a = Ui.text(act, "cli64 / chid", 12f, Ui.TEXT, true);
        a.setPadding(Ui.dp(act, 9), 0, 0, 0);
        r1.addView(a);
        r1.addView(Ui.flex(act));
        r1.addView(Ui.mono(act, Flow.demo ? "内置 · demo" : Binaries.describe(act), 10f, Ui.TEXT_3));
        card.addView(r1);

        View div = Ui.divider(act);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(act, 0.6f)));
        dlp.topMargin = Ui.dp(act, 10);
        dlp.bottomMargin = Ui.dp(act, 10);
        card.addView(div, dlp);

        boolean wl = Whitelist.direct(act);
        LinearLayout r2 = Ui.row(act);
        r2.addView(Ui.dot(act, Flow.demo ? Ui.WARN : ((wl || authorized) ? Ui.OK : Ui.ERROR)));
        TextView b = Ui.text(act, wl ? "白名单通道" : "Shizuku 通道", 12f, Ui.TEXT, true);
        b.setPadding(Ui.dp(act, 9), 0, 0, 0);
        r2.addView(b);
        r2.addView(Ui.flex(act));
        r2.addView(Ui.mono(act, Flow.demo ? "demo"
                : (wl ? Whitelist.describe(act) : ShizukuBridge.describe()), 10f, Ui.TEXT_3));
        card.addView(r2);

        if (wl && !Flow.demo) {
            View divS = Ui.divider(act);
            LinearLayout.LayoutParams dlpS = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(act, 0.6f)));
            dlpS.topMargin = Ui.dp(act, 10);
            dlpS.bottomMargin = Ui.dp(act, 10);
            card.addView(divS, dlpS);

            final boolean storageOk = Whitelist.hasStorage(act);
            LinearLayout rS = Ui.row(act);
            rS.addView(Ui.dot(act, storageOk ? Ui.OK : Ui.WARN));
            TextView st = Ui.text(act, "存储权限", 12f, Ui.TEXT, true);
            st.setPadding(Ui.dp(act, 9), 0, 0, 0);
            rS.addView(st);
            rS.addView(Ui.flex(act));
            rS.addView(Ui.mono(act, storageOk ? "READ/WRITE 已授予" : "未授予 · 点此申请",
                    10f, storageOk ? Ui.TEXT_3 : Ui.PRIMARY));
            if (!storageOk) {
                rS.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        act.requestStoragePermission();
                    }
                });
                rS.setClickable(true);
            }
            card.addView(rS);
        }

        View div2 = Ui.divider(act);
        LinearLayout.LayoutParams dlp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(act, 0.6f)));
        dlp2.topMargin = Ui.dp(act, 10);
        dlp2.bottomMargin = Ui.dp(act, 10);
        card.addView(div2, dlp2);

        boolean lkm = LkmRunner.assetsReady(act);
        LinearLayout r3 = Ui.row(act);
        r3.addView(Ui.dot(act, Flow.demo ? Ui.WARN : (lkm ? Ui.OK : Ui.ERROR)));
        TextView c = Ui.text(act, "内置 LKM 资源", 12f, Ui.TEXT, true);
        c.setPadding(Ui.dp(act, 9), 0, 0, 0);
        r3.addView(c);
        r3.addView(Ui.flex(act));
        r3.addView(Ui.mono(act, Flow.demo ? "内置 · demo" : LkmRunner.describe(act), 10f, Ui.TEXT_3));
        card.addView(r3);
        return card;
    }

    private TextView groupLabel(String s) {
        TextView t = Ui.text(act, s.toUpperCase(), 10f, Ui.TEXT_3, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(Ui.dp(act, 4), 0, 0, Ui.dp(act, 9));
        return t;
    }

    private View steps() {
        String[] titles = {
                "启动 cli64，接管 cmd_skt",
                "输入 id，校验 uid=0",
                "关 SELinux，把 root 交给 Shizuku",
                "重开终端执行 chid，gid 归零",
                "释放 ksud / kernelsu.ko 到应用私有目录",
                "执行 ksud insmod ... allow_shell=1",
                "校验 /proc/modules，确认内核态 root",
                "拉起 SukiSU 管理器，授权 Sukisu"
        };
        LinearLayout list = Ui.col(act);
        for (int i = 0; i < titles.length; i++) {
            boolean done = Flow.step > i + 1;
            boolean current = Flow.step == i + 1 || (i == 0 && Flow.step == Flow.STEP_IDLE);
            int color = done ? Ui.OK : (current ? Ui.PRIMARY : 0xFF6C6470);

            LinearLayout row = Ui.row(act);
            row.setPadding(0, 0, 0, Ui.dp(act, 11));

            TextView idx = Ui.text(act, done ? "✓" : String.valueOf(i + 1), 9.5f,
                    done ? 0xFF10240F : (current ? Ui.ON_PRIMARY : Ui.TEXT_3), true);
            idx.setGravity(Gravity.CENTER);
            GradientDrawableHolder.setCircle(idx, done ? Ui.OK : (current ? Ui.PRIMARY : 0xFF2C292C));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(act, 20), Ui.dp(act, 20));
            idx.setLayoutParams(ilp);
            row.addView(idx);

            TextView tt = Ui.text(act, titles[i], 12.5f,
                    done || current ? Ui.TEXT : Ui.TEXT_3, current);
            tt.setPadding(Ui.dp(act, 11), 0, 0, 0);
            row.addView(tt, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            list.addView(row);
        }
        return list;
    }

    /** 圆形背景工具，避免额外类文件。 */
    static class GradientDrawableHolder {
        static void setCircle(View v, int color) {
            android.graphics.drawable.GradientDrawable d =
                    new android.graphics.drawable.GradientDrawable();
            d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            d.setColor(color);
            v.setBackground(d);
        }
    }

    private View channelSegment() {
        LinearLayout seg = Ui.row(act);
        seg.setBackground(Ui.roundStroke(act, 0xFF1B171B, 14, 0x1FFFFFFF, 1));
        seg.setPadding(Ui.dp(act, 3), Ui.dp(act, 3), Ui.dp(act, 3), Ui.dp(act, 3));

        int cur = Whitelist.channel(act);
        String[] labels = {"自动", "白名单直连", "Shizuku"};
        final int[] values = {Whitelist.CHANNEL_AUTO, Whitelist.CHANNEL_DIRECT, Whitelist.CHANNEL_SHIZUKU};
        for (int i = 0; i < labels.length; i++) {
            final int v = values[i];
            final boolean on = cur == v;
            TextView t = Ui.text(act, labels[i], 11.5f, on ? Ui.ON_PRIMARY : Ui.TEXT_2, on);
            t.setGravity(Gravity.CENTER);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(act, 36), 1f));
            t.setBackground(on ? Ui.round(act, Ui.PRIMARY, 11) : null);
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (Flow.demo) Flow.demo = false;
                    Whitelist.setChannel(act, v);
                    refresh();
                }
            });
            seg.addView(t);
        }
        return seg;
    }

    private View segmented() {
        LinearLayout seg = Ui.row(act);
        seg.setBackground(Ui.roundStroke(act, 0xFF1B171B, 14, 0x1FFFFFFF, 1));
        seg.setPadding(Ui.dp(act, 3), Ui.dp(act, 3), Ui.dp(act, 3), Ui.dp(act, 3));

        modeAuto = segOption("Shizuku 模式", !Flow.demo);
        modeDemo = segOption("演示回放", Flow.demo);

        modeAuto.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Flow.demo = false;
                paintSegment();
                refreshNote();
            }
        });
        modeDemo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Flow.demo = true;
                paintSegment();
                refreshNote();
            }
        });
        seg.addView(modeAuto);
        seg.addView(modeDemo);
        return seg;
    }

    private TextView segOption(String label, boolean active) {
        TextView t = Ui.text(act, label, 12f, active ? Ui.ON_PRIMARY : Ui.TEXT_2, active);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(act, 38), 1f);
        t.setLayoutParams(lp);
        t.setBackground(active ? Ui.round(act, Ui.PRIMARY, 11) : null);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 由外部覆盖
            }
        });
        return t;
    }

    private void paintSegment() {
        modeAuto.setTextColor(Flow.demo ? Ui.TEXT_2 : Ui.ON_PRIMARY);
        modeDemo.setTextColor(Flow.demo ? Ui.ON_PRIMARY : Ui.TEXT_2);
        modeAuto.setBackground(Flow.demo ? null : Ui.round(act, Ui.PRIMARY, 11));
        modeDemo.setBackground(Flow.demo ? Ui.round(act, Ui.PRIMARY, 11) : null);
        scenarioRow.setVisibility(Flow.demo ? View.VISIBLE : View.GONE);
    }

    private void refreshNote() {
        build();
    }

    private View scenarios() {
        scenarioRow = Ui.row(act);
        scenarioRow.setPadding(0, Ui.dp(act, 2), 0, 0);
        String[][] data = {{"正常 root", "root"}, {"非 root", "nonroot"}, {"无响应", "silent"}};
        for (final String[] d : data) {
            final TextView chip = Ui.chip(act, d[0]);
            chip.setTextColor(Flow.demoCase.equals(d[1]) ? Ui.ON_PRIMARY : Ui.TEXT_2);
            chip.setBackground(Ui.round(act, Flow.demoCase.equals(d[1]) ? Ui.PRIMARY : 0xFF221F22, 10));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Flow.demoCase = d[1];
                    build();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Ui.dp(act, 8);
            chip.setLayoutParams(lp);
            scenarioRow.addView(chip);
        }
        scenarioRow.setVisibility(Flow.demo ? View.VISIBLE : View.GONE);
        return scenarioRow;
    }

    private View cta() {
        TextView b = Ui.button(act, Flow.step == Flow.STEP_IDLE ? "开始提权" : "继续执行",
                true, 54);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Flow.reset();
                act.push(new TerminalPage(act, TerminalPage.MODE_CLI), true);
            }
        });
        return b;
    }
}
