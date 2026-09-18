package com.example.net;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

public class Client {
    private static final int TIMEOUT = 1500;

    private final ConcurrentLinkedQueue<String> inbox = new ConcurrentLinkedQueue<>();

    private Socket socket;
    private PrintWriter writer;
    private Thread thread;
    private volatile boolean running;

    public boolean connect(String host, int port) {
        if (running) {
            return true;
        }

        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), TIMEOUT);
            socket.setTcpNoDelay(true);

            writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        } catch (IOException failure) {
            System.err.println("Keine Verbindung zu " + host + ":" + port + " (" + failure.getMessage() + ")");
            socket = null;
            writer = null;
            return false;
        }

        running = true;
        thread = new Thread(this::listen, "Mitspieler");
        thread.setDaemon(true);
        thread.start();

        return true;
    }

    public boolean connected() {
        return running;
    }

    public void send(String message) {
        if (writer == null) {
            return;
        }

        writer.println(message);
        writer.flush();
    }

    public List<String> take() {
        List<String> messages = new ArrayList<>();
        String message;

        while ((message = inbox.poll()) != null) {
            messages.add(message);
        }

        return messages;
    }

    public void close() {
        running = false;

        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }

        socket = null;
        writer = null;
        thread = null;
        inbox.clear();
    }

    private void listen() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {

            String line;

            while (running && (line = reader.readLine()) != null) {
                inbox.add(line);
            }
        } catch (IOException ignored) {
        } finally {
            running = false;
        }
    }
}
