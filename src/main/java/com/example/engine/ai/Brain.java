package com.example.engine.ai;

import java.util.ArrayList;
import java.util.List;

public final class Brain {
    public final Tree tree;
    public final Blackboard memory = new Blackboard();
    public final Object owner;

    final boolean[] running;
    final int[] step;
    final float[] clock;
    final float[] value;
    final float[] ready;
    int visits;

    private final List<Task> active = new ArrayList<>();
    private Status last = Status.RUNNING;
    private float age;

    public Brain(Tree tree, Object owner) {
        this.tree = tree;
        this.owner = owner;

        int size = tree.size();
        running = new boolean[size];
        step = new int[size];
        clock = new float[size];
        value = new float[size];
        ready = new float[size];
    }

    public Status update(float dt) {
        age += dt;
        visits = 0;
        active.clear();
        last = tree.root.run(this, dt);
        return last;
    }

    public void reset() {
        tree.root.halt(this);
        active.clear();
    }

    public Status last() {
        return last;
    }

    public float age() {
        return age;
    }

    public int visited() {
        return visits;
    }

    public List<Task> active() {
        return active;
    }

    public String trace() {
        StringBuilder text = new StringBuilder();

        for (int i = active.size() - 1; i >= 0; i--) {
            if (text.length() > 0) {
                text.append(" > ");
            }
            text.append(active.get(i).label());
        }
        return text.toString();
    }

    void active(Task task) {
        active.add(task);
    }
}
