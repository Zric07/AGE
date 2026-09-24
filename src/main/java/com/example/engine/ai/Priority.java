package com.example.engine.ai;

public final class Priority extends Composite {
    public Priority(Task... children) {
        super(children);
    }

    @Override
    protected Status update(Brain brain, float dt) {
        for (int i = 0; i < children.size(); i++) {
            Status status = children.get(i).run(brain, dt);

            if (status != Status.FAILURE) {
                for (int k = i + 1; k < children.size(); k++) {
                    children.get(k).halt(brain);
                }
                return status;
            }
        }
        return Status.FAILURE;
    }
}
