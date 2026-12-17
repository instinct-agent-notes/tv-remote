package com.sherook.tvremote.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.sherook.tvremote.app.ActiveSession;
import com.sherook.tvremote.app.ProtocolLog;
import com.sherook.tvremote.app.TvStore;

/** The protocol log: what the app sent to the TV and what the TV answered. */
public class DiagnosticsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.refresh(this);
        String report = buildReport();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACKGROUND);
        int pad = Ui.dp(this, com.sherook.tvremote.app.LayoutSpec.CONTENT_PADDING_DP);
        Ui.applyPadding(root, com.sherook.tvremote.app.LayoutSpec.CONTENT_PADDING_DP, pad, pad);

        TextView title = new TextView(this);
        title.setText("Diagnostics");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(18);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        root.addView(title);

        TextView body = new TextView(this);
        body.setText(report);
        body.setTextColor(0xFFBBBBBB);
        body.setTextSize(10);
        body.setTypeface(Typeface.MONOSPACE);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollParams.topMargin = pad;
        root.addView(scroll, scrollParams);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER);

        Button copy = new Button(this);
        copy.setText("Copy");
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager clipboard =
                        (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("TV Remote diagnostics",
                            buildReport()));
                    Toast.makeText(DiagnosticsActivity.this, "Copied", Toast.LENGTH_SHORT).show();
                }
            }
        });
        buttons.addView(copy);

        Button share = new Button(this);
        share.setText("Share");
        share.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.putExtra(Intent.EXTRA_SUBJECT, "TV Remote diagnostics");
                intent.putExtra(Intent.EXTRA_TEXT, buildReport());
                startActivity(Intent.createChooser(intent, "Share diagnostics"));
            }
        });
        buttons.addView(share);

        Button testKeys = new Button(this);
        testKeys.setText("Test keys");
        testKeys.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testKeys();
            }
        });
        buttons.addView(testKeys);

        Button pair = new Button(this);
        pair.setText("Pair a TV");
        pair.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(DiagnosticsActivity.this, PairActivity.class));
                finish();
            }
        });
        buttons.addView(pair);
        root.addView(buttons);
        setContentView(root);
    }

    /**
     * Sends the same harmless key twice: once as a single press (direction 3) and once as a down and
     * an up (1 then 2). If one of them moves the selection on the TV, the log says which shape the
     * service accepts.
     */
    private void testKeys() {
        com.sherook.tvremote.app.TvConnection connection =
                ((com.sherook.tvremote.app.TvRemoteApp) getApplication()).connection();
        if (connection == null || connection.state() != com.sherook.tvremote.app.TvConnection.State.READY) {
            Toast.makeText(this, "Connect to the TV first", Toast.LENGTH_SHORT).show();
            return;
        }
        ProtocolLog.add("test: press direction 3");
        connection.send(com.sherook.tvremote.proto.KeyCodes.DPAD_DOWN, 3);
        try {
            Thread.sleep(900);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        ProtocolLog.add("test: down then up");
        connection.send(com.sherook.tvremote.proto.KeyCodes.DPAD_DOWN, 1);
        connection.send(com.sherook.tvremote.proto.KeyCodes.DPAD_DOWN, 2);
        Toast.makeText(this, "Sent two test presses. Watch the TV and share the log.",
                Toast.LENGTH_LONG).show();
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "unknown";
        }
    }

    private String buildReport() {
        TvStore store = new TvStore(this);
        String last = store.lastHost();
        StringBuilder builder = new StringBuilder();
        builder.append("TV Remote ").append(versionName()).append("\n");
        builder.append("Last TV: ").append(last == null ? "(none)" : last).append("\n\n");
        builder.append("Protocol events (newest last):\n");
        builder.append(ProtocolLog.snapshot());
        return builder.toString();
    }
}
