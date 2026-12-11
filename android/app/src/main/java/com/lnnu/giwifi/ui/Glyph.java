package com.lnnu.giwifi.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 单色线性图标。用代码画（24×24 设计栅格），避免引入图标资源与矢量路径体积，
 * 颜色跟随主题，粗细统一。
 */
public class Glyph extends View {

    public static final int POWER = 0;
    public static final int WIFI = 1;
    public static final int SLIDERS = 2;
    public static final int LIST = 3;
    public static final int COPY = 4;
    public static final int TRASH = 5;
    public static final int CHECK = 6;
    public static final int CLOSE = 7;
    public static final int REFRESH = 8;
    public static final int ALERT = 9;
    public static final int LOCK = 10;
    public static final int SHIELD = 11;
    public static final int CHEVRON = 12;
    public static final int ACCOUNT = 13;
    public static final int GLOBE = 14;
    public static final int PHONE = 15;
    public static final int DOT = 16;

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    private int glyph = POWER;
    private int color = 0xFF000000;
    private float strokeUnits = 1.85f;

    public Glyph(Context context) {
        this(context, null);
    }

    public Glyph(Context context, AttributeSet attrs) {
        super(context, attrs);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** 便捷构造：返回一个已配置好的图标视图。 */
    public static Glyph of(Context c, int glyph, int color, float sizeDp) {
        Glyph g = new Glyph(c);
        g.setGlyph(glyph);
        g.setColor(color);
        g.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                Ui.dpi(c, sizeDp), Ui.dpi(c, sizeDp)));
        return g;
    }

    public Glyph setGlyph(int glyph) {
        this.glyph = glyph;
        invalidate();
        return this;
    }

    public void setColor(int color) {
        this.color = color;
        invalidate();
    }

    public void setStrokeUnits(float units) {
        this.strokeUnits = units;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (color >>> 24 == 0) return;
        float side = Math.min(getWidth(), getHeight());
        if (side <= 0) return;
        float scale = side / 24f;
        canvas.save();
        canvas.translate((getWidth() - side) / 2f, (getHeight() - side) / 2f);
        canvas.scale(scale, scale);

        stroke.setColor(color);
        stroke.setStrokeWidth(strokeUnits);
        fill.setColor(color);

        switch (glyph) {
            case POWER:
                rect.set(3.4f, 4.2f, 20.6f, 21.4f);
                canvas.drawArc(rect, -58f, 296f, false, stroke);
                canvas.drawLine(12f, 2.2f, 12f, 11.4f, stroke);
                break;

            case WIFI:
                rect.set(1.8f, 3.6f, 22.2f, 24.0f);
                canvas.drawArc(rect, 215f, 110f, false, stroke);
                rect.set(6.0f, 8.2f, 18.0f, 20.2f);
                canvas.drawArc(rect, 215f, 110f, false, stroke);
                rect.set(9.9f, 12.4f, 14.1f, 16.6f);
                canvas.drawArc(rect, 215f, 110f, false, stroke);
                canvas.drawCircle(12f, 19.4f, 1.35f, fill);
                break;

            case SLIDERS:
                canvas.drawLine(3.2f, 7f, 20.8f, 7f, stroke);
                canvas.drawLine(3.2f, 12f, 20.8f, 12f, stroke);
                canvas.drawLine(3.2f, 17f, 20.8f, 17f, stroke);
                canvas.drawCircle(8.6f, 7f, 2.5f, fill);
                canvas.drawCircle(15.4f, 12f, 2.5f, fill);
                canvas.drawCircle(10.6f, 17f, 2.5f, fill);
                break;

            case LIST:
                for (float y : new float[]{6f, 12f, 18f}) {
                    canvas.drawLine(9.2f, y, 21f, y, stroke);
                    canvas.drawCircle(4.6f, y, 1.45f, fill);
                }
                break;

            case COPY:
                canvas.drawRoundRect(new RectF(9f, 9f, 21f, 21f), 3.2f, 3.2f, stroke);
                path.reset();
                path.moveTo(3.4f, 15.2f);
                path.lineTo(3.4f, 5.2f);
                path.quadTo(3.4f, 3.4f, 5.2f, 3.4f);
                path.lineTo(15.2f, 3.4f);
                canvas.drawPath(path, stroke);
                break;

            case TRASH:
                canvas.drawLine(4.4f, 6.6f, 19.6f, 6.6f, stroke);
                canvas.drawLine(9.4f, 3.4f, 14.6f, 3.4f, stroke);
                path.reset();
                path.moveTo(6.5f, 6.6f);
                path.lineTo(7.6f, 20.6f);
                path.lineTo(16.4f, 20.6f);
                path.lineTo(17.5f, 6.6f);
                canvas.drawPath(path, stroke);
                canvas.drawLine(10.6f, 10f, 10.6f, 17.2f, stroke);
                canvas.drawLine(13.4f, 10f, 13.4f, 17.2f, stroke);
                break;

            case CHECK:
                path.reset();
                path.moveTo(4.6f, 12.6f);
                path.lineTo(9.6f, 17.6f);
                path.lineTo(19.6f, 6.2f);
                canvas.drawPath(path, stroke);
                break;

            case CLOSE:
                canvas.drawLine(6f, 6f, 18f, 18f, stroke);
                canvas.drawLine(18f, 6f, 6f, 18f, stroke);
                break;

            case REFRESH:
                rect.set(3.6f, 3.6f, 20.4f, 20.4f);
                canvas.drawArc(rect, 42f, 278f, false, stroke);
                canvas.drawLine(18.6f, 6.9f, 21.4f, 3.4f, stroke);
                canvas.drawLine(18.6f, 6.9f, 14.8f, 6.9f, stroke);
                break;

            case ALERT:
                canvas.drawCircle(12f, 12f, 8.6f, stroke);
                canvas.drawLine(12f, 7.4f, 12f, 13.2f, stroke);
                canvas.drawCircle(12f, 16.4f, 1.15f, fill);
                break;

            case LOCK:
                canvas.drawRoundRect(new RectF(4.8f, 10.4f, 19.2f, 21f), 3.4f, 3.4f, stroke);
                rect.set(7.8f, 3.2f, 16.2f, 12.6f);
                canvas.drawArc(rect, 180f, 180f, false, stroke);
                break;

            case SHIELD:
                path.reset();
                path.moveTo(12f, 2.8f);
                path.lineTo(19.4f, 6.1f);
                path.lineTo(19.4f, 12.4f);
                path.lineTo(12f, 21.2f);
                path.lineTo(4.6f, 12.4f);
                path.lineTo(4.6f, 6.1f);
                path.close();
                canvas.drawPath(path, stroke);
                break;

            case CHEVRON:
                path.reset();
                path.moveTo(9.4f, 4.8f);
                path.lineTo(16.6f, 12f);
                path.lineTo(9.4f, 19.2f);
                canvas.drawPath(path, stroke);
                break;

            case ACCOUNT:
                canvas.drawCircle(12f, 8.2f, 3.7f, stroke);
                rect.set(4.8f, 14.2f, 19.2f, 26.2f);
                canvas.drawArc(rect, 180f, 180f, false, stroke);
                break;

            case GLOBE:
                canvas.drawCircle(12f, 12f, 8.5f, stroke);
                rect.set(8.6f, 3.5f, 15.4f, 20.5f);
                canvas.drawOval(rect, stroke);
                canvas.drawLine(3.5f, 12f, 20.5f, 12f, stroke);
                break;

            case PHONE:
                canvas.drawRoundRect(new RectF(7.8f, 2.4f, 16.2f, 21.6f), 2.8f, 2.8f, stroke);
                canvas.drawLine(10.6f, 18.6f, 13.4f, 18.6f, stroke);
                break;

            case DOT:
            default:
                canvas.drawCircle(12f, 12f, 4.2f, fill);
                break;
        }
        canvas.restore();
    }
}
