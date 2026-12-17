package com.sherook.tvremote.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.sherook.tvremote.R;
import com.sherook.tvremote.app.CrashLog;
import com.sherook.tvremote.app.LayoutSpec;
import com.sherook.tvremote.app.PairingFlow;
import com.sherook.tvremote.app.ScanWindow;
import com.sherook.tvremote.app.TvDiscovery;
import com.sherook.tvremote.app.TvRemoteApp;
import com.sherook.tvremote.app.TvStore;
import com.sherook.tvremote.net.Identity;
import com.sherook.tvremote.net.ServerCertInfo;

import java.util.List;

/**
 * Choosing a TV and pairing with it.
 *
 * <p>Two steps in one screen: the list of TVs found on the network (cards), then the six-character
 * code entry. The manual IP option stays available underneath, as a fallback for networks that filter
 * multicast.
 */
public class PairActivity extends Activity {
    static final String EXTRA_HOST = "host";
    static final String EXTRA_NAME = "name";

    private TvStore store;
    private Identity identity;
    private TvDiscovery discovery;

    private LinearLayout list;
    private TextView status;
    private ProgressBar spinner;
    private View listScreen;
    private View codeScreen;
    private LinearLayout emptyPanel;
    private TextView emptyBody;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ScanWindow scan = new ScanWindow();
    private Runnable scanTick;
    private boolean timedOut;
    private LinearLayout codeBoxes;
    private TextView codeError;
    private View pairButton;

    private final EditText[] digits = new EditText[6];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.refresh(this);
        store = new TvStore(this);
        try {
            identity = store.identity();
        } catch (Exception e) {
            finish();
            return;
        }
        discovery = new TvDiscovery(this);
        setContentView(build());
        flow = ((TvRemoteApp) getApplication()).pairingFlow();
        if (flow != null) {
            flow.setListener(flowListener);
            if (flow.stage() == PairingFlow.Stage.CODE) {
                // The pairing session outlived the previous screen (a rotation, the keyboard, a
                // re-created activity). Keep the code entry he was on instead of starting over.
                showCode();
                if (status != null) {
                    status.setText(flow.message());
                }
                return;
            }
        }
        startDiscovery();
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACKGROUND);
        Ui.applyPadding(root, LayoutSpec.CONTENT_PADDING_DP, 16, 16);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));

        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, 44, Ui.SURFACE, Ui.TEXT);
        back.setContentDescription("Back to the remote");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Leaving on purpose ends the attempt; the TV stops waiting for a code.
                if (flow != null) {
                    flow.cancel();
                }
                finish();
            }
        });
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 44), Ui.dp(this, 44));
        backParams.rightMargin = Ui.dp(this, 12);
        bar.addView(back, backParams);

        TextView title = new TextView(this);
        title.setText("Choose your TV");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton refresh = Ui.iconButton(this, R.drawable.ic_refresh, 40, 0, Ui.ACCENT);
        refresh.setContentDescription("Scan again");
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startDiscovery();
            }
        });
        bar.addView(refresh);
        root.addView(bar);

        status = new TextView(this);
        status.setTextColor(Ui.TEXT_DIM);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        status.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));
        root.addView(status);

        listScreen = buildListScreen();
        root.addView(listScreen, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        codeScreen = buildCodeScreen();
        codeScreen.setVisibility(View.GONE);
        root.addView(codeScreen, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private View buildListScreen() {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);

        spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 28), Ui.dp(this, 28));
        spinnerParams.topMargin = Ui.dp(this, 8);
        spinnerParams.bottomMargin = Ui.dp(this, 8);
        holder.addView(spinner, spinnerParams);

        emptyPanel = buildEmptyPanel();
        holder.addView(emptyPanel);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        holder.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // The typed-address path lives in the "No TVs found" card, so there is exactly one place
        // to reach it and no duplicate link under the list.

        return holder;
    }

    private View buildCodeScreen() {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView heading = new TextView(this);
        heading.setText("Enter the code on your TV");
        heading.setTextColor(Ui.TEXT);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        heading.setTypeface(heading.getTypeface(), Typeface.BOLD);
        heading.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 6));
        holder.addView(heading);

        TextView hint = new TextView(this);
        hint.setText("Six characters, shown on the TV screen.");
        hint.setTextColor(Ui.TEXT_DIM);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setPadding(0, 0, 0, Ui.dp(this, 22));
        holder.addView(hint);

        codeBoxes = new LinearLayout(this);
        codeBoxes.setOrientation(LinearLayout.HORIZONTAL);
        codeBoxes.setGravity(Gravity.CENTER);
        for (int i = 0; i < digits.length; i++) {
            final int index = i;
            EditText box = new EditText(this);
            box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            box.setGravity(Gravity.CENTER);
            box.setTextColor(Ui.ACCENT);
            box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
            box.setBackground(Ui.outlined(Ui.SURFACE, Ui.BORDER, 12, this));
            box.setPadding(0, 0, 0, 0);
            box.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(1)});
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    Ui.dp(this, 44), Ui.dp(this, 56));
            params.leftMargin = Ui.dp(this, 4);
            params.rightMargin = Ui.dp(this, 4);
            box.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (s.length() == 1 && index < digits.length - 1) {
                        digits[index + 1].requestFocus();
                    }
                    updatePairState();
                }
            });
            digits[i] = box;
            codeBoxes.addView(box, params);
        }
        holder.addView(codeBoxes);

        codeError = new TextView(this);
        codeError.setTextColor(Color.rgb(0xFF, 0x8B, 0x80));
        codeError.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        codeError.setGravity(Gravity.CENTER);
        codeError.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6));
        holder.addView(codeError);

        LinearLayout pairHolder = new LinearLayout(this);
        pairHolder.setOrientation(LinearLayout.VERTICAL);
        pairHolder.setBackground(Ui.rounded(Ui.ACCENT, 26, this));
        TextView pairLabel = new TextView(this);
        pairLabel.setText("Pair");
        pairLabel.setTextColor(Ui.ON_ACCENT);
        pairLabel.setTypeface(pairLabel.getTypeface(), Typeface.BOLD);
        pairLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        pairLabel.setGravity(Gravity.CENTER);
        pairHolder.addView(pairLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams pairParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52));
        pairParams.topMargin = Ui.dp(this, 12);
        pairHolder.setLayoutParams(pairParams);
        pairButton = pairHolder;
        pairButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submitCode();
            }
        });
        holder.addView(pairButton);

        TextView cancel = new TextView(this);
        cancel.setText("Cancel");
        cancel.setTextColor(Ui.TEXT_DIM);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, Ui.dp(this, 16), 0, 0);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (flow != null) {
                    // Safe on this thread: the flow closes the socket on its own thread.
                    flow.cancel();
                }
                showList();
            }
        });
        holder.addView(cancel);
        return holder;
    }

    private void updatePairState() {
        boolean complete = currentCode().length() == 6;
        if (pairButton != null) {
            pairButton.setAlpha(complete ? 1f : 0.4f);
            pairButton.setEnabled(complete);
        }
    }

    private String currentCode() {
        StringBuilder builder = new StringBuilder();
        for (EditText box : digits) {
            builder.append(box.getText().toString().trim());
        }
        return builder.toString().toUpperCase();
    }

    // ------------------------------------------------------------ discovery

    private void startDiscovery() {
        scan.start(SystemClock.uptimeMillis());
        timedOut = false;
        hideEmpty();
        if (spinner != null) {
            spinner.setVisibility(View.VISIBLE);
        }
        if (status != null) {
            status.setText("Looking for TVs on this Wi-Fi...");
        }
        try {
            discovery.stop();
        } catch (Throwable ignored) {
            // starting fresh anyway
        }
        try {
            discovery.start(new TvDiscovery.Listener() {
                @Override
                public void onDevicesChanged(List<TvDiscovery.Found> devices) {
                    render(devices);
                }

                @Override
                public void onError(String message) {
                    if (status != null) {
                        status.setText(message);
                    }
                    showNothingFound(message);
                }
            });
        } catch (Throwable t) {
            CrashLog.log("discovery failed: " + t);
            status.setText("Discovery is not available on this phone.");
            showNothingFound("The phone could not start the network scan. You can still reach the TV "
                    + "by its IP address.");
        }
        scheduleScanTimeout();
    }

    /**
     * Ten seconds with nothing found and the screen stops pretending to work.
     *
     * <p>The scan itself keeps running underneath, so a TV that answers late still appears; the
     * panel just gives the user something to do instead of watching a spinner.
     */
    private void scheduleScanTimeout() {
        cancelScanTimeout();
        scanTick = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (scan.expired(SystemClock.uptimeMillis())) {
                    showNothingFound(null);
                }
            }
        };
        handler.postDelayed(scanTick, ScanWindow.TIMEOUT_MS);
    }

    private void cancelScanTimeout() {
        if (scanTick != null) {
            handler.removeCallbacks(scanTick);
            scanTick = null;
        }
    }

    private LinearLayout buildEmptyPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.outlined(Ui.SURFACE, Ui.BORDER, 20, this));
        int pad = Ui.dp(this, 18);
        panel.setPadding(pad, pad, pad, pad);
        panel.setVisibility(View.GONE);

        TextView heading = new TextView(this);
        heading.setText("No TVs found");
        heading.setTextColor(Ui.TEXT);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        heading.setTypeface(heading.getTypeface(), Typeface.BOLD);
        panel.addView(heading);

        emptyBody = new TextView(this);
        emptyBody.setText("The app could not find a TV on this Wi-Fi. Check the TV is on, that the "
                + "phone is on the same Wi-Fi, and that any VPN is off. The scan keeps running in "
                + "the background, or you can go straight to the address.");
        emptyBody.setTextColor(Ui.TEXT_DIM);
        emptyBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        emptyBody.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 16));
        panel.addView(emptyBody);

        panel.addView(pill("Scan again", Ui.ACCENT, Ui.ON_ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startDiscovery();
            }
        }), pillParams(0));

        panel.addView(pill("Enter the TV's IP address", Ui.SURFACE_RAISED, Ui.TEXT,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        askForAddress();
                    }
                }), pillParams(Ui.dp(this, 10)));
        return panel;
    }

    private LinearLayout.LayoutParams pillParams(int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 46));
        params.topMargin = topMargin;
        return params;
    }

    private View pill(String label, int fill, int textColor, View.OnClickListener listener) {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setBackground(fill == Ui.SURFACE_RAISED
                ? Ui.outlined(fill, Ui.BORDER, 23, this)
                : Ui.rounded(fill, 23, this));
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextColor(textColor);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        text.setTypeface(text.getTypeface(), Typeface.BOLD);
        text.setGravity(Gravity.CENTER);
        holder.addView(text, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        holder.setOnClickListener(listener);
        return holder;
    }

    private void showNothingFound(String message) {
        timedOut = true;
        if (spinner != null) {
            spinner.setVisibility(View.GONE);
        }
        if (status != null) {
            status.setText("No TVs found on this Wi-Fi.");
        }
        if (emptyPanel != null) {
            if (message != null && emptyBody != null) {
                emptyBody.setText(message);
            }
            emptyPanel.setVisibility(View.VISIBLE);
        }
    }

    private void hideEmpty() {
        if (emptyPanel != null) {
            emptyPanel.setVisibility(View.GONE);
        }
    }

    private void render(List<TvDiscovery.Found> devices) {
        if (list == null) {
            return;
        }
        list.removeAllViews();
        scan.onDevices(devices.size());
        if (!devices.isEmpty()) {
            cancelScanTimeout();
            hideEmpty();
        }
        spinner.setVisibility(devices.isEmpty() && !timedOut ? View.VISIBLE : View.GONE);
        status.setText(devices.isEmpty()
                ? (timedOut ? "No TVs found on this Wi-Fi."
                        : "Looking for TVs on this Wi-Fi...")
                : "Tap a TV to pair");
        for (final TvDiscovery.Found device : devices) {
            adoptMovedHost(device.name, device.host, null);
            list.addView(card(device));
        }
    }

    private View card(final TvDiscovery.Found device) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.outlined(Ui.SURFACE, Ui.BORDER, 20, this));
        int pad = Ui.dp(this, 16);
        row.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = Ui.dp(this, 10);
        row.setLayoutParams(params);

        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageResource(R.drawable.ic_grid);
        icon.setColorFilter(Ui.ACCENT);
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.leftMargin = Ui.dp(this, 14);
        texts.setLayoutParams(textParams);

        TextView name = new TextView(this);
        name.setText(device.name);
        name.setTextColor(Ui.TEXT);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        name.setTypeface(name.getTypeface(), Typeface.BOLD);
        texts.addView(name);

        TextView host = new TextView(this);
        host.setText(device.host);
        host.setTextColor(Ui.TEXT_DIM);
        host.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        texts.addView(host);
        row.addView(texts);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                beginPairing(device.host, device.name);
            }
        });
        return row;
    }

    private void askForAddress() {
        final EditText input = new EditText(this);
        input.setHint("192.168.1.24");
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this)
                .setTitle("TV address")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Continue", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String host = input.getText().toString().trim();
                        if (host.length() > 0) {
                            beginPairing(host, null);
                        }
                    }
                })
                .show();
    }

    // ------------------------------------------------------------ pairing

    private PairingFlow flow;

    /** The flow outlives this screen, so a re-created activity finds the same open session. */
    private final PairingFlow.Listener flowListener = new PairingFlow.Listener() {
        @Override
        public void onStage(PairingFlow.Stage stage, String message) {
            onFlowStage(stage, message);
        }
    };

    private void onFlowStage(PairingFlow.Stage stage, String message) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        boolean onCodeScreen = codeScreen != null && codeScreen.getVisibility() == View.VISIBLE;
        if (message != null && message.length() > 0) {
            if (status != null) {
                status.setText(message);
            }
            if (onCodeScreen && codeError != null && stage != PairingFlow.Stage.CODE) {
                // On the code screen the message belongs under the boxes, and only when it is a
                // retry or a failure. The plain "enter the code" line would just repeat the hint.
                codeError.setText(message);
            }
        }
        switch (stage) {
            case CODE:
                if (flow != null) {
                    adoptMovedHostByFingerprint(flow.fingerprint(), flow.host());
                    adoptMovedHostByMac(flow.mac(), flow.host());
                }
                showCode();
                break;
            case PAIRED:
                // Only a finished pairing closes this screen. Nothing else in the flow does.
                if (flow != null) {
                    rememberPairedTv();
                    Intent result = new Intent();
                    result.putExtra(EXTRA_HOST, flow.host());
                    result.putExtra(EXTRA_NAME, flow.name());
                    setResult(RESULT_OK, result);
                }
                finish();
                break;
            case FAILED:
                showList();
                break;
            case CHECKING:
            case PAIRING:
                // Keep the code screen up while it is retrying; only fall back to the list when the
                // user was not already entering a code.
                if (!onCodeScreen) {
                    showList();
                }
                break;
            default:
                break;
        }
    }

    /**
     * Saves what the pairing just established: the address it is at now, its display name, the
     * certificate fingerprint that identifies the set, and its MAC when the certificate has one.
     */
    private void rememberPairedTv() {
        try {
            store.remember(new TvStore.Device(flow.host(), flow.name(), flow.fingerprint(),
                    flow.mac()));
        } catch (Throwable t) {
            CrashLog.log("could not save device: " + t);
        }
    }

    /** Starts looking for the TV at this address, without ever closing this screen. */
    private void beginPairing(final String host, final String name) {
        if (flow == null) {
            status.setText("Pairing is not available in this build.");
            return;
        }
        showList();
        status.setText("Checking " + host + "...");
        CrashLog.log("probe " + host);
        flow.start(host, name, isKnownHost(host));
    }

    /** True when this address belongs to a set he has paired before. */
    private boolean isKnownHost(String host) {
        if (host == null || store == null) {
            return false;
        }
        for (TvStore.Device device : store.devices()) {
            if (host.equals(device.host)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Points a stored TV at the address it answers on now.
     *
     * <p>Matched by the MAC in its certificate when there is one, otherwise by its advertised name.
     * A TV that moved from 192.168.1.4 to 192.168.1.6 is the same TV, and the app has to follow it.
     */
    private void adoptMovedHost(String name, String host, ServerCertInfo info) {
        if (store == null || host == null) {
            return;
        }
        try {
            TvStore.Device known = null;
            if (info != null && info.macAddress != null) {
                known = store.byMac(info.macAddress);
            }
            if (known == null) {
                known = store.byName(name);
            }
            adopt(known, host);
        } catch (Throwable t) {
            CrashLog.log("could not update the address: " + t);
        }
    }

    private void adoptMovedHostByMac(String mac, String host) {
        if (store == null || host == null || mac == null || mac.length() == 0) {
            return;
        }
        try {
            adopt(store.byMac(mac), host);
        } catch (Throwable t) {
            CrashLog.log("could not update the address: " + t);
        }
    }

    /** The same set, recognised by its certificate rather than by its name. */
    private void adoptMovedHostByFingerprint(String fingerprint, String host) {
        if (store == null || host == null || fingerprint == null || fingerprint.length() == 0) {
            return;
        }
        try {
            adopt(store.byFingerprint(fingerprint), host);
        } catch (Throwable t) {
            CrashLog.log("could not update the address: " + t);
        }
    }

    private void adopt(TvStore.Device known, String host) {
        if (known != null && store.adoptHost(known, host)) {
            CrashLog.log("tv moved " + known.host + " -> " + host);
        }
    }

    private void showCode() {
        if (codeScreen == null || listScreen == null) {
            return;
        }
        listScreen.setVisibility(View.GONE);
        codeScreen.setVisibility(View.VISIBLE);
        if (codeError != null) {
            codeError.setText("");
        }
        for (EditText box : digits) {
            box.setText("");
        }
        digits[0].requestFocus();
        updatePairState();
    }

    private void showList() {
        if (codeScreen != null) {
            codeScreen.setVisibility(View.GONE);
        }
        if (listScreen != null) {
            listScreen.setVisibility(View.VISIBLE);
        }
    }

    private void submitCode() {
        final String code = currentCode();
        if (code.length() != 6 || flow == null) {
            return;
        }
        if (codeError != null) {
            codeError.setText("");
        }
        pairButton.setEnabled(false);
        CrashLog.log("pairing submit");
        flow.submit(code);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Leaving this screen must never crash, never wait on a socket, and never throw away a
        // pairing session the TV is already showing a code for. The flow owns the session, so this
        // only detaches the screen from it.
        try {
            cancelScanTimeout();
        } catch (Throwable ignored) {
            // going away anyway
        }
        try {
            discovery.stop();
        } catch (Throwable ignored) {
            // going away anyway
        }
        if (flow != null) {
            try {
                flow.setListener(null);
            } catch (Throwable ignored) {
                // going away anyway
            }
        }
    }
}
