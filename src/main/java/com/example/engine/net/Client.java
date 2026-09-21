package com.example.engine.net;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;

public class Client {
    private static final int TIMEOUT = 1500;

    private Connection connection;

    public boolean connect(String host, int port) {
        if (connected()) {
            return true;
        }

        Socket socket = new Socket();

        try {
            socket.connect(new InetSocketAddress(host, port), TIMEOUT);
            connection = new Connection(socket);
            return true;
        } catch (IOException | IllegalArgumentException failure) {
            System.err.println("Keine Verbindung zu " + host + ":" + port + " (" + failure.getMessage() + ")");
            close(socket);
            return false;
        }
    }

    public boolean connected() {
        return connection != null && connection.open();
    }

    public void send(String message) {
        if (connection != null) {
            connection.send(message);
        }
    }

    public List<String> take() {
        return connection == null ? List.of() : connection.take();
    }

    public void close() {
        if (connection != null) {
            connection.close();
            connection = null;
        }
    }

    private static void close(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}
