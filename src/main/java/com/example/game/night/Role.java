package com.example.game.night;

public enum Role {
    SURVIVOR,
    MONSTER;

    public String label() {
        return this == MONSTER ? "Monster" : "Ueberlebender";
    }
}
