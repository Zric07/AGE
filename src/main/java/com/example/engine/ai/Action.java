package com.example.engine.ai;

public final class Action extends Task {
    public interface Work {
        Status act(Brain brain, float dt);
    }

    public interface Begin {
        void begin(Brain brain);
    }

    private final Work work;
    private final Begin begin;

    public Action(Begin begin, Work work) {
        this.begin = begin;
        this.work = work;
    }

    @Override
    protected void start(Brain brain) {
        if (begin != null) {
            begin.begin(brain);
        }
    }

    @Override
    protected Status update(Brain brain, float dt) {
        return work.act(brain, dt);
    }
}
