package com.sherook.tvremote.ui;

import android.content.Context;
import android.graphics.Paint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.TextView;

import com.sherook.tvremote.app.TextFit;

/**
 * A label that shrinks itself to fit the width it is actually given.
 *
 * <p>The width is read from the measure pass, not estimated from the screen size, so a chip that
 * ends up narrower than expected still cannot clip its text.
 */
final class FitTextView extends TextView {
    private final float startSp;
    private final float minSp;

    FitTextView(Context context, float startSp, float minSp) {
        super(context);
        this.startSp = startSp;
        this.minSp = minSp;
        setSingleLine(true);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, startSp);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int available = width - getPaddingLeft() - getPaddingRight();
        if (available > 0 && getText() != null) {
            final Paint paint = getPaint();
            final float density = getResources().getDisplayMetrics().scaledDensity;
            final String text = getText().toString();
            TextFit.Measurer measurer = new TextFit.Measurer() {
                @Override
                public float widthAt(float sizeSp) {
                    paint.setTextSize(sizeSp * density);
                    return paint.measureText(text);
                }
            };
            float size = TextFit.sizeFor(measurer, startSp, minSp, 0.5f, available);
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
            // At the floor it still may not fit: ellipsize rather than run under the chip's edge.
            setEllipsize(TextFit.overflowsAtMinimum(measurer, minSp, available)
                    ? TextUtils.TruncateAt.END : null);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
