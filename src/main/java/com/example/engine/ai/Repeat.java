package com.example.engine.ai;

public final class Repeat extends Decorator {
    public enum Mode { REPEAT, UNTIL_FAILURE, RETRY }

    private final int times;
    private final Mode mode;

    public Repeat(int times, Mode mode, Task child) {
        super(child);
        this.times = times;
        this.mode = mode;
    }

    @Override
    protected Status update(Brain brain, float dt) {
        Status status = child.run(brain, dt);

        if (status == Status.RUNNING) {
            return status;
        }

        switch (mode) {
            case UNTIL_FAILURE:
                if (status == Status.FAILURE) {
                    return Status.SUCCESS;
                }
                break;
            case RETRY:
                if (status == Status.SUCCESS) {
                    return Status.SUCCESS;
                }
                break;
            default:
                if (status == Status.FAILURE) {
                    return Status.FAILURE;
                }
                break;
        }

        step(brain, step(brain) + 1);

        if (times > 0 && step(brain) >= times) {
            return mode == Mode.RETRY ? Status.FAILURE : Status.SUCCESS;
        }
        return Status.RUNNING;
    }
}
