package com.example.engine.net;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class Lan {
    static final int PORT = 7778;

    private static final String TAG = "AGEJ";
    private static final long FORGET = 3000;

    private final Map<String, LanGame> games = new ConcurrentHashMap<>();
    private volatile DatagramSocket listening;

    static void announce(DatagramSocket socket, int port, int players, String name) {
        byte[] data = (TAG + " " + port + " " + players + " " + name).getBytes(StandardCharsets.UTF_8);

        for (String target : new String[] { "255.255.255.255", "127.0.0.1" }) {
            try {
                socket.send(new DatagramPacket(data, data.length, InetAddress.getByName(target), PORT));
            } catch (IOException ignored) {
            }
        }
    }

    boolean start() {
        if (listening != null) {
            return true;
        }

        try {
            DatagramSocket socket = new DatagramSocket(null);
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(PORT));
            listening = socket;
            Connection.background("Netzsuche", () -> listen(socket));
            return true;
        } catch (IOException failure) {
            System.err.println("Netzsuche startet nicht: " + failure.getMessage());
            return false;
        }
    }

    void stop() {
        DatagramSocket socket = listening;
        listening = null;
        games.clear();

        if (socket != null) {
            socket.close();
        }
    }

    List<LanGame> found() {
        long now = System.currentTimeMillis();
        List<LanGame> list = new ArrayList<>();

        games.values().removeIf(game -> now - game.seen > FORGET);
        list.addAll(games.values());
        list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return list;
    }

    private void listen(DatagramSocket socket) {
        byte[] buffer = new byte[512];

        while (!socket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                read(new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8),
                        packet.getAddress().getHostAddress());
            } catch (IOException ignored) {
            }
        }
    }

    private void read(String text, String address) {
        String[] word = text.trim().split(" ", 4);

        if (word.length < 4 || !word[0].equals(TAG)) {
            return;
        }

        int port = Text.whole(word[1], -1);

        if (port <= 0) {
            return;
        }

        String key = word[3] + ":" + port;
        LanGame known = games.get(key);

        if (known != null && !known.address.startsWith("127.") && address.startsWith("127.")) {
            address = known.address;
        }
        games.put(key, new LanGame(word[3], address, port, Text.whole(word[2], 0)));
    }
}
