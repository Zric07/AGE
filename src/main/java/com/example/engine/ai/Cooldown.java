package com.example.engine.ai;

public final class Cooldown extends Decorator {
    private final float seconds;

    public Cooldown(float seconds, Task child) {
        super(child);
        this.seconds = seconds;
    }

    @Override
    protected Status update(Brain brain, float dt) {
        if (!child.running(brain) && brain.age() < brain.ready[slot]) {
            return Status.FAILURE;
        }

        Status status = child.run(brain, dt);

        if (status != Status.RUNNING) {
            brain.ready[slot] = brain.age() + seconds;
        }
        return status;
    }
}
