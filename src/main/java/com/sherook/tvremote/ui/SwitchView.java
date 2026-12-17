package com.sherook.tvremote.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A small palette-coloured switch: accent when on, plain surface with a border when off. */
final class SwitchView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float heightDp;
    private boolean on;

    SwitchView(Context context, boolean on) {
        super(context);
        this.on = on;
        heightDp = 30f;
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Ui.dp(context, 1.4f));
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    void setOn(boolean on) {
        this.on = on;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Ui.dp(getContext(), 52), Ui.dp(getContext(), heightDp));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float radius = h / 2f;
        track.setColor(on ? Ui.ACCENT : Ui.SURFACE_RAISED);
        canvas.drawRoundRect(0, 0, w, h, radius, radius, track);
        if (!on) {
            border.setColor(Ui.BORDER);
            canvas.drawRoundRect(1, 1, w - 1, h - 1, radius, radius, border);
        }
        float thumbRadius = h / 2f - Ui.dp(getContext(), 3f);
        float cx = on ? w - radius : radius;
        thumb.setColor(on ? Ui.ON_ACCENT : Ui.TEXT_DIM);
        canvas.drawCircle(cx, h / 2f, thumbRadius, thumb);
    }
}
