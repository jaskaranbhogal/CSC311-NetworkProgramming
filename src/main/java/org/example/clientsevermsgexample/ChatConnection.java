package org.example.clientsevermsgexample;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

final class ChatConnection implements AutoCloseable {
    static final int PORT = 6667;
    private static final InetAddress HOST = InetAddress.getLoopbackAddress();
    private final Consumer<String> received;
    private final Consumer<String> sent;
    private final Consumer<String> status;
    private final Consumer<Boolean> ready;
    private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "chat-sender");
        thread.setDaemon(true);
        return thread;
    });
    private volatile boolean closed;
    private Thread receiverThread;
    private ServerSocket listener;
    private Socket socket;
    private volatile DataOutputStream output;

    ChatConnection(Consumer<String> received, Consumer<String> sent,
                   Consumer<String> status, Consumer<Boolean> ready) {
        this.received = received;
        this.sent = sent;
        this.status = status;
        this.ready = ready;
    }

    synchronized void start(boolean server) {
        if (closed || receiverThread != null) return;
        receiverThread = new Thread(() -> run(server), "chat-receiver");
        receiverThread.setDaemon(true);
        receiverThread.start();
    }

    private void run(boolean server) {
        try {
            Socket peer;
            if (server) {
                try (ServerSocket serverSocket = new ServerSocket()) {
                    synchronized (this) {
                        if (closed) return;
                        listener = serverSocket;
                    }
                    serverSocket.setReuseAddress(true);
                    serverSocket.bind(new InetSocketAddress(HOST, PORT));
                    status.accept("Waiting for User 1...");
                    peer = serverSocket.accept();
                }
            } else {
                peer = connectWithRetry();
                if (peer == null) return;
            }
            synchronized (this) {
                if (closed) {
                    peer.close();
                    return;
                }
                socket = peer;
            }
            DataInputStream input = new DataInputStream(peer.getInputStream());
            output = new DataOutputStream(peer.getOutputStream());
            status.accept("Connected on localhost");
            ready.accept(true);
            while (!closed) received.accept(input.readUTF());
        } catch (EOFException e) {
            if (!closed) status.accept("Other user disconnected.");
        } catch (IOException e) {
            if (!closed) status.accept("Connection error: " + e.getMessage());
        } finally {
            close();
            ready.accept(false);
        }
    }

    private Socket connectWithRetry() throws IOException {
        while (!closed) {
            Socket attempt = new Socket();
            synchronized (this) {
                if (closed) {
                    attempt.close();
                    return null;
                }
                socket = attempt;
            }

            try {
                attempt.connect(new InetSocketAddress(HOST, PORT), 1000);
                return attempt;
            } catch (ConnectException | java.net.SocketTimeoutException e) {
                attempt.close();
                if (closed) return null;
                status.accept("Waiting for User 2... Retrying automatically");
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            } catch (IOException e) {
                attempt.close();
                throw e;
            }
        }
        return null;
    }

    void send(String message) {
        if (closed || output == null) return;
        try {
            sender.execute(() -> {
                try {
                    output.writeUTF(message);
                    output.flush();
                    sent.accept(message);
                } catch (IOException e) {
                    if (!closed) status.accept("Send failed: " + e.getMessage());
                    close();
                }
            });
        } catch (RejectedExecutionException ignored) {
            // The connection closed before the message could be queued.
        }
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        sender.shutdownNow();
        if (receiverThread != null && receiverThread != Thread.currentThread()) {
            receiverThread.interrupt();
        }
        try {
            if (listener != null) listener.close();
        } catch (IOException ignored) { }
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) { }
    }
}
