package com.example.engine.ai;

public final class Limit extends Decorator {
    private final float seconds;

    public Limit(float seconds, Task child) {
        super(child);
        this.seconds = seconds;
    }

    @Override
    protected Status update(Brain brain, float dt) {
        if (clock(brain) > seconds) {
            child.halt(brain);
            return Status.FAILURE;
        }
        return child.run(brain, dt);
    }
}
