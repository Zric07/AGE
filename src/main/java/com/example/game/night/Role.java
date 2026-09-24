package com.example.game.night;

import com.example.engine.ui.Language;

public enum Role {
    SURVIVOR,
    MONSTER;

    public String label() {
        return Language.text(this == MONSTER ? "rolle.monster" : "rolle.mensch");
    }
}
