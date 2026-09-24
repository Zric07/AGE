package com.example.engine.ai;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class Tree {
    public final Task root;

    private final List<Task> tasks = new ArrayList<>();

    public Tree(Task root) {
        this.root = root;
        number(root, new IdentityHashMap<>());
    }

    public int size() {
        return tasks.size();
    }

    public Brain brain(Object owner) {
        return new Brain(this, owner);
    }

    public String outline() {
        StringBuilder text = new StringBuilder();
        outline(root, 0, text);
        return text.toString();
    }

    private void number(Task task, Map<Task, Boolean> seen) {
        if (seen.put(task, Boolean.TRUE) != null) {
            throw new IllegalArgumentException("Aufgabe steht zweimal im Baum: " + task.label());
        }

        task.slot = tasks.size();
        tasks.add(task);

        for (Task child : task.children()) {
            number(child, seen);
        }
    }

    private static void outline(Task task, int depth, StringBuilder text) {
        text.append("  ".repeat(depth)).append(task.label()).append('\n');

        for (Task child : task.children()) {
            outline(child, depth + 1, text);
        }
    }

    public static Sequence sequence(Task... children) {
        return new Sequence(children);
    }

    public static Selector selector(Task... children) {
        return new Selector(children);
    }

    public static Priority priority(Task... children) {
        return new Priority(children);
    }

    public static Parallel parallel(int needed, Task... children) {
        return new Parallel(needed, children);
    }

    public static Shuffle shuffle(Task... children) {
        return new Shuffle(children);
    }

    public static Invert invert(Task child) {
        return new Invert(child);
    }

    public static Succeed succeed(Task child) {
        return new Succeed(child);
    }

    public static Repeat repeat(int times, Task child) {
        return new Repeat(times, Repeat.Mode.REPEAT, child);
    }

    public static Repeat forever(Task child) {
        return new Repeat(0, Repeat.Mode.REPEAT, child);
    }

    public static Repeat untilFailure(Task child) {
        return new Repeat(0, Repeat.Mode.UNTIL_FAILURE, child);
    }

    public static Repeat retry(int times, Task child) {
        return new Repeat(times, Repeat.Mode.RETRY, child);
    }

    public static Cooldown cooldown(float seconds, Task child) {
        return new Cooldown(seconds, child);
    }

    public static Limit limit(float seconds, Task child) {
        return new Limit(seconds, child);
    }

    public static Guard guard(Condition.Test test, Task child) {
        return new Guard(test, child);
    }

    public static Condition condition(Condition.Test test) {
        return new Condition(test);
    }

    public static Action action(Action.Work work) {
        return new Action(null, work);
    }

    public static Action action(Action.Begin begin, Action.Work work) {
        return new Action(begin, work);
    }

    public static Action once(Action.Begin work) {
        return new Action(null, (brain, dt) -> {
            work.begin(brain);
            return Status.SUCCESS;
        });
    }

    public static Wait pause(float seconds) {
        return new Wait(seconds, seconds);
    }

    public static Wait pause(float shortest, float longest) {
        return new Wait(shortest, longest);
    }
}
