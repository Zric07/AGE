package com.example.engine.ai;

public final class Succeed extends Decorator {
    public Succeed(Task child) {
        super(child);
    }

    @Override
    protected Status update(Brain brain, float dt) {
        return child.run(brain, dt) == Status.RUNNING ? Status.RUNNING : Status.SUCCESS;
    }
}
