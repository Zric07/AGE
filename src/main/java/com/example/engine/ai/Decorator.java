package com.example.engine.ai;

import java.util.List;

public abstract class Decorator extends Task {
    protected final Task child;

    protected Decorator(Task child) {
        this.child = child;
    }

    @Override
    protected List<Task> children() {
        return List.of(child);
    }
}
