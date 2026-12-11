package com.lnnu.giwifi.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/** 状态圆环：进度弧 + 呼吸光晕，忙碌时旋转不定长弧。 */
public class RingView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private float strokeDp = 13f;
    private int trackColor = 0x22000000;
    private int arcColor = 0xFF007AFF;
    private int arcColorAlt = 0xFF4DA3FF;
    private int innerColor = 0x00000000;

    private float progress;
    private float spinAngle;
    private boolean spinning;

    private ValueAnimator progressAnimator;
    private ValueAnimator spinAnimator;

    public RingView(Context context) {
        super(context);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void configure(int track, int arc, int arcAlt, int inner, float strokeDp) {
        this.trackColor = track;
        this.arcColor = arc;
        this.arcColorAlt = arcAlt;
        this.innerColor = inner;
        this.strokeDp = strokeDp;
        invalidate();
    }

    public void setProgress(float value, boolean animate) {
        float target = Math.max(0f, Math.min(1f, value));
        if (progressAnimator != null) progressAnimator.cancel();
        if (!animate) {
            progress = target;
            invalidate();
            return;
        }
        progressAnimator = ValueAnimator.ofFloat(progress, target);
        progressAnimator.setDuration(620);
        progressAnimator.setInterpolator(new DecelerateInterpolator());
        progressAnimator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        progressAnimator.start();
    }

    public void setSpinning(boolean spin) {
        if (spinning == spin) return;
        spinning = spin;
        if (spinAnimator != null) {
            spinAnimator.cancel();
            spinAnimator = null;
        }
        if (spin) {
            spinAnimator = ValueAnimator.ofFloat(0f, 360f);
            spinAnimator.setDuration(1100);
            spinAnimator.setRepeatCount(ValueAnimator.INFINITE);
            spinAnimator.setInterpolator(new LinearInterpolator());
            spinAnimator.addUpdateListener(a -> {
                spinAngle = (float) a.getAnimatedValue();
                invalidate();
            });
            spinAnimator.start();
        } else {
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (progressAnimator != null) progressAnimator.cancel();
        if (spinAnimator != null) spinAnimator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        float stroke = Ui.dp(getContext(), strokeDp);
        float pad = stroke / 2f + Ui.dp(getContext(), 6f);
        float size = Math.min(w, h);
        oval.set((w - size) / 2f + pad, (h - size) / 2f + pad,
                (w + size) / 2f - pad, (h + size) / 2f - pad);

        trackPaint.setStrokeWidth(stroke);
        trackPaint.setColor(trackColor);
        canvas.drawArc(oval, 0f, 360f, false, trackPaint);

        if (innerColor != 0) {
            fillPaint.setColor(innerColor);
            canvas.drawCircle(w / 2f, h / 2f, size / 2f - pad - stroke / 2f, fillPaint);
        }

        SweepGradient gradient = new SweepGradient(w / 2f, h / 2f,
                new int[]{arcColor, arcColorAlt, arcColor},
                new float[]{0f, 0.55f, 1f});
        Matrix matrix = new Matrix();
        matrix.setRotate(-90f, w / 2f, h / 2f);
        gradient.setLocalMatrix(matrix);

        if (spinning) {
            glowPaint.setStrokeWidth(stroke * 1.9f);
            glowPaint.setShader(null);
            glowPaint.setColor(withAlpha(arcColor, 0.16f));
            canvas.drawArc(oval, spinAngle - 90f, 110f, false, glowPaint);

            arcPaint.setStrokeWidth(stroke);
            arcPaint.setShader(gradient);
            canvas.drawArc(oval, spinAngle - 90f, 110f, false, arcPaint);
            return;
        }

        if (progress <= 0.001f) return;

        glowPaint.setStrokeWidth(stroke * 1.9f);
        glowPaint.setShader(null);
        glowPaint.setColor(withAlpha(arcColor, 0.18f));
        canvas.drawArc(oval, -90f, 360f * progress, false, glowPaint);

        arcPaint.setStrokeWidth(stroke);
        arcPaint.setShader(gradient);
        canvas.drawArc(oval, -90f, 360f * progress, false, arcPaint);
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(alpha * 255f);
        return (a << 24) | (color & 0x00FFFFFF);
    }
}
