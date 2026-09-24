package com.example.engine.ai;

import java.util.Random;

public final class Shuffle extends Composite {
    private static final Random DICE = new Random();

    public Shuffle(Task... children) {
        super(children);
    }

    @Override
    protected void start(Brain brain) {
        number(brain, DICE.nextInt(children.size()));
    }

    @Override
    protected Status update(Brain brain, float dt) {
        int first = (int) number(brain);

        for (int i = step(brain); i < children.size(); i++) {
            Status status = children.get((first + i) % children.size()).run(brain, dt);

            if (status != Status.FAILURE) {
                step(brain, status == Status.RUNNING ? i : 0);
                return status;
            }
        }
        step(brain, 0);
        return Status.FAILURE;
    }
}
