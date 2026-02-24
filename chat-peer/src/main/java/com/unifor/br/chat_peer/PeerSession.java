package com.unifor.br.chat_peer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

public final class PeerSession {

    public interface Listener {
        void onMessage(PeerSession session, String rawLine);

        void onClosed(PeerSession session, IOException error);
    }

    private final Socket socket;
    private final BufferedReader in;
    private final PrintWriter out;
    private final Listener listener;
    private final BooleanSupplier canRun;
    private final AtomicBoolean active = new AtomicBoolean(true);
    private volatile String remoteName = "desconhecido";
    private volatile String endpointKey;

    public PeerSession(Socket socket, Listener listener, BooleanSupplier canRun) throws IOException {
        this.socket = socket;
        this.listener = listener;
        this.canRun = canRun;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
    }

    public void start() {
        new Thread(this::readLoop, "chat-peer-reader-" + socket.getPort()).start();
    }

    public void send(String payload) {
        if (active.get()) {
            out.println(payload);
        }
    }

    public boolean isActive() {
        return active.get();
    }

    public String getRemoteAddress() {
        return socket.getInetAddress().getHostAddress();
    }

    public String getRemoteName() {
        return remoteName;
    }

    public void setRemoteName(String remoteName) {
        this.remoteName = remoteName;
    }

    public String getEndpointKey() {
        return endpointKey;
    }

    public void setEndpointKey(String endpointKey) {
        this.endpointKey = endpointKey;
    }

    public void close() {
        CloseResult result = closeInternal();
        if (result.closed()) {
            listener.onClosed(this, result.error());
        }
    }

    private void readLoop() {
        IOException readError = null;
        try {
            String line;
            while (active.get() && canRun.getAsBoolean() && (line = in.readLine()) != null) {
                try {
                    listener.onMessage(this, line);
                } catch (RuntimeException ex) {
                    System.out.println("Mensagem invalida recebida de " + getRemoteAddress() + ": " + ex.getMessage());
                }
            }
        } catch (IOException e) {
            if (canRun.getAsBoolean()) {
                readError = e;
            }
        } finally {
            CloseResult result = closeInternal();
            if (result.closed()) {
                listener.onClosed(this, readError != null ? readError : result.error());
            }
        }
    }

    private CloseResult closeInternal() {
        if (!active.compareAndSet(true, false)) {
            return new CloseResult(false, null);
        }
        try {
            socket.close();
            return new CloseResult(true, null);
        } catch (IOException e) {
            return new CloseResult(true, e);
        }
    }

    private record CloseResult(boolean closed, IOException error) {
    }
}
