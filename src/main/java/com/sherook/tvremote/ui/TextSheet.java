package com.sherook.tvremote.ui;

import android.app.Activity;
import android.app.Dialog;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.sherook.tvremote.R;
import com.sherook.tvremote.app.CrashLog;

/**
 * The "Type to the TV" sheet.
 *
 * <p>It mirrors the phone's field onto the TV's focused text field: every change is sent as a whole
 * field, debounced, so deleting works as well as adding. Nothing is sent while the TV has no text
 * field, and anything typed is kept so it can be sent when a field appears.
 */
final class TextSheet {
    interface Host {
        /** Sends the whole field to the TV; false when there is nothing to send it over. */
        boolean sendText(String text);

        /** Sends one typed piece to the TV's field, as the character is typed. */
        boolean typeText(String text);

        /** Commits the field on the TV, the way Enter does. */
        boolean sendEnter();

        void onClosed();
    }

    private static final long DEBOUNCE_MS = 150;

    private final Activity activity;
    private final Host host;
    private final Dialog dialog;
    private final EditText field;
    private final TextView status;
    private final View statusDot;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pending;
    private String lastSent = "";
    /** Every character goes out as it is typed; only a busy socket may merge them. */
    private final com.sherook.tvremote.app.TypeQueue queue =
            new com.sherook.tvremote.app.TypeQueue();
    private boolean fieldReady;
    private String label;
    /** True while the sheet is copying the TV's text into its own field, so it sends nothing. */
    private boolean adopting;
    /** The text the TV reported, so a repeated report changes nothing. */
    private String tvText = "";
    /** True once he has typed in this sheet: from then on his text wins over the TV's reports. */
    private boolean typedSinceOpen;

    TextSheet(Activity activity, Host host, boolean fieldReady, String label, String value) {
        this.activity = activity;
        this.host = host;
        this.fieldReady = fieldReady;
        this.label = label;
        this.tvText = value == null ? "" : value;

        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackgroundColor(Ui.SURFACE);
        int pad = Ui.dp(activity, 20);
        sheet.setPadding(pad, Ui.dp(activity, 14), pad, pad);

        // handle + title row
        View handle = new View(activity);
        handle.setBackground(Ui.rounded(Ui.BORDER, 2, activity));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(
                Ui.dp(activity, 36), Ui.dp(activity, 4));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin = Ui.dp(activity, 14);
        sheet.addView(handle, handleParams);

        FrameLayout titleRow = new FrameLayout(activity);
        TextView title = new TextView(activity);
        title.setText("Type to the TV");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        Ui.applyFontBold(title);
        titleRow.addView(title, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.CENTER_VERTICAL));

        ImageButton close = Ui.iconButton(activity, R.drawable.ic_close, 40, 0, Ui.TEXT_DIM);
        close.setContentDescription("Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        titleRow.addView(close, new FrameLayout.LayoutParams(
                Ui.dp(activity, 40), Ui.dp(activity, 40), Gravity.END | Gravity.CENTER_VERTICAL));
        sheet.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 40)));

        // field state line
        LinearLayout stateRow = new LinearLayout(activity);
        stateRow.setOrientation(LinearLayout.HORIZONTAL);
        stateRow.setGravity(Gravity.CENTER_VERTICAL);
        stateRow.setPadding(0, Ui.dp(activity, 10), 0, Ui.dp(activity, 10));

        statusDot = new View(activity);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                Ui.dp(activity, 8), Ui.dp(activity, 8));
        dotParams.rightMargin = Ui.dp(activity, 8);
        stateRow.addView(statusDot, dotParams);

        status = new TextView(activity);
        status.setTextColor(Ui.TEXT_DIM);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        Ui.applyFont(status);
        stateRow.addView(status);
        sheet.addView(stateRow);

        // the field
        field = new EditText(activity);
        field.setHint("Type here");
        field.setHintTextColor(Ui.TEXT_DIM);
        field.setTextColor(Ui.TEXT);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        field.setBackground(Ui.outlined(Ui.SURFACE_RAISED, Ui.BORDER, 14, activity));
        field.setPadding(Ui.dp(activity, 14), Ui.dp(activity, 12), Ui.dp(activity, 14),
                Ui.dp(activity, 12));
        field.setSingleLine(true);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        Ui.applyFont(field);
        sheet.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // send
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 52));
        actionsParams.topMargin = Ui.dp(activity, 14);
        actions.setLayoutParams(actionsParams);

        TextView send = new TextView(activity);
        send.setText("Send to the TV");
        send.setGravity(Gravity.CENTER);
        send.setTextColor(Ui.ON_ACCENT);
        send.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        Ui.applyFontBold(send);
        send.setBackground(Ui.rounded(Ui.ACCENT, 22, activity));
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(0,
                Ui.dp(activity, 44), 1f);
        sendParams.leftMargin = Ui.dp(activity, 12);
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                flush();
                dismiss();
            }
        });
        actions.addView(send, sendParams);
        sheet.addView(actions);

        dialog.setContentView(sheet);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setGravity(Gravity.BOTTOM);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }

        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (adopting) {
                    return;
                }
                onTyped(s.toString());
            }
        });

        adoptTvText(tvText);
        updateState(fieldReady, label, tvText);
    }

    /**
     * Puts the TV's own field text in the box, so he sees what is already on the set.
     *
     * <p>While he is typing here the TV's echo is behind him, so his text wins; once the field loses
     * focus, the TV's version is adopted again.
     */
    void adoptTvText(String value) {
        String incoming = value == null ? "" : value;
        tvText = incoming;
        String current = field.getText().toString();
        if (incoming.equals(current)) {
            lastSent = incoming;
            return;
        }
        if (typedSinceOpen) {
            if (incoming.equals(lastSent)) {
                // The TV echoing what we just sent: nothing to do.
                return;
            }
            if (!current.equals(lastSent)) {
                // He has typed past what we sent; his text wins until the TV changes it under him.
                return;
            }
        }
        adopting = true;
        field.setText(incoming);
        field.setSelection(incoming.length());
        adopting = false;
        lastSent = incoming;
        queue.reset();
    }

    void show() {
        dialog.show();
        field.requestFocus();
    }

    boolean isShowing() {
        return dialog.isShowing();
    }

    void dismiss() {
        cancelPending();
        dialog.dismiss();
        host.onClosed();
    }

    /** The TV showed or dropped its text field. */
    void updateState(boolean ready, String label, String value) {
        boolean wasReady = fieldReady;
        fieldReady = ready;
        this.label = label;
        if (value != null) {
            adoptTvText(value);
        }
        if (status != null) {
            if (ready) {
                status.setText(label == null || label.length() == 0
                        ? "Text field on the TV is ready"
                        : "Ready: " + label);
                statusDot.setBackground(Ui.circle(0xFF2FD35B));
            } else {
                status.setText("No text field on the TV yet - open a search box there");
                statusDot.setBackground(Ui.circle(0xFFA726));
            }
        }
        if (field != null) {
            field.setEnabled(true);
        }
        // A field that came back gets whatever was typed while it was gone.
        if (ready && !wasReady) {
            String text = field.getText().toString();
            if (!text.equals(lastSent)) {
                lastSent = text;
                host.sendText(text);
            }
        }
    }

    /**
     * Sends what is in the box, as a replacement of the whole TV field.
     *
     * <p>The protocol's edit replaces the range it names, so the honest message is "the field now
     * reads this": start 0, end the length the TV last reported, value the box's text. Sending a
     * fragment at the end of the field made the TV append the whole value on every keystroke.
     */
    private void onTyped(String text) {
        if (!fieldReady) {
            // Nothing on the TV to type into: keep the text here and say why.
            lastSent = "";
            return;
        }
        if (text.equals(lastSent)) {
            return;
        }
        typedSinceOpen = true;
        lastSent = text;
        queue.reset();
        host.sendText(text);
    }

    /**
     * The commit button: everything still owed goes out, then Enter, so the TV accepts the text.
     */
    private void flush() {
        cancelPending();
        if (!fieldReady) {
            status.setText("Open a text field on the TV first, then type here");
            return;
        }
        queue.reset();
        String text = field.getText().toString();
        if (!text.equals(lastSent)) {
            host.sendText(text);
            lastSent = text;
        }
        if (!host.sendEnter()) {
            status.setText("The TV did not take the text: no connection");
        }
    }

    private void cancelPending() {
        if (pending != null) {
            handler.removeCallbacks(pending);
            pending = null;
        }
    }
}
