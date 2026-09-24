package com.example.engine.ai;

public final class Sequence extends Composite {
    public Sequence(Task... children) {
        super(children);
    }

    @Override
    protected Status update(Brain brain, float dt) {
        int resume = step(brain);

        for (int i = 0; i < children.size(); i++) {
            Task child = children.get(i);

            if (i < resume && !(child instanceof Condition)) {
                continue;
            }

            Status status = child.run(brain, dt);

            if (status == Status.SUCCESS) {
                continue;
            }
            if (status == Status.FAILURE && i < resume) {
                children.get(resume).halt(brain);
            }

            step(brain, status == Status.RUNNING ? i : 0);
            return status;
        }
        step(brain, 0);
        return Status.SUCCESS;
    }
}
