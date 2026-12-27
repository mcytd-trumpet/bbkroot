package af.shizuku.poc.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** 手绘线性图标，避免引入任何图标依赖。坐标基于 24x24 网格。 */
public class Icon extends View {

    public static final int BACK = 0;
    public static final int CHEVRON = 1;
    public static final int CHECK = 2;
    public static final int SEARCH = 3;
    public static final int INFO = 4;
    public static final int SHIELD = 5;
    public static final int TERM = 6;
    public static final int LOCK = 7;
    public static final int KEY = 8;
    public static final int REFRESH = 9;

    private int type;
    private int color;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public Icon(Context c, int type, int color, int sizeDp) {
        super(c);
        this.type = type;
        this.color = color;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        int s = Ui.dp(c, sizeDp);
        setLayoutParams(new android.widget.LinearLayout.LayoutParams(s, s));
    }

    public void setType(int t) { type = t; invalidate(); }
    public void setColor(int c) { color = c; paint.setColor(c); invalidate(); }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        float scale = Math.min(w, h) / 24f;
        canvas.save();
        canvas.translate((w - 24 * scale) / 2f, (h - 24 * scale) / 2f);
        canvas.scale(scale, scale);
        paint.setStrokeWidth(1.9f);
        path.reset();
        switch (type) {
            case BACK:
                path.moveTo(15f, 4.5f);
                path.lineTo(7.5f, 12f);
                path.lineTo(15f, 19.5f);
                canvas.drawPath(path, paint);
                break;
            case CHEVRON:
                path.moveTo(9.5f, 5.5f);
                path.lineTo(16f, 12f);
                path.lineTo(9.5f, 18.5f);
                canvas.drawPath(path, paint);
                break;
            case CHECK:
                path.moveTo(4.5f, 12.6f);
                path.lineTo(9.6f, 17.6f);
                path.lineTo(19.5f, 6.6f);
                canvas.drawPath(path, paint);
                break;
            case SEARCH:
                canvas.drawCircle(10.8f, 10.8f, 6.2f, paint);
                path.moveTo(15.4f, 15.4f);
                path.lineTo(19.6f, 19.6f);
                canvas.drawPath(path, paint);
                break;
            case INFO:
                canvas.drawCircle(12f, 12f, 8.2f, paint);
                canvas.drawLine(12f, 11f, 12f, 16.6f, paint);
                canvas.drawPoint(12f, 7.8f, dotPaint());
                break;
            case SHIELD:
                path.moveTo(12f, 3.4f);
                path.lineTo(19.6f, 6.4f);
                path.lineTo(19.6f, 11.6f);
                path.cubicTo(19.6f, 16.4f, 16.4f, 19.2f, 12f, 20.8f);
                path.cubicTo(7.6f, 19.2f, 4.4f, 16.4f, 4.4f, 11.6f);
                path.lineTo(4.4f, 6.4f);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case TERM:
                RectF r = new RectF(3.6f, 4.8f, 20.4f, 19.2f);
                canvas.drawRoundRect(r, 3.4f, 3.4f, paint);
                path.moveTo(7.4f, 9.6f);
                path.lineTo(10.2f, 12f);
                path.lineTo(7.4f, 14.4f);
                canvas.drawPath(path, paint);
                canvas.drawLine(12.4f, 14.6f, 16.6f, 14.6f, paint);
                break;
            case LOCK:
                RectF body = new RectF(5.4f, 10.6f, 18.6f, 20.2f);
                canvas.drawRoundRect(body, 2.6f, 2.6f, paint);
                path.moveTo(8.6f, 10.4f);
                path.lineTo(8.6f, 7.8f);
                path.cubicTo(8.6f, 5.4f, 15.4f, 5.4f, 15.4f, 7.8f);
                path.lineTo(15.4f, 10.4f);
                canvas.drawPath(path, paint);
                break;
            case KEY:
                canvas.drawCircle(8.4f, 8.4f, 4.2f, paint);
                path.moveTo(11.4f, 11.4f);
                path.lineTo(19.4f, 19.4f);
                path.moveTo(16.6f, 16.6f);
                path.lineTo(18.8f, 14.4f);
                path.moveTo(18.4f, 18.4f);
                path.lineTo(20.2f, 16.6f);
                canvas.drawPath(path, paint);
                break;
            case REFRESH:
                path.addArc(new RectF(4.6f, 4.6f, 19.4f, 19.4f), 40f, 280f);
                canvas.drawPath(path, paint);
                path.reset();
                path.moveTo(16.4f, 2.8f);
                path.lineTo(19.2f, 6.2f);
                path.lineTo(15.4f, 7.8f);
                canvas.drawPath(path, paint);
                break;
            default:
                break;
        }
        canvas.restore();
    }

    private Paint dotPaint() {
        Paint p = new Paint(paint);
        p.setStyle(Paint.Style.FILL);
        return p;
    }
}
