package com.example.night;

public enum Role {
    SURVIVOR,
    MONSTER;

    public String label() {
        return this == MONSTER ? "Monster" : "Ueberlebender";
    }
}
