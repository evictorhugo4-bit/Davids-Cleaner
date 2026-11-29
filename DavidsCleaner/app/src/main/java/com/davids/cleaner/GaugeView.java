package com.davids.cleaner;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/** Medidor circular animado (el "reloj" de la pantalla principal). */
public class GaugeView extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    private float progress = 0f;      // 0..1
    private String center = "0%";
    private String label = "";
    private int color = Color.parseColor("#2ECC71");

    private boolean spinning = false;
    private float spinAngle = 0f;
    private ValueAnimator spinAnim;

    public GaugeView(Context c) {
        super(c);
        float d = getResources().getDisplayMetrics().density;
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(16 * d);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(Color.parseColor("#22344F"));

        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(16 * d);
        arc.setStrokeCap(Paint.Cap.ROUND);

        big.setColor(Color.WHITE);
        big.setTextAlign(Paint.Align.CENTER);
        big.setFakeBoldText(true);

        small.setColor(Color.parseColor("#9FB3C8"));
        small.setTextAlign(Paint.Align.CENTER);
    }

    public void setColor(int c) { color = c; invalidate(); }

    public void setTexts(String center, String label) {
        this.center = center;
        this.label = label;
        invalidate();
    }

    /** Anima la aguja hasta el valor indicado (0..1). */
    public void animateTo(float target) {
        ValueAnimator a = ValueAnimator.ofFloat(progress, Math.max(0f, Math.min(1f, target)));
        a.setDuration(900);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(v -> { progress = (float) v.getAnimatedValue(); invalidate(); });
        a.start();
    }

    /** Modo "escaneando": arco girando. */
    public void setSpinning(boolean on) {
        spinning = on;
        if (on) {
            spinAnim = ValueAnimator.ofFloat(0f, 360f);
            spinAnim.setDuration(1100);
            spinAnim.setRepeatCount(ValueAnimator.INFINITE);
            spinAnim.setInterpolator(new LinearInterpolator());
            spinAnim.addUpdateListener(v -> { spinAngle = (float) v.getAnimatedValue(); invalidate(); });
            spinAnim.start();
        } else if (spinAnim != null) {
            spinAnim.cancel();
            spinAnim = null;
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int size = MeasureSpec.getSize(w);
        int s = (int) Math.min(size, 260 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void onDraw(Canvas c) {
        float pad = track.getStrokeWidth();
        box.set(pad, pad, getWidth() - pad, getHeight() - pad);

        // pista de fondo (arco de 270°)
        c.drawArc(box, 135, 270, false, track);

        arc.setShader(new SweepGradient(getWidth() / 2f, getHeight() / 2f,
                new int[]{Color.parseColor("#3DA5F4"), color, Color.parseColor("#3DA5F4")}, null));
        if (spinning) {
            c.drawArc(box, spinAngle, 90, false, arc);
        } else {
            c.drawArc(box, 135, 270 * progress, false, arc);
        }

        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        big.setTextSize(getWidth() * 0.17f);
        small.setTextSize(getWidth() * 0.06f);
        c.drawText(center, cx, cy + big.getTextSize() * 0.3f, big);
        c.drawText(label, cx, cy + big.getTextSize() * 0.3f + small.getTextSize() * 1.8f, small);
    }
}
