package com.sherook.tvremote.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.sherook.tvremote.R;
import com.sherook.tvremote.app.Appearance;
import com.sherook.tvremote.app.TvStore;
import com.sherook.tvremote.app.WakeOnLan;
import com.sherook.tvremote.app.LayoutSpec;
import com.sherook.tvremote.app.SettingsSnapshot;
import com.sherook.tvremote.app.TextFit;

/**
 * The settings screen.
 *
 * <p>Everything is grouped into cards under one-line headers, and every change redraws this screen
 * in place: no activity is torn down, so nothing here can lose the remote behind it.
 */
public class SettingsActivity extends Activity {
    private static final int ROW_DP = 54;
    private TvStore store;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.refresh(this);
        store = new TvStore(this);
        setContentView(build());
    }

    // ------------------------------------------------------------------ layout

    private View build() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Ui.BACKGROUND);
        Ui.applyPadding(page, 0, 0, 0);
        page.addView(topBar());

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BACKGROUND);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.dp(this, LayoutSpec.CONTENT_PADDING_DP);
        content.setPadding(side, 0, side, Ui.dp(this, 28));

        content.addView(sectionHeader("Appearance"));
        content.addView(appearanceCard());

        content.addView(sectionHeader("Keyboard and voice"));
        content.addView(keyboardCard());

        content.addView(sectionHeader("Power on"));
        content.addView(powerCard());

        content.addView(sectionHeader("Show on the remote"));
        content.addView(visibilityCard());

        content.addView(sectionHeader("TV"));
        content.addView(tvCard());

        content.addView(footer());

        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return page;
    }

    private View topBar() {
        FrameLayout bar = new FrameLayout(this);
        int side = Ui.dp(this, LayoutSpec.CONTENT_PADDING_DP);
        bar.setPadding(side, Ui.dp(this, 8), side, Ui.dp(this, 6));
        bar.setBackgroundColor(Ui.BACKGROUND);

        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, 44, Ui.SURFACE, Ui.TEXT);
        back.setContentDescription("Back to the remote");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(back, new FrameLayout.LayoutParams(
                Ui.dp(this, 44), Ui.dp(this, 44), Gravity.START | Gravity.CENTER_VERTICAL));

        TextView title = new TextView(this);
        title.setText("Settings");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        Ui.applyFontBold(title);
        bar.addView(title, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        return bar;
    }

    private TextView sectionHeader(String text) {
        TextView header = new TextView(this);
        header.setText(text.toUpperCase(java.util.Locale.US));
        header.setTextColor(Ui.TEXT_DIM);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        header.setLetterSpacing(0.14f);
        Ui.applyFontBold(header);
        header.setPadding(Ui.dp(this, 6), Ui.dp(this, 16), 0, Ui.dp(this, 8));
        return header;
    }

    /**
     * The touch page's speed: a multiplier on the finger's movement, 0.5x to 10x.
     *
     * <p>The old touch page threw movement away between steps, so slow drags did nothing and every
     * drag felt slow. This is the control for it, and it shows the number it is using.
     */
    private View pointerSpeedRow() {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 6));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Touch page speed");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        Ui.applyFont(title);
        titleRow.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView value = new TextView(this);
        value.setText(String.format(java.util.Locale.US, "%.1fx",
                com.sherook.tvremote.app.Appearance.pointerSensitivity()));
        value.setTextColor(Ui.ACCENT);
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        titleRow.addView(value);
        holder.addView(titleRow);

        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        // 0.5x to 10x in half steps: 19 positions.
        bar.setMax(19);
        bar.setProgress(Math.round((com.sherook.tvremote.app.Appearance.pointerSensitivity()
                - com.sherook.tvremote.app.PointerSpeed.MIN) * 2f));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress,
                    boolean fromUser) {
                float speed = com.sherook.tvremote.app.PointerSpeed.MIN + progress / 2f;
                value.setText(String.format(java.util.Locale.US, "%.1fx", speed));
                if (fromUser) {
                    com.sherook.tvremote.app.Appearance.setPointerSensitivity(
                            SettingsActivity.this, speed);
                }
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
            }
        });
        holder.addView(bar);
        return holder;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.outlined(Ui.SURFACE, Ui.BORDER, 18, this));
        card.setClipToOutline(true);
        return card;
    }

    private View row(String label, View control) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 16), 0);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, ROW_DP)));

        TextView text = new TextView(this);
        text.setText(label);
        text.setTextColor(Ui.TEXT);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setSingleLine(true);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        Ui.applyFont(text);
        row.addView(text, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (control != null) {
            row.addView(control);
        }
        return row;
    }

    private View divider() {
        View line = new View(this);
        line.setBackgroundColor(Ui.BORDER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1)));
        params.leftMargin = Ui.dp(this, 18);
        line.setLayoutParams(params);
        return line;
    }

    // ------------------------------------------------------------------ appearance

    private View appearanceCard() {
        LinearLayout card = card();

        card.addView(row("Theme", themeControl()));
        card.addView(divider());
        card.addView(row("Accent", accentControl()));
        card.addView(divider());
        card.addView(row("Font", fontNameLabel()));
        card.addView(fontGrid());
        card.addView(divider());

        card.addView(row("Buttons", columnsControl()));
        card.addView(divider());
        card.addView(row("Button size", sizeControl()));
        return card;
    }

    private View themeControl() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        for (final Theme theme : Theme.ALL) {
            boolean selected = Appearance.theme().id.equals(theme.id);

            TextView chip = new TextView(this);
            chip.setText(theme.label);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setTextColor(selected ? Ui.ON_ACCENT : Ui.TEXT);
            chip.setBackground(selected
                    ? Ui.rounded(Ui.ACCENT, 13, this)
                    : Ui.outlined(Ui.SURFACE_RAISED, Ui.BORDER, 13, this));
            Ui.applyFontBold(chip);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    Ui.dp(this, 68), Ui.dp(this, 34));
            params.leftMargin = Ui.dp(this, 8);
            chip.setLayoutParams(params);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Appearance.save(SettingsActivity.this,
                            Appearance.snapshot().with(theme.id, Appearance.font(),
                                    Appearance.columns()));
                    apply();
                }
            });
            wrap.addView(chip);
        }
        return wrap;
    }

    /** The named accents plus a custom colour, all in one row. */
    private View accentControl() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < Theme.ACCENTS.length; i++) {
            final int color = Theme.ACCENTS[i];
            boolean selected = color == Appearance.accent();
            wrap.addView(accentDisc(color, selected, Theme.ACCENT_NAMES[i],
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            Appearance.save(SettingsActivity.this,
                                    Appearance.snapshot().withAccent(color));
                            apply();
                        }
                    }));
        }
        wrap.addView(customAccentDisc(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickCustomAccent();
            }
        }));
        return wrap;
    }

    /**
     * The way into the picker: a plus on a neutral chip, not a colour swatch.
     *
     * <p>A swatch in the current accent just looks like another colour option, and a dark one reads
     * as "black"; a plus says "there is more here".
     */
    private View customAccentDisc(View.OnClickListener listener) {
        FrameLayout holder = new FrameLayout(this);
        LinearLayout.LayoutParams holderParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 32), Ui.dp(this, 32));
        holderParams.leftMargin = Ui.dp(this, 8);
        holder.setLayoutParams(holderParams);

        View disc = new View(this);
        disc.setBackground(Ui.outlinedCircle(Ui.SURFACE_RAISED, Ui.BORDER, this));
        holder.addView(disc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_color_pick);
        icon.setColorFilter(Ui.TEXT);
        holder.addView(icon, new FrameLayout.LayoutParams(
                Ui.dp(this, 18), Ui.dp(this, 18), Gravity.CENTER));

        holder.setContentDescription("Pick any colour");
        holder.setOnClickListener(listener);
        return holder;
    }

    private View accentDisc(final int color, boolean selected, String name,
            View.OnClickListener listener) {
        FrameLayout holder = new FrameLayout(this);
        LinearLayout.LayoutParams holderParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 32), Ui.dp(this, 32));
        holderParams.leftMargin = Ui.dp(this, 8);
        holder.setLayoutParams(holderParams);

        View disc = new View(this);
        disc.setBackground(Ui.outlinedCircle(color, selected ? Ui.TEXT : Ui.BORDER, this));
        holder.addView(disc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (selected) {
            View tick = new View(this);
            tick.setBackground(Ui.circle(Theme.onColorFor(color)));
            holder.addView(tick, new FrameLayout.LayoutParams(
                    Ui.dp(this, 10), Ui.dp(this, 10), Gravity.CENTER));
        }

        holder.setContentDescription(name);
        holder.setOnClickListener(listener);
        return holder;
    }

    /** A modern picker: a live preview, the hex value, and three sliders. */
    private void pickCustomAccent() {
        final int start = Appearance.accent();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 22);
        body.setPadding(pad, pad, pad, Ui.dp(this, 4));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        final View preview = new View(this);
        preview.setBackground(Ui.outlinedCircle(start, Ui.BORDER, this));
        head.addView(preview, new LinearLayout.LayoutParams(
                Ui.dp(this, 64), Ui.dp(this, 64)));

        LinearLayout headText = new LinearLayout(this);
        headText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams headTextParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        headTextParams.leftMargin = Ui.dp(this, 18);
        headText.setLayoutParams(headTextParams);

        TextView caption = new TextView(this);
        caption.setText("Preview");
        caption.setTextColor(Ui.TEXT_DIM);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        caption.setLetterSpacing(0.12f);
        Ui.applyFont(caption);
        headText.addView(caption);

        final TextView hex = new TextView(this);
        hex.setText(String.format("#%06X", 0xFFFFFF & start));
        hex.setTextColor(Ui.TEXT);
        hex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        Ui.applyFontBold(hex);
        headText.addView(hex);

        head.addView(headText);
        body.addView(head);

        final int[] channels = {(start >> 16) & 0xFF, (start >> 8) & 0xFF, start & 0xFF};
        final android.widget.SeekBar[] bars = new android.widget.SeekBar[3];
        final String[] labels = {"R", "G", "B"};

        android.widget.SeekBar.OnSeekBarChangeListener watcher =
                new android.widget.SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(android.widget.SeekBar bar, int progress,
                            boolean fromUser) {
                        for (int i = 0; i < bars.length; i++) {
                            channels[i] = bars[i] == null ? channels[i] : bars[i].getProgress();
                        }
                        int color = 0xFF000000 | (channels[0] << 16) | (channels[1] << 8) | channels[2];
                        preview.setBackground(Ui.outlinedCircle(color, Ui.BORDER,
                                SettingsActivity.this));
                        hex.setText(String.format("#%06X", 0xFFFFFF & color));
                    }

                    @Override
                    public void onStartTrackingTouch(android.widget.SeekBar bar) {
                    }

                    @Override
                    public void onStopTrackingTouch(android.widget.SeekBar bar) {
                    }
                };

        for (int i = 0; i < 3; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = Ui.dp(this, 14);
            row.setLayoutParams(rowParams);

            TextView name = new TextView(this);
            name.setText(labels[i]);
            name.setTextColor(Ui.TEXT_DIM);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            Ui.applyFontBold(name);
            name.setWidth(Ui.dp(this, 18));
            row.addView(name);

            final android.widget.SeekBar bar = new android.widget.SeekBar(this);
            bar.setMax(255);
            bar.setProgress(channels[i]);
            bar.setOnSeekBarChangeListener(watcher);
            android.content.res.ColorStateList tint =
                    android.content.res.ColorStateList.valueOf(Ui.ACCENT);
            bar.setProgressTintList(tint);
            bar.setThumbTintList(tint);
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            barParams.leftMargin = Ui.dp(this, 8);
            barParams.rightMargin = Ui.dp(this, 8);
            bar.setLayoutParams(barParams);
            bars[i] = bar;
            row.addView(bar);

            final TextView value = new TextView(this);
            value.setText(String.valueOf(channels[i]));
            value.setTextColor(Ui.TEXT);
            value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            value.setGravity(Gravity.END);
            Ui.applyFont(value);
            value.setWidth(Ui.dp(this, 30));
            row.addView(value);
            final int index = i;
            bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(android.widget.SeekBar b, int progress, boolean fromUser) {
                    channels[index] = progress;
                    value.setText(String.valueOf(progress));
                    int color = 0xFF000000 | (channels[0] << 16) | (channels[1] << 8) | channels[2];
                    preview.setBackground(Ui.outlinedCircle(color, Ui.BORDER, SettingsActivity.this));
                    hex.setText(String.format("#%06X", 0xFFFFFF & color));
                }

                @Override
                public void onStartTrackingTouch(android.widget.SeekBar b) {
                }

                @Override
                public void onStopTrackingTouch(android.widget.SeekBar b) {
                }
            });

            body.addView(row);
        }

        new android.app.AlertDialog.Builder(this)
                .setTitle("Pick a colour")
                .setView(body)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Use this colour",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                int color = 0xFF000000 | (channels[0] << 16)
                                        | (channels[1] << 8) | channels[2];
                                Appearance.save(SettingsActivity.this,
                                        Appearance.snapshot().withAccent(color));
                                apply();
                            }
                        })
                .show();
    }

    private View fontNameLabel() {
        TextView name = new TextView(this);
        name.setText(Appearance.font());
        name.setTextColor(Ui.TEXT_DIM);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        Ui.applyFont(name);
        return name;
    }

    private View fontGrid() {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 16));

        for (int start = 0; start < Appearance.FONTS.length; start += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if (start > 0) {
                row.setPadding(0, Ui.dp(this, 8), 0, 0);
            }
            for (int i = start; i < Math.min(start + 2, Appearance.FONTS.length); i++) {
                row.addView(fontChip(i));
            }
            grid.addView(row);
        }
        return grid;
    }

    private View fontChip(int index) {
        final String font = Appearance.FONTS[index];
        boolean selected = font.equals(Appearance.font());

        Typeface face;
        try {
            face = Typeface.createFromAsset(getAssets(), Appearance.FONT_FILES[index]);
        } catch (RuntimeException e) {
            face = Typeface.DEFAULT;
        }

        // The label fits itself to whatever width the chip is given, at layout time.
        TextView chip = new FitTextView(this, 13f, 8.5f);
        chip.setText(font);
        chip.setGravity(Gravity.CENTER);
        chip.setTypeface(face);
        chip.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        chip.setTextColor(selected ? Ui.ON_ACCENT : Ui.TEXT);
        chip.setBackground(selected
                ? Ui.rounded(Ui.ACCENT, 13, this)
                : Ui.outlined(Ui.SURFACE_RAISED, Ui.BORDER, 13, this));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, Ui.dp(this, 46), 1f);
        params.leftMargin = Ui.dp(this, 4);
        params.rightMargin = Ui.dp(this, 4);
        chip.setLayoutParams(params);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Appearance.save(SettingsActivity.this,
                        Appearance.snapshot().with(Appearance.theme().id, font,
                                Appearance.columns()));
                apply();
            }
        });
        return chip;
    }

    /** Small, medium or large: one segmented row, the same shape as the column control. */
    private View sizeControl() {
        LinearLayout segment = new LinearLayout(this);
        segment.setOrientation(LinearLayout.HORIZONTAL);
        segment.setGravity(Gravity.CENTER_VERTICAL);
        segment.setBackground(Ui.outlined(Ui.SURFACE_RAISED, Ui.BORDER, 13, this));
        int inset = Ui.dp(this, 3);
        segment.setPadding(inset, inset, inset, inset);

        String[] sizes = {SettingsSnapshot.SIZE_SMALL, SettingsSnapshot.SIZE_MEDIUM,
                SettingsSnapshot.SIZE_LARGE};
        String[] labels = {"S", "M", "L"};
        for (int i = 0; i < sizes.length; i++) {
            final String size = sizes[i];
            boolean selected = size.equals(Appearance.buttonSize());
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setTextColor(selected ? Ui.ON_ACCENT : Ui.TEXT_DIM);
            if (selected) {
                chip.setBackground(Ui.rounded(Ui.ACCENT, 10, this));
            }
            Ui.applyFontBold(chip);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    Ui.dp(this, 34), Ui.dp(this, 30));
            params.leftMargin = Ui.dp(this, 2);
            params.rightMargin = Ui.dp(this, 2);
            chip.setLayoutParams(params);
            chip.setContentDescription(size);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Appearance.save(SettingsActivity.this, Appearance.snapshot().withSize(size));
                    apply();
                }
            });
            segment.addView(chip);
        }
        return segment;
    }

    private View columnsControl() {
        LinearLayout segment = new LinearLayout(this);
        segment.setOrientation(LinearLayout.HORIZONTAL);
        segment.setGravity(Gravity.CENTER_VERTICAL);
        segment.setBackground(Ui.outlined(Ui.SURFACE_RAISED, Ui.BORDER, 13, this));
        int inset = Ui.dp(this, 3);
        segment.setPadding(inset, inset, inset, inset);

        for (final int columns : Appearance.COLUMN_CHOICES) {
            boolean selected = columns == Appearance.columns();
            TextView chip = new TextView(this);
            chip.setText(String.valueOf(columns));
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setTextColor(selected ? Ui.ON_ACCENT : Ui.TEXT_DIM);
            if (selected) {
                chip.setBackground(Ui.rounded(Ui.ACCENT, 10, this));
            }
            Ui.applyFontBold(chip);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    Ui.dp(this, 34), Ui.dp(this, 30));
            params.leftMargin = Ui.dp(this, 2);
            params.rightMargin = Ui.dp(this, 2);
            chip.setLayoutParams(params);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Appearance.save(SettingsActivity.this,
                            Appearance.snapshot().with(Appearance.theme().id, Appearance.font(),
                                    columns));
                    apply();
                }
            });
            segment.addView(chip);
        }
        return segment;
    }

    // ------------------------------------------------------------------ keyboard and voice

    private View keyboardCard() {
        LinearLayout card = card();

        card.addView(switchRow("Type on the TV", Appearance.typeOnTv(),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Appearance.save(SettingsActivity.this,
                                Appearance.snapshot().withTypeOnTv(!Appearance.typeOnTv()));
                        apply();
                    }
                }));
        card.addView(divider());

        card.addView(pointerSpeedRow());
        card.addView(divider());

        card.addView(switchRow("Open the keyboard automatically",
                Appearance.keyboardOpensAutomatically(), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Appearance.save(SettingsActivity.this, Appearance.snapshot()
                                .withKeyboardAuto(!Appearance.keyboardOpensAutomatically()));
                        apply();
                    }
                }));
        card.addView(divider());

        card.addView(switchRow("Voice sends automatically",
                Appearance.voiceSendsAutomatically(), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Appearance.save(SettingsActivity.this,
                                Appearance.snapshot().withVoiceAuto(!Appearance.voiceSendsAutomatically()));
                        apply();
                    }
                }));
        card.addView(divider());

        card.addView(valueRow("Voice language", "Phone language", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle("Voice language")
                        .setMessage("Dictation uses the phone's speech recognition, so it follows "
                                + "the phone's language. Change it in the phone's voice input "
                                + "settings.")
                        .setNegativeButton("Close", null)
                        .setPositiveButton("Phone settings",
                                new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface dialog,
                                            int which) {
                                        try {
                                            startActivity(new android.content.Intent(
                                                    android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS));
                                        } catch (RuntimeException e) {
                                            // some phones do not expose that screen
                                        }
                                    }
                                })
                        .show();
            }
        }));
        return card;
    }

    private View switchRow(String label, boolean on, View.OnClickListener listener) {
        SwitchView control = new SwitchView(this, on);
        View row = row(label, control);
        row.setOnClickListener(listener);
        return row;
    }

    private View valueRow(String label, String value, View.OnClickListener listener) {
        LinearLayout end = new LinearLayout(this);
        end.setOrientation(LinearLayout.HORIZONTAL);
        end.setGravity(Gravity.CENTER_VERTICAL);
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextColor(Ui.TEXT_DIM);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        text.setSingleLine(true);
        Ui.applyFont(text);
        end.addView(text);
        end.addView(chevron());
        View row = row(label, end);
        row.setOnClickListener(listener);
        return row;
    }

    // ------------------------------------------------------------------ power on

    private View powerCard() {
        LinearLayout card = card();

        card.addView(switchRow("Wake on LAN", Appearance.wakeOnLan(),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Appearance.save(SettingsActivity.this,
                                Appearance.snapshot().withWakeOnLan(!Appearance.wakeOnLan()));
                        apply();
                    }
                }));
        card.addView(divider());

        TvStore.Device last = store.lastDevice();
        // Only a real MAC is ever shown here. A value that is not one is not a MAC, and a device
        // name must never be labelled as an address.
        String mac = last == null || last.mac.length() == 0 ? "Not set" : last.mac;
        card.addView(valueRow("TV MAC address", mac, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editMac();
            }
        }));
        if (last != null && !last.identityKnown()) {
            TextView note = new TextView(this);
            note.setText("This TV was paired before the app stored its certificate, so the app knows "
                    + "its address but not which set it is. Pair it once more to record that.");
            note.setTextColor(Ui.TEXT_DIM);
            note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            note.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
            card.addView(note);
        }
        card.addView(divider());
        card.addView(wakeTestRow(last));
        card.addView(divider());

        card.addView(switchRow("Wake when the app opens", Appearance.wakeOnLaunch(),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Appearance.save(SettingsActivity.this,
                                Appearance.snapshot().withWakeOnLaunch(!Appearance.wakeOnLaunch()));
                        apply();
                    }
                }));
        return card;
    }

    /**
     * What a wake attempt will actually do, and what the last one did.
     *
     * <p>Wake on LAN has too many silent failure modes to leave as a guess: this says which MAC is
     * used and where it came from, where the packet goes, and when the last one was sent.
     */
    private View wakeTestRow(TvStore.Device last) {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 12));

        TextView title = new TextView(this);
        title.setText("Wake test");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        holder.addView(title);

        String mac = last == null || last.mac.length() == 0 ? "none" : last.mac;
        String source = last == null || last.macSource.length() == 0
                ? "" : " (" + sourceLabel(last.macSource) + ")";
        holder.addView(note("MAC: " + mac + source));
        holder.addView(note("Sends to: the subnet broadcast and 255.255.255.255, ports 9 and 7"));

        String lastAttempt = getSharedPreferences("tvremote", MODE_PRIVATE)
                .getString("last_wake", null);
        holder.addView(note(lastAttempt == null
                ? "Last attempt: none yet"
                : "Last attempt: " + lastAttempt));
        String reach = getSharedPreferences("tvremote", MODE_PRIVATE)
                .getString("last_reachability", null);
        if (reach != null) {
            holder.addView(note("Network check: " + reach));
        }

        if (last == null || last.mac.length() == 0) {
            holder.addView(note("No MAC to send to, so a wake cannot work yet. The app reads it "
                    + "from the network while the TV is on; you can also type it above."));
        } else {
            holder.addView(note("If a packet goes out and the TV stays off, its wake-on-LAN "
                    + "setting is off, or the network drops broadcasts between Wi-Fi clients. "
                    + "The app cannot control either."));
        }
        return holder;
    }

    private String sourceLabel(String source) {
        if ("network".equals(source)) {
            return "read from the network";
        }
        if ("typed".equals(source)) {
            return "typed here";
        }
        if ("certificate".equals(source)) {
            return "from the TV's certificate";
        }
        return "source unknown";
    }

    private TextView note(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(Ui.TEXT_DIM);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setPadding(0, Ui.dp(this, 4), 0, 0);
        return view;
    }

    /** The MAC is normally saved at pairing; this is the way to fix it when it is not. */
    private void editMac() {
        final TvStore.Device last = store.lastDevice();
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("A4:2B:8C:1D:9F:03");
        input.setSingleLine(true);
        if (last != null && last.mac.length() > 0) {
            input.setText(last.mac);
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("TV MAC address")
                .setMessage("On the TV: Settings > System > About > Status, or the router's list "
                        + "of connected devices.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String typed = input.getText().toString().trim();
                        byte[] parsed = WakeOnLan.parseMac(typed);
                        if (parsed == null) {
                            toast("That is not a MAC address");
                            return;
                        }
                        if (last == null) {
                            toast("Pair a TV first");
                            return;
                        }
                        store.remember(last.withMac(WakeOnLan.formatMac(parsed), "typed"));
                        apply();
                    }
                })
                .show();
    }

    private void toast(String message) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ visibility

    private View visibilityCard() {
        LinearLayout card = card();
        String[] labels = {"Media row", "Page dots", "Channel pill", "Volume pill"};
        boolean[] values = {Appearance.showMediaRow(), Appearance.showPageDots(),
                Appearance.showChannelPill(), Appearance.showVolumePill()};
        for (int i = 0; i < labels.length; i++) {
            card.addView(toggleRow(labels[i], values[i], i));
            if (i < labels.length - 1) {
                card.addView(divider());
            }
        }
        return card;
    }

    private View toggleRow(String label, boolean on, final int index) {
        final SwitchView control = new SwitchView(this, on);
        View row = row(label, control);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean media = Appearance.showMediaRow();
                boolean dots = Appearance.showPageDots();
                boolean channel = Appearance.showChannelPill();
                boolean volume = Appearance.showVolumePill();
                switch (index) {
                    case 0:
                        media = !media;
                        break;
                    case 1:
                        dots = !dots;
                        break;
                    case 2:
                        channel = !channel;
                        break;
                    default:
                        volume = !volume;
                        break;
                }
                Appearance.save(SettingsActivity.this,
                        Appearance.snapshot().withVisibility(media, dots, channel, volume));
                control.setOn(true);
                apply();
            }
        });
        return row;
    }

    // ------------------------------------------------------------------ tv

    private View tvCard() {
        LinearLayout card = card();
        card.addView(actionRow("Pair a TV", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, PairActivity.class));
            }
        }));
        card.addView(divider());
        card.addView(actionRow("Diagnostics", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, DiagnosticsActivity.class));
            }
        }));
        return card;
    }

    private View actionRow(String label, View.OnClickListener listener) {
        View row = row(label, chevron());
        row.setOnClickListener(listener);
        return row;
    }

    private View chevron() {
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setColorFilter(Ui.TEXT_DIM);
        arrow.setLayoutParams(new LinearLayout.LayoutParams(
                Ui.dp(this, 18), Ui.dp(this, 18)));
        return arrow;
    }

    private View footer() {
        TextView footer = new TextView(this);
        footer.setText("TV Remote " + versionName());
        footer.setTextColor(Ui.TEXT_DIM);
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, Ui.dp(this, 20), 0, 0);
        Ui.applyFont(footer);
        return footer;
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** Redraws this screen after a change, keeping the activity and everything behind it alive. */
    private void apply() {
        Ui.refresh(this);
        store = new TvStore(this);
        setContentView(build());
    }
}
