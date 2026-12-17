package com.sherook.tvremote.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * The body of the volume pill: it fills with liquid as the TV's level rises and drains as it falls.
 *
 * <p>The fill is drawn behind the pill's own children, so the VOL label, the number and the two
 * chevrons stay on top of it and readable. The level comes from the TV's volume messages; the
 * animation runs on the UI thread and is cancelled when a new level arrives.
 */
final class VolumeFillView extends View {
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint liquid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint surface = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF bounds = new RectF();
    private final float radius;

    private float fraction;
    private ValueAnimator animator;
    private boolean muted;

    VolumeFillView(Context context) {
        super(context);
        radius = Ui.dp(context, 26);
        body.setStyle(Paint.Style.FILL);
        body.setColor(Ui.SURFACE);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Ui.dp(context, 1.5f));
        stroke.setColor(Ui.BORDER);
        liquid.setStyle(Paint.Style.FILL);
        // A deeper amber than the accent, so white labels stay readable on top of the liquid.
        liquid.setColor(Ui.ACCENT);
        surface.setStyle(Paint.Style.STROKE);
        surface.setStrokeWidth(Ui.dp(context, 2f));
        surface.setColor(Ui.lighten(Ui.ACCENT, 0x30));
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    /** Sets the level from the TV; max 0 is treated as "unknown" and leaves the pill empty. */
    void setLevel(int level, int max, boolean isMuted) {
        muted = isMuted;
        float target = max <= 0 ? 0f : Math.max(0f, Math.min(1f, level / (float) max));
        animateTo(target);
    }

    private void animateTo(float target) {
        if (animator != null) {
            animator.cancel();
        }
        animator = ValueAnimator.ofFloat(fraction, target);
        animator.setDuration(320);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                fraction = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    /** True when the liquid has risen past the middle, where the labels sit. */
    boolean coversLabels() {
        return fraction > 0.55f;
    }

    /** True when the liquid covers a point given as a fraction of the height from the top. */
    boolean coversFraction(float fromTop) {
        return fraction >= 1f - fromTop;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        bounds.set(0, 0, getWidth(), getHeight());
        clip.reset();
        clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        canvas.drawRoundRect(bounds, radius, radius, body);

        if (fraction > 0f) {
            canvas.save();
            canvas.clipPath(clip);
            float top = getHeight() * (1f - fraction);
            liquid.setAlpha(muted ? 110 : 217);
            canvas.drawRect(0, top, getWidth(), getHeight(), liquid);
            surface.setAlpha(muted ? 90 : 210);
            canvas.drawLine(0, top, getWidth(), top, surface);
            canvas.restore();
        }
        canvas.drawRoundRect(bounds, radius, radius, stroke);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
        }
        super.onDetachedFromWindow();
    }
}
