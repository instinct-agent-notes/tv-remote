package com.sherook.tvremote.app;

import com.sherook.tvremote.net.Identity;
import com.sherook.tvremote.net.RemoteClient;

import java.io.IOException;

/** Adapts the protocol client to {@link TvConnection.Session}. */
public final class RemoteClientSession implements TvConnection.Session {
    private final RemoteClient client;

    public RemoteClientSession(String host, Identity identity, final TvConnection connection,
            String expectedFingerprint,
            com.sherook.tvremote.net.Tls.FingerprintRecorder recorder) {
        this.client = new RemoteClient(host, identity, new RemoteClient.Listener() {
            @Override
            public void onReady(RemoteClient.DeviceInfo device) {
                connection.markReady(RemoteClientSession.this);
            }

            @Override
            public void onVolume(int level, int max, boolean muted) {
                connection.onVolume(level, max, muted);
            }

            @Override
            public void onPower(boolean on) {
            }

            @Override
            public void onBooting() {
                connection.noteBooting();
            }

            @Override
            public void onDisconnected(Throwable cause) {
                connection.markLost(RemoteClientSession.this, TvConnection.plainFor(cause));
            }
        });
        client.setExpectedFingerprint(expectedFingerprint, recorder);
        client.setImeListener(new RemoteClient.ImeListener() {
            @Override
            public void onTextField(boolean focused, String label, String value,
                    boolean showRequest) {
                connection.onTextField(focused, label, value, showRequest);
            }
        });
    }

    @Override
    public void connect() throws IOException {
        client.connect();
    }

    @Override
    public void sendText(String text) throws IOException {
        client.sendText(text);
    }

    @Override
    public void typeText(String text) throws IOException {
        client.typeCharacter(text);
    }

    @Override
    public void requestPowerOnBoot() {
        client.requestPowerOnBoot();
    }

    @Override
    public boolean imeAvailable() {
        return client.supportsIme();
    }

    @Override
    public void sendKey(int keyCode) throws IOException {
        client.sendKey(keyCode);
    }

    @Override
    public void sendKey(int keyCode, int direction) throws IOException {
        client.sendKey(keyCode, direction);
    }

    @Override
    public void close() {
        client.close();
    }
}
