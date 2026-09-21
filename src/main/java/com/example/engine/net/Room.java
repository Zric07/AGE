package com.example.engine.net;

public class Room {
    public final String name;
    public final int players;
    public final int max;

    public Room(String name, int players, int max) {
        this.name = name;
        this.players = players;
        this.max = max;
    }

    public boolean full() {
        return players >= max;
    }

    @Override
    public String toString() {
        return name + " (" + players + "/" + max + ")";
    }
}
