package com.example.engine.net;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import com.example.engine.math.Vertex;

public class Multiplayer {
    public interface Listener {
        void received(Peer from, String message);
    }

    private static final float SEND_STEP = 0.05f;
    private static final float TIMEOUT = 5.0f;

    private final GameServer server = new GameServer("AGEJ").lan(true);
    private final Client client = new Client();
    private final Lan search = new Lan();
    private final Map<String, Peer> peers = new LinkedHashMap<>();
    private final List<Room> rooms = new ArrayList<>();
    private final Peer serverPeer = new Peer("server");
    private final String id = newId();

    private String name = "Spieler";
    private String room;
    private String leader = "";
    private String serverName = "";
    private boolean manyRooms = true;
    private String notice = "";
    private Vertex position = new Vertex(0, 0, 0);
    private float yaw;
    private Listener listener;
    private float timer;

    public Multiplayer() {
        serverPeer.name = "Server";
    }

    public GameServer server() {
        return server;
    }

    public boolean host(int port) {
        if (running() || !server.start(port)) {
            return false;
        }
        if (!join("127.0.0.1", server.port())) {
            server.stop();
            return false;
        }
        return true;
    }

    public boolean join(String host, int port) {
        if (running() || !client.connect(host, port)) {
            return false;
        }

        client.send("hallo " + id + " " + name);
        return true;
    }

    public void leave() {
        client.close();
        server.stop();
        peers.clear();
        rooms.clear();
        room = null;
        leader = "";
        serverName = "";
        timer = 0.0f;
    }

    public boolean running() {
        return client.connected();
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
        this.name = Text.word(name, "Spieler");

        if (running()) {
            client.send("name " + this.name);
        }
        return this;
    }

    public String serverName() {
        return serverName;
    }

    public boolean singleRoom() {
        return !manyRooms;
    }

    public void enter(String room) {
        client.send("enter " + Text.word(room, "Lobby"));
    }

    public void exit() {
        client.send("exit");
        room = null;
        leader = "";
        peers.clear();
    }

    public String room() {
        return room;
    }

    public boolean inRoom() {
        return room != null;
    }

    public boolean leader() {
        return room != null && leader.equals(id);
    }

    public String leaderId() {
        return leader;
    }

    public void refreshRooms() {
        client.send("rooms");
    }

    public List<Room> rooms() {
        return new ArrayList<>(rooms);
    }

    public String takeNotice() {
        String text = notice;
        notice = "";
        return text;
    }

    public boolean search() {
        return search.start();
    }

    public void stopSearch() {
        search.stop();
    }

    public List<LanGame> found() {
        return search.found();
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
        if (inRoom()) {
            client.send("m " + Text.line(message));
        }
    }

    public List<Peer> peers() {
        return new ArrayList<>(peers.values());
    }

    public int count() {
        return peers.size();
    }

    public void update(float dt) {
        if (hosting()) {
            server.update();
        }
        if (!running()) {
            return;
        }

        timer += dt;

        if (timer >= SEND_STEP && inRoom()) {
            timer = 0.0f;
            client.send(String.format(Locale.ROOT, "s %.3f %.3f %.3f %.1f",
                    position.x, position.y, position.z, yaw));
        }

        for (String line : client.take()) {
            read(line);
        }

        for (Peer peer : peers.values()) {
            peer.advance(dt, SEND_STEP);
            peer.silence += dt;
        }

        peers.values().removeIf(peer -> peer.silence > TIMEOUT);
    }

    private void read(String line) {
        String[] word = line.trim().split(" ", 3);
        String rest = line.trim().indexOf(' ') < 0 ? "" : line.trim().substring(line.trim().indexOf(' ') + 1);

        switch (word[0]) {
            case "welcome" -> {
                serverName = word.length > 1 ? word[1] : "";
                manyRooms = word.length < 3 || !word[2].equals("0");
            }
            case "rooms" -> readRooms(rest);
            case "joined" -> {
                room = word.length > 1 ? word[1] : null;
                leader = word.length > 2 ? word[2] : "";
                peers.clear();
            }
            case "leader" -> leader = rest;
            case "denied" -> notice = rest;
            case "gone" -> peers.remove(rest);
            case "s" -> readState(rest.split(" "));
            case "m" -> readMessage(word);
            default -> {
            }
        }
    }

    private void readRooms(String rest) {
        rooms.clear();

        for (String entry : rest.split(" ")) {
            String[] part = entry.split(":");

            if (part.length == 3) {
                rooms.add(new Room(part[0], Text.whole(part[1], 0), Text.whole(part[2], 0)));
            }
        }
    }

    private void readState(String[] word) {
        if (word.length < 6 || word[0].equals(id)) {
            return;
        }

        float x = Text.number(word[2]);
        float y = Text.number(word[3]);
        float z = Text.number(word[4]);
        float turn = Text.number(word[5]);

        if (Float.isNaN(x) || Float.isNaN(y) || Float.isNaN(z) || Float.isNaN(turn)) {
            return;
        }

        Peer peer = peers.computeIfAbsent(word[0], Peer::new);

        peer.name = word[1];
        peer.room = room;
        peer.silence = 0.0f;
        peer.arrive(new Vertex(x, y, z), turn);
    }

    private void readMessage(String[] word) {
        if (word.length < 3 || listener == null) {
            return;
        }

        Peer from = word[1].equals("server") ? serverPeer : peers.get(word[1]);

        if (from == null) {
            from = new Peer(word[1]);
            from.room = room;
        }

        listener.received(from, word[2]);
    }

    private static String newId() {
        return Long.toHexString(new Random().nextLong() & 0xFFFFFFFFL);
    }
}
