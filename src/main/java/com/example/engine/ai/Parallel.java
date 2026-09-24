package com.example.engine.ai;

public final class Parallel extends Composite {
    private final int needed;

    public Parallel(int needed, Task... children) {
        super(children);
        this.needed = Math.max(1, Math.min(needed, children.length));
    }

    @Override
    protected Status update(Brain brain, float dt) {
        int won = 0;
        int lost = 0;

        for (Task child : children) {
            Status status = child.run(brain, dt);

            if (status == Status.SUCCESS) {
                won++;
            } else if (status == Status.FAILURE) {
                lost++;
            }
        }

        if (won >= needed) {
            haltChildren(brain);
            return Status.SUCCESS;
        }
        if (lost > children.size() - needed) {
            haltChildren(brain);
            return Status.FAILURE;
        }
        return Status.RUNNING;
    }
}
