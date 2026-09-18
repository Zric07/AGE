package com.example.net;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import com.example.math.Vertex;

public class Multiplayer {
    public interface Listener {
        void received(Peer from, String message);
    }

    public float sendStep = 0.05f;
    public float timeout = 5.0f;

    private final Server server = new Server();
    private final Client client = new Client();
    private final Map<String, Peer> peers = new LinkedHashMap<>();

    private final String id = newId();

    private String name = "Spieler";
    private String room = "Lobby";
    private Vertex position = new Vertex(0, 0, 0);
    private float yaw;
    private Listener listener;
    private float timer;

    public boolean host(int port) {
        return !running() && server.start(port);
    }

    public boolean join(String host, int port) {
        return !running() && client.connect(host, port);
    }

    public void leave() {
        client.close();
        server.stop();
        peers.clear();
        timer = 0.0f;
    }

    public boolean running() {
        return server.running() || client.connected();
    }

    public boolean hosting() {
        return server.running();
    }

    public int port() {
        return server.port();
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Multiplayer name(String name) {
        this.name = name == null || name.isBlank() ? "Spieler" : word(name);
        return this;
    }

    public String room() {
        return room;
    }

    public Multiplayer room(String room) {
        this.room = room == null || room.isBlank() ? "Lobby" : word(room);
        peers.clear();
        return this;
    }

    public List<String> rooms() {
        List<String> names = new ArrayList<>();

        names.add(room);

        for (Peer peer : peers.values()) {
            if (!names.contains(peer.room)) {
                names.add(peer.room);
            }
        }

        return names;
    }

    public List<Peer> everyone() {
        return new ArrayList<>(peers.values());
    }

    public Multiplayer onMessage(Listener listener) {
        this.listener = listener;
        return this;
    }

    public void position(Vertex position) {
        this.position = position;
    }

    public void look(float yaw) {
        this.yaw = yaw;
    }

    public void send(String message) {
        deliver("m " + id + " " + room + " " + line(message));
    }

    private static String word(String text) {
        return text.trim().replaceAll("\\s+", "_");
    }

    private static String line(String text) {
        return text.replaceAll("[\\n\\r\\u000B\\u000C\\u0085\\u2028\\u2029]", " ");
    }

    public List<Peer> peers() {
        List<Peer> here = new ArrayList<>();

        for (Peer peer : peers.values()) {
            if (peer.room.equals(room)) {
                here.add(peer);
            }
        }

        return here;
    }

    public Peer peer(String id) {
        return peers.get(id);
    }

    public int count() {
        return peers().size();
    }

    public int total() {
        return peers.size();
    }

    public void update(float dt) {
        if (!running()) {
            return;
        }

        timer += dt;

        if (timer >= sendStep) {
            timer = 0.0f;
            deliver(String.format(Locale.ROOT, "s %s %s %s %.3f %.3f %.3f %.1f",
                    id, room, name, position.x, position.y, position.z, yaw));
        }

        for (String line : client.take()) {
            read(line);
        }

        for (String line : server.take()) {
            read(line);
            server.send(line);
        }

        for (Peer peer : peers.values()) {
            peer.advance(dt, sendStep);
        }

        forget(dt);
    }

    private void deliver(String line) {
        client.send(line);
        server.send(line);
    }

    private void read(String line) {
        String[] word = line.trim().split("\\s+");

        boolean state = word.length >= 7 && word[0].equals("s");
        boolean chat = word.length >= 4 && word[0].equals("m");

        if ((!state && !chat) || word[1].equals(id)) {
            return;
        }

        Peer peer = peers.get(word[1]);

        if (peer == null) {
            peer = new Peer(word[1]);
            peers.put(peer.id, peer);
        }

        peer.silence = 0.0f;

        if (state) {
            peer.room = word[2];
            peer.name = word[3];

            peer.arrive(new Vertex(number(word[4]), number(word[5]), number(word[6])),
                    word.length >= 8 ? number(word[7]) : peer.yaw);
        } else {
            peer.room = word[2];

            if (listener != null && peer.room.equals(room)) {
                listener.received(peer, rest(word, 3));
            }
        }
    }

    private void forget(float dt) {
        Iterator<Peer> walk = peers.values().iterator();

        while (walk.hasNext()) {
            Peer peer = walk.next();
            peer.silence += dt;

            if (peer.silence > timeout) {
                walk.remove();
            }
        }
    }

    private static String rest(String[] word, int from) {
        StringBuilder text = new StringBuilder();

        for (int i = from; i < word.length; i++) {
            if (i > from) {
                text.append(' ');
            }
            text.append(word[i]);
        }

        return text.toString();
    }

    private static float number(String text) {
        try {
            return Float.parseFloat(text);
        } catch (NumberFormatException failure) {
            return 0.0f;
        }
    }

    private static String newId() {
        return Long.toHexString(new Random().nextLong() & 0xFFFFFFFFL);
    }
}
