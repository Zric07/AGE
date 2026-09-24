package com.example.engine.ai;

public final class Invert extends Decorator {
    public Invert(Task child) {
        super(child);
    }

    @Override
    protected Status update(Brain brain, float dt) {
        Status status = child.run(brain, dt);

        if (status == Status.RUNNING) {
            return status;
        }
        return status == Status.SUCCESS ? Status.FAILURE : Status.SUCCESS;
    }
}
