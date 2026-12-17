package com.sherook.tvremote.app;

import android.content.Context;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.Locale;

/**
 * Keeps the last few dozen state transitions in memory and writes the full stack trace of an
 * uncaught exception to a file, so a crash on someone else's phone can be read and sent back without
 * a cable.
 */
public final class CrashLog {
    private static final String TAG = "TvRemote";
    private static final String FILE_NAME = "last-crash.txt";
    private static final int RING_SIZE = 120;

    private static final Deque<String> RING = new ArrayDeque<String>();
    private static Context appContext;

    private CrashLog() {
    }

    public static synchronized void install(Context context) {
        appContext = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                write(thread, error);
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                }
            }
        });
        log("app started");
    }

    /** Records a state transition. Cheap enough to call from any thread. */
    public static synchronized void log(String message) {
        String stamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
        RING.addLast(stamp + "  " + message);
        while (RING.size() > RING_SIZE) {
            RING.removeFirst();
        }
        Log.i(TAG, message);
    }

    public static synchronized String ring() {
        StringBuilder builder = new StringBuilder();
        for (String line : RING) {
            builder.append(line).append('\n');
        }
        return builder.toString();
    }

    private static synchronized void write(Thread thread, Throwable error) {
        if (appContext == null) {
            return;
        }
        StringWriter stack = new StringWriter();
        error.printStackTrace(new PrintWriter(stack));
        String report = "When: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())
                + "\nThread: " + thread.getName()
                + "\n\nState transitions:\n" + ring()
                + "\nStack trace:\n" + stack;
        try {
            FileOutputStream out = new FileOutputStream(new File(appContext.getFilesDir(), FILE_NAME));
            try {
                out.write(report.getBytes("UTF-8"));
                out.getFD().sync();
            } finally {
                out.close();
            }
        } catch (IOException e) {
            Log.e(TAG, "could not save the crash report", e);
        }
    }

    /** Returns the last crash report, or null when there is none. */
    public static String lastReport(Context context) {
        File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
        if (!file.exists()) {
            return null;
        }
        try {
            FileInputStream in = new FileInputStream(file);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                }
                return out.toString("UTF-8");
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return null;
        }
    }

    public static void clear(Context context) {
        File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
        if (file.exists()) {
            file.delete();
        }
    }
}
