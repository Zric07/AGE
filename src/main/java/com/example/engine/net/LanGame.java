package com.example.engine.net;

public class LanGame {
    public final String name;
    public final String address;
    public final int port;
    public final int players;

    final long seen = System.currentTimeMillis();

    LanGame(String name, String address, int port, int players) {
        this.name = name;
        this.address = address;
        this.port = port;
        this.players = players;
    }

    @Override
    public String toString() {
        return name + " (" + address + ":" + port + ", " + players + " Spieler)";
    }
}
