package af.shizuku.poc.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shizuku+ 视觉规范：取自源码 values/themes_accents.xml（Violet Dark）。 */
public final class Ui {

    public static final int BG = 0xFF151216;
    public static final int SURFACE = 0xFF221F22;
    public static final int SURFACE_2 = 0xFF2C292C;
    public static final int OUTLINE = 0xFF4C444D;
    public static final int PRIMARY = 0xFFEBB2FF;
    public static final int ON_PRIMARY = 0xFF520071;
    public static final int CONTAINER = 0xFF6F1B92;
    public static final int TEXT = 0xFFE8E0E5;
    public static final int TEXT_2 = 0xFFCEC3CD;
    public static final int TEXT_3 = 0xFF978E97;
    public static final int OK = 0xFF81C784;
    public static final int WARN = 0xFFFFB74D;
    public static final int ERROR = 0xFFFFB4AB;
    public static final int TERM_BG = 0xFF0B090C;
    public static final int TERM_BORDER = 0xFF373437;

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable round(Context c, int fill, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundStroke(Context c, int fill, float radiusDp,
                                               int strokeColor, float strokeDp) {
        GradientDrawable d = round(c, fill, radiusDp);
        d.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        return d;
    }

    public static GradientDrawable gradient(Context c, int[] colors, float radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static RippleDrawable ripple(GradientDrawable base, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), base, null);
    }

    public static void pressScale(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90).start();
                } else if (e.getAction() == MotionEvent.ACTION_UP
                        || e.getAction() == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                }
                return false;
            }
        });
    }

    public static TextView text(Context c, CharSequence s, float sizeSp, int color) {
        return text(c, s, sizeSp, color, false, Typeface.create("sans-serif", Typeface.NORMAL));
    }

    public static TextView text(Context c, CharSequence s, float sizeSp, int color, boolean medium) {
        return text(c, s, sizeSp, color, medium,
                Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    }

    public static TextView mono(Context c, CharSequence s, float sizeSp, int color) {
        return text(c, s, sizeSp, color, false, Typeface.MONOSPACE);
    }

    public static TextView text(Context c, CharSequence s, float sizeSp, int color,
                                boolean medium, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setIncludeFontPadding(true);
        t.setLineSpacing(dp(c, 3), 1f);
        return t;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static View gap(Context c, float h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, h)));
        return v;
    }

    public static View flex(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }

    /** 主按钮：primary 为紫底深字，否则为描边幽灵按钮。 */
    public static TextView button(Context c, String label, boolean primary, float heightDp) {
        TextView b = text(c, label, 14.5f, primary ? ON_PRIMARY : TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(c, heightDp)));
        GradientDrawable base = round(c, primary ? PRIMARY : 0xFF2A262A, 18);
        if (!primary) base.setStroke(dp(c, 1), OUTLINE);
        b.setBackground(ripple(base, primary ? 0x33000000 : 0x22EBB2FF));
        pressScale(b);
        return b;
    }

    public static TextView chip(Context c, String label) {
        TextView b = mono(c, label, 11.5f, PRIMARY);
        b.setGravity(Gravity.CENTER);
        int px = dp(c, 11), py = dp(c, 7);
        b.setPadding(px, py, px, py);
        b.setBackground(ripple(roundStroke(c, 0x1FEBB2FF, 10, 0x40EBB2FF, 1), 0x33EBB2FF));
        pressScale(b);
        return b;
    }

    public static LinearLayout card(Context c, float radiusDp, int fill) {
        LinearLayout l = col(c);
        l.setBackground(roundStroke(c, fill, radiusDp, 0x22FFFFFF, 1));
        return l;
    }

    public static TextView dot(Context c, int color) {
        TextView t = new TextView(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        t.setBackground(d);
        int s = dp(c, 8);
        t.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return t;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0x1AFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.6f)));
        v.setLayoutParams(lp);
        return v;
    }

    public static void margin(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).setMargins(l, t, r, b);
            v.setLayoutParams(lp);
        }
    }
}
