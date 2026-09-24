package com.example.engine.ai;

public final class Selector extends Composite {
    public Selector(Task... children) {
        super(children);
    }

    @Override
    protected Status update(Brain brain, float dt) {
        for (int i = step(brain); i < children.size(); i++) {
            Status status = children.get(i).run(brain, dt);

            if (status != Status.FAILURE) {
                step(brain, status == Status.RUNNING ? i : 0);
                return status;
            }
        }
        step(brain, 0);
        return Status.FAILURE;
    }
}
