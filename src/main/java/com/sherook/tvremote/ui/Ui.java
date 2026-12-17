package com.sherook.tvremote.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.sherook.tvremote.app.Appearance;

/**
 * Shared drawing helpers. Every colour comes from the current {@link Theme}, so switching a theme
 * changes icons, accents, borders, button fills and the volume liquid together.
 */
final class Ui {
    static int BACKGROUND = 0xFF0A0A0A;
    static int SURFACE = 0xFF1E1E1E;
    static int SURFACE_RAISED = 0xFF262626;
    static int BORDER = 0xFF333333;
    static int ACCENT = 0xFFFFC400;
    static int ON_ACCENT = 0xFF141005;
    static int TEXT = 0xFFCCCCCC;
    static int TEXT_DIM = 0xFF9A9A9A;
    static int OK_TEXT = 0xFF141005;
    static Theme theme = Theme.DARK;

    private static Typeface typeface;
    private static String typefaceName;

    private Ui() {
    }

    /** Call from every activity before building views. */
    static void refresh(Context context) {
        Appearance.load(context);
        theme = Appearance.theme();
        BACKGROUND = theme.background;
        SURFACE = theme.surface;
        SURFACE_RAISED = theme.surfaceRaised;
        BORDER = theme.border;
        ACCENT = Theme.accentFor(Appearance.accent(), theme);
        ON_ACCENT = Theme.onColorFor(ACCENT);
        TEXT = theme.text;
        TEXT_DIM = theme.textDim;
        OK_TEXT = Theme.onColorFor(ACCENT);
        String asset = Appearance.fontAsset();
        if (asset == null) {
            typeface = Typeface.DEFAULT;
            typefaceName = null;
        } else if (!asset.equals(typefaceName)) {
            try {
                typeface = Typeface.createFromAsset(context.getAssets(), asset);
                typefaceName = asset;
            } catch (RuntimeException e) {
                typeface = Typeface.DEFAULT;
                typefaceName = null;
            }
        }
    }

    static Typeface font() {
        return typeface == null ? Typeface.DEFAULT : typeface;
    }

    static Typeface fontBold() {
        return Typeface.create(font(), Typeface.BOLD);
    }

    /** Applies the chosen font to a label, keeping any size the caller set. */
    static void applyFont(TextView view) {
        view.setTypeface(font());
    }

    static void applyFontBold(TextView view) {
        view.setTypeface(fontBold());
    }

    /**
     * Applies the surface padding, then adds the system-bar insets on top of it.
     *
     * <p>{@code setFitsSystemWindows(true)} must not be used for this: it REPLACES a view's padding
     * with the insets, so on an edge-to-edge screen with no horizontal insets the side padding
     * silently becomes zero and every row sits flush against the screen edge.
     */
    static void applySurfacePadding(final View root, final int topDp, final int bottomDp) {
        applyPadding(root, com.sherook.tvremote.app.LayoutSpec.SIDE_PADDING_DP, topDp, bottomDp);
    }

    /** The same thing with a chosen side inset, for the screens that are not the remote. */
    static void applyPadding(final View root, final int sideDp, final int topDp, final int bottomDp) {
        final Context context = root.getContext();
        final int side = dp(context, sideDp);
        final int top = dp(context, topDp);
        final int bottom = dp(context, bottomDp);
        root.setPadding(side, top, side, bottom);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View view,
                    android.view.WindowInsets insets) {
                view.setPadding(side + insets.getSystemWindowInsetLeft(),
                        top + insets.getSystemWindowInsetTop(),
                        side + insets.getSystemWindowInsetRight(),
                        bottom + insets.getSystemWindowInsetBottom());
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    static int dp(Context context, float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }

    static GradientDrawable circle(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        return drawable;
    }

    static GradientDrawable outlinedCircle(int fill, int stroke, Context context) {
        GradientDrawable drawable = circle(fill);
        drawable.setStroke(dp(context, 1.5f), stroke);
        return drawable;
    }

    static GradientDrawable rounded(int color, float radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    static GradientDrawable outlined(int fillColor, int strokeColor, float radiusDp, Context context) {
        GradientDrawable drawable = rounded(fillColor, radiusDp, context);
        drawable.setStroke(dp(context, 1.5f), strokeColor);
        return drawable;
    }

    /** Deeper on the accent, plain border colour on the dark buttons. */
    static int strokeFor(int fill) {
        if (fill == ACCENT) {
            return darken(ACCENT, 0x38);
        }
        return BORDER;
    }

    /** A pressed state that is visibly brighter, so a tap is acknowledged. */
    static StateListDrawable buttonBackground(int fill, Context context) {
        StateListDrawable states = new StateListDrawable();
        int pressed = fill == ACCENT
                ? lighten(ACCENT, 0x20)
                : (theme.light ? Theme.darken(fill, 12) : Theme.lighten(fill, 12));
        states.addState(new int[] {android.R.attr.state_pressed, android.R.attr.state_enabled},
                outlinedCircle(pressed, strokeFor(fill), context));
        states.addState(new int[] {android.R.attr.state_enabled},
                outlinedCircle(fill, strokeFor(fill), context));
        states.addState(new int[0], outlinedCircle(fill, strokeFor(fill), context));
        return states;
    }

    /**
     * A button that has no fill of its own: it shows the surface it sits on, and only lights up
     * while pressed. Used for the arrows on the D-pad disc so they read as part of one control.
     */
    static StateListDrawable onSurfaceBackground(Context context) {
        StateListDrawable states = new StateListDrawable();
        int pressed = theme.light ? Theme.darken(SURFACE, 12) : Theme.lighten(SURFACE, 12);
        states.addState(new int[] {android.R.attr.state_pressed, android.R.attr.state_enabled},
                circle(pressed));
        states.addState(new int[0], circle(0x00000000));
        return states;
    }

    static int lighten(int color, int amount) {
        int r = Math.min(255, ((color >> 16) & 0xFF) + amount);
        int g = Math.min(255, ((color >> 8) & 0xFF) + amount);
        int b = Math.min(255, (color & 0xFF) + amount);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    static int darken(int color, int amount) {
        int r = Math.max(0, ((color >> 16) & 0xFF) - amount);
        int g = Math.max(0, ((color >> 8) & 0xFF) - amount);
        int b = Math.max(0, (color & 0xFF) - amount);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    static ImageButton iconButton(Context context, int res, int sizeDp, int background, int tint) {
        return iconButton(context, res, sizeDp, background, tint, 0.73f);
    }

    /** fill is the fraction of the button's smaller side that the icon occupies. */
    static ImageButton iconButton(Context context, int res, int sizeDp, int background, int tint,
            float fill) {
        ImageButton button = new ImageButton(context);
        button.setImageResource(res);
        button.setBackground(background == 0 ? null : buttonBackground(background, context));
        button.setColorFilter(tint);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        float inset = sizeDp * (1f - fill) / 2f;
        button.setPadding(dp(context, inset), dp(context, inset), dp(context, inset), dp(context, inset));
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);
        return button;
    }

    /** An icon button that sits directly on the surface: no fill, only a pressed highlight. */
    static ImageButton iconButtonOnSurface(Context context, int res, int sizeDp, int tint,
            float fill) {
        ImageButton button = iconButton(context, res, sizeDp, 0, tint, fill);
        button.setBackground(onSurfaceBackground(context));
        return button;
    }

    static void size(View view, int widthDp, int heightDp, Context context) {
        view.getLayoutParams().width = dp(context, widthDp);
        view.getLayoutParams().height = dp(context, heightDp);
    }

    static int color(int value) {
        return Color.rgb((value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF);
    }
}
