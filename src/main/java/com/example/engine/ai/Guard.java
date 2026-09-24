package com.example.engine.ai;

public final class Guard extends Decorator {
    private final Condition.Test test;

    public Guard(Condition.Test test, Task child) {
        super(child);
        this.test = test;
    }

    @Override
    protected Status update(Brain brain, float dt) {
        if (!test.holds(brain)) {
            child.halt(brain);
            return Status.FAILURE;
        }
        return child.run(brain, dt);
    }
}
