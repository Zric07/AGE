package com.example.engine.net;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public class GameServer {
    public interface Event {
        void happened(Member member);
    }

    public interface Listener {
        void received(Member from, String message);
    }

    public static final String ONLY_ROOM = "Spiel";

    private static final int MAX_LINE = 1024;

    private final List<Connection> waiting = new CopyOnWriteArrayList<>();
    private final Map<Connection, Member> members = new LinkedHashMap<>();
    private final Map<String, List<Member>> rooms = new LinkedHashMap<>();

    private String name;
    private boolean manyRooms = true;
    private int maxPlayers = 8;
    private boolean lan;
    private volatile int count;

    private Event joined;
    private Event left;
    private Listener listener;

    private volatile ServerSocket door;

    public GameServer(String name) {
        this.name = Text.word(name, "AGEJ");
    }

    public GameServer name(String name) {
        this.name = Text.word(name, "AGEJ");
        return this;
    }

    public GameServer rooms(boolean many) {
        manyRooms = many;
        return this;
    }

    public GameServer maxPlayers(int max) {
        maxPlayers = Math.max(max, 1);
        return this;
    }

    public GameServer lan(boolean announce) {
        lan = announce;
        return this;
    }

    public GameServer onJoin(Event event) {
        joined = event;
        return this;
    }

    public GameServer onLeave(Event event) {
        left = event;
        return this;
    }

    public GameServer onMessage(Listener listener) {
        this.listener = listener;
        return this;
    }

    public boolean start(int port) {
        if (running()) {
            return true;
        }

        ServerSocket open;

        try {
            open = new ServerSocket(port);
        } catch (IOException | IllegalArgumentException failure) {
            System.err.println("Server startet nicht: " + failure.getMessage());
            return false;
        }

        door = open;
        Connection.background("Server", () -> accept(open));

        if (lan) {
            Connection.background("Ankuendigung", () -> announce(open));
        }
        return true;
    }

    public void run() {
        while (running()) {
            update();

            try {
                Thread.sleep(10);
            } catch (InterruptedException stop) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    public boolean running() {
        ServerSocket open = door;
        return open != null && !open.isClosed();
    }

    public int port() {
        ServerSocket open = door;
        return open == null ? 0 : open.getLocalPort();
    }

    public String name() {
        return name;
    }

    public int players() {
        return count;
    }

    public List<Member> members() {
        return new ArrayList<>(members.values());
    }

    public List<Room> rooms() {
        List<Room> list = new ArrayList<>();

        for (Map.Entry<String, List<Member>> room : rooms.entrySet()) {
            list.add(new Room(room.getKey(), room.getValue().size(), maxPlayers));
        }
        return list;
    }

    public void send(String room, String message) {
        toRoom(room, null, "m server " + Text.line(message));
    }

    public void update() {
        for (Connection connection : waiting) {
            Member member = null;

            for (String line : connection.take()) {
                if (member == null) {
                    member = greet(connection, line);
                } else {
                    handle(member, line);
                }
            }

            if (member != null || !connection.open()) {
                waiting.remove(connection);
            }
        }

        for (Member member : new ArrayList<>(members.values())) {
            for (String line : member.connection.take()) {
                handle(member, line);
            }

            if (!member.connection.open()) {
                drop(member);
            }
        }

        count = members.size();
    }

    public void stop() {
        ServerSocket open = door;
        door = null;

        if (open != null) {
            try {
                open.close();
            } catch (IOException ignored) {
            }
        }

        for (Connection connection : waiting) {
            connection.close();
        }
        for (Member member : members.values()) {
            member.connection.close();
        }

        waiting.clear();
        members.clear();
        rooms.clear();
        count = 0;
    }

    private Member greet(Connection connection, String line) {
        String[] word = line.trim().split(" ", 3);

        if (word.length < 3 || !word[0].equals("hallo")) {
            return null;
        }

        String id = word[1];

        if (!id.matches("[0-9a-zA-Z]{1,16}") || id.equals("server") || taken(id)) {
            connection.send("denied Kennung ist ungueltig oder vergeben");
            connection.close();
            return null;
        }

        Member member = new Member(id, Text.word(word[2], "Spieler"), connection);
        members.put(connection, member);
        connection.send("welcome " + name + " " + (manyRooms ? 1 : 0));

        if (manyRooms) {
            sendRooms(member);
        } else {
            enter(member, ONLY_ROOM);
        }

        if (joined != null) {
            joined.happened(member);
        }
        return member;
    }

    private boolean taken(String id) {
        for (Member member : members.values()) {
            if (member.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    private void handle(Member member, String line) {
        if (line.length() > MAX_LINE) {
            return;
        }

        String[] word = line.trim().split(" ", 2);
        String rest = word.length > 1 ? word[1] : "";

        switch (word[0]) {
            case "rooms" -> sendRooms(member);
            case "enter" -> {
                if (manyRooms) {
                    enter(member, Text.word(rest, "Lobby"));
                } else {
                    member.connection.send("denied Dieser Server hat nur einen Raum");
                }
            }
            case "exit" -> {
                if (manyRooms) {
                    exit(member);
                    sendRooms(member);
                }
            }
            case "name" -> member.name = Text.word(rest, member.name);
            case "s" -> state(member, rest);
            case "m" -> {
                if (member.room != null) {
                    toRoom(member.room, member, "m " + member.id + " " + Text.line(rest));

                    if (listener != null) {
                        listener.received(member, rest);
                    }
                }
            }
            default -> {
            }
        }
    }

    private void state(Member member, String rest) {
        String[] word = rest.split(" ");

        if (member.room == null || word.length < 4) {
            return;
        }

        float x = Text.number(word[0]);
        float y = Text.number(word[1]);
        float z = Text.number(word[2]);
        float yaw = Text.number(word[3]);

        if (Float.isNaN(x) || Float.isNaN(y) || Float.isNaN(z) || Float.isNaN(yaw)) {
            return;
        }

        toRoom(member.room, member, String.format(Locale.ROOT, "s %s %s %.3f %.3f %.3f %.1f",
                member.id, member.name, x, y, z, yaw));
    }

    private void enter(Member member, String room) {
        List<Member> inside = rooms.get(room);

        if (room.equals(member.room)) {
            member.connection.send("joined " + room + " " + inside.get(0).id);
            return;
        }
        if (inside != null && inside.size() >= maxPlayers) {
            member.connection.send("denied Raum " + room + " ist voll");
            return;
        }

        exit(member);
        inside = rooms.computeIfAbsent(room, key -> new ArrayList<>());
        inside.add(member);
        member.room = room;
        member.connection.send("joined " + room + " " + inside.get(0).id);
    }

    private void exit(Member member) {
        String room = member.room;

        if (room == null) {
            return;
        }

        List<Member> inside = rooms.get(room);
        boolean wasLeader = inside.get(0) == member;

        inside.remove(member);
        member.room = null;

        if (inside.isEmpty()) {
            rooms.remove(room);
            return;
        }

        toRoom(room, null, "gone " + member.id);

        if (wasLeader) {
            toRoom(room, null, "leader " + inside.get(0).id);
        }
    }

    private void drop(Member member) {
        exit(member);
        members.remove(member.connection);
        member.connection.close();

        if (left != null) {
            left.happened(member);
        }
    }

    private void toRoom(String room, Member except, String line) {
        List<Member> inside = rooms.get(room);

        if (inside == null) {
            return;
        }

        for (Member member : inside) {
            if (member != except) {
                member.connection.send(line);
            }
        }
    }

    private void sendRooms(Member member) {
        StringBuilder line = new StringBuilder("rooms");

        for (Room room : rooms()) {
            line.append(' ').append(room.name).append(':').append(room.players).append(':').append(room.max);
        }
        member.connection.send(line.toString());
    }

    private void accept(ServerSocket open) {
        while (!open.isClosed()) {
            try {
                Connection connection = new Connection(open.accept());
                waiting.add(connection);

                if (open.isClosed()) {
                    waiting.remove(connection);
                    connection.close();
                }
            } catch (IOException failure) {
                if (!open.isClosed()) {
                    System.err.println("Server nimmt nicht an: " + failure.getMessage());
                }
            }
        }
    }

    private void announce(ServerSocket open) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);

            while (!open.isClosed()) {
                Lan.announce(socket, open.getLocalPort(), count, name);
                Thread.sleep(1000);
            }
        } catch (IOException | InterruptedException ignored) {
        }
    }
}
