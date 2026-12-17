package com.sherook.tvremote.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * The touch page.
 *
 * <p>The TV protocol has no pointer, so a drag is translated into D-pad steps: the dominant
 * direction of the drag wins and a step is sent every {@link #STEP_DP}. A tap sends OK.
 */
final class TouchPadView extends View {
    interface Sink {
        void onStep(int direction);
    }

    static final int UP = 0;
    static final int DOWN = 1;
    static final int LEFT = 2;
    static final int RIGHT = 3;
    static final int OK = 4;

    private static final float STEP_DP = 26f;
    private static final float TAP_SLOP_DP = 10f;

    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float stepPx;
    private final float tapSlopPx;

    private Sink sink;
    private float anchorX;
    private float anchorY;
    private float lastX;
    private float lastY;
    private boolean moved;

    TouchPadView(Context context) {
        super(context);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Ui.dp(context, 1f));
        border.setColor(Ui.BORDER);
        dot.setColor(Ui.BORDER);
        hint.setColor(Ui.TEXT_DIM);
        hint.setTextSize(Ui.dp(context, 13));
        hint.setTextAlign(Paint.Align.CENTER);
        stepPx = Ui.dp(context, STEP_DP);
        tapSlopPx = Ui.dp(context, TAP_SLOP_DP);
        setBackground(Ui.outlined(Ui.SURFACE, Ui.BORDER, 28, context));
    }

    void setSink(Sink sink) {
        this.sink = sink;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = Ui.dp(getContext(), 28);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, border);
        float spacing = Ui.dp(getContext(), 24);
        for (float x = spacing; x < getWidth(); x += spacing) {
            for (float y = spacing; y < getHeight(); y += spacing) {
                canvas.drawCircle(x, y, Ui.dp(getContext(), 0.9f), dot);
            }
        }
        canvas.drawText("Drag to move - tap for OK", getWidth() / 2f,
                getHeight() - Ui.dp(getContext(), 22), hint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                anchorX = event.getX();
                anchorY = event.getY();
                lastX = anchorX;
                lastY = anchorY;
                moved = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - lastX;
                float dy = event.getY() - lastY;
                if (Math.abs(event.getX() - anchorX) > tapSlopPx
                        || Math.abs(event.getY() - anchorY) > tapSlopPx) {
                    moved = true;
                }
                if (Math.abs(dx) > stepPx || Math.abs(dy) > stepPx) {
                    if (Math.abs(dx) > Math.abs(dy)) {
                        emit(dx > 0 ? RIGHT : LEFT);
                    } else {
                        emit(dy > 0 ? DOWN : UP);
                    }
                    lastX = event.getX();
                    lastY = event.getY();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved) {
                    emit(OK);
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void emit(int direction) {
        performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        if (sink != null) {
            sink.onStep(direction);
        }
    }
}
