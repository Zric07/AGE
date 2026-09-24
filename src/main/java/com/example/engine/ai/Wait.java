package com.example.engine.ai;

import java.util.Random;

public final class Wait extends Task {
    private static final Random DICE = new Random();

    private final float shortest;
    private final float longest;

    public Wait(float shortest, float longest) {
        this.shortest = shortest;
        this.longest = Math.max(shortest, longest);
    }

    @Override
    protected void start(Brain brain) {
        number(brain, shortest + DICE.nextFloat() * (longest - shortest));
    }

    @Override
    protected Status update(Brain brain, float dt) {
        return clock(brain) >= number(brain) ? Status.SUCCESS : Status.RUNNING;
    }
}
