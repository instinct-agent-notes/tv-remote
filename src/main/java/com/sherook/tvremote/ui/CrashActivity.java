package com.sherook.tvremote.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.sherook.tvremote.app.CrashLog;

/** Shows the last crash report with Copy and Share, so it can be sent without a cable. */
public class CrashActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.refresh(this);
        final String report = CrashLog.lastReport(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACKGROUND);
        int pad = Ui.dp(this, com.sherook.tvremote.app.LayoutSpec.SIDE_PADDING_DP);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("TV Remote stopped last time");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(18);
        root.addView(title);

        TextView body = new TextView(this);
        body.setText(report == null ? "No crash report was saved." : report);
        body.setTextColor(0xFFBBBBBB);
        body.setTextSize(11);
        body.setTypeface(android.graphics.Typeface.MONOSPACE);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollParams.topMargin = pad;
        root.addView(scroll, scrollParams);
        body.setMovementMethod(new ScrollingMovementMethod());

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER);
        buttons.setPadding(0, pad, 0, 0);

        Button copy = new Button(this);
        copy.setText("Copy");
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager clipboard =
                        (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("TV Remote crash", report));
                    Toast.makeText(CrashActivity.this, "Copied", Toast.LENGTH_SHORT).show();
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
                intent.putExtra(Intent.EXTRA_SUBJECT, "TV Remote crash report");
                intent.putExtra(Intent.EXTRA_TEXT, report);
                startActivity(Intent.createChooser(intent, "Share crash report"));
            }
        });
        buttons.addView(share);

        Button close = new Button(this);
        close.setText("Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CrashLog.clear(CrashActivity.this);
                finish();
            }
        });
        buttons.addView(close);
        root.addView(buttons);
        setContentView(root);
    }
}
