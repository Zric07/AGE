package com.example.engine.ai;

public final class Condition extends Task {
    public interface Test {
        boolean holds(Brain brain);
    }

    private final Test test;

    public Condition(Test test) {
        this.test = test;
    }

    @Override
    protected Status update(Brain brain, float dt) {
        return test.holds(brain) ? Status.SUCCESS : Status.FAILURE;
    }
}
