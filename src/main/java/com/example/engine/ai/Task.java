package com.example.engine.ai;

import java.util.List;

public abstract class Task {
    public String name;

    int slot;

    @SuppressWarnings("unchecked")
    public <T extends Task> T named(String name) {
        this.name = name;
        return (T) this;
    }

    public final Status run(Brain brain, float dt) {
        if (!brain.running[slot]) {
            brain.running[slot] = true;
            brain.step[slot] = 0;
            brain.clock[slot] = 0.0f;
            start(brain);
        }

        brain.clock[slot] += dt;
        brain.visits++;

        Status status = update(brain, dt);

        if (status != Status.RUNNING) {
            brain.running[slot] = false;
            stop(brain, status);
        } else {
            brain.active(this);
        }
        return status;
    }

    public final void halt(Brain brain) {
        if (brain.running[slot]) {
            brain.running[slot] = false;
            haltChildren(brain);
            stop(brain, Status.FAILURE);
        }
    }

    public boolean running(Brain brain) {
        return brain.running[slot];
    }

    protected void start(Brain brain) {
    }

    protected abstract Status update(Brain brain, float dt);

    protected void stop(Brain brain, Status result) {
    }

    protected void haltChildren(Brain brain) {
        for (Task child : children()) {
            child.halt(brain);
        }
    }

    protected List<Task> children() {
        return List.of();
    }

    protected final int step(Brain brain) {
        return brain.step[slot];
    }

    protected final void step(Brain brain, int value) {
        brain.step[slot] = value;
    }

    protected final float clock(Brain brain) {
        return brain.clock[slot];
    }

    protected final float number(Brain brain) {
        return brain.value[slot];
    }

    protected final void number(Brain brain, float value) {
        brain.value[slot] = value;
    }

    public String label() {
        return name != null ? name : getClass().getSimpleName();
    }
}
