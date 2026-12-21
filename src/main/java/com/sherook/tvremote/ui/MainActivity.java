package com.sherook.tvremote.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.sherook.tvremote.R;
import com.sherook.tvremote.app.CrashLog;
import com.sherook.tvremote.app.DeviceMatch;
import com.sherook.tvremote.app.StatusColor;
import com.sherook.tvremote.app.TvDiscovery;
import com.sherook.tvremote.app.WakeOnLan;
import com.sherook.tvremote.app.TvConnection;
import com.sherook.tvremote.app.TvRemoteApp;
import com.sherook.tvremote.app.TvStore;
import com.sherook.tvremote.net.DeviceProbe;
import com.sherook.tvremote.net.Identity;
import com.sherook.tvremote.net.ServerCertInfo;
import com.sherook.tvremote.proto.KeyCodes;

import java.util.ArrayList;
import java.util.List;

/**
 * The single remote screen.
 *
 * <p>Connection state comes from {@link TvConnection} only: the status line reads its state and every
 * button gets its answer from the same object, so the two cannot disagree.
 */
public class MainActivity extends Activity implements TvConnection.Listener {
    private static final int REQUEST_PAIR = 1;

    private TvStore store;
    private TvConnection connection;

    private TextView deviceLabel;
    private TextView statusLabel;
    private TextView volumeLevelLabel;
    private ImageButton volumeUpIcon;
    private ImageButton volumeDownIcon;
    private View connectedDot;
    private FrameLayout pager;
    private View pageDpad;
    private View pageTouch;
    private LinearLayout dots;
    private VolumeFillView volumeFill;
    private TextView volumeLabel;
    private View[] dotViews;
    private int page;
    private TextView offlineBanner;
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean online = true;
    private TextSheet textSheet;
    private boolean textFieldReady;
    private String textFieldLabel;
    private String textFieldValue = "";
    /** When the typing sheet may open on its own, and when it must stay shut. */
    private final com.sherook.tvremote.app.ImeSheetPolicy imePolicy =
            new com.sherook.tvremote.app.ImeSheetPolicy();
    private boolean waking;

    /** How long one look-for-the-TV pass runs before it gives up and stops browsing. */
    private static final long HOST_REFRESH_MS = 12000;
    private TvDiscovery discovery;
    private Identity identity;
    private android.os.Handler mainHandler;
    private boolean hostRefreshRunning;
    private int hostRefreshes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.refresh(this);
        store = new TvStore(this);
        connection = ((TvRemoteApp) getApplication()).connection();
        if (connection == null) {
            Toast.makeText(this, "The app could not start its connection", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        watchConnectivity();
        render();
        connection.setListener(this);
        CrashLog.log("main screen ready");

        if (CrashLog.lastReport(this) != null) {
            startActivity(new Intent(this, CrashActivity.class));
        }
        // The remote is always the launch screen. A remembered TV reconnects by itself; with no TV
        // the screen still opens, and pairing is something he starts from the name in the top bar.
        TvStore.Device last = store.lastDevice();
        if (last != null) {
            if (last.name != null && last.name.length() > 0 && deviceLabel != null) {
                deviceLabel.setText(last.name);
            }
            connection.requestConnect(last.host);
            // The router may have given the TV a new address since the last launch; look for it
            // instead of pinning the address it had when it was paired.
            refreshHost();
            if (com.sherook.tvremote.app.Appearance.wakeOnLaunch()) {
                final TvStore.Device device = last;
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                        new Runnable() {
                            @Override
                            public void run() {
                                // Only with positive evidence the set is off. A TV that is on but
                                // slow to answer is CONNECTING too, and a POWER key would turn it
                                // off; 1.2.10 did exactly that three seconds after launch.
                                if (!isFinishing() && connection.evidenceTvIsOff()) {
                                    wake(device, false);
                                }
                            }
                        }, 3000);
            }
        } else if (statusLabel != null) {
            statusLabel.setText("No TV paired. Tap the name above to pair.");
        }
    }

    // ---------------------------------------------------------------- layout

    /**
     * Draws the remote from {@link LayoutSpec}, one section at a time.
     *
     * <p>The screen is never assembled by hand from a chain of ifs: the section list is the same
     * one the tests check, so hiding a row can only ever remove that row.
     */
    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACKGROUND);
        Ui.applySurfacePadding(root, 14, 10);

        for (String section : com.sherook.tvremote.app.LayoutSpec.sections(
                com.sherook.tvremote.app.Appearance.snapshot())) {
            if (com.sherook.tvremote.app.LayoutSpec.TOP_BAR.equals(section)) {
                root.addView(topBar());
            } else if (com.sherook.tvremote.app.LayoutSpec.MEDIA_ROW.equals(section)) {
                root.addView(mediaRow());
            } else if (com.sherook.tvremote.app.LayoutSpec.PAGER.equals(section)) {
                root.addView(pager(), new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            } else if (com.sherook.tvremote.app.LayoutSpec.PAGE_DOTS.equals(section)) {
                root.addView(pageDots());
            } else if (com.sherook.tvremote.app.LayoutSpec.STATUS.equals(section)) {
                root.addView(statusView());
            } else if (com.sherook.tvremote.app.LayoutSpec.BOTTOM.equals(section)) {
                root.addView(bottomRow());
            }
        }
        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(Ui.BACKGROUND);
        // The column is budgeted to fit (see LayoutSpec.ringSizeDp), and this is the last line of
        // defence: on a screen too short for the whole remote, the screen scrolls instead of cutting
        // the volume pill off at the bottom edge.
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        shell.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // The banner is pinned over the screen, not inserted into it: turning connectivity on and
        // off must never move a control under his thumb.
        offlineBanner = new TextView(this);
        offlineBanner.setText("No internet connection. Check the TV is on the same Wi-Fi.");
        offlineBanner.setTextColor(0xFFFFFFFF);
        offlineBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        offlineBanner.setGravity(Gravity.CENTER);
        offlineBanner.setSingleLine(true);
        offlineBanner.setEllipsize(android.text.TextUtils.TruncateAt.END);
        offlineBanner.setBackgroundColor(0xFFD32F2F);
        offlineBanner.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        offlineBanner.setVisibility(View.GONE);
        // A fixed 22dp strip over the very top: it never takes layout space, so nothing below it
        // moves when connectivity comes and goes.
        shell.addView(offlineBanner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 22), Gravity.TOP));
        // The strip is pinned to the top of the window, so it has to clear the status bar itself.
        shell.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View view,
                    android.view.WindowInsets insets) {
                ViewGroup.LayoutParams params = offlineBanner.getLayoutParams();
                if (params instanceof FrameLayout.LayoutParams) {
                    ((FrameLayout.LayoutParams) params).topMargin =
                            insets.getSystemWindowInsetTop();
                    offlineBanner.setLayoutParams(params);
                }
                return insets;
            }
        });

        setContentView(shell);
        updateBanner();
        if (page != 0) {
            setPage(page);
        }
    }

    // ---------------------------------------------------------------- connectivity

    private void watchConnectivity() {
        connectivity = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        online = isOnline();
        if (connectivity == null) {
            return;
        }
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                setOnline(true);
            }

            @Override
            public void onLost(Network network) {
                setOnline(isOnline());
            }

            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                setOnline(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET));
            }
        };
        try {
            NetworkRequest request = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            connectivity.registerNetworkCallback(request, networkCallback);
        } catch (Throwable t) {
            CrashLog.log("connectivity watch failed: " + t);
        }
    }

    private boolean isOnline() {
        if (connectivity == null) {
            return true;
        }
        try {
            Network active = connectivity.getActiveNetwork();
            if (active == null) {
                return false;
            }
            NetworkCapabilities caps = connectivity.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Throwable t) {
            return true;
        }
    }

    private void setOnline(final boolean nowOnline) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                online = nowOnline;
                updateBanner();
            }
        });
    }

    private void updateBanner() {
        if (offlineBanner != null) {
            offlineBanner.setVisibility(online ? View.GONE : View.VISIBLE);
        }
    }

    /**
     * Rebuilds the whole screen in place.
     *
     * <p>Changing a setting used to recreate the activity, which tore the TV session down and built
     * a second one on top of it. Rebuilding the content keeps one activity and one session, and it
     * works the same whatever the section list says.
     */
    private void render() {
        page = 0;
        volumeFill = null;
        volumeLabel = null;
        volumeLevelLabel = null;
        dotViews = null;
        dots = null;
        pager = null;
        pageDpad = null;
        pageTouch = null;
        statusLabel = null;
        deviceLabel = null;
        connectedDot = null;
        buildUi();
        if (statusLabel != null) {
            Ui.applyFont(statusLabel);
            statusLabel.setText(connection.statusText());
        }
        if (connectedDot != null) {
            connectedDot.setBackground(Ui.circle(StatusColor.forState(connection.state())));
        }
        builtRevision = com.sherook.tvremote.app.Appearance.revision();
    }

    /** Shows the power button as usable or not, dimming it while a wake attempt is running. */
    private void setPowerEnabled(boolean enabled) {
        ImageButton button = powerButton;
        if (button == null) {
            return;
        }
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.4f);
    }

    private View statusView() {
        statusLabel = new TextView(this);
        statusLabel.setTextColor(Ui.TEXT_DIM);
        statusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusLabel.setGravity(Gravity.CENTER);
        // Wrapping, not singleLine: a centred single line wider than the screen is cut off at both
        // edges, and "The TV is not reachable..." lost its first characters on a real phone.
        statusLabel.setSingleLine(false);
        statusLabel.setMaxLines(2);
        statusLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        statusLabel.setHorizontallyScrolling(false);
        statusLabel.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        Ui.applyFont(statusLabel);
        statusLabel.setText(connection.statusText());
        statusLabel.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this,
                com.sherook.tvremote.app.LayoutSpec.STATUS_DP)));
        return statusLabel;
    }

    private View topBar() {
        FrameLayout bar = new FrameLayout(this);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        ImageButton power = Ui.iconButton(this, R.drawable.ic_power, 44, Ui.SURFACE_RAISED, Ui.ACCENT);
        powerButton = power;
        power.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                powerPressed();
            }
        });
        bar.addView(power, new FrameLayout.LayoutParams(
                Ui.dp(this, 44), Ui.dp(this, 44), Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout centre = new LinearLayout(this);
        centre.setOrientation(LinearLayout.HORIZONTAL);
        centre.setGravity(Gravity.CENTER_VERTICAL);
        deviceLabel = new TextView(this);
        TvStore.Device remembered = store.lastDevice();
        deviceLabel.setText(remembered != null && remembered.name != null
                && remembered.name.length() > 0 ? remembered.name : "No TV paired");
        deviceLabel.setTextColor(Ui.TEXT);
        deviceLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        Ui.applyFontBold(deviceLabel);
        centre.addView(deviceLabel);

        android.widget.ImageView picker = new android.widget.ImageView(this);
        picker.setImageResource(R.drawable.ic_chevron_down);
        picker.setColorFilter(Ui.TEXT_DIM);
        LinearLayout.LayoutParams pickerParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 16), Ui.dp(this, 16));
        pickerParams.leftMargin = Ui.dp(this, 6);
        centre.addView(picker, pickerParams);
        connectedDot = new View(this);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 8), Ui.dp(this, 8));
        dotParams.leftMargin = Ui.dp(this, 8);
        connectedDot.setBackground(Ui.circle(StatusColor.forState(connection.state())));
        centre.addView(connectedDot, dotParams);
        centre.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDeviceChooser();
            }
        });
        centre.setBackground(Ui.rounded(0x00000000, 18, this));
        centre.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        bar.addView(centre, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        ImageButton settings = Ui.iconButton(this, R.drawable.ic_gear, 44, 0, Ui.TEXT_DIM);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        bar.addView(settings, new FrameLayout.LayoutParams(
                Ui.dp(this, 44), Ui.dp(this, 44), Gravity.END | Gravity.CENTER_VERTICAL));
        return bar;
    }

    private View mediaRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, com.sherook.tvremote.app.LayoutSpec.mediaRowHeightDp(
                        screenWidthDp(), com.sherook.tvremote.app.Appearance.snapshot()))));
        row.addView(mediaButton(R.drawable.ic_prev, KeyCodes.MEDIA_PREVIOUS, false));
        row.addView(mediaButton(R.drawable.ic_rewind, KeyCodes.MEDIA_REWIND, false));
        row.addView(mediaButton(R.drawable.ic_play, KeyCodes.MEDIA_PLAY_PAUSE, true));
        row.addView(mediaButton(R.drawable.ic_forward, KeyCodes.MEDIA_FAST_FORWARD, false));
        row.addView(mediaButton(R.drawable.ic_next, KeyCodes.MEDIA_NEXT, false));
        return row;
    }

    private View mediaButton(int icon, final int keyCode, boolean accent) {
        int size = com.sherook.tvremote.app.LayoutSpec.mediaButtonDp(screenWidthDp(),
                com.sherook.tvremote.app.Appearance.snapshot());
        ImageButton button = Ui.iconButton(this, icon, size, accent ? Ui.ACCENT : Ui.SURFACE,
                accent ? Ui.ON_ACCENT : Ui.TEXT);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                Ui.dp(this, size), Ui.dp(this, size));
        params.leftMargin = Ui.dp(this, 5);
        params.rightMargin = Ui.dp(this, 5);
        button.setLayoutParams(params);
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendKey(keyCode);
            }
        });
        return button;
    }

    private View pager() {
        pager = new FrameLayout(this);
        pageDpad = dpadPage();
        pageTouch = touchPage();
        pager.addView(pageDpad);
        pager.addView(pageTouch);
        pageTouch.setVisibility(View.GONE);
        return pager;
    }

    private void setPage(int index) {
        page = index == 0 ? 0 : 1;
        pageDpad.setVisibility(page == 0 ? View.VISIBLE : View.GONE);
        pageTouch.setVisibility(page == 1 ? View.VISIBLE : View.GONE);
        if (dotViews != null) {
            for (int i = 0; i < dotViews.length; i++) {
                dotViews[i].setBackground(Ui.circle(
                        i == page ? Ui.ACCENT : Ui.BORDER));
            }
        }
    }

    private View dpadPage() {
        FrameLayout holder = new FrameLayout(this);
        DpadView pad = new DpadView(this);
        pad.setSink(new DpadView.Sink() {
            @Override
            public void onKey(int keyCode) {
                sendKey(keyCode);
            }
        });
        int size = Ui.dp(this, ringSizeDp());
        holder.addView(pad, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        return holder;
    }

    /**
     * The ring fills the space the rest of the screen leaves. On a tall phone that is 340dp; on a
     * short one it shrinks so nothing collides.
     */
    private int ringSizeDp() {
        return com.sherook.tvremote.app.LayoutSpec.ringSizeDp(screenWidthDp(), screenHeightDp(),
                com.sherook.tvremote.app.Appearance.snapshot());
    }

    private int screenHeightDp() {
        return getResources().getConfiguration().screenHeightDp;
    }

    /** The bottom row's height on this screen: capped so the pill can never run off the edge. */
    private int bottomRowHeightDp() {
        return com.sherook.tvremote.app.LayoutSpec.bottomRowHeightDp(screenWidthDp(),
                screenHeightDp(), com.sherook.tvremote.app.Appearance.snapshot());
    }

    private int screenWidthDp() {
        return getResources().getConfiguration().screenWidthDp;
    }

    private View touchPage() {
        TouchPadView pad = new TouchPadView(this);
        pad.setSink(new TouchPadView.Sink() {
            @Override
            public void onStep(int direction) {
                switch (direction) {
                    case TouchPadView.UP:
                        sendKey(KeyCodes.DPAD_UP);
                        break;
                    case TouchPadView.DOWN:
                        sendKey(KeyCodes.DPAD_DOWN);
                        break;
                    case TouchPadView.LEFT:
                        sendKey(KeyCodes.DPAD_LEFT);
                        break;
                    case TouchPadView.RIGHT:
                        sendKey(KeyCodes.DPAD_RIGHT);
                        break;
                    default:
                        sendKey(KeyCodes.DPAD_CENTER);
                        break;
                }
            }
        });
        FrameLayout holder = new FrameLayout(this);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        params.topMargin = Ui.dp(this, 12);
        params.bottomMargin = Ui.dp(this, 12);
        holder.addView(pad, params);
        return holder;
    }

    private View pageDots() {
        dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        dots.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40)));
        dotViews = new View[2];
        for (int i = 0; i < 2; i++) {
            FrameLayout target = new FrameLayout(this);
            target.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
            View dot = new View(this);
            dot.setBackground(Ui.circle(i == 0 ? Ui.ACCENT : Ui.BORDER));
            target.addView(dot, new FrameLayout.LayoutParams(
                    Ui.dp(this, 7), Ui.dp(this, 7), Gravity.CENTER));
            final int index = i;
            target.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setPage(index);
                }
            });
            dotViews[i] = dot;
            dots.addView(target);
        }
        return dots;
    }

    private View bottomRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, bottomRowHeightDp())));

        if (com.sherook.tvremote.app.Appearance.showChannelPill()) {
            row.addView(verticalPill(true));
        }

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gridParams.leftMargin = Ui.dp(this, 10);
        gridParams.rightMargin = Ui.dp(this, 10);
        grid.setLayoutParams(gridParams);
        int[] icons = {R.drawable.ic_home, R.drawable.ic_menu, R.drawable.ic_keyboard,
                R.drawable.ic_back, R.drawable.ic_mute};
        int[] codes = {KeyCodes.HOME, KeyCodes.MENU, -1, KeyCodes.BACK, KeyCodes.MUTE};
        int perRow = com.sherook.tvremote.app.LayoutSpec.gridColumns(screenWidthDp(),
                com.sherook.tvremote.app.Appearance.snapshot());
        int buttonDp = buttonSizeDp(perRow);
        for (int start = 0; start < icons.length; start += perRow) {
            int end = Math.min(icons.length, start + perRow);
            grid.addView(gridRow(icons, codes, start, end, buttonDp));
        }
        row.addView(grid);

        if (com.sherook.tvremote.app.Appearance.showVolumePill()) {
            row.addView(verticalPill(false));
        }
        return row;
    }

    /** Keeps every button tappable at the densest layout: never below 26dp, never past the row. */
    private int buttonSizeDp(int perRow) {
        return com.sherook.tvremote.app.LayoutSpec.gridButtonDp(
                getResources().getConfiguration().screenWidthDp, bottomRowHeightDp(),
                com.sherook.tvremote.app.Appearance.snapshot());
    }

    private View gridRow(int[] icons, final int[] keyCodes, int start, int end, int sizeDp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        for (int i = start; i < end; i++) {
            final int keyCode = keyCodes[i];
            ImageButton button = Ui.iconButton(this, icons[i], sizeDp, Ui.SURFACE, Ui.TEXT);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    Ui.dp(this, sizeDp), Ui.dp(this, sizeDp));
            params.leftMargin = Ui.dp(this, 4);
            params.rightMargin = Ui.dp(this, 4);
            params.topMargin = Ui.dp(this, 5);
            params.bottomMargin = Ui.dp(this, 5);
            button.setLayoutParams(params);
            button.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (keyCode == -1) {
                        openTextSheet();
                    } else {
                        sendKey(keyCode);
                    }
                }
            });
            row.addView(button);
        }
        return row;
    }

    private View verticalPill(boolean channel) {
        FrameLayout frame = new FrameLayout(this);
        String size = com.sherook.tvremote.app.Appearance.buttonSize();
        int pillHeightDp = com.sherook.tvremote.app.LayoutSpec.pillHeightDp(
                bottomRowHeightDp(), size);
        frame.setLayoutParams(new LinearLayout.LayoutParams(
                Ui.dp(this, com.sherook.tvremote.app.LayoutSpec.pillWidthDp(size)),
                Ui.dp(this, pillHeightDp)));
        if (!channel) {
            volumeFill = new VolumeFillView(this);
            frame.addView(volumeFill, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            View background = new View(this);
            background.setBackground(Ui.outlined(Ui.SURFACE, Ui.strokeFor(Ui.SURFACE), 26, this));
            frame.addView(background, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // Each half of the pill is the touch target, and the chevron sits centred inside its half.
        int pillHeight = frame.getLayoutParams().height;
        ImageButton up = Ui.iconButton(this, R.drawable.ic_chevron_up, 36, 0, Ui.TEXT);
        ImageButton down = Ui.iconButton(this, R.drawable.ic_chevron_down, 36, 0, Ui.TEXT);
        if (!channel) {
            volumeUpIcon = up;
            volumeDownIcon = down;
        }
        frame.addView(pillHalf(up, channel ? "Channel up" : "Volume up",
                channel ? KeyCodes.CHANNEL_UP : KeyCodes.VOLUME_UP),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, pillHeight / 2,
                        Gravity.TOP));
        frame.addView(pillHalf(down, channel ? "Channel down" : "Volume down",
                channel ? KeyCodes.CHANNEL_DOWN : KeyCodes.VOLUME_DOWN),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, pillHeight / 2,
                        Gravity.BOTTOM));

        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.setGravity(Gravity.CENTER);

        TextView label = new TextView(this);
        label.setText(channel ? "CH" : "VOL");
        label.setShadowLayer(4f, 0f, 1f, 0x66000000);
        label.setTextColor(channel ? Ui.TEXT_DIM : Ui.TEXT);
        Ui.applyFont(label);
        if (!channel) {
            volumeLabel = label;
        }
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        label.setGravity(Gravity.CENTER);
        middle.addView(label);

        if (!channel) {
            volumeLevelLabel = new TextView(this);
            volumeLevelLabel.setText("--");
            volumeLevelLabel.setTextColor(Ui.TEXT);
            volumeLevelLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            volumeLevelLabel.setGravity(Gravity.CENTER);
            middle.addView(volumeLevelLabel);
        }
        frame.addView(middle, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER));
        return frame;
    }

    /** One half of a pill: the whole half responds, the icon is centred inside it. */
    private View pillHalf(ImageButton icon, String description, final int keyCode) {
        FrameLayout half = new FrameLayout(this);
        half.setContentDescription(description);
        icon.setClickable(false);
        icon.setFocusable(false);
        half.addView(icon, new FrameLayout.LayoutParams(
                Ui.dp(this, 36), Ui.dp(this, 36), Gravity.CENTER));
        half.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendKey(keyCode);
            }
        });
        return half;
    }

    // ---------------------------------------------------------------- text

    @Override
    public void onTextField(boolean focused, String label, String value, boolean showRequest) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        textFieldReady = focused;
        textFieldLabel = label;
        textFieldValue = value == null ? "" : value;
        if (textSheet != null && textSheet.isShowing()) {
            textSheet.updateState(focused, label, textFieldValue);
        } else if (focused) {
            // A show request (field 22) is the set asking for text now; a plain announcement only
            // counts when the field actually changed. Either way, only while the app has the screen.
            String key = fieldKey(label);
            boolean canOpen = canOpenSheetNow();
            boolean open = showRequest
                    ? imePolicy.shouldOpenForShowRequest(key, canOpen)
                    : imePolicy.shouldOpen(key, canOpen);
            if (open) {
                openTextSheet();
            }
        }
        if (!focused) {
            imePolicy.onFieldClosed();
        }
    }

    /** What the TV calls this field. Apps that do not name one all share a placeholder. */
    private static String fieldKey(String label) {
        return label == null || label.trim().length() == 0 ? "the TV's text field" : label.trim();
    }

    /** True only when a dialog of ours would not be taking the screen from something else. */
    private boolean canOpenSheetNow() {
        return !isFinishing() && !isDestroyed()
                && hasWindowFocus()
                && connection.state() == TvConnection.State.READY
                && connection.imeAvailable();
    }

    private void openTextSheet() {
        if (!connection.imeAvailable()) {
            new AlertDialog.Builder(this)
                    .setTitle("Keyboard")
                    .setMessage("This TV does not accept text from the phone. It did not offer the "
                            + "input method the app needs, so typing has to happen on the TV.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        if (textSheet != null && textSheet.isShowing()) {
            return;
        }
        textSheet = new TextSheet(this, new TextSheet.Host() {
            @Override
            public boolean sendText(String text) {
                return connection.sendText(text) == TvConnection.SendResult.SENT;
            }

            @Override
            public boolean typeText(String text) {
                return connection.typeText(text) == TvConnection.SendResult.SENT;
            }

            @Override
            public boolean sendEnter() {
                // Enter commits the text on the TV, the same as the keyboard's Enter key.
                return connection.send(KeyCodes.ENTER) == TvConnection.SendResult.SENT;
            }


            @Override
            public void onClosed() {
                textSheet = null;
                // Closing it is a decision: the same field must not bring it back.
                imePolicy.onSheetClosed(fieldKey(textFieldLabel));
            }
        }, textFieldReady, textFieldLabel, textFieldValue);
        textSheet.show();
    }


    // ---------------------------------------------------------------- wake on LAN

    /** One wake attempt at a time: the power button is refused while one is running. */
    private final com.sherook.tvremote.app.WakeGuard wakeGuard =
            new com.sherook.tvremote.app.WakeGuard();

    /** The power button, so it can be shown disabled while a wake is running. */
    private ImageButton powerButton;

    /** How long the wake sequence may keep asking for a connection after the packet. */
    private static final long WAKE_WINDOW_MS = 18000L;

    /** When the power key was last pressed, so a dropped session is read as "the TV went off". */
    private long powerPressedAt;

    /**
     * The power button.
     *
     * <p>Two cases and nothing else: with a live session it sends the POWER key exactly as before;
     * without one it sends the wake packet instead of a key press that has nowhere to go. It never
     * asks the connection for a key it cannot deliver.
     */
    private void powerPressed() {
        TvStore.Device last = store.lastDevice();
        powerPressedAt = android.os.SystemClock.elapsedRealtime();
        if (connection.state() == TvConnection.State.READY) {
            sendKey(KeyCodes.POWER);
            return;
        }
        if (last == null) {
            toast("Pair a TV first");
            return;
        }
        if (!com.sherook.tvremote.app.Appearance.wakeOnLan()) {
            toast("Not connected. Turn on Wake on LAN in Settings to wake the TV from here");
            return;
        }
        wake(last, true);
    }

    /**
     * Wakes the TV, or explains exactly why it cannot.
     *
     * <p>Every refusal is spoken: no MAC, a MAC that is not a MAC, or a phone that is not on the
     * TV's network. Silently sending a packet into the void would look like a broken button.
     */
    private void wake(final TvStore.Device device, boolean announce) {
        if (!wakeGuard.begin(announce)) {
            // A second press while a wake is running sends nothing. The app's own attempt never
            // reaches here with announce=false blocking it.
            return;
        }
        byte[] mac = WakeOnLan.parseMac(device.mac);
        if (mac == null) {
            // Nothing valid to send. Say exactly that, rather than pretending to try.
            if (announce) {
                new AlertDialog.Builder(this)
                        .setTitle("No valid MAC address")
                        .setMessage("A wake packet needs the TV's six-byte MAC address, and this "
                                + "phone does not have one for it. It is read from the network "
                                + "while the TV is on; you can also type it in Settings > Power on.")
                        .setPositiveButton("OK", null)
                        .show();
            }
            wakeGuard.end();
            return;
        }

        String[] phone = phoneIpv4();
        if (phone != null && !WakeOnLan.sameSubnet(phone[0], device.host,
                Integer.parseInt(phone[1]))) {
            if (announce) {
                new AlertDialog.Builder(this)
                        .setTitle("Different network")
                        .setMessage("The phone is on " + phone[0] + " and the TV is on "
                                + device.host + ", so a wake packet cannot reach it. Connect the "
                                + "phone to the same Wi-Fi as the TV.")
                        .setPositiveButton("OK", null)
                        .show();
            }
            wakeGuard.end();
            return;
        }

        String broadcast = phone == null ? null
                : WakeOnLan.broadcastFor(phone[0], Integer.parseInt(phone[1]));
        waking = true;
        if (statusLabel != null) {
            statusLabel.setText("Waking the TV... wake packet sent to "
                    + WakeOnLan.formatMac(mac));
        }
        if (connectedDot != null) {
            connectedDot.setBackground(Ui.circle(StatusColor.TRYING));
        }
        // One press at a time, shown: the button goes dim and stops taking presses until the TV is
        // up or the attempt has finished. The app's own attempt does not dim it.
        if (announce) {
            setPowerEnabled(false);
        }
        CrashLog.log("wake " + WakeOnLan.formatMac(mac) + " via " + broadcast);
        recordWakeAttempt(WakeOnLan.formatMac(mac), broadcast, phone == null ? "" : phone[0]);
        new Thread(new Runnable() {
            @Override
            public void run() {
                // The packet goes out first, unconditionally: a connect attempt the app started by
                // itself must never stand between a press and its packet.
                WakeOnLan.send(mac, broadcast, device.host);
                // The power key belongs to a press. The launch path never asks for it, because the
                // set may simply be on and slow, and a POWER key would turn it off.
                if (announce) {
                    connection.requestPowerOnBoot();
                }
                // Watch the state closely and stop the moment the set is READY. The old loop slept
                // 1.5 s at a time and asked for a connection on every third pass, which closed the
                // session that had just come up and started the whole wake again.
                long wakeStarted = android.os.SystemClock.elapsedRealtime();
                while (true) {
                    TvConnection.State state = connection.state();
                    long elapsed = android.os.SystemClock.elapsedRealtime() - wakeStarted;
                    com.sherook.tvremote.app.WakeRetry.Step step =
                            com.sherook.tvremote.app.WakeRetry.step(
                                    state == TvConnection.State.READY,
                                    state == TvConnection.State.CONNECTING,
                                    elapsed, WAKE_WINDOW_MS);
                    if (step == com.sherook.tvremote.app.WakeRetry.Step.STOP) {
                        break;
                    }
                    if (step == com.sherook.tvremote.app.WakeRetry.Step.CONNECT) {
                        connection.requestConnect(device.host);
                    }
                    try {
                        Thread.sleep(250);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        // A connect attempt may still be in flight, holding the session while the
                        // set boots. That is not "it did not answer", so leave the status alone.
                        boolean stillTrying = connection.state() == TvConnection.State.CONNECTING;
                        waking = false;
                        wakeGuard.end();
                        setPowerEnabled(true);
                        if (statusLabel != null && connection.state() != TvConnection.State.READY
                                && !stillTrying) {
                            // Three different truths, three different sentences: a packet went out
                            // and nothing answered, which is not the same as having nothing to send.
                            statusLabel.setText("A wake packet was sent, but the TV did not "
                                    + "answer. Its wake-on-LAN setting may be off.");
                        }
                    }
                });
            }
        }, "wake-on-lan").start();
    }

    /**
     * Keeps the last wake attempt where the settings screen can show it.
     *
     * <p>Without this, "the TV did not wake" is a guess. With it, the screen can say which packet
     * went where and when.
     */
    private void recordWakeAttempt(String mac, String broadcast, String phoneAddress) {
        String stamp = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                .format(new java.util.Date());
        getSharedPreferences("tvremote", MODE_PRIVATE).edit()
                .putString("last_wake", stamp + "  sent to " + (broadcast == null
                        ? "255.255.255.255" : broadcast + " and 255.255.255.255")
                        + " ports 9 and 7, from " + (phoneAddress.length() == 0
                        ? "no address" : phoneAddress))
                .putString("last_wake_mac", mac)
                .apply();
    }

    /** The phone's IPv4 address and prefix length, or null when there is no Wi-Fi/Ethernet. */
    private String[] phoneIpv4() {
        if (connectivity == null) {
            return null;
        }
        try {
            Network active = connectivity.getActiveNetwork();
            if (active == null) {
                return null;
            }
            LinkProperties properties = connectivity.getLinkProperties(active);
            if (properties == null) {
                return null;
            }
            for (android.net.LinkAddress address : properties.getLinkAddresses()) {
                java.net.InetAddress ip = address.getAddress();
                if (ip instanceof java.net.Inet4Address) {
                    return new String[] {ip.getHostAddress(), String.valueOf(address.getPrefixLength())};
                }
            }
        } catch (Throwable t) {
            CrashLog.log("no local address: " + t);
        }
        return null;
    }

    private void showKeyboardNotice() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("Keyboard")
                .setMessage("Typing on the TV uses the protocol's input-method channel, which this version does not switch on yet. It needs a text field focused on the TV to work at all.")
                .setPositiveButton("OK", null)
                .show();
    }


    // ---------------------------------------------------------------- actions

    private void sendKey(int keyCode) {
        // He is driving: from here a field the TV reports is a real request for text.
        imePolicy.onUserKey();
        TvConnection.SendResult result = connection.send(keyCode);
        switch (result) {
            case SENT:
                break;
            case CONNECTING:
                toast("Still connecting to the TV...");
                break;
            default:
                toast(store.lastHost() == null ? "Pair with a TV first" : "Not connected to the TV");
                break;
        }
    }

    /** Toasts sit under the media row, never over the buttons. */
    private void toast(String message) {
        Toast toast = Toast.makeText(this, message, Toast.LENGTH_SHORT);
        toast.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, Ui.dp(this, 92));
        toast.show();
    }

    // ---------------------------------------------------------------- connection listener

    @Override
    public void onStateChanged(TvConnection.State state, String detail) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (statusLabel != null) {
            Ui.applyFont(statusLabel);
            // While the app is waking the TV that is the whole story: neither the connection's own
            // detail nor a failed attempt in between may replace it. READY ends it by itself.
            if (waking && state != TvConnection.State.READY) {
                statusLabel.setText("Waking the TV...");
            } else {
                statusLabel.setText(connection.statusText());
            }
        }
        if (connectedDot != null) {
            connectedDot.setBackground(Ui.circle(StatusColor.forState(state)));
        }
        if (state == TvConnection.State.READY) {
            // A new session re-announces the field the TV already has: a snapshot, not a request.
            imePolicy.onSessionReady();
        }
        if (state == TvConnection.State.READY && wakeGuard.isActive()) {
            // The TV came up: the attempt is over and the button works again.
            wakeGuard.end();
            setPowerEnabled(true);
        }
        boolean justPoweredOff = powerPressedAt > 0
                && android.os.SystemClock.elapsedRealtime() - powerPressedAt < 20000;
        if ((state == TvConnection.State.NONE || state == TvConnection.State.FAILED)
                && justPoweredOff && !waking) {
            // The TV answered the power key and then dropped the connection: it is off. Retrying a
            // set that is off is pointless, so stop and offer the wake path instead.
            powerPressedAt = 0;
            connection.stopForPowerOff("The TV is off. Press power again to wake it.");
            TvStore.Device device = store.lastDevice();
            if (device != null && com.sherook.tvremote.app.Appearance.wakeOnLan()) {
                wake(device, false);
            }
            return;
        }
        if (state == TvConnection.State.FAILED && hostRefreshes < 2) {
            refreshHost();
        }
    }

    // ---------------------------------------------------------------- finding the TV again

    /**
     * Looks for the TV this phone knows and follows it to a new address.
     *
     * <p>A set that was at 192.168.1.4 and now answers at 192.168.1.6 is the same set. Discovery
     * finds it, the certificate in the probe says which set it is, and the stored address is
     * rewritten so the next launch connects without a detour.
     */
    private void refreshHost() {
        if (hostRefreshRunning) {
            return;
        }
        final TvStore.Device known = store == null ? null : store.lastDevice();
        if (known == null) {
            return;
        }
        if (identity == null) {
            try {
                identity = store.identity();
            } catch (Exception e) {
                CrashLog.log("no identity for the address lookup: " + e);
                return;
            }
        }
        hostRefreshRunning = true;
        hostRefreshes++;
        CrashLog.log("looking for " + known.name + " (" + known.host + ")");
        if (discovery != null) {
            try {
                discovery.stop();
            } catch (Throwable ignored) {
                // starting fresh anyway
            }
        }
        discovery = new TvDiscovery(this);
        try {
            discovery.start(new TvDiscovery.Listener() {
                @Override
                public void onDevicesChanged(List<TvDiscovery.Found> devices) {
                    for (TvDiscovery.Found found : devices) {
                        if (DeviceMatch.hostChanged(known.host, found.host)) {
                            checkMoved(known, found);
                        }
                    }
                }

                @Override
                public void onError(String message) {
                    // The status line already says the TV is not reachable; discovery failing on
                    // top of that is not a second thing to tell him.
                    CrashLog.log("address lookup: " + message);
                }
            });
        } catch (Throwable t) {
            CrashLog.log("address lookup failed: " + t);
            hostRefreshRunning = false;
            return;
        }
        if (mainHandler == null) {
            mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        }
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                stopHostRefresh();
            }
        }, HOST_REFRESH_MS);
    }

    /** Probes one discovered address and adopts it when it is the same set. */
    private void checkMoved(final TvStore.Device known, final TvDiscovery.Found found) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final DeviceProbe.Result probe = DeviceProbe.probe(found.host, identity, 4000);
                if (!probe.isAndroidTv()) {
                    return;
                }
                final ServerCertInfo info = probe.certificateInfo;
                boolean sameSet = DeviceMatch.sameSet(known.fingerprint, known.mac, known.name,
                        probe.fingerprint,
                        info == null ? null : info.macAddress,
                        info != null && info.name != null && info.name.length() > 0
                                ? info.name : found.name);
                if (!sameSet) {
                    return;
                }
                if (!store.adoptHost(known, found.host)) {
                    return;
                }
                CrashLog.log("tv moved " + known.host + " -> " + found.host);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        stopHostRefresh();
                        if (deviceLabel != null && known.name != null && known.name.length() > 0) {
                            deviceLabel.setText(known.name);
                        }
                        if (connection.state() != TvConnection.State.READY) {
                            connection.requestConnect(found.host);
                        }
                        toast("The TV is at " + found.host + " now");
                    }
                });
            }
        }, "tv-address").start();
    }

    private void stopHostRefresh() {
        hostRefreshRunning = false;
        if (discovery != null) {
            try {
                discovery.stop();
            } catch (Throwable ignored) {
                // already stopped
            }
            discovery = null;
        }
        if (mainHandler != null) {
            mainHandler.removeCallbacksAndMessages(null);
        }
    }

    @Override
    public void onVolume(int level, int max, boolean muted) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (volumeLevelLabel != null) {
            volumeLevelLabel.setText(muted ? "M" : String.valueOf(level));
            volumeLevelLabel.setShadowLayer(4f, 0f, 1f, 0x66000000);
            Ui.applyFontBold(volumeLevelLabel);
        }
        if (volumeFill != null) {
            volumeFill.setLevel(level, max, muted);
            boolean covered = volumeFill.coversLabels();
            if (volumeLabel != null) {
                volumeLabel.setTextColor(covered ? Ui.ON_ACCENT : Ui.TEXT);
            }
            if (volumeLevelLabel != null) {
                volumeLevelLabel.setTextColor(covered ? Ui.ON_ACCENT : Ui.TEXT);
            }
            // Each chevron switches ink only when the liquid has actually reached it.
            if (volumeUpIcon != null) {
                volumeUpIcon.setColorFilter(
                        volumeFill.coversFraction(0.25f) ? Ui.ON_ACCENT : Ui.TEXT);
            }
            if (volumeDownIcon != null) {
                volumeDownIcon.setColorFilter(
                        volumeFill.coversFraction(0.75f) ? Ui.ON_ACCENT : Ui.TEXT);
            }
        }
    }

    // ---------------------------------------------------------------- pairing

    /** The TVs he has paired, plus the way to add another one. */
    private void showDeviceChooser() {
        final List<TvStore.Device> devices = store.devices();
        final List<String> labels = new ArrayList<String>();
        for (TvStore.Device device : devices) {
            String name = device.name == null || device.name.length() == 0 ? device.host : device.name;
            // A set saved before the app stored certificates has an address but no identity; say so
            // instead of pretending the entry is complete.
            labels.add(name + "  (" + device.host + ")"
                    + (device.identityKnown() ? "" : "  - pair again to identify it"));
        }
        labels.add("Pair a new TV...");

        new AlertDialog.Builder(this)
                .setTitle("Your TVs")
                .setItems(labels.toArray(new String[labels.size()]),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                if (which >= devices.size()) {
                                    openPairing();
                                    return;
                                }
                                TvStore.Device device = devices.get(which);
                                if (device.name != null && device.name.length() > 0
                                        && deviceLabel != null) {
                                    deviceLabel.setText(device.name);
                                }
                                // A deliberate pick clears a power-off stop and starts one loop.
                                connection.connect(device.host);
                            }
                        })
                .show();
    }

    private void openPairing() {
        startActivityForResult(new Intent(this, PairActivity.class), REQUEST_PAIR);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PAIR && resultCode == RESULT_OK && data != null) {
            String host = data.getStringExtra(PairActivity.EXTRA_HOST);
            String name = data.getStringExtra(PairActivity.EXTRA_NAME);
            CrashLog.log("pairing returned for " + host);
            if (name != null && deviceLabel != null) {
                deviceLabel.setText(name);
            }
            if (host != null) {
                connection.connect(host);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // A phone in a pocket must not keep opening connections to a TV that is off.
        try {
            connection.pause();
        } catch (Throwable ignored) {
            // leaving anyway
        }
    }

    /** Reads the TV's real MAC from the phone's neighbour table while it is reachable. */
    private void learnMac(final TvStore.Device device) {
        if (device == null) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String mac = com.sherook.tvremote.net.ArpTable.lookup(device.host);
                if (mac == null || mac.equals(device.mac)) {
                    return;
                }
                store.remember(device.withMac(mac, "network"));
                CrashLog.log("learned the TV MAC from the network: " + mac);
            }
        }, "tv-mac").start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Coming back to the app is not a request for text: the TV's next announcement is a
        // snapshot of whatever field it already has, and must not open the sheet.
        imePolicy.onSessionReady();
        try {
            connection.resume();
        } catch (Throwable ignored) {
            // nothing to resume
        }
        learnMac(store.lastDevice());
        if (builtRevision != com.sherook.tvremote.app.Appearance.revision()) {
            Ui.refresh(this);
            render();
        }
        online = isOnline();
        updateBanner();
    }

    private int builtRevision = com.sherook.tvremote.app.Appearance.revision();

    @Override
    protected void onDestroy() {
        super.onDestroy();
        connection.setListener(null);
        if (connectivity != null && networkCallback != null) {
            try {
                connectivity.unregisterNetworkCallback(networkCallback);
            } catch (Throwable ignored) {
                // already gone
            }
            networkCallback = null;
        }
        try {
            stopHostRefresh();
        } catch (Throwable ignored) {
            // going away anyway
        }
        // Only a real close ends the session. Being recreated or stopped must not kill the TV
        // connection out from under the screen that is about to come back.
        if (isFinishing()) {
            connection.disconnect();
        }
    }
}
