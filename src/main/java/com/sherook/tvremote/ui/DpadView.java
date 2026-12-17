package com.sherook.tvremote.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.sherook.tvremote.app.DpadGeometry;
import com.sherook.tvremote.app.KeyRepeat;
import com.sherook.tvremote.proto.KeyCodes;

/**
 * The D-pad: one disc, one ring, four arrows between the ring and the OK button.
 *
 * <p>Everything is drawn and hit-tested from the same {@link DpadGeometry}, so an arrow can never be
 * painted somewhere other than where it responds.
 */
final class DpadView extends View {
    interface Sink {
        void onKey(int keyCode);
    }

    private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint okPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint okTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();

    private DpadGeometry geometry = DpadGeometry.of(300f);
    private Sink sink;
    private int pressed = DpadGeometry.NONE;

    /** A held arrow keeps moving: one press at once, then accelerating repeats. */
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final KeyRepeat repeat = new KeyRepeat();
    private int held = DpadGeometry.NONE;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (held == DpadGeometry.NONE || !repeat.isActive()) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (repeat.due(now)) {
                fire(held);
            }
            handler.postDelayed(this, 20);
        }
    };

    DpadView(Context context) {
        super(context);
        ringPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStrokeCap(Paint.Cap.ROUND);
        arrowPaint.setStrokeJoin(Paint.Join.ROUND);
        okTextPaint.setTextAlign(Paint.Align.CENTER);
        okTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
        setClickable(true);
    }

    void setSink(Sink sink) {
        this.sink = sink;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int size = Math.min(width, height);
        if (size <= 0) {
            size = Ui.dp(getContext(), 280);
        }
        geometry = DpadGeometry.of(size);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = Math.min(getWidth(), getHeight()) / 2f;

        ringPaint.setStrokeWidth(geometry.ringStroke);
        ringPaint.setColor(Ui.ACCENT);
        discPaint.setColor(Ui.theme.dpadFill());
        canvas.drawCircle(cx, cy, radius - geometry.ringStroke / 2f, discPaint);
        canvas.drawCircle(cx, cy, radius - geometry.ringStroke / 2f, ringPaint);

        arrowPaint.setStrokeWidth(geometry.arrowGlyph * 0.16f);
        arrowPaint.setColor(Ui.TEXT);

        for (int direction = 0; direction <= 3; direction++) {
            float ax = geometry.arrowX(direction, cx);
            float ay = geometry.arrowY(direction, cy);
            if (pressed == direction) {
                pressPaint.setColor(Ui.theme.light
                        ? Theme.darken(Ui.theme.dpadFill(), 12)
                        : Theme.lighten(Ui.theme.dpadFill(), 12));
                canvas.drawCircle(ax, ay, geometry.arrowGlyph * 0.62f, pressPaint);
            }
            drawArrow(canvas, direction, ax, ay);
        }

        okPaint.setColor(Ui.ACCENT);
        canvas.drawCircle(cx, cy, geometry.okRadius, okPaint);
        okTextPaint.setColor(Ui.ON_ACCENT);
        okTextPaint.setTextSize(geometry.okRadius * 0.62f);
        okTextPaint.setTypeface(Typeface.create(Ui.fontBold(), Typeface.BOLD));
        float baseline = cy - (okTextPaint.descent() + okTextPaint.ascent()) / 2f;
        canvas.drawText("OK", cx, baseline, okTextPaint);
    }

    private void drawArrow(Canvas canvas, int direction, float ax, float ay) {
        float half = geometry.arrowGlyph / 2f;
        float depth = geometry.arrowGlyph * 0.20f;
        arrowPath.reset();
        switch (direction) {
            case DpadGeometry.UP:
                arrowPath.moveTo(ax - half, ay + depth);
                arrowPath.lineTo(ax, ay - depth);
                arrowPath.lineTo(ax + half, ay + depth);
                break;
            case DpadGeometry.DOWN:
                arrowPath.moveTo(ax - half, ay - depth);
                arrowPath.lineTo(ax, ay + depth);
                arrowPath.lineTo(ax + half, ay - depth);
                break;
            case DpadGeometry.LEFT:
                arrowPath.moveTo(ax + depth, ay - half);
                arrowPath.lineTo(ax - depth, ay);
                arrowPath.lineTo(ax + depth, ay + half);
                break;
            default:
                arrowPath.moveTo(ax - depth, ay - half);
                arrowPath.lineTo(ax + depth, ay);
                arrowPath.lineTo(ax - depth, ay + half);
                break;
        }
        canvas.drawPath(arrowPath, arrowPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = geometry.hitTest(event.getX(), event.getY(), cx, cy);
                if (pressed == DpadGeometry.NONE) {
                    return false;
                }
                invalidate();
                // Press sends the first move straight away; the repeats come while it is held.
                fire(pressed);
                held = pressed;
                repeat.start(SystemClock.uptimeMillis());
                handler.removeCallbacks(tick);
                handler.postDelayed(tick, KeyRepeat.HOLD_MS);
                return true;
            case MotionEvent.ACTION_MOVE:
                int now = geometry.hitTest(event.getX(), event.getY(), cx, cy);
                if (now != pressed) {
                    pressed = now;
                    invalidate();
                    // Sliding off the arrow ends its repeat; sliding onto another starts it.
                    stopRepeat();
                    if (now != DpadGeometry.NONE) {
                        fire(now);
                        held = now;
                        repeat.start(SystemClock.uptimeMillis());
                        handler.postDelayed(tick, KeyRepeat.HOLD_MS);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                pressed = DpadGeometry.NONE;
                invalidate();
                // The press already went out on the way down; lifting only stops the repeats.
                stopRepeat();
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = DpadGeometry.NONE;
                invalidate();
                stopRepeat();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    /** Ends a hold with no trailing repeat. */
    private void stopRepeat() {
        held = DpadGeometry.NONE;
        repeat.release();
        handler.removeCallbacks(tick);
    }

    /** Losing the window or the screen must not leave a repeat running. */
    @Override
    protected void onDetachedFromWindow() {
        repeat.cancel();
        handler.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) {
            stopRepeat();
        }
    }

    private void fire(int hit) {
        if (sink == null) {
            return;
        }
        switch (hit) {
            case DpadGeometry.UP:
                sink.onKey(KeyCodes.DPAD_UP);
                break;
            case DpadGeometry.DOWN:
                sink.onKey(KeyCodes.DPAD_DOWN);
                break;
            case DpadGeometry.LEFT:
                sink.onKey(KeyCodes.DPAD_LEFT);
                break;
            case DpadGeometry.RIGHT:
                sink.onKey(KeyCodes.DPAD_RIGHT);
                break;
            default:
                sink.onKey(KeyCodes.DPAD_CENTER);
                break;
        }
    }
}
