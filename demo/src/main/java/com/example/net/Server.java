package com.example.net;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Closeable;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

public class Server {
    private final List<Socket> sockets = new CopyOnWriteArrayList<>();
    private final List<PrintWriter> writers = new CopyOnWriteArrayList<>();
    private final ConcurrentLinkedQueue<String> inbox = new ConcurrentLinkedQueue<>();

    private ServerSocket door;
    private Thread thread;
    private volatile boolean running;

    public boolean start(int port) {
        if (running) {
            return true;
        }

        try {
            door = new ServerSocket(port);
        } catch (IOException failure) {
            System.err.println("Server startet nicht: " + failure.getMessage());
            return false;
        }

        running = true;
        thread = new Thread(this::accept, "Server");
        thread.setDaemon(true);
        thread.start();

        return true;
    }

    public boolean running() {
        return running;
    }

    public int port() {
        return door == null ? 0 : door.getLocalPort();
    }

    public int clients() {
        return writers.size();
    }

    public void send(String message) {
        for (PrintWriter writer : writers) {
            writer.println(message);
            writer.flush();
        }
    }

    public List<String> take() {
        List<String> messages = new ArrayList<>();
        String message;

        while ((message = inbox.poll()) != null) {
            messages.add(message);
        }

        return messages;
    }

    public void stop() {
        running = false;

        close(door);
        door = null;

        for (Socket socket : sockets) {
            close(socket);
        }

        sockets.clear();
        writers.clear();
        inbox.clear();
        thread = null;
    }

    private void accept() {
        while (running) {
            try {
                Socket socket = door.accept();
                socket.setTcpNoDelay(true);

                PrintWriter writer = new PrintWriter(
                        new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

                sockets.add(socket);
                writers.add(writer);

                Thread reader = new Thread(() -> listen(socket, writer), "Serverleitung");
                reader.setDaemon(true);
                reader.start();
            } catch (IOException failure) {
                if (!running || door == null || door.isClosed()) {
                    return;
                }
                System.err.println("Server nimmt nicht an: " + failure.getMessage());
            } catch (RuntimeException failure) {
                return;
            }
        }
    }

    private void listen(Socket socket, PrintWriter writer) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {

            String line;

            while (running && (line = reader.readLine()) != null) {
                inbox.add(line);
            }
        } catch (IOException ignored) {
        } finally {
            sockets.remove(socket);
            writers.remove(writer);
            close(socket);
        }
    }

    private static void close(Closeable target) {
        if (target == null) {
            return;
        }

        try {
            target.close();
        } catch (IOException ignored) {
        }
    }
}
