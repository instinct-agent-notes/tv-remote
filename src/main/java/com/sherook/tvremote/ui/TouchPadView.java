package com.sherook.tvremote.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import com.sherook.tvremote.app.Appearance;
import com.sherook.tvremote.app.PointerSpeed;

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
    /** Keeps the sub-step remainder, so a slow drag still moves the cursor. */
    private final PointerSpeed pointer;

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
        pointer = new PointerSpeed(stepPx);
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
                pointer.reset();
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - lastX;
                float dy = event.getY() - lastY;
                if (Math.abs(event.getX() - anchorX) > tapSlopPx
                        || Math.abs(event.getY() - anchorY) > tapSlopPx) {
                    moved = true;
                }
                // Every frame is scaled by the sensitivity and the remainder is kept, so a slow drag
                // still moves and a fast one moves several steps at once.
                PointerSpeed.Move move = pointer.consume(dx, dy,
                        Appearance.pointerSensitivity());
                lastX = event.getX();
                lastY = event.getY();
                if (move.steps != 0) {
                    int direction;
                    if (move.axis == PointerSpeed.Move.AXIS_X) {
                        direction = move.steps > 0 ? RIGHT : LEFT;
                    } else {
                        direction = move.steps > 0 ? DOWN : UP;
                    }
                    int count = Math.min(4, Math.abs(move.steps));
                    for (int i = 0; i < count; i++) {
                        emit(direction);
                    }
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
