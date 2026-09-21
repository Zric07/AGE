package com.example.engine.net;

public class Member {
    public final String id;
    public String name;
    public String room;

    final Connection connection;

    Member(String id, String name, Connection connection) {
        this.id = id;
        this.name = name;
        this.connection = connection;
    }

    public void send(String message) {
        connection.send("m server " + Text.line(message));
    }
}
