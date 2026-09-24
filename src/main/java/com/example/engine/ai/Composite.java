package com.example.engine.ai;

import java.util.List;

public abstract class Composite extends Task {
    protected final List<Task> children;

    protected Composite(Task... children) {
        this.children = List.of(children);
    }

    @Override
    protected List<Task> children() {
        return children;
    }
}
