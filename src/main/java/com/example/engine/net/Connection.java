package com.example.engine.net;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

final class Connection {
    private final Socket socket;
    private final PrintWriter writer;
    private final BufferedReader reader;
    private final ConcurrentLinkedQueue<String> inbox = new ConcurrentLinkedQueue<>();

    Connection(Socket socket) throws IOException {
        this.socket = socket;

        try {
            socket.setTcpNoDelay(true);
            writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        } catch (IOException failure) {
            close();
            throw failure;
        }

        background("Leitung", this::listen);
    }

    static void background(String name, Runnable work) {
        Thread thread = new Thread(work, name);
        thread.setDaemon(true);
        thread.start();
    }

    boolean open() {
        return !socket.isClosed();
    }

    void send(String line) {
        writer.println(line);
    }

    List<String> take() {
        List<String> lines = new ArrayList<>();
        String line;

        while ((line = inbox.poll()) != null) {
            lines.add(line);
        }

        return lines;
    }

    void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private void listen() {
        try {
            String line;

            while ((line = reader.readLine()) != null) {
                inbox.add(line);
            }
        } catch (IOException ignored) {
        } finally {
            close();
        }
    }
}
